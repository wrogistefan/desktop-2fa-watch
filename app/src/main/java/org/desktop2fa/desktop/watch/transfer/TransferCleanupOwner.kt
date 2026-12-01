package org.desktop2fa.desktop.watch.transfer

import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow

/** Close-only capability. Implementations join stopped workers before closing their owned resources. */
internal interface TransferCleanupResources {
    /** UI-safe logical stop/wakeup only; must never wait for a worker or native monitor. */
    fun requestStop()
    /** Worker dispatcher. True only after every worker/resource is closed; false retains all handles. */
    suspend fun close(): Boolean
}

/** Serialized UI owner; its scope MUST belong to the process, never an Activity/receive session.
 * pendingTicket/adopt/retry and the scope's dispatcher must use the same serialized UI context.
 * Record.running and active are confined there; making running volatile would not serialize acquisition.
 * Only resourcesClosed crosses to the joined worker and therefore needs volatile publication.
 */
internal class TransferCleanupOwner(
    private val scope: CoroutineScope,
    private val worker: CoroutineDispatcher = Dispatchers.IO,
) {
    enum class Status { IDLE, CLEANING, PENDING }
    class Ticket internal constructor()
    private class Record(val ticket: Ticket, val resources: TransferCleanupResources, val acknowledge: () -> Unit) {
        var running = false
        @Volatile var resourcesClosed = false
    }
    private var active: Record? = null
    private val mutableStatus = MutableStateFlow(Status.IDLE)
    val status = mutableStatus.asStateFlow()
    private fun scopeActive() = scope.coroutineContext[Job]?.isActive != false

    /** A replacement foreground UI may recover this opaque close-only capability; never persist it. */
    fun pendingTicket(): Ticket? = active?.takeIf { !it.running }?.ticket

    /** Caller hides secrets/invalidates the receive owner FIRST. Null means caller still owns resources. */
    fun adopt(resources: TransferCleanupResources, acknowledge: () -> Unit): Ticket? {
        if (active != null || !scopeActive()) return null
        val record = Record(Ticket(), resources, acknowledge)
        active = record // Retain before stop, callbacks or dispatch can fail.
        start(record)
        return record.ticket
    }

    /** Explicit foreground action only. No timer, automatic retry or protocol/PAKE/storage operation. */
    fun retry(ticket: Ticket): Boolean {
        val record = active?.takeIf { it.ticket === ticket && !it.running } ?: return false
        if (!scopeActive()) return false
        start(record)
        return true
    }

    private fun start(record: Record) {
        record.running = true
        mutableStatus.value = Status.CLEANING
        try { if (!record.resourcesClosed) record.resources.requestStop() }
        catch (_: Exception) { pending(record); return }
        catch (_: LinkageError) { pending(record); return }
        scope.launch(start = CoroutineStart.UNDISPATCHED) {
            try {
                if (!record.resourcesClosed) withContext(worker) {
                    // Set this before return dispatch: cancellation cannot forget a successful close.
                    if (record.resources.close()) record.resourcesClosed = true
                }
                if (active === record && record.resourcesClosed && scopeActive()) {
                    record.acknowledge() // UI, only after complete physical closure.
                    active = null
                    mutableStatus.value = Status.IDLE
                }
            } catch (_: Exception) {
                // Includes cancellation: retain exact handles, never reinterpret it as successful cleanup.
            } catch (_: LinkageError) {
                // Unknown JNI/linkage state must not release the root reservation.
            } finally { pending(record) }
        }
    }
    private fun pending(record: Record) {
        record.running = false
        if (active === record) mutableStatus.value = Status.PENDING
    }
}

/** Lazy process lifetime; no service, persisted state, wake lock or scheduled background retry. */
internal object ProcessTransferCleanup {
    val owner = TransferCleanupOwner(CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate))
}
