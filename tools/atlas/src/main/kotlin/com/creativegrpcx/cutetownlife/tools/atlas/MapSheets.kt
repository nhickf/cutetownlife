package com.creativegrpcx.cutetownlife.tools.atlas

import java.io.File
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.jsonObject

/**
 * The pack sheets the maps draw from (CTL-910). The studio (the web app in the assets repo) saves a map's new pack
 * sheets as embedded tilesets with `image: packs/<pack>/<path inside the pack>`, as `farm-terrain` and
 * `town-interior` are; the atlas build copies every such sheet whole, so a map may use any sheet with no list edit.
 */
object MapSheets {
    private const val PREFIX = "packs/"

    /** Every pack sheet the `.tmj` maps in [maps] name -> the maps that use it, sorted. */
    fun used(maps: File): Map<String, List<String>> {
        val out = sortedMapOf<String, MutableList<String>>()
        val files = maps.listFiles { f -> f.isFile && f.extension == "tmj" }.orEmpty().sortedBy { it.name }
        for (map in files) {
            val root = try {
                Json.parseToJsonElement(map.readText()).jsonObject
            } catch (e: Exception) {
                throw AtlasException("${map.path}: ${e.message}")
            }
            for (tileset in (root["tilesets"] as? JsonArray).orEmpty()) {
                val o = tileset as? JsonObject ?: continue
                if (o["source"] != null) {
                    throw AtlasException(
                        "${map.name}: tileset ${o["source"]} is an external file; the game reads embedded tilesets only",
                    )
                }
                val image = (o["image"] as? JsonPrimitive)?.content ?: continue
                if (!image.startsWith(PREFIX)) continue
                packPath(image) // fails on a malformed path
                val users = out.getOrPut(image) { mutableListOf() }
                if (map.nameWithoutExtension !in users) users += map.nameWithoutExtension
            }
        }
        return out
    }

    /** `packs/<pack>/<path>` -> (pack, path). */
    fun packPath(image: String): Pair<String, String> {
        val rest = image.removePrefix(PREFIX)
        val pack = rest.substringBefore('/', "")
        val file = rest.substringAfter('/', "")
        if (!image.startsWith(PREFIX) || pack.isEmpty() || file.isEmpty() || ".." in rest.split('/')) {
            throw AtlasException("tileset image \"$image\" is not packs/<pack>/<path>")
        }
        return pack to file
    }

    /** The tileset image a pack sheet has in the maps. */
    fun image(pack: String, file: String): String = "$PREFIX$pack/$file"

    /**
     * A sheet's file name in the atlas folder: flat (the app's resources and the fetch copy one folder), `sheet-`,
     * then the pack path with `/` as `-` and anything but letters, digits, `.`, `_` and `-` as `_`.
     */
    fun fileName(image: String): String {
        val (pack, file) = packPath(image)
        val flat = "$pack/$file".replace('/', '-').replace(Regex("[^A-Za-z0-9._-]"), "_")
        return "sheet-" + if (flat.endsWith(".png", ignoreCase = true)) flat else "$flat.png"
    }
}
