package org.desktop2fa.desktop.watch.transfer

import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import android.net.NetworkRequest
import android.os.Handler
import android.os.Looper
import java.net.Socket
import java.util.concurrent.atomic.AtomicBoolean

/** Invoked only by explicit receive control. No process-wide binding or phone/default-network fallback. */
internal class AndroidTransferWifiPort(private val connectivity: ConnectivityManager) : TransferWifiPort {
    override fun request(events: TransferWifiPort.Events): TransferWifiRegistration {
        val stopped = AtomicBoolean(false)
        val autoReleased = AtomicBoolean(false)
        // Callback-local fields are accessed only on the explicitly supplied Android Main handler.
        var candidate: Network? = null
        var selected: TransferWifiBinding? = null
        fun valid(caps: NetworkCapabilities) = caps.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) &&
            !caps.hasTransport(NetworkCapabilities.TRANSPORT_CELLULAR) &&
            !caps.hasTransport(NetworkCapabilities.TRANSPORT_BLUETOOTH) &&
            !caps.hasTransport(NetworkCapabilities.TRANSPORT_VPN) && caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_NOT_VPN)
        val callback = object : ConnectivityManager.NetworkCallback() {
            override fun onAvailable(network: Network) {
                if (stopped.get()) return
                if (candidate == null) candidate = network
                else if (candidate != network) events.failed(TransferWifiLease.Reason.LOST)
                // requestNetwork now tracks the replacement; the old network is no longer monitored.
                // Capabilities arrive via onCapabilitiesChanged; do not query a racy snapshot here.
            }
            override fun onCapabilitiesChanged(network: Network, capabilities: NetworkCapabilities) {
                if (stopped.get() || network != candidate) return
                if (!valid(capabilities)) { events.failed(TransferWifiLease.Reason.LOST); return }
                if (selected == null) {
                    val binding = object : TransferWifiBinding {
                        override fun toString() = "AndroidWifiBinding(redacted)"
                        override fun bind(socket: Socket) {
                            if (stopped.get()) throw TransferWifiFailure()
                            network.bindSocket(socket)
                            // A platform bind already in flight cannot be undone by this flag.
                            // Throw before returning: the startup owner closes this socket before any connect/write.
                            if (stopped.get()) throw TransferWifiFailure()
                        }
                    }
                    selected = binding
                    events.available(binding)
                }
            }
            override fun onLost(network: Network) {
                if (!stopped.get() && network == candidate) {
                    val binding = selected
                    if (binding != null) events.lost(binding) else events.failed(TransferWifiLease.Reason.LOST)
                }
            }
            override fun onBlockedStatusChanged(network: Network, blocked: Boolean) {
                if (!stopped.get() && network == candidate && blocked) events.failed(TransferWifiLease.Reason.BLOCKED)
            }
            override fun onUnavailable() {
                autoReleased.set(true) // Timed request is automatically released by Android.
                if (!stopped.get()) events.failed(TransferWifiLease.Reason.UNAVAILABLE)
            }
        }
        val registration = object : TransferWifiRegistration {
            override fun close(): Boolean {
                stopped.set(true)
                if (autoReleased.get()) return true
                return try { connectivity.unregisterNetworkCallback(callback); autoReleased.set(true); true }
                catch (_: Exception) { false } // Retain unknown registration state; never claim cleanup.
            }
        }
        try {
            connectivity.requestNetwork(NetworkRequest.Builder()
                .addTransportType(NetworkCapabilities.TRANSPORT_WIFI)
                .addCapability(NetworkCapabilities.NET_CAPABILITY_NOT_VPN)
                .removeCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
                .build(), callback, Handler(Looper.getMainLooper()), 5_000)
        } catch (_: SecurityException) {
            autoReleased.set(true) // Android rejected registration for missing permission.
            events.failed(TransferWifiLease.Reason.DENIED)
        } catch (_: Exception) { events.failed(TransferWifiLease.Reason.PLATFORM) }
        return registration
    }
}
