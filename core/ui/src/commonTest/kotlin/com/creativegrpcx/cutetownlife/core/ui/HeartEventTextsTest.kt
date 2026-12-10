package com.creativegrpcx.cutetownlife.core.ui

import com.creativegrpcx.cutetownlife.core.model.Villagers
import com.creativegrpcx.cutetownlife.core.sim.HeartEvents
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

class HeartEventTextsTest {
    @Test
    fun everyHeartEventHasItsScene() {
        for (villager in VILLAGERS_WITH_HEART_SCENES) {
            for (event in HeartEvents.of(villager)) {
                assertNotNull(heartScene(villager, event.hearts), "$villager at ${event.hearts} hearts has no scene")
            }
        }
        // CTL-923: all twenty present villagers have their words (CTL-898's thirteen and the last seven).
        assertEquals(HeartEvents.BY_VILLAGER.keys, VILLAGERS_WITH_HEART_SCENES.toSet())
        assertEquals(Villagers.ALL.filter { it.present }.map { it.id }.toSet(), HeartEvents.BY_VILLAGER.keys)
        assertEquals(20, VILLAGERS_WITH_HEART_SCENES.size)
        assertTrue(Villagers.ROMANCE.all { heartScene(it.id, 2) != null && heartScene(it.id, 10) != null })
    }

    @Test
    fun noSceneWithoutAnEvent() {
        for (villager in VILLAGERS_WITH_HEART_SCENES) {
            val withEvent = HeartEvents.of(villager).map { it.hearts }
            for (hearts in (0..10).filter { it !in withEvent }) {
                assertNull(heartScene(villager, hearts), "$villager $hearts")
            }
        }
        assertNull(heartScene("rosa", 3))
        assertNull(heartScene("stranger", 2))
    }

    @Test
    fun everySceneHasTwoBeatsOfTwoRepliesAndTheEnginesBetterReply() {
        for (villager in VILLAGERS_WITH_HEART_SCENES) {
            for (event in HeartEvents.of(villager)) {
                val scene = checkNotNull(heartScene(villager, event.hearts))
                val where = "$villager at ${event.hearts}"
                assertEquals(event.beats, scene.beats.size, where)
                assertEquals(2, event.beats, where)
                scene.beats.forEach { assertEquals(2, it.replies.size, where) }
                assertEquals(event.better, scene.beats.map { it.better }, "$where: better replies")
                assertTrue(scene.opening.size in 2..4, "$where: ${scene.opening.size} opening lines")
                assertTrue(scene.closingBetter != scene.closingOther, "$where: one closing for both")
            }
        }
    }

    @Test
    fun everyLineIsShortAndNotBlank() {
        for (villager in VILLAGERS_WITH_HEART_SCENES) {
            for (event in HeartEvents.of(villager)) {
                for (line in checkNotNull(heartScene(villager, event.hearts)).all) {
                    assertTrue(line.isNotBlank(), "$villager at ${event.hearts} has a blank line")
                    assertTrue(line == line.trim(), "$villager: '$line' has spaces at an end")
                    assertTrue(
                        line.length <= HeartScene.MAX_LINE,
                        "$villager at ${event.hearts}: '$line' is ${line.length} characters",
                    )
                }
            }
        }
    }

    @Test
    fun theCandidatesEightHintsAtTheBracelet() {
        for (villager in Villagers.ROMANCE) {
            val scene = checkNotNull(heartScene(villager.id, 8))
            assertTrue(scene.all.any { "friendship bracelets" in it }, "${villager.id} at 8 hearts: no bracelet hint")
        }
    }

    @Test
    fun theLastSevenHaveThirtyFiveScenes() {
        val lastSeven = listOf("rosa", "ben", "lita", "tomas", "iris", "joy", "nora")
        val scenes = lastSeven.flatMap { id -> listOf(2, 4, 6, 8, 10).mapNotNull { heartScene(id, it) } }
        assertEquals(35, scenes.size)
        // Friendship, not romance: none of them is a candidate, and no scene hints at the bracelet.
        assertTrue(lastSeven.none { id -> Villagers.ROMANCE.any { it.id == id } })
        assertTrue(scenes.none { scene -> scene.all.any { "bracelet" in it } })
    }

    @Test
    fun theArcsThePoAskedFor() {
        assertTrue(checkNotNull(heartScene("rosa", 10)).all.any { "keep this village going" in it })
        assertTrue(checkNotNull(heartScene("ben", 8)).all.any { "never stopped being friends" in it })
        assertTrue(checkNotNull(heartScene("lita", 10)).all.any { "village's health" in it })
        assertTrue(checkNotNull(heartScene("tomas", 6)).all.any { "secret" in it })
        assertTrue(checkNotNull(heartScene("tomas", 10)).setting.startsWith("The bridge at night"))
        assertTrue(checkNotNull(heartScene("iris", 10)).all.any { "first display" in it })
        assertTrue(checkNotNull(heartScene("joy", 4)).all.any { "Planting Festival" in it })
        assertTrue(checkNotNull(heartScene("nora", 8)).all.any { "won't print it" in it })
    }

    @Test
    fun joysLineWithAndWithoutAChild() {
        val without = checkNotNull(heartScene("joy", 6))
        val withChild = checkNotNull(heartScene("joy", 6, hasChild = true))
        assertEquals(without, heartScene("joy", 6, hasChild = false))
        val changed = (without.all zip withChild.all).filter { (a, b) -> a != b }
        assertEquals(1, changed.size, "one line in two variants")
        assertTrue("little one" in changed.single().second && "your" in changed.single().second)
        assertTrue("your" !in changed.single().first)
        withChild.all.forEach { assertTrue(it.length <= HeartScene.MAX_LINE, "'$it' is ${it.length} characters") }
        // Only Joy's scene reads it; another villager's is the same either way.
        for (hearts in listOf(2, 4, 8, 10)) assertEquals(heartScene("joy", hearts), heartScene("joy", hearts, true))
        assertEquals(heartScene("rosa", 6), heartScene("rosa", 6, hasChild = true))
    }

    @Test
    fun theClosingAnswersTheLastReply() {
        val teddy = checkNotNull(heartScene("teddy", 2))
        assertEquals(0, teddy.beats.last().better)
        assertEquals(teddy.closingBetter, teddy.closing(listOf(0, 0)))
        assertEquals(teddy.closingBetter, teddy.closing(listOf(1, 0)))
        assertEquals(teddy.closingOther, teddy.closing(listOf(1, 1)))
    }
}
