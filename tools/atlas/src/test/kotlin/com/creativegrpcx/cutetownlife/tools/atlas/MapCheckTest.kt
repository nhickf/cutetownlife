package com.creativegrpcx.cutetownlife.tools.atlas

import java.io.File
import java.nio.file.Files
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/** CTL-911: the map check, on small fixture maps (6 x 5 tiles of 16 px) written as .tmj. */
class MapCheckTest {
    private fun tempDir() = Files.createTempDirectory("mapcheck").toFile()

    private fun props(p: Map<String, Any>) = p.entries.joinToString(",") { (k, v) ->
        val type = when (v) {
            is Boolean -> "bool"
            is Int -> "int"
            else -> "string"
        }
        val value = if (v is String) "\"$v\"" else "$v"
        """{"name":"$k","type":"$type","value":$value}"""
    }

    private fun obj(
        id: Int,
        name: String,
        x: Int,
        y: Int,
        w: Int = 0,
        h: Int = 0,
        type: String = "",
        p: Map<String, Any> = emptyMap(),
    ) = """{"id":$id,"name":"$name","type":"$type","x":$x,"y":$y,"width":$w,"height":$h,""" +
        """"properties":[${props(p)}]}"""

    private val tileset = """{"firstgid":1,"name":"t","image":"packs/farm/tiles/tiles.png","imagewidth":32,""" +
        """"imageheight":32,"tilewidth":16,"tileheight":16,"columns":2,"tilecount":4,""" +
        """"tiles":[{"id":3,"properties":[{"name":"blocked","type":"bool","value":true}]}]}"""

    private fun ground(water: Set<Int> = emptySet(), extra: Map<Int, Int> = emptyMap()) =
        (0 until 30).map { i -> extra[i] ?: if (i / 6 in water) 4 else 1 }

    private fun map(
        layers: Map<String, List<String>> = emptyMap(),
        gids: List<Int> = ground(),
        tilesets: String = tileset,
    ): String {
        val groups = layers.entries.joinToString(",") { (name, objects) ->
            """{"type":"objectgroup","name":"$name","objects":[${objects.joinToString(",")}]}"""
        }
        return """{"width":6,"height":5,"tilewidth":16,"tileheight":16,"tilesets":[$tilesets],"layers":[""" +
            """{"type":"tilelayer","name":"ground","width":6,"height":5,"data":$gids}""" +
            (if (groups.isEmpty()) "" else ",$groups") + "]}"
    }

    /** The village: entry spawn on tile 1,1, a door to the house on tile 4,3. */
    private fun village(
        extraObjects: List<String> = emptyList(),
        collision: List<String> = emptyList(),
        bridges: List<String> = emptyList(),
        gids: List<Int> = ground(),
        target: String = "door",
        tilesets: String = tileset,
    ) = map(
        mapOf(
            "spawns" to listOf(obj(1, "player-start", 24, 24), obj(2, "pilar", 40, 24)),
            "doors" to listOf(
                obj(
                    12,
                    "Market door",
                    64,
                    48,
                    16,
                    16,
                    p = mapOf("target_map" to "house", "target_spawn" to target),
                ),
            ),
            "objects" to extraObjects,
            "collision" to collision,
            "bridges" to bridges,
        ),
        gids,
        tilesets,
    )

    /** The house: spawn `door` on tile 1,2 and its door out on tile 1,4. */
    private fun house(collision: List<String> = emptyList()) = map(
        mapOf(
            "spawns" to listOf(obj(1, "door", 24, 40)),
            "doors" to listOf(
                obj(
                    2,
                    "Exit",
                    16,
                    64,
                    16,
                    16,
                    p = mapOf("target_map" to "village", "target_spawn" to "player-start"),
                ),
            ),
            "collision" to collision,
        ),
    )

    private fun check(village: String, house: String = house(), needs: String = """{"maps":[]}"""): MapReport {
        val dir = tempDir()
        File(dir, "village.tmj").writeText(village)
        File(dir, "house.tmj").writeText(house)
        return MapCheck.check(dir, needs)
    }

    private fun need(layer: String, name: String, many: Boolean = false) =
        """{"layer":"$layer","name":"$name","for":"Grandma Pilar's post","building":"Plaza","tiles":[1,1],""" +
            """"many":$many}"""

    private fun needs(vararg n: String) =
        """{"maps":[{"map":"village","kind":"village","needs":[${n.joinToString(",")}]}]}"""

    private fun MapReport.assertError(map: String, vararg words: String) {
        assertTrue(
            errors.any { e -> e.startsWith("$map:") && words.all { it in e } },
            "expected an error from $map with $words in $errors",
        )
    }

    @Test
    fun aCleanMapPasses() {
        val report = check(village())
        assertEquals(emptyList(), report.errors)
        assertEquals(2, report.mapsChecked)
    }

    @Test
    fun aMissingNeedIsAnError() {
        val report = check(village(), needs = needs(need("spawns", "ramon")))
        report.assertError("village", "missing spawns 'ramon'", "Grandma Pilar's post")
    }

    @Test
    fun aNeedFoundTwiceIsAnError() {
        val twin = map(mapOf("spawns" to listOf(obj(2, "pilar", 40, 24), obj(3, "pilar", 56, 24))))
        val report = check(twin, needs = needs(need("spawns", "pilar")))
        report.assertError("village", "2 times", "objects 2, 3")
    }

    @Test
    fun aManyNeedAllowsTwo() {
        val spawns = listOf(obj(1, "player-start", 24, 24), obj(2, "pilar", 40, 24), obj(3, "pilar", 56, 24))
        val twin = map(mapOf("spawns" to spawns))
        val report = check(twin, needs = needs(need("spawns", "pilar", many = true)))
        assertEquals(emptyList(), report.errors)
    }

    @Test
    fun aNeedMatchesPropertiesAndAMapMissingFromTheDirectoryIsAnError() {
        val tree = """{"layer":"objects","properties":{"use":"plot","plot":"0"},"for":"farm plot","many":false}"""
        val plot = obj(5, "Plot 0", 8, 56, 16, 16, p = mapOf("use" to "plot", "plot" to 0))
        val withPlot = village(extraObjects = listOf(plot))
        assertEquals(emptyList(), check(withPlot, needs = needs(tree)).errors)
        val gone = """{"maps":[{"map":"cave","kind":"interior","needs":[]}]}"""
        check(village(), needs = gone).assertError("cave", "doesn't exist")
    }

    @Test
    fun aDoorToAMissingSpawnIsAnError() {
        check(village(target = "nowhere"))
            .assertError("village", "door 'Market door' (object 12)", "no spawn 'nowhere'")
    }

    @Test
    fun aDoorWhoseTargetSpawnIsWalledInIsBlocked() {
        val wall = obj(1, "", 0, 48, 96, 16)
        check(village(), house(collision = listOf(wall)))
            .assertError("village", "door 'Market door'", "no walk reaches a door back out")
    }

    @Test
    fun aDoorTheEntrySpawnCantReachIsBlocked() {
        val wall = obj(1, "", 48, 0, 16, 80)
        check(village(collision = listOf(wall)))
            .assertError("village", "door 'Market door'", "blocked", "player-start")
    }

    @Test
    fun aBuildingSpriteWithoutCollisionIsAnError() {
        val shop = obj(7, "Shop", 0, 64, 16, 16, p = mapOf("sprite" to "building/shop"))
        check(village(extraObjects = listOf(shop))).assertError("village", "'Shop' (object 7)", "no collision")
        val wall = obj(8, "", 0, 64, 16, 16)
        assertEquals(emptyList(), check(village(extraObjects = listOf(shop), collision = listOf(wall))).errors)
    }

    @Test
    fun aPieceWithCollisionNeedsItsRectangle() {
        val piece = obj(9, "Tree", 0, 0, 16, 16, type = "piece", p = mapOf("collision" to true))
        check(village(extraObjects = listOf(piece))).assertError("village", "piece 'Tree' (object 9)", "piece=9")
        val rect = obj(10, "", 0, 0, 16, 16, p = mapOf("piece" to 9))
        assertEquals(emptyList(), check(village(extraObjects = listOf(piece), collision = listOf(rect))).errors)
    }

    @Test
    fun anObjectOffTheMapIsAnError() {
        // A game object (anything with `use`) must lie wholly on the map.
        val stall = obj(11, "Stall", 90, 0, 16, 16, p = mapOf("use" to "stall"))
        check(village(extraObjects = listOf(stall))).assertError("village", "'Stall' (object 11)", "off the map")
        // Art may hang over the edge (a tree's crown above the top row), but not lie wholly outside.
        val crown = obj(13, "Tree", 64, -8, 16, 24, p = mapOf("sprite" to "tree/pine"))
        assertEquals(emptyList(), check(village(extraObjects = listOf(crown))).errors)
        val lost = obj(14, "Tree", 120, 0, 16, 16, p = mapOf("sprite" to "tree/pine"))
        check(village(extraObjects = listOf(lost))).assertError("village", "'Tree' (object 14)", "off the map")
    }

    @Test
    fun aTileWhoseSheetIsNotListedIsAnError() {
        check(village(gids = ground(extra = mapOf(7 to 9))))
            .assertError("village", "sheet isn't listed", "gid 9", "1,1")
    }

    @Test
    fun anExternalTilesetIsAnError() {
        val external = """{"firstgid":1,"source":"terrain.tsx"}"""
        check(village(tilesets = "$tileset,$external")).assertError("village", "terrain.tsx", "external")
    }

    @Test
    fun aPlaceholderWarnsButIsNotAnError() {
        val stand = obj(77, "Bread stand", 8, 56, 16, 16, p = mapOf("placeholder" to true))
        val report = check(village(extraObjects = listOf(stand)))
        assertEquals(emptyList(), report.errors)
        assertTrue(report.warnings.any { it.startsWith("village:") && "'Bread stand' (object 77)" in it })
    }

    @Test
    fun aPlaceholderThatIsArtIsAnError() {
        // CTL-913: a tile object or a studio piece is art, never a placeholder.
        val tile = """{"id":78,"name":"Bread stand","type":"","gid":2,"x":8,"y":72,"width":16,"height":16,""" +
            """"properties":[${props(mapOf("placeholder" to true))}]}"""
        check(village(extraObjects = listOf(tile))).assertError("village", "'Bread stand' (object 78)", "is art")
        val piece = obj(79, "Stand", 8, 56, 16, 16, type = "piece", p = mapOf("placeholder" to true))
        check(village(extraObjects = listOf(piece))).assertError("village", "'Stand' (object 79)", "is art")
    }

    @Test
    fun aPlaceholderCollisionRectangleIsAnError() {
        val wall = obj(80, "", 8, 56, 16, 16, p = mapOf("placeholder" to true))
        check(village(collision = listOf(wall))).assertError("village", "object 80", "collision rectangle")
    }

    @Test
    fun aPlaceholderMustStandAtAFreeSpot() {
        val stall = obj(81, "Stall", 0, 56, 32, 16, p = mapOf("use" to "stall"))
        val stand = obj(82, "Bread stand", 8, 56, 16, 16, p = mapOf("placeholder" to true))
        check(village(extraObjects = listOf(stall, stand)))
            .assertError("village", "'Bread stand' (object 82)", "free spot", "'Stall' (object 81)")
        val wall = obj(83, "", 0, 56, 32, 16)
        check(village(extraObjects = listOf(stand), collision = listOf(wall)))
            .assertError("village", "'Bread stand' (object 82)", "free spot", "object 83 in collision")
        // A spawn point on another spawn's spot isn't free either.
        val spawn = obj(84, "celine", 24, 24, p = mapOf("placeholder" to true))
        val onStart = map(
            mapOf(
                "spawns" to listOf(obj(1, "player-start", 24, 24), spawn),
                "doors" to listOf(
                    obj(
                        12,
                        "Market door",
                        64,
                        48,
                        16,
                        16,
                        p = mapOf("target_map" to "house", "target_spawn" to "door"),
                    ),
                ),
            ),
        )
        check(onStart).assertError("village", "'celine' (object 84)", "free spot", "'player-start' (object 1)")
    }

    @Test
    fun aBlockedTileUnderABridgeIsWalkable() {
        // Row 2 is water; the door sits on row 3, so the only way across is the bridge on column 4.
        val water = ground(water = setOf(2))
        check(village(gids = water)).assertError("village", "door 'Market door'", "blocked")
        val bridge = obj(30, "Bridge", 64, 32, 16, 16, type = "bridge")
        assertEquals(emptyList(), check(village(gids = water, bridges = listOf(bridge))).errors)
    }

    @Test
    fun theRealMapsPass() {
        val root = File(System.getProperty("repoRoot") ?: ".")
        val maps = File(root, "docs/design/maps")
        val report = MapCheck.check(maps, File(maps, "needs.json"))
        report.warnings.forEach { println("warning: $it") }
        assertEquals(emptyList(), report.errors)
    }
}
