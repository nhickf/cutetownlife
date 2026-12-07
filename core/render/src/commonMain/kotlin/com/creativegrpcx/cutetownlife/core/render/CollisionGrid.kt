package com.creativegrpcx.cutetownlife.core.render

/**
 * Where the player may walk on a map, one cell per tile. A tile is blocked when a collision rectangle covers its
 * centre, or when one of its tiles has the tileset's `blocked` property (water) and no bridge or pier
 * ([TiledMap.walkways]) holds its centre; off the map is blocked too. Also finds the door or interactable at a
 * position.
 */
class CollisionGrid private constructor(private val map: TiledMap, private val blocked: BooleanArray) {
    val width: Int get() = map.width
    val height: Int get() = map.height

    fun isWalkable(tile: Tile): Boolean =
        tile.x in 0 until width && tile.y in 0 until height && !blocked[tile.y * width + tile.x]

    /** The door whose rectangle holds [point], if any. */
    fun doorAt(point: PixelPoint): Door? = map.doors.firstOrNull { point in it.rect }

    /** The door that overlaps [tile], if any. */
    fun doorAt(tile: Tile): Door? = map.rectOf(tile).let { r -> map.doors.firstOrNull { it.rect.intersects(r) } }

    /** The interactable whose rectangle holds [point], if any. */
    fun interactableAt(point: PixelPoint): Interactable? = map.interactables.firstOrNull { point in it.rect }

    /** The interactable that overlaps [tile], if any. */
    fun interactableAt(tile: Tile): Interactable? =
        map.rectOf(tile).let { r -> map.interactables.firstOrNull { it.rect.intersects(r) } }

    companion object {
        fun of(map: TiledMap): CollisionGrid {
            val blocked = BooleanArray(map.width * map.height)
            for (y in 0 until map.height) {
                for (x in 0 until map.width) {
                    val centre = PixelPoint(
                        x * map.tileWidth + map.tileWidth / 2,
                        y * map.tileHeight + map.tileHeight / 2,
                    )
                    val byRect = map.collision.any { centre in it }
                    // A bridge's or a pier's tiles win over the water under them, never over a collision rect.
                    val bridged = map.walkways.any { centre in it.rect }
                    val byTile = !bridged && map.layers.any { layer ->
                        val gid = layer.gid(x, y)
                        val tileset = map.tilesetOf(gid)
                        tileset != null && (gid - tileset.firstGid) in tileset.blocked
                    }
                    blocked[y * map.width + x] = byRect || byTile
                }
            }
            return CollisionGrid(map, blocked)
        }
    }
}
