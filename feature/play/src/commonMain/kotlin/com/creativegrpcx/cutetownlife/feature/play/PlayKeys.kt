package com.creativegrpcx.cutetownlife.feature.play

import androidx.navigation3.runtime.NavKey
import kotlinx.serialization.Serializable

/** Play together (D-1001): host a game or join one. */
@Serializable
data object PlayTogetherKey : NavKey

/** The host setup (D-1001); [slot] is the world picked when it opens (a new world's, after character creation). */
@Serializable
data class HostSetupKey(val slot: Int? = null) : NavKey

/** The hosting screen for the world in [slot] (CTL-987 builds it out). */
@Serializable
data class HostingKey(val slot: Int) : NavKey

/** Joining a game (CTL-988 builds it out). */
@Serializable
data object JoinKey : NavKey
