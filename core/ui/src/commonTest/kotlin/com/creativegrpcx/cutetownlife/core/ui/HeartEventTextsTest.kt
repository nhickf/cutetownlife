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
        // CTL-897 gave the six romance candidates their events; their words are CTL-898's, so until then exactly
        // they have events without scenes (the talk box offers no scene without words). CTL-898 drops this line.
        val awaitingWords = Villagers.ROMANCE.map { it.id }.toSet()
        assertEquals(HeartEvents.BY_VILLAGER.keys - awaitingWords, VILLAGERS_WITH_HEART_SCENES.toSet())
        assertTrue(awaitingWords.all { HeartEvents.of(it).isNotEmpty() && heartScene(it, 2) == null })
    }

    @Test
    fun noSceneWithoutAnEvent() {
        for (villager in VILLAGERS_WITH_HEART_SCENES) {
            val withEvent = HeartEvents.of(villager).map { it.hearts }
            for (hearts in (0..10).filter { it !in withEvent }) {
                assertNull(heartScene(villager, hearts), "$villager $hearts")
            }
        }
        assertNull(heartScene("rosa", 2))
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
    fun theClosingAnswersTheLastReply() {
        val teddy = checkNotNull(heartScene("teddy", 2))
        assertEquals(0, teddy.beats.last().better)
        assertEquals(teddy.closingBetter, teddy.closing(listOf(0, 0)))
        assertEquals(teddy.closingBetter, teddy.closing(listOf(1, 0)))
        assertEquals(teddy.closingOther, teddy.closing(listOf(1, 1)))
    }
}
