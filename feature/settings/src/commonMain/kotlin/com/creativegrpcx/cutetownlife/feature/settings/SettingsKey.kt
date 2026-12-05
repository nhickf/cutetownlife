package com.creativegrpcx.cutetownlife.feature.settings

import androidx.navigation3.runtime.NavKey
import kotlinx.serialization.Serializable

/**
 * The settings screen. [fromGame] is true when the pause menu opened it; nothing differs yet (CTL-817 adds the World
 * tab for a running game).
 */
@Serializable
data class SettingsKey(val fromGame: Boolean = false) : NavKey
