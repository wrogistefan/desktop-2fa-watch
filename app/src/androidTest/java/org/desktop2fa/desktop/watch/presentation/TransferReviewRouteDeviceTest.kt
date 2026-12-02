package org.desktop2fa.desktop.watch.presentation

import android.content.Intent
import android.os.SystemClock
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createEmptyComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.lifecycle.lifecycleScope
import androidx.test.core.app.ActivityScenario
import androidx.test.platform.app.InstrumentationRegistry
import org.desktop2fa.desktop.watch.model.VaultData
import org.desktop2fa.desktop.watch.testing.SyntheticMainActivity
import org.desktop2fa.desktop.watch.testing.SyntheticWatchContext
import org.desktop2fa.desktop.watch.transfer.TransferProtocol
import org.desktop2fa.desktop.watch.vault.Vault
import org.desktop2fa.desktop.watch.vault.VaultSecurityManager
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import java.io.File

/** Actual MainActivity route with synthetic v2 storage and a local protocol peer; no network/JNI. */
class TransferReviewRouteDeviceTest {
    @get:Rule val compose = createEmptyComposeRule()

    @Test fun reviewedOwnerIsRoutedAndOnlyLocalApprovalPublishes() {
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
        var passed = false
        try {
            val active = ActivityScenario.launch<SyntheticMainActivity>(Intent(app, SyntheticMainActivity::class.java)
                .putExtra("syntheticDirectory", directory.name).putExtra("syntheticTransferUi", true)
                .putExtra("syntheticKeepScreenOn", true))
            host = active
            fun waitFor(predicate: (VaultSession) -> Boolean) {
                compose.waitUntil(60_000) {
                    var ready = false
                    active.onActivity { ready = it.currentSession?.let(predicate) == true }
                    ready
                }
            }
            waitFor { !it.operationPending && it.currentScreen == Screen.UNLOCK }
            active.onActivity { activity ->
                val session = requireNotNull(activity.currentSession)
                activity.userAction(session, session.uiToken()) { session.passwordInput = password; session.unlock() }
            }
            waitFor { !it.operationPending && it.currentScreen == Screen.MAIN }
            active.onActivity { activity ->
                val session = requireNotNull(activity.currentSession)
                activity.userAction(session, session.uiToken()) {
                    val live = requireNotNull(VaultTransferOwner.open(session, activity.lifecycleScope,
                        "a".repeat(32), SystemClock.elapsedRealtime() + 900_000,
                        SystemClock::elapsedRealtime, activity::checkSessionDeadline))
                    owner = live
                    live.authenticated()
                    live.receive("""{"v":1,"type":"READY","session_id":"${"a".repeat(32)}","max_accounts":50,"max_frame":262144}""".toByteArray())
                    live.receive("""{"v":1,"type":"OFFER","transfer_id":"${"1".repeat(32)}","accounts":[{"item_id":"${"2".repeat(32)}","kind":"totp","issuer":"Synthetic route","account":"test account","secret":"AA","algorithm":"SHA1","digits":6,"period":30}]}""".toByteArray())
                }
            }
            waitFor { it.transferUiOwner?.phase == TransferProtocol.Phase.REVIEW }
            compose.onNodeWithText("Review transfer").assertIsDisplayed()
            compose.onNodeWithText("Synthetic route").performScrollTo().assertIsDisplayed()
            assertArrayEquals(original, main.readBytes())
            compose.onNodeWithText("Approve transfer").performScrollTo().performClick()
            waitFor { !it.operationPending && it.transferUiOwner?.phase == TransferProtocol.Phase.SAVED }
            active.onActivity { assertNull(it.currentSession?.transferUiOwner?.review) }
            val stored = Vault.load(main, password).data
            assertEquals(1, stored.entries.size)
            assertEquals("Synthetic route", stored.entries.single().issuer)
            passed = true
        } finally {
            host?.onActivity { owner?.transportClosed() }
            host?.close()
            if (passed) {
                check(VaultSecurityManager.clearPassword(isolated))
                directory.walkBottomUp().forEach { check(it.delete()) }
            }
        }
    }
}
