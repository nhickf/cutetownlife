package com.creativegrpcx.cutetownlife.tools.simbots

import com.creativegrpcx.cutetownlife.core.model.Clock
import com.creativegrpcx.cutetownlife.core.sim.Action
import com.creativegrpcx.cutetownlife.core.sim.GameState
import com.creativegrpcx.cutetownlife.core.sim.Job
import com.creativegrpcx.cutetownlife.core.sim.SOLO_PLAYER_ID
import com.creativegrpcx.cutetownlife.core.sim.Skill
import com.creativegrpcx.cutetownlife.core.sim.level
import com.creativegrpcx.cutetownlife.core.sim.shiftCost

/**
 * A worker on side jobs only. Every shift pays the same at a given Labor level, so "best by pay" means as many
 * shifts as the day holds: from its clock it walks to the next start time of any job, works it, and repeats while
 * the stamina and the 02:00 limit allow (05:00 porter, 10:00 delivery, 14:00 delivery or corner store).
 */
class WorkerBot(table: Table, playerId: String, style: Style = Style.CAREFUL, styleSeed: Int = 0) :
    Bot(table, playerId, style, styleSeed) {
    constructor(seed: Int, start: GameState = GameState.newWorker(seed)) : this(Table(start), SOLO_PLAYER_ID)

    override val name = "Worker"

    override fun planDay() {
        while (true) {
            val (job, at) = nextShift() ?: return
            if (at > player.clock) act(Action.Walk(at.minutes - player.clock.minutes))
            act(Action.WorkShift(job))
        }
    }

    /** The earliest shift from now that fits the stamina left and ends by 02:00, leaving the bot awake. */
    private fun nextShift(): Pair<Job, Clock>? {
        val level = player.level(Skill.LABOR)
        val cost = state.tunables.shiftCost(level)
        if (cost.stamina >= player.stamina) return null // ending at 0 stamina would pass out
        return state.tunables.shiftStarts.flatMap { (job, starts) -> starts.map { job to it } }
            .filter { (_, at) -> at >= player.clock && at.minutes + cost.minutes < Clock.DAY_END.minutes }
            .filter { (_, at) -> at.minutes + cost.minutes <= dayEnds.minutes }
            .minByOrNull { (_, at) -> at }
    }
}
