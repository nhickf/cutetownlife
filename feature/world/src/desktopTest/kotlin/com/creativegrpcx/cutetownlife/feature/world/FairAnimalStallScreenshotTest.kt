package com.creativegrpcx.cutetownlife.feature.world

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.widthIn
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.ImageComposeScene
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import androidx.compose.ui.use
import com.creativegrpcx.cutetownlife.core.designsystem.CuteTownTheme
import com.creativegrpcx.cutetownlife.core.designsystem.PixelPanel
import com.creativegrpcx.cutetownlife.core.designsystem.Primitives
import com.creativegrpcx.cutetownlife.core.designsystem.SheetLayout
import com.creativegrpcx.cutetownlife.core.designsystem.ThemeMode
import com.creativegrpcx.cutetownlife.core.model.Clock
import com.creativegrpcx.cutetownlife.core.model.GameDate
import com.creativegrpcx.cutetownlife.core.sim.Action
import com.creativegrpcx.cutetownlife.core.sim.Animal
import com.creativegrpcx.cutetownlife.core.sim.AnimalKind
import com.creativegrpcx.cutetownlife.core.sim.FairCategory
import com.creativegrpcx.cutetownlife.core.sim.FairCategoryResult
import com.creativegrpcx.cutetownlife.core.sim.FairEntry
import com.creativegrpcx.cutetownlife.core.sim.FairPlace
import com.creativegrpcx.cutetownlife.core.sim.FairResult
import com.creativegrpcx.cutetownlife.core.sim.FairVillage
import com.creativegrpcx.cutetownlife.core.sim.GameState
import com.creativegrpcx.cutetownlife.core.sim.GovernmentTunables
import com.creativegrpcx.cutetownlife.core.sim.PlayerAction
import com.creativegrpcx.cutetownlife.core.sim.Quality
import com.creativegrpcx.cutetownlife.core.sim.Role
import com.creativegrpcx.cutetownlife.core.sim.Stall
import com.creativegrpcx.cutetownlife.core.sim.TownLevel
import com.creativegrpcx.cutetownlife.core.sim.newSolo
import com.creativegrpcx.cutetownlife.core.sim.reduce
import java.io.File
import kotlin.test.Test
import kotlin.test.assertTrue
import org.jetbrains.skia.EncodedImageFormat

/**
 * Renders the fair's prize animal and best stall (CTL-1029) to docs/screenshots/CTL-1029, Light, portrait (412 x 915)
 * and landscape (915 x 412): the Fair tab with four categories, the animal picker, the pen's sheet with an entered pig,
 * and the results card's four rankings. Placeholder art only.
 */
class FairAnimalStallScreenshotTest {
    private val out = File(designRepoRoot(), "docs/screenshots/CTL-1029").apply { mkdirs() }

    private val cool5 = GameDate(3 * GameDate.DAYS_PER_SEASON + 5)

    /** A Town on Cool 5 at 9:00: a butcher with two pigs and a hen, a stall with 12 regulars; a neighbour's crop in. */
    private fun town(): GameState {
        val start = GameState.newSolo(seed = 1, role = Role.BUTCHER).copy(date = cool5)
        val village = GovernmentTunables.DEFAULT_PROJECTS.filterValues { !it.legacy }.keys
        val me = start.players.first { it.human }
        val other = start.players.first { !it.human }
        val adult = start.tunables.livestock.chickenAdultFedDays
        return start.copy(
            population = 420,
            townLevel = TownLevel.TOWN,
            projects = village,
            players = start.players.map { p ->
                if (p.human) {
                    p.copy(
                        clock = Clock.at(9, 0),
                        animals = listOf(
                            Animal(
                                3,
                                AnimalKind.PIG,
                                fedDays = 21,
                                fedToday = true,
                                happiness = 85,
                                fedYesterday = true,
                            ),
                            Animal(4, AnimalKind.PIG, fedDays = 21, happiness = 60),
                            Animal(5, AnimalKind.CHICKEN, fedDays = adult, fedToday = true, happiness = 70),
                        ),
                        stall = Stall(),
                        regulars = 12,
                        soldYesterday = mapOf("pork" to 28L, "egg" to 12L),
                    )
                } else {
                    p
                }
            },
            fairEntries = listOf(
                FairEntry(other.id, FairCategory.CROP, "rice", Quality.SILVER, 66, cool5.day - 1, Clock.at(10, 0)),
                FairEntry(me.id, FairCategory.DISH, "vegetable_stew", Quality.NORMAL, 46, cool5.day, Clock.at(8, 30)),
            ),
        )
    }

    private fun shot(
        name: String,
        center: Boolean = false,
        sizes: List<Pair<String, Pair<Int, Int>>> = listOf("portrait" to (412 to 915), "landscape" to (915 to 412)),
        content: @Composable (SheetLayout) -> Unit,
    ) {
        for ((orient, size) in sizes) {
            val layout = if (orient == "portrait") SheetLayout.Bottom else SheetLayout.Side
            val png = ImageComposeScene(width = size.first, height = size.second, density = Density(1f)) {
                CuteTownTheme(mode = ThemeMode.Light) {
                    Box(
                        Modifier.fillMaxSize().background(Primitives.Leaf500),
                        contentAlignment = if (center) Alignment.Center else Alignment.BottomCenter,
                    ) {
                        content(layout)
                    }
                }
            }.use { it.render(0L).encodeToData(EncodedImageFormat.PNG)!!.bytes }
            val file = File(out, "$name-$orient.png")
            file.writeBytes(png)
            assertTrue(file.length() > 0)
        }
    }

    private fun GameState.me() = players.first { it.human }

    private fun board(state: GameState, view: TownBoardView) = state.townBoard(state.me(), "Bagong Nayon", view)

    @Test
    fun fairTab() = town().let { s ->
        shot("fair-tab") { TownBoardSheetView(board(s, TownBoardView(TownBoardTab.Fair)), it) {} }
    }

    /** The fair row alone, so all four categories show in one picture (the board's sheet scrolls). */
    @Test
    fun fairRow() = town().let { s ->
        val fair = s.townBoard(s.me(), "Bagong Nayon", TownBoardView(TownBoardTab.Fair)).fair!!
        shot("fair-row", center = true) {
            PixelPanel(Modifier.widthIn(max = 400.dp)) { Column { FairRowView(fair) {} } }
        }
    }

    @Test
    fun fairTabEntered() = town().let { s ->
        val entered = reduce(s, PlayerAction(s.me().id, Action.EnterRegionalFairAnimal(3))).state
        val both = reduce(entered, PlayerAction(s.me().id, Action.EnterRegionalFairStall)).state
        shot("fair-tab-entered") { TownBoardSheetView(board(both, TownBoardView(TownBoardTab.Fair)), it) {} }
    }

    @Test
    fun animalPicker() = town().let { s ->
        shot("animal-picker") {
            TownBoardSheetView(board(s, TownBoardView(TownBoardTab.Fair, fairEntry = FairCategory.ANIMAL)), it) {}
        }
    }

    @Test
    fun penWithAnEnteredPig() = town().let { s ->
        val entered = reduce(s, PlayerAction(s.me().id, Action.EnterRegionalFairAnimal(3))).state
        shot("pen-at-the-fair") { AnimalsSheetView(entered.animalsSheet(entered.me(), AnimalPlace.Pen)) {} }
    }

    private fun category(category: FairCategory, home: FairPlace, rest: List<Int>) = FairCategoryResult(
        category,
        (listOf(home) + AI.zip(rest) { v, score -> FairPlace(v, score, 0) })
            .sortedByDescending { it.score }
            .mapIndexed { i, p -> p.copy(place = i + 1) },
    )

    @Test
    fun resultsCard() = town().let { s ->
        val me = s.me()
        val fair = FairResult(
            listOf(
                category(
                    FairCategory.CROP,
                    FairPlace(FairVillage.HOME, 50, 0, villagerId = "pilar"),
                    listOf(79, 58, 41),
                ),
                category(
                    FairCategory.DISH,
                    FairPlace(FairVillage.HOME, 46, 0, me.id, null, "vegetable_stew", Quality.NORMAL),
                    listOf(88, 59, 42),
                ),
                category(
                    FairCategory.ANIMAL,
                    FairPlace(FairVillage.HOME, 91, 0, me.id, animalKind = AnimalKind.PIG),
                    listOf(74, 63, 52),
                ),
                category(FairCategory.STALL, FairPlace(FairVillage.HOME, 62, 0, me.id), listOf(70, 66, 45)),
            ),
        )
        val card = s.fairResultsCard(fair, me, "Bagong Nayon", plaqueTonight = true)
        shot("results", center = true) { FairResultsPanel(card, {}) }
        // The whole card in one picture (it scrolls on a phone).
        shot("results-full", center = true, sizes = listOf("portrait" to (412 to 1500))) { FairResultsPanel(card, {}) }
    }

    private companion object {
        val AI = listOf(FairVillage.SAN_ISIDRO, FairVillage.MALAYA, FairVillage.BAGUMBAYAN)
    }
}
