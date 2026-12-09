package com.creativegrpcx.cutetownlife.core.testing

import com.creativegrpcx.cutetownlife.core.data.PhotoRepository

/**
 * Photos' PNGs in memory (CTL-953): [files] by (slot, id). [failWrites] makes [save] report a failure (the screen then
 * takes the photo back out of the album).
 */
class FakePhotoRepository : PhotoRepository {
    val files = mutableMapOf<Pair<Int, String>, ByteArray>()
    var failWrites = false
    var deletes = 0
        private set

    override suspend fun save(slot: Int, id: String, png: ByteArray): Boolean {
        if (failWrites) return false
        files[slot to id] = png
        return true
    }

    override suspend fun read(slot: Int, id: String): ByteArray? = files[slot to id]

    override suspend fun delete(slot: Int, id: String): Boolean {
        deletes++
        files.remove(slot to id)
        return true
    }
}
