package com.creativegrpcx.cutetownlife.core.designsystem

import androidx.compose.foundation.interaction.InteractionSource
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.foundation.interaction.collectIsHoveredAsState
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue

/**
 * The visual state of a control, as the D-102 variants name them. Hover and Focused are desktop states (mouse and
 * keyboard). The fill shows one state, in this priority: Disabled, Pressed, Selected, Hover, Default; keyboard focus
 * adds the 1 px focus ring on top of any of them.
 */
enum class ControlState { Default, Pressed, Disabled, Hover, Focused, Selected }

/** How a control looks now: its [state] and whether the focus ring shows. */
internal data class Look(val state: ControlState, val ring: Boolean = state == ControlState.Focused)

/** The look of a control now, from its interactions. */
@Composable
internal fun lookOf(interaction: InteractionSource, enabled: Boolean, selected: Boolean = false): Look {
    val pressed by interaction.collectIsPressedAsState()
    val hovered by interaction.collectIsHoveredAsState()
    val focused by interaction.collectIsFocusedAsState()
    val state = when {
        !enabled -> ControlState.Disabled
        pressed -> ControlState.Pressed
        selected -> ControlState.Selected
        hovered -> ControlState.Hover
        else -> ControlState.Default
    }
    return Look(state, ring = focused && enabled)
}
