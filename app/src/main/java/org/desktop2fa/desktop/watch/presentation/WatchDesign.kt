package org.desktop2fa.desktop.watch.presentation

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.wear.compose.material3.ButtonDefaults
import androidx.wear.compose.material3.ProvideTextStyle
import androidx.wear.compose.material3.Text
import org.desktop2fa.desktop.watch.R
import org.desktop2fa.desktop.watch.presentation.theme.D2faColors

/** Shape-aware safe margins; scrollable content retains full font scaling. */
@Composable
internal fun watchContentPadding(): PaddingValues =
    if (LocalConfiguration.current.isScreenRound)
        PaddingValues(start = 28.dp, top = 32.dp, end = 28.dp, bottom = 48.dp)
    else PaddingValues(start = 17.dp, top = 24.dp, end = 17.dp, bottom = 24.dp)

/** The ecosystem PNG is unchanged; only its empty canvas is clipped in this header. */
@Composable
internal fun BrandLogo(compact: Boolean = false) {
    Box(Modifier.size(if (compact) 44.dp else 72.dp, if (compact) 28.dp else 46.dp)
        .clipToBounds(), contentAlignment = Alignment.Center) {
        Image(painterResource(R.drawable.d2fa_logo), contentDescription = "d2FA",
            modifier = Modifier.requiredSize(if (compact) 65.dp else 106.dp))
    }
}

@Composable
internal fun WatchHeading(text: String) {
    Text(text, color = D2faColors.Text, fontSize = 17.sp, lineHeight = 22.sp,
        fontWeight = FontWeight.SemiBold, textAlign = TextAlign.Center)
}

/** Shared pill action. No action, lifecycle or consent policy lives in this component. */
@Composable
internal fun WatchButton(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    secondary: Boolean = false,
    content: @Composable RowScope.() -> Unit,
) {
    androidx.wear.compose.material3.Button(
        onClick = onClick, enabled = enabled,
        modifier = modifier.fillMaxWidth().heightIn(min = 48.dp),
        shape = RoundedCornerShape(24.dp),
        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 10.dp),
        colors = ButtonDefaults.buttonColors(
            containerColor = if (secondary) D2faColors.Elevated else D2faColors.Primary,
            contentColor = if (secondary) D2faColors.Text else androidx.compose.ui.graphics.Color.White,
        ),
    ) {
        ProvideTextStyle(TextStyle(fontSize = 14.sp, lineHeight = 18.sp, textAlign = TextAlign.Center)) {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.Center,
                verticalAlignment = Alignment.CenterVertically, content = content)
        }
    }
}
