package org.desktop2fa.desktop.watch.presentation

import android.content.Intent
import android.os.ParcelFileDescriptor
import android.os.SystemClock
import android.os.PowerManager
import android.app.KeyguardManager
import android.util.Log
import android.view.WindowManager
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createEmptyComposeRule
import androidx.lifecycle.Lifecycle
import androidx.test.core.app.ActivityScenario
import androidx.test.platform.app.InstrumentationRegistry
import kotlinx.coroutines.Job
import org.desktop2fa.desktop.watch.BuildConfig
import org.desktop2fa.desktop.watch.model.VaultData
import org.desktop2fa.desktop.watch.testing.SyntheticMainActivity
import org.desktop2fa.desktop.watch.testing.SyntheticWatchContext
import org.desktop2fa.desktop.watch.transfer.TransferSocketEndpoint
import org.desktop2fa.desktop.watch.vault.Vault
import org.desktop2fa.desktop.watch.vault.VaultSecurityManager
import org.junit.Assert.*
import org.junit.Assume.assumeTrue
import org.junit.Rule
import org.junit.Test
import java.io.File
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit

/** Real UI/window/lifecycle, separate empty encrypted vault; power/lock ports only where stated. */
class ReceiverExperienceDeviceTest {
    @get:Rule val compose = createEmptyComposeRule()
    private val instrumentation get() = InstrumentationRegistry.getInstrumentation()
    private fun awakeFlag(a: SyntheticMainActivity) =
        a.window.attributes.flags and WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON != 0
    private fun await(condition: () -> Boolean) {
        val end = SystemClock.elapsedRealtime() + 90_000
        while (!condition() && SystemClock.elapsedRealtime() < end) Thread.sleep(50)
        assertTrue("Synthetic experience state completed", condition())
    }
    private fun state(host: ActivityScenario<SyntheticMainActivity>, condition: (SyntheticMainActivity, VaultSession) -> Boolean): Boolean {
        var result = false
        host.onActivity { a -> result = a.currentSession?.let { condition(a, it) } == true }
        return result
    }
    private fun unlock(host: ActivityScenario<SyntheticMainActivity>) {
        host.onActivity { a ->
            val s = requireNotNull(a.currentSession)
            a.userAction(s, s.uiToken()) { s.passwordInput = PASSWORD; s.unlock() }
        }
        compose.waitForIdle() // Apply the progress/window effect while real I/O is still running.
        await { state(host) { a, s -> !s.operationPending && s.activeVault != null && a.codesActive } }
        compose.waitForIdle()
    }
    private fun withVault(version: Int = 2, test: (ActivityScenario<SyntheticMainActivity>, File) -> Unit) {
        assumeTrue(BuildConfig.TRANSFER_RECEIVER_ENABLED)
        compose.mainClock.autoAdvance = true
        val app = instrumentation.targetContext
        val directory = File(app.cacheDir, "synthetic-restart-${System.nanoTime()}").apply { check(mkdirs()) }
        val file = File(directory, "vault.d2fa")
        val context = SyntheticWatchContext(app, directory)
        var host: ActivityScenario<SyntheticMainActivity>? = null
        try {
            ParcelFileDescriptor.AutoCloseInputStream(instrumentation.uiAutomation.executeShellCommand("input keyevent 224"))
                .use { it.readBytes() }
            await { app.getSystemService(PowerManager::class.java).isInteractive }
            Log.i("D2FATestStage", "secure-device-lock=" + app.getSystemService(KeyguardManager::class.java).isDeviceSecure)
            val active = ActivityScenario.launch<SyntheticMainActivity>(Intent(app, SyntheticMainActivity::class.java)
                .putExtra("syntheticDirectory", directory.name).putExtra("syntheticWakeOnLaunch", true))
            host = active
            var lastStage = ""
            await { state(active) { _, s ->
                val stage = "startup=" + s.currentScreen.name + ";pending=" + s.operationPending
                if (stage != lastStage) { Log.i("D2FATestStage", stage); lastStage = stage }
                !s.operationPending && s.currentScreen == Screen.SETUP
            } }
            // Fixture KDF must not run while this physical Watch is still dozing
            // before launch. This flag belongs only to fixture preparation and is
            // removed before testing the production screen-on ownership.
            active.onActivity { it.window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON) }
            Vault(VaultData(version)).saveNew(file, PASSWORD)
            val original = file.readBytes()
            active.onActivity { a ->
                val s = requireNotNull(a.currentSession)
                a.userAction(s, s.uiToken()) { s.startup() }
            }
            await { state(active) { _, s -> !s.operationPending && s.currentScreen == Screen.UNLOCK } }
            compose.waitForIdle()
            active.onActivity { it.window.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON) }
            test(active, file)
            assertArrayEquals(original, file.readBytes())
        } finally {
            host?.close()
            check(VaultSecurityManager.clearPassword(context))
            directory.walkBottomUp().forEach { check(it.delete()) }
        }
    }

    @Test fun productionWizardAcceptsBothNamesThroughSystemInputDispatch() = withVault { host, _ ->
        unlock(host)
        host.onActivity { a ->
            val s = requireNotNull(a.currentSession)
            a.userAction(s, s.uiToken()) { s.addAccount() }
        }
        compose.waitForIdle()
        fun enterName(expectedLength: Int, text: String) {
            compose.onNode(hasSetTextAction()).performClick()
            instrumentation.sendStringSync(text) // System dispatch, not Compose's direct text semantics.
            compose.waitForIdle()
            var accepted = false
            try {
                compose.waitUntil(5_000) {
                    accepted = state(host) { _, s -> s.wizardState.value == text }
                    accepted
                }
            } catch (_: ComposeTimeoutException) { /* Report only non-secret state below. */ }
            host.onActivity { a ->
                val s = requireNotNull(a.currentSession)
                assertTrue("Synthetic dispatch: screen=${s.currentScreen}, step=${s.wizardState.step}, " +
                    "length=${s.wizardState.value.length}/$expectedLength, active=${s.activeVault != null}, lifecycle=${a.lifecycle.currentState}", accepted)
            }
        }
        enterName(4, "Demo")
        host.onActivity { a ->
            val s = requireNotNull(a.currentSession)
            a.userAction(s, s.uiToken()) { s.submitAccount() }
        }
        compose.waitForIdle()
        assertTrue(state(host) { _, s -> s.wizardState.step == AccountStep.ACCOUNT })
        enterName(4, "test")
        host.onActivity { a ->
            val s = requireNotNull(a.currentSession)
            a.userAction(s, s.uiToken()) { s.cancelDraft() }
        }
        assertTrue(state(host) { _, s -> s.currentScreen == Screen.MAIN && s.wizardState.value.isEmpty() })
    }

    @Test fun activationConfirmationKeepsDisplayOnButRetainsIdleDeadline() = withVault(version = 1) { host, _ ->
        unlock(host)
        host.onActivity { a ->
            val s = requireNotNull(a.currentSession)
            a.userAction(s, s.uiToken()) { checkNotNull(s.requestTransferMigration()) }
        }
        compose.waitForIdle()
        await { state(host) { a, s -> s.transferMigrationReview != null && awakeFlag(a) } }
        compose.onNodeWithText("Keep Watch v1").performScrollTo().performClick()
        compose.waitForIdle() // Apply the window effect before polling its Android flag.
        await { state(host) { a, s -> s.transferMigrationReview == null && s.activeVault != null && !awakeFlag(a) } }
        host.onActivity { a ->
            val s = requireNotNull(a.currentSession)
            a.userAction(s, s.uiToken()) { checkNotNull(s.requestTransferMigration()) }
        }
        compose.waitForIdle()
        await { state(host) { a, s -> s.transferMigrationReview != null && awakeFlag(a) } }
        host.onActivity { a -> a.monotonicOffset += 901_000; assertFalse(a.checkSessionDeadline()) }
        await { state(host) { a, s -> s.activeVault == null && s.transferMigrationReview == null && !awakeFlag(a) } }
    }

    @Test fun busyUnlockAnimatesAndLockReleasesScreenBeforeIoReturns() = withVault { host, _ ->
        val entered = CountDownLatch(1)
        val release = CountDownLatch(1)
        host.onActivity { a ->
            a.beforeIo = { name -> if (name == "unlock") { entered.countDown(); check(release.await(60, TimeUnit.SECONDS)) } }
            val s = requireNotNull(a.currentSession)
            a.userAction(s, s.uiToken()) { s.passwordInput = PASSWORD; s.unlock() }
        }
        try {
            assertTrue(entered.await(10, TimeUnit.SECONDS))
            compose.onNodeWithText("Unlocking vault…").assertIsDisplayed()
            compose.onNode(SemanticsMatcher.keyIsDefined(SemanticsProperties.ProgressBarRangeInfo)).assertIsDisplayed()
            await { state(host) { a, _ -> awakeFlag(a) } }
            compose.onNodeWithText("Lock Vault").performScrollTo().performClick()
            await { state(host) { a, s -> !awakeFlag(a) && s.visibleOperation == null && s.activeVault == null } }
        } finally {
            release.countDown()
            host.onActivity { it.beforeIo = {} }
        }
        await { state(host) { _, s -> !s.operationPending && s.activeVault == null } }
    }

    @Test fun idleReceiverRetainsAcrossSimulatedScreenOffButExpiresAndLocksOnDeparture() = withVault { host, _ ->
        host.onActivity { a -> a.secureLockOverride = true; a.authenticationLockedOverride = false; a.interactiveOverride = true }
        unlock(host)
        lateinit var old: Any
        host.onActivity { a -> old = requireNotNull(a.currentSession).uiToken(); a.interactiveOverride = false }
        host.moveToState(Lifecycle.State.CREATED)
        assertTrue(state(host) { a, s -> s.activeVault != null && !a.codesActive && !s.acceptsUiToken(old) && !awakeFlag(a) })
        host.onActivity { a -> a.monotonicOffset += 61_000; a.interactiveOverride = true }
        host.moveToState(Lifecycle.State.RESUMED)
        await { state(host) { a, s -> a.codesActive && s.activeVault != null } }
        host.onActivity { a -> a.monotonicOffset += 900_000; a.checkSessionDeadline() }
        await { state(host) { _, s -> !s.operationPending && s.activeVault == null } }
        unlock(host)
        host.onActivity { it.interactiveOverride = false }
        host.moveToState(Lifecycle.State.CREATED)
        host.onActivity { a -> a.monotonicOffset += 900_000; a.clockChangedForTest() }
        await { state(host) { _, s -> s.activeVault == null } } // Expire while still dark, not only on wake.
        host.onActivity { it.interactiveOverride = true }
        host.moveToState(Lifecycle.State.RESUMED)
        await { state(host) { _, s -> !s.operationPending } }
        unlock(host)
        host.moveToState(Lifecycle.State.CREATED) // Interactive true: real app departure must lock.
        assertTrue(state(host) { _, s -> s.activeVault == null })
        host.moveToState(Lifecycle.State.RESUMED)
        await { state(host) { _, s -> !s.operationPending } }
        unlock(host)
        host.onActivity { it.interactiveOverride = false }
        host.moveToState(Lifecycle.State.CREATED)
        assertTrue(state(host) { _, s -> s.activeVault != null })
        host.onActivity { a -> a.authenticationLockedOverride = true; a.interactiveOverride = true }
        host.moveToState(Lifecycle.State.RESUMED)
        await { state(host) { _, s -> s.activeVault == null } }
    }

    @Test fun activeReceiveKeepsPhysicalDisplayOnAndEndingDoesNotRenewIdleDeadline() = withVault { host, _ ->
        unlock(host)
        host.onActivity { a ->
            a.transferPermission = true
            a.receiveFactory = { s, scope, _, _ ->
                val lease = requireNotNull(VaultTransferOwner.reserve(s, scope, a::checkSessionDeadline))
                object : ManualReceiveAttempt {
                    override val task = Job()
                    override var phase = VaultReceiveController.Phase.WIFI
                    override val pairingCode: CharArray? = null
                    override val owner: VaultTransferOwner? = null
                    override fun hideCode() {}
                    override fun stop() { phase = VaultReceiveController.Phase.CLOSED; lease.transportClosed(); task.complete() }
                }
            }
            val s = requireNotNull(a.currentSession)
            a.userAction(s, s.uiToken()) {
                val receive = requireNotNull(a.currentReceive)
                check(receive.open())
                check(receive.connect(receive.ticket, TransferSocketEndpoint.parse("192.0.2.1", 54321)) == ManualReceiveSession.Start.STARTED)
            }
        }
        compose.waitForIdle() // EmptyComposeRule advances frames only when synchronization is requested.
        await { state(host) { a, _ -> awakeFlag(a) } }
        Thread.sleep(45_000) // Actual wall time; do not simulate Android's display timeout.
        assertTrue(state(host) { a, s -> a.codesActive && s.activeVault != null && awakeFlag(a) })
        host.onActivity { a ->
            a.monotonicOffset += 901_000
            assertTrue(a.checkSessionDeadline()) // Active transfer uses its own fixed protocol deadlines.
            a.currentReceive?.close()
            assertFalse(a.checkSessionDeadline()) // No network-based renewal of local inactivity.
        }
        await { state(host) { a, s -> s.activeVault == null && !awakeFlag(a) } }
    }

    companion object { private const val PASSWORD = "Synthetic-Experience-42!" }
}
