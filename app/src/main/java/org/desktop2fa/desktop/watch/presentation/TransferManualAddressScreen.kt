package org.desktop2fa.desktop.watch.presentation

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.wear.compose.material3.Button
import androidx.wear.compose.material3.Text
import org.desktop2fa.desktop.watch.transfer.TransferSocketEndpoint

/** Caller supplies the session's local-action guard; Connect is a request, never authentication/approval. */
@Composable
internal fun TransferManualAddressScreen(
    act: (() -> Unit) -> Unit,
    onConnect: (TransferSocketEndpoint) -> Unit,
    onCancel: () -> Unit,
    onLock: () -> Unit,
    busy: Boolean = false,
    notices: @Composable () -> Unit = {},
) {
    var state by remember { mutableStateOf(TransferManualAddressState()) }
    val keyboard = LocalSoftwareKeyboardController.current
    val scroll = key(state.step) { rememberScrollState() }
    val addressStep = state.step == TransferManualAddressState.Step.ADDRESS
    val target = state.endpoint()
    val fieldError = state.error ?: if (!addressStep && state.port.isNotEmpty() && target == null)
        TransferManualAddressState.PORT_ERROR else null
    BackHandler {
        act { if (!busy && !addressStep) state = state.back() else onCancel() }
    }
    Column(
        Modifier.fillMaxSize().background(Color(0xFF0F172A)).imePadding().verticalScroll(scroll).padding(24.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Text("Connect to Desktop", color = Color.White)
        notices()
        Text("Use the address and port shown by Desktop on your local network.", color = Color.White)
        if (!addressStep) Text(state.host, color = Color(0xFF3B82F6))
        key(state.step) {
            OutlinedTextField(
                value = if (addressStep) state.host else state.port,
                onValueChange = { value -> act { if (!busy) state = state.edit(value) } },
                label = { Text(if (addressStep) "Desktop IPv4" else "Desktop port") },
                singleLine = true,
                enabled = !busy,
                isError = fieldError != null,
                colors = OutlinedTextFieldDefaults.colors(
                    focusedTextColor = Color.White, unfocusedTextColor = Color.White,
                    focusedBorderColor = Color(0xFF3B82F6), unfocusedBorderColor = Color(0xFF9CA3AF),
                    focusedLabelColor = Color(0xFF3B82F6), unfocusedLabelColor = Color(0xFF9CA3AF),
                    cursorColor = Color(0xFF3B82F6),
                ),
                modifier = Modifier.fillMaxWidth(),
                keyboardOptions = KeyboardOptions(
                    // IPv4 needs several literal periods, not a locale-specific decimal separator.
                    keyboardType = if (addressStep) KeyboardType.Uri else KeyboardType.Number,
                    autoCorrectEnabled = false,
                    imeAction = if (addressStep) ImeAction.Next else ImeAction.Done,
                ),
                keyboardActions = KeyboardActions(
                    onNext = { act { if (!busy && addressStep) state = state.next() } },
                    onDone = { act { keyboard?.hide() } },
                ),
            )
        }
        fieldError?.let { Text(it, color = Color(0xFFFCA5A5)) }
        if (addressStep) {
            Button(onClick = { act { if (!busy) state = state.next() } }, enabled = !busy && state.host.isNotEmpty()) {
                Text("Next")
            }
        } else {
            if (target != null) Text("${state.host}:${state.port}", color = Color.White)
            Text("Connecting does not approve any accounts. Review them separately on this watch.", color = Color.White)
            Button(onClick = { act { if (!busy) state.endpoint()?.let(onConnect) } }, enabled = !busy && target != null) {
                Text("Connect")
            }
            Button(onClick = { act { if (!busy) state = state.back() } }, enabled = !busy) { Text("Edit address") }
        }
        Button(onClick = { act { onCancel() } }) { Text("Cancel transfer") }
        Button(onClick = { act { onLock() } }) { Text("Lock Vault") }
        Spacer(Modifier.height(16.dp))
    }
}
