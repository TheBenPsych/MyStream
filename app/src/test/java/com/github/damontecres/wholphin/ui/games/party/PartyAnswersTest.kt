package com.github.damontecres.wholphin.ui.games.party

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class PartyAnswersTest {
    @Test
    fun numbersTypedInDifferentWays() {
        assertEquals(1994.0, PartyViewModel.typedNumber("1994")!!, 0.0)
        assertEquals(1994.0, PartyViewModel.typedNumber("1,994")!!, 0.0)
        assertEquals(7.4, PartyViewModel.typedNumber("7,4")!!, 0.0)
        assertEquals(7.4, PartyViewModel.typedNumber(" 7.4 ")!!, 0.0)
        assertNull(PartyViewModel.typedNumber("."))
    }

    @Test
    fun twoPhonesWithTheSameName() {
        assertEquals("Ben", PartyViewModel.freeName("Ben", listOf("Ana")))
        assertEquals("Ben 2", PartyViewModel.freeName("Ben", listOf("Ben")))
        assertEquals("Ben 3", PartyViewModel.freeName("Ben", listOf("Ben", "Ben 2")))
    }
}
