package com.github.damontecres.wholphin.ui.detail.discover

import com.github.damontecres.wholphin.api.seerr.infrastructure.ClientException
import org.junit.Assert.assertEquals
import org.junit.Test
import java.io.IOException

/** Ben 2026-12-23: a movie that is asked for already said "Seerr returned 409" or "Try again in a minute" */
class AskFailedWordsTest {
    @Test
    fun `asked already is never try again`() {
        assertEquals(
            "That's asked for already. You can follow it in Requests.",
            askFailedWords(ClientException("Client error : 409 Conflict", 409), "Try again"),
        )
    }

    @Test
    fun `a person without a Seerr account is named as the reason`() {
        assertEquals(
            "That person isn't set up in Seerr yet. Pick Me instead.",
            askFailedWords(ClientException("Client error : 409 $NOT_IN_SEERR", 409), "Try again"),
        )
    }

    @Test
    fun `anything else keeps its own words`() {
        assertEquals("Try again", askFailedWords(ClientException("Client error : 403", 403), "Try again"))
        assertEquals("Try again", askFailedWords(IOException("timeout"), "Try again"))
    }
}
