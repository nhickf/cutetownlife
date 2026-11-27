package com.creativegrpcx.cutetownlife.tools.simbots

import com.creativegrpcx.cutetownlife.core.model.Clock
import com.creativegrpcx.cutetownlife.core.model.GameDate
import com.creativegrpcx.cutetownlife.core.sim.Action
import com.creativegrpcx.cutetownlife.core.sim.GameState
import com.creativegrpcx.cutetownlife.core.sim.NightSummary
import com.creativegrpcx.cutetownlife.core.sim.Outcome
import com.creativegrpcx.cutetownlife.core.sim.Player
import com.creativegrpcx.cutetownlife.core.sim.PlayerAction
import com.creativegrpcx.cutetownlife.core.sim.Rejection
import com.creativegrpcx.cutetownlife.core.sim.WakeChoice
import com.creativegrpcx.cutetownlife.core.sim.Weather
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
 * The one [GameState] that bots play on, changed only through [reduce]. A solo bot has its own; in a [World] every
 * actor shares the world's. [nights] counts the nights run, and [nightTriggers] the action that started each one.
 */
class Table(start: GameState) {
    var state: GameState = start
        private set

    val nightTriggers = mutableListOf<PlayerAction>()
    val nights: Int get() = nightTriggers.size

    fun apply(action: PlayerAction): Outcome {
        val outcome = reduce(state, action)
        if (outcome.state.date != state.date) nightTriggers += action
        state = outcome.state
        return outcome
    }
}

/**
 * A balance bot, the brain of one player ([playerId]) at a [Table]: it reads the shared state and acts only
 * through [reduce]. A refused action is counted in [rejections] and skipped, so a bot bug shows up in its tests
 * instead of crashing the report. [play] runs a solo game; a [World] calls [playDay] and [wake] for each actor.
 */
abstract class Bot(private val table: Table, val playerId: String) {
    /** The engine state after the days played so far. */
    val state: GameState get() = table.state

    /** Every action the engine refused, in order. */
    val rejections = mutableListOf<Pair<Action, Rejection>>()

    /** Every action the engine accepted, in order. */
    val log = mutableListOf<Logged>()

    /** The bot's name in the report. */
    abstract val name: String

    /** Plays [days] days alone at the table and reports each one. */
    fun play(days: Int): List<DayReport> = List(days) {
        val date = state.date
        val weather = state.weather
        val before = player.cash
        planDay()
        act(Action.Sleep)
        wake()
        DayReport(date, before, player.cash, weather, state.lastNight!!)
    }

    /** The day in a shared world: everything the bot does, then bed (unless it already passed out). */
    fun playDay() {
        planDay()
        if (player.bedtime == null) act(Action.Sleep)
    }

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
        val outcome = table.apply(PlayerAction(playerId, action))
        if (outcome.rejection == null) log += Logged(date, at, action, playerId)
        outcome.rejection?.let { rejections += action to it }
    }
}
