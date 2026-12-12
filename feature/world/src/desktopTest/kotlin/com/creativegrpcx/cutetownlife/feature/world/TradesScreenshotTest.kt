package com.creativegrpcx.cutetownlife.feature.world

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Alignment
import androidx.compose.ui.ImageComposeScene
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.Density
import androidx.compose.ui.use
import com.creativegrpcx.cutetownlife.core.designsystem.CuteTownTheme
import com.creativegrpcx.cutetownlife.core.designsystem.LocalDesktopSheets
import com.creativegrpcx.cutetownlife.core.model.Clock
import com.creativegrpcx.cutetownlife.core.model.FurnitureKind
import com.creativegrpcx.cutetownlife.core.render.Atlas
import com.creativegrpcx.cutetownlife.core.sim.Balance
import com.creativegrpcx.cutetownlife.core.sim.GameState
import com.creativegrpcx.cutetownlife.core.sim.HeldTool
import com.creativegrpcx.cutetownlife.core.sim.Placement
import com.creativegrpcx.cutetownlife.core.sim.Player
import com.creativegrpcx.cutetownlife.core.sim.Role
import com.creativegrpcx.cutetownlife.core.sim.Skill
import com.creativegrpcx.cutetownlife.core.sim.Tool
import com.creativegrpcx.cutetownlife.core.sim.TradesCourse
import com.creativegrpcx.cutetownlife.core.sim.catalog.ItemIds
import com.creativegrpcx.cutetownlife.core.sim.newSolo
import java.io.File
import kotlin.test.Test
import kotlin.test.assertTrue
import org.jetbrains.skia.EncodedImageFormat

/**
 * Renders the Trades screens (CTL-1019) to docs/screenshots/CTL-1019, portrait (412 x 915, store sheets 412 x 1400)
 * and landscape (915 x 412), Light, placeholder art only.
 */
class TradesScreenshotTest {
    private val out = File(repoRoot(), "docs/screenshots/CTL-1019").apply { mkdirs() }
    private val atlas = Atlas.Placeholder

    private fun repoRoot(): File {
        System.getProperty("repoRoot")?.let { return File(it) }
        var dir: File? = File("").absoluteFile
        while (dir != null && !File(dir, "docs/plan").exists()) dir = dir.parentFile
        return dir ?: File("").absoluteFile
    }

    private fun GameState.me() = players.first { it.human }

    private fun with(change: (Player) -> Player): GameState {
        val s = GameState.newSolo(seed = 1, role = Role.WORKER)
        val human = change(s.players.first { it.human }.copy(clock = Clock.at(10, 20), cash = 24_480))
        return s.copy(players = s.players.map { if (it.id == human.id) human else it })
    }

    private fun Player.trades(level: Int) =
        copy(skillMilliXp = skillMilliXp + (Skill.TRADES to Balance.XP_FOR_LEVEL[level - 1] * 1_000L))

    private fun Player.labor(level: Int) =
        copy(skillMilliXp = skillMilliXp + (Skill.LABOR to Balance.XP_FOR_LEVEL[level - 1] * 1_000L))

    private fun shot(name: String, tall: Boolean = false, content: @Composable () -> Unit) =
        listOf(false, true).forEach { landscape ->
            val (w, h) = if (landscape) 915 to 412 else 412 to (if (tall) 1400 else 915)
            val png = ImageComposeScene(width = w, height = h, density = Density(1f)) {
                CompositionLocalProvider(LocalDesktopSheets provides landscape) {
                    CuteTownTheme {
                        val align = if (tall) Alignment.BottomCenter else Alignment.Center
                        Box(Modifier.fillMaxSize(), contentAlignment = align) { content() }
                    }
                }
            }.use { it.render().encodeToData(EncodedImageFormat.PNG)!!.bytes }
            val file = File(out, "$name-${if (landscape) "landscape" else "portrait"}.png")
            file.writeBytes(png)
            assertTrue(file.length() > 0)
        }

    @Test
    fun rendersTheCourseIntro() {
        val s = with { it.labor(2) }
        shot("course-card-intro") { TradesCoursePanel(s.tradesCourseUi(s.me()), {}) }
    }

    @Test
    fun rendersTheCourseBlocked() {
        val s = with { it }
        shot("course-card-blocked") { TradesCoursePanel(s.tradesCourseUi(s.me()), {}) }
    }

    @Test
    fun rendersTheCourseEnrolled() {
        val s0 = with { it.labor(2) }
        val s = s0.copy(
            players = s0.players.map {
                if (it.human) it.copy(trades = TradesCourse(enrolledOn = s0.date.day, classesDone = 1)) else it
            },
        )
        shot("course-card-enrolled") { TradesCoursePanel(s.tradesCourseUi(s.me()), {}) }
    }

    @Test
    fun rendersTheWorkbench() {
        val s0 = with {
            it.trades(2).copy(
                inventory = it.inventory.add(ItemIds.LUMBER, 5, GameState.newSolo(seed = 1, role = Role.WORKER).date),
                tools = it.tools + (Tool.HOE to HeldTool(condition = 40)),
                trades = TradesCourse(enrolledOn = 1, classesDone = 3, lastClassOn = 1, certifiedOn = 1),
                furniture = it.furniture.copy(
                    placed = it.furniture.placed + Placement(FurnitureKind.WORKBENCH, 2, 2),
                ),
            )
        }
        shot("workbench-sheet", tall = true) { WorkbenchSheetView(s0.workbenchUi(s0.me()), atlas) {} }
    }

    private fun builtTable(p: Player) = p.copy(
        furniture = p.furniture.copy(
            box = p.furniture.box + (FurnitureKind.TABLE to 1),
            built = p.furniture.built + (FurnitureKind.TABLE to 1),
        ),
    )

    @Test
    fun rendersTheFurnitureSell() {
        val s = with { builtTable(it) }
        shot("store-furniture-sell", tall = true) {
            val sheet = s.storeSheet(s.me(), StoreTab.Furniture)
            StoreSheetView(
                sheet.copy(rows = sheet.rows.filter { "Table" in it.name || "Workbench" in it.name }),
                atlas,
            ) {}
        }
    }

    @Test
    fun rendersTheMaterials() {
        val s = with { it }
        shot("store-tools-materials", tall = true) {
            val sheet = s.storeSheet(s.me(), StoreTab.Tools, materials = mapOf(ItemIds.LUMBER to 5))
            StoreSheetView(sheet.copy(rows = sheet.rows.filter { it.item is StoreItem.Material }), atlas) {}
        }
    }
}
