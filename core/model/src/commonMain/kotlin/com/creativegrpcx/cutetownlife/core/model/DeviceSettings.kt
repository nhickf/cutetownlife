package com.creativegrpcx.cutetownlife.core.model

import kotlinx.serialization.Serializable

/** The desktop window's UI scale (D-207): Auto follows the window height, the others fix dp per art px. */
@Serializable
enum class UiScale(val dpPerArtPx: Int?) {
    AUTO(null),
    X2(2),
    X3(3),
    X4(4),
    ;

    companion object {
        /** Window height, dp, a fixed scale needs for one step (D-207: Auto = max(2, floor(height / 270))). */
        const val DP_PER_STEP = 270

        /** Auto's scale for a window [windowHeightDp] tall: max(2, floor(height / 270)). */
        fun auto(windowHeightDp: Int): Int = maxOf(2, windowHeightDp / DP_PER_STEP)

        /** The choices a window [windowHeightDp] tall fits: Auto, and each fixed scale up to Auto's. */
        fun fitting(windowHeightDp: Int): List<UiScale> =
            entries.filter { it.dpPerArtPx == null || it.dpPerArtPx <= auto(windowHeightDp) }
    }
}

/**
 * This device's settings (D-207), kept beside the save slots and never in a save: [largeText] (3 dp per art px on
 * phones and tablets), [leftHanded] (the joystick and the context button swap sides), [highContrast] (the HUD's third
 * colour mode, CTL-818), the desktop window's [uiScale] and [fullscreen], and [photoMark] (CTL-954, D-1203: a small
 * "Cute Town Life" in the corner of saved and shared photos). [deviceId] is this device's id for multiplayer (CTL-985):
 * made once at random by core:data on its first read and kept, so a server knows the device again; null until then.
 * [recentWorlds] (CTL-988, D-1002): the server worlds this device joined, newest first, at most [MAX_RECENT_WORLDS].
 * [mutedPlayers] (CTL-992, D-1004): per server world id, the player ids this device muted (their bubbles and chat lines
 * hidden here only).
 */
@Serializable
data class DeviceSettings(
    val largeText: Boolean = false,
    val leftHanded: Boolean = false,
    val highContrast: Boolean = false,
    val uiScale: UiScale = UiScale.AUTO,
    val fullscreen: Boolean = false,
    val photoMark: Boolean = true,
    val deviceId: String? = null,
    val recentWorlds: List<RecentWorld> = emptyList(),
    val mutedPlayers: Map<String, List<String>> = emptyMap(),
) {
    /** The players muted in world [worldId] (CTL-992). */
    fun mutedIn(worldId: String): Set<String> = mutedPlayers[worldId].orEmpty().toSet()

    /** These settings with [playerId] muted ([mute]) or unmuted in world [worldId]; an empty world's entry goes. */
    fun withMuted(worldId: String, playerId: String, mute: Boolean): DeviceSettings {
        val now = mutedIn(worldId).let { if (mute) it + playerId else it - playerId }.sorted()
        return copy(mutedPlayers = if (now.isEmpty()) mutedPlayers - worldId else mutedPlayers + (worldId to now))
    }
}

/** The most server worlds Join a game lists under Recent (CTL-988, D-1002). */
const val MAX_RECENT_WORLDS = 5

/**
 * A server world this device joined (CTL-988, D-1002's Recent): the world's id and name, its host's name, where it was
 * reached ([address], [port]), this device's character there ([characterName], [role]: core:sim's Role name, null
 * without one), the world's [date] when last seen and when it was last played ([lastPlayedMillis], epoch millis).
 */
@Serializable
data class RecentWorld(
    val worldId: String,
    val worldName: String,
    val hostName: String,
    val address: String,
    val port: Int,
    val characterName: String,
    val role: String?,
    val date: GameDate,
    val lastPlayedMillis: Long,
)
