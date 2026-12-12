package com.creativegrpcx.cutetownlife.feature.world

import com.creativegrpcx.cutetownlife.core.model.FixSpots
import com.creativegrpcx.cutetownlife.core.model.ItemUnit
import com.creativegrpcx.cutetownlife.core.model.Villagers as Roster
import com.creativegrpcx.cutetownlife.core.render.Atlas
import com.creativegrpcx.cutetownlife.core.render.Interactable
import com.creativegrpcx.cutetownlife.core.render.MapSprite
import com.creativegrpcx.cutetownlife.core.render.TiledMap
import com.creativegrpcx.cutetownlife.core.sim.Cost
import com.creativegrpcx.cutetownlife.core.sim.GameState
import com.creativegrpcx.cutetownlife.core.sim.NoticeKind
import com.creativegrpcx.cutetownlife.core.sim.Player
import com.creativegrpcx.cutetownlife.core.sim.Rejection
import com.creativegrpcx.cutetownlife.core.sim.Request
import com.creativegrpcx.cutetownlife.core.sim.RequestKind
import com.creativegrpcx.cutetownlife.core.sim.RequestTunables
import com.creativegrpcx.cutetownlife.core.sim.catalog.Catalog
import com.creativegrpcx.cutetownlife.core.sim.fixRefusal
import com.creativegrpcx.cutetownlife.core.sim.isRiding
import com.creativegrpcx.cutetownlife.core.sim.openRequests
import com.creativegrpcx.cutetownlife.core.sim.requestsTakenBy
import com.creativegrpcx.cutetownlife.core.ui.ALL_REQUESTS
import com.creativegrpcx.cutetownlife.core.ui.DELIVERIES
import com.creativegrpcx.cutetownlife.core.ui.NO_DELIVERIES
import com.creativegrpcx.cutetownlife.core.ui.NO_DELIVERIES_FIT
import com.creativegrpcx.cutetownlife.core.ui.findCostLine
import com.creativegrpcx.cutetownlife.core.ui.findLine
import com.creativegrpcx.cutetownlife.core.ui.findTitle
import com.creativegrpcx.cutetownlife.core.ui.haulTitle
import com.creativegrpcx.cutetownlife.core.ui.itemName
import com.creativegrpcx.cutetownlife.core.ui.pesos
import com.creativegrpcx.cutetownlife.core.ui.text

/** The jobs board's tabs (CTL-866, D-903): the shifts, the villagers' open requests, and the ones you took. */
enum class JobsTab { Jobs, Requests, Mine }

/**
 * One request as a card (CTL-866, D-903): the requester's [requester] id, [name] and named [look] (the portrait),
 * [title] ("Bring 5 kg tomato"), the [pay] ("₱300", green), what the bag holds of it ([have]: "You have 3"), the days
 * [left] ("Due today", "Due tomorrow", "2 days left"), and the button: [mine] cards **Drop**; open ones **Take it**,
 * or, when not [canTake], [takeBlocked] ("You have 3 requests") Disabled. [ready] once the bag holds the count.
 */
data class RequestCard(
    val requestId: Int,
    val requester: String,
    val name: String,
    val look: String,
    val title: String,
    val pay: String,
    val have: String,
    val left: String,
    val mine: Boolean,
    val ready: Boolean,
    val canTake: Boolean,
    val takeBlocked: String?,
    /** A fix request (CTL-892): [have] is its cost line, never "ready". */
    val fix: Boolean = false,
    /** A fix the storm broke: the card's Storm tag. */
    val storm: Boolean = false,
    /** A lost thing (CTL-960): [have] is its cost line, [where] says what was lost and where; never "ready". */
    val find: Boolean = false,
    val where: String? = null,
    /**
     * A haul (CTL-1016): [where] is "Market → Eatery", [have] the cargo line ("Fits your tricycle (150 kg)"), [ready]
     * when the ridden vehicle holds it; a [loaded] one can't be dropped (its button reads "Loaded", Disabled).
     */
    val haul: Boolean = false,
    val loaded: Boolean = false,
    /**
     * A repair (CTL-1020): [have] is "At the plaza · 1 h · 10 stamina · 1 spare part · Trades 2", the card carries
     * the Trades tag, and [note] reads "Needs the Trades course" while the player isn't certified; never "ready".
     */
    val repair: Boolean = false,
    val note: String? = null,
)

/** The jobs board's request chips (CTL-1016): every request, or only the hauls ("Deliveries"). */
enum class RequestFilter(val label: String) {
    All(ALL_REQUESTS),
    Deliveries(DELIVERIES),
}

/**
 * The requests as the board and the phone show them (CTL-866): the [open] ones anyone may take, the player's own
 * ([mine]), the "Mine (n)" [mineLabel], and the empty lines.
 */
data class RequestsView(
    val open: List<RequestCard>,
    val mine: List<RequestCard>,
    val mineLabel: String,
    val openEmpty: String?,
    val mineEmpty: String?,
    /** CTL-1016: the kind chip chosen; on [RequestFilter.Deliveries] [fitsOnly] picks Fits my vehicle over All. */
    val filter: RequestFilter = RequestFilter.All,
    val fitsOnly: Boolean = false,
)

internal const val NO_OPEN_REQUESTS = "No requests on the board today. Villagers post new ones each morning."
internal const val NO_MY_REQUESTS = "You haven't taken a request. Take one on the Requests tab."

/** "5 kg tomato", "1 egg", "4 eggs": how a request names its goods. */
internal fun requestAmount(itemId: String, count: Long): String {
    val name = itemName(itemId).lowercase()
    return if (Catalog.item(itemId).unit == ItemUnit.KG) {
        "$count kg $name"
    } else {
        "$count $name${if (count == 1L) "" else "s"}"
    }
}

/**
 * The requests for [player] now: open ones (oldest first) and their own. CTL-1016: [filter] Deliveries keeps only the
 * hauls, and then [fits] (null: while riding) only those the ridden vehicle holds.
 */
internal fun GameState.requestsView(
    player: Player,
    filter: RequestFilter = RequestFilter.All,
    fits: Boolean? = null,
): RequestsView {
    val max = tunables.requests.maxTaken
    val taken = requestsTakenBy(player.id)
    val blocked = if (requestsTakenBy(player.id).size >= max) "You have $max requests" else null
    val fitsOnly = filter == RequestFilter.Deliveries && (fits ?: player.isRiding)
    val shown = openRequests().filter { request ->
        when (filter) {
            RequestFilter.All -> true

            RequestFilter.Deliveries ->
                request.kind == RequestKind.HAUL &&
                    (!fitsOnly || tunables.haulFits(player, request))
        }
    }
    val open = shown.mapNotNull { requestCard(player, it, mine = false, blocked) }
    val mine = taken.mapNotNull { requestCard(player, it, mine = true, null) }
    val openEmpty = when {
        open.isNotEmpty() -> null
        filter == RequestFilter.All -> NO_OPEN_REQUESTS
        fitsOnly && openRequests().any { it.kind == RequestKind.HAUL } -> NO_DELIVERIES_FIT
        else -> NO_DELIVERIES
    }
    return RequestsView(
        open = open,
        mine = mine,
        mineLabel = "Mine (${mine.size})",
        openEmpty = openEmpty,
        mineEmpty = NO_MY_REQUESTS.takeIf { mine.isEmpty() },
        filter = filter,
        fitsOnly = fitsOnly,
    )
}

private fun GameState.requestCard(player: Player, request: Request, mine: Boolean, blocked: String?): RequestCard? {
    // CTL-1021: a player's vehicle repair, asked at the jeep stop (requester is a player id, not a villager's).
    if (request.kind == RequestKind.REPAIR && request.fromPlayer != null) {
        return playerRepairCard(player, request, mine, blocked)
    }
    val villager = Roster.byId(request.requester) ?: return null
    if (request.kind ==
        RequestKind.REPAIR
    ) {
        return repairCard(player, request, villager.id, villager.name, mine, blocked)
    }
    if (request.kind == RequestKind.HAUL) return haulCard(player, request, villager.id, villager.name, mine, blocked)
    val find = request.kind == RequestKind.FIND
    if (find && request.place == null) return null
    val fix = request.kind == RequestKind.FIX
    val spot = request.place?.let { FixSpots.byId(it) }
    if (fix && spot == null) return null
    val held = if (fix || find) 0 else player.inventory.count(request.itemId)
    val days = request.dueDay - date.day
    return RequestCard(
        requestId = request.id,
        requester = villager.id,
        name = villager.name,
        look = villager.id,
        title = when {
            fix -> "Fix ${spot?.name}"
            find -> findTitle(request.itemId)
            else -> "Bring ${requestAmount(request.itemId, request.count)}"
        },
        pay = pesos(request.pay),
        have = when {
            fix -> fixCostLine(tunables.requests)
            find -> findCostLine(tunables.drama)
            else -> "You have $held"
        },
        left = when {
            days <= 0 -> "Due today"
            days == 1 -> "Due tomorrow"
            else -> "$days days left"
        },
        mine = mine,
        ready = !fix && !find && held >= request.count,
        canTake = !mine && blocked == null,
        takeBlocked = if (mine) null else blocked,
        fix = fix,
        storm = fix && request.storm,
        find = find,
        where = if (find) findLine(request.requester, request.itemId, request.place.orEmpty()) else null,
    )
}

/**
 * A haul's card (CTL-1016): "Haul 120 kg rice", "Market → Eatery", the pay, the requester, the cargo line (green when
 * the ridden vehicle holds it) and the days left; a loaded one of the player's own reads "Loaded" instead of Drop.
 */
private fun GameState.haulCard(
    player: Player,
    request: Request,
    villagerId: String,
    name: String,
    mine: Boolean,
    blocked: String?,
): RequestCard {
    val days = request.dueDay - date.day
    return RequestCard(
        requestId = request.id,
        requester = villagerId,
        name = name,
        look = villagerId,
        title = haulTitle(request.count, itemName(request.itemId)),
        pay = pesos(request.pay),
        have = tunables.haulCargoLine(player, request),
        left = when {
            days <= 0 -> "Due today"
            days == 1 -> "Due tomorrow"
            else -> "$days days left"
        },
        mine = mine,
        ready = !request.pickedUp && tunables.haulFits(player, request),
        canTake = !mine && blocked == null,
        takeBlocked = if (mine) null else blocked,
        where = request.haulRoute(),
        haul = true,
        loaded = mine && request.pickedUp,
    )
}

/**
 * The villagers who carry the request mark (`Mark/Request`, D-903): the requesters of open requests while [player]
 * could take one more, and the requesters of the player's own until they are done.
 */
internal fun GameState.requestMarks(player: Player): Set<String> {
    val taken = requestsTakenBy(player.id)
    val open = if (taken.size <
        tunables.requests.maxTaken
    ) {
        openRequests().marked().map { it.requester }
    } else {
        emptyList()
    }
    return (open + taken.marked().map { it.requester }).toSet()
}

/** The requests whose requester carries the mark: all but hauls (CTL-1016), which go place to place, not to them. */
internal fun List<Request>.marked(): List<Request> = filter { it.kind != RequestKind.HAUL }

/** The BRING requests among these (a fix or a lost thing is done at its spot, not by handing goods over). */
internal fun List<Request>.bring(): List<Request> = filter { it.kind == RequestKind.BRING }

/** An interactable's `use` for a fix spot (CTL-892); its `spot` property is a core:model FixSpots id. */
internal const val FIX = "fix"

/** The fix spot id this map object is, or null. */
val Interactable.fixSpot: String? get() = if (kind == FIX) properties["spot"] else null

/** The spots of every FIX request on the board, taken or not (CTL-892): where the broken-thing decals stand. */
internal fun GameState.fixSpotsShown(): Set<String> =
    requests.filter { it.kind == RequestKind.FIX }.mapNotNull { it.place }.toSet()

/** "1 h", "45 min", "1 h 30 min". */
internal fun minutesLabel(minutes: Int): String = when {
    minutes < 60 -> "$minutes min"
    minutes % 60 == 0 -> "${minutes / 60} h"
    else -> "${minutes / 60} h ${minutes % 60} min"
}

/** A fix's cost: "1 h · 15 stamina · Labor". */
internal fun fixCostLine(t: RequestTunables): String = "${minutesLabel(t.fixMinutes)} · ${t.fixStamina} stamina · Labor"

/** "Rudy's" (Grandma Pilar: "Pilar's"): whose request it is. */
internal fun requesterOf(request: Request): String =
    Roster.byId(request.requester)?.name?.substringAfterLast(' ')?.let { "$it's" } ?: "that"

/**
 * The context button at a fix spot (CTL-892, D-602): **Fix** at a spot whose request [player] took, Disabled with
 * why when too tired or too late; "Not taken" while the request is open, "Taken" when another player has it. A spot
 * with no request on the board is hidden from reach altogether ([fixSpotsShown]); if asked anyway, it reads Not taken.
 */
internal fun GameState.fixVerb(player: Player, spotId: String): InReach {
    val request = requests.firstOrNull { it.kind == RequestKind.FIX && it.place == spotId }
    val t = tunables.requests
    val blocked = when {
        request == null -> Blocked("Not taken", "Nobody asked for a fix here.")

        request.takenBy == null -> Blocked("Not taken", "Take ${requesterOf(request)} request at the jobs board first.")

        request.takenBy != player.id -> Blocked("Taken", "Someone else is fixing this.")

        else -> when (tunables.fixRefusal(player, request, spotId)) {
            is Rejection.TooTired -> Blocked("Too tired", "Fixing takes ${t.fixStamina} stamina.")

            is Rejection.TooLate -> Blocked(
                "Too late",
                "Fixing takes ${minutesLabel(t.fixMinutes)}; it's too late today.",
            )

            else -> null
        }
    }
    return InReach(Verb.Fix, blocked = blocked, cost = costLabel(Cost(t.fixMinutes, t.fixStamina)))
}

/** The mark's sprite (our art, CTL-863's sheet). */
internal const val REQUEST_MARK = "Mark/Request"

/**
 * The talk box's **Give** (D-903): the first of [player]'s requests from [villagerId] the bag holds the goods for, as
 * (request id, "Give 5 kg tomato"); null when there is none.
 */
internal fun GameState.giveOffer(player: Player, villagerId: String): Pair<Int, String>? = requestsTakenBy(player.id)
    .bring()
    .firstOrNull { it.requester == villagerId && player.inventory.count(it.itemId) >= it.count }
    ?.let { it.id to "Give ${requestAmount(it.itemId, it.count)}" }

/** The toast after a finished request: "Request done: Mel paid ₱300." */
internal fun requestDoneToast(villagerId: String, pay: Long): String =
    "Request done: ${Roster.byId(villagerId)?.name ?: villagerId} paid ${pesos(pay)}."

/**
 * The morning card's line for each request of [player]'s that expired last night (CTL-866): the notice text, "Mel
 * found her tomato elsewhere." (one line a request, newest notices of [day]).
 */
internal fun MorningCard.withExpiredRequests(player: Player, day: Int): MorningCard {
    val lines = player.inbox.filter { it.day == day && it.kind == NoticeKind.REQUEST_EXPIRED }.map { it.text() }
    if (lines.isEmpty()) return this
    return copy(today = (lines + today).take(MORNING_LINES))
}

/** The effect strip a finished fix plays on its spot (CTL-892, D-602; our art, 3 frames like FX/Chips wood). */
internal const val FIX_FX = "FX/Hammer"

/** Fix decals' sprite ids, clear of the others (crops −200…, effects −300…, soil −400…, rocks −600…, marks −800…, puddles −900…). */
internal const val FIX_DECAL_ID_BASE = -1500

/** The broken thing that shows at each fix spot while a request for it is on the board (our art, 16 x 16). */
internal val FIX_DECALS: Map<String, String> = mapOf(
    "plaza-fence" to "Prop/Broken fence",
    "farm-fence" to "Prop/Broken fence",
    "bridge-rail" to "Prop/Broken fence",
    "market-roof" to "Prop/Broken roof",
    "hall-window" to "Prop/Broken roof",
)

/**
 * The decals for the fix spots on [map] whose request is on the board ([spots], [fixSpotsShown]): the sprite of
 * [FIX_DECALS] on the object's rect, only when [has] knows the sprite (no placeholder boxes). Ground decals: under
 * every actor.
 */
internal fun fixDecals(map: TiledMap, spots: Set<String>, has: (String) -> Boolean): List<MapSprite> =
    map.interactables.filter { it.kind == FIX }.mapIndexedNotNull { i, thing ->
        val spot = thing.fixSpot?.takeIf { it in spots } ?: return@mapIndexedNotNull null
        val sprite = FIX_DECALS[spot]?.takeIf(has) ?: return@mapIndexedNotNull null
        MapSprite(FIX_DECAL_ID_BASE - i, "fix-$spot", sprite, thing.rect)
    }

/** [fixDecals] with the [atlas]'s sprites. */
internal fun fixDecals(map: TiledMap, spots: Set<String>, atlas: Atlas): List<MapSprite> =
    fixDecals(map, spots) { it in atlas.sprites }
