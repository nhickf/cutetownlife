package com.creativegrpcx.cutetownlife.core.data

import com.creativegrpcx.cutetownlife.core.saves.PhotoStore
import com.creativegrpcx.cutetownlife.core.saves.WriteResult
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.withContext

/**
 * The photos' pixels (CTL-953, D-1203): a PNG per photo id in the save slot. The engine holds only the metadata
 * ([com.creativegrpcx.cutetownlife.core.sim.Photo]); features read and write the pixels through this, never core:saves.
 */
interface PhotoRepository {
    /** Stores [png] as photo [id] of [slot]; false when it couldn't be written. */
    suspend fun save(slot: Int, id: String, png: ByteArray): Boolean

    /** Photo [id]'s PNG in [slot], or null when the file is missing (the album shows "Photo missing"). */
    suspend fun read(slot: Int, id: String): ByteArray?

    /** Deletes photo [id]'s PNG in [slot]; false when it couldn't be deleted. A missing file counts as deleted. */
    suspend fun delete(slot: Int, id: String): Boolean
}

internal class DefaultPhotoRepository(private val store: PhotoStore, private val dispatcher: CoroutineDispatcher) :
    PhotoRepository {
    override suspend fun save(slot: Int, id: String, png: ByteArray): Boolean =
        withContext(dispatcher) { store.save(slot, id, png) == WriteResult.Done }

    override suspend fun read(slot: Int, id: String): ByteArray? = withContext(dispatcher) { store.read(slot, id) }

    override suspend fun delete(slot: Int, id: String): Boolean =
        withContext(dispatcher) { store.delete(slot, id) == WriteResult.Done }
}
