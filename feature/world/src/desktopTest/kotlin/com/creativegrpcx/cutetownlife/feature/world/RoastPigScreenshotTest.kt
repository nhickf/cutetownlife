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
import com.creativegrpcx.cutetownlife.core.model.FurnitureKind
import com.creativegrpcx.cutetownlife.core.model.GameDate
import com.creativegrpcx.cutetownlife.core.render.Atlas
import com.creativegrpcx.cutetownlife.core.sim.FestivalStall
import com.creativegrpcx.cutetownlife.core.sim.GameState
import com.creativegrpcx.cutetownlife.core.sim.Placement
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
import kotlin.test.assertFalse
import kotlin.test.assertTrue
import org.jetbrains.skia.EncodedImageFormat
import org.jetbrains.skia.Image

/**
 * Renders the whole roast pig (CTL-931) to docs/screenshots/CTL-931, Light and Dusk, portrait and landscape: the
 * Kitchen sheet at Cooking 8 with the pig's row last (4 h, 20 stamina, the stepper fixed at 1), the festival stall
 * sheet at the Village Fiesta with a roast pig chosen and its "Festival goods sell more" tag, and the bag with the pig
 * and no Eat. The sheets are drawn alone in a window taller than a phone's so the whole list is on screen. Our art
 * only (our-art v32); no pack art.
 */
class RoastPigScreenshotTest {
    private val out = File(designRepoRoot(), "docs/screenshots/CTL-931").apply { mkdirs() }

    private val atlas: Atlas by lazy {
        val dir = File(designRepoRoot(), "docs/design/atlas")
        val image = Image.makeFromEncoded(File(dir, "our-art-v32.png").readBytes()).toComposeImageBitmap()
        Atlas(image = image, sprites = Atlas.parse(File(dir, "our-art-v32.json").readText()))
    }

    private val fiesta: GameDate =
        (1..4 * GameDate.DAYS_PER_SEASON).map { GameDate(it) }.first {
            Calendar.festivalOn(it)?.name == "Village Fiesta"
        }

    private fun world(date: GameDate, edit: (Player) -> Player): Pair<GameState, Player> {
        val solo = GameState.newSolo(seed = 1, role = Role.BUTCHER)
        val state = solo.copy(date = date, weather = Weather.CLEAR, storms = emptyList())
        val human = edit(state.players.first { it.human })
        return state.copy(players = state.players.map { if (it.id == human.id) human else it }) to human
    }

    private fun eachMode(name: String, extra: Int = 0, content: @Composable () -> Unit) {
        for ((modeName, mode) in listOf("light" to ThemeMode.Light, "dusk" to ThemeMode.Dusk)) {
            for ((orient, size) in listOf("portrait" to (412 to 1500 + extra), "landscape" to (915 to 1100 + extra))) {
                val png = ImageComposeScene(width = size.first, height = size.second, density = Density(1f)) {
                    CompositionLocalProvider(LocalDesktopSheets provides false) {
                        CuteTownTheme(mode = mode) {
                            Box(
                                Modifier.fillMaxSize().background(Primitives.Leaf500),
                                contentAlignment = Alignment.BottomCenter,
                            ) { content() }
                        }
                    }
                }.use {
                    it.render(0L)
                    it.render(600_000_000L)
                    it.render(1_200_000_000L).encodeToData(EncodedImageFormat.PNG)!!.bytes
                }
                val file = File(out, "$name-$modeName-$orient.png")
                file.writeBytes(png)
                assertTrue(file.length() > 0)
            }
        }
    }

    @Test
    fun theKitchenWithTheRoastPig() {
        val (state, player) = world(GameDate(9)) {
            it.copy(
                clock = Clock.at(8, 0),
                stamina = 90,
                furniture = it.furniture.copy(
                    placed = it.furniture.placed + Placement(FurnitureKind.KITCHEN_COUNTER, 3, 4),
                ),
                skillMilliXp = mapOf(Skill.COOKING to 20_000_000L),
                inventory = it.inventory.add(ItemIds.PORK, 14, GameDate(9)),
            )
        }
        val sheet = state.cookSheet(player, emptyMap())
        val pig = sheet.rows.last()
        assertEquals(ItemIds.WHOLE_ROAST_PIG, pig.recipeId)
        assertFalse(pig.locked)
        assertEquals(1, pig.maxBatches)
        assertEquals("4 h · 20 stamina · sells at festival stalls", pig.summary)
        eachMode("kitchen", extra = 2700) { CookSheetView(sheet, atlas) {} }
    }

    @Test
    fun theFestivalStallSheetWithARoastPig() {
        val (start, me) = world(fiesta) {
            it.copy(
                clock = Clock.at(13, 0),
                stamina = 80,
                cash = 1_480,
                inventory = it.inventory.add(ItemIds.WHOLE_ROAST_PIG, 1, fiesta).add(ItemIds.PORK, 6, fiesta),
            )
        }
        val state = start.copy(festivalStalls = listOf(FestivalStall(1, me.id, emptyList())))
        assertTrue(state.foodCartsToday())
        val sheet = state.festivalStallSheet(me, FestivalStallView(ItemIds.WHOLE_ROAST_PIG, 1, Tier.FAIR))
        val pig = sheet.goods.single { it.itemId == ItemIds.WHOLE_ROAST_PIG }
        assertTrue(pig.own, "the Fiesta's own good")
        assertTrue(pig.enabled)
        assertEquals(ItemIds.WHOLE_ROAST_PIG, sheet.selected)
        eachMode("stall-sheet", extra = 300) { FestivalStallSheetView(sheet) {} }
    }

    @Test
    fun theBagWithTheRoastPig() {
        val (state, player) = world(GameDate(9)) {
            it.copy(
                stamina = 60,
                inventory = it.inventory.add(ItemIds.WHOLE_ROAST_PIG, 1, GameDate(9))
                    .add(ItemIds.BRAISED_PORK, 2, GameDate(9)),
            )
        }
        val bag = state.bagSheet(player, ItemIds.WHOLE_ROAST_PIG)
        assertFalse(bag.eatShown)
        eachMode("bag") { BagSheetView(bag, null, atlas) {} }
    }
}
