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
    val repoRoot = File(System.getProperty("repoRoot") ?: "../..")
    val atlasDocs = File(repoRoot, "docs/design/atlas")
    val characterList = File(atlasDocs, "characters-v1.json")
    val packLists = listOf(File(atlasDocs, "sprites.json"), File(atlasDocs, "interior-v1.json"), characterList)
    val ourArtJson = File(atlasDocs, "our-art-v5.json")

    /** Wet recipe fixtures on the farm terrain sheet. */
    const val DIRT = 0xFFC87850.toInt() // (200, 120, 80)
    const val GRASS = 0xFF64B45A.toInt() // (100, 180, 90)

    class Inputs(val packs: File, val ourArtPng: File)

    fun inputs(root: File = Files.createTempDirectory("atlas-in").toFile()): Inputs {
        val packs = File(root, "packs")
        // Pack images: one per (pack, file), sized to fit every rectangle on it.
        val needs = LinkedHashMap<String, Pair<Int, Int>>()
        for (s in packSources()) {
            val key = "${s.pack}/${s.file}"
            val (w, h) = needs[key] ?: (1 to 1)
            needs[key] = maxOf(w, s.x + s.w) to maxOf(h, s.y + s.h)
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

    fun build(inputs: Inputs, out: File): Map<String, String> = AtlasBuilder.build(
        version = 1,
        packs = inputs.packs,
        packSpriteLists = packLists,
        ourArtJson = ourArtJson,
        ourArtPng = inputs.ourArtPng,
        out = out,
    )

    fun sprites(file: File) = Json.parseToJsonElement(file.readText()).jsonObject.getValue("sprites").jsonObject

    /** Every pack sprite the repo's lists name, the character list expanded as the builder does. */
    fun packSources(): List<SpriteSource> =
        packLists.flatMap { com.creativegrpcx.cutetownlife.tools.atlas.Inputs.packSprites(it).sprites }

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
