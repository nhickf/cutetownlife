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
 * requests' things by level ([REPAIR_THINGS], CTL-1019); Health's and Tech's perks (CTL-1034). Mining and Public
 * Service have none yet.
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

    Skill.HEALTH -> healthUnlocks()

    Skill.TECH -> techUnlocks()

    Skill.MINING, Skill.PUBLIC_SERVICE -> emptyList()
}.sortedBy { it.level }

/** Health (CTL-1034), from [com.creativegrpcx.cutetownlife.core.sim.DramaTunables]: fees, colds, the desk's pay, waking. */
private fun Tunables.healthUnlocks(): List<SkillUnlock> {
    val d = drama
    return listOf(
        SkillUnlock(d.healthFeeLevel, "Healer fees ${percentChange(d.healthFeePercent)}"),
        SkillUnlock(d.healthColdLevel, "Colds last ${count(d.healthColdDaysLess, "night")} less"),
        SkillUnlock(d.healthDeskLevel, "Health desk shifts pay ${percentChange(d.healthDeskPayPercent)}"),
        SkillUnlock(d.healthWakeLevel, "The healer wakes you with +${d.healthWakeBonus} stamina"),
    )
}

/** Tech (CTL-1034), from [com.creativegrpcx.cutetownlife.core.sim.PhotoTunables]: photo XP, stickers, the Daily, contests. */
private fun Tunables.techUnlocks(): List<SkillUnlock> {
    val p = photos
    return listOf(
        SkillUnlock(p.techPhotoXpLevel, "Photo XP for the first ${p.techPhotoXpPerDay} photos a day"),
        SkillUnlock(p.techStickerLevel, "${count(p.techStickerBonus, "more sticker")} a photo"),
        SkillUnlock(p.techReaderPhotoLevel, "Reader photos pay ${percentChange(p.techReaderPhotoPercent)}"),
        SkillUnlock(p.techContestLevel, "Photo contest entries score +${p.techContestBonus}"),
    )
}

/** A percent of the usual as a change: 80 -> "20% less", 120 -> "20% more". */
private fun percentChange(percent: Int): String =
    if (percent < 100) "${100 - percent}% less" else "${percent - 100}% more"

/** "1 night", "2 nights", "2 more stickers". */
private fun count(n: Int, what: String): String = "$n $what" + if (n == 1) "" else "s"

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
    } + when (skill) {
    Skill.TRADES -> tradesXpSources()
    Skill.PUBLIC_SERVICE -> publicServiceXpSources(core)
    Skill.HEALTH -> healthXpSources(core)
    Skill.TECH -> techXpSources()
    else -> emptyList()
}

/** The post shifts' XP (CTL-967): the shift's XP, +25% as the core skill like any bonus. */
private fun Tunables.postShiftLine(name: String, core: Boolean): String {
    val bonus = if (core) ", +$coreSkillXpBonusPercent% as your core skill" else ""
    return "$name: ${xpFor(XpAction.SHIFT)} XP$bonus"
}

/** Public Service (CTL-1023): the Village Watch's shifts and the reporter's stories (CTL-941). */
private fun Tunables.publicServiceXpSources(core: Boolean): List<String> {
    val bonus = if (core) ", +$coreSkillXpBonusPercent% as your core skill" else ""
    return listOf(postShiftLine("A Village Watch shift", core), "A story in the Daily: ${news.storyXp} XP$bonus")
}

/** Health (CTL-1023): the Health desk's shifts. Treating your own cold or injury gives none. */
private fun Tunables.healthXpSources(core: Boolean): List<String> = listOf(postShiftLine("A Health desk shift", core))

/** Tech (CTL-1023), plain: photos (the first few a day), the Daily's reader photo and the photo contest's places. */
private fun Tunables.techXpSources(): List<String> {
    val p = photos
    return listOf(
        "A photo: ${p.photoXp} XP, the first ${p.photoXpPerDay} a day",
        "Your reader photo in the Daily: ${p.readerPhotoXp} XP",
        "The photo contest: ${p.contestXp.joinToString(" / ")} XP for 1st to ${ordinal(p.contestXp.size)}",
    )
}

/** "1st", "2nd", "3rd", "4th". */
private fun ordinal(n: Int): String = n.toString() + when {
    n % 100 in 11..13 -> "th"
    n % 10 == 1 -> "st"
    n % 10 == 2 -> "nd"
    n % 10 == 3 -> "rd"
    else -> "th"
}

/** A skill's detail when no level unlocks anything yet (Mining and Public Service; Health and Tech since CTL-1034). */
const val UNLOCKS_LATER = "Unlocks come in a later update."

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
