package org.desktop2fa.desktop.watch.presentation.theme

import androidx.compose.runtime.Composable
import androidx.wear.compose.material3.MaterialTheme
import androidx.wear.compose.material3.ColorScheme
import androidx.wear.compose.material3.Typography
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.sp

internal object D2faColors {
    val Background = Color(0xFF05070B)
    val Surface = Color(0xFF101720)
    val Elevated = Color(0xFF161B22)
    val Primary = Color(0xFF1F6FEB)
    val Accent = Color(0xFF58A6FF)
    val Text = Color(0xFFE6EDF3)
    val Muted = Color(0xFFAAB7C5)
    val Success = Color(0xFF82DCA0)
    val Warning = Color(0xFFF2CC60)
    val Error = Color(0xFFFFB4B1)
}

@Composable
fun Desktop2faForWearOSTheme(
    content: @Composable () -> Unit
) {
    MaterialTheme(
        colorScheme = ColorScheme(
            primary = D2faColors.Primary,
            onPrimary = Color.White,
            primaryContainer = D2faColors.Elevated,
            onPrimaryContainer = D2faColors.Text,
            background = D2faColors.Background,
            onBackground = D2faColors.Text,
            surfaceContainer = D2faColors.Surface,
            surfaceContainerLow = D2faColors.Background,
            surfaceContainerHigh = D2faColors.Elevated,
            onSurface = D2faColors.Text,
            onSurfaceVariant = D2faColors.Muted,
            error = D2faColors.Error,
        ),
        typography = Typography(
            bodyLarge = TextStyle(fontSize = 14.sp, lineHeight = 19.sp, textAlign = TextAlign.Center),
            bodyMedium = TextStyle(fontSize = 12.sp, lineHeight = 17.sp, textAlign = TextAlign.Center),
            bodySmall = TextStyle(fontSize = 12.sp, lineHeight = 17.sp, textAlign = TextAlign.Center),
            labelMedium = TextStyle(fontSize = 14.sp, lineHeight = 18.sp, textAlign = TextAlign.Center),
        ),
        content = content
    )
}
