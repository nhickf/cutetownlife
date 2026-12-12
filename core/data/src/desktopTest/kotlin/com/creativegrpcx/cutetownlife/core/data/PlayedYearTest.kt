package com.creativegrpcx.cutetownlife.core.data

import com.creativegrpcx.cutetownlife.core.model.GameDate
import com.creativegrpcx.cutetownlife.core.saves.SaveStore
import com.creativegrpcx.cutetownlife.core.sim.NightSummary
import com.creativegrpcx.cutetownlife.core.sim.Role
import com.creativegrpcx.cutetownlife.core.sim.netWorth
import com.creativegrpcx.cutetownlife.core.testing.BrainPlayer
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertNotNull
import kotlin.test.assertTrue
import kotlin.time.TimeSource
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import okio.Path.Companion.toPath
import okio.fakefilesystem.FakeFileSystem

/**
 * CTL-1035: one played year a role, through the paths a phone uses: [DefaultGameRepository] over a real [SaveStore]
 * (on a fake file system), the human played by core:ai's brain through [GameRepository.act] ([BrainPlayer]), the
 * neighbors' mornings, the nights and the autosaves. Every [REOPEN_EVERY] nights the game is saved, closed and opened
 * again, and must come back equal. 112 days played bring New Year's morning (year 2, day 1).
 */
class PlayedYearTest {
    @Test fun aFarmersYear() = playYear(Role.FARMER)

    @Test fun aVendorsYear() = playYear(Role.VENDOR)

    @Test fun aButchersYear() = playYear(Role.BUTCHER)

    @Test fun aWorkersYear() = playYear(Role.WORKER)

    @Test fun aFishersYear() = playYear(Role.FISHER)

    private fun playYear(role: Role) = runBlocking {
        val started = TimeSource.Monotonic.markNow()
        val fs = FakeFileSystem()
        val root = "/data/saves".toPath()
        val repository = DefaultGameRepository(
            store = SaveStore(fs, root),
            dispatcher = Dispatchers.Unconfined,
            seeds = { WORLD_SEED },
        )
        assertEquals(OpenResult.Opened(), repository.newGame(SLOT, NewGame(role = role)))
        val player = BrainPlayer(repository, role, seed = WORLD_SEED)
        val id = player.playerId
        val startWorth = player.state.netWorth(id)

        for (night in 1..DAYS) {
            val day = player.state.date
            val nights = mutableListOf<NightSummary>()
            player.playDays(1) { nights += it }

            assertEquals(1, nights.size, "$role: nights sent after $day")
            assertEquals(day, nights.single().night, "$role: the night's date")
            val morning = player.state
            assertEquals(GameDate(day.day + 1), morning.date, "$role: the morning after $day")
            assertTrue(player.actedLastDay > 0, "$role: the human did nothing on $day")
            morning.players.forEach { assertTrue(it.stamina >= 0, "$role: ${it.id}'s stamina ${it.stamina} on $day") }

            if (night % REOPEN_EVERY == 0) {
                assertTrue(repository.save(), "$role: save on ${morning.date}")
                repository.close()
                assertEquals(OpenResult.Opened(), repository.open(SLOT), "$role: reopen on ${morning.date}")
                assertEquals(morning, player.state, "$role: the game reopened on ${morning.date}")
                val card = assertNotNull(assertIs<SaveSlot.Filled>(repository.saves.first().slot(SLOT)).card)
                assertEquals(morning.date, card.date, "$role: the slot card's date")
            }
        }

        val end = player.state
        assertEquals(2, end.date.year)
        assertEquals(GameDate(GameDate.DAYS_PER_YEAR + 1), end.date)
        val endWorth = end.netWorth(id)
        assertTrue(endWorth > startWorth, "$role: net worth ₱$startWorth -> ₱$endWorth")
        val bytes = fs.metadata(root / "slot-$SLOT" / "world.json").size!!
        assertTrue(bytes <= MAX_YEAR_SAVE_BYTES, "$role: world.json $bytes bytes")
        println(
            "CTL-1035 $role: net worth ₱$startWorth -> ₱$endWorth, world.json $bytes bytes, " +
                "refused ${player.refused}, ${started.elapsedNow().inWholeMilliseconds} ms",
        )
    }

    companion object {
        const val WORLD_SEED = 7
        const val SLOT = 1

        /** A year (112 days) played: the last night brings New Year's morning. */
        const val DAYS = 112
        const val REOPEN_EVERY = 7

        /** A year's save stays small enough for a phone to write each night. */
        const val MAX_YEAR_SAVE_BYTES = 2L * 1024 * 1024
    }
}
