package com.creativegrpcx.cutetownlife.core.sim

import com.creativegrpcx.cutetownlife.core.model.GameDate
import com.creativegrpcx.cutetownlife.core.model.Villagers
import kotlinx.serialization.Serializable

/**
 * Requests' numbers ([Tunables.requests], D-903, CTL-865): villagers post [perDayMin]..[perDayMax] a morning,
 * [afterLandfall] more the morning after a storm lands, while fewer than [maxOpen] are on the board; a player takes at
 * most [maxTaken] at once. Each wants [countMin]..[countMax] of a good, pays [payPercent] of its wholesale middle, is
 * due in [dueDaysMin]..[dueDaysMax] days (the posting day counted) and gives [xp] XP in the player's core skill.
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
)

/** What a [Request] asks for (D-903). Only [BRING] exists yet; Fix and Cater need places and cooking. */
@Serializable
enum class RequestKind {
    /** Bring [Request.count] of [Request.itemId] to the requester. */
    BRING,
}

/**
 * A villager's request on the board (CTL-865, D-903): [requester] (a present villager's id) wants [count] of [itemId]
 * and pays [pay] pesos for them. Posted the morning of [postedOn] ([GameDate.day]), it leaves the board the night of
 * [dueDay]. [takenBy] is the player who took it (null: open to anyone).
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

/**
 * This morning's new requests (CTL-865), rolled from [requestSeed] of today: [RequestTunables.perDayMin]..
 * [RequestTunables.perDayMax], [RequestTunables.afterLandfall] more when [afterLandfall], up to
 * [RequestTunables.maxOpen] on the board. Each: a present villager, a good the wholesale market trades, a count, the
 * due day, the pay at today's middle. None in a world without a human player.
 */
internal fun GameState.withRequestsRolled(afterLandfall: Boolean): GameState {
    if (players.none { it.human }) return this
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
 * [Action.FinishRequest]: [actor] hands over the request's goods from the bag (any quality, oldest first) and is paid
 * ([MoneyFlow.REQUEST_PAY], a faucet; debt first), gets [FriendshipTunables.request] points with the requester (met),
 * +1 reputation and [RequestTunables.xp] XP in their core skill. The request leaves the board. No clock or stamina.
 */
internal fun GameState.finishRequest(actor: String, requestId: Int): Outcome {
    val request = requests.firstOrNull { it.id == requestId } ?: return reject(Rejection.RequestGone(requestId))
    if (request.takenBy != actor) return reject(Rejection.NotYourRequest(requestId))
    val held = player(actor).inventory.count(request.itemId)
    if (held < request.count) return reject(Rejection.NeedItems(request.itemId, request.count, held))
    val t = tunables
    val state = updatePlayer(actor) { player ->
        val before = player.friendshipWith(request.requester)
        val after = before.copy(
            points = (before.points + t.friendship.request).coerceIn(0, t.friendship.maxPoints),
            met = true,
        )
        val paid = player.copy(
            inventory = player.inventory.take(request.itemId, request.count).first,
            friendship = player.friendship + (request.requester to after),
            reputation = player.reputation + 1,
        ).earn(request.pay).flow(MoneyFlow.REQUEST_PAY, request.pay)
        val core = player.role?.let { Balance.CORE_SKILL[it] }
        if (core != null) paid.gainBonusXp(t, core, t.requests.xp) else paid
    }
    return Outcome(state.copy(requests = state.requests.filter { it.id != requestId }))
}

private fun GameState.withRequest(requestId: Int, change: (Request) -> Request): GameState =
    copy(requests = requests.map { if (it.id == requestId) change(it) else it })
