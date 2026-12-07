package com.creativegrpcx.cutetownlife.feature.world

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.requiredSize
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.test.ComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.runComposeUiTest
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import com.creativegrpcx.cutetownlife.core.designsystem.CuteTownTheme
import com.creativegrpcx.cutetownlife.core.designsystem.LocalDesktopSheets
import com.creativegrpcx.cutetownlife.core.render.Tile
import com.creativegrpcx.cutetownlife.core.testing.FakeGameRepository
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotEquals
import kotlin.test.assertNotNull
import kotlin.test.assertTrue

/**
 * CTL-872: turning the phone keeps the game. The Android activity handles the rotation itself (the manifest's
 * configChanges, so the activity and its composition aren't rebuilt); here the same screen and its state holder (the
 * ViewModel) go from portrait to landscape and back: the day, the player's tile, an open sheet and the walker stay,
 * and the sheet moves from the bottom to the side panel.
 */
@OptIn(ExperimentalTestApi::class)
class RotationTest {
    private val game = FakeGameRepository()

    @Test
    fun turningThePhoneKeepsTheGame() = runComposeUiTest {
        val world = WorldViewModel(slot = 1, game = game, resources = TestMaps)
        var size by mutableStateOf(PORTRAIT)
        setContent {
            // Sheets as on a phone: from the bottom in portrait, the side panel in landscape.
            CompositionLocalProvider(LocalDesktopSheets provides false) {
                CuteTownTheme {
                    Box(Modifier.requiredSize(size)) {
                        val state by world.state.collectAsState()
                        WorldScreen(state, world::onAction)
                    }
                }
            }
        }
        waitUntil(timeoutMillis = 5_000) { world.state.value.map?.id == "village-v1" }
        val start = world.state.value.tile
        val walked = joystick(world, up = false)
        assertNotEquals(start, walked, "the joystick walks in portrait")
        val date = game.game.value!!.state.date

        world.onAction(WorldAction.OpenPhone)
        waitUntil(timeoutMillis = 5_000) { world.state.value.phone != null }
        waitForIdle()
        onNodeWithTag("sheet:bottom").assertExists()

        size = LANDSCAPE
        waitForIdle()
        val turned = world.state.value
        assertNotNull(turned.phone, "the open phone stays open")
        onNodeWithTag(PHONE_SHEET_TAG).assertExists()
        onNodeWithTag("sheet:side").assertExists()
        assertEquals(walked, turned.tile, "the player stays where it walked")
        assertEquals(date, game.game.value!!.state.date, "the day goes on")

        world.onAction(WorldAction.CloseSheet)
        waitUntil(timeoutMillis = 5_000) { world.state.value.phone == null }
        val again = assertNotNull(joystick(world, up = true))
        val from = assertNotNull(walked)
        // The walker carried on from where it stood (the bottom row): the push up brings it back about to the start.
        // Started afresh at the start, the same push would have run into the map's top row.
        assertTrue(again.y in 1 until from.y && again.x == from.x, "walked on from $from to $again (start $start)")

        size = PORTRAIT
        waitForIdle()
        assertEquals(again, world.state.value.tile, "and back to portrait")
    }

    /** Pushes the joystick up or down (a drag in the left half) for most of a second; the tile the ViewModel heard of. */
    private fun ComposeUiTest.joystick(world: WorldViewModel, up: Boolean): Tile? {
        waitForIdle()
        val map = onNodeWithTag(WORLD_TAG)
        mainClock.autoAdvance = false
        map.performTouchInput {
            down(Offset(width * 0.25f, height * 0.5f))
            moveBy(Offset(0f, if (up) -PUSH else PUSH))
        }
        mainClock.advanceTimeBy(800)
        map.performTouchInput { up() }
        mainClock.advanceTimeBy(100)
        mainClock.autoAdvance = true
        waitForIdle()
        return world.state.value.tile
    }

    private companion object {
        /** The same push in both shapes, past the knob's travel. */
        const val PUSH = 60f
        val PORTRAIT = DpSize(360.dp, 640.dp)
        val LANDSCAPE = DpSize(640.dp, 360.dp)
    }
}
