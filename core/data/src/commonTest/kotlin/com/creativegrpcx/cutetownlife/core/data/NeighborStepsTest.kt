package com.creativegrpcx.cutetownlife.core.data

import com.creativegrpcx.cutetownlife.core.model.GameDate
import com.creativegrpcx.cutetownlife.core.saves.SaveStore
import com.creativegrpcx.cutetownlife.core.sim.Action
import com.creativegrpcx.cutetownlife.core.sim.isNeighbor
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertTrue
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.runTest
import okio.Path.Companion.toPath
import okio.fakefilesystem.FakeFileSystem

/** CTL-877: the running game lists today's neighbor steps, each morning anew, and none for a day loaded mid-way. */
class NeighborStepsTest {
    private val fs = FakeFileSystem()
    private val root = "/data/saves".toPath()

    private fun TestScope.repository() = DefaultGameRepository(
        store = SaveStore(fs, root),
        dispatcher = StandardTestDispatcher(testScheduler),
        seeds = { 7 },
    )

    @Test
    fun eachMorningPublishesTheNeighborsDay() = runTest {
        val repository = repository()
        repository.newGame(slot = 1)
        val day1 = assertNotNull(repository.game.value)
        val neighbors = day1.state.players.filter { it.isNeighbor }.map { it.id }.toSet()
        assertTrue(day1.neighborSteps.isNotEmpty())
        assertEquals(neighbors, day1.neighborSteps.map { it.playerId }.toSet())
        // Each neighbor's steps run forward on its clock and end with going to bed.
        day1.neighborSteps.groupBy { it.playerId }.forEach { (id, steps) ->
            steps.zipWithNext().forEach { (a, b) -> assertTrue(a.until <= b.from, "$id: $a then $b") }
            assertEquals(Action.Sleep, steps.last().action, id)
        }
        // The human's own actions are never steps.
        repository.act(Action.Walk(30))
        assertEquals(day1.neighborSteps, repository.game.value!!.neighborSteps)

        repository.act(Action.Sleep)
        val day2 = repository.game.value!!
        assertEquals(GameDate(2), day2.state.date)
        assertTrue(day2.neighborSteps.isNotEmpty())
        assertTrue(day2.neighborSteps != day1.neighborSteps)

        // A save opened after the neighbors played has no steps for the day: they played before it was opened.
        val relaunched = repository()
        relaunched.open(1)
        assertEquals(emptyList(), relaunched.game.value!!.neighborSteps)
    }
}
