package com.creativegrpcx.cutetownlife.feature.world

import com.creativegrpcx.cutetownlife.core.model.FixSpots
import com.creativegrpcx.cutetownlife.core.sim.FishingSpot
import java.io.File
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive

/**
 * CTL-909: the studio's Tiled project (docs/design/maps/cutetownlife.tiled-project) lists every object type the code
 * reads, so Nhick can place any game object from a class instead of typing properties:
 * - every `use` the context button knows (Reach.kt's verbOf, read from the source) is an object class and a `Use`
 *   enum value;
 * - every object property the world and the renderer read (`properties["…"]`, the house ladder's keys) is a member of
 *   some object class;
 * - every committed map's object types are classes, their properties members of their class (or `sprite`'s), their
 *   `use`, `shop`, `festival`, `at` and `spot` values in the enums;
 * - the enums match the code: Shop = Counter, FishSpot = FishingSpot, FixSpot = FixSpots.
 */
class StudioProjectTest {
    private val root = repoRoot()
    private val project = File(root, "docs/design/maps/cutetownlife.tiled-project").json()
    private val types = project.getValue("propertyTypes").jsonArray.map { it.jsonObject }

    private val classes: Map<String, Set<String>> = types
        .filter { it.text("type") == "class" && "object" in it.getValue("useAs").jsonArray.map { u -> u.text() } }
        .associate { c -> c.text("name") to c.getValue("members").jsonArray.map { it.jsonObject.text("name") }.toSet() }

    private val enums: Map<String, List<String>> = types.filter { it.text("type") == "enum" }
        .associate { e -> e.text("name") to e.getValue("values").jsonArray.map { it.text() }.filter { it != UNSET } }

    private val members: Set<String> = classes.values.flatten().toSet()

    @Test
    fun every_use_the_code_reads_is_a_class_and_a_use_value() {
        val uses = usesInVerbOf()
        assertTrue(uses.size >= 20, "read only $uses from verbOf")
        assertEquals(emptyList(), uses.filter { it !in classes }, "uses without an object class")
        assertEquals(emptyList(), uses.filter { it !in enums.getValue("Use") }, "uses missing from the Use enum")
        // The kinds the other files test for, by their constants (they must be in verbOf too).
        val named = listOf(
            PLOT, FISH, TRAPS, FIX, SHOP, STALL, STOP, ROCK, CART, CHIEF_DESK, CAVE, BLACKSMITH, JUNKSHOP, FUND, JOBS,
            MARKET_BOARD, CONTEST, FOOD_CART, COOP, PEN,
        )
        assertEquals(emptyList(), named.filter { it !in classes }, "named uses without an object class")
    }

    @Test
    fun every_property_the_code_reads_is_a_class_member() {
        val read = propertiesInCode()
        assertTrue(read.size >= 10, "read only $read from the code")
        // Villagers and neighbours are interactables the world makes at run time (their id property), not map objects.
        val runtime = setOf("use", "name", VILLAGER_PROPERTY, NEIGHBOUR_PROPERTY)
        assertEquals(emptyList(), (read - runtime).filter { it !in members }, "properties no class has")
    }

    @Test
    fun every_map_object_fits_the_project() {
        val problems = mutableListOf<String>()
        val enumOf = mapOf("use" to "Use", "shop" to "Shop", "festival" to "Festival", "at" to "ContestAt")
        File(root, "docs/design/maps").listFiles { f -> f.extension == "tmj" }!!.sortedBy { it.name }.forEach { file ->
            val layers = file.json().getValue("layers").jsonArray.map { it.jsonObject }
            for (layer in layers.filter { it.text("type") == "objectgroup" }) {
                for (o in layer.getValue("objects").jsonArray.map { it.jsonObject }) {
                    val where = "${file.nameWithoutExtension}/${layer.text("name")}: ${o.text("name")}"
                    val type = o.text("type")
                    if (type.isNotEmpty() && type !in classes) problems += "$where: type $type is no class"
                    val props = (o["properties"] as? JsonArray).orEmpty().map { it.jsonObject }
                        .associate { it.text("name") to it.getValue("value").jsonPrimitive.content }
                    val allowed = classes[type].orEmpty() + classes.getValue("sprite") + "use"
                    for ((name, value) in props) {
                        if (name !in allowed) problems += "$where: $name is no member of $type"
                        enumOf[name]?.let { e ->
                            if (value !in
                                enums.getValue(e)
                            ) {
                                problems += "$where: $name $value not in $e"
                            }
                        }
                    }
                    val use = props["use"] ?: type
                    val spot = props["spot"]
                    if (use == FISH &&
                        spot !in enums.getValue("FishSpot")
                    ) {
                        problems += "$where: spot $spot not in FishSpot"
                    }
                    if (use == FIX &&
                        spot !in enums.getValue("FixSpot")
                    ) {
                        problems += "$where: spot $spot not in FixSpot"
                    }
                }
            }
        }
        assertEquals(emptyList(), problems)
    }

    @Test
    fun the_enums_match_the_code() {
        assertEquals(Counter.entries.map { it.name }, enums.getValue("Shop"))
        assertEquals(FishingSpot.entries.map { it.name }, enums.getValue("FishSpot"))
        assertEquals(FixSpots.ALL.map { it.id }, enums.getValue("FixSpot"))
    }

    @Test
    fun the_tall_layer_class_and_the_other_layers_kinds_are_there() {
        val layerClasses = types.filter { it.text("type") == "class" }
            .filter { "layer" in it.getValue("useAs").jsonArray.map { u -> u.text() } }
            .map { it.text("name") }
        assertEquals(listOf("tall"), layerClasses)
        for (kind in listOf("sprite", "door", "blocked", "spawn", "place", "bridge", "pier")) {
            assertTrue(kind in classes, "no class $kind")
        }
        assertTrue("target_map" in classes.getValue("door") && "target_spawn" in classes.getValue("door"))
    }

    /** The `use` kinds Reach.kt's verbOf maps to a verb, constants resolved; villagers and neighbours aren't map objects. */
    private fun usesInVerbOf(): List<String> {
        val sources = File(root, "feature/world/src/commonMain").walkTopDown().filter { it.extension == "kt" }.toList()
        val constants = sources.flatMap { CONST.findAll(it.readText()).toList() }
            .associate { it.groupValues[1] to it.groupValues[2] }
        val reach = sources.single { it.name == "Reach.kt" }.readText()
        val body = reach.substringAfter("private fun verbOf(kind: String): Verb = when (kind) {").substringBefore("\n}")
        return body.lines()
            .mapNotNull { BRANCH.find(it)?.groupValues?.get(1) }
            .flatMap { it.split(",") }
            .map { it.trim() }
            .filter { it.isNotEmpty() && it != "else" }
            .map { token -> if (token.startsWith("\"")) token.trim('"') else constants.getValue(token) }
            .filter { it !in setOf(VILLAGER, NEIGHBOUR) }
    }

    /** Object property names the world and the renderer read. */
    private fun propertiesInCode(): Set<String> {
        val dirs = listOf("feature/world/src/commonMain", "core/render/src/commonMain")
        val texts = dirs.flatMap { File(root, it).walkTopDown().filter { f -> f.extension == "kt" }.toList() }
            .map { it.readText() }
        val constants = texts.flatMap {
            CONST.findAll(it).toList()
        }.associate { it.groupValues[1] to it.groupValues[2] }
        return texts.flatMap { text ->
            PROPERTY_READ.findAll(text).map { m ->
                val key = m.groupValues[1]
                if (key.startsWith("\"")) key.trim('"') else constants[key] ?: key
            } + UPGRADED.findAll(text).map { it.groupValues[1] }
        }.toSet()
    }

    private fun repoRoot(): File {
        System.getProperty("repoRoot")?.let { return File(it) }
        var dir: File? = File("").absoluteFile
        while (dir != null && !File(dir, "docs/plan").exists()) dir = dir.parentFile
        return dir ?: File("").absoluteFile
    }

    private fun File.json(): JsonObject = Json.parseToJsonElement(readText()).jsonObject

    private fun JsonObject.text(key: String): String = this[key]?.jsonPrimitive?.content.orEmpty()

    private fun kotlinx.serialization.json.JsonElement.text(): String = jsonPrimitive.content

    private companion object {
        const val UNSET = "unset"
        val CONST = Regex("""(?:internal |private )?const val ([A-Z_]+) = "([^"]*)"""")
        val BRANCH = Regex("""^\s+([A-Z_", a-z-]+?) -> Verb\.""")
        val PROPERTY_READ = Regex("""(?:properties|props)(?:\[|\.get\(|\.getValue\()("[a-z_0-9]+"|[A-Z_]+)[\])]""")
        val UPGRADED = Regex(""""(upgraded_[a-z_0-9]+)"""")
    }
}
