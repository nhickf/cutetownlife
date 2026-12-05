package com.creativegrpcx.cutetownlife.feature.world

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.ImageComposeScene
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.Density
import androidx.compose.ui.use
import com.creativegrpcx.cutetownlife.core.designsystem.CuteTownTheme
import com.creativegrpcx.cutetownlife.core.model.Clock
import com.creativegrpcx.cutetownlife.core.sim.Animal
import com.creativegrpcx.cutetownlife.core.sim.AnimalKind
import com.creativegrpcx.cutetownlife.core.sim.EconomyEvent
import com.creativegrpcx.cutetownlife.core.sim.EconomyEventKind
import com.creativegrpcx.cutetownlife.core.sim.GameState
import com.creativegrpcx.cutetownlife.core.sim.Player
import com.creativegrpcx.cutetownlife.core.sim.Role
import com.creativegrpcx.cutetownlife.core.sim.catalog.ItemIds
import com.creativegrpcx.cutetownlife.core.sim.newSolo
import java.io.File
import kotlin.test.Test
import kotlin.test.assertTrue
import org.jetbrains.skia.EncodedImageFormat

/**
 * Renders the pen sheet with a grown pig, the swine fever card and the night summary's animal lines (CTL-809) to
 * docs/screenshots/CTL-809, no atlas (placeholder art), on the engine's real state.
 */
class ButcheringScreenshotTest {
    private val out = File(System.getProperty("screenshotsOut") ?: "build/screenshots", "CTL-809").apply { mkdirs() }

    private fun shot(name: String, width: Int = 360, height: Int = 760, content: @Composable () -> Unit) {
        val png = ImageComposeScene(width = width, height = height, density = Density(1f)) {
            CuteTownTheme { Box(Modifier.fillMaxSize(), contentAlignment = Alignment.BottomCenter) { content() } }
        }.use { it.render().encodeToData(EncodedImageFormat.PNG)!!.bytes }
        val file = File(out, "$name.png")
        file.writeBytes(png)
        assertTrue(file.length() > 0)
    }

    /** A butcher at 09:00 with a grown pig (1) and a growing one (2), feed in the bag. */
    private fun pens(fever: Boolean = false): Pair<GameState, Player> {
        val state = GameState.newSolo(seed = 1, role = Role.BUTCHER)
        val human = state.players.first { it.human }.let {
            it.copy(
                clock = Clock.at(9, 0),
                feedGrams = 6_000,
                animals = it.animals + listOf(
                    Animal(3, AnimalKind.PIG, fedDays = 21, fedToday = true, happiness = 80),
                    Animal(4, AnimalKind.PIG, fedDays = 9, fedToday = false, happiness = 45),
                ),
            )
        }
        val events = if (fever) {
            state.economyEvents + EconomyEvent(
                EconomyEventKind.ANIMAL_DISEASE,
                startDay = state.date.day,
                days = 7,
                strength = 40,
                itemId = ItemIds.PORK,
                affected = listOf(human.id),
            )
        } else {
            state.economyEvents
        }
        val next = state.copy(
            players = state.players.map { if (it.id == human.id) human else it },
            economyEvents = events,
        )
        return next to human
    }

    @Test
    fun rendersThePenWithAGrownPig() {
        val (state, player) = pens()
        shot("pen-sheet-grown-pig") { AnimalsSheetView(state.animalsSheet(player, AnimalPlace.Pen)) {} }
    }

    @Test
    fun rendersTheSwineFeverCard() {
        val (state, player) = pens(fever = true)
        shot("pen-sheet-swine-fever") { AnimalsSheetView(state.animalsSheet(player, AnimalPlace.Pen)) {} }
    }

    @Test
    fun rendersTheNightsAnimalLines() {
        val (state, player) = pens()
        val morning = player.copy(
            tally = player.tally.copy(eggsCollected = player.tally.eggsCollected + 2),
            // Everyone was fed but pig 4: the two hens laid, pig 4 went hungry.
            animals = player.animals.map { if (it.id != 4) it.copy(fedDays = it.fedDays + 1) else it },
        )
        val sheet = NightSheet(
            title = "Dry ${state.date.dayOfSeason} is done",
            stall = emptyList(),
            today = listOf(SummaryLine("Feed and seeds", -128, LineKind.Cost)),
            total = SummaryLine("Today", -128, LineKind.Total),
            goods = emptyList(),
            growth = listOf(SummaryLine("Livestock +24 XP")),
            storms = emptyList(),
            cashNow = SummaryLine("Cash now", player.cash - 128, LineKind.Total),
            owed = null,
            tomorrow = "Dry 2 · Tue · Clear",
            wake = "Wake at 05:00 with full stamina",
            livestock = livestockLines(player, morning),
        )
        shot("night-animal-lines") { NightSummaryPanel(sheet, onSleep = {}) }
    }
}
