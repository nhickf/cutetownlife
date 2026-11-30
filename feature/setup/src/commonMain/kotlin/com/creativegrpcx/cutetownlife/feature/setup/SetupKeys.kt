package com.creativegrpcx.cutetownlife.feature.setup

import androidx.navigation3.runtime.NavKey
import kotlinx.serialization.Serializable

/** The title screen, the app's first screen. */
@Serializable
data object TitleKey : NavKey

/** The save slots. */
@Serializable
data object SavesKey : NavKey

/** Character creation for a new game in [slot] (CTL-607). */
@Serializable
data class CreateKey(val slot: Int) : NavKey
