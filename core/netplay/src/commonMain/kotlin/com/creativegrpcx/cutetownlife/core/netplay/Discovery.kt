package com.creativegrpcx.cutetownlife.core.netplay

import kotlinx.coroutines.flow.Flow

/** Where a host sends its announcements: everyone on the local network. */
const val BROADCAST_ADDRESS = "255.255.255.255"

/**
 * Games nearby on the local network (CTL-984, D-1002): one UDP broadcast on [DISCOVERY_PORT].
 *
 * The JVM (desktop and the server) announces and listens for real. Android and iOS are stubs until sprint 24
 * ([available] false: [announce] only waits, [listen] hears nothing): Android needs NSD or the same UDP under a
 * multicast lock, iOS the local network permission (a device check for Nhick).
 */
expect object Discovery {
    /** Whether this platform announces and listens; false: the Join list's "On this Wi-Fi" stays empty. */
    val available: Boolean

    /**
     * Announces [current] (read anew each time, so the player count stays true) to [address]:[port] once every
     * [ANNOUNCE_EVERY_MILLIS] while hosting, until cancelled. A send that fails is skipped; the next one tries again.
     */
    suspend fun announce(current: () -> Announcement, port: Int = DISCOVERY_PORT, address: String = BROADCAST_ADDRESS)

    /**
     * Every announcement heard on [port] while collected (the Join screen open); datagrams that aren't one are
     * dropped. Feed it to [gamesNearby] for the list. Fails with an I/O exception when the port can't be opened.
     */
    fun listen(port: Int = DISCOVERY_PORT): Flow<Heard>
}
