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
)

/** What a [Request] asks for (D-903). Cater comes later. */
@Serializable
enum class RequestKind {
    /** Bring [Request.count] of [Request.itemId] to the requester. */
    BRING,

    /** Mend the fix spot [Request.place] (CTL-891): time and stamina at the spot, no goods. */
    FIX,
}

/**
 * A villager's request on the board (CTL-865, D-903): [requester] (a present villager's id) wants [count] of [itemId]
 * and pays [pay] pesos for them. Posted the morning of [postedOn] ([GameDate.day]), it leaves the board the night of
 * [dueDay]. [takenBy] is the player who took it (null: open to anyone). A [RequestKind.FIX] (CTL-891) names the fix
 * spot [place] ([FixSpots]) instead of an item ([itemId] empty, [count] 0); [storm] when posted after a typhoon landfall.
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

/**
 * This morning's new requests (CTL-865), rolled from [requestSeed] of today: first the fix requests
 * ([withFixRequestsRolled]; [typhoonLanded]: a typhoon or super typhoon landed yesterday), then
 * [RequestTunables.perDayMin]..[RequestTunables.perDayMax] BRINGs, [RequestTunables.afterLandfall] more when
 * [afterLandfall], up to [RequestTunables.maxOpen] on the board. Each BRING: a present villager, a good the wholesale
 * market trades, a count, the due day, the pay at today's middle. None in a world without a human player.
 */
internal fun GameState.withRequestsRolled(afterLandfall: Boolean, typhoonLanded: Boolean = false): GameState {
    if (players.none { it.human }) return this
    return withFixRequestsRolled(typhoonLanded).withBringRequestsRolled(afterLandfall)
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

        requestsTakenBy(actor).size >= tunables.requests.maxTaken ->
            reject(Rejection.TooManyRequests(tunables.requests.maxTaken))

        else -> Outcome(withRequest(requestId) { it.copy(takenBy = actor) })
    }
}

/** [Action.DropRequest]: [actor]'s request goes back to the board for anyone; no penalty. */
internal fun GameState.dropRequest(actor: String, requestId: Int): Outcome {
    val request = requests.firstOrNull { it.id == requestId } ?: return reject(Rejection.RequestGone(requestId))
    if (request.takenBy != actor) return reject(Rejection.NotYourRequest(requestId))
    return Outcome(withRequest(requestId) { it.copy(takenBy = null) })
}

/**
 * Why [player] can't finish the fix request [request] at the fix spot [spot] now (CTL-891), or null when they can:
 * [Rejection.NotHere] at another spot (its id is the request's place), [Rejection.TooTired] (Refreshed counted),
 * [Rejection.TooLate] past 02:00.
 */
fun Tunables.fixRefusal(player: Player, request: Request, spot: String?): Rejection? {
    val stamina = boostedStamina(player, requests.fixStamina)
    val endsAt = player.clock.minutes + requests.fixMinutes
    return when {
        spot != request.place -> Rejection.NotHere(request.place.orEmpty())
        stamina > player.stamina -> Rejection.TooTired(stamina, player.stamina)
        endsAt > Clock.DAY_LENGTH -> Rejection.TooLate(endsAt)
        else -> null
    }
}

/**
 * [Action.FinishRequest]: [actor] hands over the request's goods from the bag (any quality, oldest first) and is paid
 * ([MoneyFlow.REQUEST_PAY], a faucet; debt first), gets [FriendshipTunables.request] points with the requester (met),
 * +1 reputation and [RequestTunables.xp] XP in their core skill. The request leaves the board. No clock or stamina.
 * A FIX (CTL-891) is done at its spot ([spot], [fixRefusal]) instead: [RequestTunables.fixMinutes] and
 * [RequestTunables.fixStamina], the same pay, points and reputation, and [RequestTunables.fixXp] Labor XP.
 */
internal fun GameState.finishRequest(actor: String, requestId: Int, spot: String? = null): Outcome {
    val request = requests.firstOrNull { it.id == requestId } ?: return reject(Rejection.RequestGone(requestId))
    if (request.takenBy != actor) return reject(Rejection.NotYourRequest(requestId))
    if (request.kind == RequestKind.FIX) return finishFix(actor, request, spot)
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

/** A finished request's reward: [Request.pay] (debt first), friendship points with the requester (met), +1 reputation. */
private fun Player.rewarded(t: Tunables, request: Request): Player {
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
