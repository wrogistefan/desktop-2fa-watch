package org.desktop2fa.desktop.watch.presentation

import org.junit.Assert.*
import org.junit.Test

class SessionLockPolicyTest {
    @Test fun realLocalInputDuringTransferRenewsFromThatInputButEndingDoesNot() {
        var time = 0L
        val policy = SessionLockPolicy({ time }, 900_000)
        policy.start()
        time = 890_000
        assertTrue(policy.input(suspendInactivity = true)) // Actual on-watch approval/touch.
        time = 900_000
        assertFalse(policy.expired(suspendInactivity = true))
        assertEquals(890_000L, policy.remainingMillis())
        assertFalse(policy.expired()) // Termination resumes the same local-input deadline.
        time = 1_789_999
        assertFalse(policy.expired())
        assertEquals(1L, policy.remainingMillis())
        time++
        assertFalse(policy.input()) // Cannot revive it at the exact boundary.
    }
    @Test fun experimentalScreenOffRetainsOriginalFifteenMinuteDeadline() {
        var time = 0L
        val policy = SessionLockPolicy({ time }, 900_000)
        policy.start()
        time = 60_000
        policy.stop(retainDeadline = true)
        assertFalse(policy.input())
        time = 899_999
        policy.start()
        assertFalse(policy.expired())
        assertEquals(1L, policy.remainingMillis())
        time++
        assertFalse(policy.input()) // Wake/input at the deadline cannot revive the session.
    }

    @Test fun activeTransferSuspendsOnlyInactivityWithoutRenewingIt() {
        var time = 0L
        val policy = SessionLockPolicy({ time })
        policy.start()
        time = 90_000
        assertFalse(policy.expired(suspendInactivity = true))
        assertTrue(policy.expired()) // Terminal transfer does not grant another idle interval.
        time = 100_000
        policy.input()
        time--
        assertTrue(policy.expired(suspendInactivity = true)) // Rollback still fails closed.
    }
    @Test fun exactSixtySecondBoundaryExpiresBeforeInputCanExtendIt() {
        var time = 100L
        val policy = SessionLockPolicy({ time })
        policy.start()
        time += 59_999
        assertFalse(policy.expired())
        assertEquals(1L, policy.remainingMillis())
        time++
        assertFalse(policy.input())
        assertNull(policy.remainingMillis())
        assertFalse(policy.expired()) // One invalidation per expiration.
        assertTrue(policy.input()) // A new input may start a new closed-screen interaction.
        assertEquals(60_000L, policy.remainingMillis())
    }

    @Test fun deliveredEditsAndRotaryInputExtendTheDeadlineButPassiveChecksDoNot() {
        var time = 0L
        val policy = SessionLockPolicy({ time })
        policy.start()
        repeat(4) { time += 59_000; assertTrue(policy.input()) }
        time += 59_999
        repeat(10) { assertFalse(policy.expired()); assertEquals(1L, policy.remainingMillis()) }
        time++
        assertTrue(policy.expired())
    }

    @Test fun backgroundAndExplicitLockDisarmTimersWithoutRestoringOldDeadlines() {
        var time = 0L
        val policy = SessionLockPolicy({ time })
        policy.start(); policy.locked()
        assertNull(policy.remainingMillis())
        assertTrue(policy.input())
        policy.stop()
        time += 90_000
        assertFalse(policy.input())
        assertNull(policy.remainingMillis())
        policy.start()
        assertEquals(60_000L, policy.remainingMillis())
    }

    @Test fun resumeChecksElapsedTimeRatherThanStartingAFreshTimeout() {
        var time = 0L
        val policy = SessionLockPolicy({ time })
        policy.start()
        // Pause/focus loss, e.g. IME, does not call stop or start a new deadline.
        time = 60_000
        policy.start()
        assertTrue(policy.expired())
    }

    @Test fun monotonicRollbackFailsClosedAndWallClockIsNotAnInput() {
        var elapsed = 1_000L
        val policy = SessionLockPolicy({ elapsed })
        policy.start()
        elapsed--
        assertTrue(policy.expired())
    }
}
