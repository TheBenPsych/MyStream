package com.github.damontecres.wholphin.ui.discover

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import java.time.LocalDate

/**
 * Ben 2026-12-08 ("the dots are still confusing"): covers in Requests carry a short word instead of a coloured
 * dot, and nothing at all when the cover can simply be asked for or is already here.
 */
class RequestLabelsTest {
    @Test
    fun nothingHappeningMeansNoLabel() {
        assertNull(askLabel(asked = null, have = false, kind = AskKind.PLAY))
        assertNull(askLabel(asked = "Asked", have = true, kind = AskKind.PLAY))
        assertNull(pillLabel(AskState.READY))
    }

    @Test
    fun eachStateHasItsWord() {
        RqViewer.admin = false
        assertEquals("Asked", pillLabel(AskState.ASKED)?.words)
        assertEquals("Coming", pillLabel(AskState.GETTING)?.words)
        assertEquals("Coming", pillLabel(AskState.LOOKING)?.words)
        assertEquals("Can't find", pillLabel(AskState.CANT)?.words)
    }

    @Test
    fun benSeesNeedsYourOk() {
        RqViewer.admin = true
        try {
            assertEquals("Needs your OK", pillLabel(AskState.ASKED)?.words)
        } finally {
            RqViewer.admin = false
        }
    }

    @Test
    fun outLaterIsShort() {
        val date = LocalDate.of(LocalDate.now().year, 3, 14)
        assertEquals(true, RqLabels.out(date).words.startsWith("Out "))
        assertEquals(false, RqLabels.out(date).words.contains("'"))
    }
}
