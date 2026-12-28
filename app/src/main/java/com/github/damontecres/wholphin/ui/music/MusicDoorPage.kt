package com.github.damontecres.wholphin.ui.music

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.gestures.LocalBringIntoViewSpec
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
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
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.LifecycleStartEffect
import com.github.damontecres.wholphin.data.model.BaseItem
import com.github.damontecres.wholphin.preferences.UserPreferences
import com.github.damontecres.wholphin.ui.LocalImageUrlService
import com.github.damontecres.wholphin.ui.cards.LocalCardNamesOff
import com.github.damontecres.wholphin.ui.components.BenflixIcon
import com.github.damontecres.wholphin.ui.components.StillPosters
import com.github.damontecres.wholphin.ui.discover.REST_MS
import com.github.damontecres.wholphin.ui.door.DOOR_HOME
import com.github.damontecres.wholphin.ui.door.DoorFrame
import com.github.damontecres.wholphin.ui.door.DoorMemory
import com.github.damontecres.wholphin.ui.door.rememberDoorFrameState
import com.github.damontecres.wholphin.ui.main.DoorWipe
import com.github.damontecres.wholphin.ui.nav.LocalTopBarOverlap
import com.github.damontecres.wholphin.ui.nav.TapAgainTop
import com.github.damontecres.wholphin.ui.theme.BenflixDoor
import com.github.damontecres.wholphin.ui.theme.BenflixSpace
import com.github.damontecres.wholphin.ui.theme.KidsLook
import com.github.damontecres.wholphin.ui.touch.rememberIsTv
import com.github.damontecres.wholphin.ui.tryRequestFocus
import com.github.damontecres.wholphin.ui.util.LastRemoteKey
import com.github.damontecres.wholphin.ui.util.LazyColumn
import com.github.damontecres.wholphin.ui.util.ScrollToTopBringIntoViewSpec
import com.github.damontecres.wholphin.ui.util.itemsIndexed
import com.github.damontecres.wholphin.ui.util.onFirstUserMove
import com.github.damontecres.wholphin.ui.util.rememberCoverRowSpec
import com.github.damontecres.wholphin.ui.util.rememberStoppedOn
import com.github.damontecres.wholphin.ui.util.scrollAsOneBlock
import kotlinx.coroutines.delay

/**
 * Music from scratch (Ben 2026-12-27, "Build it, OK plays"). Four words along the top: Listen, Yours, New music and the
 * song that plays. Listen looks like Home: a big line says why the cover you're on is here, the cover stands on the five
 * lines and the page takes its colours. OK plays it and opens the player; holding OK shows the songs first. Phones have
 * the same words and rows and no top. Ask for music opens over the page; Back closes it.
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun MusicDoorPage(
    preferences: UserPreferences,
    onClearBackdrop: () -> Unit,
    modifier: Modifier = Modifier,
    viewModel: MusicDoorViewModel = hiltViewModel(),
    starter: MusicStartViewModel = hiltViewModel(),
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
    // OK plays; what can't play (an artist, a whole list) opens its page
    val onTile: (MusicTile) -> Unit = { tile ->
        if (tile.plays()) starter.play(tile) else openTile(tile, viewModel.navigationManager)
    }
    val held = remember { HeldTile() }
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
    val sections = remember(KidsLook.on) { musicSections(newMusic = !KidsLook.on) }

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

    val rows = state.rows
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

    // Back (approved dr-p-back): first up to the first mix, then out of Music
    val listState = rememberLazyListState()
    if (frame.section == DOOR_HOME) TapAgainTop(listState)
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
        viewModel.lastRow = 0
        viewModel.lastRowKey = null
        viewModel.lastIndex = 0
        viewModel.lastKey = null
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
    // The first cover changed (the mix for this time of day came in after the page was drawn): the remote goes to it,
    // unless you moved already
    val firstCover = rows.firstOrNull()?.let { row -> row.tiles.firstOrNull()?.let { row.key to it.key } }
    LaunchedEffect(firstCover) {
        if (!isTv || !rowsFocused || viewModel.userMoved || viewModel.lastIndex > 0) return@LaunchedEffect
        delay(FOCUS_SETTLE_MS)
        if (rowsFocused && !viewModel.userMoved) firstFocus.tryRequestFocus()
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
    // Yours or New music picked on the player: the remote goes into the page that opens
    var inDoor by remember { mutableStateOf(false) }
    var arrived by remember { mutableIntStateOf(0) }
    LaunchedEffect(arrived) {
        if (arrived == 0 || !isTv) return@LaunchedEffect
        repeat(ARRIVE_TRIES) {
            delay(ARRIVE_MS)
            if (inDoor) return@LaunchedEffect
            frame.content.tryRequestFocus()
        }
    }
    val pending = MusicPlaceNav.pending
    LaunchedEffect(pending) {
        if (pending != null) {
            MusicPlaceNav.pending = null
            // (Listen again: with its words lit, the way it was left)
            if (sections.any { it.key == pending } && pending != frame.section) {
                frame.pick(pending)
                arrived++
            }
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
    val lit = remember { mutableStateOf<MusicOn?>(null) }
    held.Menu()
    // Yours: the order of its covers and New playlist, at the end of the line of filters
    val yours = rememberYoursLine(frame.section)
    DoorFrame(
        frame,
        sections,
        modifier.onFocusChanged { inDoor = it.hasFocus },
        ready = state.loaded || ready,
        tabs = true,
        tabsInHeader = true,
        allName = MUSIC_YOURS,
        filterEnd = yours.buttons,
        lastWord = { PlayingWord(selected = false) },
    ) { inner ->
        if (frame.section != DOOR_HOME) {
            MusicSectionPage(frame.section, wide, preferences, yours, inner)
            return@DoorFrame
        }
        BoxWithConstraints(inner) {
            val pageWide = maxWidth
            Column(
                Modifier
                    .fillMaxSize()
                    .onFirstUserMove { viewModel.userMoved = true }
                    .onFocusChanged {
                        if (rowsFocused && !it.hasFocus) rowsLostFocusAt = System.currentTimeMillis()
                        rowsFocused = it.hasFocus
                    },
            ) {
                if (isTv) {
                    val firstTile = rows.firstOrNull()?.tiles?.firstOrNull()
                    val firstWords =
                        remember(firstTile, state.playedAt) {
                            firstTile?.let { listenWords(it, rows.first().key, state.playedAt[it.key], first = true) }
                        }
                    MusicTop(pageWide, LocalTopBarOverlap.current, rememberStoppedOn(lit, REST_MS), firstWords ?: gettingReady())
                } else if (wide) {
                    // Glowfin new look: tablets and sideways phones have no top either, the rows start right under
                    // the header and tabs (which sit over the page there)
                    Spacer(Modifier.height(LocalTopBarOverlap.current))
                }
                if (rows.isEmpty()) {
                    // Easier to use 11 (Ben 2026-12-26): cover shapes while Music is on its way, not an empty page
                    // that looks broken. (Ben 2026-12-28: on a TV too)
                    StillPosters(square = true, cover = cardSize, top = if (wide) 4.dp else 10.dp)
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
                    LazyColumn(
                        state = listState,
                        contentPadding = PaddingValues(top = listTop, bottom = 48.dp),
                        verticalArrangement = Arrangement.spacedBy(if (wide) 26.dp else 20.dp),
                        modifier = Modifier.fillMaxWidth().weight(1f),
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
                                            // A new first cover would sit out of sight, left of the one you see
                                            LaunchedEffect(row.tiles.firstOrNull()?.key) {
                                                if (!viewModel.userMoved && viewModel.lastIndex == 0) rowState.scrollToItem(0)
                                            }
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
                                                        viewModel.lastRowKey = row.key
                                                        viewModel.lastKey = tile.key
                                                        onTile(tile)
                                                    },
                                                    onLongClick = { held.hold(tile) },
                                                    onFocus = {
                                                        viewModel.lastRow = rowIndex
                                                        viewModel.lastRowKey = row.key
                                                        viewModel.lastIndex = i
                                                        viewModel.lastKey = tile.key
                                                        litRow = row.key
                                                        lit.value =
                                                            listenWords(
                                                                tile,
                                                                row.key,
                                                                state.playedAt[tile.key],
                                                                first = rowIndex == 0 && i == 0,
                                                            )
                                                        frame.atTop = rowIndex == 0 && i == 0
                                                    },
                                                    modifier =
                                                        Modifier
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

/** What the top of a TV says while the first rows are on their way (not for a page that is there in a blink) */
@Composable
private fun gettingReady(): MusicOn? {
    var slow by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) {
        delay(SLOW_MS)
        slow = true
    }
    if (!slow) return null
    return remember {
        MusicOn(
            key = "getting-ready",
            reason = "Getting your music ready.",
            title = "",
            facts = "",
            story = "The first time can take a few seconds.",
            art = null,
        )
    }
}

private const val SLOW_MS = 500L

/** A moment for the rows to settle before focus moves (old TVs) */
private const val FOCUS_SETTLE_MS = 80L
private const val ARRIVE_TRIES = 20
private const val ARRIVE_MS = 80L

/** A word other than Listen: New music, or a filter of Yours (Playlists, Albums, Artists, and Songs, A to Z) */
@Composable
private fun MusicSectionPage(
    key: String,
    wide: Boolean,
    preferences: UserPreferences,
    yours: YoursLine,
    modifier: Modifier,
) {
    when (key) {
        MUSIC_NEW -> {
            MusicNewPage(wide = wide, modifier = modifier)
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
            MusicYoursPage(tab = key, wide = wide, line = yours, modifier = modifier)
        }
    }
}

private fun side(wide: Boolean): Dp = if (wide) BenflixSpace.tvEdge else BenflixSpace.phoneEdge

/** One tile on the Music page, whatever kind it is */
@Composable
fun MusicTileCard(
    tile: MusicTile,
    size: Dp,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    onFocus: (() -> Unit)? = null,
    /** Null: the usual menu of an album, artist or playlist, and nothing for the others */
    onLongClick: (() -> Unit)? = null,
) {
    val imageUrlService = LocalImageUrlService.current
    val px = with(LocalDensity.current) { (size / 2).roundToPx() }
    when (tile) {
        is MusicTile.Item -> {
            MusicCard(item = tile.item, size = size, onClick = onClick, onFocus = onFocus, onLongClick = onLongClick, modifier = modifier)
        }

        is MusicTile.Mix -> {
            val urls = remember(tile.mix.key, px) { tile.mix.coverAlbumIds.map { imageUrlService.albumCover(it, px) } }
            MusicCardFrame(
                name = tile.mix.name,
                line = tile.mix.line,
                size = size,
                onClick = onClick,
                onFocus = onFocus,
                onLongClick = onLongClick,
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
                onLongClick = onLongClick,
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
                onLongClick = onLongClick,
                modifier = modifier,
            ) {
                ActionCover("Ask for music", BenflixIcon.PLUS, Modifier.fillMaxSize())
            }
        }

        is MusicTile.SeeAll -> {
            MusicCardFrame(
                name = "See all",
                line = null,
                size = size,
                onClick = onClick,
                onFocus = onFocus,
                onLongClick = onLongClick,
                modifier = modifier,
            ) { ActionCover(tile.title, BenflixIcon.ARROW, Modifier.fillMaxSize()) }
        }

        is MusicTile.Browse -> {
            MusicCardFrame(
                name = tile.title,
                line = browseLine(tile.group),
                size = size,
                onClick = onClick,
                onFocus = onFocus,
                onLongClick = onLongClick,
                modifier = modifier,
            ) { BrowseCover(tile, size, Modifier.fillMaxSize()) }
        }

        MusicTile.AllSongs -> {
            MusicCardFrame(
                name = "All songs",
                line = "A to Z",
                size = size,
                onClick = onClick,
                onFocus = onFocus,
                onLongClick = onLongClick,
                modifier = modifier,
            ) {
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
