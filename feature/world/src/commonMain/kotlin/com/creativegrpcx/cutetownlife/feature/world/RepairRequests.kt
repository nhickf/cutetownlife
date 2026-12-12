package com.creativegrpcx.cutetownlife.feature.world

import com.creativegrpcx.cutetownlife.core.render.Interactable
import com.creativegrpcx.cutetownlife.core.render.PixelPoint
import com.creativegrpcx.cutetownlife.core.render.Tile
import com.creativegrpcx.cutetownlife.core.render.TiledMap
import com.creativegrpcx.cutetownlife.core.sim.Cost
import com.creativegrpcx.cutetownlife.core.sim.GameState
import com.creativegrpcx.cutetownlife.core.sim.Player
import com.creativegrpcx.cutetownlife.core.sim.Rejection
import com.creativegrpcx.cutetownlife.core.sim.Request
import com.creativegrpcx.cutetownlife.core.sim.RequestKind
import com.creativegrpcx.cutetownlife.core.sim.RequestTunables
import com.creativegrpcx.cutetownlife.core.sim.isTradesCertified
import com.creativegrpcx.cutetownlife.core.sim.repairLevel
import com.creativegrpcx.cutetownlife.core.sim.repairRefusal
import com.creativegrpcx.cutetownlife.core.sim.requestsTakenBy
import com.creativegrpcx.cutetownlife.core.sim.vehicleOfRepair
import com.creativegrpcx.cutetownlife.core.ui.JEEP_STOP_NAME
import com.creativegrpcx.cutetownlife.core.ui.NEEDS_SPARE_PART
import com.creativegrpcx.cutetownlife.core.ui.NEEDS_SPARE_PART_LINE
import com.creativegrpcx.cutetownlife.core.ui.NEEDS_TRADES_COURSE
import com.creativegrpcx.cutetownlife.core.ui.NOT_CERTIFIED
import com.creativegrpcx.cutetownlife.core.ui.NOT_CERTIFIED_LINE
import com.creativegrpcx.cutetownlife.core.ui.pesos
import com.creativegrpcx.cutetownlife.core.ui.playerRepairTitle
import com.creativegrpcx.cutetownlife.core.ui.repairCostLine
import com.creativegrpcx.cutetownlife.core.ui.repairLevelLine
import com.creativegrpcx.cutetownlife.core.ui.repairLine
import com.creativegrpcx.cutetownlife.core.ui.repairTitle
import com.creativegrpcx.cutetownlife.core.ui.tradesLevelLine

/*
 * Repair requests on screen (CTL-1020; CTL-892's Fix and CTL-960's Find as the pattern): a REPAIR's place is one of the
 * village's `places` (RIDE_PLACES); its spot is the place's walkable tile nearest its centre (NeighbourPlaces.placeTile,
 * as FIND). While the player has taken a REPAIR there, the village map gets a one-tile `repair` interactable on that
 * tile (never in the collision grid), whose verb is Repair.
 */

/** A repair spot's interactable kind; its `place` property is the village place's name. */
internal const val REPAIR = "repair"

/** Repair spots' interactable ids, clear of the search spots' and the hauls'. */
private const val REPAIR_ID_BASE = 1_970_000

/** The place of a repair spot, or null. */
internal val Interactable.repairPlace: String? get() = if (kind == REPAIR) properties["place"] else null

/** The places of the REPAIR requests [player] took, in the order taken (one spot a place). */
internal fun GameState.repairPlaces(player: Player): List<String> =
    requestsTakenBy(player.id).filter { it.kind == RequestKind.REPAIR }.mapNotNull { it.place }.distinct()

/** One-tile `repair` interactables on this map at [tiles] (place name -> tile). */
internal fun TiledMap.repairThings(tiles: Map<String, Tile>): List<Interactable> =
    tiles.entries.mapIndexed { i, (place, tile) ->
        Interactable(REPAIR_ID_BASE + i, place, REPAIR, rectOf(tile), mapOf("use" to REPAIR, "place" to place))
    }

/**
 * The repair [player] would do at [place]: of the REPAIRs they took there, the first the engine would accept now,
 * else the first taken (whose refusal the button shows). Null when they took none there.
 */
internal fun GameState.repairAt(player: Player, place: String): Request? {
    val here = requestsTakenBy(player.id).filter { it.kind == RequestKind.REPAIR && it.place == place }
    return here.firstOrNull { tunables.repairRefusal(player, it, place) == null } ?: here.firstOrNull()
}

/** The cost of a repair on the context button and the card. */
internal fun RequestTunables.repairCost(): Cost = Cost(repairMinutes, repairStamina)

/**
 * A player's vehicle repair's card (CTL-1021): "Fix Mara's tricycle", "At the jeep stop · 1 h · 10 stamina · 1 spare
 * part · Trades 2", the pay and the owner's name; the owner's own card isn't takeable ("Your own request"). The look
 * is the atlas's "player" look (a request card draws a named look, not a player's layers).
 */
internal fun GameState.playerRepairCard(
    player: Player,
    request: Request,
    mine: Boolean,
    blocked: String?,
): RequestCard? {
    val kind = vehicleOfRepair(request.itemId) ?: return null
    val owner = players.firstOrNull { it.id == request.fromPlayer } ?: return null
    val t = tunables.requests
    val days = request.dueDay - date.day
    val own = owner.id == player.id
    val why = if (own) OWN_REPAIR_REQUEST else blocked
    return RequestCard(
        requestId = request.id,
        requester = owner.id,
        name = owner.name,
        look = PLAYER_REPAIR_LOOK,
        title = playerRepairTitle(owner.name, kind),
        pay = pesos(request.pay),
        have = repairLine(
            JEEP_STOP_NAME,
            repairCostLine(t.repairMinutes, t.repairStamina, tunables.repairLevel(request)),
        ),
        left = when {
            days <= 0 -> "Due today"
            days == 1 -> "Due tomorrow"
            else -> "$days days left"
        },
        mine = mine,
        ready = false,
        canTake = !mine && why == null,
        takeBlocked = if (mine) null else why,
        repair = true,
        note = NEEDS_TRADES_COURSE.takeIf { !own && !player.isTradesCertified },
    )
}

private const val PLAYER_REPAIR_LOOK = "player"
private const val OWN_REPAIR_REQUEST = "Your own request"

/**
 * The context button at a repair spot (CTL-1020): **Repair**, or Disabled with [repairRefusal]'s words: "Not
 * certified", "Trades 2", "No part", "Too tired", "Too late". Null when [player] took no repair here.
 */
internal fun GameState.repairVerb(player: Player, place: String): InReach? {
    val request = repairAt(player, place) ?: return null
    val t = tunables.requests
    val blocked = when (val refusal = tunables.repairRefusal(player, request, place)) {
        null -> null

        is Rejection.NotCertified -> Blocked(NOT_CERTIFIED, NOT_CERTIFIED_LINE)

        is Rejection.SkillTooLow -> Blocked(tradesLevelLine(refusal.needed), repairLevelLine(refusal.needed))

        is Rejection.NotEnoughGoods -> Blocked(NEEDS_SPARE_PART, NEEDS_SPARE_PART_LINE)

        is Rejection.TooTired -> Blocked("Too tired", "A repair takes ${t.repairStamina} stamina.")

        is Rejection.TooLate -> Blocked(
            "Too late",
            "A repair takes ${minutesLabel(t.repairMinutes)}; it's too late today.",
        )

        else -> Blocked("Not here", refusal.message())
    }
    return InReach(Verb.Repair, blocked = blocked, cost = costLabel(t.repairCost()))
}

/**
 * A REPAIR's card (CTL-1020): "Fix Rosa's water pump", "At the plaza · 1 h · 10 stamina · 1 spare part · Trades 2",
 * the pay, the Trades tag; [RequestCard.note] "Needs the Trades course" while [player] isn't certified (Take still
 * works: taking is free, D-903). Never "ready": it is done at its place.
 */
internal fun GameState.repairCard(
    player: Player,
    request: Request,
    villagerId: String,
    name: String,
    mine: Boolean,
    blocked: String?,
): RequestCard? {
    val place = request.place ?: return null
    val t = tunables.requests
    val days = request.dueDay - date.day
    return RequestCard(
        requestId = request.id,
        requester = villagerId,
        name = name,
        look = villagerId,
        title = repairTitle(villagerId, request.itemId),
        pay = pesos(request.pay),
        have = repairLine(place, repairCostLine(t.repairMinutes, t.repairStamina, tunables.repairLevel(request))),
        left = when {
            days <= 0 -> "Due today"
            days == 1 -> "Due tomorrow"
            else -> "$days days left"
        },
        mine = mine,
        ready = false,
        canTake = !mine && blocked == null,
        takeBlocked = if (mine) null else blocked,
        repair = true,
        note = NEEDS_TRADES_COURSE.takeIf { !player.isTradesCertified },
    )
}

/** The repair spots' centres for the Map app: the places of the repairs [player] took, at their [tiles]. */
internal fun GameState.repairMarks(player: Player, village: TiledMap, tiles: (String) -> Tile?): List<PixelPoint> =
    repairPlaces(player).mapNotNull(tiles).map {
        val r = village.rectOf(it)
        PixelPoint(r.x + r.w / 2, r.y + r.h / 2)
    }
