package org.desktop2fa.desktop.watch.presentation

import androidx.compose.foundation.layout.size
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp

/** Indeterminate: ongoing work, never an invented percentage or completion promise. */
@Composable
internal fun WorkIndicator() {
    CircularProgressIndicator(
        modifier = Modifier.size(32.dp),
        color = Color(0xFF3B82F6),
        strokeWidth = 3.dp,
    )
}
