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

    /** Since 2026-12-27 the page the book is open on stands there; the cover only gives the page its colours */
    @Test
    fun tvBooksTopShowsTheOpenPage() {
        val top = file("app/src/main/java/com/github/damontecres/wholphin/ui/books/OpenBookTop.kt").readText()
        assertTrue("The Books top on TV must draw the book's open page", top.contains("drawOpenPage("))
        val picture = Regex("""\b(\w*Image|BookCover\w*|HOME_COVER_SIZE)\b""").find(top)?.value
        assertTrue("The Books top on TV must not draw a cover, found: $picture", picture == null)
    }

    /** Requests is the other way round since Ben 2026-12-27 ("Music needs the bigger image too on hover. Also books") */
    @Test
    fun requestsTopsShowTheCoverBig() {
        val page = file("app/src/main/java/com/github/damontecres/wholphin/ui/discover/RequestCoverRows.kt").readText()
        assertTrue("The Requests rows on TV must use the Requests top", page.contains("RequestTop("))
        assertTrue("The Requests top on TV must show the lit cover big", page.contains("RequestPicture(biggerCover("))
        val css = file("server/web/css/benflix.css").readText()
        assertTrue(
            "benflix.css must show the Requests top cover on a computer",
            css.contains("html:not(.touch) #page .rqstage .rqctop .art { display: block !important;"),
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
