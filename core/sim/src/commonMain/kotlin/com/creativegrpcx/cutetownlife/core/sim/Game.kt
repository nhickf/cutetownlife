package com.creativegrpcx.cutetownlife.core.sim

import com.creativegrpcx.cutetownlife.core.model.GameDate
import kotlinx.serialization.Serializable

/** The whole world at one moment. Immutable: every change goes through [reduce]. Saved as-is by [SaveCodec]. */
@Serializable
data class GameState(
    val date: GameDate = GameDate.FIRST,
    /** One player for now; a list so multiplayer doesn't reshape saves later. */
    val players: List<Player>,
    /** The [SeededRandom] state, saved so a loaded game rolls the same numbers. */
    val rngState: Int,
) {
    companion object {
        const val STARTING_CASH = 1_500L

        fun new(seed: Int): GameState = GameState(
            players = listOf(Player(id = "p1", name = "Player", cash = STARTING_CASH)),
            rngState = seed,
        )
    }
}

/**
 * One person in the village. [inventory] maps an item id to a whole number of that item's units
 * (kg for KG items, pieces for PIECE items); there are no fractional kg in the state.
 */
@Serializable
data class Player(
    val id: String,
    val name: String,
    val cash: Long,
    val stamina: Int = MAX_STAMINA,
    val inventory: Map<String, Long> = emptyMap(),
) {
    companion object {
        const val MAX_STAMINA = 100
    }
}

/** Everything a player (or a bot) can do. The engine grows one action at a time. */
sealed interface Action {
    /** End the day. Resolution runs, then the next day starts. */
    data object Sleep : Action

    /** Money in (positive) or out (negative) for the first player, already priced by the caller. */
    data class Pay(val amount: Long) : Action
}

/** The engine's single entry point: the same function runs offline, on the server and in the bots. */
fun reduce(state: GameState, action: Action): GameState = when (action) {
    Action.Sleep -> state.copy(date = state.date.next())
    is Action.Pay -> state.updateFirstPlayer { it.copy(cash = it.cash + action.amount) }
}

private fun GameState.updateFirstPlayer(change: (Player) -> Player): GameState =
    copy(players = listOf(change(players.first())) + players.drop(1))
