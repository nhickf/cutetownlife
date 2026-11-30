package com.creativegrpcx.cutetownlife.feature.world

import androidx.compose.ui.geometry.Offset
import com.creativegrpcx.cutetownlife.core.render.CharacterFacing
import kotlin.test.Test
import kotlin.test.assertEquals

class CharacterFacingTest {
    @Test
    fun aMoveShowsTheWalkRowOfItsLongerSide() {
        assertEquals(CharacterFacing.Right, facingOf(Offset(1f, 0f)))
        assertEquals(CharacterFacing.Left, facingOf(Offset(-1f, 0.5f)))
        assertEquals(CharacterFacing.Down, facingOf(Offset(0.2f, 1f)))
        assertEquals(CharacterFacing.Up, facingOf(Offset(0f, -1f)))
        // A diagonal counts sideways, as Facing.of counts a diagonal step.
        assertEquals(CharacterFacing.Left, facingOf(Offset(-1f, -1f)))
    }

    @Test
    fun theShopkeepersAreDrawnFromTheirNamedLooks() {
        assertEquals(
            listOf("rudy", "teddy", "mel"),
            listOf(Counter.WHOLESALE_MARKET, Counter.HARDWARE_STORE, Counter.EATERY).map { shopkeeper(it).look },
        )
    }
}
