package com.creativegrpcx.cutetownlife.core.ui

import com.creativegrpcx.cutetownlife.core.model.GameDate
import com.creativegrpcx.cutetownlife.core.sim.Notice
import com.creativegrpcx.cutetownlife.core.sim.NoticeFrom
import com.creativegrpcx.cutetownlife.core.sim.NoticeKind
import com.creativegrpcx.cutetownlife.core.sim.Plaque
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class HallOfFameTextsTest {
    @Test
    fun everyPlaqueHasATitleAndARule() {
        Plaque.entries.forEach {
            assertTrue(it.title().isNotBlank(), it.name)
            assertTrue(it.earnedBy().isNotBlank(), it.name)
        }
        assertEquals(Plaque.entries.size, Plaque.entries.map { it.title() }.toSet().size)
    }

    @Test
    fun theMorningLineHasItsForm() {
        assertEquals(
            "A plaque for you at the Hall of Fame: every fish caught.",
            plaqueMorningLine(Plaque.EVERY_FISH),
        )
        Plaque.entries.forEach {
            assertTrue(plaqueMorningLine(it).startsWith("A plaque for you at the Hall of Fame: "), it.name)
            assertTrue(plaqueMorningLine(it).endsWith("."), it.name)
        }
    }

    @Test
    fun theNoticeReadsAsTheMorningLine() {
        Plaque.entries.forEach {
            val notice = Notice(5, NoticeFrom.VILLAGE_HALL, NoticeKind.PLAQUE_EARNED, listOf(it.name))
            assertEquals(plaqueMorningLine(it), notice.text())
        }
    }

    @Test
    fun theWhoLineNamesTheDay() {
        val date = GameDate(40)
        assertEquals("Mara · ${date.dayLabel}, year 1", plaqueWhoLine("Mara", date))
    }

    @Test
    fun everyLineFits() {
        val lines = Plaque.entries.flatMap {
            listOf(it.title(), it.earnedBy(), plaqueMorningLine(it), plaqueWhoLine("Sixteen letters ab", GameDate(400)))
        } + COMING_LATER
        lines.forEach { assertTrue(it.length <= HALL_MAX_LINE, "${it.length}: $it") }
    }
}
