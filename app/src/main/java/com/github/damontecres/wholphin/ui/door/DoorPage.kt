package com.github.damontecres.wholphin.ui.door

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.LocalBringIntoViewSpec
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.wrapContentWidth
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.layout.LazyLayoutCacheWindow
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.layout.layout
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.LifecycleStartEffect
import androidx.tv.material3.Text
import com.github.damontecres.wholphin.data.model.BaseItem
import com.github.damontecres.wholphin.data.model.DiscoverItem
import com.github.damontecres.wholphin.preferences.UserPreferences
import com.github.damontecres.wholphin.services.KidsMode
import com.github.damontecres.wholphin.services.LiteMode
import com.github.damontecres.wholphin.ui.components.BenflixIcon
import com.github.damontecres.wholphin.ui.components.EmptyPage
import com.github.damontecres.wholphin.ui.components.SectionArt
import com.github.damontecres.wholphin.ui.components.rankedLead
import com.github.damontecres.wholphin.ui.detail.series.StoryViewModel
import com.github.damontecres.wholphin.ui.main.DoorWipe
import com.github.damontecres.wholphin.ui.music.MusicButton
import com.github.damontecres.wholphin.ui.nav.Destination
import com.github.damontecres.wholphin.ui.nav.LocalTopBarOverlap
import com.github.damontecres.wholphin.ui.nav.rememberRowSpot
import com.github.damontecres.wholphin.ui.nav.rowSpot
import com.github.damontecres.wholphin.ui.nav.sectionArt
import com.github.damontecres.wholphin.ui.theme.BenflixColors
import com.github.damontecres.wholphin.ui.theme.BenflixDoor
import com.github.damontecres.wholphin.ui.theme.BenflixMotion
import com.github.damontecres.wholphin.ui.theme.BenflixShapes
import com.github.damontecres.wholphin.ui.theme.BenflixSpace
import com.github.damontecres.wholphin.ui.theme.BenflixType
import com.github.damontecres.wholphin.ui.theme.FocusStripesRoom
import com.github.damontecres.wholphin.ui.theme.Glowfin
import com.github.damontecres.wholphin.ui.theme.HomeLight
import com.github.damontecres.wholphin.ui.theme.KidsLook
import com.github.damontecres.wholphin.ui.touch.rememberIsTv
import com.github.damontecres.wholphin.ui.tryRequestFocus
import com.github.damontecres.wholphin.ui.util.LastRemoteKey
import com.github.damontecres.wholphin.ui.util.ScrollToTopBringIntoViewSpec
import com.github.damontecres.wholphin.ui.util.itemsIndexed
import com.github.damontecres.wholphin.ui.util.onFirstUserMove
import com.github.damontecres.wholphin.ui.util.rememberCoverRowSpec
import com.github.damontecres.wholphin.ui.util.scrollAsOneBlock
import com.github.damontecres.wholphin.util.launch
import com.github.damontecres.wholphin.util.rememberCoroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withTimeoutOrNull
import org.jellyfin.sdk.model.api.BaseItemKind
import java.util.UUID
import kotlin.time.Duration

/**
 * Benflix redesign: the inside of the Movies and Shows doors (approved mv-preview + pv-fade).
 * TV: the top area describes the poster you're on, with its picture fading in from the right;
 * rows of posters below. Phones: a "Picked for you" card, then the rows.
 * Redesign 2 (section 6): the door sits in the shared [DoorFrame]. Its side menu has every section
 * (All movies, Genres, Collections, Studios, My List, Anime…), so the old "Browse by" tiles are gone.
 * Kids and Easy read: the same, bigger, fewer rows and sections, no scores.
 */
@Composable
fun DoorPage(
    door: BenflixDoor,
    preferences: UserPreferences,
    onClearBackdrop: () -> Unit,
    modifier: Modifier = Modifier,
    viewModel: DoorViewModel = hiltViewModel(key = "door-${door.name}"),
) {
    LaunchedEffect(Unit) { onClearBackdrop() }
    LifecycleStartEffect(door) {
        viewModel.start(door)
        viewModel.onScreen(true)
        onStopOrDispose { viewModel.onScreen(false) }
    }
    val state by viewModel.state.collectAsState()
    // Opening from Home: the door colour waits for the top row (or the empty message), then fades onto the page
    val firstReady = state.loaded || state.entries().firstOrNull() is DoorEntry.Real
    LaunchedEffect(firstReady) {
        if (firstReady) DoorWipe.ready()
    }
    val kids by KidsMode.active.collectAsState()
    val easy = kids
    val isTv = rememberIsTv()
    val config = LocalConfiguration.current
    val wide = isTv || config.screenWidthDp > config.screenHeightDp
    val onClick: (BaseItem) -> Unit = { viewModel.navigationManager.navigateTo(it.destination()) }
    val onSeeAll: (DoorRowData) -> Unit = { row -> viewModel.seeAll(door, row) }
    val frame = rememberDoorFrameState(door)
    // Ben: a door opened again within 10 minutes comes back on the row and card you were on
    remember(viewModel) {
        if (!viewModel.userMoved) {
            DoorMemory.recall(door)?.row?.let { row ->
                viewModel.focusedRow = row
                viewModel.focusedIndex = DoorMemory.recall(door)?.index ?: 0
                viewModel.userMoved = true
            }
        }
        true
    }
    DisposableEffect(door) {
        onDispose {
            DoorMemory.keep(
                door,
                DoorMemory.Spot(section = frame.section, row = viewModel.focusedRow, index = viewModel.focusedIndex),
            )
        }
    }
    val sections = remember(door, easy) { doorSections(door, easy) }

    if (state.loaded && state.rows.isEmpty()) {
        EmptyDoor(door.title, state.offline, viewModel::retry, modifier.padding(top = LocalTopBarOverlap.current))
        return
    }
    DoorFrame(frame, sections, modifier, ready = state.loaded, tabs = true, tabsInHeader = true) { inner ->
        when {
            frame.section != DOOR_HOME -> {
                DoorSectionPage(door, frame.section, preferences, wide, inner)
            }

            // Glowfin new look (Ben 2026-11-22): the big top is for the TV remote only. Phones, tablets and phones
            // turned sideways all land on the rows, right under the tabs (a tap opens the title's own page anyway).
            isTv -> {
                WideDoor(state, easy, isTv, viewModel, frame, onClick, onSeeAll, inner)
            }

            else -> {
                PhoneDoor(state, easy, viewModel, frame, onClick, onSeeAll, { viewModel.navigationManager.navigateTo(it) }, inner)
            }
        }
    }
}

/** Section keys in the Movies, Shows and Anime tabs */
private const val SEC_ALL = "all"
private const val SEC_GENRES = "genres"
private const val SEC_COLLECTIONS = "collections"
private const val SEC_MY_LIST = "mylist"

/** Glowfin Famous lists (Idea Box 28): IMDb Top 250, Oscars, Emmys. Not on Kids. */
private const val SEC_FAMOUS = "famous"

/** The Anime page's Shows and Movies tabs */
private const val SEC_ANIME_SHOWS = "animeshows"
private const val SEC_ANIME_MOVIES = "animemovies"

/**
 * New UI 4 (Ben 2026-12-21): the same three tabs as every page, For you, All and My List. Inside All a line of
 * filters: Movies has All movies, Collections, Genres and Famous lists; Shows has All shows, Genres and Famous lists;
 * Anime has Shows, Movies, and Genres and tags. Kids and Easy read: no Collections and no Famous lists.
 */
internal fun doorSections(
    door: BenflixDoor,
    easy: Boolean,
): List<DoorSection> {
    val forYou = DoorSection(DOOR_HOME, "For you", BenflixIcon.HOME)
    return when (door) {
        BenflixDoor.ANIME -> {
            listOf(
                forYou,
                DoorSection(SEC_ANIME_SHOWS, "Shows", BenflixIcon.TV, inAll = true),
                DoorSection(SEC_ANIME_MOVIES, "Movies", BenflixIcon.FILM, inAll = true),
                DoorSection(SEC_GENRES, "Genres and tags", BenflixIcon.LIST, inAll = true),
                DoorSection(SEC_MY_LIST, "My List", BenflixIcon.PLUS),
            )
        }

        BenflixDoor.MOVIES -> {
            listOfNotNull(
                forYou,
                DoorSection(SEC_ALL, "All movies", BenflixIcon.FILM, inAll = true),
                if (easy) null else DoorSection(SEC_COLLECTIONS, "Collections", BenflixIcon.IMAGE, inAll = true),
                DoorSection(SEC_GENRES, "Genres", BenflixIcon.LIST, inAll = true),
                if (easy) null else DoorSection(SEC_FAMOUS, "Famous lists", BenflixIcon.STAR, inAll = true),
                DoorSection(SEC_MY_LIST, "My List", BenflixIcon.PLUS),
            )
        }

        else -> {
            listOfNotNull(
                forYou,
                DoorSection(SEC_ALL, "All shows", BenflixIcon.TV, inAll = true),
                DoorSection(SEC_GENRES, "Genres", BenflixIcon.LIST, inAll = true),
                if (easy) null else DoorSection(SEC_FAMOUS, "Famous lists", BenflixIcon.STAR, inAll = true),
                DoorSection(SEC_MY_LIST, "My List", BenflixIcon.PLUS),
            )
        }
    }
}

/** A section from the menu, in place of the door's Home rows (the same pages "Browse by" used to open) */
@Composable
private fun DoorSectionPage(
    door: BenflixDoor,
    key: String,
    preferences: UserPreferences,
    wide: Boolean,
    modifier: Modifier,
) {
    val inner =
        modifier.padding(
            top = if (wide) LocalTopBarOverlap.current else 0.dp,
            start = if (wide) doorSectionStart() else PHONE_SIDE,
            end = if (wide) 16.dp else 8.dp,
        )
    val browse = { what: String -> Destination.DoorBrowse(door.name, what) }
    when (key) {
        SEC_ALL -> {
            DoorBrowsePage(browse(DoorViewModel.BROWSE_ALL), preferences, inner, inTab = true)
        }

        SEC_GENRES -> {
            DoorBrowsePage(browse(DoorViewModel.BROWSE_GENRES), preferences, inner, inTab = true)
        }

        SEC_COLLECTIONS -> {
            DoorBrowsePage(browse(DoorViewModel.BROWSE_COLLECTIONS), preferences, inner, inTab = true)
        }

        SEC_FAMOUS -> {
            FamousListsPage(shows = door != BenflixDoor.MOVIES, modifier = inner)
        }

        SEC_MY_LIST -> {
            DoorRowGridPage(Destination.DoorRowGrid(door.name, DoorViewModel.MY_LIST, "My List"), inner, inTab = true)
        }

        SEC_ANIME_SHOWS -> {
            DoorBrowsePage(browse(DoorViewModel.BROWSE_ANIME_SHOWS), preferences, inner, inTab = true)
        }

        SEC_ANIME_MOVIES -> {
            DoorBrowsePage(browse(DoorViewModel.BROWSE_ANIME_MOVIES), preferences, inner, inTab = true)
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
internal fun WideDoor(
    state: DoorPageState,
    easy: Boolean,
    isTv: Boolean,
    viewModel: DoorViewModel,
    frame: DoorFrameState,
    onClick: (BaseItem) -> Unit,
    onSeeAll: (DoorRowData) -> Unit,
    modifier: Modifier,
) {
    val onOpen: (Destination) -> Unit = { viewModel.navigationManager.navigateTo(it) }
    // The poster you're on, and the one the top area shows (it waits half a second after you stop)
    // Speed check (Ben 2026-11-18): the poster you're on is only watched here, never read while building the page,
    // so moving along a row no longer rebuilds the whole door on every press. Only the top area changes, once you stop.
    // Speed fix (Ben 2026-11-24, like Wholphin): the words change almost at once (a tiny settle so racing
    // along a row stays smooth); only the wallpaper keeps the half-second wait so the screen doesn't flash.
    val focused = remember { mutableStateOf<BaseItem?>(null) }
    // Speed check (Ben 2026-11-28): these are only read inside the top's own words and art, so stopping on a
    // poster rebuilds just those and not the whole page around them.
    // Calm Home H7 (Ben 2026-12-02): the name changes the moment you move; the facts, story and picture change
    // together once you stop, so words and picture never disagree.
    // New UI 1 (Ben 2026-12-21): a title opened in place. Coming back from its video starts with it still open.
    var opened by viewModel.opened
    val shownState =
        remember {
            mutableStateOf(
                opened?.let { at ->
                    state.rows
                        .firstOrNull { it.key == at.row }
                        ?.items
                        ?.firstOrNull { it.id == at.id }
                },
            )
        }
    val shownArtState = shownState
    var shown by shownState
    LaunchedEffect(Unit) {
        snapshotFlow { focused.value }.collectLatest { item ->
            if (item == null) return@collectLatest
            if (shown != null) delay(REST_DELAY_MS)
            shown = item
            // Left and Right on the row flip through titles while one is open
            opened?.let { at -> opened = if (item.opensInPlace()) at.copy(id = item.id) else null }
            viewModel.rested(item)
        }
    }
    // Before anything is focused (or on a touch screen), describe the first poster
    val first = state.rows.firstNotNullOfOrNull { it.items.firstOrNull() }
    // Design check (Ben 2026-11-24): when the rows change (back on Home after watching), a title that has left
    // the rows is never described any more; the top goes to the first poster until you move again
    val onPage = remember(state.rows) { state.rows.flatMapTo(HashSet()) { r -> r.items.map { it.id } } }
    LaunchedEffect(onPage) {
        if (shown != null && shown?.id !in onPage) {
            focused.value = null
            shown = null
            opened = null
        }
    }

    val restore = remember { FocusRequester() }
    // Ben: every door opens on the first card of the top row. Rows load in one by one, so until you
    // press a button the door keeps going back to the top row as rows arrive above it.
    val firstKey = state.rows.firstOrNull()?.key
    val savedRow = viewModel.focusedRow.takeIf { viewModel.userMoved }
    val targetRow = state.rows.firstOrNull { it.key == savedRow }?.key ?: firstKey
    val targetIndex = if (savedRow != null && targetRow == savedRow) viewModel.focusedIndex else 0
    var restored by remember { mutableStateOf(false) }
    // Back (approved dr-p-back): first back up to the top row's first card, then out of the door
    var focusedKey by remember { mutableStateOf(savedRow) }
    var topRequest by remember { mutableIntStateOf(0) }
    // True while a card in the rows has the focus (not the tabs or the side menu)
    var rowsHaveFocus by remember { mutableStateOf(false) }
    // New UI 1: the opened title's buttons and episodes, and how far the page has opened (0 to 1)
    val playFocus = remember { FocusRequester() }
    var dockHasFocus by remember { mutableStateOf(false) }
    val slide = remember { Animatable(if (opened != null) 1f else 0f) }
    val lite = LocalContext.current.let { context -> remember { LiteMode.isOn(context) } }
    LaunchedEffect(Unit) {
        // Wait until the top row has really loaded (not a grey placeholder), so focus starts on its first card
        withTimeoutOrNull(FIRST_FOCUS_WAIT_MS) {
            snapshotFlow {
                val st = viewModel.state.value
                st.loaded || st.entries().firstOrNull() is DoorEntry.Real
            }.first { it }
        }
        snapshotFlow {
            viewModel.state.value.rows
                .isNotEmpty()
        }.first { it }
        delay(FOCUS_SETTLE_MS)
        if (isTv) {
            // Seen on the robot's TV pictures (2026-12-15): on a first, slow load of Shows the highlight stayed on
            // the "For you" tab. One request is not enough when the first card isn't drawn yet (it then does
            // nothing), so keep asking for a moment, until a card has the focus or a button is pressed.
            val askedAt = android.os.SystemClock.uptimeMillis()
            var tries = 0
            while (tries++ < FIRST_FOCUS_TRIES && !rowsHaveFocus && !dockHasFocus && LastRemoteKey.pressAt <= askedAt) {
                if (opened != null) playFocus.tryRequestFocus() else restore.tryRequestFocus()
                delay(FIRST_FOCUS_RETRY_MS)
            }
        }
        restored = true
    }
    // Ben (TV): cards were too small to read; 120 wide with a slightly shorter top area still shows the next row
    val posterWidth = if (easy) 128.dp else 120.dp
    val columnState =
        rememberLazyListState(
            // Speed check (Ben 2026-11-28): the rows just below and above are built in spare moments, so Down and Up
            // find them ready. On Home the next row is off the screen, so it used to be built during the press.
            cacheWindow = LazyLayoutCacheWindow(aheadFraction = ROWS_AHEAD, behindFraction = ROWS_BEHIND),
            initialFirstVisibleItemIndex = state.rows.indexOfFirst { it.key == targetRow }.coerceAtLeast(0),
        )
    LaunchedEffect(firstKey) {
        snapshotFlow { columnState.firstVisibleItemIndex == 0 && (focusedKey == null || focusedKey == firstKey) }
            .collect { frame.atTop = it }
    }
    frame.toTop = {
        opened = null
        viewModel.focusedRow = firstKey
        viewModel.focusedIndex = 0
        focusedKey = firstKey
        topRequest++
    }
    LaunchedEffect(topRequest) {
        if (topRequest == 0) return@LaunchedEffect
        columnState.scrollToItem(0)
        delay(FOCUS_SETTLE_MS * 2)
        if (isTv) restore.tryRequestFocus()
    }
    // A row that loads in above the top one: go back to the very top and onto its first card
    LaunchedEffect(firstKey, restored) {
        if (!restored || viewModel.userMoved || firstKey == null) return@LaunchedEffect
        columnState.scrollToItem(0)
        if (isTv) {
            delay(FOCUS_SETTLE_MS)
            restore.tryRequestFocus()
        }
    }

    // Ben (robot find): coming Back after finishing a movie, Keep watching drops that card while it has the
    // focus, and the focus fell onto the side menu (which opened over the page). When a row change takes the
    // focus away from the rows, put it back on the same row, on the card now in that spot.
    var rowsLostFocusAt by remember { mutableStateOf(0L) }
    // (which cards, not just how many: a fresh row with the same count can still drop the card you were on)
    val rowsSignature = state.rows.map { r -> r.key to r.items.map { it.id } }
    LaunchedEffect(rowsSignature) {
        val changedAt = System.currentTimeMillis()
        if (!isTv || !restored) return@LaunchedEffect
        delay(FOCUS_SETTLE_MS)
        if (!rowsHaveFocus && !dockHasFocus && rowsLostFocusAt >= changedAt - FOCUS_SETTLE_MS) restore.tryRequestFocus()
    }

    // New UI 1: opening puts the remote on Play, closing puts it back on the same cover
    val isOpen = opened != null
    BackHandler(enabled = isOpen) {
        // (what you just watched may have moved along its row meanwhile, so the cover is looked up again)
        val at = opened
        val items =
            state.rows
                .firstOrNull { it.key == at?.row }
                ?.items
                .orEmpty()
        items.indexOfFirst { it.id == at?.id }.takeIf { it >= 0 }?.let { viewModel.focusedIndex = it }
        opened = null
    }
    LaunchedEffect(isOpen) {
        if (isTv && isOpen) {
            launch {
                var tries = 0
                while (tries++ < FIRST_FOCUS_TRIES && !dockHasFocus) {
                    playFocus.tryRequestFocus()
                    delay(OPEN_FOCUS_RETRY_MS)
                }
            }
        } else if (isTv && dockHasFocus) {
            restore.tryRequestFocus()
        }
        val to = if (isOpen) 1f else 0f
        if (lite) slide.snapTo(to) else slide.animateTo(to, BenflixMotion.slow())
    }
    // (the dock stays while it fades out, so the remote is never left on something that is gone)
    val dockShown by remember { derivedStateOf { viewModel.opened.value != null || slide.value > 0f } }
    val openCard: (DoorRowData, BaseItem) -> Unit = { row, item ->
        if (easy || KidsLook.on || !isTv || !item.opensInPlace()) {
            onClick(item)
        } else {
            shown = item
            if (opened?.id == item.id) {
                playFocus.tryRequestFocus()
            } else {
                opened = OpenedCard(row.key, item.id)
            }
        }
    }

    BoxWithConstraints(modifier = modifier.fillMaxSize().onFirstUserMove { viewModel.userMoved = true }) {
        // On TV the top bar sits over this page; the picture goes up behind it (Ben)
        val overlap = LocalTopBarOverlap.current
        // Glowfin new look (part 2): the top describes the card you're on, then the first row. The top stays
        // locked while the rows move, so the page never jumps. About half the screen, like the approved design.
        val topHeight =
            if (!easy) {
                // New UI 1 (Ben 2026-12-21): the same fixed top on Home, Movies, Shows and Anime. The words end just
                // above the place an opened title's buttons take, and the next row's name always peeks in at the
                // bottom. A taller screen gives part of its extra room to the picture.
                (TOP_ROOM + (maxHeight - TV_HEIGHT) * TOP_EXTRA).coerceIn(TOP_ROOM_MIN, TOP_ROOM_MAX)
            } else {
                (maxHeight * TOP_SHARE).coerceIn(overlap + 180.dp, overlap + 230.dp)
            }
        val wordsTop = if (!easy) WORDS_TOP else overlap + 2.dp
        var brightArt by remember { mutableStateOf(false) }
        // Speed batch 1 (A2): episode pictures' sizes are checked once when the rows arrive, not when you stop on one
        PrefetchEpisodeArtWidths(remember(state.rows) { state.rows.flatMap { it.items } })
        // The art of the card you're on fills the whole page, behind the tabs and the rows too
        ShownArt(
            shown = shownArtState,
            onPage = onPage,
            first = first,
            pageHeight = maxHeight,
            onBright = { brightArt = it },
            // Calm M2: For you's rows sit low like Home's, so its picture fades the same way
            shadeFrom = if (!easy) LOW_ROWS_SHADE_FROM else BOTTOM_SHADE_FROM,
            big = !easy,
            open = { slide.value },
        )
        Column(Modifier.fillMaxSize()) {
            Box(Modifier.fillMaxWidth().height(topHeight).clipToBounds()) {
                ShownInfo(
                    name = focused,
                    shown = shownState,
                    onPage = onPage,
                    first = first,
                    easy = easy,
                    brightArt = brightArt,
                    tight = !easy,
                    modifier = Modifier.padding(start = SIDE, end = SIDE, top = wordsTop).widthIn(max = 560.dp),
                )
            }
            // Like Wholphin: the row you move to jumps up whole (name and all) right under the locked top area
            val defaultSpec = LocalBringIntoViewSpec.current
            val toTop = remember { ScrollToTopBringIntoViewSpec(0f) }
            CompositionLocalProvider(LocalBringIntoViewSpec provides if (isTv) toTop else defaultSpec) {
                LazyColumn(
                    state = columnState,
                    contentPadding = PaddingValues(bottom = 48.dp),
                    // Ben: a little more room between rows so the next row only just peeks in
                    verticalArrangement = Arrangement.spacedBy(if (isTv && !easy) ROW_GAP else 20.dp),
                    modifier =
                        Modifier
                            .fillMaxWidth()
                            .weight(1f)
                            // New UI 1: the rows slide down for an opened title. Only the finished layer moves (read
                            // while drawing), so nothing is measured again during the slide.
                            .graphicsLayer { translationY = slide.value * OPEN_SLIDE.toPx() }
                            .onFocusChanged {
                                if (rowsHaveFocus && !it.hasFocus) rowsLostFocusAt = System.currentTimeMillis()
                                rowsHaveFocus = it.hasFocus
                            },
                ) {
                    val entries = state.entries()
                    // DT3: where each row sits, so the rows above the one you're on can be hidden whole
                    val order =
                        entries.mapIndexed { i, e -> ((e as? DoorEntry.Real)?.row?.key) to i }.toMap()
                    entries.forEachIndexed { index, entry ->
                        val row = (entry as? DoorEntry.Real)?.row
                        item(key = entry.key) {
                            // Jellyfin feel J1 (Ben 2026-12-15): the highlight stays on the row's left line and the
                            // covers slide to it. A Top 10 poster has its number to its left, so it rests further in.
                            val lead = if (row?.style == DoorRowStyle.TOP10) rankedLead(SIDE, posterWidth / POSTER_RATIO) else SIDE
                            CompositionLocalProvider(LocalBringIntoViewSpec provides rememberCoverRowSpec(defaultSpec, lead)) {
                                Box(
                                    // DT3 (TV): a row above the one you're on never shows as a thin slice under the top
                                    Modifier.graphicsLayer {
                                        val on = focusedKey?.let { order[it] }
                                        alpha = if (isTv && on != null && index < on) 0f else 1f
                                    },
                                ) {
                                    if (row == null) {
                                        WaitingRow(posterWidth = posterWidth, showName = !isTv)
                                        return@CompositionLocalProvider
                                    }
                                    DoorRow(
                                        row = row,
                                        posterWidth = posterWidth,
                                        showName = !isTv,
                                        onOpen = onOpen,
                                        startIndex = if (row.key == targetRow) targetIndex else 0,
                                        focusRequester = if (row.key == targetRow) restore else null,
                                        focusIndex = targetIndex,
                                        scrollKey = if (row.key == targetRow) topRequest else 0,
                                        // Calm Home D4 (Ben 2026-12-02): the rows you're not on are a little darker
                                        dim = { rowsHaveFocus && focusedKey != null && focusedKey != row.key },
                                        onUp = if (opened?.row == row.key) ({ playFocus.tryRequestFocus() }) else null,
                                        onClick = { openCard(row, it) },
                                        onSeeAll = { onSeeAll(row) },
                                        onFocus = { index, item ->
                                            focused.value = item
                                            focusedKey = row.key
                                            viewModel.focusedRow = row.key
                                            viewModel.focusedIndex = index
                                            // Moving on to another row closes the opened title
                                            if (opened != null && opened?.row != row.key) opened = null
                                        },
                                    )
                                }
                            }
                        }
                    }
                    // (Ben 2026-11-18: the "Can't decide?" pickers are gone everywhere)
                }
            }
        }
        if (dockShown) {
            ShownDock(
                shown = shownState,
                onPage = onPage,
                playFocus = playFocus,
                viewModel = viewModel,
                modifier =
                    Modifier
                        .padding(top = topHeight - DOCK_RISE)
                        .fillMaxWidth()
                        .graphicsLayer { alpha = slide.value }
                        .onFocusChanged { dockHasFocus = it.hasFocus },
            )
        }
    }
}

/** New UI 1: the buttons and episodes of the opened title. It follows [shown], so only this part changes as you flip. */
@Composable
private fun ShownDock(
    shown: State<BaseItem?>,
    onPage: Set<UUID>,
    playFocus: FocusRequester,
    viewModel: DoorViewModel,
    modifier: Modifier,
) {
    val item = shown.value?.takeIf { it.id in onPage && it.opensInPlace() } ?: return
    val model: TitleOpenViewModel = hiltViewModel(key = "open-${viewModel.pageKey}")
    val story: StoryViewModel = hiltViewModel(key = "open-story-${viewModel.pageKey}")
    // Closed for good, not just hidden behind the video it is playing
    DisposableEffect(model) { onDispose { if (viewModel.opened.value == null) model.close() } }
    OpenTitleDock(
        card = item,
        pinned = viewModel.focusedRow == DoorViewModel.HOLIDAY && item.type == BaseItemKind.EPISODE,
        model = model,
        story = story,
        playFocus = playFocus,
        side = SIDE,
        modifier = modifier,
    )
}

/** The art of the poster you stopped on (the first poster until you move, or once that title has left the rows) */
@Composable
private fun ShownArt(
    shown: State<BaseItem?>,
    onPage: Set<UUID>,
    first: BaseItem?,
    pageHeight: Dp,
    onBright: (Boolean) -> Unit,
    shadeFrom: Float,
    big: Boolean,
    open: () -> Float,
) {
    val item = shown.value?.takeIf { it.id in onPage } ?: first
    DoorArt(item = item, pageHeight = pageHeight, onBright = onBright, shadeFrom = shadeFrom, big = big, open = open)
}

/** The words about the poster you stopped on (the name follows [name], the poster you're on right now) */
@Composable
private fun ShownInfo(
    name: State<BaseItem?>,
    shown: State<BaseItem?>,
    onPage: Set<UUID>,
    first: BaseItem?,
    easy: Boolean,
    brightArt: Boolean,
    modifier: Modifier,
    tight: Boolean = false,
) {
    val item = shown.value?.takeIf { it.id in onPage } ?: first
    if (item == null) {
        TopWaiting(modifier)
        return
    }
    val now = name.value?.takeIf { it.id in onPage } ?: item
    DoorInfo(
        item = item,
        easy = easy,
        brightArt = brightArt,
        modifier = modifier,
        name = now.title.orEmpty(),
        gap = if (tight) 4.dp else 6.dp,
        // New UI 1: a third line of story, in the space left of the picture (two when the name itself takes two)
        storyLines = if (easy || now.title.orEmpty().length > TWO_LINE_NAME) 2 else 3,
        storyWidth = STORY_WIDTH,
    )
}

/**
 * Calm H13 (Ben 2026-12-02): while Home loads, dark grey bars stand where the name, facts and story will be, in the
 * page's own shape. No spinner, nothing moving.
 */
@Composable
internal fun TopWaiting(modifier: Modifier) {
    val shape = BenflixShapes.Card
    Column(verticalArrangement = Arrangement.spacedBy(12.dp), modifier = modifier) {
        listOf(300.dp to 34.dp, 240.dp to 16.dp, 120.dp to 14.dp, 420.dp to 14.dp, 360.dp to 14.dp).forEach { (w, h) ->
            Box(Modifier.width(w).height(h).background(BenflixColors.Raised, shape))
        }
    }
}

/** A row on the page: one that has loaded, or a grey placeholder for one still loading */
internal sealed interface DoorEntry {
    val key: String

    data class Real(
        val row: DoorRowData,
    ) : DoorEntry {
        override val key get() = row.key
    }

    data class Waiting(
        override val key: String,
    ) : DoorEntry
}

/**
 * Ben: grey placeholder rows hold each row's place until it loads, so rows don't pop in above
 * each other. A row that turns out empty just goes away. Same key as the real row, so it swaps in place.
 */
internal fun DoorPageState.entries(): List<DoorEntry> {
    if (order.isEmpty()) {
        // Before the door knows its rows (it's still finding the libraries): a few grey rows
        return if (!loaded && rows.isEmpty()) List(WAITING_ROWS) { DoorEntry.Waiting("waiting-$it") } else rows.map { DoorEntry.Real(it) }
    }
    val byKey = rows.associateBy { it.key }
    return order.mapNotNull { key ->
        byKey[key]?.let { DoorEntry.Real(it) }
            ?: if (key in pending) DoorEntry.Waiting(key) else null
    }
}

/** A grey row shaped like a row of posters: a short bar for the name, then grey cards. Not focusable. */
@Composable
internal fun WaitingRow(
    posterWidth: Dp,
    showName: Boolean,
    side: Dp = SIDE,
) {
    val shape = BenflixShapes.Card
    Column(modifier = Modifier.fillMaxWidth()) {
        Box(
            Modifier
                .padding(start = side, bottom = 8.dp)
                .width(140.dp)
                .height(18.dp)
                .background(BenflixColors.PanelHigh, BenflixShapes.Small),
        )
        Row(
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            // Wider than the screen on purpose, like a real row; the cards past the edge just aren't seen
            modifier = Modifier.padding(start = side).wrapContentWidth(Alignment.Start, unbounded = true),
        ) {
            repeat(WAITING_CARDS) {
                Column {
                    Box(
                        Modifier
                            .width(posterWidth)
                            .height(posterWidth / POSTER_RATIO)
                            .background(BenflixColors.Raised, shape),
                    )
                    if (showName) {
                        Spacer(Modifier.height(6.dp))
                        Box(
                            Modifier
                                .width(posterWidth * 0.7f)
                                .height(12.dp)
                                .background(BenflixColors.Raised, BenflixShapes.Small),
                        )
                    }
                }
            }
        }
    }
}

/** The day over a Coming up cover, standing on its piece of the line that runs through the whole row */
@Composable
private fun DayOver(
    day: String,
    at: Int,
    of: Int,
    width: Dp,
) {
    val color = lerp(Glowfin.Violet, Glowfin.Aqua, if (of < 2) 1f else at / (of - 1f))
    Text(
        text = day,
        color = BenflixColors.Text,
        fontSize = BenflixType.small,
        fontWeight = FontWeight.Medium,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
        modifier =
            Modifier
                .padding(bottom = 8.dp)
                .width(width)
                .drawBehind {
                    val y = size.height
                    // (on to the next cover's piece, so it is one line; the last one stops with its cover)
                    val end = size.width + if (at < of - 1) COVER_GAP.toPx() else 0f
                    drawLine(color, Offset(0f, y), Offset(end, y), strokeWidth = 2.dp.toPx())
                    drawCircle(color, radius = 4.dp.toPx(), center = Offset(4.dp.toPx(), y))
                }.padding(bottom = 7.dp),
    )
}

/** One row: medium white name, then posters, ending in "See all" when there is more */
@OptIn(ExperimentalFoundationApi::class)
@Composable
internal fun DoorRow(
    row: DoorRowData,
    posterWidth: Dp,
    showName: Boolean,
    startIndex: Int,
    focusRequester: FocusRequester?,
    focusIndex: Int,
    onClick: (BaseItem) -> Unit,
    onSeeAll: () -> Unit,
    onFocus: (Int, BaseItem) -> Unit,
    modifier: Modifier = Modifier,
    side: Dp = SIDE,
    /** The remote is on a title to ask for (it isn't one of your own, so [onFocus] can't name it) */
    onFocusAsk: (DiscoverItem) -> Unit = {},
    /** Changes when Back sends you to the top: the row scrolls back to the card focus goes to */
    scrollKey: Int = 0,
    /** Request cards (Trending, not on Glowfin) open their own page */
    onOpen: (Destination) -> Unit = {},
    /** Calm Home D4: true while the remote is on another row (looked at only while drawing) */
    dim: (() -> Boolean)? = null,
    /** How much darker those rows get, 0 to 1 */
    dimBy: Float = DIM_POSTERS,
    /** Finish B4: how wide a Keep watching or Up next card is here (the TV's size unless the page says) */
    wideWidth: Dp = WIDE_CARD_WIDTH,
    /** New UI 1: a title of this row is open, so Up goes to its buttons (not to the row above, which would close it) */
    onUp: (() -> Boolean)? = null,
) {
    val isTv = rememberIsTv()
    val wideHeight = if (wideWidth == WIDE_CARD_WIDTH) WIDE_CARD_HEIGHT else wideWidth * WIDE_RATIO
    val listState =
        rememberLazyListState(
            // The next few posters along the row are built (and their pictures asked for) before you reach them
            cacheWindow = LazyLayoutCacheWindow(aheadFraction = POSTERS_AHEAD, behindFraction = POSTERS_BEHIND),
            initialFirstVisibleItemIndex = startIndex.coerceIn(0, (row.items.size - 1).coerceAtLeast(0)),
        )
    LaunchedEffect(scrollKey) {
        if (scrollKey > 0) listState.scrollToItem(focusIndex.coerceIn(0, (row.items.size - 1).coerceAtLeast(0)))
    }
    // Full check 2D (Ben 2026-12-21): what you just watched moves to the front of Keep watching, but the row stayed
    // scrolled where it was, so the card you're on sat half under the side menu. When a row's order changes, it slides
    // to the card the remote is on.
    var lastLit by rememberSaveable { mutableStateOf<String?>(null) }
    val order = remember(row.items) { row.items.map { it.id }.hashCode() }
    var lastOrder by rememberSaveable { mutableIntStateOf(order) }
    LaunchedEffect(order) {
        if (order != lastOrder) {
            lastOrder = order
            val lit = row.items.indexOfFirst { it.id.toString() == lastLit }
            if (isTv && lit >= 0) listState.scrollToItem(lit)
        }
    }
    // Up and Down come back to the poster you were on in this row (the first one when the row is new to you)
    val spot = rememberRowSpot(startIndex)
    val rowNameSize = if (showName) BenflixType.lead else BenflixType.rowName
    // TV: the row name always comes into view with the posters (Ben: the Top 10 name was cut off)
    Column(
        modifier =
            modifier
                .fillMaxWidth()
                .scrollAsOneBlock()
                .focusProperties {
                    onEnter = {
                        if (LastRemoteKey.upDownJustNow()) spot.land()
                    }
                }.then(if (onUp != null) Modifier.onArrow(Key.DirectionUp, onUp) else Modifier),
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.padding(start = side, end = side, bottom = 8.dp),
        ) {
            Text(
                text =
                    if (row.note == null) {
                        androidx.compose.ui.text
                            .AnnotatedString(row.title)
                    } else {
                        androidx.compose.ui.text.buildAnnotatedString {
                            append(row.title)
                            // Famous lists: the count in the small grey style, after the same row name every row has
                            withStyle(
                                androidx.compose.ui.text.SpanStyle(
                                    color = BenflixColors.Muted,
                                    fontSize = BenflixType.small,
                                    fontWeight = FontWeight.Medium,
                                ),
                            ) { append("   ${row.note}") }
                        }
                    },
                color = BenflixColors.Text,
                // Calm H5 (Ben 2026-12-02): row names in medium, not bold
                fontSize = rowNameSize,
                lineHeight = rowNameSize * 1.25f,
                fontWeight = FontWeight.Medium,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier =
                    Modifier
                        .weight(1f)
                        .then(if (dim != null) Modifier.graphicsLayer { alpha = if (dim()) DIM_NAME else 1f } else Modifier),
            )
            // Better rows (Ben 2026-12-26): a finger doesn't have to swipe past twenty covers for the rest
            if (row.seeAll && !isTv) {
                Text(
                    text = "See all",
                    color = Glowfin.Aqua,
                    fontSize = BenflixType.small,
                    fontWeight = FontWeight.Medium,
                    maxLines = 1,
                    modifier = Modifier.clickable(onClick = onSeeAll).padding(start = 12.dp),
                )
            }
        }
        // TV: the row keeps a little room under its posters for the logo stripes. That room sits in the gap that was
        // already between rows (the row still reports its old height), so no row moved.
        val stripes = !showName
        val room = if (stripes) FocusStripesRoom else 0.dp
        // Finish W1 + B4 (Ben 2026-12-15): Keep watching and Up next are wide cards with the show's wallpaper, on TV
        // and on phones and tablets (both pass showName = false); Kids keeps its tall covers
        val wide = !showName && !KidsLook.on && row.style == DoorRowStyle.POSTERS && row.key in WIDE_ROWS
        LazyRow(
            state = listState,
            contentPadding = PaddingValues(start = side, end = side, bottom = room),
            modifier =
                Modifier
                    .layout { measurable, constraints ->
                        val placeable = measurable.measure(constraints)
                        layout(placeable.width, (placeable.height - room.roundToPx()).coerceAtLeast(0)) { placeable.place(0, 0) }
                    }.then(
                        if (dim != null) {
                            // One layer over the whole row, not a filter on every poster (cheap on the TCL). It's the page's
                            // own colour, so only the posters go darker. Black showed as a box around them (full check 1D)
                            Modifier.drawWithContent {
                                drawContent()
                                if (dim()) drawRect(HomeLight.over(BenflixColors.Tray).copy(alpha = dimBy))
                            }
                        } else {
                            Modifier
                        },
                    ),
            // Glowfin T1: each Top 10 number has its own box beside its poster, so the posters keep a gap too
            horizontalArrangement = Arrangement.spacedBy(if (row.style == DoorRowStyle.TOP10) 14.dp else COVER_GAP),
        ) {
            if (row.style == DoorRowStyle.DISCOVER) {
                itemsIndexed(row.discover, key = { _, it -> "d-${it.type}-${it.id}" }) { index, item ->
                    com.github.damontecres.wholphin.ui.cards.DiscoverItemCard(
                        item = item,
                        onClick = { onOpen(item.destination) },
                        onLongClick = {},
                        width = posterWidth,
                        cornerNote = if (row.askNote && item.jellyfinItemId == null) "Ask for it" else null,
                        modifier =
                            Modifier.onFocusChanged { if (it.hasFocus) onFocusAsk(item) }.then(
                                if (focusRequester != null && index == focusIndex.coerceAtMost(row.discover.size - 1)) {
                                    Modifier.rowSpot(spot, index).focusRequester(focusRequester)
                                } else {
                                    Modifier.rowSpot(spot, index)
                                },
                            ),
                    )
                }
            }
            itemsIndexed(row.items, key = { _, it -> it.id.toString() }) { index, item ->
                val mod =
                    if (focusRequester != null && index == focusIndex.coerceAtMost(row.items.size - 1)) {
                        Modifier.rowSpot(spot, index).focusRequester(focusRequester)
                    } else {
                        Modifier.rowSpot(spot, index)
                    }
                if (wide) {
                    DoorWideCard(
                        item = item,
                        onClick = {
                            holidayPick(row, item)
                            onClick(item)
                        },
                        onFocus = {
                            holidayChain(row, item)
                            lastLit = item.id.toString()
                            onFocus(index, item)
                        },
                        modifier = mod,
                        stripes = stripes,
                        width = wideWidth,
                        height = wideHeight,
                        note = row.chips[item.id.toString()],
                    )
                } else if (row.style == DoorRowStyle.TOP10) {
                    DoorTop10Poster(
                        rank = index + 1,
                        item = item,
                        width = posterWidth,
                        showName = showName,
                        onClick = {
                            HolidayQueue.clear()
                            onClick(item)
                        },
                        onFocus = {
                            lastLit = item.id.toString()
                            onFocus(index, item)
                        },
                        modifier = mod,
                        stripes = stripes,
                    )
                } else {
                    // (worked out once per poster, not on every redraw of the row)
                    val dateChip =
                        row.chips[item.id.toString()]
                            ?: if (row.dates.isEmpty()) {
                                null
                            } else {
                                remember(
                                    row.dates,
                                    item.id,
                                ) { releasedChip(row.dates[item.id.toString()]) }
                            }
                    val cover: @Composable () -> Unit = {
                        DoorPoster(
                            item = item,
                            width = posterWidth,
                            showName = showName,
                            onClick = {
                                holidayPick(row, item)
                                onClick(item)
                            },
                            onFocus = {
                                holidayChain(row, item)
                                lastLit = item.id.toString()
                                onFocus(index, item)
                            },
                            modifier = mod,
                            stripes = stripes,
                            dateChip = dateChip,
                        )
                    }
                    // Coming up and Airing this season: the day it comes stands over the cover, on one line that goes
                    // through the row (a cover whose day isn't known keeps the line, so they all stand level)
                    if (row.days.isEmpty()) {
                        cover()
                    } else {
                        Column {
                            DayOver(day = row.days[item.id.toString()].orEmpty(), at = index, of = row.items.size, width = posterWidth)
                            cover()
                        }
                    }
                }
            }
            if (row.seeAll) {
                item(key = "see-all") {
                    // (in a wide row the tile is as tall as the wide cards, so the row keeps one height)
                    SeeAllTile(width = if (wide) wideHeight * POSTER_RATIO else posterWidth, onClick = onSeeAll)
                }
            }
        }
    }
}

/**
 * Ben 2026-12-02: picking (or landing on) a title in the holiday row lines up the rest of the row to play after it;
 * picking anything in another row ends that
 */
private fun holidayChain(
    row: DoorRowData,
    item: BaseItem,
) {
    if (row.key == DoorViewModel.HOLIDAY) HolidayQueue.choose(row.items, item) else HolidayQueue.clear()
}

/**
 * Ben 2026-12-19: pressing a show's Christmas special in the holiday row opens the show on that episode: the episode
 * row starts on it and Play plays it (not the show's next episode)
 */
private fun holidayPick(
    row: DoorRowData,
    item: BaseItem,
) {
    holidayChain(row, item)
    if (row.key == DoorViewModel.HOLIDAY && item.type == BaseItemKind.EPISODE) {
        com.github.damontecres.wholphin.services.ClickedEpisode
            .pin(item.data)
    }
}

/** "1h 52m" */
fun lengthText(length: Duration): String {
    val minutes = length.inWholeMinutes
    return if (minutes >= 60) "${minutes / 60}h ${minutes % 60}m" else "${minutes}m"
}

@Composable
internal fun PhoneDoor(
    state: DoorPageState,
    easy: Boolean,
    viewModel: DoorViewModel,
    frame: DoorFrameState,
    onClick: (BaseItem) -> Unit,
    onSeeAll: (DoorRowData) -> Unit,
    onOpen: (Destination) -> Unit,
    modifier: Modifier,
) {
    // Ben: open at the very top. The picked card and rows load in one by one; until you touch the
    // page, go back to the top whenever something new arrives above what's showing.
    val columnState = rememberLazyListState()
    var touched by remember { mutableStateOf(false) }
    val topKey = state.rows.firstOrNull()?.key
    LaunchedEffect(topKey) {
        if (!touched && topKey != null) columnState.scrollToItem(0)
    }
    val scope = rememberCoroutineScope()
    // New UI 1 (Ben 2026-12-21): a tap opens the title right under its row. Another tap on it, Close or Back shuts it.
    var opened by viewModel.opened
    BackHandler(enabled = opened != null) { opened = null }
    val openAt = opened?.let { at -> state.entries().indexOfFirst { it.key == at.row } } ?: -1
    LaunchedEffect(opened) {
        // The row goes to the top, so the panel under it has the screen
        if (openAt >= 0) columnState.animateScrollToItem(openAt)
    }
    LaunchedEffect(Unit) { snapshotFlow { columnState.firstVisibleItemIndex == 0 }.collect { frame.atTop = it } }
    frame.toTop = { scope.launch { columnState.animateScrollToItem(0) } }
    BoxWithConstraints(modifier = modifier.fillMaxSize().onFirstUserMove { touched = true }) {
        // About 3.5 posters across on a phone; tablets and sideways phones fit more across instead of bigger ones
        val across =
            if (easy) {
                maxOf(2.6f, maxWidth / PHONE_EASY_POSTER)
            } else {
                maxOf(3.5f, maxWidth / PHONE_POSTER)
            }
        val posterWidth = ((maxWidth - PHONE_SIDE - 12.dp * 3) / across).coerceAtLeast(72.dp)
        // Finish B4 (Ben 2026-12-15): one wide Keep watching card and a bit of the next across a phone, so you can
        // see the row goes on; tablets and sideways phones stop at 300 and fit more across instead
        val wideWidth = minOf(maxWidth * PHONE_WIDE_ACROSS, PHONE_WIDE_MOST)
        // Tablets and sideways phones: the header (and the tabs) sit over the page, so the rows start under them.
        // 0 on phones held upright, where the tabs are laid out above the page.
        val underHeader = LocalTopBarOverlap.current
        // Glowfin new look (Ben 2026-11-22): no picture at the top on phones and tablets held upright. The rows
        // start right under the tabs (a tap opens the title's own page, with its big art, anyway).
        Column(Modifier.fillMaxSize()) {
            LazyColumn(
                state = columnState,
                contentPadding = PaddingValues(top = underHeader + 4.dp, bottom = 32.dp),
                verticalArrangement = Arrangement.spacedBy(18.dp),
                modifier = Modifier.fillMaxWidth().weight(1f),
            ) {
                state.entries().forEach { entry ->
                    val row = (entry as? DoorEntry.Real)?.row
                    item(key = entry.key) {
                        if (row == null) {
                            WaitingRow(posterWidth = posterWidth, showName = false, side = PHONE_SIDE)
                            return@item
                        }
                        Column {
                            DoorRow(
                                row = row,
                                posterWidth = posterWidth,
                                // Cover art only, no names under the posters (Ben 2026-11-22)
                                showName = false,
                                onOpen = onOpen,
                                startIndex = 0,
                                focusRequester = null,
                                focusIndex = 0,
                                onClick = { item ->
                                    val at = OpenedCard(row.key, item.id)
                                    if (easy || KidsLook.on || !item.opensInPlace()) {
                                        onClick(item)
                                    } else {
                                        opened = if (opened == at) null else at
                                    }
                                },
                                onSeeAll = { onSeeAll(row) },
                                onFocus = { _, _ -> },
                                side = PHONE_SIDE,
                                wideWidth = wideWidth,
                            )
                            val card = opened?.takeIf { it.row == row.key }?.let { at -> row.items.firstOrNull { it.id == at.id } }
                            AnimatedVisibility(
                                visible = card != null,
                                enter = expandVertically(BenflixMotion.enter()) + fadeIn(BenflixMotion.enter()),
                                exit = shrinkVertically(BenflixMotion.exit()) + fadeOut(BenflixMotion.exit()),
                            ) {
                                // (the last title keeps showing while the panel closes)
                                val last = remember { mutableStateOf(card) }
                                if (card != null) last.value = card
                                val showing = last.value ?: return@AnimatedVisibility
                                val model: TitleOpenViewModel = hiltViewModel(key = "open-${viewModel.pageKey}")
                                val story: StoryViewModel = hiltViewModel(key = "open-story-${viewModel.pageKey}")
                                OpenTitlePanel(
                                    card = showing,
                                    pinned = row.key == DoorViewModel.HOLIDAY && showing.type == BaseItemKind.EPISODE,
                                    model = model,
                                    story = story,
                                    side = PHONE_SIDE,
                                    onClose = { opened = null },
                                    modifier = Modifier.padding(top = 14.dp),
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

/** Nothing in this door yet: a short note (and Try again when the server can't be reached) */
@Composable
internal fun EmptyDoor(
    name: String,
    offline: Boolean,
    onRetry: () -> Unit,
    modifier: Modifier,
) {
    val retryFocus = remember { FocusRequester() }
    LaunchedEffect(offline) { if (offline) retryFocus.tryRequestFocus() }
    EmptyPage(
        icon = if (offline) BenflixIcon.WARNING else BenflixIcon.FILM,
        // Ben 2026-11-22: Tower may just be restarting (Server > Health starts it again by itself after a crash)
        title = if (offline) "Tower is restarting or offline" else "Nothing in $name yet",
        line =
            if (offline) {
                "If it's restarting, it's back in a few minutes. Away from home? Check the internet too."
            } else {
                "Once Tower has some, they show up here."
            },
        modifier = modifier,
        art =
            if (offline) {
                SectionArt.OFF
            } else {
                BenflixDoor.entries.firstOrNull { it.title == name }?.sectionArt() ?: SectionArt.HOME
            },
    ) {
        MusicButton(
            label = "Try again",
            icon = BenflixIcon.REFRESH,
            onClick = onRetry,
            primary = true,
            modifier = Modifier.focusRequester(retryFocus),
        )
    }
}

/** TV side margin. Ben 2026-11-18: the page starts right next to the side menu (was 48dp, a big empty gap) */
private val SIDE = 16.dp

private val PHONE_SIDE = BenflixSpace.phoneEdge

/** About how wide a poster is on a tablet or a phone turned sideways (more fit across, none get huge) */
private val PHONE_POSTER = 132.dp
private val PHONE_EASY_POSTER = 170.dp

/** How much of the screen the top (the words about the card you're on) takes, from the very top */
private const val TOP_SHARE = 0.52f

/** Calm H7 + H14: the facts, story and picture wait this long after you stop, then change together */
private const val REST_DELAY_MS = 350L

/** Finish B4: a wide card's shape, how much of a phone's width one takes, and the widest it gets on a tablet */
private const val WIDE_RATIO = 9f / 16f
private const val PHONE_WIDE_ACROSS = .74f
private val PHONE_WIDE_MOST = 300.dp

/** Finish W1: the rows that are wide cards */
private val WIDE_ROWS = setOf(DoorViewModel.KEEP, DoorViewModel.NEXT_UP)

/** The space between two covers in a row */
private val COVER_GAP = 12.dp

/** Calm D4: how much the rows you're not on are darkened, and their names */
private const val DIM_POSTERS = .5f
private const val DIM_NAME = .5f

/** New UI 1: how much of a 540 tall TV the words take before the first row's name (its covers start 36 lower) */
private val TV_HEIGHT = 540.dp
private val TOP_ROOM = 264.dp
private val TOP_ROOM_MIN = 232.dp
private val TOP_ROOM_MAX = 360.dp
private const val TOP_EXTRA = .4f

/** New UI 1: the words start here on every browsing page, right under the tabs' line */
private val WORDS_TOP = 64.dp

/** The story stops where the picture starts to clear, and a name longer than this takes two lines */
private val STORY_WIDTH = 430.dp
private const val TWO_LINE_NAME = 36

/** New UI 1: how far the rows slide down for an opened title, and how far above the row's name its buttons start */
private val OPEN_SLIDE = 152.dp
private val DOCK_RISE = 16.dp
private const val OPEN_FOCUS_RETRY_MS = 40L

/** The gap between rows on TV */
private val ROW_GAP = 14.dp

private const val FIRST_FOCUS_WAIT_MS = 4_000L

/** How often, and how many times, the door asks again for the focus to land on the first card (2 seconds in all) */
private const val FIRST_FOCUS_RETRY_MS = 100L
private const val FIRST_FOCUS_TRIES = 20
private const val WAITING_ROWS = 3
private const val WAITING_CARDS = 9
private const val FOCUS_SETTLE_MS = 80L

/** How much is built ahead of time, as a share of what is on screen (rows up and down, posters along a row) */
private const val ROWS_AHEAD = 2f
private const val ROWS_BEHIND = 1f
private const val POSTERS_AHEAD = .5f
private const val POSTERS_BEHIND = .25f
