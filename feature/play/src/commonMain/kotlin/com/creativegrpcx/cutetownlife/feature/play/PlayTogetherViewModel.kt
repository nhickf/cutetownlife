package com.creativegrpcx.cutetownlife.feature.play

import androidx.lifecycle.ViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update

/** Where a play screen sends the player next; the route calls its callback, then sends `Navigated`. */
sealed interface PlayDestination {
    data object HostSetup : PlayDestination

    data object Join : PlayDestination

    /** Character creation for a new world in [slot], coming back to the host setup. */
    data class CreateWorld(val slot: Int) : PlayDestination

    /** Settings' World tab for the world the host setup opened. */
    data object WorldRules : PlayDestination

    /** The hosting screen for [slot]. */
    data class Hosting(val slot: Int) : PlayDestination

    /** The world in [slot], hosted (the session keeps running). */
    data class World(val slot: Int) : PlayDestination

    /** Character creation for a first visit to a joined world (CTL-988), coming back to the Join screen. */
    data object MakeCharacter : PlayDestination

    /** Back to the title (stopped hosting). */
    data object Title : PlayDestination

    data object Back : PlayDestination
}

/**
 * Play together (D-1001): the Host a game card (its lines, or why this device can't host) and the Join a game card.
 */
data class PlayTogetherUiState(val canHost: Boolean, val maxPlayers: Int, val destination: PlayDestination? = null) {
    /** The host card's second line: the most players, or why it is disabled. */
    val hostLine: String
        get() = if (canHost) PLAYERS_LINE else IOS_HOST_LINE

    companion object {
        const val HOST_TITLE = "Host a game"
        const val HOST_BLURB = "This device runs the village. Friends join on the same Wi-Fi or by address."
        const val PLAYERS_LINE = "Up to 4 players on a phone, 8 on a PC"
        const val IOS_HOST_LINE = "iPhone and iPad can join. Host on Android or a PC."
        const val JOIN_TITLE = "Join a game"
        const val JOIN_BLURB = "Play in a friend's village: find it on the Wi-Fi or type its address."

        /** "Everyone needs the same game version (v0.1.0)". */
        fun versionLine(version: String): String = "Everyone needs the same game version (v$version)"
    }
}

sealed interface PlayTogetherAction {
    /** The host card; ignored where this device can't host. */
    data object Host : PlayTogetherAction

    data object Join : PlayTogetherAction

    data object Navigated : PlayTogetherAction
}

class PlayTogetherViewModel(platform: HostPlatform = platformHost) : ViewModel() {
    private val local = MutableStateFlow(PlayTogetherUiState(platform.canHost, platform.maxPlayers))
    val state: StateFlow<PlayTogetherUiState> = local.asStateFlow()

    fun onAction(action: PlayTogetherAction) {
        when (action) {
            PlayTogetherAction.Host -> if (local.value.canHost) {
                local.update { it.copy(destination = PlayDestination.HostSetup) }
            }

            PlayTogetherAction.Join -> local.update { it.copy(destination = PlayDestination.Join) }

            PlayTogetherAction.Navigated -> local.update { it.copy(destination = null) }
        }
    }
}
