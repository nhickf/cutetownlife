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
    /** Units of each good at the wholesale market, shared by every player. */
    val wholesaleStock: Map<String, Long> = Wholesale.openingStock(),
    /** Today's weather, rolled the night before. Day 1 is clear. */
    val weather: Weather = Weather.CLEAR,
    /** What the last night resolved, for the UI and the bots; null before the first night. */
    val lastNight: NightSummary? = null,
) {
    companion object {
        const val STARTING_CASH = 1_500L

        /** A new game with one player at 05:00 on day 1. */
        fun new(seed: Int): GameState = GameState(
            players = listOf(Player(id = "p1", name = "Player", cash = STARTING_CASH)),
            rngState = seed,
        )

        /** A new game whose player is a vendor, with the vendor's cash, a stall lease and starting regulars. */
        fun newVendor(seed: Int): GameState = GameState(
            players = listOf(
                Player(
                    id = "p1",
                    name = "Player",
                    cash = Balance.VENDOR_STARTING_CASH,
                    role = Role.VENDOR,
                    stall = Stall(),
                    regulars = Balance.VENDOR_STARTING_REGULARS,
                ),
            ),
            rngState = seed,
        )

        /** A new game whose player is a farmer, with the farmer's cash and leased plots. */
        fun newFarmer(seed: Int): GameState = GameState(
            players = listOf(
                Player(
                    id = "p1",
                    name = "Player",
                    cash = Balance.FARMER_STARTING_CASH,
                    role = Role.FARMER,
                    plots = List(Balance.FARMER_STARTING_PLOTS) { Plot.Empty },
                ),
            ),
            rngState = seed,
        )
    }
}

/**
 * One person in the village. [inventory] holds whole units (kg for KG items, pieces for PIECE items) in dated
 * batches; there are no fractional kg in the state. [iceBox] keeps goods [Balance.ICE_BOX_EXTRA_DAYS] longer.
 * [clock] is the player's time today. [mustChooseWake] is set the morning after passing out, until
 * [Action.ChooseWake] is played; every other activity is refused until then. [plots] are addressed by index.
 * [stall] is null without a stall lease; [regulars] are buyers who favour this player's stall.
 * [debt] is owed to the Village Fund (rent the player couldn't pay); income pays it first. [unpaidRentDays] counts
 * nights rent went unpaid since the debt was last cleared; at [Balance.SUSPEND_AFTER_UNPAID_DAYS] the stall is
 * suspended until the debt is paid. Cash never goes negative.
 */
@Serializable
data class Player(
    val id: String,
    val name: String,
    val cash: Long,
    val stamina: Int = Balance.MAX_STAMINA,
    val inventory: Inventory = Inventory(),
    val clock: Clock = Clock.DAY_START,
    val mustChooseWake: Boolean = false,
    val role: Role? = null,
    val plots: List<Plot> = emptyList(),
    val stall: Stall? = null,
    val regulars: Int = 0,
    val iceBox: Boolean = false,
    val debt: Long = 0,
    val unpaidRentDays: Int = 0,
) {
    /** True while unpaid rent keeps the stall from being stocked. */
    val stallSuspended: Boolean get() = debt > 0 && unpaidRentDays >= Balance.SUSPEND_AFTER_UNPAID_DAYS

    /** [amount] pesos of income: debt is paid first, the rest goes to cash. Clearing the debt lifts a suspension. */
    fun earn(amount: Long): Player {
        val toDebt = minOf(debt, amount.coerceAtLeast(0))
        val left = debt - toDebt
        return copy(cash = cash + amount - toDebt, debt = left, unpaidRentDays = if (left == 0L) 0 else unpaidRentDays)
    }
}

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

    /** Plant [cropId] on the empty [plot], paying the seed pack. */
    data class Plant(val plot: Int, val cropId: String) : Action

    /** Water the crop on [plot], so it grows tonight. */
    data class Water(val plot: Int) : Action

    /** Harvest the ready crop on [plot] into the inventory. */
    data class Harvest(val plot: Int) : Action

    /** Buy [quantity] units of [itemId] at the wholesale market, at the current quote. */
    data class BuyWholesale(val itemId: String, val quantity: Long) : Action

    /** Sell [quantity] units of [itemId] from the inventory to the wholesale market, at the current quote. */
    data class SellWholesale(val itemId: String, val quantity: Long) : Action

    /** Move [quantity] units of [itemId] from the inventory onto the stall at [tier]; they sell at night. */
    data class StockStall(val itemId: String, val quantity: Long, val tier: Tier) : Action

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

    /** The action costs [needed] pesos and the player has [available]. */
    data class NotEnoughCash(val needed: Long, val available: Long) : Rejection

    /** The player has no plot with this index. */
    data class NoSuchPlot(val plot: Int) : Rejection

    /** Planting needs an empty plot. */
    data class PlotNotEmpty(val plot: Int) : Rejection

    /** [itemId] isn't a crop in the catalog. */
    data class NotACrop(val itemId: String) : Rejection

    /** Only a growing crop can be watered. */
    data class NothingToWater(val plot: Int) : Rejection

    /** The crop was already watered today. */
    data class AlreadyWatered(val plot: Int) : Rejection

    /** The plot has nothing ready to harvest. */
    data class NotReady(val plot: Int) : Rejection

    /** The wholesale market is closed at this time (it takes trades until 10:00). */
    data object MarketClosed : Rejection

    /** The wholesale market doesn't trade [itemId]. */
    data class NotTraded(val itemId: String) : Rejection

    /** A trade of zero or fewer units. */
    data class InvalidQuantity(val quantity: Long) : Rejection

    /** The market holds only [available] units of [itemId]. */
    data class NotEnoughStock(val itemId: String, val available: Long) : Rejection

    /** The player holds only [available] units of [itemId]. */
    data class NotEnoughGoods(val itemId: String, val available: Long) : Rejection

    /** The player has no stall lease. */
    data object NoStall : Rejection

    /** Unpaid rent has suspended the stall; paying the debt lifts it. */
    data class StallSuspended(val debt: Long) : Rejection
}

/** What [reduce] returns: the next state, or the same state and the [rejection] that refused the action. */
data class Outcome(val state: GameState, val rejection: Rejection? = null) {
    /** True when the action went through. */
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

        is Action.Plant -> state.plant(action.plot, action.cropId)

        is Action.Water -> state.water(action.plot)

        is Action.Harvest -> state.harvest(action.plot)

        is Action.BuyWholesale -> state.buyWholesale(action.itemId, action.quantity)

        is Action.SellWholesale -> state.sellWholesale(action.itemId, action.quantity)

        is Action.StockStall -> state.stockStall(action.itemId, action.quantity, action.tier)

        is Action.ChooseWake -> state.chooseWake(action.choice)

        is Action.Pay -> Outcome(state.updateFirstPlayer { it.paid(action.amount) })
    }
}

/**
 * Charges [cost] to the first player and applies the activity's [effect]. Refused if it would end after 02:00 or
 * needs more stamina than is left. Ending exactly at 02:00 or at 0 stamina is allowed: the activity still
 * happens, then the player passes out and the day ends.
 */
internal fun GameState.spend(cost: Cost, effect: (Player) -> Player = { it }): Outcome {
    val player = players.first()
    val endsAt = player.clock.minutes + cost.minutes
    if (endsAt > Clock.DAY_LENGTH) return reject(Rejection.TooLate(endsAt))
    if (cost.stamina > player.stamina) return reject(Rejection.NotEnoughStamina(cost.stamina, player.stamina))
    val after = effect(player.copy(clock = player.clock + cost.minutes, stamina = player.stamina - cost.stamina))
    val state = updateFirstPlayer { after }
    return if (after.clock == Clock.DAY_END || after.stamina == 0) {
        Outcome(state.endDay().updateFirstPlayer { it.copy(stamina = 0, mustChooseWake = true) })
    } else {
        Outcome(state)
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

internal fun GameState.reject(rejection: Rejection): Outcome = Outcome(this, rejection)

/** [Action.Pay]: money in pays debt first ([Player.earn]); money out comes from cash. */
private fun Player.paid(amount: Long): Player = if (amount > 0) earn(amount) else copy(cash = cash + amount)

private fun GameState.updateFirstPlayer(change: (Player) -> Player): GameState =
    copy(players = listOf(change(players.first())) + players.drop(1))
