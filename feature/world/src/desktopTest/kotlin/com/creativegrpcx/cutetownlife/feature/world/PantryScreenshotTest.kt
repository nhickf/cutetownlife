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
import com.creativegrpcx.cutetownlife.core.model.Clock
import com.creativegrpcx.cutetownlife.core.model.FurnitureKind
import com.creativegrpcx.cutetownlife.core.model.GameDate
import com.creativegrpcx.cutetownlife.core.render.Atlas
import com.creativegrpcx.cutetownlife.core.sim.GameState
import com.creativegrpcx.cutetownlife.core.sim.Placement
import com.creativegrpcx.cutetownlife.core.sim.Player
import com.creativegrpcx.cutetownlife.core.sim.Role
import com.creativegrpcx.cutetownlife.core.sim.Skill
import com.creativegrpcx.cutetownlife.core.sim.Weather
import com.creativegrpcx.cutetownlife.core.sim.catalog.ItemIds
import com.creativegrpcx.cutetownlife.core.sim.newSolo
import java.io.File
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import org.jetbrains.skia.EncodedImageFormat
import org.jetbrains.skia.Image

/**
 * Renders the pantry (CTL-925) to docs/screenshots/CTL-925, Light and Dusk, portrait and landscape: the Kitchen sheet
 * with the sweet rice cake cookable and the seafood platter locked, and the cooperative's Pantry section. The sheets
 * are drawn alone in a window taller than a phone's (a sheet takes about two thirds of the window height; portrait 412 x 2800 to 4000, landscape 915 x 2400 to 3600) so the whole list is on
 * screen without scrolling. Our art only (our-art v30); no pack art.
 */
class PantryScreenshotTest {
    private val out = File(designRepoRoot(), "docs/screenshots/CTL-925").apply { mkdirs() }

    private val atlas: Atlas by lazy {
        val dir = File(designRepoRoot(), "docs/design/atlas")
        val image = Image.makeFromEncoded(File(dir, "our-art-v30.png").readBytes()).toComposeImageBitmap()
        Atlas(image = image, sprites = Atlas.parse(File(dir, "our-art-v30.json").readText()))
    }

    private fun world(edit: (Player) -> Player): Pair<GameState, Player> {
        val solo = GameState.newSolo(seed = 1, role = Role.FARMER)
        val state = solo.copy(date = GameDate(9), weather = Weather.CLEAR, storms = emptyList())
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
    fun theKitchenWithTheNewDishes() {
        val (state, player) = world {
            it.copy(
                clock = Clock.at(10, 30),
                stamina = 90,
                furniture = it.furniture.copy(
                    placed = it.furniture.placed + Placement(FurnitureKind.KITCHEN_COUNTER, 3, 4),
                ),
                skillMilliXp = mapOf(Skill.COOKING to 1_000_000L),
                inventory = it.inventory
                    .add(ItemIds.RICE, 1, GameDate(9))
                    .add("coconut_milk", 1, GameDate(9))
                    .add("sugar", 1, GameDate(9)),
            )
        }
        val sheet = state.cookSheet(player, emptyMap())
        assertEquals(2, sheet.rows.count { it.locked }) // the platter and CTL-930's roast pig
        eachMode("kitchen", extra = 2500) { CookSheetView(sheet, atlas) {} }
    }

    @Test
    fun theCooperativePantry() {
        val (state, player) = world { it.copy(clock = Clock.at(9, 0), cash = 1_000) }
        val sheet = state.coopSheet(player, CoopTab.Bait, null, null, mapOf("coconut_milk" to 2L))
        assertEquals(2, sheet.pantry.size)
        eachMode("coop-pantry", extra = 1300) { CoopSheetView(sheet, atlas) {} }
    }
}
