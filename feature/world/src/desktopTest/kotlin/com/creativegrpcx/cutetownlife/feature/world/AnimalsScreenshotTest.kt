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
import com.creativegrpcx.cutetownlife.core.render.Atlas
import com.creativegrpcx.cutetownlife.core.sim.Animal
import com.creativegrpcx.cutetownlife.core.sim.AnimalKind
import com.creativegrpcx.cutetownlife.core.sim.GameState
import com.creativegrpcx.cutetownlife.core.sim.Inventory
import com.creativegrpcx.cutetownlife.core.sim.Player
import com.creativegrpcx.cutetownlife.core.sim.Role
import com.creativegrpcx.cutetownlife.core.sim.catalog.ItemIds
import com.creativegrpcx.cutetownlife.core.sim.newSolo
import java.io.File
import kotlin.test.Test
import kotlin.test.assertTrue
import org.jetbrains.skia.EncodedImageFormat

/**
 * Renders Carmen's counter (Animals, Feed, Bait tabs) and the coop and pen sheets (CTL-808) to
 * docs/screenshots/CTL-808, no atlas (placeholder art), on the engine's real state.
 */
class AnimalsScreenshotTest {
    private val out = File(System.getProperty("screenshotsOut") ?: "build/screenshots", "CTL-808").apply { mkdirs() }

    private fun shot(name: String, width: Int = 360, height: Int = 760, content: @Composable () -> Unit) {
        val png = ImageComposeScene(width = width, height = height, density = Density(1f)) {
            CuteTownTheme { Box(Modifier.fillMaxSize(), contentAlignment = Alignment.BottomCenter) { content() } }
        }.use { it.render().encodeToData(EncodedImageFormat.PNG)!!.bytes }
        val file = File(out, "$name.png")
        file.writeBytes(png)
        assertTrue(file.length() > 0)
    }

    private fun stateOf(role: Role, change: (Player) -> Player = { it }): Pair<GameState, Player> {
        val state = GameState.newSolo(seed = 1, role = role)
        val human = change(state.players.first { it.human }.copy(clock = Clock.at(9, 0)))
        return state.copy(players = state.players.map { if (it.id == human.id) human else it }) to human
    }

    private fun counter(
        name: String,
        role: Role,
        tab: CoopTab,
        quantity: Long? = null,
        change: (Player) -> Player = {
            it
        },
    ) {
        val (state, player) = stateOf(role, change)
        shot(name) { CoopSheetView(state.coopSheet(player, tab, quantity), Atlas.Placeholder) {} }
    }

    @Test
    fun rendersTheAnimalsTab() = counter("coop-counter-animals", Role.BUTCHER, CoopTab.Animals)

    @Test
    fun rendersTheAnimalsTabWithoutAPermit() =
        counter("coop-counter-animals-no-permit", Role.BUTCHER, CoopTab.Animals) { it.copy(livestockPermit = false) }

    @Test
    fun rendersTheAnimalsTabForAFarmer() = counter("coop-counter-animals-farmer", Role.FARMER, CoopTab.Animals)

    @Test
    fun rendersTheFeedTab() = counter("coop-counter-feed", Role.BUTCHER, CoopTab.Feed, quantity = 5)

    @Test
    fun rendersTheBaitTab() = counter("coop-counter-bait", Role.BUTCHER, CoopTab.Bait)

    private val mixed = { p: Player ->
        p.copy(
            animals = listOf(
                Animal(1, AnimalKind.CHICKEN, fedDays = 12, fedToday = true, happiness = 90),
                Animal(2, AnimalKind.CHICKEN, fedDays = 9, fedToday = false, happiness = 55),
                Animal(3, AnimalKind.CHICKEN, fedDays = 3, fedToday = true, happiness = 70),
                Animal(4, AnimalKind.CHICKEN, fedDays = 3, fedToday = false, happiness = 25),
                Animal(5, AnimalKind.PIG, fedDays = 12, fedToday = true, happiness = 60),
            ),
            feedGrams = 3_400,
            inventory = Inventory.of(ItemIds.CORN to 5L),
        )
    }

    @Test
    fun rendersTheCoopSheet() {
        val (state, player) = stateOf(Role.BUTCHER, mixed)
        shot("coop-sheet") { AnimalsSheetView(state.animalsSheet(player, AnimalPlace.Coop)) {} }
    }

    @Test
    fun rendersTheCoopSheetLandscape() {
        val (state, player) = stateOf(Role.BUTCHER, mixed)
        shot("coop-sheet-landscape", width = 760, height = 360) {
            AnimalsSheetView(state.animalsSheet(player, AnimalPlace.Coop)) {}
        }
    }

    @Test
    fun rendersThePenSheet() {
        val (state, player) = stateOf(Role.BUTCHER, mixed)
        shot("pen-sheet") { AnimalsSheetView(state.animalsSheet(player, AnimalPlace.Pen)) {} }
    }
}
