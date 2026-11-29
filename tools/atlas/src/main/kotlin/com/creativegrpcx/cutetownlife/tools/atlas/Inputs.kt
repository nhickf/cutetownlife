package com.creativegrpcx.cutetownlife.tools.atlas

import java.io.File
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.boolean
import kotlinx.serialization.json.int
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

/** Reads the sprite lists: `sprites.json` and `interior-v1.json` (pack art) and `our-art-vN.json` (our sheet). */
object Inputs {
    private val json = Json { ignoreUnknownKeys = true }

    /** Sprites of a pack-art list: each names its pack and file. */
    fun packSprites(file: File): Pair<InputFile, List<SpriteSource>> = read(file, ourArt = false)

    /** Sprites of our own art sheet: rectangles on one image. */
    fun ourArtSprites(file: File): Pair<InputFile, List<SpriteSource>> = read(file, ourArt = true)

    private fun read(file: File, ourArt: Boolean): Pair<InputFile, List<SpriteSource>> {
        if (!file.isFile) throw AtlasException("${file.path}: not found")
        val bytes = file.readBytes()
        val root = json.parseToJsonElement(bytes.decodeToString()).jsonObject
        val sprites = root["sprites"]?.jsonObject ?: throw AtlasException("${file.name}: no \"sprites\"")
        val list = sprites.map { (name, value) -> sprite(file.name, name, value.jsonObject, ourArt) }
        val version = (root["version"] as? JsonPrimitive)?.int
        return InputFile(file.name, version, sha256(bytes)) to list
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
