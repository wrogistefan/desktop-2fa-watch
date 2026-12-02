package org.desktop2fa.desktop.watch.presentation

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import org.desktop2fa.desktop.watch.transfer.TransferAdditionCandidate
import androidx.wear.compose.material3.Button
import androidx.wear.compose.material3.Text

/** The exact candidate belongs to the guarded session; caller binds actions to that identity. */
@Composable
internal fun TransferReviewScreen(candidate: TransferAdditionCandidate, onApprove: () -> Unit,
    onCancel: () -> Unit, onLock: () -> Unit,
) {
    BackHandler(onBack = onCancel)
    val preview = candidate.reviewItems
    val receipt = candidate.receipt
    val added = receipt.addedItemIds.size
    val skipped = receipt.skippedItemIds.size
    val complete = preview.isNotEmpty() && preview.size == added + skipped &&
        preview.count { it.willAdd } == added
    Column(
        Modifier.fillMaxSize().background(Color(0xFF0F172A)).verticalScroll(rememberScrollState()).padding(24.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Text("Review transfer", color = Color.White)
        Text("$added to add, $skipped already present", color = Color(0xFF3B82F6))
        Text("Review every account and its settings. Existing names stay unchanged.", color = Color.White)
        preview.forEach { item ->
            Column(Modifier.fillMaxWidth().background(Color(0xFF1E293B)).padding(12.dp),
                horizontalAlignment = Alignment.CenterHorizontally) {
                if (item.issuer.isNotEmpty()) Text(item.issuer, color = Color(0xFF3B82F6))
                Text(item.account, color = Color.White)
                Text("${item.algorithm} · ${item.digits} digits · ${item.period}s", color = Color(0xFF9CA3AF))
                Text(if (item.willAdd) "Will add" else "Already on this watch", color = Color(0xFF10B981))
            }
        }
        if (!complete) Text("Preview unavailable. Cancel and start a fresh transfer.", color = Color(0xFFFCA5A5))
        Button(onClick = onApprove, enabled = complete) { Text("Approve transfer") }
        Button(onClick = onCancel) { Text("Cancel transfer") }
        Button(onClick = onLock) { Text("Lock Vault") }
        Spacer(Modifier.height(16.dp))
    }
}
