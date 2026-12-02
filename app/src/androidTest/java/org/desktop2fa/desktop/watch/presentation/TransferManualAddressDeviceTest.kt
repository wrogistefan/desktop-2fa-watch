package org.desktop2fa.desktop.watch.presentation

import android.os.ParcelFileDescriptor
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.test.platform.app.InstrumentationRegistry
import org.desktop2fa.desktop.watch.transfer.TransferSocketEndpoint
import org.junit.Assert.*
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import java.util.concurrent.atomic.AtomicInteger
import java.util.concurrent.atomic.AtomicReference

/** Synthetic UI only: callback targets are never connected and no vault/native provider is opened. */
class TransferManualAddressDeviceTest {
    @get:Rule val compose = createAndroidComposeRule<ComponentActivity>()
    private val connections = AtomicInteger()
    private val cancellations = AtomicInteger()
    private val locks = AtomicInteger()
    private val selected = AtomicReference<TransferSocketEndpoint?>()
    private val busy = mutableStateOf(false)
    private val allowed = mutableStateOf(true)

    @Before fun render() {
        val descriptor = checkNotNull(InstrumentationRegistry.getInstrumentation().uiAutomation
            .executeShellCommand("input keyevent 224")) { "Could not wake synthetic manual-address host" }
        ParcelFileDescriptor.AutoCloseInputStream(descriptor).use { it.readBytes() }
        compose.runOnUiThread { compose.activity.window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON) }
        compose.setContent {
            TransferManualAddressScreen(
                act = { action -> if (allowed.value) action() },
                onConnect = { selected.set(it); connections.incrementAndGet() },
                onCancel = { cancellations.incrementAndGet() },
                onLock = { locks.incrementAndGet() },
                busy = busy.value,
            )
        }
    }

    private fun portStep() {
        compose.onNode(hasSetTextAction()).performTextInput("192.0.2.1")
        compose.onNode(hasSetTextAction()).performImeAction()
        compose.onNodeWithText("Desktop port").assertExists()
    }
    private fun validTarget() { portStep(); compose.onNode(hasSetTextAction()).performTextInput("54321") }

    @Test fun imeNextChangesFieldAndDoneNeverConnectsButExplicitTapDoes() {
        validTarget()
        compose.onNode(hasSetTextAction()).performImeAction()
        assertEquals(0, connections.get())
        compose.onNodeWithText("192.0.2.1:54321").performScrollTo().assertIsDisplayed()
        compose.onNodeWithText("Connect", substring = false).performScrollTo().assertIsEnabled().performClick()
        assertEquals(1, connections.get())
        assertEquals("192.0.2.1", selected.get()?.address?.address?.hostAddress)
        assertEquals(54321, selected.get()?.address?.port)
    }

    @Test fun invalidAddressAndPortCannotSubmitAndOverlongPasteDoesNotBecomeAnotherPort() {
        compose.onNode(hasSetTextAction()).performTextInput("example.test")
        compose.onNode(hasSetTextAction()).performImeAction()
        compose.onNodeWithText(TransferManualAddressState.ADDRESS_ERROR).performScrollTo().assertIsDisplayed()
        compose.onNode(hasSetTextAction()).performTextReplacement("192.0.2.1")
        compose.onNode(hasSetTextAction()).performImeAction()
        compose.onNode(hasSetTextAction()).performTextInput("65536")
        compose.onNodeWithText("Connect", substring = false).performScrollTo().assertIsNotEnabled()
        compose.onNode(hasSetTextAction()).performTextReplacement("54321")
        compose.onNodeWithText("Connect", substring = false).performScrollTo().assertIsEnabled()
        compose.onNode(hasSetTextAction()).performTextReplacement("543210")
        compose.onNodeWithText("Connect", substring = false).performScrollTo().assertIsNotEnabled()
        assertEquals(0, connections.get())
    }

    @Test fun backReturnsToAddressBeforeCancellingAndLockIsSeparate() {
        portStep()
        compose.runOnUiThread { compose.activity.onBackPressedDispatcher.onBackPressed() }
        compose.onNodeWithText("Desktop IPv4").assertExists()
        assertEquals(0, cancellations.get())
        compose.runOnUiThread { compose.activity.onBackPressedDispatcher.onBackPressed() }
        assertEquals(1, cancellations.get())
        compose.onNodeWithText("Lock Vault").performScrollTo().performClick()
        assertEquals(1, locks.get())
        assertEquals(0, connections.get())
    }

    @Test fun busyDisablesSubmissionWhileCancelAndLockStayAvailable() {
        validTarget()
        compose.runOnIdle { busy.value = true }
        compose.onNodeWithText("Connect", substring = false).performScrollTo().assertIsNotEnabled()
        compose.onNodeWithText("Edit address").performScrollTo().assertIsNotEnabled()
        compose.onNodeWithText("Cancel transfer").performScrollTo().assertIsEnabled().performClick()
        compose.onNodeWithText("Lock Vault").performScrollTo().assertIsEnabled().performClick()
        assertEquals(1, cancellations.get()); assertEquals(1, locks.get()); assertEquals(0, connections.get())
    }

    @Test fun rejectedLocalAuthorityPreventsTheConnectCallback() {
        validTarget()
        compose.runOnIdle { allowed.value = false }
        compose.onNodeWithText("Connect", substring = false).performScrollTo().assertIsEnabled().performClick()
        assertEquals(0, connections.get())
    }
}
