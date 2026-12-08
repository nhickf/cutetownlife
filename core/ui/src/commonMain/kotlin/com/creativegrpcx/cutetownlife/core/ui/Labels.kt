package com.creativegrpcx.cutetownlife.core.ui

import com.creativegrpcx.cutetownlife.core.model.GameDate
import com.creativegrpcx.cutetownlife.core.model.Season
import com.creativegrpcx.cutetownlife.core.model.Weekday

/** The season and day as the game writes them: "Dry 3". */
val GameDate.dayLabel: String
    get() = "${season.label} $dayOfSeason"

/** The season, day and weekday, as the HUD and the morning card write them (D-103): "Dry 14 · Sun". */
val GameDate.dayWeekLabel: String get() = "$dayLabel · ${weekday.short}"

/** The weekday's three-letter English name: "Mon". */
val Weekday.short: String get() = name.take(3).lowercase().replaceFirstChar { it.uppercase() }

/** The season's name: "Typhoon". */
val Season.label: String get() = name.lowercase().replaceFirstChar { it.uppercase() }

/** The full date: "Year 1 · Dry 3". */
val GameDate.label: String get() = "Year $year · $dayLabel"

/** Pesos with thousands separators: "₱1,500", "-₱20". */
fun pesos(amount: Long): String {
    val digits = (if (amount < 0) -amount else amount).toString()
    val grouped = digits.reversed().chunked(3).joinToString(",").reversed()
    return if (amount < 0) "-₱$grouped" else "₱$grouped"
}

/** An item's name from its catalog id: "chicken_meat" -> "Chicken meat" (until the catalog carries names). */
fun itemName(id: String): String = NAMES[id] ?: id.replace('_', ' ').replaceFirstChar { it.uppercase() }

/** Names the id doesn't spell out (D-1301's menu, D-904's snacks). */
private val NAMES = mapOf(
    "fried_egg_rice" to "Fried egg with rice",
    // CTL-889's festival snacks (D-904).
    "halo_halo" to "Halo-halo",
    "pork_bbq" to "Pork barbecue",
)

/** Time played: "45m", "2h 05m". */
fun playTime(seconds: Long): String {
    val minutes = seconds / 60
    val hours = minutes / 60
    val rest = minutes % 60
    return if (hours == 0L) "${rest}m" else "${hours}h ${rest.toString().padStart(2, '0')}m"
}
