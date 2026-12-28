package com.github.damontecres.wholphin.ui.books

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.LocalBringIntoViewSpec
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyGridScope
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.LifecycleStartEffect
import androidx.tv.material3.Text
import com.github.damontecres.wholphin.preferences.UserPreferences
import com.github.damontecres.wholphin.services.BookGroup
import com.github.damontecres.wholphin.services.BookRow
import com.github.damontecres.wholphin.services.BookTile
import com.github.damontecres.wholphin.ui.cards.LocalCardNamesOff
import com.github.damontecres.wholphin.ui.components.BenflixChoice
import com.github.damontecres.wholphin.ui.components.BenflixChoiceDialog
import com.github.damontecres.wholphin.ui.components.BenflixIcon
import com.github.damontecres.wholphin.ui.components.EmptyPage
import com.github.damontecres.wholphin.ui.components.LoadingBlocks
import com.github.damontecres.wholphin.ui.components.LoadingShape
import com.github.damontecres.wholphin.ui.discover.RequestsJump
import com.github.damontecres.wholphin.ui.door.CoverDoorTop
import com.github.damontecres.wholphin.ui.door.CoverTopWords
import com.github.damontecres.wholphin.ui.door.DOOR_HOME
import com.github.damontecres.wholphin.ui.door.DoorFrame
import com.github.damontecres.wholphin.ui.door.DoorFrameState
import com.github.damontecres.wholphin.ui.door.DoorMemory
import com.github.damontecres.wholphin.ui.door.DoorSection
import com.github.damontecres.wholphin.ui.door.HereBack
import com.github.damontecres.wholphin.ui.door.HereCard
import com.github.damontecres.wholphin.ui.door.HereOpen
import com.github.damontecres.wholphin.ui.door.HerePanel
import com.github.damontecres.wholphin.ui.door.ReadingLine
import com.github.damontecres.wholphin.ui.door.coverLight
import com.github.damontecres.wholphin.ui.door.coverTopHeight
import com.github.damontecres.wholphin.ui.door.rememberDoorFrameState
import com.github.damontecres.wholphin.ui.door.rememberHere
import com.github.damontecres.wholphin.ui.main.DoorWipe
import com.github.damontecres.wholphin.ui.music.MusicButton
import com.github.damontecres.wholphin.ui.music.MusicRowName
import com.github.damontecres.wholphin.ui.music.rememberCoverGlow
import com.github.damontecres.wholphin.ui.nav.Destination
import com.github.damontecres.wholphin.ui.nav.LocalTopBarOverlap
import com.github.damontecres.wholphin.ui.nav.ReturnSpot
import com.github.damontecres.wholphin.ui.theme.BenflixColors
import com.github.damontecres.wholphin.ui.theme.BenflixDoor
import com.github.damontecres.wholphin.ui.theme.BenflixShapes
import com.github.damontecres.wholphin.ui.theme.BenflixSpace
import com.github.damontecres.wholphin.ui.theme.BenflixType
import com.github.damontecres.wholphin.ui.theme.Glowfin
import com.github.damontecres.wholphin.ui.theme.GlowfinDisplayFont
import com.github.damontecres.wholphin.ui.theme.GlowfinTheme
import com.github.damontecres.wholphin.ui.theme.KidsLook
import com.github.damontecres.wholphin.ui.touch.rememberIsTv
import com.github.damontecres.wholphin.ui.tryRequestFocus
import com.github.damontecres.wholphin.ui.util.LazyColumn
import com.github.damontecres.wholphin.ui.util.LazyVerticalGrid
import com.github.damontecres.wholphin.ui.util.ScrollToTopBringIntoViewSpec
import com.github.damontecres.wholphin.ui.util.fitTo
import com.github.damontecres.wholphin.ui.util.items
import com.github.damontecres.wholphin.ui.util.itemsIndexed
import com.github.damontecres.wholphin.ui.util.rememberCoverRowSpec
import com.github.damontecres.wholphin.ui.util.scrollAsOneBlock
import com.github.damontecres.wholphin.ui.util.tvRowCardFit
import com.github.damontecres.wholphin.util.launch
import com.github.damontecres.wholphin.util.rememberCoroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.collectLatest

/*
 * Books on a Kids profile, as it has been since Glowfin B1 (Ben 2026-11-18): big covers in rows under a short top, and
 * grids for Books, Audiobooks and Series. Everyone else has the open book (BookShelves.kt, Ben 2026-12-27).
 */

/**
 * For you's rows (B1): Keep going first (books and audiobooks together), then New for you, then the top book
 * lists and the rest in Tower's order. Want to read has its own tab, so it isn't a row here.
 */
fun forYouRows(rows: List<BookRow>): List<BookRow> {
    val kept =
        rows
            .filter { it.key != "want" && it.tiles.isNotEmpty() }
            .map { if (it.key == "deck") it.copy(title = "Keep reading") else it }
    return kept.sortedBy {
        when (it.key) {
            "deck" -> 0
            "new" -> 1
            else -> 2
        }
    }
}

/** How wide a card is: TV and tablets fit about 7 across, phones 3 */
private fun cardWidth(wide: Boolean): Dp = if (wide) 140.dp else 108.dp

@OptIn(ExperimentalFoundationApi::class)
@Composable
internal fun KidsBooks(
    rows: List<BookRow>,
    wide: Boolean,
    viewModel: BooksViewModel,
    frame: DoorFrameState,
    onTile: (BookTile) -> Unit,
    modifier: Modifier,
) {
    val edge = side(wide)
    val isTv = rememberIsTv()
    // Ben 2026-11-18 (approved games-books-top-1): 160 tall on TV, so the first row shows whole under the top area
    // Ben 2026-11-20: smaller TVs have less room, so there the books get only as big as the room under the top
    // area allows (the row you're on always shows whole, and the next one peeks in). Big TVs stay at 106 wide.
    val screenHeight = LocalConfiguration.current.screenHeightDp.dp
    val overlap = LocalTopBarOverlap.current
    val w =
        if (isTv) {
            val fit =
                tvRowCardFit(
                    rowsHeight = screenHeight - booksTopHeight(overlap, screenHeight) - 4.dp,
                    rowName = BenflixType.lead,
                    around = 8.dp,
                )
            ((if (GlowfinTheme.calm) CALM_BOOK_WIDTH else 106.dp) / BOOK_RATIO).fitTo(fit) * BOOK_RATIO
        } else {
            cardWidth(wide)
        }
    val shownRows = remember(rows) { forYouRows(rows) }
    val listState = rememberLazyListState()
    val first = remember { FocusRequester() }
    // The book the remote is on: only the top area reads it, so moving along a row doesn't rebuild the page
    val lit = remember { mutableStateOf<BookTile?>(null) }
    var focusedRow by remember { mutableIntStateOf(0) }
    var topRequest by remember { mutableIntStateOf(0) }
    // True while focus is somewhere in the rows (not the tabs or the menu)
    var rowsFocused by remember { mutableStateOf(false) }
    LaunchedEffect(shownRows.isNotEmpty(), topRequest) {
        if (shownRows.isEmpty()) return@LaunchedEffect
        if (topRequest > 0) listState.scrollToItem(0)
        // TV: Books opens on the first book of Keep going. The cards can take a moment to appear (and the menu
        // may grab focus first), so keep asking for a little while until a card has it.
        if (!isTv) return@LaunchedEffect
        // Back from a book: the remote goes back to that book
        if (topRequest == 0 && ReturnSpot.settle()) return@LaunchedEffect
        var steady = 0
        repeat(40) {
            delay(60)
            if (rowsFocused) {
                if (++steady >= 4) return@LaunchedEffect
            } else {
                steady = 0
                first.tryRequestFocus()
            }
        }
    }
    LaunchedEffect(Unit) {
        snapshotFlow { listState.firstVisibleItemIndex == 0 && focusedRow == 0 }.collect { frame.atTop = it }
    }
    frame.toTop = {
        focusedRow = 0
        topRequest++
    }
    Column(modifier.fillMaxSize().onFocusChanged { rowsFocused = it.hasFocus }) {
        if (isTv) {
            BooksTopArea(lit, shownRows.firstOrNull()?.tiles?.firstOrNull(), overlap)
        } else if (wide) {
            // Glowfin new look: tablets and sideways phones have no top either, the rows start right under the
            // header and tabs (which sit over the page there)
            Spacer(Modifier.height(overlap))
        }
        // Ben 2026-11-18: like Movies and Shows on TV, the row you move to jumps up whole (name and all) right
        // under the top area, and rows sit the same distance apart. The rows inside still slide sideways as before.
        val defaultSpec = LocalBringIntoViewSpec.current
        val toTop = remember { ScrollToTopBringIntoViewSpec(0f) }
        CompositionLocalProvider(
            LocalBringIntoViewSpec provides if (isTv) toTop else defaultSpec,
            // Glowfin new look: cover art only in the rows (the top says what the book is)
            LocalCardNamesOff provides true,
        ) {
            LazyColumn(
                state = listState,
                verticalArrangement =
                    Arrangement.spacedBy(
                        if (isTv) {
                            14.dp
                        } else if (wide) {
                            26.dp
                        } else {
                            20.dp
                        },
                    ),
                contentPadding = PaddingValues(top = if (wide) 4.dp else 10.dp, bottom = 48.dp),
                modifier = Modifier.weight(1f).fillMaxWidth(),
            ) {
                itemsIndexed(shownRows, key = { _, row -> row.key }) { rowIndex, row ->
                    // Jellyfin feel J1: the highlight stays on the row's left line
                    CompositionLocalProvider(LocalBringIntoViewSpec provides rememberCoverRowSpec(defaultSpec, edge)) {
                        // TV: the row name always comes into view with the books
                        Column(Modifier.scrollAsOneBlock()) {
                            MusicRowName(row.title, Modifier.padding(start = edge, bottom = 8.dp))
                            val rowState = rememberLazyListState()
                            if (rowIndex == 0) {
                                LaunchedEffect(topRequest) { if (topRequest > 0) rowState.scrollToItem(0) }
                            }
                            LazyRow(
                                state = rowState,
                                horizontalArrangement = Arrangement.spacedBy(14.dp),
                                contentPadding = PaddingValues(horizontal = edge),
                            ) {
                                itemsIndexed(row.tiles, key = { _, it -> row.key + it.id }) { i, tile ->
                                    BookCard(
                                        tile,
                                        w,
                                        onClick = {
                                            // Back from its page puts the remote on this book again
                                            if (isTv && !tile.notHere) {
                                                ReturnSpot.focusedKey = "book-" + tile.id
                                                ReturnSpot.focusedY = null
                                            }
                                            onTile(tile)
                                        },
                                        onFocus = {
                                            lit.value = tile
                                            focusedRow = rowIndex
                                        },
                                        modifier =
                                            Modifier
                                                .then(if (rowIndex == 0 && i == 0) Modifier.focusRequester(first) else Modifier),
                                    )
                                }
                            }
                        }
                    }
                }
                // Phones and tablets: books opened from the phone itself, and the button to open one
                if (!isTv) {
                    item(key = "phone") { PhoneBooksSection(viewModel, edge, w) }
                }
            }
        }
    }
}

/**
 * TV: the words on the left say what the book you're on is (name, author, facts, two lines about it), like Home and
 * Movies. Light Trails part 3 (Ben 2026-12-26): the page takes the cover's colours, and a line on the right shows how far
 * you are. It waits half a second after you stop moving, so passing along a row stays smooth on older TVs. Phones have
 * no top: the rows start under the tabs.
 */
@Composable
private fun BooksTopArea(
    lit: State<BookTile?>,
    first: BookTile?,
    overlap: Dp,
) {
    var shown by remember { mutableStateOf<BookTile?>(null) }
    LaunchedEffect(Unit) {
        snapshotFlow { lit.value }.collectLatest { tile ->
            if (tile == null) return@collectLatest
            if (shown != null) delay(TOP_AREA_WAIT_MS)
            shown = tile
        }
    }
    val tile = shown ?: first ?: return
    val glow = rememberCoverGlow(tile.cover.takeIf { !GlowfinTheme.calm }, BenflixColors.Books)
    val light = coverLight(tile.cover)
    val words = remember(tile) { bookTopWords(tile) }
    val far = tile.progress.takeIf { tile.status == "reading" && it > 0.005f }
    CoverDoorTop(
        // (the line on the right says how far you are, so the words don't say it again)
        words = if (far == null) words else words.copy(tag = null, progress = null),
        glow = glow,
        height = booksTopHeight(overlap, LocalConfiguration.current.screenHeightDp.dp),
        overlap = overlap,
        edge = side(true),
        storyLines = 2,
        side = if (far == null) null else ({ ReadingLine(words.tag.orEmpty(), far, light) }),
    )
}

private const val TOP_AREA_WAIT_MS = 500L

/** How tall the Books top area is on TV and wide screens, counting the header it sits under */
private fun booksTopHeight(
    overlap: Dp,
    screenHeight: Dp,
): Dp =
    // Calm U7 round 2 (Ben 2026-12-02): a short 3-line top (name, author and facts, how far you are), so the books
    // below can be bigger
    if (GlowfinTheme.calm) {
        overlap + CALM_TOP_WORDS
    } else {
        coverTopHeight(screenHeight, overlap)
    }

/** Calm U7: the short top's words (name box, author, facts, progress line) + 2 lines about the book (Ben 2026-12-14) */
internal val CALM_TOP_WORDS = 184.dp

/** Calm U7: Keep going books are 150 wide on TV (as big as the room under the short top allows) */
private val CALM_BOOK_WIDTH = 150.dp

/** Name, author, "Book · 2019 · Book 2 of The Drift · ebook and audiobook", and how far you are in the tag */
internal fun bookTopWords(t: BookTile): CoverTopWords =
    CoverTopWords(
        title = t.name,
        by = t.author.takeIf { it.isNotBlank() },
        facts =
            listOfNotNull(
                when {
                    t.isManga -> "Manga"
                    t.isAudio -> "Audiobook"
                    else -> "Book"
                },
                t.year?.takeIf { it > 0 }?.toString(),
                t.series.takeIf { it.isNotBlank() }?.let { s ->
                    t.seriesIndex?.let { "Book " + it.toString().removeSuffix(".0") + " of " + s } ?: s
                },
                t.genres.firstOrNull(),
                if (t.linked != null) "ebook and audiobook" else null,
            ).joinToString(" · "),
        tag = bookTag(t),
        progress = t.progress.takeIf { t.status == "reading" && it > 0.005f && !t.isManga },
        story = t.about.takeIf { it.isNotBlank() },
    )

/** "64% read" (or listened), "Finished", "+2 new", "New for you" */
private fun bookTag(t: BookTile): String? {
    val pct = (t.progress * 100).toInt()
    return when {
        t.notHere -> "Not on Glowfin yet"
        t.newCount > 0 -> "+${t.newCount} new"
        t.status == "reading" && t.isManga -> listOfNotNull(t.line.takeIf { it.isNotBlank() }, "Keep reading").joinToString(" · ")
        t.status == "reading" && pct > 0 -> if (t.isAudio) "$pct% listened" else "$pct% read"
        t.status == "reading" -> if (t.isAudio) "Keep listening" else "Keep reading"
        t.status == "done" -> "Finished"
        t.isNew -> "New for you"
        else -> null
    }
}

@Composable
internal fun KidsSection(
    viewModel: BooksViewModel,
    place: BooksPlace,
    wide: Boolean,
    onTile: (BookTile) -> Unit,
    modifier: Modifier,
) {
    val state by viewModel.state.collectAsState()
    val filter by viewModel.filter.collectAsState()
    val sort by viewModel.sort.collectAsState()
    val lib = state.library
    val tiles = remember(lib, place, filter, sort) { lib?.let { viewModel.sectionTiles(it, place, filter, sort) }.orEmpty() }
    val edge = side(wide)
    val w = cardWidth(wide)
    var pickSort by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()
    val gridState = rememberLazyGridState()
    if (pickSort) {
        BenflixChoiceDialog(
            title = "Sort by",
            choices =
                BookSort.entries.map { option ->
                    BenflixChoice(
                        label = option.label,
                        selected = option == sort,
                        onClick = {
                            viewModel.sort.value = option
                            scope.launch { gridState.scrollToItem(0) }
                        },
                    )
                },
            onDismissRequest = { pickSort = false },
        )
    }
    LazyVerticalGrid(
        state = gridState,
        columns = GridCells.Adaptive(w),
        horizontalArrangement = Arrangement.spacedBy(14.dp),
        verticalArrangement = Arrangement.spacedBy(18.dp),
        contentPadding = PaddingValues(start = edge, end = edge, top = 12.dp, bottom = 48.dp),
        modifier = modifier,
    ) {
        item(key = "chips", span = { GridItemSpan(maxLineSpan) }) {
            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                items(BookFilter.entries, key = { it.name }) { f ->
                    BookChip(f.label, f == filter, onClick = { viewModel.filter.value = f })
                }
                item(key = "sort") {
                    // Easier to use 13 (Ben 2026-12-26): it opens its choices, like Movies and Shows
                    BookChip("Sort: ${sort.label} \u25BE", false, onClick = { pickSort = true })
                }
            }
        }
        if (lib == null && !state.missed) {
            coverShapes(w)
        } else if (lib == null) {
            item(key = "loading", span = { GridItemSpan(maxLineSpan) }) { BooksMissed(viewModel::retry) }
        } else if (tiles.isEmpty()) {
            item(key = "none", span = { GridItemSpan(maxLineSpan) }) {
                Text(
                    text =
                        if (place == BooksPlace.WANT && filter == BookFilter.ALL) {
                            "Nothing on your list yet. Press My List on any book's page."
                        } else {
                            when (filter) {
                                BookFilter.READING -> "Nothing in progress. A book you start shows up here."
                                BookFilter.DONE -> "Nothing finished yet."
                                else -> "Nothing here."
                            }
                        },
                    color = BenflixColors.Muted,
                    fontSize = BenflixType.body,
                )
            }
        }
        items(tiles, key = { it.id }) { tile ->
            BookCard(tile, w, onClick = { onTile(tile) })
        }
    }
}

/** While a tab's books are on their way: cover shapes where the books will be (Easier to use 11) */
private fun LazyGridScope.coverShapes(width: Dp) {
    items(WAITING_COVERS, key = { "waiting-$it" }) {
        Box(Modifier.size(width, width / BOOK_RATIO).background(BenflixColors.Raised, BenflixShapes.Card))
    }
}

private const val WAITING_COVERS = 12

/** Series: one card each (the first book's cover), opening a grid of its books */
@Composable
internal fun KidsSeries(
    groups: List<BookGroup>?,
    wide: Boolean,
    missed: Boolean,
    onRetry: () -> Unit,
    onGroup: (BookGroup) -> Unit,
    modifier: Modifier,
) {
    val edge = side(wide)
    val w = cardWidth(wide)
    LazyVerticalGrid(
        columns = GridCells.Adaptive(w),
        horizontalArrangement = Arrangement.spacedBy(14.dp),
        verticalArrangement = Arrangement.spacedBy(18.dp),
        contentPadding = PaddingValues(start = edge, end = edge, top = 12.dp, bottom = 48.dp),
        modifier = modifier,
    ) {
        when {
            groups == null && !missed -> {
                coverShapes(w)
            }

            groups == null -> {
                item(key = "loading", span = { GridItemSpan(maxLineSpan) }) { BooksMissed(onRetry) }
            }

            groups.isEmpty() -> {
                item(key = "none", span = { GridItemSpan(maxLineSpan) }) {
                    Text(
                        text = "Books in a series show up here.",
                        color = BenflixColors.Muted,
                        fontSize = BenflixType.body,
                    )
                }
            }

            else -> {
                items(groups, key = { "series" + it.name + it.kind }) { g ->
                    BookCard(
                        tile =
                            BookTile(
                                id = g.name,
                                kind = g.kind,
                                name = g.name,
                                author = "",
                                series = "",
                                seriesIndex = null,
                                year = null,
                                cover = g.cover,
                                added = 0,
                                status = "not",
                                progress = 0f,
                                line = g.line,
                                isNew = false,
                                newCount = 0,
                                want = false,
                                linked = null,
                                readable = true,
                                genres = emptyList(),
                                lastAt = 0,
                            ),
                        width = w,
                        onClick = { onGroup(g) },
                        // The cover is only the first book's, so a series says its name (phones)
                        nameUnder = true,
                    )
                }
            }
        }
    }
}

/** One series: its books in order */
@Composable
internal fun KidsOneSeries(
    group: BookGroup,
    wide: Boolean,
    onTile: (BookTile) -> Unit,
    onBack: () -> Unit,
    modifier: Modifier,
) {
    val edge = side(wide)
    val w = cardWidth(wide)
    LazyVerticalGrid(
        columns = GridCells.Adaptive(w),
        horizontalArrangement = Arrangement.spacedBy(14.dp),
        verticalArrangement = Arrangement.spacedBy(18.dp),
        contentPadding = PaddingValues(start = edge, end = edge, top = 12.dp, bottom = 48.dp),
        modifier = modifier,
    ) {
        item(key = "title", span = { GridItemSpan(maxLineSpan) }) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                MusicButton(label = null, icon = BenflixIcon.BACK_ARROW, onClick = onBack)
                Column {
                    Text(
                        text = group.name,
                        color = BenflixColors.Text,
                        fontFamily = GlowfinDisplayFont,
                        fontSize = BenflixType.pageTitle,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    if (group.line.isNotBlank()) Text(group.line, color = BenflixColors.Muted, fontSize = BenflixType.small)
                }
            }
        }
        items(group.titles, key = { it.id }) { tile ->
            BookCard(tile, w, onClick = { onTile(tile) })
        }
    }
}
