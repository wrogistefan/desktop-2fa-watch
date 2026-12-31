package org.desktop2fa.desktop.watch.presentation

import androidx.compose.foundation.layout.size
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import org.desktop2fa.desktop.watch.presentation.theme.D2faColors
import androidx.compose.ui.unit.dp

/** Indeterminate: ongoing work, never an invented percentage or completion promise. */
@Composable
internal fun WorkIndicator() {
    CircularProgressIndicator(
        modifier = Modifier.size(32.dp),
        color = D2faColors.Accent,
        strokeWidth = 3.dp,
    )
}
