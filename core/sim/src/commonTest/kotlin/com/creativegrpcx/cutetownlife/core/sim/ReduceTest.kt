package com.creativegrpcx.cutetownlife.core.sim

import com.creativegrpcx.cutetownlife.core.model.GameDate
import com.creativegrpcx.cutetownlife.core.model.Season
import kotlin.test.Test
import kotlin.test.assertEquals

class ReduceTest {
    @Test
    fun aNewGameStartsOnDryDayOneWith1500() {
        val state = GameState.new(seed = 1)
        assertEquals(GameDate.FIRST, state.date)
        assertEquals(1_500L, state.players.single().cash)
    }

    @Test
    fun sleepingMovesToTheNextDay() {
        var state = GameState.new(seed = 1)
        repeat(GameDate.DAYS_PER_SEASON) { state = reduce(state, Action.Sleep).state }
        assertEquals(Season.RAINY, state.date.season)
        assertEquals(1, state.date.dayOfSeason)
    }

    @Test
    fun payChangesCash() {
        val state = reduce(GameState.new(seed = 1), Action.Pay(-300)).state
        assertEquals(1_200L, state.players.single().cash)
    }
}
