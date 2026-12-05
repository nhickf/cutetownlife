package com.creativegrpcx.cutetownlife.feature.world

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.ImageComposeScene
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.Density
import androidx.compose.ui.use
import com.creativegrpcx.cutetownlife.core.designsystem.CuteTownTheme
import com.creativegrpcx.cutetownlife.core.model.Clock
import com.creativegrpcx.cutetownlife.core.sim.Action
import com.creativegrpcx.cutetownlife.core.sim.Balance
import com.creativegrpcx.cutetownlife.core.sim.GameState
import com.creativegrpcx.cutetownlife.core.sim.Job
import com.creativegrpcx.cutetownlife.core.sim.Player
import com.creativegrpcx.cutetownlife.core.sim.Role
import com.creativegrpcx.cutetownlife.core.sim.Skill
import com.creativegrpcx.cutetownlife.core.sim.level
import com.creativegrpcx.cutetownlife.core.sim.newSolo
import java.io.File
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue
import org.jetbrains.skia.EncodedImageFormat

/**
 * Renders the jobs board and a shift (CTL-810, D-204) to docs/screenshots/CTL-810, no atlas, on the engine's real
 * state: a worker at 12:40, the board in portrait and landscape, a shift done with a level-up, the working card and
 * the board after both shifts.
 */
class JobsScreenshotTest {
    private val out = File(System.getProperty("screenshotsOut") ?: "build/screenshots", "CTL-810").apply { mkdirs() }

    private fun shot(name: String, width: Int = 412, height: Int = 915, content: @Composable () -> Unit) {
        val png = ImageComposeScene(width = width, height = height, density = Density(1f)) {
            CuteTownTheme { Box(Modifier.fillMaxSize(), contentAlignment = Alignment.BottomCenter) { content() } }
        }.use { it.render().encodeToData(EncodedImageFormat.PNG)!!.bytes }
        val file = File(out, "$name.png")
        file.writeBytes(png)
        assertTrue(file.length() > 0)
    }

    private fun workerState(change: (Player) -> Player = { it }): Pair<GameState, Player> {
        val state = GameState.newSolo(seed = 1, role = Role.WORKER)
        val human = change(state.players.first { it.human }.copy(clock = Clock.at(12, 40), stamina = 100))
        return state.copy(players = state.players.map { if (it.id == human.id) human else it }) to human
    }

    private fun GameState.humanPlayer() = players.first { it.human }

    @Test
    fun rendersTheBoard() {
        val (state, player) = workerState()
        assertEquals(1, player.level(Skill.LABOR))
        assertEquals(0, player.shiftsToday)
        shot("jobs-board") { JobsSheet(state.jobsBoard(player)) {} }
    }

    @Test
    fun rendersTheBoardLandscape() {
        val (state, player) = workerState()
        shot("jobs-board-landscape", width = 1280, height = 800) { JobsSheet(state.jobsBoard(player)) {} }
    }

    @Test
    fun rendersAShiftDoneWithALevelUp() {
        val almost = (Balance.XP_FOR_LEVEL[1] - 1) * 1_000L
        val (state, before) = workerState { it.copy(skillMilliXp = it.skillMilliXp + (Skill.LABOR to almost)) }
        assertEquals(1, before.level(Skill.LABOR))
        val start = state.tunables.shiftStarts.getValue(Job.CONSTRUCTION).first { it >= before.clock }
        val waited = com.creativegrpcx.cutetownlife.core.sim.reduce(
            state,
            Action.Wait(start.minutes - before.clock.minutes),
        )
        assertNull(waited.rejection)
        val worked = com.creativegrpcx.cutetownlife.core.sim.reduce(waited.state, Action.WorkShift(Job.CONSTRUCTION))
        assertNull(worked.rejection)
        val after = worked.state.humanPlayer()
        assertEquals(2, after.level(Skill.LABOR))
        val card = shiftCard(1, Job.CONSTRUCTION, waited.state.humanPlayer(), after, worked.state)
        shot("shift-done-level-up") { ShiftDoneCard(card, onOk = {}) }
    }

    @Test
    fun rendersTheWorkingCard() {
        val (state, player) = workerState()
        val start = state.tunables.shiftStarts.getValue(Job.CONSTRUCTION).first { it >= player.clock }
        val waited = com.creativegrpcx.cutetownlife.core.sim.reduce(
            state,
            Action.Wait(start.minutes - player.clock.minutes),
        )
        val worked = com.creativegrpcx.cutetownlife.core.sim.reduce(waited.state, Action.WorkShift(Job.CONSTRUCTION))
        assertNull(worked.rejection)
        val card = shiftCard(1, Job.CONSTRUCTION, waited.state.humanPlayer(), worked.state.humanPlayer(), worked.state)
        shot("shift-working") { ShiftWorkingCard(card, progress = 0.4f, onSkip = {}) }
    }

    @Test
    fun rendersTheBoardAfterBothShifts() {
        val (state, player) = workerState { it.copy(shiftsToday = 2) }
        shot("jobs-both-shifts-done") { JobsSheet(state.jobsBoard(player)) {} }
    }
}
