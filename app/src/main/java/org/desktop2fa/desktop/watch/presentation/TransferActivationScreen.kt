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

/** Local consent only. No password, data copy, preference or automatic receive action. */
@Composable
internal fun TransferActivationScreen(onConfirm: () -> Unit, onDecline: () -> Unit, onLock: () -> Unit) {
    BackHandler(onBack = onDecline)
    Column(
        Modifier.fillMaxSize().background(D2faColors.Background).verticalScroll(rememberScrollState()).padding(watchContentPadding()),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Text("Experimental transfer storage", color = D2faColors.Warning)
        Text("Ordinary offline use can keep Watch v1. Nothing is sent to Desktop.", color = D2faColors.Text)
        Text("Enable rewrites this Watch vault as v2. Older Watch and Desktop apps cannot open the new main file.", color = D2faColors.Text)
        Text("An encrypted v1 safety copy stays in private no-backup storage: transfer-migration/vault-v1.d2fa.", color = D2faColors.Text)
        Text("The safety copy requires the original password. It is read-only recovery and lacks accounts added later.", color = D2faColors.Text)
        Text("Returning to that copy loses later changes. There is no automatic rollback or synchronized backup.", color = D2faColors.Text)
        Text("Android backup or a new watch does not recover this copy. Clearing app data or uninstalling can delete it.", color = D2faColors.Text)
        Text("This step does not export the copy, start receiving, approve accounts or send the vault password.", color = D2faColors.Text)
        Button(onClick = onConfirm) { Text("Enable Watch v2") }
        Button(onClick = onDecline) { Text("Keep Watch v1") }
        Button(onClick = onLock, secondary = true) { Text("Lock Vault") }
        Spacer(Modifier.height(16.dp))
    }
}
