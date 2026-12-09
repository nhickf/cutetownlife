package com.creativegrpcx.cutetownlife.feature.world

import com.creativegrpcx.cutetownlife.core.sim.FIND_PLACES
import java.io.File
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive

/**
 * CTL-911: docs/design/maps/needs.json and NEEDS.md are generated from [MapNeeds] (the code). This test fails when
 * they differ from the code, and (with `-PwriteNeeds=true`) rewrites them. It also holds today's maps to the list:
 * every need is met by exactly one object (or at least one when it says `many`).
 */
class MapNeedsTest {
    private val maps = File(designRepoRoot(), "docs/design/maps")

    @Test
    fun `needs files match the code`() {
        val files = mapOf(
            File(maps, "needs.json") to MapNeeds.json(),
            File(maps, "NEEDS.md") to MapNeeds.markdown(),
        )
        if (System.getProperty("writeNeeds") == "true") {
            files.forEach { (file, text) -> file.writeText(text) }
            return
        }
        files.forEach { (file, text) ->
            assertTrue(file.exists() && file.readText() == text, regenerate(file))
        }
    }

    private fun regenerate(file: File) = "${file.name} is out of date with the code. Regenerate it: " +
        "./gradlew :feature:world:desktopTest --tests '*MapNeedsTest*' -PwriteNeeds=true"

    @Test
    fun `no need is listed twice in a map`() {
        MapNeeds.maps.forEach { m ->
            val keys = m.needs.map { Triple(it.layer, it.name to it.type, it.properties) }
            assertEquals(keys.distinct(), keys, "${m.map} lists a need twice")
        }
    }

    @Test
    fun `every FIND place is a village place need`() {
        // CTL-957: a lost thing's place must be on the village map, so a missing one fails here, not in the game.
        val village = MapNeeds.maps.first { it.map == "village-v1" }
        val places = village.needs.filter { it.layer == "places" }.mapNotNull { it.name }.toSet()
        FIND_PLACES.forEach { assertTrue(it in places, "FIND place $it is not a village need") }
    }

    @Test
    fun `every need is met by today's maps`() {
        val problems = mutableListOf<String>()
        MapNeeds.maps.forEach { m ->
            val root = Json.parseToJsonElement(File(maps, "${m.map}.tmj").readText()).jsonObject
            val layers = root.getValue("layers").jsonArray.map { it.jsonObject }
            m.needs.forEach { need ->
                val found = layers
                    .filter { it["name"]?.jsonPrimitive?.content == need.layer }
                    .flatMap { (it["objects"] as? JsonArray).orEmpty() }
                    .map { it.jsonObject }
                    .count { need.matches(it) }
                val ok = if (need.many) found >= 1 else found == 1
                if (!ok) problems += "${m.map}: ${need.layer} ${need.title} (${need.match}) found $found"
            }
        }
        assertTrue(problems.isEmpty(), problems.joinToString("\n"))
    }

    private fun MapNeeds.Need.matches(o: JsonObject): Boolean {
        if (name != null && o["name"]?.jsonPrimitive?.content != name) return false
        if (type != null && o["type"]?.jsonPrimitive?.content != type) return false
        val props = (o["properties"] as? JsonArray).orEmpty().map { it.jsonObject }
            .associate { it.getValue("name").jsonPrimitive.content to (it.getValue("value") as JsonPrimitive).content }
        return properties.all { (k, v) -> props[k] == v }
    }
}
