package com.creativegrpcx.cutetownlife.core.data

import com.creativegrpcx.cutetownlife.core.sim.Action
import com.creativegrpcx.cutetownlife.core.sim.GameState
import com.creativegrpcx.cutetownlife.core.sim.NightSummary
import com.creativegrpcx.cutetownlife.core.sim.Outcome
import com.creativegrpcx.cutetownlife.core.sim.Player
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.StateFlow

/** The game being played: its [state], the save [slot] it lives in and the village's name. */
data class RunningGame(val slot: Int, val state: GameState, val playerId: String, val villageName: String) {
    /** The human player of this device. */
    val player: Player get() = state.players.first { it.id == playerId }
}

/** What opening a slot did. */
sealed interface OpenResult {
    /** The game is running. [recovered] is true when the save was damaged and the previous one loaded instead. */
    data class Opened(val recovered: Boolean = false) : OpenResult

    /** Nothing is saved in the slot. */
    data object Empty : OpenResult

    /** Neither the save nor its backup loads; the slot is left as it is. */
    data class Failed(val reason: String) : OpenResult
}

/**
 * The running game (one at a time): every change goes through the engine's `reduce` on one serial dispatcher. Each
 * morning the AI neighbors play their day before the human acts; when the human's action ends the day, the night runs,
 * its [NightSummary] is sent once on [nights], the next morning's neighbors play, and the game autosaves. [save] is
 * also what the app calls when it goes to the background.
 */
interface GameRepository {
    /** The game being played, or null before one is opened. */
    val game: StateFlow<RunningGame?>

    /** Each night's summary, once (an event: a collector that starts later doesn't get old nights). */
    val nights: Flow<NightSummary>

    /**
     * Starts a new solo game in [slot] (replacing what was there) and saves it. Until character creation (sprint 6):
     * a farmer named [name] in [villageName].
     */
    suspend fun newGame(slot: Int, name: String = DEFAULT_NAME, villageName: String = DEFAULT_VILLAGE): OpenResult

    /** Opens the game saved in [slot]; a game already running in it stays as it is. */
    suspend fun open(slot: Int): OpenResult

    /** Applies [action] for the human player; null when no game is running. */
    suspend fun act(action: Action): Outcome?

    /** Saves the running game into its slot; false when there is none or the write failed. */
    suspend fun save(): Boolean

    /** Saves and stops the running game (back to the title). */
    suspend fun close()

    companion object {
        const val DEFAULT_NAME = "Juan"
        const val DEFAULT_VILLAGE = "Bagong Nayon"
    }
}
