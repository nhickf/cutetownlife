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
        val spawn = "\"name\": \"player-start\",\n     \"x\": 88,\n     \"y\": 264,"
        check(spawn in village) { "the village's player-start moved: update this test" }
        val moved = village.replace(
            spawn,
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
        assertEquals(Tile(46, 20), walk(Tile(44, 20), dx = 1f, dy = 0f, ms = 2_000))
    }

    @Test
    fun theRiverStopsTheWalkOnTheEastBank() {
        assertEquals(Tile(53, 20), walk(Tile(55, 20), dx = -1f, dy = 0f, ms = 2_000))
    }

    @Test
    fun thePondStopsTheWalkFromTheNorth() {
        assertEquals(Tile(57, 35), walk(Tile(57, 33), dx = 0f, dy = 1f, ms = 2_000))
    }

    @Test
    fun thePondStopsTheWalkFromTheSouth() {
        assertEquals(Tile(56, 47), walk(Tile(56, 47), dx = 0f, dy = -1f, ms = 2_000))
    }

    @Test
    fun thePondStopsTheWalkFromTheWest() {
        assertEquals(Tile(53, 40), walk(Tile(53, 40), dx = 1f, dy = 0f, ms = 2_000))
    }

    @Test
    fun theBridgeCrossesTheRiverWestToEast() {
        val end = assertNotNull(walk(Tile(44, 31), dx = 1f, dy = 0f, ms = 3_000))
        assertEquals(31, end.y)
        assertTrue(end.x >= 54, "over the bridge and off it on the east bank: $end")
    }

    @Test
    fun theBridgeCrossesTheRiverEastToWest() {
        val end = assertNotNull(walk(Tile(55, 31), dx = -1f, dy = 0f, ms = 3_000))
        assertEquals(31, end.y)
        assertTrue(end.x <= 45, "over the bridge and off it on the west bank: $end")
    }

    @Test
    fun theDockRunsOutOntoThePond() {
        assertEquals(Tile(58, 40), walk(Tile(58, 47), dx = 0f, dy = -1f, ms = 3_000))
    }

    @Test
    fun fishingStillReachesTheWaterFromTheBanks() {
        val map = TiledMap.parse("village-v1", village)
        val grid = CollisionGrid.of(map)
        for ((bank, spot) in listOf(
            Tile(46, 20) to "River",
            Tile(53, 20) to "River",
            Tile(57, 35) to "Pond",
            Tile(56, 47) to "Pond",
            Tile(53, 40) to "Pond",
            Tile(58, 40) to "Pond",
        )) {
            assertTrue(grid.isWalkable(bank), "$bank")
            val reach = assertNotNull(inReach(map, bank, Clock.at(6, 0)), "$bank")
            assertEquals(Verb.Fish to spot, reach.verb to reach.interactable?.name, "$bank")
        }
        // The crab traps on the river's west bank are still in reach from the bank.
        assertEquals(Verb.Traps, inReach(map, Tile(46, 38), Clock.at(6, 0))?.verb)
    }
}
