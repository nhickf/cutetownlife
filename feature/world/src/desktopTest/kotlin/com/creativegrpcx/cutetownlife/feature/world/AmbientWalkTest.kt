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
import com.creativegrpcx.cutetownlife.core.render.Tile
import com.creativegrpcx.cutetownlife.core.testing.FakeGameRepository
import java.io.File
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertTrue

/**
 * CTL-879: the ambient life never blocks the player or a tile. On the real screen and the real village the player
 * stands beside one of today's creatures and walks across its tile with the joystick: the ViewModel hears that tile
 * and the one past it.
 */
@OptIn(ExperimentalTestApi::class)
class AmbientWalkTest {
    private val village: String = File(designRepoRoot(), "docs/design/maps/village-v1.tmj").readText()

    private fun resources(start: Tile?): WorldResources {
        // Wherever the map puts it (CTL-914: the village comes from the studio), move `player-start` to [start].
        check(PLAYER_START.containsMatchIn(village)) { "the village has no player-start" }
        val text = start?.let {
            village.replaceFirst(
                PLAYER_START,
                "\"name\": \"player-start\",\n     \"x\": ${it.x * 16 + 8},\n     \"y\": ${it.y * 16 + 8},",
            )
        } ?: village
        return WorldResources { path ->
            if (path == "files/maps/village-v1.tmj") text.encodeToByteArray() else TestMaps.read(path)
        }
    }

    private fun ComposeUiTest.open(start: Tile?): WorldViewModel {
        val world = WorldViewModel(slot = 1, game = FakeGameRepository(), resources = resources(start))
        setContent {
            CuteTownTheme {
                val state by world.state.collectAsState()
                WorldScreen(state, world::onAction)
            }
        }
        waitUntil(timeoutMillis = 5_000) { world.state.value.map?.id == "village-v1" }
        return world
    }

    @Test
    fun walkingAcrossACreaturesTileIsNeverBlocked() {
        // Pass 1: today's life on the real village. Pass 2: start beside one of its creatures, walk across it.
        var life: AmbientLife? = null
        runComposeUiTest { life = open(null).state.value.ambient }
        val today = assertNotNull(life, "the village has ambient life outdoors")
        val map = RealMaps.map("village-v1")
        val grid = RealMaps.grid(map)
        val creatures = today.birds + today.chickens + today.butterflies + today.fireflies +
            today.pets.flatMap { listOf(it.bed, it.at) }
        val spot = assertNotNull(
            creatures.firstOrNull { t ->
                (-2..2).all { dx -> grid.isWalkable(Tile(t.x + dx, t.y)) && grid.doorAt(Tile(t.x + dx, t.y)) == null }
            },
            "a creature with open ground two tiles each side",
        )
        val heard = mutableSetOf<Tile>()
        runComposeUiTest {
            val world = open(Tile(spot.x - 2, spot.y))
            waitForIdle()
            mainClock.autoAdvance = false
            val node = onNodeWithTag(WORLD_TAG)
            node.performTouchInput {
                down(Offset(width * 0.25f, height * 0.5f))
                moveBy(Offset(width * 0.1f, 0f))
            }
            repeat(60) {
                mainClock.advanceTimeBy(50)
                world.state.value.tile?.let { heard += it }
            }
            node.performTouchInput { up() }
            mainClock.autoAdvance = true
            waitForIdle()
        }
        assertTrue(spot in heard, "the walk crossed the creature's tile $spot: $heard")
        assertTrue(Tile(spot.x + 1, spot.y) in heard, "and went on past it: $heard")
        assertEquals(setOf(spot.y), heard.map { it.y }.toSet())
    }
}
