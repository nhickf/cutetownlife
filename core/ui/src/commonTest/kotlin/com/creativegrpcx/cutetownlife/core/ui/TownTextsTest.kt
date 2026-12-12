package com.creativegrpcx.cutetownlife.core.ui

import com.creativegrpcx.cutetownlife.core.model.Clock
import com.creativegrpcx.cutetownlife.core.sim.AnimalKind
import com.creativegrpcx.cutetownlife.core.sim.FairCategory
import com.creativegrpcx.cutetownlife.core.sim.FairVillage
import com.creativegrpcx.cutetownlife.core.sim.GrowingPain
import com.creativegrpcx.cutetownlife.core.sim.GrowthPace
import com.creativegrpcx.cutetownlife.core.sim.Notice
import com.creativegrpcx.cutetownlife.core.sim.NoticeFrom
import com.creativegrpcx.cutetownlife.core.sim.NoticeKind
import com.creativegrpcx.cutetownlife.core.sim.Rank
import com.creativegrpcx.cutetownlife.core.sim.Route
import com.creativegrpcx.cutetownlife.core.sim.RouteMode
import com.creativegrpcx.cutetownlife.core.sim.TownLevel
import com.creativegrpcx.cutetownlife.core.sim.TownProject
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
    fun theGrowingPainNoticeHasItsLines() {
        // CTL-1024: args are the pain's key and "started" or "ended".
        GrowingPain.entries.forEach { pain ->
            listOf("started" to true, "ended" to false).forEach { (how, started) ->
                val notice = Notice(5, NoticeFrom.VILLAGE_HALL, NoticeKind.GROWING_PAIN, listOf(pain.key, how))
                assertEquals(growingPainLine(pain, started), notice.text())
                assertTrue(notice.text().length <= TOWN_MAX_LINE, notice.text())
            }
        }
        assertEquals(
            "Rents and land tax are rising. Affordable housing would ease them.",
            Notice(5, NoticeFrom.VILLAGE_HALL, NoticeKind.GROWING_PAIN, listOf("costs", "started")).text(),
        )
        assertEquals("Affordable housing", TownProject.AFFORDABLE_HOUSING.title)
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
            listOf(
                residentsLine(999, 1_000),
                POLICE_PATROL_LINE,
                TOP_LEVEL_LINE,
                PROJECT_NOT_STARTED,
                PROJECT_BUILT,
                GIVE_TO_FUND,
            ) +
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

    @Test
    fun theTownsNewLinesNameTheBarberShopThePoliceAndTheFirefighters() {
        val lines = townLevelUpNew(TownLevel.TOWN, "Sixteen letters!")
        assertEquals(2, lines.size)
        val all = lines.joinToString(" ")
        listOf("Mayor Sixteen letters!", "barber shop", "police", "firefighters", "restaurant", "repair shop")
            .forEach { assertTrue(it in all, "$it in $all") }
        assertEquals("The police patrol the village now.", POLICE_PATROL_LINE)
    }
}

class FairScreenTextsTest {
    @Test
    fun theFairsScreenWordsFitAndHaveTheirForm() {
        val name = "Sixteen letters!"
        val lines = FairCategory.entries.flatMap { c ->
            listOf(
                c.heading(),
                fairEntryTitle(c),
                fairNothingLine(c),
                fairEnteredToast("Gold sweet rice cake", c, 104),
                fairWonLine(c, name),
            ) + FairVillage.entries.map { fairLostLine(c, it) }
        } + listOf(
            REGIONAL_FAIR_TITLE,
            fairWhenLine(20, 3),
            fairEntriesLine(20, open = true, today = false, closes = "17:00"),
            fairEntriesLine(20, open = false, today = true, closes = "17:00"),
            fairEntriesLine(20, open = false, today = false, closes = "17:00"),
            FAIR_VILLAGER_ENTRY,
            fairEntryLine("Gold sweet rice cake", name, 104),
            fairYoursLine("Gold sweet rice cake", 104),
            FAIR_ENTRY_NOTE,
            fairTomorrowLine("17:00"),
            FAIR_CALENDAR_DETAIL,
            fairVillagerEntryLine("Grandma Pilar"),
            fairBestAnimalLine(fairAnimalName(AnimalKind.CHICKEN), 100),
            fairYourStallLine(100),
            fairStallPartsLine(35, 70, 1_000, 200),
            fairAnimalPartsLine(100, 10),
            FAIR_ANIMAL_NOTE,
            atTheFairLine(20),
            atTheFairDetail("Hen 12", 20),
        )
        lines.forEach { assertTrue(it.length <= TOWN_MAX_LINE, "${it.length}: $it") }
        assertEquals("Best crop", FairCategory.CROP.heading())
        assertEquals("Your best hen · 78", fairBestAnimalLine("Hen", 78))
        assertEquals("Your stall · 64", fairYourStallLine(64))
        assertEquals("1 regular +2 · 40 sold yesterday +8", fairStallPartsLine(1, 2, 40, 8))
        assertEquals("Happiness 80", fairAnimalPartsLine(80, null))
        assertEquals("Happiness 80 · fed two days +10", fairAnimalPartsLine(80, 10))
        assertEquals("At the fair on Cool 20", atTheFairLine(20))
        assertEquals("Gold tomato", fairItemLine("Gold", "Tomato"))
        assertEquals("Tomato", fairItemLine(null, "Tomato"))
        assertEquals("Cool 20 · in the City · against 3 villages", fairWhenLine(20, 3))
        assertEquals(
            "Best crop went to Bagong Nayon. More visitors all next year.",
            fairWonLine(FairCategory.CROP, "Bagong Nayon"),
        )
        assertEquals("San Isidro took best crop this year.", fairLostLine(FairCategory.CROP, FairVillage.SAN_ISIDRO))
        assertEquals("Regional fair tomorrow: enter at the Village Hall until 17:00.", fairTomorrowLine("17:00"))
    }

    @Test
    fun theRegionWordsHaveTheirFormAndFit() {
        assertEquals("Quarry · 40 min by jeep · ₱25", routeTripLine(Route.QUARRY, 40, 25, RouteMode.JEEP))
        assertEquals("City · 60 min by jeep · ₱30 each way", routeTripLine(Route.CITY, 60, 30, RouteMode.JEEP))
        assertEquals("Island · 45 min by boat · ₱50", routeTripLine(Route.ISLAND, 45, 50, RouteMode.BOAT))
        assertEquals(
            "Jeeps 06:00–18:00 from the jeep stop",
            ridesLine(Route.QUARRY, RouteMode.JEEP, Clock.at(6, 0), Clock.at(18, 0)),
        )
        val both = listOf(TownProject.WAITING_SHED, TownProject.QUARRY_ROAD)
        assertEquals("City · opens with the waiting shed and the road repair", routeClosedTitle(Route.CITY, both))
        assertEquals("Opens with the fishing pier", routeOpensWithLine(listOf(TownProject.FISHING_PIER)))
        assertEquals("Kai is at the Quarry", whoIsAtLine("Kai", Route.QUARRY))
        assertEquals("Lena is in the Village", whoIsAtLine("Lena", null))
        val name = "Sixteen letters!"
        val lines = Route.entries.flatMap { r ->
            RouteMode.entries.flatMap { m ->
                listOf(
                    routeTripLine(r, 999, 9_999, m),
                    ridesLine(r, m, Clock.at(6, 0), Clock.at(18, 0)),
                    whoIsAtLine(name, r),
                    routeClosedTitle(r, both),
                )
            }
        } + listOf(
            routeOpensWithLine(both), whoIsAtLine(name, null), MAP_LATER, LATER_UPDATE, COUNCIL_PICKS,
            TRAVEL_FROM_STOP, REGION_HINT, YOU_ARE_HERE,
            routeProjectLine(TownProject.FOUNDERS_STATUE, "building · done Typhoon 28"),
            routeProjectLine(TownProject.FISHING_PIER, "₱999,999 of ₱1,000,000"),
        )
        lines.forEach { assertTrue(it.length <= TOWN_MAX_LINE, "too long: $it") }
    }
}
