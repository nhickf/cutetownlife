package com.creativegrpcx.cutetownlife.core.data

import com.creativegrpcx.cutetownlife.core.model.GameDate
import com.creativegrpcx.cutetownlife.core.sim.Role
import kotlinx.coroutines.flow.Flow

/** A filled slot's card (D-201 save slot): who plays, where and when. */
data class SlotCard(
    val characterName: String,
    val role: Role?,
    val villageName: String,
    val date: GameDate,
    val cash: Long,
    val playTimeSeconds: Long,
)

/** One save slot as the title and saves screens show it. */
sealed interface SaveSlot {
    val slot: Int

    data class Empty(override val slot: Int) : SaveSlot

    /** A saved game; [card] is null when its card can't be read (the slot still loads). */
    data class Filled(override val slot: Int, val card: SlotCard?) : SaveSlot
}

/** Every slot, and the one saved last ([last], what Continue opens; null when none is filled). */
data class SaveSlots(val slots: List<SaveSlot>, val last: Int?) {
    val anyFilled: Boolean get() = slots.any { it is SaveSlot.Filled }

    /** The first empty slot, where a new game from the title goes. */
    val firstEmpty: Int? get() = slots.firstOrNull { it is SaveSlot.Empty }?.slot

    /** The slot [slot], or null. */
    fun slot(slot: Int): SaveSlot? = slots.firstOrNull { it.slot == slot }
}

/** The save slots on this device. */
interface SavesRepository {
    /** The slots now, again after every save and delete. */
    val saves: Flow<SaveSlots>

    /** Empties [slot]; false when it couldn't be deleted. */
    suspend fun delete(slot: Int): Boolean

    /**
     * [slot] as a save file (CTL-816: one zip, to move it to another device), or null when the slot has no save that
     * loads. The game running in [slot] is saved first, so the file holds it as it is now.
     */
    suspend fun exportFile(slot: Int): ByteArray?

    /** The card of the save in [file], or null when it isn't a Cute Town Life save that loads. Changes nothing. */
    suspend fun readSaveFile(file: ByteArray): SlotCard?

    /**
     * Puts the save in [file] into [slot], replacing what was there. False, with nothing changed, when it isn't a
     * save, couldn't be written, or [slot] holds the game being played (its autosave would overwrite the import).
     */
    suspend fun importFile(file: ByteArray, slot: Int): Boolean
}
