package com.creativegrpcx.cutetownlife.core.saves

import com.creativegrpcx.cutetownlife.core.model.GameDate
import com.creativegrpcx.cutetownlife.core.sim.AnimalKind
import com.creativegrpcx.cutetownlife.core.sim.Balance
import com.creativegrpcx.cutetownlife.core.sim.DecodeResult
import com.creativegrpcx.cutetownlife.core.sim.Role
import com.creativegrpcx.cutetownlife.core.sim.SaveCodec
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import okio.Path.Companion.toPath
import okio.fakefilesystem.FakeFileSystem

/**
 * CTL-502: a save the previous SaveCodec wrote still loads. `saves/world-v7.json` was written by the engine at version
 * 7 (the commit before CTL-507), `saves/world-v6.json` at version 6 (the commit before CTL-408): each a solo
 * farmer's world, seed 6, after 5 days with the neighbors playing. `saves/world-v8.json` was written at version 8
 * (the commit before CTL-609): a solo farmer's world, seed 6, on day 1 with the farmer in bed, created with chicks at
 * ₱150, 30 kg of pork a pig and coops for 10.
 */
class OldSaveTest {
    private fun load(fixture: String): LoadResult.Loaded {
        val text = checkNotNull(javaClass.getResource("/saves/$fixture")).readText()
        val fs = FakeFileSystem()
        val root = "/saves".toPath()
        fs.createDirectories(root / "slot-1")
        fs.write(root / "slot-1" / "world.json") { writeUtf8(text) }
        return assertIs<LoadResult.Loaded>(SaveStore(fs, root).load(1))
    }

    @Test
    fun aSaveFromThePreviousCodecVersionLoads() {
        val loaded = load("world-v8.json")
        assertEquals(8, loaded.fromVersion)
        // A new codec version: write a fixture with the version before it, so "the previous version" stays tested.
        assertEquals(9, SaveCodec.CURRENT_VERSION, "add saves/world-v${SaveCodec.CURRENT_VERSION - 1}.json")
        // The v8 -> 9 migration (CTL-609): the livestock numbers it was created with, now nested; goals at defaults.
        val livestock = Balance.DEFAULT.livestock.copy(chickPrice = 150, porkYield = 30, coopCapacity = 10)
        assertEquals(Balance.DEFAULT.copy(livestock = livestock), loaded.state.tunables)
        assertEquals(10, loaded.state.players.single { it.role == Role.BUTCHER }.coopCapacity)
        // A new save of it round-trips.
        val again = SaveCodec.decode(SaveCodec.encode(loaded.state))
        assertEquals(loaded.state, assertIs<DecodeResult.Ok>(again).state)
    }

    @Test
    fun aVersion7SaveLoads() {
        val loaded = load("world-v7.json")
        assertEquals(7, loaded.fromVersion)
        assertEquals(GameDate(6), loaded.state.date)
        assertEquals(5, loaded.state.players.size)
        // CTL-507: the butcher keeps the 8 chicks and 2 piglets it bought, and gets no starting hens.
        val butcher = loaded.state.players.single { it.role == Role.BUTCHER }
        assertEquals(10, butcher.animals.size)
        assertEquals(8, butcher.animals.count { it.kind == AnimalKind.CHICKEN })
        assertEquals(5, butcher.animals.first().fedDays)
        // The v7 -> 8 migration: the healer on net worth, at the new defaults.
        assertEquals(Balance.DEFAULT.healerFeePermille, loaded.state.tunables.healerFeePermille)
        assertEquals(Balance.DEFAULT.healerMaxFee, loaded.state.tunables.healerMaxFee)
    }

    @Test
    fun anOlderSaveStillLoadsThroughEveryMigration() {
        val loaded = load("world-v6.json")
        assertEquals(6, loaded.fromVersion)
        assertEquals(GameDate(6), loaded.state.date)
        assertEquals(5, loaded.state.players.size)
        assertEquals(emptyList(), loaded.state.board) // the v6 -> 7 migration's empty board
        assertEquals(10, loaded.state.players.single { it.role == Role.BUTCHER }.animals.size)
    }
}
