package org.desktop2fa.desktop.watch.presentation

import kotlinx.coroutines.*
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.collect
import kotlinx.coroutines.flow.collectLatest
import org.desktop2fa.desktop.watch.transfer.*
import java.nio.channels.SocketChannel
import java.util.concurrent.atomic.AtomicLong
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicReference

/** One authenticated channel generation. The outer coordinator retains the root receive lease. */
internal class VaultTransferChannel(
    private val owner: VaultTransferOwner,
    private val native: TransferNativeChannel,
    private val token: Any,
    private val now: () -> Long,
    networkAction: (() -> Unit) -> Boolean,
    private val ui: CoroutineDispatcher = Dispatchers.Main.immediate,
    onAuthenticated: () -> Unit = {},
) {
    class Result(val transportClosed: Boolean, val reconnectAllowed: Boolean, val credentialClosed: Boolean)
    private sealed interface Input {
        class Authenticated(val at: Long) : Input
        class Frame(val payload: ByteArray, val at: Long) : Input
    }
    private val executed = AtomicBoolean(false)
    private val stopped = AtomicBoolean(false)
    private val active = AtomicReference<TransferSocketReactor?>()
    private val finished = AtomicBoolean(false)
    @Volatile private var retainedSocket: SocketChannel? = null
    @Volatile private var transportClosed = false
    private var guardedAction: ((() -> Unit) -> Boolean)? = networkAction
    private var authenticatedCallback: (() -> Unit)? = onAuthenticated
    private fun acceptNetwork(action: () -> Unit) = guardedAction?.invoke(action) == true

    /** Nonblocking lifecycle signal; hide UI data first, then stop without waiting for native work. */
    fun requestStop() { stopped.set(true); active.get()?.requestStop() }

    /** Worker-only, serialized retry after run has finished and its caller has joined it.
     * Closes transport only: the coordinator separately owns credential/Wi-Fi cleanup and root acknowledgment.
     * In particular, an old channel must never close a credential transferred to a reconnect.
     */
    fun retryTransportClose(): Boolean {
        if (!finished.get()) return false
        if (transportClosed) return true
        val reactor = active.get()
        // A failed close keeps the exact handles for the coordinator's explicit serialized retry.
        transportClosed = try {
            if (reactor != null) reactor.closeTransport() else { retainedSocket?.close(); true }
        } catch (_: Exception) { false }
        catch (_: LinkageError) { false }
        if (transportClosed) retainedSocket = null
        return transportClosed
    }

    /** Caller transfers the socket; even pre-dispatch cancellation must close it. */
    suspend fun run(socket: SocketChannel): Result = coroutineScope {
        check(executed.compareAndSet(false, true))
        retainedSocket = socket
        val cancellation = launch(start = CoroutineStart.UNDISPATCHED) {
            try { awaitCancellation() } finally { requestStop() }
        }
        try { withContext(NonCancellable + ui) { runChannel(socket, stopped, active) } }
        finally {
            withContext(NonCancellable + ui) {
                cancellation.cancelAndJoin()
                try {
                    if (active.get() == null) withContext(Dispatchers.IO) {
                        try { socket.close(); transportClosed = true } finally { native.close() }
                    }
                } finally {
                    // A process-retained close-only tail must not retain an Activity/input callback.
                    guardedAction = null; authenticatedCallback = null
                    finished.set(true)
                }
            }
        }
    }

    private suspend fun runChannel(socket: SocketChannel, stopped: AtomicBoolean,
        active: AtomicReference<TransferSocketReactor?>): Result = coroutineScope {
        val events = Channel<Input>(4, onUndeliveredElement = { if (it is Input.Frame) it.payload.fill(0) })
        val writable = Channel<Unit>(Channel.CONFLATED)
        val written = Channel<Unit>(Channel.CONFLATED)
        val readCutoff = AtomicLong(native.sessionDeadline)
        var acceptedAuthentication = false
        val authenticated = CompletableDeferred<Unit>()
        val reactor = TransferSocketReactor(socket, native, token, now, readCutoff::get,
            onAuthenticated = {
                val at = now()
                readCutoff.set(minOf(native.sessionDeadline, at + 15_000))
                events.trySend(Input.Authenticated(at)).isSuccess
            },
            onFrame = { events.trySend(Input.Frame(it, now())).isSuccess },
            onWritable = { writable.trySend(Unit) },
            onFrameWritten = { written.trySend(Unit) })
        active.set(reactor)
        if (stopped.get()) reactor.requestStop()
        val jobs = mutableListOf<Job>()
        var result: TransferSocketReactor.Result? = null
        try {
            jobs += launch(start = CoroutineStart.UNDISPATCHED) {
                owner.transportState.collect { state ->
                    // DISCONNECTED describes the previous socket until fresh TLS reaches the UI guard.
                    if (!acceptedAuthentication && state.phase == TransferProtocol.Phase.DISCONNECTED) {
                        readCutoff.set(native.sessionDeadline); reactor.wake()
                    } else {
                        readCutoff.set(state.frameReadDeadline)
                        if (state.abortChannel) reactor.requestStop() else reactor.wake()
                    }
                }
            }
            jobs += launch {
                for (event in events) when (event) {
                    is Input.Authenticated -> {
                        val accepted = acceptNetwork { owner.authenticated(event.at) }
                        acceptedAuthentication = accepted && owner.phase != TransferProtocol.Phase.CLOSED
                        if (acceptedAuthentication) {
                            authenticatedCallback?.invoke()
                            authenticated.complete(Unit)
                        } else {
                            owner.close(); reactor.requestStop()
                        }
                    }
                    is Input.Frame -> try {
                        val message = try { withContext(Dispatchers.Default) { TransferWire.parseDesktop(event.payload) } }
                        catch (failure: TransferValidationFailure) {
                            if (!acceptNetwork { owner.invalid(failure.code) }) owner.close()
                            continue
                        }
                        if (!acceptNetwork { owner.receive(message, event.at) }) { owner.close(); reactor.requestStop() }
                    } finally { event.payload.fill(0) }
                }
            }
            jobs += launch {
                try {
                    authenticated.await() // Old CloseChannel output cannot stop a replacement handshake.
                    while (true) when (val effect = owner.nextOutput() ?: break) {
                        is TransferEffect.Send -> {
                            val bytes = effect.payload()
                            val deadline = minOf(native.sessionDeadline,
                                now() + if (owner.phase == TransferProtocol.Phase.REVIEW) 30_000 else 15_000)
                            try {
                                withTimeout((deadline - now()).coerceAtLeast(1)) {
                                    while (!reactor.offerFrame(bytes, deadline)) writable.receive()
                                    // Queue admission is not completion. Do not overtake this frame with CloseChannel.
                                    written.receive()
                                }
                            } finally { bytes.fill(0) }
                        }
                        TransferEffect.CloseChannel, TransferEffect.EndSession -> break
                        else -> error("Unexpected transfer output")
                    }
                } finally { reactor.requestStop() }
            }
            jobs += launch {
                owner.transportState.collectLatest { state ->
                    state.nextWake?.let { cutoff ->
                        delay((cutoff - now()).coerceAtLeast(0))
                        if (!acceptNetwork { owner.tick() }) { owner.close(); reactor.requestStop() }
                    }
                }
            }
            result = reactor.runOwned()
            transportClosed = result.transportClosed
            if (stopped.get()) owner.close()
            if (owner.phase != TransferProtocol.Phase.CLOSED) {
                if (result.reconnectable && acceptedAuthentication) owner.disconnected() else owner.close()
            }
        } finally {
            reactor.requestStop()
            withContext(NonCancellable) {
                jobs.forEach { it.cancel() }; jobs.forEach { it.join() }
                events.cancel(); writable.cancel(); written.cancel()
                if (result == null) {
                    owner.close()
                    withContext(Dispatchers.IO) {
                        try { reactor.closeTransport() } finally { native.close() }
                    }
                }
            }
        }
        val reconnect = result?.reconnectable == true && acceptedAuthentication && owner.phase == TransferProtocol.Phase.DISCONNECTED
        val closed = if (!reconnect) withContext(NonCancellable + Dispatchers.IO) { native.close() } else false
        Result(result?.transportClosed == true, reconnect, closed)
    }
}
