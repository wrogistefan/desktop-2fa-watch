package org.desktop2fa.desktop.watch.presentation

import kotlinx.coroutines.*
import org.desktop2fa.desktop.watch.model.VaultData
import org.desktop2fa.desktop.watch.transfer.*
import org.desktop2fa.desktop.watch.vault.Vault
import org.junit.Assert.*
import org.junit.Test
import java.io.File
import java.util.concurrent.Executors

class ManualReceiveSessionTest {
    private val endpoint = TransferSocketEndpoint.parse("192.0.2.1", 54321)
    private class Storage : VaultSessionStorage(File("synthetic-manual-unused-${System.nanoTime()}.d2fa"), { true }) {
        var version = 2
        override fun unlock(password: String) = Vault(VaultData(version))
    }
    private class Attempt(private val lease: VaultTransferOwner.Reservation) : ManualReceiveAttempt {
        override val task = Job()
        override var phase = VaultReceiveController.Phase.PAIRING
        override var pairingCode: CharArray? = "1234 5678".toCharArray()
        override val owner: VaultTransferOwner? = null
        var stops = 0
        var stopThread: Thread? = null
        override fun hideCode() { pairingCode?.fill('\u0000'); pairingCode = null }
        override fun stop() { stops++; stopThread = Thread.currentThread(); hideCode(); phase = VaultReceiveController.Phase.CLOSED; lease.close() }
        fun finish() { stop(); lease.transportClosed(); task.complete() }
    }
    private class Fixture(workerParent: Boolean = false) : AutoCloseable {
        val ui = Executors.newSingleThreadExecutor().asCoroutineDispatcher()
        val io = Executors.newSingleThreadExecutor().asCoroutineDispatcher()
        val job = SupervisorJob(); val scope = CoroutineScope(job + ui)
        val storage = Storage(); val session = VaultSession(scope, storage, io)
        val cleanup = TransferCleanupOwner(scope, io)
        var permission = true; var live = true; var reject = false; var creates = 0
        val attempts = mutableListOf<Attempt>()
        val receive = ManualReceiveSession(session, if (workerParent) CoroutineScope(job + io) else scope, { 0L }, {
            if (!live) session.lock()
            live
        }, { permission }, cleanup, ui = ui) { _, pairing ->
            creates++
            if (reject) null else {
                val lease = VaultTransferOwner.reserve(session, scope) { live }
                lease?.let {
                    // Same ordering as the controller: reserve before issuing/consuming a code.
                    val code = pairing.issue()
                    code.takeForPake().fill(0); code.destroy()
                    Attempt(it).also(attempts::add)
                }
            }
        }
        fun <T> ui(action: () -> T): T = runBlocking { withContext(ui) { action() } }
        fun await(condition: () -> Boolean) = runBlocking { withTimeout(5_000) { while (!ui(condition)) delay(1) } }
        fun unlock() {
            ui { session.passwordInput = "Synthetic-Manual-42!"; session.unlock() }
            await { !session.operationPending }
        }
        fun open(): Any { unlock(); return ui { assertTrue(receive.open()); requireNotNull(receive.ticket) } }
        override fun close() {
            ui { receive.dispose(); attempts.forEach { it.finish() }; session.dispose() }
            runBlocking { job.cancelAndJoin() }; io.close(); ui.close()
        }
    }

    @Test fun awakeRequestEndsWithClosedAttemptOrLocalScreen() = Fixture().use { f ->
        val ticket = f.open()
        f.ui {
            assertTrue(f.receive.keepsScreenAwake)
            assertFalse(f.receive.hasActiveAttempt)
            f.receive.connect(ticket, endpoint)
            assertTrue(f.receive.hasActiveAttempt)
            assertTrue(f.receive.keepsScreenAwake)
            f.attempts.single().finish()
            assertFalse(f.receive.hasActiveAttempt)
            assertFalse(f.receive.keepsScreenAwake)
            f.receive.close()
            assertFalse(f.receive.keepsScreenAwake)
        }
    }

    @Test fun permissionGrantAloneDoesNotReserveIssueCodeOrStart() = Fixture().use { f ->
        val ticket = f.open()
        f.ui {
            f.permission = false
            assertEquals(ManualReceiveSession.Start.PERMISSION_REQUIRED, f.receive.connect(ticket, endpoint))
            assertEquals(0, f.creates); assertEquals(3, f.receive.remainingAttempts)
            val probe = requireNotNull(VaultTransferOwner.reserve(f.session, f.scope) { true })
            probe.transportClosed()
            f.permission = true // Framework callback has no connect continuation.
            assertNull(f.receive.attempt); assertEquals(0, f.creates)
            assertEquals(ManualReceiveSession.Start.STARTED, f.receive.connect(ticket, endpoint))
            assertEquals(1, f.creates); assertEquals(2, f.receive.remainingAttempts)
        }
    }
    @Test fun repeatedAndQueuedFormCallbacksCannotStartOrControlTheAttemptView() = Fixture().use { f ->
        val form = f.open()
        f.ui {
            assertEquals(ManualReceiveSession.Start.STARTED, f.receive.connect(form, endpoint))
            assertFalse(f.receive.isCurrent(form))
            assertEquals(ManualReceiveSession.Start.UNAVAILABLE, f.receive.connect(form, endpoint))
            assertEquals(ManualReceiveSession.Start.UNAVAILABLE, f.receive.connect(f.receive.ticket, endpoint))
            assertFalse(f.receive.retry(form)); assertEquals(1, f.creates)
        }
    }
    @Test fun lockInvalidatesScreenWipesDisplayAndRejectsLateConnectAfterUnlock() = Fixture().use { f ->
        val old = f.open()
        f.ui { f.receive.connect(old, endpoint) }
        val display = f.ui { requireNotNull(f.attempts.single().pairingCode) }
        f.ui { f.session.lock() }
        f.await { f.receive.attempt == null }
        assertTrue(display.all { it == '\u0000' })
        f.ui { assertFalse(f.receive.isCurrent()); f.attempts.single().finish() }
        val fresh = f.open()
        f.ui {
            assertEquals(ManualReceiveSession.Start.UNAVAILABLE, f.receive.connect(old, endpoint))
            assertEquals(ManualReceiveSession.Start.STARTED, f.receive.connect(fresh, endpoint))
        }
    }
    @Test fun closeCannotReleaseTheRootLeaseUntilTheOldAttemptJoins() = Fixture().use { f ->
        val first = f.open()
        f.ui { f.receive.connect(first, endpoint); f.receive.close(); assertTrue(f.receive.open()) }
        f.ui {
            val fresh = f.receive.ticket
            assertEquals(ManualReceiveSession.Start.UNAVAILABLE, f.receive.connect(fresh, endpoint))
            assertEquals(1, f.attempts.size)
            f.attempts.first().finish()
            assertEquals(ManualReceiveSession.Start.STARTED, f.receive.connect(fresh, endpoint))
            assertEquals(2, f.attempts.size)
        }
    }
    @Test fun explicitRetryRequiresJoinedWorkAndPreservesThreeAttemptBudget() = Fixture().use { f ->
        f.open()
        repeat(3) { index ->
            val form = f.ui { f.receive.ticket }
            f.ui { assertEquals(ManualReceiveSession.Start.STARTED, f.receive.connect(form, endpoint)) }
            val view = f.ui { f.receive.ticket }
            f.ui { assertFalse(f.receive.retry(view)); f.attempts.last().finish() }
            f.await { f.receive.attemptJoined }
            f.ui {
                assertEquals(2 - index, f.receive.remainingAttempts)
                assertEquals(index < 2, f.receive.retry(view))
                if (index < 2) assertFalse(f.receive.isCurrent(view))
            }
        }
        assertEquals(3, f.ui { f.creates })
    }
    @Test fun focusHidingDoesNotRefundCodeOrStartAnotherAttempt() = Fixture().use { f ->
        val form = f.open()
        f.ui {
            f.receive.connect(form, endpoint); f.receive.hideCode()
            assertNull(f.receive.attempt?.pairingCode)
            assertEquals(2, f.receive.remainingAttempts); assertEquals(1, f.creates)
        }
    }
    @Test fun expiredLocalAuthorityNeverCallsTheAttemptFactory() = Fixture().use { f ->
        val form = f.open()
        f.ui {
            f.live = false
            assertEquals(ManualReceiveSession.Start.UNAVAILABLE, f.receive.connect(form, endpoint))
            assertEquals(0, f.creates); assertNull(f.session.activeVault)
        }
    }
    @Test fun lockedV1AndDisposedSessionsCannotOpen() = Fixture().use { f ->
        f.ui { assertFalse(f.receive.open()) }
        f.storage.version = 1; f.unlock()
        f.ui { assertFalse(f.receive.open()); f.session.lock() }
        f.storage.version = 2; f.unlock()
        f.ui { assertTrue(f.receive.open()); f.receive.dispose(); assertFalse(f.receive.open()) }
    }
    @Test fun busyFactoryKeepsDraftAndBudgetWithoutLeakingTargetInNotice() = Fixture().use { f ->
        val form = f.open()
        f.ui {
            f.reject = true
            assertEquals(ManualReceiveSession.Start.UNAVAILABLE, f.receive.connect(form, endpoint))
            assertEquals(3, f.receive.remainingAttempts); assertTrue(f.receive.isCurrent(form))
            assertFalse(requireNotNull(f.receive.notice).contains("192.0.2.1"))
            f.reject = false
            assertEquals(ManualReceiveSession.Start.STARTED, f.receive.connect(form, endpoint))
        }
    }
    @Test fun cleanupPendingBlocksNewScreenAndAttempt() = Fixture().use { f ->
        f.unlock()
        val form = f.ui { assertTrue(f.receive.open()); f.receive.ticket }
        f.ui { f.cleanup.adopt(object : TransferCleanupResources {
            override fun requestStop() = Unit
            override suspend fun close() = false
        }) {} }
        f.await { f.cleanup.status.value == TransferCleanupOwner.Status.PENDING }
        f.ui {
            assertEquals(ManualReceiveSession.Start.UNAVAILABLE, f.receive.connect(form, endpoint))
            f.receive.close()
            assertFalse(f.receive.open()); assertEquals(0, f.creates)
        }
    }
    @Test fun workerParentCannotMoveSessionInvalidationOffTheExplicitUiDispatcher() = Fixture(true).use { f ->
        val form = f.open()
        val expected = f.ui { Thread.currentThread() }
        f.ui { f.receive.connect(form, endpoint); f.session.lock() }
        f.await { f.receive.attempt == null }
        assertSame(expected, f.ui { f.attempts.single().stopThread })
    }
    @Test fun canceledParentClosesTheViewAndCannotStartAfterCancellation() = Fixture().use { f ->
        val form = f.open()
        f.ui { f.receive.connect(form, endpoint) }
        runBlocking { f.job.cancelAndJoin() }
        f.ui {
            assertFalse(f.receive.isCurrent()); assertNull(f.receive.attempt)
            assertEquals(ManualReceiveSession.Start.UNAVAILABLE, f.receive.connect(form, endpoint))
            assertFalse(f.receive.open())
        }
    }
}
