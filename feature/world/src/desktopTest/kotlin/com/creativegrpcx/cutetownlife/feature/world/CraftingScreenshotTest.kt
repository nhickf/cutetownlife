package com.creativegrpcx.cutetownlife.feature.world

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Alignment
import androidx.compose.ui.ImageComposeScene
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.toComposeImageBitmap
import androidx.compose.ui.unit.Density
import androidx.compose.ui.use
import com.creativegrpcx.cutetownlife.core.designsystem.CuteTownTheme
import com.creativegrpcx.cutetownlife.core.designsystem.LocalDesktopSheets
import com.creativegrpcx.cutetownlife.core.designsystem.Primitives
import com.creativegrpcx.cutetownlife.core.designsystem.ThemeMode
import com.creativegrpcx.cutetownlife.core.model.Calendar
import com.creativegrpcx.cutetownlife.core.model.Clock
import com.creativegrpcx.cutetownlife.core.model.GameDate
import com.creativegrpcx.cutetownlife.core.render.Atlas
import com.creativegrpcx.cutetownlife.core.sim.FestivalStall
import com.creativegrpcx.cutetownlife.core.sim.GameState
import com.creativegrpcx.cutetownlife.core.sim.Player
import com.creativegrpcx.cutetownlife.core.sim.Role
import com.creativegrpcx.cutetownlife.core.sim.Skill
import com.creativegrpcx.cutetownlife.core.sim.Tier
import com.creativegrpcx.cutetownlife.core.sim.Weather
import com.creativegrpcx.cutetownlife.core.sim.catalog.ItemIds
import com.creativegrpcx.cutetownlife.core.sim.foodCartsToday
import com.creativegrpcx.cutetownlife.core.sim.newSolo
import java.io.File
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertTrue
import org.jetbrains.skia.EncodedImageFormat
import org.jetbrains.skia.Image

/**
 * Renders jewelry crafting (CTL-970, D-1104) to docs/screenshots/CTL-970, Light and Dusk, portrait (412 x 915) and
 * landscape (915 x 412): Ramon's forge Jewelry tab with the Craft section (what can be made, and the refusals), and the
 * festival stall sheet holding a ruby ring. Our art only (our-art v35); sheets are laid out tall so the Craft rows show.
 */
class CraftingScreenshotTest {
    private val out = File(designRepoRoot(), "docs/screenshots/CTL-970").apply { mkdirs() }

    private val atlas: Atlas by lazy {
        val dir = File(designRepoRoot(), "docs/design/atlas")
        val image = Image.makeFromEncoded(File(dir, "our-art-v35.png").readBytes()).toComposeImageBitmap()
        Atlas(image = image, sprites = Atlas.parse(File(dir, "our-art-v35.json").readText()))
    }

    private fun shot(name: String, tallPortrait: Int, tallLandscape: Int, content: @Composable () -> Unit) {
        for ((modeName, mode) in listOf("light" to ThemeMode.Light, "dusk" to ThemeMode.Dusk)) {
            for ((orient, size) in listOf("portrait" to (412 to tallPortrait), "landscape" to (915 to tallLandscape))) {
                val png = ImageComposeScene(width = size.first, height = size.second, density = Density(1f)) {
                    CompositionLocalProvider(LocalDesktopSheets provides false) {
                        CuteTownTheme(mode = mode) {
                            Box(
                                Modifier.fillMaxSize().background(Primitives.Leaf500),
                                contentAlignment = Alignment.BottomCenter,
                            ) { content() }
                        }
                    }
                }.use { trimmed(it.render(0L)) }
                val file = File(out, "$name-$modeName-$orient.png")
                file.writeBytes(png)
                assertTrue(file.length() > 0)
            }
        }
    }

    /** Cuts the empty backdrop above the sheet (the sheet sits at the bottom of a tall scene). */
    private fun trimmed(image: Image): ByteArray {
        val bitmap = org.jetbrains.skia.Bitmap.makeFromImage(image)
        val backdrop = bitmap.getColor(0, 0)
        var top = 0
        while (top < bitmap.height - 1 && (0 until bitmap.width).all { bitmap.getColor(it, top) == backdrop }) top++
        top = (top - 8).coerceAtLeast(0)
        val cut = Image.makeFromBitmap(bitmap).let { img ->
            val surface = org.jetbrains.skia.Surface.makeRasterN32Premul(bitmap.width, bitmap.height - top)
            surface.canvas.drawImage(img, 0f, -top.toFloat())
            surface.makeImageSnapshot()
        }
        return cut.encodeToData(EncodedImageFormat.PNG)!!.bytes
    }

    private fun forge(mining: Boolean, cash: Long, bag: Boolean): Pair<GameState, Player> {
        val solo = GameState.newSolo(seed = 1, role = Role.FARMER)
        val date = GameDate(30)
        val state = solo.copy(
            date = date,
            weather = Weather.CLEAR,
            storms = emptyList(),
            players = solo.players.map {
                if (!it.human) return@map it
                var player = it.copy(clock = Clock.at(10, 0), cash = cash)
                if (mining) {
                    // Mining 6.
                    player = player.copy(skillMilliXp = player.skillMilliXp + (Skill.MINING to 900_000_000L))
                } else {
                    // Mining 3.
                    player = player.copy(skillMilliXp = player.skillMilliXp + (Skill.MINING to 30_000_000L))
                }
                if (bag) {
                    player = player.copy(
                        inventory = player.inventory.add(ItemIds.JADE, 1, date).add(ItemIds.SILVER_BAR, 2, date)
                            .add(ItemIds.COPPER_BAR, 1, date).add(ItemIds.QUARTZ, 1, date)
                            .add(ItemIds.RUBY, 1, date),
                    )
                }
                player
            },
        )
        return state to state.players.first { it.human }
    }

    @Test
    fun forgeCraft() {
        val (state, player) = forge(mining = true, cash = 3_000, bag = true)
        val craft = assertNotNull(state.smeltSheet(player, ForgeTab.Jewelry).jewelry).craft
        val by = craft.associateBy { it.itemId }
        assertEquals(null, by.getValue(ItemIds.COPPER_RING).button.why)
        assertEquals(null, by.getValue(ItemIds.SILVER_NECKLACE).button.why)
        assertEquals(null, by.getValue(ItemIds.JADE_CHARM).button.why)
        assertEquals("No gold bar", by.getValue(ItemIds.RUBY_RING).button.why)
        shot("forge-craft", 5000, 5000) { SmeltSheetView(state.smeltSheet(player, ForgeTab.Jewelry), atlas) {} }
    }

    @Test
    fun forgeCraftRefused() {
        val (state, player) = forge(mining = false, cash = 40, bag = false)
        val craft = assertNotNull(state.smeltSheet(player, ForgeTab.Jewelry).jewelry).craft
        assertTrue(craft.all { it.button.why != null }, craft.map { it.button.why }.toString())
        shot("forge-craft-refused", 5000, 5000) { SmeltSheetView(state.smeltSheet(player, ForgeTab.Jewelry), atlas) {} }
    }

    @Test
    fun festivalStallRuby() {
        val fiesta = (1..4 * GameDate.DAYS_PER_SEASON).map { GameDate(it) }
            .first { Calendar.festivalOn(it)?.name == "Village Fiesta" }
        val start = GameState.newSolo(seed = 1, role = Role.FARMER).copy(date = fiesta)
        val players = start.players.map {
            if (!it.human) {
                it
            } else {
                it.copy(
                    clock = Clock.at(13, 0),
                    stamina = 80,
                    cash = 1_480,
                    inventory = it.inventory.add(ItemIds.RUBY_RING, 1, fiesta).add(ItemIds.JADE_CHARM, 2, fiesta)
                        .add(ItemIds.EGG, 6, fiesta),
                )
            }
        }
        val me = players.first { it.human }
        val state = start.copy(players = players, festivalStalls = listOf(FestivalStall(1, me.id, emptyList())))
        assertTrue(state.foodCartsToday())
        val sheet = state.festivalStallSheet(me, FestivalStallView(ItemIds.RUBY_RING, 1, Tier.FAIR))
        assertEquals("Have 1 · ≈ 4 buyers today", sheet.goods.first { it.itemId == ItemIds.RUBY_RING }.have)
        shot("festival-stall-ruby", 1100, 800) { FestivalStallSheetView(sheet) {} }
    }
}
