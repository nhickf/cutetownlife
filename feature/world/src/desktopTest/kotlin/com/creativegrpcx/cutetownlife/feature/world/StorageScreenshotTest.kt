package com.creativegrpcx.cutetownlife.feature.world

import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.ImageComposeScene
import androidx.compose.ui.unit.Density
import androidx.compose.ui.use
import com.creativegrpcx.cutetownlife.core.designsystem.CuteTownTheme
import com.creativegrpcx.cutetownlife.core.designsystem.LocalDesktopSheets
import com.creativegrpcx.cutetownlife.core.designsystem.ThemeMode
import com.creativegrpcx.cutetownlife.core.model.Clock
import com.creativegrpcx.cutetownlife.core.model.GameDate
import com.creativegrpcx.cutetownlife.core.render.Atlas
import com.creativegrpcx.cutetownlife.core.sim.GameState
import com.creativegrpcx.cutetownlife.core.sim.Player
import com.creativegrpcx.cutetownlife.core.sim.Quality
import com.creativegrpcx.cutetownlife.core.sim.Role
import com.creativegrpcx.cutetownlife.core.sim.catalog.ItemIds
import com.creativegrpcx.cutetownlife.core.sim.newSolo
import java.io.File
import kotlin.test.Test
import kotlin.test.assertNotNull
import kotlin.test.assertTrue
import org.jetbrains.skia.EncodedImageFormat

/**
 * Renders the chest's sheet (CTL-888) to docs/screenshots/CTL-888 in Light and Dusk, portrait (412 x 915) and
 * landscape (915 x 412): goods in both grids, one bag cell selected. Placeholder art only.
 */
class StorageScreenshotTest {
    private val out = File(repoRoot(), "docs/screenshots/CTL-888").apply { mkdirs() }

    private fun repoRoot(): File {
        System.getProperty("repoRoot")?.let { return File(it) }
        var dir: File? = File("").absoluteFile
        while (dir != null && !File(dir, "docs/plan").exists()) dir = dir.parentFile
        return dir ?: File("").absoluteFile
    }

    private fun state(): GameState {
        val date = GameDate(9)
        val start = GameState.newSolo(seed = 1, role = Role.FARMER).copy(date = date)
        return start.copy(
            players = start.players.map { p ->
                if (!p.human) {
                    p
                } else {
                    p.copy(
                        clock = Clock.at(10, 30),
                        storage = p.storage
                            .add(ItemIds.TOMATO, 6, date)
                            .add(ItemIds.RICE, 3, date, Quality.GOLD)
                            .add(ItemIds.EGG, 8, date),
                        inventory = p.inventory
                            .add(ItemIds.EGGPLANT, 4, date)
                            .add(ItemIds.TOMATO, 2, GameDate(1))
                            .add(ItemIds.BAIT, 5, date),
                    )
                }
            },
        )
    }

    @OptIn(androidx.compose.ui.ExperimentalComposeUiApi::class)
    @Test
    fun rendersTheChestSheet() {
        val state = state()
        val human: Player = state.players.first { it.human }
        val sheet = state.storageSheet(
            human,
            StorageView(ItemIds.EGGPLANT, Quality.NORMAL, fromChest = false, amount = 3),
        )
        assertNotNull(sheet.selected)
        assertTrue(sheet.chest.isNotEmpty() && sheet.bag.isNotEmpty())
        assertTrue(sheet.bag.any { it.spoilsTonight }, "a bag batch spoils tonight")
        assertTrue(sheet.bag.any { !it.enabled }, "the bait is dimmed")
        val map = RealMaps.map("house-1")
        val ui = WorldUiState(
            loading = false,
            hud = HudUi(
                time = human.clock.toString(),
                afterMidnight = false,
                date = "Dry 9 · Tue",
                weather = WeatherIcon.Clear,
                cash = "₱2,480",
                stamina = 90,
                maxStamina = 100,
            ),
            map = map,
            arrival = Arrival(map.id, map.spawns.getValue("door"), serial = 1),
            storage = sheet,
        )
        for ((modeName, mode) in listOf("light" to ThemeMode.Light, "dusk" to ThemeMode.Dusk)) {
            for ((orient, size) in listOf("portrait" to (412 to 915), "landscape" to (915 to 412))) {
                val png = ImageComposeScene(width = size.first, height = size.second, density = Density(1f)) {
                    CompositionLocalProvider(LocalDesktopSheets provides false) {
                        CuteTownTheme(mode = mode) {
                            WorldScreen(ui, onAction = {}, loadAtlas = { Atlas.load(read = { error("no atlas") }) })
                        }
                    }
                }.use {
                    it.render(0L)
                    it.render(600_000_000L)
                    it.render(1_200_000_000L).encodeToData(EncodedImageFormat.PNG)!!.bytes
                }
                val file = File(out, "storage-$modeName-$orient.png")
                file.writeBytes(png)
                assertTrue(file.length() > 0)
            }
        }
    }
}
