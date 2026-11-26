package com.creativegrpcx.cutetownlife.core.sim

import com.creativegrpcx.cutetownlife.core.model.GameDate

/** The whole world at one moment. Immutable: every change goes through [reduce]. */
data class GameState(
    val date: GameDate = GameDate.FIRST,
    val cash: Long = STARTING_CASH,
    /** The [SeededRandom] state, saved so a loaded game rolls the same numbers. */
    val rngState: Int,
) {
    companion object {
        const val STARTING_CASH = 1_500L

        fun new(seed: Int): GameState = GameState(rngState = seed)
    }
}

/** Everything a player (or a bot) can do. The engine grows one action at a time. */
sealed interface Action {
    /** End the day. Resolution runs, then the next day starts. */
    data object Sleep : Action

    /** Money in (positive) or out (negative), already priced by the caller. */
    data class Pay(val amount: Long) : Action
}

/** The engine's single entry point: the same function runs offline, on the server and in the bots. */
fun reduce(state: GameState, action: Action): GameState = when (action) {
    Action.Sleep -> state.copy(date = state.date.next())
    is Action.Pay -> state.copy(cash = state.cash + action.amount)
}
