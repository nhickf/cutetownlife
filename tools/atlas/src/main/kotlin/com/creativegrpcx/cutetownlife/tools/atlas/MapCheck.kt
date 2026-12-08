package com.creativegrpcx.cutetownlife.tools.atlas

import java.io.File
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive

/**
 * What the map check found (CTL-911). Every message starts with the map's id (its file name without `.tmj`) and says
 * plainly what is wrong and where. [errors] fail the check; [warnings] are for Nhick to read ([mapsChecked] counts
 * the `.tmj` files read).
 */
data class MapReport(val errors: List<String>, val warnings: List<String>, val mapsChecked: Int = 0)

/**
 * The map check (CTL-911): the maps the studio saves against what the game needs of them (`needs.json`, written from
 * the game's code) and against the game's own reading rules (core:render's TiledMap and CollisionGrid, mirrored here
 * in plain JVM code so this tool keeps no project dependencies).
 */
object MapCheck {
    private val json = Json { ignoreUnknownKeys = true }
    private const val GID_MASK = 0x0FFFFFFF
    private val ENTRY_SPAWNS = listOf("player-start", "door", "arrive")

    /** Checks every `.tmj` in [mapsDir] against the needs in the file [needs]. */
    fun check(mapsDir: File, needs: File): MapReport {
        if (!needs.isFile) throw AtlasException("${needs.path}: no such needs file")
        return check(mapsDir, needs.readText())
    }

    /** Checks every `.tmj` in [mapsDir] against [needsText] (the contents of `needs.json`). */
    fun check(mapsDir: File, needsText: String): MapReport = Run(mapsDir, needsText).run()

    private class Obj(
        val layer: String,
        val id: Int,
        val name: String,
        val type: String,
        val x: Int,
        val y: Int,
        val w: Int,
        val h: Int,
        val props: Map<String, String>,
        val gid: Int = 0,
    ) {
        val right get() = x + w
        val bottom get() = y + h

        fun intersects(rx: Int, ry: Int, rw: Int, rh: Int) = x < rx + rw && rx < right && y < ry + rh && ry < bottom

        fun intersects(o: Obj) = intersects(o.x, o.y, o.w, o.h)

        fun holds(px: Int, py: Int) = px in x until right && py in y until bottom

        /** True when this and [o] share any spot: rectangles that overlap, or a point inside (or on) the other. */
        fun touches(o: Obj): Boolean = when {
            w == 0 && h == 0 && o.w == 0 && o.h == 0 -> x == o.x && y == o.y
            w == 0 && h == 0 -> o.holds(x, y)
            o.w == 0 && o.h == 0 -> holds(o.x, o.y)
            else -> intersects(o)
        }

        fun label() = if (name.isEmpty()) "object $id" else "'$name' (object $id)"
    }

    private class Tileset(
        val firstGid: Int,
        val tileCount: Int,
        val source: String?,
        val image: String,
        val blocked: Set<Int>,
    )

    private class MapData(
        val id: String,
        val width: Int,
        val height: Int,
        val tw: Int,
        val th: Int,
        val tilesets: List<Tileset>,
        val tileLayers: List<Pair<String, IntArray>>,
        val objects: List<Obj>,
    ) {
        fun layer(name: String) = objects.filter { it.layer == name }

        val collision get() = layer("collision")
        val doors get() = layer("doors")
        val bridges get() = layer("bridges")

        fun spawn(name: String) = layer("spawns").firstOrNull { it.name == name }

        fun tileOf(o: Obj) = o.x.floorDiv(tw) to o.y.floorDiv(th)

        /** Mirrors CollisionGrid.of: true where the player may walk. */
        fun walkGrid(): BooleanArray {
            val grid = BooleanArray(width * height)
            val collision = collision
            val bridges = bridges
            for (y in 0 until height) {
                for (x in 0 until width) {
                    val cx = x * tw + tw / 2
                    val cy = y * th + th / 2
                    val byRect = collision.any { it.holds(cx, cy) }
                    val bridged = bridges.any { it.holds(cx, cy) }
                    val byTile = !bridged && tileLayers.any { (_, gids) ->
                        val gid = gids.getOrElse(y * width + x) { 0 }
                        val ts = if (gid <= 0) null else tilesets.lastOrNull { gid >= it.firstGid }
                        ts != null && (gid - ts.firstGid) in ts.blocked
                    }
                    grid[y * width + x] = !(byRect || byTile)
                }
            }
            return grid
        }

        fun walkable(grid: BooleanArray, x: Int, y: Int) =
            x in 0 until width && y in 0 until height && grid[y * width + x]

        /** The tiles a 4-way walk from ([sx], [sy]) reaches; none when the start is not walkable. */
        fun reach(grid: BooleanArray, sx: Int, sy: Int): BooleanArray {
            val seen = BooleanArray(width * height)
            if (!walkable(grid, sx, sy)) return seen
            val queue = ArrayDeque<Int>()
            seen[sy * width + sx] = true
            queue.add(sy * width + sx)
            while (queue.isNotEmpty()) {
                val at = queue.removeFirst()
                val ax = at % width
                val ay = at / width
                for ((dx, dy) in listOf(1 to 0, -1 to 0, 0 to 1, 0 to -1)) {
                    val nx = ax + dx
                    val ny = ay + dy
                    if (walkable(grid, nx, ny) && !seen[ny * width + nx]) {
                        seen[ny * width + nx] = true
                        queue.add(ny * width + nx)
                    }
                }
            }
            return seen
        }

        /**
         * True when the walk [seen] gets to [door]: onto a tile that overlaps it, or beside one (doors stand on the
         * building's blocked edge and the player goes through by bumping into them, as WorldViewModel's Bumped and
         * Paths' findPath to a door tile do).
         */
        fun reachesDoor(seen: BooleanArray, door: Obj): Boolean {
            fun reached(x: Int, y: Int) = x in 0 until width && y in 0 until height && seen[y * width + x]
            for (y in 0 until height) {
                for (x in 0 until width) {
                    if (!door.intersects(x * tw, y * th, tw, th)) continue
                    if (reached(x, y) || reached(x + 1, y) || reached(x - 1, y) || reached(x, y + 1) ||
                        reached(x, y - 1)
                    ) {
                        return true
                    }
                }
            }
            return false
        }
    }

    private class Run(val dir: File, val needsText: String) {
        val errors = mutableListOf<String>()
        val warnings = mutableListOf<String>()
        val loaded = mutableMapOf<String, MapData?>()

        fun run(): MapReport {
            val files = dir.listFiles { f -> f.isFile && f.extension == "tmj" }.orEmpty().sortedBy { it.name }
            val ids = files.map { it.nameWithoutExtension }
            val needsRoot = try {
                json.parseToJsonElement(needsText).jsonObject
            } catch (e: Exception) {
                throw AtlasException("needs.json: ${e.message}")
            }
            val needs = needsRoot["maps"].asArray().map { it.jsonObject }
            val checked = (ids + needs.map { it.str("map") }).distinct().sorted()
            for (needed in needs) needsOf(needed)
            for (id in ids) {
                val map = load(id) ?: continue
                doors(map)
                buildings(map)
                bounds(map)
                tiles(map)
                placeholders(map)
            }
            return MapReport(errors, warnings, checked.size)
        }

        fun load(id: String): MapData? = loaded.getOrPut(id) {
            val file = File(dir, "$id.tmj")
            if (!file.isFile) return@getOrPut null
            try {
                parse(id, file.readText())
            } catch (e: Exception) {
                errors += "$id: can't read ${file.name}: ${e.message}"
                null
            }
        }

        fun needsOf(entry: JsonObject) {
            val id = entry.str("map")
            val map = load(id)
            if (map == null) {
                if (!File(dir, "$id.tmj").isFile) errors += "$id: needs.json names this map but $id.tmj doesn't exist"
                return
            }
            for (n in entry["needs"].asArray().map { it.jsonObject }) {
                val layer = n.str("layer")
                val name = n["name"]?.jsonPrimitive?.content
                val type = n["type"]?.jsonPrimitive?.content
                val props = (n["properties"] as? JsonObject).orEmpty().mapValues { it.value.jsonPrimitive.content }
                val many = (n["many"] as? JsonPrimitive)?.booleanOrNull ?: false
                val matches = map.layer(layer).filter { o ->
                    (type == "piece" || o.type != "piece") &&
                        (name == null || o.name == name) &&
                        (type == null || o.type == type) &&
                        props.all { (k, v) -> o.props[k] == v }
                }
                val what = listOfNotNull(
                    name?.let { "'$it'" },
                    type?.let { "type $it" },
                    props.takeIf { it.isNotEmpty() }?.entries?.joinToString(" ") { "${it.key}=${it.value}" },
                ).joinToString(" ")
                val tiles = (n["tiles"] as? JsonArray)?.map { it.jsonPrimitive.content }.orEmpty()
                val extra = listOfNotNull(
                    n["building"]?.takeIf { it is JsonPrimitive && it.content != "null" }?.jsonPrimitive?.content
                        ?.let { "in $it" },
                    tiles.takeIf { it.size == 2 }?.let { "${it[0]} x ${it[1]} tiles" },
                ).joinToString(", ").let { if (it.isEmpty()) "" else " ($it)" }
                val why = n["for"]?.jsonPrimitive?.content.orEmpty()
                val tail = (if (why.isEmpty()) "" else " — $why") + extra
                if (matches.isEmpty()) {
                    errors += "$id: missing $layer $what$tail"
                } else if (matches.size > 1 && !many) {
                    errors += "$id: $layer $what$tail has it ${matches.size} times " +
                        "(objects ${matches.joinToString(", ") { it.id.toString() }})"
                }
            }
        }

        fun doors(map: MapData) {
            val grid = map.walkGrid()
            val entryName = ENTRY_SPAWNS.firstOrNull { map.spawn(it) != null }
            val entry = entryName?.let { map.spawn(it) }
            val fromEntry = entry?.let { e -> map.tileOf(e).let { (x, y) -> map.reach(grid, x, y) } }
            for (door in map.doors) {
                val who = "${map.id}: door ${door.label()}"
                val targetId = door.props["target_map"]
                val spawnName = door.props["target_spawn"]
                if (targetId.isNullOrEmpty() || spawnName.isNullOrEmpty()) {
                    errors += "$who: needs the properties target_map and target_spawn"
                    continue
                }
                val target = load(targetId)
                if (target == null) {
                    errors += "$who: leads to map '$targetId', which has no $targetId.tmj"
                } else {
                    val spawn = target.spawn(spawnName)
                    if (spawn == null) {
                        errors += "$who: map '$targetId' has no spawn '$spawnName' to arrive at"
                    } else {
                        val (sx, sy) = target.tileOf(spawn)
                        val targetGrid = target.walkGrid()
                        if (!target.walkable(targetGrid, sx, sy)) {
                            errors += "$who: spawn '$spawnName' in $targetId at tile $sx,$sy is blocked"
                        } else if (target.doors.isNotEmpty()) {
                            val seen = target.reach(targetGrid, sx, sy)
                            if (target.doors.none { target.reachesDoor(seen, it) }) {
                                errors += "$who: blocked: from spawn '$spawnName' in $targetId (tile $sx,$sy) " +
                                    "no walk reaches a door back out"
                            }
                        }
                    }
                }
                if (fromEntry != null && !map.reachesDoor(fromEntry, door)) {
                    val (ex, ey) = map.tileOf(entry!!)
                    errors += "${map.id}: door ${door.label()}: blocked: no walk from spawn '$entryName' " +
                        "(tile $ex,$ey) reaches it"
                }
            }
        }

        fun buildings(map: MapData) {
            val collision = map.collision
            for (o in map.layer("objects")) {
                val sprite = o.props["sprite"].orEmpty()
                if (o.type != "piece" && (sprite.startsWith("building/") || sprite.startsWith("house/")) &&
                    collision.none { it.intersects(o) }
                ) {
                    errors += "${map.id}: building ${o.label()} (sprite $sprite) at ${o.x},${o.y} has no collision"
                }
                if (o.type == "piece" && o.props["collision"] == "true" &&
                    collision.none { it.props["piece"] == o.id.toString() }
                ) {
                    errors += "${map.id}: piece ${o.label()} has collision=true but no collision rectangle " +
                        "with piece=${o.id}"
                }
            }
        }

        /**
         * CTL-913: agents never lay out maps. What a ticket needs on a map before Nhick places it is one game object
         * with `placeholder=true` at a free spot: never a tile or a studio piece (art), never a collision rectangle,
         * never on top of another object of its layer or of a collision rectangle. Each one warns, for Nhick to place.
         */
        fun placeholders(map: MapData) {
            val collision = map.collision
            for (o in map.objects.filter { it.props["placeholder"] == "true" }) {
                val who = "${map.id}: placeholder ${o.label()} in ${o.layer}"
                when {
                    o.gid != 0 || o.type == "piece" ->
                        errors += "$who is art (a tile or a studio piece): a placeholder is one game object; " +
                            "agents never add art to a map"

                    o.layer == "collision" ->
                        errors += "$who is a collision rectangle: agents never add collision to a map"

                    else -> {
                        val sameLayer = map.layer(o.layer).filter { it !== o && it.touches(o) }
                        val walls = if (o.layer == "places") emptyList() else collision.filter { it.touches(o) }
                        val taken = sameLayer + walls
                        if (taken.isNotEmpty()) {
                            errors += "$who at ${o.x},${o.y} (${o.w} x ${o.h}) isn't at a free spot: it touches " +
                                taken.joinToString(", ") { "${it.label()} in ${it.layer}" }
                        }
                    }
                }
                warnings += "${map.id}: ${o.label()} is a placeholder: for Nhick to place"
            }
        }

        fun bounds(map: MapData) {
            val maxX = map.width * map.tw
            val maxY = map.height * map.th
            for (o in map.objects) {
                val inside = o.x >= 0 && o.y >= 0 && o.right <= maxX && o.bottom <= maxY
                // Art may hang over the edge (a tree's crown above the top row, its collision clipped at the side);
                // a game object (a door, spawn, place, walkway or anything with `use`) must lie wholly on the map.
                val art = (o.layer == "objects" && "use" !in o.props) || o.layer == "collision"
                val touches = if (o.w == 0 && o.h == 0) {
                    o.x in 0 until maxX && o.y in 0 until maxY
                } else {
                    o.intersects(0, 0, maxX, maxY)
                }
                if (!inside && (!art || !touches)) {
                    errors += "${map.id}: ${o.label()} in ${o.layer} at ${o.x},${o.y} (${o.w} x ${o.h}) " +
                        "is off the map ($maxX x $maxY)"
                }
            }
        }

        fun tiles(map: MapData) {
            for (ts in map.tilesets) {
                if (ts.source != null) {
                    errors += "${map.id}: tileset ${ts.source} is an external file; embed it (the game reads " +
                        "embedded tilesets only)"
                } else if (ts.image.isEmpty()) {
                    errors += "${map.id}: tileset at gid ${ts.firstGid} has no image"
                }
            }
            for ((layer, gids) in map.tileLayers) {
                val bad = gids.withIndex().filter { (_, gid) ->
                    gid != 0 && map.tilesets.none { gid >= it.firstGid && gid < it.firstGid + it.tileCount }
                }
                if (bad.isNotEmpty()) {
                    val first = bad.first().index
                    errors += "${map.id}: layer '$layer' has ${bad.size} tiles whose sheet isn't listed " +
                        "(gid ${bad.first().value} at tile ${first % map.width},${first / map.width})"
                }
            }
        }

        fun parse(id: String, text: String): MapData {
            val root = json.parseToJsonElement(text).jsonObject
            val tilesets = root["tilesets"].asArray().map { it.jsonObject }.map { t ->
                Tileset(
                    firstGid = t.int("firstgid"),
                    tileCount = t.int("tilecount"),
                    source = t["source"]?.jsonPrimitive?.content,
                    image = t.str("image"),
                    blocked = t["tiles"].asArray().map { it.jsonObject }
                        .filter { props(it)["blocked"] == "true" }.map { it.int("id") }.toSet(),
                )
            }
            val layers = root["layers"].asArray().map { it.jsonObject }
            val objects = layers.filter { it.str("type") == "objectgroup" }.flatMap { l ->
                l["objects"].asArray().map { it.jsonObject }.map { o ->
                    Obj(
                        layer = l.str("name"),
                        id = o.int("id"),
                        name = o.str("name"),
                        type = o.str("type").ifEmpty { o.str("class") },
                        x = o.px("x"),
                        y = o.px("y"),
                        w = o.px("width"),
                        h = o.px("height"),
                        props = props(o),
                        gid = ((o["gid"] as? JsonPrimitive)?.content?.toLongOrNull() ?: 0L).toInt() and GID_MASK,
                    )
                }
            }
            return MapData(
                id = id,
                width = root.int("width"),
                height = root.int("height"),
                tw = root.int("tilewidth"),
                th = root.int("tileheight"),
                tilesets = tilesets,
                tileLayers = layers.filter { it.str("type") == "tilelayer" }.map { l ->
                    l.str("name") to l["data"].asArray().map {
                        (it.jsonPrimitive.content.toLong() and 0xFFFFFFFFL).toInt() and GID_MASK
                    }.toIntArray()
                },
                objects = objects,
            )
        }

        fun props(o: JsonObject): Map<String, String> = o["properties"].asArray().map { it.jsonObject }.associate { p ->
            val value = p.getValue("value").jsonPrimitive
            p.str("name") to (value.booleanOrNull?.toString() ?: value.content)
        }

        fun kotlinx.serialization.json.JsonElement?.asArray(): List<kotlinx.serialization.json.JsonElement> =
            (this as? JsonArray).orEmpty()

        fun JsonObject.str(key: String): String = (this[key] as? JsonPrimitive)?.content.orEmpty()

        fun JsonObject.int(key: String): Int = this[key]?.jsonPrimitive?.content?.toDouble()?.toInt() ?: 0

        // Object positions may be fractional in Tiled; the game works in whole art pixels.
        fun JsonObject.px(key: String): Int =
            this[key]?.jsonPrimitive?.content?.toDouble()?.let { Math.round(it).toInt() } ?: 0
    }
}
