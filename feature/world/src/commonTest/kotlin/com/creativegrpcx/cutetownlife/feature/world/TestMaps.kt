package com.creativegrpcx.cutetownlife.feature.world

/**
 * Two tiny maps with the real ids. The village (20 x 6): the start at (1, 2), your house's door at (6, 2) with its
 * spawn at (5, 3), a wall at column 10 rows 0..4, plots 0..5 at (12..17, 2) (a new farmer leases 0..3). The house
 * (8 x 7): a bed at (6..7, 2..3), the wake spawn at (2, 2), the door at (3, 6) with its spawn at (3, 5).
 */
object TestMaps : WorldResources {
    private val maps = mapOf(
        "village-v1" to map(
            20,
            6,
            spawns = listOf(spawn("player-start", 24, 40), spawn("house-door", 88, 56)),
            doors = listOf(door(1, "Your house", 96, 32, "house-1", "door")),
            collision = listOf(rect(10, 160, 0, 16, 80)),
            objects = (0..5).map { plot(20 + it, it, (12 + it) * 16, 32) },
        ),
        "house-1" to map(
            8,
            7,
            spawns = listOf(spawn("door", 56, 88), spawn("wake", 40, 40)),
            doors = listOf(door(2, "door", 48, 96, "village-v1", "house-door")),
            objects = listOf(
                """{"id":3,"name":"bed","x":96,"y":32,"width":27,"height":32,
                   "properties":[{"name":"use","type":"string","value":"sleep"}]}""",
            ),
        ),
    )

    override suspend fun read(path: String): ByteArray {
        val id = path.removePrefix("files/maps/").removeSuffix(".tmj")
        return (maps[id] ?: error("no file $path")).encodeToByteArray()
    }

    private fun map(
        width: Int,
        height: Int,
        spawns: List<String>,
        doors: List<String> = emptyList(),
        collision: List<String> = emptyList(),
        objects: List<String> = emptyList(),
    ): String {
        fun group(name: String, items: List<String>) =
            """{"type":"objectgroup","name":"$name","objects":[${items.joinToString(",")}]}"""
        val layers = listOf(
            group("spawns", spawns),
            group("doors", doors),
            group("collision", collision),
            group("objects", objects),
        ).joinToString(",")
        return """{"width":$width,"height":$height,"tilewidth":16,"tileheight":16,"tilesets":[],"layers":[$layers]}"""
    }

    private fun spawn(name: String, x: Int, y: Int) = """{"id":0,"name":"$name","x":$x,"y":$y}"""

    private fun rect(id: Int, x: Int, y: Int, w: Int, h: Int) =
        """{"id":$id,"name":"","x":$x,"y":$y,"width":$w,"height":$h}"""

    private fun plot(id: Int, index: Int, x: Int, y: Int) =
        """{"id":$id,"name":"Plot ${index + 1}","x":$x,"y":$y,"width":16,"height":16,"properties":[
            {"name":"use","type":"string","value":"plot"},{"name":"plot","type":"int","value":$index}]}"""

    private fun door(id: Int, name: String, x: Int, y: Int, target: String, spawn: String) =
        """{"id":$id,"name":"$name","x":$x,"y":$y,"width":16,"height":16,"properties":[
            {"name":"target_map","type":"string","value":"$target"},
            {"name":"target_spawn","type":"string","value":"$spawn"}]}"""
}
