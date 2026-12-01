package org.desktop2fa.desktop.watch.transfer

import java.nio.ByteBuffer
import java.nio.channels.SelectionKey
import java.nio.channels.Selector
import java.nio.channels.SocketChannel
import java.util.concurrent.ArrayBlockingQueue
import java.util.concurrent.atomic.AtomicBoolean

/** One already-connected, explicitly network-bound socket; all native/pump operations stay on one worker. */
internal class TransferSocketReactor(
    private val socket: SocketChannel,
    private val native: TransferNativeChannel,
    private val token: Any,
    private val now: () -> Long,
    private val readDeadline: () -> Long,
    private val onAuthenticated: () -> Boolean,
    private val onFrame: (ByteArray) -> Boolean,
    private val onWritable: () -> Unit = {},
    private val onFrameWritten: () -> Unit = {},
) {
    enum class Reason { IO, PROTOCOL, EXPIRED, BUSY, STOPPED }
    class Result(val reason: Reason, val reconnectable: Boolean, val transportClosed: Boolean)
    private class Frame(val bytes: ByteArray, val deadline: Long)
    private val commands = ArrayBlockingQueue<Frame>(4)
    private val commandLock = Any()
    private val stopping = AtomicBoolean(false)
    @Volatile private var selector: Selector? = null
    @Volatile var closed = false
        private set
    private var executed = false
    private val pump = TransferTlsPump(native, token, now, readDeadline)
    private val raw = ByteBuffer.allocate(16384)

    /** Thread-safe, bounded handoff. No caller buffer is retained or modified. */
    fun offerFrame(bytes: ByteArray, deadline: Long): Boolean {
        if (bytes.size !in 1..262144 || deadline <= now() || deadline > native.sessionDeadline) return false
        val owned = bytes.copyOf()
        val accepted = synchronized(commandLock) {
            !closed && !stopping.get() && commands.offer(Frame(owned, deadline))
        }
        if (!accepted) owned.fill(0) else selector?.wakeup()
        return accepted
    }
    /** Nonblocking cancellation signal; UI hides data before requesting worker cleanup. */
    fun requestStop() { stopping.set(true); selector?.wakeup() }
    /** Notify an earlier protocol deadline without touching the native worker monitor. */
    fun wake() { selector?.wakeup() }
    /** Worker only. Retry if close threw; do not acknowledge a new channel until this succeeds. */
    fun closeTransport(): Boolean {
        synchronized(commandLock) {
            closed = true
            while (true) { val frame = commands.poll() ?: break; frame.bytes.fill(0) }
        }
        raw.array().fill(0); pump.close()
        var success = true
        try { socket.close() } catch (_: Exception) { success = false }
        try { selector?.close() } catch (_: Exception) { success = false }
        if (success) native.acknowledgeChannelClosed(token)
        return success
    }
    private fun loop(): Reason {
        if (!socket.isConnected) return Reason.IO
        socket.configureBlocking(false)
        val selected = Selector.open().also { selector = it }
        val key = socket.register(selected, SelectionKey.OP_READ)
        var announced = false
        var activeOutput = false
        while (!stopping.get()) {
            pump.advance()
            if (stopping.get()) break // A native call may have finished after Lock/cancellation.
            if (activeOutput && !pump.writing) {
                activeOutput = false
                try { onFrameWritten() } catch (_: Exception) { return Reason.BUSY }
            }
            if (pump.authenticated && !announced) {
                announced = true
                if (!try { onAuthenticated() } catch (_: Exception) { false }) return Reason.BUSY
            }
            val frame = pump.takeFrame()
            if (frame != null) {
                var accepted = false
                try { accepted = try { onFrame(frame) } catch (_: Exception) { false } }
                finally { if (!accepted) frame.fill(0) }
                if (!accepted) return Reason.BUSY
                // A coalesced following frame can be ready without another socket read.
                pump.advance()
                continue
            }
            if (pump.authenticated && !pump.writing) {
                val next = commands.poll()
                if (next != null) {
                    try { if (!pump.offerFrame(next.bytes, next.deadline)) return Reason.PROTOCOL }
                    finally { next.bytes.fill(0) }
                    activeOutput = true
                    try { onWritable() } catch (_: Exception) { return Reason.BUSY }
                    pump.advance()
                    if (stopping.get()) break
                }
            }
            val output = pump.networkBuffer()
            if (output != null) {
                if (stopping.get()) break
                val written = socket.write(output)
                if (written < 0) return Reason.IO
                pump.consumedNetwork(written)
                if (written > 0) continue
            }
            var interests = 0
            if (pump.canReceiveNetwork()) interests = interests or SelectionKey.OP_READ
            if (pump.networkBuffer() != null) interests = interests or SelectionKey.OP_WRITE
            key.interestOps(interests)
            val queuedDeadline = commands.minOfOrNull { it.deadline } ?: Long.MAX_VALUE
            // All observations/cutoffs use local monotonic milliseconds, including selector timeout.
            val remaining = minOf(pump.nextDeadline(), queuedDeadline) - now()
            if (remaining <= 0) return Reason.EXPIRED
            if (stopping.get()) break
            selected.select(remaining.coerceAtMost(Int.MAX_VALUE.toLong()))
            selected.selectedKeys().clear()
            if (stopping.get()) break
            if (key.isValid && key.isReadable && pump.canReceiveNetwork()) {
                raw.clear()
                val count = socket.read(raw)
                if (count < 0) return Reason.IO
                if (count > 0) {
                    val bytes = raw.array().copyOf(count)
                    try { pump.receiveNetwork(bytes) } finally { bytes.fill(0); raw.array().fill(0) }
                }
            }
        }
        return Reason.STOPPED
    }
    /** Blocking transport worker; the lifecycle coordinator must call requestStop on cancellation and join it. */
    fun run(): Result {
        synchronized(commandLock) { check(!executed); executed = true }
        var reason = Reason.PROTOCOL
        var reconnectable = false
        var released = false
        try {
            reason = try { loop() }
            catch (_: TransferNativeChannelLost) { Reason.IO }
            catch (_: TransferNativeStaleChannel) { Reason.STOPPED }
            catch (_: TransferNativeFailure) { Reason.PROTOCOL }
            catch (_: TransferPumpFailure) { Reason.PROTOCOL }
            catch (_: TransferPumpTimeout) { Reason.EXPIRED }
            catch (_: LinkageError) { Reason.PROTOCOL }
            catch (_: Exception) { Reason.IO }
        } finally {
            try {
                if (reason == Reason.IO || reason == Reason.STOPPED || reason == Reason.EXPIRED)
                    reconnectable = native.connectionLost(token)
                else if (native.channelToken() === token) native.close()
            } catch (_: Exception) {
                // A failed disconnect preserves reconnectable=false; it never authorizes fresh TLS.
                if (native.channelToken() === token) native.close()
            }
            finally { released = closeTransport() }
        }
        return Result(reason, reconnectable && released, released)
    }
}
