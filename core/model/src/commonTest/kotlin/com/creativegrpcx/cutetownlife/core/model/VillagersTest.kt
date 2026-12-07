package com.creativegrpcx.cutetownlife.core.model

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class VillagersTest {
    @Test
    fun idsAreUniqueAndTheSevenPresentAreTheRostersFirst() {
        assertEquals(20, Villagers.ALL.size)
        assertEquals(Villagers.ALL.size, Villagers.ALL.map { it.id }.toSet().size)
        assertEquals(
            listOf("pilar", "teddy", "rudy", "carmen", "mel", "ramon", "joel"),
            Villagers.present.map { it.id },
        )
        assertEquals("Mel", Villagers.byId("mel")?.name)
    }

    @Test
    fun noBirthdayOnAFestivalOrAPaydayAndAtMostSixASeason() {
        Villagers.ALL.forEach { villager ->
            val (season, day) = villager.birthday
            assertTrue(day in 1..GameDate.DAYS_PER_SEASON, villager.id)
            assertTrue(day !in Calendar.paydays, "${villager.id} on a payday")
            assertTrue(Calendar.festivalsIn(season).none { it.day == day }, "${villager.id} on a festival")
        }
        Season.entries.forEach { season ->
            assertTrue(Calendar.birthdays.count { it.birthday.season == season } <= 6, "$season")
        }
    }

    @Test
    fun birthdaysOnFindsThemEveryYear() {
        // Mel: Rainy 11.
        assertEquals(listOf("mel"), Calendar.birthdaysOn(GameDate(28 + 11)).map { it.id })
        assertEquals(listOf("mel"), Calendar.birthdaysOn(GameDate(GameDate.DAYS_PER_YEAR + 28 + 11)).map { it.id })
        assertEquals(listOf("joel"), Calendar.birthdaysOn(Season.DRY, 1).map { it.id })
        assertEquals(emptyList(), Calendar.birthdaysOn(GameDate(2)))
        assertTrue(SeasonDay(Season.RAINY, 11).matches(GameDate(28 + 11)))
    }
}
