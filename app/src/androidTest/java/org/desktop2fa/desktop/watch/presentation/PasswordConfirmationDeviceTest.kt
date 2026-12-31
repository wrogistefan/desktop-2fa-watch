package org.desktop2fa.desktop.watch.presentation

import android.content.Intent
import android.os.ParcelFileDescriptor
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createEmptyComposeRule
import androidx.test.core.app.ActivityScenario
import androidx.test.platform.app.InstrumentationRegistry
import org.desktop2fa.desktop.watch.testing.SyntheticMainActivity
import org.desktop2fa.desktop.watch.testing.SyntheticWatchContext
import org.desktop2fa.desktop.watch.vault.VaultSecurityManager
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import java.io.File

/** Production setup UI, isolated empty synthetic storage; no transfer or user's vault access. */
class PasswordConfirmationDeviceTest {
    @get:Rule val compose = createEmptyComposeRule()

    @Test fun confirmationBlocksTypoAndMatchingPasswordUnlocksAfterLock() {
        compose.mainClock.autoAdvance = true
        val app = InstrumentationRegistry.getInstrumentation().targetContext
        val directory = File(app.cacheDir, "synthetic-restart-${System.nanoTime()}").apply { check(mkdirs()) }
        val file = File(directory, "vault.d2fa")
        val isolated = SyntheticWatchContext(app, directory)
        val password = "Synthetic-Confirmation-42!"
        var host: ActivityScenario<SyntheticMainActivity>? = null
        try {
            ParcelFileDescriptor.AutoCloseInputStream(
                InstrumentationRegistry.getInstrumentation().uiAutomation.executeShellCommand("input keyevent 224")
            ).use { it.readBytes() }
            val active = ActivityScenario.launch<SyntheticMainActivity>(Intent(app, SyntheticMainActivity::class.java)
                .putExtra("syntheticDirectory", directory.name).putExtra("syntheticKeepScreenOn", true))
            host = active
            fun waitFor(screen: Screen) {
                compose.waitUntil(90_000) {
                    var ready = false
                    active.onActivity { ready = it.currentSession?.let { s -> !s.operationPending && s.currentScreen == screen } == true }
                    ready
                }
            }
            waitFor(Screen.SETUP)
            compose.onNodeWithText("Master Password").performScrollTo().performTextInput(password)
            compose.onNodeWithText("Master Password").performImeAction()
            assertFalse(file.exists()) // First field's Next is not creation consent.
            compose.onNodeWithText("Confirm Password").performScrollTo().performTextInput("Synthetic-Typo-42!")
            compose.onNodeWithText("Confirm Password").performImeAction()
            compose.onNodeWithText("Passwords do not match. Enter the same password in both fields.")
                .performScrollTo().assertIsDisplayed()
            assertFalse(file.exists())
            compose.onNodeWithText("Confirm Password").performScrollTo().performTextReplacement(password)
            compose.onNodeWithText("Confirm Password").performImeAction()
            waitFor(Screen.MAIN)
            assertTrue(file.exists())
            active.onActivity { activity ->
                val session = requireNotNull(activity.currentSession)
                assertTrue(session.passwordInput.isEmpty())
                assertTrue(session.passwordConfirmationInput.isEmpty())
                session.lock()
            }
            waitFor(Screen.UNLOCK)
            compose.onNodeWithText("Password", substring = false).performScrollTo().performTextInput(password)
            compose.onNodeWithText("Password", substring = false).performImeAction()
            waitFor(Screen.MAIN)
        } finally {
            host?.close()
            check(VaultSecurityManager.clearPassword(isolated))
            directory.walkBottomUp().forEach { check(it.delete()) }
        }
    }
}
