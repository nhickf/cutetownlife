package com.creativegrpcx.cutetownlife.feature.world

import com.creativegrpcx.cutetownlife.core.model.Clock
import com.creativegrpcx.cutetownlife.core.render.CollisionGrid
import com.creativegrpcx.cutetownlife.core.render.Interactable
import com.creativegrpcx.cutetownlife.core.render.Tile
import com.creativegrpcx.cutetownlife.core.render.TiledMap
import java.io.File
import kotlin.test.Test
import kotlin.test.assertNotNull
import kotlin.test.assertTrue

/**
 * CTL-871: Nhick found a counter he couldn't walk up to ("the shop is blocked by the furniture"). Over every interior
 * in docs/design/maps (the rooms whose `door` spawn leads back to the village), from that spawn on the real collision
 * grid: the tile in front of each counter, across it from the shopkeeper's spawn (`clerk*`, the Chief's `chief`), is
 * walkable, walked to, and the context button there reaches that counter; and every interaction spot (counters, the
 * board, the fund, the bed and the chest) is the button's target from some tile the walk reaches.
 */
class InteriorPathsTest {
    private val maps: List<TiledMap> = File(repoRoot(), "docs/design/maps")
        .listFiles { f -> f.extension == "tmj" }!!
        .sortedBy { it.name }
        .map { TiledMap.parse(it.nameWithoutExtension, it.readText()).withFestival(null) }
        .filter { map -> DOOR in map.spawns && map.doors.any { it.targetMap == VILLAGE } }

    private fun repoRoot(): File {
        System.getProperty("repoRoot")?.let { return File(it) }
        var dir: File? = File("").absoluteFile
        while (dir != null && !File(dir, "docs/plan").exists()) dir = dir.parentFile
        return dir ?: File("").absoluteFile
    }

    private fun TiledMap.doorTile(): Tile = tileAt(spawns.getValue(DOOR))

    private fun TiledMap.walk(to: Tile): List<Tile>? = findPath(CollisionGrid.of(this), doorTile(), to)

    /** Every walkable tile the door's spawn reaches, 4-way. */
    private fun TiledMap.reached(): Set<Tile> {
        val grid = CollisionGrid.of(this)
        val seen = mutableSetOf(doorTile())
        val queue = ArrayDeque(seen)
        while (queue.isNotEmpty()) {
            val t = queue.removeFirst()
            listOf(Tile(t.x - 1, t.y), Tile(t.x + 1, t.y), Tile(t.x, t.y - 1), Tile(t.x, t.y + 1))
                .filter { grid.isWalkable(it) && it !in seen }
                .forEach {
                    seen += it
                    queue += it
                }
        }
        return seen
    }

    private fun TiledMap.reachTarget(tile: Tile): Interactable? = inReach(this, tile, NOON)?.interactable

    @Test
    fun theRealInteriorsAreAllHere() {
        val ids = maps.map { it.id }.toSet()
        listOf("market", "hardware-store", "cooperative", "eatery", "village-hall", "house-1", "house-2", "house-3")
            .forEach { assertTrue(it in ids, "$it is checked") }
    }

    @Test
    fun theTileInFrontOfEachCounterIsWalkedToFromTheDoor() {
        val failures = mutableListOf<String>()
        for (map in maps) {
            for ((name, spawn) in map.spawns.filter { (n, _) -> n.startsWith("clerk") || n == "chief" }) {
                // The counter the shopkeeper stands behind: the one below them, across their column.
                val counter = assertNotNull(
                    map.interactables
                        .filter { spawn.x in it.rect.x until it.rect.right && it.rect.bottom > spawn.y }
                        .minByOrNull { it.rect.y },
                    "${map.id}: a counter in front of $name",
                )
                val front = Tile(spawn.x / map.tileWidth, (counter.rect.bottom + map.tileHeight - 1) / map.tileHeight)
                val path = map.walk(front)
                when {
                    !CollisionGrid.of(map).isWalkable(front) ->
                        failures +=
                            "${map.id}: the tile in front of ${counter.name} ($front, across from $name) is blocked"

                    path == null -> failures += "${map.id}: no walk from the door to $front in front of ${counter.name}"

                    map.reachTarget(front)?.id != counter.id ->
                        failures += "${map.id}: at $front the button reaches ${map.reachTarget(front)?.name}, " +
                            "not ${counter.name}"
                }
            }
        }
        assertTrue(failures.isEmpty(), failures.joinToString("\n"))
    }

    @Test
    fun everyInteractionSpotIsTheButtonsTargetFromATileTheDoorReaches() {
        val failures = mutableListOf<String>()
        for (map in maps) {
            val reached = map.reached()
            for (thing in map.interactables) {
                if (reached.none { map.reachTarget(it)?.id == thing.id }) {
                    failures += "${map.id}: ${thing.name} (${thing.kind}) can't be reached from the door"
                }
            }
        }
        assertTrue(failures.isEmpty(), failures.joinToString("\n"))
    }

    private companion object {
        const val DOOR = "door"
        const val VILLAGE = "village-v1"
        val NOON: Clock = Clock.at(12, 0)
    }
}
