package com.creativegrpcx.cutetownlife.core.ui

import com.creativegrpcx.cutetownlife.core.sim.Notice
import com.creativegrpcx.cutetownlife.core.sim.NoticeFrom
import com.creativegrpcx.cutetownlife.core.sim.NoticeKind
import com.creativegrpcx.cutetownlife.core.sim.Rank
import com.creativegrpcx.cutetownlife.core.sim.TownLevel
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
    fun theChiefIsTheMayorFromTown() {
        assertEquals("Chief", chiefTitle(TownLevel.VILLAGE))
        assertEquals("Mayor", chiefTitle(TownLevel.TOWN))
        assertEquals("Mayor", chiefTitle(TownLevel.CITY))
        assertEquals("Town", TownLevel.TOWN.title())
    }

    @Test
    fun theTownLevelNoticeHasItsLine() {
        val notice = Notice(5, NoticeFrom.VILLAGE_HALL, NoticeKind.TOWN_LEVEL, listOf(TownLevel.TOWN.name))
        assertEquals("We're a Town! The Chief is the Mayor now, and town jobs open.", notice.text())
        val city = Notice(5, NoticeFrom.VILLAGE_HALL, NoticeKind.TOWN_LEVEL, listOf(TownLevel.CITY.name))
        assertEquals(townLevelLine(TownLevel.CITY), city.text())
    }

    @Test
    fun everyLineFits() {
        val lines = Rank.entries.flatMap { listOf(it.title(), rankUpLine(it, 999_999_999)) } +
            TownLevel.entries.flatMap { listOf(it.title(), chiefTitle(it), townLevelLine(it)) }
        lines.forEach { assertTrue(it.length <= TOWN_MAX_LINE, "${it.length}: $it") }
    }
}
