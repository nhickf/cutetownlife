package com.creativegrpcx.cutetownlife.tools.atlas

import java.io.File
import java.nio.file.Files
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.int
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive

/** CTL-909: the map studio's kit. Every sheet here is drawn by the test; no pack pixels. */
class StudioTest {
    private val repoMaps = File(Fixtures.repoRoot, "docs/design/maps")

    private fun File.json(): JsonObject = Json.parseToJsonElement(readText()).jsonObject

    /** A sheet of [w] x [h] with opaque blocks at [blocks]. */
    private fun sheet(w: Int, h: Int, vararg blocks: Rect): ByteArray {
        val p = Pixels(w, h)
        for (b in blocks) for (y in b.y until b.y + b.h) for (x in b.x until b.x + b.w) p[x, y] = 0xFF336699.toInt()
        return encodePng(p)
    }

    private fun zip(file: File, entries: Map<String, ByteArray>) {
        file.parentFile.mkdirs()
        ZipOutputStream(file.outputStream()).use { z ->
            for ((name, bytes) in entries) {
                z.putNextEntry(ZipEntry(name))
                z.write(bytes)
                z.closeEntry()
            }
        }
    }

    private class Kit(val assets: File, val maps: File, val atlasDocs: File)

    private fun kit(): Kit {
        val root = Files.createTempDirectory("studio").toFile()
        val assets = File(root, "assets")
        zip(
            File(assets, "original/farm.zip"),
            mapOf(
                "full version/tiles/tiles.png" to sheet(64, 32),
                "full version/Buildings/buildings.png" to
                    sheet(96, 64, Rect(0, 0, 40, 30), Rect(50, 10, 20, 20), Rect(80, 60, 2, 2)),
                "__MACOSX/full version/._tiles.png" to ByteArray(4),
            ),
        )
        zip(File(assets, "original/Character v.2.zip"), mapOf("char1.png" to sheet(32, 32)))
        zip(File(assets, "original/unknown pack.zip"), mapOf("a.png" to sheet(16, 16)))
        val maps = File(root, "maps").apply { mkdirs() }
        // A map whose embedded farm tileset marks water tiles, as village-v1.tmj does.
        File(maps, "village.tmj").writeText(
            """{"tilesets": [{"firstgid": 1, "name": "farm-terrain", "image": "packs/farm/tiles/tiles.png",
               "tiles": [{"id": 5, "properties": [{"name": "blocked", "type": "bool", "value": true}]}]}]}""",
        )
        val atlasDocs = File(root, "atlas").apply { mkdirs() }
        File(atlasDocs, "sprites.json").writeText(
            """{"sprites": {"house/player": {"pack": "farm", "file": "Buildings/buildings.png", "x": 0, "y": 0, "w": 40, "h": 30}}}""",
        )
        File(atlasDocs, "our-art-v2.json").writeText(
            """{"image": "our-art-v2.png", "sprites": {"Icon/A": {"x": 0, "y": 0, "w": 16, "h": 16},
               "Prop/B": {"x": 16, "y": 0, "w": 32, "h": 24}}}""",
        )
        File(atlasDocs, "our-art-v2.png").writeBytes(sheet(48, 32))
        File(atlasDocs, "our-art-v1.json").writeText("""{"image": "our-art-v1.png", "sprites": {}}""")
        return Kit(assets, maps, atlasDocs)
    }

    @Test
    fun the_zip_mapping_is_build_atlas_ymls() {
        val yml = File(Fixtures.repoRoot, ".github/workflows/build-atlas.yml").readText()
        val cases = Regex("""^\s*"([^"]+)"(\*)?\)\s+echo (\S+) ;;""", RegexOption.MULTILINE).findAll(yml).toList()
        assertTrue(cases.size >= 8, "found ${cases.size} pack_for cases")
        for (c in cases) {
            val (zip, star, pack) = c.destructured
            assertEquals(pack, Studio.packOf(if (star.isEmpty()) zip else "$zip (2).zip"), zip)
        }
        assertNull(Studio.packOf("other.zip"))
    }

    @Test
    fun setup_unzips_flattens_and_writes_a_grid_tileset_per_sheet() {
        val kit = kit()
        val report = Studio.setup(kit.assets, kit.maps, kit.atlasDocs)
        assertEquals(setOf("farm", "people"), report.unzipped.toSet())
        val packs = File(kit.maps, ".packs")
        assertTrue(File(packs, "farm/tiles/tiles.png").isFile, "the zip's top folder is flattened")
        assertFalse(File(packs, "farm/__MACOSX").exists())
        assertTrue(File(packs, "our-art/our-art.png").isFile, "our latest art is copied next to the packs")
        // The characters are never painted on a map.
        assertFalse(File(kit.maps, "tilesets/people").exists())

        val tiles = File(kit.maps, "tilesets/farm/tiles/tiles.tsj").json()
        assertEquals("farm/tiles/tiles", tiles.getValue("name").jsonPrimitive.content)
        assertEquals("../../../.packs/farm/tiles/tiles.png", tiles.getValue("image").jsonPrimitive.content)
        assertEquals(4, tiles.getValue("columns").jsonPrimitive.int)
        assertEquals(8, tiles.getValue("tilecount").jsonPrimitive.int)
        assertEquals(16, tiles.getValue("tilewidth").jsonPrimitive.int)
        assertEquals(64, tiles.getValue("imagewidth").jsonPrimitive.int)
        // The map's water tiles start blocked in the tileset.
        val blocked = tiles.getValue("tiles").jsonArray.single().jsonObject
        assertEquals(5, blocked.getValue("id").jsonPrimitive.int)
        // A ground sheet nobody lists gets no object tileset.
        assertFalse(File(kit.maps, "tilesets/farm/tiles/tiles.objects.tsj").exists())

        val readme = File(kit.maps, "tilesets/README.md").readText()
        assertTrue("`farm/Buildings/buildings` | 96 x 64 | 6 x 4 | 2 | house/player" in readme, readme)
    }

    @Test
    fun a_sheet_of_whole_objects_gets_its_pieces_as_sub_rectangles() {
        val kit = kit()
        Studio.setup(kit.assets, kit.maps, kit.atlasDocs)
        val objects = File(kit.maps, "tilesets/farm/Buildings/buildings.objects.tsj").json()
        assertEquals(0, objects.getValue("columns").jsonPrimitive.int)
        val tiles = objects.getValue("tiles").jsonArray.map { it.jsonObject }
        // The listed house keeps its name; the second block is found; the 2 x 2 speck is dropped.
        assertEquals(listOf(Rect(0, 0, 40, 30), Rect(50, 10, 20, 20)), tiles.map { it.rect() })
        assertEquals("house/player", tiles[0].listName())
        assertNull(tiles[1].listName())
        assertEquals("../../../.packs/farm/Buildings/buildings.png", tiles[0].getValue("image").jsonPrimitive.content)

        val ourArt = File(kit.maps, "tilesets/our-art/our-art.objects.tsj").json().getValue("tiles").jsonArray
        assertEquals(listOf("Icon/A", "Prop/B"), ourArt.map { it.jsonObject.listName() })
    }

    @Test
    fun a_rerun_keeps_piece_ids_and_what_nhick_added_in_tiled() {
        val kit = kit()
        Studio.setup(kit.assets, kit.maps, kit.atlasDocs)
        val gridFile = File(kit.maps, "tilesets/farm/tiles/tiles.tsj")
        // Nhick adds a terrain set in Tiled.
        gridFile.writeText(gridFile.readText().replaceFirst("{", """{"wangsets": [{"name": "grass"}],"""))
        val objectsFile = File(kit.maps, "tilesets/farm/Buildings/buildings.objects.tsj")
        val before = objectsFile.json().getValue("tiles").jsonArray.map { it.jsonObject }
        // The pack gains a piece above the others: it takes the next id, the old ids stay.
        zip(
            File(kit.assets, "original/farm.zip"),
            mapOf(
                "full version/tiles/tiles.png" to sheet(64, 32),
                "full version/Buildings/buildings.png" to
                    sheet(96, 64, Rect(0, 0, 40, 30), Rect(50, 10, 20, 20), Rect(80, 0, 10, 8)),
            ),
        )
        Studio.setup(kit.assets, kit.maps, kit.atlasDocs)
        assertNotNull(gridFile.json()["wangsets"], "a rerun keeps Tiled's own additions")
        val after = objectsFile.json().getValue("tiles").jsonArray.map { it.jsonObject }
        assertEquals(before.map { it.id() to it.rect() }, after.take(2).map { it.id() to it.rect() })
        assertEquals(2 to Rect(80, 0, 10, 8), after[2].id() to after[2].rect())
    }

    @Test
    fun found_objects_merge_touching_parts() {
        val p = Pixels(40, 20)
        for (x in 0 until 10) for (y in 0 until 5) p[x, y] = -1 // roof
        for (x in 2 until 8) for (y in 5 until 12) p[x, y] = -1 // walls, touching
        for (x in 20 until 30) for (y in 0 until 10) p[x, y] = -1 // a tree apart
        assertEquals(listOf(Rect(0, 0, 10, 12), Rect(20, 0, 10, 10)), Studio.findObjects(p))
    }

    /**
     * The acceptance criterion: every committed tileset points at a sheet under `docs/design/maps/.packs/` (pack art
     * or our art copied there), never at a committed PNG; `.packs/` is git-ignored; the maps folder holds no PNG.
     */
    @Test
    fun committed_tilesets_point_only_into_the_ignored_packs_folder() {
        val tilesets = File(repoMaps, "tilesets")
        val files = tilesets.walkTopDown().filter { it.isFile }.toList()
        val tsj = files.filter { it.extension == "tsj" }
        assertTrue(tsj.isNotEmpty(), "no tilesets in ${tilesets.path}")
        val packs = File(repoMaps, ".packs").canonicalFile
        for (f in tsj) {
            val o = f.json()
            val images = listOfNotNull(o["image"]?.jsonPrimitive?.content) +
                o["tiles"]?.jsonArray.orEmpty().mapNotNull { it.jsonObject["image"]?.jsonPrimitive?.content }
            assertTrue(images.isNotEmpty(), "${f.path}: no image")
            for (image in images) {
                val resolved = File(f.parentFile, image).canonicalFile
                assertTrue(
                    resolved.path.startsWith(packs.path + File.separator),
                    "${f.path}: $image is outside docs/design/maps/.packs/",
                )
            }
        }
        val committedImages = repoMaps.walkTopDown()
            .onEnter { it.name != ".packs" }
            .filter { it.isFile && it.extension.lowercase() in setOf("png", "gif", "jpg", "jpeg", "zip") }
            .toList()
        assertEquals(emptyList(), committedImages, "pack art never goes into docs/design/maps")
        val ignore = File(Fixtures.repoRoot, ".gitignore").readLines().map { it.trim() }
        assertTrue("docs/design/maps/.packs/" in ignore, ".gitignore must hold docs/design/maps/.packs/")
    }

    private fun JsonObject.rect() = Rect(
        getValue("x").jsonPrimitive.int,
        getValue("y").jsonPrimitive.int,
        getValue("width").jsonPrimitive.int,
        getValue("height").jsonPrimitive.int,
    )

    private fun JsonObject.id() = getValue("id").jsonPrimitive.int

    private fun JsonObject.listName(): String? = this["properties"]?.jsonArray?.map { it.jsonObject }
        ?.firstOrNull { it["name"]?.jsonPrimitive?.content == "list_name" }?.get("value")?.jsonPrimitive?.content
}
