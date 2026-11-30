package com.creativegrpcx.cutetownlife.core.designsystem

import androidx.compose.ui.graphics.Color
import java.io.File
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotEquals
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.int
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive

/** The Kotlin tokens are exactly docs/design/tokens.json: any colour that differs fails here. */
class TokensTest {
    private val json: JsonObject = Json.parseToJsonElement(
        File(System.getProperty("tokensJson") ?: error("run through Gradle: tokensJson not set")).readText(),
    ).jsonObject

    private fun JsonObject.tokens(): Map<String, String> =
        filterKeys { !it.startsWith("_") }.mapValues { it.value.jsonPrimitive.content }

    /** #rrggbb or #rrggbbaa, parsed here on its own so the test doesn't share the generator's code. */
    private fun parse(hex: String): Color {
        val h = hex.removePrefix("#")
        val r = h.substring(0, 2).toInt(16)
        val g = h.substring(2, 4).toInt(16)
        val b = h.substring(4, 6).toInt(16)
        val a = if (h.length == 8) h.substring(6, 8).toInt(16) else 255
        return Color(red = r, green = g, blue = b, alpha = a)
    }

    @Test
    fun lightColoursMatchTheJson() {
        val light = json.getValue("semantic").jsonObject.getValue("light").jsonObject.tokens()
        assertEquals(light.keys.toList(), semanticTokenNames)
        light.forEach { (name, hex) -> assertEquals(parse(hex), LightColors.byToken(name), "light $name") }
    }

    @Test
    fun duskColoursMatchTheJson() {
        val dusk = json.getValue("semantic").jsonObject.getValue("dusk").jsonObject.tokens()
        // Every token has its own Dusk value: no Light fallback.
        assertEquals(semanticTokenNames.toSet(), dusk.keys)
        dusk.forEach { (name, hex) -> assertEquals(parse(hex), DuskColors.byToken(name), "dusk $name") }
    }

    @Test
    fun duskHoverAndFocusAreTheirOwn() {
        val dusk = json.getValue("semantic").jsonObject.getValue("dusk").jsonObject.tokens()
        assertEquals(parse(dusk.getValue("button/fill-hover")), DuskColors.buttonFillHover)
        assertEquals(parse(dusk.getValue("focus/ring")), DuskColors.focusRing)
        assertNotEquals(LightColors.buttonFillHover, DuskColors.buttonFillHover)
        assertNotEquals(LightColors.focusRing, DuskColors.focusRing)
    }

    @Test
    fun primitivesMatchTheJson() {
        val primitives = json.getValue("primitives").jsonObject.tokens()
        assertEquals(primitives.keys, primitiveTokens.keys)
        primitives.forEach { (name, hex) -> assertEquals(parse(hex), primitiveTokens.getValue(name), name) }
    }

    @Test
    fun spacingAndScaleMatchTheJson() {
        val spacing = json.getValue("spacing").jsonObject
        assertEquals(
            spacing.values.map { it.jsonPrimitive.int },
            listOf(Spacing.Space1, Spacing.Space2, Spacing.Space3, Spacing.Space4, Spacing.Space6, Spacing.Space8),
        )
        val scale = json.getValue("scale").jsonObject
        assertEquals(scale.getValue("phoneTabletDpPerArtPx").jsonPrimitive.int, PixelScale.Phone.dpPerArtPx)
        assertEquals(scale.getValue("minTouchArtPx").jsonPrimitive.int, ScaleTokens.MIN_TOUCH_ART_PX)
    }
}
