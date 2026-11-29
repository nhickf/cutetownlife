package com.creativegrpcx.cutetownlife.core.designsystem

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsFocused
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertIsNotSelected
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.click
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.onAllNodesWithContentDescription
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performKeyInput
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.pressKey
import androidx.compose.ui.test.requestFocus
import androidx.compose.ui.test.runComposeUiTest
import androidx.compose.ui.unit.dp
import kotlin.test.Test
import kotlin.test.assertEquals

@OptIn(ExperimentalTestApi::class)
class ComponentsTest {
    @Test
    fun stepperStaysInsideItsLimits() = runComposeUiTest {
        var value by mutableIntStateOf(1)
        setContent {
            CuteTownTheme {
                QuantityStepper(value, { value = it }, min = 0, max = 3, label = "Seeds")
            }
        }
        val minus = onNodeWithContentDescription("Decrease Seeds")
        val plus = onNodeWithContentDescription("Increase Seeds")

        minus.performClick()
        waitForIdle()
        assertEquals(0, value)
        minus.assertIsNotEnabled()
        minus.performClick()
        assertEquals(0, value)

        repeat(5) {
            plus.performClick()
            waitForIdle()
        }
        assertEquals(3, value)
        plus.assertIsNotEnabled()
        minus.assertIsEnabled()
        onNodeWithContentDescription("Seeds: 3").assertExists()
    }

    @Test
    fun priceChipsHoldOneChoice() = runComposeUiTest {
        var tier by mutableStateOf(PriceTier.Fair)
        val picks = mutableListOf<PriceTier>()
        setContent {
            CuteTownTheme {
                PriceTierChips(tier, {
                    picks += it
                    tier = it
                }, disabled = setOf(PriceTier.Premium))
            }
        }
        onNodeWithContentDescription("Fair price").assertIsSelected()

        onNodeWithContentDescription("Cheap price").performClick()
        waitForIdle()
        onNodeWithContentDescription("Cheap price").assertIsSelected()
        onNodeWithContentDescription("Fair price").assertIsNotSelected()
        onNodeWithContentDescription("Premium price").assertIsNotSelected()

        // Choosing the chosen one again changes nothing; a disabled tier can't be chosen.
        onNodeWithContentDescription("Cheap price").performClick()
        onNodeWithContentDescription("Premium price").assertIsNotEnabled().performClick()
        waitForIdle()
        assertEquals(listOf(PriceTier.Cheap), picks)
        val selected = SemanticsMatcher.expectValue(SemanticsProperties.Selected, true)
        assertEquals(
            1,
            onAllNodesWithContentDescription("price", substring = true).fetchSemanticsNodes()
                .count { selected.matches(it) },
        )
    }

    @Test
    fun sheetBecomesTheSidePanelAtTheLandscapeBreakpoint() = runComposeUiTest {
        var width by mutableIntStateOf(360)
        var height by mutableIntStateOf(640)
        var desktop by mutableStateOf(false)
        setContent {
            CuteTownTheme {
                CompositionLocalProvider(LocalDesktopSheets provides desktop) {
                    Box(Modifier.size(width.dp, height.dp)) {
                        AdaptiveSheet(title = "Plot 1", onDismiss = {}) { PixelText("Choose a seed") }
                    }
                }
            }
        }
        onNodeWithTag("sheet:bottom").assertExists()
        onNodeWithTag("sheet:side").assertDoesNotExist()

        // Square is still portrait; one dp wider than high is landscape.
        width = 640
        waitForIdle()
        onNodeWithTag("sheet:bottom").assertExists()
        width = 641
        waitForIdle()
        onNodeWithTag("sheet:side").assertExists()
        onNodeWithTag("sheet:bottom").assertDoesNotExist()

        // Desktop opens the side panel in any shape.
        width = 360
        desktop = true
        waitForIdle()
        onNodeWithTag("sheet:side").assertExists()
        assertEquals(SheetLayout.Bottom, SheetLayout.of(360.dp, 640.dp, desktop = false))
        assertEquals(SheetLayout.Side, SheetLayout.of(641.dp, 640.dp, desktop = false))
    }

    @Test
    fun sheetClosesFromTheCloseButtonAndTheScrim() = runComposeUiTest {
        var closed = 0
        setContent {
            CuteTownTheme {
                CompositionLocalProvider(LocalDesktopSheets provides false) {
                    Box(Modifier.size(360.dp, 640.dp)) {
                        AdaptiveSheet(title = "Plot 1", onDismiss = { closed++ }) { PixelText("Choose a seed") }
                    }
                }
            }
        }
        onNodeWithContentDescription("Close").performClick()
        // A tap on the sheet itself doesn't close it; one on the scrim does.
        onNodeWithTag("sheet:bottom").performClick()
        onNodeWithTag("sheet:scrim").performTouchInput { click(Offset(10f, 10f)) }
        waitForIdle()
        assertEquals(2, closed)
    }

    @Test
    fun buttonWorksFromTheKeyboard() = runComposeUiTest {
        var clicks = 0
        setContent {
            CuteTownTheme { PixelButton("Plant", onClick = { clicks++ }) }
        }
        val button = onNode(hasClickAction() and hasText("Plant"))
        button.requestFocus()
        button.assertIsFocused()
        button.performKeyInput { pressKey(Key.Enter) }
        button.performKeyInput { pressKey(Key.Spacebar) }
        waitForIdle()
        assertEquals(2, clicks)
    }

    @Test
    fun controlsSayWhatTheyAre() = runComposeUiTest {
        setContent {
            CuteTownTheme {
                androidx.compose.foundation.layout.Column {
                    PixelProgressBar(0.5f, "Stamina")
                    ItemSlot("Tomato, 12", icon = {}, quantity = 12, quality = QualityTier.Gold, onClick = {})
                    PixelTabs(listOf("Bag", "Market"), 0, {})
                }
            }
        }
        onNodeWithContentDescription("Stamina").assert(
            SemanticsMatcher.keyIsDefined(SemanticsProperties.ProgressBarRangeInfo),
        )
        onNodeWithContentDescription("Tomato, 12", substring = true).assert(hasClickAction())
        onNode(hasText("BAG")).assertIsSelected()
        onNode(hasText("MARKET")).assertIsNotSelected()
    }
}
