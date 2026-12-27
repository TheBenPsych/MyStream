package com.github.damontecres.wholphin.ui.books

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.Composable
import androidx.compose.runtime.State
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.tv.material3.Text
import com.github.damontecres.wholphin.services.BookGroup
import com.github.damontecres.wholphin.services.BookLeaf
import com.github.damontecres.wholphin.services.BookPage
import com.github.damontecres.wholphin.services.BookTile
import com.github.damontecres.wholphin.ui.main.DrawnPicture
import com.github.damontecres.wholphin.ui.main.HOME_SIZE
import com.github.damontecres.wholphin.ui.main.LightPicture
import com.github.damontecres.wholphin.ui.main.TopWords
import com.github.damontecres.wholphin.ui.main.homeGrow
import com.github.damontecres.wholphin.ui.main.homeTopTall
import com.github.damontecres.wholphin.ui.main.homeWordsWide
import com.github.damontecres.wholphin.ui.theme.BenflixColors
import com.github.damontecres.wholphin.ui.theme.BenflixSpace
import com.github.damontecres.wholphin.ui.theme.BenflixType
import com.github.damontecres.wholphin.ui.theme.Glowfin
import com.github.damontecres.wholphin.ui.util.OwnPart

/** What the top half of Books says about the book (or the series) the remote is on */
internal class BookTop(
    val title: String,
    val facts: String,
    /** The page this book is open on stands at the right */
    val of: BookTile,
    /** Why it is here: "You finished book 1 on Sunday" */
    val why: String = "",
    /** "Chapter 12 · about 3 h left" */
    val where: String = "",
    val story: String = "",
    /** What OK does, where that isn't what it does on every other cover */
    val hint: String = "",
    /** Stands over the page instead of Tower's words: "Next: Tidewater" */
    val head: String? = null,
)

/**
 * The top half on a TV: the book's words at the left and its open page at the right, standing on the five lines like the
 * picture of a movie. Never the cover: that is lit in the row underneath (Ben 2026-11-18 and 2026-12-14).
 */
@Composable
internal fun OpenBookTop(
    page: Dp,
    /** How far down the header reaches */
    top: Dp,
    on: State<BookTop?>,
    first: BookTop?,
    leaf: suspend (BookTile) -> BookLeaf,
) {
    val grow = homeGrow(page)
    Box(Modifier.fillMaxWidth().height(homeTopTall(page))) {
        OwnPart {
            val now = on.value ?: first
            val key = now?.let { leafKey(it.of) + it.head.orEmpty() }
            LightPicture(
                title = key,
                url = { now?.of?.cover },
                place = HOME_SIZE,
                grow = grow,
                drawn =
                    if (now == null || key == null) {
                        null
                    } else {
                        DrawnPicture(key) { context, wide, tall, step, colors ->
                            val open = leaf(now.of)
                            drawOpenPage(context, now.head?.let { open.copy(head = it) } ?: open, wide, tall, step, colors)
                        }
                    },
            )
        }
        OwnPart {
            (on.value ?: first)?.let { BookWords(it, Modifier.padding(start = BenflixSpace.tvEdge, top = top).width(homeWordsWide(page))) }
        }
    }
}

@Composable
private fun BookWords(
    now: BookTop,
    modifier: Modifier,
) {
    Column(modifier) {
        if (now.why.isNotBlank()) {
            Text(
                text = now.why,
                color = BenflixColors.Soft,
                fontSize = BenflixType.body,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.padding(bottom = 4.dp),
            )
        }
        TopWords(
            name = now.title,
            facts = now.facts,
            story = now.story,
            storyLines = if (now.hint.isBlank() && now.why.isBlank()) STORY_LINES else SHORT_STORY_LINES,
            modifier = Modifier,
            note = {
                if (now.where.isNotBlank()) {
                    Text(
                        text = now.where,
                        color = Glowfin.Aqua,
                        fontSize = BenflixType.body,
                        fontWeight = FontWeight.Medium,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.padding(top = 4.dp),
                    )
                }
            },
        )
        if (now.hint.isNotBlank()) {
            Text(
                text = now.hint,
                color = BenflixColors.Muted,
                fontSize = BenflixType.small,
                lineHeight = BenflixType.small * HINT_LINE,
                maxLines = 2,
                modifier = Modifier.padding(top = 8.dp),
            )
        }
    }
}

/** The words about [t]. [open] = on Keep reading, where OK goes straight into the book. */
internal fun bookTop(
    t: BookTile,
    open: Boolean = false,
): BookTop {
    val place = listOf(t.where, t.left).filter { it.isNotBlank() }.joinToString(" · ")
    return BookTop(
        title = t.name,
        facts = bookFacts(t),
        of = t,
        why = t.why,
        where =
            when {
                t.asked.isNotBlank() -> t.asked
                t.notHere -> if (t.ask) "Not on Glowfin yet. OK shows it, so you can ask for it." else "Not on Glowfin yet"
                t.newCount > 0 -> listOf("${t.newCount} new", place).filter { it.isNotBlank() }.joinToString(" · ")
                place.isNotBlank() -> place
                t.status == "done" -> "Finished"
                else -> ""
            },
        story = t.about,
        hint = if (open) openHint(t) else "",
    )
}

private fun openHint(t: BookTile): String =
    when {
        t.isManga -> "OK opens the page you were on."
        t.isAudio -> "OK keeps playing from here." + if (t.linked != null) "\nHold OK to read it from this spot." else ""
        else -> "OK opens the book right here." + if (t.linked != null) "\nHold OK to listen from this spot." else ""
    }

/** "Elin Marsh · Book 2 of The White Maps · 2019 · 301 pages" */
internal fun bookFacts(t: BookTile): String =
    listOfNotNull(
        t.author.takeIf { it.isNotBlank() },
        t.series.takeIf { it.isNotBlank() }?.let { s -> t.seriesIndex?.let { "Book ${bookNumber(it)} of $s" } ?: s },
        // (a book of a series has no room left for its year)
        t.year?.toString()?.takeIf { t.series.isBlank() },
        when {
            t.isManga -> "Manga"
            t.isAudio -> "Audiobook"
            t.pages > 0 -> "${t.pages} pages"
            else -> null
        },
        if (t.linked != null && t.status == "not") "to read or listen to" else null,
    ).joinToString(" · ")

/** The number of a book in its series: 2, or 2.5 */
internal fun bookNumber(at: Double): String = at.toString().removeSuffix(".0")

/** The words of a series, and the first page of the book that is next in it */
internal fun seriesTop(g: BookGroup): BookTop? {
    val all = g.order.ifEmpty { g.titles }
    val next = g.nextBook() ?: all.firstOrNull() ?: return null
    val away = all.count { it.notHere }
    val done = g.titles.isNotEmpty() && g.titles.all { it.status == "done" }
    return BookTop(
        title = g.name,
        facts =
            listOf(
                next.author,
                "${all.size} books" +
                    when (away) {
                        0 -> ", all here"
                        else -> ", $away not here yet"
                    },
            ).filter { it.isNotBlank() }.joinToString(" · "),
        of = next,
        where =
            when {
                done -> "You read all of it"
                next.status == "reading" -> "${g.read} read · you're in ${next.name}"
                g.started -> "${g.read} read · next is ${next.name}"
                else -> ""
            },
        story = next.about,
        hint = "OK shows the books in order.",
        head = if (next.status == "reading") null else "${if (done) "Book 1" else "Next"}: ${next.name}",
    )
}

/** The one you are in, else the first one here you haven't read */
internal fun BookGroup.nextBook(): BookTile? =
    titles.firstOrNull { it.status == "reading" } ?: titles.firstOrNull { it.status != "done" } ?: titles.firstOrNull()

/** The words of a book on its own page */
internal fun pageTop(p: BookPage): BookTop {
    val t = p.tile
    val score = p.scores.firstOrNull { it.outOf > 0 }?.let { "\u2605 %.1f of ${it.outOf}".format(it.score) }
    val about =
        listOfNotNull(
            bookFacts(t).takeIf { it.isNotBlank() },
            hoursMinutes(p.seconds).takeIf { t.isAudio && p.seconds > 0 },
            p.pubStatus.takeIf { t.isManga && it.isNotBlank() },
            score,
        )
    return BookTop(
        title = t.name,
        facts = about.joinToString(" · "),
        of = t,
        where =
            listOf(p.where, p.left)
                .filter { it.isNotBlank() }
                .joinToString(" · ")
                .ifBlank { if (t.status == "done") "Finished" else p.placeLine },
        story = p.desc.ifBlank { t.about },
    )
}

private const val STORY_LINES = 4
private const val SHORT_STORY_LINES = 2
private const val HINT_LINE = 1.3f
