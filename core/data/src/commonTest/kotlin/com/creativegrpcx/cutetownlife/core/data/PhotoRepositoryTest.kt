package com.creativegrpcx.cutetownlife.core.data

import com.creativegrpcx.cutetownlife.core.saves.PhotoStore
import kotlin.test.Test
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.runTest
import okio.Path.Companion.toPath
import okio.fakefilesystem.FakeFileSystem

/** CTL-953: a photo's PNG is kept in its slot, read back, deleted; a missing one reads as null. */
class PhotoRepositoryTest {
    private val fs = FakeFileSystem()
    private val root = "/data/saves".toPath()
    private val png = byteArrayOf(0x89.toByte(), 'P'.code.toByte(), 'N'.code.toByte(), 'G'.code.toByte(), 1, 2, 3)

    @Test
    fun savesReadsAndDeletes() = runTest {
        val repository = DefaultPhotoRepository(PhotoStore(fs, root), StandardTestDispatcher(testScheduler))

        assertTrue(repository.save(2, "photo-1", png))
        assertTrue(fs.exists("/data/saves/slot-2/photos/photo-1.png".toPath()))
        assertContentEquals(png, repository.read(2, "photo-1"))
        assertNull(repository.read(1, "photo-1"), "another slot's photo isn't this one")

        val again = byteArrayOf(9, 9)
        assertTrue(repository.save(2, "photo-1", again))
        assertContentEquals(again, repository.read(2, "photo-1"))
        assertEquals(listOf("photo-1.png"), fs.list("/data/saves/slot-2/photos".toPath()).map { it.name })

        assertTrue(repository.delete(2, "photo-1"))
        assertNull(repository.read(2, "photo-1"))
        assertTrue(repository.delete(2, "photo-1"), "a missing file counts as deleted")
    }

    @Test
    fun aMissingFileIsNull() = runTest {
        val repository = DefaultPhotoRepository(PhotoStore(fs, root), StandardTestDispatcher(testScheduler))
        assertNull(repository.read(1, "photo-7"))
    }

    @Test
    fun aFailedWriteSaysSo() = runTest {
        val repository = DefaultPhotoRepository(PhotoStore(fs, root), StandardTestDispatcher(testScheduler))
        fs.createDirectories("/data/saves/slot-1".toPath())
        // A file where the photos folder should be: the folder can't be made.
        fs.write("/data/saves/slot-1/photos".toPath()) { writeUtf8("not a folder") }
        assertFalse(repository.save(1, "photo-1", png))
        assertNull(repository.read(1, "photo-1"))
    }
}
