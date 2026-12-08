package com.creativegrpcx.cutetownlife.feature.world

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.ui.Alignment
import androidx.compose.ui.ImageComposeScene
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import androidx.compose.ui.use
import com.creativegrpcx.cutetownlife.core.designsystem.CuteTownTheme
import com.creativegrpcx.cutetownlife.core.designsystem.PixelText
import com.creativegrpcx.cutetownlife.core.designsystem.Primitives
import com.creativegrpcx.cutetownlife.core.designsystem.ThemeMode
import com.creativegrpcx.cutetownlife.core.render.Atlas
import com.creativegrpcx.cutetownlife.core.render.CharacterFigure
import com.creativegrpcx.cutetownlife.core.render.CharacterLook
import com.creativegrpcx.cutetownlife.core.render.prepare
import java.io.File
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import org.jetbrains.skia.EncodedImageFormat

/**
 * The last seven villagers' looks (CTL-921) from docs/design/atlas/characters-v1.json, side by side as
 * CharacterFigures in docs/screenshots/CTL-921/looks.png. The pinned atlas isn't in the test (pack art), so each figure
 * is its placeholder box (coloured by its last layer) with the villager's name under it.
 */
class LastSevenLooksScreenshotTest {
    private val out = File(System.getProperty("screenshotsOut") ?: "build/screenshots", "CTL-921").apply { mkdirs() }
    private val docs = File(System.getProperty("screenshotsOut") ?: "../../docs/screenshots").parentFile
    private val seven = listOf("rosa", "ben", "lita", "tomas", "iris", "joy", "nora")

    private val looks: Map<String, List<String>> by lazy {
        val root = Json.parseToJsonElement(File(docs, "design/atlas/characters-v1.json").readText()).jsonObject
        root.getValue("looks").jsonObject.mapValues { (_, v) -> v.jsonArray.map { it.jsonPrimitive.content } }
    }

    @Test
    fun theSevenHaveDistinctLooks() {
        for (id in seven) assertTrue(id in looks, "$id has a look")
        // Distinct at a glance: no two looks share hair (style and colour) and top.
        val keys = looks.mapValues { (_, layers) ->
            layers.filter { it.startsWith("hair/") } +
                layers.filter { it.startsWith("clothes/") && !it.contains("shoes") }
        }
        for (id in seven) {
            val same = keys.filter { (other, k) -> other != id && k == keys.getValue(id) }.keys
            assertEquals(emptySet(), same, "$id looks like $same")
        }
        assertTrue("acc/glasses-3" in looks.getValue("iris"), "Iris wears glasses")
        assertTrue(looks.getValue("joy").any { it.startsWith("hair/ponytail-") }, "Joy's ponytail")
    }

    @Test
    fun looksSideBySide() {
        val atlas = Atlas(image = null, sprites = emptyMap(), looks = looks)
        val png = ImageComposeScene(width = 7 * 96, height = 200, density = Density(1f)) {
            CuteTownTheme(mode = ThemeMode.Light) {
                Box(Modifier.fillMaxSize().background(Primitives.Leaf500), contentAlignment = Alignment.Center) {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        for (id in seven) {
                            val look = atlas.prepare(CharacterLook(looks.getValue(id)))
                            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                CharacterFigure(atlas, look, Modifier.size(64.dp))
                                PixelText(id.replaceFirstChar { it.uppercase() }, Modifier.padding(top = 4.dp))
                            }
                        }
                    }
                }
            }
        }.use {
            it.render(0L)
            it.render(600_000_000L).encodeToData(EncodedImageFormat.PNG)!!.bytes
        }
        val f = File(out, "looks.png")
        f.writeBytes(png)
        assertTrue(f.length() > 0)
    }
}
