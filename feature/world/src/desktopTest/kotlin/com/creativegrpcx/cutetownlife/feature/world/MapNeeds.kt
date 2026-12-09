@file:Suppress("ktlint:standard:max-line-length")

package com.creativegrpcx.cutetownlife.feature.world

import com.creativegrpcx.cutetownlife.core.model.FixSpots
import com.creativegrpcx.cutetownlife.core.sim.Balance
import com.creativegrpcx.cutetownlife.core.sim.FIND_PLACES
import com.creativegrpcx.cutetownlife.core.sim.FishingSpot
import kotlinx.serialization.ExperimentalSerializationApi
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put

/**
 * CTL-911: what each map needs for the game to work, generated from the code (spawns, objects, doors, places and
 * bridges the code reads by name or property). The names come from the code's own constants wherever there are any,
 * so a rename in the code changes this list, and the test that renders it (MapNeedsTest) fails until
 * docs/design/maps/needs.json and NEEDS.md are regenerated. tools/atlas's map check reads needs.json.
 */
@OptIn(ExperimentalSerializationApi::class)
internal object MapNeeds {
    /** One thing a map must hold; matched like tools/atlas's check does: layer, then every given key. */
    data class Need(
        val layer: String,
        val name: String? = null,
        val type: String? = null,
        val properties: Map<String, String> = emptyMap(),
        val purpose: String,
        val building: String?,
        val tiles: Pair<Int, Int> = 1 to 1,
        val many: Boolean = false,
    ) {
        /** How a need is matched, in a few words (NEEDS.md's Match column). */
        val match: String
            get() = buildList {
                name?.let { add("name = $it") }
                type?.let { add("type = $it") }
                properties.forEach { (k, v) -> add("$k = $v") }
            }.joinToString(", ")

        /** The need's short title (NEEDS.md's Need column). */
        val title: String
            get() = when {
                layer == "doors" -> "door to ${properties["target_map"]}"
                layer == "objects" -> properties.entries.joinToString(" ") { it.value }
                else -> name ?: type.orEmpty()
            }
    }

    data class MapSpec(val map: String, val kind: String, val needs: List<Need>)

    private fun spawn(name: String, purpose: String, building: String?) =
        Need("spawns", name = name, purpose = purpose, building = building)

    private fun obj(
        purpose: String,
        building: String?,
        tiles: Pair<Int, Int>,
        vararg properties: Pair<String, String>,
        name: String? = null,
    ) = Need(
        "objects",
        name = name,
        properties = linkedMapOf(*properties),
        purpose = purpose,
        building = building,
        tiles = tiles,
    )

    private fun door(target: String, spawn: String, purpose: String, building: String?) = Need(
        "doors",
        properties = linkedMapOf("target_map" to target, "target_spawn" to spawn),
        purpose = purpose,
        building = building,
    )

    private fun place(name: String, purpose: String, building: String?, tiles: Pair<Int, Int>) =
        Need("places", name = name, purpose = purpose, building = building, tiles = tiles)

    /** The FIND places' sizes in tiles, for a placeholder (the map's River and Fishing dock today). */
    private val FIND_PLACE_TILES = mapOf("River" to (4 to 48), "Fishing dock" to (8 to 9))

    private val marketDoor = Haunt.MARKET.dest.spawn!!
    private val hardwareDoor = Haunt.HARDWARE.dest.spawn!!
    private val coopDoor = Haunt.COOPERATIVE.dest.spawn!!
    private val eateryDoor = Haunt.EATERY_COUNTER.dest.spawn!!
    private val hallDoor = Haunt.HALL.dest.spawn!!

    /** Village spawns that the schedules' haunts walk to (the ones that aren't a door), with who goes there. */
    private fun scheduleSpawns(): List<Need> = Haunt.entries
        .filter { it.dest.spawn != null && it.dest.room == null }
        .groupBy { it.dest.spawn!! }
        .map { (at, haunts) ->
            val what = haunts.joinToString("; ") { "${it.name} (${it.dest.label})" }
            spawn(at, "Where villagers stand: $what (Schedules.kt Haunt, Dest.spawn).", "Village")
        }

    private val village: List<Need> = buildList {
        add(
            spawn(
                WorldViewModel.VILLAGE_START,
                "Where a new game and a wake-up in the village start (WorldViewModel VILLAGE_START).",
                "Village",
            ),
        )
        add(
            spawn(
                CAT_SPAWN,
                "The house door's tile: where you come out of your house, and where the cat's bed goes (Ambient.kt CAT_SPAWN).",
                "Your house",
            ),
        )
        add(spawn(marketDoor, "Where you stand coming out of the market (Schedules.kt Haunt.MARKET).", "Market"))
        add(spawn(hardwareDoor, "Where you stand coming out of the Hardware Store (Haunt.HARDWARE).", "Hardware Store"))
        add(spawn(coopDoor, "Where you stand coming out of the cooperative (Haunt.COOPERATIVE).", "Cooperative"))
        add(spawn(eateryDoor, "Where you stand coming out of the eatery (Haunt.EATERY_COUNTER).", "Eatery"))
        add(spawn(hallDoor, "Where you stand coming out of the Village Hall (Haunt.HALL).", "Village Hall"))
        add(
            spawn(
                STOP_SPAWN,
                "Where you land back in the village from the quarry, by the jeep stop (Quarry.kt STOP_SPAWN).",
                "Jeep stop",
            ),
        )
        addAll(scheduleSpawns())
        SCHEDULED_VILLAGERS.forEach {
            add(
                spawn(
                    "home-$it",
                    "Where $it walks off to at night: their home (Schedules.kt, NeighbourPlaces homes).",
                    "Village",
                ),
            )
        }
        for (i in 1..NEIGHBOUR_STALLS) {
            add(
                spawn(
                    "nb-stall-$i",
                    "Stall $i of $NEIGHBOUR_STALLS where an AI neighbour tends a stall (Neighbours.kt stallOf).",
                    "Plaza",
                ),
            )
        }
        for (i in 1..NEIGHBOUR_HOMES) {
            add(
                spawn(
                    "nb-home-$i",
                    "Home spot $i of $NEIGHBOUR_HOMES where an AI neighbour goes at night (Neighbours.kt homeOf).",
                    "Village",
                ),
            )
        }
        add(spawn("nb-farm", "Where AI neighbours work the field (Neighbours.kt AT_FARM).", "Farm"))
        add(spawn("nb-animals", "Where AI neighbours tend animals (Neighbours.kt AT_ANIMALS).", "Animal pens"))
        add(spawn("nb-jobs", "Where AI neighbours take side jobs (Neighbours.kt AT_JOBS).", "Jobs board"))
        add(spawn("nb-pond", "Where AI neighbours fish the pond (Neighbours.kt AT_POND).", "Pond"))
        add(spawn("nb-river", "Where AI neighbours fish the river (Neighbours.kt AT_RIVER).", "River"))
        add(spawn("nb-pier", "Where AI neighbours fish from the pier (Neighbours.kt AT_PIER).", "Fishing dock"))

        for (i in 0 until Balance.DEFAULT.cityPlotCap) {
            add(
                obj(
                    "Farm plot $i: the player's plot $i once leased (Farming.kt PLOT; Tunables.cityPlotCap is the most a player can lease).",
                    "Farm",
                    1 to 1,
                    "use" to PLOT,
                    "plot" to i.toString(),
                ),
            )
        }
        add(obj("Your market stall: the stall sheet (Selling.kt STALL).", "Plaza", 2 to 1, "use" to STALL))
        add(
            obj(
                "Fishing in the pond (Fishing.kt FISH; FishingSpot.POND). The rectangle is the water the rod can cast into.",
                "Pond",
                10 to 11,
                "use" to FISH,
                "spot" to FishingSpot.POND.name,
            ),
        )
        add(
            obj(
                "Fishing in the river (FishingSpot.RIVER; needs Fishing 2 and the bangka). The rectangle is the river's water.",
                "River",
                6 to 48,
                "use" to FISH,
                "spot" to FishingSpot.RIVER.name,
            ),
        )
        add(
            obj(
                "The crab traps' sheet; neighbours walk to it by its name (Fishing.kt TRAPS, Neighbours.kt AT_TRAPS).",
                "River bank",
                1 to 1,
                "use" to TRAPS,
                name = "Crab traps",
            ),
        )
        add(obj("The jeep stop: the trip sheet to the quarry (Quarry.kt STOP).", "Jeep stop", 2 to 1, "use" to STOP))
        add(
            obj(
                "Ramon's forge: smelting and jewelry; neighbours walk to it by its name (Ore.kt BLACKSMITH, AT_FORGE).",
                "Forge",
                2 to 1,
                "use" to BLACKSMITH,
                name = "Blacksmith",
            ),
        )
        add(
            obj(
                "Joel's junkshop: selling ore; neighbours walk to it by its name (Ore.kt JUNKSHOP, AT_JUNKSHOP).",
                "Junkshop",
                2 to 1,
                "use" to JUNKSHOP,
                name = "Junkshop",
            ),
        )
        add(
            obj(
                "The coop door: Carmen's animal counter and feeding the coop (Animals.kt COOP; Ambient.kt puts the chickens within 3 tiles).",
                "Coop",
                2 to 1,
                "use" to COOP,
            ),
        )
        add(obj("The pen gate: feeding and butchering the pigs (Animals.kt PEN).", "Pen", 2 to 1, "use" to PEN))
        add(obj("The jobs board: side-job shifts (Jobs.kt JOBS).", "Jobs board", 2 to 1, "use" to JOBS))
        add(
            obj(
                "The festival contest table on the plaza; shown only on a festival day (Festival.kt CONTEST, `at` plaza).",
                "Plaza",
                2 to 2,
                "use" to CONTEST,
                "at" to "plaza",
            ),
        )
        add(
            obj(
                "The festival food cart on the plaza's east edge; shown from 12:00 on a festival day (FoodCart.kt, Festival.kt FOOD_CART).",
                "Plaza",
                2 to 2,
                "use" to FOOD_CART,
            ),
        )
        add(
            obj(
                "The traveling jeweler's stand on the plaza (32 x 16, a placeholder drawn as Prop/Jeweler stand); shown from 12:00 on a festival day with the food cart (Jeweler.kt JEWELER).",
                "Plaza",
                2 to 1,
                "use" to JEWELER,
                "festival" to "cart",
            ),
        )
        add(
            obj(
                "The Hall of Fame on the plaza (48 x 32, a placeholder drawn as Prop/Hall of Fame); plaques, CTL-949.",
                "Plaza",
                3 to 2,
                "use" to HALL_OF_FAME,
            ),
        )
        (0 until Balance.DEFAULT.festivalStalls.slots).forEach { slot ->
            add(
                obj(
                    "Festival stall ${slot + 1} on the plaza: players rent it on a festival afternoon, an NPC vendor stands at it otherwise; shown while the food cart is (FestivalStall.kt FESTIVAL_STALL).",
                    "Plaza",
                    2 to 1,
                    "use" to FESTIVAL_STALL,
                    "slot" to "$slot",
                    "festival" to "stall",
                ),
            )
        }
        FixSpots.ALL.forEach {
            add(
                obj(
                    "Fix request spot \"${it.name}\": the repair you do for ${it.requester} (Requests.kt FIX, core:model FixSpots).",
                    "Village",
                    1 to 1,
                    "use" to FIX,
                    "spot" to it.id,
                ),
            )
        }

        add(
            door(
                "house-1",
                "door",
                "Your house's door. House.kt withHouse also reads upgraded_map (house-2), upgraded_map_2 (house-3), " +
                    "upgraded_sprite, upgraded_sprite_2 and upgraded_door_x_2 from the house's sprite and this door.",
                "Your house",
            ),
        )
        add(door("hardware-store", "door", "The Hardware Store's door.", "Hardware Store"))
        add(door("market", "door", "The market's door.", "Market"))
        add(door("cooperative", "door", "The cooperative's door.", "Cooperative"))
        add(door("eatery", "door", "The eatery's door.", "Eatery"))
        add(door("village-hall", "door", "The Village Hall's door.", "Village Hall"))

        add(
            place(
                PLAZA,
                "The plaza: the Map app's stall count and the ambient cat, dog and birds (PhoneMap.kt PLAZA, Ambient.kt).",
                "Plaza",
                28 to 12,
            ),
        )
        add(
            place(
                "Market",
                "The Map app's card with the market's hours (PhoneMap.kt PLACE_COUNTERS).",
                "Market",
                6 to 6,
            ),
        )
        add(
            place(
                "Hardware Store",
                "The Map app's card with the Hardware Store's hours (PhoneMap.kt PLACE_COUNTERS).",
                "Hardware Store",
                7 to 8,
            ),
        )
        add(
            place(
                "Eatery",
                "The Map app's card with the eatery's hours (PhoneMap.kt PLACE_COUNTERS).",
                "Eatery",
                6 to 7,
            ),
        )
        add(
            place(
                "Cooperative",
                "The Map app's card with the cooperative's hours (PhoneMap.kt PLACE_COUNTERS).",
                "Cooperative",
                9 to 8,
            ),
        )
        add(place("Your farm", "The Map app draws it as a field (PhoneMap.kt placeKind).", "Farm", 16 to 20))
        add(
            place(
                Haunt.PLAYGROUND.dest.place!!,
                "Where Joy takes the children after school: its walkable tile nearest the centre (Schedules.kt Haunt.PLAYGROUND).",
                "Playground",
                5 to 5,
            ),
        )
        // Lost things (CTL-957): a FIND request names one of these places; the ones not listed above get their own need.
        FIND_PLACES.filter { name -> none { it.layer == "places" && it.name == name } }.forEach { name ->
            add(
                place(
                    name,
                    "Where a villager's lost thing is found: a FIND request's place (core:sim Requests.kt FIND_PLACES).",
                    name,
                    FIND_PLACE_TILES[name] ?: (4 to 4),
                ),
            )
        }

        add(
            Need(
                "bridges",
                type = "bridge",
                purpose = "Walkable bridge over the river: walking and the tricycle's road (core:render walkways, Ambient.kt).",
                building = "Bridge",
                tiles =
                    6 to 3,
            ),
        )
        add(
            Need(
                "bridges",
                type = "pier",
                purpose = "Walkable fishing pier; the coast spot is fished from it (core:render walkways, nb-pier).",
                building = "Fishing dock",
                tiles =
                    2 to 7,
            ),
        )
    }

    private val quarry: List<Need> = buildList {
        add(spawn(QUARRY_SPAWN, "Where you stand when the trip arrives (Quarry.kt QUARRY_SPAWN).", "Quarry"))
        for (i in 0 until Balance.DEFAULT.mining.nodesPerDay) {
            add(
                obj(
                    "Rock node $i of ${Balance.DEFAULT.mining.nodesPerDay} (Tunables.mining.nodesPerDay): MineNode (Quarry.kt ROCK).",
                    "Quarry",
                    1 to 1,
                    "use" to ROCK,
                    "node" to i.toString(),
                ),
            )
        }
        add(obj("The quarry exit: the trip back to the village (Quarry.kt STOP).", "Quarry", 2 to 1, "use" to STOP))
        add(obj("The mine cart: quarry storage (Quarry.kt CART).", "Quarry", 2 to 1, "use" to CART))
        add(obj("The cave mouth: enter the cave (Cave.kt CAVE).", "Quarry", 2 to 1, "use" to CAVE))
    }

    private fun counterRoom(
        map: String,
        counters: List<Counter>,
        back: String,
        building: String,
        tiles: Pair<Int, Int>,
    ) = MapSpec(
        map,
        "interior",
        buildList {
            add(spawn("door", "Where you stand coming in from the village.", building))
            counters.map { it.clerkSpawn }.distinct().forEach {
                add(
                    spawn(
                        it,
                        "Where the shopkeeper stands behind the counter (Shops.kt Counter.clerkSpawn).",
                        building,
                    ),
                )
            }
            counters.forEach {
                add(
                    obj(
                        "The ${it.name} counter: the talk box and its sheet (Shops.kt SHOP, Counter.$it).",
                        building,
                        tiles,
                        "use" to SHOP,
                        "shop" to it.name,
                    ),
                )
            }
            if (map == "cooperative") {
                add(
                    obj(
                        "The Rainy Day Bazaar's contest table (Festival.kt CONTEST, `at` indoor); shown on that festival day only.",
                        building,
                        2 to 2,
                        "use" to CONTEST,
                        "at" to "indoor",
                    ),
                )
            }
            add(door("village-v1", back, "The way out: back to the village door spawn $back.", building))
        },
    )

    private fun house(level: Int) = MapSpec(
        "house-$level",
        "interior",
        listOf(
            spawn("door", "Where you stand coming in from the village.", "Your house"),
            spawn(
                WorldViewModel.WAKE_SPAWN,
                "Where you wake up (WorldViewModel WAKE_SPAWN): beside the bed.",
                "Your house",
            ),
            obj(
                "The starter bed, a `movable` piece: Decorate placements replace it (Furniture.kt, FurnitureKind.BED); Sleep ends the day.",
                "Your house",
                2 to 2,
                "use" to "sleep",
                "movable" to "true",
            ),
            obj(
                "The starter chest, a `movable` piece: Decorate placements replace it (FurnitureKind.CHEST); opens the storage sheet.",
                "Your house",
                2 to 2,
                "use" to "storage",
                "movable" to "true",
            ),
            door("village-v1", CAT_SPAWN, "The way out: back to the village's $CAT_SPAWN spawn.", "Your house"),
        ),
    )

    private val hall = MapSpec(
        "village-hall",
        "interior",
        listOf(
            spawn("door", "Where you stand coming in from the village.", "Village Hall"),
            spawn(
                Haunt.CHIEF.roomSpawn!!,
                "Where the Chief stands at the desk (Quarry.kt CHIEF_DESK): Rosa in her hours (Schedules.kt Haunt.CHIEF).",
                "Village Hall",
            ),
            obj(
                "The Chief's desk: the quarry pass sheet (Quarry.kt CHIEF_DESK).",
                "Village Hall",
                3 to 2,
                "use" to CHIEF_DESK,
            ),
            obj(
                "The records shelf: the village fund's sell and donate sheet (Ore.kt FUND).",
                "Village Hall",
                2 to 1,
                "use" to FUND,
            ),
            obj(
                "The marketplace board: orders and contracts (MarketBoard.kt MARKET_BOARD).",
                "Village Hall",
                1 to 2,
                "use" to MARKET_BOARD,
            ),
            door("village-v1", hallDoor, "The way out: back to the village's $hallDoor spawn.", "Village Hall"),
        ),
    )

    /** Every map's needs: the village, the quarry, then the interiors alphabetically. */
    val maps: List<MapSpec> = listOf(
        MapSpec("village-v1", "village", village),
        MapSpec("quarry", "outdoor", quarry),
        counterRoom("cooperative", listOf(Counter.COOP_ANIMALS, Counter.COOP_BANK), coopDoor, "Cooperative", 3 to 2),
        counterRoom("eatery", listOf(Counter.EATERY), eateryDoor, "Eatery", 3 to 2),
        counterRoom("hardware-store", listOf(Counter.HARDWARE_STORE), hardwareDoor, "Hardware Store", 3 to 2),
        house(1),
        house(2),
        house(3),
        counterRoom("market", listOf(Counter.WHOLESALE_MARKET), marketDoor, "Market", 4 to 3),
        hall,
    )

    private val pretty = Json {
        prettyPrint = true
        prettyPrintIndent = "  "
    }

    private fun Need.toJson(): JsonObject = buildJsonObject {
        put("layer", layer)
        name?.let { put("name", it) }
        type?.let { put("type", it) }
        if (properties.isNotEmpty()) {
            put("properties", buildJsonObject { properties.forEach { (k, v) -> put(k, v) } })
        }
        put("for", purpose)
        put("building", building?.let { JsonPrimitive(it) } ?: JsonNull)
        put("tiles", JsonArray(listOf(JsonPrimitive(tiles.first), JsonPrimitive(tiles.second))))
        put("many", many)
    }

    /** needs.json, exactly as committed. */
    fun json(): String {
        val root = buildJsonObject {
            put(
                "generatedBy",
                "feature:world MapNeedsTest (./gradlew :feature:world:desktopTest --tests '*MapNeedsTest*' -PwriteNeeds=true)",
            )
            put(
                "maps",
                JsonArray(
                    maps.map { m ->
                        buildJsonObject {
                            put("map", m.map)
                            put("kind", m.kind)
                            put("needs", JsonArray(m.needs.map { it.toJson() }))
                        }
                    },
                ),
            )
        }
        return pretty.encodeToString(JsonObject.serializer(), root) + "\n"
    }

    private fun String.cell() = replace("|", "\\|")

    /** NEEDS.md, exactly as committed. */
    fun markdown(): String = buildString {
        appendLine("# What the maps need")
        appendLine()
        appendLine(
            "Generated by `MapNeedsTest` (feature:world) from the code: never edit by hand. To regenerate after a",
        )
        appendLine("code change: `./gradlew :feature:world:desktopTest --tests '*MapNeedsTest*' -PwriteNeeds=true`.")
        appendLine("`./gradlew :tools:atlas:mapcheck` checks every map against `needs.json` (the same list).")
        appendLine()
        appendLine("A need is met by exactly one object in its layer whose name, type and properties all match")
        appendLine("(Match column), unless it says several are fine. Tiles are the expected size in 16 px tiles.")
        maps.forEach { m ->
            appendLine()
            appendLine("## ${m.map} (${m.kind}, ${m.needs.size} needs)")
            appendLine()
            appendLine("| Need | Layer | Match | For | Building | Tiles |")
            appendLine("| --- | --- | --- | --- | --- | --- |")
            m.needs.forEach {
                val tiles = "${it.tiles.first} x ${it.tiles.second}" + if (it.many) " (several ok)" else ""
                appendLine(
                    "| ${it.title.cell()} | ${it.layer} | ${it.match.cell()} | ${it.purpose.cell()} | " +
                        "${(it.building ?: "").cell()} | $tiles |",
                )
            }
        }
    }
}
