package com.github.damontecres.wholphin.ui.games.party

import org.junit.Assert.assertEquals
import org.junit.Test

class PartyAnswersTest {
    @Test
    fun twoPhonesWithTheSameName() {
        assertEquals("Ben", PartyViewModel.freeName("Ben", listOf("Ana")))
        assertEquals("Ben 2", PartyViewModel.freeName("Ben", listOf("Ben")))
        assertEquals("Ben 3", PartyViewModel.freeName("Ben", listOf("Ben", "Ben 2")))
    }
}
