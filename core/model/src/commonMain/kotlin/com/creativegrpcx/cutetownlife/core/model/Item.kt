package com.creativegrpcx.cutetownlife.core.model

enum class ItemCategory {
    CROP,
    ANIMAL_PRODUCT,
    FISH,
    MINED,
    DISH,
    CRAFTED,
    GIFT,
    TOOL,
}

/**
 * One entry of the item catalog (`items.json`). [basePrice] is the normal retail price in pesos;
 * wholesale and stall prices are derived from it by the economy formulas in core:sim.
 * [shelfDays] is null for goods that never spoil.
 */
data class Item(
    val id: String,
    val category: ItemCategory,
    val basePrice: Int,
    val weightKg: Double,
    val shelfDays: Int?,
)
