package com.creativegrpcx.cutetownlife.core.testing

import com.creativegrpcx.cutetownlife.core.ai.Brain
import com.creativegrpcx.cutetownlife.core.ai.GameTable
import com.creativegrpcx.cutetownlife.core.ai.Style
import com.creativegrpcx.cutetownlife.core.ai.brainFor
import com.creativegrpcx.cutetownlife.core.data.GameRepository
import com.creativegrpcx.cutetownlife.core.data.RunningGame
import com.creativegrpcx.cutetownlife.core.sim.GameState
import com.creativegrpcx.cutetownlife.core.sim.NightSummary
import com.creativegrpcx.cutetownlife.core.sim.Outcome
import com.creativegrpcx.cutetownlife.core.sim.PlayerAction
import com.creativegrpcx.cutetownlife.core.sim.Role
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking

/**
 * Plays the running game's human through [repository] as core:ai's brain for [role] would (CTL-1035): a [GameTable]
 * whose state is the repository's running game and whose every action goes through [GameRepository.act], the path a
 * phone's screen uses (the neighbors' morning, the night, the autosave). [style] and [seed] are the brain's own (the
 * seed is its style stream, never the world's). A game must be running before the first day is played.
 */
class BrainPlayer(
    private val repository: GameRepository,
    private val role: Role,
    private val style: Style = Style.CAREFUL,
    private val seed: Int = 0,
) : GameTable {
    private val running: RunningGame get() = checkNotNull(repository.game.value) { "no game is running" }

    override val state: GameState get() = running.state

    /** The human player this brain plays. */
    val playerId: String get() = running.playerId

    /** The brain, made on the first day played (it reads the running game). */
    val brain: Brain by lazy { brainFor(role, this, running.playerId, style, styleSeed = seed) }

    /**
     * Accepted actions on the last day played, bed included: a farmer's rainy day with its crops growing is only that.
     */
    var actedLastDay: Int = 0
        private set

    /** Every refused action so far (brains try things; a refusal is fine). */
    var refused: Int = 0
        private set

    override fun apply(action: PlayerAction): Outcome {
        check(action.playerId == running.playerId) { "${action.playerId} isn't the human here" }
        val outcome = checkNotNull(runBlocking { repository.act(action.action) }) { "no game is running" }
        if (outcome.accepted) actedLastDay++ else refused++
        return outcome
    }

    /**
     * One day as the brain plays it: the wake choice (after passing out), the day, the evening errand and bed. Returns
     * the nights that came on [GameRepository.nights] while it played (one, for a day that ends).
     */
    fun playDay(): List<NightSummary> {
        val day = state.date
        actedLastDay = 0
        brain.wake()
        if (state.date == day) brain.playDayAwake()
        if (state.date == day) brain.evening()
        if (state.date == day) brain.toBed()
        return drainNights()
    }

    /** Plays [days] days, handing each night's summary to [onNight]. */
    fun playDays(days: Int, onNight: (NightSummary) -> Unit = {}) {
        repeat(days) { playDay().forEach(onNight) }
    }

    /** The nights sent so far and not yet taken: the repository sends them before [GameRepository.act] returns. */
    private fun drainNights(): List<NightSummary> = runBlocking {
        val got = mutableListOf<NightSummary>()
        // Undispatched, the collector takes what is already sent before it first suspends; then it stops.
        launch(start = CoroutineStart.UNDISPATCHED) { repository.nights.collect { got += it } }.cancel()
        got
    }
}
