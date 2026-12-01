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
import androidx.wear.compose.material3.Button
import androidx.wear.compose.material3.Text

/** Local consent only. No password, data copy, preference or automatic receive action. */
@Composable
internal fun TransferActivationScreen(onConfirm: () -> Unit, onDecline: () -> Unit, onLock: () -> Unit) {
    BackHandler(onBack = onDecline)
    Column(
        Modifier.fillMaxSize().background(Color(0xFF0F172A)).verticalScroll(rememberScrollState()).padding(24.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Text("Experimental transfer storage", color = Color(0xFFFCA5A5))
        Text("Ordinary offline use can keep Watch v1. Nothing is sent to Desktop.", color = Color.White)
        Text("Enable rewrites this Watch vault as v2. Older Watch and Desktop apps cannot open the new main file.", color = Color.White)
        Text("An encrypted v1 safety copy stays in private no-backup storage: transfer-migration/vault-v1.d2fa.", color = Color.White)
        Text("The safety copy requires the original password. It is read-only recovery and lacks accounts added later.", color = Color.White)
        Text("Returning to that copy loses later changes. There is no automatic rollback or synchronized backup.", color = Color.White)
        Text("Android backup or a new watch does not recover this copy. Clearing app data or uninstalling can delete it.", color = Color.White)
        Text("This step does not export the copy, start receiving, approve accounts or send the vault password.", color = Color.White)
        Button(onClick = onConfirm) { Text("Enable Watch v2") }
        Button(onClick = onDecline) { Text("Keep Watch v1") }
        Button(onClick = onLock) { Text("Lock Vault") }
        Spacer(Modifier.height(16.dp))
    }
}
