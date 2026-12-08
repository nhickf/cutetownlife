package com.creativegrpcx.cutetownlife.tools.atlas

import java.io.File
import java.util.zip.ZipFile
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.int
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.put

/**
 * The map studio's kit (CTL-909): Nhick paints the maps in Tiled with the purchased packs loaded as tilesets.
 *
 * [setup] unzips the original pack zips into the git-ignored `docs/design/maps/.packs/<pack>/`, copies our latest art
 * next to them, and writes one Tiled tileset (`.tsj`, metadata only: name, tile size, columns, the image's relative
 * path) per pack sheet into `docs/design/maps/tilesets/`, plus an image-collection tileset for sheets that hold whole
 * objects (each tile a sub-rectangle of the same sheet, so a building is one click and no cut image is ever written).
 * Pack pixels never leave `.packs/`.
 */
object Studio {
    /** The studio's folders under the maps folder. */
    const val PACKS_DIR = ".packs"
    const val TILESETS_DIR = "tilesets"
    const val OUR_ART_PACK = "our-art"
    const val OUR_ART_FILE = "our-art.png"
    const val TILE = 16

    /** Packs never painted on a map: the Cozy People characters are drawn by the game from their layers. */
    val SKIPPED_PACKS = setOf("people")

    /**
     * Each original zip's pack folder: the same mapping as the Build atlas workflow (build-atlas.yml's `pack_for`),
     * so the studio's `.packs/<pack>/` and the atlas build's `packs/<pack>/` hold the same files.
     */
    fun packOf(zipName: String): String? = when {
        zipName == "farm.zip" -> "farm"
        zipName == "town full.zip" -> "town"
        zipName == "Character v.2.zip" -> "people"
        zipName == "nature full.zip" -> "nature"
        zipName == "fishing_full.zip" -> "fishing"
        zipName == "winter full.zip" -> "winter"
        zipName == "Interior free.zip" -> "interior-free"
        zipName.startsWith("100 summer things full") -> "summer"
        else -> null
    }

    /** Words in a sheet's path that say it holds whole objects (buildings, trees, furniture...), not ground tiles. */
    private val OBJECT_WORDS = listOf(
        "building", "house", "tree", "furniture", "interior", "prop", "decor", "object", "boat", "plant",
    )

    /** Packs whose every sheet is whole objects. */
    private val OBJECT_PACKS = setOf("summer")

    private val json = Json {
        prettyPrint = true
        prettyPrintIndent = " "
    }

    /** What a [setup] run did. */
    data class Report(val unzipped: List<String>, val tilesets: List<File>, val sheets: List<Sheet>)

    /** One pack sheet as the studio sees it. */
    data class Sheet(
        val pack: String,
        /** The sheet's path inside its pack folder, with `/` ("Buildings/buildings.png"). */
        val file: String,
        val width: Int,
        val height: Int,
        /** The grid tileset, or null when the sheet is smaller than one tile. */
        val grid: File?,
        /** The object tileset and how many pieces it holds, or null. */
        val objects: File?,
        val pieces: Int,
        /** Names the sprite lists give rects on this sheet. */
        val named: List<String>,
    ) {
        /** The tileset name, `<pack>/<file without .png>`. */
        val name: String get() = "$pack/${file.removeSuffix(".png")}"
    }

    /** A named (or found) rectangle on a sheet. */
    data class Piece(val name: String?, val rect: Rect)

    /**
     * Runs the kit once: unzips `<assets>/original/\*.zip` (when [assets] is given; else uses what `.packs/` holds),
     * copies the highest `our-art-vN.png` from [atlasDocs], and writes the tilesets and their README under [maps].
     */
    fun setup(assets: File?, maps: File, atlasDocs: File): Report {
        val packs = File(maps, PACKS_DIR)
        val unzipped = if (assets != null) unzipPacks(File(assets, "original"), packs) else emptyList()
        copyOurArt(atlasDocs, packs)
        val lists = listedPieces(atlasDocs)
        val blocked = blockedTiles(maps)
        val tilesets = File(maps, TILESETS_DIR)
        val sheets = mutableListOf<Sheet>()
        val packDirs = packs.listFiles { f -> f.isDirectory && f.name !in SKIPPED_PACKS }.orEmpty().sortedBy { it.name }
        for (packDir in packDirs) {
            val pack = packDir.name
            val pngs = packDir.walkTopDown()
                .filter { it.isFile && it.extension.equals("png", ignoreCase = true) }
                .map { it.relativeTo(packDir).invariantSeparatorsPath }
                .sorted()
                .toList()
            // Tilesets of sheets the pack no longer has go; the rest are rewritten below.
            File(tilesets, pack).takeIf { it.isDirectory }?.walkBottomUp()?.forEach { f ->
                if (f.isFile && f.extension == "tsj") {
                    val base = f.relativeTo(File(tilesets, pack)).invariantSeparatorsPath
                        .removeSuffix(".tsj").removeSuffix(OBJECTS_SUFFIX)
                    if ("$base.png" !in pngs) f.delete()
                }
                if (f.isDirectory && f.listFiles().isNullOrEmpty()) f.delete()
            }
            for (file in pngs) {
                sheets += writeSheet(
                    pack = pack,
                    file = file,
                    packs = packs,
                    tilesets = tilesets,
                    listed = lists["$pack/$file"].orEmpty(),
                    blocked = blocked["$pack/$file"].orEmpty(),
                    ourArt = pack == OUR_ART_PACK,
                )
            }
        }
        File(tilesets, "README.md").writeText(readme(sheets))
        return Report(unzipped, sheets.flatMap { listOfNotNull(it.grid, it.objects) }, sheets)
    }

    /** Unzips every known zip in [original] into `<packs>/<pack>/`, one top folder flattened; returns the packs. */
    fun unzipPacks(original: File, packs: File): List<String> {
        val zips = original.listFiles { f -> f.isFile && f.extension.equals("zip", ignoreCase = true) }.orEmpty()
            .sortedBy { it.name }
        if (zips.isEmpty()) throw AtlasException("no zips in ${original.path} (a clone of cutetownlife-assets?)")
        val done = mutableListOf<String>()
        for (zip in zips) {
            val pack = packOf(zip.name)
            if (pack == null) {
                println("  ${zip.name}: no pack folder for it (build-atlas.yml's list); skipped")
                continue
            }
            val into = File(packs, pack)
            into.deleteRecursively()
            into.mkdirs()
            val root = into.canonicalFile
            ZipFile(zip).use { z ->
                for (entry in z.entries()) {
                    val name = entry.name
                    if (name.startsWith("__MACOSX/") || name.endsWith(".DS_Store")) continue
                    val out = File(into, name).canonicalFile
                    if (!out.path.startsWith(root.path + File.separator)) {
                        throw AtlasException("${zip.name}: entry $name leaves its folder")
                    }
                    if (entry.isDirectory) {
                        out.mkdirs()
                    } else {
                        out.parentFile.mkdirs()
                        z.getInputStream(entry).use { input -> out.outputStream().use { input.copyTo(it) } }
                    }
                }
            }
            flattenTopFolder(into)
            println("  ${zip.name} -> $PACKS_DIR/$pack")
            done += pack
        }
        return done
    }

    /** A zip with its own top folder ("full version/") unzips into it; its contents move up one level. */
    private fun flattenTopFolder(dir: File) {
        val children = dir.listFiles().orEmpty()
        val only = children.singleOrNull() ?: return
        if (!only.isDirectory) return
        val temp = File(dir, ".flatten-${only.name.hashCode()}")
        only.renameTo(temp)
        temp.listFiles().orEmpty().forEach { it.renameTo(File(dir, it.name)) }
        temp.delete()
    }

    /** Copies the highest `our-art-vN.png` to `.packs/our-art/our-art.png` (a stable name the tilesets point at). */
    fun copyOurArt(atlasDocs: File, packs: File): File {
        val png = highestOurArt(atlasDocs)?.let { File(atlasDocs, it.second) }
            ?: throw AtlasException("no our-art-vN.json with its PNG in ${atlasDocs.path}")
        val out = File(packs, "$OUR_ART_PACK/$OUR_ART_FILE")
        out.parentFile.mkdirs()
        png.copyTo(out, overwrite = true)
        return out
    }

    /** The highest our-art list with a PNG beside it: (json, image name). */
    private fun highestOurArt(atlasDocs: File): Pair<File, String>? = atlasDocs
        .listFiles { f -> OUR_ART_JSON.matches(f.name) }.orEmpty()
        .sortedByDescending { OUR_ART_JSON.find(it.name)!!.groupValues[1].toInt() }
        .firstNotNullOfOrNull { f ->
            val image = parse(f)["image"]?.jsonPrimitive?.content ?: return@firstNotNullOfOrNull null
            if (File(atlasDocs, image).isFile) f to image else null
        }

    /**
     * The sprite lists' rects per sheet ("farm/Buildings/buildings.png" -> pieces), and our art's under
     * "our-art/our-art.png", so the object tilesets carry the names the game already uses.
     */
    fun listedPieces(atlasDocs: File): Map<String, List<Piece>> {
        val out = LinkedHashMap<String, MutableList<Piece>>()
        for (name in listOf("sprites.json", "interior-v1.json")) {
            val file = File(atlasDocs, name).takeIf { it.isFile } ?: continue
            for ((sprite, o) in parse(file)["sprites"]?.jsonObject.orEmpty()) {
                val s = o.jsonObject
                val pack = s["pack"]?.jsonPrimitive?.content ?: continue
                val sheet = s["file"]?.jsonPrimitive?.content ?: continue
                out.getOrPut("$pack/$sheet") { mutableListOf() } += Piece(sprite, s.rect())
            }
        }
        highestOurArt(atlasDocs)?.let { (json, _) ->
            val pieces = out.getOrPut("$OUR_ART_PACK/$OUR_ART_FILE") { mutableListOf() }
            for ((sprite, o) in parse(json)["sprites"]?.jsonObject.orEmpty()) {
                pieces +=
                    Piece(sprite, o.jsonObject.rect())
            }
        }
        return out
    }

    /** The tiles the committed maps mark `blocked` (water), per sheet, so a new tileset starts with them. */
    fun blockedTiles(maps: File): Map<String, Set<Int>> {
        val out = LinkedHashMap<String, MutableSet<Int>>()
        for (map in maps.listFiles { f -> f.extension == "tmj" }.orEmpty().sortedBy { it.name }) {
            for (t in parse(map)["tilesets"]?.jsonArray.orEmpty()) {
                val ts = t.jsonObject
                val image = ts["image"]?.jsonPrimitive?.content?.removePrefix("packs/") ?: continue
                for (tile in ts["tiles"]?.jsonArray.orEmpty()) {
                    val o = tile.jsonObject
                    val blocked = o["properties"]?.jsonArray.orEmpty().any { p ->
                        val po = p.jsonObject
                        po["name"]?.jsonPrimitive?.content == "blocked" &&
                            po["value"]?.jsonPrimitive?.booleanOrNull == true
                    }
                    if (blocked) out.getOrPut(image) { sortedSetOf() } += o.getValue("id").jsonPrimitive.int
                }
            }
        }
        return out
    }

    private fun writeSheet(
        pack: String,
        file: String,
        packs: File,
        tilesets: File,
        listed: List<Piece>,
        blocked: Set<Int>,
        ourArt: Boolean,
    ): Sheet {
        val image = File(packs, "$pack/$file")
        val pixels = readPng(image)
        val base = File(tilesets, "$pack/${file.removeSuffix(".png")}")
        val gridFile = File(base.path + ".tsj")
        val objectsFile = File(base.path + OBJECTS_SUFFIX + ".tsj")
        val sheetName = "$pack/${file.removeSuffix(".png")}"
        val grid = if (pixels.width >= TILE && pixels.height >= TILE) {
            gridFile.parentFile.mkdirs()
            val existing = gridFile.takeIf { it.isFile }?.let { parse(it) }
            val tileset =
                gridTileset(sheetName, relativeImage(gridFile, image), pixels.width, pixels.height, blocked, existing)
            gridFile.writeText(json.encodeToString(JsonObject.serializer(), tileset) + "\n")
            gridFile
        } else {
            gridFile.delete()
            null
        }
        // Whole-object sheets are searched for pieces; any other sheet keeps only what the lists name on it.
        val wholeObjects = !ourArt && (pack in OBJECT_PACKS || OBJECT_WORDS.any { file.lowercase().contains(it) })
        val pieces = when {
            wholeObjects ->
                listed +
                    findObjects(pixels).filter { r -> listed.none { it.rect.intersects(r) } }.map { Piece(null, it) }

            else -> listed
        }.filter {
            it.rect.w > 0 && it.rect.h > 0 && it.rect.x + it.rect.w <= pixels.width &&
                it.rect.y + it.rect.h <= pixels.height
        }
        val objects = if (pieces.isNotEmpty()) {
            objectsFile.parentFile.mkdirs()
            val existing = objectsFile.takeIf { it.isFile }?.let { parse(it) }
            val tileset = objectTileset(
                "$sheetName (objects)",
                relativeImage(objectsFile, image),
                pixels.width,
                pixels.height,
                pieces,
                existing,
            )
            objectsFile.writeText(json.encodeToString(JsonObject.serializer(), tileset) + "\n")
            objectsFile
        } else {
            objectsFile.delete()
            null
        }
        return Sheet(pack, file, pixels.width, pixels.height, grid, objects, pieces.size, listed.mapNotNull { it.name })
    }

    private fun relativeImage(tileset: File, image: File): String =
        image.canonicalFile.relativeTo(tileset.parentFile.canonicalFile).invariantSeparatorsPath

    /**
     * A grid tileset over the whole sheet. When the file exists already (Nhick may have added terrains, wang sets or
     * tile properties in Tiled), everything in it is kept but the name, image and size; else its tiles start with
     * the maps' [blocked] ones.
     */
    fun gridTileset(
        name: String,
        image: String,
        width: Int,
        height: Int,
        blocked: Set<Int>,
        existing: JsonObject? = null,
    ): JsonObject {
        val columns = width / TILE
        val sized = linkedMapOf<String, JsonElement>(
            "columns" to JsonPrimitive(columns),
            "image" to JsonPrimitive(image),
            "imageheight" to JsonPrimitive(height),
            "imagewidth" to JsonPrimitive(width),
            "margin" to JsonPrimitive(0),
            "name" to JsonPrimitive(name),
            "spacing" to JsonPrimitive(0),
            "tilecount" to JsonPrimitive(columns * (height / TILE)),
            "tileheight" to JsonPrimitive(TILE),
            "tilewidth" to JsonPrimitive(TILE),
        )
        if (existing != null) {
            val merged = LinkedHashMap(existing)
            merged.putAll(sized)
            return JsonObject(merged.toSortedMap())
        }
        val all = LinkedHashMap<String, JsonElement>(sized)
        all["tiledversion"] = JsonPrimitive(TILED_VERSION)
        all["type"] = JsonPrimitive("tileset")
        all["version"] = JsonPrimitive(FORMAT_VERSION)
        if (blocked.isNotEmpty()) {
            all["tiles"] = buildJsonArray {
                for (id in blocked.sorted()) {
                    add(
                        buildJsonObject {
                            put("id", id)
                            put("properties", buildJsonArray { add(property("blocked", "bool", JsonPrimitive(true))) })
                        },
                    )
                }
            }
        }
        return JsonObject(all.toSortedMap())
    }

    /**
     * An image-collection tileset: each tile one [pieces] rectangle of the same sheet (Tiled 1.9's sub-rectangle
     * tiles), so no cut image is ever written. A named piece carries `list_name`, the sprite lists' name for it.
     *
     * Maps name a piece by its tile id, so ids never move: the [existing] file's pieces keep theirs (and stay, found
     * again or not, while they fit the sheet), new ones take the next ids top to bottom.
     */
    fun objectTileset(
        name: String,
        image: String,
        width: Int,
        height: Int,
        pieces: List<Piece>,
        existing: JsonObject? = null,
    ): JsonObject {
        val kept = existing?.get("tiles")?.jsonArray.orEmpty().map { it.jsonObject }.map { t ->
            fun int(key: String) = t[key]?.jsonPrimitive?.int ?: 0
            val listName = t["properties"]?.jsonArray.orEmpty().map { it.jsonObject }
                .firstOrNull { it["name"]?.jsonPrimitive?.content == "list_name" }
                ?.get("value")?.jsonPrimitive?.content
            int("id") to Piece(listName, Rect(int("x"), int("y"), int("width"), int("height")))
        }.filter { (_, p) ->
            p.rect.w > 0 && p.rect.h > 0 && p.rect.x + p.rect.w <= width &&
                p.rect.y + p.rect.h <= height
        }
        val keptRects = kept.map { it.second.rect }.toSet()
        val fresh = pieces.filter { it.rect !in keptRects }
            .sortedWith(compareBy({ it.rect.y }, { it.rect.x }, { it.name.orEmpty() }))
        val named = pieces.associate { it.rect to it.name }
        var next = (kept.maxOfOrNull { it.first } ?: -1) + 1
        val sorted = kept.map { (id, p) -> id to p.copy(name = named[p.rect] ?: p.name) }.sortedBy { it.first } +
            fresh.map { next++ to it }
        if (sorted.isEmpty()) throw AtlasException("$name: no pieces")
        return JsonObject(
            sortedMapOf(
                "columns" to JsonPrimitive(0),
                "grid" to buildJsonObject {
                    put("height", 1)
                    put("orientation", "orthogonal")
                    put("width", 1)
                },
                "margin" to JsonPrimitive(0),
                "name" to JsonPrimitive(name),
                "spacing" to JsonPrimitive(0),
                "tilecount" to JsonPrimitive(sorted.size),
                "tiledversion" to JsonPrimitive(TILED_VERSION),
                "tileheight" to JsonPrimitive(sorted.maxOf { it.second.rect.h }),
                "tiles" to buildJsonArray {
                    sorted.forEach { (id, piece) ->
                        add(
                            buildJsonObject {
                                put("height", piece.rect.h)
                                put("id", id)
                                put("image", image)
                                put("imageheight", height)
                                put("imagewidth", width)
                                if (piece.name != null) {
                                    put(
                                        "properties",
                                        buildJsonArray {
                                            add(property("list_name", "string", JsonPrimitive(piece.name)))
                                        },
                                    )
                                }
                                put("width", piece.rect.w)
                                put("x", piece.rect.x)
                                put("y", piece.rect.y)
                            },
                        )
                    }
                },
                "tilewidth" to JsonPrimitive(sorted.maxOf { it.second.rect.w }),
                "type" to JsonPrimitive("tileset"),
                "version" to JsonPrimitive(FORMAT_VERSION),
            ),
        )
    }

    private fun property(name: String, type: String, value: JsonPrimitive) = buildJsonObject {
        put("name", name)
        put("type", type)
        put("value", value)
    }

    /**
     * The whole objects on a sheet: 8-connected groups of non-transparent pixels, their boxes merged while they touch
     * or overlap (a roof and its walls one piece), smaller than [MIN_PIECE] px a side dropped. Top to bottom, then
     * left to right.
     */
    fun findObjects(pixels: Pixels): List<Rect> {
        val w = pixels.width
        val h = pixels.height
        val seen = BooleanArray(w * h)
        val boxes = mutableListOf<Rect>()
        val stack = IntArray(w * h)
        for (start in 0 until w * h) {
            if (seen[start] || pixels.argb[start] ushr 24 == 0) continue
            var top = 0
            stack[top++] = start
            seen[start] = true
            var minX = w
            var minY = h
            var maxX = -1
            var maxY = -1
            while (top > 0) {
                val i = stack[--top]
                val x = i % w
                val y = i / w
                if (x < minX) minX = x
                if (x > maxX) maxX = x
                if (y < minY) minY = y
                if (y > maxY) maxY = y
                for (dy in -1..1) {
                    for (dx in -1..1) {
                        val nx = x + dx
                        val ny = y + dy
                        if (nx !in 0 until w || ny !in 0 until h) continue
                        val n = ny * w + nx
                        if (!seen[n] && pixels.argb[n] ushr 24 != 0) {
                            seen[n] = true
                            stack[top++] = n
                        }
                    }
                }
            }
            boxes += Rect(minX, minY, maxX - minX + 1, maxY - minY + 1)
        }
        var merged = boxes
        do {
            val before = merged.size
            val out = mutableListOf<Rect>()
            for (box in merged) {
                var b = box
                var i = 0
                while (i < out.size) {
                    if (out[i].touches(b)) {
                        b = out.removeAt(i).union(b)
                        i = 0
                    } else {
                        i++
                    }
                }
                out += b
            }
            merged = out
        } while (merged.size != before)
        return merged.filter { it.w >= MIN_PIECE && it.h >= MIN_PIECE }.sortedWith(compareBy({ it.y }, { it.x }))
    }

    private fun Rect.intersects(o: Rect): Boolean = x < o.x + o.w && o.x < x + w && y < o.y + o.h && o.y < y + h

    private fun Rect.touches(o: Rect): Boolean = x <= o.x + o.w && o.x <= x + w && y <= o.y + o.h && o.y <= y + h

    private fun Rect.union(o: Rect): Rect {
        val nx = minOf(x, o.x)
        val ny = minOf(y, o.y)
        return Rect(nx, ny, maxOf(x + w, o.x + o.w) - nx, maxOf(y + h, o.y + o.h) - ny)
    }

    /** tilesets/README.md: every sheet, its size and what the studio made of it. */
    fun readme(sheets: List<Sheet>): String = buildString {
        appendLine("# Studio tilesets")
        appendLine()
        appendLine(
            "Written by the studio setup (`tools/studio/setup`, CTL-909); see `../STUDIO.md`. Metadata only: each",
        )
        appendLine("`.tsj` points at its sheet under the git-ignored `../.packs/`, where the setup unzips the packs. A")
        appendLine(
            "`.objects.tsj` is the same sheet cut into whole pieces (buildings, trees, furniture) as sub-rectangles;",
        )
        appendLine(
            "`list_name` on a piece is the name the atlas lists already give it. Agents can't see the pixels, so",
        )
        appendLine("\"what's on it\" is the file name and the listed names.")
        appendLine()
        appendLine("| Tileset | Size (px) | Grid tiles | Pieces | Listed names |")
        appendLine("|---|---|---|---|---|")
        for (s in sheets.sortedBy { it.name }) {
            val grid = if (s.grid != null) "${s.width / TILE} x ${s.height / TILE}" else "—"
            val names = when {
                s.named.isEmpty() -> ""
                s.named.size <= 6 -> s.named.joinToString(", ")
                else -> s.named.take(6).joinToString(", ") + ", … (${s.named.size})"
            }
            appendLine(
                "| `${s.name}` | ${s.width} x ${s.height} | $grid | ${if (s.pieces > 0) s.pieces else "—"} | $names |",
            )
        }
    }

    private fun JsonObject.rect(): Rect = Rect(
        getValue("x").jsonPrimitive.int,
        getValue("y").jsonPrimitive.int,
        getValue("w").jsonPrimitive.int,
        getValue("h").jsonPrimitive.int,
    )

    private fun parse(file: File): JsonObject = try {
        Json.parseToJsonElement(file.readText()).jsonObject
    } catch (e: Exception) {
        throw AtlasException("${file.path}: ${e.message}")
    }

    /** An object tileset's file name ends `<sheet>.objects.tsj`. */
    const val OBJECTS_SUFFIX = ".objects"

    /** Smallest found piece, in px a side: smaller specks are stray pixels, not objects. */
    const val MIN_PIECE = 4

    private const val TILED_VERSION = "1.11.2"
    private const val FORMAT_VERSION = "1.10"
    private val OUR_ART_JSON = Regex("""our-art-v(\d+)\.json""")
}
