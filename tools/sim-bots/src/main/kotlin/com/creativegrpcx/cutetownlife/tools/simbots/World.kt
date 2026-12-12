package com.creativegrpcx.cutetownlife.tools.simbots

import com.creativegrpcx.cutetownlife.core.ai.Brain
import com.creativegrpcx.cutetownlife.core.ai.ButcherBrain
import com.creativegrpcx.cutetownlife.core.ai.ContractDecline
import com.creativegrpcx.cutetownlife.core.ai.FarmerBrain
import com.creativegrpcx.cutetownlife.core.ai.GameTable
import com.creativegrpcx.cutetownlife.core.ai.Style
import com.creativegrpcx.cutetownlife.core.ai.Table
import com.creativegrpcx.cutetownlife.core.ai.VendorBrain
import com.creativegrpcx.cutetownlife.core.ai.WorkerBrain
import com.creativegrpcx.cutetownlife.core.ai.brainFor
import com.creativegrpcx.cutetownlife.core.model.GameDate
import com.creativegrpcx.cutetownlife.core.sim.Action
import com.creativegrpcx.cutetownlife.core.sim.Balance
import com.creativegrpcx.cutetownlife.core.sim.GameState
import com.creativegrpcx.cutetownlife.core.sim.IncidentLevel
import com.creativegrpcx.cutetownlife.core.sim.MoneyFlow
import com.creativegrpcx.cutetownlife.core.sim.OrderSide
import com.creativegrpcx.cutetownlife.core.sim.Outcome
import com.creativegrpcx.cutetownlife.core.sim.Player
import com.creativegrpcx.cutetownlife.core.sim.PlayerAction
import com.creativegrpcx.cutetownlife.core.sim.Politics
import com.creativegrpcx.cutetownlife.core.sim.Role
import com.creativegrpcx.cutetownlife.core.sim.TownLevel
import com.creativegrpcx.cutetownlife.core.sim.TownProject
import com.creativegrpcx.cutetownlife.core.sim.Tunables
import com.creativegrpcx.cutetownlife.core.sim.build
import com.creativegrpcx.cutetownlife.core.sim.catalog.ItemIds
import com.creativegrpcx.cutetownlife.core.sim.completeProject
import com.creativegrpcx.cutetownlife.core.sim.feedPrice
import com.creativegrpcx.cutetownlife.core.sim.join
import com.creativegrpcx.cutetownlife.core.sim.netWorth
import com.creativegrpcx.cutetownlife.core.sim.sizedFor
import com.creativegrpcx.cutetownlife.core.sim.wholesaleMidPrice
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject

/** One seat in a [World]: its scenario [spec] and the brain that plays player [Brain.playerId]. */
class Actor(val spec: ActorSpec, val bot: Brain) {
    val playerId: String get() = bot.playerId
}

/**
 * Many players on one engine: every actor plays player `p1`, `p2`, … of one [GameState], in scenario order. A day:
 * actors whose [ActorSpec.joinDay] it is join (with the join grant), scheduled [projects] finish, then each actor
 * plans its day and goes to bed, the first actor rotating by one each day so no one always shops first; the night
 * runs once, when the last one is asleep; then whoever passed out wakes. The world plays by [tunables], and is sized
 * for the humans present on day 1 (Design Review M7). The scenario's [events][EventSpec] are scheduled from day 1,
 * next to the ones the world rolls each season. The AI Chief's town projects (CTL-932) are off unless [aiChief]: a
 * scenario schedules its own [projects] and [quarryOpensDay]; [projectDays] says when each was funded and finished.
 * Incidents and politics (CTL-956, [DramaTunables]) are Off and Clean unless [drama] keeps the tunables' own;
 * [incidents] counts each actor's thefts and sick days.
 */
class World(
    val actors: List<ActorSpec>,
    seed: Int,
    tunables: Tunables = Balance.DEFAULT,
    val projects: List<ProjectSpec> = emptyList(),
    events: List<EventSpec> = emptyList(),
    /** The morning the quarry road opens (CTL-703, [TownProject.QUARRY_ROAD]); null: never. */
    val quarryOpensDay: Int? = null,
    /** True: the AI Chief funds and builds town projects (CTL-932); false (the default) turns it off in [tunables]. */
    aiChief: Boolean = false,
    /** Which of the tunables' drama settings the world keeps (CTL-956); the rest play Off / Clean, the default all. */
    drama: DramaKept = DramaKept(),
    /** True: villagers post hauls (CTL-1014); false (the default) sets their chance to 0 in [tunables]. */
    hauls: Boolean = false,
    /** True: growing pains act at City level (CTL-1024); false (the default) switches them off in [tunables]. */
    pains: Boolean = false,
    /** True: town buildings cost upkeep and close (CTL-1030); false (the default) switches upkeep off in [tunables]. */
    upkeep: Boolean = false,
) {
    private val table = Table(
        start(
            actors,
            seed,
            tunables.withAiChief(aiChief).withDrama(drama).withHauls(hauls).withPains(pains).withUpkeep(upkeep),
        ).let { state ->
            state.copy(
                economyEvents = (
                    state.economyEvents + events.map {
                        it.event(tunables)
                    }
                    ).sortedBy { it.startDay },
            )
        },
    )
    private val seed = seed

    /** What the brains play on: [table], watched for what the night summary doesn't tell (CTL-409). */
    private val watched = WatchedTable(table)

    /** Every buy offer the brains made and how it went (CTL-861, [WatchedTable.offers]). */
    val offers: Map<Int, OfferWatch> get() = watched.offers

    /** The board sell orders by the poster's role and good (CTL-882, [WatchedTable.sellPosts]). */
    val sellPosts: Map<Pair<Role, String>, PostWatch> get() = watched.sellPosts

    /** The actors in scenario order, joined or not yet. */
    val seats: List<Actor> = actors.mapIndexed { i, spec ->
        Actor(
            spec,
            brain(spec, watched, playerId(i), styleSeed(seed, i)).apply {
                startDelayMinutes =
                    spec.startDelayMinutes
            },
        )
    }

    init {
        watched.farmerDeclines = { seats.mapNotNull { (it.bot as? FarmerBrain)?.declines } }
    }

    val state: GameState get() = table.state

    /** The state the last night started from: every stall as it was listed, every inventory before spoilage. */
    val evening: GameState? get() = watched.evening

    /**
     * What [playerId]'s held inputs were paid (CTL-515): feed, a butcher's corn and a vendor's stock (CTL-842); 0
     * before it is first watched.
     */
    fun heldInputs(playerId: String): Long = watched.inputs[playerId]?.value ?: 0

    /** What [playerId]'s stock that spoiled has cost so far (a vendor's, [HeldInputs.stockSpoiled]; CTL-848). */
    fun stockSpoiled(playerId: String): Long = watched.inputs[playerId]?.stockSpoiled ?: 0

    /** What [playerId] did today that the night summary doesn't show; the next call starts a new day. */
    fun takeDayWatch(playerId: String): DayWatch = watched.watch.remove(playerId) ?: DayWatch()

    /** Nights run so far, and the action that started each (always the last actor of that day going to bed). */
    val nightTriggers get() = table.nightTriggers.toList()

    /** Each late joiner's net worth on the morning it joined, kit and grant included (gained net worth starts there). */
    val joinedNetWorth = mutableMapOf<String, Long>()

    private var daysPlayed = 0

    /** Whether [actor] is in the world yet. */
    fun joined(actor: Actor): Boolean = state.players.any { it.id == actor.playerId }

    /**
     * The actors in the order they play on the [day]-th day (0 is day 1), those not joined yet left out: the AI
     * neighbors first, in seat order, as the game drives them at the start of each day (core:ai `Neighbors`, CTL-313);
     * then the humans in real time: those with a [ActorSpec.realTimeOrder] first, in that order, the rest rotating by
     * one each day, and [Style.WAIT_AT_DAWN] actors last of all.
     */
    fun order(day: Int): List<Actor> {
        val neighbors = seats.filter { it.spec.kind == Kind.NEIGHBOR && joined(it) }
        val humans = seats.indices.map { seats[(it + day) % seats.size] }
            .filter { it.spec.kind == Kind.HUMAN && joined(it) }
            .sortedWith(
                compareBy(
                    { if (it.spec.style == Style.WAIT_AT_DAWN) 1 else 0 },
                    { it.spec.realTimeOrder ?: Int.MAX_VALUE },
                ),
            )
        return neighbors + humans
    }

    /** Plays [days] days; [afterNight] sees the world each morning, after the night and the wake-ups. */
    fun play(days: Int, afterNight: (World) -> Unit = {}) = repeat(days) {
        morning()
        val order = order(daysPlayed)
        val nightsBefore = table.nights
        if (state.tunables.boardBrains.vendorAfternoonBoard) {
            // CTL-883: every actor's day first, then the evening errands (the vendors' afternoon run) and bed, so a
            // vendor sees what everyone posted today. Off: each actor's whole day in turn, as before.
            order.forEach { it.bot.playDayAwake() }
            order.forEach {
                it.bot.evening()
                it.bot.toBed()
            }
        } else {
            order.forEach { it.bot.playDay() }
        }
        check(table.nights == nightsBefore + 1) { "day ${daysPlayed + 1} ran ${table.nights - nightsBefore} nights" }
        order.forEach { it.bot.wake() }
        watchProjects()
        watchTownLevel()
        watchIncidents()
        daysPlayed++
        afterNight(this)
    }

    /** The first day the world played at Town level or above (CTL-995), or null while it is a Village. */
    var townDay: Int? = null
        private set

    private fun watchTownLevel() {
        if (townDay == null && state.townLevel >= TownLevel.TOWN) townDay = state.townLevelSince
    }

    /** Each town project the AI Chief funded or finished so far (CTL-932): the nights it happened. */
    val projectDays: Map<TownProject, ProjectDays> get() = projectWatch

    private val projectWatch = linkedMapOf<TownProject, ProjectDays>()

    /** After a night: the running project's funded night, and the project finished last night. */
    private fun watchProjects() {
        val night = state.lastNight?.night?.day ?: return
        state.townProject?.takeIf { it.buildingFrom == night + 1 }?.let {
            projectWatch[it.project] = ProjectDays(funded = night)
        }
        state.lastNight?.projectFinished?.let {
            projectWatch[it] = (projectWatch[it] ?: ProjectDays()).copy(finished = night)
        }
    }

    /** Each player's thefts, units stolen, sick days (CTL-956) and kitchen fires (CTL-965) so far, by player id; empty while incidents are Off. */
    val incidents: Map<String, IncidentCount> get() = incidentWatch

    private val incidentWatch = linkedMapOf<String, IncidentCount>()

    /** After a night: tonight's kitchen fires (CTL-965) and thefts, and a sick day for each player sick this morning. */
    private fun watchIncidents() {
        val night = state.lastNight ?: return
        night.players.filter { it.fire }.forEach { player ->
            val count = incidentWatch[player.playerId] ?: IncidentCount()
            incidentWatch[player.playerId] = count.copy(fires = count.fires + 1)
        }
        night.players.forEach { player ->
            val theft = player.theft ?: return@forEach
            val count = incidentWatch[player.playerId] ?: IncidentCount()
            incidentWatch[player.playerId] = count.copy(thefts = count.thefts + 1, units = count.units + theft.units)
        }
        state.players.filter { it.sick != null }.forEach { player ->
            val count = incidentWatch[player.id] ?: IncidentCount()
            incidentWatch[player.id] = count.copy(sickDays = count.sickDays + 1)
        }
    }

    /** Today's joiners join, then today's projects finish. */
    private fun morning() {
        val today = state.date.day
        seats.forEachIndexed { i, actor ->
            if (actor.spec.joinDay == today && !joined(actor)) {
                table.update { it.join(newPlayer(actor.spec, i, seed, it.tunables)) }
                joinedNetWorth[actor.playerId] = state.netWorth(actor.playerId)
            }
        }
        projects.filter { it.day == today }.forEach { project -> table.update { it.completeProject(project.size) } }
        if (today == quarryOpensDay) table.update { it.build(TownProject.QUARRY_ROAD) }
    }

    companion object {
        fun playerId(index: Int): String = "p${index + 1}"

        /** [this] with the AI Chief's town projects on or off (CTL-932, [GovernmentTunables.aiChiefBuilds]). */
        fun Tunables.withAiChief(on: Boolean): Tunables =
            if (government.aiChiefBuilds == on) this else copy(government = government.copy(aiChiefBuilds = on))

        /**
         * [this] with incidents Off and politics Clean (CTL-956) unless [kept] keeps the tunables' own: brains never
         * skim, report or answer incidents, so the worlds play without them.
         */
        fun Tunables.withDrama(kept: DramaKept): Tunables = copy(
            drama = drama.copy(
                incidents = if (kept.incidents) drama.incidents else IncidentLevel.OFF,
                politics = if (kept.politics) drama.politics else Politics.CLEAN,
            ),
        )

        /**
         * [this] with hauls off (CTL-1014, [RequestTunables.haulChancePercent] 0) unless [on]: no brain takes, loads or
         * delivers one, and a haul on the board would only take a BRING's room and move the request ids, so the worlds
         * play without them, as the saves before CTL-1014 did.
         */
        fun Tunables.withHauls(on: Boolean): Tunables =
            if (on) this else copy(requests = requests.copy(haulChancePercent = 0))

        /**
         * [this] with growing pains off (CTL-1024, [GrowingPainsTunables.enabled] false) unless [on]: no brain joins a
         * clean-up or proposes, so the worlds play without them, as the saves before CTL-1024 did.
         */
        fun Tunables.withPains(on: Boolean): Tunables = if (on || !government.town.pains.enabled) {
            this
        } else {
            copy(
                government = government.copy(
                    town = government.town.copy(pains = government.town.pains.copy(enabled = false)),
                ),
            )
        }

        /**
         * [this] with building upkeep off (CTL-1030, [UpkeepTunables.enabled] false) unless [on]: no brain reads it, so the
         * worlds play without it, as the saves before CTL-1030 did.
         */
        fun Tunables.withUpkeep(on: Boolean): Tunables = if (on || !government.town.upkeep.enabled) {
            this
        } else {
            copy(
                government = government.copy(
                    town = government.town.copy(upkeep = government.town.upkeep.copy(enabled = false)),
                ),
            )
        }

        /**
         * Whether a scenario's [overrides] turn building upkeep on (CTL-1030): any `government.town.upkeep` key, or the
         * `government.town` or `government` group.
         */
        fun upkeepIn(overrides: Map<String, JsonElement>): Boolean = overrides.keys.any {
            it == "government" || it == "government.town" || it == "government.town.upkeep" ||
                it.startsWith("government.town.upkeep.")
        }

        /**
         * Whether a scenario's [overrides] turn growing pains on (CTL-1024): any `government.town.pains` key, or the
         * `government.town` or `government` group.
         */
        fun painsIn(overrides: Map<String, JsonElement>): Boolean = overrides.keys.any {
            it == "government" || it == "government.town" || it == "government.town.pains" ||
                it.startsWith("government.town.pains.")
        }

        /** Whether a scenario's [overrides] turn hauls on (CTL-1014): `requests.haulChancePercent` or the `requests` group. */
        fun haulsIn(overrides: Map<String, JsonElement>): Boolean =
            overrides.keys.any { it == "requests" || it == "requests.haulChancePercent" }

        /**
         * Which drama settings a scenario's [overrides] set (CTL-956): `drama.incidents`, `drama.politics` or the whole
         * `drama` group; a world plays the others Off and Clean.
         */
        fun dramaIn(overrides: Map<String, JsonElement>): DramaKept = DramaKept(
            incidents = overrides.keys.any { it == "drama" || it == "drama.incidents" },
            politics = overrides.keys.any { it == "drama" || it == "drama.politics" },
        )

        /**
         * Whether a scenario's [overrides] turn the AI Chief on (CTL-932): only when they set
         * `government.aiChiefBuilds` (or the whole `government` group); a world leaves it off otherwise.
         */
        fun aiChiefIn(overrides: Map<String, JsonElement>): Boolean =
            (overrides.keys.any { it == "government" || it == "government.aiChiefBuilds" }) &&
                Balance.DEFAULT.withOverrides(overrides).government.aiChiefBuilds

        /**
         * The world on day 1: each actor present from day 1 is that role's new-game player, renumbered; the village is
         * sized for the humans among them.
         */
        fun start(actors: List<ActorSpec>, seed: Int, tunables: Tunables = Balance.DEFAULT): GameState {
            val present = actors.withIndex().filter { (_, spec) -> spec.joinDay <= 1 }
            return GameState(
                players = present.map { (i, spec) -> newPlayer(spec, i, seed, tunables) },
                rngState = seed,
                tunables = tunables,
            ).sizedFor(humans = present.count { it.value.kind == Kind.HUMAN })
        }

        /** The [index]-th actor's player: its role's starter kit, renumbered, human or neighbor. */
        private fun newPlayer(spec: ActorSpec, index: Int, seed: Int, tunables: Tunables): Player =
            newGame(spec.role, seed, tunables).players.single()
                .copy(
                    id = playerId(index),
                    name = "${spec.role.label} ${index + 1}",
                    human = spec.kind == Kind.HUMAN,
                    difficulty = if (spec.kind == Kind.NEIGHBOR) spec.difficulty else null,
                )

        private fun newGame(role: Role, seed: Int, tunables: Tunables): GameState = when (role) {
            Role.FARMER -> GameState.newFarmer(seed, tunables)
            Role.VENDOR -> GameState.newVendor(seed, tunables)
            Role.BUTCHER -> GameState.newButcher(seed, tunables)
            Role.WORKER -> GameState.newWorker(seed, tunables)
            Role.FISHER -> GameState.newFisher(seed, tunables)
        }

        /** The seed of the [index]-th actor's own style stream in a world on [seed]: one stream per actor and seed. */
        fun styleSeed(seed: Int, index: Int): Int = seed * 1_000 + index + 1

        private fun brain(spec: ActorSpec, table: GameTable, playerId: String, styleSeed: Int): Brain =
            brainFor(spec.role, table, playerId, spec.style, styleSeed, spec.difficulty, spec.sellLive, spec.miner)
    }
}

/**
 * One player's day as the [WatchedTable] saw it (CTL-409): kilos of corn that came into the inventory by day
 * ([cornIn]: harvests, purchases, board fills; not unsold stock coming back at night), corn the animals ate
 * ([cornFed] kilos over [cornFeedings] feedings), what each harvest brought in ([grown], units per good) and what the
 * player bought off the board ([boardBought], units per good). Mining (CTL-704): the clock minutes of its mining
 * actions ([isMining]: the pass, the trips, the swings and cave moves, storage, selling mined goods, smelting, gear, the
 * injury's treatment), the money they moved ([miningPesos]), the trips to the quarry and the injuries, and the quarry
 * pass bought ([quarryPass]). The working day (CTL-852): the clock when its first accepted action of the day began
 * ([firstClock], -1 before one) and when its last one ended ([lastClock]: going to bed, or passing out), so waiting at
 * the stall or for the market counts; and the clock minutes of its side-job shifts ([shiftMinutes]).
 */
class DayWatch {
    var firstClock = -1
    var lastClock = 0
    var shiftMinutes = 0

    /** The clock from the first action to bed (CTL-852): sleep and the time after passing out aren't in it. */
    val workingMinutes: Int get() = if (firstClock < 0) 0 else lastClock - firstClock

    var cornIn = 0L
    var cornFed = 0L
    var cornFeedings = 0
    val grown = mutableMapOf<String, Long>()
    val boardBought = mutableMapOf<String, Long>()

    /**
     * What it bought for its work today (CTL-861), by "channel good": `wholesale` (the market), `feed` (the feed store,
     * good `feed`), `board` (another player's sell order it filled, or its buy order another player filled) and
     * `contract` (its signed contracts' deliveries tonight).
     */
    val bought = mutableMapOf<String, Bought>()

    /** Adds [units] for [pesos] of [itemId] bought through [channel] to [bought]. */
    fun bought(channel: String, itemId: String, units: Long, pesos: Long) {
        val entry = bought.getOrPut("$channel $itemId") { Bought() }
        entry.units += units
        entry.pesos += pesos
    }
    var miningMinutes = 0
    var miningPesos = 0L
    var miningTrips = 0
    var miningInjuries = 0

    /** What the quarry pass cost today (money out, so ≤ 0): an asset, like upgrades (the PO's answer on #181). */
    var quarryPass = 0L

    /** The feed corn chain today (CTL-807). */
    val corn = CornWatch()
}

/**
 * One player's day in the feed corn chain (CTL-807): the corn buy and sell orders it posted (count, kg), the corn
 * supply contracts it offered (count, kg a night) and signed as the seller, plots it planted with corn and the kg it
 * harvested, the corn it
 * bought and sold on the board (kg, pesos), the corn its signed contracts brought it or took from it tonight (kg,
 * pesos), the feed its animals ate (grams), and right after it fed them, its herd's need a day and the feed stock left
 * (grams; [feedNeed] 0 when it didn't feed), the clock then (minutes), corn's board middle price at that hour
 * ([cornPrice], what its corn orders and contracts are priced at) and a kilo of feed's price × the corn ratio
 * ([cornValue], pesos × 1,000: the corn price test is cornPrice × (100 + fee) × 1,000 < cornValue × 100). [held]: its
 * corn when the night began.
 */
class CornWatch {
    var buyOrders = 0
    var buyOrderKg = 0L
    var sellOrders = 0
    var sellOrderKg = 0L
    var contractsOffered = 0
    var contractKgOffered = 0L
    var contractsSigned = 0
    var planted = 0
    var grown = 0L
    var boardBoughtKg = 0L
    var boardBoughtPesos = 0L
    var boardSoldKg = 0L
    var contractInKg = 0L
    var contractInPesos = 0L
    var contractOutKg = 0L
    var feedFedGrams = 0L
    var feedNeed = 0L
    var feedStock = 0L
    var held = 0L
    var feedClock = 0
    var cornPrice = 0L
    var cornValue = 0L

    /** days.csv's values, in [Recorder.CORN_CHAIN_COLUMNS]' order. */
    fun columns(): List<Any> = listOf(
        buyOrders, buyOrderKg, sellOrders, sellOrderKg, contractsOffered, contractKgOffered, contractsSigned, planted,
        grown, boardBoughtKg, boardBoughtPesos, boardSoldKg, contractInKg, contractInPesos, contractOutKg, feedFedGrams,
        feedNeed, feedStock, held, feedClock, cornPrice, cornValue,
    )
}

/** Units and pesos bought through one channel (CTL-861, [DayWatch.bought]). */
class Bought {
    var units = 0L
    var pesos = 0L
}

/** How a watched buy offer left the board unsigned (CTL-861): its days ran out, or its offerer took it down. */
enum class OfferEnd { EXPIRED, TAKEN_DOWN }

/**
 * One buy offer on the board (CTL-861): the offerer's [role], the good, the kg a night offered, the day, whether it
 * was a renewal to one seller ([toOne]), its [price] a unit; then the kg a night signed over [signings], and, when it came down with some
 * of it unsigned ([ended]), that [unsignedKg] and the farmers' [reasons] as they last looked at it.
 */
class OfferWatch(
    val role: Role,
    val itemId: String,
    val kgPerDay: Long,
    val day: Int,
    val toOne: Boolean,
    val price: Long,
) {
    var signedKg = 0L
    var signings = 0
    var ended: OfferEnd? = null
    var unsignedKg = 0L
    var reasons: List<ContractDecline> = emptyList()
}

/** The board sell orders of one role for one good (CTL-882): orders posted, units, listing fees, units filled. */
class PostWatch {
    var orders = 0
    var units = 0L
    var fees = 0L
    var filled = 0L
}

/** A mining action (CTL-704): what the miner's time and money are measured on. */
internal val Action.isMining: Boolean
    get() = when (this) {
        Action.BuyQuarryPass, Action.BuyBackpack, is Action.GoToQuarry, is Action.LeaveQuarry, Action.MineNode,
        is Action.EnterCave, Action.MineRock, Action.DescendLadder, Action.LeaveCave, Action.StepBack, Action.ShoreUp,
        Action.KeepSwinging, Action.CollectQuarryStorage, Action.DeliverQuarryStorage, is Action.SellToHardware,
        is Action.SellToJunkshop, is Action.SellToFund, is Action.Smelt, is Action.BuyMiningGear, Action.TreatInjury,
        -> true

        else -> false
    }

/**
 * The world's [GameTable] for the brains: every action goes to [table] as before; this only watches. Per player it
 * keeps a [DayWatch] for the day, [inputs], its [HeldInputs] (CTL-515), and [evening], the state the last night
 * started from.
 */
class WatchedTable(private val table: Table) : GameTable {
    override val state: GameState get() = table.state

    var evening: GameState? = null
        private set

    val watch = mutableMapOf<String, DayWatch>()

    val inputs = mutableMapOf<String, HeldInputs>()

    override fun apply(action: PlayerAction): Outcome {
        val before = table.state
        val outcome = table.apply(action)
        if (outcome.state.date != before.date) {
            // The last one to bed starts the night: its working day ends where its clock stood (CTL-852; one that
            // passes out doing a last action loses that action's minutes here).
            before.players.firstOrNull { it.id == action.playerId }?.let { was ->
                watch[action.playerId]?.let { it.lastClock = maxOf(it.lastClock, was.clock.minutes) }
            }
            evening = before
            night(before, outcome.state)
            return outcome
        }
        if (outcome.rejection != null) return outcome
        val was = before.players.firstOrNull { it.id == action.playerId } ?: return outcome
        val now = outcome.state.players.first { it.id == action.playerId }
        held(before, action.playerId).byDay(was, now, fed = action.action == Action.FeedAnimals)
        vendorsStock(before, outcome.state)
        val day = watch.getOrPut(action.playerId) { DayWatch() }
        if (day.firstClock < 0) day.firstClock = was.clock.minutes
        day.lastClock = maxOf(day.lastClock, now.clock.minutes)
        if (action.action is Action.WorkShift) day.shiftMinutes += now.clock.minutes - was.clock.minutes
        if (action.action.isMining) {
            day.miningMinutes += now.clock.minutes - was.clock.minutes
            day.miningPesos += now.flowsToday.values.sum() - was.flowsToday.values.sum()
            if (action.action is Action.GoToQuarry) day.miningTrips++
            if (now.mining.injured && !was.mining.injured) day.miningInjuries++
            if (action.action == Action.BuyQuarryPass) {
                day.quarryPass += now.flowsToday.values.sum() - was.flowsToday.values.sum()
            }
        }
        val corn = now.inventory.count(ItemIds.CORN) - was.inventory.count(ItemIds.CORN)
        if (corn > 0) day.cornIn += corn
        watchCorn(action.action, before, was, now, day.corn)
        when (val done = action.action) {
            Action.FeedAnimals -> if (corn < 0) {
                day.cornFed -= corn
                day.cornFeedings++
            }

            is Action.Harvest, is Action.EarlyHarvest -> now.inventory.batches.keys.forEach { itemId ->
                val more = now.inventory.count(itemId) - was.inventory.count(itemId)
                if (more > 0) day.grown.merge(itemId, more, Long::plus)
            }

            is Action.FillOrder -> before.board.firstOrNull { it.id == done.orderId && it.side == OrderSide.SELL }
                ?.let { order -> day.boardBought.merge(order.itemId, done.quantity, Long::plus) }

            is Action.BuyWholesale -> day.bought("wholesale", done.itemId, done.quantity, paid(was, now))

            is Action.BuyFeed -> day.bought("feed", "feed", done.kg, paid(was, now))

            else -> Unit
        }
        (action.action as? Action.FillOrder)?.let { fill ->
            val order = before.board.firstOrNull { it.id == fill.orderId } ?: return@let
            val buyer = if (order.side == OrderSide.SELL) action.playerId else order.playerId
            watch.getOrPut(buyer) { DayWatch() }.bought(
                "board",
                order.itemId,
                fill.quantity,
                fill.quantity * order.price,
            )
        }
        watchSellPosts(action.action, before, was, now)
        watchOffers(action.action, before, outcome.state, was.role ?: return outcome)
        return outcome
    }

    /**
     * Every buy offer for a good, from whom, and how it went (CTL-861), by contract id: an offer signed in parts keeps
     * its id for the open rest.
     */
    val offers = linkedMapOf<Int, OfferWatch>()

    /** Every board sell order by the poster's role and good (CTL-882): posted, units, fees, units filled. */
    val sellPosts = sortedMapOf<Pair<Role, String>, PostWatch>(compareBy({ it.first }, { it.second }))

    /** [action]'s part in the board sell orders' story (CTL-882): posted by [was] (fee paid), or filled by another. */
    private fun watchSellPosts(action: Action, before: GameState, was: Player, now: Player) {
        when (action) {
            is Action.PostOrder -> if (action.side == OrderSide.SELL) {
                val post = sellPosts.getOrPut((was.role ?: return) to action.itemId) { PostWatch() }
                post.orders++
                post.units += action.quantity
                post.fees += paid(was, now)
            }

            is Action.FillOrder -> {
                val order = before.board.firstOrNull { it.id == action.orderId && it.side == OrderSide.SELL } ?: return
                val role = before.players.firstOrNull { it.id == order.playerId }?.role ?: return
                sellPosts.getOrPut(role to order.itemId) { PostWatch() }.filled += action.quantity
            }

            else -> Unit
        }
    }

    /** The farmer brains' reasons for the offers they left unsigned ([FarmerBrain.declines]); set by the [World]. */
    var farmerDeclines: () -> List<Map<Int, ContractDecline>> = { emptyList() }

    /** [action]'s part in the buy offers' story (CTL-861): offered, signed (in part), taken down. */
    private fun watchOffers(action: Action, before: GameState, after: GameState, role: Role) {
        when (action) {
            is Action.OfferContract -> if (action.side == OrderSide.BUY) {
                val known = before.contracts.map { it.id }.toSet()
                after.contracts.filter { it.id !in known }.forEach {
                    offers[it.id] =
                        OfferWatch(role, it.itemId, it.kgPerDay, after.date.day, it.to != null, it.price)
                }
            }

            is Action.AcceptContract -> {
                val offer = offers[action.contractId] ?: return
                val open = before.contracts.firstOrNull { it.id == action.contractId } ?: return
                offer.signedKg += action.kgPerDay ?: open.kgPerDay
                offer.signings++
            }

            is Action.CancelContract -> offers[action.contractId]?.let { offer ->
                if (before.contracts.any { it.id == action.contractId && !it.signed }) offer.ended = OfferEnd.TAKEN_DOWN
            }

            else -> Unit
        }
    }

    /** Open offers that came down tonight unsigned, with the farmers' reasons as they last saw them. */
    private fun watchOffersNight(evening: GameState, morning: GameState) {
        val still = morning.contracts.map { it.id }.toSet()
        evening.contracts.filter { !it.signed && it.side == OrderSide.BUY && it.id !in still }.forEach { open ->
            val offer = offers[open.id] ?: return@forEach
            offer.ended = OfferEnd.EXPIRED
            offer.unsignedKg = open.kgPerDay
            offer.reasons = farmerDeclines().mapNotNull { it[open.id] }
        }
    }

    /** The pesos [was] paid over one action, becoming [now]: what its day's money flows fell by. */
    private fun paid(was: Player, now: Player): Long = was.flowsToday.values.sum() - now.flowsToday.values.sum()

    /** [playerId]'s held inputs, watched from [before] on when they are new (a vendor's stock as it stands then). */
    private fun held(before: GameState, playerId: String): HeldInputs = inputs.getOrPut(playerId) {
        HeldInputs(before.players.first { it.id == playerId }, before.tunables, before.vendorStock(playerId))
    }

    /**
     * Every vendor's stock over one action, whoever acted (CTL-842): another player filling a vendor's buy order
     * hands it goods.
     */
    private fun vendorsStock(before: GameState, after: GameState) {
        before.players.filter { it.role == Role.VENDOR }.forEach { was ->
            val now = after.players.firstOrNull { it.id == was.id } ?: return@forEach
            held(before, was.id)
                .stockByDay(before.vendorStock(was.id), after.vendorStock(was.id), HeldInputs.stockPaid(was, now))
        }
    }

    /** [action]'s part in the feed corn chain (CTL-807), the player going from [was] to [now]; [before]: the world. */
    private fun watchCorn(action: Action, before: GameState, was: Player, now: Player, corn: CornWatch) {
        when (action) {
            is Action.PostOrder -> if (action.itemId == ItemIds.CORN) {
                if (action.side == OrderSide.BUY) {
                    corn.buyOrders++
                    corn.buyOrderKg += action.quantity
                } else {
                    corn.sellOrders++
                    corn.sellOrderKg += action.quantity
                }
            }

            is Action.OfferContract -> if (action.itemId == ItemIds.CORN) {
                corn.contractsOffered++
                corn.contractKgOffered += action.kgPerDay
            }

            is Action.AcceptContract ->
                if (before.contracts.any { it.id == action.contractId && it.itemId == ItemIds.CORN }) {
                    corn.contractsSigned++
                }

            is Action.Plant -> if (action.cropId == ItemIds.CORN) corn.planted++

            is Action.Harvest, is Action.EarlyHarvest ->
                corn.grown += (now.inventory.count(ItemIds.CORN) - was.inventory.count(ItemIds.CORN)).coerceAtLeast(0)

            is Action.FillOrder -> {
                val order = before.board.firstOrNull { it.id == action.orderId && it.itemId == ItemIds.CORN } ?: return
                val other = watch.getOrPut(order.playerId) { DayWatch() }.corn
                val (buyer, seller) = if (order.side == OrderSide.SELL) corn to other else other to corn
                buyer.boardBoughtKg += action.quantity
                buyer.boardBoughtPesos += action.quantity * order.price
                seller.boardSoldKg += action.quantity
            }

            Action.FeedAnimals -> {
                corn.feedFedGrams += (was.feedGrams - now.feedGrams).coerceAtLeast(0)
                corn.feedNeed = was.animals.sumOf { it.feedGrams(before.tunables) }
                corn.feedStock = now.feedGrams
                corn.feedClock = now.clock.minutes
                corn.cornPrice = before.wholesaleMidPrice(now.id, ItemIds.CORN)
                corn.cornValue = before.feedPrice(now, 1) * before.tunables.livestock.cornFeedPermille
            }

            else -> Unit
        }
    }

    /**
     * The night's corn contract deliveries (CTL-807), and every player's corn as the night began. A contract on its
     * last night is gone by morning: its delivery is taken as its kg or the seller's corn, whichever is less.
     */
    private fun watchCornNight(evening: GameState, morning: GameState) {
        evening.players.forEach { watch.getOrPut(it.id) { DayWatch() }.corn.held = it.inventory.count(ItemIds.CORN) }
        val night = evening.date.day
        evening.contracts.filter { it.itemId == ItemIds.CORN && it.signed && night in it.firstDay..it.lastDay }
            .forEach { contract ->
                val after = morning.contracts.firstOrNull { it.id == contract.id }
                val seller = evening.players.firstOrNull { it.id == contract.seller }
                val kg = after?.let { it.delivered - contract.delivered }
                    ?: minOf(contract.kgPerDay, seller?.inventory?.count(ItemIds.CORN) ?: 0L)
                if (kg <= 0) return@forEach
                contract.buyer?.let { watch.getOrPut(it) { DayWatch() }.corn }?.let {
                    it.contractInKg += kg
                    it.contractInPesos += kg * contract.price
                }
                contract.seller?.let { watch.getOrPut(it) { DayWatch() }.corn }?.let { it.contractOutKg += kg }
            }
    }

    /** Every good signed contracts brought their buyers tonight (CTL-861), as [watchCornNight] counts corn. */
    private fun watchContractsIn(evening: GameState, morning: GameState) {
        val night = evening.date.day
        evening.contracts.filter { it.signed && night in it.firstDay..it.lastDay }.forEach { contract ->
            val after = morning.contracts.firstOrNull { it.id == contract.id }
            val seller = evening.players.firstOrNull { it.id == contract.seller }
            val kg = after?.let { it.delivered - contract.delivered }
                ?: minOf(contract.kgPerDay, seller?.inventory?.count(contract.itemId) ?: 0L)
            if (kg <= 0) return@forEach
            contract.buyer?.let { watch.getOrPut(it) { DayWatch() } }
                ?.bought("contract", contract.itemId, kg, kg * contract.price)
        }
    }

    /**
     * The night from [evening] to [morning] for every player's held inputs: spoilage (and a vendor's stall sales,
     * CTL-842), then contract deliveries.
     */
    private fun night(evening: GameState, morning: GameState) {
        watchCornNight(evening, morning)
        watchOffersNight(evening, morning)
        watchContractsIn(evening, morning)
        val summary = morning.lastNight ?: return
        inputs.forEach { (id, held) ->
            val was = evening.players.firstOrNull { it.id == id } ?: return@forEach
            val now = morning.players.firstOrNull { it.id == id } ?: return@forEach
            val day = summary.players.firstOrNull { it.playerId == id } ?: return@forEach
            val purchases = (day.flows[MoneyFlow.BOARD_PURCHASES] ?: 0) -
                (was.flowsToday[MoneyFlow.BOARD_PURCHASES] ?: 0)
            held.byNight(was, now, spoiledCorn = day.spoiled[ItemIds.CORN] ?: 0, boardPurchases = purchases)
            if (was.role == Role.VENDOR) {
                held.stockByNight(evening.vendorStock(id), morning.vendorStock(id), day, paid = -purchases)
            }
        }
    }
}

/** "Farmer" for [Role.FARMER]. */
val Role.label: String get() = name.lowercase().replaceFirstChar { it.uppercase() }

/** One scenario on one seed, played to the end with [overrides] applied, with its CSV rows in [recorder]. */
class WorldRun(
    val scenario: Scenario,
    val seed: Int,
    val days: Int,
    val overrides: Map<String, JsonElement>,
    val world: World,
    val recorder: Recorder,
    val millis: Long,
)

/**
 * Plays [scenario] for [years] years on each seed 1..[seeds] (the scenario's own unless given), on the default
 * numbers with [overrides] applied (the scenario's own unless given), recording the CSV rows; [daily] adds a row per
 * actor per day. An unknown tunable or a wrong type throws an [IllegalArgumentException].
 */
fun runWorld(
    scenario: Scenario,
    seeds: Int = scenario.seeds,
    years: Int = scenario.years,
    daily: Boolean = false,
    overrides: Map<String, JsonElement> = scenario.overrides,
): List<WorldRun> {
    val tunables = Balance.DEFAULT.withOverrides(overrides)
    return (1..seeds).map { seed ->
        val days = years * GameDate.DAYS_PER_YEAR
        val started = System.nanoTime()
        val recorder = Recorder(scenario.name, seed, daily)
        val world = World(
            scenario.actors,
            seed,
            tunables,
            scenario.projects,
            scenario.events,
            scenario.quarryOpensDay,
            aiChief = World.aiChiefIn(overrides),
            drama = World.dramaIn(overrides),
            hauls = World.haulsIn(overrides),
            pains = World.painsIn(overrides),
            upkeep = World.upkeepIn(overrides),
        )
        recorder.begin(world)
        world.play(days, recorder::afterNight)
        WorldRun(scenario, seed, days, overrides, world, recorder, (System.nanoTime() - started) / 1_000_000)
    }
}

/**
 * The storms-off twins of a run (CTL-837): [scenario] on the same seeds, years and [overrides] with no storm rolled
 * ([Findings.stormsOff]). Bad luck reads each storm against them ([SeedTables.twin]).
 */
fun stormTwins(
    scenario: Scenario,
    seeds: Int = scenario.seeds,
    years: Int = scenario.years,
    overrides: Map<String, JsonElement> = scenario.overrides,
): List<WorldRun> = runWorld(scenario, seeds, years, overrides = Findings.stormsOff(overrides))

/**
 * The events-off twins of a run (CTL-845): [scenario] on the same seeds, years and [overrides] with every economy
 * event off (rolled, scheduled and the calendar's: [Findings.eventsOff]). Income in every event reads each event's
 * window against them ([SeedTables.eventTwin]); the findings' events-off run is the same.
 */
fun eventTwins(
    scenario: Scenario,
    seeds: Int = scenario.seeds,
    years: Int = scenario.years,
    overrides: Map<String, JsonElement> = scenario.overrides,
): List<WorldRun> =
    runWorld(scenario.copy(events = emptyList()), seeds, years, overrides = Findings.eventsOff(overrides))

/** [overrides] as one line of JSON (`{}` for none): what a run's report and CSVs start with, to reproduce it. */
fun overridesLine(overrides: Map<String, JsonElement>): String = JsonObject(overrides).toString()

/** A world run as text: the overrides, per seed each actor's end state, then every refused action by actor and kind. */
fun worldReport(runs: List<WorldRun>): String = buildString {
    val scenario = runs.first().scenario
    val overrides = runs.first().overrides
    appendLine("Overrides: " + if (overrides.isEmpty()) "none" else overridesLine(overrides))
    appendLine("World: ${scenario.name}, ${runs.first().days} days x ${runs.size} seeds")
    if (scenario.notes.isNotBlank()) appendLine(scenario.notes)
    runs.forEach { run ->
        appendLine()
        appendLine(
            "Seed ${run.seed}: day ${run.world.state.date.day}, ${run.world.nightTriggers.size} nights, ${run.millis} ms",
        )
        val rows = run.world.seats.filter(run.world::joined).map { actor ->
            val player = run.world.state.players.first { it.id == actor.playerId }
            listOf(
                actor.playerId,
                actor.spec.kind.name,
                actor.spec.role.label,
                actor.spec.style.name,
                peso(player.cash),
                peso(player.savings),
                actor.bot.log.size.toString(),
                actor.bot.rejections.size.toString(),
            )
        }
        table(listOf("Actor", "Kind", "Role", "Style", "Cash", "Savings", "Actions", "Refused"), rows)
        run.world.seats.filter { it.bot.rejections.isNotEmpty() }.forEach { actor ->
            val byKind = actor.bot.rejections.groupingBy { (action, rejection) ->
                "${action::class.simpleName} -> ${rejection::class.simpleName}"
            }.eachCount()
            appendLine("  ${actor.playerId} refused: " + byKind.entries.joinToString { "${it.key} x${it.value}" })
        }
    }
    if (runs.any { it.world.projectDays.isNotEmpty() }) {
        appendLine()
        append(projectReport(runs))
    }
    appendLine()
    appendLine(townLevelReport(runs))
    if (runs.any { it.world.state.tunables.drama.incidents != IncidentLevel.OFF }) {
        appendLine()
        append(incidentReport(runs))
    }
    appendLine()
    appendLine("Total ${runs.sumOf { it.millis }} ms")
}

/** Which of a scenario's drama settings a [World] keeps (CTL-956); false plays incidents Off and politics Clean. */
data class DramaKept(val incidents: Boolean = false, val politics: Boolean = false)

/** One player's incidents over a run (CTL-956): thefts, the units they took, mornings woken sick, kitchen fires (CTL-965). */
data class IncidentCount(val thefts: Int = 0, val units: Long = 0, val sickDays: Int = 0, val fires: Int = 0)

/**
 * Incidents per role (CTL-956, report only): each role's thefts, units stolen, sick days and kitchen fires (CTL-965)
 * over the run, summed over its actors and averaged over the seeds. Only humans have incidents, so AI neighbours' roles read 0.
 */
fun incidentReport(runs: List<WorldRun>): String = buildString {
    appendLine("Incidents (report only): per role, summed over its actors, mean of ${runs.size} seeds")
    val roles = runs.flatMap { run -> run.world.seats.map { it.spec.role } }.distinct()
    val rows = roles.map { role ->
        fun mean(of: (IncidentCount) -> Double): String = "%.1f".format(
            runs.map { run ->
                run.world.seats.filter { it.spec.role == role }
                    .sumOf { of(run.world.incidents[it.playerId] ?: IncidentCount()) }
            }.average(),
        )
        listOf(
            role.label,
            mean { it.thefts.toDouble() },
            mean { it.units.toDouble() },
            mean { it.sickDays.toDouble() },
            mean { it.fires.toDouble() },
        )
    }
    table(listOf("Role", "Thefts", "Units", "Sick days", "Fires"), rows)
}

/**
 * When the scenario's world reached Town (CTL-995, report only): the median first day at Town level over the seeds that
 * got there, or "not in the run".
 */
fun townLevelReport(runs: List<WorldRun>): String {
    val days = runs.mapNotNull { it.world.townDay }
    val reached = median(days.map { it.toDouble() })?.let { "day ${it.toInt()} (${days.size} of ${runs.size} seeds)" }
    return "Town level (report only): Town ${reached ?: "not in the run"}"
}

/** When a town project was funded (the night its cost was met) and finished (the night it was built), CTL-932. */
data class ProjectDays(val funded: Int? = null, val finished: Int? = null)

/**
 * The AI Chief's town projects over the seeds (CTL-932, report only): per project in the order they ran, the median
 * night it was funded and finished and on how many seeds; "-" where none got there.
 */
fun projectReport(runs: List<WorldRun>): String = buildString {
    appendLine("Town projects (AI Chief, report only): median night over the seeds that got there")
    val order = runs.flatMap { it.world.projectDays.keys }.distinct()
    val rows = order.map { project ->
        val funded = runs.mapNotNull { it.world.projectDays[project]?.funded }
        val finished = runs.mapNotNull { it.world.projectDays[project]?.finished }
        fun day(days: List<Int>): String = median(days.map { it.toDouble() })?.let { "day ${it.toInt()}" } ?: "-"
        listOf(
            project.name,
            day(funded),
            "${funded.size} of ${runs.size}",
            day(finished),
            "${finished.size} of ${runs.size}",
        )
    }
    table(listOf("Project", "Funded", "Seeds", "Finished", "Seeds"), rows)
}
