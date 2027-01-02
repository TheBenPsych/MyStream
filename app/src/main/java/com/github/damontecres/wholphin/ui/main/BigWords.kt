package com.github.damontecres.wholphin.ui.main

import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.LineBreak
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.tv.material3.LocalTextStyle
import androidx.tv.material3.Text
import com.github.damontecres.wholphin.data.model.BaseItem
import com.github.damontecres.wholphin.ui.detail.title.StripPart
import com.github.damontecres.wholphin.ui.door.LEFT_WORDS
import com.github.damontecres.wholphin.ui.door.lengthText
import com.github.damontecres.wholphin.ui.formatTime
import com.github.damontecres.wholphin.ui.theme.BenflixColors
import com.github.damontecres.wholphin.ui.theme.BenflixType
import com.github.damontecres.wholphin.ui.theme.BenflixWeight
import com.github.damontecres.wholphin.ui.util.LocalClock
import com.github.damontecres.wholphin.ui.util.NameFit
import com.github.damontecres.wholphin.ui.util.factsThatFit
import com.github.damontecres.wholphin.ui.util.fitName
import com.github.damontecres.wholphin.ui.util.wholeWords
import org.jellyfin.sdk.model.api.BaseItemKind
import org.jellyfin.sdk.model.extensions.ticks
import java.time.LocalDate
import java.time.LocalTime

/**
 * The words at the top left of Home, Movies, Shows and Anime and of a title's own page (Ben 2026-12-28): a big thin
 * sentence that helps you choose, then the title's name, one line of facts and the story. Both places draw them with
 * this, so they stand still when you press OK; the browsing pages have room for more of the story. Without a sentence the name is the big one.
 */
@Composable
internal fun BigWords(
    line: String?,
    name: String,
    facts: String,
    story: String?,
    modifier: Modifier = Modifier,
    /** A title's own page has buttons under its words, so the sentence and the name keep to one line there */
    lines: Int = 2,
    storyLines: Int = STORY_LINES,
) {
    BoxWithConstraints(modifier) {
        val wide = constraints.maxWidth
        val measurer = rememberTextMeasurer()
        // (two lines of about the same length, never one word alone)
        val style = LocalTextStyle.current.copy(lineBreak = LineBreak.Heading)
        val said =
            remember(line, wide, style, lines) {
                // (how many lines it really takes is known too: the story gets the room that is left)
                val ways =
                    listOf(NameFit(BenflixType.titleLong, 1), NameFit(BenflixType.titleLong, lines), NameFit(BenflixType.rowName, lines))
                measurer.fitName(line.orEmpty(), style.copy(fontWeight = FontWeight.Light), wide, ways)
            }
        // A long name gets smaller first and then a second line, so it always shows whole (Ben 2026-12-28)
        val fit =
            remember(name, wide, style, lines, line == null) {
                val first = if (line == null) BenflixType.title else BenflixType.titleLong
                val ways =
                    if (lines == 1) {
                        listOf(NameFit(first, 1), NameFit(BenflixType.titleLong, 1), NameFit(BenflixType.rowName, 1))
                    } else {
                        listOf(NameFit(first, 1), NameFit(BenflixType.titleLong, 2))
                    } + NameFit(BenflixType.rowName, 2) + NameFit(BenflixType.body, 2)
                measurer.fitName(name, style.copy(fontWeight = BenflixWeight.Name), wide, ways)
            }
        val plain = LocalTextStyle.current
        // (each line more of the sentence or the name takes one from the story, so nothing comes near the buttons of a
        // title's own page or the lines under Home's picture)
        val above = if (line == null) 0 else (if (lines == 1) 0 else said.lines - 1) + fit.lines - 1
        val storyRoom = (storyLines - above).coerceAtLeast(if (lines == 1) 0 else STORY_LEAST)
        val told =
            remember(story, storyRoom, wide, plain) {
                story?.takeIf { it.isNotBlank() }?.let {
                    measurer.wholeWords(
                        it,
                        plain.copy(fontSize = BenflixType.body, lineHeight = BenflixType.body * STORY_TALL),
                        wide,
                        storyRoom,
                    )
                }
            }
        val known =
            remember(facts, wide, plain) { measurer.factsThatFit(facts, plain.copy(fontSize = BenflixType.small), wide) }
        TheWords(line, said, name, fit, known, told, storyRoom)
    }
}

@Composable
private fun TheWords(
    line: String?,
    said: NameFit,
    name: String,
    fit: NameFit,
    facts: String,
    story: String?,
    storyLines: Int,
) {
    Column {
        if (line != null) {
            Text(
                text = line,
                color = BenflixColors.Text,
                fontSize = said.size,
                lineHeight = said.size * LINE_TALL,
                fontWeight = FontWeight.Light,
                maxLines = said.lines,
                overflow = TextOverflow.Ellipsis,
                style = LocalTextStyle.current.copy(lineBreak = LineBreak.Heading),
                modifier = Modifier.padding(bottom = 6.dp),
            )
        }
        Text(
            text = name,
            color = BenflixColors.Text,
            fontSize = fit.size,
            lineHeight = fit.size * NAME_TALL,
            fontWeight = BenflixWeight.Name,
            maxLines = fit.lines,
            overflow = TextOverflow.Ellipsis,
            style = LocalTextStyle.current.copy(lineBreak = LineBreak.Heading),
        )
        Text(
            text = facts,
            color = BenflixColors.Muted,
            fontSize = BenflixType.small,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.padding(top = 3.dp),
        )
        if (!story.isNullOrBlank()) {
            Text(
                text = story,
                color = LEFT_WORDS,
                fontSize = BenflixType.body,
                lineHeight = BenflixType.body * STORY_TALL,
                maxLines = storyLines,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.padding(top = 7.dp),
            )
        }
    }
}

/** "S1 · E6 · The Long Crossing", "Movie · 2023 · 1h 54m · PG-13", "Show · 2025 · TV-14 · Watched" */
internal fun homeFacts(item: BaseItem): String {
    val d = item.data
    val parts =
        when (item.type) {
            BaseItemKind.EPISODE -> {
                listOf(d.parentIndexNumber?.let { "S$it" }, d.indexNumber?.let { "E$it" }, d.name)
            }

            else -> {
                listOf(
                    if (item.type == BaseItemKind.SERIES) "Show" else "Movie".takeIf { item.type == BaseItemKind.MOVIE },
                    d.productionYear?.toString(),
                    d.runTimeTicks
                        ?.ticks
                        ?.takeIf { item.type == BaseItemKind.MOVIE }
                        ?.let(::lengthText),
                    d.childCount?.takeIf { item.type == BaseItemKind.SERIES && it > 0 }?.let { if (it == 1) "1 season" else "$it seasons" },
                    d.officialRating,
                    d.genres?.firstOrNull(),
                    com.github.damontecres.wholphin.services.AnimeSubDub
                        .infoFor(item.id)
                        ?.label,
                    "Watched".takeIf { item.played },
                )
            }
        }
    return parts.filter { !it.isNullOrBlank() }.joinToString(" · ")
}

/** "IMDb 7.8": the one score that is said, the first of what is known (MyAnimeList's for anime) */
internal fun List<StripPart>.oneScore(): String? = firstOrNull { !it.value.isNullOrBlank() }?.let { "${it.label} ${it.value}" }

/** [say] with the clock on the wall, said again when its minute changes: "8:04" for so many minutes from now */
@Composable
internal fun rememberSaidNow(
    vararg keys: Any?,
    say: (today: LocalDate, at: (Long) -> String) -> String?,
): String? {
    val context = LocalContext.current
    val minute = LocalClock.current.timeString.value
    return remember(minute, *keys) {
        say(LocalDate.now()) { minutes ->
            // (it is a few hours away at most, so AM or PM says nothing)
            formatTime(context, LocalTime.now().plusMinutes(minutes)).replace(HALF_DAY, "")
        }
    }
}

private val HALF_DAY = Regex("[\\s\\u202F\\u00A0]?[AaPp]\\.?[Mm]\\.?$")
private const val LINE_TALL = 1.2f
private const val NAME_TALL = 1.12f
private const val STORY_TALL = 1.35f
private const val STORY_LINES = 4
private const val STORY_LEAST = 2
