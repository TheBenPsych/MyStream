package com.github.damontecres.wholphin.ui.search

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.tv.material3.ClickableSurfaceDefaults
import androidx.tv.material3.Text
import coil3.compose.AsyncImage
import coil3.network.NetworkHeaders
import coil3.network.httpHeaders
import coil3.request.ImageRequest
import com.github.damontecres.wholphin.data.model.BaseItem
import com.github.damontecres.wholphin.data.model.DiscoverItem
import com.github.damontecres.wholphin.data.model.SeerrAvailability
import com.github.damontecres.wholphin.data.model.SeerrItemType
import com.github.damontecres.wholphin.services.BookTile
import com.github.damontecres.wholphin.services.KidsMode
import com.github.damontecres.wholphin.ui.LocalImageUrlService
import com.github.damontecres.wholphin.ui.components.BenflixIcon
import com.github.damontecres.wholphin.ui.discover.AskInPlace
import com.github.damontecres.wholphin.ui.discover.RqCoverLabel
import com.github.damontecres.wholphin.ui.discover.RqLabel
import com.github.damontecres.wholphin.ui.discover.RqLabels
import com.github.damontecres.wholphin.ui.discover.requestKey
import com.github.damontecres.wholphin.ui.discover.rqLabel
import com.github.damontecres.wholphin.ui.door.doorFocusBorder
import com.github.damontecres.wholphin.ui.door.yearText
import com.github.damontecres.wholphin.ui.music.CoverImage
import com.github.damontecres.wholphin.ui.music.MusicButton
import com.github.damontecres.wholphin.ui.music.musicCardLine
import com.github.damontecres.wholphin.ui.music.musicCover
import com.github.damontecres.wholphin.ui.nav.playButtonPlays
import com.github.damontecres.wholphin.ui.theme.BenflixColors
import com.github.damontecres.wholphin.ui.theme.BenflixShapes
import com.github.damontecres.wholphin.ui.theme.BenflixSpace
import com.github.damontecres.wholphin.ui.theme.BenflixType
import com.github.damontecres.wholphin.ui.theme.GlowfinTheme
import com.github.damontecres.wholphin.ui.theme.coverBorder
import com.github.damontecres.wholphin.ui.theme.coverLift
import com.github.damontecres.wholphin.ui.theme.coverScale
import com.github.damontecres.wholphin.ui.touch.rememberIsTv
import com.github.damontecres.wholphin.ui.tryRequestFocus
import com.github.damontecres.wholphin.ui.util.CoverRowMotion
import com.github.damontecres.wholphin.ui.util.Surface
import com.github.damontecres.wholphin.ui.util.items
import com.github.damontecres.wholphin.ui.util.itemsIndexed
import org.jellyfin.sdk.model.api.BaseItemKind
import org.jellyfin.sdk.model.api.ImageType

/** One row in search results, in the order the rows show (Ben 2026-11-18: rows like Home) */
private enum class SearchDoor(
    val title: String,
    val color: Color,
    val forKids: Boolean = true,
    /** The name in the small "Nothing in ..." line (null: never named there) */
    val emptyName: String? = title,
) {
    // Search (Ben 2026-12-14): what you typed is the name of something that isn't here. It gets the first row.
    TOP("Not on Glowfin yet", ASK_YELLOW, forKids = false, emptyName = null),

    // Steady Search (Ben 2026-12-09): the closest movies and shows together, a film series in the order it came out
    BEST("Best matches", BenflixColors.Soft, emptyName = null),
    MOVIES("Movies", BenflixColors.Movies),
    SHOWS("Shows", BenflixColors.Shows),
    ANIME("Anime", BenflixColors.Shows, emptyName = null),
    MUSIC("Music", BenflixColors.Music, forKids = false),
    LIVE_TV("Live TV", BenflixColors.LiveTv),
    GAMES("Games", BenflixColors.Games),
    BOOKS("Books", BenflixColors.Books, forKids = false),
    ASK("Ask for it: movies and shows", ASK_YELLOW, forKids = false, emptyName = "Ask for it"),
    ASK_MUSIC("Ask for it: music", ASK_YELLOW, forKids = false, emptyName = null),

    // Steady Search (Requests search only): books and manga from Tower's catalogues
    ASK_BOOKS("Ask for it: books", ASK_YELLOW, forKids = false, emptyName = null),
    ASK_MANGA("Ask for it: manga", ASK_YELLOW, forKids = false, emptyName = null),
    PEOPLE("People", BenflixColors.Soft, forKids = false),
}

/** Glowfin new look (Search): the yellow of "Not on Glowfin yet" (Ask for it rows, tags and marks) */
private val ASK_YELLOW = Color(0xFFF2B33D)
private val ASK_YELLOW_TEXT = Color(0xFFFFE3A6)

/**
 * Calm Q5 (Ben 2026-12-02): the movies-and-shows row is named just "Ask for it" (the top says if it's a movie, a show
 * or a song); songs and albums keep a short name so the two rows can be told apart
 */
private val SearchDoor.rowName: String
    get() =
        when {
            !GlowfinTheme.calm -> title
            this == SearchDoor.ASK -> "Ask for it"
            else -> title
        }

/** Which kind pill a row belongs to (both Ask for it rows share one pill) */
private fun SearchDoor.kindKey(): String = if (isAsk) SearchDoor.ASK.name else name

private fun SearchDoor.kindName(): String = if (isAsk) "Ask for it" else title

/** A row of things that aren't on Glowfin yet */
private val SearchDoor.isAsk: Boolean
    get() =
        this == SearchDoor.TOP || this == SearchDoor.ASK || this == SearchDoor.ASK_MUSIC || this == SearchDoor.ASK_BOOKS ||
            this == SearchDoor.ASK_MANGA

/** A row of things already on Glowfin (the Requests search says so in the row's name) */
private val SearchDoor.isOwned: Boolean
    get() = !isAsk && this != SearchDoor.BEST && this != SearchDoor.PEOPLE && this != SearchDoor.LIVE_TV && this != SearchDoor.GAMES

/** One kind pill beside the search box: "Movies 6" */
data class SearchKind(
    val key: String,
    val label: String,
    val count: Int,
)

/**
 * Glowfin new look (Search): what the top of the page says about the result you're on. A library title uses
 * the same words and art as Home ([item]); anything else (something to ask for, a game, a book) gets these.
 */
data class SearchFocus(
    val key: String,
    val item: BaseItem? = null,
    val name: String = "",
    val facts: String = "",
    val story: String? = null,
    val artUrl: String? = null,
    val logoUrl: String? = null,
    /** Not on Glowfin yet: a yellow tag */
    val ask: Boolean = false,
    val asked: Boolean = false,
)

/** Something in the Ask for it door: a movie or show (Seerr), or a song or album (Tower's music requests) */
private sealed interface AskEntry {
    val key: String
    val title: String

    data class Title(
        val item: DiscoverItem,
    ) : AskEntry {
        // Movies and shows are numbered apart, so the kind is part of the name (bug batch 1, N1: a movie and a show with
        // the same number in one search closed Glowfin)
        override val key get() = "a-${item.type.name}-${item.id}"
        override val title get() = item.title.orEmpty()
    }

    data class Music(
        val item: SearchMusicAsk,
    ) : AskEntry {
        override val key get() = "m-${item.key}"
        override val title get() = item.title
    }

    /** A book or manga (Requests search only) */
    data class Read(
        val item: SearchReadAsk,
    ) : AskEntry {
        override val key get() = "r-${item.key}"
        override val title get() = item.title
    }
}

private val MUSIC_KINDS = setOf(BaseItemKind.AUDIO, BaseItemKind.MUSIC_ALBUM, BaseItemKind.MUSIC_ARTIST, BaseItemKind.PLAYLIST)

/** For matching names: no capitals, accents, brackets or punctuation */
private fun plain(text: String?): String =
    java.text.Normalizer
        .normalize(text.orEmpty(), java.text.Normalizer.Form.NFKD)
        .replace(DOOR_MARKS, "")
        .lowercase()
        .replace(DOOR_BRACKETS, " ")
        .replace(DOOR_NOT_PLAIN, " ")
        .trim()

private val DOOR_MARKS = Regex("\\p{M}")
private val DOOR_BRACKETS = Regex("[(\\[].*?[)\\]]")
private val DOOR_NOT_PLAIN = Regex("[^a-z0-9]+")

/** 0 = the name starts with the words typed, 1 = has them, 2 = neither (closer matches go first) */
private fun closeness(
    title: String,
    query: String,
): Int {
    val t = plain(title)
    val q = plain(query)
    return when {
        q.isEmpty() -> 2
        t.startsWith(q) -> 0
        t.contains(q) -> 1
        else -> 2
    }
}

/**
 * Benflix search results, Redesign 2 (Ben, 2026-11-10, "door cards"): each door is a card like a small Home
 * door, with a thin line of the door's colour on top, its name and count, then its best few results with bigger
 * pictures in their own shape (posters, square covers, book covers) and See all for the rest. Six cards sit in a
 * neat 3 by 2 grid (Movies, Shows, Music, Live TV, Games, Books); People and the white Ask for it door are one
 * Down below. Doors with nothing are left out and named in one small line. Phones stack the cards.
 */
@Composable
fun SearchDoorResults(
    items: List<BaseItem>,
    askFor: List<DiscoverItem>,
    focusRequester: FocusRequester,
    onClickItem: (BaseItem) -> Unit,
    onClickAsk: (DiscoverItem) -> Unit,
    modifier: Modifier = Modifier,
    didYouMean: String? = null,
    games: List<SearchGame> = emptyList(),
    onClickGame: (SearchGame) -> Unit = {},
    plainWords: String? = null,
    musicAsk: List<SearchMusicAsk> = emptyList(),
    onAskMusic: (SearchMusicAsk, String) -> Unit = { _, _ -> },
    query: String = "",
    books: List<BookTile> = emptyList(),
    onClickBook: (BookTile) -> Unit = {},
    /** The kind pill picked (null: Everything) */
    kind: String? = null,
    /** The kind pills to show, each time the results change */
    onKinds: (List<SearchKind>) -> Unit = {},
    /** The result you're on, for the top of the page */
    onFocusResult: (SearchFocus) -> Unit = {},
    /** Back from a title: the result to land on again */
    restoreKey: String? = null,
    /** Landed on [restoreKey] again */
    onRestored: () -> Unit = {},
    /** A result was opened (so Back can land on it again) */
    onOpened: (String) -> Unit = {},
    /** Pressing the "Did you mean" suggestion searches it */
    onDidYouMean: (String) -> Unit = {},
) {
    val isTv = rememberIsTv()
    val kids = KidsMode.isActive
    val requestsLook = LocalRequestsSearch.current
    val library =
        remember(items, query) {
            // Steady Search (Ben 2026-12-09, "Harry Potter" missed the first film): closest names first, and names
            // that are just as close in the order they came out, so a film series reads first to last
            val inOrder =
                compareBy<BaseItem>({ closeness(it.title.orEmpty(), query) }, { it.data.productionYear ?: Int.MAX_VALUE })
            val movies =
                items.filter { it.type == BaseItemKind.MOVIE || it.type == BaseItemKind.BOX_SET }.sortedWith(
                    compareBy<BaseItem> { if (it.type == BaseItemKind.BOX_SET) 1 else 0 }.then(inOrder),
                )
            val shows =
                items.filter { it.type == BaseItemKind.SERIES || it.type == BaseItemKind.EPISODE }.sortedWith(
                    compareBy<BaseItem> { if (it.type == BaseItemKind.EPISODE) 1 else 0 }.then(inOrder),
                )
            val best =
                items
                    .filter {
                        (it.type == BaseItemKind.MOVIE || it.type == BaseItemKind.SERIES || it.type == BaseItemKind.BOX_SET) &&
                            closeness(it.title.orEmpty(), query) < 2
                    }.sortedWith(compareBy<BaseItem> { if (it.type == BaseItemKind.BOX_SET) 1 else 0 }.then(inOrder))
                    .take(BEST_MAX)
            mapOf(
                // Whether it's worth its own row is decided once what you can ask for is mixed in (see the rows below)
                SearchDoor.BEST to best,
                SearchDoor.MOVIES to movies.filterNot { it.isAnimeTitle() },
                SearchDoor.SHOWS to shows.filterNot { it.isAnimeTitle() },
                // Glowfin: anime shows and movies get their own row, like the Anime page
                SearchDoor.ANIME to (shows + movies).filter { it.isAnimeTitle() },
                // Kids search only ever finds kids titles (kd-p-search): live programmes have no kids rating, so none
                SearchDoor.LIVE_TV to
                    if (kids) {
                        emptyList()
                    } else {
                        items.filter {
                            it.type == BaseItemKind.TV_CHANNEL ||
                                it.type == BaseItemKind.LIVE_TV_PROGRAM ||
                                it.type == BaseItemKind.TV_PROGRAM
                        }
                    },
                // Approved: no music on the Kids profile
                SearchDoor.MUSIC to if (kids) emptyList() else items.filter { it.type in MUSIC_KINDS },
                SearchDoor.PEOPLE to if (kids) emptyList() else items.filter { it.type == BaseItemKind.PERSON },
            )
        }
    // Only things not already on the server can be asked for. Songs and albums are checked against the
    // music found here too, so a song you already have never shows up to ask for.
    // Find it or ask for it (Ben 2026-12-12): a title asked for from the panel says Asked straight away
    var askedHere by remember { mutableStateOf(emptySet<String>()) }
    var askItem by remember { mutableStateOf<DiscoverItem?>(null) }
    // The panel's helper is only made the first time something is opened to ask for
    var askUsed by remember { mutableStateOf(false) }
    val ask =
        remember(askFor, musicAsk, library, query, askedHere) {
            if (kids) return@remember emptyList<AskEntry>()
            val have =
                library[SearchDoor.MUSIC]
                    .orEmpty()
                    .map { plain(it.title) + "|" + plain(it.data.albumArtist ?: it.data.artists?.firstOrNull()) }
                    .toSet()
            val wanted = askFor.filter { it.availability != SeerrAvailability.AVAILABLE }
            // Covers that share a name say which is which: the year and the country
            val shared = wanted.groupingBy { plain(it.title) }.eachCount()
            val titles =
                wanted
                    .map {
                        val justAsked = it.availability == SeerrAvailability.UNKNOWN && it.requestKey() in askedHere
                        val which =
                            if ((shared[plain(it.title)] ?: 0) > 1) {
                                listOfNotNull(it.releaseDate?.year?.toString(), it.country).joinToString(" · ").ifEmpty { null }
                            } else {
                                null
                            }
                        AskEntry.Title((if (justAsked) it.copy(availability = SeerrAvailability.PENDING) else it).copy(which = which))
                    }
            val music =
                musicAsk
                    .filter { (plain(it.title) + "|" + plain(it.artist)) !in have }
                    .map { AskEntry.Music(it) }

            // Ben 2026-11-18: movies, shows and anime always come first, songs and albums after them.
            // Inside each group the closest names come first.
            fun closestFirst(list: List<AskEntry>) =
                list.withIndex().sortedBy { (i, e) -> closeness(e.title, query) * 10_000 + i }.map { it.value }
            closestFirst(titles) + closestFirst(music)
        }
    val askTitles = remember(ask) { ask.filterIsInstance<AskEntry.Title>() }
    // Not on Glowfin yet: the titles whose name IS what was typed. In Search they only go ahead of what's on Glowfin
    // when nothing here has that very name; in the Requests search they always lead.
    val topTitles =
        remember(askTitles, library, query, requestsLook.on) {
            val typed = plain(query).removePrefix("the ")
            val exact = askTitles.filter { it.item.type != SeerrItemType.PERSON && plain(it.title).removePrefix("the ") == typed }
            val ownedExact = library[SearchDoor.BEST].orEmpty().any { plain(it.title).removePrefix("the ") == typed }
            if (typed.isEmpty() || (ownedExact && !requestsLook.on)) emptyList() else exact.take(TOP_MAX)
        }
    // "Did you mean" stays away when something to ask for has the very name that was typed
    val meant = if (topTitles.isEmpty()) didYouMean else null
    val askMusic = remember(ask) { ask.filterIsInstance<AskEntry.Music>() }
    val readAsk =
        remember(requestsLook.read, query) {
            requestsLook.read
                .withIndex()
                .sortedBy { (i, e) -> closeness(e.title, query) * 10_000 + i }
                .map { it.value }
        }
    val lines =
        remember(library, askTitles, topTitles, askMusic, games, books, readAsk, query) {
            SearchDoor.entries.associateWith { door ->
                when (door) {
                    SearchDoor.TOP -> {
                        topTitles.map { ResultLine.Ask(it) }
                    }

                    // Find it or ask for it (Ben 2026-12-12): what's on Glowfin and what you can ask for side by
                    // side, in the order they came out, so a film series shows whole. With nothing owned the Ask
                    // for it row is already first, so there's no Best matches row then.
                    SearchDoor.BEST -> {
                        val owned: List<ResultLine> = library[SearchDoor.BEST].orEmpty().map { ResultLine.Item(it) }
                        val close =
                            askTitles
                                .filter { it.item.type != SeerrItemType.PERSON && closeness(it.title, query) < 2 }
                                .map { ResultLine.Ask(it) }
                        val mixed =
                            (owned + close)
                                .sortedWith(compareBy<ResultLine>({ bestRank(it, query) }, { bestYear(it) }))
                                .take(BEST_MAX)
                        // Only worth its own row when there are several (one match is already first in its row), and when
                        // they aren't all one kind: that kind's own row says the same thing right under it (full check 4B)
                        val kinds =
                            mixed
                                .map { line ->
                                    (line as? ResultLine.Item)?.item?.let { item ->
                                        if (library[SearchDoor.ANIME].orEmpty().any { it.id == item.id }) "anime" else item.type
                                    }
                                }.distinct()
                        if (owned.isEmpty() || mixed.size < 2 || kinds.size < 2) emptyList() else mixed
                    }

                    SearchDoor.GAMES -> {
                        games.map { ResultLine.Game(it) }
                    }

                    SearchDoor.BOOKS -> {
                        if (kids) emptyList() else books.map { ResultLine.Book(it) }
                    }

                    // Ben 2026-11-18: movies and shows to ask for get their own row, above songs and albums
                    SearchDoor.ASK -> {
                        askTitles.filterNot { it in topTitles }.map { ResultLine.Ask(it) }
                    }

                    SearchDoor.ASK_MUSIC -> {
                        askMusic.map { ResultLine.Ask(it) }
                    }

                    SearchDoor.ASK_BOOKS -> {
                        readAsk.filter { !it.manga }.map { ResultLine.Ask(AskEntry.Read(it)) }
                    }

                    SearchDoor.ASK_MANGA -> {
                        readAsk.filter { it.manga }.map { ResultLine.Ask(AskEntry.Read(it)) }
                    }

                    else -> {
                        library[door].orEmpty().map { ResultLine.Item(it) }
                    }
                }
            }
        }
    val found = SearchDoor.entries.filter { lines[it].orEmpty().isNotEmpty() }
    // Glowfin new look: with nothing on Glowfin (people aside), the Ask for it rows come first
    val askOnly = found.any { it.isAsk } && found.none { !it.isAsk && it != SearchDoor.PEOPLE }
    // Steady Search: in the Requests search what you can ask for always comes first, what's on Glowfin after it
    val askFirst = askOnly || requestsLook.on
    val sorted = if (askFirst) found.sortedBy { if (it.isAsk) 0 else 1 } else found
    // Calm Q9 (Ben 2026-12-02): rows that come back later (music, books, games, Ask for it) join at the end, so the row
    // you're looking at never jumps. The order is kept for one search and starts again when the words change.
    val arrival = remember(query) { mutableListOf<SearchDoor>() }
    sorted.filterNot { it in arrival }.forEach { arrival.add(it) }
    // In the Requests search the order is fixed (asks, then Glowfin's own), so a late row can't land in between
    // (the Not on Glowfin yet row is always first, even though what there is to ask for answers a moment later)
    val ordered = (if (requestsLook.on) sorted else arrival.filter { it in sorted }).sortedBy { if (it == SearchDoor.TOP) 0 else 1 }
    // The kind pills beside the box: one per kind found, in the rows' order
    val kinds =
        remember(ordered, lines) {
            ordered
                .filter { it != SearchDoor.BEST }
                .groupBy { it.kindKey() }
                .map { (key, doors) -> SearchKind(key, doors.first().kindName(), doors.sumOf { lines[it].orEmpty().size }) }
        }
    androidx.compose.runtime.LaunchedEffect(kinds) { onKinds(kinds) }
    androidx.compose.runtime.DisposableEffect(Unit) { onDispose { onKinds(emptyList()) } }
    val shown = if (kind == null) ordered else ordered.filter { it.kindKey() == kind }.ifEmpty { ordered }
    val empty =
        SearchDoor.entries.filter {
            lines[it].orEmpty().isEmpty() && it.emptyName != null && (!kids || it.forKids)
        }
    var seeAll by remember { mutableStateOf<SearchDoor?>(null) }
    var asking by remember { mutableStateOf<SearchMusicAsk?>(null) }
    // Holding OK (or a long press) on a song opens its More menu (Ben also gets "Delete and find again" there)
    var songMenu by remember { mutableStateOf<BaseItem?>(null) }
    // Only songs: everything else keeps its usual press, even when OK is held
    val more: (ResultLine) -> (() -> Unit)? = { line ->
        if (line is ResultLine.Item && line.item.type == BaseItemKind.AUDIO) ({ songMenu = line.item }) else null
    }
    songMenu?.let { song ->
        com.github.damontecres.wholphin.ui.music.SongMenu(
            song = song,
            liked = song.data.userData?.isFavorite == true,
            onDismiss = { songMenu = null },
        )
    }
    val open: (ResultLine) -> Unit = { line ->
        // The ask panel opens over the results, so there's no page to come Back from
        if (!(line is ResultLine.Ask && line.entry is AskEntry.Title)) onOpened(line.key)
        when (line) {
            is ResultLine.Item -> {
                onClickItem(line.item)
            }

            is ResultLine.Game -> {
                onClickGame(line.game)
            }

            is ResultLine.Book -> {
                onClickBook(line.book)
            }

            is ResultLine.Ask -> {
                when (val e = line.entry) {
                    is AskEntry.Title -> {
                        askUsed = true
                        askItem = e.item
                    }

                    is AskEntry.Music -> {
                        asking = e.item
                    }

                    is AskEntry.Read -> {
                        requestsLook.open(e.item)
                    }
                }
            }
        }
    }
    if (askUsed) {
        AskInPlace(
            item = askItem,
            onDismiss = { askItem = null },
            // More info: the full page, with Back landing on this cover again
            onInfo = {
                onOpened("a-${it.type.name}-${it.id}")
                onClickAsk(it)
            },
            onAsked = { askedHere = it },
        )
    }
    asking?.let { a ->
        MusicAskDialog(
            item = a,
            onAsk = { kind ->
                onAskMusic(a, kind)
                asking = null
            },
            onDismiss = { asking = null },
        )
    }

    val openAll = seeAll
    if (openAll != null) {
        BackHandler { seeAll = null }
        SeeAllList(openAll, lines[openAll].orEmpty(), onClick = open, onLongClick = more, modifier = modifier)
        return
    }

    val firstDoor = shown.firstOrNull()
    // Steady Search: Back from a title scrolls to its row first, so the card is there to land on (rows further down
    // weren't drawn yet, so the remote used to end up back on the letters)
    val listState =
        androidx.compose.foundation.lazy
            .rememberLazyListState()
    val restoreRow = if (restoreKey == null) -1 else shown.indexOfFirst { d -> lines[d].orEmpty().any { it.key == restoreKey } }
    val headers =
        listOf(
            meant != null,
            plainWords != null,
            askOnly && kind == null,
        ).count { it }
    androidx.compose.runtime.LaunchedEffect(restoreRow) {
        if (restoreRow > 0) listState.scrollToItem(headers + restoreRow)
    }
    LazyColumn(
        state = listState,
        verticalArrangement = Arrangement.spacedBy(if (isTv) 18.dp else 16.dp),
        contentPadding = PaddingValues(top = 8.dp, bottom = 40.dp),
        modifier = modifier.fillMaxSize(),
    ) {
        // Approved: a typo still finds things, and says what it found
        if (meant != null && GlowfinTheme.calm) {
            // Calm Q6 (Ben 2026-12-02): grey words with the suggestion as a pill you can press
            item(key = "didyoumean") {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.padding(start = edge(isTv), end = 16.dp),
                ) {
                    Text("Did you mean", color = BenflixColors.Soft, fontSize = BenflixType.small)
                    LinePill(
                        text =
                            androidx.compose.ui.text
                                .AnnotatedString(meant),
                        onClick = { onDidYouMean(meant) },
                    )
                }
            }
        } else if (meant != null) {
            item(key = "didyoumean") {
                Text(
                    text = "Did you mean $meant?",
                    color = BenflixColors.Soft,
                    fontSize = BenflixType.body,
                    fontWeight = FontWeight.Medium,
                    modifier = Modifier.padding(start = edge(isTv)),
                )
            }
        }
        // Benflix "Search in plain words": what Benflix understood from the words
        if (plainWords != null) {
            item(key = "plainwords") {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.padding(start = edge(isTv), end = 16.dp),
                ) {
                    Text(
                        "SEARCHING BY IDEA",
                        color = BenflixColors.Tray,
                        fontSize = BenflixType.tag,
                        fontWeight = FontWeight.Medium,
                        letterSpacing = 1.sp,
                        modifier =
                            Modifier
                                .background(BenflixColors.Text, BenflixShapes.Small)
                                .padding(horizontal = 6.dp, vertical = 2.dp),
                    )
                    Text(
                        text = plainWords,
                        color = BenflixColors.Soft,
                        fontSize = BenflixType.body,
                        fontWeight = FontWeight.Medium,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
        }
        // Glowfin new look: nothing on Glowfin, so Ask for it comes first, and says so
        if (askOnly && kind == null) {
            item(key = "askfirst") {
                Text(
                    // Calm Q6: shorter and grey
                    text =
                        if (GlowfinTheme.calm) {
                            "Nothing on Glowfin called \"${query.trim()}\" yet"
                        } else {
                            "Nothing on Glowfin called \"${query.trim()}\", so Ask for it comes first"
                        },
                    color = if (GlowfinTheme.calm) BenflixColors.Muted else BenflixColors.Soft,
                    fontSize = BenflixType.small,
                    fontWeight = if (GlowfinTheme.calm) FontWeight.Normal else FontWeight.SemiBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.padding(start = edge(isTv), end = 16.dp),
                )
            }
        }
        items(shown, key = { it.name }) { door ->
            SearchRow(
                door = door,
                lines = lines[door].orEmpty(),
                isTv = isTv,
                onOpen = open,
                onMore = more,
                onSeeAll = { seeAll = door },
                firstFocus = if (door == firstDoor) focusRequester else null,
                onFocusLine = { onFocusResult(focusOf(it)) },
                restoreKey = restoreKey,
                onRestored = onRestored,
            )
        }
        // Rows with nothing take one small line instead of a whole row, under what was found (full check 4C: it used to come first)
        if (!askOnly && kind == null && empty.isNotEmpty() && shown.isNotEmpty()) {
            item(key = "nothing") {
                Text(
                    // Calm Q4: a soft grey sentence
                    text =
                        if (GlowfinTheme.calm) {
                            "Nothing in " + empty.map { it.emptyName.orEmpty() }.joinToSentence() + "."
                        } else {
                            "Nothing in " + empty.joinToString(" · ") { it.emptyName.orEmpty() }
                        },
                    color = BenflixColors.Muted,
                    fontSize = BenflixType.small,
                    fontWeight = if (GlowfinTheme.calm) FontWeight.Normal else FontWeight.SemiBold,
                    modifier = Modifier.padding(start = edge(isTv), end = 16.dp),
                )
            }
        }
    }
}

/**
 * Find it or ask for it (Ben 2026-12-12): the TV's Search before you type shows one row of what's popular on Glowfin,
 * so there's something to pick without typing. Covers only, like every other row.
 */
@Composable
internal fun SearchPopularRow(
    titles: List<BaseItem>,
    onClick: (BaseItem) -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp), modifier = modifier) {
        Text(
            text = "Popular on Glowfin",
            color = BenflixColors.Text,
            fontSize = BenflixType.rowName,
            fontWeight = FontWeight.SemiBold,
            maxLines = 1,
            modifier = Modifier.padding(start = edge(true), end = 16.dp),
        )
        CoverRowMotion(edge(true)) {
            LazyRow(
                horizontalArrangement = Arrangement.spacedBy(14.dp),
                contentPadding = PaddingValues(start = edge(true), end = 16.dp, top = 4.dp, bottom = 4.dp),
            ) {
                items(titles, key = { "p-${it.id}" }) { title ->
                    ResultPosterCard(
                        line = ResultLine.Item(title),
                        isTv = true,
                        onClick = { onClick(title) },
                        modifier = Modifier.playButtonPlays(title),
                    )
                }
            }
        }
    }
}

/**
 * Easier to use 10 (Ben 2026-12-26): a phone's Search opens with the same Popular titles as the TV, as a wall of
 * covers under your recent searches, so you can tap one without typing.
 */
@Composable
internal fun SearchPopularWall(
    titles: List<BaseItem>,
    onClick: (BaseItem) -> Unit,
    modifier: Modifier = Modifier,
) {
    val side = edge(false)
    BoxWithConstraints(modifier) {
        val across = ((maxWidth - side * 2 + WALL_GAP) / (WALL_COVER + WALL_GAP)).toInt().coerceAtLeast(3)
        val cover = (maxWidth - side * 2 - WALL_GAP * (across - 1)) / across
        LazyColumn(
            verticalArrangement = Arrangement.spacedBy(WALL_GAP),
            contentPadding = PaddingValues(start = side, end = side, top = 8.dp, bottom = 24.dp),
            modifier = Modifier.fillMaxSize(),
        ) {
            item(key = "name") {
                Text(
                    text = "Popular on Glowfin",
                    color = BenflixColors.Text,
                    fontSize = BenflixType.rowName,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                )
            }
            itemsIndexed(titles.chunked(across), key = { row, _ -> "popular-$row" }) { _, line ->
                Row(horizontalArrangement = Arrangement.spacedBy(WALL_GAP)) {
                    line.forEach { title ->
                        ResultPosterCard(
                            line = ResultLine.Item(title),
                            isTv = false,
                            onClick = { onClick(title) },
                            coverWidth = cover,
                        )
                    }
                }
            }
        }
    }
}

private val WALL_COVER = 100.dp
private val WALL_GAP = 10.dp

/** "Music, Books and Games" */
private fun List<String>.joinToSentence(): String = if (size <= 1) joinToString("") else dropLast(1).joinToString(", ") + " and " + last()

/**
 * Space before the rows start: TV sits beside the side menu, phones keep a normal gutter.
 * Finish F3: on TV the rows start on the same left line as the search box above them (they sat 12 to its left).
 */
private fun edge(isTv: Boolean) = if (isTv) BenflixSpace.tvEdge else 16.dp

/**
 * One row, like a Home row: the kind's colour line, name and count, then its cards side by side. TV shows up to
 * [ROW_MAX] cards with a See all card at the end when there are more; phones put See all beside the name.
 */
@Composable
private fun SearchRow(
    door: SearchDoor,
    lines: List<ResultLine>,
    isTv: Boolean,
    onOpen: (ResultLine) -> Unit,
    onMore: (ResultLine) -> (() -> Unit)?,
    onSeeAll: () -> Unit,
    firstFocus: FocusRequester? = null,
    onFocusLine: (ResultLine) -> Unit = {},
    restoreKey: String? = null,
    onRestored: () -> Unit = {},
) {
    val few = remember(lines) { lines.take(ROW_MAX) }
    val rowState =
        androidx.compose.foundation.lazy
            .rememberLazyListState()
    // Back from a title: land on the same card again (it waits a moment for the row to be drawn)
    val restore = remember { FocusRequester() }
    val restoreHere = restoreKey != null && few.any { it.key == restoreKey }
    // Rows started part way across (Ben 2026-12-15): when cards join in FRONT of a row (things to ask for mixed into
    // Best matches, a closer name while typing), the list held on to the card it was showing and slid along with it.
    // A row you haven't moved along yourself goes back to its start whenever its first card changes.
    val moved = remember { booleanArrayOf(false) }
    androidx.compose.runtime.LaunchedEffect(rowState) {
        androidx.compose.runtime
            .snapshotFlow { rowState.isScrollInProgress }
            .collect { if (it) moved[0] = true }
    }
    val firstKey = few.firstOrNull()?.key
    val firstWas = remember { arrayOf(firstKey) }
    if (firstWas[0] != firstKey) {
        firstWas[0] = firstKey
        if (!moved[0] && !restoreHere) rowState.requestScrollToItem(0)
    }
    androidx.compose.runtime.LaunchedEffect(restoreHere) {
        if (!restoreHere) return@LaunchedEffect
        // Steady Search: a card further along the row is scrolled to first, so it's there to land on
        val at = few.indexOfFirst { it.key == restoreKey }
        if (at > 0) rowState.scrollToItem(at)
        repeat(RESTORE_TRIES) {
            kotlinx.coroutines.delay(RESTORE_WAIT_MS)
            if (restore.tryRequestFocus()) {
                onRestored()
                return@LaunchedEffect
            }
        }
    }
    val more = lines.size > ROW_MAX
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        // Calm Q4 (Ben 2026-12-02): a plain white row name and a grey count, no coloured line
        val calm = GlowfinTheme.calm
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            modifier = Modifier.padding(start = edge(isTv), end = 16.dp),
        ) {
            if (!calm) {
                Box(
                    Modifier
                        .size(width = 4.dp, height = 16.dp)
                        .background(door.color, BenflixShapes.Small),
                )
            }
            Text(
                // Steady Search: the Requests search says which rows are already on Glowfin
                text = if (LocalRequestsSearch.current.on && door.isOwned) "On Glowfin: ${door.rowName}" else door.rowName,
                color = if (door.color == ASK_YELLOW && !calm) ASK_YELLOW_TEXT else BenflixColors.Text,
                // Finish: a row name here is the same size and weight as a row name on Home
                fontSize = if (calm && isTv) BenflixType.rowName else BenflixType.body,
                fontWeight = if (calm) FontWeight.SemiBold else FontWeight.ExtraBold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f, fill = false),
            )
            Text(
                "${lines.size}",
                color = BenflixColors.Muted,
                fontSize = BenflixType.small,
                fontWeight = if (calm) FontWeight.Normal else FontWeight.Bold,
            )
            if (!isTv && more) {
                Spacer(Modifier.weight(1f))
                SeeAllChip(onClick = onSeeAll)
            }
        }
        CoverRowMotion(edge(isTv)) {
            LazyRow(
                state = rowState,
                horizontalArrangement = Arrangement.spacedBy(if (isTv) 14.dp else 10.dp),
                contentPadding = PaddingValues(start = edge(isTv), end = 16.dp, top = 4.dp, bottom = 4.dp),
            ) {
                itemsIndexed(few, key = { _, l -> l.key }) { index, line ->
                    ResultPosterCard(
                        line = line,
                        isTv = isTv,
                        onClick = { onOpen(line) },
                        onLongClick = onMore(line),
                        modifier =
                            Modifier
                                .then(if (index == 0 && firstFocus != null) Modifier.focusRequester(firstFocus) else Modifier)
                                .then(if (line.key == restoreKey) Modifier.focusRequester(restore) else Modifier)
                                // The remote's Play button starts a movie or show straight from Search too (it did
                                // nothing here before)
                                .playButtonPlays((line as? ResultLine.Item)?.item)
                                .onFocusChanged { if (it.isFocused) onFocusLine(line) },
                    )
                }
                if (isTv && more) {
                    item(key = "seeall") {
                        SeeAllCard(height = cardSize(few.last(), isTv).second, count = lines.size, onClick = onSeeAll)
                    }
                }
            }
        }
    }
}

/**
 * Steady Search (Ben 2026-12-09): a row shows everything it found and scrolls to the end. It used to stop at 10 with
 * the rest behind a See all card, which hid titles (and Back from one of those couldn't find its card again).
 */
private const val ROW_MAX = Int.MAX_VALUE

/** Most titles in the Best matches row */
private const val BEST_MAX = 20

/** Most titles in the Not on Glowfin yet row */
private const val TOP_MAX = 8
private const val RESTORE_TRIES = 25
private const val RESTORE_WAIT_MS = 80L

/** What the top of the page says about one result */
private fun focusOf(line: ResultLine): SearchFocus =
    when (line) {
        is ResultLine.Item -> {
            SearchFocus(key = line.key, item = line.item, name = line.item.name.orEmpty(), facts = subLine(line))
        }

        is ResultLine.Game -> {
            SearchFocus(key = line.key, name = line.game.title, facts = subLine(line))
        }

        is ResultLine.Book -> {
            SearchFocus(key = line.key, name = line.book.name, facts = subLine(line))
        }

        is ResultLine.Ask -> {
            when (val e = line.entry) {
                is AskEntry.Title -> {
                    SearchFocus(
                        key = line.key,
                        name = e.item.title.orEmpty(),
                        facts = subLine(line),
                        story = e.item.overview,
                        artUrl = e.item.backDropUrl,
                        logoUrl = e.item.logoUrl,
                        ask = true,
                        asked =
                            e.item.availability == SeerrAvailability.PENDING ||
                                e.item.availability == SeerrAvailability.PROCESSING ||
                                e.item.availability == SeerrAvailability.PARTIALLY_AVAILABLE,
                    )
                }

                is AskEntry.Music -> {
                    SearchFocus(key = line.key, name = e.item.title, facts = subLine(line), ask = true, asked = e.item.asked != null)
                }

                is AskEntry.Read -> {
                    SearchFocus(
                        key = line.key,
                        name = e.item.title,
                        facts = subLine(line),
                        ask = e.item.have == null,
                        asked = e.item.asked != null,
                    )
                }
            }
        }
    }

/**
 * Steady Search: the word on a cover in the Requests search ("On Glowfin", "Ask", "Asked"); null everywhere else,
 * and for people, channels and games
 */
@Composable
private fun requestsWordFor(line: ResultLine): String? {
    if (!LocalRequestsSearch.current.on) return null
    return when (line) {
        is ResultLine.Item -> {
            val t = line.item.type
            val owned =
                t != BaseItemKind.PERSON && t != BaseItemKind.TV_CHANNEL && t != BaseItemKind.LIVE_TV_PROGRAM &&
                    t != BaseItemKind.TV_PROGRAM
            if (owned) "On Glowfin" else null
        }

        is ResultLine.Book -> {
            "On Glowfin"
        }

        is ResultLine.Game -> {
            null
        }

        is ResultLine.Ask -> {
            when (val e = line.entry) {
                is AskEntry.Title -> {
                    val a = e.item.availability
                    val asked =
                        a == SeerrAvailability.PENDING || a == SeerrAvailability.PROCESSING || a == SeerrAvailability.PARTIALLY_AVAILABLE
                    if (asked) "Asked" else "Ask"
                }

                is AskEntry.Music -> {
                    if (e.item.asked != null) "Asked" else "Ask"
                }

                is AskEntry.Read -> {
                    when {
                        e.item.have != null -> "On Glowfin"
                        e.item.asked != null -> "Asked"
                        else -> "Ask"
                    }
                }
            }
        }
    }
}

/** The word for "you can ask for this" */
private val ASK_LABEL = RqLabel("Ask", ASK_YELLOW)

/** The label on a cover that isn't on Glowfin: Ask, or where its ask has got to (null for everything else) */
private fun askLabelFor(
    line: ResultLine,
    cantFind: Set<String>,
): RqLabel? {
    if (line !is ResultLine.Ask) return null
    return when (val e = line.entry) {
        is AskEntry.Title -> {
            e.item.rqLabel(cantFind = e.item.requestKey() in cantFind)
                ?: if (e.item.availability == SeerrAvailability.PARTIALLY_AVAILABLE) RqLabels.someHere else ASK_LABEL
        }

        is AskEntry.Music -> {
            if (e.item.asked != null) RqLabels.asked else ASK_LABEL
        }

        is AskEntry.Read -> {
            when {
                e.item.have != null -> RqLabel("On Glowfin", Color.White)
                e.item.asked != null -> RqLabels.asked
                else -> ASK_LABEL
            }
        }
    }
}

/** Best matches: box sets after single titles, then the closest names */
private fun bestRank(
    line: ResultLine,
    query: String,
): Int =
    when (line) {
        is ResultLine.Item -> (if (line.item.type == BaseItemKind.BOX_SET) 10 else 0) + closeness(line.item.title.orEmpty(), query)
        is ResultLine.Ask -> closeness(line.entry.title, query)
        else -> 0
    }

/** Best matches: the year a title came out (unknown years go last) */
private fun bestYear(line: ResultLine): Int =
    when (line) {
        is ResultLine.Item -> line.item.data.productionYear ?: Int.MAX_VALUE
        is ResultLine.Ask -> ((line.entry as? AskEntry.Title)?.item?.releaseDate?.year) ?: Int.MAX_VALUE
        else -> Int.MAX_VALUE
    }

/** The shape a card's picture takes */
private enum class CardShape { POSTER, SQUARE, ROUND }

private fun shapeOf(line: ResultLine): CardShape =
    when (line) {
        is ResultLine.Item -> {
            when {
                line.item.type == BaseItemKind.PERSON -> CardShape.ROUND
                line.item.type in MUSIC_KINDS || line.item.type == BaseItemKind.TV_CHANNEL -> CardShape.SQUARE
                else -> CardShape.POSTER
            }
        }

        is ResultLine.Ask -> {
            if (line.entry is AskEntry.Music) CardShape.SQUARE else CardShape.POSTER
        }

        is ResultLine.Game, is ResultLine.Book -> {
            CardShape.POSTER
        }
    }

/** A card picture's width and height: posters tall, music and channels square, people round */
private fun cardSize(
    line: ResultLine,
    isTv: Boolean,
): Pair<androidx.compose.ui.unit.Dp, androidx.compose.ui.unit.Dp> =
    when (shapeOf(line)) {
        // Finish F4: covers are the same 120 wide on TV as on Home and every other row
        CardShape.POSTER -> if (isTv) 120.dp to 180.dp else 100.dp to 150.dp

        CardShape.SQUARE -> if (isTv) 128.dp to 128.dp else 112.dp to 112.dp

        CardShape.ROUND -> if (isTv) 104.dp to 104.dp else 84.dp to 84.dp
    }

/** The name, picture and "Asked" mark for one result */
private data class CardLook(
    val name: String,
    val url: String?,
    val asked: Boolean,
)

@Composable
private fun rememberCardLook(
    line: ResultLine,
    heightPx: Int,
): CardLook {
    val imageUrlService = LocalImageUrlService.current
    return remember(line.key, heightPx) {
        when (line) {
            is ResultLine.Item -> {
                CardLook(
                    name = line.item.name.orEmpty(),
                    url =
                        if (line.item.type in MUSIC_KINDS) {
                            imageUrlService.musicCover(line.item, heightPx)
                        } else {
                            imageUrlService.getItemImageUrl(
                                line.item,
                                ImageType.PRIMARY,
                                fillHeight = heightPx,
                                useSeriesForPrimary = true,
                            )
                        },
                    asked = false,
                )
            }

            is ResultLine.Game -> {
                CardLook(line.game.title, null, false)
            }

            is ResultLine.Book -> {
                CardLook(line.book.name, line.book.cover, false)
            }

            is ResultLine.Ask -> {
                when (val e = line.entry) {
                    is AskEntry.Title -> {
                        CardLook(
                            name = e.item.title.orEmpty(),
                            url = e.item.posterUrl,
                            asked =
                                e.item.availability == SeerrAvailability.PENDING ||
                                    e.item.availability == SeerrAvailability.PROCESSING ||
                                    e.item.availability == SeerrAvailability.PARTIALLY_AVAILABLE,
                        )
                    }

                    is AskEntry.Music -> {
                        CardLook(e.item.title, e.item.cover, e.item.asked != null)
                    }

                    is AskEntry.Read -> {
                        CardLook(e.item.title, e.item.cover, e.item.asked != null)
                    }
                }
            }
        }
    }
}

/** One card in a row: the picture in its kind's shape, then the name and a small line under it */
@Composable
private fun ResultPosterCard(
    line: ResultLine,
    isTv: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    onLongClick: (() -> Unit)? = null,
    /** A cover in the Popular wall is as wide as its column and has no name under it; a row's covers keep their own size */
    coverWidth: Dp? = null,
) {
    val (w, h) = if (coverWidth != null) coverWidth to coverWidth * 1.5f else cardSize(line, isTv)
    val shape = if (shapeOf(line) == CardShape.ROUND) BenflixShapes.Pill else BenflixShapes.Card
    val px = with(LocalDensity.current) { h.roundToPx() }
    val look = rememberCardLook(line, px)
    Column(verticalArrangement = Arrangement.spacedBy(4.dp), modifier = Modifier.width(w)) {
        Surface(
            onClick = onClick,
            onLongClick = onLongClick,
            shape = ClickableSurfaceDefaults.shape(shape),
            colors =
                ClickableSurfaceDefaults.colors(
                    containerColor = BenflixColors.Raised,
                    contentColor = BenflixColors.Text,
                    focusedContainerColor = BenflixColors.Raised,
                    focusedContentColor = BenflixColors.Text,
                ),
            border = coverBorder(shape),
            // Smooth on weak TVs: no grow animation, just the focus ring
            scale = coverScale(),
            modifier = modifier.coverLift(shape).size(width = w, height = h),
        ) {
            Box(contentAlignment = Alignment.Center, modifier = Modifier.fillMaxSize()) {
                if (line is ResultLine.Game) {
                    GamePicture(line.game)
                } else if (look.url != null) {
                    AsyncImage(
                        model = look.url,
                        contentDescription = look.name,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxSize(),
                    )
                } else {
                    Text(
                        text = look.name,
                        color = BenflixColors.Soft,
                        fontSize = BenflixType.small,
                        fontWeight = FontWeight.Medium,
                        maxLines = 3,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.padding(8.dp),
                    )
                }
                // Find it or ask for it (Ben 2026-12-12): anything that isn't on Glowfin carries the same word labels as
                // Requests (Ask, Asked, Coming, Out Dec 18), top left, in Search too
                // Bug batch 1 (N7): a title Ben couldn't find says so here too, not "Ask"
                val cantFindKeys by com.github.damontecres.wholphin.services.CantFindBlocked.keys
                    .collectAsState()
                val askLabel = askLabelFor(line, cantFindKeys)
                val requestsWord = if (askLabel == null) requestsWordFor(line) else null
                // Covers that share a name say which is which, bottom left (2011 · US)
                ((line as? ResultLine.Ask)?.entry as? AskEntry.Title)?.item?.which?.let { which ->
                    RqCoverLabel(RqLabel(which, Color.White), Modifier.align(Alignment.BottomStart).padding(5.dp))
                }
                if (askLabel != null) {
                    RqCoverLabel(askLabel, Modifier.align(Alignment.TopStart).padding(5.dp))
                } else if (requestsWord != null) {
                    // Requests covers use words, never dots (Ben 2026-12-08)
                    Text(
                        text = requestsWord,
                        color = BenflixColors.Tray,
                        fontSize = BenflixType.tag,
                        fontWeight = FontWeight.Medium,
                        modifier =
                            Modifier
                                .align(Alignment.TopEnd)
                                .padding(5.dp)
                                .background(if (requestsWord == "Ask") ASK_YELLOW else BenflixColors.Text, BenflixShapes.Pill)
                                .padding(horizontal = 7.dp, vertical = 1.dp),
                    )
                }
            }
        }
        // Calm Q4: people keep their round photos with their names under in grey (TV too)
        if (isTv && GlowfinTheme.calm && shapeOf(line) == CardShape.ROUND) {
            Text(
                text = look.name,
                color = BenflixColors.Soft,
                fontSize = BenflixType.small,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
                textAlign = androidx.compose.ui.text.style.TextAlign.Center,
                modifier = Modifier.fillMaxWidth(),
            )
        }
        // Glowfin new look (Ben: "just cover art"): on TV the top of the page names the card you're on
        if (!isTv && coverWidth == null) {
            Text(
                text = look.name,
                color = BenflixColors.Text,
                fontSize = BenflixType.small,
                fontWeight = if (GlowfinTheme.calm) FontWeight.Medium else FontWeight.Bold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            val sub = subLine(line)
            if (sub.isNotBlank()) {
                Text(
                    text = sub,
                    color = BenflixColors.Muted,
                    fontSize = BenflixType.tag,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }
}

/** TV: the last card in a long row opens the whole list */
@Composable
private fun SeeAllCard(
    height: androidx.compose.ui.unit.Dp,
    count: Int,
    onClick: () -> Unit,
) {
    val calm = GlowfinTheme.calm
    val shape = BenflixShapes.Card
    Surface(
        onClick = onClick,
        shape = ClickableSurfaceDefaults.shape(shape),
        colors =
            ClickableSurfaceDefaults.colors(
                containerColor = if (calm) BenflixColors.Raised else BenflixColors.Panel,
                contentColor = BenflixColors.Text,
                focusedContainerColor = BenflixColors.FocusFill,
                focusedContentColor = BenflixColors.OnFocusFill,
            ),
        border = doorFocusBorder(shape),
        scale = coverScale(),
        modifier = Modifier.size(width = if (rememberIsTv()) 120.dp else 104.dp, height = height),
    ) {
        if (calm) {
            // Calm Q4: a quiet dark card, "See all" with the count under it
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(2.dp, Alignment.CenterVertically),
                modifier = Modifier.fillMaxSize(),
            ) {
                Text("See all", fontSize = BenflixType.small, fontWeight = FontWeight.Medium)
                Text("$count", fontSize = BenflixType.tag, color = androidx.compose.ui.graphics.Color.Unspecified)
            }
            return@Surface
        }
        Box(contentAlignment = Alignment.Center, modifier = Modifier.fillMaxSize()) {
            Text("See all ›", fontSize = BenflixType.small, fontWeight = FontWeight.Medium)
        }
    }
}

/** Glowfin: anime = it lives in a folder or library with "anime" in its name, or has the Anime genre */
private fun BaseItem.isAnimeTitle(): Boolean =
    data.path?.contains("anime", ignoreCase = true) == true ||
        data.genres.orEmpty().any { it.equals("anime", ignoreCase = true) }

/** One line in a door: something on Benflix, a game, or something to ask for */
private sealed interface ResultLine {
    val key: String

    data class Item(
        val item: BaseItem,
    ) : ResultLine {
        override val key get() = "i-${item.id}"
    }

    data class Game(
        val game: SearchGame,
    ) : ResultLine {
        override val key get() = "g-${game.key}"
    }

    data class Book(
        val book: BookTile,
    ) : ResultLine {
        override val key get() = "b-${book.id}"
    }

    data class Ask(
        val entry: AskEntry,
    ) : ResultLine {
        override val key get() = entry.key
    }
}

/** The small words under a name: "Movie · 2014", "Song · Ariana Grande", "NES" */
private fun subLine(line: ResultLine): String =
    when (line) {
        is ResultLine.Item -> {
            val item = line.item
            if (item.type in MUSIC_KINDS) {
                listOfNotNull(kindOf(item.type), musicCardLine(item)).joinToString(" · ")
            } else {
                listOf(kindOf(item.type), yearText(item).orEmpty()).filter { it.isNotBlank() }.joinToString(" · ")
            }
        }

        is ResultLine.Game -> {
            line.game.kind
        }

        is ResultLine.Book -> {
            val b = line.book
            listOf(
                when (b.kind) {
                    "audiobook" -> "Audiobook"
                    "manga" -> "Manga"
                    else -> "Book"
                },
                b.author,
            ).filter { it.isNotBlank() }.joinToString(" · ")
        }

        is ResultLine.Ask -> {
            when (val e = line.entry) {
                is AskEntry.Title -> {
                    listOfNotNull(
                        if (e.item.type == SeerrItemType.TV) "Show" else "Movie",
                        e.item.releaseDate
                            ?.year
                            ?.toString(),
                    ).joinToString(" · ")
                }

                is AskEntry.Music -> {
                    (if (e.item.kind == "album") "Album" else "Song") + " · " + e.item.artist
                }

                is AskEntry.Read -> {
                    listOfNotNull(
                        if (e.item.manga) "Manga" else "Book",
                        e.item.author.takeIf { it.isNotBlank() },
                        e.item.year?.toString(),
                        "On Glowfin".takeIf { _ -> e.item.have != null },
                    ).joinToString(" · ")
                }
            }
        }
    }

/** One line: the picture (a poster, or a square cover for music) with the name and year beside it */
@Composable
private fun ResultLineCard(
    line: ResultLine,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    onLongClick: (() -> Unit)? = null,
) {
    val shape = BenflixShapes.Card
    val imageUrlService = LocalImageUrlService.current
    val density = LocalDensity.current
    val square =
        when (line) {
            is ResultLine.Item -> line.item.type in MUSIC_KINDS || line.item.type == BaseItemKind.TV_CHANNEL
            is ResultLine.Ask -> line.entry is AskEntry.Music
            is ResultLine.Game, is ResultLine.Book -> false
        }
    // Redesign 2: bigger pictures, each in its kind's shape (posters and book covers tall, music and channels square)
    val picWidth = if (square) 64.dp else 46.dp
    val picHeight = if (square) 64.dp else 69.dp
    val px = with(density) { picHeight.roundToPx() }
    val name: String
    val url: String?
    var asked = false
    when (line) {
        is ResultLine.Item -> {
            name = line.item.name.orEmpty()
            url =
                remember(line.item.id) {
                    if (line.item.type in MUSIC_KINDS) {
                        imageUrlService.musicCover(line.item, px)
                    } else {
                        imageUrlService.getItemImageUrl(line.item, ImageType.PRIMARY, fillHeight = px, useSeriesForPrimary = true)
                    }
                }
        }

        is ResultLine.Game -> {
            name = line.game.title
            url = null
        }

        is ResultLine.Book -> {
            name = line.book.name
            url = line.book.cover
        }

        is ResultLine.Ask -> {
            when (val e = line.entry) {
                is AskEntry.Title -> {
                    name = e.item.title.orEmpty()
                    url = e.item.posterUrl
                    asked = e.item.availability == SeerrAvailability.PENDING ||
                        e.item.availability == SeerrAvailability.PROCESSING ||
                        e.item.availability == SeerrAvailability.PARTIALLY_AVAILABLE
                }

                is AskEntry.Music -> {
                    name = e.item.title
                    url = e.item.cover
                    asked = e.item.asked != null
                }

                is AskEntry.Read -> {
                    name = e.item.title
                    url = e.item.cover
                    asked = e.item.asked != null
                }
            }
        }
    }
    Surface(
        onClick = onClick,
        onLongClick = onLongClick,
        shape = ClickableSurfaceDefaults.shape(shape),
        colors =
            ClickableSurfaceDefaults.colors(
                containerColor = Color.Transparent,
                contentColor = BenflixColors.Text,
                focusedContainerColor = BenflixColors.Raised,
                focusedContentColor = BenflixColors.Text,
            ),
        border = doorFocusBorder(shape),
        scale = ClickableSurfaceDefaults.scale(focusedScale = 1f),
        modifier = modifier.fillMaxWidth(),
    ) {
        Row(
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.padding(5.dp),
        ) {
            Box(
                contentAlignment = Alignment.Center,
                modifier =
                    Modifier
                        .size(width = picWidth, height = picHeight)
                        .clip(BenflixShapes.Small)
                        .background(BenflixColors.Raised),
            ) {
                if (line is ResultLine.Game) {
                    GamePicture(line.game)
                } else if (url != null) {
                    AsyncImage(
                        model = url,
                        contentDescription = null,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxSize(),
                    )
                }
            }
            Column(verticalArrangement = Arrangement.spacedBy(2.dp), modifier = Modifier.weight(1f)) {
                Text(
                    text = name,
                    color = BenflixColors.Text,
                    fontSize = BenflixType.small,
                    fontWeight = FontWeight.Medium,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
                val sub = subLine(line)
                if (sub.isNotBlank()) {
                    Text(
                        text = sub,
                        color = BenflixColors.Muted,
                        fontSize = BenflixType.tag,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                if (asked) {
                    Text(
                        text = "Asked",
                        color = BenflixColors.Tray,
                        fontSize = BenflixType.tag,
                        fontWeight = FontWeight.Medium,
                        modifier =
                            Modifier
                                .background(BenflixColors.Text, BenflixShapes.Small)
                                .padding(horizontal = 5.dp, vertical = 1.dp),
                    )
                }
            }
        }
    }
}

/** A game's box art (Tower's needs a token), or its colour square */
@Composable
private fun GamePicture(game: SearchGame) {
    val context = androidx.compose.ui.platform.LocalContext.current
    if (game.coverUrl != null) {
        AsyncImage(
            model =
                remember(game.coverUrl) {
                    ImageRequest
                        .Builder(context)
                        .data(game.coverUrl)
                        .apply {
                            game.token?.let { httpHeaders(NetworkHeaders.Builder().set("X-Benflix-Token", it).build()) }
                        }.build()
                },
            contentDescription = game.title,
            contentScale = ContentScale.Crop,
            modifier = Modifier.fillMaxSize(),
        )
    } else if (game.colors.isNotEmpty()) {
        com.github.damontecres.wholphin.ui.games
            .GameIconSquare(game.colors, game.icon, size = 26.dp)
    }
}

/** "See all" on phones: one door's whole list (Back returns to the doors) */
@Composable
private fun SeeAllList(
    door: SearchDoor,
    lines: List<ResultLine>,
    onClick: (ResultLine) -> Unit,
    modifier: Modifier = Modifier,
    onLongClick: (ResultLine) -> (() -> Unit)? = { null },
) {
    val first = remember { FocusRequester() }
    androidx.compose.runtime.LaunchedEffect(Unit) { first.tryRequestFocus() }
    Column(modifier = modifier.fillMaxSize().padding(horizontal = 16.dp)) {
        DoorHeading(door.rowName, door.color, lines.size)
        LazyColumn(
            verticalArrangement = Arrangement.spacedBy(6.dp),
            contentPadding = PaddingValues(top = 10.dp, bottom = 40.dp),
        ) {
            itemsIndexed(lines, key = { _, l -> l.key }) { index, line ->
                ResultLineCard(
                    line = line,
                    onClick = { onClick(line) },
                    onLongClick = onLongClick(line),
                    modifier = if (index == 0) Modifier.focusRequester(first) else Modifier,
                )
            }
        }
    }
}

private fun kindOf(type: BaseItemKind): String =
    when (type) {
        BaseItemKind.MOVIE -> "Movie"
        BaseItemKind.BOX_SET -> "Collection"
        BaseItemKind.SERIES -> "Show"
        BaseItemKind.EPISODE -> "Episode"
        BaseItemKind.TV_CHANNEL -> "Live channel"
        BaseItemKind.LIVE_TV_PROGRAM, BaseItemKind.TV_PROGRAM -> "On live TV"
        BaseItemKind.PERSON -> "Person"
        BaseItemKind.AUDIO -> "Song"
        BaseItemKind.MUSIC_ALBUM -> "Album"
        BaseItemKind.MUSIC_ARTIST -> "Artist"
        BaseItemKind.PLAYLIST -> "Playlist"
        else -> ""
    }

@Composable
private fun DoorHeading(
    title: String,
    color: Color,
    count: Int,
) {
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        if (!GlowfinTheme.calm) {
            Box(
                Modifier
                    .size(width = 4.dp, height = 16.dp)
                    .background(if (count == 0) BenflixColors.Line else color, BenflixShapes.Small),
            )
        }
        Text(
            text = title,
            color = if (count == 0) BenflixColors.Muted else BenflixColors.Text,
            fontSize = BenflixType.body,
            fontWeight = FontWeight.Medium,
        )
        if (count > 0) Text("$count", color = BenflixColors.Muted, fontSize = BenflixType.small, fontWeight = FontWeight.Bold)
    }
}

/** Pressing a song or album in Ask for it: ask for just the song, or the whole album */
@Composable
private fun MusicAskDialog(
    item: SearchMusicAsk,
    onAsk: (kind: String) -> Unit,
    onDismiss: () -> Unit,
) {
    val first = remember { FocusRequester() }
    val context = androidx.compose.ui.platform.LocalContext.current
    val preview =
        remember {
            com.github.damontecres.wholphin.services
                .songPreview(context)
        }
    androidx.compose.runtime.DisposableEffect(Unit) { onDispose { preview.stop() } }
    // Benflix: the touch Dialog, so phone taps reach the buttons (a plain Dialog is its own window)
    com.github.damontecres.wholphin.ui.touch.Dialog(onDismissRequest = onDismiss) {
        Column(
            verticalArrangement = Arrangement.spacedBy(12.dp),
            modifier =
                Modifier
                    .widthIn(max = 360.dp)
                    .fillMaxWidth()
                    .background(BenflixColors.Tray, BenflixShapes.Panel)
                    .padding(20.dp),
        ) {
            Row(horizontalArrangement = Arrangement.spacedBy(14.dp), verticalAlignment = Alignment.CenterVertically) {
                CoverImage(url = item.cover, modifier = Modifier.size(72.dp))
                Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text(
                        "NOT ON GLOWFIN YET",
                        color = BenflixColors.Muted,
                        fontSize = BenflixType.tag,
                        fontWeight = FontWeight.Medium,
                        letterSpacing = 1.sp,
                    )
                    Text(
                        item.title,
                        color = BenflixColors.Text,
                        fontSize = BenflixType.body,
                        fontWeight = FontWeight.Medium,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Text(
                        item.artist,
                        color = BenflixColors.Soft,
                        fontSize = BenflixType.small,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    if (item.kind == "song" && item.albumTitle.isNotBlank() && plain(item.albumTitle) != plain(item.title)) {
                        Text(
                            "Album: ${item.albumTitle}",
                            color = BenflixColors.Muted,
                            fontSize = BenflixType.small,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
            }
            if (item.asked != null) {
                Text("Already asked for: ${item.asked}", color = BenflixColors.Soft, fontSize = BenflixType.small)
            }
            if (item.kind == "song" && item.id != 0L) {
                // Benflix: hear 30 seconds of the song before asking for it
                val previewState by preview.state.collectAsState()
                MusicButton(
                    label =
                        com.github.damontecres.wholphin.ui.discover
                            .previewLabel(previewState, item.id),
                    icon = if (previewState.songId == item.id) BenflixIcon.STOP else BenflixIcon.PLAY,
                    onClick = { preview.toggle(item.id) },
                    modifier = Modifier.fillMaxWidth(),
                )
            }
            if (item.kind == "song") {
                MusicButton(
                    label = "Ask for this song",
                    icon = null,
                    primary = true,
                    onClick = { onAsk("song") },
                    modifier = Modifier.fillMaxWidth().focusRequester(first),
                )
                if (item.albumId != 0L && item.albumTitle.isNotBlank() && plain(item.albumTitle) != plain(item.title)) {
                    MusicButton(
                        label = "Ask for the whole album",
                        icon = null,
                        onClick = { onAsk("album") },
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
            } else {
                MusicButton(
                    label = "Ask for this album",
                    icon = null,
                    primary = true,
                    onClick = { onAsk("album") },
                    modifier = Modifier.fillMaxWidth().focusRequester(first),
                )
            }
            MusicButton(label = "Cancel", icon = null, onClick = onDismiss, modifier = Modifier.fillMaxWidth())
        }
    }
    androidx.compose.runtime.LaunchedEffect(Unit) { first.tryRequestFocus() }
}

@Composable
private fun SeeAllChip(onClick: () -> Unit) {
    val shape = BenflixShapes.Pill
    Surface(
        onClick = onClick,
        shape = ClickableSurfaceDefaults.shape(shape),
        colors =
            ClickableSurfaceDefaults.colors(
                containerColor = BenflixColors.Raised,
                contentColor = BenflixColors.Text,
                focusedContainerColor = com.github.damontecres.wholphin.ui.theme.BenflixColors.FocusFill,
                focusedContentColor = com.github.damontecres.wholphin.ui.theme.BenflixColors.OnFocusFill,
            ),
        border = doorFocusBorder(shape),
        scale = ClickableSurfaceDefaults.scale(focusedScale = 1f),
    ) {
        Text(
            text = "See all ›",
            fontSize = BenflixType.small,
            fontWeight = FontWeight.Medium,
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 3.dp),
        )
    }
}
