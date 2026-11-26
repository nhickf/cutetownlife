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
    fun dayZeroIsRejected() {
        assertFailsWith<IllegalArgumentException> { GameDate(0) }
    }
}
