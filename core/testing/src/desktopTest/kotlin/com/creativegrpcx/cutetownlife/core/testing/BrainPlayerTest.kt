package com.creativegrpcx.cutetownlife.core.testing

import com.creativegrpcx.cutetownlife.core.data.NewGame
import com.creativegrpcx.cutetownlife.core.model.GameDate
import com.creativegrpcx.cutetownlife.core.sim.Action
import com.creativegrpcx.cutetownlife.core.sim.Role
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import kotlinx.coroutines.runBlocking

/** CTL-1035: the brain plays the human's day through the repository, the screen's path. */
class BrainPlayerTest {
    @Test
    fun oneDayPlayedThroughAFakeRepositoryEndsInOneNight() {
        val repository = FakeGameRepository(playNeighbors = true)
        runBlocking { repository.newGame(1, NewGame(role = Role.VENDOR)) }
        val player = BrainPlayer(repository, Role.VENDOR, seed = 7)

        val nights = player.playDay()

        assertEquals(1, nights.size)
        assertEquals(GameDate.FIRST, nights.single().night)
        assertEquals(GameDate(2), repository.game.value!!.state.date)
        // Every action went through the repository: the day's plan, then bed.
        assertTrue(player.actedLastDay > 1)
        assertEquals(player.actedLastDay + player.refused, repository.acted.size)
        assertEquals(Action.Sleep, repository.acted.last())
        // The next day starts from the morning the repository holds.
        assertEquals(1, player.playDay().size)
        assertEquals(GameDate(3), repository.game.value!!.state.date)
    }
}
