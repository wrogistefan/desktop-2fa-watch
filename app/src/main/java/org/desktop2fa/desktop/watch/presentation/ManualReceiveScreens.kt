package org.desktop2fa.desktop.watch.presentation

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import org.desktop2fa.desktop.watch.presentation.theme.D2faColors
import androidx.compose.ui.unit.dp
import org.desktop2fa.desktop.watch.presentation.WatchButton as Button
import androidx.wear.compose.material3.Text
import org.desktop2fa.desktop.watch.transfer.TransferCleanupOwner
import org.desktop2fa.desktop.watch.transfer.TransferCommitResult
import org.desktop2fa.desktop.watch.transfer.TransferProtocol

@Composable
internal fun ManualReceiveProgress(
    receive: ManualReceiveSession,
    session: VaultSession,
    codesActive: Boolean,
    cleanup: TransferCleanupOwner?,
    cleanupStatus: TransferCleanupOwner.Status?,
    act: (() -> Unit) -> Unit,
    onClose: () -> Unit,
    onLock: () -> Unit,
) {
    val attempt = receive.attempt ?: return
    val ticket = receive.ticket
    val protocolPhase = attempt.owner?.phase
    BackHandler { act(onClose) }
    Column(
        Modifier.fillMaxSize().background(D2faColors.Background).verticalScroll(rememberScrollState()).padding(watchContentPadding()),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        WatchHeading("Receive from Desktop")
        if (receive.keepsScreenAwake && codesActive) WorkIndicator()
        val code = attempt.pairingCode
        if (receive.isCurrent() && codesActive &&
            attempt.phase in setOf(VaultReceiveController.Phase.PAIRING, VaultReceiveController.Phase.CHANNEL) &&
            code != null && code.size == 9 &&
            code[4] == ' ' && code.indices.all { it == 4 || code[it] in '0'..'9' }) {
            Text("Enter this code on Desktop", color = D2faColors.Text)
            // Text requires a String. Keep no remembered/saved copy; JVM cannot guarantee erasure.
            Text(code.concatToString(), color = D2faColors.Accent)
            Text("Only approve accounts after a separate review on this watch.", color = D2faColors.Text)
        } else {
            val label = when {
                protocolPhase == TransferProtocol.Phase.SAVING -> "Saving accounts"
                protocolPhase == TransferProtocol.Phase.SAVED -> "Transfer saved"
                attempt.phase == VaultReceiveController.Phase.WIFI -> "Waiting for Wi-Fi"
                attempt.phase == VaultReceiveController.Phase.STARTUP -> "Connecting to Desktop"
                attempt.phase == VaultReceiveController.Phase.PAIRING -> "Pairing code hidden. Stop and start a fresh attempt if needed."
                attempt.phase == VaultReceiveController.Phase.CLEANUP_PENDING -> "Transfer stopped. Resource cleanup needs attention."
                attempt.phase == VaultReceiveController.Phase.CLOSED -> "Transfer ended. Review accounts if confirmation was lost."
                else -> "Waiting for Desktop"
            }
            Text(label, color = D2faColors.Text)
        }
        if (protocolPhase == TransferProtocol.Phase.SAVED) {
            (session.transferResult as? TransferCommitResult.Saved)?.takeIf { !it.requiresStorageReview }?.receipt?.let {
                Text("${it.addedItemIds.size} added, ${it.skippedItemIds.size} already present", color = D2faColors.Success)
            }
        }
        if (protocolPhase == TransferProtocol.Phase.SAVING)
            Text("Stopping or locking cannot undo a save already started. Review accounts before retrying.", color = D2faColors.Text)
        TransferCleanupAction(cleanup, cleanupStatus, act)
        if (receive.attemptJoined && attempt.phase == VaultReceiveController.Phase.CLOSED && receive.remainingAttempts > 0) {
            Button(onClick = { act { receive.retry(ticket) } }) { Text("New pairing attempt") }
        }
        Text("Synthetic test accounts only. Experimental receiver.", color = D2faColors.Warning)
        Button(onClick = { act(onClose) }, secondary = true) { Text(if (protocolPhase == TransferProtocol.Phase.SAVED) "Finish transfer" else "Stop transfer") }
        Button(onClick = { act(onLock) }, secondary = true) { Text("Lock Vault") }
        Spacer(Modifier.height(16.dp))
    }
}

/** Close-only recovery; the captured ticket cannot acknowledge a different cleanup record. */
@Composable
internal fun TransferCleanupAction(cleanup: TransferCleanupOwner?, status: TransferCleanupOwner.Status?, act: (() -> Unit) -> Unit) {
    if (cleanup == null || status == null || status == TransferCleanupOwner.Status.IDLE) return
    Text("Previous transfer cleanup is unfinished. New reception is blocked.", color = D2faColors.Warning)
    val ticket = cleanup.pendingTicket()
    Button(onClick = { act { if (ticket != null) cleanup.retry(ticket) } },
        enabled = status == TransferCleanupOwner.Status.PENDING && ticket != null) {
        Text(if (status == TransferCleanupOwner.Status.CLEANING) "Finishing cleanup" else "Retry transfer cleanup")
    }
}
