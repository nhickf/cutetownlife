package com.creativegrpcx.cutetownlife.core.sim

import com.creativegrpcx.cutetownlife.core.model.FurnitureKind
import java.io.File
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.int
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive

/**
 * CTL-854: the engine's rooms ([HouseRooms]) against docs/design/maps/house-N.tmj (size, floor, door, the movable
 * starter bed and chest), and each [FurnitureKind]'s footprint against its sprite (interior-v1.json, sprites.json or
 * our art).
 */
class HouseRoomsTest {
    private val design = File(System.getProperty("designDir") ?: "../../docs/design")

    private fun json(path: String): JsonObject = Json.parseToJsonElement(File(design, path).readText()).jsonObject

    private fun JsonObject.int(key: String) = getValue(key).jsonPrimitive.int

    private fun JsonObject.props(): Map<String, String> = (this["properties"] as? JsonArray).orEmpty()
        .associate {
            it.jsonObject.getValue("name").jsonPrimitive.content to
                it.jsonObject.getValue("value").jsonPrimitive.content
        }

    /** What the map says, in the engine's terms. */
    private fun mapRoom(level: Int): RoomGrid {
        val map = json("maps/house-${level + 1}.tmj")
        val width = map.int("width")
        val height = map.int("height")
        val layers = map.getValue("layers").jsonArray.map { it.jsonObject }
            .associateBy { it.getValue("name").jsonPrimitive.content }
        val walls = layers.getValue("walls").getValue("data").jsonArray.map { it.jsonPrimitive.int }
        val door = layers.getValue("doors").getValue("objects").jsonArray.single().jsonObject
            .let { Tile(it.int("x") / 16, it.int("y") / 16) }
        // The wall face: the collision rect across the whole width along the top.
        val faceRows = layers.getValue("collision").getValue("objects").jsonArray.map { it.jsonObject }
            .filter { it.int("x") == 0 && it.int("y") == 0 && it.int("width") == width * 16 }
            .maxOf { it.int("height") } / 16
        val floor = (0 until height).flatMap { y -> (0 until width).map { x -> Tile(x, y) } }
            .filter { walls[it.y * width + it.x] == 0 && it.y >= faceRows && it != door }.toSet()
        val starter = layers.getValue("objects").getValue("objects").jsonArray.map { it.jsonObject }
            .filter { o -> o.props()["movable"]?.toBoolean() == true }
            .map { o ->
                val kind = FurnitureKind.entries.single { it.sprite == o.props().getValue("sprite") }
                // Left edge on the footprint's tile; the bottom edge on the footprint's last row.
                val bottom = (o.int("y") + o.int("height")) / 16
                Placement(kind, o.int("x") / 16, bottom - kind.depth)
            }
        return RoomGrid("house-${level + 1}", width, height, floor, door, starter)
    }

    @Test
    fun eachRoomMatchesItsMap() {
        HouseRooms.rooms.forEachIndexed { level, room ->
            assertEquals(mapRoom(level), room, "house-${level + 1}.tmj")
        }
    }

    @Test
    fun theWakeSpawnIsBesideTheBed() {
        HouseRooms.rooms.forEachIndexed { level, room ->
            val map = json("maps/house-${level + 1}.tmj")
            val wake = map.getValue("layers").jsonArray.map { it.jsonObject }
                .single { it.getValue("name").jsonPrimitive.content == "spawns" }.getValue("objects").jsonArray
                .map { it.jsonObject }.single { it.getValue("name").jsonPrimitive.content == "wake" }
            val tile = Tile(wake.int("x") / 16, wake.int("y") / 16)
            val bed = room.starter.single { it.kind == FurnitureKind.BED }
            assertEquals(true, tile in room.floor && tile !in bed.footprint, "house-${level + 1}: wake on the floor")
            assertEquals(Tile(bed.tileX - 1, bed.tileY + 1), tile, "house-${level + 1}: wake left of the bed")
        }
    }

    @Test
    fun footprintsAreTheSpriteWidthInTiles() {
        // A piece's sprite is in interior-v1.json, sprites.json or (until CTL-977c) the highest our-art-vN.json.
        val ourArt = File(design, "atlas").listFiles().orEmpty()
            .mapNotNull { f -> OUR_ART.matchEntire(f.name)?.let { it.groupValues[1].toInt() to f } }
            .maxBy { it.first }.second
        val lists = listOf(
            json("atlas/interior-v1.json"),
            json("atlas/sprites.json"),
            Json.parseToJsonElement(ourArt.readText()).jsonObject,
        ).map { it.getValue("sprites").jsonObject }
        FurnitureKind.entries.forEach { kind ->
            val sprite = lists.firstNotNullOf { it[kind.sprite] }.jsonObject
            val width = sprite.int("w")
            // CTL-977b (PO, art-packs.md part 2): the child bed reuses the metal bed, 27 px over its 1-tile footprint;
            // no footprint change.
            val tiles = if (kind == FurnitureKind.CHILD_BED) 1 else (width + 15) / 16
            assertEquals(tiles, kind.width, "${kind.name}: ${kind.sprite} is $width px wide")
            assertEquals(
                if (kind == FurnitureKind.BED || kind == FurnitureKind.CHILD_BED) 2 else 1,
                kind.depth,
                kind.name,
            )
        }
        assertEquals(
            listOf(2 to 2, 2 to 1, 1 to 1, 1 to 1, 1 to 1, 2 to 1, 2 to 1, 4 to 1, 1 to 1, 2 to 1, 1 to 2),
            listOf(
                FurnitureKind.BED,
                FurnitureKind.CHEST,
                FurnitureKind.CHAIR,
                FurnitureKind.SMALL_PLANT,
                FurnitureKind.PLANT,
                FurnitureKind.TABLE,
                FurnitureKind.WARDROBE,
                FurnitureKind.KITCHEN_COUNTER,
                FurnitureKind.PET_BED,
                FurnitureKind.CRIB,
                FurnitureKind.CHILD_BED,
            ).map { it.width to it.depth },
        )
    }

    private companion object {
        val OUR_ART = Regex("our-art-v(\\d+)\\.json")
    }
}
