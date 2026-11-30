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
 * The sprite atlas the app draws from (CTL-401): the one `:composeApp:fetchAtlas` put in `files/atlas/`, or
 * [Placeholder] when none was fetched (CI, a new machine), which draws each sprite as a coloured box with its name.
 * [sheets] are the tileset sheets beside it (farm-terrain, farm-terrain-wet, interior) by file name; [looks] the
 * characters' named looks (CTL-601: layer ids in drawing order, see [CharacterLook]).
 */
class Atlas(
    val image: ImageBitmap?,
    val sprites: Map<String, AtlasSprite>,
    val sheets: Map<String, ImageBitmap> = emptyMap(),
    val looks: Map<String, List<String>> = emptyMap(),
) {
    val isPlaceholder: Boolean get() = image == null

    /** The sheet a map's tileset draws from: its wet version on rainy days when there is one. */
    fun sheet(tileset: String, wet: Boolean): ImageBitmap? {
        val name = TILESET_SHEETS[tileset] ?: tileset
        return (if (wet) sheets["$name-wet"] else null) ?: sheets[name]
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
            val sheets = SHEETS.mapNotNull { name ->
                try {
                    name to decode(read("$DIR/$name.png"))
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Exception) {
                    null
                }
            }.toMap()
            Atlas(image, sprites, sheets, parseLooks(text))
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Placeholder
        }
    }
}
