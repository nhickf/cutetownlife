package com.creativegrpcx.cutetownlife.core.common

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

/** CTL-607: the name rules for character creation. */
class NamesTest {
    @Test
    fun lettersAndSpacesUpToSixteenAreFine() {
        assertNull(Names.problem("Juan"))
        assertNull(Names.problem("Ma Teresa Cruz"))
        assertNull(Names.problem("Niño"))
        assertNull(Names.problem("A"))
        assertNull(Names.problem("Sixteen Letterss"))
    }

    @Test
    fun emptyLongOrOtherCharactersAreRefused() {
        assertEquals(NameProblem.EMPTY, Names.problem("   "))
        assertEquals(NameProblem.TOO_LONG, Names.problem("Seventeen Letters"))
        assertEquals(NameProblem.NOT_LETTERS, Names.problem("Juan2"))
        assertEquals(NameProblem.NOT_LETTERS, Names.problem("J-uan"))
    }

    @Test
    fun blockedWordsAreRefusedAsWholeWordsInAnyCase() {
        assertEquals(NameProblem.BLOCKED, Names.problem("Big SHIT"))
        assertEquals(NameProblem.BLOCKED, Names.problem("gago"))
        // A blocked word inside another word is fine.
        assertNull(Names.problem("Cassandra"))
    }

    @Test
    fun spacesAreTrimmedAndCollapsed() {
        assertEquals("Ana Cruz", Names.clean("  Ana   Cruz "))
        assertNull(Names.problem("  Ana   Cruz "))
    }
}
