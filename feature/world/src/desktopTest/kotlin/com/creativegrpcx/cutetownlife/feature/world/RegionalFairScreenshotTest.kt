package com.creativegrpcx.cutetownlife.feature.world

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.ImageComposeScene
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.Density
import androidx.compose.ui.use
import com.creativegrpcx.cutetownlife.core.designsystem.CuteTownTheme
import com.creativegrpcx.cutetownlife.core.designsystem.Primitives
import com.creativegrpcx.cutetownlife.core.designsystem.SheetLayout
import com.creativegrpcx.cutetownlife.core.designsystem.ThemeMode
import com.creativegrpcx.cutetownlife.core.model.Clock
import com.creativegrpcx.cutetownlife.core.model.GameDate
import com.creativegrpcx.cutetownlife.core.sim.FairCategory
import com.creativegrpcx.cutetownlife.core.sim.FairCategoryResult
import com.creativegrpcx.cutetownlife.core.sim.FairEntry
import com.creativegrpcx.cutetownlife.core.sim.FairPlace
import com.creativegrpcx.cutetownlife.core.sim.FairResult
import com.creativegrpcx.cutetownlife.core.sim.FairVillage
import com.creativegrpcx.cutetownlife.core.sim.GameState
import com.creativegrpcx.cutetownlife.core.sim.GovernmentTunables
import com.creativegrpcx.cutetownlife.core.sim.Quality
import com.creativegrpcx.cutetownlife.core.sim.Role
import com.creativegrpcx.cutetownlife.core.sim.TownLevel
import com.creativegrpcx.cutetownlife.core.sim.newSolo
import java.io.File
import kotlin.test.Test
import kotlin.test.assertTrue
import org.jetbrains.skia.EncodedImageFormat

/**
 * Renders the regional fair on screen (CTL-999) to docs/screenshots/CTL-999, Light, portrait (412 x 915) and landscape
 * (915 x 412): the town board's fair row, the entry sheet, and a won and a lost results card. Placeholder art only.
 */
class RegionalFairScreenshotTest {
    private val out = File(designRepoRoot(), "docs/screenshots/CTL-999").apply { mkdirs() }

    private val cool5 = GameDate(3 * GameDate.DAYS_PER_SEASON + 5)

    /** A Town on Cool 5 at 9:00: a gold and a silver tomato and a vegetable stew in the bag; a neighbour's crop in. */
    private fun town(): GameState {
        val start = GameState.newSolo(seed = 1, role = Role.FARMER).copy(date = cool5)
        val village = GovernmentTunables.DEFAULT_PROJECTS.filterValues { !it.legacy }.keys
        val me = start.players.first { it.human }
        val other = start.players.first { !it.human }
        return start.copy(
            population = 420,
            townLevel = TownLevel.TOWN,
            projects = village,
            players = start.players.map { p ->
                if (p.human) {
                    p.copy(
                        clock = Clock.at(9, 0),
                        inventory = p.inventory.add("tomato", 2, cool5, Quality.GOLD)
                            .add("tomato", 4, cool5, Quality.SILVER)
                            .add("eggplant", 3, GameDate(cool5.day - 2), Quality.NORMAL)
                            .add("vegetable_stew", 2, cool5, Quality.NORMAL),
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

    private fun shot(name: String, center: Boolean = false, content: @Composable (SheetLayout) -> Unit) {
        val sizes = listOf("portrait" to (412 to 915), "landscape" to (915 to 412))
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
    fun fairRow() = town().let { s ->
        shot("fair-row") { TownBoardSheetView(board(s, TownBoardView(TownBoardTab.Fair)), it) {} }
    }

    @Test
    fun entrySheet() = town().let { s ->
        shot("entry-sheet") { TownBoardSheetView(board(s, TownBoardView(fairEntry = FairCategory.CROP)), it) {} }
    }

    private fun category(category: FairCategory, home: FairPlace, rest: List<FairPlace>) =
        FairCategoryResult(category, (listOf(home) + rest).sortedBy { it.place })

    @Test
    fun wonCard() = town().let { s ->
        val me = s.me()
        val fair = FairResult(
            listOf(
                category(
                    FairCategory.CROP,
                    FairPlace(FairVillage.HOME, 86, 1, me.id, null, "tomato", Quality.GOLD),
                    listOf(
                        FairPlace(FairVillage.MALAYA, 81, 2),
                        FairPlace(FairVillage.BAGUMBAYAN, 64, 3),
                        FairPlace(FairVillage.SAN_ISIDRO, 47, 4),
                    ),
                ),
                category(
                    FairCategory.DISH,
                    FairPlace(FairVillage.HOME, 50, 3, villagerId = "mel"),
                    listOf(
                        FairPlace(FairVillage.SAN_ISIDRO, 88, 1),
                        FairPlace(FairVillage.MALAYA, 59, 2),
                        FairPlace(FairVillage.BAGUMBAYAN, 42, 4),
                    ),
                ),
            ),
        )
        val card = s.fairResultsCard(fair, me, "Bagong Nayon", plaqueTonight = true)
        shot("results-won", center = true) { FairResultsPanel(card, {}) }
    }

    @Test
    fun lostCard() = town().let { s ->
        val me = s.me()
        val fair = FairResult(
            listOf(
                category(
                    FairCategory.CROP,
                    FairPlace(FairVillage.HOME, 66, 2, me.id, null, "tomato", Quality.SILVER),
                    listOf(
                        FairPlace(FairVillage.SAN_ISIDRO, 79, 1),
                        FairPlace(FairVillage.MALAYA, 58, 3),
                        FairPlace(FairVillage.BAGUMBAYAN, 41, 4),
                    ),
                ),
                category(
                    FairCategory.DISH,
                    FairPlace(FairVillage.HOME, 50, 4, villagerId = "mel"),
                    listOf(
                        FairPlace(FairVillage.BAGUMBAYAN, 90, 1),
                        FairPlace(FairVillage.MALAYA, 72, 2),
                        FairPlace(FairVillage.SAN_ISIDRO, 55, 3),
                    ),
                ),
            ),
        )
        val card = s.fairResultsCard(fair, me, "Bagong Nayon", plaqueTonight = false)
        shot("results-lost", center = true) { FairResultsPanel(card, {}) }
    }
}
