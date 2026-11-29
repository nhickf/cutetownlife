package com.creativegrpcx.cutetownlife.tools.atlas

import java.io.File
import java.nio.file.Files
import kotlin.test.Test
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class FetchTest {
    /** A built v1 under an `Atlas/` root, as on Drive. */
    private fun atlasRoot(): Pair<File, Map<String, String>> {
        val root = Files.createTempDirectory("Atlas").toFile()
        val shas = Fixtures.build(Fixtures.inputs(), File(root, "v1"))
        return root to shas
    }

    @Test
    fun fetch_copies_and_verifies_the_pinned_version() {
        val (root, shas) = atlasRoot()
        val into = File(Files.createTempDirectory("app").toFile(), "files/atlas")
        File(into, "stale.png").apply { parentFile.mkdirs() }.writeText("old")
        val copied = Fetch.fetch(root, 1, shas.getValue("manifest.json"), into)
        assertEquals(shas.keys, copied.toSet())
        for (name in shas.keys) assertContentEquals(File(root, "v1/$name").readBytes(), File(into, name).readBytes())
        assertFalse(File(into, "stale.png").exists())
    }

    @Test
    fun a_changed_byte_fails_with_the_file_name() {
        val (root, shas) = atlasRoot()
        val atlas = File(root, "v1/atlas.json")
        val bytes = atlas.readBytes()
        bytes[bytes.size / 2] = (bytes[bytes.size / 2] + 1).toByte()
        atlas.writeBytes(bytes)
        val into = File(Files.createTempDirectory("app").toFile(), "atlas")
        val e = assertFailsWith<AtlasException> { Fetch.fetch(root, 1, shas.getValue("manifest.json"), into) }
        assertTrue(e.message.orEmpty().startsWith("atlas.json:"), e.message)
        assertFalse(into.exists(), "nothing copied")
    }

    @Test
    fun a_manifest_other_than_the_pinned_one_fails() {
        val (root, _) = atlasRoot()
        val into = File(Files.createTempDirectory("app").toFile(), "atlas")
        val e = assertFailsWith<AtlasException> { Fetch.fetch(root, 1, "0".repeat(64), into) }
        assertTrue(e.message.orEmpty().startsWith("manifest.json:"), e.message)
        // Not pinned yet: the files are still checked against the manifest.
        Fetch.fetch(root, 1, "", into)
        assertTrue(File(into, "atlas.png").isFile)
    }

    @Test
    fun a_missing_version_folder_fails_clearly() {
        val (root, _) = atlasRoot()
        val e = assertFailsWith<AtlasException> { Fetch.fetch(root, 2, "", File(root, "into")) }
        assertTrue("v2" in e.message.orEmpty(), e.message)
    }
}
