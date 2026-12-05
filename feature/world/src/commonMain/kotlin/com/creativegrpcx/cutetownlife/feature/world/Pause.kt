package com.creativegrpcx.cutetownlife.feature.world

import com.creativegrpcx.cutetownlife.core.data.SavedAt
import com.creativegrpcx.cutetownlife.core.ui.dayLabel

/**
 * The pause menu (D-802, CTL-814): **Paused** over the dimmed world. [saved] is the last autosave line ("Saved Year 1,
 * Dry 14, 06:40"), null before the slot holds one. [settingsReady] is false until the settings screen exists
 * (CTL-815): the row says "coming soon". [controls] shows the key list in the menu's place; [controlsFromMenu] says
 * whether Back returns to the menu (opened from it) or to the game (F1). [saving] while Save and quit is under way.
 */
data class PauseMenu(
    val saved: String?,
    val settingsReady: Boolean = false,
    val controls: Boolean = false,
    val controlsFromMenu: Boolean = true,
    val saving: Boolean = false,
)

/** What the VM keeps for the menu while it is open (the saved line comes from the repository). */
internal data class Paused(val controls: Boolean = false, val fromMenu: Boolean = true, val saving: Boolean = false)

/** "Saved Year 1, Dry 14, 06:40": the game time the slot holds (the slot card's date, the player's clock). */
internal fun savedLine(saved: SavedAt?): String? =
    saved?.let { "Saved Year ${it.date.year}, ${it.date.dayLabel}, ${it.clock}" }

/** One row of the Controls list (D-802): the key or button, and what it does in the game today. */
data class ControlRow(val key: String, val does: String)

/** The Controls list (D-802), only what the game does today: the Keyboard column. */
val KEYBOARD_CONTROLS: List<ControlRow> = listOf(
    ControlRow("WASD / Arrows", "Move"),
    ControlRow("E", "Act (what the button shows)"),
    ControlRow("1-5", "Pick a tool"),
    ControlRow("B", "Bag"),
    ControlRow("Tab", "Phone"),
    ControlRow("Esc", "Menu, or close a panel"),
    ControlRow("F1", "This list"),
)

/** The Mouse column: click acts in reach (D-603); a click elsewhere walks there. */
val MOUSE_CONTROLS: List<ControlRow> = listOf(
    ControlRow("Click", "Act on what is in reach"),
    ControlRow("Click", "Walk there, anywhere else"),
)

/** The Controls list's last line (D-802): Settings → Controls comes with D-803. */
const val REBINDING_LATER = "Rebinding comes later."
