package com.creativegrpcx.cutetownlife.core.saves

import com.creativegrpcx.cutetownlife.core.sim.DecodeResult
import com.creativegrpcx.cutetownlife.core.sim.GameState
import com.creativegrpcx.cutetownlife.core.sim.SaveCodec
import kotlinx.serialization.SerializationException
import kotlinx.serialization.json.Json
import okio.FileSystem
import okio.IOException
import okio.Path
import okio.Sink
import okio.Source
import okio.buffer
import okio.use

/** One of the [SaveStore.SLOTS] save slots, as the saves screen lists it. */
sealed interface SlotEntry {
    val slot: Int

    /** Nothing saved here. */
    data class Empty(override val slot: Int) : SlotEntry

    /** A world is saved here; [info] is null when its card can't be read (the slot is still listed and loads). */
    data class Filled(override val slot: Int, val info: SlotInfo?) : SlotEntry
}

/** Why a save file couldn't be used. */
sealed interface SaveProblem {
    /** The file isn't there. */
    data object Missing : SaveProblem

    /** The file couldn't be read from storage. */
    data class Unreadable(val message: String) : SaveProblem

    /** The file was read but isn't a save this game can load ([SaveCodec.decode] said why). */
    data class Undecodable(val result: DecodeResult) : SaveProblem
}

/** What [SaveStore.load] returns. Loading never throws. */
sealed interface LoadResult {
    /**
     * The world loaded, written at [fromVersion]. [recovered] is null for the slot's own save; otherwise the save was
     * unusable for that reason and the previous one (`world.json.bak`) loaded, which the UI tells the player.
     */
    data class Loaded(
        val state: GameState,
        val info: SlotInfo?,
        val fromVersion: Int,
        val recovered: SaveProblem? = null,
    ) : LoadResult

    /** Nothing saved in this slot. */
    data object Empty : LoadResult

    /** Neither the save nor its backup loads: [world] and [backup] say why. The slot is left as it is. */
    data class Failed(val world: SaveProblem, val backup: SaveProblem) : LoadResult
}

/** What [SaveStore.save], [SaveStore.exportSlot] and [SaveStore.importSlot] return. They never throw. */
sealed interface WriteResult {
    data object Done : WriteResult

    data class Failed(val reason: String) : WriteResult
}

/**
 * The save slots on the device: one folder per slot under [root] (`slot-1` .. `slot-3`), each with `world.json`
 * ([SaveCodec]: versioned, older versions migrate on load) and `slot.json` ([SlotInfo]).
 *
 * Writes are atomic: a file is written to `*.tmp`, synced to storage and renamed over the old one, and the previous
 * good world is kept as `world.json.bak`. A world that fails to decode loads from the `.bak` instead.
 */
class SaveStore(private val fileSystem: FileSystem, val root: Path) {
    private fun dir(slot: Int): Path {
        require(slot in 1..SLOTS) { "slot is 1..$SLOTS, was $slot" }
        return root / "slot-$slot"
    }

    private fun world(slot: Int) = dir(slot) / WORLD
    private fun backup(slot: Int) = dir(slot) / BACKUP
    private fun card(slot: Int) = dir(slot) / CARD
    private val last = root / LAST

    /** Every slot, 1..[SLOTS], filled or empty. */
    fun slots(): List<SlotEntry> = (1..SLOTS).map { slot ->
        val filled = runCatching {
            fileSystem.exists(world(slot)) || fileSystem.exists(backup(slot))
        }.getOrDefault(false)
        if (filled) SlotEntry.Filled(slot, readCard(slot)) else SlotEntry.Empty(slot)
    }

    /** Saves [state] into [slot]; the world it replaces becomes `world.json.bak` if it still loads. */
    fun save(slot: Int, state: GameState, meta: SaveMeta): WriteResult = writing {
        val world = world(slot)
        fileSystem.createDirectories(dir(slot))
        val tmp = writeTmp(world, SaveCodec.encode(state))
        // Only a good world replaces the backup, so a broken save never pushes the last good one out.
        if (read(world) is Decoded.Ok) fileSystem.atomicMove(world, backup(slot))
        fileSystem.atomicMove(tmp, world)
        writeAtomically(card(slot), cardJson.encodeToString(SlotInfo.serializer(), SlotInfo.of(state, meta)))
        writeAtomically(last, slot.toString())
    }

    /**
     * The slot saved most recently (the title's Continue), if it is still filled; otherwise the first filled slot, or
     * null when every slot is empty.
     */
    fun lastSaved(): Int? {
        val filled = slots().filterIsInstance<SlotEntry.Filled>().map { it.slot }
        val recorded = readText(last)?.trim()?.toIntOrNull()
        return recorded?.takeIf { it in filled } ?: filled.firstOrNull()
    }

    /** Loads [slot]'s world, or its backup when the world doesn't load. */
    fun load(slot: Int): LoadResult {
        val world = read(world(slot))
        if (world is Decoded.Ok) return LoadResult.Loaded(world.state, readCard(slot), world.fromVersion)
        val problem = (world as Decoded.Bad).problem
        // A save from a newer game isn't broken: loading the older backup would overwrite it at the next save.
        if (problem is SaveProblem.Undecodable && problem.result is DecodeResult.NewerVersion) {
            return LoadResult.Failed(problem, SaveProblem.Missing)
        }
        return when (val backup = read(backup(slot))) {
            is Decoded.Ok -> LoadResult.Loaded(backup.state, readCard(slot), backup.fromVersion, recovered = problem)

            is Decoded.Bad ->
                if (problem == SaveProblem.Missing && backup.problem == SaveProblem.Missing) {
                    LoadResult.Empty
                } else {
                    LoadResult.Failed(problem, backup.problem)
                }
        }
    }

    /** Empties [slot]: its world, backup and card. */
    fun delete(slot: Int): WriteResult = writing {
        fileSystem.deleteRecursively(dir(slot))
        if (readText(last)?.trim() == slot.toString()) fileSystem.delete(last)
    }

    /**
     * Writes [slot] to [sink] as one zip file: the world that loads (the save, or its backup) as `world.json`, and
     * `slot.json`. For Settings' backup and moving a save between devices.
     */
    fun exportSlot(slot: Int, sink: Sink): WriteResult {
        val worldText = listOf(world(slot), backup(slot))
            .firstNotNullOfOrNull { path -> readText(path)?.takeIf { SaveCodec.decode(it) is DecodeResult.Ok } }
            ?: return WriteResult.Failed("slot $slot has no save that loads")
        val cardText = readText(card(slot))
        val entries = listOfNotNull(WORLD to worldText, cardText?.let { CARD to it })
        return writing {
            sink.buffer().use {
                Zip.write(
                    it,
                    entries.map { (name, text) ->
                        name to
                            text.encodeToByteArray()
                    },
                )
            }
        }
    }

    /**
     * Reads a zip written by [exportSlot] from [source] into [slot], replacing what was there (its backup too). The
     * world must load; otherwise nothing in the slot changes. Without a readable `slot.json` the card is made from
     * the world.
     */
    fun importSlot(source: Source, slot: Int): WriteResult {
        val file = when (val read = readExport(source)) {
            is Exported.Bad -> return WriteResult.Failed(read.reason)
            is Exported.Ok -> read
        }
        val worldText = file.worldText
        val cardText = file.cardText
        return writing {
            fileSystem.createDirectories(dir(slot))
            writeAtomically(world(slot), worldText)
            fileSystem.delete(backup(slot))
            writeAtomically(card(slot), cardText)
            writeAtomically(last, slot.toString())
        }
    }

    /**
     * The card of the save in [source], a file written by [exportSlot] (its own `slot.json`, or one made from the
     * world), or null when it isn't a save that loads. Reads only; for Settings' import before it asks for a slot.
     */
    fun peek(source: Source): SlotInfo? = (readExport(source) as? Exported.Ok)?.info

    private sealed interface Exported {
        data class Ok(val worldText: String, val cardText: String, val info: SlotInfo) : Exported

        data class Bad(val reason: String) : Exported
    }

    /** Reads an exported zip: its world (which must load) and its card (made from the world when unreadable). */
    private fun readExport(source: Source): Exported {
        val entries = try {
            source.buffer().use { Zip.read(it) }
        } catch (e: IOException) {
            return Exported.Bad("not a save file: ${e.message}")
        }
        val worldText = entries[WORLD]?.decodeToString() ?: return Exported.Bad("the file has no $WORLD")
        val decoded = SaveCodec.decode(worldText)
        if (decoded !is DecodeResult.Ok) return Exported.Bad("the save doesn't load: $decoded")
        val fileCard = entries[CARD]?.decodeToString()?.let { text -> decodeCard(text)?.let { text to it } }
        val (cardText, info) = fileCard ?: SlotInfo.of(decoded.state, SaveMeta()).let {
            cardJson.encodeToString(SlotInfo.serializer(), it) to it
        }
        return Exported.Ok(worldText, cardText, info)
    }

    private sealed interface Decoded {
        data class Ok(val state: GameState, val fromVersion: Int) : Decoded

        data class Bad(val problem: SaveProblem) : Decoded
    }

    private fun read(path: Path): Decoded {
        val text = try {
            if (!fileSystem.exists(path)) return Decoded.Bad(SaveProblem.Missing)
            fileSystem.read(path) { readUtf8() }
        } catch (e: IOException) {
            return Decoded.Bad(SaveProblem.Unreadable(e.message ?: "read failed"))
        }
        return when (val result = SaveCodec.decode(text)) {
            is DecodeResult.Ok -> Decoded.Ok(result.state, result.fromVersion)
            else -> Decoded.Bad(SaveProblem.Undecodable(result))
        }
    }

    private fun readText(path: Path): String? = try {
        if (fileSystem.exists(path)) fileSystem.read(path) { readUtf8() } else null
    } catch (e: IOException) {
        null
    }

    private fun readCard(slot: Int): SlotInfo? = readText(card(slot))?.let(::decodeCard)

    private fun decodeCard(text: String): SlotInfo? = try {
        cardJson.decodeFromString(SlotInfo.serializer(), text)
    } catch (e: SerializationException) {
        null
    } catch (e: IllegalArgumentException) {
        null
    }

    /** Writes [text] next to [target] as `<name>.tmp` and syncs it to storage; returns the tmp path. */
    private fun writeTmp(target: Path, text: String): Path {
        val tmp = target.parent!! / "${target.name}.tmp"
        fileSystem.openReadWrite(tmp, mustCreate = false, mustExist = false).use { handle ->
            handle.resize(0)
            handle.sink().buffer().use { it.writeUtf8(text) }
            handle.flush() // fsync
        }
        return tmp
    }

    private fun writeAtomically(target: Path, text: String) = fileSystem.atomicMove(writeTmp(target, text), target)

    private inline fun writing(block: () -> Unit): WriteResult = try {
        block()
        WriteResult.Done
    } catch (e: IOException) {
        WriteResult.Failed(e.message ?: "write failed")
    }

    companion object {
        /** Offline save slots (design doc, Saves). */
        const val SLOTS = 3

        internal const val WORLD = "world.json"
        internal const val BACKUP = "world.json.bak"
        internal const val CARD = "slot.json"

        /** Beside the slot folders: the number of the slot saved last. */
        internal const val LAST = "last-slot"

        private val cardJson = Json {
            encodeDefaults = true
            ignoreUnknownKeys = true
        }

        /** The app's own slots, in the platform's app data folder ([SaveLocation]). */
        fun forApp(location: SaveLocation): SaveStore = SaveStore(systemFileSystem, location.root)
    }
}
