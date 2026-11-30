package com.creativegrpcx.cutetownlife.core.ui

import com.creativegrpcx.cutetownlife.core.model.GameDate
import kotlin.test.Test
import kotlin.test.assertEquals

class LabelsTest {
    @Test
    fun datesNameTheSeasonDayAndYear() {
        assertEquals("Year 1 · Dry 1", GameDate.FIRST.label)
        assertEquals("Rainy 3", GameDate(31).dayLabel)
        assertEquals("Year 2 · Dry 1", GameDate(113).label)
    }

    @Test
    fun theHudDateNamesTheWeekday() {
        assertEquals("Dry 1 · Mon", GameDate(1).dayWeekLabel)
        assertEquals("Dry 14 · Sun", GameDate(14).dayWeekLabel)
        assertEquals("Rainy 1 · Mon", GameDate(29).dayWeekLabel)
    }

    @Test
    fun pesosGroupThousands() {
        assertEquals("₱0", pesos(0))
        assertEquals("₱950", pesos(950))
        assertEquals("₱1,500", pesos(1_500))
        assertEquals("₱1,234,567", pesos(1_234_567))
        assertEquals("-₱20", pesos(-20))
    }

    @Test
    fun playTimeInHoursAndMinutes() {
        assertEquals("0m", playTime(59))
        assertEquals("45m", playTime(45 * 60))
        assertEquals("2h 05m", playTime(2 * 3600 + 5 * 60 + 30))
    }
}
