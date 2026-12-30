package org.desktop2fa.desktop.watch.presentation

import android.content.res.Configuration
import android.graphics.Bitmap
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import androidx.test.platform.app.InstrumentationRegistry
import androidx.wear.compose.material3.Text
import org.desktop2fa.desktop.watch.presentation.theme.D2faColors
import org.desktop2fa.desktop.watch.presentation.theme.Desktop2faForWearOSTheme
import org.desktop2fa.desktop.watch.testing.SyntheticVisualActivity
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import java.io.File

/** Fixed demonstration text only. Never opens app vault storage, generates TOTP or uses LAN. */
class WatchDesignDeviceTest {
    @get:Rule val compose = createAndroidComposeRule<SyntheticVisualActivity>()

    @Test fun smallRoundAndSquareLargeTextKeepCodeAndScrollableActionsReachable() {
        val round = mutableStateOf(true)
        val scale = mutableStateOf(1f)
        val digits = mutableStateOf(6)
        val pixelDensity = mutableStateOf(1f)
        var clicked = 0
        compose.setContent {
            val configuration = Configuration(LocalConfiguration.current).apply {
                screenLayout = (screenLayout and Configuration.SCREENLAYOUT_ROUND_MASK.inv()) or
                    if (round.value) Configuration.SCREENLAYOUT_ROUND_YES else Configuration.SCREENLAYOUT_ROUND_NO
            }
            CompositionLocalProvider(LocalConfiguration provides configuration,
                LocalDensity provides Density(pixelDensity.value, scale.value)) {
                Desktop2faForWearOSTheme {
                    Column(Modifier.requiredSize(220.dp).background(D2faColors.Background)
                        .testTag("design-viewport").verticalScroll(rememberScrollState())
                        .padding(watchContentPadding()), horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        BrandLogo(compact = true)
                        WatchHeading("Accounts")
                        WatchAccountCard("Synthetic example", "demo@example.test",
                            AccountCodeState.Available(if (digits.value == 6) "123456" else "12345678", 22),
                            45, onOpen = {})
                        WatchButton(onClick = { clicked++ }) { Text("Receive from Desktop") }
                        WatchButton(onClick = { clicked++ }, secondary = true) { Text("Lock Vault") }
                    }
                }
            }
        }
        for (density in listOf(1f, 2f)) for (isRound in listOf(true, false)) for (fontScale in listOf(1f, 1.3f)) for (length in listOf(6, 8)) {
            compose.runOnIdle { pixelDensity.value = density; round.value = isRound; scale.value = fontScale; digits.value = length }
            val code = if (length == 6) "123456" else "12345678"
            compose.onNodeWithText(code, useUnmergedTree = true).performScrollTo().assertIsDisplayed()
            val viewport = compose.onNodeWithTag("design-viewport").fetchSemanticsNode().boundsInRoot
            val bounds = compose.onNodeWithText(code, useUnmergedTree = true).fetchSemanticsNode().boundsInRoot
            assertTrue("Code fits horizontally", bounds.left >= viewport.left && bounds.right <= viewport.right)
            assertTrue("Code stays on one line", bounds.height <= viewport.width / 220f * 40f * fontScale)
            val layouts = mutableListOf<TextLayoutResult>()
            compose.onNodeWithText(code, useUnmergedTree = true)
                .performSemanticsAction(SemanticsActions.GetTextLayoutResult) { it(layouts) }
            assertTrue("All digits fit without text overflow", layouts.isNotEmpty() && layouts.none { it.hasVisualOverflow })
            if (fontScale == 1f && length == 6) {
                val card = compose.onNodeWithText("Synthetic example")
                card.performScrollTo().assertIsDisplayed()
                exportNode(card, "native-synthetic-account-${if (isRound) "round" else "square"}.png")
            }
            compose.onNodeWithText("Lock Vault").performScrollTo().assertIsDisplayed().performClick()
        }
        assertEquals(16, clicked)
    }

    @Test fun nativeSyntheticProgressCanBeReviewedWithoutOpeningAnyVault() {
        compose.setContent {
            Desktop2faForWearOSTheme {
                Column(Modifier.fillMaxSize().background(D2faColors.Background)
                    .testTag("synthetic-progress").verticalScroll(rememberScrollState())
                    .padding(watchContentPadding()), horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    BrandLogo()
                    WatchHeading("Saving accounts")
                    WorkIndicator()
                    Text("Synthetic visual check")
                    WatchButton(onClick = {}, secondary = true) { Text("Lock Vault") }
                }
            }
        }
        compose.onNodeWithText("Saving accounts").assertIsDisplayed()
        compose.onNodeWithText("Lock Vault").performScrollTo().assertIsDisplayed()
        export("synthetic-progress", "native-synthetic-progress.png")
    }

    private fun export(tag: String, name: String) {
        exportNode(compose.onNodeWithTag(tag), name)
    }

    private fun exportNode(node: SemanticsNodeInteraction, name: String) {
        // Export only explicitly synthetic renders, never the main Activity window.
        val output = File(InstrumentationRegistry.getInstrumentation().targetContext.getExternalFilesDir(null),
            "visual-review").apply { mkdirs() }
        File(output, name).outputStream().use {
            node.captureToImage().asAndroidBitmap()
                .compress(Bitmap.CompressFormat.PNG, 100, it)
        }
    }
}
