package com.creativegrpcx.cutetownlife.feature.world

import com.creativegrpcx.cutetownlife.core.data.RunningGame
import com.creativegrpcx.cutetownlife.core.model.GameDate
import com.creativegrpcx.cutetownlife.core.render.Tile
import com.creativegrpcx.cutetownlife.core.render.TiledMap
import com.creativegrpcx.cutetownlife.core.sim.Balance
import com.creativegrpcx.cutetownlife.core.sim.GameState
import com.creativegrpcx.cutetownlife.core.sim.Player
import com.creativegrpcx.cutetownlife.core.sim.VILLAGE_MAP
import com.creativegrpcx.cutetownlife.core.sim.isNeighbor
import com.creativegrpcx.cutetownlife.core.sim.level
import com.creativegrpcx.cutetownlife.core.ui.dayLabel
import com.creativegrpcx.cutetownlife.core.ui.itemName
import com.creativegrpcx.cutetownlife.core.ui.title

// A player's card and Players in the pause menu (CTL-992, D-1004, D-1001): who someone is, their board orders, Wave,
// Mute (this device only, per world id in settings.json) and, for the host, Kick and Ban.

/** What the host asks before doing it from a card (D-1001). */
enum class HostMove { KICK, BAN }

/** The question before a [HostMove]: [title], [message], the [confirm] button's word. */
data class HostMoveUi(val move: HostMove, val title: String, val message: String, val confirm: String)

/**
 * A player's card (D-1004): the [look] for the picture, [name], [role] ("Vendor", "Farmer · AI"), the role's skill
 * level ([skill]: "Business 4"), [since] ("In Sampaguita since Dry 2"), their Hall of Fame [plaques] (titles; [noPlaques]
 * when none), their open board [orders] as the board's cards (Buy / Sell; [noOrders] when none), **Wave** while
 * [canWave], **Mute** / Unmute ([canMute], [muted]), and the host's **Kick** / **Ban** ([hostTools]) with the
 * [confirm] question once one is asked. [you] for your own card (nothing to do on it).
 */
data class PlayerCardUi(
    val playerId: String,
    val name: String,
    val role: String,
    val skill: String?,
    val since: String,
    val look: List<String>,
    val plaques: List<String>,
    val noPlaques: String?,
    val orders: List<OrderCard>,
    val noOrders: String?,
    val you: Boolean,
    val ai: Boolean,
    val canWave: Boolean,
    val canMute: Boolean,
    val muted: Boolean,
    val hostTools: Boolean,
    val confirm: HostMoveUi? = null,
)

/** The card's own state while open (VM): whose, each order card's stepper, the host's question, opened from Players. */
data class PlayerCardView(
    val playerId: String,
    val amounts: Map<Int, Long> = emptyMap(),
    val confirm: HostMove? = null,
    val fromPlayers: Boolean = false,
)

/** A row of Players in the pause menu: [name], [role], what they are doing ([activity]), [you], [muted]. */
data class PlayerRowUi(
    val playerId: String,
    val name: String,
    val role: String,
    val activity: String,
    val you: Boolean = false,
    val muted: Boolean = false,
)

/** Players in the pause menu (D-1004): the humans (you first), then the AI [neighbours]; the host's [hostScreen]. */
data class PlayersUi(val rows: List<PlayerRowUi>, val neighbours: List<PlayerRowUi>, val hostScreen: Boolean)

internal const val NO_PLAQUES = "No plaques yet."
internal const val NO_CARD_ORDERS = "No board orders now."
internal const val PLAYERS_TITLE = "Players"
internal const val AI_NEIGHBOURS_TITLE = "AI neighbours"
internal const val HOST_SCREEN = "Host screen"

internal fun wavedToast(name: String) = "You waved to $name."

internal fun mutedToast(name: String) = "$name is muted. Only you stop seeing their chat."

internal fun unmutedToast(name: String) = "$name is unmuted."

internal fun kickedToast(name: String) = "$name was sent back to their title."

internal fun bannedToast(name: String) = "$name is banned from this world."

internal fun cantBanToast(name: String) = "$name couldn't be banned."

/** "In Sampaguita since Dry 2": [village] and the day [player] joined (`joinedDay`). */
internal fun sinceLine(village: String, player: Player): String =
    "In $village since ${GameDate(player.joinedDay.coerceAtLeast(1)).dayLabel}"

/** "Business 4": the level of [player]'s role's core skill; null without a role. */
internal fun roleSkillLine(player: Player): String? =
    player.role?.let { Balance.CORE_SKILL[it] }?.let { "${it.title} ${player.level(it)}" }

/** "Vendor", or "Farmer · AI" for an AI neighbour. */
internal fun cardRole(player: Player): String =
    if (player.isNeighbor) "${player.role.neighbourRole()} · AI" else player.role.neighbourRole()

/** The host's question before [move] on [name]. */
internal fun hostMoveUi(move: HostMove, name: String): HostMoveUi = when (move) {
    HostMove.KICK -> HostMoveUi(
        move,
        "Kick $name?",
        "$name goes back to their title. Their house, stall and goods stay, and they can join again.",
        "Kick",
    )

    HostMove.BAN -> HostMoveUi(
        move,
        "Ban $name?",
        "$name can't join this world again. Their house, stall and goods stay. Unban them on the host screen.",
        "Ban",
    )
}

/**
 * [view]'s card for [viewer] in [running]; null when the player isn't in the world. [muted] the players this device
 * muted in this world; [canHost] whether this device can kick and ban (it hosts, through ServerGames).
 */
internal fun playerCard(
    running: RunningGame,
    view: PlayerCardView,
    muted: Set<String>,
    canHost: Boolean,
): PlayerCardUi? {
    val world = running.state
    val viewer = running.player
    val target = world.players.firstOrNull { it.id == view.playerId } ?: return null
    val server = running.server
    val you = target.id == viewer.id
    val human = target.human && !target.isNeighbor
    val plaques = target.plaques.entries.sortedBy { it.value }.map { it.key.title() }
    val orders = if (you) {
        emptyList()
    } else {
        world.board
            .filter { it.playerId == target.id && it.quantity > 0 }
            .sortedWith(compareBy({ itemName(it.itemId) }, { it.side }, { it.id }))
            .map { world.orderCard(viewer, it, view.amounts[it.id]) }
    }
    val hostTools = canHost && server?.youAreHost == true && human && !you && target.deviceId != null
    return PlayerCardUi(
        playerId = target.id,
        name = server?.players?.firstOrNull { it.id == target.id }?.name ?: target.name,
        role = cardRole(target),
        skill = roleSkillLine(target),
        since = sinceLine(server?.worldName ?: running.villageName, target),
        look = target.look.ifEmpty { server?.players?.firstOrNull { it.id == target.id }?.look.orEmpty() },
        plaques = plaques,
        noPlaques = NO_PLAQUES.takeIf { plaques.isEmpty() },
        orders = orders,
        noOrders = NO_CARD_ORDERS.takeIf { orders.isEmpty() && !you },
        you = you,
        ai = !human,
        canWave = server != null && human && !you,
        canMute = server != null && human && !you,
        muted = target.id in muted,
        hostTools = hostTools,
        confirm = view.confirm?.takeIf { hostTools }?.let { hostMoveUi(it, target.name) },
    )
}

/**
 * What a human is doing for Players (D-1004): Away (· helpers on), Asleep, In the cave, else where they stand: [mapId]
 * and [tile] (the village's places by [village]'s `places`), "Up" when nobody knows.
 */
internal fun activityOf(player: Player, mapId: String?, tile: Tile?, village: TiledMap?): String = when {
    player.away != null -> if (player.helpers?.none == false) "Away · helpers on" else "Away"
    player.bedtime != null -> "Asleep"
    player.mining.floor != null -> "In the cave"
    mapId != null -> placeActivity(mapId, tile, village)
    else -> "Up"
}

/** "At the market" from a map id (an interior) or, in the village, the `places` rect holding [tile]. */
internal fun placeActivity(mapId: String, tile: Tile?, village: TiledMap?): String {
    when {
        mapId.startsWith("house-") -> return "At home"
        mapId == "market" -> return "At the market"
        mapId == "quarry" -> return "At the quarry"
        mapId == "eatery" -> return "At the eatery"
        mapId == "cooperative" -> return "At the cooperative"
        mapId == "hardware-store" -> return "At the Hardware Store"
        mapId == "village-hall" -> return "At the Village Hall"
        mapId != VILLAGE_MAP -> return "In the village"
    }
    val map = village ?: return "In the village"
    tile ?: return "In the village"
    val x = tile.x * map.tileWidth + map.tileWidth / 2
    val y = tile.y * map.tileHeight + map.tileHeight / 2
    val place = map.places.entries
        .filter { (_, r) -> x >= r.x && x < r.right && y >= r.y && y < r.bottom }
        // The smallest rect wins (Your house lies inside Your farm, the bridge inside the river).
        .minByOrNull { (_, r) -> r.w * r.h }
        ?.key
    return when (place) {
        null -> "In the village"
        "Your farm" -> "At the farm"
        "Your house" -> "At home"
        "Market" -> "At the market"
        "Plaza" -> "At the plaza"
        "River", "Bridge" -> "By the river"
        "Forest" -> "In the forest"
        else -> if (place.endsWith("'s house")) "In the village" else "At the $place"
    }
}

/** What an AI neighbour is doing, from where the screen walks it ([NeighbourUi.activity]); Asleep in bed. */
internal fun neighbourActivity(player: Player, at: NeighbourUi?): String = when {
    player.bedtime != null -> "Asleep"

    at == null -> "Up"

    else -> when (at.activity.kind) {
        ActivityKind.SELLING -> "At the market"
        ActivityKind.FISHING, ActivityKind.TRAPS -> "Fishing"
        ActivityKind.SHIFT -> "On a shift"
        ActivityKind.FIELD -> "At the farm"
        ActivityKind.ANIMALS -> "With the animals"
        ActivityKind.QUARRY, ActivityKind.SMELTING, ActivityKind.JUNKSHOP -> "At the quarry"
        ActivityKind.HOME -> "At home"
        ActivityKind.SHOPPING -> "Shopping"
        ActivityKind.WALKING, ActivityKind.IDLE -> "In the village"
    }
}

/**
 * Players for [running] (servers): every human, you first then by name, with what they do ([yourMap], [yourTile] for
 * you; the host's last spot for the others), then the AI neighbours ([neighbours]: where the screen walks them).
 */
internal fun playersUi(
    running: RunningGame,
    yourMap: String?,
    yourTile: Tile?,
    village: TiledMap?,
    neighbours: List<NeighbourUi>,
    muted: Set<String>,
): PlayersUi {
    val server = running.server
    val world: GameState = running.state
    val me = running.playerId
    val rows = world.players.filter { it.human && !it.isNeighbor }
        .sortedWith(compareBy({ it.id != me }, { it.name }))
        .map { p ->
            val spot = server?.spots?.get(p.id)
            val (mapId, tile) = if (p.id == me) yourMap to yourTile else spot?.map to spot?.let { Tile(it.x, it.y) }
            PlayerRowUi(
                playerId = p.id,
                name = server?.players?.firstOrNull { it.id == p.id }?.name ?: p.name,
                role = p.role.neighbourRole(),
                activity = activityOf(p, mapId, tile, village),
                you = p.id == me,
                muted = p.id in muted,
            )
        }
    val ai = world.players.filter { it.isNeighbor }
        .sortedBy { it.name }
        .map { p ->
            PlayerRowUi(
                playerId = p.id,
                name = p.name,
                role = cardRole(p),
                activity = neighbourActivity(p, neighbours.firstOrNull { it.playerId == p.id }),
            )
        }
    return PlayersUi(rows, ai, hostScreen = server?.youAreHost == true)
}

/**
 * The other player a tap on [target] means (D-1004: tap a player): one standing on that tile, or on one of the two
 * tiles under it (a tap on their head or name tag); null when nobody is there.
 */
internal fun playerTapped(others: List<OtherPlayerUi>, map: TiledMap, target: Tile): String? = others.firstOrNull {
    val feet = map.tileAt(it.at)
    feet.x == target.x && target.y in feet.y - 2..feet.y
}?.playerId
