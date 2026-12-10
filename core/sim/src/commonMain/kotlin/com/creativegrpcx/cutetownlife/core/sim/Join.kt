package com.creativegrpcx.cutetownlife.core.sim

import com.creativegrpcx.cutetownlife.core.common.Names

/** The most humans a world hosted on a PC or server takes (CTL-978, [GameState.maxPlayers]). */
const val DEFAULT_MAX_PLAYERS = 8

/** The most humans a world hosted on a phone takes (CTL-978): the server sets it with [Action.SetHost]. */
const val PHONE_HOST_MAX_PLAYERS = 4

/** The player a server knows by [deviceId] (CTL-978), or null: a device that hasn't joined. */
fun GameState.playerFor(deviceId: String): Player? = players.firstOrNull { it.deviceId == deviceId }

/**
 * Why [Action.JoinWorld] would be refused (CTL-978), or null when the device may join: [Rejection.Banned], then
 * [Rejection.AlreadyJoined] (a device that is in the world plays its player, full or not), then
 * [Rejection.WorldFull] (humans only count: AI neighbours never fill a seat), then [Rejection.InvalidName].
 */
fun GameState.joinRefusal(deviceId: String, name: String): Rejection? = when {
    deviceId in banned -> Rejection.Banned
    playerFor(deviceId) != null -> Rejection.AlreadyJoined
    players.count { it.human } >= maxPlayers -> Rejection.WorldFull(maxPlayers)
    else -> Names.problem(name)?.let { Rejection.InvalidName(it) }
}

/**
 * [Action.JoinWorld]: a new human with [Action.JoinWorld.role]'s starter kit and tutorial bonus (as a new game's), the
 * next free player id, joined today ([Player.joinedDay]). On day 1 the player starts as everyone did; later the join
 * grant comes with it ([join]: a share of the median net worth, at most [Tunables.joinGrantMax]). Nobody leaves: an
 * AI neighbour playing the same role stays (D-1002).
 */
internal fun GameState.joinWorld(action: Action.JoinWorld): Outcome {
    joinRefusal(action.deviceId, action.name)?.let { return reject(it) }
    val kit = starterPlayer(action.role, worldSeed, tunables).copy(
        id = nextPlayerId(),
        name = Names.clean(action.name),
        human = true,
        difficulty = null,
        deviceId = action.deviceId,
        look = action.look,
        pronoun = action.pronoun,
        lastActiveDay = date.day,
    )
    val joined = if (date.day == 1) copy(players = players + kit.copy(joinedDay = 1)) else join(kit)
    return Outcome(joined)
}

/** `p<N>` for the first N past every numbered player id in the world (CTL-978): ids are never reused. */
private fun GameState.nextPlayerId(): String {
    val highest = players.mapNotNull { it.id.removePrefix("p").toIntOrNull() }.maxOrNull() ?: 0
    return "p${highest + 1}"
}

/** Why [Action.Ban] would be refused for [actor] (CTL-978), or null. */
fun GameState.banRefusal(actor: String, deviceId: String): Rejection? = when {
    players.none { it.id == actor } -> Rejection.UnknownPlayer(actor)
    !isHost(actor) -> Rejection.NotHost
    deviceId == hostDeviceId -> Rejection.CantBanHost
    deviceId in banned -> Rejection.AlreadyBanned
    else -> null
}

/** Why [Action.Unban] would be refused for [actor] (CTL-978), or null. */
fun GameState.unbanRefusal(actor: String, deviceId: String): Rejection? = when {
    players.none { it.id == actor } -> Rejection.UnknownPlayer(actor)
    !isHost(actor) -> Rejection.NotHost
    deviceId !in banned -> Rejection.NotBanned
    else -> null
}

/** True when [playerId] is the host's player: their device is [GameState.hostDeviceId] (never in a world unhosted). */
fun GameState.isHost(playerId: String): Boolean =
    hostDeviceId != null && players.firstOrNull { it.id == playerId }?.deviceId == hostDeviceId

/** [Action.Ban]: [deviceId] joins [GameState.banned]; its player, house, stall and goods stay. No clock. */
internal fun GameState.ban(actor: String, deviceId: String): Outcome {
    banRefusal(actor, deviceId)?.let { return reject(it) }
    return Outcome(copy(banned = banned + deviceId))
}

/** [Action.Unban]: [deviceId] leaves [GameState.banned] and may join (or play its player) again. No clock. */
internal fun GameState.unban(actor: String, deviceId: String): Outcome {
    unbanRefusal(actor, deviceId)?.let { return reject(it) }
    return Outcome(copy(banned = banned - deviceId))
}
