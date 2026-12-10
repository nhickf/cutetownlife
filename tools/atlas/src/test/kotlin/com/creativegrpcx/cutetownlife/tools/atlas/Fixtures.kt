package com.creativegrpcx.cutetownlife.tools.atlas

import java.io.File
import java.nio.file.Files
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.int
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive

/**
 * Test inputs drawn in the test, never pack files: for each image the repo's sprite lists name, a patterned PNG
 * just big enough for its rectangles, laid out like the unzipped packs.
 */
object Fixtures {
    private val OUR_ART = Regex("""^our-art-v(\d+)\.json$""")
    val repoRoot = File(System.getProperty("repoRoot") ?: "../..")
    val atlasDocs = File(repoRoot, "docs/design/atlas")
    val characterList = File(atlasDocs, "characters-v1.json")
    val packLists = listOf(File(atlasDocs, "sprites.json"), File(atlasDocs, "interior-v1.json"), characterList)

    /**
     * The highest our-art list, as the Build atlas workflow picks it: older lists still name sprites that moved to
     * the pack lists (CTL-977), which the builder refuses as names in two inputs.
     */
    val ourArtJson: File = atlasDocs.listFiles().orEmpty()
        .mapNotNull { f -> OUR_ART.matchEntire(f.name)?.let { it.groupValues[1].toInt() to f } }
        .maxBy { it.first }.second

    /** Wet recipe fixtures on the farm terrain sheet. */
    const val DIRT = 0xFFC87850.toInt() // (200, 120, 80)
    const val GRASS = 0xFF64B45A.toInt() // (100, 180, 90)

    class Inputs(val packs: File, val ourArtPng: File)

    fun inputs(root: File = Files.createTempDirectory("atlas-in").toFile()): Inputs {
        val packs = File(root, "packs")
        // Pack images: one per (pack, file), sized to fit every rectangle on it.
        val needs = LinkedHashMap<String, Pair<Int, Int>>()
        val styles = creatorStyles()
        val indexSprites = styles.flatMap { s -> s.sprites.map { it.name } }.toSet()
        for (s in packSources()) {
            if (s.name in indexSprites) continue
            val key = "${s.pack}/${s.file}"
            val (w, h) = needs[key] ?: (1 to 1)
            needs[key] = maxOf(w, s.x + s.w) to maxOf(h, s.y + s.h)
        }
        // The creator's sheets: every colour column, drawn in a few colours a column (see creatorPattern).
        val creatorNeeds = LinkedHashMap<String, Pair<Int, Int>>()
        for (style in styles) {
            for ((file, x) in style.columns) {
                val key = "${style.pack}/$file"
                val (w, h) = creatorNeeds[key] ?: (1 to 1)
                creatorNeeds[key] = maxOf(w, x + style.column) to maxOf(h, style.regions.maxOf { it.y + it.h })
            }
        }
        for ((key, size) in creatorNeeds) {
            needs.remove(key)
            write(File(packs, key), creatorPattern(size.first, size.second, key.hashCode()))
        }
        needs.putIfAbsent("town/${AtlasBuilder.INTERIOR_FILE}", 64 to 64)
        val terrainKey = "farm/${AtlasBuilder.FARM_TERRAIN_FILE}"
        val terrainNeed = needs.remove(terrainKey) ?: (1 to 1)
        for ((key, size) in needs) write(File(packs, key), pattern(size.first, size.second, key.hashCode()))

        // The farm terrain sheet is nested one folder deeper, as in the farm zip ("full version/").
        val terrain = pattern(maxOf(256, terrainNeed.first), maxOf(320, terrainNeed.second), 7)
        terrain[0, 0] = DIRT // on the sheen diagonal
        terrain[1, 1] = DIRT
        terrain[2, 1] = GRASS
        terrain[0, 2] = 0x00C87850 // transparent: unchanged
        terrain[220, 1] = DIRT // outside the terrain block: unchanged
        write(File(packs, "farm/full version/${AtlasBuilder.FARM_TERRAIN_FILE}"), terrain)

        var w = 1
        var h = 1
        for ((_, v) in sprites(ourArtJson)) {
            val o = v.jsonObject
            w = maxOf(w, o.num("x") + o.num("w"))
            h = maxOf(h, o.num("y") + o.num("h"))
        }
        val ourArt = File(root, "our-art.png")
        write(ourArt, pattern(w, h, 99))
        return Inputs(packs, ourArt)
    }

    fun build(inputs: Inputs, out: File, maps: File? = null): Map<String, String> = AtlasBuilder.build(
        version = 1,
        packs = inputs.packs,
        packSpriteLists = packLists,
        ourArtJson = ourArtJson,
        ourArtPng = inputs.ourArtPng,
        out = out,
        maps = maps,
    )

    fun sprites(file: File) = Json.parseToJsonElement(file.readText()).jsonObject.getValue("sprites").jsonObject

    /** Every pack sprite the repo's lists name, the character list expanded as the builder does. */
    fun packSources(): List<SpriteSource> =
        packLists.flatMap { com.creativegrpcx.cutetownlife.tools.atlas.Inputs.packSprites(it).sprites }

    /** The character list's creator styles (CTL-610), as the builder reads them. */
    fun creatorStyles(): List<CreatorStyle> =
        com.creativegrpcx.cutetownlife.tools.atlas.Inputs.packSprites(characterList).styles

    /**
     * A creator sheet: stripes of 5 colours and transparent gaps, each 256 px column in colours of its own; odd
     * columns merge two shades (as the pack's black hair does), and every third column is a shape apart (a gap
     * filled), so a table can't come from one column.
     */
    fun creatorPattern(w: Int, h: Int, seed: Int): Pixels {
        val p = Pixels(w, h)
        for (y in 0 until h) {
            for (x in 0 until w) {
                val column = x / 256
                var k = ((x % 256) / 5 + y / 7 + seed.mod(6)) % 6
                if (column % 2 == 1 && k == 4) k = 5
                if (k == 0 && column % 3 == 2 && y % 7 == 0) k = 1
                p[x, y] =
                    if (k ==
                        0
                    ) {
                        0
                    } else {
                        argb(255, (k * 40 + column * 13) and 0xFF, (column * 30 + k * 7) and 0xFF, k * k * 9)
                    }
            }
        }
        return p
    }

    /** Every pixel different from its neighbours, so a misplaced copy shows. */
    fun pattern(w: Int, h: Int, seed: Int): Pixels {
        val p = Pixels(w, h)
        for (y in 0 until h) {
            for (x in 0 until w) p[x, y] = argb(255, (x + seed) and 0xFF, (y * 3) and 0xFF, (x * 7 + y + seed) and 0xFF)
        }
        return p
    }

    private fun write(file: File, pixels: Pixels) {
        file.parentFile.mkdirs()
        file.writeBytes(encodePng(pixels))
    }

    private fun kotlinx.serialization.json.JsonObject.num(key: String) = getValue(key).jsonPrimitive.int
}
