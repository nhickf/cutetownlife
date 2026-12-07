package com.creativegrpcx.cutetownlife.tools.simbots

import com.creativegrpcx.cutetownlife.core.ai.Brain
import com.creativegrpcx.cutetownlife.core.ai.Style
import com.creativegrpcx.cutetownlife.core.ai.Table
import com.creativegrpcx.cutetownlife.core.model.Clock
import com.creativegrpcx.cutetownlife.core.model.FurnitureKind
import com.creativegrpcx.cutetownlife.core.sim.Action
import com.creativegrpcx.cutetownlife.core.sim.GameState
import com.creativegrpcx.cutetownlife.core.sim.SOLO_PLAYER_ID
import com.creativegrpcx.cutetownlife.core.sim.Skill
import com.creativegrpcx.cutetownlife.core.sim.Upgrade
import com.creativegrpcx.cutetownlife.core.sim.level
import com.creativegrpcx.cutetownlife.core.sim.shiftCost

/**
 * The side-job yardstick (CTL-309 findings): whatever its role, it works the day's allowed shifts at the earliest
 * start times and does nothing else, so its income is what side jobs alone pay a player of that role.
 */
class ShiftStackerBot(table: Table, playerId: String, style: Style = Style.CAREFUL, styleSeed: Int = 0) :
    Brain(table, playerId, style, styleSeed) {
    constructor(start: GameState) : this(Table(start), SOLO_PLAYER_ID)

    override val name = "ShiftStacker"

    /** Nothing from the wish list either (CTL-407): its income stays what side jobs alone pay. */
    override fun wants(): List<Upgrade> = emptyList()

    /** Nor furniture (CTL-859). */
    override fun furnitureWants(): List<Pair<FurnitureKind, Int>> = emptyList()

    override fun planDay() {
        repeat(state.tunables.maxShiftsADay) {
            val cost = state.tunables.shiftCost(player.level(Skill.LABOR))
            val (job, at) = state.tunables.shiftStarts.flatMap { (job, starts) -> starts.map { job to it } }
                .filter { (_, at) -> at >= player.clock && at.minutes + cost.minutes < Clock.DAY_END.minutes }
                .minByOrNull { (_, at) -> at.minutes } ?: return
            if (cost.stamina >= player.stamina) return
            // Walks to the next start, like the worker (whether that wait is active time is Design Review M2).
            if (at > player.clock) act(Action.Walk(at.minutes - player.clock.minutes))
            act(Action.WorkShift(job))
        }
    }
}
