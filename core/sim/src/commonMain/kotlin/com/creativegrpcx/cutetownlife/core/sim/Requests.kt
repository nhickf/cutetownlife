package com.creativegrpcx.cutetownlife.core.sim

import com.creativegrpcx.cutetownlife.core.model.Clock
import com.creativegrpcx.cutetownlife.core.model.FixSpots
import com.creativegrpcx.cutetownlife.core.model.GameDate
import com.creativegrpcx.cutetownlife.core.model.Villagers
import kotlinx.serialization.Serializable

/**
 * Requests' numbers ([Tunables.requests], D-903, CTL-865): villagers post [perDayMin]..[perDayMax] a morning,
 * [afterLandfall] more the morning after a storm lands, while fewer than [maxOpen] are on the board; a player takes at
 * most [maxTaken] at once. Each wants [countMin]..[countMax] of a good, pays [payPercent] of its wholesale middle, is
 * due in [dueDaysMin]..[dueDaysMax] days (the posting day counted) and gives [xp] XP in the player's core skill.
 *
 * Fix requests (CTL-891): [fixAfterLandfallMin]..[fixAfterLandfallMax] the morning after a typhoon or super typhoon
 * lands (flagged [Request.storm]), else one at [fixChancePercent]; each pays [fixPayMin]..[fixPayMax] (whole ₱10), is due
 * in [fixDueDaysMin]..[fixDueDaysMax] days and takes [fixMinutes] and [fixStamina] at the spot for [fixXp] Labor XP
 * (the core-skill bonus as for a BRING). [maxOpen] and [maxTaken] count both kinds.
 *
 * Hauls (CTL-1014, D-1503): one at [haulChancePercent] a morning while none is on the board, [haulKgMin]..[haulKgMax]
 * kg in 10s; pay [haulCentavosPerKg] a kg inside the village, [haulAreaCentavosPerKg] a kg from the quarry (centavos:
 * 150 is ₱1.50), at least [haulMinPesos], rounded half up to ₱10; due in [haulDueDaysMin]..[haulDueDaysMax] days.
 * Loading takes [haulLoadMinutes]; the delivery gives [haulXp] Labor XP (the core-skill bonus as for a BRING).
 *
 * Repairs (CTL-1018): one at [repairChancePercent] a morning, [repairAfterLandfall] more after a typhoon landfall, only
 * while a human holds the Trades certificate; pay [repairPayMin]..[repairPayMax] (whole ₱10) + [repairPayPerLevel] a
 * Trades level past 1, due in [repairDueDaysMin]..[repairDueDaysMax] days; [repairMinutes], [repairStamina] and a spare
 * part at the place for [repairXp] Trades XP (plain).
 *
 * Player mechanics (CTL-1021): a player's broken vehicle asked for ([askForMechanic]) is due in [vehicleRepairDueDays]
 * days and needs Trades [vehicleRepairMotorLevel] for a motor vehicle (1 for a bicycle or kariton).
 */
@Serializable
data class RequestTunables(
    val perDayMin: Int = 1,
    val perDayMax: Int = 3,
    val afterLandfall: Int = 2,
    val maxOpen: Int = 6,
    val maxTaken: Int = 3,
    val countMin: Int = 3,
    val countMax: Int = 10,
    val payPercent: Int = 150,
    val dueDaysMin: Int = 1,
    val dueDaysMax: Int = 5,
    val xp: Long = 10,
    val fixAfterLandfallMin: Int = 2,
    val fixAfterLandfallMax: Int = 3,
    val fixChancePercent: Int = 15,
    val fixPayMin: Long = 300,
    val fixPayMax: Long = 600,
    val fixDueDaysMin: Int = 2,
    val fixDueDaysMax: Int = 4,
    val fixMinutes: Int = 60,
    val fixStamina: Int = 15,
    val fixXp: Long = 20,
    val haulChancePercent: Int = 40,
    val haulKgMin: Int = 40,
    val haulKgMax: Int = 300,
    val haulCentavosPerKg: Long = 150,
    val haulAreaCentavosPerKg: Long = 300,
    val haulMinPesos: Long = 20,
    val haulDueDaysMin: Int = 1,
    val haulDueDaysMax: Int = 2,
    val haulLoadMinutes: Int = 10,
    val haulXp: Long = 10,
    val repairChancePercent: Int = 35,
    val repairAfterLandfall: Int = 1,
    val repairPayMin: Long = 300,
    val repairPayMax: Long = 700,
    val repairPayPerLevel: Long = 100,
    val repairDueDaysMin: Int = 2,
    val repairDueDaysMax: Int = 4,
    val repairMinutes: Int = 60,
    val repairStamina: Int = 10,
    val repairXp: Long = 30,
    val vehicleRepairMotorLevel: Int = 2,
    val vehicleRepairDueDays: Int = 2,
)

/** What a [Request] asks for (D-903). Cater comes later. */
@Serializable
enum class RequestKind {
    /** Bring [Request.count] of [Request.itemId] to the requester. */
    BRING,

    /** Mend the fix spot [Request.place] (CTL-891): time and stamina at the spot, no goods. */
    FIX,

    /**
     * Find what the requester lost (CTL-957, D-1404): [Request.itemId] is one of [LOST_THINGS] (not a catalog item),
     * [Request.place] one of [FIND_PLACES]; time and stamina at the place, no goods.
     */
    FIND,

    /**
     * Haul [Request.count] kg of [Request.itemId] (CTL-1014, D-1503) from [Request.place] (one of [HAUL_FROM]) to
     * [Request.to] (one of [HAUL_TO]) on a vehicle: [Action.PickUpHaul] there, [Action.FinishRequest] at the other end.
     * The goods are the villager's: they never enter the bag.
     */
    HAUL,

    /**
     * Repair the villager's thing (CTL-1018, the design doc's Trades): [Request.itemId] is a [RepairThing.id] of
     * [REPAIR_THINGS] (not a catalog item), [Request.place] one of [RIDE_PLACES]; certified, the thing's Trades level and
     * a spare part at the place ([repairRefusal]). Anyone may take it.
     */
    REPAIR,
}

/** What a villager can lose (CTL-957): a [RequestKind.FIND]'s [Request.itemId]. Not catalog items; core:ui names them. */
val LOST_THINGS: List<String> = listOf("camera", "keys", "hat", "scarf", "notebook", "ball")

/**
 * Where a lost thing is found (CTL-957): names of the village map's `places` (feature:world's MapNeeds holds the map to
 * them, so a missing place fails a test, not the game). A FIND's [Request.place] and the `spot` of its
 * [Action.FinishRequest]. The map has no place for the pond, so the river and the fishing dock stand for the water.
 */
val FIND_PLACES: List<String> = listOf("Plaza", "Playground", "River", "Fishing dock")

/**
 * A villager's request on the board (CTL-865, D-903): [requester] (a present villager's id) wants [count] of [itemId]
 * and pays [pay] pesos for them. Posted the morning of [postedOn] ([GameDate.day]), it leaves the board the night of
 * [dueDay]. [takenBy] is the player who took it (null: open to anyone). A [RequestKind.FIX] (CTL-891) names the fix
 * spot [place] ([FixSpots]) instead of an item ([itemId] empty, [count] 0); [storm] when posted after a typhoon landfall.
 * A [RequestKind.FIND] (CTL-957) names the lost thing in [itemId] ([LOST_THINGS], [count] 0) and the place to look in
 * [place] ([FIND_PLACES]). A [RequestKind.HAUL] (CTL-1014) names the good in [itemId], its kg in [count], where it
 * waits in [place] ([HAUL_FROM]) and where it goes in [to] ([HAUL_TO]); [pickedUp] once loaded on the player's vehicle.
 * A [RequestKind.REPAIR] (CTL-1018) names the [RepairThing] in [itemId] ([count] 0) and the village place in [place].
 * A player's broken vehicle (CTL-1021, [askForMechanic]) is a REPAIR with [fromPlayer] the owner (also [requester]),
 * [itemId] [vehicleRepairId] and [place] the jeep stop ([TERMINAL_PLACE]); the owner pays [pay] when it is done.
 */
@Serializable
data class Request(
    val id: Int,
    val kind: RequestKind = RequestKind.BRING,
    val requester: String,
    val itemId: String,
    val count: Long,
    val pay: Long,
    val postedOn: Int,
    val dueDay: Int,
    val takenBy: String? = null,
    val place: String? = null,
    val storm: Boolean = false,
    val to: String? = null,
    val pickedUp: Boolean = false,
    val fromPlayer: String? = null,
)

/** The requests taken by player [playerId], oldest first. */
fun GameState.requestsTakenBy(playerId: String): List<Request> = requests.filter { it.takenBy == playerId }

/** The requests nobody has taken yet, oldest first. */
fun GameState.openRequests(): List<Request> = requests.filter { it.takenBy == null }

/**
 * The pay for [count] of [itemId] on a request: count × the good's wholesale middle today ([wholesaleMiddle]) ×
 * [RequestTunables.payPercent], rounded half up to ₱10.
 */
fun GameState.requestPay(itemId: String, count: Long): Long =
    roundDiv(count * wholesaleMiddle(itemId) * tunables.requests.payPercent, 1_000) * 10

/** Salt for requests' own random stream (CTL-865), so rolling them never moves any other roll. */
private const val REQUEST_STREAM = 0x0BE9_0E57

/** The seed of the requests posted on the morning of [on]: from [GameState.worldSeed] and that day only. */
internal fun GameState.requestSeed(on: GameDate): Int = mix(mix(worldSeed, REQUEST_STREAM), on.day)

/** Salt for the fix requests' rolls inside the request stream (CTL-891), so they never move a BRING's rolls. */
private const val FIX_STREAM = 0x0F15_5EED

/** Salt for the lost things' rolls inside the request stream (CTL-957), so they never move a FIX's or a BRING's. */
private const val FIND_STREAM = 0x0F1D_7057

/**
 * This morning's new requests (CTL-865), rolled from [requestSeed] of today: first the fix requests
 * ([withFixRequestsRolled]; [typhoonLanded]: a typhoon or super typhoon landed yesterday), then a lost thing
 * ([withFindRequestRolled], CTL-957), then repairs ([withRepairRequestsRolled], CTL-1018), then a haul
 * ([withHaulRequestRolled], CTL-1014), then [RequestTunables.perDayMin]..[RequestTunables.perDayMax] BRINGs, [RequestTunables.afterLandfall] more when
 * [afterLandfall], up to [RequestTunables.maxOpen] on the board. Each BRING: a present villager, a good the wholesale
 * market trades, a count, the due day, the pay at today's middle. None in a world without a human player.
 */
internal fun GameState.withRequestsRolled(afterLandfall: Boolean, typhoonLanded: Boolean = false): GameState {
    if (players.none { it.human }) return this
    return withFixRequestsRolled(typhoonLanded).withFindRequestRolled().withRepairRequestsRolled(typhoonLanded)
        .withHaulRequestRolled()
        .withBringRequestsRolled(afterLandfall)
}

/**
 * The chance (percent) of a lost thing this morning (CTL-957): [DramaTunables.lostChancePercent], halved (rounded down)
 * while incidents are [IncidentLevel.LOW], 0 while they are OFF.
 */
fun Tunables.lostChancePercent(): Int = when (drama.incidents) {
    IncidentLevel.NORMAL -> drama.lostChancePercent
    IncidentLevel.LOW -> drama.lostChancePercent / 2
    IncidentLevel.OFF -> 0
}

/**
 * This morning's lost thing (CTL-957, D-1404), from its own stream inside [requestSeed]: at [lostChancePercent], while no
 * FIND is on the board and [RequestTunables.maxOpen] leaves room, one FIND: a present villager, a thing of
 * [LOST_THINGS], a place of [FIND_PLACES], pay in whole ₱10 in [DramaTunables.findPayMin]..[DramaTunables.findPayMax],
 * due in [DramaTunables.findDueDaysMin]..[DramaTunables.findDueDaysMax] days (the posting day counted).
 */
private fun GameState.withFindRequestRolled(): GameState {
    val d = tunables.drama
    if (requests.any { it.kind == RequestKind.FIND } || requests.size >= tunables.requests.maxOpen) return this
    val random = SeededRandom(mix(requestSeed(date), FIND_STREAM))
    if (random.nextInt(0, 100) >= tunables.lostChancePercent()) return this
    val villagers = Villagers.ALL.filter { it.present }
    val requester = villagers[random.nextInt(0, villagers.size)].id
    val thing = LOST_THINGS[random.nextInt(0, LOST_THINGS.size)]
    val place = FIND_PLACES[random.nextInt(0, FIND_PLACES.size)]
    val pay = random.nextInt((d.findPayMin / 10).toInt(), (d.findPayMax / 10).toInt() + 1) * 10L
    val days = random.nextInt(d.findDueDaysMin, d.findDueDaysMax + 1)
    val request = Request(
        id = nextRequestId,
        kind = RequestKind.FIND,
        requester = requester,
        itemId = thing,
        count = 0,
        pay = pay,
        postedOn = date.day,
        dueDay = date.day + days - 1,
        place = place,
    )
    return copy(requests = requests + request, nextRequestId = nextRequestId + 1)
}

/**
 * This morning's fix requests (CTL-891), from their own stream inside [requestSeed]: [RequestTunables.fixAfterLandfallMin]
 * ..[RequestTunables.fixAfterLandfallMax] storm ones after a typhoon landfall, else one at
 * [RequestTunables.fixChancePercent]; only at spots with no request on the board, up to [RequestTunables.maxOpen].
 * Each: a free spot (its own requester), pay in whole ₱10 in [RequestTunables.fixPayMin]..[RequestTunables.fixPayMax],
 * the due day.
 */
private fun GameState.withFixRequestsRolled(typhoonLanded: Boolean): GameState {
    val t = tunables.requests
    val random = SeededRandom(mix(requestSeed(date), FIX_STREAM))
    val rolled = if (typhoonLanded) {
        random.nextInt(t.fixAfterLandfallMin, t.fixAfterLandfallMax + 1)
    } else if (random.nextInt(0, 100) < t.fixChancePercent) {
        1
    } else {
        0
    }
    val taken = requests.mapNotNull { it.place }.toSet()
    val free = FixSpots.ALL.filter { it.id !in taken }.toMutableList()
    val count = minOf(rolled, free.size, (t.maxOpen - requests.size).coerceAtLeast(0))
    if (count <= 0) return this
    val posted = List(count) { i ->
        val spot = free.removeAt(random.nextInt(0, free.size))
        val pay = random.nextInt((t.fixPayMin / 10).toInt(), (t.fixPayMax / 10).toInt() + 1) * 10L
        val days = random.nextInt(t.fixDueDaysMin, t.fixDueDaysMax + 1)
        Request(
            id = nextRequestId + i,
            kind = RequestKind.FIX,
            requester = spot.requester,
            itemId = "",
            count = 0,
            pay = pay,
            postedOn = date.day,
            dueDay = date.day + days - 1,
            place = spot.id,
            storm = typhoonLanded,
        )
    }
    return copy(requests = requests + posted, nextRequestId = nextRequestId + count)
}

private fun GameState.withBringRequestsRolled(afterLandfall: Boolean): GameState {
    val t = tunables.requests
    val random = SeededRandom(requestSeed(date))
    val rolled = random.nextInt(t.perDayMin, t.perDayMax + 1) + if (afterLandfall) t.afterLandfall else 0
    val room = (t.maxOpen - requests.size).coerceAtLeast(0)
    val count = minOf(rolled, room)
    if (count <= 0) return this
    val villagers = Villagers.ALL.filter { it.present }
    val goods = Wholesale.goods(tunables).sorted()
    val posted = List(count) { i ->
        val requester = villagers[random.nextInt(0, villagers.size)].id
        val itemId = goods[random.nextInt(0, goods.size)]
        val units = random.nextInt(t.countMin, t.countMax + 1).toLong()
        val days = random.nextInt(t.dueDaysMin, t.dueDaysMax + 1)
        Request(
            id = nextRequestId + i,
            requester = requester,
            itemId = itemId,
            count = units,
            pay = requestPay(itemId, units),
            postedOn = date.day,
            dueDay = date.day + days - 1,
        )
    }
    return copy(requests = requests + posted, nextRequestId = nextRequestId + count)
}

/**
 * The night of [night]: the requests due that day leave the board ([Request.dueDay] ≤ [night]); the taken ones among
 * them are returned too, for their [NoticeKind.REQUEST_EXPIRED] notices. No hearts lost, nothing charged.
 */
internal fun GameState.requestsExpired(night: GameDate): Pair<GameState, List<Request>> {
    val (gone, kept) = requests.partition { it.dueDay <= night.day }
    return copy(requests = kept) to gone.filter { it.takenBy != null }
}

/** [Action.TakeRequest]: an open request becomes [actor]'s, while they hold fewer than [RequestTunables.maxTaken]. */
internal fun GameState.takeRequest(actor: String, requestId: Int): Outcome {
    val request = requests.firstOrNull { it.id == requestId } ?: return reject(Rejection.RequestGone(requestId))
    return when {
        request.takenBy != null -> reject(Rejection.AlreadyTaken(requestId))

        request.fromPlayer == actor -> reject(Rejection.OwnRequest(requestId))

        requestsTakenBy(actor).size >= tunables.requests.maxTaken ->
            reject(Rejection.TooManyRequests(tunables.requests.maxTaken))

        else -> Outcome(withRequest(requestId) { it.copy(takenBy = actor) })
    }
}

/**
 * [Action.DropRequest]: [actor]'s request goes back to the board for anyone; no penalty. A loaded haul (CTL-1014) can't
 * be dropped ([Rejection.HaulLoaded]): the goods are on the player's vehicle.
 */
internal fun GameState.dropRequest(actor: String, requestId: Int): Outcome {
    val request = requests.firstOrNull { it.id == requestId } ?: return reject(Rejection.RequestGone(requestId))
    if (request.takenBy != actor) return reject(Rejection.NotYourRequest(requestId))
    if (request.pickedUp) return reject(Rejection.HaulLoaded(requestId))
    return Outcome(withRequest(requestId) { it.copy(takenBy = null) })
}

/**
 * Why [player] can't finish the fix request [request] at the fix spot [spot] now (CTL-891), or null when they can:
 * [Rejection.NotHere] at another spot (its id is the request's place), [Rejection.TooTired] (Refreshed counted),
 * [Rejection.TooLate] past 02:00. A FIND (CTL-957) the same at its place, with its own minutes and stamina.
 */
fun Tunables.fixRefusal(player: Player, request: Request, spot: String?): Rejection? {
    val cost = placeCost(request)
    val stamina = boostedStamina(player, cost.stamina)
    val endsAt = player.clock.minutes + cost.minutes
    return when {
        spot != request.place -> Rejection.NotHere(request.place.orEmpty())
        stamina > player.stamina -> Rejection.TooTired(stamina, player.stamina)
        endsAt > Clock.DAY_LENGTH -> Rejection.TooLate(endsAt)
        else -> null
    }
}

/** What a request done at its place takes: a FIX's or a FIND's (CTL-957) minutes and stamina. */
fun Tunables.placeCost(request: Request): Cost = if (request.kind == RequestKind.FIND) {
    Cost(drama.findMinutes, drama.findStamina)
} else {
    Cost(requests.fixMinutes, requests.fixStamina)
}

/**
 * [Action.FinishRequest]: [actor] hands over the request's goods from the bag (any quality, oldest first) and is paid
 * ([MoneyFlow.REQUEST_PAY], a faucet; debt first), gets [FriendshipTunables.request] points with the requester (met),
 * +1 reputation and [RequestTunables.xp] XP in their core skill. The request leaves the board. No clock or stamina.
 * A FIX (CTL-891) is done at its spot ([spot], [fixRefusal]) instead: [RequestTunables.fixMinutes] and
 * [RequestTunables.fixStamina], the same pay, points and reputation, and [RequestTunables.fixXp] Labor XP. A FIND
 * (CTL-957) at its place ([spot] the place's name): [DramaTunables.findMinutes] and [DramaTunables.findStamina], the
 * same pay, points and reputation, [DramaTunables.findXp] XP in the core skill, and a TIP lead about the requester for
 * every reporter ([tipLeadsWritten]). A HAUL (CTL-1014) is delivered at its [Request.to] ([finishHaul]). A REPAIR
 * (CTL-1018) is done at its place ([finishRepair]).
 */
internal fun GameState.finishRequest(actor: String, requestId: Int, spot: String? = null): Outcome {
    val request = requests.firstOrNull { it.id == requestId } ?: return reject(Rejection.RequestGone(requestId))
    if (request.takenBy != actor) return reject(Rejection.NotYourRequest(requestId))
    if (request.kind == RequestKind.FIX) return finishFix(actor, request, spot)
    if (request.kind == RequestKind.FIND) return finishFind(actor, request, spot)
    if (request.kind == RequestKind.HAUL) return finishHaul(actor, request, spot)
    if (request.kind == RequestKind.REPAIR &&
        request.fromPlayer != null
    ) {
        return finishVehicleRepair(actor, request, spot)
    }
    if (request.kind == RequestKind.REPAIR) return finishRepair(actor, request, spot)
    val held = player(actor).inventory.count(request.itemId)
    if (held < request.count) return reject(Rejection.NeedItems(request.itemId, request.count, held))
    val t = tunables
    val state = updatePlayer(actor) { player ->
        val paid = player.copy(inventory = player.inventory.take(request.itemId, request.count).first)
            .rewarded(t, request)
        val core = player.role?.let { Balance.CORE_SKILL[it] }
        if (core != null) paid.gainBonusXp(t, core, t.requests.xp) else paid
    }
    return Outcome(state.copy(requests = state.requests.filter { it.id != requestId }))
}

private fun GameState.finishFix(actor: String, request: Request, spot: String?): Outcome {
    val t = tunables
    t.fixRefusal(player(actor), request, spot)?.let { return reject(it) }
    val left = copy(requests = requests.filter { it.id != request.id })
    return left.spend(Cost(t.requests.fixMinutes, t.requests.fixStamina), actor) { player ->
        player.rewarded(t, request).gainBonusXp(t, Skill.LABOR, t.requests.fixXp)
    }
}

private fun GameState.finishFind(actor: String, request: Request, spot: String?): Outcome {
    val t = tunables
    t.fixRefusal(player(actor), request, spot)?.let { return reject(it) }
    val left = copy(requests = requests.filter { it.id != request.id })
    val outcome = left.spend(t.placeCost(request), actor) { player ->
        val paid = player.rewarded(t, request)
        val core = player.role?.let { Balance.CORE_SKILL[it] }
        if (core != null) paid.gainBonusXp(t, core, t.drama.findXp) else paid
    }
    if (outcome.rejection != null) return outcome
    return outcome.copy(state = outcome.state.tipLeadsWritten(request.requester))
}

/** A finished request's reward: [Request.pay] (debt first), friendship points with the requester (met), +1 reputation. */
internal fun Player.rewarded(t: Tunables, request: Request): Player {
    val before = friendshipWith(request.requester)
    val after = before.copy(
        points = (before.points + t.friendship.request).coerceIn(0, t.friendship.maxPoints),
        met = true,
    )
    return copy(friendship = friendship + (request.requester to after), reputation = reputation + 1)
        .earn(request.pay)
        .flow(MoneyFlow.REQUEST_PAY, request.pay)
}

private fun GameState.withRequest(requestId: Int, change: (Request) -> Request): GameState =
    copy(requests = requests.map { if (it.id == requestId) change(it) else it })
