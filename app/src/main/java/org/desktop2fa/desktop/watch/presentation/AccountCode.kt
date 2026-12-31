package org.desktop2fa.desktop.watch.presentation

import androidx.compose.runtime.Composable
import org.desktop2fa.desktop.watch.presentation.theme.D2faColors
import androidx.wear.compose.material3.Text
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import org.desktop2fa.desktop.watch.model.TotpEntry
import org.desktop2fa.desktop.watch.vault.TotpGenerationException
import org.desktop2fa.desktop.watch.vault.TotpGenerator

internal sealed interface AccountCodeState {
    data class Available(val code: String, val secondsRemaining: Long) : AccountCodeState
    data object Unavailable : AccountCodeState
}

internal fun accountCodeState(entry: TotpEntry, timeSeconds: Long): AccountCodeState = try {
    val code = TotpGenerator.generateTotp(entry.secret, timeSeconds, entry.period, entry.digits, entry.algorithm)
    AccountCodeState.Available(code, entry.period - (timeSeconds % entry.period))
} catch (_: TotpGenerationException) {
    AccountCodeState.Unavailable
}

@Composable
internal fun AccountCode(state: AccountCodeState, period: Int = 30) {
    when (state) {
        is AccountCodeState.Available -> {
            BoxWithConstraints(Modifier.fillMaxWidth(), contentAlignment = androidx.compose.ui.Alignment.Center) {
                // Fit every digit on narrow cards, including large system text. Labels/actions
                // retain normal font scaling; numerals never wrap, truncate or change value.
                val preferred = if (state.code.length > 6) 23f else 27f
                val widthInSp = with(LocalDensity.current) { maxWidth.toSp().value }
                val available = widthInSp / (state.code.length.coerceAtLeast(1) * 0.65f)
                Text(text = state.code, color = D2faColors.Text, maxLines = 1,
                    fontFamily = FontFamily.Monospace, fontWeight = FontWeight.Medium,
                    fontSize = minOf(preferred, available).sp)
            }
            Text(text = "${state.secondsRemaining}s remaining", color = D2faColors.Muted, fontSize = 11.sp)
            Box(Modifier.fillMaxWidth().padding(top = 6.dp).height(3.dp).background(D2faColors.Elevated)) {
                Box(Modifier.fillMaxWidth((state.secondsRemaining.toFloat() / period.coerceAtLeast(1)).coerceIn(0f, 1f))
                    .height(3.dp).background(D2faColors.Accent))
            }
        }
        AccountCodeState.Unavailable -> {
            Text(text = "Code unavailable", color = D2faColors.Warning)
            Text(text = "Check account data and watch time", color = D2faColors.Muted)
        }
    }
}
