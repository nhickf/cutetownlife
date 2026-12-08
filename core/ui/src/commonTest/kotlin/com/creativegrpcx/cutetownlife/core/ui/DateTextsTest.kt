package com.creativegrpcx.cutetownlife.core.ui

import com.creativegrpcx.cutetownlife.core.model.Villagers
import com.creativegrpcx.cutetownlife.core.sim.DatePlace
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

class DateTextsTest {
    private val rolls = listOf(listOf(0, 0), listOf(0, 1), listOf(1, 0), listOf(1, 1))

    @Test
    fun everyCandidateHasEveryPlace() {
        assertEquals(Villagers.ROMANCE.map { it.id }, VILLAGERS_WITH_DATE_SCENES)
        for (id in VILLAGERS_WITH_DATE_SCENES) {
            for (place in DatePlace.entries) {
                for (better in rolls) assertNotNull(dateScene(id, place, better), "$id $place $better")
            }
        }
        assertNull(dateScene("teddy", DatePlace.PLAZA_STROLL, listOf(0, 1)))
        assertNull(dateScene("ivy", DatePlace.PLAZA_STROLL, listOf(0)))
        assertNull(dateScene("ivy", DatePlace.PLAZA_STROLL, listOf(0, 2)))
    }

    @Test
    fun theBetterReplyStandsWhereTheEngineRolledIt() {
        for (id in VILLAGERS_WITH_DATE_SCENES) {
            for (place in DatePlace.entries) {
                val a = checkNotNull(dateScene(id, place, listOf(0, 1)))
                val b = checkNotNull(dateScene(id, place, listOf(1, 0)))
                assertEquals(listOf(0, 1), a.beats.map { it.better })
                assertEquals(listOf(1, 0), b.beats.map { it.better })
                // The same two replies, swapped: the better one is the partner's own line in both.
                assertEquals(a.beats[0].replies[0], b.beats[0].replies[1])
                assertEquals(a.beats[1].replies[1], b.beats[1].replies[0])
                assertEquals(2, a.opening.size)
                assertEquals(a.closingBetter, a.closing(listOf(0, 1)))
                assertEquals(a.closingOther, a.closing(listOf(0, 0)))
            }
        }
    }

    @Test
    fun theBetterRepliesDifferByPartner() {
        val ivy = checkNotNull(dateScene("ivy", DatePlace.EATERY_DINNER, listOf(0, 0)))
        val raf = checkNotNull(dateScene("raf", DatePlace.EATERY_DINNER, listOf(0, 0)))
        assertTrue("chicken soup" in ivy.beats[0].replies[0])
        assertTrue("grilled fish" in raf.beats[0].replies[0])
        assertEquals(ivy.beats[0].replies[1], raf.beats[0].replies[1])
    }

    @Test
    fun everyLineFitsAndIsSentenceCase() {
        val lines = VILLAGERS_WITH_DATE_SCENES.flatMap { id ->
            DatePlace.entries.flatMap { place -> rolls.flatMap { checkNotNull(dateScene(id, place, it)).all } }
        } + listOf(ASK_OUT_YES, askOutNo(null), askOutNo("Celine")) + DatePlace.entries.map { it.title() }
        for (line in lines) {
            assertTrue(line.length <= HeartScene.MAX_LINE, "too long: $line")
            assertTrue(line.first().isUpperCase(), "sentence case: $line")
        }
    }

    @Test
    fun theAskLines() {
        assertEquals("A bracelet? For me? ...Yes.", ASK_OUT_YES)
        assertEquals("I'm seeing someone. Still friends?", askOutNo(null))
        assertEquals("Aren't you seeing Celine? Still friends.", askOutNo("Celine"))
        assertEquals("Riverside at sunset", DatePlace.RIVERSIDE_SUNSET.title())
    }
}
