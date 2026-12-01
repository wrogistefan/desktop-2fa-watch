package org.desktop2fa.desktop.watch.transfer

import kotlinx.coroutines.*
import kotlinx.coroutines.flow.first
import org.junit.Assert.*
import org.junit.Test
import java.util.concurrent.Executors
import java.util.concurrent.atomic.AtomicInteger
import kotlin.coroutines.CoroutineContext

class TransferCleanupOwnerTest {
    private class Fixture(workerOverride: CoroutineDispatcher? = null) {
        val ui = Executors.newSingleThreadExecutor { Thread(it, "synthetic-cleanup-ui") }.asCoroutineDispatcher()
        val worker = Executors.newSingleThreadExecutor { Thread(it, "synthetic-cleanup-worker") }.asCoroutineDispatcher()
        val scope = CoroutineScope(SupervisorJob() + ui)
        val owner = TransferCleanupOwner(scope, workerOverride ?: worker)
        suspend fun status(value: TransferCleanupOwner.Status) = withTimeout(3_000) { owner.status.first { it == value } }
        suspend fun finish() { scope.coroutineContext[Job]!!.cancelAndJoin(); ui.close(); worker.close() }
    }
    private open class Resources : TransferCleanupResources {
        val stops = AtomicInteger()
        val closes = AtomicInteger()
        override fun requestStop() {
            assertEquals("synthetic-cleanup-ui", Thread.currentThread().name.substringBefore(" @coroutine#"))
            stops.incrementAndGet()
        }
        override suspend fun close(): Boolean {
            assertEquals("synthetic-cleanup-worker", Thread.currentThread().name.substringBefore(" @coroutine#"))
            closes.incrementAndGet()
            return true
        }
    }
    private fun acknowledge(counter: AtomicInteger): () -> Unit = {
        assertEquals("synthetic-cleanup-ui", Thread.currentThread().name.substringBefore(" @coroutine#"))
        counter.incrementAndGet()
    }

    @Test fun failedCloseSurvivesScreenScopeAndReplacementCanRetrySameRecord() = runBlocking {
        val f = Fixture()
        try {
            val screen = CoroutineScope(SupervisorJob())
            val resources = object : Resources() {
                override suspend fun close(): Boolean { super.close(); return closes.get() > 1 }
            }
            val acknowledged = AtomicInteger()
            val ticket = withContext(f.ui) { f.owner.adopt(resources, acknowledge(acknowledged))!! }
            f.status(TransferCleanupOwner.Status.PENDING)
            screen.cancel()
            val replacement = Resources()
            withContext(f.ui) {
                assertNull(f.owner.adopt(replacement) { fail("Replacement was not acquired") })
                assertSame(ticket, f.owner.pendingTicket())
                assertTrue(f.owner.retry(f.owner.pendingTicket()!!))
            }
            f.status(TransferCleanupOwner.Status.IDLE)
            assertEquals(2, resources.closes.get()); assertEquals(1, acknowledged.get())
            assertEquals(0, replacement.stops.get())
        } finally { f.finish() }
    }

    @Test fun blockedWorkerDoesNotBlockUiAndCannotRunConcurrentRetry() = runBlocking {
        val f = Fixture()
        val entered = CompletableDeferred<Unit>(); val release = CompletableDeferred<Unit>()
        try {
            val resources = object : Resources() {
                override suspend fun close(): Boolean { super.close(); entered.complete(Unit); release.await(); return true }
            }
            val acknowledged = AtomicInteger()
            val ticket = withContext(f.ui) { f.owner.adopt(resources, acknowledge(acknowledged))!! }
            withTimeout(3_000) { entered.await() }
            withContext(f.ui) {
                assertEquals(TransferCleanupOwner.Status.CLEANING, f.owner.status.value)
                assertFalse(f.owner.retry(ticket)); assertNull(f.owner.pendingTicket())
            }
            assertEquals(0, acknowledged.get()); release.complete(Unit)
            f.status(TransferCleanupOwner.Status.IDLE)
            assertEquals(1, resources.closes.get()); assertEquals(1, acknowledged.get())
        } finally { release.complete(Unit); f.finish() }
    }

    @Test fun staleTicketCannotRetryOrAcknowledgeReplacement() = runBlocking {
        val f = Fixture()
        try {
            val oldAcknowledged = AtomicInteger()
            val old = withContext(f.ui) { f.owner.adopt(Resources(), acknowledge(oldAcknowledged))!! }
            f.status(TransferCleanupOwner.Status.IDLE)
            val replacement = object : Resources() { override suspend fun close(): Boolean { super.close(); return false } }
            val newAcknowledged = AtomicInteger()
            withContext(f.ui) { f.owner.adopt(replacement, acknowledge(newAcknowledged))!! }
            f.status(TransferCleanupOwner.Status.PENDING)
            withContext(f.ui) { assertFalse(f.owner.retry(old)) }
            assertEquals(1, oldAcknowledged.get()); assertEquals(0, newAcknowledged.get())
            assertEquals(1, replacement.closes.get())
        } finally { f.finish() }
    }

    @Test fun throwingStopRetainsHandlesWithoutStartingWorker() = runBlocking {
        val f = Fixture()
        try {
            val resources = object : Resources() {
                override fun requestStop() { super.requestStop(); if (stops.get() == 1) error("Synthetic stop failure") }
            }
            val acknowledged = AtomicInteger()
            val ticket = withContext(f.ui) { f.owner.adopt(resources, acknowledge(acknowledged))!! }
            f.status(TransferCleanupOwner.Status.PENDING)
            assertEquals(0, resources.closes.get())
            withContext(f.ui) { assertTrue(f.owner.retry(ticket)) }
            f.status(TransferCleanupOwner.Status.IDLE)
            assertEquals(1, acknowledged.get())
        } finally { f.finish() }
    }

    @Test fun closeExceptionsAndLinkageErrorsRetainReservationUntilExplicitRetry() = runBlocking {
        val f = Fixture()
        try {
            for (failureKind in 0..2) {
                val resources = object : Resources() {
                    override suspend fun close(): Boolean {
                        super.close()
                        if (closes.get() == 1) {
                            when (failureKind) {
                                0 -> throw IllegalStateException("Synthetic close failure")
                                1 -> throw UnsatisfiedLinkError("Synthetic bridge failure")
                                else -> throw CancellationException("Synthetic worker cancellation")
                            }
                        }
                        return true
                    }
                }
                val acknowledged = AtomicInteger()
                val ticket = withContext(f.ui) { f.owner.adopt(resources, acknowledge(acknowledged))!! }
                f.status(TransferCleanupOwner.Status.PENDING); assertEquals(0, acknowledged.get())
                withContext(f.ui) { assertTrue(f.owner.retry(ticket)) }
                f.status(TransferCleanupOwner.Status.IDLE); assertEquals(1, acknowledged.get())
            }
        } finally { f.finish() }
    }

    @Test fun failedUiAcknowledgmentRetriesOnlyAcknowledgmentAfterPhysicalClosure() = runBlocking {
        val f = Fixture()
        try {
            val resources = Resources(); val calls = AtomicInteger()
            val ticket = withContext(f.ui) {
                f.owner.adopt(resources) {
                    assertEquals("synthetic-cleanup-ui", Thread.currentThread().name.substringBefore(" @coroutine#"))
                    if (calls.incrementAndGet() == 1) error("Synthetic acknowledgment failure")
                }!!
            }
            f.status(TransferCleanupOwner.Status.PENDING)
            withContext(f.ui) { assertTrue(f.owner.retry(ticket)) }
            f.status(TransferCleanupOwner.Status.IDLE)
            assertEquals(2, calls.get()); assertEquals(1, resources.stops.get()); assertEquals(1, resources.closes.get())
        } finally { f.finish() }
    }

    private class QueuedDispatcher : CoroutineDispatcher() {
        val queued = java.util.concurrent.ConcurrentLinkedQueue<Runnable>()
        override fun dispatch(context: CoroutineContext, block: Runnable) { queued.add(block) }
        fun drain() { while (true) (queued.poll() ?: break).run() }
    }
    @Test fun canceledProcessScopeBeforeDispatchCannotAcknowledgeOrLoseRecord() = runBlocking {
        val queued = QueuedDispatcher(); val f = Fixture(queued)
        try {
            val resources = Resources(); val acknowledged = AtomicInteger()
            val ticket = withContext(f.ui) { f.owner.adopt(resources, acknowledge(acknowledged))!! }
            withContext(f.ui) { f.scope.cancel() }
            queued.drain()
            f.status(TransferCleanupOwner.Status.PENDING)
            withContext(f.ui) {
                assertSame(ticket, f.owner.pendingTicket()); assertFalse(f.owner.retry(ticket))
                assertNull(f.owner.adopt(Resources()) { fail("Canceled owner acquired resources") })
            }
            assertEquals(0, resources.closes.get()); assertEquals(0, acknowledged.get())
        } finally { queued.drain(); f.finish() }
    }
}
