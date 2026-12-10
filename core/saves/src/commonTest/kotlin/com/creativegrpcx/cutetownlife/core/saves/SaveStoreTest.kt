package com.creativegrpcx.cutetownlife.core.saves

import com.creativegrpcx.cutetownlife.core.ai.Neighbors
import com.creativegrpcx.cutetownlife.core.ai.Table
import com.creativegrpcx.cutetownlife.core.model.GameDate
import com.creativegrpcx.cutetownlife.core.sim.Action
import com.creativegrpcx.cutetownlife.core.sim.DecodeResult
import com.creativegrpcx.cutetownlife.core.sim.Difficulty
import com.creativegrpcx.cutetownlife.core.sim.GameState
import com.creativegrpcx.cutetownlife.core.sim.PlayerAction
import com.creativegrpcx.cutetownlife.core.sim.Role
import com.creativegrpcx.cutetownlife.core.sim.SaveCodec
import com.creativegrpcx.cutetownlife.core.sim.newSolo
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue
import okio.Buffer
import okio.IOException
import okio.Path
import okio.Path.Companion.toPath
import okio.fakefilesystem.FakeFileSystem

/** CTL-502: three slots, atomic writes, a backup that loads when the save doesn't. */
class SaveStoreTest {
    private val fs = FakeFileSystem()
    private val root = "/data/saves".toPath()
    private val store = SaveStore(fs, root)
    private val meta = SaveMeta(villageName = "Bagong Nayon", playTimeSeconds = 5_400, portraitLayers = listOf("body1"))

    @AfterTest
    fun noFileLeftOpen() = fs.checkNoOpenFiles()

    /** A solo farmer's world after [days] days, the neighbors playing theirs. */
    private fun played(days: Int, seed: Int = 1): GameState {
        val table = Table(GameState.newSolo(seed = seed, role = Role.FARMER, difficulty = Difficulty.NORMAL))
        val neighbors = Neighbors(table, seed)
        repeat(days) {
            neighbors.playDay()
            table.apply(PlayerAction("p1", Action.Sleep))
        }
        return table.state
    }

    private fun Path.corrupt() = fs.write(this) { writeUtf8("{\"version\":7,\"state\":{\"dat") }

    private val world1 = root / "slot-1" / "world.json"
    private val backup1 = root / "slot-1" / "world.json.bak"

    @Test
    fun aWorldAfter30DaysSavesAndLoadsEqual() {
        val state = played(30)
        assertEquals(GameDate(31), state.date)
        assertEquals(WriteResult.Done, store.save(1, state, meta))

        val loaded = SaveStore(fs, root).load(1)
        assertIs<LoadResult.Loaded>(loaded)
        assertEquals(state, loaded.state)
        assertEquals(SaveCodec.CURRENT_VERSION, loaded.fromVersion)
        assertNull(loaded.recovered)
        val info = loaded.info!!
        assertEquals(state.players.first().name, info.characterName)
        assertEquals(Role.FARMER, info.role)
        assertEquals("Bagong Nayon", info.villageName)
        assertEquals(1, info.year)
        assertEquals(GameDate(31), info.date)
        assertEquals(state.players.first().cash, info.cash)
        assertEquals(5_400, info.playTimeSeconds)
        assertEquals(listOf("body1"), info.portraitLayers)
    }

    @Test
    fun theCollectionAppsSeenDayIsKeptOnTheCardAndOlderCardsHaveNone() {
        // CTL-946: bookSeenDay rides in slot.json; a card from before it decodes to null.
        assertEquals(WriteResult.Done, store.save(1, played(1), meta.copy(bookSeenDay = 7)))
        assertEquals(7, assertIs<LoadResult.Loaded>(store.load(1)).info?.bookSeenDay)

        val card = root / "slot-1" / "slot.json"
        val text = fs.read(card) { readUtf8() }
        assertTrue("bookSeenDay" in text, "written once set")
        val old = text.replace(Regex(",\\s*\"bookSeenDay\"\\s*:\\s*7|\"bookSeenDay\"\\s*:\\s*7\\s*,"), "")
        assertTrue("bookSeenDay" !in old)
        fs.write(card) { writeUtf8(old) }
        assertNull(assertIs<LoadResult.Loaded>(store.load(1)).info?.bookSeenDay)
    }

    @Test
    fun threeSlotsListedEmptyOrFilled() {
        assertEquals((1..3).map { SlotEntry.Empty(it) }, store.slots())
        store.save(2, played(1), meta)
        val slots = store.slots()
        assertIs<SlotEntry.Empty>(slots[0])
        assertEquals("Bagong Nayon", assertIs<SlotEntry.Filled>(slots[1]).info?.villageName)
        assertIs<SlotEntry.Empty>(slots[2])
        assertEquals(LoadResult.Empty, store.load(1))
    }

    @Test
    fun theSaveItReplacesIsKeptAsTheBackupAndNoTmpIsLeft() {
        val first = played(1)
        val second = played(2)
        store.save(1, first, meta)
        assertTrue(!fs.exists(backup1))
        store.save(1, second, meta)
        assertEquals(first, (SaveCodec.decode(fs.read(backup1) { readUtf8() }) as DecodeResult.Ok).state)
        assertEquals(second, (store.load(1) as LoadResult.Loaded).state)
        assertEquals(
            listOf("slot.json", "world.json", "world.json.bak"),
            fs.list(root / "slot-1").map { it.name }.sorted(),
        )
    }

    @Test
    fun aCorruptedWorldLoadsTheBackupAndSaysSo() {
        val first = played(1)
        store.save(1, first, meta)
        store.save(1, played(2), meta)
        world1.corrupt()

        val loaded = store.load(1)
        assertIs<LoadResult.Loaded>(loaded)
        assertEquals(first, loaded.state)
        val problem = assertIs<SaveProblem.Undecodable>(loaded.recovered)
        assertIs<DecodeResult.Corrupt>(problem.result)
    }

    @Test
    fun aBrokenSaveNeverPushesTheGoodBackupOut() {
        val first = played(1)
        store.save(1, first, meta)
        store.save(1, played(2), meta)
        world1.corrupt()
        val third = played(3)
        store.save(1, third, meta)
        assertEquals(third, (store.load(1) as LoadResult.Loaded).state)
        assertEquals(first, (SaveCodec.decode(fs.read(backup1) { readUtf8() }) as DecodeResult.Ok).state)
    }

    @Test
    fun bothCorruptedIsAClearErrorAndTheSlotStaysListed() {
        store.save(1, played(1), meta)
        store.save(1, played(2), meta)
        world1.corrupt()
        backup1.corrupt()

        val failed = assertIs<LoadResult.Failed>(store.load(1))
        assertIs<SaveProblem.Undecodable>(failed.world)
        assertIs<SaveProblem.Undecodable>(failed.backup)
        val listed = assertIs<SlotEntry.Filled>(store.slots()[0])
        assertEquals("Bagong Nayon", listed.info?.villageName)
        // The card broken too: still listed, without its card.
        fs.write(root / "slot-1" / "slot.json") { writeUtf8("not json") }
        assertEquals(SlotEntry.Filled(1, null), store.slots()[0])
    }

    @Test
    fun aSaveFromANewerGameDoesNotFallBackToTheOlderBackup() {
        store.save(1, played(1), meta)
        store.save(1, played(2), meta)
        fs.write(world1) { writeUtf8("{\"version\":999,\"state\":{}}") }
        val failed = assertIs<LoadResult.Failed>(store.load(1))
        val problem = assertIs<SaveProblem.Undecodable>(failed.world)
        assertEquals(DecodeResult.NewerVersion(999, SaveCodec.CURRENT_VERSION), problem.result)
    }

    @Test
    fun aWriteThatFailsMidwayKeepsThePreviousSave() {
        val first = played(1)
        store.save(1, first, meta)
        val failing = object : okio.ForwardingFileSystem(fs) {
            override fun atomicMove(source: Path, target: Path) {
                if (source.name == "world.json.tmp") throw IOException("disk full")
                super.atomicMove(source, target)
            }
        }
        val result = SaveStore(failing, root).save(1, played(2), meta)
        assertEquals(WriteResult.Failed("disk full"), result)
        // The good save moved to the backup before the failed rename: it is what loads.
        assertEquals(first, (store.load(1) as LoadResult.Loaded).state)
    }

    @Test
    fun deleteEmptiesTheSlot() {
        store.save(3, played(1), meta)
        assertEquals(WriteResult.Done, store.delete(3))
        assertEquals(SlotEntry.Empty(3), store.slots()[2])
        assertEquals(LoadResult.Empty, store.load(3))
    }

    @Test
    fun lastSavedIsTheSlotWrittenMostRecentlyWhileItIsFilled() {
        assertNull(store.lastSaved())
        store.save(2, played(1), meta)
        store.save(1, played(1), meta)
        assertEquals(1, SaveStore(fs, root).lastSaved())
        store.save(2, played(2), meta)
        assertEquals(2, store.lastSaved())
        store.delete(2)
        assertEquals(1, store.lastSaved())
        store.delete(1)
        assertNull(store.lastSaved())
    }

    @Test
    fun anExportedSlotImportsIntoAnotherSlotEqual() {
        val state = played(5)
        store.save(1, state, meta)
        store.save(2, played(1, seed = 9), meta)
        store.save(2, played(2, seed = 9), meta)
        val file = Buffer()
        assertEquals(WriteResult.Done, store.exportSlot(1, file))
        assertEquals(WriteResult.Done, store.importSlot(file, 2))

        val loaded = assertIs<LoadResult.Loaded>(store.load(2))
        assertEquals(state, loaded.state)
        assertEquals(meta.playTimeSeconds, loaded.info?.playTimeSeconds)
        assertTrue(!fs.exists(root / "slot-2" / "world.json.bak"), "the replaced game's backup is gone")
    }

    @Test
    fun exportingASlotWithACorruptedWorldExportsTheBackup() {
        val first = played(1)
        store.save(1, first, meta)
        store.save(1, played(2), meta)
        world1.corrupt()
        val file = Buffer()
        assertEquals(WriteResult.Done, store.exportSlot(1, file))
        store.importSlot(file, 3)
        assertEquals(first, (store.load(3) as LoadResult.Loaded).state)
        assertIs<WriteResult.Failed>(store.exportSlot(2, Buffer()))
    }

    @Test
    fun importingSomethingThatIsNotASaveChangesNothing() {
        val state = played(1)
        store.save(1, state, meta)
        assertIs<WriteResult.Failed>(store.importSlot(Buffer().writeUtf8("hello"), 1))
        val notASave = Buffer().also { Zip.write(it, listOf("world.json" to "{}".encodeToByteArray())) }
        assertIs<WriteResult.Failed>(store.importSlot(notASave, 1))
        assertEquals(state, (store.load(1) as LoadResult.Loaded).state)
    }

    @Test
    fun peekReadsAnExportedCardAndNothingElse() {
        val state = played(3)
        store.save(1, state, meta)
        val file = Buffer()
        store.exportSlot(1, file)
        val before = fs.listRecursively(root).toList()
        val info = assertNotNull(store.peek(file))
        assertEquals(state.date, info.date)
        assertEquals(meta.villageName, info.villageName)
        assertEquals(before, fs.listRecursively(root).toList(), "peeking writes nothing")
        assertNull(store.peek(Buffer().writeUtf8("hello")))
        assertNull(store.peek(Buffer().also { Zip.write(it, listOf("world.json" to "{}".encodeToByteArray())) }))
    }

    @Test
    fun anImportWithoutACardGetsOneFromTheWorld() {
        val state = played(2)
        val file = Buffer().also { Zip.write(it, listOf("world.json" to SaveCodec.encode(state).encodeToByteArray())) }
        assertEquals(WriteResult.Done, store.importSlot(file, 1))
        val info = assertIs<SlotEntry.Filled>(store.slots()[0]).info!!
        assertEquals(state.date, info.date)
        assertEquals(state.players.first().name, info.characterName)
    }
}
