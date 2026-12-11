package com.creativegrpcx.cutetownlife.tools.atlas

import java.io.File
import java.nio.file.Files
import kotlin.test.Test
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertTrue
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive

/** CTL-910: every pack sheet a map's tilesets name is copied whole beside the atlas. Sheets drawn by the test. */
class MapSheetsTest {
    private fun tempDir(prefix: String) = Files.createTempDirectory(prefix).toFile()

    /** A studio map: the farm terrain plus [images] as embedded tilesets on two tile layers. */
    private fun map(dir: File, name: String, vararg images: String) {
        val tilesets = (listOf("packs/farm/tiles/tiles.png") + images).mapIndexed { i, image ->
            """{"firstgid": ${1 + i * 100}, "name": "${image.removePrefix("packs/").removeSuffix(".png")}",
               "image": "$image", "imagewidth": 32, "imageheight": 32, "tilewidth": 16, "tileheight": 16,
               "columns": 2, "tilecount": 4}"""
        }
        dir.mkdirs()
        File(dir, "$name.tmj").writeText(
            """{"width": 2, "height": 1, "tilewidth": 16, "tileheight": 16, "tilesets": [${tilesets.joinToString()}],
               "layers": [{"type": "tilelayer", "name": "ground", "width": 2, "height": 1, "data": [1, 101]},
                          {"type": "tilelayer", "name": "decor", "width": 2, "height": 1, "data": [201, 0]}]}""",
        )
    }

    private fun sheet(packs: File, path: String, seed: Int): ByteArray {
        val bytes = encodePng(Fixtures.pattern(32, 32, seed))
        File(packs, path).apply { parentFile.mkdirs() }.writeBytes(bytes)
        return bytes
    }

    @Test
    fun a_map_using_two_pack_sheets_gets_exactly_those_sheets_copied() {
        val inputs = Fixtures.inputs()
        val grass = sheet(inputs.packs, "nature/tiles/grass.png", 1)
        val fences = sheet(inputs.packs, "town/full/fences and walls.png", 2)
        sheet(inputs.packs, "nature/tiles/unused.png", 3)
        val maps = tempDir("maps")
        map(maps, "village", "packs/nature/tiles/grass.png", "packs/town/full/fences and walls.png")
        map(maps, "beach", "packs/nature/tiles/grass.png")
        val out = tempDir("atlas-out")
        val shas = Fixtures.build(inputs, out, maps)

        val copied = out.listFiles()!!.map { it.name }.filter { it.startsWith("sheet-") }.sorted()
        assertEquals(listOf("sheet-nature-tiles-grass.png", "sheet-town-full-fences_and_walls.png"), copied)
        assertContentEquals(grass, File(out, "sheet-nature-tiles-grass.png").readBytes())
        assertContentEquals(fences, File(out, "sheet-town-full-fences_and_walls.png").readBytes())
        assertTrue("sheet-nature-tiles-grass.png" in shas, "the manifest lists the copied sheets")

        val sheets = Json.parseToJsonElement(File(out, AtlasBuilder.ATLAS_JSON).readText()).jsonObject
            .getValue("sheets").jsonObject
        assertEquals(
            mapOf(
                "packs/farm/tiles/tiles.png" to "farm-terrain.png",
                "packs/nature/tiles/grass.png" to "sheet-nature-tiles-grass.png",
                "packs/town/full/fences and walls.png" to "sheet-town-full-fences_and_walls.png",
                "packs/town/interior/interior.png" to "interior.png",
            ),
            sheets.mapValues { it.value.jsonObject.getValue("file").jsonPrimitive.content },
        )
        assertEquals(
            "farm-terrain-wet.png",
            sheets.getValue("packs/farm/tiles/tiles.png").jsonObject.getValue("wet").jsonPrimitive.content,
        )
        assertFalse(File(out, "sheet-nature-tiles-unused.png").exists(), "a sheet no map uses stays out")
    }

    @Test
    fun missing_sheets_fail_the_build_with_every_one_listed() {
        val inputs = Fixtures.inputs()
        val maps = tempDir("maps")
        map(maps, "village", "packs/nature/tiles/grass.png", "packs/winter/snow.png")
        map(maps, "beach", "packs/nature/tiles/grass.png")
        val e = assertFailsWith<AtlasException> { Fixtures.build(inputs, tempDir("atlas-out"), maps) }
        val message = e.message.orEmpty()
        assertTrue("packs/nature/tiles/grass.png (beach, village)" in message, message)
        assertTrue("packs/winter/snow.png (village)" in message, message)
    }

    @Test
    fun the_repos_maps_use_the_farm_terrain_the_studio_sheets_and_the_interior() {
        assertEquals(
            mapOf(
                "packs/farm/Buildings/buildings.png" to listOf("village-v1"),
                "packs/farm/tiles/tiles.png" to listOf("village-v1"),
                "packs/fishing/Buildings/buildings_all.png" to listOf("village-v1"),
                "packs/fishing/Tiles/GM2 autotiles/cliff.png" to listOf("village-v1"),
                "packs/fishing/Tiles/GM2 autotiles/grass_sand.png" to listOf("village-v1"),
                "packs/fishing/Tiles/GM2 autotiles/grass_transparent.png" to listOf("village-v1"),
                "packs/fishing/Tiles/GM2 autotiles/sand water.png" to listOf("village-v1"),
                "packs/fishing/Tiles/GM2 autotiles/sand_transparent.png" to listOf("village-v1"),
                "packs/fishing/Tiles/tiles_all.png" to listOf("village-v1"),
                "packs/nature/global.png" to listOf("village-v1"),
                "packs/summer/100-summer-things-global.png" to listOf("village-v1"),
                "packs/town/tiles/tiles.png" to listOf("village-v1"),
                "packs/town/interior/interior.png" to
                    listOf(
                        "cooperative",
                        "eatery",
                        "hardware-store",
                        "house-1",
                        "house-2",
                        "house-3",
                        "market",
                        "village-hall",
                    ),
            ),
            MapSheets.used(File(Fixtures.repoRoot, "docs/design/maps")),
        )
    }

    @Test
    fun names_and_paths() {
        assertEquals("nature" to "tiles/grass.png", MapSheets.packPath("packs/nature/tiles/grass.png"))
        assertEquals("sheet-summer-100_things-a_b.png", MapSheets.fileName("packs/summer/100 things/a b.png"))
        assertFailsWith<AtlasException> { MapSheets.packPath("packs/nature") }
        assertFailsWith<AtlasException> { MapSheets.packPath("packs/nature/../../secret.png") }
        val maps = tempDir("maps")
        File(maps, "x.tmj").writeText("""{"tilesets": [{"firstgid": 1, "source": "grass.tsj"}]}""")
        assertFailsWith<AtlasException> { MapSheets.used(maps) }
    }
}
