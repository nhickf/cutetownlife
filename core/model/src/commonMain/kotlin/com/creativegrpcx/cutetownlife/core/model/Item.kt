package com.creativegrpcx.cutetownlife.core.model

enum class ItemCategory {
    CROP,
    ANIMAL_PRODUCT,
    FISH,
    MINED,
    DISH,

    /** Festival food-cart snacks (CTL-889): eaten like dishes, and they make the eater Refreshed. */
    SNACK,
    CRAFTED,

    /** Jewelry (CTL-899): the friendship bracelet; a gift that asks a romance candidate out. Never traded. */
    JEWELRY,

    /** Pet food (CTL-907): the pet treat, bought at the cooperative. Never traded (not in the village demand). */
    PET_FOOD,

    /** Pantry goods (CTL-924): coconut milk and sugar, bought at the cooperative to cook with. Never traded. */
    PANTRY,

    /**
     * The whole roast pig (CTL-930): cooked at home, not eaten, sold only at a festival stall from a fixed pool, and a
     * gift everyone likes. Never traded (not in the village demand).
     */
    ROAST,
    GIFT,
    TOOL,
}

/**
 * How an item is counted. Every quantity in the engine is a whole number of units: whole kg for [KG],
 * pieces for [PIECE].
 */
enum class ItemUnit {
    KG,
    PIECE,
}

/**
 * One entry of the item catalog (`items.json`). [basePrice] is the normal retail price in pesos per [unit];
 * wholesale and stall prices are derived from it by the economy formulas in core:sim. [weightKg] is the weight
 * of one unit. [shelfDays] is null for goods that never spoil. [crop] is set for items that grow from a seed pack.
 * [stamina] is set for food: what eating one unit restores (Design Review M4).
 */
data class Item(
    val id: String,
    val category: ItemCategory,
    val unit: ItemUnit,
    val basePrice: Int,
    val weightKg: Double,
    val shelfDays: Int?,
    val crop: CropInfo? = null,
    val stamina: Int? = null,
)

/**
 * How a crop grows on one plot: the seed pack's price, the days it needs in its [bestSeason], the kg one plot
 * yields, how many extra harvests it gives after the first ([regrows]), and the Farming level whose seeds it needs
 * ([farmingLevel], 1 = from day 1).
 */
data class CropInfo(
    val seedPrice: Int,
    val growDays: Int,
    val bestSeason: Season,
    val yieldKgPerPlot: Int,
    val regrows: Int = 0,
    val farmingLevel: Int = 1,
)
