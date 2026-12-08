package com.creativegrpcx.cutetownlife.core.ui

import com.creativegrpcx.cutetownlife.core.model.Villagers
import com.creativegrpcx.cutetownlife.core.sim.Chore
import com.creativegrpcx.cutetownlife.core.sim.Notice
import com.creativegrpcx.cutetownlife.core.sim.NoticeFrom
import com.creativegrpcx.cutetownlife.core.sim.NoticeKind
import com.creativegrpcx.cutetownlife.core.sim.RingTier
import com.creativegrpcx.cutetownlife.core.sim.WeddingPlace
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

class MarriageTextsTest {
    private val ids = VILLAGERS_WITH_MARRIAGE_WORDS

    /** Every line a candidate can say or hear in the proposal, the wedding and married life. */
    private fun linesOf(id: String): List<String> = RingTier.entries.flatMap { ring ->
        checkNotNull(proposalScene(id, ring)).all +
            WeddingPlace.entries.flatMap { place -> checkNotNull(weddingScene(id, place, ring)).all }
    } + GreetingWeather.entries.map { checkNotNull(spouseGreeting(id, it)) } +
        Chore.entries.flatMap { checkNotNull(choreLines(id, it)).all } +
        listOf(movedInLine(id)) + separationCard(id).all

    @Test
    fun everyCandidateHasEverySceneAndLine() {
        assertEquals(Villagers.ROMANCE.map { it.id }, ids)
        for (id in ids) {
            for (ring in RingTier.entries) {
                assertNotNull(proposalScene(id, ring), "$id $ring")
                for (place in WeddingPlace.entries) assertNotNull(weddingScene(id, place, ring), "$id $place $ring")
            }
            for (weather in GreetingWeather.entries) assertNotNull(spouseGreeting(id, weather), "$id $weather")
            for (chore in Chore.entries) assertNotNull(choreLines(id, chore), "$id $chore")
        }
        assertNull(proposalScene("teddy", RingTier.SIMPLE))
        assertNull(weddingScene("teddy", WeddingPlace.PLAZA, RingTier.SIMPLE))
        assertNull(spouseGreeting("teddy", GreetingWeather.CLEAR))
        assertNull(choreLines("teddy", Chore.WATER_CROPS))
    }

    @Test
    fun noLineIsEmptyAndEveryLineFits() {
        val lines = ids.flatMap { linesOf(it) } + WeddingPlace.entries.map { it.title() } + listOf(
            Notice(9, NoticeFrom.VILLAGE_HALL, NoticeKind.WEDDING_TOMORROW, listOf("celine", "VILLAGE_HALL")).text(),
            Notice(9, NoticeFrom.VILLAGE_HALL, NoticeKind.WEDDING_MOVED, listOf("celine", "28")).text(),
        )
        for (line in lines) {
            assertTrue(line.isNotBlank(), "an empty line")
            assertTrue(line.length <= HeartScene.MAX_LINE, "too long (${line.length}): $line")
            assertTrue(line.first().isUpperCase(), "sentence case: $line")
        }
    }

    @Test
    fun theProposalHasOneWarmBeatAndTheRingShowsInIt() {
        for (id in ids) {
            val simple = checkNotNull(proposalScene(id, RingTier.SIMPLE))
            val fine = checkNotNull(proposalScene(id, RingTier.FINE))
            for (scene in listOf(simple, fine)) {
                assertEquals(2, scene.opening.size)
                assertEquals(1, scene.beats.size)
                assertEquals(2, scene.beats[0].replies.size)
                assertEquals(0, scene.beats[0].better)
                // Both replies are warm: either way, the same yes.
                assertEquals(scene.closing(listOf(0)), scene.closing(listOf(1)))
                assertEquals(1, scene.after.size)
            }
            assertTrue("Gold" in fine.closingBetter, "$id's fine ring is named: ${fine.closingBetter}")
            assertTrue("gold ring" in fine.setting)
            assertTrue(simple.closingBetter != fine.closingBetter)
        }
        assertEquals("Is that... a ring? Yes. Of course yes!", proposalScene("ivy", RingTier.SIMPLE)?.closingBetter)
        assertEquals("By the river", proposalScene("ivy", RingTier.SIMPLE, where = "By the river")?.setting)
    }

    @Test
    fun pilarMarriesYouAndCountsTheGuests() {
        for (id in ids) {
            for (place in WeddingPlace.entries) {
                val simple = checkNotNull(weddingScene(id, place, RingTier.SIMPLE))
                val fine = checkNotNull(weddingScene(id, place, RingTier.FINE))
                assertTrue("12 guests" in simple.setting, simple.setting)
                assertTrue("24 guests" in fine.setting, fine.setting)
                assertTrue("12 of you" in simple.opening[0].text)
                assertTrue("24 of you" in fine.opening[0].text)
                assertEquals(listOf(SceneSpeaker.OFFICIANT, SceneSpeaker.OFFICIANT), simple.opening.map { it.speaker })
                val beat = simple.beats.single()
                assertEquals(SceneSpeaker.OFFICIANT, beat.speaker)
                assertTrue(beat.line.startsWith("Put on the band"))
                assertEquals(0, beat.better)
                assertEquals(simple.closing(listOf(0)), simple.closing(listOf(1)), "both replies warm")
                assertEquals(SceneSpeaker.OFFICIANT, simple.after.single().speaker)
                assertTrue(Villagers.byId(id)!!.name in simple.opening[1].text)
            }
        }
        assertEquals(
            "The Village Hall at 10:00, 30 guests",
            weddingScene("raf", WeddingPlace.VILLAGE_HALL, RingTier.FINE, guests = 30)?.setting,
        )
    }

    @Test
    fun marriedLifeLines() {
        assertEquals("Ivy moved in. Her things are in the house.", movedInLine("ivy"))
        assertEquals("Dante moved in. His things are in the house.", movedInLine("dante"))
        val card = separationCard("ivy")
        assertEquals("Separate from Ivy?", card.title)
        assertTrue(card.lines.any { "friends" in it })
        assertTrue(card.lines.any { "No money or reputation" in it })
        assertEquals("Her plant stays in your furniture box.", card.lines.last())
        for (id in ids) {
            val water = checkNotNull(choreLines(id, Chore.WATER_CROPS))
            val feed = checkNotNull(choreLines(id, Chore.FEED_ANIMALS))
            assertEquals(6, (water.all + feed.all).toSet().size, "$id's chore lines differ")
            assertEquals(3, GreetingWeather.entries.map { spouseGreeting(id, it) }.toSet().size)
        }
    }
}
