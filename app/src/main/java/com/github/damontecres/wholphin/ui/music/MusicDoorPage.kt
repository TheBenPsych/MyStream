package com.github.damontecres.wholphin.ui.music

import androidx.activity.compose.BackHandler
import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.tween
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.LocalBringIntoViewSpec
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.wrapContentHeight
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.LifecycleStartEffect
import androidx.tv.material3.Text
import com.github.damontecres.wholphin.data.model.BaseItem
import com.github.damontecres.wholphin.preferences.UserPreferences
import com.github.damontecres.wholphin.ui.LocalImageUrlService
import com.github.damontecres.wholphin.ui.cards.LocalCardNamesOff
import com.github.damontecres.wholphin.ui.components.BenflixIcon
import com.github.damontecres.wholphin.ui.components.StillPosters
import com.github.damontecres.wholphin.ui.door.CoverDoorTop
import com.github.damontecres.wholphin.ui.door.CoverTopWords
import com.github.damontecres.wholphin.ui.door.DOOR_HOME
import com.github.damontecres.wholphin.ui.door.DoorFrame
import com.github.damontecres.wholphin.ui.door.DoorMemory
import com.github.damontecres.wholphin.ui.door.DoorSection
import com.github.damontecres.wholphin.ui.door.HereBack
import com.github.damontecres.wholphin.ui.door.HereCard
import com.github.damontecres.wholphin.ui.door.HereDock
import com.github.damontecres.wholphin.ui.door.HereOpen
import com.github.damontecres.wholphin.ui.door.HerePanel
import com.github.damontecres.wholphin.ui.door.coverTopHeight
import com.github.damontecres.wholphin.ui.door.doorTag
import com.github.damontecres.wholphin.ui.door.hereCard
import com.github.damontecres.wholphin.ui.door.hereRows
import com.github.damontecres.wholphin.ui.door.rememberDoorFrameState
import com.github.damontecres.wholphin.ui.door.rememberHere
import com.github.damontecres.wholphin.ui.main.DoorWipe
import com.github.damontecres.wholphin.ui.nav.Destination
import com.github.damontecres.wholphin.ui.nav.LocalTopBarOverlap
import com.github.damontecres.wholphin.ui.theme.BenflixColors
import com.github.damontecres.wholphin.ui.theme.BenflixDoor
import com.github.damontecres.wholphin.ui.theme.BenflixShapes
import com.github.damontecres.wholphin.ui.theme.BenflixSpace
import com.github.damontecres.wholphin.ui.theme.BenflixType
import com.github.damontecres.wholphin.ui.theme.Glowfin
import com.github.damontecres.wholphin.ui.theme.GlowfinDisplayFont
import com.github.damontecres.wholphin.ui.theme.KidsLook
import com.github.damontecres.wholphin.ui.touch.rememberIsTv
import com.github.damontecres.wholphin.ui.tryRequestFocus
import com.github.damontecres.wholphin.ui.util.LastRemoteKey
import com.github.damontecres.wholphin.ui.util.ScrollToTopBringIntoViewSpec
import com.github.damontecres.wholphin.ui.util.itemsIndexed
import com.github.damontecres.wholphin.ui.util.onFirstUserMove
import com.github.damontecres.wholphin.ui.util.rememberCoverRowSpec
import com.github.damontecres.wholphin.ui.util.scrollAsOneBlock
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.collectLatest
import org.jellyfin.sdk.model.api.BaseItemKind
import org.jellyfin.sdk.model.extensions.ticks
import org.jellyfin.sdk.model.serializer.toUUIDOrNull

/**
 * Glowfin Music (Ben's M1 pick, Nov 2026): the same word tabs as Movies and Shows along the top: For you,
 * Albums, Artists, Playlists, Songs. For you: on TV and wide screens a top area that describes the card you're
 * on (what the lit mix is), with its cover fading in on the right; then Made for you, Your playlists (Liked
 * songs first, Ask for music and Import at the end) and a few more rows. Phones: the same tabs and rows.
 * Easy read: just Made for you and Your playlists, bigger. Ask for music opens over the page; Back closes it.
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun MusicDoorPage(
    preferences: UserPreferences,
    onClearBackdrop: () -> Unit,
    modifier: Modifier = Modifier,
    viewModel: MusicDoorViewModel = hiltViewModel(),
) {
    LaunchedEffect(Unit) { onClearBackdrop() }
    LifecycleStartEffect(Unit) {
        viewModel.start()
        onStopOrDispose { }
    }
    val state by viewModel.state.collectAsState()
    LaunchedEffect(state.loaded || state.rows.isNotEmpty()) {
        if (state.loaded || state.rows.isNotEmpty()) DoorWipe.ready()
    }
    val isTv = rememberIsTv()
    val config = LocalConfiguration.current
    val wide = isTv || config.screenWidthDp > config.screenHeightDp
    val onTile: (MusicTile) -> Unit = { tile ->
        val nav = viewModel.navigationManager
        when (tile) {
            is MusicTile.Mix -> {
                nav.navigateTo(Destination.MusicList("mix", tile.mix.key, tile.mix.name))
            }

            is MusicTile.Item -> {
                nav.navigateTo(tile.item.destination())
            }

            is MusicTile.Liked -> {
                nav.navigateTo(Destination.MusicList("liked", title = "Liked songs"))
            }

            MusicTile.Ask -> {
                MusicPlaceNav.openAsk()
            }

            is MusicTile.SeeAll -> {
                if (tile.kind == IMPORT_KIND) {
                    MusicPlaceNav.openAsk(import = true)
                } else {
                    nav.navigateTo(Destination.MusicList(tile.kind, title = tile.title))
                }
            }

            is MusicTile.Browse -> {
                nav.navigateTo(Destination.MusicList("themes", tile.group, tile.title))
            }

            MusicTile.AllSongs -> {
                nav.navigateTo(Destination.MusicList("songs", title = "All songs"))
            }
        }
    }
    val overlap = LocalTopBarOverlap.current

    // Ask for music (or Import a playlist) sits over the Music page; Back goes back to the tabs
    val ask = MusicPlaceNav.ask
    if (ask != null) {
        BackHandler { MusicPlaceNav.ask = null }
        Box(
            modifier
                .fillMaxSize()
                .padding(top = if (wide) overlap else 0.dp, start = if (wide) side(true) else 0.dp),
        ) {
            com.github.damontecres.wholphin.ui.discover
                .MusicShelf()
        }
        return
    }

    val frame = rememberDoorFrameState(BenflixDoor.MUSIC)
    // Ben: opened again within 10 minutes, the door comes back on the card you were on
    remember(viewModel) {
        DoorMemory.recall(BenflixDoor.MUSIC)?.let { spot ->
            val row = spot.row
            val asIndex = row?.toIntOrNull()
            if (asIndex != null) viewModel.lastRow = asIndex.coerceAtLeast(0) else viewModel.lastRowKey = row
            viewModel.lastIndex = spot.index
            // Coming back to the card you were on counts as having moved: rows loading in won't pull you to the top
            if (row != null && (asIndex == null || asIndex > 0 || spot.index > 0)) viewModel.userMoved = true
        }
        true
    }
    DisposableEffect(Unit) {
        onDispose {
            DoorMemory.keep(
                BenflixDoor.MUSIC,
                DoorMemory.Spot(
                    section = frame.section,
                    row = viewModel.lastRowKey ?: viewModel.lastRow.toString(),
                    index = viewModel.lastIndex,
                ),
            )
        }
    }
    val sections = remember { musicSections() }

    if (state.loaded && state.rows.isEmpty()) {
        // New look: the soft picture, one sentence and one white button
        val retry = remember { FocusRequester() }
        com.github.damontecres.wholphin.ui.components.EmptyPage(
            icon = if (state.noMusic) BenflixIcon.NOTE else BenflixIcon.WARNING,
            title = if (state.noMusic) "No music on Glowfin yet" else "Couldn't reach Glowfin",
            line =
                if (state.noMusic) {
                    "Once Tower has a Music library, your songs and playlists show up here."
                } else {
                    "Check the TV is online, then try again."
                },
            modifier = modifier.padding(top = overlap),
            buttons =
                if (state.noMusic) {
                    null
                } else {
                    {
                        MusicButton(
                            "Try again",
                            BenflixIcon.REFRESH,
                            onClick = viewModel::retry,
                            primary = true,
                            modifier = Modifier.focusRequester(retry),
                        )
                    }
                },
        )
        if (!state.noMusic) {
            LaunchedEffect(Unit) {
                delay(80)
                if (isTv) retry.tryRequestFocus()
            }
        }
        return
    }

    // For you (M1): Keep listening, Made for you, Your playlists, then the rest (Artists has its own tab now)
    val rows =
        remember(state.rows, viewModel.isAdmin) {
            val kept = state.rows.filter { it.key != "artists" }
            // New UI 4: every page starts with what you were in the middle of
            val order = listOf("jump", "mixes", "playlists")
            val sorted = kept.sortedBy { r -> order.indexOf(r.key).let { if (it < 0) order.size else it } }
            sorted.map { r ->
                if (r.key == "playlists") {
                    // Ask for music and Import a playlist (Ben only, like Requests) at the end of Your playlists
                    val import: List<MusicTile> = if (viewModel.isAdmin) listOf(MusicTile.SeeAll(IMPORT_KIND, "Import")) else emptyList()
                    r.copy(tiles = r.tiles + MusicTile.Ask + import)
                } else {
                    r
                }
            }
        }
    val cardSize = if (wide) 136.dp else 118.dp
    val firstFocus = remember { FocusRequester() }
    // True while focus is somewhere in the page (not the tabs or the menu)
    var rowsFocused by remember { mutableStateOf(false) }
    val ready = rows.isNotEmpty()
    LaunchedEffect(ready, frame.section) {
        // Focus starts on the first mix; coming Back lands on the card you were on. The cards can take a moment
        // to appear (and the menu may grab focus first), so keep asking for a little while until a card has it.
        // Ben 2026-11-26 (TV): it stops the moment you press a button, so it never pulls you back while you move.
        if (isTv && ready && !rowsFocused && frame.section == DOOR_HOME) {
            val startedAt = android.os.SystemClock.uptimeMillis()
            var steady = 0
            repeat(40) {
                delay(60)
                if (LastRemoteKey.pressAt > startedAt) return@LaunchedEffect
                if (rowsFocused) {
                    if (++steady >= 4) return@LaunchedEffect
                } else {
                    steady = 0
                    firstFocus.tryRequestFocus()
                }
            }
        }
    }

    // New UI 4 (Ben 2026-12-21): albums, mixes and playlists open right here (MusicHere.kt)
    val here = rememberHere(isTv)
    // Back (approved dr-p-back): first up to the first mix, then out of Music
    val listState = rememberLazyListState()
    var topRequest by remember { mutableIntStateOf(0) }
    // The card focus goes back to: the row you were on (found by name, so rows loading in above it don't move
    // you) and the card in your spot. Read again every time the rows change.
    val targetRow =
        viewModel.lastRowKey
            ?.let { key -> rows.indexOfFirst { it.key == key }.takeIf { it >= 0 } }
            ?: viewModel.lastRow.coerceIn(0, (rows.size - 1).coerceAtLeast(0))
    val target = targetRow to viewModel.lastIndex
    LaunchedEffect(Unit) {
        snapshotFlow { listState.firstVisibleItemIndex == 0 }.collect {
            frame.atTop =
                it && viewModel.lastRow <= 0 && viewModel.lastIndex == 0
        }
    }
    frame.toTop = {
        here.close()
        viewModel.lastRow = 0
        viewModel.lastRowKey = null
        viewModel.lastIndex = 0
        frame.atTop = true
        topRequest++
    }
    LaunchedEffect(topRequest) {
        if (topRequest == 0) return@LaunchedEffect
        listState.scrollToItem(0)
        delay(160)
        if (isTv) firstFocus.tryRequestFocus()
    }
    // Ben 2026-11-26 (TV): Music loads its rows one by one, and a row arriving (or a card dropping out) while you
    // moved down could take the focus off the card you were on, so it fell back to the top. Now:
    // before you press anything, a row arriving above goes back to the very top card (like Home);
    // after that, if a row change takes the focus away from the rows, it goes straight back to your row and card.
    var rowsLostFocusAt by remember { mutableStateOf(0L) }
    val firstKey = rows.firstOrNull()?.key
    LaunchedEffect(firstKey) {
        if (!isTv || firstKey == null || viewModel.userMoved || frame.section != DOOR_HOME) return@LaunchedEffect
        listState.scrollToItem(0)
        delay(FOCUS_SETTLE_MS)
        if (!viewModel.userMoved) firstFocus.tryRequestFocus()
    }
    val rowsSignature = rows.map { r -> r.key to r.tiles.map { it.key } }
    LaunchedEffect(rowsSignature) {
        val changedAt = System.currentTimeMillis()
        if (!isTv || frame.section != DOOR_HOME) return@LaunchedEffect
        delay(FOCUS_SETTLE_MS)
        if (!rowsFocused && rowsLostFocusAt >= changedAt - FOCUS_SETTLE_MS) firstFocus.tryRequestFocus()
    }
    // Anything outside this page (an artist page's Ask, the browser) can pick a tab
    DisposableEffect(frame) {
        MusicPlaceNav.frame = frame
        onDispose { if (MusicPlaceNav.frame === frame) MusicPlaceNav.frame = null }
    }
    val pending = MusicPlaceNav.pending
    LaunchedEffect(pending) {
        if (pending != null) {
            MusicPlaceNav.pending = null
            if (sections.any { it.key == pending }) frame.pick(pending)
        }
    }
    LaunchedEffect(frame.section) { MusicPlaceNav.place = frame.section }

    fun isTarget(
        row: Int,
        index: Int,
        size: Int,
    ): Boolean {
        val wantRow = target.first.coerceIn(0, (rows.size - 1).coerceAtLeast(0))
        return row == wantRow && index == target.second.coerceIn(0, (size - 1).coerceAtLeast(0))
    }
    // The card the remote is on: only the top area reads it, so moving along a row doesn't rebuild the page
    val lit = remember { mutableStateOf<MusicTile?>(null) }
    val hereCardOf: (MusicRow, MusicTile) -> HereCard? = { row, tile ->
        if (KidsLook.on || !tile.opensHere()) null else HereCard(row.key, tile.key, line = true)
    }
    val hereOpen: @Composable (HereCard) -> HereOpen? = { card ->
        rows.firstOrNull { it.key == card.row }?.tiles?.firstOrNull { it.key == card.key }?.let { tile ->
            musicHere(tile, onFullPage = { onTile(tile) })
        }
    }
    LaunchedEffect(here.isOpen, here.at) {
        // Phones: the row goes to the top, so the panel under it has the screen
        if (isTv || !here.isOpen) return@LaunchedEffect
        val at = rows.indexOfFirst { it.key == here.at?.row }
        if (at >= 0) listState.animateScrollToItem(at)
    }
    DoorFrame(frame, sections, modifier, ready = state.loaded || ready, tabs = true, tabsInHeader = true) { inner ->
        if (frame.section != DOOR_HOME) {
            MusicSectionPage(frame.section, wide, preferences, inner)
        } else {
            HereBack(here)
            Column(
                inner
                    .fillMaxSize()
                    .onFirstUserMove { viewModel.userMoved = true }
                    .onFocusChanged {
                        if (rowsFocused && !it.hasFocus) rowsLostFocusAt = System.currentTimeMillis()
                        rowsFocused = it.hasFocus
                    },
            ) {
                if (isTv) {
                    MusicTopArea(
                        lit = lit,
                        first = rows.firstOrNull()?.tiles?.firstOrNull(),
                        overlap = LocalTopBarOverlap.current,
                    )
                } else if (wide) {
                    // Glowfin new look: tablets and sideways phones have no top either, the rows start right under
                    // the header and tabs (which sit over the page there)
                    Spacer(Modifier.height(LocalTopBarOverlap.current))
                }
                if (!isTv && rows.isEmpty()) {
                    // Easier to use 11 (Ben 2026-12-26): a phone shows cover shapes while Music is on its way, not
                    // an empty page that looks broken
                    StillPosters(square = true)
                    return@Column
                }
                // Ben 2026-11-21: like Movies, Shows and Books on TV, the row you move to jumps up whole (name and
                // all) right under the top area, so its name is never cut off. Rows still slide sideways as before.
                val defaultSpec = LocalBringIntoViewSpec.current
                // Seen on the robot's TV pictures (2026-12-15): the jump went 4 dp too far, into the list's own top
                // padding. The row you were on then counted as "partly under the top" and was hidden, so Music opened
                // with its first row blank. Rows now stop on the line just under that padding.
                val listTop = if (wide) 4.dp else 10.dp
                val listTopPx = with(LocalDensity.current) { listTop.toPx() }
                val toTop = remember(listTopPx) { ScrollToTopBringIntoViewSpec(listTopPx) }
                // The row the remote is on: whatever the scrolling does, that one always stays drawn
                var litRow by remember { mutableStateOf<String?>(null) }
                CompositionLocalProvider(
                    LocalBringIntoViewSpec provides if (isTv) toTop else defaultSpec,
                    // Glowfin new look: cover art only in the rows (the top says what the card is)
                    LocalCardNamesOff provides true,
                ) {
                    if (isTv) HereDock(here, side(true), hereOpen)
                    LazyColumn(
                        state = listState,
                        contentPadding = PaddingValues(top = listTop, bottom = 48.dp),
                        verticalArrangement = Arrangement.spacedBy(if (wide) 26.dp else 20.dp),
                        modifier = Modifier.fillMaxWidth().weight(1f).hereRows(here),
                    ) {
                        rows.forEachIndexed { rowIndex, row ->
                            item(key = row.key) {
                                // Jellyfin feel J1: the highlight stays on the row's left line
                                CompositionLocalProvider(
                                    LocalBringIntoViewSpec provides rememberCoverRowSpec(defaultSpec, side(wide)),
                                ) {
                                    // Design check (Ben 2026-11-24): on TV a row that has scrolled partly up under
                                    // the top is hidden, so no thin strip of covers shows above the row you're on
                                    val underTop by remember(row.key) {
                                        derivedStateOf {
                                            isTv &&
                                                litRow != row.key &&
                                                (
                                                    listState.layoutInfo.visibleItemsInfo
                                                        .firstOrNull { it.key == row.key }
                                                        ?.let { it.offset < -2 } ?: false
                                                )
                                        }
                                    }
                                    Column(Modifier.graphicsLayer { alpha = if (underTop) 0f else 1f }.scrollAsOneBlock()) {
                                        MusicRowName(row.title, Modifier.padding(start = side(wide), bottom = 8.dp))
                                        val rowState = rememberLazyListState()
                                        if (rowIndex == 0) {
                                            LaunchedEffect(topRequest) { if (topRequest > 0) rowState.scrollToItem(0) }
                                        }
                                        LazyRow(
                                            state = rowState,
                                            contentPadding = PaddingValues(horizontal = side(wide)),
                                            horizontalArrangement = Arrangement.spacedBy(14.dp),
                                        ) {
                                            itemsIndexed(row.tiles, key = { _, t -> t.key }) { i, tile ->
                                                MusicTileCard(
                                                    tile = tile,
                                                    size = cardSize,
                                                    onClick = {
                                                        val card = hereCardOf(row, tile)
                                                        if (card != null) here.pick(card, isTv) else onTile(tile)
                                                    },
                                                    onFocus = {
                                                        viewModel.lastRow = rowIndex
                                                        viewModel.lastRowKey = row.key
                                                        viewModel.lastIndex = i
                                                        litRow = row.key
                                                        lit.value = tile
                                                        here.onFocus(row.key, hereCardOf(row, tile))
                                                        frame.atTop = rowIndex == 0 && i == 0
                                                    },
                                                    modifier =
                                                        Modifier
                                                            .hereCard(here, row.key, tile.key)
                                                            .then(
                                                                if (isTarget(rowIndex, i, row.tiles.size)) {
                                                                    Modifier.focusRequester(firstFocus)
                                                                } else {
                                                                    Modifier
                                                                },
                                                            ),
                                                )
                                            }
                                        }
                                        if (!isTv) HerePanel(here, row.key, side(wide), hereOpen)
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

/** A moment for the rows to settle before focus moves (old TVs) */
private const val FOCUS_SETTLE_MS = 80L

/** The Import tile at the end of Your playlists (Ben only): opens Import a playlist on Ask for music */
private const val IMPORT_KIND = "import"

/**
 * Glowfin (M1): the Music tabs, the same everywhere (TV, phones, the browser). New UI 4 (Ben 2026-12-21): For you, All
 * and My List like every page; Albums, Artists, Playlists and Songs are filters inside All. My List is your liked songs.
 */
private fun musicSections(): List<DoorSection> =
    listOf(
        DoorSection(DOOR_HOME, "For you", BenflixIcon.HOME),
        DoorSection(MUSIC_ALBUMS, "Albums", BenflixIcon.NOTE, inAll = true),
        DoorSection(MUSIC_ARTISTS, "Artists", BenflixIcon.PERSON, inAll = true),
        DoorSection(MUSIC_PLAYLISTS, "Playlists", BenflixIcon.LIST, inAll = true),
        DoorSection(MUSIC_SONGS, "Songs", BenflixIcon.HEADPHONES, inAll = true),
        DoorSection(MUSIC_MY_LIST, "My List", BenflixIcon.HEART),
    )

/** A tab other than For you: Albums, Artists, Playlists (Your library) or Songs (every song, A to Z) */
@Composable
private fun MusicSectionPage(
    key: String,
    wide: Boolean,
    preferences: UserPreferences,
    modifier: Modifier,
) {
    when (key) {
        MUSIC_MY_LIST -> {
            MusicCollectionPage(
                kind = CollectionKind.LIKED,
                id = null,
                title = "Liked songs",
                preferences = preferences,
                modifier = modifier,
            )
        }

        MUSIC_SONGS -> {
            MusicCollectionPage(
                kind = CollectionKind.SONGS,
                id = null,
                title = "All songs",
                preferences = preferences,
                modifier = modifier,
            )
        }

        else -> {
            MusicLibraryPlace(
                wide = wide,
                tab = key,
                modifier =
                    modifier.padding(
                        top = if (wide) LocalTopBarOverlap.current else 0.dp,
                        start = if (wide) side(true) else 0.dp,
                    ),
            )
        }
    }
}

/**
 * Glowfin new look (part 3, Ben approved 2026-11-22) on TV and wide screens: the cover of the card you're on stands
 * at the top right with its own colours glowing behind the page, and the words on the left say what it is (name,
 * artist, facts, a small tag), like Home and Movies. It waits half a second after you stop moving, so passing along
 * a row stays smooth on older TVs. Phones have no top: the rows start right under the tabs.
 */
@Composable
private fun MusicTopArea(
    lit: androidx.compose.runtime.State<MusicTile?>,
    first: MusicTile?,
    overlap: Dp,
) {
    var shown by remember { mutableStateOf<MusicTile?>(null) }
    LaunchedEffect(Unit) {
        snapshotFlow { lit.value }.collectLatest { tile ->
            if (tile == null) return@collectLatest
            if (shown != null) delay(TOP_AREA_WAIT_MS)
            shown = tile
        }
    }
    val tile = shown ?: first ?: return
    val glow = rememberCoverGlow(rememberTileGlowUrl(tile), BenflixColors.Music)
    val height = coverTopHeight(LocalConfiguration.current.screenHeightDp.dp, overlap)
    val words = remember(tile) { musicTopWords(tile) }
    CoverDoorTop(
        shown = tile,
        words = words,
        glow = glow,
        height = height,
        overlap = overlap,
        coverRatio = 1f,
        edge = side(true),
    ) { t, m -> TileCover(t, height, m) }
}

/** What the top says: a mix's name and who's in it, an album's name, artist, year, songs and length */
internal fun musicTopWords(tile: MusicTile): CoverTopWords {
    if (tile is MusicTile.Item) {
        val item = tile.item
        val d = item.data
        return when (item.type) {
            BaseItemKind.MUSIC_ALBUM -> {
                CoverTopWords(
                    title = tileName(tile),
                    by = d.albumArtist ?: d.artists?.firstOrNull(),
                    facts =
                        listOfNotNull(
                            "Album",
                            d.productionYear?.toString(),
                            d.childCount?.let { songCount(it) },
                            d.runTimeTicks
                                ?.ticks
                                ?.inWholeMinutes
                                ?.takeIf { it > 0 }
                                ?.let { if (it >= 60) "${it / 60} h ${it % 60} min" else "$it min" },
                        ).joinToString(" · "),
                    tag = doorTag(item),
                )
            }

            else -> {
                CoverTopWords(
                    title = tileName(tile),
                    facts = listOfNotNull(topKicker(tile), musicCardLine(item)).joinToString(" · "),
                    tag = doorTag(item),
                )
            }
        }
    }
    return CoverTopWords(
        title = tileName(tile),
        facts = topLine(tile).orEmpty(),
        tag = topKicker(tile),
    )
}

/** A small copy of the tile's cover to take the glow colours from (a mix uses its first album) */
@Composable
internal fun rememberTileGlowUrl(tile: MusicTile): String? {
    val imageUrlService = LocalImageUrlService.current
    return remember(tile) {
        when (tile) {
            is MusicTile.Item -> {
                imageUrlService.musicCover(tile.item, 64)
            }

            is MusicTile.Mix -> {
                tile.mix.coverAlbumIds
                    .firstOrNull()
                    ?.let { imageUrlService.albumCover(it, 64) }
            }

            is MusicTile.Browse -> {
                tile.coverAlbumIds.firstNotNullOfOrNull { it.toUUIDOrNull() }?.let { imageUrlService.albumCover(it, 64) }
            }

            else -> {
                null
            }
        }
    }
}

/** The small grey line over the name in the top area */
private fun topKicker(tile: MusicTile): String =
    when (tile) {
        is MusicTile.Mix -> {
            when (tile.mix.group) {
                "find" -> "Find new music · songs not on Glowfin yet"
                "" -> "Made for you · new every morning"
                else -> "Playlist by theme · new every morning"
            }
        }

        is MusicTile.Liked -> {
            "Your playlist"
        }

        is MusicTile.Item -> {
            when (tile.item.type) {
                BaseItemKind.MUSIC_ALBUM -> "Album"
                BaseItemKind.MUSIC_ARTIST -> "Artist"
                BaseItemKind.PLAYLIST -> "Your playlist"
                else -> "Music"
            }
        }

        MusicTile.Ask -> {
            "Requests"
        }

        is MusicTile.SeeAll -> {
            if (tile.kind == IMPORT_KIND) "Ben only" else "Music"
        }

        is MusicTile.Browse -> {
            "Browse"
        }

        MusicTile.AllSongs -> {
            "Every song on Glowfin"
        }
    }

/** The line under the name in the top area: who's in a mix, an album's artist and year, how many songs */
private fun topLine(tile: MusicTile): String? =
    when (tile) {
        is MusicTile.Mix -> tile.mix.line

        // DT19: no liked songs yet? Say how to add one instead of "0 songs"
        is MusicTile.Liked -> if (tile.count == 0) "Press the heart on any song to keep it here" else songCount(tile.count)

        is MusicTile.Item -> if (tile.item.type == BaseItemKind.MUSIC_ALBUM) albumLine(tile.item) else musicCardLine(tile.item)

        MusicTile.Ask -> "Songs, albums and playlists Glowfin doesn't have yet"

        is MusicTile.SeeAll -> if (tile.kind == IMPORT_KIND) "Paste a Spotify, Apple Music or YouTube playlist link" else null

        is MusicTile.Browse -> browseLine(tile.group)

        MusicTile.AllSongs -> "A to Z"
    }

private const val TOP_AREA_WAIT_MS = 500L

private fun side(wide: Boolean): Dp = if (wide) BenflixSpace.tvEdge else BenflixSpace.phoneEdge

/** One tile on the Music page, whatever kind it is */
@Composable
fun MusicTileCard(
    tile: MusicTile,
    size: Dp,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    onFocus: (() -> Unit)? = null,
) {
    val imageUrlService = LocalImageUrlService.current
    val px = with(LocalDensity.current) { (size / 2).roundToPx() }
    when (tile) {
        is MusicTile.Item -> {
            MusicCard(item = tile.item, size = size, onClick = onClick, onFocus = onFocus, modifier = modifier)
        }

        is MusicTile.Mix -> {
            val urls = remember(tile.mix.key, px) { tile.mix.coverAlbumIds.map { imageUrlService.albumCover(it, px) } }
            MusicCardFrame(
                name = tile.mix.name,
                line = tile.mix.line,
                size = size,
                onClick = onClick,
                onFocus = onFocus,
                modifier = modifier,
            ) {
                MixCover(name = tile.mix.name, coverUrls = urls, size = size, modifier = Modifier.fillMaxSize(), mix = tile.mix)
            }
        }

        is MusicTile.Liked -> {
            MusicCardFrame(
                name = "Liked songs",
                line = if (tile.count == 0) "No songs yet" else songCount(tile.count),
                size = size,
                onClick = onClick,
                onFocus = onFocus,
                modifier = modifier,
            ) { LikedCover(Modifier.fillMaxSize(), size) }
        }

        MusicTile.Ask -> {
            MusicCardFrame(
                name = "Ask for music",
                line = "Songs, albums, playlists",
                size = size,
                onClick = onClick,
                onFocus = onFocus,
                modifier = modifier,
            ) {
                ActionCover("Ask for music", BenflixIcon.PLUS, Modifier.fillMaxSize())
            }
        }

        is MusicTile.SeeAll -> {
            if (tile.kind == IMPORT_KIND) {
                MusicCardFrame(
                    name = "Import",
                    line = "A playlist from a link",
                    size = size,
                    onClick = onClick,
                    onFocus = onFocus,
                    modifier = modifier,
                ) {
                    ActionCover("Import", BenflixIcon.DOWNLOAD, Modifier.fillMaxSize())
                }
            } else {
                MusicCardFrame(name = "See all", line = null, size = size, onClick = onClick, onFocus = onFocus, modifier = modifier) {
                    ActionCover(tile.title, BenflixIcon.ARROW, Modifier.fillMaxSize())
                }
            }
        }

        is MusicTile.Browse -> {
            MusicCardFrame(
                name = tile.title,
                line = browseLine(tile.group),
                size = size,
                onClick = onClick,
                onFocus = onFocus,
                modifier = modifier,
            ) { BrowseCover(tile, size, Modifier.fillMaxSize()) }
        }

        MusicTile.AllSongs -> {
            MusicCardFrame(name = "All songs", line = "A to Z", size = size, onClick = onClick, onFocus = onFocus, modifier = modifier) {
                ActionCover("All songs", BenflixIcon.HEADPHONES, Modifier.fillMaxSize())
            }
        }
    }
}

/** "Static Bloom · 2024 · 10 songs" */
fun albumLine(item: BaseItem): String =
    listOfNotNull(
        item.data.albumArtist ?: item.data.artists?.firstOrNull(),
        item.data.productionYear?.toString(),
        item.data.childCount?.let { songCount(it) },
    ).joinToString(" · ")
