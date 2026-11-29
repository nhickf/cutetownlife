package com.creativegrpcx.cutetownlife.tools.atlas

import java.io.File
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.int
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive

/**
 * Fetches a built atlas into the app (`:composeApp:fetchAtlas`): checks `manifest.json` against the SHA-256 pinned
 * in `gradle/atlas.properties`, every file against the manifest, then copies them. Any mismatch fails with the
 * file's name and nothing is copied.
 */
object Fetch {
    private val json = Json { ignoreUnknownKeys = true }

    /**
     * [atlasRoot]: the folder holding `v1/`, `v2/`… (Drive `Assets/Atlas/`); [pinnedManifestSha]: blank while no
     * version is pinned yet (then only the files are checked against the manifest); [into]: replaced wholesale.
     * Returns the names copied.
     */
    fun fetch(atlasRoot: File, version: Int, pinnedManifestSha: String, into: File): List<String> {
        val source = File(atlasRoot, "v$version")
        if (!source.isDirectory) throw AtlasException("atlas v$version not found: ${source.path} is not a folder")
        val manifestFile = File(source, AtlasBuilder.MANIFEST)
        if (!manifestFile.isFile) throw AtlasException("${AtlasBuilder.MANIFEST} is missing in ${source.path}")
        val manifestBytes = manifestFile.readBytes()
        val manifestSha = sha256(manifestBytes)
        if (pinnedManifestSha.isNotBlank() && !manifestSha.equals(pinnedManifestSha.trim(), ignoreCase = true)) {
            throw AtlasException(
                "${AtlasBuilder.MANIFEST}: SHA-256 $manifestSha does not match atlas.manifestSha256 in " +
                    "gradle/atlas.properties ($pinnedManifestSha)",
            )
        }
        val manifest = json.parseToJsonElement(manifestBytes.decodeToString()).jsonObject
        val manifestVersion = manifest["version"]?.jsonPrimitive?.int
        if (manifestVersion != version) {
            throw AtlasException("${AtlasBuilder.MANIFEST}: version $manifestVersion, expected $version")
        }
        val files = manifest["files"]?.jsonObject ?: throw AtlasException("${AtlasBuilder.MANIFEST}: no \"files\"")
        val checked = files.map { (name, entry) ->
            val file = File(source, name)
            if (!file.isFile) throw AtlasException("$name: listed in the manifest but missing in ${source.path}")
            val expected = entry.jsonObject["sha256"]?.jsonPrimitive?.content
            val actual = sha256(file.readBytes())
            if (expected == null || !actual.equals(expected, ignoreCase = true)) {
                throw AtlasException("$name: SHA-256 $actual does not match the manifest ($expected)")
            }
            file
        }
        into.deleteRecursively()
        into.mkdirs()
        for (file in checked + manifestFile) file.copyTo(File(into, file.name), overwrite = true)
        return (checked + manifestFile).map { it.name }
    }
}
