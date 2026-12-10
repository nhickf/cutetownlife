package com.creativegrpcx.cutetownlife.core.ui

import com.creativegrpcx.cutetownlife.core.sim.CRAFTED_JEWELRY
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class JewelryTextsTest {
    @Test
    fun everyPieceHasAShortLine() {
        CRAFTED_JEWELRY.forEach {
            assertTrue(craftedLine(it).isNotBlank(), it)
            assertTrue(craftedLine(it).length <= JEWELRY_MAX_LINE, it)
        }
        assertEquals(CRAFTED_JEWELRY.size, CRAFTED_JEWELRY.map { craftedLine(it) }.toSet().size)
        assertTrue(CRAFT_INTRO.length <= JEWELRY_MAX_LINE)
    }

    @Test
    fun theToastPicksItsArticle() {
        assertEquals("Crafted a jade charm. +16 Mining XP", craftedToast("jade charm", 16))
        assertEquals("Crafted an amber ring. +8 Mining XP", craftedToast("amber ring", 8))
    }
}
