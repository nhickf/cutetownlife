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
import com.creativegrpcx.cutetownlife.core.model.GameDate
import com.creativegrpcx.cutetownlife.core.render.Tile
import com.creativegrpcx.cutetownlife.core.testing.FakeGameRepository
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotEquals

/**
 * CTL-869 (P0): Nhick slept in the bed at home and woke unable to move. Waking at home after sleeping at home is a new
 * arrival on the same map: the walker's state starts afresh, and the touch gestures must steer that new state, not
 * the one from before the night. This drives the real screen with the joystick (a touch drag in the left half) after
 * each of several nights in the bed.
 */
@OptIn(ExperimentalTestApi::class)
class WakeWalkTest {
    private val game = FakeGameRepository()

    @Test
    fun theJoystickWalksAfterEveryNightInTheBed() = runComposeUiTest {
        val world = WorldViewModel(slot = 1, game = game, resources = TestMaps)
        setContent {
            CuteTownTheme {
                val state by world.state.collectAsState()
                WorldScreen(state, world::onAction)
            }
        }
        waitUntil(timeoutMillis = 5_000) { world.state.value.map?.id == "village-v1" }
        // In through the house door at (6, 2).
        for (x in 2..6) world.onAction(WorldAction.Moved(Tile(x, 2)))
        waitUntil(timeoutMillis = 5_000) { world.state.value.map?.id == "house-1" }
        assertNotEquals(Tile(3, 5), joystickUp(world), "the joystick walks on entering the house")

        for (night in 1..3) {
            // Beside the bed, and to bed.
            world.onAction(WorldAction.Moved(Tile(4, 3)))
            waitUntil(timeoutMillis = 5_000) { world.state.value.inReach?.verb == Verb.Sleep }
            world.onAction(WorldAction.Use)
            // In the morning the bed asks first (CTL-876).
            waitUntil(timeoutMillis = 5_000) { world.state.value.lateSleep != null }
            world.onAction(WorldAction.ConfirmLateSleep(sleep = true))
            waitUntil(timeoutMillis = 5_000) { world.state.value.night != null }
            assertEquals(GameDate(night + 1), game.game.value!!.state.date)
            world.onAction(WorldAction.DismissNight)
            if (world.state.value.landfall != null) world.onAction(WorldAction.DismissLandfall)
            world.onAction(WorldAction.DismissMorning)
            // A stray at the door from play day 3 (CTL-908) is a card too: answered with Not now.
            waitForIdle()
            if (world.state.value.stray != null) world.onAction(WorldAction.PostponeStray)
            waitForIdle()
            assertEquals(Tile(4, 3), world.state.value.tile, "night $night: woken beside the bed")
            assertNotEquals(Tile(4, 3), joystickUp(world), "night $night: the joystick walks after waking")
        }
    }

    /** Pushes the joystick up (a drag in the left half) for most of a second; the tile the ViewModel heard of. */
    private fun ComposeUiTest.joystickUp(world: WorldViewModel): Tile? {
        // The ViewModel may already hold the new arrival while the screen hasn't composed it: a touch then lands on the
        // old gesture handler, which restarts (keyed on the arrival's WalkState) and drops it. Let the screen catch up.
        waitForIdle()
        val map = onNodeWithTag(WORLD_TAG)
        mainClock.autoAdvance = false
        map.performTouchInput {
            down(Offset(width * 0.25f, height * 0.5f))
            moveBy(Offset(0f, -height * 0.1f))
        }
        mainClock.advanceTimeBy(800)
        map.performTouchInput { up() }
        mainClock.advanceTimeBy(100)
        mainClock.autoAdvance = true
        waitForIdle()
        return world.state.value.tile
    }
}
