package com.creativegrpcx.cutetownlife.core.ui

import com.creativegrpcx.cutetownlife.core.sim.FairCategory
import com.creativegrpcx.cutetownlife.core.sim.FairVillage
import com.creativegrpcx.cutetownlife.core.sim.GrowthPace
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

    private fun fair(crop: FairVillage, dish: FairVillage): String = Notice(
        5,
        NoticeFrom.VILLAGE_HALL,
        NoticeKind.FAIR_RESULTS,
        listOf("CROP", "1", crop.name, "", "DISH", "2", dish.name, ""),
    ).text()

    @Test
    fun theFairNoticeNamesEachCategorysWinner() {
        val home = FairVillage.HOME
        assertEquals("Regional fair: we won best crop and best dish!", fair(home, home))
        assertEquals("Regional fair: we won best crop; Malaya took best dish.", fair(home, FairVillage.MALAYA))
        assertEquals(
            "Regional fair: Malaya took best crop and best dish.",
            fair(FairVillage.MALAYA, FairVillage.MALAYA),
        )
        assertEquals(
            "Regional fair: San Isidro took best crop and Bagumbayan best dish.",
            fair(FairVillage.SAN_ISIDRO, FairVillage.BAGUMBAYAN),
        )
    }

    @Test
    fun everyLineFits() {
        val fairLines = FairVillage.entries.flatMap { crop -> FairVillage.entries.map { dish -> fair(crop, dish) } } +
            FairVillage.entries.map { it.title() } + FairCategory.entries.map { it.title() }
        val lines = Rank.entries.flatMap { listOf(it.title(), rankUpLine(it, 999_999_999)) } +
            TownLevel.entries.flatMap { listOf(it.title(), chiefTitle(it), townLevelLine(it)) } +
            TownLevel.entries.flatMap {
                listOf(
                    townBoardHeading("Sampaguita Heights", it),
                    nextLevelLine(it, 1_000, 3),
                    levelOpensLine(it),
                    townLevelUpTitle(it, 1_000),
                    jobOpensAtLine(it),
                ) + townLevelUpNew(it, "Celine")
            } +
            GrowthPace.entries.flatMap { listOf(it.title(), it.line) } +
            listOf(residentsLine(999, 1_000), TOP_LEVEL_LINE, PROJECT_NOT_STARTED, PROJECT_BUILT, GIVE_TO_FUND) +
            listOf(
                TOWN_TAB,
                LEGACY_TAB,
                legacyIntroLine(2),
                legacyOpenFromLine(2),
                legacyVisitorsLine(2),
                LEGACY_NEXT,
                legacyFundingLine("₱999,999 of ₱1,000,000"),
                LEGACY_PLAQUE_THANKS,
                LEGACY_PLAQUE_FUND_ONLY,
                LEGACY_PLAQUE_BACK,
            )
        (lines + fairLines).forEach { assertTrue(it.length <= TOWN_MAX_LINE, "${it.length}: $it") }
    }

    @Test
    fun theTownBoardAndCardHaveTheirForm() {
        assertEquals("Bagong Nayon · Village", townBoardHeading("Bagong Nayon", TownLevel.VILLAGE))
        assertEquals("214 of 300 residents", residentsLine(214, 300))
        assertEquals("City · 1,000 residents and 3 legacy projects", nextLevelLine(TownLevel.CITY, 1_000, 3))
        assertEquals("We're a Town! 300 residents and three projects.", townLevelUpTitle(TownLevel.TOWN, 300))
        assertEquals("Normal pace: a Town in about two years.", GrowthPace.NORMAL.line)
        assertEquals("Opens at Town level", jobOpensAtLine(TownLevel.TOWN))
    }
}
