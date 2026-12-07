package com.creativegrpcx.cutetownlife.core.ai

import com.creativegrpcx.cutetownlife.core.model.Clock
import com.creativegrpcx.cutetownlife.core.model.GameDate
import com.creativegrpcx.cutetownlife.core.sim.Action
import com.creativegrpcx.cutetownlife.core.sim.GameState
import com.creativegrpcx.cutetownlife.core.sim.Outcome
import com.creativegrpcx.cutetownlife.core.sim.PlayerAction

/**
 * One action the engine accepted for [playerId] on [date] (CTL-877): the player's clock when it started ([from]) and
 * when it ended ([until]). The world screen draws an AI neighbor where its steps put it.
 */
data class Step(val playerId: String, val date: GameDate, val from: Clock, val until: Clock, val action: Action)

/**
 * A [GameTable] that passes every action through to [table] unchanged and writes down each accepted one as a [Step]
 * (CTL-877). It only watches: the brains playing through it decide and play exactly as on [table] itself.
 */
class StepLog(private val table: GameTable) : GameTable {
    private val written = mutableListOf<Step>()

    /** The accepted actions since the last [clear], in the order they were played. */
    val steps: List<Step> get() = written.toList()

    override val state: GameState get() = table.state

    override fun apply(action: PlayerAction): Outcome {
        val before = table.state
        val from = before.players.firstOrNull { it.id == action.playerId }?.clock
        val outcome = table.apply(action)
        if (outcome.accepted && from != null) {
            val until = outcome.state.players.firstOrNull { it.id == action.playerId }?.clock ?: from
            // An action that ran the night lands on the next morning's clock: the step ends where it started.
            val end = if (outcome.state.date != before.date || until < from) from else until
            written += Step(action.playerId, before.date, from, end, action.action)
        }
        return outcome
    }

    /** Forgets the steps written so far (each morning, before the neighbors play the new day). */
    fun clear() = written.clear()
}
