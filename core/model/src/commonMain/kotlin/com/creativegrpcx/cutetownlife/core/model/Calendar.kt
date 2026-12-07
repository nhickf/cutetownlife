package com.creativegrpcx.cutetownlife.core.model

/** One of the village's festivals: on [day] of every [season], called [name], with its [contest] (CTL-867). */
data class Festival(val season: Season, val day: Int, val name: String, val contest: Contest)

/** How a [Contest] is scored (D-901): from the good entered, or from a played run (D-902's timing bar). */
enum class ContestKind {
    /** The judges score a good from the bag: quality, freshness and care. */
    JUDGED,

    /** The player plays (or Auto plays) a run and enters its score. */
    PLAYED,
}

/** What a judged [Contest] takes: one catalog item, or every item of a category. */
sealed interface ContestGood {
    /** The item [id] only. */
    data class One(val id: String) : ContestGood

    /** Every item of [category]. */
    data class Every(val category: ItemCategory) : ContestGood
}

/**
 * A festival's contest (CTL-867, D-901, D-902): [kind], its [name], the [organiser] (a villager id, [Villagers]), the
 * goods a judged contest takes ([entries]; empty for a played one) and whether its prizes are the Fiesta's bigger ones
 * ([fiesta]). Pure data, no rules.
 */
data class Contest(
    val kind: ContestKind,
    val name: String,
    val organiser: String,
    val entries: List<ContestGood> = emptyList(),
    val fiesta: Boolean = false,
) {
    /** True when a judged contest takes [item]; a played contest takes no goods. */
    fun accepts(item: Item): Boolean = entries.any {
        when (it) {
            is ContestGood.One -> it.id == item.id
            is ContestGood.Every -> it.category == item.category
        }
    }
}

/**
 * The village calendar (design doc "Season length, festivals and NPC life"): two festivals a season, a market fair
 * and a town festival, never on a payday; paydays on the 15th and 28th of every season. Pure data, no rules.
 */
object Calendar {
    /** Every season's festivals, in calendar order. */
    val festivals: List<Festival> = listOf(
        // Fruiting crops stand in for fruit until fruit exists (sprint-09.md, CTL-867).
        Festival(Season.DRY, 10, "Summer Fruit Fair", judged("Best fruit", "rudy", "tomato", "eggplant", "pumpkin")),
        Festival(
            Season.DRY,
            22,
            "Village Fiesta",
            judged("Best meat or eggs", "mel", "egg", "chicken_meat", "pork").copy(fiesta = true),
        ),
        Festival(Season.RAINY, 3, "Planting Festival", Contest(ContestKind.PLAYED, "Rice-planting race", "pilar")),
        Festival(
            Season.RAINY,
            18,
            "Rainy Day Bazaar",
            Contest(ContestKind.JUDGED, "Best catch", "carmen", listOf(ContestGood.Every(ItemCategory.FISH))),
        ),
        Festival(Season.TYPHOON, 6, "Rice Harvest Thanksgiving", judged("Best rice", "pilar", "rice")),
        Festival(Season.TYPHOON, 20, "Neighbors' Day", Contest(ContestKind.PLAYED, "Repair-and-help", "teddy")),
        Festival(
            Season.COOL,
            12,
            "Harvest Fair",
            Contest(ContestKind.JUDGED, "Best crop", "rudy", listOf(ContestGood.Every(ItemCategory.CROP))),
        ),
        Festival(Season.COOL, 25, "Christmas Festival", Contest(ContestKind.PLAYED, "Lantern walk", "pilar")),
    )

    /** The paydays, as days of the season. */
    val paydays: List<Int> = listOf(GameDate.FIRST_PAYDAY, GameDate.SECOND_PAYDAY)

    /** The festival on [date], or null. */
    fun festivalOn(date: GameDate): Festival? =
        festivals.firstOrNull { it.season == date.season && it.day == date.dayOfSeason }

    /** [season]'s festivals, soonest first. */
    fun festivalsIn(season: Season): List<Festival> = festivals.filter { it.season == season }.sortedBy { it.day }

    /** The contest held on [date] (CTL-867): its festival's, or null. */
    fun contestOn(date: GameDate): Contest? = festivalOn(date)?.contest

    /** Whether [date] is a payday (the 15th or the 28th). */
    fun isPayday(date: GameDate): Boolean = date.dayOfSeason in paydays

    /** Every villager's birthday (CTL-862, [Villagers.ALL]), in calendar order. */
    val birthdays: List<Villager> = Villagers.ALL.sortedWith(compareBy({ it.birthday.season }, { it.birthday.day }))

    /** The villagers whose birthday is [day] of [season]. */
    fun birthdaysOn(season: Season, day: Int): List<Villager> =
        birthdays.filter { it.birthday.season == season && it.birthday.day == day }

    /** The villagers whose birthday falls on [date]. */
    fun birthdaysOn(date: GameDate): List<Villager> = birthdaysOn(date.season, date.dayOfSeason)
}

/** A judged contest of the items [ids]. */
private fun judged(name: String, organiser: String, vararg ids: String): Contest =
    Contest(ContestKind.JUDGED, name, organiser, ids.map { ContestGood.One(it) })
