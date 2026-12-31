package org.desktop2fa.desktop.watch.presentation

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.wear.compose.material3.Text
import org.desktop2fa.desktop.watch.model.TotpEntry
import org.desktop2fa.desktop.watch.presentation.theme.D2faColors

/** Read-only view. The caller retains the lifecycle/code guard and opaque action token. */
@Composable
internal fun AccountDetailScreen(entry: TotpEntry, time: Long, codesActive: Boolean,
    onBack: () -> Unit, onLock: () -> Unit) {
    BackHandler(onBack = onBack)
    Column(Modifier.fillMaxSize().background(D2faColors.Background)
        .verticalScroll(rememberScrollState()).padding(watchContentPadding()),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(8.dp)) {
        WatchHeading(entry.issuer ?: "Service")
        Text(entry.accountName.orEmpty(), color = D2faColors.Muted)
        if (codesActive) AccountCode(accountCodeState(entry, time), entry.period)
        else Text("Codes paused", color = D2faColors.Muted)
        Text("${entry.algorithm} · ${entry.digits} digits · ${entry.period}s", color = D2faColors.Muted)
        WatchButton(onClick = onBack, secondary = true) { Text("Back to accounts") }
        WatchButton(onClick = onLock, secondary = true) { Text("Lock Vault") }
    }
}
