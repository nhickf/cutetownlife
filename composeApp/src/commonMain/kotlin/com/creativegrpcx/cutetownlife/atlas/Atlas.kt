package com.creativegrpcx.cutetownlife.atlas

import androidx.compose.ui.graphics.ImageBitmap
import com.creativegrpcx.cutetownlife.resources.Res
import kotlinx.coroutines.CancellationException
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.boolean
import kotlinx.serialization.json.int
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
}

/**
 * The sprite atlas the app draws from (CTL-401): the one `:composeApp:fetchAtlas` put in `files/atlas/`, or
 * [Placeholder] when none was fetched (CI, a new machine), which draws each sprite as a coloured box with its name.
 */
class Atlas(val image: ImageBitmap?, val sprites: Map<String, AtlasSprite>) {
    val isPlaceholder: Boolean get() = image == null

    companion object {
        val Placeholder = Atlas(image = null, sprites = emptyMap())

        const val JSON = "files/atlas/atlas.json"
        const val PNG = "files/atlas/atlas.png"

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

        /** Loads the fetched atlas through [read] (the app's resources); anything missing or broken: [Placeholder]. */
        @OptIn(ExperimentalResourceApi::class)
        suspend fun load(
            read: suspend (String) -> ByteArray = { Res.readBytes(it) },
            decode: (ByteArray) -> ImageBitmap = { it.decodeToImageBitmap() },
        ): Atlas = try {
            val sprites = parse(read(JSON).decodeToString())
            Atlas(decode(read(PNG)), sprites)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Placeholder
        }
    }
}
