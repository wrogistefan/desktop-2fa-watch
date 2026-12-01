package org.desktop2fa.desktop.watch.transfer

import kotlinx.serialization.json.*
import org.desktop2fa.desktop.watch.common.StrictJsonText
import java.util.Base64

/** Fixed diagnostic only. Pre-TLS failures close the connection without peer-visible details. */
internal class TransferPreflightFailure : Exception("Transfer startup failed")

/** Watch-side v1 startup schemas/context checks; no authentication, native call, socket or code storage. */
internal object TransferPreflight {
    const val PROFILE = "D2FA-SPAKE2-BSSL1"
    const val MAX_FRAME = 2048
    private val id = Regex("[0-9a-f]{32}")
    private fun reject(): Nothing = throw TransferPreflightFailure()
    private fun validId(value: String) { if (!id.matches(value)) reject() }
    private fun string(value: JsonObject, key: String): String =
        (value[key] as? JsonPrimitive)?.takeIf { it.isString }?.content ?: reject()
    private fun identifier(value: JsonObject, key: String) = string(value, key).also(::validId)

    private fun parse(payload: ByteArray, type: String, vararg fields: String): JsonObject {
        if (payload.size !in 1..MAX_FRAME) reject()
        val owned = payload.copyOf()
        try {
            val value = try { Json.parseToJsonElement(StrictJsonText.decode(owned)) as? JsonObject }
                catch (_: Exception) { reject() } ?: reject()
            if (value.keys != setOf("v", "type", *fields) || value["v"] != JsonPrimitive(1) ||
                string(value, "type") != type) reject()
            return value
        } finally { owned.fill(0) }
    }

    private fun checkContext(value: JsonObject, sessionId: String, watchId: String) {
        validId(sessionId); validId(watchId)
        if (identifier(value, "sid") != sessionId || identifier(value, "wid") != watchId) reject()
    }

    private fun encode(type: String, fields: JsonObjectBuilder.() -> Unit): ByteArray =
        buildJsonObject { put("v", 1); put("type", type); fields() }.toString().toByteArray(Charsets.UTF_8)

    /** expected_sid is explicit null only for owner-selected manual addressing. */
    fun start(expectedSessionId: String?, watchId: String): ByteArray {
        expectedSessionId?.let(::validId); validId(watchId)
        return encode("START") {
            put("profile", PROFILE)
            put("expected_sid", expectedSessionId?.let(::JsonPrimitive) ?: JsonNull)
            put("wid", watchId)
        }
    }

    /** Returned sid remains untrusted until full native TLS authentication. */
    fun challenge(payload: ByteArray, expectedSessionId: String?, watchId: String): String {
        expectedSessionId?.let(::validId); validId(watchId)
        val value = parse(payload, "CHALLENGE", "profile", "sid", "wid")
        val sid = identifier(value, "sid")
        if (string(value, "profile") != PROFILE || identifier(value, "wid") != watchId ||
            expectedSessionId != null && sid != expectedSessionId) reject()
        return sid
    }

    fun pakeA(sessionId: String, watchId: String, point: ByteArray): ByteArray {
        validId(sessionId); validId(watchId)
        if (point.size != 32) reject()
        val owned = point.copyOf()
        return try {
            encode("PAKE_A") {
                put("sid", sessionId); put("wid", watchId)
                put("message", Base64.getEncoder().encodeToString(owned))
            }
        } finally { owned.fill(0) }
    }

    /** Caller owns the returned public point; only BoringSSL validates its cryptographic meaning. */
    fun pakeB(payload: ByteArray, sessionId: String, watchId: String): ByteArray {
        val value = parse(payload, "PAKE_B", "sid", "wid", "message")
        checkContext(value, sessionId, watchId)
        val encoded = string(value, "message")
        if (encoded.length != 44) reject()
        val point = try { Base64.getDecoder().decode(encoded) } catch (_: IllegalArgumentException) { reject() }
        if (point.size != 32 || Base64.getEncoder().encodeToString(point) != encoded) {
            point.fill(0); reject()
        }
        return point
    }

    fun resume(sessionId: String, watchId: String): ByteArray {
        validId(sessionId); validId(watchId)
        return encode("RESUME") {
            put("profile", PROFILE); put("sid", sessionId); put("wid", watchId)
        }
    }

    /** Success only validates public startup context; it never authorizes account I/O. */
    fun resumeOk(payload: ByteArray, sessionId: String, watchId: String) {
        val value = parse(payload, "RESUME_OK", "profile", "sid", "wid")
        checkContext(value, sessionId, watchId)
        if (string(value, "profile") != PROFILE) reject()
    }
}
