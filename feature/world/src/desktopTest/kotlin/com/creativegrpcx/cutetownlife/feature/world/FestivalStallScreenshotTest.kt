package com.creativegrpcx.cutetownlife.feature.world

import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.ImageComposeScene
import androidx.compose.ui.graphics.toComposeImageBitmap
import androidx.compose.ui.unit.Density
import androidx.compose.ui.use
import com.creativegrpcx.cutetownlife.core.designsystem.CuteTownTheme
import com.creativegrpcx.cutetownlife.core.designsystem.LocalDesktopSheets
import com.creativegrpcx.cutetownlife.core.designsystem.ThemeMode
import com.creativegrpcx.cutetownlife.core.model.Calendar
import com.creativegrpcx.cutetownlife.core.model.Clock
import com.creativegrpcx.cutetownlife.core.model.GameDate
import com.creativegrpcx.cutetownlife.core.render.Atlas
import com.creativegrpcx.cutetownlife.core.render.PixelPoint
import com.creativegrpcx.cutetownlife.core.render.TiledMap
import com.creativegrpcx.cutetownlife.core.sim.FestivalStall
import com.creativegrpcx.cutetownlife.core.sim.GameState
import com.creativegrpcx.cutetownlife.core.sim.Player
import com.creativegrpcx.cutetownlife.core.sim.Role
import com.creativegrpcx.cutetownlife.core.sim.StallListing
import com.creativegrpcx.cutetownlife.core.sim.Tier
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
 * Renders the festival stalls (CTL-927, D-904) to docs/screenshots/CTL-927, Light and Dusk, portrait (412 x 915) and
 * landscape (915 x 412): the plaza on the Village Fiesta at 13:00 with the four slots (placeholders drawn as the market
 * stall, an NPC vendor at each slot nobody rented, the Rent button), the rent confirm, and the festival stall sheet.
 * Our art only (our-art v30); the map's tiles are placeholders.
 */
class FestivalStallScreenshotTest {
    private val out = File(designRepoRoot(), "docs/screenshots/CTL-927").apply { mkdirs() }

    private fun atlas(): Atlas {
        val dir = File(designRepoRoot(), "docs/design/atlas")
        val json = File(dir, "our-art-v30.json").readText()
        val image = Image.makeFromEncoded(File(dir, "our-art-v30.png").readBytes()).toComposeImageBitmap()
        return Atlas(image = image, sprites = Atlas.parse(json))
    }

    private val fiesta: GameDate =
        (1..4 * GameDate.DAYS_PER_SEASON).map {
            GameDate(it)
        }.first { Calendar.festivalOn(it)?.name == "Village Fiesta" }

    private fun GameState.human(): Player = players.first { it.human }

    private fun state(rented: Boolean): GameState {
        val start = GameState.newSolo(seed = 1, role = Role.FARMER).copy(date = fiesta)
        val players = start.players.map {
            if (!it.human) {
                it
            } else {
                it.copy(
                    clock = Clock.at(13, 0),
                    stamina = 80,
                    cash = 1_480,
                    inventory = it.inventory.add(ItemIds.PORK, 6, fiesta).add(ItemIds.TOMATO, 12, fiesta)
                        .add(ItemIds.EGG, 10, fiesta),
                )
            }
        }
        val me = players.first { it.human }
        val eggs = me.inventory.take(ItemIds.EGG, 4).second
        val stalls = if (rented) {
            listOf(
                FestivalStall(
                    1,
                    me.id,
                    listOf(StallListing(ItemIds.EGG, eggs, Tier.FAIR, Clock.at(12, 40))),
                ),
            )
        } else {
            emptyList()
        }
        return start.copy(players = players, festivalStalls = stalls)
    }

    private fun village(): TiledMap {
        val dress = assertNotNull(festivalDress(fiesta, Clock.at(13, 0), carts = true))
        val map = TiledMap.parse("village-v1", File(designRepoRoot(), "docs/design/maps/village-v1.tmj").readText())
            .withFestival(dress)
        assertEquals(4, map.interactables.count { it.kind == FESTIVAL_STALL })
        return map
    }

    private fun world(rented: Boolean, rent: Boolean = false, sheet: Boolean = false): WorldUiState {
        val state = state(rented)
        assertTrue(state.foodCartsToday())
        val human = state.human()
        val map = village()
        val slot = map.interactables.first { it.festivalSlot == 0 }
        val view = FestivalStallView(ItemIds.PORK, 4, Tier.PREMIUM)
        return WorldUiState(
            loading = false,
            hud = HudUi(
                time = human.clock.toString(),
                afterMidnight = false,
                date = "Dry 22 · Mon",
                weather = WeatherIcon.Clear,
                cash = "₱1,480",
                stamina = human.stamina,
                maxStamina = 100,
            ),
            map = map,
            // Just below slot 1, facing it.
            arrival = Arrival(map.id, PixelPoint(slot.rect.x + 8, slot.rect.bottom + 14), serial = 1),
            inReach = state.festivalStallVerb(human, 0).copy(interactable = slot),
            festivalVendors = state.festivalVendors(map),
            rentStall = if (rent) state.rentStallUi(0) else null,
            festivalStallView = if (sheet) view else null,
            festivalStall = if (sheet) state.festivalStallSheet(human, view) else null,
        )
    }

    private fun shot(name: String, ui: WorldUiState) {
        val atlas = atlas()
        for ((modeName, mode) in listOf("light" to ThemeMode.Light, "dusk" to ThemeMode.Dusk)) {
            for ((orient, size) in listOf("portrait" to (412 to 915), "landscape" to (915 to 412))) {
                val png = ImageComposeScene(width = size.first, height = size.second, density = Density(1f)) {
                    CompositionLocalProvider(LocalDesktopSheets provides false) {
                        CuteTownTheme(mode = mode) { WorldScreen(ui, onAction = {}, loadAtlas = { atlas }) }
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
    fun rendersThePlazaWithTheSlots() {
        val ui = world(rented = false)
        assertEquals(Verb.Rent, ui.inReach?.verb)
        assertEquals(4, ui.festivalVendors.size)
        shot("plaza-slots", ui)
    }

    @Test
    fun rendersTheRentConfirm() {
        val ui = world(rented = false, rent = true)
        assertEquals("Rent this stall for ₱150? Unsold goods come home tonight.", ui.rentStall?.message)
        shot("rent-confirm", ui)
    }

    @Test
    fun rendersTheFestivalStallSheet() {
        // Slot 2 is yours with eggs on it; the sheet shows them, pork chosen with its "Festival goods sell more" tag.
        val ui = world(rented = true, sheet = true)
        val sheet = assertNotNull(ui.festivalStall)
        assertEquals("Festival stall 2", sheet.title)
        assertTrue(sheet.goods.first { it.itemId == ItemIds.PORK }.own)
        assertEquals(3, ui.festivalVendors.size)
        shot("stall-sheet", ui)
    }
}
