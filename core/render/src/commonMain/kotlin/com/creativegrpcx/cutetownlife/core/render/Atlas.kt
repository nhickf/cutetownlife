package com.creativegrpcx.cutetownlife.core.render

import androidx.compose.ui.graphics.ImageBitmap
import kotlinx.coroutines.CancellationException
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.boolean
import kotlinx.serialization.json.int
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import org.jetbrains.compose.resources.ExperimentalResourceApi
import org.jetbrains.compose.resources.decodeToImageBitmap

/** One sprite's place in the atlas image; [frames] side by side, [frameMs] each. */
data class AtlasSprite(
    val x: Int,
    val y: Int,
    val w: Int,
    val h: Int,
    val frames: Int = 1,
    val frameMs: Int = 0,
    val tileable: Boolean = false,
) {
    /** Width of one frame. */
    val frameWidth: Int get() = w / frames

    /** The frame showing at [timeMs] of animation time (always 0 for a still sprite). */
    fun frameAt(timeMs: Long): Int = if (frames <= 1 || frameMs <= 0) 0 else ((timeMs / frameMs) % frames).toInt()
}

/**
 * A creator layer (CTL-610): the index sheet it is cut from (`char/<sheet>/<animation>-<direction>`, each pixel an
 * index: transparent, or opaque with index + 1 in its RGB) and its colours, index i -> [palette]`[i]` (ARGB).
 */
data class AtlasLayer(val sheet: String, val palette: List<Int>)

/**
 * One D-106 option group (CTL-610): skin, eyes, hair, top, bottom, shoes. [styles] each come in [colours] colours
 * ([colourNames], the pack's names, when known); [layers]`[style][colour]` is the layer id a look keeps.
 */
data class CreatorFamily(
    val id: String,
    val styles: List<String>,
    val colours: Int,
    val colourNames: List<String>,
    val layers: List<List<String>>,
)

/**
 * A pack sheet copied beside the atlas for the maps' tilesets (CTL-910): its [file] name in the atlas folder and, for
 * the farm terrain, its [wet] version's.
 */
data class TilesetSheet(val file: String, val wet: String? = null)

/**
 * The sprite atlas the app draws from (CTL-401): the one `:composeApp:fetchAtlas` put in `files/atlas/`, or
 * [Placeholder] when none was fetched (CI, a new machine), which draws each sprite as a coloured box with its name.
 * [sheets] are the tileset sheets beside it (farm-terrain, farm-terrain-wet, interior) by file name; [looks] the
 * characters' named looks (CTL-601: layer ids in drawing order, see [CharacterLook]); [layers] the creator's layer
 * ids with their index sheet and colours, and [creator] its option groups (CTL-610). [tilesetSheets] (CTL-910): every
 * pack sheet a map's tileset names (`packs/<pack>/<path>`) -> its copy beside the atlas, so a map may use any sheet.
 */
class Atlas(
    val image: ImageBitmap?,
    val sprites: Map<String, AtlasSprite>,
    val sheets: Map<String, ImageBitmap> = emptyMap(),
    val looks: Map<String, List<String>> = emptyMap(),
    val layers: Map<String, AtlasLayer> = emptyMap(),
    val creator: List<CreatorFamily> = emptyList(),
    val tilesetSheets: Map<String, TilesetSheet> = emptyMap(),
) {
    val isPlaceholder: Boolean get() = image == null

    /** The sheet a map's tileset draws from: its wet version on rainy days when there is one. */
    fun sheet(tileset: String, wet: Boolean): ImageBitmap? {
        val name = TILESET_SHEETS[tileset] ?: tileset
        return (if (wet) sheets["$name-wet"] else null) ?: sheets[name]
    }

    /**
     * The sheet [tileset] draws from: the atlas's copy of its image (CTL-910), its wet version on rainy days when it
     * has one; an atlas from before CTL-910 (no `sheets`) by the tileset's name, as [sheet] by name.
     */
    fun sheet(tileset: Tileset, wet: Boolean): ImageBitmap? {
        val copy = tilesetSheets[tileset.image] ?: return sheet(tileset.name, wet)
        return (if (wet) copy.wet?.let { sheets[it.removeSuffix(".png")] } else null)
            ?: sheets[copy.file.removeSuffix(".png")]
    }

    companion object {
        val Placeholder = Atlas(image = null, sprites = emptyMap())

        const val DIR = "files/atlas"
        const val JSON = "$DIR/atlas.json"
        const val PNG = "$DIR/atlas.png"

        /** The tileset sheets next to the atlas, by file name without `.png`. */
        val SHEETS = listOf("farm-terrain", "farm-terrain-wet", "interior")

        /** A map tileset's name -> its sheet's, where they differ (the maps name the packs' sheets). */
        private val TILESET_SHEETS = mapOf("town-interior" to "interior")

        /** Parses `atlas.json`: `{ version, sprites: { name: { x, y, w, h, frames?, frameMs?, tileable? } } }`. */
        fun parse(text: String): Map<String, AtlasSprite> {
            val sprites = Json.parseToJsonElement(text).jsonObject.getValue("sprites").jsonObject
            return sprites.mapValues { (_, value) ->
                val o = value.jsonObject
                AtlasSprite(
                    x = o.getValue("x").jsonPrimitive.int,
                    y = o.getValue("y").jsonPrimitive.int,
                    w = o.getValue("w").jsonPrimitive.int,
                    h = o.getValue("h").jsonPrimitive.int,
                    frames = o["frames"]?.jsonPrimitive?.int ?: 1,
                    frameMs = o["frameMs"]?.jsonPrimitive?.int ?: 0,
                    tileable = o["tileable"]?.jsonPrimitive?.boolean ?: false,
                )
            }
        }

        /** The named looks in `atlas.json` (`looks: { name: [layer ids] }`, from atlas v2), or none. */
        fun parseLooks(text: String): Map<String, List<String>> {
            val looks = Json.parseToJsonElement(text).jsonObject["looks"]?.jsonObject ?: return emptyMap()
            return looks.mapValues { (_, value) -> value.jsonArray.map { it.jsonPrimitive.content } }
        }

        /**
         * The maps' tileset sheets in `atlas.json` (`sheets: { "packs/<pack>/<path>": { file, wet? } }`, CTL-910), or
         * none (an atlas from before CTL-910).
         */
        fun parseSheets(text: String): Map<String, TilesetSheet> {
            val sheets = Json.parseToJsonElement(text).jsonObject["sheets"]?.jsonObject ?: return emptyMap()
            return sheets.mapValues { (_, value) ->
                val o = value.jsonObject
                TilesetSheet(o.getValue("file").jsonPrimitive.content, o["wet"]?.jsonPrimitive?.content)
            }
        }

        /** The creator's layers in `atlas.json` (`layers: { id: { sheet, palette: [aarrggbb] } }`, CTL-610), or none. */
        fun parseLayers(text: String): Map<String, AtlasLayer> {
            val layers = Json.parseToJsonElement(text).jsonObject["layers"]?.jsonObject ?: return emptyMap()
            return layers.mapValues { (_, value) ->
                val o = value.jsonObject
                AtlasLayer(
                    sheet = o.getValue("sheet").jsonPrimitive.content,
                    palette = o.getValue("palette").jsonArray.map { it.jsonPrimitive.content.toLong(16).toInt() },
                )
            }
        }

        /** The creator's option groups in `atlas.json` (`creator`, CTL-610), in the list's order, or none. */
        fun parseCreator(text: String): List<CreatorFamily> {
            val creator = Json.parseToJsonElement(text).jsonObject["creator"]?.jsonObject ?: return emptyList()
            return creator.map { (id, value) ->
                val o = value.jsonObject
                CreatorFamily(
                    id = id,
                    styles = o.getValue("styles").jsonArray.map { it.jsonPrimitive.content },
                    colours = o.getValue("colours").jsonPrimitive.int,
                    colourNames = o["colourNames"]?.jsonArray?.map { it.jsonPrimitive.content }.orEmpty(),
                    layers = o.getValue("layers").jsonArray.map { row ->
                        row.jsonArray.map { it.jsonPrimitive.content }
                    },
                )
            }
        }

        /**
         * Loads the fetched atlas through [read] (the app's resources, `Res::readBytes`); anything missing or broken:
         * [Placeholder]. A missing tileset sheet only leaves that sheet out (its tiles draw as placeholders).
         */
        @OptIn(ExperimentalResourceApi::class)
        suspend fun load(
            read: suspend (String) -> ByteArray,
            decode: (ByteArray) -> ImageBitmap = { it.decodeToImageBitmap() },
        ): Atlas = try {
            val text = read(JSON).decodeToString()
            val sprites = parse(text)
            val image = decode(read(PNG))
            val tilesetSheets = parseSheets(text)
            val named = SHEETS + tilesetSheets.values
                .flatMap { listOfNotNull(it.file, it.wet) }
                .map { it.removeSuffix(".png") }
            val sheets = named.distinct().mapNotNull { name ->
                try {
                    name to decode(read("$DIR/$name.png"))
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Exception) {
                    null
                }
            }.toMap()
            Atlas(image, sprites, sheets, parseLooks(text), parseLayers(text), parseCreator(text), tilesetSheets)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Placeholder
        }
    }
}
