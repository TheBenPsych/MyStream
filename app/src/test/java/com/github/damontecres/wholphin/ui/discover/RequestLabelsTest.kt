package com.github.damontecres.wholphin.ui.discover

import com.github.damontecres.wholphin.data.model.DiscoverItem
import com.github.damontecres.wholphin.data.model.SeerrAvailability
import com.github.damontecres.wholphin.data.model.SeerrItemType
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

    /** Ben 2026-12-27: "Requested is cut off from being too big" on the Movies covers */
    @Test
    fun coversOutsideRequestsUseShortWords() {
        val words = SeerrAvailability.entries.associateWith { cover(it).shortLabel()?.words }
        assertEquals("Asked", words[SeerrAvailability.PENDING])
        assertEquals("Coming", words[SeerrAvailability.PROCESSING])
        assertNull(words[SeerrAvailability.UNKNOWN])
        words.values.filterNotNull().forEach { assertEquals(it, true, it.length <= 10) }
    }

    private fun cover(availability: SeerrAvailability) =
        DiscoverItem(
            id = 1,
            type = SeerrItemType.MOVIE,
            title = "Title",
            subtitle = null,
            overview = null,
            availability = availability,
            releaseDate = null,
            posterUrl = null,
            backDropUrl = null,
            logoUrl = null,
            jellyfinItemId = null,
        )
}
