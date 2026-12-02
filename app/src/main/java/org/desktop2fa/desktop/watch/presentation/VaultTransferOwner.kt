package org.desktop2fa.desktop.watch.presentation

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.collect
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.launch
import org.desktop2fa.desktop.watch.transfer.*

/** Non-secret scheduling metadata; UI/session actions remain serialized on the UI dispatcher. */
internal data class TransferOwnerState(
    val phase: TransferProtocol.Phase,
    val nextWake: Long?,
    val frameReadDeadline: Long,
    val abortChannel: Boolean,
)

/** Serialized UI-dispatcher adapter. The socket/native owner must acknowledge final closure. */
internal class VaultTransferOwner private constructor(
    private val session: VaultSession,
    private val token: Any,
    private val uiToken: Any,
    private val protocol: TransferProtocol,
    scope: CoroutineScope,
    private val checkDeadline: () -> Boolean,
    private val reservation: Reservation,
) {
    private val output = Channel<TransferEffect>(16)
    private var pending: TransferEffect? = null
    private var needsRearm = false
    private var requestWaiting = false
    private var ended = false
    private var released = false
    private var abortChannel = false
    private val observer: Job = scope.launch(start = CoroutineStart.LAZY) {
        try { session.transferChanges.collect { synchronize() } }
        finally { close() }
    }
    init { observer.invokeOnCompletion { output.close() } }
    var phase by mutableStateOf(protocol.phase)
        private set
    private fun snapshot() = TransferOwnerState(protocol.phase, protocol.nextDeadline(), protocol.frameReadDeadline(), abortChannel)
    private val mutableTransportState = MutableStateFlow(snapshot())
    val transportState = mutableTransportState.asStateFlow()
    val review: TransferAdditionCandidate? get() = session.transferReview.takeIf {
        phase == TransferProtocol.Phase.REVIEW && session.transferOwnerError(token) == null
    }
    fun nextDeadline(): Long? = protocol.nextDeadline()
    /** Consumer must destroy native/socket resources on EndSession or end-of-channel, even on failure. */
    suspend fun nextOutput(): TransferEffect? = output.receiveCatching().getOrNull()
    private fun guard(): Boolean {
        val error = session.transferOwnerError(token)
        if (!reservation.owns(this) || !session.acceptsUiToken(uiToken) || !checkDeadline() || error != null) {
            reservation.invalidate()
            abortChannel = true
            if (!ended) execute(if (error == TransferError.STORAGE_ERROR) protocol.invalid(error) else protocol.locked())
            else mutableTransportState.value = snapshot()
            return false
        }
        return !ended
    }
    fun authenticated(at: Long? = null) {
        if (!guard()) return
        if (phase == TransferProtocol.Phase.DISCONNECTED) {
            needsRearm = true
            clearOutput() // Never hand an old channel's CloseChannel to its replacement.
        }
        abortChannel = false
        // HELLO is not blocked by an old writer; the eventual STATUS read waits for it.
        execute(if (at == null) protocol.authenticated() else protocol.authenticated(at))
    }
    fun receive(payload: ByteArray) {
        if (!guard()) return
        val message = try { TransferWire.parseDesktop(payload) }
            catch (failure: TransferValidationFailure) { execute(protocol.invalid(failure.code)); return }
        receive(message)
    }
    fun receive(message: TransferPeerMessage, at: Long? = null) {
        if (guard()) execute(if (at == null) protocol.receive(message) else protocol.receive(message, at))
    }
    fun invalid(code: TransferError) { if (guard()) execute(protocol.invalid(code)) }
    /** The Activity must count this local tap as user input before calling. */
    fun approve(candidate: TransferAdditionCandidate) {
        if (guard() && review === candidate) execute(protocol.approve(candidate))
    }
    /** Stale Back/Cancel and Lock callbacks must not act on a successor review. */
    fun cancelReview(candidate: TransferAdditionCandidate) {
        if (guard() && review === candidate) execute(protocol.cancel())
    }
    fun lockReview(candidate: TransferAdditionCandidate) {
        if (guard() && review === candidate) session.lock()
    }
    fun cancel() { if (guard()) execute(protocol.cancel()) }
    fun tick() { if (guard()) execute(protocol.tick()) }
    fun disconnected() {
        needsRearm = false; abortChannel = true
        if (!ended) execute(protocol.disconnected()) else mutableTransportState.value = snapshot()
    }
    fun close() {
        session.clearTransferUiOwner(this)
        reservation.invalidate()
        abortChannel = true
        if (!ended) execute(protocol.locked()) else mutableTransportState.value = snapshot()
    }
    private fun clearOutput() { while (output.tryReceive().isSuccess) { /* Drop obsolete channel messages. */ } }
    private fun emit(effect: TransferEffect) {
        if (output.trySend(effect).isFailure && !ended) {
            // A stopped consumer cannot accumulate unbounded metadata/work.
            clearOutput()
            execute(protocol.invalid(TransferError.BUSY))
        }
    }
    private fun execute(effects: List<TransferEffect>) {
        phase = protocol.phase
        if (effects.any { it === TransferEffect.CloseChannel || it === TransferEffect.EndSession }) clearOutput()
        for (effect in effects) when (effect) {
            is TransferEffect.Send, TransferEffect.CloseChannel -> emit(effect)
            TransferEffect.EndSession -> {
                // Keep observing until physical transport acknowledgment so a late Lock can abort final output.
                emit(effect); ended = true; pending = null; output.close()
            }
            is TransferEffect.Lookup, is TransferEffect.Prepare, is TransferEffect.Save -> {
                pending = effect
                startRequest()
            }
            is TransferEffect.CancelSave -> {
                val signal = session.cancelTransfer(token)
                if (signal == null) fail(effect.token)
                else execute(protocol.cancellationSignal(effect.token, signal))
            }
            is TransferEffect.DropPending -> {
                pending = null; requestWaiting = false
                session.cancelTransfer(token)
            }
        }
        mutableTransportState.value = snapshot()
    }
    private fun startRequest() {
        if (session.operationPending) { requestWaiting = true; return }
        requestWaiting = false
        if (needsRearm) {
            if (!session.resumeTransferOwner(token)) {
                execute(protocol.invalid(TransferError.STORAGE_ERROR)); return
            }
            needsRearm = false
        }
        when (val request = pending) {
            is TransferEffect.Lookup -> if (!session.queryTransferStatus(token, request.transferId, request.sha256)) fail(request.token)
            is TransferEffect.Prepare -> if (!session.prepareTransfer(token, request.offer)) fail(request.token)
            is TransferEffect.Save -> if (!session.approveTransfer(token, request.candidate)) fail(request.token)
            else -> Unit
        }
    }
    private fun fail(operation: Any) { execute(protocol.failed(operation, TransferError.STORAGE_ERROR)) }
    private fun synchronize() {
        if (!guard() || session.operationPending) return
        if (requestWaiting) { startRequest(); return }
        when (val request = pending) {
            is TransferEffect.Lookup -> when (val result = session.transferStatus) {
                is TransferStatusResult.Found -> { pending = null; execute(protocol.lookupCompleted(request.token, result.receipt)) }
                TransferStatusResult.Unknown -> { pending = null; execute(protocol.lookupCompleted(request.token, null)) }
                is TransferStatusResult.Failed -> { pending = null; execute(protocol.failed(request.token, result.code)) }
                null -> Unit
            }
            is TransferEffect.Prepare -> {
                session.transferReview?.let {
                    pending = null; execute(protocol.prepared(request.token, TransferPreparation.Review(it))); return
                }
                (session.transferResult as? TransferCommitResult.Saved)?.let {
                    pending = null; execute(protocol.prepared(request.token, TransferPreparation.AlreadySaved(it.receipt))); return
                }
                session.transferError?.let { pending = null; execute(protocol.failed(request.token, it)) }
            }
            is TransferEffect.Save -> session.transferResult?.let {
                pending = null; execute(protocol.committed(request.token, it))
            }
            else -> Unit
        }
    }
    /** Call only after closing native contexts, socket and network callbacks. UI dispatcher only. */
    fun transportClosed() {
        reservation.transportClosed()
    }
    private fun finishTransportClosed() {
        if (released) return
        // Reservation.transportClosed already performed logical close; this private step only joins accounting.
        observer.cancel(); released = true
    }

    /** One UI-owned slot from explicit receive consent through final transport cleanup, even before SID exists. */
    internal class Reservation internal constructor(
        private val session: VaultSession,
        private val token: Any,
        private val uiToken: Any,
        private val scope: CoroutineScope,
        private val checkDeadline: () -> Boolean,
    ) {
        private var owner: VaultTransferOwner? = null
        private var closed = false
        private var released = false
        private val mutableInvalidated = MutableStateFlow(false)
        val invalidated = mutableInvalidated.asStateFlow()
        private var observer: Job? = null

        internal fun start(): Boolean {
            if (observer != null || !canBind()) return false
            // canBind was checked above; the synchronous StateFlow check also catches cancellation during launch.
            // Self-cancellation/finally close is intentional and idempotent, including before first dispatch.
            observer = scope.launch(start = CoroutineStart.UNDISPATCHED) {
                try { session.transferChanges.collect { canBind() } }
                finally { if (owner == null) close() }
            }
            return canBind()
        }
        private fun canBind(): Boolean {
            if (owner != null) return false
            if (closed || released || active !== this || scope.coroutineContext[Job]?.isActive == false ||
                !session.acceptsUiToken(uiToken) || !checkDeadline() || session.transferOwnerError(token) != null) {
                close(); return false
            }
            return true
        }
        internal fun owns(value: VaultTransferOwner): Boolean =
            active === this && owner === value && !closed && !released
        internal fun invalidate() {
            if (!closed) { closed = true; mutableInvalidated.value = true }
        }

        /** Strict startup validation precedes this call. Binding is not native authentication. */
        fun bind(sessionId: String, sessionDeadline: Long, now: () -> Long): VaultTransferOwner? {
            if (!canBind()) return null
            return bindPrepared(TransferProtocol(sessionId, sessionDeadline, now))
        }
        internal fun bindPrepared(protocol: TransferProtocol): VaultTransferOwner? {
            // TransferProtocol's constructor has already validated the immutable SID.
            if (!canBind()) return null
            val bound = VaultTransferOwner(session, token, uiToken, protocol, scope, checkDeadline, this)
            owner = bound // Transfer observation before canceling the pre-SID observer.
            session.bindTransferUiOwner(bound)
            observer?.cancel()
            // Cancellation can race with the previous check: invalidate now, then acknowledge physical close later.
            if (scope.coroutineContext[Job]?.isActive == false) { bound.close(); return null }
            bound.observer.start()
            if (!owns(bound) || scope.coroutineContext[Job]?.isActive == false) { bound.close(); return null }
            return bound
        }
        /** Logical invalidation only. Physical resource cleanup must still acknowledge transportClosed. */
        fun close() {
            val first = !closed
            invalidate()
            val bound = owner
            if (bound != null) bound.close()
            else if (first) { session.cancelTransfer(token); observer?.cancel() }
        }
        /** Only after all startup/native/socket/network workers and resources have closed, on UI. */
        fun transportClosed() {
            if (released) return
            close(); owner?.finishTransportClosed(); observer?.cancel(); released = true
            if (active === this) active = null
        }
    }
    companion object {
        // Android's UI dispatcher serializes acquisition/release across Activity instances.
        private var active: Reservation? = null
        fun reserve(session: VaultSession, scope: CoroutineScope, checkDeadline: () -> Boolean): Reservation? {
            if (active != null || scope.coroutineContext[Job]?.isActive == false || !checkDeadline()) return null
            val token = session.beginTransfer() ?: return null
            val reserved = Reservation(session, token, session.uiToken(), scope, checkDeadline)
            active = reserved
            return try {
                if (reserved.start()) reserved else { reserved.transportClosed(); null }
            } catch (failure: Exception) { reserved.transportClosed(); throw failure }
        }
        fun open(session: VaultSession, scope: CoroutineScope, sessionId: String, sessionDeadline: Long,
            now: () -> Long, checkDeadline: () -> Boolean): VaultTransferOwner? {
            if (active != null || scope.coroutineContext[Job]?.isActive == false || !checkDeadline()) return null
            val protocol = TransferProtocol(sessionId, sessionDeadline, now) // Validate before acquiring the draft.
            val reserved = reserve(session, scope, checkDeadline) ?: return null
            // Known-SID convenience owns no startup resources; production startup reserves before TCP.
            var bound: VaultTransferOwner? = null
            try { bound = reserved.bindPrepared(protocol); return bound }
            finally { if (bound == null) reserved.transportClosed() }
        }
    }
}
