package com.creativegrpcx.cutetownlife.core.ai

import com.creativegrpcx.cutetownlife.core.model.Clock
import com.creativegrpcx.cutetownlife.core.model.GameDate
import com.creativegrpcx.cutetownlife.core.sim.Action
import com.creativegrpcx.cutetownlife.core.sim.GameState
import com.creativegrpcx.cutetownlife.core.sim.NightSummary
import com.creativegrpcx.cutetownlife.core.sim.Outcome
import com.creativegrpcx.cutetownlife.core.sim.Player
import com.creativegrpcx.cutetownlife.core.sim.PlayerAction
import com.creativegrpcx.cutetownlife.core.sim.Rejection
import com.creativegrpcx.cutetownlife.core.sim.SeededRandom
import com.creativegrpcx.cutetownlife.core.sim.Tier
import com.creativegrpcx.cutetownlife.core.sim.WakeChoice
import com.creativegrpcx.cutetownlife.core.sim.Weather
import com.creativegrpcx.cutetownlife.core.sim.cooperativeOpen
import com.creativegrpcx.cutetownlife.core.sim.loanDailyPayment
import com.creativegrpcx.cutetownlife.core.sim.loanLimit
import com.creativegrpcx.cutetownlife.core.sim.reduce

/** One simulated day: cash at its start and after its night, the day's weather and what the night resolved. */
data class DayReport(
    val date: GameDate,
    val cashBefore: Long,
    val cashAfter: Long,
    val weather: Weather,
    val night: NightSummary,
) {
    /** The cash change that day, the night included. */
    val net: Long get() = cashAfter - cashBefore
}

/** An action the engine accepted for [playerId], with the day and the player's clock when it started. */
data class Logged(val date: GameDate, val at: Clock, val action: Action, val playerId: String)

/**
 * Where a [Brain] plays: the caller's [GameState] and the one way to change it. The brain proposes each action with
 * [apply]; the caller runs it through [reduce] (or sends it to the server) and returns the outcome.
 */
interface GameTable {
    /** The state the brain decides on. */
    val state: GameState

    /** Applies [action] with [reduce] and returns what happened. */
    fun apply(action: PlayerAction): Outcome
}

/**
 * The plain [GameTable]: one [GameState] changed only through [reduce]. A solo brain has its own; in a shared world
 * every actor shares one. [nights] counts the nights run, and [nightTriggers] the action that started each one.
 */
class Table(start: GameState) : GameTable {
    override var state: GameState = start
        private set

    val nightTriggers = mutableListOf<PlayerAction>()
    val nights: Int get() = nightTriggers.size

    /** A change to the world that isn't a player's action: a late joiner, a finished project (the scenario's). */
    fun update(change: (GameState) -> GameState) {
        state = change(state)
    }

    override fun apply(action: PlayerAction): Outcome {
        val outcome = reduce(state, action)
        if (outcome.state.date != state.date) nightTriggers += action
        state = outcome.state
        return outcome
    }
}

/**
 * The brain of one player ([playerId]) at a [GameTable], for the balance bots and the game's AI neighbors alike: it
 * reads the shared state and acts only through the table ([reduce]). A refused action is counted in [rejections] and
 * skipped, so a brain bug shows up in its tests instead of crashing. [play] runs a solo game; a world runner calls
 * [playDay] and [wake] for each actor.
 *
 * The [style] is layered on the role's brain, with its numbers from the world's tunables:
 * - [Style.CAREFUL] plays the brain as it is.
 * - [Style.CASUAL] skips one day in `casualSkipOneDayIn` (sleeps at once), is in bed by `casualBedtime` (the day
 *   ends at the first action that would end later), and lists `casualTierMistakePercent` of its stall listings one
 *   tier off (Cheap or Premium instead of Fair).
 * - [Style.GREEDY] plays the full day and then borrows the most it may when the brain says the extra cash earns
 *   more a day ([extraDailyProfit]) than the loan's interest costs a day.
 * - [Style.IDLE] plays one day in `idlePlaysOneDayIn`, until `idleSessionEnds`, and sleeps at once on the others.
 * - [Style.WAIT_AT_DAWN] plays the brain as it is; the world runner has it act last every day.
 *
 * Which day is skipped or played, and every mistake, comes from the actor's own [SeededRandom] ([styleSeed]),
 * never from the game's stream, so a style never moves the world's weather or storms.
 */
abstract class Brain(
    private val table: GameTable,
    val playerId: String,
    val style: Style = Style.CAREFUL,
    styleSeed: Int = 0,
) {
    /** The engine state after the days played so far. */
    val state: GameState get() = table.state

    /** Every action the engine refused, in order. */
    val rejections = mutableListOf<Pair<Action, Rejection>>()

    /** Every action the engine accepted, in order. */
    val log = mutableListOf<Logged>()

    /** The bot's name in the report. */
    abstract val name: String

    private val random = SeededRandom(styleSeed)

    /** The day of the week (0..n-1, n from the style's tunable) the style skips (casual) or plays (idle). */
    private val styleDay: Int = when (style) {
        Style.CASUAL -> random.nextInt(0, state.tunables.casualSkipOneDayIn)
        Style.IDLE -> random.nextInt(0, state.tunables.idlePlaysOneDayIn)
        Style.CAREFUL, Style.GREEDY, Style.WAIT_AT_DAWN -> 0
    }

    /** Today's last minute for actions: the style's bedtime, or the end of the day. */
    protected var dayEnds: Clock = Clock.DAY_END
        private set

    /** Plays [days] days alone at the table and reports each one. */
    fun play(days: Int): List<DayReport> = List(days) {
        val date = state.date
        val weather = state.weather
        val before = player.cash
        styledDay()
        act(Action.Sleep)
        wake()
        DayReport(date, before, player.cash, weather, state.lastNight!!)
    }

    /** Minutes the bot waits on its own clock before its first action of the day (a player who starts later). */
    var startDelayMinutes: Int = 0

    /** The day in a shared world: the start delay, everything the bot does, then bed (unless it already passed out). */
    fun playDay() {
        if (startDelayMinutes > 0 && player.bedtime == null) act(Action.Wait(startDelayMinutes))
        styledDay()
        if (player.bedtime == null) act(Action.Sleep)
    }

    /** The brain's day as the [style] plays it (see the class doc). */
    private fun styledDay() {
        val t = state.tunables
        val dayIndex = state.date.day - 1
        when (style) {
            Style.CAREFUL, Style.WAIT_AT_DAWN -> planDay()

            Style.CASUAL -> if (dayIndex % t.casualSkipOneDayIn != styleDay) until(t.casualBedtime)

            Style.IDLE -> if (dayIndex % t.idlePlaysOneDayIn == styleDay) until(t.idleSessionEnds)

            Style.GREEDY -> {
                val amount = if (player.loan == null) t.loanLimit(player.creditScore) else 0L
                val gain = if (amount > 0) extraDailyProfit(amount) else 0L
                planDay()
                if (amount > 0 && player.bedtime == null) borrowIfWorthIt(amount, gain)
            }
        }
    }

    /** Plays the brain's day until the first action that would end after [bedtime]. */
    private fun until(bedtime: Clock) {
        dayEnds = bedtime
        try {
            planDay()
        } catch (_: DayOver) {
            // In bed: the rest of the brain's plan waits for another day.
        } finally {
            dayEnds = Clock.DAY_END
        }
    }

    /** A loan of [amount] when [gainPerDay] beats its interest per day; walks to the cooperative if it isn't open yet. */
    private fun borrowIfWorthIt(amount: Long, gainPerDay: Long) {
        val t = state.tunables
        val interestPerDay = (t.loanDailyPayment(amount) * t.loanDays - amount + t.loanDays - 1) / t.loanDays
        if (gainPerDay <= interestPerDay) return
        if (player.clock < t.cooperativeOpens) act(Action.Walk(t.cooperativeOpens.minutes - player.clock.minutes))
        if (player.bedtime == null && t.cooperativeOpen(player.clock)) act(Action.TakeLoan(amount))
    }

    /**
     * What [extraCash] more would earn the brain a day, by its own plan for today (0 when cash isn't what holds it
     * back). [Style.GREEDY] borrows on it.
     */
    protected open fun extraDailyProfit(extraCash: Long): Long = 0

    /** The morning after a night: a player who passed out rests (the healer costs money). */
    fun wake() {
        if (player.mustChooseWake) act(Action.ChooseWake(WakeChoice.REST))
    }

    /** Everything the bot does between waking and going to bed. */
    protected abstract fun planDay()

    protected val player: Player get() = state.players.first { it.id == playerId }

    protected fun act(action: Action) {
        val date = state.date
        val at = player.clock
        val styled = if (style == Style.CASUAL && action is Action.StockStall) mistaken(action) else action
        if (dayEnds < Clock.DAY_END) {
            val preview = reduce(state, PlayerAction(playerId, styled))
            val after = preview.state.players.first { it.id == playerId }
            if (preview.accepted && (preview.state.date != date || after.clock > dayEnds)) throw DayOver()
        }
        val outcome = table.apply(PlayerAction(playerId, styled))
        if (outcome.rejection == null) log += Logged(date, at, styled, playerId)
        outcome.rejection?.let { rejections += styled to it }
    }

    /** A casual listing: one tier off on `casualTierMistakePercent` of them, Cheap or Premium alike. */
    private fun mistaken(action: Action.StockStall): Action.StockStall {
        if (random.nextDouble() * 100 >= state.tunables.casualTierMistakePercent) return action
        val off = random.nextDouble() < 0.5
        val tier = when (action.tier) {
            Tier.CHEAP -> Tier.FAIR
            Tier.FAIR -> if (off) Tier.CHEAP else Tier.PREMIUM
            Tier.PREMIUM -> Tier.FAIR
        }
        return action.copy(tier = tier)
    }

    /** Thrown by [act] when the next action would end after today's [dayEnds]: the style goes to bed. */
    private class DayOver : RuntimeException()
}
