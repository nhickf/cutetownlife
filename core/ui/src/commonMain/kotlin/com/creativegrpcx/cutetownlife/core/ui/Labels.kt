package com.creativegrpcx.cutetownlife.core.ui

import com.creativegrpcx.cutetownlife.core.model.GameDate

/** The season and day as the game writes them: "Dry 3". */
val GameDate.dayLabel: String
    get() = "${season.name.lowercase().replaceFirstChar { it.uppercase() }} $dayOfSeason"

/** The full date: "Year 1 · Dry 3". */
val GameDate.label: String get() = "Year $year · $dayLabel"

/** Pesos with thousands separators: "₱1,500", "-₱20". */
fun pesos(amount: Long): String {
    val digits = (if (amount < 0) -amount else amount).toString()
    val grouped = digits.reversed().chunked(3).joinToString(",").reversed()
    return if (amount < 0) "-₱$grouped" else "₱$grouped"
}

/** Time played: "45m", "2h 05m". */
fun playTime(seconds: Long): String {
    val minutes = seconds / 60
    val hours = minutes / 60
    val rest = minutes % 60
    return if (hours == 0L) "${rest}m" else "${hours}h ${rest.toString().padStart(2, '0')}m"
}
