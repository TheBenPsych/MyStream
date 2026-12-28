package com.github.damontecres.wholphin.ui.books

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.focusGroup
import androidx.compose.foundation.gestures.LocalBringIntoViewSpec
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.focusRestorer
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.tv.material3.Text
import com.github.damontecres.wholphin.services.BookGroup
import com.github.damontecres.wholphin.services.BookLibrary
import com.github.damontecres.wholphin.services.BookRow
import com.github.damontecres.wholphin.services.BookTile
import com.github.damontecres.wholphin.ui.components.BenflixChoice
import com.github.damontecres.wholphin.ui.components.BenflixChoiceDialog
import com.github.damontecres.wholphin.ui.components.BenflixIcon
import com.github.damontecres.wholphin.ui.components.LoadingPage
import com.github.damontecres.wholphin.ui.discover.BrowseWord
import com.github.damontecres.wholphin.ui.discover.DimmedRow
import com.github.damontecres.wholphin.ui.discover.EVERYTHING
import com.github.damontecres.wholphin.ui.discover.LitRow
import com.github.damontecres.wholphin.ui.discover.REST_MS
import com.github.damontecres.wholphin.ui.discover.RequestRowName
import com.github.damontecres.wholphin.ui.discover.RequestsJump
import com.github.damontecres.wholphin.ui.discover.WordButton
import com.github.damontecres.wholphin.ui.discover.focusSoon
import com.github.damontecres.wholphin.ui.door.DoorFrameState
import com.github.damontecres.wholphin.ui.main.homeTopTall
import com.github.damontecres.wholphin.ui.music.MusicButton
import com.github.damontecres.wholphin.ui.nav.Destination
import com.github.damontecres.wholphin.ui.nav.LocalTopBarOverlap
import com.github.damontecres.wholphin.ui.nav.ReturnSpot
import com.github.damontecres.wholphin.ui.showToast
import com.github.damontecres.wholphin.ui.theme.BenflixColors
import com.github.damontecres.wholphin.ui.theme.BenflixSpace
import com.github.damontecres.wholphin.ui.theme.BenflixType
import com.github.damontecres.wholphin.ui.touch.rememberIsTv
import com.github.damontecres.wholphin.ui.tryRequestFocus
import com.github.damontecres.wholphin.ui.util.CoverRowMotion
import com.github.damontecres.wholphin.ui.util.LazyColumn
import com.github.damontecres.wholphin.ui.util.ScrollToTopBringIntoViewSpec
import com.github.damontecres.wholphin.ui.util.items
import com.github.damontecres.wholphin.ui.util.itemsIndexed
import com.github.damontecres.wholphin.ui.util.rememberStoppedOn
import com.github.damontecres.wholphin.ui.util.scrollAsOneBlock
import kotlinx.coroutines.delay

/*
 * Books (Ben 2026-12-27, "Build it"). Every word along the top is the same page with other rows: on a TV the open book in
 * the top half stays and only the rows under it move. Phones and tablets have the rows alone.
 */

/** One row (or wall) of a Books page */
internal sealed interface Shelf {
    val key: String
    val name: String

    /** The books you are in, as wide cards that say where you are */
    class Reading(
        override val key: String,
        override val name: String,
        val tiles: List<BookTile>,
    ) : Shelf

    /** Covers beside each other, or a [wall] of them */
    class Covers(
        override val key: String,
        override val name: String,
        val tiles: List<BookTile>,
        val wall: Boolean = false,
    ) : Shelf

    /** Series, each with the covers of all its books */
    class Sets(
        override val key: String,
        override val name: String,
        val groups: List<BookGroup>,
    ) : Shelf
}

/** Your books: Tower's rows, the ones you are in first */
internal fun yourBooks(rows: List<BookRow>): List<Shelf> =
    rows
        .filter { it.tiles.isNotEmpty() && it.key != "want" }
        .sortedByDescending { it.key == DECK }
        .map { if (it.key == DECK) Shelf.Reading(it.key, "Keep reading", it.tiles) else Shelf.Covers(it.key, it.title, it.tiles) }

/** Find a book: what is under the picked [word]. A book that is here to read and to listen to is there once. */
internal fun findBooks(
    lib: BookLibrary,
    word: String?,
    filter: BookFilter,
    sort: (List<BookTile>) -> List<BookTile>,
): List<Shelf> {
    val all =
        lib.titles
            .filter { !it.isManga && !(it.isAudio && it.linked != null) }
            .filter { filter == BookFilter.ALL || it.status == filter.status }
    if (word == BY_WRITER) {
        return all
            .filter { it.author.isNotBlank() }
            .groupBy { it.author }
            .toSortedMap(compareBy({ it.substringAfterLast(' ').lowercase() }, { it }))
            .map { (writer, books) -> Shelf.Covers("by-$writer", writer, books.sortedWith(compareBy({ it.series }, { it.seriesIndex }))) }
    }
    val found = sort(if (word == null) all else all.filter { word in it.words })
    return if (found.isEmpty()) emptyList() else listOf(Shelf.Covers("found", "", found, wall = true))
}

/** Series: the ones you started, then the others */
internal fun yourSeries(groups: List<BookGroup>): List<Shelf> {
    val (started, others) = groups.partition { it.started }
    return listOf(
        Shelf.Sets("sets", "Your series", started.sortedByDescending { it.lastAt }),
        Shelf.Sets("sets-new", if (started.isEmpty()) "Series" else "Not started yet", others),
    ).filter { it.groups.isNotEmpty() }
}

internal fun mangaShelves(lib: BookLibrary): List<Shelf> {
    val all = lib.titles.filter { it.isManga }
    val going = all.filter { it.status == "reading" || (it.status != "done" && it.lastAt > 0) }.sortedByDescending { it.lastAt }
    val fresh = all.filter { it.newCount > 0 && it !in going }.sortedByDescending { it.added }
    return buildList {
        if (going.isNotEmpty()) add(Shelf.Reading("manga-deck", "Keep reading", going.take(MOST_READING)))
        if (fresh.isNotEmpty()) add(Shelf.Covers("manga-new", "New chapters", fresh))
        if (all.isNotEmpty()) add(Shelf.Covers("manga-all", "All manga", all.sortedBy { sortName(it.name) }, wall = true))
    }
}

internal fun myListShelves(lib: BookLibrary): List<Shelf> =
    listOf(
        Shelf.Covers("want", "On your list", lib.titles.filter { it.want }.sortedByDescending { it.added }, wall = true),
        Shelf.Covers("asked", "Asked for", lib.asked, wall = true),
    ).filter { it.tiles.isNotEmpty() }

private fun BookGroup.shelves(): List<Shelf> = listOf(Shelf.Covers("order", "$name, in order", order.ifEmpty { titles }, wall = true))

@OptIn(ExperimentalFoundationApi::class)
@Composable
internal fun BookShelvesPage(
    viewModel: BooksViewModel,
    state: BooksState,
    place: BooksPlace,
    /** A series opened in place */
    openGroup: BookGroup?,
    frame: DoorFrameState,
    modifier: Modifier,
) {
    val isTv = rememberIsTv()
    val config = LocalConfiguration.current
    val wide = isTv || config.screenWidthDp > config.screenHeightDp
    val word by viewModel.word.collectAsState()
    val filter by viewModel.filter.collectAsState()
    val sort by viewModel.sort.collectAsState()
    val lib = state.library
    val group = remember(openGroup, state.series) { openGroup?.let { g -> state.series?.firstOrNull { it.name == g.name } ?: g } }
    // Null = still on its way
    val shelves =
        remember(state, place, group, word, filter, sort) {
            when {
                group != null -> group.shelves()
                place == BooksPlace.HOME -> yourBooks(state.home?.rows.orEmpty())
                place == BooksPlace.SERIES -> state.series?.let(::yourSeries)
                lib == null -> null
                place == BooksPlace.FIND -> findBooks(lib, word, filter) { viewModel.sorted(it, sort) }
                place == BooksPlace.MANGA -> mangaShelves(lib)
                else -> myListShelves(lib)
            }
        }
    val note by viewModel.note.collectAsState()
    val context = LocalContext.current
    LaunchedEffect(note) {
        note?.let {
            showToast(context, it)
            viewModel.note.value = null
        }
    }

    // Where the remote lands: the book you are at in an open series, the first card anywhere else
    val landing = remember(shelves) { group?.nextBook()?.id ?: shelves?.firstOrNull()?.firstKey() }
    val first = remember { FocusRequester() }
    val back = remember { FocusRequester() }
    val list = rememberLazyListState()
    var topRequest by remember { mutableIntStateOf(0) }
    var focusedRow by remember { mutableIntStateOf(0) }
    val rowsFocused = remember { mutableStateOf(false) }
    val leftSeries = remember { if (group == null && place == BooksPlace.SERIES) viewModel.leftSeries else null }
    LaunchedEffect(landing != null, topRequest) {
        if (landing == null || !isTv) return@LaunchedEffect
        if (topRequest > 0) {
            list.scrollToItem(0)
        } else {
            // Back from a book: the remote goes to that book, and back from a series to that series
            // (a series opens and closes on this same page, where the spot kept from an earlier Back means nothing)
            if (leftSeries != null) {
                viewModel.leftSeries = null
                back.focusSoon()
                return@LaunchedEffect
            }
            val entered = group != null && viewModel.enteredSeries
            viewModel.enteredSeries = false
            if (!entered && ReturnSpot.settle()) return@LaunchedEffect
            // (a word picked at the top keeps the remote until you press Down)
            if (group == null && frame.picks > 0) return@LaunchedEffect
        }
        // The menu may take the remote for a moment while the page comes in, so ask until a card has kept it
        var steady = 0
        repeat(LAND_TRIES) {
            delay(LAND_MS)
            if (rowsFocused.value) {
                if (++steady >= LAND_STEADY) return@LaunchedEffect
            } else {
                steady = 0
                first.tryRequestFocus()
            }
        }
    }
    LaunchedEffect(Unit) {
        snapshotFlow { list.firstVisibleItemIndex == 0 && focusedRow == 0 }.collect { frame.atTop = it }
    }
    frame.toTop = {
        focusedRow = 0
        topRequest++
    }

    val lit = remember { mutableStateOf<BookTop?>(null) }
    // (another word in Find a book: the top goes with the covers that came)
    LaunchedEffect(shelves) {
        if (place == BooksPlace.FIND && focusedRow == 0) shelves?.firstOrNull()?.firstTop()?.let { lit.value = it }
    }
    val litRow = remember { LitRow() }
    val spots =
        remember(landing, leftSeries) {
            BookSpots(landing, first, leftSeries, back) { top -> lit.value = top }
        }
    val edge = BenflixSpace.tvEdge
    BoxWithConstraints(modifier.fillMaxSize()) {
        val page = maxWidth
        val overlap = LocalTopBarOverlap.current
        val tall =
            when {
                // (its name, and the name of the row after it, are on screen with it)
                isTv -> (maxHeight - homeTopTall(page) - NAMES_ROOM).coerceIn(LEAST_COVER, MOST_COVER)

                wide -> TABLET_COVER

                else -> PHONE_COVER
            }
        val across = if (wide) ((page - edge * 2 + GAP) / (tall * BOOK_RATIO + GAP)).toInt().coerceAtLeast(1) else PHONE_ACROSS
        val size = ShelfSize(tall = tall, across = across, wall = (page - edge * 2 - GAP * (across - 1)) / across, isTv = isTv)
        Column(Modifier.fillMaxSize()) {
            if (isTv) {
                val start = remember(shelves) { group?.nextBook()?.let { bookTop(it) } ?: shelves?.firstOrNull()?.firstTop() }
                OpenBookTop(page, overlap, rememberStoppedOn(lit, REST_MS), start, viewModel.opener::leaf)
            } else if (wide) {
                Spacer(Modifier.height(overlap))
            }
            val usual = LocalBringIntoViewSpec.current
            val toTop = remember { ScrollToTopBringIntoViewSpec(0f) }
            CompositionLocalProvider(LocalBringIntoViewSpec provides if (isTv) toTop else usual) {
                LazyColumn(
                    state = list,
                    verticalArrangement = Arrangement.spacedBy(if (isTv) TV_ROW_GAP else BenflixSpace.phoneRowGap),
                    contentPadding = PaddingValues(top = if (isTv) 6.dp else 10.dp, bottom = 48.dp),
                    modifier =
                        Modifier.fillMaxWidth().weight(1f).onFocusChanged {
                            rowsFocused.value = it.hasFocus
                            if (!it.hasFocus) litRow.leave()
                        },
                ) {
                    val head = place == BooksPlace.FIND && group == null
                    if (head && lib != null) {
                        item(key = "words") {
                            CompositionLocalProvider(LocalBringIntoViewSpec provides usual) {
                                FindWords(
                                    viewModel,
                                    lib,
                                    word,
                                    filter,
                                    sort,
                                    isTv,
                                    Modifier.onFocusChanged {
                                        if (it.hasFocus) {
                                            focusedRow =
                                                0
                                        }
                                    },
                                )
                            }
                        }
                    }
                    when {
                        shelves == null && !state.missed -> {
                            item(key = "loading") { LoadingPage(Modifier.height(200.dp), focusEnabled = false) }
                        }

                        shelves == null -> {
                            item(key = "missed") { Column(Modifier.padding(start = edge)) { BooksMissed(viewModel::retry) } }
                        }

                        shelves.isEmpty() -> {
                            item(key = "none") { NothingHere(place, filter) }
                        }

                        else -> {
                            bookShelves(shelves, size, spots, viewModel) { at, key, content ->
                                CompositionLocalProvider(LocalBringIntoViewSpec provides usual) {
                                    DimmedRow(
                                        key,
                                        litRow,
                                        Modifier.onFocusChanged { if (it.hasFocus) focusedRow = at + if (head) 1 else 0 },
                                    ) {
                                        content()
                                    }
                                }
                            }
                        }
                    }
                    if (place == BooksPlace.HOME && group == null) {
                        // Phones and tablets: books opened from the phone itself, and the button to open one
                        if (!isTv) item(key = "phone") { PhoneBooksSection(viewModel, edge, PHONE_COVER * BOOK_RATIO) }
                        if (state.home?.canAsk == true) {
                            item(key = "ask") {
                                MusicButton(
                                    label = "Ask for a book",
                                    icon = BenflixIcon.PLUS,
                                    onClick = {
                                        RequestsJump.books = true
                                        viewModel.navigationManager.navigateTo(Destination.Requests)
                                    },
                                    modifier = Modifier.padding(start = edge),
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

/** How big the covers of a page are */
internal class ShelfSize(
    val tall: Dp,
    /** A wall's covers beside each other, and how wide each one is */
    val across: Int,
    val wall: Dp,
    val isTv: Boolean,
) {
    val wide: Dp get() = tall * BOOK_RATIO
}

/** Which cards the remote can be sent to, and who hears which one it is on */
internal class BookSpots(
    private val landing: String?,
    private val first: FocusRequester,
    private val leftSeries: String?,
    private val back: FocusRequester,
    val onLit: (BookTop?) -> Unit,
) {
    private var taken: String? = null

    /** [row] and [key] name one card: the same book can stand in two rows, and a requester goes on one card only */
    fun of(
        row: String,
        key: String,
    ): Modifier {
        val left = if (key == leftSeries) Modifier.focusRequester(back) else Modifier
        if (key != landing) return left
        val me = "$row $key"
        if (taken == null) taken = me
        return if (taken == me) left.focusRequester(first) else left
    }
}

private fun Shelf.firstKey(): String? =
    when (this) {
        is Shelf.Reading -> tiles.firstOrNull()?.id
        is Shelf.Covers -> tiles.firstOrNull()?.id
        is Shelf.Sets -> groups.firstOrNull()?.name
    }

private fun Shelf.firstTop(): BookTop? =
    when (this) {
        is Shelf.Reading -> tiles.firstOrNull()?.let { bookTop(it, open = true) }
        is Shelf.Covers -> tiles.firstOrNull()?.let { bookTop(it) }
        is Shelf.Sets -> groups.firstOrNull()?.let(::seriesTop)
    }

private fun LazyListScope.bookShelves(
    shelves: List<Shelf>,
    size: ShelfSize,
    spots: BookSpots,
    viewModel: BooksViewModel,
    row: @Composable (at: Int, key: String, content: @Composable () -> Unit) -> Unit,
) {
    shelves.forEachIndexed { at, shelf ->
        if (shelf is Shelf.Covers && shelf.wall) {
            val lines = shelf.tiles.chunked(size.across)
            lines.forEachIndexed { line, tiles ->
                item(key = "${shelf.key}-$line", contentType = "wall") {
                    row(at + line, "${shelf.key}-$line") {
                        Column(Modifier.fillMaxWidth().scrollAsOneBlock()) {
                            if (line == 0 && shelf.name.isNotBlank()) RequestRowName(shelf.name, size.isTv)
                            Row(
                                horizontalArrangement = Arrangement.spacedBy(GAP),
                                modifier = Modifier.padding(horizontal = BenflixSpace.tvEdge).focusGroup(),
                            ) {
                                tiles.forEach { ShelfCover(it, size.wall, spots, shelf.key, viewModel) }
                            }
                        }
                    }
                }
            }
            return@forEachIndexed
        }
        item(key = shelf.key, contentType = shelf.javaClass) {
            row(at, shelf.key) {
                Column(Modifier.fillMaxWidth().scrollAsOneBlock()) {
                    RequestRowName(shelf.name, size.isTv)
                    CoverRowMotion(BenflixSpace.tvEdge) {
                        LazyRow(
                            state = rememberLazyListState(),
                            horizontalArrangement = Arrangement.spacedBy(if (shelf is Shelf.Covers) GAP else CARD_GAP),
                            contentPadding = PaddingValues(horizontal = BenflixSpace.tvEdge),
                        ) {
                            when (shelf) {
                                is Shelf.Reading -> {
                                    items(shelf.tiles, key = { it.id }) { ReadingCard(it, size, spots, shelf.key, viewModel) }
                                }

                                is Shelf.Covers -> {
                                    items(shelf.tiles, key = { it.id }) { ShelfCover(it, size.wide, spots, shelf.key, viewModel) }
                                }

                                is Shelf.Sets -> {
                                    items(shelf.groups, key = { it.name }) { g ->
                                        SeriesCard(
                                            group = g,
                                            size = size,
                                            onClick = {
                                                viewModel.leftSeries = g.name
                                                viewModel.enteredSeries = true
                                                viewModel.group.value = g
                                            },
                                            modifier =
                                                spots.of(shelf.key, g.name).onFocusChanged {
                                                    if (it.isFocused) spots.onLit(seriesTop(g))
                                                },
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun ShelfCover(
    tile: BookTile,
    width: Dp,
    spots: BookSpots,
    row: String,
    viewModel: BooksViewModel,
) {
    BookCard(
        tile = tile,
        width = width,
        onClick = { viewModel.open(tile) },
        // (hold a book that isn't here: asks for it at once, like in Requests)
        onLongClick = if (tile.ask) ({ viewModel.ask(tile) }) else null,
        onFocus = { spots.onLit(bookTop(tile)) },
        nameUnder = false,
        modifier = spots.of(row, tile.id),
    )
}

/** Find a book's plain words. Nothing to type and nothing to tick: one press shows those books. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun FindWords(
    viewModel: BooksViewModel,
    lib: BookLibrary,
    word: String?,
    filter: BookFilter,
    sort: BookSort,
    isTv: Boolean,
    modifier: Modifier,
) {
    var more by remember { mutableStateOf(false) }
    if (more) {
        BenflixChoiceDialog(
            title = "Which books, and in which order",
            choices =
                BookFilter.entries.map { f ->
                    BenflixChoice(
                        if (f ==
                            BookFilter.ALL
                        ) {
                            "All of them"
                        } else {
                            f.label
                        },
                        { viewModel.filter.value = f },
                        selected = f == filter,
                    )
                } +
                    BookSort.entries.map { s ->
                        BenflixChoice("Order: ${s.label}", { viewModel.sort.value = s }, selected = s == sort)
                    },
            onDismissRequest = { more = false },
        )
    }
    val chosen = filter != BookFilter.ALL || sort != BookSort.ADDED
    val words =
        buildList {
            add(
                BrowseWord(EVERYTHING, word == null && !chosen) {
                    viewModel.word.value = null
                    viewModel.filter.value = BookFilter.ALL
                    viewModel.sort.value = BookSort.ADDED
                },
            )
            lib.words.forEach { w -> add(BrowseWord(w.label, word == w.key) { viewModel.word.value = w.key }) }
            add(BrowseWord("By writer", word == BY_WRITER) { viewModel.word.value = BY_WRITER })
            add(BrowseWord("More", chosen) { more = true })
        }
    if (isTv) {
        val first = remember { FocusRequester() }
        LazyRow(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            contentPadding = PaddingValues(horizontal = BenflixSpace.tvEdge),
            modifier =
                modifier
                    .fillMaxWidth()
                    .scrollAsOneBlock()
                    .focusRestorer(first)
                    .focusGroup(),
        ) {
            itemsIndexed(words, key = { _, w -> w.label }) { i, w ->
                WordButton(w, if (i == 0) Modifier.focusRequester(first) else Modifier)
            }
        }
    } else {
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
            modifier = modifier.padding(horizontal = BenflixSpace.phoneEdge),
        ) {
            words.forEach { WordButton(it) }
        }
    }
}

@Composable
private fun NothingHere(
    place: BooksPlace,
    filter: BookFilter,
) {
    Text(
        text =
            when (place) {
                BooksPlace.MANGA -> "No manga on Glowfin yet. Manga that Angler downloads shows up here within 10 minutes."
                BooksPlace.WANT -> "Nothing on your list yet. Press My List on any book's page."
                BooksPlace.SERIES -> "Books in a series show up here."
                BooksPlace.HOME -> "Nothing here yet. Find a book has every book on Glowfin."
                else -> if (filter == BookFilter.READING) "Nothing in progress. A book you start shows up here." else "Nothing here."
            },
        color = BenflixColors.Muted,
        fontSize = BenflixType.body,
        modifier = Modifier.padding(horizontal = BenflixSpace.tvEdge),
    )
}

private const val DECK = "deck"
internal const val BY_WRITER = "writer"
private const val MOST_READING = 20
private const val PHONE_ACROSS = 3
private const val LAND_TRIES = 40
private const val LAND_MS = 60L
private const val LAND_STEADY = 4

internal val GAP = 12.dp
private val CARD_GAP = 14.dp
private val TV_ROW_GAP = 18.dp

/** A row's own name and the top of the next one's */
private val NAMES_ROOM = 88.dp
private val LEAST_COVER = 116.dp
private val MOST_COVER = 190.dp
private val TABLET_COVER = 180.dp
private val PHONE_COVER = 162.dp
