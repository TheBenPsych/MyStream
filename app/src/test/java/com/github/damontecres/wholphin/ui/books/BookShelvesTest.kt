package com.github.damontecres.wholphin.ui.books

import com.github.damontecres.wholphin.services.BookGroup
import com.github.damontecres.wholphin.services.BookLibrary
import com.github.damontecres.wholphin.services.BookRow
import com.github.damontecres.wholphin.services.BookTile
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** What goes in the rows of Books (Ben 2026-12-27) */
class BookShelvesTest {
    private fun book(
        id: String,
        kind: String = "book",
        status: String = "not",
        author: String = "Elin Marsh",
        linked: String? = null,
        words: List<String> = emptyList(),
        ask: Boolean = false,
    ) = BookTile(
        id = id,
        kind = kind,
        name = id,
        author = author,
        series = "",
        seriesIndex = null,
        year = null,
        cover = null,
        added = 0,
        status = status,
        progress = 0f,
        line = "",
        isNew = false,
        newCount = 0,
        want = false,
        linked = linked,
        readable = true,
        genres = emptyList(),
        lastAt = 0,
        notHere = ask,
        ask = ask,
        words = words,
    )

    private fun find(
        lib: BookLibrary,
        word: String?,
        filter: BookFilter = BookFilter.ALL,
    ) = findBooks(lib, word, filter) { it }.map { it as Shelf.Covers }

    @Test
    fun keepReadingComesFirstAndEmptyRowsStayAway() {
        val rows =
            listOf(
                BookRow("new", "New here", listOf(book("a"))),
                BookRow("short", "Short ones", emptyList()),
                BookRow("deck", "x", listOf(book("b"))),
            )
        val shelves = yourBooks(rows)
        assertEquals(listOf("deck", "new"), shelves.map { it.key })
        assertTrue(shelves.first() is Shelf.Reading)
    }

    @Test
    fun aBookThatIsHereBothWaysIsFoundOnce() {
        val lib =
            BookLibrary(
                titles =
                    listOf(
                        book("read", linked = "heard", words = listOf("listen", "funny")),
                        book("heard", kind = "audiobook", linked = "read", words = listOf("listen")),
                        book("only heard", kind = "audiobook", words = listOf("listen"), status = "done"),
                        book("manga", kind = "manga"),
                    ),
                counts = emptyMap(),
            )
        assertEquals(listOf("read", "only heard"), find(lib, null).single().tiles.map { it.id })
        assertEquals(listOf("read", "only heard"), find(lib, "listen").single().tiles.map { it.id })
        assertEquals(listOf("read"), find(lib, "funny").single().tiles.map { it.id })
        assertEquals(listOf("only heard"), find(lib, null, BookFilter.DONE).single().tiles.map { it.id })
        assertTrue(find(lib, "scary").isEmpty())
    }

    @Test
    fun writersStandInOrderOfTheirLastName() {
        val lib = BookLibrary(titles = listOf(book("a", author = "Tomas Vire"), book("b", author = "Zoe Holm")), counts = emptyMap())
        assertEquals(listOf("Zoe Holm", "Tomas Vire"), find(lib, BY_WRITER).map { it.name })
    }

    @Test
    fun aSeriesGoesOnWithTheOneYouAreIn() {
        val books = listOf(book("1", status = "done"), book("2"), book("3", status = "reading"))
        val group = BookGroup("The Long Shore", "series", null, "", books, order = books + book("4", ask = true), started = true, read = 1)
        assertEquals("3", group.nextBook()?.id)
        assertEquals("Elin Marsh · 4 books, 1 not here yet", seriesTop(group)?.facts)
    }
}
