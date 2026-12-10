package com.creativegrpcx.cutetownlife.feature.world

import com.creativegrpcx.cutetownlife.core.data.Connection
import com.creativegrpcx.cutetownlife.core.data.RunningGame
import com.creativegrpcx.cutetownlife.core.model.ItemUnit
import com.creativegrpcx.cutetownlife.core.render.PixelPoint
import com.creativegrpcx.cutetownlife.core.render.TiledMap
import com.creativegrpcx.cutetownlife.core.sim.BoardTrade
import com.creativegrpcx.cutetownlife.core.sim.GameState
import com.creativegrpcx.cutetownlife.core.sim.OrderSide
import com.creativegrpcx.cutetownlife.core.sim.Player
import com.creativegrpcx.cutetownlife.core.sim.Role
import com.creativegrpcx.cutetownlife.core.sim.catalog.Catalog
import com.creativegrpcx.cutetownlife.core.ui.itemName
import kotlin.time.TimeSource

// The shared day on screen (CTL-989, D-1003): other players in the world, Sleeping…, the day timer, the connection.

/**
 * Another human player drawn on the map being shown: [at] their feet (the middle of the tile the host last saw them
 * on), [tag] the name tag "Mara · Vendor" over their head, [look] their creator layer ids (empty: the default look).
 */
data class OtherPlayerUi(
    val playerId: String,
    val name: String,
    val role: Role?,
    val tag: String,
    val look: List<String>,
    val at: PixelPoint,
    val index: Int,
)

/** One line of Sleeping…: a human player's [name] and [role], their [status] and whether it is [you]. */
data class SleepRowUi(val name: String, val role: String, val status: String, val you: Boolean)

/**
 * Sleeping… (D-1003): going to bed on a server waits for the others. [rows] you first, then the others by name;
 * [timer] the host's day timer once it runs.
 */
data class SleepingUi(val rows: List<SleepRowUi>, val timer: TimerUi? = null, val title: String = SLEEPING_TITLE)

/**
 * The host's day timer as this device knows it: [endsAt] is the host's end (ServerInfo.timerEndsAt), [leftMillis]
 * what was left when [seen] (the warning comes at 2 minutes). The countdown runs in Compose state from
 * these two (never a StateFlow per frame).
 */
data class TimerUi(val endsAt: Long, val leftMillis: Long, val seen: TimeSource.Monotonic.ValueTimeMark) {
    /** What is left after [elapsedMillis] since it was seen, never below 0. */
    fun leftAfter(elapsedMillis: Long): Long = (leftMillis - elapsedMillis).coerceAtLeast(0L)

    /** What is left now. */
    fun leftNow(): Long = leftAfter(seen.elapsedNow().inWholeMilliseconds)

    /** "Day ends 1:58" after [elapsedMillis] (now by default). */
    fun text(elapsedMillis: Long = seen.elapsedNow().inWholeMilliseconds): String = timerLine(leftAfter(elapsedMillis))
}

/** "Day ends 1:58": [leftMillis] as m:ss, rounded up so 2:00 shows first and 0:00 only at the end. */
fun timerLine(leftMillis: Long): String {
    val seconds = (leftMillis.coerceAtLeast(0L) + 999L) / 1000L
    return "Day ends ${seconds / 60}:${(seconds % 60).toString().padStart(2, '0')}"
}

/** The give-up sheet (D-1002): every try to reach [hostName]'s game failed. */
data class CantReachUi(val hostName: String) {
    val title: String get() = "Can't reach $hostName's game"
    val message: String get() = "Check your connection, then try again. Your game is safe on the host."
}

/** What the host's timer leaves when its warning arrives (D-1001: 2 minutes). */
internal const val TIMER_WARNING_MILLIS = 120_000L

const val SLEEPING_TITLE = "Sleeping…"
internal const val OTHERS_ASLEEP_TOAST = "The others are asleep: 2 min left."
internal const val EVERYONE_SLEPT = "Everyone slept."

/** "Connection lost · Trying again (2)…" */
internal fun connectionLostLine(attempt: Int): String = "Connection lost · Trying again ($attempt)…"

internal fun joinedToast(name: String) = "$name joined the game."

internal fun leftToast(name: String) = "$name left the game."

internal fun hostStoppedToast(host: String) = "$host stopped hosting."

/** Whether the connection to the host is down (trying again, or given up): the world waits. */
internal fun RunningGame.disconnected(): Boolean {
    val connection = server?.connection
    return connection is Connection.Lost || connection == Connection.GaveUp
}

/** "Mara · Vendor": a player's name tag (D-704). */
internal fun playerTag(name: String, role: Role?): String = "$name · ${role.neighbourRole()}"

/** The other humans of a server world who are up (not away, not asleep) and where the host saw them: on [map]. */
internal fun otherPlayersOn(running: RunningGame, map: TiledMap?): List<OtherPlayerUi> {
    val server = running.server ?: return emptyList()
    map ?: return emptyList()
    return running.state.players
        .filter { it.human && it.id != running.playerId && it.away == null && it.bedtime == null }
        .mapNotNull { other ->
            val spot = server.spots[other.id]?.takeIf { it.map == map.id } ?: return@mapNotNull null
            val seen = server.players.firstOrNull { it.id == other.id }
            OtherPlayerUi(
                playerId = other.id,
                name = other.name,
                role = other.role,
                tag = playerTag(other.name, other.role),
                look = other.look.ifEmpty { seen?.look.orEmpty() },
                at = PixelPoint(
                    spot.x * map.tileWidth + map.tileWidth / 2,
                    spot.y * map.tileHeight + map.tileHeight / 2,
                ),
                index = 0,
            )
        }
        .sortedBy { it.playerId }
        .mapIndexed { index, other -> other.copy(index = index) }
}

/** Sleeping…'s rows for [running]: every human, you first, then the others by name. */
internal fun sleepingRows(running: RunningGame): List<SleepRowUi> {
    val server = running.server
    val humans = running.state.players.filter { it.human }
    return humans.sortedWith(compareBy({ it.id != running.playerId }, { it.name })).map { player ->
        SleepRowUi(
            name = server?.players?.firstOrNull { it.id == player.id }?.name ?: player.name,
            role = player.role.neighbourRole(),
            status = when {
                player.away != null -> "Away"
                player.bedtime != null -> "Asleep"
                else -> "Up · ${player.clock.short()}"
            },
            you = player.id == running.playerId,
        )
    }
}

/** The humans who are here: present in the world and not away (for the join and leave toasts). */
private fun GameState.here(me: String): Map<String, Player> =
    players.filter { it.human && it.id != me && it.away == null }.associateBy { it.id }

/** Names that joined (new, or back from away) and left (gone away) between two consecutive server states. */
internal fun presenceChanges(before: RunningGame, now: RunningGame): Pair<List<String>, List<String>> {
    val was = before.state.here(before.playerId)
    val joined = now.state.here(now.playerId).filterKeys { it !in was }.values.map { it.name }
    val left = now.state.players.filter { it.human && it.id != now.playerId && it.away != null && it.id in was }
        .map { it.name }
    return joined to left
}

/**
 * The night summary's **Between players** lines (D-1003): your board trades with other human players, from
 * [trades] (this night's [com.creativegrpcx.cutetownlife.core.sim.PlayerNight.boardTrades]).
 */
internal fun betweenPlayers(trades: List<BoardTrade>, world: GameState): List<SummaryLine> =
    trades.mapNotNull { trade ->
        val other = world.players.firstOrNull { it.id == trade.otherPlayerId }?.takeIf { it.human }
            ?: return@mapNotNull null
        val what = tradeUnits(trade.itemId, trade.units)
        SummaryLine(
            when {
                trade.posted && trade.side == OrderSide.SELL -> "${other.name} bought $what from your board order."
                trade.posted -> "${other.name} sold you $what on your board order."
                trade.side == OrderSide.SELL -> "You bought $what from ${other.name}'s board order."
                else -> "You sold $what to ${other.name}'s board order."
            },
        )
    }

/** "20 kg tomato" (the unit as the stall lines say it). */
private fun tradeUnits(itemId: String, count: Long): String {
    val unit = if (Catalog.item(itemId).unit == ItemUnit.KG) " kg" else ""
    return "$count$unit ${itemName(itemId).lowercase()}"
}
