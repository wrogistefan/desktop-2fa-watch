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
import org.desktop2fa.desktop.watch.transfer.TransferAdditionCandidate
import org.desktop2fa.desktop.watch.presentation.WatchButton as Button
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
        Modifier.fillMaxSize().background(D2faColors.Background).verticalScroll(rememberScrollState()).padding(watchContentPadding()),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        WatchHeading("Review transfer")
        Text("$added to add, $skipped already present", color = D2faColors.Accent)
        Text("Review every account and its settings. Existing names stay unchanged.", color = D2faColors.Text)
        preview.forEach { item ->
            Column(Modifier.fillMaxWidth().background(D2faColors.Surface, androidx.compose.foundation.shape.RoundedCornerShape(17.dp)).padding(12.dp),
                horizontalAlignment = Alignment.CenterHorizontally) {
                if (item.issuer.isNotEmpty()) Text(item.issuer, color = D2faColors.Accent)
                Text(item.account, color = D2faColors.Text)
                Text("${item.algorithm} · ${item.digits} digits · ${item.period}s", color = D2faColors.Muted)
                Text(if (item.willAdd) "Will add" else "Already on this watch", color = D2faColors.Success)
            }
        }
        if (!complete) Text("Preview unavailable. Cancel and start a fresh transfer.", color = D2faColors.Warning)
        Button(onClick = onApprove, enabled = complete) { Text("Approve transfer") }
        Button(onClick = onCancel, secondary = true) { Text("Cancel transfer") }
        Button(onClick = onLock, secondary = true) { Text("Lock Vault") }
        Spacer(Modifier.height(16.dp))
    }
}
