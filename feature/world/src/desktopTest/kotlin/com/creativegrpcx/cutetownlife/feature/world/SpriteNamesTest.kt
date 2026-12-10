package com.creativegrpcx.cutetownlife.feature.world

import com.creativegrpcx.cutetownlife.core.model.FurnitureKind
import java.io.File
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive

/**
 * CTL-873: the playtest showed coloured boxes on the ground (the stall, the coop, the jobs board…): sprite names the
 * world drew that no atlas list had, so the atlas never got them and the renderer drew its placeholder. Every name the
 * world or a map asks for must be in the lists the Build atlas workflow builds from (docs/design/atlas: sprites.json,
 * interior-v1.json and the highest our-art-vN.json), so a new one can't slip in again:
 * - every map's `sprite`, `upgraded_sprite` and `upgraded_sprite_2` property (docs/design/maps/\*.tmj);
 * - every sprite-like string literal (`"Prefix/name"`) in the code that draws the world (feature:world, core:render,
 *   core:model's furniture); character layer ids (`body/5`, `hair/wavy-0`…) are characters-v1.json's, not sprites;
 * - the furniture's sprites and the house ladder's.
 * Names built at run time are checked where they are made (the crops' stages: tools/atlas CropStagesTest).
 */
class SpriteNamesTest {
    private val root = repoRoot()
    private val atlasDocs = File(root, "docs/design/atlas")

    /** The highest our-art list, as the Build atlas workflow picks it. */
    private val ourArt: File = atlasDocs
        .listFiles { f -> OUR_ART.matches(f.name) }!!
        .maxBy { OUR_ART.find(it.name)!!.groupValues[1].toInt() }

    private val listed: Set<String> = listOf(
        File(atlasDocs, "sprites.json"),
        File(atlasDocs, "interior-v1.json"),
        ourArt,
    )
        .flatMap { it.json().getValue("sprites").jsonObject.keys }
        .toSet()

    private fun repoRoot(): File {
        System.getProperty("repoRoot")?.let { return File(it) }
        var dir: File? = File("").absoluteFile
        while (dir != null && !File(dir, "docs/plan").exists()) dir = dir.parentFile
        return dir ?: File("").absoluteFile
    }

    private fun File.json(): JsonObject = Json.parseToJsonElement(readText()).jsonObject

    /** Each map's sprite names, with where they're asked for ("village-v1: Your stall"). */
    private fun mapSprites(): Map<String, List<String>> {
        val asked = mutableMapOf<String, MutableList<String>>()
        File(root, "docs/design/maps").listFiles { f -> f.extension == "tmj" }!!.sortedBy { it.name }.forEach { file ->
            // TiledMap keeps `sprite` only as the drawn name; the house's upgrade steps are properties, so read raw.
            val map = file.json()
            fun walk(o: Any?) {
                when (o) {
                    is JsonObject -> {
                        val props = (o["properties"] as? JsonArray).orEmpty()
                            .map { it.jsonObject }
                            .associate {
                                it.getValue("name").jsonPrimitive.content to
                                    it["value"]?.jsonPrimitive?.content
                            }
                        for (key in SPRITE_PROPS) {
                            props[key]?.let { name ->
                                val where = o["name"]?.jsonPrimitive?.content.orEmpty()
                                asked.getOrPut(name) { mutableListOf() } += "${file.nameWithoutExtension}: $where"
                            }
                        }
                        o.values.forEach { walk(it) }
                    }

                    is JsonArray -> o.forEach { walk(it) }

                    else -> Unit
                }
            }
            walk(map)
        }
        return asked
    }

    /** The sprite-like string literals in the code that draws the world, with the file each is in. */
    private fun codeSprites(): Map<String, List<String>> {
        val asked = mutableMapOf<String, MutableList<String>>()
        CODE_DIRS.map { File(root, it) }.forEach { dir ->
            dir.walkTopDown().filter { it.extension == "kt" }.forEach { file ->
                LITERAL.findAll(file.readText()).map { it.groupValues[1] }
                    .filterNot { name -> NOT_SPRITES.any { name.startsWith(it) } }
                    .forEach { asked.getOrPut(it) { mutableListOf() } += file.name }
            }
        }
        return asked
    }

    @Test
    fun theListsAreRead() {
        // CTL-977c: the unused our-art rows are gone (247 names then: sprites.json, interior-v1.json and the FX).
        assertTrue(listed.size > 200, "sprites listed: ${listed.size}")
        // CTL-977c: the our-art list holds only the effects now.
        assertTrue("house/player" in listed && "FX/Splash" in listed, "pack and our-art names are both read")
    }

    @Test
    fun everyMapSpriteIsInTheAtlasLists() {
        val asked = mapSprites()
        assertTrue("prop/stall" in asked && "Deco/Bunting" in asked, "the maps' sprites are read: ${asked.keys}")
        val missing = asked.filterKeys { it !in listed }
        assertEquals(emptyMap(), missing, "map sprites no atlas list has (they'd draw as coloured boxes)")
    }

    @Test
    fun everySpriteTheCodeNamesIsInTheAtlasLists() {
        val asked = codeSprites()
        assertTrue("quarry/rock" in asked && "FX/Splash" in asked, "the code's sprite names are read: ${asked.keys}")
        val missing = asked.filterKeys { it !in listed }
        assertEquals(emptyMap(), missing, "sprite names in the code no atlas list has (they'd draw as coloured boxes)")
    }

    @Test
    fun theFurnitureAndTheHouseLadderAreListed() {
        val names = FurnitureKind.entries.map { it.sprite } + HOUSE_SPRITE_WIDTHS.keys +
            listOf(ROCK_SPRITE, TILLED_SOIL, LEAF, SPLASH, PUDDLE, RIPPLE, BAIT_ICON) +
            FxLayer.entries.map { it.sprite } + CalendarMark.entries.map { it.sprite }
        assertEquals(emptyList(), names.filter { it !in listed }, "named sprites no atlas list has")
    }

    private companion object {
        val OUR_ART = Regex("""^our-art-v(\d+)\.json$""")
        val SPRITE_PROPS = listOf("sprite", "upgraded_sprite", "upgraded_sprite_2")

        /** A whole string literal that looks like a sprite name: `"Prefix/name"`, no template, no spaced slash. */
        val LITERAL = Regex(""""([A-Za-z][A-Za-z0-9_-]*/[A-Za-z0-9 _/-]*[A-Za-z0-9])"""")

        /** Literals of that shape that aren't sprite names: character layer ids (characters-v1.json), resources. */
        val NOT_SPRITES = listOf("body/", "eyes/", "clothes/", "hair/", "acc/", "files/")

        val CODE_DIRS = listOf(
            "feature/world/src/commonMain",
            "core/render/src/commonMain",
            "core/model/src/commonMain/kotlin/com/creativegrpcx/cutetownlife/core/model/FurnitureKind.kt",
        )
    }
}
