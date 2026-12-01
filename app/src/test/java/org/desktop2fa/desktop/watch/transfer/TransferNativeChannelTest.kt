package org.desktop2fa.desktop.watch.transfer

import kotlinx.serialization.json.*
import org.junit.Assert.*
import org.junit.Test
import java.util.ArrayDeque
import java.util.Base64

class TransferNativeChannelTest {
    private val sid = "1".repeat(32)
    private val wid = "2".repeat(32)
    private val publicPoint = ByteArray(32) { (it + 1).toByte() } // Parser-only fixture; fake native API.
    private fun pakeB(session: String = sid) = """{"v":1,"type":"PAKE_B","sid":"$session","wid":"$wid","message":"${Base64.getEncoder().encodeToString(publicPoint)}"}""".toByteArray()
    private fun resumeOk(session: String = sid) = """{"v":1,"type":"RESUME_OK","profile":"${TransferPreflight.PROFILE}","sid":"$session","wid":"$wid"}""".toByteArray()
    private class Clock(var time: Long = 0)
    private class Api : TransferNativeApi {
        val events = mutableListOf<String>()
        var createdCode: ByteArray? = null
        var codeSnapshot: ByteArray? = null
        var sidSnapshot: ByteArray? = null
        var widSnapshot: ByteArray? = null
        var finishBuffer: ByteArray? = null
        val writeBuffers = mutableListOf<ByteArray>()
        val writes = mutableListOf<ByteArray>()
        val writeResults = ArrayDeque<Int>()
        var stepResult = 1
        var finishResult = 1
        var disconnectResult = 1
        var readData: ByteArray? = ByteArray(0)
        var closeThrows = false
        var createThrows = false
        var readThrows = false
        var afterCreate: () -> Unit = {}
        var afterFinish: () -> Unit = {}
        var afterTlsStart: () -> Unit = {}
        var afterStep: () -> Unit = {}
        var afterRead: () -> Unit = {}
        override fun create(sid: ByteArray, wid: ByteArray, code: ByteArray): Long {
            events += "create"
            if (createThrows) throw UnsatisfiedLinkError("synthetic private bridge detail")
            createdCode = code; codeSnapshot = code.copyOf()
            sidSnapshot = sid.copyOf(); widSnapshot = wid.copyOf(); afterCreate(); return 1
        }
        override fun message(handle: Long): ByteArray { events += "message"; return ByteArray(32) { 1 } }
        override fun finish(handle: Long, point: ByteArray): Int { events += "finish"; finishBuffer = point; afterFinish(); return finishResult }
        override fun tlsStart(handle: Long): Int { events += "tlsStart"; afterTlsStart(); return 1 }
        override fun tlsStep(handle: Long): Int { events += "step"; afterStep(); return stepResult }
        override fun feed(handle: Long, data: ByteArray): Int { events += "feed"; return data.size }
        override fun drain(handle: Long, capacity: Int): ByteArray { events += "drain"; return ByteArray(0) }
        override fun write(handle: Long, data: ByteArray): Int {
            events += "write"; writeBuffers += data; writes += data.copyOf()
            return if (writeResults.isEmpty()) data.size else writeResults.removeFirst()
        }
        override fun read(handle: Long, capacity: Int): ByteArray? {
            events += "read"
            if (readThrows) throw IllegalStateException("synthetic private native detail")
            afterRead(); return readData
        }
        override fun disconnect(handle: Long): Int { events += "disconnect"; return disconnectResult }
        override fun close(handle: Long) {
            events += "close"
            if (closeThrows) throw IllegalStateException("synthetic cleanup detail")
        }
    }
    private inner class Fixture {
        val clock = Clock()
        val api = Api()
        val owner = TransferNativeChannel(api, sid, wid, 0, 0) { clock.time }
        val token = owner.channelToken()
        fun beginTls() { owner.start(token, "00001234".toByteArray()); owner.pakeB(token, pakeB(), receivedAt = clock.time) }
        fun authenticate() { beginTls(); assertTrue(owner.step(token)) }
    }
    private fun failure(block: () -> Unit) {
        try { block(); fail("Synthetic invalid native operation accepted") }
        catch (e: TransferNativeFailure) { assertEquals("Transfer native operation failed", e.message); assertNull(e.cause) }
    }
    private fun stale(block: () -> Unit) {
        try { block(); fail("Obsolete channel accepted") }
        catch (e: TransferNativeStaleChannel) { assertNull(e.cause) }
    }

    @Test fun startUsesExactIdsPreservesLeadingZerosAndConsumesOnlyItsCodeBuffers() {
        val f = Fixture(); val code = "00001234".toByteArray()
        val frame = f.owner.start(f.token, code)
        assertEquals("PAKE_A", Json.parseToJsonElement(frame.toString(Charsets.UTF_8)).jsonObject["type"]!!.jsonPrimitive.content)
        assertTrue(code.all { it == 0.toByte() }); assertTrue(f.api.createdCode!!.all { it == 0.toByte() })
        assertArrayEquals("00001234".toByteArray(), f.api.codeSnapshot)
        assertArrayEquals(ByteArray(16) { 0x11 }, f.api.sidSnapshot)
        assertArrayEquals(ByteArray(16) { 0x22 }, f.api.widSnapshot)
        assertEquals(TransferNativeChannel.Phase.WAIT_PAKE_B, f.owner.phase)
        f.owner.close()
    }

    @Test fun pakeSuccessAndTlsWantIoDoNotAuthorizeApplicationData() {
        val f = Fixture(); f.beginTls(); f.api.stepResult = 0
        assertFalse(f.owner.step(f.token))
        assertTrue(f.api.finishBuffer!!.all { it == 0.toByte() })
        assertEquals(TransferNativeChannel.Phase.TLS, f.owner.phase)
        failure { f.owner.write(f.token, byteArrayOf(1)) }
        assertFalse("write" in f.api.events); assertEquals(TransferNativeChannel.Phase.CLOSED, f.owner.phase)
    }
    @Test fun firstByteObservationBoundsParsingAndTlsWithoutRenewingTheBudget() {
        val f = Fixture()
        f.owner.start(f.token, "00001234".toByteArray())
        f.clock.time = 14_999
        f.owner.pakeB(f.token, pakeB(), receivedAt = 0)
        assertEquals(15_000L, f.owner.nextDeadline())
        f.clock.time = 15_000
        failure { f.owner.step(f.token) }
        assertFalse("step" in f.api.events)
        assertEquals(TransferNativeChannel.Phase.CLOSED, f.owner.phase)
    }
    @Test fun expiredOrFutureArrivalCannotEnterNativePake() {
        for (arrival in listOf(-1L, 1L, -15_000L)) {
            val f = Fixture()
            f.owner.start(f.token, "00001234".toByteArray())
            failure { f.owner.pakeB(f.token, pakeB(), receivedAt = arrival) }
            assertFalse("finish" in f.api.events)
        }
        val f = Fixture()
        f.owner.start(f.token, "00001234".toByteArray())
        f.clock.time = 15_000
        failure { f.owner.pakeB(f.token, pakeB(), receivedAt = 0) }
        assertFalse("finish" in f.api.events)
    }
    @Test fun slowNativePakeCannotStartTlsAfterFirstByteBudgetExpires() {
        val f = Fixture()
        f.owner.start(f.token, "00001234".toByteArray())
        f.api.afterFinish = { f.clock.time = 15_000 }
        failure { f.owner.pakeB(f.token, pakeB(), receivedAt = 0) }
        assertTrue("finish" in f.api.events)
        assertFalse("tlsStart" in f.api.events)
        assertTrue(f.api.finishBuffer!!.all { it == 0.toByte() })
        assertEquals(TransferNativeChannel.Phase.CLOSED, f.owner.phase)
    }

    @Test fun firstByteBeforeCodeDisplayOrOutsideLocalClockNeverEntersNativePake() {
        for (arrival in listOf(99L, 101L, Long.MIN_VALUE, Long.MAX_VALUE)) {
            val clock = Clock(100)
            val api = Api()
            val owner = TransferNativeChannel(api, sid, wid, 0, 100) { clock.time }
            val token = owner.channelToken()
            owner.start(token, "00001234".toByteArray())
            failure { owner.pakeB(token, pakeB(), receivedAt = arrival) }
            assertFalse("finish" in api.events)
            assertFalse("tlsStart" in api.events)
            assertEquals(TransferNativeChannel.Phase.CLOSED, owner.phase)
        }
    }

    @Test fun slowTlsInitializationCannotRenewTheFirstByteDeadline() {
        val f = Fixture()
        f.owner.start(f.token, "00001234".toByteArray())
        f.api.afterTlsStart = { f.clock.time = 15_000 }
        failure { f.owner.pakeB(f.token, pakeB(), receivedAt = 0) }
        assertTrue("tlsStart" in f.api.events)
        assertFalse("step" in f.api.events)
        assertEquals(TransferNativeChannel.Phase.CLOSED, f.owner.phase)
    }

    @Test fun wrongContextAndFailedPakeCloseWithoutStartingTls() {
        val f = Fixture(); f.owner.start(f.token, "00001234".toByteArray())
        failure { f.owner.pakeB(f.token, pakeB("3".repeat(32)), receivedAt = f.clock.time) }
        assertFalse("finish" in f.api.events); assertFalse("tlsStart" in f.api.events)
        val g = Fixture(); g.api.finishResult = -1
        g.owner.start(g.token, "00001234".toByteArray())
        failure { g.owner.pakeB(g.token, pakeB(), receivedAt = g.clock.time) }
        assertFalse("tlsStart" in g.api.events); assertTrue(g.api.finishBuffer!!.all { it == 0.toByte() })
    }

    @Test fun exactCodeExpiryAndSlowNativeCreateCannotPublishPakeA() {
        val f = Fixture(); f.owner.start(f.token, "00001234".toByteArray())
        f.clock.time = 179_999; f.owner.tick(f.token)
        f.clock.time = 180_000; failure { f.owner.tick(f.token) }
        val g = Fixture(); g.api.afterCreate = { g.clock.time = 180_000 }
        val code = "00001234".toByteArray()
        failure { g.owner.start(g.token, code) }
        assertFalse("message" in g.api.events); assertTrue(code.all { it == 0.toByte() })
        assertTrue(g.api.createdCode!!.all { it == 0.toByte() }); assertTrue("close" in g.api.events)
    }

    @Test fun finishedAtCodeExpiryIsRejectedBeforeAuthenticationPublication() {
        val f = Fixture(); f.clock.time = 179_990; f.beginTls()
        f.api.afterStep = { f.clock.time = 180_000 }
        failure { f.owner.step(f.token) }
        assertEquals(TransferNativeChannel.Phase.CLOSED, f.owner.phase)
    }

    @Test fun handshakeHasAnExactFifteenSecondBudget() {
        val f = Fixture(); f.beginTls()
        assertEquals(15_000L, f.owner.nextDeadline())
        f.clock.time = 14_999; f.owner.tick(f.token)
        f.clock.time = 15_000; failure { f.owner.step(f.token) }
        assertFalse("step" in f.api.events)
    }

    @Test fun codeExpiryDoesNotEndAuthenticatedCredentialButOriginalSessionExpiryDoes() {
        val f = Fixture(); f.authenticate()
        f.clock.time = 180_001; assertTrue(f.owner.read(f.token).isEmpty())
        assertEquals(900_000L, f.owner.sessionDeadline)
        f.clock.time = 899_999
        val plaintext = byteArrayOf(1, 2, 3); f.api.readData = plaintext
        f.api.afterRead = { f.clock.time = 900_000 }
        failure { f.owner.read(f.token) }
        assertTrue(plaintext.all { it == 0.toByte() }); assertEquals(TransferNativeChannel.Phase.CLOSED, f.owner.phase)
    }

    @Test fun pendingWritesOwnTheirBytesAndCleanThemAfterAnIdenticalRetry() {
        val f = Fixture(); f.authenticate(); f.api.writeResults += 0
        val original = byteArrayOf(11, 12, 13); val caller = original.copyOf()
        assertEquals(0, f.owner.write(f.token, caller)); caller.fill(99)
        assertEquals(3, f.owner.retryWrite(f.token))
        assertArrayEquals(original, f.api.writes[0]); assertArrayEquals(original, f.api.writes[1])
        assertSame(f.api.writeBuffers[0], f.api.writeBuffers[1])
        assertTrue(f.api.writeBuffers.all { bytes -> bytes.all { it == 0.toByte() } })
        assertTrue(caller.all { it == 99.toByte() }); f.owner.close()
    }

    @Test fun partialWriteAndReadDuringPendingWriteFailClosedAndCleanPendingData() {
        val f = Fixture(); f.authenticate(); f.api.writeResults += 1
        failure { f.owner.write(f.token, byteArrayOf(1, 2, 3)) }
        assertTrue(f.api.writeBuffers[0].all { it == 0.toByte() })
        val g = Fixture(); g.authenticate(); g.api.writeResults += 0
        g.owner.write(g.token, byteArrayOf(1, 2, 3))
        failure { g.owner.read(g.token) }
        assertFalse("read" in g.api.events); assertTrue(g.api.writeBuffers[0].all { it == 0.toByte() })
    }

    @Test fun gracefulCloseNeedsTransportAckAndFreshTlsWhileOldCallbacksCannotAffectReplacement() {
        val f = Fixture(); f.authenticate(); f.api.readData = null
        try { f.owner.read(f.token); fail("Closed channel read succeeded") }
        catch (e: TransferNativeChannelLost) { assertTrue(e.reconnectable) }
        assertEquals(TransferNativeChannel.Phase.DISCONNECTED, f.owner.phase)
        assertNull(f.owner.beginReconnect())
        f.owner.acknowledgeChannelClosed(f.token)
        assertTrue(f.owner.connectionLost(f.token)) // Duplicate loss must not undo the ack.
        assertNotNull(f.owner.beginReconnect()); val next = f.owner.channelToken()
        assertNotSame(f.token, next)
        val calls = f.api.events.size
        stale { f.owner.feed(f.token, byteArrayOf(1)) }
        assertFalse(f.owner.connectionLost(f.token)); f.owner.acknowledgeChannelClosed(f.token)
        assertEquals(calls, f.api.events.size)
        f.owner.resumeOk(next, resumeOk())
        assertEquals(TransferNativeChannel.Phase.TLS, f.owner.phase)
        assertTrue(f.owner.step(next))
        assertEquals(1, f.api.events.count { it == "create" }); assertEquals(1, f.api.events.count { it == "finish" })
        assertEquals(2, f.api.events.count { it == "tlsStart" }); f.owner.close()
    }

    @Test fun preAuthenticationLossAndFatalNativeRecordFailureNeverRetainAUsableCredential() {
        val f = Fixture(); f.beginTls()
        assertFalse(f.owner.connectionLost(f.token)); assertFalse("disconnect" in f.api.events)
        val g = Fixture(); g.authenticate(); g.api.readData = null; g.api.disconnectResult = -1
        try { g.owner.read(g.token); fail("Fatal channel read succeeded") }
        catch (e: TransferNativeChannelLost) { assertFalse(e.reconnectable) }
        assertEquals(TransferNativeChannel.Phase.CLOSED, g.owner.phase); assertNull(g.owner.beginReconnect())
    }

    @Test fun reconnectLimitCountsFailedTcpAttemptsAndEnforcesTwoSecondSpacing() {
        val f = Fixture(); f.authenticate(); assertTrue(f.owner.connectionLost(f.token))
        f.owner.acknowledgeChannelClosed(f.token); assertNotNull(f.owner.beginReconnect())
        val first = f.owner.channelToken(); assertTrue(f.owner.connectionLost(first))
        f.owner.acknowledgeChannelClosed(first)
        f.clock.time = 1_999; assertNull(f.owner.beginReconnect())
        f.clock.time = 2_000; assertNotNull(f.owner.beginReconnect())
        val second = f.owner.channelToken(); assertTrue(f.owner.connectionLost(second))
        f.owner.acknowledgeChannelClosed(second); assertNull(f.owner.beginReconnect())
        assertEquals(TransferNativeChannel.Phase.CLOSED, f.owner.phase)
        assertEquals(1, f.api.events.count { it == "create" }); assertEquals(1, f.api.events.count { it == "tlsStart" })
    }

    @Test fun resumeAfterCodeExpiryNeverRenewsTheOriginalStartDeadline() {
        val f = Fixture(); f.authenticate(); f.clock.time = 899_000
        assertTrue(f.owner.connectionLost(f.token)); f.owner.acknowledgeChannelClosed(f.token)
        assertNotNull(f.owner.beginReconnect()); val next = f.owner.channelToken()
        f.owner.resumeOk(next, resumeOk()); assertEquals(900_000L, f.owner.nextDeadline())
        f.clock.time = 899_999; assertTrue(f.owner.step(next))
        f.clock.time = 900_000; failure { f.owner.read(next) }
        assertFalse("read" in f.api.events); assertEquals(1, f.api.events.count { it == "create" })
    }

    @Test fun invalidIdsAndOverflowingOrFutureTimestampsCreateNoNativeResources() {
        for (bad in listOf("", "A".repeat(32), "1".repeat(31))) {
            val api = Api()
            failure { TransferNativeChannel(api, bad, wid, 0, 0) { 0 } }
            failure { TransferNativeChannel(api, sid, bad, 0, 0) { 0 } }
            assertTrue(api.events.isEmpty())
        }
        for ((start, display, time) in listOf(Triple(-1L, 0L, 0L), Triple(0L, 1L, 0L),
            Triple(10L, 9L, 10L), Triple(Long.MAX_VALUE - 899_999, Long.MAX_VALUE - 899_999, Long.MAX_VALUE))) {
            val api = Api()
            failure { TransferNativeChannel(api, sid, wid, start, display) { time } }
            assertTrue(api.events.isEmpty())
        }
    }

    @Test fun resumeMismatchAndFailedFreshTlsDestroyTheRetainedOwner() {
        val f = Fixture(); f.authenticate(); f.owner.connectionLost(f.token)
        f.owner.acknowledgeChannelClosed(f.token); f.owner.beginReconnect()
        val next = f.owner.channelToken()
        failure { f.owner.resumeOk(next, resumeOk("3".repeat(32))) }
        assertEquals(1, f.api.events.count { it == "tlsStart" })
        val g = Fixture(); g.authenticate(); g.owner.connectionLost(g.token)
        g.owner.acknowledgeChannelClosed(g.token); g.owner.beginReconnect(); val replacement = g.owner.channelToken()
        g.owner.resumeOk(replacement, resumeOk()); g.api.stepResult = -1
        failure { g.owner.step(replacement) }
        assertEquals(TransferNativeChannel.Phase.CLOSED, g.owner.phase)
    }

    @Test fun closeFailureIsObservableRetryableAndCannotReopenTheContext() {
        val f = Fixture(); f.authenticate(); f.api.closeThrows = true
        assertFalse(f.owner.close()); assertTrue(f.owner.cleanupFailed)
        assertEquals(TransferNativeChannel.Phase.CLOSED, f.owner.phase); assertNull(f.owner.beginReconnect())
        stale { f.owner.read(f.token) }
        f.api.closeThrows = false; assertTrue(f.owner.close()); assertFalse(f.owner.cleanupFailed)
        assertTrue(f.owner.close()); assertEquals(2, f.api.events.count { it == "close" })
    }

    @Test fun bridgeExceptionsHaveStaticDiagnosticsAndDoNotAuthorizeFallbackOrReconnect() {
        val f = Fixture(); f.api.createThrows = true
        val code = "00001234".toByteArray(); failure { f.owner.start(f.token, code) }
        assertTrue(code.all { it == 0.toByte() }); assertEquals(TransferNativeChannel.Phase.CLOSED, f.owner.phase)
        val g = Fixture(); g.authenticate(); g.api.readThrows = true
        failure { g.owner.read(g.token) }
        assertFalse("disconnect" in g.api.events); assertNull(g.owner.beginReconnect())
    }

    @Test fun invalidInputAndOversizedNativeOutputAreRejectedBeforePublication() {
        val f = Fixture(); val code = "12 45678".toByteArray()
        failure { f.owner.start(f.token, code) }; assertFalse("create" in f.api.events)
        assertTrue(code.all { it == 0.toByte() })
        val g = Fixture(); g.authenticate(); g.api.readData = ByteArray(4) { 7 }
        failure { g.owner.read(g.token, 3) }; assertTrue(g.api.readData!!.all { it == 0.toByte() })
        val h = Fixture(); h.authenticate(); failure { h.owner.feed(h.token, ByteArray(16385)) }
        assertFalse("feed" in h.api.events)
    }
}
