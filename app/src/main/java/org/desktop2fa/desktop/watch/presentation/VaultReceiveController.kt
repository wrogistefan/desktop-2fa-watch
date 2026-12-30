package org.desktop2fa.desktop.watch.presentation

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.first
import org.desktop2fa.desktop.watch.transfer.*
import java.nio.channels.SocketChannel
import java.security.SecureRandom
import java.util.concurrent.atomic.AtomicBoolean

/** One explicit receive owner. UI-owned; no Activity, saved state or automatic PAKE retry. */
internal class VaultReceiveController private constructor(
    private val reservation: VaultTransferOwner.Reservation,
    private val scope: CoroutineScope,
    private val now: () -> Long,
    private val networkAction: (() -> Unit) -> Boolean,
    private val nativeApiProvider: () -> TransferNativeApi,
    wifiPort: TransferWifiPort,
    private val pairing: TransferPairingScreen,
    private val cleanup: TransferCleanupOwner,
    private val ui: CoroutineDispatcher,
    private val worker: CoroutineDispatcher,
    private val canDisplayCode: () -> Boolean,
) : ManualReceiveAttempt {
    enum class Phase { WIFI, STARTUP, PAIRING, CHANNEL, CLOSED, CLEANUP_PENDING }
    override var phase by mutableStateOf(Phase.WIFI)
        private set
    override var pairingCode by mutableStateOf<CharArray?>(null)
        private set
    override var owner by mutableStateOf<VaultTransferOwner?>(null)
        private set
    private val resources = Resources(TransferWifiLease(wifiPort, now), TransferStartupSocket(now))
    private val stopped = AtomicBoolean(false)
    private var codeExpiry: Job? = null
    private var issuedCode: TransferPairingScreen.Code? = null
    override lateinit var task: Job
        private set

    /** Focus loss hides only the display copy; Stop/Lock must also call stop. */
    override fun hideCode() { pairingCode?.fill('\u0000'); pairingCode = null }
    override fun stop() {
        // Repeat wakeups intentionally: a stopped worker may have just published another owned adapter.
        stopped.set(true)
        codeExpiry?.cancel(); codeExpiry = null
        hideCode(); issuedCode?.destroy(); issuedCode = null
        reservation.close(); resources.requestStop()
    }
    private fun guard() {
        // The serialized session gate rechecks local authority even for an empty action; it performs no I/O itself.
        if (stopped.get() || reservation.invalidated.value || !networkAction {}) throw CancellationException("Receive stopped")
    }
    private fun cutoff(budget: Long): Long {
        val at = now()
        check(at >= 0 && at <= Long.MAX_VALUE - budget)
        return at + budget
    }
    private fun start(endpoint: TransferSocketEndpoint, expectedSid: String?) {
        task = scope.launch(ui, start = CoroutineStart.UNDISPATCHED) {
            val invalidation = launch(start = CoroutineStart.UNDISPATCHED) {
                reservation.invalidated.first { it }; stop()
            }
            val cancellation = launch(start = CoroutineStart.UNDISPATCHED) {
                try { awaitCancellation() } finally { stop() }
            }
            var networkLoss: Job? = null
            try {
                guard()
                val wifiDeadline = cutoff(5_000)
                withContext(NonCancellable + worker) { resources.wifi.start(wifiDeadline) }
                val state = withTimeout((wifiDeadline - now()).coerceAtLeast(1)) {
                    resources.wifi.state.first { it !is TransferWifiLease.State.Waiting }
                }
                val binding = (state as? TransferWifiLease.State.Ready)?.binding ?: error("Receive Wi-Fi unavailable")
                guard()
                networkLoss = launch(start = CoroutineStart.UNDISPATCHED) {
                    resources.wifi.state.first { it !is TransferWifiLease.State.Ready }; stop()
                }
                phase = Phase.STARTUP
                withContext(NonCancellable + worker) {
                    resources.startup.connect(endpoint, cutoff(5_000), binding::bind)
                }
                guard()
                val began = now()
                check(began >= 0 && began <= Long.MAX_VALUE - 900_000)
                val watchBytes = ByteArray(16).also { watchRandom.nextBytes(it) }
                val wid = try { watchBytes.joinToString("") { "%02x".format(it.toInt() and 255) } }
                    finally { watchBytes.fill(0) }
                val sid = withContext(NonCancellable + worker) {
                    val start = TransferPreflight.start(expectedSid, wid)
                    try { resources.startup.writeFrame(start, cutoff(5_000)) } finally { start.fill(0) }
                    val challenge = resources.startup.readFrame(cutoff(5_000))
                    try { TransferPreflight.challenge(challenge, expectedSid, wid) } finally { challenge.fill(0) }
                }
                guard()
                if (!canDisplayCode()) throw CancellationException("Pairing display unavailable")
                owner = reservation.bind(sid, began + 900_000, now) ?: error("Receive session unavailable")
                val api = withContext(NonCancellable + worker) {
                    resources.checkRunning(); nativeApiProvider()
                }
                guard()
                // Focus may have changed while the provider was initializing on the worker.
                if (!canDisplayCode()) throw CancellationException("Pairing display unavailable")
                val code = pairing.issue().also { issuedCode = it }
                pairingCode = code.display()
                phase = Phase.PAIRING
                // Native work may block on the worker. The UI deadline must remain independent.
                codeExpiry = launch(ui) {
                    while (now() < code.deadline) delay((code.deadline - now()).coerceIn(1, 1_000))
                    stop()
                }
                val native = TransferNativeChannel(api, sid, wid, began, code.displayedAt, now)
                resources.native = native
                var token = native.channelToken()
                val secret = code.takeForPake()
                try {
                    withContext(NonCancellable + worker) {
                        resources.checkRunning()
                        val a = native.start(token, secret)
                        try { resources.startup.writeFrame(a, minOf(code.deadline, cutoff(5_000))) }
                            finally { a.fill(0) }
                        val b = resources.startup.readPairingFrame(minOf(code.deadline, native.sessionDeadline))
                        try { native.pakeB(token, b.payload, b.receivedAt) } finally { b.payload.fill(0) }
                        resources.socket = resources.startup.takeSocket(native.nextDeadline())
                    }
                } finally { secret.fill(0) }
                while (true) {
                    guard()
                    val channel = VaultTransferChannel(requireNotNull(owner), native, token, now, { action ->
                        if (stopped.get()) false else networkAction(action)
                    }, ui, onAuthenticated = {
                        codeExpiry?.cancel(); codeExpiry = null
                        hideCode(); code.destroy(); issuedCode = null
                    })
                    resources.channel = channel
                    phase = Phase.CHANNEL
                    val result = channel.run(requireNotNull(resources.socket))
                    if (!result.reconnectAllowed) break
                    guard()
                    // Cancellation/Lock wakes the pause; passive peer activity cannot renew any budget.
                    withTimeoutOrNull(2_000) { reservation.invalidated.first { it } }
                    guard()
                    val resume = withContext(NonCancellable + worker) {
                        resources.checkRunning(); native.beginReconnect()
                    } ?: break
                    phase = Phase.STARTUP
                    try {
                        withContext(NonCancellable + worker) {
                            // The old channel has joined and confirmed physical closure before replacement.
                            // Failure is caught below and retains resources for cleanup; never replace an unclosed socket.
                            check(result.transportClosed)
                            resources.startup.close()
                            resources.startup = TransferStartupSocket(now)
                            resources.channel = null; resources.socket = null
                            token = native.channelToken()
                            resources.startup.connect(endpoint, minOf(native.sessionDeadline, cutoff(5_000)), binding::bind)
                            resources.startup.writeFrame(resume, minOf(native.sessionDeadline, cutoff(5_000)))
                            val response = resources.startup.readFrame(minOf(native.sessionDeadline, cutoff(5_000)))
                            try { native.resumeOk(token, response) } finally { response.fill(0) }
                            resources.socket = resources.startup.takeSocket(native.nextDeadline())
                        }
                    } finally { resume.fill(0) }
                }
            } catch (_: CancellationException) {
                // Lifecycle cancellation must still join physical workers and preserve failed cleanup.
            } catch (_: Exception) {
                // Fixed non-secret UI state only; no peer bytes, code, cause or provider diagnostic.
            } catch (_: LinkageError) {
                // Optional JNI absence/failure cannot release unknown native ownership.
            } finally {
                withContext(NonCancellable + ui) {
                    stop()
                    invalidation.cancelAndJoin(); cancellation.cancelAndJoin(); networkLoss?.cancelAndJoin()
                    val closed = try { withContext(worker) { resources.close() } }
                        catch (_: Exception) { false }
                        catch (_: LinkageError) { false }
                    if (closed) { reservation.transportClosed(); phase = Phase.CLOSED }
                    else {
                        phase = Phase.CLEANUP_PENDING
                        val lease = reservation // Retained acknowledgment must not capture the screen controller.
                        checkNotNull(cleanup.adopt(resources) { lease.transportClosed() })
                    }
                }
            }
        }
    }

    /** Fixed close-only capability; UI code/display data are cleared before adoption. */
    private class Resources(val wifi: TransferWifiLease, initialStartup: TransferStartupSocket) : TransferCleanupResources {
        private val stopping = AtomicBoolean(false)
        @Volatile var startup = initialStartup
            set(value) { field = value; if (stopping.get()) value.requestStop() }
        @Volatile var native: TransferNativeChannel? = null
        @Volatile var channel: VaultTransferChannel? = null
        @Volatile var socket: SocketChannel? = null
        private var transportClosed = false
        private var nativeClosed = false
        private var wifiClosed = false
        fun checkRunning() { if (stopping.get()) throw CancellationException("Receive stopped") }
        override fun requestStop() { stopping.set(true); wifi.requestStop(); startup.requestStop(); channel?.requestStop() }
        override suspend fun close(): Boolean {
            if (!transportClosed) {
                startup.close()
                val linked = channel
                val closed = if (linked != null) linked.retryTransportClose() else {
                    try { socket?.close(); true } catch (_: Exception) { false }
                }
                transportClosed = !startup.cleanupFailed && closed
                if (closed) socket = null
            }
            if (!nativeClosed) nativeClosed = native?.close() ?: true
            if (!wifiClosed) wifiClosed = wifi.close()
            return transportClosed && nativeClosed && wifiClosed
        }
    }

    companion object {
        private val watchRandom = SecureRandom()
        /** Call on UI after explicit local consent. The supplied scope provides the parent lifetime;
         * controller and reservation observation use ui even if that parent has a worker dispatcher.
         */
        fun open(session: VaultSession, scope: CoroutineScope, endpoint: TransferSocketEndpoint, expectedSid: String?,
            now: () -> Long, checkDeadline: () -> Boolean, networkAction: (() -> Unit) -> Boolean,
            nativeApiProvider: () -> TransferNativeApi, wifiPort: TransferWifiPort, pairing: TransferPairingScreen,
            cleanup: TransferCleanupOwner = ProcessTransferCleanup.owner,
            ui: CoroutineDispatcher = Dispatchers.Main.immediate, worker: CoroutineDispatcher = Dispatchers.IO,
            canDisplayCode: () -> Boolean = { true },
        ): VaultReceiveController? {
            if (cleanup.status.value != TransferCleanupOwner.Status.IDLE) return null
            val receiverScope = CoroutineScope(scope.coroutineContext + ui)
            val reservation = VaultTransferOwner.reserve(session, receiverScope, checkDeadline) ?: return null
            return VaultReceiveController(reservation, receiverScope, now, networkAction, nativeApiProvider, wifiPort, pairing,
                cleanup, ui, worker, canDisplayCode).also { it.start(endpoint, expectedSid) }
        }
    }
}
