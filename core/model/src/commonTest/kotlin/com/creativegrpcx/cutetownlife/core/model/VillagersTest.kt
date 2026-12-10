package com.creativegrpcx.cutetownlife.core.model

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class VillagersTest {
    @Test
    fun idsAreUniqueAndTheOriginalSevenAreTheRostersFirst() {
        assertEquals(20, Villagers.ALL.size)
        assertEquals(Villagers.ALL.size, Villagers.ALL.map { it.id }.toSet().size)
        val seven = listOf("pilar", "teddy", "rudy", "carmen", "mel", "ramon", "joel")
        assertEquals(seven, Villagers.ALL.take(7).map { it.id })
        // CTL-920: all twenty are present, in the roster's order.
        assertEquals(Villagers.ALL, Villagers.present)
        assertEquals(20, Villagers.present.size)
        assertEquals("Mel", Villagers.byId("mel")?.name)
    }

    @Test
    fun theRomanceCandidatesAreTheSixVillagerCandidates() {
        assertEquals(listOf("dante", "ivy", "paolo", "celine", "raf", "mika"), Villagers.ROMANCE.map { it.id })
        assertTrue(Villagers.ROMANCE.all { it.present })
        // CTL-920: the last seven are present and none of them is a romance candidate.
        val lastSeven = listOf("rosa", "ben", "lita", "tomas", "iris", "joy", "nora")
        assertEquals(lastSeven, Villagers.ALL.drop(7).take(7).map { it.id })
        assertTrue(lastSeven.all { id -> Villagers.byId(id)!!.present && Villagers.ROMANCE.none { it.id == id } })
        assertTrue(Villagers.ALL.none { !it.present })
    }

    @Test
    fun noBirthdayOnAFestivalOrAPaydayAndAtMostSixASeason() {
        Villagers.ALL.forEach { villager ->
            val (season, day) = villager.birthday
            assertTrue(day in 1..GameDate.DAYS_PER_SEASON, villager.id)
            assertTrue(day !in Calendar.paydays, "${villager.id} on a payday")
            assertTrue(Calendar.festivalsIn(season).none { it.day == day }, "${villager.id} on a festival")
        }
        Season.entries.forEach { season ->
            assertTrue(Calendar.birthdays.count { it.birthday.season == season } <= 6, "$season")
        }
    }

    @Test
    fun joyOrganisesThePlantingContest() {
        // CTL-920: the roster's "Organizes the Planting Festival".
        val planting = Calendar.festivals.single { it.name == "Planting Festival" }
        assertEquals("joy", planting.contest.organiser)
        assertTrue(Villagers.byId("joy")!!.present)
    }

    @Test
    fun birthdaysOnFindsThemEveryYear() {
        // Mel: Rainy 11.
        assertEquals(listOf("mel"), Calendar.birthdaysOn(GameDate(28 + 11)).map { it.id })
        assertEquals(listOf("mel"), Calendar.birthdaysOn(GameDate(GameDate.DAYS_PER_YEAR + 28 + 11)).map { it.id })
        assertEquals(listOf("joel"), Calendar.birthdaysOn(Season.DRY, 1).map { it.id })
        assertEquals(emptyList(), Calendar.birthdaysOn(GameDate(2)))
        assertTrue(SeasonDay(Season.RAINY, 11).matches(GameDate(28 + 11)))
    }
}
