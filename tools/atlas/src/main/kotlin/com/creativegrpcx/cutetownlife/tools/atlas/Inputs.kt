package com.creativegrpcx.cutetownlife.tools.atlas

import java.io.File
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.boolean
import kotlinx.serialization.json.int
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive

/** A builder failure with a message meant for the person running it. */
class AtlasException(message: String) : Exception(message)

/**
 * One sprite to pack: where it comes from ([pack] and [file] for pack art, both null for our own art sheet) and
 * what the app needs to play it ([frames] side by side, [frameMs] each, [tileable]).
 */
data class SpriteSource(
    val name: String,
    val pack: String?,
    val file: String?,
    val x: Int,
    val y: Int,
    val w: Int,
    val h: Int,
    val frames: Int? = null,
    val frameMs: Int? = null,
    val tileable: Boolean? = null,
)

/** A JSON input as read: its file name, its own `version` and its bytes' SHA-256 (for the manifest). */
data class InputFile(val name: String, val version: Int?, val sha256: String)

/** A pack-art list as read: its [sprites] and, for a character list, its named [looks] (layer ids in order). */
data class SpriteList(
    val input: InputFile,
    val sprites: List<SpriteSource>,
    val looks: Map<String, List<String>> = emptyMap(),
)

/**
 * Reads the sprite lists: `sprites.json` and `interior-v1.json` (pack art), `characters-v1.json` (the Cozy People
 * layers, CTL-601) and `our-art-vN.json` (our sheet).
 */
object Inputs {
    private val json = Json { ignoreUnknownKeys = true }

    /** Every character sprite's name starts with this: `char/<layer>/<animation>-<direction>`. */
    const val CHARACTER_PREFIX = "char/"

    /**
     * Sprites of a pack-art list: each names its pack and file. A character list (one with `layers`) is expanded:
     * one sprite a layer, animation and direction.
     */
    fun packSprites(file: File): SpriteList {
        val (input, root) = parse(file)
        if ("layers" in root) return characterSprites(input, root)
        return SpriteList(input, sprites(file.name, root, ourArt = false))
    }

    /** Sprites of our own art sheet: rectangles on one image. */
    fun ourArtSprites(file: File): Pair<InputFile, List<SpriteSource>> {
        val (input, root) = parse(file)
        return input to sprites(file.name, root, ourArt = true)
    }

    private fun parse(file: File): Pair<InputFile, JsonObject> {
        if (!file.isFile) throw AtlasException("${file.path}: not found")
        val bytes = file.readBytes()
        val root = json.parseToJsonElement(bytes.decodeToString()).jsonObject
        val version = (root["version"] as? JsonPrimitive)?.int
        return InputFile(file.name, version, sha256(bytes)) to root
    }

    private fun sprites(source: String, root: JsonObject, ourArt: Boolean): List<SpriteSource> {
        val sprites = root["sprites"]?.jsonObject ?: throw AtlasException("$source: no \"sprites\"")
        return sprites.map { (name, value) -> sprite(source, name, value.jsonObject, ourArt) }
    }

    /**
     * A character list: every layer sheet is `column` px a colour on one `grid` px frame grid, and an animation is
     * one row a direction from its `y`. Each layer gets every animation in every direction.
     */
    private fun characterSprites(input: InputFile, root: JsonObject): SpriteList {
        val source = input.name
        fun JsonObject.number(key: String, what: String) =
            this[key]?.jsonPrimitive?.int ?: throw AtlasException("$source: $what has no \"$key\"")
        fun JsonObject.text(key: String, what: String) =
            this[key]?.jsonPrimitive?.content ?: throw AtlasException("$source: $what has no \"$key\"")
        val pack = root.text("pack", "the list")
        val grid = root.number("grid", "the list")
        val column = root.number("column", "the list")
        val directions = root["directions"]?.jsonArray?.map { it.jsonPrimitive.content }
            ?: throw AtlasException("$source: the list has no \"directions\"")
        val animations = root["animations"]?.jsonObject
            ?: throw AtlasException("$source: the list has no \"animations\"")
        val layers = root.getValue("layers").jsonObject
        val sprites = layers.flatMap { (id, value) ->
            val layer = value.jsonObject
            val file = layer.text("file", id)
            val x = layer.number("column", id) * column
            animations.flatMap { (animation, a) ->
                val o = a.jsonObject
                val frames = o.number("frames", animation)
                directions.mapIndexed { row, direction ->
                    SpriteSource(
                        name = "$CHARACTER_PREFIX$id/$animation-$direction",
                        pack = pack,
                        file = file,
                        x = x,
                        y = o.number("y", animation) + row * grid,
                        w = frames * grid,
                        h = grid,
                        frames = frames,
                        frameMs = o.number("frameMs", animation),
                    )
                }
            }
        }
        val looks = root["looks"]?.jsonObject.orEmpty().mapValues { (name, value) ->
            value.jsonArray.map { it.jsonPrimitive.content }.onEach {
                if (it !in layers) throw AtlasException("$source: look \"$name\" uses \"$it\", which isn't a layer")
            }
        }
        return SpriteList(input, sprites, looks)
    }

    private fun sprite(source: String, name: String, o: JsonObject, ourArt: Boolean): SpriteSource {
        fun int(key: String) = o[key]?.jsonPrimitive?.int ?: throw AtlasException("$source: $name has no \"$key\"")
        fun text(key: String) = o[key]?.jsonPrimitive?.content ?: throw AtlasException("$source: $name has no \"$key\"")
        val w = int("w")
        val h = int("h")
        if (w <= 0 || h <= 0) throw AtlasException("$source: $name is $w x $h")
        return SpriteSource(
            name = name,
            pack = if (ourArt) null else text("pack"),
            file = if (ourArt) null else text("file"),
            x = int("x"),
            y = int("y"),
            w = w,
            h = h,
            frames = o["frames"]?.jsonPrimitive?.int,
            frameMs = o["frameMs"]?.jsonPrimitive?.int,
            tileable = o["tileable"]?.jsonPrimitive?.boolean,
        )
    }

    /**
     * Finds a pack file: `<packs>/<pack>/<file>`, or one folder deeper (`<packs>/farm/full version/<file>`, the
     * zip's own top folder), so both an unzipped Drive copy and the maps' `packs/<pack>/...` layout work.
     */
    fun packFile(packs: File, pack: String, file: String): File {
        val direct = File(File(packs, pack), file)
        if (direct.isFile) return direct
        val nested = File(packs, pack).listFiles()?.filter { it.isDirectory }?.sortedBy { it.name }
            ?.map { File(it, file) }?.firstOrNull { it.isFile }
        return nested ?: throw AtlasException("pack file not found: $pack/$file (looked in ${File(packs, pack).path})")
    }
}
