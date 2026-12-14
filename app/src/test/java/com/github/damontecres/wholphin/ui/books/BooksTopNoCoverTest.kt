package com.github.damontecres.wholphin.ui.books

import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * Ben 2026-11-18 and again 2026-12-14: the Books For you top never shows the book's cover on the right, because the
 * same book is lit up in the row under it. A later style change once brought it back on the browser. This fails the
 * build if the TV top turns its cover on, or the browser's last word on the top's cover is anything but hidden.
 */
class BooksTopNoCoverTest {
    private fun file(path: String) = listOf(File(path), File("../$path")).first { it.isFile }

    @Test
    fun tvBooksTopHasNoCover() {
        val page = file("app/src/main/java/com/github/damontecres/wholphin/ui/books/BooksDoorPage.kt").readText()
        assertTrue("The Books top on TV must keep showCover = false", page.contains("showCover = false"))
        assertTrue("The Books top on TV must not turn its cover on", !page.contains("showCover = true"))
    }

    @Test
    fun browserBooksTopHasNoCover() {
        val css = file("server/web/css/benflix.css").readText()
        val rules = Regex("""\.bktop \.art \{[^}]*display:\s*([a-z]+)[^}]*\}""").findAll(css).map { it.groupValues[1] }.toList()
        assertTrue("benflix.css must hide the Books top cover", rules.isNotEmpty())
        assertTrue(
            "The last .bktop .art display rule in benflix.css must be none (no cover in the Books top), found: $rules",
            rules.last() == "none" && css.contains(".bktop .art { display: none !important; }"),
        )
    }
}
