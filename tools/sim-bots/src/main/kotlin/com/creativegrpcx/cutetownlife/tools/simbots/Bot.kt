package com.creativegrpcx.cutetownlife.tools.simbots

import com.creativegrpcx.cutetownlife.core.model.Clock
import com.creativegrpcx.cutetownlife.core.model.GameDate
import com.creativegrpcx.cutetownlife.core.sim.Action
import com.creativegrpcx.cutetownlife.core.sim.GameState
import com.creativegrpcx.cutetownlife.core.sim.NightSummary
import com.creativegrpcx.cutetownlife.core.sim.Player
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

/** An action the engine accepted, with the day and the clock when it started. */
data class Logged(val date: GameDate, val at: Clock, val action: Action)

/**
 * A balance bot: plays days on the real engine, changing the state only through [reduce]. A refused action is
 * counted in [rejections] and skipped, so a bot bug shows up in its tests instead of crashing the report.
 */
abstract class Bot(start: GameState) {
    /** The engine state after the days played so far. */
    var state: GameState = start
        private set

    /** Every action the engine refused, in order. */
    val rejections = mutableListOf<Pair<Action, Rejection>>()

    /** Every action the engine accepted, in order. */
    val log = mutableListOf<Logged>()

    /** The bot's name in the report. */
    abstract val name: String

    /** Plays [days] days and reports each one. */
    fun play(days: Int): List<DayReport> = List(days) {
        val date = state.date
        val weather = state.weather
        val before = player.cash
        planDay()
        act(Action.Sleep)
        if (player.mustChooseWake) act(Action.ChooseWake(WakeChoice.REST))
        DayReport(date, before, player.cash, weather, state.lastNight!!)
    }

    /** Everything the bot does between waking and going to bed. */
    protected abstract fun planDay()

    protected val player: Player get() = state.players.first()

    protected fun act(action: Action) {
        val outcome = reduce(state, action)
        if (outcome.rejection == null) log += Logged(state.date, player.clock, action)
        outcome.rejection?.let { rejections += action to it }
        state = outcome.state
    }
}
