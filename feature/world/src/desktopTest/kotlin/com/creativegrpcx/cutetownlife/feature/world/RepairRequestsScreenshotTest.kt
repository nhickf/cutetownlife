package com.creativegrpcx.cutetownlife.feature.world

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.ImageComposeScene
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.toComposeImageBitmap
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import androidx.compose.ui.use
import com.creativegrpcx.cutetownlife.core.designsystem.CuteTownTheme
import com.creativegrpcx.cutetownlife.core.designsystem.Primitives
import com.creativegrpcx.cutetownlife.core.designsystem.SheetLayout
import com.creativegrpcx.cutetownlife.core.designsystem.ThemeMode
import com.creativegrpcx.cutetownlife.core.model.Clock
import com.creativegrpcx.cutetownlife.core.render.Atlas
import com.creativegrpcx.cutetownlife.core.sim.Balance
import com.creativegrpcx.cutetownlife.core.sim.GameState
import com.creativegrpcx.cutetownlife.core.sim.Player
import com.creativegrpcx.cutetownlife.core.sim.Request
import com.creativegrpcx.cutetownlife.core.sim.RequestKind
import com.creativegrpcx.cutetownlife.core.sim.Role
import com.creativegrpcx.cutetownlife.core.sim.Skill
import com.creativegrpcx.cutetownlife.core.sim.TradesCourse
import com.creativegrpcx.cutetownlife.core.sim.catalog.ItemIds
import com.creativegrpcx.cutetownlife.core.sim.newSolo
import java.io.File
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue
import org.jetbrains.skia.EncodedImageFormat
import org.jetbrains.skia.Image

/**
 * Renders repair requests on screen (CTL-1020) to docs/screenshots/CTL-1020 from the engine's real state: the jobs
 * board with REPAIR cards (one certified player's, one not), and the context button's Repair at the place (ready, and
 * Disabled for a missing spare part); each in Light and Dusk, phone portrait and landscape. Icons from our art sheet in
 * git (v34); portraits are placeholders.
 */
class RepairRequestsScreenshotTest {
    private val out = File(System.getProperty("screenshotsOut") ?: "build/screenshots", "CTL-1020").apply { mkdirs() }
    private val docs = File(System.getProperty("screenshotsOut") ?: "../../docs/screenshots").parentFile

    private val atlas: Atlas by lazy {
        val dir = File(docs, "design/atlas")
        val image = Image.makeFromEncoded(File(dir, "our-art-v34.png").readBytes()).toComposeImageBitmap()
        val sprites = Atlas.parse(File(dir, "our-art-v34.json").readText())
            .filterKeys { it.startsWith("Emote/") || it.startsWith("Mark/") || it.startsWith("Icon/") }
        Atlas(image = image, sprites = sprites)
    }

    /** A farmer at 09:00, Rosa's water pump at the plaza and Mel's radio at the market on the board. */
    private val start: Pair<GameState, Player> = run {
        val state = GameState.newSolo(seed = 1, role = Role.FARMER)
        val me = state.players.first { it.human }
        val day = state.date.day
        fun repair(id: Int, who: String, thing: String, place: String, pay: Long) = Request(
            id = id,
            kind = RequestKind.REPAIR,
            requester = who,
            itemId = thing,
            count = 0,
            pay = pay,
            postedOn = day,
            dueDay = day + 2,
            place = place,
        )
        val human = me.copy(clock = Clock.at(9, 0))
        state.copy(
            players = state.players.map { if (it.id == human.id) human else it },
            requests = listOf(repair(1, "rosa", "water_pump", "Plaza", 520), repair(2, "mel", "radio", "Market", 410)),
            nextRequestId = 3,
        ) to human
    }

    /** The same player certified at Trades 2 with a spare part. */
    private fun certified(player: Player, state: GameState, parts: Long = 1): Player = player.copy(
        trades = TradesCourse(enrolledOn = 1, classesDone = 3, lastClassOn = 1, certifiedOn = 1),
        skillMilliXp = player.skillMilliXp + (Skill.TRADES to Balance.XP_FOR_LEVEL[1] * 1_000),
        inventory = if (parts > 0) player.inventory.add(ItemIds.SPARE_PARTS, parts, state.date) else player.inventory,
    )

    private fun GameState.with(player: Player) = copy(players = players.map { if (it.id == player.id) player else it })

    private fun shot(name: String, mode: ThemeMode, portrait: Boolean, content: @Composable (SheetLayout) -> Unit) {
        val (width, height) = if (portrait) 412 to 915 else 915 to 412
        val png = ImageComposeScene(width = width, height = height, density = Density(1f)) {
            CuteTownTheme(mode = mode) {
                Box(Modifier.fillMaxSize().background(Primitives.Leaf500), contentAlignment = Alignment.BottomCenter) {
                    content(if (portrait) SheetLayout.Bottom else SheetLayout.Side)
                }
            }
        }.use { it.render(0L).encodeToData(EncodedImageFormat.PNG)!!.bytes }
        val file = File(
            out,
            "$name-${if (mode == ThemeMode.Light) "light" else "dusk"}-${if (portrait) "portrait" else "landscape"}.png",
        )
        file.writeBytes(png)
        assertTrue(file.length() > 0)
    }

    private fun eachMode(name: String, content: @Composable (SheetLayout) -> Unit) {
        for (mode in listOf(ThemeMode.Light, ThemeMode.Dusk)) {
            for (portrait in listOf(true, false)) shot(name, mode, portrait, content)
        }
    }

    @Test
    fun boardWithRepairCardsNotCertified() {
        val (state, player) = start
        val board = state.jobsBoard(player).copy(tab = JobsTab.Requests, requests = state.requestsView(player))
        val cards = assertNotNull(board.requests).open
        assertTrue(cards.all { it.repair && it.note == "Needs the Trades course" && it.canTake })
        eachMode("board-repair-not-certified") { layout -> JobsSheet(board, atlas, layout) {} }
    }

    @Test
    fun boardWithRepairCardsCertified() {
        val (base, me) = start
        val player = certified(me, base)
        val state = base.with(player)
        val board = state.jobsBoard(player).copy(tab = JobsTab.Requests, requests = state.requestsView(player))
        assertTrue(assertNotNull(board.requests).open.all { it.note == null })
        eachMode("board-repair-certified") { layout -> JobsSheet(board, atlas, layout) {} }
    }

    @Test
    fun repairButtonAtThePlace() {
        val (base, me) = start
        val player = certified(me, base)
        val taken = base.with(player).copy(requests = base.requests.map { it.copy(takenBy = player.id) })
        val ready = assertNotNull(taken.repairVerb(player, "Plaza"))
        assertEquals(Verb.Repair, ready.verb)
        assertNull(ready.blocked)
        val noPart = certified(me, base, parts = 0)
        val blocked = assertNotNull(taken.with(noPart).repairVerb(noPart, "Plaza"))
        assertEquals("Needs a spare part", blocked.blocked?.label)
        val uncertified = assertNotNull(base.copy(requests = taken.requests).repairVerb(me, "Plaza"))
        assertEquals("Not certified", uncertified.blocked?.label)
        eachMode("repair-button") {
            Row(
                Modifier.fillMaxSize().padding(24.dp),
                horizontalArrangement = Arrangement.spacedBy(24.dp, Alignment.CenterHorizontally),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                ContextButton(ready, "", atlas, keyHint = false, onClick = {})
                ContextButton(blocked, "", atlas, keyHint = false, onClick = {})
                ContextButton(uncertified, "", atlas, keyHint = false, onClick = {})
            }
        }
    }
}
