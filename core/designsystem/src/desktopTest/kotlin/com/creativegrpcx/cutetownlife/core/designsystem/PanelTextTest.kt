package com.creativegrpcx.cutetownlife.core.designsystem

import androidx.compose.foundation.layout.Column
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.runComposeUiTest
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.sp
import java.io.File
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.float
import kotlinx.serialization.json.int
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive

/**
 * CTL-874 (playtest round 1: tiny all-caps text on the Flip): panel text is the type scale's `text` token, a step up
 * from body, sentence case and never below the `minTextArtPx` token; long rules text is `paragraph`, with more line
 * spacing and at most `maxLineArtPx` wide.
 */
@OptIn(ExperimentalTestApi::class)
class PanelTextTest {
    private val json: JsonObject = Json.parseToJsonElement(
        File(System.getProperty("tokensJson") ?: error("run through Gradle: tokensJson not set")).readText(),
    ).jsonObject
    private val type = json.getValue("type").jsonObject
    private val scale = json.getValue("scale").jsonObject

    private fun size(name: String) = type.getValue(name).jsonObject.getValue("size").jsonPrimitive.float
    private fun lineHeight(name: String) = type.getValue(name).jsonObject.getValue("lineHeight").jsonPrimitive.float

    @Test
    fun theMinimumAndTheLineLengthAreTokens() {
        assertEquals(scale.getValue("minTextArtPx").jsonPrimitive.float, ScaleTokens.MIN_TEXT_ART_PX)
        assertEquals(scale.getValue("maxLineArtPx").jsonPrimitive.int, ScaleTokens.MAX_LINE_ART_PX)
    }

    @Test
    fun panelTextIsAStepUpFromBodyAndNeverBelowTheMinimum() {
        assertEquals(size("text"), TypeTokens.Text.size)
        assertEquals(lineHeight("text"), TypeTokens.Text.lineHeight)
        assertEquals(size("paragraph"), TypeTokens.Paragraph.size)
        assertEquals(lineHeight("paragraph"), TypeTokens.Paragraph.lineHeight)
        listOf(TypeTokens.Text, TypeTokens.Paragraph).forEach { token ->
            assertEquals("Micro 5", token.family)
            assertTrue(token.size > TypeTokens.Body.size, "a step up from body: ${token.size}")
            assertTrue(token.size >= ScaleTokens.MIN_TEXT_ART_PX, "at least the minimum: ${token.size}")
            assertEquals(false, token.uppercase, "sentence case")
        }
        assertTrue(TypeTokens.Paragraph.lineHeight > TypeTokens.Text.lineHeight, "rules text gets line spacing")
    }

    @Test
    fun theThemesPanelStylesAreTheTokensAtThePixelScale() {
        val fonts = PixelFonts(display = FontFamily.Serif, body = FontFamily.Monospace)
        // A phone with the system font scale turned up: the pixel scale wins (a pixel font is crisp only at its size).
        val type = typography(PixelScale.Phone, fonts, Density(density = 2.625f, fontScale = 1.3f))
        fun TextStyle.artPx() = fontSize.value * 1.3f / PixelScale.Phone.dpPerArtPx
        assertEquals(ScaleTokens.MIN_TEXT_ART_PX, type.text.artPx(), 0.001f)
        assertEquals(TypeTokens.Paragraph.size, type.paragraph.artPx(), 0.001f)
        assertEquals((TypeTokens.Paragraph.lineHeight * 2 / 1.3f).sp, type.paragraph.lineHeight)
        assertEquals(fonts.body, type.text.fontFamily)
    }

    @Test
    fun panelTextIsTheDefaultAndKeepsItsCase() = runComposeUiTest {
        setContent {
            CuteTownTheme {
                Column {
                    PixelText("Junkshop rules", Modifier.testTag("panel"))
                    PixelText("Tab", style = CuteTown.type.label)
                }
            }
        }
        waitForIdle()
        // One line of the default style is the text token's size tall (2 dp an art px on a phone; Compose trims a
        // single line's extra line height), never less than the minimum.
        val height = onNodeWithTag("panel").getUnclippedBoundsInRoot().let { it.bottom - it.top }.value
        assertEquals(TypeTokens.Text.size * PixelScale.Phone.dpPerArtPx, height, 0.5f)
        assertTrue(height >= ScaleTokens.MIN_TEXT_ART_PX * PixelScale.Phone.dpPerArtPx - 0.5f, "$height dp")
        onNode(hasText("Junkshop rules")).assertExists()
        onNode(hasText("TAB")).assertExists()
    }

    @Test
    fun aParagraphStaysWithinTheLineLength() = runComposeUiTest {
        val long = "Joel buys silver ore, quartz and amethyst at 60% of the market's price. ".repeat(4)
        var maxWidth = 0f
        setContent {
            CuteTownTheme {
                maxWidth = CuteTown.scale.dp(ScaleTokens.MAX_LINE_ART_PX).value
                PixelParagraph(long, Modifier.testTag("rules"))
            }
        }
        waitForIdle()
        val width = onNodeWithTag("rules").getUnclippedBoundsInRoot().let { it.right - it.left }.value
        assertTrue(width <= maxWidth + 0.5f, "paragraph $width dp wide, max $maxWidth")
        assertTrue(width > maxWidth / 2, "a long paragraph fills its line: $width dp")
    }
}
