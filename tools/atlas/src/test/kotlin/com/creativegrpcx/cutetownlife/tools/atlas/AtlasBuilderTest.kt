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
import kotlinx.serialization.json.jsonArray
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

        val sources = Fixtures.packSources() + Inputs.ourArtSprites(Fixtures.ourArtJson).second
        for (src in sources) {
            val name = src.name
            val dst = placed[name]?.jsonObject ?: error("$name is not in atlas.json")
            assertEquals(src.w, dst.getValue("w").jsonPrimitive.int, name)
            assertEquals(src.h, dst.getValue("h").jsonPrimitive.int, name)
            assertEquals(src.frames, dst["frames"]?.jsonPrimitive?.int, "$name frames")
            assertEquals(src.frameMs, dst["frameMs"]?.jsonPrimitive?.int, "$name frameMs")
            assertEquals(src.tileable, dst["tileable"]?.jsonPrimitive?.boolean, name)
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
    fun a_layers_walk_is_cut_into_its_frames_in_four_directions() {
        val out = tempDir("atlas-walk")
        val inputs = Fixtures.inputs()
        Fixtures.build(inputs, out)
        val atlas = Json.parseToJsonElement(File(out, "atlas.json").readText()).jsonObject
        val placed = atlas.getValue("sprites").jsonObject
        val image = readPng(File(out, "atlas.png"))
        // A plain layer, the beard in colour 7: column 7 of its sheet, the walk's rows at y 0 (down, up, right, left).
        val sheet = readPng(File(inputs.packs, "people/acc/beard.png"))
        listOf("down", "up", "right", "left").forEachIndexed { row, direction ->
            val name = "char/acc/beard-7/walk-$direction"
            val o = placed[name]?.jsonObject ?: error("$name is not in atlas.json")
            assertEquals(8, o.getValue("frames").jsonPrimitive.int, name)
            assertEquals(100, o.getValue("frameMs").jsonPrimitive.int, name)
            assertEquals(8 * 32, o.getValue("w").jsonPrimitive.int, name)
            assertEquals(32, o.getValue("h").jsonPrimitive.int, name)
            val ax = o.getValue("x").jsonPrimitive.int
            val ay = o.getValue("y").jsonPrimitive.int
            for (frame in 0 until 8) {
                for (y in 0 until 32) {
                    for (x in 0 until 32) {
                        assertEquals(
                            sheet[7 * 256 + frame * 32 + x, row * 32 + y],
                            image[ax + frame * 32 + x, ay + y],
                            "$name frame $frame at $x,$y",
                        )
                    }
                }
            }
        }
        // The tool actions too, each in four directions with the pack's timing (means of info.txt's).
        for ((animation, frames, ms) in listOf(
            Triple("pickup", 5, 130),
            Triple("water", 2, 450),
            Triple("hoe", 5, 190),
        )) {
            for (direction in listOf("down", "up", "right", "left")) {
                val o = placed.getValue("char/skin/body/$animation-$direction").jsonObject
                assertEquals(frames, o.getValue("frames").jsonPrimitive.int, animation)
                assertEquals(ms, o.getValue("frameMs").jsonPrimitive.int, animation)
            }
        }
        // The looks come across in order.
        val looks = atlas.getValue("looks").jsonObject
        assertEquals(
            listOf("body/5", "eyes/4", "clothes/pants-1", "clothes/basic-5", "clothes/shoes-3", "hair/wavy-0"),
            looks.getValue("player").jsonArray.map { it.jsonPrimitive.content },
        )
        assertTrue(listOf("pilar", "teddy", "carmen", "rudy", "mel").all { it in looks }, looks.keys.toString())
    }

    private fun hexColour(text: String): Int = text.toLong(16).toInt()

    @Test
    fun every_creator_colour_recoloured_from_its_style_equals_the_packs_column() {
        val out = tempDir("atlas-creator")
        val inputs = Fixtures.inputs()
        Fixtures.build(inputs, out)
        val atlas = Json.parseToJsonElement(File(out, "atlas.json").readText()).jsonObject
        val placed = atlas.getValue("sprites").jsonObject
        val layers = atlas.getValue("layers").jsonObject
        val image = readPng(File(out, "atlas.png"))
        val sheets = HashMap<String, Pixels>()
        var checked = 0
        for (style in Fixtures.creatorStyles()) {
            style.layers.forEachIndexed { c, layer ->
                val entry = layers[layer]?.jsonObject ?: error("$layer is not in atlas.json")
                assertEquals(style.sheet, entry.getValue("sheet").jsonPrimitive.content, layer)
                val palette = entry.getValue("palette").jsonArray.map { hexColour(it.jsonPrimitive.content) }
                val (file, columnX) = style.columns[c]
                val pack = sheets.getOrPut(file) { readPng(File(inputs.packs, "people/$file")) }
                // Every animation and direction: the style's sprite through the table is the pack's, pixel for pixel.
                for (s in style.sprites) {
                    val o = placed[s.name]?.jsonObject ?: error("${s.name} is not in atlas.json")
                    val ax = o.getValue("x").jsonPrimitive.int
                    val ay = o.getValue("y").jsonPrimitive.int
                    val cut = Pixels(s.w, s.h)
                    cut.blit(image, ax, ay, s.w, s.h, 0, 0)
                    val recoloured = Palettes.apply(cut, palette)
                    for (y in 0 until s.h) {
                        for (x in 0 until s.w) {
                            assertEquals(
                                Palettes.clear(pack[columnX + s.x + x, s.y + y]),
                                recoloured[x, y],
                                "$layer ${s.name} at $x,$y",
                            )
                        }
                    }
                }
                checked++
            }
        }
        assertEquals(8 + 14 + 15 * 14 + 11 * 10 + 3 * 10 + 10, checked)
    }

    @Test
    fun a_colour_that_doesnt_map_one_to_one_or_a_missing_column_fails_with_the_layer_named() {
        // One colour of the base becomes two in the target.
        val base = Pixels(2, 1, intArrayOf(argb(255, 1, 2, 3), argb(255, 1, 2, 3)))
        val target = Pixels(2, 1, intArrayOf(argb(255, 9, 9, 9), argb(255, 8, 8, 8)))
        val e = assertFailsWith<AtlasException> {
            Palettes.derive("hair/wavy-3", base, 0, target, 0, listOf(Rect(0, 0, 2, 1)))
        }
        assertTrue("hair/wavy-3" in e.message.orEmpty() && "one to one" in e.message.orEmpty(), e.message)

        // A sheet with a colour column fewer than the list says: the build names the missing colour's layer.
        val inputs = Fixtures.inputs()
        val wavy = File(inputs.packs, "people/hair/wavy.png")
        val full = readPng(wavy)
        val short = Pixels(13 * 256, full.height)
        short.blit(full, 0, 0, short.width, full.height, 0, 0)
        wavy.writeBytes(encodePng(short))
        val missing = assertFailsWith<AtlasException> { Fixtures.build(inputs, tempDir("atlas-short")) }
        assertTrue("hair/wavy-13" in missing.message.orEmpty(), missing.message)
    }

    @Test
    fun every_d106_option_resolves_to_sprites() {
        val out = tempDir("atlas-options")
        Fixtures.build(Fixtures.inputs(), out)
        val atlas = Json.parseToJsonElement(File(out, "atlas.json").readText()).jsonObject
        val placed = atlas.getValue("sprites").jsonObject
        val layers = atlas.getValue("layers").jsonObject
        val creator = atlas.getValue("creator").jsonObject
        // D-106: 8 skins, 14 eyes, 15 hair styles x 14 colours, 11 tops x 10 colours, bottoms and shoes x 10.
        val expected = mapOf(
            "skin" to (1 to 8),
            "eyes" to (1 to 14),
            "hair" to (15 to 14),
            "top" to (11 to 10),
            "bottom" to (3 to 10),
            "shoes" to (1 to 10),
        )
        assertEquals(expected.keys.toList(), creator.keys.toList())
        val animations = listOf("walk", "pickup", "water", "hoe")
        val directions = listOf("down", "up", "right", "left")
        for ((family, size) in expected) {
            val f = creator.getValue(family).jsonObject
            assertEquals(size.first, f.getValue("styles").jsonArray.size, family)
            assertEquals(size.second, f.getValue("colours").jsonPrimitive.int, family)
            val rows = f.getValue("layers").jsonArray
            assertEquals(size.first, rows.size, family)
            for (row in rows) {
                assertEquals(size.second, row.jsonArray.size, family)
                for (layer in row.jsonArray.map { it.jsonPrimitive.content }) {
                    val sheet = layers[layer]?.jsonObject?.getValue("sheet")?.jsonPrimitive?.content
                        ?: error("$layer has no sheet")
                    for (a in animations) {
                        for (d in directions) assertTrue("char/$sheet/$a-$d" in placed, "$layer: char/$sheet/$a-$d")
                    }
                }
            }
        }
        // The ids the saves and the named looks use.
        assertEquals(
            "body/5",
            creator.getValue("skin").jsonObject.getValue("layers").jsonArray[0].jsonArray[4].jsonPrimitive.content,
        )
        assertTrue(listOf("hair/wavy-0", "clothes/dress-8", "eyes/13", "clothes/shoes-9").all { it in layers })
        assertEquals(
            "Black",
            creator.getValue("hair").jsonObject.getValue("colourNames").jsonArray[0].jsonPrimitive.content,
        )
    }

    @Test
    fun the_real_character_list_names_the_childrens_looks() {
        // CTL-977c: feature:world draws your children from these four looks; the `child` group's are read too.
        val looks = Inputs.packSprites(File(Fixtures.atlasDocs, "characters-v1.json")).looks
        assertTrue(
            listOf("child-girl", "child-boy", "teen-girl", "teen-boy").all {
                it in looks
            },
            looks.keys.toString(),
        )
        assertTrue("bea" in looks && "jun" in looks, looks.keys.toString())
    }

    @Test
    fun a_look_in_both_groups_fails_clearly() {
        val list = File(tempDir("atlas-child-looks"), "characters-twice.json")
        val text = Fixtures.characterList.readText().trimEnd()
        list.writeText(
            text.dropLast(1).trimEnd() +
                ", \"child\": { \"cut\": 4, \"at\": 20, \"looks\": { \"player\": [\"body/5\"] } } }",
        )
        val e = assertFailsWith<AtlasException> { Inputs.packSprites(list) }
        assertTrue("player" in e.message.orEmpty(), e.message)
    }

    @Test
    fun a_look_with_a_layer_the_list_lacks_fails_clearly() {
        val list = File(tempDir("atlas-looks"), "characters-bad.json")
        list.writeText(
            Fixtures.characterList.readText().replace("\"hair/wavy-0\"]", "\"hair/mohawk-0\"]"),
        )
        val e = assertFailsWith<AtlasException> { Inputs.packSprites(list) }
        assertTrue("hair/mohawk-0" in e.message.orEmpty(), e.message)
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
            Fixtures.ourArtJson.name in inputs && "interior-v1.json" in inputs && "our-art" in inputs,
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
