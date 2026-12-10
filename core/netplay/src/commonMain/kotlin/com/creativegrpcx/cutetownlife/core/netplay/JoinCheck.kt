package com.creativegrpcx.cutetownlife.core.netplay

import com.creativegrpcx.cutetownlife.core.sim.GameState
import com.creativegrpcx.cutetownlife.core.sim.playerFor

/** What a host checks a [ClientMessage.Hello] against: its [versions] and the world's [password] (null: none). */
data class HostInfo(val versions: Versions, val password: String? = null)

/** The version check (D-1002's dev notes): any difference in game or protocol version is [RefusedReason.OtherVersion]. */
fun joinCheck(hello: ClientMessage.Hello, host: Versions): RefusedReason? =
    if (hello.versions != host) RefusedReason.OtherVersion(host) else null

/**
 * Whether [hello] may join [state] (D-1001, D-1002), or why not, in this order: the version check above;
 * [RefusedReason.Banned] for a device in [GameState.banned]; [RefusedReason.NoPassword] and
 * [RefusedReason.WrongPassword] while the world has one; [RefusedReason.Full] when a new device would pass
 * [GameState.maxPlayers] humans (a device that already plays here always comes back in). Null: welcome.
 */
fun joinCheck(hello: ClientMessage.Hello, host: HostInfo, state: GameState): RefusedReason? {
    joinCheck(hello, host.versions)?.let { return it }
    if (hello.deviceId in state.banned) return RefusedReason.Banned
    host.password?.let { password ->
        if (hello.password == null) return RefusedReason.NoPassword
        if (hello.password != password) return RefusedReason.WrongPassword
    }
    val returning = state.playerFor(hello.deviceId) != null
    if (!returning && state.players.count { it.human } >= state.maxPlayers) return RefusedReason.Full
    return null
}
