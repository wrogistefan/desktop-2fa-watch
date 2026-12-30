package org.desktop2fa.desktop.watch.presentation

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import org.desktop2fa.desktop.watch.presentation.theme.D2faColors
import androidx.compose.ui.unit.dp
import org.desktop2fa.desktop.watch.presentation.WatchButton as Button
import androidx.wear.compose.material3.Text

@Composable
internal fun StorageErrorScreen(message: String?, onRetry: () -> Unit, onRecovery: (() -> Unit)? = null,
    busy: Boolean = false, extraActions: @Composable () -> Unit = {}) {
    Column(
        modifier = Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(watchContentPadding()),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text(message ?: "Vault storage is unavailable", color = D2faColors.Text)
        if (busy) Text("Finishing previous operation…", color = D2faColors.Text)
        Button(onClick = onRetry, enabled = !busy) { Text("Retry storage check") }
        if (onRecovery != null) Button(onClick = onRecovery, enabled = !busy) { Text("Review recovery files") }
        extraActions()
    }
}
