package org.desktop2fa.desktop.watch.presentation

import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import android.os.ParcelFileDescriptor
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.test.platform.app.InstrumentationRegistry
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import org.desktop2fa.desktop.watch.model.TotpEntry
import org.desktop2fa.desktop.watch.model.VaultData
import org.desktop2fa.desktop.watch.transfer.*
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import java.util.concurrent.atomic.AtomicInteger

/** Pure UI with synthetic metadata. No file, password, code generation, socket or native provider. */
class TransferReviewDeviceTest {
    @get:Rule val compose = createAndroidComposeRule<ComponentActivity>()
    @Before fun wakeSyntheticHost() {
        val descriptor = checkNotNull(
            InstrumentationRegistry.getInstrumentation().uiAutomation.executeShellCommand("input keyevent 224")
        ) { "Could not start synthetic host wake command" }
        ParcelFileDescriptor.AutoCloseInputStream(descriptor).use { it.readBytes() }
        compose.runOnUiThread { compose.activity.window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON) }
    }
    private fun candidate(onlySkipped: Boolean = false): TransferAdditionCandidate {
        val extra = if (onlySkipped) "" else """,{"item_id":"${"3".repeat(32)}","kind":"totp","issuer":"<b>synthetic</b>","account":"new Ω","secret":"AE","algorithm":"SHA256","digits":8,"period":45}"""
        val offer = TransferOffer.parse("""{"v":1,"type":"OFFER","transfer_id":"${"1".repeat(32)}","accounts":[
            {"item_id":"${"2".repeat(32)}","kind":"totp","issuer":"remote label","account":"remote account","secret":"AA","algorithm":"SHA1","digits":6,"period":30}$extra]}""".toByteArray())
        return (TransferPlanner.prepare(VaultData(2, mutableListOf(TotpEntry(issuer = "old name", secret = "AA"))), offer)
            as TransferPreparation.Review).candidate
    }
    @Test fun fullPlainNamesAndExactParametersAreVisibleButKeysAreAbsentAndOnlyTapApproves() {
        val approvals = AtomicInteger()
        compose.setContent { TransferReviewScreen(candidate(), { approvals.incrementAndGet() }, {}, {}) }
        compose.onNodeWithText("1 to add, 1 already present").assertIsDisplayed()
        compose.onNodeWithText("<b>synthetic</b>").performScrollTo().assertIsDisplayed()
        compose.onNodeWithText("new Ω").performScrollTo().assertIsDisplayed()
        compose.onNodeWithText("SHA256 · 8 digits · 45s").performScrollTo().assertIsDisplayed()
        compose.onNodeWithText("remote account").performScrollTo().assertIsDisplayed()
        compose.onAllNodesWithText("AA", substring = true).assertCountEquals(0)
        compose.onAllNodesWithText("AE", substring = true).assertCountEquals(0)
        assertEquals(0, approvals.get())
        compose.onNodeWithText("Approve transfer").performScrollTo().assertIsEnabled().performClick()
        assertEquals(1, approvals.get())
    }
    @Test fun aFullySkippedBatchStillRequiresExplicitWholeBatchApproval() {
        val approvals = AtomicInteger()
        compose.setContent { TransferReviewScreen(candidate(onlySkipped = true), { approvals.incrementAndGet() }, {}, {}) }
        compose.onNodeWithText("0 to add, 1 already present").assertIsDisplayed()
        compose.onNodeWithText("Already on this watch").performScrollTo().assertIsDisplayed()
        assertEquals(0, approvals.get())
        compose.onNodeWithText("Approve transfer").performScrollTo().assertIsEnabled().performClick()
        assertEquals(1, approvals.get())
    }
    @Test fun missingPreviewDisablesApprovalAndLeavesCancellationAvailable() {
        val approvals = AtomicInteger(); val cancellations = AtomicInteger()
        val incomplete = TransferAdditionCandidate(VaultData(2), emptyList(), candidate().receipt, emptyList())
        compose.setContent { TransferReviewScreen(incomplete, { approvals.incrementAndGet() }, { cancellations.incrementAndGet() }, {}) }
        compose.onNodeWithText("Approve transfer").performScrollTo().assertIsNotEnabled()
        compose.onNodeWithText("Cancel transfer").performScrollTo().performClick()
        assertEquals(0, approvals.get()); assertEquals(1, cancellations.get())
    }

    @Test fun lockDoesNotApproveTheBatch() {
        val approvals = AtomicInteger(); val locks = AtomicInteger()
        compose.setContent { TransferReviewScreen(candidate(), { approvals.incrementAndGet() }, {}, { locks.incrementAndGet() }) }
        compose.onNodeWithText("Lock Vault").performScrollTo().performClick()
        assertEquals(0, approvals.get()); assertEquals(1, locks.get())
    }
}
