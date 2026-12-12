package com.creativegrpcx.cutetownlife.core.ui

import com.creativegrpcx.cutetownlife.core.sim.Balance
import com.creativegrpcx.cutetownlife.core.sim.FishingSpot
import com.creativegrpcx.cutetownlife.core.sim.Haggling
import com.creativegrpcx.cutetownlife.core.sim.Skill
import com.creativegrpcx.cutetownlife.core.sim.Tunables
import com.creativegrpcx.cutetownlife.core.sim.XpAction
import com.creativegrpcx.cutetownlife.core.sim.catalog.Catalog
import com.creativegrpcx.cutetownlife.core.sim.catalog.ItemIds
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/** The skills' unlock and XP lines (CTL-811): every level is the Tunables or catalog value it names. */
class SkillLinesTest {
    private val t = Balance.DEFAULT

    private fun Tunables.levelOf(skill: Skill, text: String): Int = skillUnlocks(skill).single { it.text == text }.level

    @Test
    fun laborsUnlocksAreTheTunablesLevelsAndFollowThem() {
        assertEquals(
            listOf(
                SkillUnlock(t.laborStaminaLevel, "Shifts now cost 10% less stamina"),
                SkillUnlock(t.foremanLaborLevel, "Foreman rate: ₱535 a shift"),
            ),
            t.skillUnlocks(Skill.LABOR),
        )
        val changed =
            t.copy(laborStaminaLevel = 3, foremanLaborLevel = 6, laborShiftStaminaPercent = 80, foremanRate = 450)
        assertEquals(
            listOf(
                SkillUnlock(3, "Shifts now cost 20% less stamina"),
                SkillUnlock(6, "Foreman rate: ₱450 a shift"),
            ),
            changed.skillUnlocks(Skill.LABOR),
        )
    }

    @Test
    fun farmingsSeedsComeFromTheCatalogAndGoldFromTheTunables() {
        val carrot = Catalog.item(ItemIds.CARROT).crop!!.farmingLevel
        val pumpkin = Catalog.item(ItemIds.PUMPKIN).crop!!.farmingLevel
        assertEquals(2, carrot)
        assertEquals(carrot, pumpkin)
        assertEquals(carrot, t.levelOf(Skill.FARMING, "Carrot and pumpkin seeds"))
        assertEquals(t.goldFromLevel, t.levelOf(Skill.FARMING, "Gold-quality harvests"))
        // Every crop past level 1 is named at its level.
        Catalog.crops.filter { it.crop!!.farmingLevel > 1 }.forEach { crop ->
            val name = itemName(crop.id).lowercase()
            val line = t.skillUnlocks(Skill.FARMING).single { name in it.text.lowercase() }
            assertEquals(crop.crop!!.farmingLevel, line.level, crop.id)
        }
        assertEquals(5, t.copy(goldFromLevel = 5).levelOf(Skill.FARMING, "Gold-quality harvests"))
    }

    @Test
    fun livestocksPigletsFollowTheTunable() {
        assertEquals(t.livestock.pigletLivestockLevel, t.levelOf(Skill.LIVESTOCK, "Piglets at the cooperative"))
        val changed = t.copy(livestock = t.livestock.copy(pigletLivestockLevel = 4))
        assertEquals(4, changed.levelOf(Skill.LIVESTOCK, "Piglets at the cooperative"))
    }

    @Test
    fun businessHasTheWholesaleDiscountAndTheCounterLadder() {
        assertEquals(t.haggleBusinessLevel, t.levelOf(Skill.BUSINESS, "5% off at the wholesale market"))
        val changed = t.copy(haggleBusinessLevel = 5, haggleDiscountPercent = 8)
        assertEquals(5, changed.levelOf(Skill.BUSINESS, "8% off at the wholesale market"))
        // The counter's chance: one step a level while it rises (55% at 1 ... 90% at 8 by default).
        val ladder = t.skillUnlocks(Skill.BUSINESS).filter { it.ladder == COUNTER_LADDER }
        assertEquals((1..8).toList(), ladder.map { it.level })
        ladder.forEach { assertEquals("Haggle counters work ${Haggling.counterChancePercent(t, it.level)}%", it.text) }
        val capped = t.copy(haggling = t.haggling.copy(counterMaxPercent = 60))
        assertEquals(listOf(1, 2), capped.skillUnlocks(Skill.BUSINESS).filter { it.ladder != null }.map { it.level })
    }

    @Test
    fun fishingsSpotsRowsAndTrapsFollowTheTunables() {
        val spots = t.fishing.spots
        assertEquals(spots.getValue(FishingSpot.RIVER).level, t.levelOf(Skill.FISHING, "Fishing on the river"))
        assertEquals(spots.getValue(FishingSpot.DEEP_SEA).level, t.levelOf(Skill.FISHING, "Deep-sea trips"))
        assertEquals(t.fishing.trapLevel, t.levelOf(Skill.FISHING, "Crab traps"))
        val squid = spots.getValue(FishingSpot.COAST).catches.single { it.itemId == ItemIds.SQUID }
        assertEquals(squid.fromLevel, t.levelOf(Skill.FISHING, "Squid on the coast at night"))
        val grouper = spots.getValue(FishingSpot.DEEP_SEA).catches.single { it.itemId == ItemIds.GIANT_GROUPER }
        assertEquals(grouper.fromLevel, t.levelOf(Skill.FISHING, "Giant grouper in the deep sea"))
        assertEquals(listOf(2, 4, 5, 8, 9), t.skillUnlocks(Skill.FISHING).map { it.level })

        val river = spots.getValue(FishingSpot.RIVER).copy(level = 3)
        val changed = t.copy(fishing = t.fishing.copy(trapLevel = 6, spots = spots + (FishingSpot.RIVER to river)))
        assertEquals(3, changed.levelOf(Skill.FISHING, "Fishing on the river"))
        assertEquals(6, changed.levelOf(Skill.FISHING, "Crab traps"))
    }

    @Test
    fun skillsNothingLevelsHaveNoUnlocksButXp() { // Trades has both since CTL-1019 (TradesTextsTest)
        listOf(Skill.PUBLIC_SERVICE, Skill.MINING).forEach { skill ->
            // Health and Tech since CTL-1034
            assertEquals(emptyList(), t.skillUnlocks(skill), skill.name)
        }
        assertEquals("Unlocks come in a later update.", UNLOCKS_LATER)
        // CTL-1023: every skill has a way in.
        Skill.entries.forEach { skill -> assertTrue(t.xpSources(skill, core = false).isNotEmpty(), skill.name) }
        assertEquals(
            listOf(
                "A photo: 2 XP, the first 5 a day",
                "Your reader photo in the Daily: 30 XP",
                "The photo contest: 30 / 20 / 10 XP for 1st to 3rd",
            ),
            t.xpSources(Skill.TECH, core = false),
        )
        assertEquals(listOf("A Health desk shift: 47 XP"), t.xpSources(Skill.HEALTH, core = false))
        assertEquals(
            listOf("A Village Watch shift: 47 XP", "A story in the Daily: 15 XP"),
            t.xpSources(Skill.PUBLIC_SERVICE, core = false),
        )
        assertEquals(
            listOf("A Health desk shift: 47 XP, +25% as your core skill"),
            t.xpSources(Skill.HEALTH, core = true),
        )
        val changed = t.copy(photos = t.photos.copy(photoXp = 3, photoXpPerDay = 4, contestXp = listOf(40, 25, 15, 5)))
        assertEquals("A photo: 3 XP, the first 4 a day", changed.xpSources(Skill.TECH, core = false).first())
        assertEquals(
            "The photo contest: 40 / 25 / 15 / 5 XP for 1st to 4th",
            changed.xpSources(Skill.TECH, core = false).last(),
        )
    }

    @Test
    fun healthListsItsPerksFromTheTunables() { // CTL-1034
        assertEquals(
            listOf(
                SkillUnlock(2, "Healer fees 20% less"),
                SkillUnlock(3, "Colds last 1 night less"),
                SkillUnlock(5, "Health desk shifts pay 20% more"),
                SkillUnlock(7, "The healer wakes you with +10 stamina"),
            ),
            t.skillUnlocks(Skill.HEALTH),
        )
        val changed = t.copy(
            drama = t.drama.copy(
                healthFeeLevel = 4,
                healthFeePercent = 75,
                healthColdDaysLess = 2,
                healthDeskPayPercent = 150,
                healthWakeLevel = 9,
                healthWakeBonus = 15,
            ),
        )
        assertEquals(
            listOf(
                SkillUnlock(3, "Colds last 2 nights less"),
                SkillUnlock(4, "Healer fees 25% less"),
                SkillUnlock(5, "Health desk shifts pay 50% more"),
                SkillUnlock(9, "The healer wakes you with +15 stamina"),
            ),
            changed.skillUnlocks(Skill.HEALTH),
        )
    }

    @Test
    fun techListsItsPerksFromTheTunables() { // CTL-1034
        assertEquals(
            listOf(
                SkillUnlock(2, "Photo XP for the first 8 photos a day"),
                SkillUnlock(3, "2 more stickers a photo"),
                SkillUnlock(4, "Reader photos pay 50% more"),
                SkillUnlock(6, "Photo contest entries score +5"),
            ),
            t.skillUnlocks(Skill.TECH),
        )
        val changed = t.copy(
            photos = t.photos.copy(
                techPhotoXpPerDay = 10,
                techStickerLevel = 5,
                techStickerBonus = 1,
                techReaderPhotoPercent = 200,
                techContestLevel = 7,
                techContestBonus = 8,
            ),
        )
        assertEquals(
            listOf(
                SkillUnlock(2, "Photo XP for the first 10 photos a day"),
                SkillUnlock(4, "Reader photos pay 100% more"),
                SkillUnlock(5, "1 more sticker a photo"),
                SkillUnlock(7, "Photo contest entries score +8"),
            ),
            changed.skillUnlocks(Skill.TECH),
        )
    }

    @Test
    fun cookingListsItsRecipesByLevelAndXpAPortion() {
        // CTL-886: the recipes by their Cooking level, and xpPerPortion (10) from the cooking tunables.
        assertEquals(
            listOf(
                SkillUnlock(1, "Recipes: Fried egg with rice"),
                SkillUnlock(2, "Recipes: Vegetable stew and grilled fish"),
                SkillUnlock(3, "Recipes: Chicken soup"),
                SkillUnlock(4, "Recipes: Braised pork and sweet rice cake"), // CTL-924
                SkillUnlock(6, "Recipes: Seafood platter"),
                SkillUnlock(8, "Recipes: Whole roast pig"), // CTL-930
            ),
            t.skillUnlocks(Skill.COOKING),
        )
        assertEquals(listOf("A portion cooked: 10 XP"), t.xpSources(Skill.COOKING, core = false))
        val changed = t.copy(cooking = t.cooking.copy(xpPerPortion = 12))
        assertEquals(listOf("A portion cooked: 12 XP"), changed.xpSources(Skill.COOKING, core = false))
    }

    @Test
    fun xpLinesReadXpPerAction() {
        // CTL-1008: a passenger driven gives Labor XP too.
        assertEquals(
            listOf(
                "Side-job shift: 47 XP, +25% as your core skill",
                "A passenger driven: 6 XP, +25% as your core skill",
            ),
            t.xpSources(Skill.LABOR, core = true),
        )
        assertEquals(
            listOf("Side-job shift: 47 XP", "A passenger driven: 6 XP"),
            t.xpSources(Skill.LABOR, core = false),
        )
        val changed = t.copy(xpPerAction = t.xpPerAction + (XpAction.SHIFT to 50L), coreSkillXpBonusPercent = 30)
        assertEquals(
            "Side-job shift: 50 XP, +30% as your core skill",
            changed.xpSources(Skill.LABOR, core = true).first(),
        )
        // CTL-832's numbers: the farming actions 8 XP each, a catch 10.
        t.xpSources(Skill.FARMING, core = false).forEach { assertTrue(it.endsWith(": 8 XP"), it) }
        assertTrue("A fish landed: 10 XP" in t.xpSources(Skill.FISHING, core = false))
        val mining = t.xpSources(Skill.MINING, core = false)
        assertEquals(listOf("A swing at a rock: ${t.xpPerAction.getValue(XpAction.MINE)} XP"), mining)
        XpAction.entries.forEach { action ->
            assertTrue(t.xpSources(action.skill, core = false).any { it.startsWith(action.title) }, action.name)
        }
    }
}
