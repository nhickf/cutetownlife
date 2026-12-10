package com.creativegrpcx.cutetownlife.feature.world

import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.test.ComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.runComposeUiTest
import com.creativegrpcx.cutetownlife.core.designsystem.CuteTownTheme
import com.creativegrpcx.cutetownlife.core.model.Clock
import com.creativegrpcx.cutetownlife.core.render.CollisionGrid
import com.creativegrpcx.cutetownlife.core.render.Tile
import com.creativegrpcx.cutetownlife.core.render.TiledMap
import com.creativegrpcx.cutetownlife.core.testing.FakeGameRepository
import java.io.File
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertTrue

/**
 * CTL-914: the tiles below are the studio's village-v1 (Nhick's wife's): the river runs down the east side with a dirt
 * road across it at rows 20 to 23 (the `Bridge` walkway), the pond sits south of it with the fishing dock running
 * down into it from its north bank (columns 46 and 47).
 *
 * CTL-870: Nhick walked into the river and couldn't cross the bridge. This drives the real screen on the real
 * village-v1.tmj with the joystick (a touch drag in the left half), the player starting beside the water: into the
 * river from both banks and into the pond from every side (the walk stops on the bank), across the bridge end to end
 * and out along the fishing dock (it goes). Fishing still reaches the water from the banks.
 */
@OptIn(ExperimentalTestApi::class)
class WaterWalkTest {
    private val village: String = File(repoRoot(), "docs/design/maps/village-v1.tmj").readText()

    private fun repoRoot(): File {
        System.getProperty("repoRoot")?.let { return File(it) }
        var dir: File? = File("").absoluteFile
        while (dir != null && !File(dir, "docs/plan").exists()) dir = dir.parentFile
        return dir ?: File("").absoluteFile
    }

    /** The real village with `player-start` moved to the centre of [start]; the other maps are the test maps. */
    private fun resources(start: Tile): WorldResources {
        check(PLAYER_START.containsMatchIn(village)) { "the village has no player-start" }
        val moved = village.replaceFirst(
            PLAYER_START,
            "\"name\": \"player-start\",\n     \"x\": ${start.x * 16 + 8},\n     \"y\": ${start.y * 16 + 8},",
        )
        return WorldResources { path ->
            if (path == "files/maps/village-v1.tmj") moved.encodeToByteArray() else TestMaps.read(path)
        }
    }

    /** Starts the world at [start] and pushes the joystick by ([dx], [dy]) for [ms]; the tile the ViewModel heard of. */
    private fun walk(start: Tile, dx: Float, dy: Float, ms: Long): Tile? {
        var end: Tile? = null
        runComposeUiTest {
            val world = WorldViewModel(slot = 1, game = FakeGameRepository(), resources = resources(start))
            setContent {
                CuteTownTheme {
                    val state by world.state.collectAsState()
                    WorldScreen(state, world::onAction)
                }
            }
            waitUntil(timeoutMillis = 5_000) { world.state.value.map?.id == "village-v1" }
            assertEquals(start, world.state.value.tile, "starts at $start")
            end = joystick(world, dx, dy, ms)
        }
        return end
    }

    private fun ComposeUiTest.joystick(world: WorldViewModel, dx: Float, dy: Float, ms: Long): Tile? {
        // The ViewModel may already hold the new arrival while the screen hasn't composed it: a touch then lands on the
        // old gesture handler, which restarts (keyed on the arrival's WalkState) and drops it. Let the screen catch up.
        waitForIdle()
        val map = onNodeWithTag(WORLD_TAG)
        mainClock.autoAdvance = false
        map.performTouchInput {
            down(Offset(width * 0.25f, height * 0.5f))
            moveBy(Offset(dx * width * 0.1f, dy * width * 0.1f))
        }
        mainClock.advanceTimeBy(ms)
        map.performTouchInput { up() }
        mainClock.advanceTimeBy(100)
        mainClock.autoAdvance = true
        waitForIdle()
        return world.state.value.tile
    }

    @Test
    fun theRiverStopsTheWalkOnTheWestBank() {
        assertEquals(Tile(51, 12), walk(Tile(50, 12), dx = 1f, dy = 0f, ms = 2_000))
    }

    @Test
    fun theRiverStopsTheWalkOnTheEastBank() {
        assertEquals(Tile(58, 12), walk(Tile(61, 12), dx = -1f, dy = 0f, ms = 2_000))
    }

    @Test
    fun thePondStopsTheWalkFromTheNorth() {
        assertEquals(Tile(43, 35), walk(Tile(43, 33), dx = 0f, dy = 1f, ms = 2_000))
    }

    @Test
    fun thePondStopsTheWalkFromTheSouth() {
        assertEquals(Tile(46, 41), walk(Tile(46, 43), dx = 0f, dy = -1f, ms = 2_000))
    }

    @Test
    fun thePondStopsTheWalkFromTheWest() {
        assertEquals(Tile(41, 38), walk(Tile(37, 38), dx = 1f, dy = 0f, ms = 2_000))
    }

    @Test
    fun theBridgeCrossesTheRiverWestToEast() {
        val end = assertNotNull(walk(Tile(47, 22), dx = 1f, dy = 0f, ms = 3_000))
        assertEquals(22, end.y)
        assertTrue(end.x >= 57, "over the bridge and off it on the east bank: $end")
    }

    @Test
    fun theBridgeCrossesTheRiverEastToWest() {
        val end = assertNotNull(walk(Tile(57, 22), dx = -1f, dy = 0f, ms = 3_000))
        assertEquals(22, end.y)
        assertTrue(end.x <= 50, "over the bridge and off it on the west bank: $end")
    }

    @Test
    fun theDockRunsOutOntoThePond() {
        assertEquals(Tile(46, 37), walk(Tile(46, 33), dx = 0f, dy = 1f, ms = 3_000))
    }

    @Test
    fun fishingStillReachesTheWaterFromTheBanks() {
        val map = TiledMap.parse("village-v1", village)
        val grid = CollisionGrid.of(map)
        for ((bank, spot) in listOf(
            Tile(51, 12) to "River",
            Tile(58, 12) to "River",
            Tile(43, 35) to "Pond",
            Tile(46, 41) to "Pond",
            Tile(41, 38) to "Pond",
            Tile(46, 37) to "Pond",
        )) {
            assertTrue(grid.isWalkable(bank), "$bank")
            val reach = assertNotNull(inReach(map, bank, Clock.at(6, 0)), "$bank")
            assertEquals(Verb.Fish to spot, reach.verb to reach.interactable?.name, "$bank")
        }
        // The crab traps sit on the dock, over the pond: used from their own tile.
        assertTrue(grid.isWalkable(Tile(47, 36)))
        assertEquals(Verb.Traps, inReach(map, Tile(47, 36), Clock.at(6, 0))?.verb)
    }
}
