package org.desktop2fa.desktop.watch.transfer

import android.content.Intent
import android.os.Looper
import androidx.test.core.app.ActivityScenario
import androidx.test.platform.app.InstrumentationRegistry
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.desktop2fa.desktop.watch.testing.SyntheticCleanupLifecycleActivity
import org.junit.Assert.*
import org.junit.Assume.assumeTrue
import org.junit.Test
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicInteger

/** Actual Activity destruction/replacement; fake close failures, no vault/native/socket resources. */
class TransferCleanupLifecycleDeviceTest {
    @Test fun failedCloseOutlivesDestroyedActivityAndReplacementRetriesOnlyCleanup() {
        assumeTrue(InstrumentationRegistry.getArguments().getString("d2faCleanupLifecycle") == "synthetic")
        val instrumentation = InstrumentationRegistry.getInstrumentation()
        val context = instrumentation.targetContext
        val owner = ProcessTransferCleanup.owner
        assertEquals(TransferCleanupOwner.Status.IDLE, owner.status.value)
        val allowClose = AtomicBoolean(false)
        val mainCallsValid = AtomicBoolean(true)
        val workerOnMain = AtomicBoolean(false)
        val closes = AtomicInteger(); val acknowledged = AtomicInteger()
        val resources = object : TransferCleanupResources {
            override fun requestStop() {
                if (Looper.myLooper() != Looper.getMainLooper()) mainCallsValid.set(false)
            }
            override suspend fun close(): Boolean {
                if (Looper.myLooper() == Looper.getMainLooper()) workerOnMain.set(true)
                closes.incrementAndGet()
                return allowClose.get()
            }
        }
        var ticket: TransferCleanupOwner.Ticket? = null
        val intent = Intent(context, SyntheticCleanupLifecycleActivity::class.java)
        val first = ActivityScenario.launch<SyntheticCleanupLifecycleActivity>(intent)
        try {
            first.onActivity {
                SyntheticCleanupLifecycleActivity.destroyed = {
                    ticket = requireNotNull(owner.adopt(resources) {
                        if (Looper.myLooper() != Looper.getMainLooper()) mainCallsValid.set(false)
                        acknowledged.incrementAndGet()
                    })
                }
            }
            first.close() // Actual onDestroy transfers the failed cleanup tail to the process owner.
            await(owner, TransferCleanupOwner.Status.PENDING)
            assertEquals(0, acknowledged.get()); assertEquals(1, closes.get())
            ActivityScenario.launch<SyntheticCleanupLifecycleActivity>(intent).use { replacement ->
                replacement.onActivity {
                    assertSame(ticket, owner.pendingTicket())
                    allowClose.set(true)
                    assertTrue(owner.retry(requireNotNull(ticket)))
                }
                await(owner, TransferCleanupOwner.Status.IDLE)
            }
            assertEquals(1, acknowledged.get()); assertEquals(2, closes.get())
            assertTrue(mainCallsValid.get()); assertFalse(workerOnMain.get())
        } finally {
            instrumentation.runOnMainSync {
                SyntheticCleanupLifecycleActivity.destroyed = null
                allowClose.set(true)
            }
            if (ticket != null) runBlocking {
                withTimeout(5_000) { owner.status.first { it != TransferCleanupOwner.Status.CLEANING } }
            }
            instrumentation.runOnMainSync {
                val owned = ticket
                if (owned != null && owner.pendingTicket() === owned) owner.retry(owned)
            }
            first.close()
            if (ticket != null) await(owner, TransferCleanupOwner.Status.IDLE)
        }
    }
    private fun await(owner: TransferCleanupOwner, status: TransferCleanupOwner.Status) = runBlocking {
        withTimeout(5_000) { owner.status.first { it == status } }
    }
}
