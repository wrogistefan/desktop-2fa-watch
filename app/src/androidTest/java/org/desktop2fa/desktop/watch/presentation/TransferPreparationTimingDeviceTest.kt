package org.desktop2fa.desktop.watch.presentation

import android.content.Intent
import android.app.KeyguardManager
import android.os.Bundle
import android.os.PowerManager
import android.os.ParcelFileDescriptor
import android.os.SystemClock
import androidx.test.core.app.ActivityScenario
import androidx.test.platform.app.InstrumentationRegistry
import org.desktop2fa.desktop.watch.model.VaultData
import org.desktop2fa.desktop.watch.testing.SyntheticMainActivity
import org.desktop2fa.desktop.watch.testing.SyntheticWatchContext
import org.desktop2fa.desktop.watch.transfer.TransferOffer
import org.desktop2fa.desktop.watch.vault.Vault
import org.desktop2fa.desktop.watch.vault.VaultSecurityManager
import org.junit.Assert.*
import org.junit.Assume.assumeTrue
import org.junit.Test
import java.io.File
import java.nio.file.Files

/** Opt-in foreground preparation sample, not a KDF benchmark, performance guarantee or network test. */
class TransferPreparationTimingDeviceTest {
    @Test fun measureSyntheticV2OfferPreparation() {
        assumeTrue("Explicit synthetic transfer timing",
            InstrumentationRegistry.getArguments().getString("d2faTransferTiming") == "synthetic")
        val instrumentation = InstrumentationRegistry.getInstrumentation()
        val app = instrumentation.targetContext
        val directory = File(app.cacheDir, "synthetic-restart-${java.lang.Long.toUnsignedString(System.nanoTime())}")
            .apply { check(mkdir()) { "Could not create fresh synthetic timing directory" } }
        val context = SyntheticWatchContext(app, directory)
        val wake = app.getSystemService(PowerManager::class.java)
            .newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "desktop2fa:synthetic-transfer-timing")
        var scenario: ActivityScenario<SyntheticMainActivity>? = null
        var pending = true
        fun phase(name: String) = instrumentation.sendStatus(0, Bundle().apply { putString("d2faSyntheticPhase", name) })
        instrumentation.sendStatus(0, Bundle().apply { putString("d2faSyntheticFixtureId", directory.name) })
        wake.acquire(180_000) // Fixture setup only; foreground host also explicitly keeps its synthetic screen on.
        try {
            phase("v2-fixture-create")
            Vault(VaultData(2)).saveNew(File(directory, "vault.d2fa"), PASSWORD)
            pending = false
            // Fixture encryption can outlast the screen timeout. Wake, but never dismiss device authentication.
            val wakeCommand = checkNotNull(instrumentation.uiAutomation.executeShellCommand("input keyevent KEYCODE_WAKEUP")) {
                "Synthetic wake command returned no descriptor"
            }
            ParcelFileDescriptor.AutoCloseInputStream(wakeCommand)
                .use { it.readBytes() }
            val deviceLocked = app.getSystemService(KeyguardManager::class.java).isDeviceLocked
            instrumentation.sendStatus(0, Bundle().apply {
                putBoolean("d2faDeviceLockedBeforeTiming", deviceLocked)
                putBoolean("d2faDeviceInteractiveBeforeTiming", app.getSystemService(PowerManager::class.java).isInteractive)
            })
            check(!deviceLocked) { "Synthetic timing requires owner-unlocked test device" }
            pending = true
            val host = ActivityScenario.launch<SyntheticMainActivity>(Intent(app, SyntheticMainActivity::class.java)
                .putExtra("syntheticDirectory", directory.name).putExtra("syntheticKeepScreenOn", true))
            scenario = host
            fun awaitIdle() {
                val cutoff = SystemClock.elapsedRealtime() + 180_000
                while (true) {
                    var idle = false
                    host.onActivity { a -> idle = a.currentSession?.let { !it.operationPending && it.currentScreen != Screen.SPLASH } == true }
                    if (idle) return
                    check(SystemClock.elapsedRealtime() < cutoff) { "Synthetic session operation did not settle" }
                    Thread.sleep(POLL_MILLIS)
                }
            }
            awaitIdle()
            phase("manual-unlock")
            var accepted = false
            host.onActivity { a ->
                val session = requireNotNull(a.currentSession)
                a.userAction(session, session.uiToken()) { accepted = true; session.passwordInput = PASSWORD; session.unlock() }
            }
            assertTrue("Synthetic foreground unlock action admitted", accepted)
            awaitIdle()
            val offer = TransferOffer.parse(OFFER.toByteArray())
            var receiveToken: Any? = null
            host.onActivity { a ->
                val session = requireNotNull(a.currentSession)
                assertNotNull(session.activeVault)
                a.userAction(session, session.uiToken()) { receiveToken = session.beginTransfer() }
            }
            assertNotNull(receiveToken)
            phase("offer-prepare")
            val started = SystemClock.elapsedRealtime()
            host.onActivity { a -> assertTrue(requireNotNull(a.currentSession).prepareTransfer(requireNotNull(receiveToken), offer)) }
            awaitIdle()
            val elapsed = SystemClock.elapsedRealtime() - started
            var focused = false
            host.onActivity { a ->
                val session = requireNotNull(a.currentSession)
                assertNotNull(session.transferReview); assertNull(session.transferError)
                assertEquals(0, requireNotNull(session.activeVault).entries.size) // Preparation cannot save accounts.
                focused = a.hasWindowFocus()
            }
            instrumentation.sendStatus(0, Bundle().apply {
                putLong("d2faTransferPreparationMs", elapsed)
                putLong("d2faTransferFrameBudgetMs", FRAME_BUDGET_MILLIS)
                putBoolean("d2faTransferPreparationWithinBudget", elapsed < FRAME_BUDGET_MILLIS)
                putBoolean("d2faSyntheticHostFocused", focused)
            })
        } finally {
            try {
                scenario?.onActivity { a -> pending = a.currentSession?.operationPending != false; a.currentSession?.lock() }
                scenario?.close()
                if (!pending) {
                    check(VaultSecurityManager.clearPassword(context))
                    Files.newDirectoryStream(directory.toPath()).use { files -> files.forEach { Files.delete(it) } }
                    Files.delete(directory.toPath())
                } // Null session means unknown I/O state: preserve the fixture rather than deleting uncertain data.
                instrumentation.sendStatus(0, Bundle().apply { putBoolean("d2faSyntheticCleanupDeferred", pending) })
            } finally { if (wake.isHeld) wake.release() }
        }
    }
    companion object {
        private const val POLL_MILLIS = 100L
        private const val FRAME_BUDGET_MILLIS = 15_000L
        // Public minimum-size parser marker; this fixture does not measure secret entropy.
        private const val PASSWORD = "Synthetic-Transfer-Timing-42!"
        private const val OFFER = """{"v":1,"type":"OFFER","transfer_id":"11111111111111111111111111111111","accounts":[{"item_id":"22222222222222222222222222222222","kind":"totp","issuer":"synthetic","account":"synthetic timing account","secret":"AA","algorithm":"SHA1","digits":6,"period":30}]}"""
    }
}
