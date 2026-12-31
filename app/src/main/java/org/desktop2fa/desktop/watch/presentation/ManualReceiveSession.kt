package org.desktop2fa.desktop.watch.presentation

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.collect
import kotlinx.coroutines.launch
import org.desktop2fa.desktop.watch.transfer.*

/** UI-confined attempt capability. No resource acknowledgment is implied by Stop. */
internal interface ManualReceiveAttempt {
    val task: Job
    val phase: VaultReceiveController.Phase
    val pairingCode: CharArray?
    val owner: VaultTransferOwner?
    fun hideCode()
    fun stop()
}

/** One local receive-screen opening; permission results never start an attempt. */
internal class ManualReceiveSession(
    private val session: VaultSession,
    scope: CoroutineScope,
    private val now: () -> Long,
    private val checkDeadline: () -> Boolean,
    private val hasPermission: () -> Boolean,
    private val cleanup: TransferCleanupOwner,
    ui: CoroutineDispatcher = Dispatchers.Main.immediate,
    private val createAttempt: (TransferSocketEndpoint, TransferPairingScreen) -> ManualReceiveAttempt?,
) {
    enum class Start { STARTED, PERMISSION_REQUIRED, UNAVAILABLE }
    private var screenToken: Any? = null
    private var pairing: TransferPairingScreen? = null
    private var shown by mutableStateOf(false)
    private var viewToken by mutableStateOf<Any?>(null)
    val ticket: Any? get() = viewToken
    var attempt by mutableStateOf<ManualReceiveAttempt?>(null)
        private set
    var notice by mutableStateOf<String?>(null)
        private set
    var attemptJoined by mutableStateOf(false)
        private set
    private var joining: Job? = null
    private var disposed = false
    private val ownerScope = CoroutineScope(scope.coroutineContext + ui)
    private fun scopeActive() = ownerScope.coroutineContext[Job]?.isActive != false
    private val observation = ownerScope.launch(start = CoroutineStart.UNDISPATCHED) {
        try { session.transferChanges.collect { if (shown && !isCurrent()) close() } }
        finally { close() }
    }
    private fun writable() = session.currentScreen == Screen.MAIN && session.recoverySource == null &&
        session.activeVault?.data?.version == 2
    fun isCurrent(expected: Any? = viewToken): Boolean = expected != null && expected === viewToken &&
        shown && !disposed && scopeActive() && screenToken?.let(session::acceptsUiToken) == true && writable()
    val remainingAttempts: Int get() = TransferPairingScreen.MAX_ATTEMPTS -
        (pairing?.usedAttempts ?: TransferPairingScreen.MAX_ATTEMPTS)
    val hasActiveAttempt: Boolean get() = isCurrent() && attempt?.task?.isActive == true && !attemptJoined &&
        attempt?.phase !in setOf(VaultReceiveController.Phase.CLOSED, VaultReceiveController.Phase.CLEANUP_PENDING) &&
        attempt?.owner?.phase !in setOf(TransferProtocol.Phase.SAVED, TransferProtocol.Phase.CLOSED)
    val keepsScreenAwake: Boolean get() = isCurrent() && (attempt == null || hasActiveAttempt)

    /** Caller first counts this explicit local action through MainActivity.userAction. */
    fun open(): Boolean {
        if (disposed || !scopeActive() || shown || !writable() || session.operationPending || session.transferUiOwner != null ||
            cleanup.status.value != TransferCleanupOwner.Status.IDLE || !checkDeadline()) return false
        screenToken = session.uiToken()
        pairing = TransferPairingScreen(now)
        notice = null
        shown = true
        viewToken = Any()
        return true
    }

    fun connect(ticket: Any?, endpoint: TransferSocketEndpoint): Start {
        if (!isCurrent(ticket) || !checkDeadline() || session.operationPending || attempt != null ||
            cleanup.status.value != TransferCleanupOwner.Status.IDLE) return Start.UNAVAILABLE
        if (!hasPermission()) return Start.PERMISSION_REQUIRED
        val budget = pairing ?: return Start.UNAVAILABLE
        if (budget.usedAttempts >= TransferPairingScreen.MAX_ATTEMPTS) return Start.UNAVAILABLE
        val started = createAttempt(endpoint, budget)
        if (started == null) {
            notice = "Receive unavailable. Finish any previous transfer or cleanup before trying again."
            return Start.UNAVAILABLE
        }
        attempt = started
        viewToken = Any() // Queued form callbacks cannot affect the new attempt view.
        attemptJoined = false
        joining = ownerScope.launch(start = CoroutineStart.UNDISPATCHED) {
            started.task.join()
            if (attempt === started) attemptJoined = true
        }
        notice = null
        return Start.STARTED
    }

    /** Explicit retry of a fully joined attempt; never refunds or recreates the screen budget. */
    fun retry(ticket: Any?): Boolean {
        val previous = attempt ?: return false
        if (!isCurrent(ticket) || !checkDeadline() || !attemptJoined || !previous.task.isCompleted ||
            cleanup.status.value != TransferCleanupOwner.Status.IDLE || remainingAttempts <= 0) return false
        attempt = null
        viewToken = Any()
        attemptJoined = false
        joining?.cancel(); joining = null
        notice = null
        return true
    }
    fun hideCode() { attempt?.hideCode() }
    fun close() {
        shown = false
        viewToken = null
        screenToken = null
        val previous = attempt
        attempt = null
        attemptJoined = false
        joining?.cancel(); joining = null
        try { previous?.stop() }
        finally { pairing?.close(); pairing = null; notice = null }
    }
    fun dispose() { disposed = true; try { close() } finally { observation.cancel() } }
}
