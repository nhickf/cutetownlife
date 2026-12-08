package com.creativegrpcx.cutetownlife.core.render

import androidx.compose.ui.graphics.ImageBitmap
import kotlin.math.round
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.int
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive

/** A whole-pixel rectangle in map (art) pixels. */
data class PixelRect(val x: Int, val y: Int, val w: Int, val h: Int) {
    val right: Int get() = x + w
    val bottom: Int get() = y + h

    operator fun contains(point: PixelPoint): Boolean = point.x in x until right && point.y in y until bottom

    fun intersects(other: PixelRect): Boolean =
        x < other.right && other.x < right && y < other.bottom && other.y < bottom
}

/** A point in map (art) pixels. */
data class PixelPoint(val x: Int, val y: Int)

/** A tile's column and row. */
data class Tile(val x: Int, val y: Int)

/** One tileset of a map: global ids [firstGid] until [firstGid] + [tileCount], [columns] to a row of its sheet. */
data class Tileset(
    val firstGid: Int,
    val name: String,
    val columns: Int,
    val tileCount: Int,
    val tileWidth: Int,
    val tileHeight: Int,
    /** Local tile ids with the `blocked` property: never walkable wherever they lie. */
    val blocked: Set<Int> = emptySet(),
) {
    operator fun contains(gid: Int): Boolean = gid in firstGid until firstGid + tileCount
}

/**
 * A tile layer: [gids] row by row (0 is empty, Tiled's flip bits already cleared). A layer with the bool property
 * `tall` holds tall tiles: they join the depth sort by their foot (the tile's bottom edge) instead of lying flat.
 */
class TileLayer(val name: String, val width: Int, val height: Int, val gids: IntArray, val tall: Boolean = false) {
    fun gid(x: Int, y: Int): Int = if (x in 0 until width && y in 0 until height) gids[y * width + x] else 0
}

/**
 * A sprite placed on the map (object layer `objects`): [sprite] from the atlas, drawn into [rect]. [frame] shows that
 * frame instead of the animation clock's (an effect that plays once, timed by its caller); [flipped] draws it mirrored.
 */
data class MapSprite(
    val id: Int,
    val name: String,
    val sprite: String,
    val rect: PixelRect,
    val properties: Map<String, String> = emptyMap(),
    val frame: Int? = null,
    /** Drawn from this image instead of the atlas, at [source] (a prepared look's recoloured layer, CTL-610). */
    val image: ImageBitmap? = null,
    val source: AtlasSprite? = null,
    /** Mirrored left to right (a placed piece of furniture turned the other way, D-805). */
    val flipped: Boolean = false,
) : Depth {
    /** Where it stands: the bottom edge, which orders it against everything else. */
    override val footY: Int get() = rect.bottom
    override val footX: Int get() = rect.x
}

/** A door (object layer `doors`): stepping in moves to [targetMap] at its spawn [targetSpawn]. */
data class Door(
    val id: Int,
    val name: String,
    val rect: PixelRect,
    val targetMap: String,
    val targetSpawn: String,
    val properties: Map<String, String> = emptyMap(),
)

/** Something the player can use: a map object with a `use` property ([kind]: sleep, storage, shop, ...). */
data class Interactable(
    val id: Int,
    val name: String,
    val kind: String,
    val rect: PixelRect,
    val properties: Map<String, String> = emptyMap(),
)

/**
 * A bridge or a pier (CTL-870): the `bridges` layer's rectangle whose tiles are walkable over the water under them;
 * [kind] is the object's type, `bridge` (crosses from bank to bank) or `pier` (runs out from one bank).
 */
data class Walkway(val id: Int, val name: String, val kind: String, val rect: PixelRect)

/** A Tiled map (.tmj) as the game reads it: tiles, sprites, collision, doors, interactables, spawns and places. */
class TiledMap(
    /** The file's name without `.tmj` ("village-v1"), what doors name as their target. */
    val id: String,
    val width: Int,
    val height: Int,
    val tileWidth: Int,
    val tileHeight: Int,
    val properties: Map<String, String>,
    val tilesets: List<Tileset>,
    val layers: List<TileLayer>,
    val sprites: List<MapSprite>,
    val collision: List<PixelRect>,
    val doors: List<Door>,
    val interactables: List<Interactable>,
    val spawns: Map<String, PixelPoint>,
    val places: Map<String, PixelRect>,
    /** Bridges and piers: their tiles are walkable over water (a tile's `blocked`), never through a collision rect. */
    val walkways: List<Walkway> = emptyList(),
) {
    /** The map's size in art pixels. */
    val pixelWidth: Int get() = width * tileWidth
    val pixelHeight: Int get() = height * tileHeight

    /** The tileset [gid] belongs to, or null for an empty or unknown id. */
    fun tilesetOf(gid: Int): Tileset? = if (gid <= 0) null else tilesets.lastOrNull { gid >= it.firstGid }

    /** The tile under a map pixel. */
    fun tileAt(point: PixelPoint): Tile = Tile(point.x.floorDiv(tileWidth), point.y.floorDiv(tileHeight))

    /** A tile's rectangle in map pixels. */
    fun rectOf(tile: Tile): PixelRect = PixelRect(tile.x * tileWidth, tile.y * tileHeight, tileWidth, tileHeight)

    companion object {
        private val json = Json { ignoreUnknownKeys = true }

        // Tiled keeps flip and rotation flags in the top bits of a gid.
        private const val GID_MASK = 0x0FFFFFFF

        /** Parses a `.tmj` file's [text]; [id] is its name without `.tmj`. */
        fun parse(id: String, text: String): TiledMap {
            val root = json.parseToJsonElement(text).jsonObject
            val tilesets = root.array("tilesets").map { it.jsonObject.tileset() }
            val layers = root.array("layers").map { it.jsonObject }
            val objects = { name: String ->
                layers.filter { it.string("type") == "objectgroup" && it.string("name") == name }
                    .flatMap { it.array("objects") }
                    .map { it.jsonObject }
            }
            val mapObjects = objects("objects")
            return TiledMap(
                id = id,
                width = root.int("width"),
                height = root.int("height"),
                tileWidth = root.int("tilewidth"),
                tileHeight = root.int("tileheight"),
                properties = root.properties(),
                tilesets = tilesets,
                layers = layers.filter { it.string("type") == "tilelayer" }.map { layer ->
                    val gids = layer.array("data").map { (it.jsonPrimitive.content.toLong() and 0xFFFFFFFFL).toInt() }
                    TileLayer(
                        name = layer.string("name"),
                        width = layer.int("width"),
                        height = layer.int("height"),
                        gids = IntArray(gids.size) { gids[it] and GID_MASK },
                        // The studio's layer class `tall` (CTL-909) says the same as the bool property.
                        tall = layer.properties()["tall"] == "true" || layer.string("class") == TALL_CLASS,
                    )
                },
                sprites = mapObjects.mapNotNull { o ->
                    val props = o.properties()
                    val sprite = props["sprite"] ?: return@mapNotNull null
                    MapSprite(o.int("id"), o.string("name"), sprite, o.rect(), props)
                },
                collision = objects("collision").map { it.rect() },
                doors = objects("doors").map { o ->
                    val props = o.properties()
                    Door(
                        id = o.int("id"),
                        name = o.string("name"),
                        rect = o.rect(),
                        targetMap = props.getValue("target_map"),
                        targetSpawn = props.getValue("target_spawn"),
                        properties = props,
                    )
                },
                interactables = mapObjects.mapNotNull { o ->
                    val props = o.properties()
                    val use = props["use"] ?: o.classUse() ?: return@mapNotNull null
                    Interactable(o.int("id"), o.string("name"), use, o.rect(), props)
                },
                spawns = objects("spawns").associate { it.string("name") to PixelPoint(it.px("x"), it.px("y")) },
                places = objects("places").associate { it.string("name") to it.rect() },
                walkways = objects("bridges").map { o ->
                    Walkway(o.int("id"), o.string("name"), o.string("type"), o.rect())
                },
            )
        }

        private fun JsonObject.tileset(): Tileset {
            val blocked = (this["tiles"] as? JsonArray).orEmpty().map { it.jsonObject }
                .filter { it.properties()["blocked"] == "true" }
                .map { it.int("id") }
                .toSet()
            return Tileset(
                firstGid = int("firstgid"),
                name = string("name"),
                columns = int("columns"),
                tileCount = int("tilecount"),
                tileWidth = int("tilewidth"),
                tileHeight = int("tileheight"),
                blocked = blocked,
            )
        }

        /** A layer of this class is tall (the studio's project, CTL-909). */
        const val TALL_CLASS = "tall"

        /** Object classes that are not a use: a plain drawn sprite, and the other layers' kinds. */
        private val NOT_A_USE = setOf("", "sprite", "door", "blocked", "spawn", "place", "bridge", "pier")

        /**
         * The studio's object classes name their use (CTL-909: class `plot` is `use: plot`), since Tiled saves a
         * class member's value only when it differs from the class's default; an explicit `use` property wins.
         */
        private fun JsonObject.classUse(): String? = string("type").ifEmpty { string("class") }.takeIf {
            it !in
                NOT_A_USE
        }

        private fun JsonObject.array(key: String): JsonArray = getValue(key).jsonArray

        private fun JsonObject.int(key: String): Int = getValue(key).jsonPrimitive.int

        private fun JsonObject.string(key: String): String = (this[key] as? JsonPrimitive)?.content.orEmpty()

        // Object positions may be fractional in Tiled; the game works in whole art pixels.
        private fun JsonObject.px(key: String): Int {
            val p = this[key]?.jsonPrimitive ?: return 0
            return p.intOrNull ?: round(p.content.toDouble()).toInt()
        }

        private fun JsonObject.rect(): PixelRect = PixelRect(px("x"), px("y"), px("width"), px("height"))

        /** Tiled's `properties: [{ name, type, value }]` as name -> value text (bools as "true" / "false"). */
        private fun JsonObject.properties(): Map<String, String> = (this["properties"] as? JsonArray).orEmpty()
            .map { it.jsonObject }
            .associate { p ->
                val value = p.getValue("value").jsonPrimitive
                p.string("name") to (value.booleanOrNull?.toString() ?: value.content)
            }
    }
}
