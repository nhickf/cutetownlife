package com.creativegrpcx.cutetownlife.core.netplay

import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.channelFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

/** An [announcement] heard from [address] (an IP address as text). */
data class Heard(val address: String, val announcement: Announcement)

/** A game in the Join list: where it is, what it said last and when (millis, the caller's clock). */
data class NearbyGame(val address: String, val announcement: Announcement, val lastHeard: Long) {
    /** The host's game port at [address]. */
    val port: Int get() = announcement.port
}

/**
 * The games heard on the Wi-Fi (CTL-984): immutable, time passed in. A game is one host [address] and game port; a
 * new announcement from it replaces the old one. A game vanishes [NEARBY_EXPIRES_MILLIS] after its last announcement.
 */
class GamesNearby private constructor(private val byHost: Map<Pair<String, Int>, NearbyGame>) {
    constructor() : this(emptyMap())

    /** With [heard] added, or refreshed, at [now]. */
    fun heard(heard: Heard, now: Long): GamesNearby = GamesNearby(
        byHost + ((heard.address to heard.announcement.port) to NearbyGame(heard.address, heard.announcement, now)),
    )

    /** Without the games not heard for [NEARBY_EXPIRES_MILLIS] at [now]. */
    fun expired(now: Long): GamesNearby {
        val kept = byHost.filterValues { live(it, now) }
        return if (kept.size == byHost.size) this else GamesNearby(kept)
    }

    /** The games still heard at [now], by world name, then host, then address. */
    fun list(now: Long): List<NearbyGame> = byHost.values
        .filter { live(it, now) }
        .sortedWith(
            compareBy<NearbyGame>(
                { it.announcement.worldName.lowercase() },
                { it.announcement.hostName.lowercase() },
                { it.address },
                { it.port },
            ),
        )

    private fun live(game: NearbyGame, now: Long) = now - game.lastHeard < NEARBY_EXPIRES_MILLIS

    override fun equals(other: Any?): Boolean = other is GamesNearby && other.byHost == byHost

    override fun hashCode(): Int = byHost.hashCode()

    override fun toString(): String = "GamesNearby(${byHost.values})"
}

/**
 * The Join list as it changes (CTL-984): every announcement in [heard] adds or refreshes its game, and once a second
 * the games not heard for [NEARBY_EXPIRES_MILLIS] go. [now] is the caller's clock in millis. Emits the list each
 * time it changes, starting empty.
 */
fun gamesNearby(heard: Flow<Heard>, now: () -> Long): Flow<List<NearbyGame>> = channelFlow {
    val lock = Mutex()
    var games = GamesNearby()
    var shown: List<NearbyGame>? = null
    suspend fun show() {
        val list = games.list(now())
        if (list != shown) {
            shown = list
            send(list)
        }
    }
    lock.withLock { show() }
    launch {
        while (true) {
            delay(ANNOUNCE_EVERY_MILLIS)
            lock.withLock {
                games = games.expired(now())
                show()
            }
        }
    }
    heard.collect { one ->
        lock.withLock {
            games = games.heard(one, now())
            show()
        }
    }
}
