package com.creativegrpcx.cutetownlife.core.ai

import com.creativegrpcx.cutetownlife.core.sim.Difficulty
import com.creativegrpcx.cutetownlife.core.sim.GameState
import com.creativegrpcx.cutetownlife.core.sim.SOLO_PLAYER_ID

/**
 * A worker on side jobs only. Every shift pays the same at a given Labor level, so "best by pay" means as many
 * shifts as the day allows: from its clock it walks to the next start time of any job, works it, and repeats up to
 * the daily limit (2: 05:00 porter, then 10:00 delivery) while the stamina and the 02:00 limit allow ([workShifts]).
 */
class WorkerBrain(
    table: GameTable,
    playerId: String,
    style: Style = Style.CAREFUL,
    styleSeed: Int = 0,
    difficulty: Difficulty? = null,
) : Brain(table, playerId, style, styleSeed, difficulty) {
    constructor(seed: Int, start: GameState = GameState.newWorker(seed)) : this(Table(start), SOLO_PLAYER_ID)

    override val name = "Worker"

    override fun planDay() = workShifts()
}
