package com.creativegrpcx.cutetownlife.tools.atlas

import java.io.File
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive

/** Every crop in the catalog has its growth stages listed for the atlas (CTL-612), so none ships as a box. */
class CropStagesTest {
    private val crops = Json.parseToJsonElement(File(Fixtures.repoRoot, "core/sim/catalog/items.json").readText())
        .jsonArray.map { it.jsonObject }
        .filter { it.getValue("category").jsonPrimitive.content == "CROP" }
        .map { it.getValue("id").jsonPrimitive.content }

    private val sprites = Json.parseToJsonElement(File(Fixtures.atlasDocs, "sprites.json").readText())
        .jsonObject.getValue("sprites").jsonObject

    @Test
    fun every_catalog_crop_has_its_stages_dry_and_wet() {
        assertTrue(crops.size >= 7, "the catalog's crops: $crops")
        // feature:world's CROP_STAGES: the seeds, then the pack's 5 growth frames (the last ripe).
        val missing = crops.flatMap { crop ->
            (0 until CROP_STAGES).flatMap { stage -> listOf("crop/$crop/$stage", "crop/$crop/$stage-wet") }
        }.filter { it !in sprites }
        assertEquals(emptyList(), missing, "crop stages missing from sprites.json")
    }

    @Test
    fun a_crops_stages_are_one_row_of_whole_tiles_left_to_right() {
        for (crop in crops) {
            for (suffix in listOf("", "-wet")) {
                val cells = (0 until CROP_STAGES).map { sprites.getValue("crop/$crop/$it$suffix").jsonObject }
                fun Int.of(key: String) = cells[this].getValue(key).jsonPrimitive.content.toInt()
                assertEquals(1, cells.map { it.getValue("y") }.toSet().size, "$crop$suffix: one row")
                for (i in cells.indices) {
                    assertEquals(16, i.of("w"), "$crop/$i$suffix")
                    assertEquals(16, i.of("h"), "$crop/$i$suffix")
                    assertEquals(i * 16, i.of("x"), "$crop/$i$suffix: stage $i in column $i")
                }
            }
        }
    }

    private companion object {
        const val CROP_STAGES = 6
    }
}
