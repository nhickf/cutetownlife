package com.creativegrpcx.cutetownlife.core.saves

import com.creativegrpcx.cutetownlife.core.model.GameDate
import com.creativegrpcx.cutetownlife.core.sim.GameState
import com.creativegrpcx.cutetownlife.core.sim.Role
import kotlinx.serialization.Serializable

/**
 * A slot's card (`slot.json`, the D-201 save slot): who plays, where and when, read without decoding the world.
 * [portraitLayers] are the character's atlas layer ids (its look, from character creation; empty before CTL-607).
 * [tutorialSeen] and [tutorialSkipped] are Grandma Pilar's tips shown so far (CTL-607); [guideRead] the play days
 * opened in the phone's Village Guide (CTL-857; older cards have none); [fundBoardSeen] once the Fund board was looked
 * at in the Village Hall (CTL-935; false on older cards); [bookSeenDay] the day the Collection app was last opened
 * (CTL-946; null on older cards).
 */
@Serializable
data class SlotInfo(
    val characterName: String,
    val role: Role?,
    val villageName: String,
    val year: Int,
    val date: GameDate,
    val cash: Long,
    val playTimeSeconds: Long,
    val portraitLayers: List<String> = emptyList(),
    val tutorialSeen: List<String> = emptyList(),
    val tutorialSkipped: Boolean = false,
    val guideRead: List<Int> = emptyList(),
    val fundBoardSeen: Boolean = false,
    val bookSeenDay: Int? = null,
) {
    companion object {
        /** The card for [state]: its first human player (or its first player), with what the world doesn't hold. */
        fun of(state: GameState, meta: SaveMeta): SlotInfo {
            val player = state.players.firstOrNull { it.human } ?: state.players.first()
            return SlotInfo(
                characterName = player.name,
                role = player.role,
                villageName = meta.villageName,
                year = state.date.year,
                date = state.date,
                cash = player.cash,
                playTimeSeconds = meta.playTimeSeconds,
                portraitLayers = meta.portraitLayers,
                tutorialSeen = meta.tutorialSeen,
                tutorialSkipped = meta.tutorialSkipped,
                guideRead = meta.guideRead,
                fundBoardSeen = meta.fundBoardSeen,
                bookSeenDay = meta.bookSeenDay,
            )
        }
    }
}

/** What a save keeps beside the [GameState]: the village's name, the time played, the look, the tutorial's tips. */
data class SaveMeta(
    val villageName: String = "",
    val playTimeSeconds: Long = 0,
    val portraitLayers: List<String> = emptyList(),
    val tutorialSeen: List<String> = emptyList(),
    val tutorialSkipped: Boolean = false,
    val guideRead: List<Int> = emptyList(),
    val fundBoardSeen: Boolean = false,
    val bookSeenDay: Int? = null,
)
