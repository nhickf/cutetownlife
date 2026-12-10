package com.creativegrpcx.cutetownlife.core.data

import com.creativegrpcx.cutetownlife.core.model.GameDate
import com.creativegrpcx.cutetownlife.core.saves.SaveStore
import com.creativegrpcx.cutetownlife.core.sim.Action
import com.creativegrpcx.cutetownlife.core.sim.Role
import com.creativegrpcx.cutetownlife.core.sim.isNeighbor
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertIs
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlin.time.Duration.Companion.minutes
import kotlin.time.TestTimeSource
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.runTest
import okio.Path.Companion.toPath
import okio.fakefilesystem.FakeFileSystem

/** CTL-504: the running game through a day and a night, autosaved, and loaded again by a new repository. */
class GameRepositoryTest {
    private val fs = FakeFileSystem()
    private val root = "/data/saves".toPath()
    private val time = TestTimeSource()

    private fun TestScope.repository() = DefaultGameRepository(
        store = SaveStore(fs, root),
        dispatcher = StandardTestDispatcher(testScheduler),
        seeds = { 7 },
        time = time,
    )

    @Test
    fun aDayAndANightAutosaveAndANewRepositoryLoadsTheSaveEqual() = runTest {
        val repository = repository()
        assertEquals(OpenResult.Opened(), repository.newGame(slot = 2))
        val morning = assertNotNull(repository.game.value)
        assertEquals("Juan", morning.player.name)
        assertEquals(Role.FARMER, morning.player.role)
        assertEquals("Bagong Nayon", morning.villageName)
        // The neighbors played their day before the human acts.
        assertTrue(morning.state.players.filter { it.isNeighbor }.all { it.bedtime != null })

        val walked = assertNotNull(repository.act(Action.Walk(30)))
        assertTrue(walked.accepted)
        assertEquals(GameDate.FIRST, repository.game.value!!.state.date)

        time += 20.minutes
        assertTrue(repository.act(Action.Sleep)!!.accepted)
        val night = repository.nights.first()
        assertEquals(GameDate.FIRST, night.night)
        val nextMorning = repository.game.value!!.state
        assertEquals(GameDate(2), nextMorning.date)
        assertTrue(nextMorning.players.filter { it.isNeighbor }.all { it.bedtime != null })

        // The autosave after the night is what a new repository (the next launch) opens.
        val relaunched = repository()
        assertEquals(OpenResult.Opened(), relaunched.open(2))
        assertEquals(nextMorning, relaunched.game.value!!.state)
        val slots = relaunched.saves.first()
        assertEquals(2, slots.last)
        val card = assertNotNull(assertIs<SaveSlot.Filled>(slots.slot(2)).card)
        assertEquals("Juan", card.characterName)
        assertEquals("Bagong Nayon", card.villageName)
        assertEquals(GameDate(2), card.date)
        assertEquals(20 * 60L, card.playTimeSeconds)
    }

    @Test
    fun theTutorialAndTheGuidesReadDaysAreSavedWithTheSlot() = runTest {
        // CTL-857: the Village Guide's read days live in slot.json beside the tips seen; CTL-935 the Fund board seen.
        val repository = repository()
        repository.newGame(slot = 3)
        val progress = TutorialProgress(
            seen = setOf("move", "context"),
            skipped = true,
            guideRead = setOf(1, 2),
            fundBoardSeen = true,
            bookSeenDay = 5, // CTL-946: the day the Collection app was last opened
        )
        repository.updateTutorial(progress)
        assertTrue(repository.save())

        val relaunched = repository()
        assertEquals(OpenResult.Opened(), relaunched.open(3))
        assertEquals(progress, relaunched.game.value!!.tutorial)
    }

    @Test
    fun aNewLookIsSavedWithTheSlot() = runTest {
        // CTL-974: the next generation's look replaces the portrait layers in slot.json at once.
        val repository = repository()
        repository.newGame(slot = 2, NewGame(look = listOf("body/1", "hair/wavy-0")))
        val look = listOf("body/3", "hair/bob-2", "clothes/pants-1")
        repository.updateLook(look)
        assertEquals(look, repository.game.value!!.look)

        val relaunched = repository()
        assertEquals(OpenResult.Opened(), relaunched.open(2))
        assertEquals(look, relaunched.game.value!!.look)
    }

    @Test
    fun anExportedSaveImportsIntoAnotherSlotButNeverOverTheGameInPlay() = runTest {
        // CTL-816: export saves the running game first, so the file holds it as it is now.
        val repository = repository()
        repository.newGame(slot = 1)
        repository.act(Action.Walk(30))
        val now = repository.game.value!!.state
        val file = assertNotNull(repository.exportFile(1))
        val card = assertNotNull(repository.readSaveFile(file))
        assertEquals("Bagong Nayon", card.villageName)
        assertNull(repository.readSaveFile("hello".encodeToByteArray()))
        assertNull(repository.exportFile(2), "an empty slot has nothing to export")

        assertFalse(repository.importFile(file, 1), "never over the game in play")
        assertFalse(repository.importFile("hello".encodeToByteArray(), 3))
        assertIs<SaveSlot.Empty>(repository.saves.first().slot(3))
        assertTrue(repository.importFile(file, 3))
        assertIs<SaveSlot.Filled>(repository.saves.first().slot(3))

        val other = repository()
        assertEquals(OpenResult.Opened(), other.open(3))
        assertEquals(now, other.game.value!!.state)
    }

    @Test
    fun savedSaysWhatTheSlotHolds() = runTest {
        // CTL-814: the pause menu's "Saved …" line is the game time of the last save, not of the game now.
        val repository = repository()
        repository.newGame(slot = 1)
        val start = assertNotNull(repository.game.value)
        assertEquals(SavedAt(GameDate.FIRST, start.player.clock), start.saved)

        repository.act(Action.Walk(30))
        val walked = repository.game.value!!
        assertEquals(start.saved, walked.saved)

        assertTrue(repository.save())
        assertEquals(SavedAt(GameDate.FIRST, walked.player.clock), repository.game.value!!.saved)

        val relaunched = repository()
        relaunched.open(1)
        assertEquals(SavedAt(GameDate.FIRST, walked.player.clock), relaunched.game.value!!.saved)
    }

    @Test
    fun anEmptySlotDoesNotOpen() = runTest {
        val repository = repository()
        assertEquals(OpenResult.Empty, repository.open(1))
        assertNull(repository.game.value)
        assertNull(repository.act(Action.Sleep))
        assertFalse(repository.save())
    }

    @Test
    fun deletingTheRunningGamesSlotEndsTheGameAndEmptiesTheSlot() = runTest {
        val repository = repository()
        repository.newGame(slot = 1)
        assertTrue(repository.delete(1))
        assertNull(repository.game.value)
        assertFalse(repository.save())
        val slots = repository.saves.first()
        assertIs<SaveSlot.Empty>(slots.slot(1))
        assertNull(slots.last)
    }

    @Test
    fun savingInTheBackgroundKeepsTheDayAsItIs() = runTest {
        val repository = repository()
        repository.newGame(slot = 3)
        repository.act(Action.Walk(60))
        assertTrue(repository.save())
        val midday = repository.game.value!!.state

        val relaunched = repository()
        relaunched.open(3)
        // The neighbors had played already, so loading doesn't play their day twice.
        assertEquals(midday, relaunched.game.value!!.state)
    }
}
