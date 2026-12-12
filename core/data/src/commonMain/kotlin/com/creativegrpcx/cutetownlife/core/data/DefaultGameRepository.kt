package com.creativegrpcx.cutetownlife.core.data

import com.creativegrpcx.cutetownlife.core.ai.Neighbors
import com.creativegrpcx.cutetownlife.core.ai.StepLog
import com.creativegrpcx.cutetownlife.core.ai.Table
import com.creativegrpcx.cutetownlife.core.saves.LoadResult
import com.creativegrpcx.cutetownlife.core.saves.SaveMeta
import com.creativegrpcx.cutetownlife.core.saves.SaveProblem
import com.creativegrpcx.cutetownlife.core.saves.SaveStore
import com.creativegrpcx.cutetownlife.core.saves.SlotEntry
import com.creativegrpcx.cutetownlife.core.saves.SlotInfo
import com.creativegrpcx.cutetownlife.core.saves.WriteResult
import com.creativegrpcx.cutetownlife.core.sim.Action
import com.creativegrpcx.cutetownlife.core.sim.GameState
import com.creativegrpcx.cutetownlife.core.sim.NightSummary
import com.creativegrpcx.cutetownlife.core.sim.Outcome
import com.creativegrpcx.cutetownlife.core.sim.PlayerAction
import com.creativegrpcx.cutetownlife.core.sim.isNeighbor
import com.creativegrpcx.cutetownlife.core.sim.newSolo
import kotlin.time.TimeMark
import kotlin.time.TimeSource
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.onStart
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.withContext
import okio.Buffer

/**
 * The [GameRepository] and [SavesRepository] on this device: one [Table] shared by the human and the neighbors, and
 * the slots in [store], changed only on [dispatcher] (serial, so actions and saves never interleave). [seeds] gives a
 * new world its seed (the engine itself only rolls [SeededRandom][com.creativegrpcx.cutetownlife.core.sim.SeededRandom]);
 * [time] measures the play time.
 */
internal class DefaultGameRepository(
    private val store: SaveStore,
    private val dispatcher: CoroutineDispatcher,
    private val seeds: () -> Int,
    private val time: TimeSource = TimeSource.Monotonic,
) : GameRepository,
    SavesRepository {
    /** The running game's engine side. */
    private class Session(
        val slot: Int,
        val table: Table,
        val log: StepLog,
        val neighbors: Neighbors,
        val villageName: String,
        val playedBefore: Long,
        val since: TimeMark,
        var portraitLayers: List<String>,
        var tutorial: TutorialProgress,
        var saved: SavedAt?,
    ) {
        /** Today's neighbor steps (CTL-877), written by [log] when they played. */
        var steps: List<NeighborStep> = emptyList()

        val playerId: String = table.state.players.first { it.human }.id
    }

    private var session: Session? = null

    /** The server world being played instead of [session] (CTL-985), or null. */
    private var remote: RemoteGame? = null
    private val running = MutableStateFlow<RunningGame?>(null)
    private val nightEvents = Channel<NightSummary>(Channel.UNLIMITED)

    override val game: StateFlow<RunningGame?> = running.asStateFlow()
    override val nights: Flow<NightSummary> = nightEvents.receiveAsFlow()

    private val slots = MutableStateFlow<SaveSlots?>(null)
    override val saves: Flow<SaveSlots> = slots
        .onStart { if (slots.value == null) withContext(dispatcher) { refreshSlots() } }
        .filterNotNull()

    override suspend fun delete(slot: Int): Boolean = withContext(dispatcher) {
        // A game running in the slot ends with it, so no autosave brings it back.
        if (session?.slot == slot) {
            session = null
            running.value = null
        }
        val done = store.delete(slot) == WriteResult.Done
        refreshSlots()
        done
    }

    override suspend fun exportFile(slot: Int): ByteArray? = withContext(dispatcher) {
        // The game in this slot goes into the file as it is now, not as its last autosave left it.
        if (session?.slot == slot) saveNow().also { session?.let(::publish) }
        val file = Buffer()
        if (store.exportSlot(slot, file) == WriteResult.Done) file.readByteArray() else null
    }

    override suspend fun readSaveFile(file: ByteArray): SlotCard? = withContext(dispatcher) {
        store.peek(Buffer().write(file))?.toCard()
    }

    override suspend fun importFile(file: ByteArray, slot: Int): Boolean = withContext(dispatcher) {
        if (session?.slot == slot) return@withContext false
        val done = store.importSlot(Buffer().write(file), slot) == WriteResult.Done
        refreshSlots()
        done
    }

    override suspend fun newGame(slot: Int, setup: NewGame): OpenResult = withContext(dispatcher) {
        leaveRemote()
        val seed = seeds()
        val start = GameState.newSolo(seed = seed, role = setup.role, pet = setup.pet, petName = setup.petName)
        val human = start.players.first { it.human }.id
        val drama = start.tunables.drama.copy(politics = setup.politics, incidents = setup.incidents)
        val gov = start.tunables.government
        val pains = gov.town.pains.copy(enabled = setup.growingPains)
        val state = start.copy(
            players = start.players.map { if (it.id == human) it.copy(name = setup.name) else it },
            tunables = start.tunables.copy(
                drama = drama,
                government = gov.copy(town = gov.town.copy(pains = pains)),
            ),
            growthPace = setup.growthPace,
        )
        start(slot, state, setup.villageName, playedBefore = 0, setup.look, TutorialProgress())
        val saved = saveNow()
        session?.let(::publish)
        if (saved) OpenResult.Opened() else OpenResult.Failed("couldn't write slot $slot")
    }

    override suspend fun open(slot: Int): OpenResult = withContext(dispatcher) {
        leaveRemote()
        if (session?.slot == slot) return@withContext OpenResult.Opened()
        when (val loaded = store.load(slot)) {
            is LoadResult.Loaded -> {
                val info = loaded.info
                start(
                    slot,
                    loaded.state,
                    villageName = info?.villageName ?: GameRepository.DEFAULT_VILLAGE,
                    playedBefore = info?.playTimeSeconds ?: 0,
                    portraitLayers = info?.portraitLayers.orEmpty(),
                    tutorial = TutorialProgress(
                        seen = info?.tutorialSeen.orEmpty().toSet(),
                        skipped = info?.tutorialSkipped ?: false,
                        guideRead = info?.guideRead.orEmpty().toSet(),
                        fundBoardSeen = info?.fundBoardSeen ?: false,
                        bookSeenDay = info?.bookSeenDay,
                    ),
                )
                OpenResult.Opened(recovered = loaded.recovered != null)
            }

            LoadResult.Empty -> OpenResult.Empty

            is LoadResult.Failed -> OpenResult.Failed("${describe(loaded.world)}; backup: ${describe(loaded.backup)}")
        }
    }

    override suspend fun act(action: Action): Outcome? {
        remote?.let { return it.act(action) }
        return actHere(action)
    }

    private suspend fun actHere(action: Action): Outcome? = withContext(dispatcher) {
        val current = session ?: return@withContext null
        val before = current.table.state.date
        val outcome = current.table.apply(PlayerAction(current.playerId, action))
        if (outcome.accepted && outcome.state.date != before) {
            outcome.state.lastNight?.let { nightEvents.trySend(it) }
            morning(current)
            saveNow()
        }
        publish(current)
        outcome.copy(state = current.table.state)
    }

    override suspend fun updateTutorial(progress: TutorialProgress) = withContext(dispatcher) {
        remote?.let {
            it.tutorial = progress
            it.publish()
            return@withContext
        }
        val current = session ?: return@withContext
        current.tutorial = progress
        saveNow()
        publish(current)
    }

    override suspend fun updateLook(look: List<String>) = withContext(dispatcher) {
        remote?.let {
            it.look = look
            it.publish()
            return@withContext
        }
        val current = session ?: return@withContext
        current.portraitLayers = look
        saveNow()
        publish(current)
    }

    override suspend fun moved(map: String, x: Int, y: Int) {
        remote?.moved(map, x, y)
    }

    override suspend fun reconnect() {
        remote?.reconnect()
    }

    override suspend fun awayNightsSeen() {
        remote?.awayNightsSeen()
    }

    override suspend fun say(said: ChatSaid): ChatSent = remote?.say(said) ?: ChatSent.NotConnected

    override suspend fun save(): Boolean = withContext(dispatcher) {
        remote?.let { return@withContext it.save() }
        saveNow().also { session?.let(::publish) }
    }

    override suspend fun close() = withContext(dispatcher) {
        if (leaveRemote()) return@withContext
        saveNow()
        session = null
        running.value = null
    }

    /**
     * The game becomes the server world [game] (CTL-985): a solo game running is saved and stops. [game] publishes
     * itself through [publishRemote] and sends its nights to [remoteNight].
     */
    internal suspend fun attach(game: RemoteGame) = withContext(dispatcher) {
        val before = remote
        if (before != null && before !== game) before.leave()
        saveNow()
        session = null
        remote = game
    }

    /** [game]'s running game now, while it is the one attached. */
    internal fun publishRemote(game: RemoteGame, running: RunningGame) {
        if (remote === game) this.running.value = running
    }

    /** A night the server world ran (one on every device). */
    internal fun remoteNight(game: RemoteGame, summary: NightSummary) {
        if (remote === game) nightEvents.trySend(summary)
    }

    /** [game] ended (the host stopped hosting here): no game runs. */
    internal suspend fun detach(game: RemoteGame) = withContext(dispatcher) {
        if (remote === game) {
            remote = null
            running.value = null
        }
    }

    /** Leaves the server world being played, if any; true when there was one. */
    private suspend fun leaveRemote(): Boolean {
        val game = remote ?: return false
        remote = null
        running.value = null
        game.leave()
        return true
    }

    private fun start(
        slot: Int,
        state: GameState,
        villageName: String,
        playedBefore: Long,
        portraitLayers: List<String>,
        tutorial: TutorialProgress,
    ) {
        // A game running in another slot is kept before this one takes over.
        if (session?.slot != slot) saveNow()
        val table = Table(state)
        // The neighbors play through the log, which only watches (CTL-877): their day is the same without it.
        val log = StepLog(table)
        val next = Session(
            slot = slot,
            table = table,
            log = log,
            neighbors = Neighbors(log, state.rngState),
            villageName = villageName,
            playedBefore = playedBefore,
            since = time.markNow(),
            portraitLayers = portraitLayers,
            tutorial = tutorial,
            // What the slot holds: the state just loaded (a new game's first save sets it again).
            saved = savedAt(state),
        )
        session = next
        morning(next)
        publish(next)
    }

    /** The neighbors play their day if they haven't yet (a new morning, or a game saved before they did). */
    private fun morning(session: Session) {
        if (session.table.state.players.none { it.isNeighbor && it.bedtime == null }) return
        session.log.clear()
        session.neighbors.playDay()
        val today = session.table.state.date
        session.steps = session.log.steps.filter { it.date == today }
            .map { NeighborStep(it.playerId, it.from, it.until, it.action) }
    }

    private fun publish(session: Session) {
        running.value = RunningGame(
            session.slot,
            session.table.state,
            session.playerId,
            session.villageName,
            look = session.portraitLayers,
            tutorial = session.tutorial,
            saved = session.saved,
            neighborSteps = session.steps,
        )
    }

    private fun savedAt(state: GameState): SavedAt? =
        state.players.firstOrNull { it.human }?.let { SavedAt(state.date, it.clock) }

    private fun saveNow(): Boolean {
        val current = session ?: return false
        val meta = SaveMeta(
            villageName = current.villageName,
            playTimeSeconds = current.playedBefore + current.since.elapsedNow().inWholeSeconds,
            portraitLayers = current.portraitLayers,
            tutorialSeen = current.tutorial.seen.sorted(),
            tutorialSkipped = current.tutorial.skipped,
            guideRead = current.tutorial.guideRead.sorted(),
            fundBoardSeen = current.tutorial.fundBoardSeen,
            bookSeenDay = current.tutorial.bookSeenDay,
        )
        val done = store.save(current.slot, current.table.state, meta) == WriteResult.Done
        if (done) current.saved = savedAt(current.table.state)
        refreshSlots()
        return done
    }

    private fun refreshSlots() {
        slots.value = SaveSlots(
            slots = store.slots().map { entry ->
                when (entry) {
                    is SlotEntry.Empty -> SaveSlot.Empty(entry.slot)
                    is SlotEntry.Filled -> SaveSlot.Filled(entry.slot, entry.info?.toCard())
                }
            },
            last = store.lastSaved(),
        )
    }

    private fun describe(problem: SaveProblem): String = when (problem) {
        SaveProblem.Missing -> "missing"
        is SaveProblem.Unreadable -> "unreadable (${problem.message})"
        is SaveProblem.Undecodable -> "doesn't load (${problem.result})"
    }
}

private fun SlotInfo.toCard() = SlotCard(characterName, role, villageName, date, cash, playTimeSeconds)
