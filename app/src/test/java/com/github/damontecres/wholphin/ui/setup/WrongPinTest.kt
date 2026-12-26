package com.github.damontecres.wholphin.ui.setup

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** A wrong PIN says so, but never before enough was pressed (Ben 2026-12-26) */
class WrongPinTest {
    @Test
    fun `says nothing until as many were pressed as the PIN has`() {
        assertFalse(isWrongPin("", "1234"))
        assertFalse(isWrongPin("999", "1234"))
        assertTrue(isWrongPin("1235", "1234"))
        assertTrue(isWrongPin("UDLRU", "UDLRR"))
    }

    @Test
    fun `the right PIN is never wrong`() = assertFalse(isWrongPin("UDLR", "UDLR"))

    @Test
    fun `says nothing where the PIN isn't known`() {
        assertFalse(isWrongPin("1234", null))
        assertFalse(isWrongPin("1234", ""))
    }
}
