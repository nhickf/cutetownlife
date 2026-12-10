package com.creativegrpcx.cutetownlife.feature.world

import com.creativegrpcx.cutetownlife.core.render.CollisionGrid
import com.creativegrpcx.cutetownlife.core.render.TiledMap
import java.io.File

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
}

/** The real village's `player-start` spawn as the .tmj writes it, wherever it stands (tests move it). */
internal val PLAYER_START = Regex("\"name\": \"player-start\",\\s*\"x\": -?\\d+(\\.\\d+)?,\\s*\"y\": -?\\d+(\\.\\d+)?,")
