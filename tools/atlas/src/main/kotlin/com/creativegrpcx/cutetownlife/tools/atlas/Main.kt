package com.creativegrpcx.cutetownlife.tools.atlas

import java.io.File
import kotlin.system.exitProcess

private const val USAGE = """Usage:
  build --packs <dir> --our-art <png> --out <dir> [--version N] [--our-art-json <json>] [--sprites <json>]...
        [--maps <dir>]
        Builds atlas version N (default 1) into <dir> (outside the repo), with every pack sheet the maps' tilesets
        name copied beside it (CTL-910; --maps docs/design/maps by default). Defaults, from the repo root:
        --sprites docs/design/atlas/sprites.json --sprites docs/design/atlas/interior-v1.json
        --sprites docs/design/atlas/characters-v1.json --our-art-json docs/design/atlas/our-art-v5.json
  fetch --from <atlas root> --version N --into <dir> [--manifest-sha256 <hex>]
        Verifies <atlas root>/vN against its manifest (and the pinned manifest SHA-256), then copies it into <dir>.
  mapcheck [--maps <dir>] [--needs <json>]
        Checks the maps (CTL-911) against what the game needs of them: missing or doubled spawns, objects and doors,
        blocked paths through doors, buildings without collision, objects off the map, tiles whose sheet isn't
        listed; warns on placeholders. Defaults docs/design/maps and docs/design/maps/needs.json; exits 1 on errors."""

private const val DEFAULT_MAPS = "docs/design/maps"
private const val DEFAULT_OUR_ART_JSON = "docs/design/atlas/our-art-v5.json"
private val DEFAULT_SPRITES = listOf(
    "docs/design/atlas/sprites.json",
    "docs/design/atlas/interior-v1.json",
    "docs/design/atlas/characters-v1.json",
)

fun main(args: Array<String>) {
    try {
        run(args.toList())
    } catch (e: AtlasException) {
        System.err.println("atlas: ${e.message}")
        exitProcess(1)
    }
}

private fun run(args: List<String>) {
    val command = args.firstOrNull() ?: throw AtlasException(USAGE)
    val options = options(args.drop(1))
    fun one(name: String) = options[name]?.last()
    fun required(name: String) = one(name) ?: throw AtlasException("--$name is required\n$USAGE")
    when (command) {
        "build" -> {
            val out = File(required("out"))
            AtlasBuilder.requireOutsideRepo(out)
            val shas = AtlasBuilder.build(
                version = one("version")?.toInt() ?: 1,
                packs = File(required("packs")),
                packSpriteLists = (options["sprites"] ?: DEFAULT_SPRITES).map(::File),
                ourArtJson = File(one("our-art-json") ?: DEFAULT_OUR_ART_JSON),
                ourArtPng = File(required("our-art")),
                out = out,
                maps = File(one("maps") ?: DEFAULT_MAPS).takeIf { it.isDirectory },
            )
            println("Atlas written to ${out.path}")
            val image = readPng(File(out, AtlasBuilder.ATLAS_PNG))
            val used = AtlasBuilder.usedPixels(File(out, AtlasBuilder.ATLAS_JSON).readText())
            val total = image.width.toLong() * image.height
            println("  ${image.width} x ${image.height}, ${used * 100 / total}% used, ${total - used} px free")
            for ((name, sha) in shas) println("  $name  $sha")
            println("Pin it in gradle/atlas.properties: atlas.manifestSha256=${shas.getValue(AtlasBuilder.MANIFEST)}")
        }

        "fetch" -> {
            val copied = Fetch.fetch(
                atlasRoot = File(required("from")),
                version = required("version").toInt(),
                pinnedManifestSha = one("manifest-sha256").orEmpty(),
                into = File(required("into")),
            )
            println("Atlas fetched: ${copied.joinToString()}")
        }

        "mapcheck" -> {
            val report = MapCheck.check(
                File(one("maps") ?: DEFAULT_MAPS),
                File(one("needs") ?: "$DEFAULT_MAPS/needs.json"),
            )
            report.warnings.forEach { println("warning: $it") }
            report.errors.forEach { println("error: $it") }
            println(
                "${report.mapsChecked} maps checked: ${report.errors.size} errors, " +
                    "${report.warnings.size} warnings",
            )
            if (report.errors.isNotEmpty()) exitProcess(1)
        }

        else -> throw AtlasException("unknown command \"$command\"\n$USAGE")
    }
}

private fun options(args: List<String>): Map<String, List<String>> {
    val map = LinkedHashMap<String, MutableList<String>>()
    var i = 0
    while (i < args.size) {
        val key = args[i]
        if (!key.startsWith("--") || i + 1 >= args.size) throw AtlasException("bad option \"$key\"\n$USAGE")
        map.getOrPut(key.removePrefix("--")) { mutableListOf() } += args[i + 1]
        i += 2
    }
    return map
}
