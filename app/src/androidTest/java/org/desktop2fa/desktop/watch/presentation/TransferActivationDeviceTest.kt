package org.desktop2fa.desktop.watch.presentation

import android.content.Intent
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createEmptyComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.test.core.app.ActivityScenario
import androidx.test.platform.app.InstrumentationRegistry
import org.desktop2fa.desktop.watch.testing.SyntheticMainActivity
import org.desktop2fa.desktop.watch.testing.SyntheticWatchContext
import org.desktop2fa.desktop.watch.vault.Vault
import org.desktop2fa.desktop.watch.vault.VaultSecurityManager
import org.desktop2fa.desktop.watch.vault.migrationArchive
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import java.io.File

/** Real screen/callbacks with a disposable empty vault. Never opens application filesDir storage. */
class TransferActivationDeviceTest {
    @get:Rule val compose = createEmptyComposeRule()

    @Test fun declineAndLockPreserveV1AndOnlyExplicitConfirmationMigratesWithoutReceiving() {
        val app = InstrumentationRegistry.getInstrumentation().targetContext
        val directory = File(app.cacheDir, "synthetic-restart-${java.lang.Long.toUnsignedString(System.nanoTime())}")
        check(directory.mkdir())
        val isolated = SyntheticWatchContext(app, directory)
        check(isolated.noBackupFilesDir.mkdirs())
        val main = File(directory, "vault.d2fa")
        val password = "Synthetic-Activation-42!"
        Vault.create().saveNew(main, password)
        val original = main.readBytes()
        var host: ActivityScenario<SyntheticMainActivity>? = null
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
            fun unlock() {
                waitFor { !it.operationPending && it.currentScreen == Screen.UNLOCK }
                active.onActivity { activity ->
                    val session = requireNotNull(activity.currentSession)
                    activity.userAction(session, session.uiToken()) { session.passwordInput = password; session.unlock() }
                }
                waitFor { !it.operationPending && it.currentScreen == Screen.MAIN }
            }
            fun openReview() {
                compose.onNodeWithText("Prepare transfer storage").performScrollTo().performClick()
                waitFor { it.transferMigrationReview != null }
            }
            unlock(); openReview()
            compose.onNodeWithText("Enable rewrites this Watch vault as v2. Older Watch and Desktop apps cannot open the new main file.")
                .performScrollTo().assertIsDisplayed()
            compose.onNodeWithText("The safety copy requires the original password. It is read-only recovery and lacks accounts added later.")
                .performScrollTo().assertIsDisplayed()
            compose.onNodeWithText("Keep Watch v1").performScrollTo().performClick()
            waitFor { it.transferMigrationReview == null }
            assertArrayEquals(original, main.readBytes())
            assertFalse(migrationArchive(isolated.noBackupFilesDir).exists())

            openReview()
            compose.onNodeWithText("Lock Vault").performScrollTo().performClick()
            waitFor { it.activeVault == null && it.transferMigrationReview == null }
            assertArrayEquals(original, main.readBytes())

            unlock(); openReview()
            compose.onNodeWithText("Enable Watch v2").performScrollTo().performClick()
            waitFor { !it.operationPending && it.activeVault?.data?.version == 2 }
            assertEquals(2, Vault.load(main, password).data.version)
            assertArrayEquals(original, migrationArchive(isolated.noBackupFilesDir).readBytes())
            active.onActivity { activity ->
                val session = requireNotNull(activity.currentSession)
                assertNull(session.transferMigrationReview)
                assertNull(session.transferReview)
                // Activation alone must not reserve a receive or start pairing/network work.
                val token = session.beginTransfer()
                assertNotNull(token); session.cancelTransfer(requireNotNull(token))
            }
            passed = true
        } finally {
            host?.close()
            if (passed) {
                check(VaultSecurityManager.clearPassword(isolated))
                // Only this test-created cache directory; failure preserves it for private diagnosis.
                directory.walkBottomUp().forEach { check(it.delete()) }
            }
        }
    }
}
