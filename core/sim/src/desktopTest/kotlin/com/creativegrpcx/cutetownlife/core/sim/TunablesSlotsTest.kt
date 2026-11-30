package com.creativegrpcx.cutetownlife.core.sim

import kotlin.test.Test
import kotlin.test.assertEquals

/**
 * CTL-609: the JVM allows a method 255 argument slots, `this` included (a Long takes two). Tunables' constructor with
 * defaults (every field, a mask Int per 32 fields and a marker) is the longest; this keeps [Tunables]' KDoc honest
 * about how many are left.
 */
class TunablesSlotsTest {
    @Test
    fun theKDocSaysHowManyConstructorSlotsAreLeft() {
        val used = Tunables::class.java.declaredConstructors.maxOf { constructor ->
            1 + constructor.parameterTypes.sumOf { if (it == Long::class.java || it == Double::class.java) 2 else 1 }
        }
        assertEquals(Tunables.CONSTRUCTOR_SLOTS_LEFT, 255 - used, "update Tunables.CONSTRUCTOR_SLOTS_LEFT and its KDoc")
    }
}
