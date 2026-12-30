package org.desktop2fa.desktop.watch.presentation

import android.text.InputType
import android.view.View
import android.view.inputmethod.EditorInfo
import androidx.compose.runtime.*
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.platform.InterceptPlatformTextInput
import androidx.compose.ui.platform.PlatformTextInputInterceptor
import androidx.compose.ui.platform.PlatformTextInputMethodRequest
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import org.desktop2fa.desktop.watch.presentation.theme.Desktop2faForWearOSTheme
import org.desktop2fa.desktop.watch.testing.SyntheticVisualActivity
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import java.util.concurrent.atomic.AtomicReference

/** Empty synthetic fields only. Capture flags/headings, never entered or surrounding text. */
@OptIn(ExperimentalComposeUiApi::class)
class ManualAccountKeyboardDeviceTest {
    @get:Rule val compose = createAndroidComposeRule<SyntheticVisualActivity>()
    private data class Flags(val heading: String?, val type: Int, val options: Int)

    private fun literal(flags: Flags, masked: Boolean) {
        assertEquals(InputType.TYPE_CLASS_TEXT, flags.type and InputType.TYPE_MASK_CLASS)
        assertEquals(if (masked) InputType.TYPE_TEXT_VARIATION_PASSWORD else InputType.TYPE_TEXT_VARIATION_VISIBLE_PASSWORD,
            flags.type and InputType.TYPE_MASK_VARIATION)
        assertTrue(flags.type and InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS != 0)
        assertEquals(0, flags.type and (InputType.TYPE_TEXT_FLAG_AUTO_CORRECT or InputType.TYPE_TEXT_FLAG_AUTO_COMPLETE or
            InputType.TYPE_TEXT_FLAG_CAP_SENTENCES or InputType.TYPE_TEXT_FLAG_CAP_WORDS or InputType.TYPE_TEXT_FLAG_CAP_CHARACTERS))
        assertTrue(flags.options and EditorInfo.IME_FLAG_NO_PERSONALIZED_LEARNING != 0)
    }

    @Test fun allWizardStepsDeliverLiteralFlagsToActualInputConnectionAndDisableAutofill() {
        val state = mutableStateOf(AccountWizardState())
        val delivered = AtomicReference<Flags>()
        val inputView = AtomicReference<View>()
        val capture = PlatformTextInputInterceptor { request, next ->
            next.startInputMethod(PlatformTextInputMethodRequest { attributes ->
                request.createInputConnection(attributes).also {
                    delivered.set(Flags(attributes.fieldName, attributes.inputType, attributes.imeOptions))
                }
            })
        }
        compose.setContent {
            val view = LocalView.current
            SideEffect { inputView.set(view) }
            Desktop2faForWearOSTheme {
                InterceptPlatformTextInput(capture) {
                    AccountWizard(state.value, onEdit = {}, onSubmit = {}, onBack = {}, onCancel = {})
                }
            }
        }
        for (step in AccountStep.entries) {
            compose.runOnIdle { delivered.set(null); state.value = AccountWizardState(step = step) }
            compose.onNode(hasSetTextAction()).performSemanticsAction(SemanticsActions.RequestFocus) { it() }
            compose.waitUntil(10_000) { delivered.get()?.heading == step.heading }
            val flags = requireNotNull(delivered.get())
            literal(flags, masked = step == AccountStep.SECRET)
            assertEquals(if (step == AccountStep.SECRET) EditorInfo.IME_ACTION_DONE else EditorInfo.IME_ACTION_NEXT,
                flags.options and EditorInfo.IME_MASK_ACTION)
            compose.runOnUiThread {
                assertEquals(View.IMPORTANT_FOR_AUTOFILL_NO_EXCLUDE_DESCENDANTS,
                    requireNotNull(inputView.get()).rootView.importantForAutofill)
            }
        }
    }

    @Test fun revealedKeyAndNamesCannotKeepAutocompleteOrCorrectionFlags() {
        for (masked in listOf(false, true)) {
            val attributes = EditorInfo().apply {
                inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_EMAIL_ADDRESS or
                    InputType.TYPE_TEXT_FLAG_AUTO_CORRECT or InputType.TYPE_TEXT_FLAG_AUTO_COMPLETE or
                    InputType.TYPE_TEXT_FLAG_CAP_WORDS
                imeOptions = EditorInfo.IME_ACTION_NEXT
            }
            configureManualAccountEditor(attributes, "Synthetic field", masked)
            literal(Flags(attributes.fieldName, attributes.inputType, attributes.imeOptions), masked)
            assertEquals(EditorInfo.IME_ACTION_NEXT, attributes.imeOptions and EditorInfo.IME_MASK_ACTION)
        }
    }
}
