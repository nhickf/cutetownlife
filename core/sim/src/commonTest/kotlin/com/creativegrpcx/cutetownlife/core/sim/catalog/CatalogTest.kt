package com.creativegrpcx.cutetownlife.core.sim.catalog

import com.creativegrpcx.cutetownlife.core.model.CropInfo
import com.creativegrpcx.cutetownlife.core.model.Item
import com.creativegrpcx.cutetownlife.core.model.ItemCategory.ANIMAL_PRODUCT
import com.creativegrpcx.cutetownlife.core.model.ItemCategory.CRAFTED
import com.creativegrpcx.cutetownlife.core.model.ItemCategory.CROP
import com.creativegrpcx.cutetownlife.core.model.ItemCategory.DISH
import com.creativegrpcx.cutetownlife.core.model.ItemCategory.FISH
import com.creativegrpcx.cutetownlife.core.model.ItemCategory.JEWELRY
import com.creativegrpcx.cutetownlife.core.model.ItemCategory.MINED
import com.creativegrpcx.cutetownlife.core.model.ItemCategory.PANTRY
import com.creativegrpcx.cutetownlife.core.model.ItemCategory.PET_FOOD
import com.creativegrpcx.cutetownlife.core.model.ItemCategory.ROAST
import com.creativegrpcx.cutetownlife.core.model.ItemCategory.SNACK
import com.creativegrpcx.cutetownlife.core.model.ItemCategory.TOOL
import com.creativegrpcx.cutetownlife.core.model.ItemUnit.KG
import com.creativegrpcx.cutetownlife.core.model.ItemUnit.PIECE
import com.creativegrpcx.cutetownlife.core.model.Season.COOL
import com.creativegrpcx.cutetownlife.core.model.Season.DRY
import com.creativegrpcx.cutetownlife.core.model.Season.RAINY
import com.creativegrpcx.cutetownlife.core.model.Season.TYPHOON
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertTrue

class CatalogTest {
    // The sprint 1 table (CTL-101), written out by hand so a wrong JSON value fails here.
    private val expected = listOf(
        // Rice 26 days and corn 20 (Design Review B7: slow staples).
        Item("rice", CROP, KG, 52, 1.0, 30, CropInfo(40, 26, RAINY, 252)),
        Item("tomato", CROP, KG, 80, 1.0, 3, CropInfo(30, 4, DRY, 25)),
        Item("eggplant", CROP, KG, 90, 1.0, 4, CropInfo(35, 5, RAINY, 22, regrows = 1)),
        Item("cabbage", CROP, KG, 60, 1.0, 3, CropInfo(25, 3, COOL, 25)),
        Item("corn", CROP, KG, 55, 1.0, 5, CropInfo(30, 20, DRY, 183)),
        // Sprint 2 (CTL-205): Farming 2 seeds. Placeholder numbers until the PO sets them.
        Item("carrot", CROP, KG, 70, 1.0, 7, CropInfo(30, 4, COOL, 29, farmingLevel = 2)),
        Item("pumpkin", CROP, KG, 60, 1.0, 30, CropInfo(45, 8, TYPHOON, 67, farmingLevel = 2)),
        Item("egg", ANIMAL_PRODUCT, PIECE, 8, 0.06, 14),
        Item("chicken_meat", ANIMAL_PRODUCT, KG, 200, 1.0, 2),
        Item("pork", ANIMAL_PRODUCT, KG, 340, 1.0, 2),
        // Sprint 7 (CTL-701, F1): fish keep 2 days; the grouper is one big fish, bait a piece a cast.
        Item("tilapia", FISH, KG, 120, 1.0, 2),
        Item("milkfish", FISH, KG, 180, 1.0, 2),
        Item("round_scad", FISH, KG, 160, 1.0, 2),
        Item("squid", FISH, KG, 280, 1.0, 2),
        Item("crab", FISH, KG, 350, 1.0, 2),
        Item("tuna", FISH, KG, 400, 1.0, 2),
        Item("giant_grouper", FISH, PIECE, 2_000, 10.0, 2),
        Item("bait", TOOL, PIECE, 5, 0.05, null),
        // Sprint 7 (CTL-703, F2): stone, gravel, clay and coal by the kg; ore 2 kg a piece, bars 1 kg; the safety gear
        // prices are the dev's (the doc names no price).
        Item("stone", MINED, KG, 5, 1.0, null),
        Item("gravel", MINED, KG, 4, 1.0, null),
        Item("clay", MINED, KG, 6, 1.0, null),
        Item("coal", MINED, KG, 15, 1.0, null),
        Item("copper_ore", MINED, PIECE, 40, 2.0, null),
        Item("copper_bar", MINED, PIECE, 180, 1.0, null),
        Item("iron_ore", MINED, PIECE, 60, 2.0, null),
        Item("iron_bar", MINED, PIECE, 280, 1.0, null),
        Item("silver_ore", MINED, PIECE, 150, 2.0, null),
        Item("silver_bar", MINED, PIECE, 650, 1.0, null),
        Item("quartz", MINED, PIECE, 80, 0.2, null),
        Item("amethyst", MINED, PIECE, 300, 0.2, null),
        Item("support_beam", TOOL, PIECE, 150, 5.0, null),
        Item("hard_hat", TOOL, PIECE, 600, 0.5, null),
        Item("lamp", TOOL, PIECE, 800, 0.5, null),
        // Sprint 6 (CTL-606): Mel's menu (D-1301), the price and the stamina a dish restores.
        Item("fried_egg_rice", DISH, PIECE, 45, 0.4, 2, stamina = 15),
        Item("vegetable_stew", DISH, PIECE, 95, 0.5, 2, stamina = 25),
        Item("fruit_shake", DISH, PIECE, 70, 0.4, 2, stamina = 20),
        Item("grilled_fish", DISH, PIECE, 180, 0.4, 2, stamina = 30),
        Item("chicken_soup", DISH, PIECE, 260, 0.6, 2, stamina = 35),
        // Sprint 10 (CTL-886): cooked at home only (not on Mel's menu); ₱420, +40 stamina.
        Item("braised_pork", DISH, PIECE, 420, 0.6, 2, stamina = 40),
        // Sprint 10 (CTL-889): the festival food carts' snacks (D-904); they keep 1 day.
        Item("halo_halo", SNACK, PIECE, 60, 0.3, 1, stamina = 12),
        Item("bibingka", SNACK, PIECE, 50, 0.2, 1, stamina = 10),
        Item("pork_bbq", SNACK, PIECE, 80, 0.2, 1, stamina = 15),
        Item("puto_bumbong", SNACK, PIECE, 60, 0.2, 1, stamina = 12),
        // Sprint 11 (CTL-899): the friendship bracelet, jewelry that keeps forever.
        Item("friendship_bracelet", JEWELRY, PIECE, 250, 0.05, null),
        // Sprint 12 (CTL-901): the rings and the wedding bands (the pair is one item), jewelry that keeps forever.
        Item("simple_ring", JEWELRY, PIECE, 3000, 0.01, null),
        Item("fine_ring", JEWELRY, PIECE, 6000, 0.01, null),
        Item("wedding_bands", JEWELRY, PIECE, 2500, 0.02, null),
        // Sprint 12 (CTL-907): the pet treat, pet food that keeps 30 days.
        Item("pet_treat", PET_FOOD, PIECE, 40, 0.1, 30),
        // Sprint 14 (CTL-924): two cooked dishes and the cooperative's pantry (coconut milk by the can, sugar by the kg).
        Item("sweet_rice_cake", DISH, PIECE, 120, 0.3, 3, stamina = 20),
        Item("seafood_platter", DISH, PIECE, 900, 1.0, 1, stamina = 50),
        Item("coconut_milk", PANTRY, PIECE, 30, 0.4, 5),
        Item("sugar", PANTRY, KG, 20, 1.0, 60),
        // Sprint 15 (CTL-928): the traveling jeweler's gold bar and ruby, mined goods nothing mines yet.
        Item("gold_bar", MINED, PIECE, 2200, 1.0, null),
        Item("ruby", MINED, PIECE, 900, 0.2, null),
        // Sprint 21 (CTL-962): the deep cave's finds, floors 21–40.
        Item("gold_ore", MINED, PIECE, 500, 2.0, null),
        Item("jade", MINED, PIECE, 600, 0.2, null),
        Item("shell_fossil", MINED, PIECE, 1000, 0.5, null),
        Item("fern_fossil", MINED, PIECE, 1500, 0.5, null),
        // Sprint 15 (CTL-930): the whole roast pig, cooked, not eaten, sold at festival stalls.
        Item("whole_roast_pig", ROAST, PIECE, 6000, 12.0, 1),
        // Sprint 22 (CTL-969): jewelry crafted at the forge, kept forever, sold only at festival stalls.
        Item("copper_ring", JEWELRY, PIECE, 600, 0.01, null),
        Item("silver_necklace", JEWELRY, PIECE, 1800, 0.03, null),
        Item("jade_charm", JEWELRY, PIECE, 1800, 0.05, null),
        Item("ruby_ring", JEWELRY, PIECE, 4500, 0.01, null),
        // Sprint 28 (CTL-1017): Trades materials, bought at the Hardware Store, kept forever, never traded.
        Item("lumber", CRAFTED, PIECE, 60, 3.0, null),
        Item("spare_parts", CRAFTED, PIECE, 120, 0.2, null),
    )

    @Test
    fun tomatoCostsEighty() {
        assertEquals(80, Catalog.item(ItemIds.TOMATO).basePrice)
        assertEquals(80, Catalog.item("tomato").basePrice)
    }

    @Test
    fun eggsAreCountedInPiecesAndTomatoesInKg() {
        assertEquals(PIECE, Catalog.item("egg").unit)
        assertEquals(KG, Catalog.item("tomato").unit)
    }

    @Test
    fun everyRowRoundTripsFromJson() {
        expected.forEach { assertEquals(it, Catalog.item(it.id)) }
        assertEquals(expected.map { it.id }, Catalog.all.map { it.id })
    }

    @Test
    fun cropsAreTheItemsWithSeedData() {
        assertEquals(
            listOf("rice", "tomato", "eggplant", "cabbage", "corn", "carrot", "pumpkin"),
            Catalog.crops.map { it.id },
        )
    }

    @Test
    fun unknownIdFailsFast() {
        assertFailsWith<IllegalArgumentException> { Catalog.item("tomatoe") }
    }

    @Test
    fun theCatalogIsConsistent() {
        assertEquals(emptyList(), Catalog.problems(Catalog.all))
    }

    @Test
    fun duplicateIdsAreCaught() {
        val tomato = Catalog.item(ItemIds.TOMATO)
        val problems = Catalog.problems(listOf(tomato, tomato.copy(basePrice = 1)))
        assertEquals(listOf("duplicate item id 'tomato'"), problems)
    }

    @Test
    fun cropWithoutGrowDaysIsCaught() {
        val tomato = Catalog.item(ItemIds.TOMATO)
        val noDays = tomato.copy(crop = tomato.crop!!.copy(growDays = 0))
        assertEquals(listOf("crop 'tomato' is missing grow days"), Catalog.problems(listOf(noDays)))
        assertTrue(Catalog.problems(listOf(tomato.copy(crop = null))).isNotEmpty())
    }
}
