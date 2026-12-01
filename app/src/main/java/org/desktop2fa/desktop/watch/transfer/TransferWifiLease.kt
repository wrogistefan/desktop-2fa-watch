package org.desktop2fa.desktop.watch.transfer

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.net.Socket
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicReference

internal class TransferWifiFailure : Exception("Transfer Wi-Fi operation failed")
/** Binding never takes socket ownership; the caller closes it on cancellation or bind failure. */
internal interface TransferWifiBinding { fun bind(socket: Socket) }
internal interface TransferWifiRegistration { fun close(): Boolean }

/** Trusted platform port: only validated, explicitly requested Wi-Fi bindings may be published. */
internal interface TransferWifiPort {
    interface Events {
        fun available(binding: TransferWifiBinding)
        fun lost(binding: TransferWifiBinding)
        fun failed(reason: TransferWifiLease.Reason)
    }
    /** Throw only before resource acquisition; otherwise return a handle, including on failed setup. */
    fun request(events: Events): TransferWifiRegistration
}

/** One explicit Wi-Fi request. No coroutine, vault, socket creation, default route or automatic network switch. */
internal class TransferWifiLease(private val port: TransferWifiPort, private val now: () -> Long) {
    enum class Reason { UNAVAILABLE, DENIED, LOST, BLOCKED, EXPIRED, PLATFORM, BIND_FAILED }
    sealed interface State {
        data object New : State
        class Waiting(val deadline: Long) : State
        class Ready(val binding: TransferWifiBinding) : State { override fun toString() = "Ready(redacted)" }
        class Failed(val reason: Reason) : State
        data object Closed : State
    }
    private val mutableState = MutableStateFlow<State>(State.New)
    val state = mutableState.asStateFlow()
    private val registering = AtomicBoolean(false)
    private val registration = AtomicReference<TransferWifiRegistration?>()
    @Volatile var cleanupFailed = false
        private set

    private fun fail(reason: Reason) {
        while (true) {
            val previous = mutableState.value
            if (previous is State.Failed || previous === State.Closed) return
            if (mutableState.compareAndSet(previous, State.Failed(reason))) return
        }
    }
    private inner class Binding(val origin: TransferWifiBinding) : TransferWifiBinding {
        private fun current(): Boolean = (mutableState.value as? State.Ready)?.binding === this
        override fun toString() = "TransferWifiBinding(redacted)"
        override fun bind(socket: Socket) {
            if (!current() || socket.isConnected || socket.isClosed) throw TransferWifiFailure()
            try { origin.bind(socket) }
            catch (_: Exception) { fail(Reason.BIND_FAILED); throw TransferWifiFailure() }
            if (!current()) throw TransferWifiFailure() // Loss/cancellation during a blocking platform bind.
        }
    }
    private val events = object : TransferWifiPort.Events {
        override fun available(binding: TransferWifiBinding) {
            val previous = mutableState.value
            if (previous is State.Ready) {
                if ((previous.binding as Binding).origin !== binding) fail(Reason.LOST)
                return
            }
            val waiting = previous as? State.Waiting ?: return
            if (now() < 0 || now() >= waiting.deadline) { fail(Reason.EXPIRED); return }
            mutableState.compareAndSet(waiting, State.Ready(Binding(binding)))
        }
        override fun lost(binding: TransferWifiBinding) {
            val ready = mutableState.value as? State.Ready ?: return
            if ((ready.binding as Binding).origin === binding) fail(Reason.LOST)
        }
        override fun failed(reason: Reason) { fail(reason) }
    }

    /** Blocking registration worker; acquire the root receive reservation first. */
    fun start(deadline: Long) {
        if (!registering.compareAndSet(false, true)) throw TransferWifiFailure()
        try {
            if (!mutableState.compareAndSet(State.New, State.Waiting(deadline))) throw TransferWifiFailure()
            if (now() < 0 || deadline <= now()) { fail(Reason.EXPIRED); return }
            try { registration.set(port.request(events)) }
            catch (_: SecurityException) { fail(Reason.DENIED) }
            catch (_: Exception) { fail(Reason.PLATFORM) }
        } finally { registering.set(false) }
    }
    /** Controller's absolute acquisition timer; callbacks/partial progress cannot renew it. */
    fun tick() {
        val waiting = mutableState.value as? State.Waiting ?: return
        if (now() < 0 || now() >= waiting.deadline) fail(Reason.EXPIRED)
    }
    /** Nonblocking logical invalidation; cleanup must still run on a worker and report success. */
    fun requestStop() {
        while (true) {
            val previous = mutableState.value
            if (previous is State.Failed || previous === State.Closed) return
            if (mutableState.compareAndSet(previous, State.Closed)) return
        }
    }
    /** Worker-only, serialized close after joining start/bind workers. False retains the handle for retry. */
    fun close(): Boolean {
        requestStop()
        if (registering.get()) { cleanupFailed = true; return false }
        val owned = registration.get() ?: run { cleanupFailed = false; return true }
        val success = try { owned.close() } catch (_: Exception) { false }
        if (success) registration.compareAndSet(owned, null)
        cleanupFailed = !success
        return success
    }
}
