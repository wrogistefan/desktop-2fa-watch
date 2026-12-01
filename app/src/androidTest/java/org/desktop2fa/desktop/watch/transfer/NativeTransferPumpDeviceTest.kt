package org.desktop2fa.desktop.watch.transfer

import android.os.SystemClock
import androidx.test.platform.app.InstrumentationRegistry
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import org.desktop2fa.desktop.watch.BuildConfig
import org.junit.Assert.assertTrue
import org.junit.Assume.assumeTrue
import org.junit.Test
import java.io.ByteArrayOutputStream
import java.nio.ByteBuffer
import java.security.SecureRandom
import java.util.Base64

/** Opt-in synthetic product-JNI/frame composition; no socket, account, vault or test-key API. */
class NativeTransferPumpDeviceTest {
    private companion object {
        // Pinned C ABI core.h d2fa_tls_step: 1 = full profile-checked authentication, 0 = more I/O, -1 = failure.
        const val TLS_AUTHENTICATED = 1
    }
    private class Api : TransferNativeApi {
        private val binding = Class.forName("org.desktop2fa.transfer.NativeCore")
        private val instance = binding.getField("INSTANCE").get(null)
        private val methods = binding.methods.associateBy { it.name }
        private fun call(name: String, vararg args: Any) = methods.getValue(name).invoke(instance, *args)
        fun server(sid: ByteArray, wid: ByteArray, code: ByteArray) = call("create", 1, sid, wid, code) as Long
        override fun create(sid: ByteArray, wid: ByteArray, code: ByteArray) = call("create", 0, sid, wid, code) as Long
        override fun message(handle: Long) = call("message", handle) as ByteArray?
        override fun finish(handle: Long, point: ByteArray) = call("finish", handle, point) as Int
        override fun tlsStart(handle: Long) = call("tlsStart", handle) as Int
        override fun tlsStep(handle: Long) = call("tlsStep", handle) as Int
        override fun feed(handle: Long, data: ByteArray) = call("feed", handle, data) as Int
        override fun drain(handle: Long, capacity: Int) = call("drain", handle, capacity) as ByteArray?
        override fun write(handle: Long, data: ByteArray) = call("write", handle, data) as Int
        override fun read(handle: Long, capacity: Int) = call("read", handle, capacity) as ByteArray?
        override fun disconnect(handle: Long) = call("disconnect", handle) as Int
        override fun close(handle: Long) { call("close", handle) }
    }
    private fun check(value: Boolean) = assertTrue("Synthetic JNI/frame composition", value)

    @Test fun productPumpHandlesFragmentedFramesAndPreservesCredentialUntilExplicitClose() {
        assumeTrue("Explicit synthetic native pump smoke", BuildConfig.TRANSFER_NATIVE_ENABLED &&
            InstrumentationRegistry.getArguments().getString("d2faNativePump") == "synthetic")
        val api = Api()
        val random = SecureRandom()
        repeat(10) { iteration ->
            val sid = ByteArray(16).also(random::nextBytes)
            val wid = ByteArray(16).also(random::nextBytes)
            fun hex(bytes: ByteArray) = bytes.joinToString("") { "%02x".format(it) }
            val s = hex(sid); val w = hex(wid)
            val code = "00001234".toByteArray()
            val began = SystemClock.elapsedRealtime()
            val native = TransferNativeChannel(api, s, w, began, began, SystemClock::elapsedRealtime)
            val token = native.channelToken()
            var bob = 0L
            var pump: TransferTlsPump? = null
            try {
                bob = api.server(sid, wid, code); check(bob != 0L)
                val a = native.start(token, code)
                val pointA = Base64.getDecoder().decode(Json.parseToJsonElement(a.toString(Charsets.UTF_8)).jsonObject.getValue("message").jsonPrimitive.content)
                val pointB = requireNotNull(api.message(bob))
                try {
                    check(api.finish(bob, pointA) == 1)
                    val b = """{"v":1,"type":"PAKE_B","sid":"$s","wid":"$w","message":"${Base64.getEncoder().encodeToString(pointB)}"}""".toByteArray()
                    // This synthetic response is constructed in memory, without a socket/read delay.
                    val receivedAt = SystemClock.elapsedRealtime()
                    try { native.pakeB(token, b, receivedAt) } finally { b.fill(0) }
                } finally { a.fill(0); pointA.fill(0); pointB.fill(0) }
                check(api.tlsStart(bob) == 1)
                val cutoff = began + 15_000
                val active = TransferTlsPump(native, token, SystemClock::elapsedRealtime, { cutoff })
                pump = active
                val length = if (iteration == 9) 262144 else 35000
                val payload = ByteArray(length) { (it % 251).toByte() }
                val expected = ByteBuffer.allocate(length + 4).putInt(length).put(payload).array()
                val received = ByteArrayOutputStream(expected.size)
                var offered = false
                var echoed = 0
                var returned: ByteArray? = null
                while (SystemClock.elapsedRealtime() < cutoff && returned == null) {
                    active.advance()
                    val wire = active.networkBuffer()
                    if (wire != null) {
                        val part = ByteArray(minOf(317, wire.remaining())); wire.get(part)
                        try { check(api.feed(bob, part) == part.size); active.consumedNetwork(part.size) }
                        finally { part.fill(0) }
                    }
                    val serverState = api.tlsStep(bob)
                    check(serverState >= 0)
                    while (true) {
                        val output = requireNotNull(api.drain(bob, 16384))
                        if (output.isEmpty()) break
                        try { active.receiveNetwork(output); active.advance() } finally { output.fill(0) }
                    }
                    // Client Finished can still be queued when the client is already authenticated.
                    if (active.authenticated && serverState == TLS_AUTHENTICATED) {
                        if (!offered) { check(active.offerFrame(payload, cutoff)); offered = true }
                        while (true) {
                            val bytes = requireNotNull(api.read(bob, 16384))
                            if (bytes.isEmpty()) break
                            try { check(received.size() + bytes.size <= expected.size); received.write(bytes) }
                            finally { bytes.fill(0) }
                        }
                        if (received.size() == expected.size && echoed < expected.size) {
                            val bytes = received.toByteArray()
                            try { check(bytes.contentEquals(expected)) } finally { bytes.fill(0) }
                            val part = expected.copyOfRange(echoed, minOf(echoed + 16384, expected.size))
                            try { check(api.write(bob, part) == part.size); echoed += part.size } finally { part.fill(0) }
                        }
                        returned = active.takeFrame()
                    }
                }
                try { check(returned?.contentEquals(payload) == true) }
                finally { returned?.fill(0); payload.fill(0); expected.fill(0) }
                active.close()
                check(native.phase == TransferNativeChannel.Phase.AUTHENTICATED)
                check(native.connectionLost(token)); native.acknowledgeChannelClosed(token)
                val resume = native.beginReconnect()
                try { check(resume != null) } finally { resume?.fill(0) }
            } finally {
                pump?.close()
                val closed = native.close()
                try { if (bob != 0L) api.close(bob) }
                finally { sid.fill(0); wid.fill(0); code.fill(0) }
                check(closed)
            }
        }
    }
}
