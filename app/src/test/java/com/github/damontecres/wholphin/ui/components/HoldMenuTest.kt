package com.github.damontecres.wholphin.ui.components

import com.github.damontecres.wholphin.R
import org.jellyfin.sdk.model.api.BaseItemKind
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class HoldMenuTest {
    private fun item(onClick: () -> Unit = {}) = DialogItem(headlineContent = {}, onClick = onClick, dismissOnClick = true)

    @Test
    fun `Everyday lines come first, whatever order they were added in`() {
        val play = item()
        val watched = item()
        val menu =
            holdMenu {
                line(HoldLine.FIX_MATCH, item())
                line(HoldLine.WATCHED, watched)
                line(HoldLine.PLAY, play)
            }
        val short = menu.short(onMore = {})
        assertEquals(3, short.size)
        assertEquals(listOf(play, watched), short.take(2))
    }

    @Test
    fun `No More line when there is nothing behind it`() {
        val play = item()
        assertEquals(listOf(play), holdMenu { line(HoldLine.PLAY, play) }.short(onMore = {}))
    }

    @Test
    fun `Repair tools sit under their own heading`() {
        val report = item()
        val fix = item()
        val rest =
            holdMenu {
                line(HoldLine.FIX_MATCH, fix)
                line(HoldLine.REPORT, report)
            }.whole()
        assertEquals(3, rest.size)
        assertEquals(report, rest[0])
        assertFalse((rest[1] as DialogItem).enabled)
        assertEquals(fix, rest[2])
    }

    @Test
    fun `A line behind More closes both menus, then does its job`() {
        val steps = mutableListOf<String>()
        val rest = holdMenu { line(HoldLine.REPORT, item { steps += "job" }) }.rest(closeAll = { steps += "close" })
        (rest.single() as DialogItem).onClick()
        assertEquals(listOf("close", "job"), steps)
    }

    @Test
    fun `My List has one name, and songs keep the heart`() {
        assertEquals(R.string.my_list_add, myListWords(BaseItemKind.MOVIE, false))
        assertEquals(R.string.my_list_remove, myListWords(BaseItemKind.SERIES, true))
        assertNull(myListWords(BaseItemKind.AUDIO, true))
        assertTrue(BaseItemKind.PERSON in HEART_TYPES)
    }

    @Test
    fun `A song's everyday lines come first, and Dislike waits behind More`() {
        val next = item()
        val artist = item()
        val dislike = item()
        val menu =
            holdMenu {
                line(HoldLine.SONG_DISLIKE, dislike)
                line(HoldLine.SONG_ARTIST, artist)
                line(HoldLine.SONG_NEXT, next)
            }
        assertEquals(listOf(next, artist), menu.short(onMore = {}).take(2))
        assertEquals(3, menu.short(onMore = {}).size)
        assertEquals(1, menu.rest(closeAll = {}).size)
    }
}
