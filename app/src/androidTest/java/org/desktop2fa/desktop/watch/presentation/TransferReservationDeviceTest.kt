package org.desktop2fa.desktop.watch.presentation

import android.os.Looper
import android.os.SystemClock
import androidx.test.platform.app.InstrumentationRegistry
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.collect
import org.desktop2fa.desktop.watch.model.VaultData
import org.desktop2fa.desktop.watch.vault.Vault
import org.junit.Assert.*
import org.junit.Assume.assumeTrue
import org.junit.Test
import java.io.File
import java.util.concurrent.atomic.AtomicBoolean

/** Android Main.immediate/cancellation smoke with fake in-memory storage. No file, native, socket or real unlock. */
class TransferReservationDeviceTest {
    private class Storage(file: File) : VaultSessionStorage(file, { true }) {
        override fun unlock(password: String): Vault {
            check(Looper.myLooper() != Looper.getMainLooper())
            return Vault(VaultData(2))
        }
    }
    @Test fun preSidCancellationRetainsOneLeaseAndStaleCallbacksStayOnMain() = runBlocking {
        assumeTrue("Explicit synthetic reservation smoke",
            InstrumentationRegistry.getArguments().getString("d2faReservationSmoke") == "synthetic")
        val app = InstrumentationRegistry.getInstrumentation().targetContext
        val scopes = mutableListOf<CoroutineScope>()
        val sessions = mutableListOf<VaultSession>()
        val reservations = mutableListOf<VaultTransferOwner.Reservation>()
        val offMainNotification = AtomicBoolean(false)
        val monitoring = CoroutineScope(SupervisorJob() + Dispatchers.Unconfined)
        try {
            suspend fun opened(): Pair<CoroutineScope, VaultSession> {
                val pair = withContext(Dispatchers.Main.immediate) {
                    val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate).also(scopes::add)
                    val storage = Storage(File(app.cacheDir, "synthetic-reservation-unused-${System.nanoTime()}"))
                    val session = VaultSession(scope, storage).also(sessions::add)
                    monitoring.launch(start = CoroutineStart.UNDISPATCHED) {
                        session.transferChanges.collect {
                            if (Looper.myLooper() != Looper.getMainLooper()) offMainNotification.set(true)
                        }
                    }
                    session.passwordInput = "Synthetic-Reservation-42!"; session.unlock()
                    scope to session
                }
                withTimeout(5_000) {
                    while (withContext(Dispatchers.Main.immediate) { pair.second.operationPending }) delay(1)
                }
                return pair
            }
            val (firstScope, firstSession) = opened()
            val first = withContext(Dispatchers.Main.immediate) {
                requireNotNull(VaultTransferOwner.reserve(firstSession, firstScope) { true }).also(reservations::add)
            }
            firstScope.cancel() // Instrumentation worker, not Android Main.
            withTimeout(5_000) { while (!first.invalidated.value) delay(1) }
            val (nextScope, nextSession) = opened()
            withContext(Dispatchers.Main.immediate) {
                assertNull(first.bind("1".repeat(32), SystemClock.elapsedRealtime() + 900_000, SystemClock::elapsedRealtime))
                assertNull(VaultTransferOwner.reserve(nextSession, nextScope) { true })
                // This test created no physical transport resources, so acknowledgment is immediate.
                first.transportClosed()
                val next = requireNotNull(VaultTransferOwner.reserve(nextSession, nextScope) { true }).also(reservations::add)
                val owner = requireNotNull(next.bind("2".repeat(32), SystemClock.elapsedRealtime() + 900_000, SystemClock::elapsedRealtime))
                first.close(); first.transportClosed()
                assertFalse(next.invalidated.value)
                assertNull(VaultTransferOwner.reserve(nextSession, nextScope) { true })
                owner.transportClosed()
            }
            assertFalse("Session notification emitted off Android Main", offMainNotification.get())
        } finally {
            withContext(NonCancellable + Dispatchers.Main.immediate) {
                reservations.forEach { it.transportClosed() }
                sessions.forEach { it.dispose() }
            }
            scopes.forEach { it.cancel() }
            withContext(NonCancellable) {
                scopes.forEach { it.coroutineContext[Job]?.join() }
                monitoring.coroutineContext[Job]?.cancelAndJoin()
            }
        }
    }
}
