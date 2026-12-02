package org.desktop2fa.desktop.watch.presentation

import android.content.Intent
import android.os.ParcelFileDescriptor
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createEmptyComposeRule
import androidx.test.core.app.ActivityScenario
import androidx.test.platform.app.InstrumentationRegistry
import kotlinx.coroutines.Job
import org.desktop2fa.desktop.watch.model.VaultData
import org.desktop2fa.desktop.watch.BuildConfig
import org.desktop2fa.desktop.watch.testing.SyntheticMainActivity
import org.desktop2fa.desktop.watch.testing.SyntheticWatchContext
import org.desktop2fa.desktop.watch.vault.Vault
import org.desktop2fa.desktop.watch.vault.VaultSecurityManager
import org.junit.Assert.*
import org.junit.Assume.assumeFalse
import org.junit.Rule
import org.junit.Test
import java.io.File

/** Real MainActivity route, disposable encrypted storage, synthetic permission/attempt ports; no socket/JNI. */
class ManualReceiveRouteDeviceTest {
    @get:Rule val compose = createEmptyComposeRule()
    private class Attempt(private val reservation: VaultTransferOwner.Reservation) : ManualReceiveAttempt {
        override val task = Job()
        override var phase = VaultReceiveController.Phase.PAIRING
        override var pairingCode: CharArray? = "1234 5678".toCharArray()
        override val owner: VaultTransferOwner? = null
        override fun hideCode() { pairingCode?.fill('\u0000'); pairingCode = null }
        override fun stop() { hideCode(); reservation.transportClosed(); phase = VaultReceiveController.Phase.CLOSED; task.complete() }
    }
    @Test fun permissionRequiresAnotherConnectAndLockClearsTheActualRoute() = exercise(true, false)
    @Test fun recreationCannotRestoreThePairingOrReceiveConsent() = exercise(true, true)
    @Test fun ordinaryAppHasNoReceiveEntry() {
        assumeFalse("Ordinary app boundary", BuildConfig.TRANSFER_RECEIVER_ENABLED)
        exercise(false, false)
    }

    private fun exercise(enabled: Boolean, recreate: Boolean) {
        val app = InstrumentationRegistry.getInstrumentation().targetContext
        val directory = File(app.cacheDir, "synthetic-restart-${java.lang.Long.toUnsignedString(System.nanoTime())}")
        check(directory.mkdir())
        val isolated = SyntheticWatchContext(app, directory)
        check(isolated.noBackupFilesDir.mkdirs())
        val file = File(directory, "vault.d2fa")
        val password = "Synthetic-Receive-42!"
        Vault(VaultData(2)).saveNew(file, password)
        val original = file.readBytes()
        var host: ActivityScenario<SyntheticMainActivity>? = null
        var attempt: Attempt? = null
        var starts = 0
        var passed = false
        try {
            val descriptor = checkNotNull(InstrumentationRegistry.getInstrumentation().uiAutomation.executeShellCommand("input keyevent 224"))
            ParcelFileDescriptor.AutoCloseInputStream(descriptor).use { it.readBytes() }
            val active = ActivityScenario.launch<SyntheticMainActivity>(Intent(app, SyntheticMainActivity::class.java)
                .putExtra("syntheticDirectory", directory.name).putExtra("syntheticTransferUi", enabled)
                .putExtra("syntheticKeepScreenOn", true))
            host = active
            fun waitFor(predicate: (SyntheticMainActivity) -> Boolean) {
                compose.waitUntil(60_000) { var ready = false; active.onActivity { ready = predicate(it) }; ready }
            }
            waitFor { it.currentSession?.let { s -> !s.operationPending && s.currentScreen == Screen.UNLOCK } == true }
            active.onActivity { activity ->
                activity.transferPermission = false
                activity.receiveFactory = { session, scope, _, pairing ->
                    starts++
                    val lease = requireNotNull(VaultTransferOwner.reserve(session, scope, activity::checkSessionDeadline))
                    val code = pairing.issue(); code.takeForPake().fill(0); code.destroy()
                    Attempt(lease).also { attempt = it }
                }
                val session = requireNotNull(activity.currentSession)
                activity.userAction(session, session.uiToken()) { session.passwordInput = password; session.unlock() }
            }
            waitFor { it.codesActive && it.currentSession?.let { s -> !s.operationPending && s.currentScreen == Screen.MAIN } == true }
            if (enabled) {
                compose.onNode(hasScrollToIndexAction()).performScrollToNode(hasText("Receive from Desktop"))
                compose.onNodeWithText("Receive from Desktop").performScrollTo().performClick()
                compose.onNode(hasSetTextAction()).performTextInput("192.0.2.1")
                compose.onNode(hasSetTextAction()).performImeAction()
                compose.onNode(hasSetTextAction()).performTextInput("54321")
                compose.onNode(hasSetTextAction()).performImeAction()
                waitFor { it.codesActive }
                compose.onNodeWithText("Connect", substring = false).performScrollTo().performClick()
                active.onActivity { assertEquals(1, it.permissionRequests); assertEquals(0, starts); it.transferPermission = true }
                assertEquals(0, starts) // Grant/result alone has no start continuation.
                compose.onNodeWithText("Connect", substring = false).performScrollTo().performClick()
                waitFor { it.currentReceive?.attempt != null }
                compose.onNodeWithText("1234 5678").performScrollTo().assertIsDisplayed()
                assertEquals(1, starts)
                if (recreate) active.recreate()
                else compose.onNodeWithText("Lock Vault").performScrollTo().performClick()
                waitFor { it.currentSession?.activeVault == null && it.currentReceive?.isCurrent() == false }
                compose.onAllNodesWithText("1234 5678").assertCountEquals(0)
            } else {
                // Materialize the empty-vault footer before asserting the entry is absent.
                compose.onNode(hasScrollToIndexAction()).performScrollToIndex(2)
                compose.onAllNodesWithText("Receive from Desktop").assertCountEquals(0)
                assertEquals(0, starts)
            }
            assertArrayEquals(original, file.readBytes())
            passed = true
        } finally {
            host?.onActivity { attempt?.stop(); it.currentReceive?.close() }
            host?.close()
            if (passed) {
                check(VaultSecurityManager.clearPassword(isolated))
                directory.walkBottomUp().forEach { check(it.delete()) }
            }
        }
    }
}
