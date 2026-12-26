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

    /** The one top that Books, Music and Requests share on a TV: words and at most a line, so no page can switch a cover on */
    @Test
    fun sharedTvTopDrawsNoCover() {
        val top = file("app/src/main/java/com/github/damontecres/wholphin/ui/door/DoorTop.kt").readText()
        val body = top.substringAfter("internal fun CoverDoorTop(", "").substringBefore("\n}\n")
        assertTrue("CoverDoorTop was not found in DoorTop.kt", body.contains("CoverWords("))
        val picture = Regex("""\b(\w*Image|\w*Picture|\w*Cover|Canvas)\(""").find(body)?.value
        assertTrue("The shared top on TV must not draw a cover, found: $picture", picture == null)
    }

    @Test
    fun tvBooksTopHasNoCover() {
        val page = file("app/src/main/java/com/github/damontecres/wholphin/ui/books/BooksDoorPage.kt").readText()
        assertTrue("The Books top on TV must be the shared top with no cover", page.contains("CoverDoorTop("))
        assertTrue("The Books top on TV must not turn a cover on", !page.contains("showCover"))
    }

    /** Requests > Music, Books and Your asks have the same kind of top, and showed the same second copy until 2026-12-21 */
    @Test
    fun requestsTopsHaveNoCover() {
        val page = file("app/src/main/java/com/github/damontecres/wholphin/ui/discover/RequestCoverRows.kt").readText()
        assertTrue("The Requests tops on TV must be the shared top with no cover", page.contains("CoverDoorTop("))
        assertTrue("The Requests tops on TV must not turn a cover on", !page.contains("showCover"))
        val css = file("server/web/css/benflix.css").readText()
        assertTrue(
            "benflix.css must hide the Requests top cover",
            css.contains(".mtop.rqctop .art, .mtop.rqctop.tall .art { display: none !important; }"),
        )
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
