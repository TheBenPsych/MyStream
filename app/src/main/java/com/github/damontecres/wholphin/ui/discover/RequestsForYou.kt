package com.github.damontecres.wholphin.ui.discover

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.border
import androidx.compose.foundation.focusGroup
import androidx.compose.foundation.gestures.LocalBringIntoViewSpec
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.LineBreak
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.tv.material3.ClickableSurfaceDefaults
import androidx.tv.material3.LocalContentColor
import androidx.tv.material3.LocalTextStyle
import androidx.tv.material3.Text
import coil3.compose.AsyncImage
import com.github.damontecres.wholphin.data.model.DiscoverItem
import com.github.damontecres.wholphin.data.model.RequestStatus
import com.github.damontecres.wholphin.data.model.SeerrAvailability
import com.github.damontecres.wholphin.data.model.SeerrItemType
import com.github.damontecres.wholphin.services.BookCard
import com.github.damontecres.wholphin.services.MusicBecause
import com.github.damontecres.wholphin.services.MusicSong
import com.github.damontecres.wholphin.ui.books.BOOK_RATIO
import com.github.damontecres.wholphin.ui.components.LoadingPage
import com.github.damontecres.wholphin.ui.detail.discover.AdultContentFlags
import com.github.damontecres.wholphin.ui.detail.discover.ExplicitFlags
import com.github.damontecres.wholphin.ui.detail.discover.isAdultAge
import com.github.damontecres.wholphin.ui.main.HOME_COVER_SIZE
import com.github.damontecres.wholphin.ui.main.HOME_PICTURE_WIDTH
import com.github.damontecres.wholphin.ui.main.HOME_SIZE
import com.github.damontecres.wholphin.ui.main.LIGHT_COVER
import com.github.damontecres.wholphin.ui.main.LightPicture
import com.github.damontecres.wholphin.ui.main.PICTURE_END
import com.github.damontecres.wholphin.ui.main.homeGrow
import com.github.damontecres.wholphin.ui.main.homeTopTall
import com.github.damontecres.wholphin.ui.music.MusicButton
import com.github.damontecres.wholphin.ui.showToast
import com.github.damontecres.wholphin.ui.theme.BenflixColors
import com.github.damontecres.wholphin.ui.theme.BenflixShapes
import com.github.damontecres.wholphin.ui.theme.BenflixSpace
import com.github.damontecres.wholphin.ui.theme.BenflixType
import com.github.damontecres.wholphin.ui.theme.BenflixWeight
import com.github.damontecres.wholphin.ui.tryRequestFocus
import com.github.damontecres.wholphin.ui.util.CoverRowMotion
import com.github.damontecres.wholphin.ui.util.LazyColumn
import com.github.damontecres.wholphin.ui.util.OwnPart
import com.github.damontecres.wholphin.ui.util.ScrollToTopBringIntoViewSpec
import com.github.damontecres.wholphin.ui.util.Surface
import com.github.damontecres.wholphin.ui.util.itemsIndexed
import com.github.damontecres.wholphin.ui.util.rememberStoppedOn
import com.github.damontecres.wholphin.ui.util.scrollAsOneBlock
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import java.time.LocalDate
import java.time.OffsetDateTime
import java.time.ZoneId
import java.time.format.DateTimeParseException
import java.time.format.TextStyle
import java.util.Locale

/*
 * Requests > For you (Ben 2026-12-26, "Build For you and Browse"). Every row is about whoever is signed in: what arrived
 * for them, what fits what they watch, and the sets they have most of. On a TV the big words at the top are the reason a
 * title is here ("Because you finished The Quiet Coast in three nights") and its name comes second.
 */

/** What the top describes */
internal class OnForYou(
    /** The big words */
    val reason: String,
    val title: String,
    val facts: String,
    val story: String?,
    val picture: String?,
    /** Stands in for [picture]: a song, a book, or a title without a wide picture */
    val cover: String? = null,
    val where: AskWhere? = null,
    val adult: Boolean = false,
)

@OptIn(ExperimentalFoundationApi::class)
@Composable
internal fun RequestsForYou(
    viewModel: BenflixRequestsViewModel,
    isTv: Boolean,
    /** TV: how far down the header (and the words in it) reach */
    top: Dp,
    forYou: ForYouViewModel = hiltViewModel(),
    music: MusicRequestsViewModel = hiltViewModel(),
    books: BookShelvesViewModel = hiltViewModel(key = "book-shelves-main"),
) {
    LifecycleResumeEffect(Unit) {
        viewModel.refreshRequested()
        forYou.load()
        if (music.discover.value == null) music.loadDiscover()
        if (books.shelves.value == null) books.load(null)
        onPauseOrDispose { forYou.rest() }
    }
    LaunchedEffect(Unit) { if (viewModel.requests.value == null) viewModel.loadRequests(mineOnly = !viewModel.isAdmin) }
    val page by forYou.page.collectAsState()
    val failed by forYou.failed.collectAsState()
    val gone by forYou.gone.collectAsState()
    val setsAsked by forYou.asked.collectAsState()
    val requests by viewModel.requests.collectAsState()
    val myId by viewModel.mySeerrId.collectAsState(initial = null)
    val hidden by viewModel.hidden.collectAsState()
    val asked by viewModel.askedKeys.collectAsState()
    val ratings by viewModel.ratings.collectAsState()
    val explicit by ExplicitFlags.flagged.collectAsState()
    val adults by AdultContentFlags.flagged.collectAsState()
    val discover by music.discover.collectAsState()
    val shelves by books.shelves.collectAsState()

    // What arrived stands before the picks, so the row waits a moment for the asks: a cover put in front of the others
    // later would push the row out from under the remote
    var waited by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) {
        delay(WAIT_FOR_ASKS_MS)
        waited = true
    }
    val ready = page != null && (requests != null || waited)
    val arrivals = remember(requests, myId) { arrivedFor(requests.orEmpty(), viewModel.isAdmin, myId) }
    val picks =
        remember(page, arrivals, hidden, gone, explicit, asked) {
            val chosen =
                page?.picks.orEmpty().filter {
                    val key = it.item.requestKey()
                    key !in hidden && key !in explicit && it.item.towerKey() !in gone
                }
            (arrivals + chosen).distinctBy { it.item.requestKey() }.map { pick ->
                val now = pick.item.requestKey() in asked && pick.item.availability == SeerrAvailability.UNKNOWN
                // (what an admin asks for needs no yes)
                val state = if (viewModel.isAdmin) SeerrAvailability.PROCESSING else SeerrAvailability.PENDING
                if (now) ForYouPick(pick.item.copy(availability = state), pick.reason) else pick
            }
        }
    LaunchedEffect(page) { viewModel.loadRatings(page?.picks.orEmpty().map { it.item }) }
    val sets =
        remember(page, gone, setsAsked, asked) {
            page
                ?.sets
                .orEmpty()
                .filter { it.key !in gone && it.key !in setsAsked }
                .filter { set -> set.stillMissing(asked).isNotEmpty() }
        }
    // (nothing they asked for before opening the page; what is asked for from here stays, with its word)
    val askedSongs =
        remember(
            discover != null,
        ) {
            discover
                ?.because
                .orEmpty()
                .flatMap { it.songs }
                .filter { it.asked != null }
                .mapTo(HashSet()) { it.id }
        }
    val songs = remember(discover, askedSongs) { songsFor(discover?.because.orEmpty()).filter { it.song.id !in askedSongs } }
    val askedBooks =
        remember(shelves != null) {
            shelves
                ?.rows
                .orEmpty()
                .flatMap { it.items }
                .filter { it.asked != null }
                .mapTo(HashSet()) { it.key }
        }
    val reading =
        remember(shelves, askedBooks) { booksFor(shelves?.rows.orEmpty().map { it.key to it.items }).filter { it.book.key !in askedBooks } }
    val asks =
        rememberAskCards(viewModel, "Movies") + rememberAskCards(viewModel, "Shows") + rememberAskCards(viewModel, "Anime")
    val coming = asks.filter { it.where.mood != AskMood.STUCK && !it.where.here }

    // What came of asking for a song or a book
    val context = LocalContext.current
    val songNote by music.note.collectAsState()
    val bookNote by books.note.collectAsState()
    LaunchedEffect(songNote, bookNote) {
        (songNote ?: bookNote)?.let {
            showToast(context, it)
            music.note.value = null
            books.note.value = null
        }
    }

    // ---- the panels
    var menuItem by remember { mutableStateOf<DiscoverItem?>(null) }
    var askSong by remember { mutableStateOf<MusicSong?>(null) }
    ForYouPanels(
        viewModel = viewModel,
        music = music,
        item = menuItem,
        song = askSong,
        isTv = isTv,
        onClose = {
            menuItem = null
            askSong = null
        },
    )
    val onPick: (DiscoverItem) -> Unit = { item ->
        val here = item.availability == SeerrAvailability.AVAILABLE || item.jellyfinItemId != null
        if (here) viewModel.navigationManager.navigateTo(item.destination) else menuItem = item
    }
    val facts: (DiscoverItem) -> String = { item ->
        listOfNotNull(
            if (item.type == SeerrItemType.MOVIE) "Movie" else "Show",
            item.releaseDate?.year?.toString(),
            ratings[item.requestKey()]?.age,
        ).joinToString(" · ")
    }

    // ---- a set opened in place
    var openSet by rememberSaveable { mutableStateOf<String?>(null) }
    var backTo by remember { mutableStateOf<String?>(null) }
    val backFocus = remember { FocusRequester() }
    val list = rememberLazyListState()
    val setsAt = rememberLazyListState()
    val set = sets.firstOrNull { it.key == openSet }
    val closeSet = {
        backTo = openSet
        openSet = null
    }
    if (set != null) {
        BackHandler(onBack = closeSet)
        SetPage(
            set = set,
            missing = set.stillMissing(asked),
            asked = asked,
            isTv = isTv,
            top = top,
            facts = facts,
            onPart = onPick,
            onAskAll = { missing ->
                val seasons = missing.mapNotNull { it.season }
                if (seasons.isEmpty()) {
                    missing.forEach { viewModel.ask(it.item) }
                } else {
                    viewModel.askSeasons(missing.first().item.copy(title = set.title), seasons)
                }
                forYou.askedFor(set)
                closeSet()
            },
            onNo = {
                forYou.no(set.key, set.title)
                closeSet()
            },
            onClose = closeSet,
        )
        return
    }
    LaunchedEffect(openSet) {
        if (openSet == null && backTo != null) {
            // (the card itself is gone when everything in it was just asked for: then the row's first one)
            backFocus.focusSoon()
            backTo = null
        }
    }

    // First picks that took a minute (or came with "Try again") come in at the top, unless someone has moved down since
    var moved by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) {
        snapshotFlow { list.isScrollInProgress }.first { it }
        moved = true
    }
    // (picks that were here from the start keep the place you came back to)
    val late = remember { picks.isEmpty() }
    LaunchedEffect(picks.isEmpty()) { if (late && picks.isNotEmpty() && !moved) list.scrollToItem(0) }

    // Opening Requests puts the remote on the first pick, as soon as there is one (it opened on the words meanwhile)
    val firstPick = remember { FocusRequester() }
    val picksAt = rememberLazyListState()
    val opening = LocalRequestsOpening.current
    LaunchedEffect(ready, picks.isEmpty(), opening.onWords) {
        if (!ready || picks.isEmpty() || !isTv || !opening.onWords) return@LaunchedEffect
        picksAt.scrollToItem(0)
        firstPick.focusSoon()
    }

    // The popular picks make way for the person's own ones by themselves, unless someone is going through them
    var pickAt by remember { mutableStateOf<Int?>(null) }
    LaunchedEffect(pickAt, menuItem) { forYou.hold(menuItem != null || (pickAt ?: 0) > 0) }
    val standIn = page?.standIn == true
    var stoodIn by remember { mutableStateOf(standIn) }
    LaunchedEffect(standIn) {
        if (stoodIn && !standIn && isTv && pickAt != null) {
            picksAt.scrollToItem(0)
            firstPick.focusSoon()
        }
        stoodIn = standIn
    }

    // ---- the page
    val name = viewModel.myName
    val describePick: (ForYouPick) -> OnForYou = { pick ->
        OnForYou(
            reason = pick.reason,
            title = pick.item.title.orEmpty(),
            facts = facts(pick.item),
            story = pick.item.overview,
            picture = pick.item.backDropUrl,
            cover = pick.item.posterUrl,
            adult = isAdultAge(ratings[pick.item.requestKey()]?.age) || pick.item.requestKey() in adults,
        )
    }
    val focused = remember { mutableStateOf<OnForYou?>(null) }
    val first =
        picks.firstOrNull()?.let(describePick)
            ?: when {
                failed -> plainWords("Your picks aren't ready yet", NOT_READY)
                page == null && waited -> plainWords("Getting your picks", "This can take a few seconds.")
                else -> null
            }
    val litRow = remember { LitRow() }
    BoxWithConstraints(Modifier.fillMaxSize()) {
        val wide = maxWidth
        Column(Modifier.fillMaxSize()) {
            if (isTv) ForYouTop(wide, top, rememberStoppedOn(focused, REST_MS), first)
            val defaultSpec = LocalBringIntoViewSpec.current
            val toTop = remember { ScrollToTopBringIntoViewSpec(0f) }
            CompositionLocalProvider(LocalBringIntoViewSpec provides if (isTv) toTop else defaultSpec) {
                LazyColumn(
                    state = list,
                    verticalArrangement = Arrangement.spacedBy(18.dp),
                    contentPadding = PaddingValues(top = 6.dp, bottom = 48.dp),
                    modifier = Modifier.fillMaxWidth().weight(1f).onFocusChanged { if (!it.hasFocus) litRow.leave() },
                ) {
                    if (page == null && failed) {
                        // (on a TV the top says it)
                        if (!isTv) {
                            item(key = "failed") {
                                LoadFailed("Your picks aren't ready yet. $NOT_READY") {
                                    forYou.rest()
                                    forYou.load()
                                }
                            }
                        }
                    } else if (!ready) {
                        // (every row waits for the picks: they are the top of the page, and coming in later they would
                        // stand above what is on screen, out of sight)
                        item(key = "loading") { LoadingPage(Modifier.height(200.dp), focusEnabled = false) }
                        return@LazyColumn
                    }
                    if (picks.isNotEmpty()) {
                        val row =
                            when {
                                page?.standIn == true -> "Popular until your own picks are ready"
                                page?.newHere == true -> "Popular picks to start with"
                                else -> named("Movies and shows", name)
                            }
                        if (!isTv) {
                            item(key = "first") { FirstPick(picks.first(), facts(picks.first().item)) { onPick(picks.first().item) } }
                        }
                        item(key = "picks") {
                            CompositionLocalProvider(LocalBringIntoViewSpec provides defaultSpec) {
                                DimmedRow("picks", litRow, Modifier.onFocusChanged { if (!it.hasFocus) pickAt = null }) {
                                    CoversRow(row, isTv, picksAt) {
                                        val shown = if (isTv) picks else picks.drop(1)
                                        itemsIndexed(shown, key = { _, p -> p.item.requestKey() }) { i, pick ->
                                            RequestPoster(
                                                item = pick.item,
                                                width = LIGHT_COVER,
                                                showName = !isTv,
                                                subtitle = facts(pick.item),
                                                cornerNote = null,
                                                onClick = { onPick(pick.item) },
                                                onLongClick = {
                                                    if (pick.item.canAskFor()) {
                                                        viewModel.ask(
                                                            pick.item,
                                                        )
                                                    } else {
                                                        onPick(pick.item)
                                                    }
                                                },
                                                onFocus = {
                                                    pickAt = i
                                                    focused.value = describePick(pick)
                                                },
                                                modifier = if (i == 0) Modifier.focusRequester(firstPick) else Modifier,
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                    if (sets.isNotEmpty()) {
                        item(key = "sets") {
                            CompositionLocalProvider(LocalBringIntoViewSpec provides defaultSpec) {
                                DimmedRow("sets", litRow) {
                                    Column(Modifier.fillMaxWidth().scrollAsOneBlock()) {
                                        RequestRowName("Finish what you started", isTv)
                                        LazyRow(
                                            state = setsAt,
                                            horizontalArrangement = Arrangement.spacedBy(14.dp),
                                            contentPadding = PaddingValues(horizontal = BenflixSpace.tvEdge),
                                        ) {
                                            val back = sets.indexOfFirst { it.key == backTo }.coerceAtLeast(0)
                                            itemsIndexed(sets, key = { _, s -> s.key }) { i, s ->
                                                SetCard(
                                                    set = s,
                                                    missing = s.stillMissing(asked),
                                                    onClick = { openSet = s.key },
                                                    modifier =
                                                        Modifier
                                                            .then(if (i == back) Modifier.focusRequester(backFocus) else Modifier)
                                                            .onFocusChanged {
                                                                if (it.isFocused) focused.value = s.described(asked, facts)
                                                            },
                                                )
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                    if (songs.isNotEmpty()) {
                        item(key = "songs") {
                            CompositionLocalProvider(LocalBringIntoViewSpec provides defaultSpec) {
                                DimmedRow("songs", litRow) {
                                    CoverRowView(
                                        row = RqCoverRow.Covers("songs", named("Music", name), songs.map { it.card { askSong = it.song } }),
                                        isTv = isTv,
                                        ratio = 1f,
                                        onFocus = { card ->
                                            songs.firstOrNull { "s-${it.song.id}" == card.key }?.let { focused.value = it.described() }
                                        },
                                        onAll = {},
                                    )
                                }
                            }
                        }
                    }
                    if (reading.isNotEmpty()) {
                        item(key = "books") {
                            CompositionLocalProvider(LocalBringIntoViewSpec provides defaultSpec) {
                                DimmedRow("books", litRow) {
                                    CoverRowView(
                                        row =
                                            RqCoverRow.Covers(
                                                "books",
                                                named("Books", name),
                                                reading.map { b ->
                                                    b.card(onOpen = { books.open(b.book) }, onAsk = { books.quickAsk(b.book) })
                                                },
                                            ),
                                        isTv = isTv,
                                        ratio = BOOK_RATIO,
                                        onFocus = { card ->
                                            reading.firstOrNull { it.book.key == card.key }?.let { focused.value = it.described() }
                                        },
                                        onAll = {},
                                    )
                                }
                            }
                        }
                    }
                    if (coming.isNotEmpty()) {
                        item(key = "coming") {
                            CompositionLocalProvider(LocalBringIntoViewSpec provides defaultSpec) {
                                DimmedRow("coming", litRow) {
                                    AskCardsRow(coming, isTv, onFocus = { focused.value = it.described() }, name = "On the way to you")
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

/** The ask panels of this page: a title's, a show's seasons and a song's with its 30 seconds */
@Composable
internal fun ForYouPanels(
    viewModel: BenflixRequestsViewModel,
    music: MusicRequestsViewModel,
    item: DiscoverItem?,
    song: MusicSong?,
    isTv: Boolean,
    onClose: () -> Unit,
) {
    val seasonPick by viewModel.seasonPick.collectAsState()
    val asking by viewModel.asking.collectAsState()
    LaunchedEffect(seasonPick) { if (seasonPick != null) onClose() }
    seasonPick?.let { pick ->
        SeasonAskPanel(
            pick = pick,
            onDismiss = viewModel::closeSeasonPick,
            onAsk = { viewModel.askSeasons(pick.item, it) },
            onAskEvery = { viewModel.askSeasons(pick.item, it, everyNew = true) },
        )
    }
    item?.let {
        QuickMenuDialog(
            item = it,
            onDismiss = onClose,
            busy = asking == it.requestKey(),
            onAsk = {
                // (on a TV a show's panel stays up until its seasons are there to pick from)
                if (!(isTv && it.type == SeerrItemType.TV)) onClose()
                viewModel.ask(it)
            },
            onInfo = {
                onClose()
                viewModel.navigationManager.navigateTo(it.destination)
            },
            onHide = {
                onClose()
                viewModel.hide(it)
            },
            onHideForAll =
                if (viewModel.isAdmin) {
                    {
                        onClose()
                        viewModel.hide(it, forEveryone = true)
                    }
                } else {
                    null
                },
        )
    }
    song?.let {
        val done = {
            onClose()
            music.preview.stop()
        }
        ProvideSongPreview(music.preview) {
            SongAskPanel(
                title = it.title,
                artist = it.artist,
                album = it.album,
                seconds = it.seconds,
                cover = it.cover,
                songId = it.id,
                admin = music.isAdmin,
                onDismiss = done,
                onSong = {
                    done()
                    music.ask("song", it.id, it.title)
                },
                onAlbum = {
                    done()
                    music.ask("album", it.albumId, it.album)
                },
            )
        }
    }
}

/** The top half on a TV: the reason in big words at the left, the picture out to the screen's edge at the right */
@Composable
internal fun ForYouTop(
    page: Dp,
    top: Dp,
    on: State<OnForYou?>,
    first: OnForYou?,
    under: (@Composable () -> Unit)? = null,
) {
    val grow = homeGrow(page)
    Box(Modifier.fillMaxWidth().height(homeTopTall(page))) {
        OwnPart {
            val now = on.value ?: first
            LightPicture(
                title = now?.let { it.picture ?: it.cover ?: it.title },
                url = { now?.picture ?: biggerCover(now?.cover) },
                // (a song, a book or a title with no wide picture: its cover, whole, on the same lines)
                place = if (now?.picture == null && now?.cover != null) HOME_COVER_SIZE else HOME_SIZE,
                grow = grow,
            )
        }
        OwnPart {
            (on.value ?: first)?.let { now ->
                Column(
                    Modifier
                        .padding(start = BenflixSpace.tvEdge, top = top)
                        .width(page - (HOME_PICTURE_WIDTH + PICTURE_END).dp * grow - BenflixSpace.tvEdge - WORDS_GAP),
                ) {
                    ForYouWords(now, under)
                }
            }
        }
    }
}

internal const val NOT_READY = "Tower is still working on them. They show up here by themselves."

/** The top when there is no title to describe */
internal fun plainWords(
    big: String,
    small: String,
) = OnForYou(reason = big, title = "", facts = "", story = small, picture = null)

@Composable
internal fun ForYouWords(
    now: OnForYou,
    under: (@Composable () -> Unit)? = null,
) {
    Text(
        text = now.reason,
        color = BenflixColors.Text,
        fontSize = BenflixType.titleLong,
        lineHeight = BenflixType.titleLong * 1.2f,
        fontWeight = FontWeight.Light,
        maxLines = 3,
        overflow = TextOverflow.Ellipsis,
        // (two lines of about the same length, never one word alone)
        style = LocalTextStyle.current.copy(lineBreak = LineBreak.Heading),
    )
    if (now.title.isNotBlank()) {
        Text(
            text = now.title,
            color = BenflixColors.Text,
            fontSize = BenflixType.rowName,
            fontWeight = BenflixWeight.Press,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.padding(top = 8.dp),
        )
    }
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        if (now.facts.isNotBlank()) {
            Text(
                text = now.facts,
                color = BenflixColors.Muted,
                fontSize = BenflixType.small,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f, fill = false),
            )
        }
        if (now.adult) RqStatusTag(RqTag(RqTagKind.PROBLEM, "Adult"))
    }
    now.where?.let { AskNow(it, Modifier.padding(top = 6.dp)) }
    if (under != null) {
        under()
    } else if (!now.story.isNullOrBlank()) {
        Text(
            text = now.story,
            color = BenflixColors.Soft,
            fontSize = BenflixType.body,
            lineHeight = BenflixType.body * 1.35f,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.padding(top = 6.dp),
        )
    }
}

/** Phones: the first pick with its picture and its reason */
@Composable
private fun FirstPick(
    pick: ForYouPick,
    facts: String,
    onClick: () -> Unit,
) {
    val shape = BenflixShapes.Panel
    Surface(
        onClick = onClick,
        shape = ClickableSurfaceDefaults.shape(shape),
        colors =
            ClickableSurfaceDefaults.colors(
                containerColor = BenflixColors.Raised,
                contentColor = BenflixColors.Text,
                focusedContainerColor = BenflixColors.Raised,
                focusedContentColor = BenflixColors.Text,
                pressedContainerColor = BenflixColors.Raised,
                pressedContentColor = BenflixColors.Text,
            ),
        scale = ClickableSurfaceDefaults.scale(focusedScale = 1f),
        modifier = Modifier.fillMaxWidth().padding(horizontal = BenflixSpace.phoneEdge),
    ) {
        Column {
            AsyncImage(
                model = pick.item.backDropUrl ?: pick.item.posterUrl,
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxWidth().aspectRatio(16f / 9f),
            )
            Column(Modifier.padding(16.dp)) {
                Text(
                    text = pick.reason,
                    fontSize = BenflixType.titleLong,
                    lineHeight = BenflixType.titleLong * 1.2f,
                    fontWeight = FontWeight.Light,
                )
                Text(
                    text = pick.item.title.orEmpty(),
                    fontSize = BenflixType.rowName,
                    fontWeight = BenflixWeight.Press,
                    modifier = Modifier.padding(top = 10.dp),
                )
                Text(text = facts, color = BenflixColors.Muted, fontSize = BenflixType.small)
                pick.item.overview?.let {
                    Text(
                        text = it,
                        color = BenflixColors.Soft,
                        fontSize = BenflixType.body,
                        maxLines = 3,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.padding(top = 6.dp),
                    )
                }
                MusicButton(
                    label =
                        when (pick.item.availability) {
                            SeerrAvailability.AVAILABLE -> "Open"
                            SeerrAvailability.UNKNOWN, SeerrAvailability.DELETED -> "Ask for it"
                            else -> "Asked for"
                        },
                    icon = null,
                    onClick = onClick,
                    primary = true,
                    modifier = Modifier.padding(top = 14.dp),
                )
            }
        }
    }
}

@Composable
private fun CoversRow(
    name: String,
    isTv: Boolean,
    state: LazyListState,
    covers: androidx.compose.foundation.lazy.LazyListScope.() -> Unit,
) {
    Column(Modifier.fillMaxWidth().scrollAsOneBlock()) {
        RequestRowName(name, isTv)
        CoverRowMotion(BenflixSpace.tvEdge) {
            LazyRow(
                state = state,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                contentPadding = PaddingValues(horizontal = BenflixSpace.tvEdge),
                content = covers,
            )
        }
    }
}

/** A set as a card: up to four of its covers, the ones to come see-through, its name and how many there are */
@Composable
private fun SetCard(
    set: SetToFinish,
    missing: List<SetPart>,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val shown = remember(set, missing) { set.onCard(missing) }
    Surface(
        onClick = onClick,
        shape = ClickableSurfaceDefaults.shape(BenflixShapes.Panel),
        colors = litWhite(),
        scale = ClickableSurfaceDefaults.scale(focusedScale = 1f),
        modifier = modifier.width(SET_CARD),
    ) {
        Column(Modifier.padding(12.dp)) {
            Row(horizontalArrangement = Arrangement.spacedBy(7.dp)) {
                shown.forEach { part ->
                    val shape = BenflixShapes.Small
                    val edge =
                        if (part.have) {
                            Modifier
                        } else {
                            Modifier.border(
                                BorderStroke(1.5.dp, LocalContentColor.current.copy(alpha = .6f)),
                                shape,
                            )
                        }
                    Box(Modifier.size(SET_COVER, SET_COVER * 1.5f).then(edge)) {
                        AsyncImage(
                            model = part.item.posterUrl,
                            contentDescription = null,
                            contentScale = ContentScale.Crop,
                            modifier = Modifier.fillMaxSize().clip(shape).alpha(if (part.have) 1f else .35f),
                        )
                    }
                }
            }
            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(top = 9.dp)) {
                Text(
                    text = set.title,
                    fontSize = BenflixType.body,
                    fontWeight = BenflixWeight.Press,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f),
                )
                Text(text = "${set.have} of ${set.total}", fontSize = BenflixType.small, modifier = Modifier.padding(start = 8.dp))
            }
        }
    }
}

/** A set opened in place: one button asks for all that is missing, and every film or season of it is under that */
@Composable
private fun SetPage(
    set: SetToFinish,
    missing: List<SetPart>,
    asked: Set<String>,
    isTv: Boolean,
    top: Dp,
    facts: (DiscoverItem) -> String,
    onPart: (DiscoverItem) -> Unit,
    onAskAll: (List<SetPart>) -> Unit,
    onNo: () -> Unit,
    onClose: () -> Unit,
) {
    // (a long list is picked from one by one: nobody wants 36 movies by one press)
    val all = missing.size <= MOST_AT_ONCE
    val focused = remember(set.key) { mutableStateOf<OnForYou?>(null) }
    val into = remember { FocusRequester() }
    if (isTv) LaunchedEffect(set.key) { into.focusSoon() }
    val buttons: @Composable () -> Unit = {
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp), modifier = Modifier.padding(top = 14.dp)) {
            if (all) {
                MusicButton(
                    label =
                        when (missing.size) {
                            1 -> "Ask for the missing one"
                            2 -> "Ask for both"
                            else -> "Ask for all ${missing.size}"
                        },
                    icon = null,
                    onClick = { onAskAll(missing) },
                    primary = true,
                    modifier = Modifier.focusRequester(into),
                )
            }
            MusicButton(label = "Not for me", icon = null, onClick = onNo)
        }
    }
    val firstMissing = missing.first()
    val partFacts: (SetPart) -> OnForYou = { part ->
        OnForYou(
            reason = set.reason,
            title = if (part.season != null) set.title else part.item.title.orEmpty(),
            facts = if (part.season != null) part.seasonFacts() else facts(part.item).withYear(part.year),
            story = null,
            picture = part.item.backDropUrl ?: part.item.posterUrl.takeIf { !isTv },
        )
    }
    val row: @Composable () -> Unit = {
        Row(verticalAlignment = Alignment.CenterVertically) {
            RequestRowName(set.title, isTv, Modifier.weight(1f, fill = false))
            Text(
                text = "You have ${set.have} of ${set.total}",
                color = BenflixColors.Muted,
                fontSize = BenflixType.small,
                modifier = Modifier.padding(bottom = 8.dp),
            )
        }
        CoverRowMotion(BenflixSpace.tvEdge) {
            LazyRow(
                horizontalArrangement = Arrangement.spacedBy(16.dp),
                contentPadding = PaddingValues(horizontal = BenflixSpace.tvEdge),
                modifier = Modifier.focusGroup(),
            ) {
                itemsIndexed(set.parts, key = { i, p -> "$i-${p.item.id}" }) { i, part ->
                    val ask = part in missing
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.width(PART_COVER)) {
                        RequestPoster(
                            item = part.item,
                            width = PART_COVER,
                            showName = false,
                            subtitle = null,
                            cornerNote = null,
                            onClick = { onPart(part.item) },
                            onLongClick = { onPart(part.item) },
                            onFocus = { focused.value = partFacts(part) },
                            modifier =
                                if (!all && part === firstMissing) Modifier.focusRequester(into) else Modifier,
                        )
                        Text(
                            text = part.under(ask),
                            color = if (ask) BenflixColors.Text else BenflixColors.Muted,
                            fontSize = BenflixType.tag,
                            fontWeight = if (ask) FontWeight.Medium else FontWeight.Normal,
                            maxLines = 2,
                        )
                    }
                }
            }
        }
    }
    if (isTv) {
        BoxWithConstraints(Modifier.fillMaxSize()) {
            val wide = maxWidth
            Column(Modifier.fillMaxSize()) {
                ForYouTop(wide, top, rememberStoppedOn(focused, REST_MS), partFacts(firstMissing), buttons)
                row()
            }
        }
    } else {
        LazyColumn(
            verticalArrangement = Arrangement.spacedBy(14.dp),
            contentPadding = PaddingValues(top = 6.dp, bottom = 48.dp),
            modifier = Modifier.fillMaxSize(),
        ) {
            item(key = "words") {
                Column(Modifier.padding(horizontal = BenflixSpace.phoneEdge)) {
                    QuietWord("Back to your picks", null, false, onClose)
                    AsyncImage(
                        model = firstMissing.item.backDropUrl ?: firstMissing.item.posterUrl,
                        contentDescription = null,
                        contentScale = ContentScale.Crop,
                        modifier =
                            Modifier
                                .padding(vertical = 12.dp)
                                .fillMaxWidth()
                                .aspectRatio(16f / 9f)
                                .clip(BenflixShapes.Panel),
                    )
                    ForYouWords(partFacts(firstMissing), buttons)
                    Spacer(Modifier.height(8.dp))
                }
            }
            item(key = "row") { Column { row() } }
        }
    }
}

/** For something a list draws a moment later */
internal suspend fun FocusRequester.focusSoon() {
    repeat(FRAMES) {
        if (tryRequestFocus()) return
        withFrameNanos { }
    }
}

// ---------------------------------------------------------------- what goes in the rows

/** What is left to ask for; [asked] also knows what was asked for a moment ago */
private fun SetToFinish.stillMissing(asked: Set<String>): List<SetPart> =
    parts.filter { !it.have && !it.asked && (it.season != null || it.item.requestKey() !in asked) }

/** Four covers that tell the story: what is here first, and the last ones the missing */
private fun SetToFinish.onCard(missing: List<SetPart>): List<SetPart> {
    val here = parts.filter { it.have }
    val gaps = missing.take(CARD_COVERS - 1).take((CARD_COVERS - here.size).coerceAtLeast(1))
    return here.take(CARD_COVERS - gaps.size) + gaps
}

private fun SetPart.words(missing: Boolean): String {
    val now =
        when {
            have -> "You have it"
            missing -> "Missing"
            else -> "Asked for"
        }
    return now
}

/** The two lines under a cover: "Season 4", then "Missing" */
private fun SetPart.under(missing: Boolean): String {
    val first = if (season != null) "Season $season" else year
    return listOf(first, words(missing)).filter { it.isNotBlank() }.joinToString("\n")
}

private fun SetPart.seasonFacts() = listOf("Season $season", year).filter { it.isNotBlank() }.joinToString(" · ")

private fun SetToFinish.described(
    asked: Set<String>,
    facts: (DiscoverItem) -> String,
): OnForYou? {
    val part = stillMissing(asked).firstOrNull() ?: return null
    return OnForYou(
        reason = reason,
        title = if (part.season != null) title else part.item.title.orEmpty(),
        facts = if (part.season != null) part.seasonFacts() else facts(part.item).withYear(part.year),
        story = part.item.overview,
        picture = part.item.backDropUrl,
        cover = part.item.posterUrl,
    )
}

/** "Movie" becomes "Movie · 2023" (the titles of a set come with their year alone) */
private fun String.withYear(year: String): String = if (year.isBlank() || year in this) this else "$this · $year"

private fun AskCard.described() =
    OnForYou(
        reason = "You asked for this one",
        title = title,
        facts = facts,
        story = story,
        picture = wide,
        cover = cover,
        where = where,
    )

private class SongForYou(
    val song: MusicSong,
    val from: MusicBecause,
) {
    fun card(onOpen: () -> Unit) =
        RqCoverCard(
            key = "s-${song.id}",
            cover = song.cover,
            name = song.title,
            line = song.artist,
            words =
                com.github.damontecres.wholphin.ui.door
                    .CoverTopWords(title = song.title),
            onClick = onOpen,
            label = askLabel(song.asked, song.have, AskKind.PLAY),
        )

    fun described() =
        OnForYou(
            reason = if (from.played) "Because you play ${from.artist}" else "Because you have music by ${from.artist}",
            title = song.title,
            facts = listOf("Song", song.artist, song.album).filter { it.isNotBlank() }.joinToString(" · "),
            story = "OK plays 30 seconds of it and asks for it.",
            picture = null,
            cover = song.cover,
        )
}

/** A few songs for each artist this person plays, one artist after the other */
private fun songsFor(because: List<MusicBecause>): List<SongForYou> {
    val each =
        because.map { from ->
            from.songs
                .filter { !it.have && !it.cover.isNullOrBlank() }
                .take(SONGS_EACH)
                .map { SongForYou(it, from) }
        }
    return (0 until SONGS_EACH).flatMap { i -> each.mapNotNull { it.getOrNull(i) } }.distinctBy { it.song.id }.take(ROW_SHOWS)
}

private class BookForYou(
    val book: BookCard,
    val reason: String,
) {
    fun card(
        onOpen: () -> Unit,
        onAsk: () -> Unit,
    ) = RqCoverCard(
        key = book.key,
        cover = book.cover,
        name = book.name,
        line = book.author,
        words =
            com.github.damontecres.wholphin.ui.door
                .CoverTopWords(title = book.name),
        onClick = onOpen,
        onLongClick = onAsk,
        label = askLabel(book.asked, book.have != null, AskKind.READ),
    )

    fun described() =
        OnForYou(
            reason = reason,
            title = book.name,
            facts = listOfNotNull("Book", book.author.ifBlank { null }, book.year?.toString()).joinToString(" · "),
            story = book.desc,
            picture = null,
            cover = book.cover,
        )
}

/** The next books of series they read, then new ones by authors they read ([rows] = Tower's lists by name) */
private fun booksFor(rows: List<Pair<String, List<BookCard>>>): List<BookForYou> {
    val next =
        rows.firstOrNull { it.first == "series" }?.second.orEmpty().map {
            // (its line is "The Empyrean, book 3")
            BookForYou(it, it.line?.let { line -> "Next for you: $line" } ?: "Next in a series you read")
        }
    val new =
        rows
            .firstOrNull { it.first == "authors" }
            ?.second
            .orEmpty()
            .map { BookForYou(it, "Because you read ${it.author}") }
    return (next + new).filter { it.book.have == null && !it.book.cover.isNullOrBlank() }.distinctBy { it.book.key }.take(ROW_SHOWS)
}

/** What came in this week of what they asked for: "It's here. You asked for it on Tuesday." */
private fun arrivedFor(
    requests: List<RequestEntry>,
    admin: Boolean,
    myId: Int?,
): List<ForYouPick> =
    requests
        .filter { it.available && it.status != RequestStatus.DECLINED && it.askedByMe(admin, myId) && it.stillNews() }
        .sortedByDescending { it.request.updatedAt ?: it.request.createdAt.orEmpty() }
        .mapNotNull { entry ->
            val item = entry.item ?: return@mapNotNull null
            val day = entry.request.createdAt?.let(::dayAsked)
            ForYouPick(
                item.copy(availability = SeerrAvailability.AVAILABLE),
                if (day == null) "It's here. You asked for it." else "It's here. You asked for it $day.",
            )
        }.distinctBy { it.item.requestKey() }
        .take(MOST_ARRIVALS)

/** "today", "yesterday", "on Tuesday" or "on December 3" */
internal fun dayAsked(stamp: String): String? {
    val day =
        try {
            OffsetDateTime.parse(stamp).atZoneSameInstant(ZoneId.systemDefault()).toLocalDate()
        } catch (_: DateTimeParseException) {
            return null
        }
    val today = LocalDate.now()
    return when {
        day == today -> "today"
        day == today.minusDays(1) -> "yesterday"
        day.isAfter(today.minusDays(7)) -> "on " + day.dayOfWeek.getDisplayName(TextStyle.FULL, Locale.US)
        else -> "on " + day.month.getDisplayName(TextStyle.FULL, Locale.US) + " " + day.dayOfMonth
    }
}

private fun named(
    what: String,
    name: String?,
): String = if (name.isNullOrBlank()) "$what for you" else "$what for $name"

/** Words at once, the picture once you have stopped */
internal const val REST_MS = 300L
private const val CARD_COVERS = 4

/** How many frames to wait for something to be there to go to */
private const val FRAMES = 20
private const val SONGS_EACH = 4
private const val MOST_ARRIVALS = 3
private const val MOST_AT_ONCE = 3
private val SET_CARD = 262.dp
private val SET_COVER = 54.dp
private val PART_COVER = 92.dp
private const val WAIT_FOR_ASKS_MS = 2_500L
private val WORDS_GAP = 20.dp
