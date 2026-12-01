package org.desktop2fa.desktop.watch.transfer

import kotlinx.serialization.json.*
import org.junit.Assert.*
import org.junit.Test
import java.io.ByteArrayInputStream
import java.io.InputStream
import java.nio.ByteBuffer
import java.util.Base64

class TransferPreflightTest {
    private val sid = "0123456789abcdef".repeat(2)
    private val wid = "fedcba9876543210".repeat(2)
    private val other = "0".repeat(32)
    private val profile = TransferPreflight.PROFILE
    // Public parser fixture, not a claim that these bytes form a valid PAKE point.
    private val point = ByteArray(32) { (it + 1).toByte() }
    private fun bytes(text: String) = text.toByteArray(Charsets.UTF_8)
    private fun challenge(session: String = sid, watch: String = wid, auth: String = profile) =
        bytes("""{"v":1,"type":"CHALLENGE","profile":"$auth","sid":"$session","wid":"$watch"}""")
    private fun pakeB(encoded: String = Base64.getEncoder().encodeToString(point)) =
        bytes("""{"v":1,"type":"PAKE_B","sid":"$sid","wid":"$wid","message":"$encoded"}""")
    private fun rejects(block: () -> Unit) {
        try { block(); fail("Invalid synthetic startup accepted") }
        catch (failure: TransferPreflightFailure) {
            assertEquals("Transfer startup failed", failure.message)
            assertNull(failure.cause)
        }
    }

    @Test fun watchMessagesHaveExactV1SchemasAndExplicitManualNull() {
        assertEquals("""{"v":1,"type":"START","profile":"$profile","expected_sid":null,"wid":"$wid"}""",
            TransferPreflight.start(null, wid).toString(Charsets.UTF_8))
        assertEquals(JsonPrimitive(sid), Json.parseToJsonElement(TransferPreflight.start(sid, wid)
            .toString(Charsets.UTF_8)).jsonObject["expected_sid"])
        assertEquals("""{"v":1,"type":"RESUME","profile":"$profile","sid":"$sid","wid":"$wid"}""",
            TransferPreflight.resume(sid, wid).toString(Charsets.UTF_8))
        val encoded = Json.parseToJsonElement(TransferPreflight.pakeA(sid, wid, point).toString(Charsets.UTF_8)).jsonObject
        assertEquals(setOf("v", "type", "sid", "wid", "message"), encoded.keys)
        assertEquals(JsonPrimitive("PAKE_A"), encoded["type"])
        assertArrayEquals(point, Base64.getDecoder().decode(encoded.getValue("message").jsonPrimitive.content))
        assertTrue(TransferPreflight.pakeA(sid, wid, point).size <= TransferPreflight.MAX_FRAME)
    }

    @Test fun discoveredChallengeBindsProfileSidAndWidWhileManualAcceptsAnUntrustedSid() {
        assertEquals(sid, TransferPreflight.challenge(challenge(), sid, wid))
        assertEquals(other, TransferPreflight.challenge(challenge(session = other), null, wid))
        rejects { TransferPreflight.challenge(challenge(session = other), sid, wid) }
        rejects { TransferPreflight.challenge(challenge(watch = other), sid, wid) }
        rejects { TransferPreflight.challenge(challenge(auth = "wrong"), sid, wid) }
    }

    @Test fun pakePointIsStrictCanonicalBase64AndBoundToBothIdentifiers() {
        val payload = pakeB()
        val before = payload.copyOf()
        val decoded = TransferPreflight.pakeB(payload, sid, wid)
        assertArrayEquals(point, decoded)
        decoded.fill(0)
        assertArrayEquals(point, TransferPreflight.pakeB(payload, sid, wid))
        assertArrayEquals(before, payload)
        rejects { TransferPreflight.pakeB(payload, other, wid) }
        rejects { TransferPreflight.pakeB(payload, sid, other) }
        val canonical = Base64.getEncoder().encodeToString(point)
        val alphabet = "ABCDEFGHIJKLMNOPQRSTUVWXYZabcdefghijklmnopqrstuvwxyz0123456789+/"
        val changedPaddingBits = canonical.dropLast(2) + alphabet[alphabet.indexOf(canonical[42]) + 1] + "="
        for (bad in listOf(canonical.dropLast(1), canonical + "=", "_" + canonical.drop(1), "-" + canonical.drop(1),
            " " + canonical.drop(1),
            "!" + canonical.drop(1), changedPaddingBits, Base64.getEncoder().encodeToString(ByteArray(31)),
            Base64.getEncoder().encodeToString(ByteArray(33)))) rejects { TransferPreflight.pakeB(pakeB(bad), sid, wid) }
    }

    @Test fun resumeOkIsContextCheckedButNeverAcceptedByTheAuthenticatedWireCodec() {
        val ok = bytes("""{"v":1,"type":"RESUME_OK","profile":"$profile","sid":"$sid","wid":"$wid"}""")
        TransferPreflight.resumeOk(ok, sid, wid)
        rejects { TransferPreflight.resumeOk(ok, other, wid) }
        rejects { TransferPreflight.resumeOk(ok, sid, other) }
        rejects { TransferPreflight.resumeOk(bytes(ok.toString(Charsets.UTF_8).replace(profile, "wrong")), sid, wid) }
        try { TransferWire.parseDesktop(ok); fail("Preflight accepted as authenticated data") }
        catch (_: TransferValidationFailure) { }
    }

    @Test fun directionOrderExtraFieldsLexicalAndVersionErrorsAreRejectedWithoutInputDiagnostics() {
        val valid = challenge().toString(Charsets.UTF_8)
        for (type in listOf("START", "PAKE_A", "PAKE_B", "RESUME", "RESUME_OK", "READY", "OFFER", "ERROR"))
            rejects { TransferPreflight.challenge(bytes(valid.replace("CHALLENGE", type)), sid, wid) }
        for (bad in listOf(valid.replace("\"v\":1", "\"v\":2"), valid.replace("\"v\":1", "\"v\":\"1\""),
            valid.replace("\"v\":1", "\"v\":1.0"), valid.replace("\"v\":1", "\"v\":1e0"),
            valid.dropLast(1) + ",\"extra\":null}", valid.replace("\"wid\":", "\"wid\":null,\"wid\":"),
            valid.replace("\"wid\":", "\"w\\u0069d\":null,\"wid\":"), "\ufeff$valid", "$valid{}",
            valid.replace("\"sid\":\"$sid\"", "\"sid\":null")))
            rejects { TransferPreflight.challenge(bytes(bad), sid, wid) }
        rejects { TransferPreflight.challenge(byteArrayOf(0xc0.toByte(), 0xaf.toByte()), sid, wid) }
        rejects { TransferPreflight.challenge(ByteArray(0), sid, wid) }
        rejects { TransferPreflight.challenge(ByteArray(2049) { 32 }, sid, wid) }
        val exactLimit = bytes(valid + " ".repeat(2048 - bytes(valid).size))
        assertEquals(sid, TransferPreflight.challenge(exactLimit, sid, wid))
        rejects { TransferPreflight.pakeB(challenge(), sid, wid) }
        rejects { TransferPreflight.resumeOk(pakeB(), sid, wid) }
    }

    @Test fun localMessagesRejectInvalidIdentifiersAndPointLengths() {
        for (bad in listOf("", "1".repeat(31), "A".repeat(32), "g".repeat(32), "1".repeat(33))) {
            rejects { TransferPreflight.start(bad, wid) }
            rejects { TransferPreflight.start(null, bad) }
            rejects { TransferPreflight.resume(bad, wid) }
            rejects { TransferPreflight.resume(sid, bad) }
            rejects { TransferPreflight.pakeA(bad, wid, point) }
            rejects { TransferPreflight.challenge(challenge(session = bad), null, wid) }
        }
        for (size in listOf(0, 31, 33, 2049)) rejects { TransferPreflight.pakeA(sid, wid, ByteArray(size)) }
    }

    @Test fun fragmentedPakeBPreservesTheFollowingTlsBytesAndPreflightAllocationLimit() {
        val payload = pakeB()
        val tls = byteArrayOf(22, 3, 3, 0, 1, 0) // Public synthetic record boundary only.
        val source = ByteArrayInputStream(ByteBuffer.allocate(4).putInt(payload.size).array() + payload + tls)
        val fragmented = object : InputStream() {
            override fun read() = source.read()
            override fun read(b: ByteArray, off: Int, len: Int) = source.read(b, off, minOf(len, 1))
        }
        val frames = TransferFrames({ 0L }, {})
        assertArrayEquals(point, TransferPreflight.pakeB(frames.read(fragmented, 5_000, TransferPreflight.MAX_FRAME), sid, wid))
        assertArrayEquals(tls, source.readBytes())
        val oversize = ByteArrayInputStream(ByteBuffer.allocate(4).putInt(2049).array() + byteArrayOf(99))
        try { frames.read(oversize, 5_000, TransferPreflight.MAX_FRAME); fail("Oversize preflight allocated") }
        catch (_: TransferFrameFailure) { assertEquals(99, oversize.read()) }
    }

    @Test fun pinnedActualDesktopCodecFixturesMatchAllWatchStartupMessages() {
        val stream = requireNotNull(javaClass.getResourceAsStream("/transfer-v1/preflight-desktop.json"))
        val fixture = stream.use { Json.parseToJsonElement(it.readBytes().toString(Charsets.UTF_8)).jsonObject }
        assertEquals("d625a70723850668a8edebf556b0d4741e8937d4", fixture.getValue("desktop_commit").jsonPrimitive.content)
        val cases = fixture.getValue("messages").jsonArray.associate { item ->
            item.jsonObject.getValue("name").jsonPrimitive.content to
                bytes(item.jsonObject.getValue("payload_utf8").jsonPrimitive.content)
        }
        assertEquals(7, cases.size)
        for ((name, actual) in mapOf("start_manual" to TransferPreflight.start(null, wid),
            "start_discovery" to TransferPreflight.start(sid, wid), "pake_a" to TransferPreflight.pakeA(sid, wid, point),
            "resume" to TransferPreflight.resume(sid, wid))) {
            assertEquals(Json.parseToJsonElement(cases.getValue(name).toString(Charsets.UTF_8)),
                Json.parseToJsonElement(actual.toString(Charsets.UTF_8)))
        }
        assertEquals(sid, TransferPreflight.challenge(cases.getValue("challenge"), sid, wid))
        assertArrayEquals(point, TransferPreflight.pakeB(cases.getValue("pake_b"), sid, wid))
        TransferPreflight.resumeOk(cases.getValue("resume_ok"), sid, wid)
    }
}
