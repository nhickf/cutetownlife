package com.creativegrpcx.cutetownlife.feature.world

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.ImageComposeScene
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import androidx.compose.ui.use
import com.creativegrpcx.cutetownlife.core.designsystem.CuteTownTheme
import com.creativegrpcx.cutetownlife.core.designsystem.PixelToast
import com.creativegrpcx.cutetownlife.core.designsystem.Primitives
import com.creativegrpcx.cutetownlife.core.designsystem.SheetLayout
import com.creativegrpcx.cutetownlife.core.designsystem.ThemeMode
import com.creativegrpcx.cutetownlife.core.designsystem.ToastMessage
import com.creativegrpcx.cutetownlife.core.designsystem.ToastType
import com.creativegrpcx.cutetownlife.core.model.GameDate
import com.creativegrpcx.cutetownlife.core.sim.ClosedBuilding
import com.creativegrpcx.cutetownlife.core.sim.FundBook
import com.creativegrpcx.cutetownlife.core.sim.FundEntry
import com.creativegrpcx.cutetownlife.core.sim.FundLine
import com.creativegrpcx.cutetownlife.core.sim.GameState
import com.creativegrpcx.cutetownlife.core.sim.Holder
import com.creativegrpcx.cutetownlife.core.sim.Office
import com.creativegrpcx.cutetownlife.core.sim.Post
import com.creativegrpcx.cutetownlife.core.sim.Role
import com.creativegrpcx.cutetownlife.core.sim.Seat
import com.creativegrpcx.cutetownlife.core.sim.TownLevel
import com.creativegrpcx.cutetownlife.core.sim.TownProject
import com.creativegrpcx.cutetownlife.core.sim.newSolo
import com.creativegrpcx.cutetownlife.core.ui.buildingClosedLine
import java.io.File
import kotlin.test.Test
import kotlin.test.assertTrue
import org.jetbrains.skia.EncodedImageFormat

/**
 * Renders building upkeep and closures on screen (CTL-1031) to docs/screenshots/CTL-1031, Light, portrait (412 x 915)
 * and landscape (915 x 412): the town board's Upkeep section with a closed building, the closure toast, the Fund board's
 * Upkeep entries, the Chief's desk line and the closed Health desk card. Placeholder art only.
 */
class UpkeepScreenshotTest {
    private val out = File(designRepoRoot(), "docs/screenshots/CTL-1031").apply { mkdirs() }

    /** A Town on Rainy 14 with the school and the health center built; the health center closed, owing ₱1,000. */
    private fun town(): GameState {
        val start = GameState.newSolo(seed = 1, role = Role.WORKER).copy(date = GameDate(42))
        val me = start.players.first { it.human }
        val entries = listOf(
            FundEntry(35, FundLine.UPKEEP, 500, FundBook.VILLAGE, TownProject.PUBLIC_SCHOOL),
            FundEntry(35, FundLine.UPKEEP, 500, FundBook.VILLAGE, TownProject.HEALTH_CENTER),
            FundEntry(42, FundLine.UPKEEP, 500, FundBook.VILLAGE, TownProject.PUBLIC_SCHOOL),
        )
        return start.copy(
            population = 420,
            villageFund = 300,
            townLevel = TownLevel.TOWN,
            projects = setOf(TownProject.QUARRY_ROAD, TownProject.PUBLIC_SCHOOL, TownProject.HEALTH_CENTER),
            closedBuildings = mapOf(TownProject.HEALTH_CENTER to ClosedBuilding(since = 42, owed = 1_000)),
            offices = start.offices.copy(chief = Holder.Player(me.id)),
            players = start.players.map {
                if (it.human) it.copy(post = Post.HEALTH_WORKER, office = Office(Seat.CHIEF, 112)) else it
            },
            fundBook = start.fundBook.copy(
                thisSeason = start.fundBook.thisSeason.copy(
                    firstDay = 29,
                    lines = start.fundBook.thisSeason.lines + (FundLine.UPKEEP to 1_500L),
                ),
                entries = start.fundBook.entries + entries,
            ),
        )
    }

    private fun shot(name: String, tall: Boolean = false, content: @Composable (SheetLayout) -> Unit) {
        val sizes = listOf("portrait" to (412 to (if (tall) 2000 else 915)), "landscape" to (915 to 412))
        for ((orient, size) in sizes) {
            val layout = if (orient == "portrait") SheetLayout.Bottom else SheetLayout.Side
            val png = ImageComposeScene(width = size.first, height = size.second, density = Density(1f)) {
                CuteTownTheme(mode = ThemeMode.Light) {
                    Box(
                        Modifier.fillMaxSize().background(Primitives.Leaf500),
                        contentAlignment = Alignment.BottomCenter,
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

    @Test
    fun townBoardUpkeep() = town().let { s ->
        val board = s.townBoard(s.me(), "Bagong Nayon")
        assertTrue(board.upkeep!!.rows.any { it.closed })
        shot("town-board-upkeep") { TownBoardSheetView(board, it) {} }
    }

    @Test
    fun closureToast() = shot("closure-toast") {
        Box(Modifier.fillMaxSize()) {
            PixelToast(
                ToastMessage(buildingClosedLine(TownProject.HEALTH_CENTER, 500), ToastType.Warning),
                Modifier.align(Alignment.TopCenter).padding(top = 40.dp),
            )
        }
    }

    @Test
    fun fundBoardUpkeepEntries() = town().let { s ->
        val board = s.fundBoard(s.me(), FundBoardView(line = FundLine.UPKEEP))
        assertTrue(board.open!!.entries.first().startsWith("Rainy 14 · public school · ₱500"))
        shot("fund-board-upkeep") { FundBoardSheetView(board, phone = false, layout = it) {} }
    }

    @Test
    fun chiefDeskUpkeepDue() = town().let { s ->
        val desk = s.chiefDesk(s.me(), ChiefDeskView())
        assertTrue(desk.upkeep != null)
        shot("chief-desk-upkeep") { ChiefDeskSheetView(desk, it) {} }
    }

    @Test
    fun healthDeskClosed() = town().let { s ->
        val jobs = s.jobsBoard(s.me())
        assertTrue(jobs.post?.enabled == false)
        shot("jobs-health-desk-closed", tall = true) { JobsSheet(jobs, layout = it) {} }
    }
}
