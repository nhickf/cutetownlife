package com.creativegrpcx.cutetownlife.core.model

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

class CalendarTest {
    @Test
    fun everySeasonHasTwoFestivalsNeverOnAPayday() {
        Season.entries.forEach { season ->
            val days = Calendar.festivalsIn(season).map { it.day }
            assertEquals(2, days.size, "$season")
            assertTrue(days.none { it in Calendar.paydays }, "$season: $days")
        }
        assertEquals(listOf(15, 28), Calendar.paydays)
    }

    @Test
    fun festivalOnFindsTheDocsDays() {
        assertEquals("Summer Fruit Fair", Calendar.festivalOn(GameDate(10))?.name)
        assertEquals("Village Fiesta", Calendar.festivalOn(GameDate(22))?.name)
        assertEquals("Planting Festival", Calendar.festivalOn(GameDate(28 + 3))?.name)
        assertEquals("Rainy Day Bazaar", Calendar.festivalOn(GameDate(28 + 18))?.name)
        assertEquals("Rice Harvest Thanksgiving", Calendar.festivalOn(GameDate(56 + 6))?.name)
        assertEquals("Neighbors' Day", Calendar.festivalOn(GameDate(56 + 20))?.name)
        assertEquals("Harvest Fair", Calendar.festivalOn(GameDate(84 + 12))?.name)
        assertEquals("Christmas Festival", Calendar.festivalOn(GameDate(84 + 25))?.name)
        // Year 2 repeats them.
        assertEquals("Summer Fruit Fair", Calendar.festivalOn(GameDate(GameDate.DAYS_PER_YEAR + 10))?.name)
        assertNull(Calendar.festivalOn(GameDate(14)))
        assertNull(Calendar.festivalOn(GameDate(28)))
    }

    @Test
    fun paydaysAreThe15thAndThe28th() {
        assertTrue(Calendar.isPayday(GameDate(15)))
        assertTrue(Calendar.isPayday(GameDate(28 + 28)))
        assertFalse(Calendar.isPayday(GameDate(14)))
    }
}
