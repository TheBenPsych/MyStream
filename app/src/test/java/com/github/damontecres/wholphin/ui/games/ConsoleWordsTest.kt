package com.github.damontecres.wholphin.ui.games

import org.junit.Assert.assertEquals
import org.junit.Test

class ConsoleWordsTest {
    @Test
    fun `Says how many consoles play well here`() {
        assertEquals("14 consoles play well on this TV", playsWellWords(14, "TV"))
        assertEquals("1 console plays well on this phone", playsWellWords(1, "phone"))
        assertEquals("Consoles may be slow on this TV", playsWellWords(0, "TV"))
    }

    @Test
    fun `The consoles people know come first`() {
        assertEquals(listOf("NES", "Arcade", "Atari Lynx"), knownFirst(listOf("Atari Lynx", "Arcade", "NES")))
    }

    @Test
    fun `A long list is cut short, one name over is not`() {
        assertEquals("a, b and 2 more", shortList(listOf("a", "b", "c", "d"), most = 2))
        assertEquals("a, b, c", shortList(listOf("a", "b", "c"), most = 2))
    }
}
