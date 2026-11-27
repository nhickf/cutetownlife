package com.creativegrpcx.cutetownlife.core.sim.catalog

import com.creativegrpcx.cutetownlife.core.model.Item
import com.creativegrpcx.cutetownlife.core.model.ItemCategory

/** The item catalog, generated from catalog/items.json at build time. Look items up by [ItemIds]. */
object Catalog {
    /** Every item, in file order. */
    val all: List<Item> = generatedItems

    /** The items that grow from a seed pack. */
    val crops: List<Item> = all.filter { it.crop != null }

    private val byId: Map<String, Item> = all.associateBy { it.id }

    /** The item with this id. An unknown id is a programming error and throws; use [ItemIds] to avoid it. */
    fun item(id: String): Item = byId[id] ?: throw IllegalArgumentException("unknown item id '$id'")

    /** The catalog's consistency rules: one entry per id, and every crop has seed data and grow days. */
    internal fun problems(items: List<Item>): List<String> = buildList {
        items.groupBy { it.id }.filterValues { it.size > 1 }.keys.forEach { add("duplicate item id '$it'") }
        items.filter { it.category == ItemCategory.CROP }.forEach { item ->
            val crop = item.crop
            when {
                crop == null -> add("crop '${item.id}' has no seed data")
                crop.growDays < 1 -> add("crop '${item.id}' is missing grow days")
                crop.seedPrice < 1 -> add("crop '${item.id}' is missing a seed price")
                crop.yieldKgPerPlot < 1 -> add("crop '${item.id}' is missing a yield")
            }
        }
    }
}
