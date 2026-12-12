package com.creativegrpcx.cutetownlife.core.data

import com.creativegrpcx.cutetownlife.core.model.Clock
import com.creativegrpcx.cutetownlife.core.model.GameDate
import com.creativegrpcx.cutetownlife.core.sim.Action
import com.creativegrpcx.cutetownlife.core.sim.GameState
import com.creativegrpcx.cutetownlife.core.sim.GrowthPace
import com.creativegrpcx.cutetownlife.core.sim.IncidentLevel
import com.creativegrpcx.cutetownlife.core.sim.NightSummary
import com.creativegrpcx.cutetownlife.core.sim.Outcome
import com.creativegrpcx.cutetownlife.core.sim.PetChoice
import com.creativegrpcx.cutetownlife.core.sim.Player
import com.creativegrpcx.cutetownlife.core.sim.Politics
import com.creativegrpcx.cutetownlife.core.sim.Role
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.StateFlow

/**
 * The game being played: its [state], the save [slot] it lives in and the village's name; the player's [look] (Cozy
 * People layer ids, empty for a game from before character creation) and Grandma Pilar's [tutorial] tips so far.
 * [saved] is the game time of what the slot holds now (the save opened, or the last save written; CTL-814).
 * [neighborSteps] are today's actions of the AI neighbors, in the order they played them (CTL-877: the world draws each
 * neighbor where its day puts it); empty when the neighbors played before this game was opened (a save loaded mid-day).
 * [server] is set while the game is a server world (CTL-985: hosted here or joined; null offline): the other players,
 * who the day waits for and the connection. A joined world's [slot] is [SERVER_SLOT] (the host keeps it).
 */
data class RunningGame(
    val slot: Int,
    val state: GameState,
    val playerId: String,
    val villageName: String,
    val look: List<String> = emptyList(),
    val tutorial: TutorialProgress = TutorialProgress(),
    val saved: SavedAt? = null,
    val neighborSteps: List<NeighborStep> = emptyList(),
    val server: ServerInfo? = null,
) {
    /** The human player of this device. */
    val player: Player get() = state.players.first { it.id == playerId }

    companion object {
        /** The slot of a world joined on another device's server: none here. */
        const val SERVER_SLOT: Int = -1
    }
}

/**
 * One action an AI neighbor ([playerId]) played today (CTL-877): its clock when it started ([from]) and ended
 * ([until]). The engine's own action, so the world can say what the neighbor is doing.
 */
data class NeighborStep(val playerId: String, val from: Clock, val until: Clock, val action: Action)

/** The game time a save holds: its [date] and the player's [clock] (the pause menu's "Saved Year 1, Dry 14, 06:40"). */
data class SavedAt(val date: GameDate, val clock: Clock)

/**
 * A new game as character creation sets it up (CTL-607): who, where, which role, and the look's layer ids; the [pet]
 * and its [petName] (CTL-907; none by default, then a stray may come); the world's drama (CTL-960) and growth pace
 * (CTL-995).
 */
data class NewGame(
    val name: String = GameRepository.DEFAULT_NAME,
    val villageName: String = GameRepository.DEFAULT_VILLAGE,
    val role: Role = Role.FARMER,
    val look: List<String> = emptyList(),
    val pet: PetChoice = PetChoice.NONE,
    val petName: String = "",
    val politics: Politics = Politics.DRAMA,
    val incidents: IncidentLevel = IncidentLevel.NORMAL,
    /** How fast the village grows (CTL-995, [GameState.growthPace]); NORMAL by default. */
    val growthPace: GrowthPace = GrowthPace.NORMAL,
    /** Growing pains at City level (CTL-1027, tunables.government.town.pains.enabled); on by default. */
    val growingPains: Boolean = true,
)

/**
 * Grandma Pilar's tips (CTL-607): the ids shown so far, or [skipped] all of them, and the play days opened in the
 * phone's Village Guide ([guideRead], CTL-857), and [fundBoardSeen] once the player looked at the Fund board at the
 * Village Hall (CTL-935: the phone's Bank app shows the Village Fund from then on), and [bookSeenDay] the day the
 * phone's Collection app was last opened (CTL-946; null = never: the app's NEW badge). Saved with the slot.
 */
data class TutorialProgress(
    val seen: Set<String> = emptySet(),
    val skipped: Boolean = false,
    val guideRead: Set<Int> = emptySet(),
    val fundBoardSeen: Boolean = false,
    val bookSeenDay: Int? = null,
)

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

    /** Starts a new solo game in [slot] (replacing what was there) as character creation set it up, and saves it. */
    suspend fun newGame(slot: Int, setup: NewGame = NewGame()): OpenResult

    /** Opens the game saved in [slot]; a game already running in it stays as it is. */
    suspend fun open(slot: Int): OpenResult

    /** Applies [action] for the human player; null when no game is running. */
    suspend fun act(action: Action): Outcome?

    /** Keeps [progress] as the running game's tutorial tips and saves it, so a tip shown isn't shown again. */
    suspend fun updateTutorial(progress: TutorialProgress)

    /**
     * Keeps [look] (Cozy People layer ids) as the running game's player look and saves it into the slot (slot.json's
     * portrait layers): the next generation's look after a retirement (CTL-974).
     */
    suspend fun updateLook(look: List<String>)

    /** Saves the running game into its slot; false when there is none or the write failed. */
    suspend fun save(): Boolean

    /**
     * The player now stands on tile ([x], [y]) of the map [map] (CTL-989): a server world tells the host, which shows the
     * others where it last saw them ([ServerInfo.spots]). Offline nothing happens.
     */
    suspend fun moved(map: String, x: Int, y: Int) {}

    /** A server world that gave up reconnecting ([Connection.GaveUp]) tries again (CTL-989); otherwise nothing. */
    suspend fun reconnect() {}

    /**
     * "While you were away" was read (CTL-990): a server world drops [ServerInfo.awayNights], so the card shows once.
     * Offline nothing happens.
     */
    suspend fun awayNightsSeen() {}

    /**
     * Says [said] in a server world's chat (CTL-991, D-1004): checked here first (the 2-second limit, a SELLING line's
     * item and price), then sent to the host, which passes it on to everyone; the line arrives in [ServerInfo.chat].
     * Offline [ChatSent.NotConnected].
     */
    suspend fun say(said: ChatSaid): ChatSent = ChatSent.NotConnected

    /** Saves and stops the running game (back to the title). */
    suspend fun close()

    companion object {
        const val DEFAULT_NAME = "Juan"
        const val DEFAULT_VILLAGE = "Bagong Nayon"
    }
}
