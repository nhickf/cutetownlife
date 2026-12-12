package com.creativegrpcx.cutetownlife.feature.world

/**
 * Tiny maps with the real ids. The village (20 x 6): the start at (1, 2), your house's door at (6, 2) with its
 * spawn at (5, 3), the market's door at (2, 0), the Hardware Store's at (4, 0), the eatery's at (8, 0) and the
 * cooperative's at (9, 0) (their spawns on row 1), a wall at column 10 rows 0..4, plots 0..5 at (12..17, 2) (a new farmer leases 0..3), your stall at
 * (7..8, 4), the standing villagers' spawns (Pilar (3, 3), Ramon (4, 4), Joel (6, 4); CTL-863), the jeep stop at (13..14, 5) with its spawn at (13, 4), the pond at (18..19, 4..5), the river at (0, 5) and the crab traps beside it at (1, 5), the door to the
 * ore row at (11, 0) with its spawn at (11, 1), the butcher's coop door at (9..10, 5) (stand at (10, 4)) and pen gate
 * at (14..15, 0) (stand at (14, 1); CTL-808), the jobs board at (16..17, 0) (stand at (16, 1); CTL-810). Places for
 * the phone's Map (CTL-820): Market (2..3, 0), Cooperative (9, 0), Plaza (7..8, 4), Your farm (12..17, 2). The ore row (12 x 4, CTL-806; in the game the forge and the junkshop
 * stand by the jeep stop and the fund is in the Village Hall): Ramon's forge at (1..2, 0), the junkshop at (5..6, 0),
 * the Village Fund at (9..10, 0), the market board at (10..11, 3) (in the game it is in the Village Hall; stand at
 * (11, 2); CTL-823), the chief desk at (6..7, 3) (stand at (6, 2); CTL-933), the arrival spawn at (1, 2) and the door back at (1, 3). The house (8 x 7): the starter bed at (5..6, 2..3) and chest at (2..3, 2), both movable (CTL-855), the wake spawn at (2, 2) (moved beside the bed), the door at (3, 6) with its spawn at
 * (3, 5). The festival stall slots (CTL-927): slot 0 at (11..12, 5), slot 1 at (3..4, 5). The market, the Hardware Store, the eatery and the cooperative (6 x 6 each): the counter at (2..3, 2), the
 * clerk at (2, 1) (the cooperative's `clerk-animals`), the door spawn at (2, 3) beside the counter, the door at (2, 5).
 */
object TestMaps : WorldResources {
    private val maps = mapOf(
        "village-v1" to map(
            20,
            6,
            spawns = listOf(
                spawn("player-start", 24, 40),
                spawn("house-door", 88, 56),
                spawn("market-door", 40, 24),
                spawn("hardware-door", 72, 24),
                spawn("eatery-door", 136, 24),
                spawn("coop-door", 152, 24),
                spawn("stop-door", 216, 72),
                spawn("ore-door", 184, 24),
                // The standing villagers (CTL-863): Pilar at (3, 3), Ramon at (4, 4), Joel at (6, 4).
                spawn("pilar", 48, 48),
                spawn("ramon", 64, 64),
                spawn("joel", 96, 64),
                // Ivy's post, the health desk (CTL-900): she stands at (9, 2) from 08:00 to 17:00.
                spawn("ivy", 144, 32),
            ),
            doors = listOf(
                door(1, "Your house", 96, 32, "house-1", "door"),
                door(4, "Market", 32, 0, "market", "door"),
                door(5, "Hardware Store", 64, 0, "hardware-store", "door"),
                door(8, "Eatery", 128, 0, "eatery", "door"),
                door(9, "Cooperative", 144, 0, "cooperative", "door"),
                door(11, "Ore row", 176, 0, "ore-row", "door"),
            ),
            collision = listOf(rect(10, 160, 0, 16, 80)),
            objects = (0..5).map { plot(20 + it, it, (12 + it) * 16, 32) } +
                """{"id":30,"name":"Your stall","x":112,"y":64,"width":32,"height":16,
                   "properties":[{"name":"use","type":"string","value":"stall"}]}""" +
                """{"id":31,"name":"Crab traps","x":16,"y":80,"width":16,"height":16,
                   "properties":[{"name":"use","type":"string","value":"traps"}]}""" +
                fishingSpot(32, "Pond", "POND", 288, 64, 32, 32) +
                fishingSpot(33, "River", "RIVER", 0, 80, 16, 16) +
                """{"id":34,"name":"Jeep stop","x":208,"y":80,"width":32,"height":16,
                   "properties":[{"name":"use","type":"string","value":"stop"}]}""" +
                use(35, "Coop", "coop", 144, 80) +
                use(36, "Pen", "pen", 224, 0) +
                use(37, "Jobs board", "jobs", 256, 0) +
                // The festival's objects (CTL-868): shown from 12:00 on a festival day; the table at tile (19, 0)
                // (stand at (18, 1)).
                festival(80, "Bunting", 96, 48, 48, 12, "Deco/Bunting", "bunting") +
                festival(81, "Parol", 144, 48, 16, 16, "Deco/Parol", "parol") +
                festival(82, "Contest table", 304, 0, 16, 16, "Prop/Contest table", "table", use = "contest") +
                // The food cart (CTL-890): tiles (15..16, 3..4); stand at (17, 3).
                festival(83, "Food cart", 240, 48, 32, 32, "Prop/Food cart", "cart", use = "foodcart") +
                // Fix spots (CTL-892): the plaza fence at tile (5, 1) (stand on (5, 1)), the market roof at (7, 3)
                // (stand on (7, 3)).
                fixSpot(90, "plaza-fence", 80, 16) +
                fixSpot(91, "market-roof", 112, 48) +
                // The festival stall slots (CTL-927), placeholders: slot 0 at (11..12, 5) (stand at (11, 4)), slot 1
                // at (3..4, 5).
                festivalStall(95, 0, 176, 80) +
                festivalStall(96, 1, 48, 80) +
                // The traveling jeweler's stand (CTL-929), a placeholder at tiles (12..13, 1); stand at (12, 2).
                jeweler(97, 192, 16),
            places = listOf(
                rect(60, 32, 0, 32, 16, "Market"),
                rect(61, 144, 0, 16, 16, "Cooperative"),
                rect(62, 112, 64, 32, 16, "Plaza"),
                // CTL-1027: the river's place, on its tile (0, 5): the clean-up spot sits on the fishing spot.
                rect(64, 0, 80, 16, 16, "River"),
                rect(63, 192, 32, 96, 16, "Your farm"),
            ),
        ),
        "quarry" to map(
            10,
            8,
            spawns = listOf(spawn("arrive", 40, 72)),
            objects = (0..2).map { rock(40 + it, it, 64 + 32 * it, 32) } +
                """{"id":50,"name":"Exit stop","x":16,"y":80,"width":32,"height":16,
                   "properties":[{"name":"use","type":"string","value":"stop"}]}""" +
                """{"id":51,"name":"Mine cart","x":128,"y":80,"width":24,"height":16,
                   "properties":[{"name":"use","type":"string","value":"cart"}]}""" +
                """{"id":52,"name":"Cave mouth","x":112,"y":96,"width":32,"height":16,
                   "properties":[{"name":"use","type":"string","value":"cave"}]}""",
        ),
        "ore-row" to map(
            12,
            4,
            spawns = listOf(spawn("door", 24, 40)),
            doors = listOf(door(2, "door", 16, 48, "village-v1", "ore-door")),
            objects = listOf(
                use(3, "Blacksmith", "blacksmith", 16, 0),
                use(4, "Junkshop", "junkshop", 80, 0),
                use(5, "Village Fund", "fund", 144, 0),
                use(6, "Market board", "board", 160, 48),
                // The Village Hall's chief desk (CTL-933's Projects button), at (6..7, 3); stand at (6, 2).
                use(7, "Chief desk", "chief-desk", 96, 48),
            ),
        ),
        "house-1" to map(
            8,
            7,
            spawns = listOf(spawn("door", 56, 88), spawn("wake", 40, 40)),
            doors = listOf(door(2, "door", 48, 96, "village-v1", "house-door")),
            // The starter bed and chest as gen_interior.py writes them (`movable`: the player's placements replace
            // them, CTL-855) with their colliders.
            collision = listOf(rect(4, 80, 48, 27, 16), rect(5, 33, 32, 30, 16)),
            objects = listOf(
                """{"id":3,"name":"bed","x":80,"y":32,"width":27,"height":32,"properties":[
                   {"name":"sprite","type":"string","value":"interior/bed-metal"},
                   {"name":"use","type":"string","value":"sleep"},{"name":"movable","type":"bool","value":true}]}""",
                """{"id":7,"name":"storage chest","x":33,"y":30,"width":30,"height":18,"properties":[
                   {"name":"sprite","type":"string","value":"interior/chest-wood"},
                   {"name":"use","type":"string","value":"storage"},{"name":"movable","type":"bool","value":true}]}""",
            ),
        ),
        // D-804's ladder (CTL-828): the bigger rooms after each house upgrade.
        "house-2" to map(
            11,
            8,
            spawns = listOf(spawn("door", 88, 104), spawn("wake", 136, 56)),
            doors = listOf(door(2, "door", 80, 112, "village-v1", "house-door")),
        ),
        "house-3" to map(
            14,
            9,
            spawns = listOf(spawn("door", 72, 120), spawn("wake", 168, 56)),
            doors = listOf(door(2, "door", 64, 128, "village-v1", "house-door")),
        ),
        // The Village Hall's room (CTL-904: the wedding's place, anywhere inside).
        "village-hall" to map(
            8,
            6,
            spawns = listOf(spawn("door", 56, 72)),
            doors = listOf(door(2, "door", 48, 80, "village-v1", "house-door")),
        ),
        "market" to room("WHOLESALE_MARKET", "market-door"),
        "hardware-store" to room("HARDWARE_STORE", "hardware-door"),
        "eatery" to room("EATERY", "eatery-door"),
        // Two counters (CTL-812): the animals counter at (2..3, 2) and the bank window at (5..6, 2).
        "cooperative" to room(
            "COOP_ANIMALS",
            "coop-door",
            clerk = "clerk-animals",
            width = 8,
            more = listOf(counter(8, "COOP_BANK", 80, 32)),
            moreSpawns = listOf(spawn("clerk-bank", 88, 24)),
        ),
    )

    private fun counter(id: Int, shop: String, x: Int, y: Int) =
        """{"id":$id,"name":"counter","x":$x,"y":$y,"width":32,"height":16,"properties":[
           {"name":"use","type":"string","value":"shop"},{"name":"shop","type":"string","value":"$shop"}]}"""

    private fun room(
        shop: String,
        back: String,
        clerk: String = "clerk",
        width: Int = 6,
        more: List<String> = emptyList(),
        moreSpawns: List<String> = emptyList(),
    ) = map(
        width,
        6,
        spawns = listOf(spawn("door", 40, 56), spawn(clerk, 40, 24)) + moreSpawns,
        doors = listOf(door(6, "door", 32, 80, "village-v1", back)),
        objects = listOf(counter(7, shop, 32, 32)) + more,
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
        places: List<String> = emptyList(),
    ): String {
        fun group(name: String, items: List<String>) =
            """{"type":"objectgroup","name":"$name","objects":[${items.joinToString(",")}]}"""
        val layers = listOf(
            group("spawns", spawns),
            group("doors", doors),
            group("collision", collision),
            group("objects", objects),
            group("places", places),
        ).joinToString(",")
        return """{"width":$width,"height":$height,"tilewidth":16,"tileheight":16,"tilesets":[],"layers":[$layers]}"""
    }

    private fun spawn(name: String, x: Int, y: Int) = """{"id":0,"name":"$name","x":$x,"y":$y}"""

    private fun rect(id: Int, x: Int, y: Int, w: Int, h: Int, name: String = "") =
        """{"id":$id,"name":"$name","x":$x,"y":$y,"width":$w,"height":$h}"""

    private fun plot(id: Int, index: Int, x: Int, y: Int) =
        """{"id":$id,"name":"Plot ${index + 1}","x":$x,"y":$y,"width":16,"height":16,"properties":[
            {"name":"use","type":"string","value":"plot"},{"name":"plot","type":"int","value":$index}]}"""

    private fun use(id: Int, name: String, use: String, x: Int, y: Int) =
        """{"id":$id,"name":"$name","x":$x,"y":$y,"width":32,"height":16,"properties":[
            {"name":"use","type":"string","value":"$use"}]}"""

    private fun rock(id: Int, node: Int, x: Int, y: Int) =
        """{"id":$id,"name":"Rock ${node + 1}","x":$x,"y":$y,"width":16,"height":16,"properties":[
            {"name":"use","type":"string","value":"rock"},{"name":"node","type":"int","value":$node}]}"""

    private fun festivalStall(id: Int, slot: Int, x: Int, y: Int) =
        """{"id":$id,"name":"Festival stall ${slot + 1}","type":"festivalstall","x":$x,"y":$y,"width":32,
            "height":16,"properties":[{"name":"use","type":"string","value":"festivalstall"},
            {"name":"slot","type":"int","value":$slot},{"name":"festival","type":"string","value":"stall"},
            {"name":"placeholder","type":"bool","value":true}]}"""

    private fun jeweler(id: Int, x: Int, y: Int) =
        """{"id":$id,"name":"Jeweler","type":"jeweler","x":$x,"y":$y,"width":32,
            "height":16,"properties":[{"name":"use","type":"string","value":"jeweler"},
            {"name":"festival","type":"string","value":"cart"},
            {"name":"placeholder","type":"bool","value":true}]}"""

    private fun fixSpot(id: Int, spot: String, x: Int, y: Int) =
        """{"id":$id,"name":"Fix: $spot","type":"fix","x":$x,"y":$y,"width":16,"height":16,"properties":[
            {"name":"use","type":"string","value":"fix"},{"name":"spot","type":"string","value":"$spot"}]}"""

    private fun fishingSpot(id: Int, name: String, spot: String, x: Int, y: Int, w: Int, h: Int) =
        """{"id":$id,"name":"$name","x":$x,"y":$y,"width":$w,"height":$h,"properties":[
            {"name":"use","type":"string","value":"fish"},{"name":"spot","type":"string","value":"$spot"}]}"""

    private fun festival(
        id: Int,
        name: String,
        x: Int,
        y: Int,
        w: Int,
        h: Int,
        sprite: String,
        kind: String,
        use: String? = null,
    ) = """{"id":$id,"name":"$name","x":$x,"y":$y,"width":$w,"height":$h,"properties":[
            {"name":"sprite","type":"string","value":"$sprite"},{"name":"festival","type":"string","value":"$kind"}""" +
        (
            if (use !=
                null
            ) {
                """,{"name":"use","type":"string","value":"$use"},{"name":"at","type":"string","value":"plaza"}"""
            } else {
                ""
            }
            ) +
        "]}"

    private fun door(id: Int, name: String, x: Int, y: Int, target: String, spawn: String) =
        """{"id":$id,"name":"$name","x":$x,"y":$y,"width":16,"height":16,"properties":[
            {"name":"target_map","type":"string","value":"$target"},
            {"name":"target_spawn","type":"string","value":"$spawn"}]}"""
}
