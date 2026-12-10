package com.creativegrpcx.cutetownlife.feature.world

import com.creativegrpcx.cutetownlife.core.render.CollisionGrid
import com.creativegrpcx.cutetownlife.core.render.TiledMap
import java.io.File
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive

/** The repository's root (docs/plan is there), for the tests that read the real maps in docs/design/maps. */
internal fun designRepoRoot(): File {
    System.getProperty("repoRoot")?.let { return File(it) }
    var dir: File? = File("").absoluteFile
    while (dir != null && !File(dir, "docs/plan").exists()) dir = dir.parentFile
    return dir ?: File("").absoluteFile
}

/** Every real map of the game (docs/design/maps), as the app's resources would give it (CTL-877). */
internal object RealMaps : WorldResources {
    private val dir = File(designRepoRoot(), "docs/design/maps")

    override suspend fun read(path: String): ByteArray = File(dir, path.removePrefix("files/maps/")).readBytes()

    fun map(id: String): TiledMap = TiledMap.parse(id, File(dir, "$id.tmj").readText()).withFestival(null)

    fun grid(map: TiledMap): CollisionGrid = CollisionGrid.of(map)

    /** The names of [id]'s spawns still marked `placeholder=true` (CTL-913: for Nhick to place). */
    fun placeholderSpawns(id: String): Set<String> =
        Json.parseToJsonElement(File(dir, "$id.tmj").readText()).jsonObject.getValue("layers").jsonArray
            .map { it.jsonObject }
            .filter { it["name"]?.jsonPrimitive?.content == "spawns" }
            .flatMap { it["objects"]?.jsonArray.orEmpty() }
            .map { it.jsonObject }
            .filter { o ->
                o["properties"]?.jsonArray.orEmpty().any {
                    val p = it.jsonObject
                    p["name"]?.jsonPrimitive?.content == "placeholder" && p["value"]?.jsonPrimitive?.content == "true"
                }
            }
            .mapNotNull { it["name"]?.jsonPrimitive?.content }
            .toSet()
}

/** The real village's `player-start` spawn as the .tmj writes it, wherever it stands (tests move it). */
internal val PLAYER_START = Regex("\"name\": \"player-start\",\\s*\"x\": -?\\d+(\\.\\d+)?,\\s*\"y\": -?\\d+(\\.\\d+)?,")
