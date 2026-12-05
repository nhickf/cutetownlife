package com.creativegrpcx.cutetownlife.core.ui

/** One row of the Controls list (D-802): the key or button, and what it does in the game today. */
data class ControlRow(val key: String, val does: String)

/**
 * The Controls list (D-802), only what the game does today: the Keyboard column. Shown by the pause menu's Controls
 * (CTL-814) and desktop Settings (CTL-815).
 */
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
