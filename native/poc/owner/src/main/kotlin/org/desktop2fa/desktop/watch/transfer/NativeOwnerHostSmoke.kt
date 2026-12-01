package org.desktop2fa.desktop.watch.transfer

import kotlinx.serialization.json.*
import org.desktop2fa.transfer.NativeCore
import java.security.SecureRandom
import java.util.Base64

private fun requirePass(value: Boolean) { check(value) { "Synthetic native-owner host check failed" } }
private fun fromWatch(owner: TransferNativeChannel, token: Any, bob: Long) {
    repeat(128) {
        val data = owner.drain(token)
        if (data.isEmpty()) return
        try { requirePass(NativeCore.feed(bob, data) == data.size) } finally { data.fill(0) }
    }
    requirePass(false)
}
private fun fromDesktop(bob: Long, owner: TransferNativeChannel, token: Any) {
    repeat(128) {
        val data = requireNotNull(NativeCore.drain(bob, 16384))
        if (data.isEmpty()) return
        try { owner.feed(token, data) } finally { data.fill(0) }
    }
    requirePass(false)
}
private fun handshake(owner: TransferNativeChannel, token: Any, bob: Long) {
    var watchDone = false
    repeat(128) {
        if (!watchDone) watchDone = owner.step(token)
        fromWatch(owner, token, bob)
        val server = NativeCore.tlsStep(bob)
        requirePass(server >= 0)
        fromDesktop(bob, owner, token)
        if (watchDone && server == 1) return
    }
    requirePass(false)
}
private fun marker(owner: TransferNativeChannel, token: Any, bob: Long) {
    val data = "PUBLIC SYNTHETIC OWNER HOST MARKER".toByteArray()
    try {
        requirePass(owner.write(token, data) == data.size)
        fromWatch(owner, token, bob)
        val received = requireNotNull(NativeCore.read(bob, 16384))
        try { requirePass(received.contentEquals(data)) } finally { received.fill(0) }
        requirePass(NativeCore.write(bob, data) == data.size)
        fromDesktop(bob, owner, token)
        val returned = owner.read(token)
        try { requirePass(returned.contentEquals(data)) } finally { returned.fill(0) }
    } finally { data.fill(0) }
}
fun main() {
    val random = SecureRandom()
    val origin = System.nanoTime()
    fun now() = (System.nanoTime() - origin) / 1_000_000
    repeat(100) { iteration ->
        val s = ByteArray(16).also(random::nextBytes)
        val w = ByteArray(16).also(random::nextBytes)
        val sid = s.joinToString("") { "%02x".format(it) }
        val wid = w.joinToString("") { "%02x".format(it) }
        val code = "00001234".toByteArray()
        val serverCode = code.copyOf()
        val start = now()
        val owner = TransferNativeChannel(WatchTransferNativeApi, sid, wid, start, start, ::now)
        val token = owner.channelToken()
        var bob = 0L
        try {
            bob = NativeCore.create(1, s, w, serverCode); requirePass(bob != 0L)
            val pakeA = owner.start(token, code)
            requirePass(code.all { it == 0.toByte() })
            val pointA = Base64.getDecoder().decode(Json.parseToJsonElement(pakeA.toString(Charsets.UTF_8)).jsonObject.getValue("message").jsonPrimitive.content)
            val pointB = requireNotNull(NativeCore.message(bob))
            try {
                requirePass(NativeCore.finish(bob, pointA) == 1)
                val pakeB = buildJsonObject {
                    put("v", 1); put("type", "PAKE_B"); put("sid", sid); put("wid", wid)
                    put("message", Base64.getEncoder().encodeToString(pointB))
                }.toString().toByteArray()
                try { owner.pakeB(token, pakeB) } finally { pakeB.fill(0) }
            } finally { pointA.fill(0); pointB.fill(0); pakeA.fill(0) }
            requirePass(NativeCore.tlsStart(bob) == 1)
            handshake(owner, token, bob); marker(owner, token, bob)
            requirePass(owner.connectionLost(token)); owner.acknowledgeChannelClosed(token)
            requirePass(NativeCore.disconnect(bob) == 1)
            val resume = requireNotNull(owner.beginReconnect()); resume.fill(0)
            val next = owner.channelToken()
            val ok = buildJsonObject {
                put("v", 1); put("type", "RESUME_OK"); put("profile", TransferPreflight.PROFILE)
                put("sid", sid); put("wid", wid)
            }.toString().toByteArray()
            try { owner.resumeOk(next, ok) } finally { ok.fill(0) }
            requirePass(NativeCore.tlsStart(bob) == 1)
            handshake(owner, next, bob); marker(owner, next, bob)
            if (iteration == 99) {
                val publicData = "PUBLIC SYNTHETIC TAMPER MARKER".toByteArray()
                try { requirePass(NativeCore.write(bob, publicData) == publicData.size) }
                finally { publicData.fill(0) }
                val wire = requireNotNull(NativeCore.drain(bob, 16384))
                requirePass(wire.isNotEmpty())
                wire[wire.lastIndex] = (wire.last().toInt() xor 1).toByte()
                try { owner.feed(next, wire) } finally { wire.fill(0) }
                var rejected = false
                try { owner.read(next).fill(0) }
                catch (failure: TransferNativeChannelLost) { rejected = !failure.reconnectable }
                requirePass(rejected && owner.phase == TransferNativeChannel.Phase.CLOSED)
            }
        } finally {
            val closed = owner.close()
            try { if (bob != 0L) NativeCore.close(bob) }
            finally { s.fill(0); w.fill(0); code.fill(0); serverCode.fill(0) }
            requirePass(closed)
        }
    }
    println("PASS: 100 real JNI Watch-owner handshakes/reconnects, bidirectional public markers and fatal tamper rejection")
}
