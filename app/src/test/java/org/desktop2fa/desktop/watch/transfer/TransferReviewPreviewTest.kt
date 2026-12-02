package org.desktop2fa.desktop.watch.transfer

import org.desktop2fa.desktop.watch.model.TotpEntry
import org.desktop2fa.desktop.watch.model.VaultData
import org.junit.Assert.*
import org.junit.Test

class TransferReviewPreviewTest {
    private fun offer() = TransferOffer.parse("""{"v":1,"type":"OFFER","transfer_id":"${"1".repeat(32)}","accounts":[
        {"item_id":"${"2".repeat(32)}","kind":"totp","issuer":"<b>synthetic</b>","account":"new Ω","secret":"AE","algorithm":"SHA256","digits":8,"period":45},
        {"item_id":"${"3".repeat(32)}","kind":"totp","issuer":"remote label","account":"remote account","secret":"AA","algorithm":"SHA1","digits":6,"period":30}]}""".toByteArray())
    @Test fun previewRetainsAllIncomingNamesParametersAndSkipDecisionsWithoutRenamingBaseline() {
        val old = TotpEntry(issuer = "old name", accountName = "old account", secret = "AA")
        val baseline = VaultData(2, mutableListOf(old))
        val candidate = (TransferPlanner.prepare(baseline, offer()) as TransferPreparation.Review).candidate
        val preview = candidate.reviewItems
        assertEquals(2, preview.size)
        assertEquals("<b>synthetic</b>", preview[0].issuer); assertEquals("new Ω", preview[0].account)
        assertEquals("SHA256", preview[0].algorithm); assertEquals(8, preview[0].digits); assertEquals(45, preview[0].period)
        assertTrue(preview[0].willAdd)
        assertEquals("remote label", preview[1].issuer); assertEquals("remote account", preview[1].account)
        assertFalse(preview[1].willAdd)
        assertEquals(old, candidate.vault().entries.first())
        assertEquals(listOf(old), baseline.entries)
        assertEquals("TransferReviewItem(redacted)", preview[0].toString())
    }
    @Test fun returnedPreviewListCannotMutateTheCandidateOrItsSaveBaseline() {
        val baseline = VaultData(2, mutableListOf(TotpEntry(issuer = "old", secret = "AA")))
        val candidate = (TransferPlanner.prepare(baseline, offer()) as TransferPreparation.Review).candidate
        (candidate.reviewItems as MutableList<TransferReviewItem>).clear()
        assertEquals(2, candidate.reviewItems.size)
        assertTrue(candidate.matches(baseline))
        assertEquals(1, candidate.receipt.addedItemIds.size); assertEquals(1, candidate.receipt.skippedItemIds.size)
    }
}
