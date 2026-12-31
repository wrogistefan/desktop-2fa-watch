package org.desktop2fa.desktop.watch.presentation

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.wear.compose.material3.Text
import org.desktop2fa.desktop.watch.presentation.theme.D2faColors

/** Display-only values; this component receives no vault, secret or clock. */
@Composable
internal fun WatchAccountCard(issuer: String, account: String, code: AccountCodeState?, period: Int,
    justAdded: Boolean = false, onOpen: () -> Unit) {
    Column(Modifier.fillMaxWidth().padding(vertical = 5.dp)
        .background(D2faColors.Surface, RoundedCornerShape(17.dp))
        .clickable(role = Role.Button, onClickLabel = "View account", onClick = onOpen).padding(12.dp),
        horizontalAlignment = Alignment.CenterHorizontally) {
        if (justAdded) Text("Account added", color = D2faColors.Success)
        Text(issuer, color = D2faColors.Text, fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
        Text(account, color = D2faColors.Muted)
        Spacer(Modifier.height(4.dp))
        if (code != null) AccountCode(code, period)
        else Text("Codes paused", color = D2faColors.Muted)
    }
}
