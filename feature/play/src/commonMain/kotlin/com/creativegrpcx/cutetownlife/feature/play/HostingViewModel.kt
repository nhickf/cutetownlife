package com.creativegrpcx.cutetownlife.feature.play

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.creativegrpcx.cutetownlife.core.data.HostReach
import com.creativegrpcx.cutetownlife.core.data.HostedGame
import com.creativegrpcx.cutetownlife.core.data.ServerGames
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/**
 * The hosting screen, first cut (CTL-986): the hosted world's name, how it is reached, the join link and the players;
 * Play opens the world, Stop hosting ends it. CTL-987 adds the QR code, the player rows and their menu.
 */
data class HostingUiState(
    val slot: Int,
    val hosted: HostedGame? = null,
    val busy: Boolean = false,
    val destination: PlayDestination? = null,
) {
    val reachLine: String?
        get() = hosted?.let { game ->
            val reach = if (game.who == HostReach.WIFI) "Wi-Fi" else "Address"
            val password = if (game.password == null) "No password" else "Password on"
            "$reach · port ${game.port} · $password"
        }

    val playersLine: String?
        get() = hosted?.let { "Players (${it.players.count { p -> p.connected }} of ${it.maxPlayers})" }
}

sealed interface HostingAction {
    data object Play : HostingAction

    data object StopHosting : HostingAction

    data object Navigated : HostingAction
}

class HostingViewModel(slot: Int, private val servers: ServerGames) : ViewModel() {
    private val local = MutableStateFlow(HostingUiState(slot))

    val state: StateFlow<HostingUiState> = combine(servers.hosted, local) { hosted, ui -> ui.copy(hosted = hosted) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), local.value)

    fun onAction(action: HostingAction) {
        when (action) {
            HostingAction.Play -> local.update { it.copy(destination = PlayDestination.World(it.slot)) }

            HostingAction.StopHosting -> {
                if (local.value.busy) return
                local.update { it.copy(busy = true) }
                viewModelScope.launch {
                    servers.stopHosting()
                    local.update { it.copy(busy = false, destination = PlayDestination.Title) }
                }
            }

            HostingAction.Navigated -> local.update { it.copy(destination = null) }
        }
    }
}
