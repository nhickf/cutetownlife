package com.creativegrpcx.cutetownlife.core.saves

import com.creativegrpcx.cutetownlife.core.model.GameDate
import com.creativegrpcx.cutetownlife.core.sim.SaveCodec
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import okio.Path.Companion.toPath
import okio.fakefilesystem.FakeFileSystem

/**
 * CTL-502: a save the previous SaveCodec wrote still loads. `saves/world-v6.json` was written by the engine at version
 * 6 (the commit before CTL-408): a solo farmer's world, seed 6, after 5 days with the neighbors playing.
 */
class OldSaveTest {
    @Test
    fun aSaveFromThePreviousCodecVersionLoads() {
        val fixture = checkNotNull(javaClass.getResource("/saves/world-v6.json")).readText()
        val fs = FakeFileSystem()
        val root = "/saves".toPath()
        fs.createDirectories(root / "slot-1")
        fs.write(root / "slot-1" / "world.json") { writeUtf8(fixture) }

        val loaded = assertIs<LoadResult.Loaded>(SaveStore(fs, root).load(1))
        assertEquals(6, loaded.fromVersion)
        // A new codec version: write a fixture with the version before it, so "the previous version" stays tested.
        assertEquals(7, SaveCodec.CURRENT_VERSION, "add saves/world-v${SaveCodec.CURRENT_VERSION - 1}.json")
        assertEquals(GameDate(6), loaded.state.date)
        assertEquals(5, loaded.state.players.size)
        assertEquals(emptyList(), loaded.state.board) // the v6 -> 7 migration's empty board
    }
}
