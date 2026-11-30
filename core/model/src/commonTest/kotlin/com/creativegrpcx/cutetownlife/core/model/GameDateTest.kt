package com.creativegrpcx.cutetownlife.core.model

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class GameDateTest {
    @Test
    fun seasonsFollowTheCalendar() {
        assertEquals(Season.DRY, GameDate(1).season)
        assertEquals(Season.DRY, GameDate(28).season)
        assertEquals(Season.RAINY, GameDate(29).season)
        assertEquals(Season.TYPHOON, GameDate(57).season)
        assertEquals(Season.COOL, GameDate(112).season)
    }

    @Test
    fun aYearIs112Days() {
        assertEquals(1, GameDate(112).year)
        assertEquals(2, GameDate(113).year)
        assertEquals(Season.DRY, GameDate(113).season)
        assertEquals(1, GameDate(113).dayOfSeason)
    }

    @Test
    fun paydaysAreThe15thAnd28th() {
        assertTrue(GameDate(15).isPayday)
        assertTrue(GameDate(28).isPayday)
        assertTrue(GameDate(29 + 14).isPayday)
        assertFalse(GameDate(16).isPayday)
    }

    @Test
    fun everySeasonStartsOnAMonday() {
        assertEquals(Weekday.MONDAY, GameDate(1).weekday)
        assertEquals(Weekday.SUNDAY, GameDate(7).weekday)
        assertEquals(Weekday.MONDAY, GameDate(8).weekday)
        assertEquals(Weekday.SUNDAY, GameDate(28).weekday)
        assertEquals(Weekday.MONDAY, GameDate(29).weekday, "Rainy 1")
        assertEquals(Weekday.MONDAY, GameDate(113).weekday, "Year 2, Dry 1")
        // The La Niña / El Niño extra week: days 29–35 of a season.
        assertEquals(Weekday.MONDAY, Weekday.ofDayOfSeason(29))
        assertEquals(Weekday.SUNDAY, Weekday.ofDayOfSeason(35))
    }

    @Test
    fun dayZeroIsRejected() {
        assertFailsWith<IllegalArgumentException> { GameDate(0) }
    }
}
