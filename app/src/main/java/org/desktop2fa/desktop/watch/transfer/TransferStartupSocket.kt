package org.desktop2fa.desktop.watch.transfer

import java.net.InetAddress
import java.net.InetSocketAddress
import java.net.Socket
import java.nio.ByteBuffer
import java.nio.channels.SelectionKey
import java.nio.channels.Selector
import java.nio.channels.SocketChannel
import java.util.concurrent.atomic.AtomicBoolean

internal class TransferStartupIoFailure : Exception("Transfer startup I/O failed")

/** Numeric IPv4 only: parsing cannot resolve DNS or accept a URI/alternate address syntax. */
internal class TransferSocketEndpoint private constructor(val address: InetSocketAddress) {
    override fun toString() = "TransferSocketEndpoint(redacted)"
    companion object {
        fun parse(host: String, port: Int): TransferSocketEndpoint {
            if (port !in 1..65535 || host.length !in 7..15) throw TransferStartupIoFailure()
            val parts = host.split('.')
            if (parts.size != 4) throw TransferStartupIoFailure()
            val bytes = ByteArray(4)
            for ((index, part) in parts.withIndex()) {
                val value = part.takeIf { it.isNotEmpty() && it.all { digit -> digit in '0'..'9' } }?.toIntOrNull()
                    ?: throw TransferStartupIoFailure()
                if (value !in 0..255 || value.toString() != part) throw TransferStartupIoFailure()
                bytes[index] = value.toByte()
            }
            val numeric = InetAddress.getByAddress(bytes)
            if (numeric.isAnyLocalAddress || numeric.isMulticastAddress || bytes.all { it == (-1).toByte() })
                throw TransferStartupIoFailure()
            return TransferSocketEndpoint(InetSocketAddress(numeric, port))
        }
    }
}

/**
 * Single blocking worker, nonblocking socket operations. An explicit platform
 * binder MUST bind this unconnected socket to the selected Wi-Fi Network.
 * No default-route/DNS fallback, coroutine, native context or peer authentication.
 */
internal class TransferStartupSocket(private val now: () -> Long) : AutoCloseable {
    class PairingFrame(val payload: ByteArray, val receivedAt: Long) {
        override fun toString() = "PairingFrame(redacted)"
    }
    private val stopped = AtomicBoolean(false)
    @Volatile private var selector: Selector? = null
    private var channel: SocketChannel? = null
    private var key: SelectionKey? = null
    private var started = false
    private var handedOff = false
    private var closed = false
    var cleanupFailed = false
        private set

    /** Only this method may be called concurrently with the worker; it never waits for I/O. */
    fun requestStop() { stopped.set(true); selector?.wakeup() }

    private fun guard(deadline: Long) {
        if (stopped.get() || closed || handedOff || now() < 0 || now() >= deadline) throw TransferStartupIoFailure()
    }
    private fun <T> operation(deadline: Long, block: () -> T): T {
        try { guard(deadline); return block() }
        catch (failure: Exception) {
            if (failure is InterruptedException) Thread.currentThread().interrupt()
            close()
            throw TransferStartupIoFailure()
        }
    }
    private fun waitFor(interest: Int, deadline: Long) {
        guard(deadline)
        val selected = selector ?: throw TransferStartupIoFailure()
        val registered = key ?: throw TransferStartupIoFailure()
        registered.interestOps(interest)
        val remaining = deadline - now()
        if (remaining <= 0) throw TransferStartupIoFailure()
        selected.select(remaining.coerceAtMost(Int.MAX_VALUE.toLong()))
        selected.selectedKeys().clear()
        guard(deadline)
    }

    fun connect(endpoint: TransferSocketEndpoint, deadline: Long, bind: (Socket) -> Unit) = operation(deadline) {
        if (started) throw TransferStartupIoFailure()
        started = true
        val socket = SocketChannel.open().also { channel = it }
        socket.configureBlocking(false)
        val selected = Selector.open().also { selector = it }
        key = socket.register(selected, SelectionKey.OP_CONNECT)
        guard(deadline)
        bind(socket.socket()) // Failures close; never retry without binding or on another Network.
        guard(deadline)
        if (!socket.connect(endpoint.address)) {
            while (!socket.finishConnect()) waitFor(SelectionKey.OP_CONNECT, deadline)
        }
        guard(deadline)
    }
    private fun exact(buffer: ByteBuffer, reading: Boolean, deadline: Long) {
        val socket = channel?.takeIf { it.isConnected } ?: throw TransferStartupIoFailure()
        while (buffer.hasRemaining()) {
            guard(deadline)
            val count = if (reading) socket.read(buffer) else socket.write(buffer)
            guard(deadline)
            if (count < 0) throw TransferStartupIoFailure()
            if (count == 0) waitFor(if (reading) SelectionKey.OP_READ else SelectionKey.OP_WRITE, deadline)
        }
    }
    fun writeFrame(payload: ByteArray, deadline: Long) = operation(deadline) {
        if (payload.size !in 1..TransferPreflight.MAX_FRAME) throw TransferStartupIoFailure()
        val packet = ByteBuffer.allocate(4 + payload.size).putInt(payload.size).put(payload)
        packet.flip()
        try { exact(packet, false, deadline) } finally { packet.array().fill(0) }
    }
    /** Exact prefix/body reads leave subsequent TLS bytes in the socket. Returned body belongs to caller. */
    fun readFrame(deadline: Long): ByteArray = operation(deadline) {
        val header = ByteBuffer.allocate(4)
        try {
            exact(header, true, deadline)
            readBody(header, deadline)
        } finally { header.array().fill(0) }
    }
    /** Wait for local code entry up to the original code/session deadline. Once any
     * PAKE_B prefix byte arrives, the whole remaining PAKE/TLS exchange has 15 seconds.
     * The caller passes receivedAt to the native owner; reading/parsing cannot renew it.
     */
    fun readPairingFrame(deadline: Long): PairingFrame = operation(deadline) {
        val header = ByteBuffer.allocate(4)
        try {
            header.limit(1)
            exact(header, true, deadline)
            val began = now()
            val completeBy = minOf(deadline, if (began > Long.MAX_VALUE - 15_000) Long.MAX_VALUE else began + 15_000)
            // Preserve position=1: read only the remaining prefix bytes, then readBody flips all four.
            header.limit(4)
            exact(header, true, completeBy)
            PairingFrame(readBody(header, completeBy), began)
        } finally { header.array().fill(0) }
    }
    private fun readBody(header: ByteBuffer, deadline: Long): ByteArray {
        header.flip()
        val length = header.int
        if (length !in 1..TransferPreflight.MAX_FRAME) throw TransferStartupIoFailure()
        val body = ByteBuffer.allocate(length)
        return try { exact(body, true, deadline); body.array() }
        catch (failure: Exception) { body.array().fill(0); throw failure }
    }
    /** Worker transfers ownership after startup validation; old close/stop cannot close the new reader. */
    fun takeSocket(deadline: Long): SocketChannel = operation(deadline) {
        val socket = channel?.takeIf { it.isConnected } ?: throw TransferStartupIoFailure()
        selector?.close(); selector = null; key = null
        guard(deadline)
        // Linearize cancellation versus ownership transfer without an I/O monitor on UI.
        if (!stopped.compareAndSet(false, true)) throw TransferStartupIoFailure()
        channel = null; handedOff = true
        socket
    }
    /** Worker-only cleanup, also after failed connect/read/write. Never releases a root receive lease. */
    override fun close() {
        closed = true
        try { channel?.close(); channel = null } catch (_: Exception) { /* Retain for worker retry. */ }
        try { selector?.close(); selector = null; key = null } catch (_: Exception) { /* Retain for retry. */ }
        cleanupFailed = channel != null || selector != null
    }
}
