package com.creativegrpcx.cutetownlife.core.sim.catalog

import java.io.File
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive

/** The generated catalog is exactly items.json: if the two drift, the Kotlin was edited by hand or is stale. */
class GeneratedCatalogTest {
    private val rows: List<JsonObject> =
        Json.parseToJsonElement(File(System.getProperty("catalogJson")).readText()).jsonArray.map { it.jsonObject }

    private fun JsonObject.text(key: String): String? = this[key]?.jsonPrimitive?.content?.takeIf { it != "null" }

    @Test
    fun generatedItemsMatchTheJson() {
        assertEquals(rows.map { it.text("id") }, Catalog.all.map { it.id })
        rows.zip(Catalog.all).forEach { (row, item) ->
            assertEquals(row.text("category"), item.category.name, item.id)
            assertEquals(row.text("unit") ?: "KG", item.unit.name, item.id)
            assertEquals(row.text("basePrice")?.toInt(), item.basePrice, item.id)
            assertEquals(row.text("weightKg")?.toDouble(), item.weightKg, item.id)
            assertEquals(row.text("shelfDays")?.toInt(), item.shelfDays, item.id)
            assertEquals(row.text("seedPrice")?.toInt(), item.crop?.seedPrice, item.id)
            assertEquals(row.text("growDays")?.toInt(), item.crop?.growDays, item.id)
            assertEquals(row.text("bestSeason"), item.crop?.bestSeason?.name, item.id)
            assertEquals(row.text("yieldKgPerPlot")?.toInt(), item.crop?.yieldKgPerPlot, item.id)
            assertEquals(row.text("regrows")?.toInt() ?: item.crop?.let { 0 }, item.crop?.regrows, item.id)
            assertEquals(row.text("farmingLevel")?.toInt() ?: item.crop?.let { 1 }, item.crop?.farmingLevel, item.id)
            assertEquals(row.text("stamina")?.toInt(), item.stamina, item.id)
        }
    }
}
