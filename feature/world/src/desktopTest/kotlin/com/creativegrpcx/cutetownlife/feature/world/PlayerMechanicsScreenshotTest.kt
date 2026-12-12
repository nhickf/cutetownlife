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
import com.creativegrpcx.cutetownlife.core.designsystem.SheetLayout
import com.creativegrpcx.cutetownlife.core.model.Clock
import com.creativegrpcx.cutetownlife.core.render.Atlas
import com.creativegrpcx.cutetownlife.core.sim.Action
import com.creativegrpcx.cutetownlife.core.sim.Balance
import com.creativegrpcx.cutetownlife.core.sim.GameState
import com.creativegrpcx.cutetownlife.core.sim.Player
import com.creativegrpcx.cutetownlife.core.sim.PlayerAction
import com.creativegrpcx.cutetownlife.core.sim.Role
import com.creativegrpcx.cutetownlife.core.sim.Skill
import com.creativegrpcx.cutetownlife.core.sim.TradesCourse
import com.creativegrpcx.cutetownlife.core.sim.Vehicle
import com.creativegrpcx.cutetownlife.core.sim.VehicleKind
import com.creativegrpcx.cutetownlife.core.sim.catalog.ItemIds
import com.creativegrpcx.cutetownlife.core.sim.newSolo
import com.creativegrpcx.cutetownlife.core.sim.reduce
import java.io.File
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertTrue
import org.jetbrains.skia.EncodedImageFormat
import org.jetbrains.skia.Image

/**
 * Player mechanics on screen (CTL-1021) to docs/screenshots/CTL-1021, portrait 412 x 915 and landscape 915 x 412:
 * the breakdown card's Ask a player button (and its asked state) and the jobs board's "Fix Mara's tricycle" card.
 * Real engine state; icons from our art sheet in git, no pack art.
 */
class PlayerMechanicsScreenshotTest {
    private val out = File(repoRoot(), "docs/screenshots/CTL-1021").apply { mkdirs() }

    private fun repoRoot(): File {
        System.getProperty("repoRoot")?.let { return File(it) }
        var dir: File? = File("").absoluteFile
        while (dir != null && !File(dir, "docs/plan").exists()) dir = dir.parentFile
        return dir ?: File("").absoluteFile
    }

    private val atlas: Atlas by lazy {
        val dir = File(repoRoot(), "docs/design/atlas")
        val image = Image.makeFromEncoded(File(dir, "our-art-v34.png").readBytes()).toComposeImageBitmap()
        val sprites = Atlas.parse(File(dir, "our-art-v34.json").readText())
            .filterKeys { it.startsWith("Emote/") || it.startsWith("Mark/") || it.startsWith("Icon/") }
        Atlas(image = image, sprites = sprites)
    }

    /** You (certified, Trades 2, a spare part) and Mara (p9) with a broken tricycle. */
    private fun world(asked: Boolean): Pair<GameState, Player> {
        val s = GameState.newSolo(seed = 1, role = Role.FARMER)
        val you = s.players.first { it.human }.copy(clock = Clock.at(9, 0), stamina = 100)
        val mara = you.copy(
            id = "p9",
            name = "Mara",
            role = Role.VENDOR,
            deviceId = "d-p9",
            trades = null,
            inventory = you.inventory,
            vehicles = mapOf(VehicleKind.TRICYCLE to Vehicle(VehicleKind.TRICYCLE, condition = 30, broken = true)),
        )
        val certified = you.copy(
            trades = TradesCourse(enrolledOn = 1, classesDone = 3, lastClassOn = 1, certifiedOn = 3),
            skillMilliXp = you.skillMilliXp + (Skill.TRADES to Balance.XP_FOR_LEVEL[1] * 1_000),
            inventory = you.inventory.add(ItemIds.SPARE_PARTS, 2, s.date),
        )
        var state = s.copy(players = s.players.map { if (it.id == you.id) certified else it } + mara)
        if (asked) state = reduce(state, PlayerAction("p9", Action.AskForMechanic(VehicleKind.TRICYCLE))).state
        return state to certified
    }

    private fun shot(name: String, content: @Composable (SheetLayout) -> Unit) = listOf(false, true).forEach { land ->
        val (w, h) = if (land) 915 to 412 else 412 to 915
        val png = ImageComposeScene(width = w, height = h, density = Density(1f)) {
            CompositionLocalProvider(LocalDesktopSheets provides false) {
                CuteTownTheme {
                    Box(
                        Modifier.fillMaxSize().background(Primitives.Leaf500),
                        contentAlignment = if (land) Alignment.Center else Alignment.BottomCenter,
                    ) { content(if (land) SheetLayout.Side else SheetLayout.Bottom) }
                }
            }
        }.use { it.render(0L).encodeToData(EncodedImageFormat.PNG)!!.bytes }
        val file = File(out, "$name-${if (land) "landscape" else "portrait"}.png")
        file.writeBytes(png)
        assertTrue(file.length() > 0)
    }

    private fun card(asked: Boolean): BreakdownCardUi {
        val (state, _) = world(asked)
        val mara = state.players.first { it.id == "p9" }
        return assertNotNull(state.breakdownCard(mara, listOf(VehicleKind.TRICYCLE), onServer = true))
    }

    @Test
    fun breakdownCardAskAPlayer() {
        val ui = card(asked = false)
        assertEquals("Ask a player · ₱250", ui.askPlayer)
        shot("breakdown-ask-a-player") { BreakdownCardPanel(ui, onAction = {}) }
    }

    @Test
    fun breakdownCardAsked() {
        val ui = card(asked = true)
        assertTrue(ui.asked)
        shot("breakdown-asked") { BreakdownCardPanel(ui, onAction = {}) }
    }

    @Test
    fun boardWithPlayersVehicleRepair() {
        val (state, me) = world(asked = true)
        val requests = state.requestsView(me)
        assertEquals("Fix Mara's tricycle", requests.open.single().title)
        val board = state.jobsBoard(me).copy(tab = JobsTab.Requests, requests = requests)
        shot("board-fix-maras-tricycle") { layout -> JobsSheet(board, atlas, layout) {} }
    }
}
