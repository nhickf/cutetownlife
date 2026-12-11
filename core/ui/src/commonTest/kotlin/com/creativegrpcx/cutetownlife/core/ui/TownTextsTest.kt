package com.creativegrpcx.cutetownlife.core.ui

import com.creativegrpcx.cutetownlife.core.sim.Notice
import com.creativegrpcx.cutetownlife.core.sim.NoticeFrom
import com.creativegrpcx.cutetownlife.core.sim.NoticeKind
import com.creativegrpcx.cutetownlife.core.sim.Rank
import com.creativegrpcx.cutetownlife.core.sim.TownTunables
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class TownTextsTest {
    @Test
    fun theRankLinesHaveTheirForm() {
        assertEquals("You're Known at the Market now: net worth ₱50,000.", rankUpLine(Rank.KNOWN_AT_MARKET, 50_000))
        assertEquals("You're an Entrepreneur now: net worth ₱250,000.", rankUpLine(Rank.ENTREPRENEUR, 250_000))
        assertEquals(
            "Net worth ₱1,000,000. A plaque goes up in the Hall of Fame.",
            rankUpLine(Rank.VILLAGE_TYCOON, 1_000_000),
        )
    }

    @Test
    fun theNoticeReadsAsTheMorningLine() {
        val town = TownTunables()
        Rank.entries.forEach {
            val pesos = town.pesosFor(it)!!
            val notice = Notice(5, NoticeFrom.VILLAGE_HALL, NoticeKind.RANK_UP, listOf(it.name, pesos.toString()))
            assertEquals(rankUpLine(it, pesos), notice.text())
        }
    }

    @Test
    fun everyLineFits() {
        val lines = Rank.entries.flatMap { listOf(it.title(), rankUpLine(it, 999_999_999)) }
        lines.forEach { assertTrue(it.length <= TOWN_MAX_LINE, "${it.length}: $it") }
    }
}
