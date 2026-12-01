package org.desktop2fa.desktop.watch.transfer

import org.junit.Assert.*
import org.junit.Test
import java.io.ByteArrayOutputStream
import java.nio.ByteBuffer
import java.util.ArrayDeque
import java.util.Base64

/** Scripted plaintext-to-native mapping tests the pump only; the host harness tests real TLS. */
class TransferTlsPumpTest {
    private class Api : TransferNativeApi {
        val incoming = ArrayDeque<ByteArray>()
        val outgoing = ArrayDeque<ByteArray>()
        val drained = mutableListOf<ByteArray>()
        val readBuffers = mutableListOf<ByteArray>()
        var writes = 0
        var reads = 0
        var wantWriteOnce = false
        var readClosed = false
        var disconnectResult = 1
        var fatalClose = false
        override fun create(sid: ByteArray, wid: ByteArray, code: ByteArray) = 1L
        override fun message(handle: Long) = ByteArray(32)
        override fun finish(handle: Long, point: ByteArray) = 1
        override fun tlsStart(handle: Long) = 1
        override fun tlsStep(handle: Long) = 1
        override fun feed(handle: Long, data: ByteArray): Int { incoming.addLast(data.copyOf()); return data.size }
        override fun drain(handle: Long, capacity: Int): ByteArray =
            (outgoing.pollFirst() ?: ByteArray(0)).also { drained += it }
        override fun read(handle: Long, capacity: Int): ByteArray? {
            reads++
            if (readClosed) return null
            return (incoming.pollFirst() ?: ByteArray(0)).also { readBuffers += it }
        }
        override fun write(handle: Long, data: ByteArray): Int {
            writes++
            if (wantWriteOnce) { wantWriteOnce = false; outgoing.addLast(byteArrayOf(42)); return 0 }
            outgoing.addLast(data.copyOf()); return data.size
        }
        override fun disconnect(handle: Long) = disconnectResult
        override fun close(handle: Long) {
            if (fatalClose) throw AssertionError("Synthetic fatal provider close")
            incoming.forEach { it.fill(0) }; outgoing.forEach { it.fill(0) }; incoming.clear(); outgoing.clear()
        }
    }
    private class Fixture {
        var time = 0L
        var deadline = 15_000L
        val api = Api()
        val native = TransferNativeChannel(api, "1".repeat(32), "2".repeat(32), 0, 0) { time }
        val token = native.channelToken()
        val pump: TransferTlsPump
        init {
            native.start(token, "00001234".toByteArray())
            native.pakeB(token, """{"v":1,"type":"PAKE_B","sid":"${"1".repeat(32)}","wid":"${"2".repeat(32)}","message":"${Base64.getEncoder().encodeToString(ByteArray(32))}"}""".toByteArray(), receivedAt = time)
            native.step(token)
            pump = TransferTlsPump(native, token, { time }, { deadline })
        }
        fun finish() { pump.close(); assertTrue(native.close()) }
    }
    private fun framed(data: ByteArray) = ByteBuffer.allocate(4 + data.size).putInt(data.size).put(data).array()
    private fun failure(block: () -> Unit) {
        try { block(); fail("Invalid synthetic stream accepted") }
        catch (e: TransferPumpFailure) { assertEquals("Transfer stream failed", e.message); assertNull(e.cause) }
    }
    private fun timeout(block: () -> Unit) {
        try { block(); fail("Expired synthetic stream accepted") }
        catch (e: TransferPumpTimeout) { assertNull(e.cause) }
    }
    private fun flush(f: Fixture, fragment: Int = 317): ByteArray {
        val output = ByteArrayOutputStream()
        repeat(2000) {
            f.pump.advance()
            val buffer = f.pump.networkBuffer()
            if (buffer != null) {
                assertTrue(buffer.isReadOnly)
                val chunk = ByteArray(minOf(fragment, buffer.remaining()))
                buffer.get(chunk); output.write(chunk); f.pump.consumedNetwork(chunk.size); chunk.fill(0)
            } else if (!f.pump.writing) return output.toByteArray()
        }
        fail("Synthetic flush did not complete"); return ByteArray(0)
    }

    @Test fun byteFragmentsAndCoalescedFramesPreserveTheNextFrameWithoutAnotherNetworkRead() {
        val f = Fixture(); val one = byteArrayOf(1, 2, 3); val two = byteArrayOf(4, 5)
        val first = framed(one)
        for (b in first.dropLast(1)) { f.pump.receiveNetwork(byteArrayOf(b)); f.pump.advance(); assertNull(f.pump.takeFrame()) }
        f.pump.receiveNetwork(byteArrayOf(first.last()) + framed(two)); f.pump.advance()
        assertFalse(f.pump.canReceiveNetwork()); assertArrayEquals(one, f.pump.takeFrame())
        f.pump.advance(); assertArrayEquals(two, f.pump.takeFrame())
        f.pump.advance(); assertNull(f.pump.takeFrame())
        assertTrue(f.api.readBuffers.all { bytes -> bytes.all { it == 0.toByte() } }); f.finish()
    }

    @Test fun invalidUnsignedOrOversizedLengthFailsBeforeBodyAllocation() {
        for (length in listOf(0, -1, Int.MIN_VALUE, 262145, Int.MAX_VALUE)) {
            val f = Fixture(); f.pump.receiveNetwork(ByteBuffer.allocate(4).putInt(length).array() + byteArrayOf(99))
            failure { f.pump.advance() }
            assertTrue(f.pump.closed); assertEquals(TransferNativeChannel.Phase.CLOSED, f.native.phase)
            assertTrue(f.api.readBuffers.all { bytes -> bytes.all { it == 0.toByte() } })
        }
    }

    @Test fun partialInputAndByteTricklingNeverRenewTheAbsoluteFrameDeadline() {
        val f = Fixture(); f.time = 14_999
        f.pump.receiveNetwork(byteArrayOf(0, 0)); f.pump.advance()
        f.time = 15_000; timeout { f.pump.receiveNetwork(byteArrayOf(0)) }
        assertTrue(f.pump.closed); assertEquals(TransferNativeChannel.Phase.DISCONNECTED, f.native.phase)
        f.native.close()
    }

    @Test fun outgoingFrameOwnsItsBytesAndHandlesPartialSocketWrites() {
        val f = Fixture(); val data = byteArrayOf(7, 8, 9); val original = data.copyOf()
        assertTrue(f.pump.offerFrame(data, 500)); data.fill(99)
        assertFalse(f.pump.offerFrame(byteArrayOf(4), 500))
        assertArrayEquals(framed(original), flush(f, 1))
        assertFalse(f.pump.writing); assertTrue(f.api.drained.all { bytes -> bytes.all { it == 0.toByte() } })
        assertTrue(data.all { it == 99.toByte() }); f.finish()
    }

    @Test fun pendingNativeWriteDrainsBeforeRetryAndNeverReplacesItsPacket() {
        val f = Fixture(); f.api.wantWriteOnce = true
        val data = byteArrayOf(11, 12); assertTrue(f.pump.offerFrame(data, 500))
        assertArrayEquals(byteArrayOf(42) + framed(data), flush(f))
        assertEquals(2, f.api.writes); f.finish()
    }

    @Test fun unreadNetworkOutputHasABoundedQueueAndNoActiveRetryLoop() {
        val f = Fixture(); f.pump.offerFrame(ByteArray(262144) { 7 }, 500)
        f.pump.advance(); val calls = f.api.writes
        repeat(10) { assertFalse(f.pump.advance()) }
        assertEquals(calls, f.api.writes); assertTrue(calls in 1..8)
        f.finish(); assertTrue(f.api.drained.all { bytes -> bytes.all { it == 0.toByte() } })
    }

    @Test fun writeDeadlineIncludesBytesStillWaitingForTheSocketAndClearsBorrowedViews() {
        val f = Fixture(); f.pump.offerFrame(byteArrayOf(1, 2, 3), 500); f.pump.advance()
        val view = requireNotNull(f.pump.networkBuffer())
        f.time = 500; timeout { f.pump.advance() }
        val bytes = ByteArray(view.remaining()); view.get(bytes); assertTrue(bytes.all { it == 0.toByte() })
        f.native.close()
    }
    @Test fun fatalProviderCloseStillDisposesPumpBuffersWithoutPretendingRecovery() {
        val f = Fixture()
        f.pump.offerFrame(byteArrayOf(1, 2, 3), 500); f.pump.advance()
        val borrowed = requireNotNull(f.pump.networkBuffer())
        f.api.fatalClose = true
        try { f.pump.receiveNetwork(ByteArray(0)); fail("Fatal synthetic provider error swallowed") }
        catch (failure: AssertionError) { assertEquals("Synthetic fatal provider close", failure.message) }
        assertTrue(f.pump.closed)
        val cleared = ByteArray(borrowed.remaining()); borrowed.get(cleared)
        assertTrue(cleared.all { it == 0.toByte() })
        f.api.fatalClose = false; f.finish()
    }

    @Test fun theLargestAllowedIncomingAndOutgoingPayloadsRemainWhole() {
        val f = Fixture(); val data = ByteArray(262144) { (it % 251).toByte() }; val packet = framed(data)
        for (offset in packet.indices step 16384) {
            f.pump.receiveNetwork(packet.copyOfRange(offset, minOf(offset + 16384, packet.size))); f.pump.advance()
        }
        assertArrayEquals(data, f.pump.takeFrame())
        f.pump.offerFrame(data, 500); assertArrayEquals(packet, flush(f, 16384)); f.finish()
    }

    @Test fun anObsoletePumpCannotCloseTheReplacementCredentialOrAcceptNewWork() {
        val f = Fixture(); f.pump.offerFrame(byteArrayOf(1), 500)
        f.native.connectionLost(f.token); f.native.acknowledgeChannelClosed(f.token); f.native.beginReconnect()
        try { f.pump.advance(); fail("Obsolete pump accepted") } catch (_: TransferNativeStaleChannel) { }
        assertTrue(f.pump.closed); assertEquals(TransferNativeChannel.Phase.RESUME, f.native.phase)
        f.native.close()
    }

    @Test fun recoverableAndFatalNativeClosureBothDropStreamBuffersButPreserveTheirMeaning() {
        for (recoverable in listOf(true, false)) {
            val f = Fixture(); f.api.readClosed = true; f.api.disconnectResult = if (recoverable) 1 else -1
            try { f.pump.advance(); fail("Closed stream accepted") }
            catch (e: TransferNativeChannelLost) { assertEquals(recoverable, e.reconnectable) }
            assertTrue(f.pump.closed)
            assertEquals(if (recoverable) TransferNativeChannel.Phase.DISCONNECTED else TransferNativeChannel.Phase.CLOSED, f.native.phase)
            f.native.close()
        }
    }

    @Test fun originalNativeSessionExpiryClearsPumpBuffersAndForbidsReconnect() {
        val f = Fixture(); f.deadline = Long.MAX_VALUE
        f.pump.offerFrame(byteArrayOf(1, 2, 3), 900_000); f.pump.advance()
        val output = requireNotNull(f.pump.networkBuffer())
        f.time = 900_000
        try { f.pump.advance(); fail("Expired native session accepted") } catch (_: TransferNativeFailure) { }
        assertTrue(f.pump.closed); assertEquals(TransferNativeChannel.Phase.CLOSED, f.native.phase)
        val bytes = ByteArray(output.remaining()); output.get(bytes); assertTrue(bytes.all { it == 0.toByte() })
        assertNull(f.native.beginReconnect())
    }
}
