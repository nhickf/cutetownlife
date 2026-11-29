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
import kotlinx.serialization.json.boolean
import kotlinx.serialization.json.int
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive

class AtlasBuilderTest {
    private fun tempDir(prefix: String) = Files.createTempDirectory(prefix).toFile()

    @Test
    fun the_same_inputs_give_identical_files() {
        val inputs = Fixtures.inputs()
        val a = tempDir("atlas-a")
        val b = tempDir("atlas-b")
        val shaA = Fixtures.build(inputs, a)
        val shaB = Fixtures.build(inputs, b)
        assertEquals(
            setOf(
                "atlas.png",
                "atlas.json",
                "farm-terrain.png",
                "farm-terrain-wet.png",
                "interior.png",
                "manifest.json",
            ),
            shaA.keys,
        )
        assertEquals(shaA, shaB)
        for (name in shaA.keys) assertContentEquals(File(a, name).readBytes(), File(b, name).readBytes(), name)
        for (name in shaA.keys) assertEquals(shaA.getValue(name), sha256(File(a, name).readBytes()), name)
    }

    @Test
    fun every_input_sprite_is_in_the_atlas_at_its_size_without_overlap() {
        val out = tempDir("atlas-names")
        val inputs = Fixtures.inputs()
        Fixtures.build(inputs, out)
        val atlas = Json.parseToJsonElement(File(out, "atlas.json").readText()).jsonObject
        assertEquals(1, atlas.getValue("version").jsonPrimitive.int)
        val placed = atlas.getValue("sprites").jsonObject
        val image = readPng(File(out, "atlas.png"))
        assertTrue(image.width <= 2048 && image.height <= 2048, "${image.width} x ${image.height}")
        assertEquals(0, image.width and (image.width - 1), "width ${image.width} is a power of two")
        assertEquals(0, image.height and (image.height - 1), "height ${image.height} is a power of two")

        val lists = Fixtures.packLists + Fixtures.ourArtJson + File(Fixtures.atlasDocs, "our-art-v3.json")
        for (list in lists) {
            for ((name, v) in Fixtures.sprites(list)) {
                val src = v.jsonObject
                val dst = placed[name]?.jsonObject ?: error("$name (${list.name}) is not in atlas.json")
                assertEquals(src.getValue("w").jsonPrimitive.int, dst.getValue("w").jsonPrimitive.int, name)
                assertEquals(src.getValue("h").jsonPrimitive.int, dst.getValue("h").jsonPrimitive.int, name)
                for (key in listOf("frames", "frameMs")) {
                    assertEquals(src[key]?.jsonPrimitive?.int, dst[key]?.jsonPrimitive?.int, "$name $key")
                }
                assertEquals(src["tileable"]?.jsonPrimitive?.boolean, dst["tileable"]?.jsonPrimitive?.boolean, name)
            }
        }

        val rects = placed.mapValues { (_, v) ->
            val o = v.jsonObject
            Rect(
                o.getValue("x").jsonPrimitive.int,
                o.getValue("y").jsonPrimitive.int,
                o.getValue("w").jsonPrimitive.int,
                o.getValue("h").jsonPrimitive.int,
            )
        }
        val list = rects.entries.toList()
        for (i in list.indices) {
            val r = list[i].value
            assertTrue(r.x >= 0 && r.y >= 0 && r.x + r.w <= image.width && r.y + r.h <= image.height, list[i].key)
            for (j in i + 1 until list.size) {
                assertFalse(r.overlaps(list[j].value), "${list[i].key} overlaps ${list[j].key}")
            }
        }

        // The pixels came across: our art's sprites match the sheet they were cut from.
        val ourArt = readPng(inputs.ourArtPng)
        for ((name, v) in Fixtures.sprites(Fixtures.ourArtJson)) {
            val src = v.jsonObject
            val r = rects.getValue(name)
            val sx = src.getValue("x").jsonPrimitive.int
            val sy = src.getValue("y").jsonPrimitive.int
            for (y in 0 until r.h) {
                for (x in 0 until r.w) {
                    assertEquals(
                        ourArt[sx + x, sy + y],
                        image[r.x + x, r.y + y],
                        name,
                    )
                }
            }
        }
    }

    @Test
    fun the_wet_terrain_follows_the_recipe() {
        val out = tempDir("atlas-wet")
        Fixtures.build(Fixtures.inputs(), out)
        val dry = readPng(File(out, "farm-terrain.png"))
        val wet = readPng(File(out, "farm-terrain-wet.png"))
        assertEquals(dry.width, wet.width)
        assertEquals(dry.height, wet.height)
        // Dirt (200, 120, 80) x 0.86, +6 blue; grass (100, 180, 90) x 0.95.
        assertEquals(argb(255, 172, 103, 74), wet[1, 1])
        assertEquals(argb(255, 95, 171, 85), wet[2, 1])
        // On the sheen diagonal ((x * 3 + y * 5) % 53 == 0) wet dirt glints: +40, +40, +55.
        assertEquals(argb(255, 212, 143, 129), wet[0, 0])
        // Transparent pixels and anything outside the 13 x 18 tile terrain block stay as they were.
        assertEquals(dry[0, 2], wet[0, 2])
        assertEquals(dry[220, 1], wet[220, 1])
        assertEquals(dry[10, 300], wet[10, 300])
    }

    @Test
    fun the_manifest_lists_each_file_and_the_inputs() {
        val out = tempDir("atlas-manifest")
        val shas = Fixtures.build(Fixtures.inputs(), out)
        val manifest = Json.parseToJsonElement(File(out, "manifest.json").readText()).jsonObject
        val files = manifest.getValue("files").jsonObject
        assertEquals(shas.keys - "manifest.json", files.keys)
        for ((name, entry) in files) {
            assertEquals(shas.getValue(name), entry.jsonObject.getValue("sha256").jsonPrimitive.content, name)
            assertEquals(File(out, name).length().toInt(), entry.jsonObject.getValue("size").jsonPrimitive.int, name)
        }
        val inputs = manifest.getValue("inputs").jsonObject
        assertEquals(1, inputs.getValue("sprites.json").jsonObject.getValue("version").jsonPrimitive.int)
        assertTrue(
            "our-art-v5.json" in inputs && "interior-v1.json" in inputs && "our-art" in inputs,
            inputs.keys.toString(),
        )
    }

    @Test
    fun a_missing_pack_file_or_a_rect_off_its_image_fails_clearly() {
        val inputs = Fixtures.inputs()
        File(inputs.packs, "farm/Buildings/buildings.png").delete()
        val e = assertFailsWith<AtlasException> { Fixtures.build(inputs, tempDir("atlas-missing")) }
        assertTrue("farm/Buildings/buildings.png" in e.message.orEmpty(), e.message)

        val small = Fixtures.inputs()
        small.ourArtPng.writeBytes(encodePng(Pixels(4, 4)))
        val off = assertFailsWith<AtlasException> { Fixtures.build(small, tempDir("atlas-off")) }
        assertTrue("outside its image" in off.message.orEmpty(), off.message)
    }

    @Test
    fun the_builder_refuses_to_write_into_the_repo() {
        val repo = tempDir("atlas-repo")
        File(repo, ".git").mkdirs()
        assertFailsWith<AtlasException> { AtlasBuilder.requireOutsideRepo(File(repo, "docs/atlas")) }
        AtlasBuilder.requireOutsideRepo(File(repo, "tools/atlas/build/v1"))
        AtlasBuilder.requireOutsideRepo(File(tempDir("atlas-elsewhere"), "v1"))
    }
}
