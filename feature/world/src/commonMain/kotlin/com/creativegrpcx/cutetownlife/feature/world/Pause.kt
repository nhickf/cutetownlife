package com.creativegrpcx.cutetownlife.feature.world

import com.creativegrpcx.cutetownlife.core.data.SavedAt
import com.creativegrpcx.cutetownlife.core.ui.dayLabel

/**
 * The pause menu (D-802, CTL-814): **Paused** over the dimmed world. [saved] is the last autosave line ("Saved Year 1,
 * Dry 14, 06:40"), null before the slot holds one. Settings opens the settings screen (CTL-815) over the menu. [controls] shows the key list in the menu's place; [controlsFromMenu] says
 * whether Back returns to the menu (opened from it) or to the game (F1). [saving] while Save and quit is under way.
 * CTL-990: [leaveGame] shows **Leave game** (a guest on a server), [leave] the helpers sheet in the menu's place.
 * CTL-992: [playersButton] shows **Players** (servers), [players] the list in the menu's place.
 */
data class PauseMenu(
    val saved: String?,
    val controls: Boolean = false,
    val controlsFromMenu: Boolean = true,
    val saving: Boolean = false,
    val leaveGame: Boolean = false,
    val leave: LeaveSheetUi? = null,
    val playersButton: Boolean = false,
    val players: PlayersUi? = null,
)

/** What the VM keeps for the menu while it is open (the saved line comes from the repository). */
internal data class Paused(
    val controls: Boolean = false,
    val fromMenu: Boolean = true,
    val saving: Boolean = false,
    val leave: LeaveChoice? = null,
    val players: Boolean = false,
)

/** "Saved Year 1, Dry 14, 06:40": the game time the slot holds (the slot card's date, the player's clock). */
internal fun savedLine(saved: SavedAt?): String? =
    saved?.let { "Saved Year ${it.date.year}, ${it.date.dayLabel}, ${it.clock}" }
