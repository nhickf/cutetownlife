package com.creativegrpcx.cutetownlife.core.testing

import com.creativegrpcx.cutetownlife.core.ai.Neighbors
import com.creativegrpcx.cutetownlife.core.ai.StepLog
import com.creativegrpcx.cutetownlife.core.ai.Table
import com.creativegrpcx.cutetownlife.core.data.ChatEvent
import com.creativegrpcx.cutetownlife.core.data.ChatLine
import com.creativegrpcx.cutetownlife.core.data.ChatSaid
import com.creativegrpcx.cutetownlife.core.data.ChatSent
import com.creativegrpcx.cutetownlife.core.data.GameRepository
import com.creativegrpcx.cutetownlife.core.data.NeighborStep
import com.creativegrpcx.cutetownlife.core.data.NewGame
import com.creativegrpcx.cutetownlife.core.data.OpenResult
import com.creativegrpcx.cutetownlife.core.data.RunningGame
import com.creativegrpcx.cutetownlife.core.data.SaveSlot
import com.creativegrpcx.cutetownlife.core.data.SaveSlots
import com.creativegrpcx.cutetownlife.core.data.SavedAt
import com.creativegrpcx.cutetownlife.core.data.SavesRepository
import com.creativegrpcx.cutetownlife.core.data.ServerInfo
import com.creativegrpcx.cutetownlife.core.data.SlotCard
import com.creativegrpcx.cutetownlife.core.data.TutorialProgress
import com.creativegrpcx.cutetownlife.core.model.GameDate
import com.creativegrpcx.cutetownlife.core.sim.Action
import com.creativegrpcx.cutetownlife.core.sim.GameState
import com.creativegrpcx.cutetownlife.core.sim.NightSummary
import com.creativegrpcx.cutetownlife.core.sim.Outcome
import com.creativegrpcx.cutetownlife.core.sim.PlayerAction
import com.creativegrpcx.cutetownlife.core.sim.Rejection
import com.creativegrpcx.cutetownlife.core.sim.Role
import com.creativegrpcx.cutetownlife.core.sim.isNeighbor
import com.creativegrpcx.cutetownlife.core.sim.newSolo
import com.creativegrpcx.cutetownlife.core.sim.reduce
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.receiveAsFlow

/** A filled slot's card for tests: Juan, a farmer in Bagong Nayon. */
fun testCard(
    name: String = "Juan",
    village: String = "Bagong Nayon",
    date: GameDate = GameDate(3),
    cash: Long = 1_500,
    playTimeSeconds: Long = 600,
) = SlotCard(name, Role.FARMER, village, date, cash, playTimeSeconds)

/** In-memory slots; [filled] maps a slot to its card. [deleted] records every delete. */
class FakeSavesRepository(filled: Map<Int, SlotCard> = emptyMap(), last: Int? = filled.keys.firstOrNull()) :
    SavesRepository {
    private val state = MutableStateFlow(slotsOf(filled, last))
    val deleted = mutableListOf<Int>()

    override val saves: Flow<SaveSlots> = state.asStateFlow()

    /** Fills [slot] with [card] and makes it the last saved, as a save would. */
    fun fill(slot: Int, card: SlotCard = testCard()) {
        val filled = state.value.slots.filterIsInstance<SaveSlot.Filled>().associate { it.slot to it.card!! }
        state.value = slotsOf(filled + (slot to card), slot)
    }

    override suspend fun delete(slot: Int): Boolean {
        deleted += slot
        val filled = state.value.slots.filterIsInstance<SaveSlot.Filled>()
            .filter { it.slot != slot }
            .associate { it.slot to it.card!! }
        state.value = slotsOf(filled, state.value.last.takeIf { it != slot } ?: filled.keys.firstOrNull())
        return true
    }

    /** Save files made so far ([saveFile], [exportFile]): the file's text -> its card. */
    private val files = mutableMapOf<String, SlotCard>()

    /** Every import done: (slot, card). [failImports] makes them fail, changing nothing. */
    val imported = mutableListOf<Pair<Int, SlotCard>>()
    var failImports = false

    /** The slot of a game being played, which [importFile] refuses (the real repository's rule). */
    var playing: Int? = null

    /** A save file holding [card], as another device's export would be. */
    fun saveFile(card: SlotCard = testCard()): ByteArray {
        val text = "fake-save-${files.size + 1}"
        files[text] = card
        return text.encodeToByteArray()
    }

    override suspend fun exportFile(slot: Int): ByteArray? {
        val card = (state.value.slot(slot) as? SaveSlot.Filled)?.card ?: return null
        return saveFile(card)
    }

    override suspend fun readSaveFile(file: ByteArray): SlotCard? = files[file.decodeToString()]

    override suspend fun importFile(file: ByteArray, slot: Int): Boolean {
        val card = files[file.decodeToString()] ?: return false
        if (failImports || slot == playing) return false
        imported += slot to card
        fill(slot, card)
        return true
    }

    private companion object {
        fun slotsOf(filled: Map<Int, SlotCard>, last: Int?) = SaveSlots(
            slots = (1..3).map { slot -> filled[slot]?.let { SaveSlot.Filled(slot, it) } ?: SaveSlot.Empty(slot) },
            last = last,
        )
    }
}

/**
 * A game repository on the real engine without files: [newGame] starts a solo world as set up (a fresh tutorial) and
 * [open] a farmer's with [openTutorial] (skipped by default, so a test's day 1 has no tips over it); the neighbors are
 * already in bed, [act] reduces it, and a night autosaves. The calls are recorded in [opened], [newGames] (and their
 * [setups]), [saves] and [closes]; new games are filed into [slots] when given. [failSaves] makes [save] fail.
 * [RunningGame.saved] follows the saves, as the real repository's does. With [playNeighbors] the neighbors play their
 * real day (core:ai's brains, CTL-877) each morning instead, and [RunningGame.neighborSteps] lists it. [worldSeed] is
 * the seed every world it starts is made from (CTL-1036: a played year on seed 7).
 */
class FakeGameRepository(
    private val slots: FakeSavesRepository? = null,
    private val openTutorial: TutorialProgress = TutorialProgress(skipped = true),
    private val playNeighbors: Boolean = false,
    private val worldSeed: Int = 1,
) : GameRepository {
    private var steps: List<NeighborStep> = emptyList()

    private val running = MutableStateFlow<RunningGame?>(null)
    private val nightEvents = Channel<NightSummary>(Channel.UNLIMITED)
    val opened = mutableListOf<Int>()
    val newGames = mutableListOf<Int>()
    val setups = mutableListOf<NewGame>()
    var saves = 0
        private set
    var closes = 0
        private set
    var failSaves = false

    /** Every [moved] call (CTL-989): map, x, y. */
    val moves = mutableListOf<Triple<String, Int, Int>>()

    /** Every action [act] was given, accepted or not (CTL-990). */
    val acted = mutableListOf<Action>()

    /** When set, [act] refuses every action with it, as a host would (CTL-990). */
    var refuseWith: Rejection? = null

    /** How often [awayNightsSeen] was called (CTL-990). */
    var awaySeen = 0
        private set

    /** How often [reconnect] was called (CTL-989). */
    var reconnects = 0
        private set

    /** Every line [say] sent (CTL-991). */
    val said = mutableListOf<ChatSaid>()

    /** When set, [say] answers it instead of sending (CTL-991: the limiter's [ChatSent.TooSoon]). */
    var sayWith: ChatSent? = null

    private var chatIds = 0L

    override val game: StateFlow<RunningGame?> = running.asStateFlow()
    override val nights: Flow<NightSummary> = nightEvents.receiveAsFlow()

    override suspend fun newGame(slot: Int, setup: NewGame): OpenResult {
        newGames += slot
        setups += setup
        start(slot, setup, TutorialProgress())
        slots?.fill(
            slot,
            testCard(name = setup.name, village = setup.villageName, date = GameDate.FIRST).copy(role = setup.role),
        )
        return OpenResult.Opened()
    }

    override suspend fun open(slot: Int): OpenResult {
        opened += slot
        if (running.value?.slot != slot) start(slot, NewGame(), openTutorial)
        return OpenResult.Opened()
    }

    override suspend fun updateTutorial(progress: TutorialProgress) {
        running.value = running.value?.copy(tutorial = progress)
        saves++
    }

    override suspend fun updateLook(look: List<String>) {
        running.value = running.value?.copy(look = look)
        saves++
    }

    override suspend fun act(action: Action): Outcome? {
        val game = running.value ?: return null
        acted += action
        refuseWith?.let { return Outcome(game.state, it, game.playerId) }
        val outcome = reduce(game.state, action)
        if (outcome.accepted && outcome.state.date != game.state.date) {
            // A new morning: the neighbors' day, then the autosave, as the real repository does.
            val morning = neighborsToBed(outcome.state)
            running.value = game.copy(state = morning, saved = savedAt(morning), neighborSteps = steps)
            outcome.state.lastNight?.let { nightEvents.trySend(it) }
            saves++
        } else {
            running.value = game.copy(state = outcome.state)
        }
        return outcome.copy(state = running.value!!.state)
    }

    /** Changes the running game's state outside the engine, to set up a test (a worn tool, a ripe crop). */
    fun update(transform: (GameState) -> GameState) {
        running.value = running.value?.let { it.copy(state = transform(it.state)) }
    }

    /** Sets today's neighbor steps (CTL-877) outside the brains, to set up a test. */
    fun updateSteps(steps: List<NeighborStep>) {
        this.steps = steps
        running.value = running.value?.copy(neighborSteps = steps)
    }

    /** Sets the running game's server side (CTL-989: a server world, its players' spots, the connection). */
    fun updateServer(transform: (ServerInfo?) -> ServerInfo?) {
        running.value = running.value?.let { it.copy(server = transform(it.server)) }
    }

    /** Sends [summary] on [nights] as a night that came on the host would (CTL-989). */
    fun sendNight(summary: NightSummary) {
        nightEvents.trySend(summary)
    }

    override suspend fun moved(map: String, x: Int, y: Int) {
        moves += Triple(map, x, y)
    }

    override suspend fun reconnect() {
        reconnects++
    }

    /**
     * Sends [said] (CTL-991): recorded in [said] and, as the host echoes a line to its sender, added to
     * [ServerInfo.chat] from this player at [atMillis]; offline [ChatSent.NotConnected].
     */
    override suspend fun say(said: ChatSaid): ChatSent {
        sayWith?.let { return it }
        val game = running.value ?: return ChatSent.NotConnected
        if (game.server == null) return ChatSent.NotConnected
        this.said += said
        chatLine(game.playerId, ChatEvent.SAID, said)
        return ChatSent.Sent
    }

    /** Adds a chat line from [playerId] to the running server game's [ServerInfo.chat] (CTL-991), as the host would. */
    fun chatLine(playerId: String, event: ChatEvent, said: ChatSaid? = null, atMillis: Long = 0) {
        val game = running.value ?: return
        val player = game.state.players.firstOrNull { it.id == playerId } ?: return
        val line = ChatLine(++chatIds, playerId, player.name, event, said, atMillis, game.player.clock)
        updateServer { it?.copy(chat = it.chat + line) }
    }

    override suspend fun awayNightsSeen() {
        awaySeen++
        updateServer { it?.copy(awayNights = emptyList()) }
    }

    override suspend fun save(): Boolean {
        saves++
        if (failSaves) return false
        val game = running.value ?: return false
        running.value = game.copy(saved = savedAt(game.state))
        return true
    }

    override suspend fun close() {
        closes++
        running.value = null
    }

    private fun start(slot: Int, setup: NewGame, tutorial: TutorialProgress) {
        val state = GameState.newSolo(seed = worldSeed, role = setup.role, pet = setup.pet, petName = setup.petName)
        val drama = state.tunables.drama.copy(politics = setup.politics, incidents = setup.incidents)
        val gov = state.tunables.government
        val named = state.copy(
            players = state.players.map { if (it.human) it.copy(name = setup.name) else it },
            tunables = state.tunables.copy(
                drama = drama,
                government = gov.copy(
                    town = gov.town.copy(pains = gov.town.pains.copy(enabled = setup.growingPains)),
                ),
            ),
            growthPace = setup.growthPace,
        )
        val ready = neighborsToBed(named)
        running.value = RunningGame(
            slot,
            ready,
            "p1",
            setup.villageName,
            look = setup.look,
            tutorial = tutorial,
            saved = savedAt(ready),
            neighborSteps = steps,
        )
    }

    private fun savedAt(state: GameState): SavedAt = SavedAt(state.date, state.players.first { it.human }.clock)

    /**
     * Stands in for the neighbors' day (core:ai): they go straight to bed, so the human's sleep ends the day. With
     * [playNeighbors] they play their brains' day through a [StepLog] instead, and [steps] keeps it.
     */
    private fun neighborsToBed(state: GameState): GameState {
        if (playNeighbors) {
            val log = StepLog(Table(state))
            Neighbors(log, state.rngState).playDay()
            steps = log.steps.filter { it.date == log.state.date }
                .map { NeighborStep(it.playerId, it.from, it.until, it.action) }
            return log.state
        }
        steps = emptyList()
        return state.players.filter { it.isNeighbor }
            .fold(state) { s, neighbor -> reduce(s, PlayerAction(neighbor.id, Action.Sleep)).state }
    }
}
