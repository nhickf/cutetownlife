package com.creativegrpcx.cutetownlife.core.model

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class ClockTest {
    @Test
    fun theDayRunsFromFiveToTwo() {
        assertEquals(0, Clock.at(5, 0).minutes)
        assertEquals(1_140, Clock.MIDNIGHT.minutes)
        assertEquals(1_260, Clock.at(2, 0).minutes)
        assertEquals(Clock.DAY_END, Clock.at(2, 0))
    }

    @Test
    fun wallTimeReadsBack() {
        assertEquals("05:00", Clock.DAY_START.toString())
        assertEquals("23:30", Clock.at(23, 30).toString())
        assertEquals("00:30", Clock.at(0, 30).toString())
        assertEquals("02:00", Clock.DAY_END.toString())
    }

    @Test
    fun afterMidnightStartsAtMidnight() {
        assertFalse(Clock.at(23, 59).isAfterMidnight)
        assertTrue(Clock.MIDNIGHT.isAfterMidnight)
    }

    @Test
    fun timesOffTheClockAreRefused() {
        assertFailsWith<IllegalArgumentException> { Clock.at(3, 0) }
        assertFailsWith<IllegalArgumentException> { Clock.DAY_END + 1 }
    }
}
