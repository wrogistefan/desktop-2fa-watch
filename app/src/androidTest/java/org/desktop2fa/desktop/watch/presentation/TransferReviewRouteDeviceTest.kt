package org.desktop2fa.desktop.watch.presentation

import android.content.Intent
import android.os.ParcelFileDescriptor
import android.os.PowerManager
import android.os.SystemClock
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createEmptyComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.Lifecycle
import androidx.test.core.app.ActivityScenario
import androidx.test.platform.app.InstrumentationRegistry
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import org.desktop2fa.desktop.watch.model.VaultData
import org.desktop2fa.desktop.watch.testing.SyntheticMainActivity
import org.desktop2fa.desktop.watch.testing.SyntheticWatchContext
import org.desktop2fa.desktop.watch.transfer.TransferProtocol
import org.desktop2fa.desktop.watch.transfer.TransferAdditionCandidate
import org.desktop2fa.desktop.watch.transfer.TransferPeerMessage
import org.desktop2fa.desktop.watch.vault.Vault
import org.desktop2fa.desktop.watch.vault.VaultSecurityManager
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import java.io.File

/** Actual MainActivity route with synthetic v2 storage and a local protocol peer; no network/JNI. */
class TransferReviewRouteDeviceTest {
    @get:Rule val compose = createEmptyComposeRule()

    private enum class Action { APPROVE, CANCEL, BACK, LOCK, SCREEN_OFF }
    @Test fun reviewedOwnerIsRoutedAndOnlyLocalApprovalPublishes() = exercise(Action.APPROVE)
    @Test fun cancelDiscardsReviewWithoutChangingVault() = exercise(Action.CANCEL)
    @Test fun systemBackDiscardsReviewWithoutChangingVault() = exercise(Action.BACK)
    @Test fun lockDropsReviewAndCannotPublishLater() = exercise(Action.LOCK)
    @Test fun screenOffDropsReviewAndWakeDoesNotRestoreApproval() = exercise(Action.SCREEN_OFF)

    private fun keyEvent(code: Int) {
        require(code in setOf(4, 223, 224))
        val descriptor = checkNotNull(
            InstrumentationRegistry.getInstrumentation().uiAutomation.executeShellCommand("input keyevent $code")
        ) { "Could not start synthetic host key event" }
        ParcelFileDescriptor.AutoCloseInputStream(descriptor).use { it.readBytes() }
        if (code == 224) {
            val power = InstrumentationRegistry.getInstrumentation().targetContext.getSystemService(PowerManager::class.java)
            val deadline = SystemClock.elapsedRealtime() + 5_000
            while (!power.isInteractive && SystemClock.elapsedRealtime() < deadline) Thread.sleep(50)
            assertTrue("Synthetic host display awake before launch/resume", power.isInteractive)
        }
    }

    private fun exercise(action: Action) {
        val app = InstrumentationRegistry.getInstrumentation().targetContext
        val directory = File(app.cacheDir, "synthetic-restart-${java.lang.Long.toUnsignedString(System.nanoTime())}")
        check(directory.mkdir())
        val isolated = SyntheticWatchContext(app, directory)
        check(isolated.noBackupFilesDir.mkdirs())
        val main = File(directory, "vault.d2fa")
        val password = "Synthetic-Route-42!"
        Vault(VaultData(2)).saveNew(main, password)
        val original = main.readBytes()
        var host: ActivityScenario<SyntheticMainActivity>? = null
        var owner: VaultTransferOwner? = null
        var peerHeartbeat: Job? = null
        var peerOutput: Job? = null
        var passed = false
        try {
            // Fixture KDF work can outlast the Watch's display timeout between cases.
            // Wake immediately before launch; later screen-off remains an explicit test action.
            keyEvent(224)
            val active = ActivityScenario.launch<SyntheticMainActivity>(Intent(app, SyntheticMainActivity::class.java)
                .putExtra("syntheticDirectory", directory.name).putExtra("syntheticTransferUi", true)
                .putExtra("syntheticKeepScreenOn", true))
            host = active
            fun waitFor(label: String = "session", predicate: (VaultSession) -> Boolean) {
                // Screen-off cannot service Compose frames; poll lifecycle state independently.
                val deadline = SystemClock.elapsedRealtime() + 60_000
                var ready = false
                while (!ready && SystemClock.elapsedRealtime() < deadline) {
                    active.onActivity { ready = it.currentSession?.let(predicate) == true }
                    if (!ready) Thread.sleep(50)
                }
                var state = "session absent"
                if (!ready) active.onActivity { activity ->
                    activity.currentSession?.let {
                        state = "screen=${it.currentScreen}, busy=${it.operationPending}, phase=${owner?.phase}, " +
                            "uiOwner=${it.transferUiOwner != null}, unlocked=${it.activeVault != null}, error=${it.transferError}"
                    }
                }
                assertTrue("Synthetic review $label completed; $state", ready)
            }
            waitFor("unlock screen") { !it.operationPending && it.currentScreen == Screen.UNLOCK }
            active.onActivity { activity ->
                val session = requireNotNull(activity.currentSession)
                activity.userAction(session, session.uiToken()) { session.passwordInput = password; session.unlock() }
            }
            waitFor("unlocked main") { !it.operationPending && it.currentScreen == Screen.MAIN }
            active.onActivity { activity ->
                val session = requireNotNull(activity.currentSession)
                activity.userAction(session, session.uiToken()) {
                    val live = requireNotNull(VaultTransferOwner.open(session, activity.lifecycleScope,
                        "a".repeat(32), SystemClock.elapsedRealtime() + 900_000,
                        SystemClock::elapsedRealtime, activity::checkSessionDeadline))
                    owner = live
                    live.authenticated()
                    live.receive("""{"v":1,"type":"READY","session_id":"${"a".repeat(32)}","max_accounts":50,"max_frame":262144}""".toByteArray())
                    // A real peer remains responsive during costly authenticated storage work.
                    // Preserve production frame/inactivity limits; networkAction never counts as local input.
                    val uiToken = session.uiToken()
                    peerOutput = activity.lifecycleScope.launch { while (live.nextOutput() != null) { /* Synthetic peer consumes frames. */ } }
                    peerHeartbeat = activity.lifecycleScope.launch {
                        while (isActive) {
                            delay(5_000)
                            if (!activity.networkAction(session, uiToken) { live.receive(TransferPeerMessage.Ping) }) break
                        }
                    }
                    live.receive("""{"v":1,"type":"OFFER","transfer_id":"${"1".repeat(32)}","accounts":[{"item_id":"${"2".repeat(32)}","kind":"totp","issuer":"Synthetic route","account":"test account","secret":"AA","algorithm":"SHA1","digits":6,"period":30}]}""".toByteArray())
                }
            }
            waitFor("review") { it.transferUiOwner?.phase == TransferProtocol.Phase.REVIEW }
            compose.onNodeWithText("Review transfer").assertIsDisplayed()
            compose.onNodeWithText("Synthetic route").performScrollTo().assertIsDisplayed()
            assertArrayEquals(original, main.readBytes())
            lateinit var reviewed: TransferAdditionCandidate
            active.onActivity { reviewed = requireNotNull(owner?.review) }
            when (action) {
                Action.APPROVE -> {
                    compose.onNodeWithText("Approve transfer").performScrollTo().performClick()
                    waitFor("saved") { !it.operationPending && it.transferUiOwner?.phase == TransferProtocol.Phase.SAVED }
                    active.onActivity { assertNull(it.currentSession?.transferUiOwner?.review) }
                    val stored = Vault.load(main, password).data
                    assertEquals(1, stored.entries.size)
                    assertEquals("Synthetic route", stored.entries.single().issuer)
                    assertEquals(1, stored.transferReceipts.size)
                }
                Action.CANCEL, Action.BACK -> {
                    if (action == Action.CANCEL) compose.onNodeWithText("Cancel transfer").performScrollTo().performClick()
                    else keyEvent(4)
                    waitFor { it.transferUiOwner?.review == null && !it.operationPending }
                    active.onActivity { activity ->
                        assertNotNull(activity.currentSession?.activeVault)
                        assertEquals(Screen.MAIN, activity.currentSession?.currentScreen)
                        owner?.approve(reviewed) // Queued old approval must not publish after Cancel/Back.
                    }
                    assertArrayEquals(original, main.readBytes())
                }
                Action.LOCK, Action.SCREEN_OFF -> {
                    if (action == Action.LOCK) compose.onNodeWithText("Lock Vault").performScrollTo().performClick()
                    else {
                        try {
                            keyEvent(223)
                            waitFor { it.activeVault == null && it.transferUiOwner == null && !it.operationPending }
                        } finally { keyEvent(224) }
                        active.moveToState(Lifecycle.State.RESUMED)
                    }
                    waitFor { it.activeVault == null && it.transferUiOwner == null && !it.operationPending }
                    active.onActivity { owner?.approve(reviewed) }
                    assertArrayEquals(original, main.readBytes())
                }
            }
            passed = true
        } finally {
            host?.onActivity { peerHeartbeat?.cancel(); peerOutput?.cancel(); owner?.transportClosed() }
            host?.close()
            if (passed) {
                check(VaultSecurityManager.clearPassword(isolated))
                directory.walkBottomUp().forEach { check(it.delete()) }
            }
        }
    }
}
