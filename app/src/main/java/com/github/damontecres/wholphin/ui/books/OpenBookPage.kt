package com.github.damontecres.wholphin.ui.books

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.focusGroup
import androidx.compose.foundation.gestures.LocalBringIntoViewSpec
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.focusRestorer
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.tv.material3.Text
import com.github.damontecres.wholphin.services.BookChapter
import com.github.damontecres.wholphin.services.BookLeaf
import com.github.damontecres.wholphin.services.BookPage
import com.github.damontecres.wholphin.ui.components.ScrollableDialog
import com.github.damontecres.wholphin.ui.detail.title.TitleButton
import com.github.damontecres.wholphin.ui.detail.title.TitleTabScope
import com.github.damontecres.wholphin.ui.discover.BrowseWord
import com.github.damontecres.wholphin.ui.discover.DimmedRow
import com.github.damontecres.wholphin.ui.discover.LitRow
import com.github.damontecres.wholphin.ui.discover.RequestRowName
import com.github.damontecres.wholphin.ui.discover.WordButton
import com.github.damontecres.wholphin.ui.discover.focusSoon
import com.github.damontecres.wholphin.ui.door.coverLight
import com.github.damontecres.wholphin.ui.main.homeTopTall
import com.github.damontecres.wholphin.ui.music.MusicButton
import com.github.damontecres.wholphin.ui.nav.LocalTopBarOverlap
import com.github.damontecres.wholphin.ui.nav.ReturnSpot
import com.github.damontecres.wholphin.ui.showToast
import com.github.damontecres.wholphin.ui.theme.BenflixColors
import com.github.damontecres.wholphin.ui.theme.BenflixSpace
import com.github.damontecres.wholphin.ui.theme.BenflixType
import com.github.damontecres.wholphin.ui.theme.BenflixWeight
import com.github.damontecres.wholphin.ui.theme.Glowfin
import com.github.damontecres.wholphin.ui.theme.TitleColors
import com.github.damontecres.wholphin.ui.touch.rememberIsTv
import com.github.damontecres.wholphin.ui.util.CoverRowMotion
import com.github.damontecres.wholphin.ui.util.LazyColumn
import com.github.damontecres.wholphin.ui.util.ScrollToTopBringIntoViewSpec
import com.github.damontecres.wholphin.ui.util.items
import com.github.damontecres.wholphin.ui.util.itemsIndexed
import com.github.damontecres.wholphin.ui.util.scrollAsOneBlock

/*
 * One book's page (Ben 2026-12-27, "Build it"). On a TV the page the book is open on stays in the top half, the buttons
 * are under it and then the whole series in order. A phone has its cover and buttons first and the page as a piece of
 * paper under them.
 */

@Composable
internal fun OpenBookPage(
    p: BookPage,
    /** The first one is Read or Keep reading */
    buttons: List<TitleButton>,
    /** Manga chapters kept on this phone */
    saved: Set<String>,
    viewModel: BookTitleViewModel,
    modifier: Modifier = Modifier,
) {
    val note by viewModel.note.collectAsState()
    val context = LocalContext.current
    LaunchedEffect(note) {
        note?.let {
            showToast(context, it)
            viewModel.note.value = null
        }
    }
    val rows = remember(p) { bookRows(p) }
    if (rememberIsTv()) {
        OpenBookOnTv(p, buttons, rows, saved, viewModel, modifier)
    } else {
        OpenBookOnPhone(p, buttons, rows, saved, viewModel, modifier)
    }
}

/** The covers under a book: its series in order, then more by who wrote it, then more like it. Each book once. */
internal fun bookRows(p: BookPage): List<Shelf.Covers> {
    val t = p.tile
    val shown = HashSet<String>()
    return listOf(
        Shelf.Covers("series", "${t.series}, in order", p.seriesOrder.takeIf { it.size > 1 }.orEmpty()),
        Shelf.Covers("by", if (t.author.isBlank()) "More by this writer" else "More by ${t.author}", p.moreBy),
        Shelf.Covers("like", "More like this", p.moreLike),
    ).map { row -> Shelf.Covers(row.key, row.name, row.tiles.filter { shown.add(it.id) }) }
        .filter { it.tiles.isNotEmpty() }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun OpenBookOnTv(
    p: BookPage,
    buttons: List<TitleButton>,
    rows: List<Shelf.Covers>,
    saved: Set<String>,
    viewModel: BookTitleViewModel,
    modifier: Modifier,
) {
    val first = remember { FocusRequester() }
    LaunchedEffect(Unit) { if (!ReturnSpot.settle()) first.focusSoon() }
    val litRow = remember { LitRow() }
    val top = remember(p) { mutableStateOf<BookTop?>(pageTop(p)) }
    BoxWithConstraints(modifier.fillMaxSize()) {
        val page = maxWidth
        val tall = (maxHeight - homeTopTall(page) - UNDER_BUTTONS).coerceIn(LEAST_COVER, MOST_COVER)
        Column(Modifier.fillMaxSize()) {
            OpenBookTop(page, LocalTopBarOverlap.current, top, null, viewModel::leaf)
            val usual = LocalBringIntoViewSpec.current
            val toTop = remember { ScrollToTopBringIntoViewSpec(0f) }
            CompositionLocalProvider(LocalBringIntoViewSpec provides toTop) {
                LazyColumn(
                    verticalArrangement = Arrangement.spacedBy(16.dp),
                    contentPadding = PaddingValues(top = 6.dp, bottom = 48.dp),
                    modifier = Modifier.fillMaxWidth().weight(1f).onFocusChanged { if (!it.hasFocus) litRow.leave() },
                ) {
                    item(key = "buttons") {
                        CompositionLocalProvider(LocalBringIntoViewSpec provides usual) {
                            LazyRow(
                                horizontalArrangement = Arrangement.spacedBy(10.dp),
                                contentPadding = PaddingValues(horizontal = BenflixSpace.tvEdge),
                                modifier =
                                    Modifier
                                        .fillMaxWidth()
                                        .scrollAsOneBlock()
                                        .onFocusChanged { if (it.hasFocus) litRow.leave() }
                                        .focusRestorer(first)
                                        .focusGroup(),
                            ) {
                                itemsIndexed(buttons, key = { i, _ -> i }) { i, b ->
                                    BookButton(b, viewModel, i == 0, if (i == 0) Modifier.focusRequester(first) else Modifier)
                                }
                            }
                        }
                    }
                    bookPageRows(p, rows, tall * BOOK_RATIO, saved, true, viewModel) { key, content ->
                        CompositionLocalProvider(LocalBringIntoViewSpec provides usual) { DimmedRow(key, litRow) { content() } }
                    }
                }
            }
        }
    }
}

@Composable
private fun BookButton(
    b: TitleButton,
    viewModel: BookTitleViewModel,
    primary: Boolean,
    modifier: Modifier = Modifier,
) {
    MusicButton(
        label = b.label,
        icon = null,
        onClick = { b.off?.let { viewModel.note.value = it } ?: b.onClick() },
        primary = primary,
        off = b.off != null,
        modifier = modifier,
    )
}

/** Everything under the buttons */
private fun LazyListScope.bookPageRows(
    p: BookPage,
    rows: List<Shelf.Covers>,
    cover: Dp,
    saved: Set<String>,
    isTv: Boolean,
    viewModel: BookTitleViewModel,
    row: @Composable (key: String, content: @Composable () -> Unit) -> Unit,
) {
    val series = rows.filter { it.key == "series" }
    coverRows(series, cover, isTv, viewModel, row)
    if (p.tile.isAudio && p.chapters.size > 1) {
        item(key = "chapters") {
            row("chapters") { ListenChapters(p, isTv) { viewModel.listen(p, it.index) } }
        }
    }
    if (p.tile.isManga && p.volumes.isNotEmpty()) {
        item(key = "chapters") {
            row("chapters") {
                Column(Modifier.fillMaxWidth().scrollAsOneBlock()) {
                    val left = p.volumes.count { !it.done }
                    val some = if (left in 1 until p.volumes.size) ", $left to go" else ""
                    RequestRowName("${p.volumes.size} ${if (p.unit == "ch") "chapters" else "volumes"}$some", isTv)
                    MangaChapters(TitleTabScope(side = BenflixSpace.tvEdge, wide = isTv), p, saved, viewModel::openVolume)
                }
            }
        }
    }
    coverRows(rows - series.toSet(), cover, isTv, viewModel, row)
    if (p.missing > 0) {
        item(key = "missing") {
            Text(
                text = "Tower is missing ${p.missing} ${if (p.missing == 1) "part" else "parts"} of this audiobook.",
                color = BenflixColors.Warning,
                fontSize = BenflixType.small,
                modifier = Modifier.padding(horizontal = BenflixSpace.tvEdge),
            )
        }
    }
}

private fun LazyListScope.coverRows(
    rows: List<Shelf.Covers>,
    cover: Dp,
    isTv: Boolean,
    viewModel: BookTitleViewModel,
    row: @Composable (key: String, content: @Composable () -> Unit) -> Unit,
) {
    items(rows, key = { it.key }) { shelf ->
        row(shelf.key) {
            Column(Modifier.fillMaxWidth().scrollAsOneBlock()) {
                RequestRowName(shelf.name, isTv)
                CoverRowMotion(BenflixSpace.tvEdge) {
                    LazyRow(
                        horizontalArrangement = Arrangement.spacedBy(GAP),
                        contentPadding = PaddingValues(horizontal = BenflixSpace.tvEdge),
                    ) {
                        items(
                            shelf.tiles,
                            key = { it.id },
                        ) { t -> BookCard(t, cover, onClick = { viewModel.openPage(t) }, nameUnder = false) }
                    }
                }
            }
        }
    }
}

/** An audiobook's chapters, beside each other: OK plays from there. The row opens on the one you are in. */
@Composable
private fun ListenChapters(
    p: BookPage,
    isTv: Boolean,
    onPick: (BookChapter) -> Unit,
) {
    val now = remember(p) { if (p.placePos > 0) p.chapters.indexOfLast { it.at <= p.placePos } else -1 }
    Column(Modifier.fillMaxWidth().scrollAsOneBlock()) {
        RequestRowName("${p.chapters.size} chapters", isTv)
        LazyRow(
            state = rememberLazyListState(initialFirstVisibleItemIndex = now.coerceAtLeast(0)),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            contentPadding = PaddingValues(horizontal = BenflixSpace.tvEdge),
        ) {
            itemsIndexed(p.chapters, key = { i, _ -> i }) { i, c ->
                val time = if (c.seconds > 0) " · " + hoursMinutes(c.seconds) else ""
                WordButton(BrowseWord("${i + 1}. ${c.title}$time", i == now) { onPick(c) }, Modifier.widthIn(max = CHAPTER_MOST))
            }
        }
    }
}

@Composable
private fun OpenBookOnPhone(
    p: BookPage,
    buttons: List<TitleButton>,
    rows: List<Shelf.Covers>,
    saved: Set<String>,
    viewModel: BookTitleViewModel,
    modifier: Modifier,
) {
    val t = p.tile
    val words = remember(p) { pageTop(p) }
    val light = coverLight(t.cover)
    val leaf by produceState<BookLeaf?>(null, leafKey(t)) { value = viewModel.leaf(t) }
    val config = LocalConfiguration.current
    val wide = config.screenWidthDp > config.screenHeightDp
    val side = BenflixSpace.phoneEdge
    val main = buttons.take(if (t.linked != null || p.otherId != null) 2 else 1)
    LazyColumn(
        verticalArrangement = Arrangement.spacedBy(18.dp),
        contentPadding = PaddingValues(top = if (wide) LocalTopBarOverlap.current else 10.dp, bottom = 64.dp),
        modifier = modifier.fillMaxSize(),
    ) {
        item(key = "book") {
            Row(horizontalArrangement = Arrangement.spacedBy(16.dp), modifier = Modifier.padding(horizontal = side)) {
                BookCoverImage(t.cover, t.name, Modifier.width(PHONE_COVER_WIDE).height(PHONE_COVER_WIDE / BOOK_RATIO), audio = t.isAudio)
                Column(Modifier.weight(1f)) {
                    Text(
                        text = words.title,
                        color = BenflixColors.Text,
                        fontSize = BenflixType.pageTitle,
                        lineHeight = BenflixType.pageTitle * NAME_LINE,
                        fontWeight = BenflixWeight.Name,
                        maxLines = 4,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Text(
                        text = words.facts,
                        color = BenflixColors.Muted,
                        fontSize = BenflixType.small,
                        modifier = Modifier.padding(top = 6.dp),
                    )
                    if (words.where.isNotBlank()) {
                        Text(
                            text = words.where,
                            color = Glowfin.Aqua,
                            fontSize = BenflixType.body,
                            fontWeight = FontWeight.Medium,
                            modifier = Modifier.padding(top = 6.dp),
                        )
                    }
                }
            }
        }
        item(key = "read") {
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.padding(horizontal = side)) {
                main.forEachIndexed { i, b -> BookButton(b, viewModel, i == 0, Modifier.weight(1f)) }
            }
        }
        item(key = "page") {
            leaf?.let { PaperPage(it, light ?: TitleColors.Glowfin, PAPER_TALL, Modifier.padding(horizontal = side)) }
        }
        item(key = "others") {
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.padding(horizontal = side)) {
                (buttons - main.toSet()).forEach { b -> BookButton(b, viewModel, false, Modifier.weight(1f)) }
            }
        }
        if (words.story.isNotBlank()) {
            item(key = "story") {
                Text(
                    text = words.story,
                    color = BenflixColors.Soft,
                    fontSize = BenflixType.body,
                    lineHeight = BenflixType.body * STORY_LINE,
                    modifier = Modifier.padding(horizontal = side),
                )
            }
        }
        bookPageRows(p, rows, PHONE_COVER_WIDE, saved, false, viewModel) { _, content -> content() }
    }
}

/** The words on the back of the book, all of them */
@Composable
internal fun WholeStory(
    p: BookPage,
    onDismiss: () -> Unit,
) {
    val facts =
        remember(p) {
            val read = p.narrator.takeIf { it.isNotBlank() }?.let { "Read by $it" }
            val long = if (!p.tile.isAudio && p.minutes > 0) "About ${hoursMinutes(p.minutes * 60)} to read" else null
            (listOfNotNull(read, long) + p.scores.map { "${it.site} %.1f of ${it.outOf}".format(it.score) }).joinToString(" · ")
        }
    ScrollableDialog(onDismissRequest = onDismiss) {
        item(
            key = "name",
        ) { Text(p.tile.name, color = BenflixColors.Text, fontSize = BenflixType.rowName, fontWeight = BenflixWeight.Name) }
        item(key = "story") {
            Text(
                p.desc,
                color = BenflixColors.Soft,
                fontSize = BenflixType.body,
                lineHeight =
                    BenflixType.body * STORY_LINE,
            )
        }
        if (facts.isNotBlank()) item(key = "facts") { Text(facts, color = BenflixColors.Muted, fontSize = BenflixType.small) }
    }
}

private const val NAME_LINE = 1.15f
private const val STORY_LINE = 1.45f

/** The buttons, a row's name, and the name of the row after it */
private val UNDER_BUTTONS = 112.dp
private val LEAST_COVER = 104.dp
private val MOST_COVER = 170.dp
private val CHAPTER_MOST = 320.dp
private val PHONE_COVER_WIDE = 108.dp
private val PAPER_TALL = 200.dp
