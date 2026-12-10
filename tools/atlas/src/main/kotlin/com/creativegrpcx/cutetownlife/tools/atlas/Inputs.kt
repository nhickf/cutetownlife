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

/**
 * A pack-art list as read: its [sprites] and, for a character list, its named [looks] (layer ids in order), the
 * creator's [styles] and [creator] families (CTL-610).
 */
data class SpriteList(
    val input: InputFile,
    val sprites: List<SpriteSource>,
    val looks: Map<String, List<String>> = emptyMap(),
    val styles: List<CreatorStyle> = emptyList(),
    val creator: List<CreatorFamily> = emptyList(),
)

/**
 * One creator style (CTL-610): its [sheet] name (`<family>/<style>`), one layer id a colour ([layers]) and where
 * the pack draws each colour ([columns]: file and x). [regions] are the cut rectangles relative to a column (every
 * animation and direction), the pixels its index sheet is made of ([Palettes.index]); [sprites] are that sheet's
 * sprites, cut from the index sheet at x 0 ([column] px wide).
 */
class CreatorStyle(
    val sheet: String,
    val pack: String,
    val layers: List<String>,
    val columns: List<Pair<String, Int>>,
    val regions: List<Rect>,
    val column: Int,
    val sprites: List<SpriteSource>,
)

/**
 * A D-106 creator option group (CTL-610): its [styles], how many [colours] each has (with the pack's
 * [colourNames] when the list gives them) and the layer id of each style and colour ([layers]`[style][colour]`).
 */
data class CreatorFamily(
    val id: String,
    val styles: List<String>,
    val colours: Int,
    val colourNames: List<String>,
    val layers: List<List<String>>,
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
        if ("layers" in root || "families" in root) return characterSprites(input, root)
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
     * one row a direction from its `y`. Each plain layer and each creator style (colour 0) gets every animation in
     * every direction; each creator colour becomes a [LayerColour] (CTL-610).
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

        // Every animation in every direction: the sprite's rectangle relative to its column.
        data class Cut(val name: String, val rect: Rect, val frames: Int, val frameMs: Int)
        val cuts = animations.flatMap { (animation, a) ->
            val o = a.jsonObject
            val frames = o.number("frames", animation)
            directions.mapIndexed { row, direction ->
                Cut(
                    "$animation-$direction",
                    Rect(0, o.number("y", animation) + row * grid, frames * grid, grid),
                    frames,
                    o.number("frameMs", animation),
                )
            }
        }
        fun cut(sheet: String, file: String, x: Int) = cuts.map { c ->
            SpriteSource(
                name = "$CHARACTER_PREFIX$sheet/${c.name}",
                pack = pack,
                file = file,
                x = x + c.rect.x,
                y = c.rect.y,
                w = c.rect.w,
                h = c.rect.h,
                frames = c.frames,
                frameMs = c.frameMs,
            )
        }

        val layers = root["layers"]?.jsonObject.orEmpty()
        val sprites = layers.flatMap { (id, value) ->
            val layer = value.jsonObject
            cut(id, layer.text("file", id), layer.number("column", id) * column)
        }.toMutableList()

        val styles = mutableListOf<CreatorStyle>()
        val creator = mutableListOf<CreatorFamily>()
        for ((familyId, value) in root["families"]?.jsonObject.orEmpty()) {
            val family = value.jsonObject
            val pattern = family.text("layer", familyId)
            val count = family.number("colours", familyId)
            val ids = family["colourIds"]?.jsonArray?.map { it.jsonPrimitive.content } ?: (0 until count).map { "$it" }
            if (ids.size != count) throw AtlasException("$source: $familyId has $count colours but ${ids.size} ids")
            val names = family["colourNames"]?.jsonArray?.map { it.jsonPrimitive.content }.orEmpty()
            if (names.isNotEmpty() && names.size != count) {
                throw AtlasException("$source: $familyId has $count colours but ${names.size} names")
            }
            val styleList = family["styles"]?.jsonObject
                ?: throw AtlasException("$source: $familyId has no \"styles\"")
            val familyLayers = styleList.map { (styleId, s) ->
                val style = s.jsonObject
                val what = "$familyId/$styleId"
                val files = style["files"]?.jsonArray?.map { it.jsonPrimitive.content }
                // Colour c: column c of `file`, or column 0 of `files`[c].
                if (files != null && files.size != count) {
                    throw AtlasException("$source: $what has ${files.size} files for $count colours")
                }
                val file = if (files == null) style.text("file", what) else null
                val columns = (0 until count).map { c -> if (files != null) files[c] to 0 else file!! to c * column }
                val styleLayers = ids.map { pattern.replace("{style}", styleId).replace("{colour}", it) }
                styles +=
                    CreatorStyle(what, pack, styleLayers, columns, cuts.map { it.rect }, column, cut(what, what, 0))
                styleLayers
            }
            creator += CreatorFamily(familyId, styleList.keys.toList(), count, names, familyLayers)
        }
        val known = layers.keys + styles.flatMap { it.layers }
        (layers.keys.toList() + styles.flatMap { it.layers }).groupBy { it }.filterValues { it.size > 1 }.keys
            .firstOrNull()?.let { throw AtlasException("$source: layer \"$it\" is named more than once") }

        // CTL-977c: the `child` group's looks (the kids: Bea, Jun, your child) are named looks too, drawn at full
        // height for now (its `cut` / `at` shortening isn't built yet). A name in both groups fails.
        val adults = root["looks"]?.jsonObject.orEmpty()
        val kids = root["child"]?.jsonObject?.get("looks")?.jsonObject.orEmpty()
        kids.keys.firstOrNull { it in adults }?.let {
            throw AtlasException("$source: look \"$it\" is in both looks and child.looks")
        }
        val looks = (adults + kids).mapValues { (name, value) ->
            value.jsonArray.map { it.jsonPrimitive.content }.onEach {
                if (it !in known) throw AtlasException("$source: look \"$name\" uses \"$it\", which isn't a layer")
            }
        }
        return SpriteList(input, sprites, looks, styles, creator)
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
