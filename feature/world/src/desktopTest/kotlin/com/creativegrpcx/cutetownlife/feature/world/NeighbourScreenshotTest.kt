package com.creativegrpcx.cutetownlife.feature.world

import androidx.compose.ui.ImageComposeScene
import androidx.compose.ui.unit.Density
import androidx.compose.ui.use
import com.creativegrpcx.cutetownlife.core.data.NeighborStep
import com.creativegrpcx.cutetownlife.core.designsystem.CuteTownTheme
import com.creativegrpcx.cutetownlife.core.model.Clock
import com.creativegrpcx.cutetownlife.core.model.GameDate
import com.creativegrpcx.cutetownlife.core.render.PixelPoint
import com.creativegrpcx.cutetownlife.core.sim.Action
import com.creativegrpcx.cutetownlife.core.sim.Batch
import com.creativegrpcx.cutetownlife.core.sim.BoardOrder
import com.creativegrpcx.cutetownlife.core.sim.FishingSpot
import com.creativegrpcx.cutetownlife.core.sim.GameState
import com.creativegrpcx.cutetownlife.core.sim.Job
import com.creativegrpcx.cutetownlife.core.sim.OrderSide
import com.creativegrpcx.cutetownlife.core.sim.Role
import com.creativegrpcx.cutetownlife.core.sim.Stall
import com.creativegrpcx.cutetownlife.core.sim.StallListing
import com.creativegrpcx.cutetownlife.core.sim.Tier
import com.creativegrpcx.cutetownlife.core.sim.isNeighbor
import com.creativegrpcx.cutetownlife.core.sim.newSolo
import java.io.File
import kotlin.test.Test
import kotlin.test.assertTrue
import org.jetbrains.skia.EncodedImageFormat

/**
 * Renders the AI neighbours in the world (CTL-877) to docs/screenshots/CTL-877: the plaza with neighbours at their
 * stalls, the farm road at 07:00, a neighbour's talk box with its board order, and one mid-walk. The real village map,
 * hand-made steps, fake state; no atlas (placeholder boxes, no pack art).
 */
class NeighbourScreenshotTest {
    private val out = File(System.getProperty("screenshotsOut") ?: "build/screenshots", "CTL-877").apply { mkdirs() }
    private val village = RealMaps.map("village-v1")
    private val grid = RealMaps.grid(village)
    private val places = NeighbourPlaces(village, grid)

    private fun listing(item: String, qty: Long) =
        Stall(listOf(StallListing(item, listOf(Batch(qty, GameDate.FIRST)), Tier.FAIR, Clock.at(5, 0))))

    private val base: GameState = GameState.newSolo(seed = 3, role = Role.FARMER).let { s ->
        s.copy(
            players = s.players.map {
                when (it.role) {
                    Role.VENDOR -> if (it.isNeighbor) it.copy(stall = listing("tomato", 8)) else it
                    Role.BUTCHER -> if (it.isNeighbor) it.copy(stall = listing("egg", 20)) else it
                    Role.FISHER -> if (it.isNeighbor) it.copy(stall = listing("tilapia", 6)) else it
                    else -> it
                }
            },
        )
    }

    private fun idOf(role: Role) = base.players.first { it.isNeighbor && it.role == role }.id

    private fun steps(): List<NeighborStep> {
        val s = mutableListOf<NeighborStep>()
        for ((role, item, qty) in listOf(
            Triple(Role.VENDOR, "tomato", 8L),
            Triple(Role.BUTCHER, "egg", 20L),
            Triple(Role.FISHER, "tilapia", 6L),
        )) {
            val id = idOf(role)
            s += NeighborStep(id, Clock.at(5, 0), Clock.at(5, 10), Action.StockStall(item, qty, Tier.FAIR))
            s += NeighborStep(id, Clock.at(5, 10), Clock.at(5, 10), Action.Sleep)
        }
        val worker = base.players.firstOrNull { it.isNeighbor && it.role == Role.WORKER }?.id
        if (worker != null) {
            s += NeighborStep(worker, Clock.at(6, 58), Clock.at(9, 0), Action.WorkShift(Job.CONSTRUCTION))
            s += NeighborStep(worker, Clock.at(9, 0), Clock.at(9, 0), Action.Sleep)
        }
        return s
    }

    private fun at(clock: Clock) = neighboursAt(base, steps(), places, village, grid, clock)

    private fun state(clock: Clock, camera: PixelPoint, folks: List<NeighbourUi>) = WorldUiState(
        loading = false,
        hud = HudUi(clock.toString(), false, "Dry 1 · Mon", WeatherIcon.Clear, "₱1,000", 100, 100),
        map = village,
        arrival = Arrival(village.id, camera, 1),
        neighbours = folks,
    )

    private fun shot(name: String, width: Int, height: Int, state: WorldUiState) {
        val png = ImageComposeScene(width = width, height = height, density = Density(1f)) {
            CuteTownTheme { WorldScreen(state, {}) }
        }.use {
            it.render(0L)
            it.render(600_000_000L).encodeToData(EncodedImageFormat.PNG)!!.bytes
        }
        val file = File(out, name)
        file.writeBytes(png)
        assertTrue(file.length() > 0)
    }

    @Test
    fun marketStalls() {
        val folks = at(Clock.at(9, 0))
        val drawn = folks.filter { it.at != null && it.place == "stall" }
        assertTrue(drawn.size >= 2, "at stalls: $drawn")
        val camera = PixelPoint(536, 236)
        shot("market-stalls.png", 412, 915, state(Clock.at(9, 0), camera, folks))
        shot("market-stalls-landscape.png", 915, 412, state(Clock.at(9, 0), camera, folks))
    }

    @Test
    fun farmRoad() {
        val folks = at(Clock.at(7, 0))
        val walker = folks.firstOrNull { it.walking && it.at != null }
        println("07:00 neighbours: " + folks.map { "${it.name} ${it.place} walking=${it.walking} at=${it.at}" })
        val camera = walker?.at?.let { PixelPoint(it.x + 28, it.y + 20) } ?: PixelPoint(120, 280)
        shot("farm-road-0700.png", 412, 915, state(Clock.at(7, 0), camera, folks))
    }

    @Test
    fun walking() {
        // The first minute from 07:00 someone walks (CTL-914: the studio's village has shorter walks than 07:03 caught).
        val clock = checkNotNull(
            (0 until 180).map { Clock.at(7 + it / 60, it % 60) }
                .firstOrNull { c -> at(c).any { it.walking && it.at != null } },
        ) { "someone walks between 07:00 and 10:00" }
        val folks = at(clock)
        val walker = folks.first { it.walking && it.at != null }
        println("$clock neighbours: " + folks.map { "${it.name} ${it.place} walking=${it.walking} at=${it.at}" })
        val at = checkNotNull(walker.at)
        shot("walking.png", 412, 915, state(clock, PixelPoint(at.x + 24, at.y + 16), folks))
    }

    @Test
    fun talkBox() {
        val folks = at(Clock.at(9, 0))
        val fisher = folks.first { it.playerId == idOf(Role.FISHER) }
        assertTrue(fisher.at != null, "the fisher is at its stall")
        val withOrder = base.copy(
            board = listOf(BoardOrder(1, fisher.playerId, OrderSide.SELL, "tilapia", 4, 42, lastDay = 4)),
        )
        val talk = withOrder.neighbourTalkUi(fisher)
        println("talk line: ${talk.line} button=${talk.button}")
        assertTrue(talk.line.startsWith("Selling tilapia today, ₱"), talk.line)
        val at = fisher.at!!
        val s = state(Clock.at(9, 0), PixelPoint(at.x - 16, at.y + 40), folks).copy(neighbourTalk = talk)
        shot("talk-box.png", 412, 915, s)
        shot("talk-box-landscape.png", 915, 412, s)
    }
}
