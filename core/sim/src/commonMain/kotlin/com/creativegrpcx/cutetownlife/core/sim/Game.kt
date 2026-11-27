package com.creativegrpcx.cutetownlife.core.sim

import com.creativegrpcx.cutetownlife.core.model.Clock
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

        /** A new game with one player at 05:00 on day 1. */
        fun new(seed: Int): GameState = GameState(
            players = listOf(Player(id = "p1", name = "Player", cash = STARTING_CASH)),
            rngState = seed,
        )
    }
}

/**
 * One person in the village. [inventory] maps an item id to a whole number of that item's units
 * (kg for KG items, pieces for PIECE items); there are no fractional kg in the state.
 * [clock] is the player's time today. [mustChooseWake] is set the morning after passing out, until
 * [Action.ChooseWake] is played; every other activity is refused until then.
 */
@Serializable
data class Player(
    val id: String,
    val name: String,
    val cash: Long,
    val stamina: Int = Balance.MAX_STAMINA,
    val inventory: Map<String, Long> = emptyMap(),
    val clock: Clock = Clock.DAY_START,
    val mustChooseWake: Boolean = false,
)

/** How a player who passed out recovers the next morning. */
enum class WakeChoice {
    /** Pay the healer (a share of cash, capped) and wake with full stamina. */
    HEALER,

    /** Free, but wake with less stamina. */
    REST,
}

/** Everything a player (or a bot) can do. The engine grows one action at a time. Acts on the first player. */
sealed interface Action {
    /** Go to bed: the night resolves and the player wakes at 05:00, with less stamina after midnight. */
    data object Sleep : Action

    /** Spend [minutes] on the clock without stamina, for walking between places (the caller knows the distance). */
    data class Walk(val minutes: Int) : Action

    /** The morning after passing out: pick how to recover. */
    data class ChooseWake(val choice: WakeChoice) : Action

    /** Money in (positive) or out (negative) for the first player, already priced by the caller. */
    data class Pay(val amount: Long) : Action
}

/** Why [reduce] refused an action. The state is unchanged when one is returned. */
sealed interface Rejection {
    /** The action needs [needed] stamina and the player has [available]. */
    data class NotEnoughStamina(val needed: Int, val available: Int) : Rejection

    /** The action would end after 02:00. */
    data class TooLate(val wouldEndAt: Int) : Rejection

    /** The player passed out and has to play [Action.ChooseWake] first. */
    data object WakeChoicePending : Rejection

    /** [Action.ChooseWake] when the player didn't pass out. */
    data object NoWakeChoicePending : Rejection

    /** A walk of zero or negative minutes. */
    data object InvalidMinutes : Rejection
}

/** What [reduce] returns: the next state, or the same state and the [rejection] that refused the action. */
data class Outcome(val state: GameState, val rejection: Rejection? = null) {
    val accepted: Boolean get() = rejection == null
}

/** The engine's single entry point: the same function runs offline, on the server and in the bots. */
fun reduce(state: GameState, action: Action): Outcome {
    val player = state.players.first()
    if (player.mustChooseWake && action !is Action.ChooseWake && action !is Action.Pay) {
        return state.reject(Rejection.WakeChoicePending)
    }
    return when (action) {
        Action.Sleep -> {
            val wakeStamina = if (player.clock.isAfterMidnight) Balance.LATE_SLEEP_STAMINA else Balance.MAX_STAMINA
            Outcome(state.endDay().updateFirstPlayer { it.copy(stamina = wakeStamina) })
        }

        is Action.Walk ->
            if (action.minutes < 1) state.reject(Rejection.InvalidMinutes) else state.spend(Cost(action.minutes, 0))

        is Action.ChooseWake -> state.chooseWake(action.choice)

        is Action.Pay -> Outcome(state.updateFirstPlayer { it.copy(cash = it.cash + action.amount) })
    }
}

/**
 * Charges [cost] to the first player. Refused if it would end after 02:00 or needs more stamina than is left.
 * Ending exactly at 02:00 or at 0 stamina is allowed, and the player passes out: the day ends.
 */
internal fun GameState.spend(cost: Cost): Outcome {
    val player = players.first()
    val endsAt = player.clock.minutes + cost.minutes
    if (endsAt > Clock.DAY_LENGTH) return reject(Rejection.TooLate(endsAt))
    if (cost.stamina > player.stamina) return reject(Rejection.NotEnoughStamina(cost.stamina, player.stamina))
    val after = player.copy(clock = player.clock + cost.minutes, stamina = player.stamina - cost.stamina)
    return if (after.clock == Clock.DAY_END || after.stamina == 0) {
        Outcome(endDay().updateFirstPlayer { it.copy(stamina = 0, mustChooseWake = true) })
    } else {
        Outcome(updateFirstPlayer { after })
    }
}

/** What the healer charges a player with [cash]: 5% rounded half up, capped. */
internal fun healerFee(cash: Long): Long =
    ((cash.coerceAtLeast(0) * Balance.HEALER_FEE_PERCENT + 50) / 100).coerceAtMost(Balance.HEALER_MAX_FEE)

private fun GameState.chooseWake(choice: WakeChoice): Outcome {
    val player = players.first()
    if (!player.mustChooseWake) return reject(Rejection.NoWakeChoicePending)
    val woken = when (choice) {
        WakeChoice.HEALER ->
            player.copy(cash = player.cash - healerFee(player.cash), stamina = Balance.MAX_STAMINA)

        WakeChoice.REST -> player.copy(stamina = Balance.REST_STAMINA)
    }
    return Outcome(updateFirstPlayer { woken.copy(mustChooseWake = false) })
}

/** The night: the date moves on and the clock goes back to 05:00. Night resolution (CTL-107) grows here. */
private fun GameState.endDay(): GameState =
    copy(date = date.next()).updateFirstPlayer { it.copy(clock = Clock.DAY_START) }

private fun GameState.reject(rejection: Rejection): Outcome = Outcome(this, rejection)

private fun GameState.updateFirstPlayer(change: (Player) -> Player): GameState =
    copy(players = listOf(change(players.first())) + players.drop(1))
