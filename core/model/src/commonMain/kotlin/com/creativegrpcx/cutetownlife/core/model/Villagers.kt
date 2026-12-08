package com.creativegrpcx.cutetownlife.core.model

/** A day of a season, every year (a birthday): [day] 1..28 of [season]. */
data class SeasonDay(val season: Season, val day: Int) {
    /** True when [date] falls on this day of the season, any year. */
    fun matches(date: GameDate): Boolean = date.season == season && date.dayOfSeason == day
}

/**
 * One named villager (design doc "NPC roster", CTL-862): their [id] (the looks' and the tastes' key), [name], [role]
 * in the village, [birthday], and whether they stand in the world yet ([present]; the others can't be met yet).
 */
data class Villager(val id: String, val name: String, val role: String, val birthday: SeasonDay, val present: Boolean)

/** The village's named villagers (sprint 9's roster, decided by the PO 2026-12-07). Pure data, no rules. */
object Villagers {
    /**
     * Every villager, in the roster's order: the original seven (CTL-862) first; the six romance candidates
     * ([ROMANCE]) are present too since CTL-897.
     */
    val ALL: List<Villager> = listOf(
        Villager("pilar", "Grandma Pilar", "Chapel caretaker", SeasonDay(Season.COOL, 16), present = true),
        Villager("teddy", "Teddy", "Hardware Store owner", SeasonDay(Season.TYPHOON, 19), present = true),
        Villager("rudy", "Rudy", "Wholesale market manager", SeasonDay(Season.DRY, 17), present = true),
        Villager("carmen", "Carmen", "Cooperative manager", SeasonDay(Season.TYPHOON, 26), present = true),
        Villager("mel", "Mel", "Eatery owner", SeasonDay(Season.RAINY, 11), present = true),
        Villager("ramon", "Ramon", "Blacksmith", SeasonDay(Season.COOL, 2), present = true),
        Villager("joel", "Joel", "Tricycle dispatcher, junkshop", SeasonDay(Season.DRY, 1), present = true),
        Villager("rosa", "Rosa", "Village Chief", SeasonDay(Season.DRY, 5), present = false),
        Villager("ben", "Ben", "Councilor", SeasonDay(Season.RAINY, 21), present = false),
        Villager("lita", "Lita", "Village Health Worker", SeasonDay(Season.COOL, 7), present = false),
        Villager("tomas", "Tomas", "Night watchman", SeasonDay(Season.TYPHOON, 4), present = false),
        Villager("iris", "Iris", "Librarian", SeasonDay(Season.RAINY, 14), present = false),
        Villager("joy", "Joy", "Day care teacher", SeasonDay(Season.DRY, 13), present = false),
        Villager("nora", "Nora", "Village Daily editor", SeasonDay(Season.TYPHOON, 23), present = false),
        Villager("dante", "Dante", "Carpenter", SeasonDay(Season.COOL, 5), present = true),
        Villager("ivy", "Ivy", "Nurse", SeasonDay(Season.TYPHOON, 24), present = true),
        Villager("paolo", "Paolo", "Freelance developer", SeasonDay(Season.TYPHOON, 27), present = true),
        Villager("celine", "Celine", "Baker", SeasonDay(Season.COOL, 14), present = true),
        Villager("raf", "Raf", "Tricycle driver", SeasonDay(Season.RAINY, 1), present = true),
        Villager("mika", "Mika", "Junior reporter", SeasonDay(Season.COOL, 26), present = true),
    )

    private val byId: Map<String, Villager> = ALL.associateBy { it.id }

    /** The villagers who stand in the world now. */
    val present: List<Villager> = ALL.filter { it.present }

    /** The six romance candidates who are villagers (CTL-897, design doc "Romance candidates"), in the roster's order. */
    val ROMANCE: List<Villager> = listOf("dante", "ivy", "paolo", "celine", "raf", "mika").map { id ->
        byId.getValue(id)
    }

    /** The villager with [id], or null. */
    fun byId(id: String): Villager? = byId[id]
}
