package com.creativegrpcx.cutetownlife.feature.setup

import androidx.navigation3.runtime.NavKey
import kotlinx.serialization.Serializable

/** The title screen, the app's first screen. */
@Serializable
data object TitleKey : NavKey

/** The save slots. */
@Serializable
data object SavesKey : NavKey

/**
 * Character creation for a new game in [slot] (CTL-607). [forHosting]: the host setup's New world (CTL-986), so the
 * app goes back to the host setup instead of into the world. [forJoining]: a first visit to a joined world (CTL-988):
 * only the character (no village, pet or world rules), made on the server, then back to the Join screen.
 */
@Serializable
data class CreateKey(val slot: Int, val forHosting: Boolean = false, val forJoining: Boolean = false) : NavKey
