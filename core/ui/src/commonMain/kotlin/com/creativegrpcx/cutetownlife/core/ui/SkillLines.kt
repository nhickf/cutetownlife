package com.creativegrpcx.cutetownlife.core.ui

import com.creativegrpcx.cutetownlife.core.model.FurnitureKind
import com.creativegrpcx.cutetownlife.core.sim.Balance
import com.creativegrpcx.cutetownlife.core.sim.FishingSpot
import com.creativegrpcx.cutetownlife.core.sim.Haggling
import com.creativegrpcx.cutetownlife.core.sim.REPAIR_THINGS
import com.creativegrpcx.cutetownlife.core.sim.Skill
import com.creativegrpcx.cutetownlife.core.sim.Tunables
import com.creativegrpcx.cutetownlife.core.sim.XpAction
import com.creativegrpcx.cutetownlife.core.sim.catalog.Catalog
import com.creativegrpcx.cutetownlife.core.sim.xpFor

/**
 * What a skill's [level] unlocks (D-204, CTL-811): [text] as the skills panel and the level-up lines write it ("Shifts
 * now cost 10% less stamina"). Unlocks with the same [ladder] climb one number (the haggle counter's chance): only the
 * highest one reached counts as "Got".
 */
data class SkillUnlock(val level: Int, val text: String, val ladder: String? = null)

/** The skill's name as the game writes it: "Farming", "Public service". */
val Skill.title: String get() = name.lowercase().replace('_', ' ').replaceFirstChar { it.uppercase() }

/**
 * Every unlock of [skill], lowest level first, read from these Tunables and the catalog (the one place the screens
 * take them from): Farming's seeds by the catalog's `farmingLevel` and gold harvests from [Tunables.goldFromLevel];
 * Livestock's piglets ([com.creativegrpcx.cutetownlife.core.sim.LivestockTunables.pigletLivestockLevel]); Business's
 * wholesale discount ([Tunables.haggleBusinessLevel]) and the haggle counter's chance a level; Fishing's spots, catch
 * rows and crab traps; Labor's stamina ([Tunables.laborStaminaLevel]) and foreman rate ([Tunables.foremanLaborLevel]);
 * Cooking's recipes by level ([com.creativegrpcx.cutetownlife.core.sim.CookingTunables.recipes], CTL-886); Trades' course,
 * the workbench's builds by level ([com.creativegrpcx.cutetownlife.core.sim.TradesTunables.builds]) and the repair
 * requests' things by level ([REPAIR_THINGS], CTL-1019). Mining and
 * the skills nothing levels yet have none.
 */
fun Tunables.skillUnlocks(skill: Skill): List<SkillUnlock> = when (skill) {
    Skill.FARMING -> Catalog.crops.mapNotNull { item ->
        item.crop?.farmingLevel?.takeIf { it > 1 }?.let { it to item.id }
    }
        .groupBy({ it.first }, { it.second })
        .map { (level, ids) -> SkillUnlock(level, "${andList(ids.map(::itemName))} seeds") } +
        SkillUnlock(goldFromLevel, "Gold-quality harvests")

    Skill.LIVESTOCK -> listOf(SkillUnlock(livestock.pigletLivestockLevel, "Piglets at the cooperative"))

    Skill.BUSINESS -> listOf(SkillUnlock(haggleBusinessLevel, "$haggleDiscountPercent% off at the wholesale market")) +
        counterLadder()

    Skill.FISHING -> fishingUnlocks()

    Skill.LABOR -> listOf(
        SkillUnlock(laborStaminaLevel, "Shifts now cost ${100 - laborShiftStaminaPercent}% less stamina"),
        SkillUnlock(foremanLaborLevel, "Foreman rate: ${pesos(foremanRate)} a shift"),
    )

    Skill.COOKING -> cooking.recipes.values.groupBy { it.level }
        .map { (level, recipes) -> SkillUnlock(level, "Recipes: ${andList(recipes.map { itemName(it.dish) })}") }

    Skill.TRADES -> tradesUnlocks()

    Skill.MINING, Skill.TECH, Skill.PUBLIC_SERVICE, Skill.HEALTH -> emptyList()
}.sortedBy { it.level }

/** Trades (CTL-1019): the course at level 1, each level's builds, each level's repair things. */
private fun Tunables.tradesUnlocks(): List<SkillUnlock> {
    val t = furniture.trades
    val builds = t.builds.entries.groupBy({ it.value.level }, { it.key.label() })
        .map { (level, names) -> SkillUnlock(level, buildUnlock(names)) }
    val repairs = REPAIR_THINGS.groupBy({ it.level }, { repairThingName(it.id) })
        .map { (level, names) -> SkillUnlock(level, repairUnlock(names)) }
    return listOf(SkillUnlock(1, courseUnlock(t.courseLaborLevel))) + builds + repairs
}

/** A furniture kind's name in the Trades lines: "Pet bed", "Child's bed". */
private fun FurnitureKind.label(): String = when (this) {
    FurnitureKind.CHILD_BED -> "Child's bed"
    else -> name.lowercase().replace('_', ' ').replaceFirstChar { it.uppercase() }
}

/** The haggle counter's chance at each level where it rises (level 1 included), up to its cap. */
private fun Tunables.counterLadder(): List<SkillUnlock> = (1..Balance.XP_FOR_LEVEL.size).mapNotNull { level ->
    val chance = Haggling.counterChancePercent(this, level)
    val before = if (level == 1) -1 else Haggling.counterChancePercent(this, level - 1)
    SkillUnlock(level, "Haggle counters work $chance%", ladder = COUNTER_LADDER).takeIf { chance > before }
}

/** The spots past Fishing 1, the catch rows that open later than their spot, and crab traps. */
private fun Tunables.fishingUnlocks(): List<SkillUnlock> = buildList {
    fishing.spots.forEach { (spot, rules) ->
        if (rules.level > 1) add(SkillUnlock(rules.level, spot.unlockText()))
        rules.catches.filter { it.fromLevel > maxOf(1, rules.level) }.forEach { row ->
            val night = if (row.nightFrom != null) " at night" else ""
            add(SkillUnlock(row.fromLevel, "${itemName(row.itemId)} ${spot.where()}$night"))
        }
    }
    add(SkillUnlock(fishing.trapLevel, "Crab traps"))
}

private fun FishingSpot.unlockText(): String = when (this) {
    FishingSpot.POND -> "Fishing at the pond"
    FishingSpot.RIVER -> "Fishing on the river"
    FishingSpot.COAST -> "Fishing on the coast"
    FishingSpot.DEEP_SEA -> "Deep-sea trips"
}

private fun FishingSpot.where(): String = when (this) {
    FishingSpot.POND -> "at the pond"
    FishingSpot.RIVER -> "on the river"
    FishingSpot.COAST -> "on the coast"
    FishingSpot.DEEP_SEA -> "in the deep sea"
}

/** "Carrot", "Carrot and Pumpkin" (lower case after the first), "A, B and C". */
private fun andList(names: List<String>): String {
    val lower = names.mapIndexed { i, n -> if (i == 0) n else n.lowercase() }
    return if (lower.size <= 1) lower.joinToString() else lower.dropLast(1).joinToString(", ") + " and " + lower.last()
}

/** What one unit of [XpAction] is, as the skills detail writes it: "Side-job shift". */
val XpAction.title: String
    get() = when (this) {
        XpAction.PLANT -> "Planting a plot"
        XpAction.WATER -> "Watering a plot"
        XpAction.HARVEST -> "Harvesting a plot"
        XpAction.FEED -> "Feeding an animal"
        XpAction.COLLECT -> "An egg laid"
        XpAction.BUTCHER -> "Butchering an animal"
        XpAction.STOCK_STALL -> "Stocking the stall"
        XpAction.SELL -> "A unit sold at the stall"
        XpAction.HAGGLE -> "Answering a haggler"
        XpAction.WHOLESALE_TRADE -> "A wholesale trade"
        XpAction.SHIFT -> "Side-job shift"
        XpAction.CAST -> "A cast with no bite"
        XpAction.CATCH -> "A fish landed"
        XpAction.MINE -> "A swing at a rock"
        XpAction.COOK -> "A portion cooked"
        XpAction.DRIVE -> "A passenger driven"
    }

/**
 * What gives [skill] its XP, one line an activity from [Tunables.xpPerAction]: "Side-job shift: 47 XP", with ", +25%
 * as your core skill" when it is the player's [core] skill. Empty when nothing gives it XP yet.
 */
fun Tunables.xpSources(skill: Skill, core: Boolean): List<String> = XpAction.entries.filter { it.skill == skill }
    .map { action ->
        val bonus = if (core) ", +$coreSkillXpBonusPercent% as your core skill" else ""
        "${action.title}: ${xpFor(action)} XP$bonus"
    } + if (skill == Skill.TRADES) tradesXpSources() else emptyList()

/**
 * Trades' XP (CTL-1019), plain (no core-skill bonus, no repeats rule): classes, builds, workbench tool repairs and
 * repair requests.
 */
private fun Tunables.tradesXpSources(): List<String> {
    val t = furniture.trades
    return listOf(
        "An evening class: ${t.classXp} XP",
        "Building furniture: ${t.buildXpPerLumber} XP a lumber",
        "A tool repaired at the workbench: ${t.workbenchRepairXp} XP",
        "A repair request: ${requests.repairXp} XP",
    )
}

/** The repeats rule under the XP lines: "Past 30 of the same in a day: 50% XP". */
val Tunables.repeatXpLine: String get() = "Past $fullXpRepeatsADay of the same in a day: $repeatXpPercent% XP"

/** The haggle counter's [SkillUnlock.ladder]. */
const val COUNTER_LADDER = "counter"
