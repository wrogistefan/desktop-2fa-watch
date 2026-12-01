package org.desktop2fa.desktop.watch.transfer

import org.junit.Assert.*
import org.junit.Test
import java.security.SecureRandom

class TransferPairingScreenTest {
    private class SyntheticRandom : SecureRandom() {
        var index = 0
        override fun nextInt(bound: Int): Int { assertEquals(10, bound); return index++ % 10 }
    }
    private fun rejected(block: () -> Unit) {
        try { block(); fail("Synthetic pairing unexpectedly accepted") }
        catch (failure: TransferPairingFailure) {
            assertEquals("Transfer pairing unavailable", failure.message); assertNull(failure.cause)
        }
    }
    @Test fun leadingZerosGroupingOwnedCopiesAndRedaction() {
        val screen = TransferPairingScreen({ 100 }, random = SyntheticRandom())
        val code = screen.issue()
        assertArrayEquals("0123 4567".toCharArray(), code.display())
        assertEquals("PairingCode(redacted)", code.toString())
        val display = code.display(); display.fill('x')
        val bytes = code.takeForPake(); assertArrayEquals("01234567".toByteArray(), bytes)
        bytes.fill(0); assertArrayEquals("0123 4567".toCharArray(), code.display())
        assertEquals(1, screen.usedAttempts)
        code.destroy(); rejected { code.display() }; rejected { code.takeForPake() }
    }
    @Test fun threeNativeAttemptsCannotBeRefundedOrRepeated() {
        val screen = TransferPairingScreen({ 100 }, random = SyntheticRandom())
        repeat(3) { index ->
            val code = screen.issue(); code.takeForPake().fill(0)
            rejected { code.takeForPake() }
            code.destroy(); assertEquals(index + 1, screen.usedAttempts)
        }
        rejected { screen.issue() }
    }
    @Test fun challengeCannotReplaceActiveCodeAndPrePakeFailureDoesNotConsumeBudget() {
        val screen = TransferPairingScreen({ 100 }, random = SyntheticRandom())
        val first = screen.issue(); rejected { screen.issue() }; assertEquals(0, screen.usedAttempts)
        first.destroy(); val next = screen.issue()
        first.destroy(); next.takeForPake().fill(0); assertEquals(1, screen.usedAttempts)
    }
    @Test fun fixedExpirationCannotBeExtendedByDisplayOrPake() {
        var time = 10L
        val screen = TransferPairingScreen({ time }, random = SyntheticRandom())
        val code = screen.issue(); assertEquals(180_010L, code.deadline)
        time = 180_009; code.display().fill('x'); code.takeForPake().fill(0)
        time++; rejected { code.display() }; assertEquals(1, screen.usedAttempts)
        val next = screen.issue(); assertEquals(time, next.displayedAt)
        code.destroy(); next.display().fill('x')
    }
    @Test fun restoredNonsecretCountCannotResetBudgetAndCloseIsFinal() {
        val screen = TransferPairingScreen({ 100 }, 2, SyntheticRandom())
        val code = screen.issue(); code.takeForPake().fill(0); screen.close()
        rejected { code.display() }; rejected { screen.issue() }
        val recreated = TransferPairingScreen({ 100 }, screen.usedAttempts, SyntheticRandom())
        rejected { recreated.issue() }
    }
    @Test fun reversedClockAndOverflowFailClosed() {
        var time = 100L
        val screen = TransferPairingScreen({ time }, random = SyntheticRandom())
        val code = screen.issue(); time = 99; rejected { code.takeForPake() }
        time = -1; rejected { screen.issue() }
        time = Long.MAX_VALUE; rejected { screen.issue() }
    }
    @Test fun rngFailureDoesNotPublishCodeOrFallBackToAnotherGenerator() {
        var fail = true
        val random = object : SecureRandom() {
            override fun nextInt(bound: Int): Int {
                if (fail) throw IllegalStateException("Synthetic RNG failure")
                return 0
            }
        }
        val screen = TransferPairingScreen({ 100 }, random = random)
        rejected { screen.issue() }; assertEquals(0, screen.usedAttempts)
        fail = false
        val code = screen.issue(); assertArrayEquals("0000 0000".toCharArray(), code.display())
        screen.close()
    }
}
