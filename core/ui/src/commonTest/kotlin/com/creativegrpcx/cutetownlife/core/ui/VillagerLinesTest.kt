package com.creativegrpcx.cutetownlife.core.ui

import com.creativegrpcx.cutetownlife.core.model.Villagers
import com.creativegrpcx.cutetownlife.core.sim.GiftReaction
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

class VillagerLinesTest {
    @Test
    fun everyPresentVillagerHasLines() {
        for (villager in Villagers.present) {
            assertNotNull(villagerLines(villager.id), "${villager.name} has no lines")
        }
        assertEquals(Villagers.present.map { it.id }.toSet(), VILLAGERS_WITH_LINES.toSet())
        // CTL-897: the six romance candidates are among them.
        assertTrue(Villagers.ROMANCE.all { it.id in VILLAGERS_WITH_LINES })
        // CTL-920: all twenty, in the roster's order.
        assertEquals(Villagers.ALL.map { it.id }, VILLAGERS_WITH_LINES)
    }

    @Test
    fun unknownVillagersHaveNone() {
        assertNull(villagerLines("nobody"))
    }

    @Test
    fun everyLineIsShortAndNotBlank() {
        for (id in VILLAGERS_WITH_LINES) {
            val lines = checkNotNull(villagerLines(id))
            for (line in lines.all) {
                assertTrue(line.isNotBlank(), "$id has a blank line")
                assertTrue(line.length <= VillagerLines.MAX_LINE, "$id: '$line' is ${line.length} characters")
            }
        }
    }

    @Test
    fun possessivesMatchTheRoster() {
        val her = setOf("pilar", "carmen", "mel", "rosa", "lita", "iris", "joy", "nora", "ivy", "celine", "mika")
        for (id in VILLAGERS_WITH_LINES) {
            assertEquals(if (id in her) "Her" else "His", checkNotNull(villagerLines(id)).possessive, id)
            // CTL-900: the roster's pronoun says the same.
            val pronoun = checkNotNull(Villagers.byId(id)).pronoun
            assertEquals(checkNotNull(villagerLines(id)).possessive.lowercase(), pronoun.possessive, id)
        }
    }

    @Test
    fun eachReactionHasItsOwnLine() {
        val pilar = checkNotNull(villagerLines("pilar"))
        assertEquals("Oh, my favourite! You remembered, dear.", pilar.reaction(GiftReaction.LOVED))
        assertEquals(4, GiftReaction.entries.map { pilar.reaction(it) }.toSet().size)
    }
}
