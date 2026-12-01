package org.desktop2fa.desktop.watch.transfer

import java.nio.ByteBuffer
import java.util.ArrayDeque

internal class TransferPumpFailure : Exception("Transfer stream failed")
internal class TransferPumpTimeout : Exception("Transfer stream deadline elapsed")

/**
 * Single-worker, nonblocking TLS/frame engine. No socket, coroutine, disk or UI.
 * The transport owns deadlines/closure; the protocol updates readDeadline only
 * after validating a complete message. Returned frame buffers belong to caller.
 */
internal class TransferTlsPump(
    private val native: TransferNativeChannel,
    private val token: Any,
    private val now: () -> Long,
    private val readDeadline: () -> Long,
) {
    private val wire = ArrayDeque<ByteBuffer>()
    private val header = ByteArray(4)
    private var headerOffset = 0
    private var body: ByteArray? = null
    private var bodyOffset = 0
    private var plain: ByteArray? = null
    private var plainOffset = 0
    private var incoming: ByteArray? = null
    private var outgoing: ByteArray? = null
    private var outgoingOffset = 0
    private var pendingWrite = 0
    private var writeDeadline = Long.MAX_VALUE
    private var wantRead = true
    private var wantStep = true
    private var needsDrain = true
    var closed = false
        private set
    val authenticated get() = native.phase == TransferNativeChannel.Phase.AUTHENTICATED
    val writing get() = outgoing != null

    fun nextDeadline(): Long = minOf(native.nextDeadline(), writeDeadline,
        if (authenticated) readDeadline() else Long.MAX_VALUE)
    private fun fail(): Nothing {
        // An obsolete pump must never close a replacement channel's native owner.
        try { if (native.channelToken() === token) native.close() }
        finally { close() } // Dispose channel buffers even when a fatal VM/provider Error propagates.
        throw TransferPumpFailure()
    }
    private fun guard() {
        if (native.channelToken() !== token) { close(); throw TransferNativeStaleChannel() }
        if (closed) fail()
        if (now() >= native.nextDeadline()) {
            try { native.tick(token) } finally { close() }
            throw TransferPumpFailure()
        }
        if (now() >= nextDeadline()) {
            // Whole-frame I/O expiry closes this channel, not the original session budget.
            try { native.connectionLost(token) } finally { close() }
            throw TransferPumpTimeout()
        }
    }
    private fun <T> operation(block: () -> T): T {
        guard()
        try { return block() }
        catch (e: TransferNativeChannelLost) { close(); throw e }
        catch (e: TransferNativeStaleChannel) { close(); throw e }
        catch (e: TransferNativeFailure) { close(); throw e }
    }
    /** Dispose channel buffers only; the coordinator decides retained credential versus final close. */
    fun close() {
        closed = true
        while (wire.isNotEmpty()) wire.removeFirst().array().fill(0)
        header.fill(0); body?.fill(0); body = null; plain?.fill(0); plain = null
        incoming?.fill(0); incoming = null; outgoing?.fill(0); outgoing = null
        pendingWrite = 0; writeDeadline = Long.MAX_VALUE
    }
    // WANT_READ from a pending write must still admit TLS records with a decoded frame waiting.
    // The pinned native input BIO is separately capped at 65536 bytes (core.cc d2fa_tls_feed).
    fun canReceiveNetwork() = !closed && (incoming == null || pendingWrite != 0)
    fun receiveNetwork(data: ByteArray) = operation {
        if (data.size !in 1..16384 || !canReceiveNetwork()) fail()
        native.feed(token, data); wantRead = true; wantStep = true; needsDrain = true
    }
    /** Read-only view; report the actual SocketChannel.write result to consumedNetwork. */
    fun networkBuffer(): ByteBuffer? = operation { wire.peekFirst()?.asReadOnlyBuffer() }
    fun consumedNetwork(count: Int) = operation {
        val head = wire.peekFirst() ?: fail()
        if (count !in 0..head.remaining()) fail()
        head.position(head.position() + count)
        if (!head.hasRemaining()) { wire.removeFirst().array().fill(0); wantStep = true; needsDrain = true }
    }
    fun takeFrame(): ByteArray? = operation {
        val result = incoming
        incoming = null
        result
    }
    /** One pending frame. A busy result does not copy or modify caller data. */
    fun offerFrame(payload: ByteArray, deadline: Long): Boolean = operation {
        if (!authenticated || payload.size !in 1..262144 || deadline <= now() || deadline > native.sessionDeadline) fail()
        if (outgoing != null) return@operation false
        outgoing = ByteBuffer.allocate(4 + payload.size).putInt(payload.size).put(payload).array()
        outgoingOffset = 0; writeDeadline = deadline
        true
    }
    private fun drain(): Boolean {
        if (!needsDrain || wire.size >= MAX_WIRE_CHUNKS) return false
        val data = native.drain(token)
        if (data.isEmpty()) { needsDrain = false; return false }
        wire.addLast(ByteBuffer.wrap(data))
        return true
    }
    private fun decode(): Boolean {
        val bytes = plain ?: return false
        if (incoming != null) return false
        while (plainOffset < bytes.size && incoming == null) {
            if (body == null) {
                val count = minOf(4 - headerOffset, bytes.size - plainOffset)
                bytes.copyInto(header, headerOffset, plainOffset, plainOffset + count)
                headerOffset += count; plainOffset += count
                if (headerOffset == 4) {
                    val length = ByteBuffer.wrap(header).int
                    header.fill(0); headerOffset = 0
                    if (length !in 1..262144) fail()
                    body = ByteArray(length); bodyOffset = 0
                }
            } else {
                val target = requireNotNull(body)
                val count = minOf(target.size - bodyOffset, bytes.size - plainOffset)
                bytes.copyInto(target, bodyOffset, plainOffset, plainOffset + count)
                plainOffset += count; bodyOffset += count
                if (bodyOffset == target.size) { incoming = target; body = null; bodyOffset = 0 }
            }
        }
        if (plainOffset == bytes.size) { bytes.fill(0); plain = null; plainOffset = 0 }
        return true
    }
    private fun write(): Boolean {
        val packet = outgoing ?: return false
        // Stop application writes two chunks below the hard cap to leave TLS drain headroom.
        if (wire.size >= MAX_WIRE_CHUNKS - 2 || needsDrain) return false
        if (pendingWrite != 0) {
            val count = native.retryWrite(token)
            needsDrain = true
            if (count == 0) return false
            if (count != pendingWrite) fail()
            outgoingOffset += count; pendingWrite = 0; wantRead = true
            return true
        }
        if (outgoingOffset == packet.size) {
            if (wire.isEmpty()) {
                packet.fill(0); outgoing = null; writeDeadline = Long.MAX_VALUE
                return true
            }
            return false
        }
        val count = minOf(16384, packet.size - outgoingOffset)
        val chunk = packet.copyOfRange(outgoingOffset, outgoingOffset + count)
        val written = try { native.write(token, chunk) } finally { chunk.fill(0) }
        needsDrain = true
        if (written == 0) pendingWrite = count else outgoingOffset += written
        return true
    }
    /** Bounded work per reactor turn. No retry/spin when native TLS needs new I/O. */
    fun advance(): Boolean = operation {
        var changed = false
        repeat(64) {
            guard()
            var progress = false
            if (native.phase == TransferNativeChannel.Phase.TLS && wantStep) {
                wantStep = false
                if (native.step(token)) { wantRead = true; progress = true }
                needsDrain = true
            }
            if (drain()) progress = true
            if (authenticated) {
                if (decode()) progress = true
                if (pendingWrite == 0 && incoming == null && plain == null && wantRead) {
                    val data = native.read(token)
                    needsDrain = true
                    progress = true
                    // Retry only after new network input or pending-write completion, never spin on empty reads.
                    if (data.isEmpty()) wantRead = false
                    else { plain = data; plainOffset = 0; progress = true }
                }
                if (write()) progress = true
            }
            changed = changed || progress
            if (!progress) return@operation changed
        }
        changed
    }
    private companion object { const val MAX_WIRE_CHUNKS = 8 }
}
