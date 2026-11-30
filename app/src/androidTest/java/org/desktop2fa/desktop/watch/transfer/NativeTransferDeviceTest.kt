package org.desktop2fa.desktop.watch.transfer

import android.os.Bundle
import android.os.PowerManager
import android.os.SystemClock
import androidx.test.platform.app.InstrumentationRegistry
import org.desktop2fa.desktop.watch.BuildConfig
import org.junit.Assert.assertTrue
import org.junit.Assume.assumeTrue
import org.junit.Test
import java.security.SecureRandom

/** Product JNI smoke only: no socket, vault, account or test-key API. */
class NativeTransferDeviceTest {
    @Test fun productBindingAuthenticatesAndReconnectsWithFreshTls() {
        assumeTrue("Explicit synthetic native smoke", BuildConfig.TRANSFER_NATIVE_ENABLED &&
            InstrumentationRegistry.getArguments().getString("d2faNativeSmoke") == "synthetic")
        // Reflection keeps the ordinary, native-disabled test APK buildable.
        val binding = Class.forName("org.desktop2fa.transfer.NativeCore")
        val instance = binding.getField("INSTANCE").get(null)
        fun call(name: String, vararg args: Any): Any? {
            val method = binding.methods.single { it.name == name }
            return method.invoke(instance, *args)
        }
        fun integer(name: String, vararg args: Any) = call(name, *args) as Int
        fun bytes(name: String, vararg args: Any) = call(name, *args) as ByteArray?
        fun requirePass(value: Boolean) = assertTrue("Synthetic product JNI condition", value)
        fun move(from: Long, to: Long) {
            repeat(128) {
                val wire = bytes("drain", from, 16384)
                requirePass(wire != null)
                if (wire!!.isEmpty()) return
                try { requirePass(integer("feed", to, wire) == wire.size) }
                finally { wire.fill(0) }
            }
            requirePass(false)
        }
        fun handshake(alice: Long, bob: Long) {
            requirePass(integer("tlsStart", alice) == 1 && integer("tlsStart", bob) == 1)
            repeat(128) {
                val a = integer("tlsStep", alice)
                requirePass(a >= 0); move(alice, bob)
                val b = integer("tlsStep", bob)
                requirePass(b >= 0); move(bob, alice)
                if (a == 1 && b == 1) return
            }
            requirePass(false)
        }
        val random = SecureRandom()
        val timings = mutableListOf<Long>()
        val power = InstrumentationRegistry.getInstrumentation().targetContext
            .getSystemService(PowerManager::class.java)
        val wake = power.newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "desktop2fa:synthetic-native-smoke")
        // Test-only bounded CPU residency; no production wake lock or screen-on flag.
        wake.acquire(300_000)
        try {
            repeat(100) {
                val sid = ByteArray(16).also(random::nextBytes)
                val wid = ByteArray(16).also(random::nextBytes)
                val code = "00001234".toByteArray(Charsets.US_ASCII) // Public synthetic fixture.
                var alice = 0L
                var bob = 0L
                try {
                    val start = SystemClock.elapsedRealtime()
                    alice = call("create", 0, sid, wid, code) as Long
                    bob = call("create", 1, sid, wid, code) as Long
                    requirePass(alice != 0L && bob != 0L)
                    val a = bytes("message", alice)
                    val b = bytes("message", bob)
                    requirePass(a?.size == 32 && b?.size == 32)
                    try {
                        requirePass(integer("finish", alice, b!!) == 1)
                        requirePass(integer("finish", bob, a!!) == 1)
                    } finally { a?.fill(0); b?.fill(0) }
                    handshake(alice, bob)
                    timings += SystemClock.elapsedRealtime() - start
                    val marker = "PUBLIC SYNTHETIC JNI MARKER".toByteArray(Charsets.US_ASCII)
                    requirePass(integer("write", bob, marker) == marker.size)
                    move(bob, alice)
                    val received = bytes("read", alice, 16384)
                    try { requirePass(received?.contentEquals(marker) == true) }
                    finally { received?.fill(0); marker.fill(0) }
                    requirePass(integer("disconnect", alice) == 1 && integer("disconnect", bob) == 1)
                    handshake(alice, bob)
                } finally {
                    if (alice != 0L) call("close", alice)
                    if (bob != 0L) call("close", bob)
                    sid.fill(0); wid.fill(0); code.fill(0)
                }
            }
        } finally {
            if (wake.isHeld) wake.release()
        }
        val sorted = timings.sorted()
        InstrumentationRegistry.getInstrumentation().sendStatus(0, Bundle().apply {
            putInt("d2faNativeSyntheticPairs", sorted.size)
            putLong("d2faNativeLocalPairMedianMs", (sorted[49] + sorted[50]) / 2)
            putLong("d2faNativeLocalPairP95Ms", sorted[94])
        })
        // Both endpoints run on this Watch: these timings are not paired LAN acceptance.
    }
}
