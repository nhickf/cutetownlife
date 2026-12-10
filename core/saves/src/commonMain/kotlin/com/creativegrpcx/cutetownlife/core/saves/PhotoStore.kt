package com.creativegrpcx.cutetownlife.core.saves

import okio.FileSystem
import okio.IOException
import okio.Path

/**
 * The photos' pixels (CTL-953, D-1203): one PNG per photo id in its save slot, `slot-N/photos/<id>.png` under [root]
 * (the same root as [SaveStore], so deleting a slot deletes its photos). The engine keeps only each photo's metadata.
 * Writes are atomic (a `.tmp` synced and renamed); nothing here throws.
 */
class PhotoStore(private val fileSystem: FileSystem, val root: Path) {
    /** Where [id]'s PNG lives in [slot]. */
    fun path(slot: Int, id: String): Path {
        require(slot in 1..SaveStore.SLOTS) { "slot is 1..${SaveStore.SLOTS}, was $slot" }
        require(id.isNotEmpty() && id.all { it.isLetterOrDigit() || it == '-' || it == '_' }) { "bad photo id: $id" }
        return root / "slot-$slot" / PHOTOS / "$id.png"
    }

    /** Writes [png] as [id]'s photo in [slot], replacing one already there. */
    fun save(slot: Int, id: String, png: ByteArray): WriteResult = try {
        val target = path(slot, id)
        fileSystem.createDirectories(target.parent!!)
        val tmp = target.parent!! / "${target.name}.tmp"
        fileSystem.openReadWrite(tmp, mustCreate = false, mustExist = false).use { handle ->
            handle.resize(0)
            handle.write(0, png, 0, png.size)
            handle.flush() // fsync
        }
        fileSystem.atomicMove(tmp, target)
        WriteResult.Done
    } catch (e: IOException) {
        WriteResult.Failed(e.message ?: "write failed")
    }

    /** [id]'s PNG in [slot], or null when it is missing or unreadable. */
    fun read(slot: Int, id: String): ByteArray? = try {
        val file = path(slot, id)
        if (fileSystem.exists(file)) fileSystem.read(file) { readByteArray() } else null
    } catch (e: IOException) {
        null
    }

    /** Deletes [id]'s PNG in [slot]; deleting one that isn't there is fine. */
    fun delete(slot: Int, id: String): WriteResult = try {
        fileSystem.delete(path(slot, id), mustExist = false)
        WriteResult.Done
    } catch (e: IOException) {
        WriteResult.Failed(e.message ?: "delete failed")
    }

    companion object {
        /** The folder in a slot holding its photos. */
        const val PHOTOS = "photos"

        /** The app's own photos, beside the save slots ([SaveLocation]). */
        fun forApp(location: SaveLocation): PhotoStore = PhotoStore(systemFileSystem, location.root)
    }
}
