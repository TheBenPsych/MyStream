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
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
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

/**
 * Books (Ben 2026-12-27, "Build it"): Your books, Find a book, Series, Manga and My List along the top. On a TV the top
 * half is the page the book is open on (OpenPage.kt) and the rows under it change it; phones, tablets and the browser on
 * a phone have only the rows. A Kids profile keeps its own simple page (BooksForKids.kt).
 */
@Composable
fun BooksDoorPage(
    preferences: UserPreferences,
    onClearBackdrop: () -> Unit,
    modifier: Modifier = Modifier,
    viewModel: BooksViewModel = hiltViewModel(),
) {
    LaunchedEffect(Unit) { onClearBackdrop() }
    LifecycleStartEffect(Unit) {
        viewModel.start()
        onStopOrDispose { }
    }
    val state by viewModel.state.collectAsState()
    val place by viewModel.place.collectAsState()
    val group by viewModel.group.collectAsState()
    LaunchedEffect(state.loaded) { if (state.loaded) DoorWipe.ready() }
    val isTv = rememberIsTv()
    val config = LocalConfiguration.current
    val wide = isTv || config.screenWidthDp > config.screenHeightDp
    val home = state.home
    val edge = side(wide)
    val frame = rememberDoorFrameState(BenflixDoor.BOOKS)
    // The tabs pick the place (opening Books again within 10 minutes starts on the one you were on)
    LaunchedEffect(frame.section) {
        viewModel.place.value = BooksPlace.entries.firstOrNull { placeKey(it) == frame.section } ?: BooksPlace.HOME
    }
    // Picking a tab (even the one you're on) closes an open series; coming back from one of its books doesn't
    val picksBefore = remember { frame.picks }
    LaunchedEffect(frame.picks) {
        if (frame.picks != picksBefore) {
            viewModel.group.value = null
            viewModel.leftSeries = null
        }
    }
    DisposableEffect(Unit) { onDispose { DoorMemory.keep(BenflixDoor.BOOKS, DoorMemory.Spot(section = frame.section)) } }

    val overlap = LocalTopBarOverlap.current
    if (!state.loaded) {
        if (isTv) {
            Box(modifier.fillMaxSize())
        } else {
            // Easier to use 11 (Ben 2026-12-26): a phone shows the tabs and cover shapes while Books is on its way,
            // not an empty page that looks broken
            val coming = remember(viewModel.isKids) { bookSections(null, viewModel.isKids) }
            DoorFrame(frame, coming, modifier, ready = false, tabs = true, tabsInHeader = true) { inner ->
                LoadingBlocks(
                    shape = if (frame.section == DOOR_HOME) LoadingShape.ROWS else LoadingShape.WALL,
                    modifier = inner.padding(top = if (wide) overlap else 0.dp),
                )
            }
        }
        return
    }
    if (home == null) {
        // The remote starts on Try again (not up on the top bar)
        val retryFocus = remember { FocusRequester() }
        LaunchedEffect(Unit) { retryFocus.tryRequestFocus() }
        EmptyPage(
            icon = BenflixIcon.WARNING,
            // DT12: one short heading and one plain line (no programmer words)
            title = "Books can't reach Tower",
            line = "Try again in a moment. If it keeps happening, ask Ben to check Tower.",
            modifier = modifier.padding(top = overlap),
        ) {
            MusicButton(
                "Try again",
                BenflixIcon.REFRESH,
                onClick = viewModel::retry,
                primary = true,
                modifier = Modifier.focusRequester(retryFocus),
            )
            // Books on this phone don't need Tower
            if (!isTv) PhoneOpenButton(viewModel)
        }
        return
    }
    val onTile: (BookTile) -> Unit = { viewModel.open(it) }
    val sections =
        remember(home.counts, viewModel.isKids) { bookSections(home.counts, viewModel.isKids) }
    DoorFrame(frame, sections, modifier, ready = state.loaded, tabs = true, tabsInHeader = true) { inner ->
        // TV and wide screens: the tabs sit over the top of the page, so the grids start under them
        val top = if (wide) LocalTopBarOverlap.current else 0.dp
        // Back closes an open series first (in here, so it goes before the frame's own Back to Your books)
        if (group != null) BackHandler { viewModel.group.value = null }
        when {
            home.empty -> {
                EmptyBooks(home.folders, home.canAsk && !viewModel.isKids, viewModel, inner.padding(top = top, start = edge))
            }

            !viewModel.isKids -> {
                val list = rememberSaveableStateHolder()
                list.SaveableStateProvider(place.name + group?.name.orEmpty()) {
                    BookShelvesPage(viewModel, state, place, group, frame, inner)
                }
            }

            group != null -> {
                KidsOneSeries(group!!, wide, onTile, onBack = { viewModel.group.value = null }, modifier = inner.padding(top = top))
            }

            place == BooksPlace.HOME -> {
                KidsBooks(home.rows, wide, viewModel, frame, onTile, inner)
            }

            place == BooksPlace.SERIES -> {
                KidsSeries(
                    state.series,
                    wide,
                    missed = state.missed,
                    onRetry = viewModel::retry,
                    onGroup = { viewModel.group.value = it },
                    modifier = inner.padding(top = top),
                )
            }

            else -> {
                KidsSection(viewModel, place, wide, onTile, inner.padding(top = top))
            }
        }
    }
}

/** The page's places, with how many books each has once Tower has said ([counts]) */
private fun bookSections(
    counts: Map<String, Int>?,
    isKids: Boolean,
): List<DoorSection> =
    BooksPlace.entries.filter { if (isKids) it.onKids else it.onPage }.map { p ->
        DoorSection(
            key = placeKey(p),
            label = if (isKids && p == BooksPlace.HOME) "For you" else p.label,
            icon = placeIcon(p),
            count = p.kind?.let { counts?.get(it) },
            // Kids: For you, All and My List are the tabs and the rest are filters inside All
            inAll = isKids && p != BooksPlace.HOME && p != BooksPlace.WANT,
        )
    }

/** The tab's key (For you is the frame's own Home) */
private fun placeKey(place: BooksPlace): String = if (place == BooksPlace.HOME) DOOR_HOME else place.name

private fun placeIcon(place: BooksPlace): BenflixIcon =
    when (place) {
        BooksPlace.HOME -> BenflixIcon.HOME
        BooksPlace.FIND -> BenflixIcon.SEARCH
        BooksPlace.BOOKS -> BenflixIcon.BOOK
        BooksPlace.AUDIOBOOKS -> BenflixIcon.HEADPHONES
        BooksPlace.MANGA -> BenflixIcon.BOOK
        BooksPlace.SERIES -> BenflixIcon.LIST
        BooksPlace.WANT -> BenflixIcon.STAR
    }

internal fun side(wide: Boolean): Dp = if (wide) BenflixSpace.tvEdge else BenflixSpace.phoneEdge

/** Try again when Tower didn't send a tab's books */
@Composable
internal fun BooksMissed(onRetry: () -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Text("Your books didn't load. Tower may be busy.", color = BenflixColors.Text, fontSize = BenflixType.body)
        MusicButton("Try again", BenflixIcon.REFRESH, onClick = onRetry)
    }
}

/** No books on Tower yet: where to put them, and Ask for a book */
@Composable
private fun EmptyBooks(
    folders: List<String>,
    canAsk: Boolean,
    viewModel: BooksViewModel,
    modifier: Modifier,
) {
    EmptyPage(
        icon = BenflixIcon.BOOK,
        title = "No books on Glowfin yet",
        line =
            if (folders.isEmpty()) {
                "Put books or audiobooks in Tower's Media folder (Books, Audiobooks), and they show up here within 10 minutes."
            } else {
                "Put them in these folders on Tower, and they show up here within 10 minutes: " + folders.joinToString(", ")
            },
        modifier = modifier,
        buttons =
            if (canAsk) {
                {
                    MusicButton(
                        label = "Ask for a book",
                        icon = BenflixIcon.PLUS,
                        primary = true,
                        onClick = {
                            RequestsJump.books = true
                            viewModel.navigationManager.navigateTo(Destination.Requests)
                        },
                    )
                }
            } else {
                null
            },
    )
}
