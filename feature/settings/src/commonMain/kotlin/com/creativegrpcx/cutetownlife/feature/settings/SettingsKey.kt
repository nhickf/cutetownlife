package com.creativegrpcx.cutetownlife.feature.settings

import androidx.navigation3.runtime.NavKey
import kotlinx.serialization.Serializable

/**
 * The settings screen. [fromGame] is true when the pause menu opened it: a running game then gets the World tab
 * (CTL-817).
 */
@Serializable
data class SettingsKey(val fromGame: Boolean = false) : NavKey
