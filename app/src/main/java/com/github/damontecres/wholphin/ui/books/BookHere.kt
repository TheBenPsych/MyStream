package com.github.damontecres.wholphin.ui.books

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalContext
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import com.github.damontecres.wholphin.services.BookPage
import com.github.damontecres.wholphin.services.BookTile
import com.github.damontecres.wholphin.ui.components.BenflixIcon
import com.github.damontecres.wholphin.ui.detail.title.TitleButton
import com.github.damontecres.wholphin.ui.door.HereOpen
import com.github.damontecres.wholphin.ui.door.HereTile
import com.github.damontecres.wholphin.ui.showToast

/*
 * New UI 4 (Ben 2026-12-21): a book, audiobook or manga opened in place on Books: Read or Listen, the other way you have
 * it, My List and Full page. Audiobooks and manga have their chapters in one line under the buttons.
 */

/** Only audiobooks and manga have a line of chapters */
internal val BookTile.hasLine: Boolean get() = isAudio || isManga

@Composable
internal fun bookHere(
    tile: BookTile,
    onFullPage: () -> Unit,
    viewModel: BookTitleViewModel = hiltViewModel(key = "open-book"),
): HereOpen {
    LaunchedEffect(tile.id) { viewModel.load(tile.id) }
    val page by viewModel.page.collectAsState()
    val problem by viewModel.problem.collectAsState()
    val note by viewModel.note.collectAsState()
    val context = LocalContext.current
    LaunchedEffect(note) {
        note?.let {
            showToast(context, it)
            viewModel.note.value = null
        }
    }
    val p = page?.takeIf { it.tile.id == tile.id }
    val words = remember(tile) { bookTopWords(tile) }
    return HereOpen(
        key = tile.id,
        name = tile.name,
        facts = listOfNotNull(words.by, words.facts.takeIf { it.isNotBlank() }).joinToString(" · "),
        about = tile.about,
        buttons =
            buildList {
                add(mainButton(tile, p, problem) { p?.let(viewModel::start) })
                if (p?.otherId != null) {
                    val audio = p.otherKind == "audiobook"
                    add(
                        TitleButton(
                            label = if (audio) "Listen" else "Read",
                            icon = if (audio) BenflixIcon.HEADPHONES else BenflixIcon.BOOK,
                            // Idea Box 29: it opens where you are in this one
                            onClick = { viewModel.openOther(p, fromHere = p.handoff != null) },
                        ),
                    )
                }
                val want = (p?.tile ?: tile).want
                add(
                    TitleButton(if (want) "On My List" else "My List", if (want) BenflixIcon.CHECK else BenflixIcon.PLUS, {
                        p?.let(viewModel::toggleWant)
                    }),
                )
                add(TitleButton("Full page", BenflixIcon.ARROW, onFullPage))
            },
        tiles = remember(p) { p?.let { chapterTiles(it, viewModel) }.orEmpty() },
        waiting = p == null && problem == null,
        cover = tile.cover,
    )
}

/** The same words as on the book's own page: Read, Keep reading, Listen, or why it can't be opened */
private fun mainButton(
    tile: BookTile,
    p: BookPage?,
    problem: String?,
    onClick: () -> Unit,
): TitleButton {
    val t = p?.tile ?: tile
    val pct = p?.placePct ?: tile.progress
    val going = pct > 0.005f && t.status != "done"
    val next = p?.volumes?.firstOrNull { it.id == p.next }
    val label =
        when {
            t.isManga -> {
                val started = t.status == "reading" || p?.volumes.orEmpty().any { it.done || it.progress > 0f }
                listOfNotNull(if (started) "Keep reading" else "Read", next?.name?.takeIf { it != "Read" }).joinToString(" ")
            }

            t.isAudio -> {
                if (going || (p?.placePos ?: 0.0) > 0) "Keep listening" else "Listen"
            }

            else -> {
                if (going) "Keep reading" else "Read"
            }
        }
    return TitleButton(
        label = label,
        icon = if (t.isAudio) BenflixIcon.HEADPHONES else BenflixIcon.BOOK,
        onClick = onClick,
        off =
            when {
                p == null -> problem
                t.isManga -> if (next == null) "Nothing to open yet" else null
                !t.isAudio && !t.readable -> "This kind of file can't be opened in Glowfin"
                else -> null
            },
        note =
            when {
                t.isManga -> null
                t.isAudio -> p?.takeIf { it.secondsLeft in 1 until it.seconds }?.let { hoursMinutes(it.secondsLeft) + " left" }
                going -> "${(pct * 100).toInt()}%"
                else -> null
            },
        progress = pct.takeIf { going && !t.isManga },
    )
}

private fun chapterTiles(
    p: BookPage,
    viewModel: BookTitleViewModel,
): List<HereTile> {
    if (p.tile.isManga) {
        return p.volumes.map { v ->
            HereTile(
                key = v.id,
                name = v.title.ifBlank { v.name },
                number = v.short,
                on = v.id == p.next,
                seen = v.done,
                progress = if (v.done) 0f else v.progress,
                onClick = { viewModel.openVolume(v) },
            )
        }
    }
    if (!p.tile.isAudio || p.chapters.size < 2) return emptyList()
    val up = if (p.placePos > 0) p.chapters.indexOfLast { it.at <= p.placePos + 0.5 } else -1
    return p.chapters.mapIndexed { index, c ->
        HereTile(
            key = index.toString(),
            name = c.title,
            number = (index + 1).toString(),
            time = if (c.seconds > 0) hoursMinutes(c.seconds) else "",
            on = index == up,
            seen = index < up,
            onClick = { viewModel.listen(p, index) },
        )
    }
}
