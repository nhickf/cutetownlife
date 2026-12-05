package com.creativegrpcx.cutetownlife.feature.world

import kotlin.test.Test
import kotlin.test.assertFalse
import kotlin.test.assertTrue

/** CTL-815 (D-207): left-handed, the joystick takes the right half of the screen. */
class LeftHandedTest {
    @Test
    fun theJoystickHalfSwaps() {
        assertTrue(inStickHalf(10f, 360, leftHanded = false))
        assertFalse(inStickHalf(300f, 360, leftHanded = false))
        assertFalse(inStickHalf(10f, 360, leftHanded = true))
        assertTrue(inStickHalf(300f, 360, leftHanded = true))
        assertTrue(inStickHalf(180f, 360, leftHanded = true), "the middle line goes to the right half")
    }
}
