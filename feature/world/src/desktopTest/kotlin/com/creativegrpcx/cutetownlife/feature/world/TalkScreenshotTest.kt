package com.creativegrpcx.cutetownlife.feature.world

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.ImageComposeScene
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toComposeImageBitmap
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import androidx.compose.ui.use
import com.creativegrpcx.cutetownlife.core.designsystem.CuteTownTheme
import com.creativegrpcx.cutetownlife.core.designsystem.Primitives
import com.creativegrpcx.cutetownlife.core.designsystem.SheetLayout
import com.creativegrpcx.cutetownlife.core.designsystem.ThemeMode
import com.creativegrpcx.cutetownlife.core.render.Atlas
import com.creativegrpcx.cutetownlife.core.render.PixelPoint
import com.creativegrpcx.cutetownlife.core.sim.GiftReaction
import com.creativegrpcx.cutetownlife.core.sim.Quality
import com.creativegrpcx.cutetownlife.core.ui.villagerLines
import java.io.File
import kotlin.test.Test
import kotlin.test.assertTrue
import org.jetbrains.skia.EncodedImageFormat
import org.jetbrains.skia.Image

/**
 * Renders talk and gifts (CTL-863, D-701, D-703) to docs/screenshots/CTL-863: the talk box with Grandma Pilar and at
 * Teddy's counter, the gift picker on her birthday, and a loved reaction with the emote over her head; each in Light
 * and Dusk, phone portrait and landscape. No pack art: characters are placeholders; the emotes and the heart come from
 * our own art sheet (v21, in git).
 */
class TalkScreenshotTest {
    private val out = File(System.getProperty("screenshotsOut") ?: "build/screenshots", "CTL-863").apply { mkdirs() }
    private val docs = File(System.getProperty("screenshotsOut") ?: "../../docs/screenshots").parentFile

    private val atlas: Atlas by lazy {
        val dir = File(docs, "design/atlas")
        val image = Image.makeFromEncoded(File(dir, "our-art-v21.png").readBytes()).toComposeImageBitmap()
        val sprites = Atlas.parse(File(dir, "our-art-v21.json").readText())
            .filterKeys { it.startsWith("Emote/") || it == "Icon/Heart" }
        Atlas(image = image, sprites = sprites)
    }

    private val pilar = TalkUi(
        villagerId = "pilar",
        name = "Grandma Pilar",
        role = "Chapel caretaker",
        look = "pilar",
        counter = null,
        hearts = "4 of 10",
        heartProgress = 0.4f,
        line = villagerLines("pilar")!!.clear,
        gift = true,
        shop = null,
    )

    private val teddy = TalkUi(
        villagerId = "teddy",
        name = "Teddy",
        role = "Hardware Store owner",
        look = "teddy",
        counter = Counter.HARDWARE_STORE,
        hearts = "1 of 10",
        heartProgress = 0.65f,
        line = villagerLines("teddy")!!.clear,
        gift = true,
        shop = "Shop",
    )

    private val loved = pilar.copy(
        hearts = "5 of 10",
        heartProgress = 0.0f,
        line = villagerLines("pilar")!!.loved,
        gift = false,
        reaction = ReactionUi(GiftReaction.LOVED, "Emote/Love", 1, "+1.6", gain = true),
    )

    private fun cell(id: String, name: String, count: Long, q: Quality = Quality.NORMAL, enabled: Boolean = true) =
        GiftCell(id, q, name, count, enabled)

    private val picker: GiftPicker = run {
        val cells = listOf(
            cell("tomato", "Tomato", 12),
            cell("tomato", "Tomato", 3, Quality.GOLD),
            cell("egg", "Egg", 8),
            cell("rice", "Rice", 20, Quality.SILVER),
            cell("watering_can", "Watering can", 1, enabled = false),
        )
        GiftPicker(
            villagerId = "pilar",
            title = "A gift for Grandma Pilar",
            tab = GiftTab.Goods,
            cells = cells,
            selected = cells[1],
            banner = "${villagerLines("pilar")!!.possessive} birthday today: a gift counts double",
            seen = GiftReaction.LOVED.seenLine(),
            empty = null,
        )
    }

    private fun shot(name: String, mode: ThemeMode, portrait: Boolean, content: @Composable (Boolean) -> Unit) {
        val (width, height) = if (portrait) 412 to 915 else 915 to 412
        val size = if (portrait) "portrait" else "landscape"
        val png = ImageComposeScene(width = width, height = height, density = Density(1f)) {
            CuteTownTheme(mode = mode) { content(portrait) }
        }.use { it.render(0L).encodeToData(EncodedImageFormat.PNG)!!.bytes }
        val file = File(out, "$name-${if (mode == ThemeMode.Light) "light" else "dusk"}-$size.png")
        file.writeBytes(png)
        assertTrue(file.length() > 0)
    }

    private fun eachMode(name: String, content: @Composable (Boolean) -> Unit) {
        for (mode in listOf(ThemeMode.Light, ThemeMode.Dusk)) {
            for (portrait in listOf(true, false)) shot(name, mode, portrait, content)
        }
    }

    @Composable
    private fun Backdrop(content: @Composable BoxScope.() -> Unit) {
        Box(Modifier.fillMaxSize().background(Primitives.Leaf500), contentAlignment = Alignment.BottomCenter) {
            content()
        }
    }

    @Test
    fun talkWithPilar() = eachMode("talk-pilar") {
        Backdrop { TalkBox(pilar, atlas, {}, Modifier.padding(8.dp)) }
    }

    @Test
    fun talkAtTeddysCounter() = eachMode("talk-teddy-counter") {
        Backdrop { TalkBox(teddy, atlas, {}, Modifier.padding(8.dp)) }
    }

    @Test
    fun giftPickerOnBirthday() = eachMode("gift-pilar-birthday") { portrait ->
        Backdrop {
            GiftSheetView(picker, atlas, {}, if (portrait) SheetLayout.Bottom else SheetLayout.Side)
        }
    }

    @Test
    fun lovedReaction() = eachMode("reaction-pilar-loved") { portrait ->
        val unit = 2
        val feet = if (portrait) PixelPoint(103, 250) else PixelPoint(228, 80)
        Backdrop {
            Box(
                Modifier
                    .align(Alignment.TopStart)
                    .offset(((feet.x - 16) * unit).dp, ((feet.y - 32) * unit).dp)
                    .size((32 * unit).dp)
                    .background(Color(0xFFB07A9A)),
            )
            Box(Modifier.fillMaxSize()) { EmoteBubble(EmotePop("Emote/Love", 1, feet), atlas, PixelPoint(0, 0), unit) }
            TalkBox(loved, atlas, {}, Modifier.padding(8.dp))
        }
    }
}
