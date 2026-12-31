package org.desktop2fa.desktop.watch.presentation.theme

import androidx.compose.runtime.Composable
import androidx.wear.compose.material3.MaterialTheme
import androidx.wear.compose.material3.ColorScheme
import androidx.wear.compose.material3.Typography
import androidx.compose.material3.MaterialTheme as AndroidMaterialTheme
import androidx.compose.material3.darkColorScheme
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
    // OutlinedTextField, TextButton and the progress ring use standard Material3,
    // while watch actions/text use Wear Material3. Both need an explicit dark palette.
    AndroidMaterialTheme(colorScheme = darkColorScheme(
        primary = D2faColors.Accent, onPrimary = Color(0xFF001E36),
        primaryContainer = D2faColors.Primary, onPrimaryContainer = Color.White,
        secondary = D2faColors.Accent, onSecondary = Color(0xFF001E36),
        background = D2faColors.Background, onBackground = D2faColors.Text,
        surface = D2faColors.Surface, onSurface = D2faColors.Text,
        surfaceVariant = D2faColors.Elevated, onSurfaceVariant = D2faColors.Muted,
        inverseSurface = D2faColors.Text, inverseOnSurface = D2faColors.Background,
        inversePrimary = D2faColors.Primary,
        error = D2faColors.Error, onError = Color(0xFF5F1416),
        errorContainer = Color(0xFF3B1619), onErrorContainer = D2faColors.Error,
        outline = D2faColors.Muted, outlineVariant = Color(0xFF303B4A),
    )) {
    MaterialTheme(
        colorScheme = ColorScheme(
            primary = D2faColors.Primary,
            primaryDim = D2faColors.Accent,
            onPrimary = Color.White,
            primaryContainer = D2faColors.Elevated,
            onPrimaryContainer = D2faColors.Text,
            secondary = D2faColors.Accent,
            secondaryDim = Color(0xFF388BFD),
            secondaryContainer = Color(0xFF10243A),
            onSecondary = Color(0xFF001E36),
            onSecondaryContainer = D2faColors.Text,
            tertiary = D2faColors.Success,
            tertiaryDim = Color(0xFF63BC85),
            tertiaryContainer = Color(0xFF12291B),
            onTertiary = Color(0xFF003919),
            onTertiaryContainer = D2faColors.Text,
            background = D2faColors.Background,
            onBackground = D2faColors.Text,
            surfaceContainer = D2faColors.Surface,
            surfaceContainerLow = D2faColors.Background,
            surfaceContainerHigh = D2faColors.Elevated,
            onSurface = D2faColors.Text,
            onSurfaceVariant = D2faColors.Muted,
            outline = D2faColors.Muted,
            outlineVariant = Color(0xFF303B4A),
            error = D2faColors.Error,
            errorDim = Color(0xFFE58582),
            errorContainer = Color(0xFF3B1619),
            onError = Color(0xFF5F1416),
            onErrorContainer = D2faColors.Error,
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
}
