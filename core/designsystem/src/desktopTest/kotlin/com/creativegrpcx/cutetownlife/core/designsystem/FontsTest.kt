package com.creativegrpcx.cutetownlife.core.designsystem

import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.runComposeUiTest
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.rememberTextMeasurer
import com.creativegrpcx.cutetownlife.core.designsystem.resources.Res
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotEquals
import kotlin.test.assertTrue
import kotlinx.coroutines.runBlocking

/** The type scale draws in the bundled Jersey 10 / Micro 5, and their licences ship with them. */
@OptIn(ExperimentalTestApi::class)
class FontsTest {
    @Test
    fun theTypeScaleUsesTheBundledFonts() = runComposeUiTest {
        var type: CtlTypography? = null
        var bundled: PixelFonts? = null
        var widths: Pair<Int, Int>? = null
        setContent {
            CuteTownTheme {
                type = CuteTown.type
                bundled = PixelFonts.bundled()
                val measurer = rememberTextMeasurer()
                val text = "Bagong Nayon 12:30"
                val body = CuteTown.type.body
                widths = measurer.measure(text, body).size.width to
                    measurer.measure(text, body.copy(fontFamily = FontFamily.Default)).size.width
            }
        }
        waitForIdle()
        val fonts = bundled!!
        with(type!!) {
            assertEquals(fonts.display, display.fontFamily)
            assertEquals(fonts.display, title.fontFamily)
            assertEquals(fonts.body, body.fontFamily)
            assertEquals(fonts.body, label.fontFamily)
        }
        assertNotEquals(fonts.display, fonts.body)
        // Micro 5 is a narrow pixel face: the same text measures differently from the platform font.
        val (pixel, platform) = widths!!
        assertNotEquals(platform, pixel)
    }

    @Test
    fun theLicencesShipWithTheFonts() = runBlocking {
        listOf("jersey10", "micro5").forEach { font ->
            val text = Res.readBytes("files/licenses/$font-OFL.txt").decodeToString()
            assertTrue("SIL OPEN FONT LICENSE" in text, "$font licence")
        }
    }
}
