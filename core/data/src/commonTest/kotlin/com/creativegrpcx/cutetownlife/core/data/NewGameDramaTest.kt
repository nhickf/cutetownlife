package com.creativegrpcx.cutetownlife.core.data

import com.creativegrpcx.cutetownlife.core.saves.SaveStore
import com.creativegrpcx.cutetownlife.core.sim.IncidentLevel
import com.creativegrpcx.cutetownlife.core.sim.Politics
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.time.TestTimeSource
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.runTest
import okio.Path.Companion.toPath
import okio.fakefilesystem.FakeFileSystem

/** CTL-960: a new game carries the world drama settings chosen at creation. */
class NewGameDramaTest {
    private val fs = FakeFileSystem()
    private val root = "/data/saves".toPath()

    private fun TestScope.repository() = DefaultGameRepository(
        store = SaveStore(fs, root),
        dispatcher = StandardTestDispatcher(testScheduler),
        seeds = { 7 },
        time = TestTimeSource(),
    )

    @Test
    fun aNewGameDefaultsToDramaAndNormal() = runTest {
        val repository = repository()
        repository.newGame(slot = 1)
        val drama = assertNotNull(repository.game.value).state.tunables.drama
        assertEquals(Politics.DRAMA, drama.politics)
        assertEquals(IncidentLevel.NORMAL, drama.incidents)
    }

    @Test
    fun aNewGameCarriesGrowingPainsAndSavesThem() = runTest {
        val repository = repository()
        repository.newGame(slot = 1)
        assertEquals(true, assertNotNull(repository.game.value).state.tunables.government.town.pains.enabled)

        val off = repository()
        off.newGame(slot = 2, NewGame(growingPains = false))
        assertEquals(false, assertNotNull(off.game.value).state.tunables.government.town.pains.enabled)

        val again = repository()
        again.open(2)
        assertEquals(false, assertNotNull(again.game.value).state.tunables.government.town.pains.enabled)
    }

    @Test
    fun aNewGameCarriesTheChosenSettingsAndSavesThem() = runTest {
        val repository = repository()
        repository.newGame(slot = 1, NewGame(politics = Politics.CLEAN, incidents = IncidentLevel.OFF))
        val drama = assertNotNull(repository.game.value).state.tunables.drama
        assertEquals(Politics.CLEAN, drama.politics)
        assertEquals(IncidentLevel.OFF, drama.incidents)

        val again = repository()
        again.open(1)
        val loaded = assertNotNull(again.game.value).state.tunables.drama
        assertEquals(Politics.CLEAN, loaded.politics)
        assertEquals(IncidentLevel.OFF, loaded.incidents)
    }
}
