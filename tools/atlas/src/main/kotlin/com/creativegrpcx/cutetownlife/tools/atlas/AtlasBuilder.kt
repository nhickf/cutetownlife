package com.creativegrpcx.cutetownlife.tools.atlas

import java.io.File
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.int
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive

/**
 * Builds one atlas version folder (CTL-401): `atlas.png` + `atlas.json` (every sprite, shelf-packed),
 * `farm-terrain.png` and `farm-terrain-wet.png` (the map's tile sheet, dry and through the wet recipe),
 * `interior.png` (the interior maps' tile sheet), every other pack sheet the maps' tilesets name (`sheet-*.png`,
 * CTL-910; `atlas.json`'s `sheets` says which file is which tileset image) and `manifest.json` (size and SHA-256 of
 * each, and the inputs). The same inputs give byte-identical files.
 */
object AtlasBuilder {
    /** The Cozy Farm terrain sheet (the village map's tileset, `packs/farm/tiles/tiles.png`). */
    const val FARM_TERRAIN_PACK = "farm"
    const val FARM_TERRAIN_FILE = "tiles/tiles.png"

    /** The Cozy Town interior sheet (the interior maps' tileset, `packs/town/interior/interior.png`). */
    const val INTERIOR_PACK = "town"
    const val INTERIOR_FILE = "interior/interior.png"

    const val ATLAS_PNG = "atlas.png"
    const val ATLAS_JSON = "atlas.json"
    const val FARM_TERRAIN_PNG = "farm-terrain.png"
    const val FARM_TERRAIN_WET_PNG = "farm-terrain-wet.png"
    const val INTERIOR_PNG = "interior.png"
    const val MANIFEST = "manifest.json"

    private val json = Json { prettyPrint = true }

    /**
     * [packs]: the unzipped packs (`<packs>/farm/...`, `<packs>/town/...`, `<packs>/people/...`);
     * [packSpriteLists]: `sprites.json`, `interior-v1.json`, `characters-v1.json` (its looks, the creator's colour
     *   tables and option groups go into `atlas.json`);
     * [ourArtJson] and [ourArtPng]: our art sheet; [out]: the version folder to write;
     * [maps]: the folder of `.tmj` maps whose tilesets' pack sheets are copied whole (CTL-910), or none.
     */
    fun build(
        version: Int,
        packs: File,
        packSpriteLists: List<File>,
        ourArtJson: File,
        ourArtPng: File,
        out: File,
        maps: File? = null,
    ): Map<String, String> {
        val inputs = mutableListOf<InputFile>()
        val sources = mutableListOf<SpriteSource>()
        val looks = LinkedHashMap<String, List<String>>()
        val styles = mutableListOf<CreatorStyle>()
        val creator = mutableListOf<CreatorFamily>()
        for (file in packSpriteLists) {
            val list = Inputs.packSprites(file)
            inputs += list.input
            sources += list.sprites
            styles += list.styles
            creator += list.creator
            for ((name, layers) in list.looks) {
                if (looks.put(name, layers) != null) throw AtlasException("look \"$name\" is in more than one input")
            }
        }

        // Every source image once, keyed by its pack path ("farm:Buildings/buildings.png") or "our-art".
        val images = LinkedHashMap<String, Pixels>()
        val imageSha = sortedMapOf<String, String>()
        fun load(key: String, file: File): Pixels = images.getOrPut(key) {
            if (!file.isFile) throw AtlasException("${file.path}: not found")
            imageSha[key] = sha256(file.readBytes())
            readPng(file)
        }

        // The creator (CTL-610): each style cut once, and a colour table from that cut to each colour.
        styles.flatMap { it.layers }.groupBy { it }.filterValues { it.size > 1 }.keys.firstOrNull()?.let {
            throw AtlasException("layer \"$it\" is in more than one input")
        }
        val tables = LinkedHashMap<String, Pair<String, List<Int>>>()
        val indexSheets = HashMap<String, Pixels>() // sprite name -> the index sheet it is cut from
        for (style in styles) {
            val columns = style.columns.map { (file, x) ->
                load("${style.pack}:$file", Inputs.packFile(packs, style.pack, file)) to x
            }
            val indexed = Palettes.index(style.layers, columns, style.regions, style.column)
            sources += style.sprites
            for (s in style.sprites) indexSheets[s.name] = indexed.index
            style.layers.forEachIndexed { c, layer -> tables[layer] = style.sheet to indexed.colours[c] }
        }

        val (ourInput, ourSprites) = Inputs.ourArtSprites(ourArtJson)
        inputs += ourInput
        sources += ourSprites
        sources.groupBy { it.name }.filterValues { it.size > 1 }.keys.firstOrNull()?.let {
            throw AtlasException("sprite name \"$it\" is in more than one input")
        }

        val ourArt = load(OUR_ART, ourArtPng)
        val spriteImages = sources.associate { s ->
            val image = indexSheets[s.name] ?: when (s.pack) {
                null -> ourArt
                else -> load("${s.pack}:${s.file}", Inputs.packFile(packs, s.pack, s.file!!))
            }
            if (s.x < 0 || s.y < 0 || s.x + s.w > image.width || s.y + s.h > image.height) {
                throw AtlasException(
                    "${s.name}: ${s.x},${s.y} ${s.w}x${s.h} is outside its image (${image.width}x${image.height})",
                )
            }
            s.name to image
        }

        val packing = Packer.pack(sources.associate { it.name to (it.w to it.h) })
        val atlas = Pixels(packing.width, packing.height)
        for (s in sources) {
            val place = packing.places.getValue(s.name)
            atlas.blit(spriteImages.getValue(s.name), s.x, s.y, s.w, s.h, place.x, place.y)
        }

        val farmFile = Inputs.packFile(packs, FARM_TERRAIN_PACK, FARM_TERRAIN_FILE)
        val farm = load("$FARM_TERRAIN_PACK:$FARM_TERRAIN_FILE", farmFile)
        val interiorFile = Inputs.packFile(packs, INTERIOR_PACK, INTERIOR_FILE)
        load("$INTERIOR_PACK:$INTERIOR_FILE", interiorFile)

        // Every pack sheet the maps' tilesets name (CTL-910), copied whole; all missing ones fail the build at once.
        val used = maps?.let { MapSheets.used(it) }.orEmpty()
        val missing = used.filterKeys { image ->
            val (pack, file) = MapSheets.packPath(image)
            runCatching { Inputs.packFile(packs, pack, file) }.isFailure
        }
        if (missing.isNotEmpty()) {
            throw AtlasException(
                "the maps use pack sheets the packs don't have:\n" +
                    missing.entries.joinToString("\n") { (image, users) -> "  $image (${users.joinToString()})" },
            )
        }
        val sheetFiles = sortedMapOf<String, ByteArray>()
        val sheets = sortedMapOf<String, Pair<String, String?>>(
            MapSheets.image(FARM_TERRAIN_PACK, FARM_TERRAIN_FILE) to (FARM_TERRAIN_PNG to FARM_TERRAIN_WET_PNG),
            MapSheets.image(INTERIOR_PACK, INTERIOR_FILE) to (INTERIOR_PNG to null),
        )
        for (image in used.keys) {
            if (image in sheets) continue
            val (pack, file) = MapSheets.packPath(image)
            val name = MapSheets.fileName(image)
            sheets.entries.firstOrNull { it.value.first == name }?.let {
                throw AtlasException("$image and ${it.key} would both be $name")
            }
            val source = Inputs.packFile(packs, pack, file)
            load("$pack:$file", source)
            sheetFiles[name] = source.readBytes()
            sheets[image] = name to null
        }

        val files = sortedMapOf(
            ATLAS_PNG to encodePng(atlas),
            ATLAS_JSON to
                atlasJson(version, sources.sortedBy { it.name }, packing, looks, tables, creator, sheets)
                    .encodeToByteArray(),
            // The tile sheets ship as they are in the pack (same bytes), the wet one through the recipe.
            FARM_TERRAIN_PNG to farmFile.readBytes(),
            FARM_TERRAIN_WET_PNG to encodePng(WetTerrain.apply(farm)),
            INTERIOR_PNG to interiorFile.readBytes(),
        )
        files.putAll(sheetFiles)
        val manifest = manifestJson(version, files, inputs, imageSha).encodeToByteArray()

        out.mkdirs()
        for ((name, bytes) in files) File(out, name).writeBytes(bytes)
        File(out, MANIFEST).writeBytes(manifest)
        return (files + (MANIFEST to manifest)).mapValues { sha256(it.value) }.toSortedMap()
    }

    private const val OUR_ART = "our-art"

    /** The pixels an `atlas.json`'s sprites cover (gaps left out): its used room, for the build's report. */
    fun usedPixels(atlasJson: String): Long =
        Json.parseToJsonElement(atlasJson).jsonObject.getValue("sprites").jsonObject.values.sumOf {
            val o = it.jsonObject
            o.getValue("w").jsonPrimitive.int.toLong() * o.getValue("h").jsonPrimitive.int
        }

    private fun atlasJson(
        version: Int,
        sprites: List<SpriteSource>,
        packing: Packing,
        looks: Map<String, List<String>>,
        tables: Map<String, Pair<String, List<Int>>>,
        creator: List<CreatorFamily>,
        sheets: Map<String, Pair<String, String?>> = emptyMap(),
    ): String {
        val entries = LinkedHashMap<String, JsonElement>()
        for (s in sprites) {
            val r = packing.places.getValue(s.name)
            val o = linkedMapOf<String, JsonElement>(
                "x" to JsonPrimitive(r.x),
                "y" to JsonPrimitive(r.y),
                "w" to JsonPrimitive(r.w),
                "h" to JsonPrimitive(r.h),
            )
            s.frames?.let { o["frames"] = JsonPrimitive(it) }
            s.frameMs?.let { o["frameMs"] = JsonPrimitive(it) }
            s.tileable?.let { o["tileable"] = JsonPrimitive(it) }
            entries[s.name] = JsonObject(o)
        }
        val root = linkedMapOf<String, JsonElement>(
            "version" to JsonPrimitive(version),
            "sprites" to JsonObject(entries),
        )
        // The characters' named looks (CTL-601): layer ids in drawing order, for people the app draws by name.
        if (looks.isNotEmpty()) {
            root["looks"] = JsonObject(
                looks.toSortedMap().mapValues { (_, layers) -> JsonArray(layers.map(::JsonPrimitive)) },
            )
        }
        // The creator's layers (CTL-610): each layer id's index sheet and colour table (index i -> palette[i] as
        // aarrggbb), and the option groups the creator shows (styles, colours, the layer id of each).
        if (tables.isNotEmpty()) {
            root["layers"] = JsonObject(
                tables.toSortedMap().mapValues { (_, t) ->
                    val (sheet, palette) = t
                    JsonObject(
                        linkedMapOf(
                            "sheet" to JsonPrimitive(sheet),
                            "palette" to JsonArray(palette.map { JsonPrimitive(Palettes.hex(it)) }),
                        ),
                    )
                },
            )
        }
        if (creator.isNotEmpty()) {
            root["creator"] = JsonObject(
                creator.associateTo(LinkedHashMap()) { f ->
                    val o = linkedMapOf<String, JsonElement>(
                        "styles" to JsonArray(f.styles.map(::JsonPrimitive)),
                        "colours" to JsonPrimitive(f.colours),
                    )
                    if (f.colourNames.isNotEmpty()) o["colourNames"] = JsonArray(f.colourNames.map(::JsonPrimitive))
                    o["layers"] = JsonArray(f.layers.map { row -> JsonArray(row.map(::JsonPrimitive)) })
                    f.id to JsonObject(o)
                },
            )
        }
        // The maps' tileset sheets (CTL-910): each tileset image -> its file here (and the wet one's).
        if (sheets.isNotEmpty()) {
            root["sheets"] = JsonObject(
                sheets.toSortedMap().mapValues { (_, f) ->
                    val o = linkedMapOf<String, JsonElement>("file" to JsonPrimitive(f.first))
                    f.second?.let { o["wet"] = JsonPrimitive(it) }
                    JsonObject(o)
                },
            )
        }
        return json.encodeToString(JsonElement.serializer(), JsonObject(root)) + "\n"
    }

    private fun manifestJson(
        version: Int,
        files: Map<String, ByteArray>,
        inputs: List<InputFile>,
        imageSha: Map<String, String>,
    ): String {
        val fileEntries = files.mapValues { (_, bytes) ->
            JsonObject(linkedMapOf("size" to JsonPrimitive(bytes.size), "sha256" to JsonPrimitive(sha256(bytes))))
        }
        val inputEntries = LinkedHashMap<String, JsonElement>()
        for (input in inputs.sortedBy { it.name }) {
            val o = linkedMapOf<String, JsonElement>()
            input.version?.let { o["version"] = JsonPrimitive(it) }
            o["sha256"] = JsonPrimitive(input.sha256)
            inputEntries[input.name] = JsonObject(o)
        }
        for ((key, sha) in imageSha) inputEntries[key] = JsonObject(mapOf("sha256" to JsonPrimitive(sha)))
        val root = JsonObject(
            linkedMapOf(
                "version" to JsonPrimitive(version),
                "files" to JsonObject(fileEntries),
                "inputs" to JsonObject(inputEntries),
            ),
        )
        return json.encodeToString(JsonElement.serializer(), root) + "\n"
    }

    /**
     * Refuses an output folder inside a git work tree unless it is under a `build/` folder (git-ignored): the
     * atlas is made from pack art and never goes into the repo.
     */
    fun requireOutsideRepo(out: File) {
        val path = out.absoluteFile.normalize()
        var dir: File? = path
        while (dir != null) {
            if (File(dir, ".git").exists()) {
                val inside = path.relativeTo(dir).invariantSeparatorsPath.split('/')
                if ("build" !in inside) {
                    throw AtlasException("${out.path} is inside the git repo ${dir.path}: write the atlas outside it")
                }
                return
            }
            dir = dir.parentFile
        }
    }
}
