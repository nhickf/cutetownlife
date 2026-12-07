package com.creativegrpcx.cutetownlife.core.model

/** One of the village's festivals: on [day] of every [season], called [name]. */
data class Festival(val season: Season, val day: Int, val name: String)

/**
 * The village calendar (design doc "Season length, festivals and NPC life"): two festivals a season, a market fair
 * and a town festival, never on a payday; paydays on the 15th and 28th of every season. Pure data, no rules.
 */
object Calendar {
    /** Every season's festivals, in calendar order. */
    val festivals: List<Festival> = listOf(
        Festival(Season.DRY, 10, "Summer Fruit Fair"),
        Festival(Season.DRY, 22, "Village Fiesta"),
        Festival(Season.RAINY, 3, "Planting Festival"),
        Festival(Season.RAINY, 18, "Rainy Day Bazaar"),
        Festival(Season.TYPHOON, 6, "Rice Harvest Thanksgiving"),
        Festival(Season.TYPHOON, 20, "Neighbors' Day"),
        Festival(Season.COOL, 12, "Harvest Fair"),
        Festival(Season.COOL, 25, "Christmas Festival"),
    )

    /** The paydays, as days of the season. */
    val paydays: List<Int> = listOf(GameDate.FIRST_PAYDAY, GameDate.SECOND_PAYDAY)

    /** The festival on [date], or null. */
    fun festivalOn(date: GameDate): Festival? =
        festivals.firstOrNull { it.season == date.season && it.day == date.dayOfSeason }

    /** [season]'s festivals, soonest first. */
    fun festivalsIn(season: Season): List<Festival> = festivals.filter { it.season == season }.sortedBy { it.day }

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
