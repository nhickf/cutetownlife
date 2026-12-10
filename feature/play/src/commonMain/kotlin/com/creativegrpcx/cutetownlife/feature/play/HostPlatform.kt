package com.creativegrpcx.cutetownlife.feature.play

import com.creativegrpcx.cutetownlife.core.data.ServerGames

/**
 * What this device may host (D-1001): iPhone and iPad join but never host; a phone hosts up to
 * [ServerGames.PHONE_MAX_PLAYERS], a PC up to [ServerGames.PC_MAX_PLAYERS].
 */
data class HostPlatform(val canHost: Boolean, val maxPlayers: Int) {
    companion object {
        val Android = HostPlatform(canHost = true, maxPlayers = ServerGames.PHONE_MAX_PLAYERS)
        val Pc = HostPlatform(canHost = true, maxPlayers = ServerGames.PC_MAX_PLAYERS)
        val Ios = HostPlatform(canHost = false, maxPlayers = ServerGames.PHONE_MAX_PLAYERS)
    }
}

/** This platform's [HostPlatform]. */
expect val platformHost: HostPlatform

/** Whether this platform can host a game (D-1001: iOS can join, not host). */
val platformCanHost: Boolean get() = platformHost.canHost
