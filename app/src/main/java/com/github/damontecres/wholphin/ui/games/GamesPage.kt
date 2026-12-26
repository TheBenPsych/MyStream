package com.github.damontecres.wholphin.ui.games

import android.content.Intent
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.LocalBringIntoViewSpec
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.wrapContentWidth
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.focusRestorer
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.key.key
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.tv.material3.Border
import androidx.tv.material3.ClickableSurfaceDefaults
import androidx.tv.material3.MaterialTheme
import androidx.tv.material3.Text
import coil3.compose.AsyncImage
import coil3.network.NetworkHeaders
import coil3.network.httpHeaders
import coil3.request.ImageRequest
import coil3.request.crossfade
import com.github.damontecres.wholphin.games.DevicePower
import com.github.damontecres.wholphin.games.DownloadedGame
import com.github.damontecres.wholphin.games.GameRef
import com.github.damontecres.wholphin.games.LocalConsole
import com.github.damontecres.wholphin.games.PhonePadActivity
import com.github.damontecres.wholphin.services.KidsMode
import com.github.damontecres.wholphin.services.ServerGame
import com.github.damontecres.wholphin.ui.components.BenflixIcon
import com.github.damontecres.wholphin.ui.components.EmptyPage
import com.github.damontecres.wholphin.ui.detail.title.TitleButton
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
import com.github.damontecres.wholphin.ui.door.doorPageTop
import com.github.damontecres.wholphin.ui.door.hereCard
import com.github.damontecres.wholphin.ui.door.hereRows
import com.github.damontecres.wholphin.ui.door.rememberDoorFrameState
import com.github.damontecres.wholphin.ui.door.rememberHere
import com.github.damontecres.wholphin.ui.main.DoorWipe
import com.github.damontecres.wholphin.ui.music.MusicButton
import com.github.damontecres.wholphin.ui.nav.Destination
import com.github.damontecres.wholphin.ui.nav.LocalTopBarOverlap
import com.github.damontecres.wholphin.ui.preferences.StringInput
import com.github.damontecres.wholphin.ui.preferences.StringInputDialog
import com.github.damontecres.wholphin.ui.theme.BenflixColors
import com.github.damontecres.wholphin.ui.theme.BenflixDoor
import com.github.damontecres.wholphin.ui.theme.BenflixShapes
import com.github.damontecres.wholphin.ui.theme.BenflixSpace
import com.github.damontecres.wholphin.ui.theme.BenflixType
import com.github.damontecres.wholphin.ui.theme.Glowfin
import com.github.damontecres.wholphin.ui.theme.GlowfinTheme
import com.github.damontecres.wholphin.ui.theme.KidsLook
import com.github.damontecres.wholphin.ui.theme.glowFocus
import com.github.damontecres.wholphin.ui.touch.rememberIsTv
import com.github.damontecres.wholphin.ui.tryRequestFocus
import com.github.damontecres.wholphin.ui.util.LocalTvRowFit
import com.github.damontecres.wholphin.ui.util.ScrollToTopBringIntoViewSpec
import com.github.damontecres.wholphin.ui.util.Surface
import com.github.damontecres.wholphin.ui.util.fitTo
import com.github.damontecres.wholphin.ui.util.items
import com.github.damontecres.wholphin.ui.util.onFirstUserMove
import com.github.damontecres.wholphin.ui.util.scrollAsOneBlock
import com.github.damontecres.wholphin.ui.util.tvRowCardFit
import com.github.damontecres.wholphin.util.launch
import com.github.damontecres.wholphin.util.rememberCoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.withContext

/**
 * The Games tab: quick built-in games, plus your own game collection from RomM on the server.
 * Glowfin G1 (Ben's pick, Nov 2026): the same word tabs as Movies and Music along the top: For you, Consoles,
 * Movie games, Party, Scores. For you: on TV and wide screens a top area about the game you're on (what it is and
 * what it works with: Remote, Controller, Phone), then Continue playing, Movie puzzles, Favourites and Arcade.
 * Each other tab holds one kind of game, so nothing gets lost in a long scroll.
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun GamesPage(
    modifier: Modifier = Modifier,
    viewModel: GamesViewModel = hiltViewModel(),
) {
    val focusRequester = remember { FocusRequester() }
    val pageScroll = rememberScrollState()
    // Ben: the Games door opens at the top, on the first card of the top row. Continue playing
    // loads in after the rest, so until you press a button or touch the page, go back up to it.
    // Opening the door again within 10 minutes comes back to the same part of the page
    val recalled = remember { DoorMemory.recall(BenflixDoor.GAMES) }
    var userMoved by remember { mutableStateOf(recalled != null && recalled.scroll > 0) }
    // Glowfin G1: the tabs (opening Games again within 10 minutes starts on the tab you were on)
    val frame = rememberDoorFrameState(BenflixDoor.GAMES)
    val scope = rememberCoroutineScope()
    val tab = frame.section
    val forYou = tab == DOOR_HOME
    val isTv = rememberIsTv()
    val context = LocalContext.current
    val config = LocalConfiguration.current
    val wide = isTv || config.screenWidthDp > config.screenHeightDp
    val library by viewModel.library.collectAsState()
    // Opening from Home: the door colour waits for the game list, then fades onto the page
    val libraryLoaded = library !is LibraryState.Loading
    LaunchedEffect(libraryLoaded) {
        if (libraryLoaded) DoorWipe.ready()
    }
    val starting by viewModel.starting.collectAsState()
    val board by viewModel.board.collectAsState()
    LaunchedEffect(Unit) { viewModel.refreshBoard() }
    var askAddress by remember { mutableStateOf(false) }
    val power = remember { DevicePower.get(context) }
    val prep by viewModel.localGames.prep.collectAsState()
    val favourites by viewModel.favourites.collectAsState()
    val towerRecent by viewModel.towerRecent.collectAsState()
    // Only consoles this device can play (some may be a bit slow)
    val ready = library as? LibraryState.Ready
    val playable =
        remember(ready) {
            ready?.consoles.orEmpty().mapNotNull { c ->
                val local = LocalConsole.forSlug(c.slug) ?: return@mapNotNull null
                val fit = power.fit(local.power)
                if (fit == DevicePower.Fit.TOO_MUCH) null else Triple(c, local, fit)
            }
        }
    val refs =
        remember(playable) {
            playable
                .flatMap { (c, _, _) ->
                    c.games.map {
                        it.id to
                            GameRef(
                                it.id,
                                it.name,
                                c.slug,
                                c.name,
                                it.coverUrl,
                                it.size,
                                kids = it.kids,
                                players = it.players,
                            )
                    }
                }.toMap()
        }
    val recent =
        remember(refs, starting, towerRecent) {
            viewModel.recentPlayed().mapNotNull { (id, time) -> refs[id]?.let { it to time } }.take(10)
        }

    // The top area (TV and wide screens) describes what you're on; it waits half a second after you stop
    // Speed check (Ben 2026-11-18): the tile you're on is only watched here, so moving around doesn't rebuild the page
    val focused = remember { mutableStateOf<GamePreview?>(null) }
    var shown by remember { mutableStateOf<GamePreview?>(null) }
    LaunchedEffect(Unit) {
        snapshotFlow { focused.value }.collectLatest { p ->
            if (p == null) return@collectLatest
            if (shown != null) delay(500)
            shown = p
        }
    }
    val here = rememberHere(isTv)
    val onFocus: (GamePreview) -> Unit =
        remember {
            {
                focused.value = it
                // (the remote moved on to a card that doesn't open here)
                if (!it.key.startsWith("game-")) here.close()
            }
        }

    fun refPreview(
        ref: GameRef,
        time: Long?,
    ): GamePreview =
        GamePreview(
            key = "game-${ref.id}",
            kicker = ref.consoleName,
            title = ref.name,
            line = time?.let { "Played ${playedAgo(it)}" },
            picture = ref.coverUrl,
            pictureToken = viewModel.gamesToken,
            playWith =
                listOfNotNull(
                    if (LocalConsole.forSlug(ref.slug)?.remoteFriendly == true) PlayWith.REMOTE else null,
                    PlayWith.CONTROLLER,
                    PlayWith.PHONE,
                ),
        )
    val recentTimes = remember(recent) { recent.associate { it.first.id to it.second } }
    val hasRecent = recent.isNotEmpty()
    // Ben: while your games are still loading, Continue playing shows as a grey row in its place
    val waitingRecent = remember(library) { library is LibraryState.Loading && viewModel.recentPlayed().isNotEmpty() }
    LaunchedEffect(hasRecent, waitingRecent) {
        if (userMoved || !forYou) return@LaunchedEffect
        // Hold focus for the real Continue playing row (this wait stops as soon as it arrives)
        if (waitingRecent && !hasRecent) delay(FIRST_FOCUS_WAIT_MS)
        pageScroll.scrollTo(0)
        delay(FIRST_FOCUS_SETTLE_MS)
        if (isTv) focusRequester.tryRequestFocus()
    }
    frame.toTop = {
        scope.launch {
            pageScroll.animateScrollTo(0)
            delay(JUMP_SETTLE_MS)
            if (isTv) focusRequester.tryRequestFocus()
        }
    }
    // A new tab starts at its top
    LaunchedEffect(frame.picks) { if (frame.picks > 0) pageScroll.scrollTo(0) }
    LaunchedEffect(Unit) { snapshotFlow { pageScroll.value < TOP_SLACK_PX }.collect { frame.atTop = it } }
    DisposableEffect(Unit) {
        onDispose { DoorMemory.keep(BenflixDoor.GAMES, DoorMemory.Spot(section = frame.section, scroll = pageScroll.value)) }
    }
    LaunchedEffect(Unit) {
        val spot = recalled?.takeIf { it.scroll > 0 } ?: return@LaunchedEffect
        delay(RETURN_WAIT_MS)
        pageScroll.scrollTo(spot.scroll)
        delay(JUMP_SETTLE_MS)
        if (isTv) focusRequester.tryRequestFocus()
    }
    val sections =
        remember(library) {
            buildList {
                add(DoorSection(DOOR_HOME, "For you", BenflixIcon.HOME))
                // New UI 4 (Ben 2026-12-21): For you, All and My List like every page; the rest are filters inside All.
                // Consoles keeps a tab of its own (Ben 2026-12-22: inside All it looked like the games were gone)
                add(DoorSection(TAB_EMBER, "Ember Road", BenflixIcon.PAD, inAll = true))
                add(DoorSection(TAB_MOVIE, "Movie games", BenflixIcon.FILM, inAll = true))
                if (library != LibraryState.Hidden) add(DoorSection(TAB_CONSOLES, "Consoles", BenflixIcon.PAD))
                add(DoorSection(TAB_PARTY, "Party", BenflixIcon.PHONE, inAll = true))
                // Ben 2026-11-28: board, card and dice games for the living room
                add(DoorSection(TAB_TABLE, "Table", BenflixIcon.DICE, inAll = true))
                add(DoorSection(TAB_SCORES, "Scores", BenflixIcon.STATS, inAll = true))
                add(DoorSection(TAB_MINE, "My List", BenflixIcon.PLUS))
            }
        }
    // A game picked in Search opens its page as soon as the game list is here
    LaunchedEffect(refs) {
        val id = PendingGameOpen.id ?: return@LaunchedEffect
        refs[id]?.let {
            PendingGameOpen.id = null
            viewModel.choose(it)
        }
    }
    // Ben: box art comes in different shapes per console (SNES and N64 boxes are wide, NES and Genesis tall),
    // so each card takes its cover's real shape at one shared height and the whole cover always shows
    // Ben 2026-11-18: on TV the same height as Movies and Shows posters (180), so a whole row fits under the top area
    // Ben 2026-11-20: smaller TVs have less room, so on TV the cards get only as tall as the room under the top
    // area allows (the row you're on always shows whole, and the next one peeks in). Big TVs stay at 160.
    // Glowfin new look (part 3): the tabs sit in the header's own row, and For you and Ember Road get the cover top
    val headerTop = LocalTopBarOverlap.current
    val tvTop = doorPageTop(headerTop, tabsInHeader = true)
    val withTop = forYou || tab == TAB_EMBER
    // Calm W1 (Ben 2026-12-02): a short top strip with no corner cover (the books rule), so the covers can be bigger
    val calmGames = GlowfinTheme.calm
    val topAreaHeight = if (calmGames) tvTop + CALM_GAMES_TOP else coverTopHeight(config.screenHeightDp.dp, tvTop)
    val rowFit =
        if (isTv) {
            tvRowCardFit(
                rowsHeight = config.screenHeightDp.dp - (if (withTop) topAreaHeight else tvTop) - 4.dp,
                rowName = BenflixType.rowName,
                around = 16.dp,
            )
        } else {
            Dp.Unspecified
        }
    val cardHeight =
        when {
            isTv && calmGames -> (CALM_GAME_WIDTH / BoxArt.DEFAULT_RATIO).fitTo(rowFit)
            isTv -> 160.dp.fitTo(rowFit)
            else -> 154.dp
        }
    // TV For you: the top area already says the game's name and console, so the cards have none under them
    // (like Movies and Shows), which keeps each row short enough to show whole
    // Glowfin new look (Ben 2026-11-22, "just cover art"): For you has no names under the cards on phones either
    val namesUnder = !forYou
    // Rows on TV sit like Movies and Shows: row name, then the cards just under it
    val rowNameGap = if (isTv) 8.dp else 16.dp
    val rowPad = if (isTv) 4.dp else 8.dp
    // TV tabs made of rows (For you, Movie games, Party): the row you move to jumps up under the top
    val rowsJump = isTv && (forYou || tab == TAB_MOVIE || tab == TAB_PARTY || tab == TAB_TABLE)
    val cardSize = Modifier.size(width = cardHeight * BoxArt.DEFAULT_RATIO, height = cardHeight)

    // Which games are on this device, read once per change (not once per cover), for the word on each cover
    val downloadsVersionForCovers by viewModel.localGames.downloadsVersion.collectAsState()
    val downloadedIds =
        remember(downloadsVersionForCovers) {
            viewModel.localGames
                .downloaded()
                .map { it.ref.id }
                .toSet()
        }

    @Composable
    fun Card(
        ref: GameRef,
        /** In a grid every card keeps its console's shape, so the columns line up */
        fixedShape: Boolean = false,
        nameUnder: Boolean = true,
        modifier: Modifier = Modifier,
        onLit: () -> Unit = {},
        onClick: () -> Unit = { viewModel.choose(ref) },
    ) {
        val ratio =
            if (fixedShape) {
                BoxArt.consoleRatio(ref.slug)
            } else {
                ref.coverUrl?.let { BoxArt.measured[it] } ?: BoxArt.consoleRatio(ref.slug)
            }
        val status =
            when {
                prep?.gameId == ref.id -> prep?.text
                starting == ref.id -> "Starting…"
                else -> null
            }
        // Redesign 2 (rc-family): game boxes keep their own shape, with the name in 2 lines and the console
        // under them on TV, phone and web
        Column(modifier.width(cardHeight * ratio)) {
            Box {
                ServerGameCard(
                    game = ServerGame(id = ref.id, name = ref.name, coverUrl = ref.coverUrl, playable = true, size = ref.size),
                    // Approved: the works-with icons live in the top area, not on the box art
                    playWith =
                        if (wide) {
                            emptyList()
                        } else {
                            listOfNotNull(
                                if (LocalConsole.forSlug(ref.slug)?.remoteFriendly ==
                                    true
                                ) {
                                    PlayWith.REMOTE
                                } else {
                                    null
                                },
                            )
                        },
                    token = viewModel.gamesToken,
                    status = status,
                    progress = prep?.takeIf { it.gameId == ref.id }?.fraction,
                    onClick = onClick,
                    modifier =
                        Modifier
                            .size(width = cardHeight * ratio, height = cardHeight)
                            .onFocusChanged {
                                if (it.isFocused) {
                                    onFocus(refPreview(ref, recentTimes[ref.id]))
                                    onLit()
                                }
                            },
                )
                // Idea Box 25: "2P" or "4P" on games people can play together
                if (ref.players >= 2) PlayersTag(ref.players, Modifier.align(Alignment.TopStart).padding(6.dp))
                // Download or Stream, piece 1: one plain word on every cover (hidden while it says "Starting…")
                if (status == null) {
                    CoverWord(ref.id in downloadedIds, Modifier.align(Alignment.TopEnd).padding(6.dp))
                }
            }
            if (nameUnder) {
                com.github.damontecres.wholphin.ui.cards.CardNameUnder(
                    name = ref.name,
                    line = ref.consoleName,
                )
            }
        }
    }

    val favRefs = remember(refs, favourites) { favourites.mapNotNull { refs[it] }.sortedBy { it.name.lowercase() } }

    // New UI 4 (Ben 2026-12-21): a favourite game on For you opens right there. (Keep playing still starts it at once.)
    val hereCardOf: (GameRef) -> HereCard = { HereCard(FAVOURITES, it.id.toString(), line = false) }
    val hereOpen: @Composable (HereCard) -> HereOpen? = { card ->
        card.key.toIntOrNull()?.let { refs[it] }?.let { ref ->
            val saved = remember(ref.id, here.isOpen) { viewModel.localGames.hasLocalResume(ref.id) }
            val resume by produceState(saved, ref.id, here.isOpen) {
                value = saved
                // (played on another TV or phone: its place is on Tower)
                if (viewModel.localGames.hasServerResume(ref.id) == true) value = true
            }
            val liked = ref.id in favourites
            val playLabel =
                when {
                    resume -> "Keep playing"
                    ref.id in downloadedIds -> "Play"
                    else -> "Download and play"
                }
            HereOpen(
                key = card.key,
                name = ref.name,
                facts = ref.consoleName,
                buttons =
                    listOf(
                        TitleButton(playLabel, BenflixIcon.PLAY, { viewModel.playHere(context, ref, resume) }),
                        TitleButton(if (liked) "On My List" else "My List", if (liked) BenflixIcon.CHECK else BenflixIcon.PLUS, {
                            viewModel.toggleFavourite(ref.id)
                        }),
                        TitleButton("Full page", BenflixIcon.ARROW, { viewModel.choose(ref) }),
                    ),
                cover = ref.coverUrl,
                coverToken = viewModel.gamesToken,
            )
        }
    }
    LaunchedEffect(tab) { here.close() }
    LaunchedEffect(here.isOpen) {
        // Taken off My List while it was open: its card is gone, so the remote goes to the first game
        if (isTv && !here.isOpen && here.at != null && favRefs.none { it.id.toString() == here.at?.key }) {
            focusRequester.tryRequestFocus()
        }
    }

    @Composable
    fun FavouritesRow() {
        if (favRefs.isEmpty()) return
        Column(verticalArrangement = Arrangement.spacedBy(rowNameGap), modifier = Modifier.scrollAsOneBlock()) {
            RowName("Favourites", isTv)
            LazyRow(
                horizontalArrangement = Arrangement.spacedBy(if (isTv) 16.dp else 12.dp),
                contentPadding = PaddingValues(vertical = rowPad, horizontal = 8.dp),
            ) {
                items(favRefs, key = { "fav-${it.id}" }) { ref ->
                    val card = hereCardOf(ref)
                    Card(
                        ref,
                        nameUnder = namesUnder,
                        modifier = Modifier.hereCard(here, card.row, card.key),
                        onLit = { here.onFocus(card.row, card) },
                        onClick = { if (KidsLook.on) viewModel.choose(ref) else here.pick(card, isTv) },
                    )
                }
            }
            if (!isTv) HerePanel(here, FAVOURITES, 8.dp, hereOpen)
        }
    }

    // Ben 2026-11-18: a game's own page opens inside the page area (not over the whole screen), so the left
    // menu stays there like on movie and show pages. The Games page underneath stays as it was (same rows,
    // same place) but moves out of sight, so the remote can't land on it; closing the game page goes back to it.
    val choice by viewModel.choice.collectAsState()
    val gameOpen = choice != null
    val pageFocus = remember { FocusRequester() }
    var gameWasOpen by remember { mutableStateOf(false) }
    LaunchedEffect(gameOpen) {
        if (gameOpen) {
            gameWasOpen = true
        } else if (gameWasOpen) {
            delay(60)
            pageFocus.tryRequestFocus()
        }
    }
    Box(modifier.fillMaxSize()) {
        DoorFrame(
            frame,
            sections,
            Modifier
                .fillMaxSize()
                .offset { if (gameOpen) IntOffset(100_000, 0) else IntOffset.Zero }
                .focusRequester(pageFocus)
                .focusRestorer(),
            tabs = true,
            tabsInHeader = true,
        ) { inner ->
            // TV and wide screens: the tabs sit over the top of the page, so the page starts under them (the cover
            // top on For you and Ember Road reaches up behind them itself)
            val top = if (wide) LocalTopBarOverlap.current else 0.dp
            // Glowfin new look: the big cover top is for the TV remote only; tablets land on the rows too
            val showTop = isTv && withTop
            HereBack(here)
            Column(modifier = inner.fillMaxSize().padding(top = if (showTop) 0.dp else top).onFirstUserMove { userMoved = true }) {
                if (showTop) {
                    val first =
                        if (forYou) recent.firstOrNull()?.let { refPreview(it.first, it.second) } else emberPreview()
                    // Glowfin new look: the cover of the game you're on top right, the words about it on the left
                    GamesTopArea(
                        preview = (shown?.takeIf { forYou || it.key == "EMBER" }) ?: first,
                        height = if (calmGames) top + CALM_GAMES_TOP else coverTopHeight(config.screenHeightDp.dp, top),
                        overlap = top,
                        // Finish F3: the words start on the same left line as the row names under them
                        edge = if (isTv) BenflixSpace.tvEdge else 16.dp,
                    )
                }
                // Calm W9 Quick Join: on phones, a Join card on top of Games while a TV game waits for players
                if (!isTv) QuickJoinCard(Modifier.padding(horizontal = 16.dp, vertical = 8.dp))
                // Ben 2026-11-18: like Movies and Shows on TV, the row you move to jumps up whole (name and all) right
                // under the top area. The rows inside still slide sideways the normal way.
                val defaultSpec = LocalBringIntoViewSpec.current
                val toTop = remember { ScrollToTopBringIntoViewSpec(0f) }
                CompositionLocalProvider(
                    LocalBringIntoViewSpec provides if (rowsJump) toTop else defaultSpec,
                    LocalTvRowFit provides rowFit,
                ) {
                    if (isTv) HereDock(here, BenflixSpace.tvEdge, hereOpen)
                    Column(
                        verticalArrangement = Arrangement.spacedBy(if (isTv && rowsJump) 14.dp else 16.dp),
                        modifier =
                            Modifier
                                .weight(1f)
                                .hereRows(here)
                                // Opens on the first game tile (a group requester hands focus to its first child)
                                .focusRequester(focusRequester)
                                .verticalScroll(pageScroll)
                                .padding(
                                    start = if (isTv) BenflixSpace.tvEdge else BenflixSpace.phoneEdge,
                                    end = if (isTv) BenflixSpace.tvEdge else 8.dp,
                                    top = if (isTv) 4.dp else 8.dp,
                                    bottom = 24.dp,
                                ),
                    ) {
                        CompositionLocalProvider(LocalBringIntoViewSpec provides defaultSpec) {
                            if (tab == TAB_EMBER) {
                                EmberRow(
                                    isTv = isTv,
                                    onClick = { viewModel.navigationManager.navigateTo(Destination.EmberRoad) },
                                    onFocus = onFocus,
                                )
                            }
                            // For you (G1): Continue playing, Movie puzzles, Favourites, Arcade.
                            // Glowfin new look (Ben 2026-11-22): phones have no big card at the top either, the rows
                            // start right under the tabs
                            if (forYou && recent.isEmpty() && waitingRecent) {
                                RowName("Keep playing", isTv)
                                Row(
                                    horizontalArrangement = Arrangement.spacedBy(if (isTv) 16.dp else 12.dp),
                                    modifier =
                                        Modifier
                                            .padding(vertical = rowPad, horizontal = 8.dp)
                                            .wrapContentWidth(Alignment.Start, unbounded = true),
                                ) {
                                    repeat(8) {
                                        Box(cardSize.background(BenflixColors.Raised, BenflixShapes.Card))
                                    }
                                }
                            }
                            val rowRecent = if (forYou) recent else emptyList()
                            if (rowRecent.isNotEmpty()) {
                                // TV: the row name comes into view with the row
                                Column(verticalArrangement = Arrangement.spacedBy(rowNameGap), modifier = Modifier.scrollAsOneBlock()) {
                                    RowName("Keep playing", isTv)
                                    LazyRow(
                                        horizontalArrangement = Arrangement.spacedBy(if (isTv) 16.dp else 12.dp),
                                        contentPadding = PaddingValues(vertical = rowPad, horizontal = 8.dp),
                                    ) {
                                        items(rowRecent, key = { "recent-${it.first.id}" }) { (ref, time) ->
                                            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                                // Continue playing starts the game straight away, where you left off
                                                Card(
                                                    ref,
                                                    nameUnder = namesUnder,
                                                    onLit = here::close,
                                                    onClick = { viewModel.playHere(context, ref, resume = true) },
                                                )
                                                if (!wide && namesUnder) {
                                                    Text(
                                                        text = "${ref.consoleName} · ${playedAgo(time)}",
                                                        style = MaterialTheme.typography.bodySmall,
                                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                                        maxLines = 1,
                                                        overflow = TextOverflow.Ellipsis,
                                                        modifier = Modifier.width(cardHeight * BoxArt.DEFAULT_RATIO),
                                                    )
                                                }
                                            }
                                        }
                                    }
                                }
                            }
                            if (forYou || tab == TAB_MOVIE) {
                                GameRows(viewModel = viewModel, isTv = isTv, only = setOf("puzzles"), board = board, onFocus = onFocus)
                            }
                            if (forYou) FavouritesRow()
                            if (tab == TAB_TABLE) {
                                GameRows(viewModel = viewModel, isTv = isTv, only = setOf("table"), board = board, onFocus = onFocus)
                                InfoText(
                                    "Table games play on this screen with the remote or by touch. Pass the remote to a friend, " +
                                        "or play against Glowfin. Card games for phones are coming next.",
                                )
                            }
                            if (tab == TAB_PARTY) {
                                GameRows(viewModel = viewModel, isTv = isTv, only = setOf("party"), board = board, onFocus = onFocus)
                                InfoText(
                                    "Party games run on the TV. Everyone opens Glowfin on their Android phone, goes to Games and " +
                                        "presses Join a party, then answers on the phone. 3 to 8 players.",
                                )
                            }

                            // Your own games, from the RomM game library on Tower. They play right here on this TV or phone.
                            if (tab == TAB_CONSOLES && library != LibraryState.Hidden) {
                                when (val state = library) {
                                    LibraryState.Hidden -> {}

                                    LibraryState.Loading -> {
                                        InfoText("Loading your games…")
                                    }

                                    is LibraryState.Failed -> {
                                        // The same empty page as Home, Books and Live TV (Ben 2026-11-21)
                                        EmptyPage(
                                            icon = BenflixIcon.PAD,
                                            title = state.title,
                                            line = state.message,
                                        ) {
                                            MusicButton("Try again", BenflixIcon.REFRESH, { viewModel.reload() }, primary = true)
                                            if (state.askAddress) {
                                                MusicButton("Set server address", null, { askAddress = true })
                                            }
                                        }
                                        if (state.downloaded.isNotEmpty()) {
                                            Text(
                                                text = "Saved on this device",
                                                style = MaterialTheme.typography.titleLarge,
                                                color = MaterialTheme.colorScheme.onBackground,
                                            )
                                            InfoText("These play without Tower. Your saves are sent to Tower next time it can be reached.")
                                            LazyRow(
                                                horizontalArrangement = Arrangement.spacedBy(if (isTv) 20.dp else 12.dp),
                                                contentPadding = PaddingValues(vertical = 8.dp, horizontal = 8.dp),
                                            ) {
                                                items(state.downloaded, key = { "dl-${it.ref.id}" }) { Card(it.ref) }
                                            }
                                        }
                                    }

                                    is LibraryState.Ready -> {
                                        if (state.consoles.isEmpty()) {
                                            InfoText(
                                                "Your game library is connected but has no games yet. Add some in RomM and run a scan.",
                                            )
                                        }
                                        // Idea Box 25: a controller that's nearly flat (newer TVs and phones can tell), checked each minute
                                        val lowBattery by produceState<String?>(null) {
                                            while (true) {
                                                value =
                                                    com.github.damontecres.wholphin.games.ControllerBattery
                                                        .words()
                                                delay(BATTERY_CHECK_MS)
                                            }
                                        }
                                        lowBattery?.let { words ->
                                            Text(
                                                text = words,
                                                color = Color(0xFF1D1405),
                                                fontSize = BenflixType.small,
                                                fontWeight = FontWeight.Medium,
                                                modifier =
                                                    Modifier
                                                        .background(
                                                            Color(0xFFF2B544),
                                                            BenflixShapes.Pill,
                                                        ).padding(horizontal = 14.dp, vertical = 6.dp),
                                            )
                                        }
                                        // Idea Box 25 "Games for two": the best-loved games two or more can play at once
                                        val forTwo =
                                            remember(ready, refs) {
                                                ready
                                                    ?.consoles
                                                    .orEmpty()
                                                    .flatMap { it.games }
                                                    .filter { it.players >= 2 }
                                                    .sortedByDescending { it.rating }
                                                    .mapNotNull { refs[it.id] }
                                                    .filter { !KidsMode.isActive || it.kids }
                                                    .take(FOR_TWO_ROW)
                                            }
                                        if (forTwo.isNotEmpty()) {
                                            Column(
                                                verticalArrangement = Arrangement.spacedBy(16.dp),
                                                modifier = Modifier.scrollAsOneBlock(),
                                            ) {
                                                RowName("Games for two", isTv)
                                                LazyRow(
                                                    horizontalArrangement = Arrangement.spacedBy(if (isTv) 20.dp else 12.dp),
                                                    contentPadding = PaddingValues(vertical = 8.dp, horizontal = 8.dp),
                                                ) {
                                                    items(forTwo, key = { "two-${it.id}" }) { Card(it) }
                                                }
                                            }
                                        }
                                        var openSlug by rememberSaveable { mutableStateOf<String?>(null) }
                                        val open = playable.firstOrNull { it.first.slug == openSlug }
                                        BackHandler(enabled = open != null) { openSlug = null }
                                        // Opening or leaving a console removes the focused tile, so focus moves on by itself
                                        val consoleFocus = remember { FocusRequester() }
                                        var wasOpen by remember { mutableStateOf(false) }
                                        LaunchedEffect(open != null) {
                                            if (open != null) {
                                                consoleFocus.tryRequestFocus()
                                            } else if (wasOpen) {
                                                focusRequester.tryRequestFocus()
                                            }
                                            wasOpen = open != null
                                        }
                                        if (open == null) {
                                            // Benflix "Game roulette": can't decide? Spin and land on a random game
                                            var spinning by remember { mutableStateOf(false) }
                                            val spinGames =
                                                remember(refs) {
                                                    refs.values.filter { !KidsMode.isActive || it.kids }
                                                }
                                            if (spinGames.size > 1) {
                                                ActionTile(
                                                    // Calm W2: roulette is "Surprise me"
                                                    title = if (GlowfinTheme.calm) "Surprise me" else "Game roulette",
                                                    subtitle = if (GlowfinTheme.calm) "A random game to play" else "Spin for a random game",
                                                    onClick = { spinning = true },
                                                )
                                            }
                                            if (spinning) {
                                                GameRouletteDialog(
                                                    games = spinGames,
                                                    token = viewModel.gamesToken,
                                                    onPlay = {
                                                        spinning = false
                                                        viewModel.playHere(context, it, resume = false)
                                                    },
                                                    onOpen = {
                                                        spinning = false
                                                        viewModel.choose(it)
                                                    },
                                                    onDismiss = { spinning = false },
                                                )
                                            }
                                            // A grid of consoles: photo, name and how many games. Press one to see its games.
                                            Column(
                                                verticalArrangement = Arrangement.spacedBy(16.dp),
                                                modifier = Modifier.scrollAsOneBlock(),
                                            ) {
                                                if (playable.isNotEmpty()) RowName("Consoles", isTv)
                                                ConsoleGrid(
                                                    playable = playable,
                                                    isTv = isTv,
                                                    onOpen = { openSlug = it },
                                                    lastPlayed = { c -> recent.firstOrNull { it.first.slug == c.slug }?.first?.name },
                                                    onFocus = onFocus,
                                                )
                                            }
                                        } else {
                                            val (console, local, fit) = open
                                            val notes =
                                                listOfNotNull(
                                                    if (fit ==
                                                        DevicePower.Fit.MAY_BE_SLOW
                                                    ) {
                                                        "may be slow on this ${if (isTv) "TV" else "phone"}"
                                                    } else {
                                                        null
                                                    },
                                                    if (isTv && local.remoteFriendly) "works with the remote" else null,
                                                )
                                            // Back returns to all consoles (no extra tile, as approved)
                                            Text(
                                                text =
                                                    "${console.name} (${console.games.size})" +
                                                        if (notes.isEmpty()) "" else "  ·  " + notes.joinToString(" · "),
                                                style = MaterialTheme.typography.headlineSmall,
                                                color = MaterialTheme.colorScheme.onBackground,
                                            )
                                            // Sort is remembered per console (A to Z to start)
                                            var sort by rememberSaveable(console.slug) { mutableStateOf(GameSort.AZ) }
                                            // Idea Box 25: "2 players" shows only games two or more can play at once
                                            var twoOnly by rememberSaveable(console.slug) { mutableStateOf(false) }
                                            val hasTwo = remember(console) { console.games.any { it.players >= 2 } }
                                            LazyRow(
                                                horizontalArrangement = Arrangement.spacedBy(10.dp),
                                                modifier = Modifier.focusRequester(consoleFocus),
                                            ) {
                                                // "Best score" only once RomM has ratings for this console
                                                items(
                                                    GameSort.entries.filter {
                                                        it != GameSort.BEST ||
                                                            console.games.any { g -> g.rating > 0.0 }
                                                    },
                                                    key = { "sort-${it.name}" },
                                                ) { mode ->
                                                    SortChip(mode.label, selected = mode == sort) { sort = mode }
                                                }
                                                if (hasTwo) {
                                                    item(key = "two-players") {
                                                        SortChip("2 players", selected = twoOnly) { twoOnly = !twoOnly }
                                                    }
                                                }
                                            }
                                            val rows =
                                                remember(console, favourites) {
                                                    consoleRows(
                                                        console,
                                                        viewModel.localGames.downloaded().map { it.ref.id },
                                                        favourites,
                                                    )
                                                }
                                            rows.forEach { (title, games) ->
                                                Column(
                                                    verticalArrangement = Arrangement.spacedBy(16.dp),
                                                    modifier = Modifier.scrollAsOneBlock(),
                                                ) {
                                                    Text(
                                                        text = title,
                                                        style = MaterialTheme.typography.titleLarge,
                                                        color = MaterialTheme.colorScheme.onBackground,
                                                    )
                                                    LazyRow(
                                                        horizontalArrangement = Arrangement.spacedBy(if (isTv) 20.dp else 12.dp),
                                                        contentPadding = PaddingValues(vertical = 8.dp, horizontal = 8.dp),
                                                    ) {
                                                        items(
                                                            games,
                                                            key = { "$title-${it.id}" },
                                                        ) { game -> refs[game.id]?.let { Card(it) } }
                                                    }
                                                }
                                            }
                                            // Play time per game is a small file each, so it's only read for Most played
                                            val playTimes by produceState(emptyMap<Int, Long>(), console, sort) {
                                                if (sort == GameSort.MOST) {
                                                    value =
                                                        withContext(
                                                            Dispatchers.IO,
                                                        ) { console.games.associate { it.id to viewModel.playTime(it.id) } }
                                                }
                                            }
                                            val sections =
                                                remember(console, sort, recent, playTimes, twoOnly) {
                                                    consoleGridSections(
                                                        if (twoOnly) console.games.filter { it.players >= 2 } else console.games,
                                                        sort,
                                                        recent.map { it.first.id },
                                                        playTimes,
                                                    )
                                                }
                                            val config = LocalConfiguration.current
                                            ConsoleGameGrid(
                                                sections = sections,
                                                cardWidth = cardHeight * BoxArt.consoleRatio(console.slug),
                                                height = (config.screenHeightDp * if (isTv) 0.8f else 0.75f).dp,
                                                showLetters = sort == GameSort.AZ,
                                                card = { game -> refs[game.id]?.let { Card(it, fixedShape = true) } },
                                            )
                                        }
                                        ActionTile(
                                            title = "Reload games",
                                            subtitle = "After adding games in RomM",
                                            onClick = { viewModel.reload() },
                                        )
                                    }
                                }
                            }
                            // New UI 4: My List is the games you gave a heart
                            if (tab == TAB_MINE) {
                                if (favRefs.isEmpty()) {
                                    InfoText("Nothing on your list yet. Open a console game and press Favourite it.")
                                } else {
                                    androidx.compose.foundation.layout.FlowRow(
                                        horizontalArrangement = Arrangement.spacedBy(if (isTv) 16.dp else 12.dp),
                                        verticalArrangement = Arrangement.spacedBy(16.dp),
                                        modifier = Modifier.padding(horizontal = 8.dp, vertical = rowPad),
                                    ) {
                                        favRefs.forEach { Card(it, nameUnder = namesUnder) }
                                    }
                                }
                            }
                            // Scores: every game, its top 3 and your place, all time
                            if (tab == TAB_SCORES) {
                                val boardGames =
                                    remember(board) {
                                        if (KidsMode.isActive) {
                                            emptyList()
                                        } else {
                                            MovieGame.entries.filter { it.boardKey != null && it.visibleNow(false) }.map { g ->
                                                BoardGame(
                                                    g.boardKey!!,
                                                    g.title,
                                                    { viewModel.navigationManager.navigateTo(Destination.GameInfo("movie:${g.name}")) },
                                                    viewModel.bestExtra(g.boardKey),
                                                )
                                            }
                                        }
                                    }
                                val myName = remember { viewModel.myBoardName() }
                                LeaderboardRow(games = boardGames, board = board, myName = myName, isTv = isTv, onFocus = onFocus)
                            }
                            if (tab == TAB_CONSOLES && library != LibraryState.Hidden) {
                                DeviceCard(power, isTv)
                                // Only for the person who sees Stream, until streaming is built
                                if (viewModel.showsStream) {
                                    val gameCheck by viewModel.gameCheckState.collectAsState()
                                    GameCheckCard(gameCheck, power) { viewModel.runGameCheck() }
                                }
                                // Refreshes after a game is downloaded or removed, not only when the library reloads
                                val downloadsVersion by viewModel.localGames.downloadsVersion.collectAsState()
                                StorageCard(
                                    games = remember(library, downloadsVersion) { viewModel.visibleDownloads() },
                                    isTv = isTv,
                                    // Kids can't delete games from the device
                                    onRemove =
                                        if (KidsMode.isActive) {
                                            null
                                        } else {
                                            { g: DownloadedGame -> viewModel.removeDownload(context, g.ref) }
                                        },
                                    onRemoveAll = { viewModel.removeAllDownloads() },
                                    tidyUp = viewModel.localGames.tidyUp,
                                    onTidyUp = { viewModel.localGames.tidyUp = it },
                                )
                                if (!isTv) {
                                    ActionTile(
                                        title = "Use this phone as a controller",
                                        subtitle = "For a game playing on a TV in the house",
                                        onClick = { context.startActivity(Intent(context, PhonePadActivity::class.java)) },
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }

        val info by viewModel.info.collectAsState()
        choice?.let { c ->
            GameDetailsPage(
                choice = c,
                info = info?.takeIf { it.first == c.ref.id }?.second,
                saves = remember(c) { viewModel.saveSpots(c.ref.id) },
                playTimeMs = remember(c) { viewModel.playTime(c.ref.id) },
                favourite = c.ref.id in favourites,
                token = viewModel.gamesToken,
                isTv = isTv,
                onPlay = { resume -> viewModel.playHere(context, c.ref, resume) },
                onFavourite = { viewModel.toggleFavourite(c.ref.id) },
                onKeep = { keep -> viewModel.setKeep(context, c.ref, keep) },
                onRemove = { viewModel.removeDownload(context, c.ref) },
                onDismiss = { viewModel.closeChoice() },
                moreLike =
                    remember(c.ref.id, ready) {
                        val all =
                            ready
                                ?.consoles
                                ?.firstOrNull { it.slug == c.ref.slug }
                                ?.games
                                .orEmpty()
                        val genres =
                            all
                                .firstOrNull { it.id == c.ref.id }
                                ?.genres
                                .orEmpty()
                                .toSet()
                        if (genres.isEmpty()) {
                            emptyList()
                        } else {
                            all
                                .filter { it.id != c.ref.id && it.genres.any { g -> g in genres } }
                                .sortedByDescending { it.rating }
                                .mapNotNull { refs[it.id] }
                                .take(MORE_LIKE_ROW)
                        }
                    },
                moreLikeCard = { Card(it) },
                showStream = viewModel.showsStream,
                gameCheck = viewModel.gameCheckState.collectAsState().value,
                worksWith =
                    "Works with: " +
                        listOfNotNull(
                            if (LocalConsole.forSlug(c.ref.slug)?.remoteFriendly == true) "Remote" else null,
                            "Controller",
                            "Phone",
                        ).joinToString(" · "),
            )
        }
    }
    if (askAddress) {
        StringInputDialog(
            input =
                StringInput(
                    title = "Games server address (Tower's home address, like 10.0.0.58). Leave empty for automatic.",
                    value = viewModel.gamesAddress.removePrefix("http://"),
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Uri, imeAction = ImeAction.Done),
                    onSubmit = {},
                ),
            onSave = {
                askAddress = false
                viewModel.setAddress(it)
            },
            onDismissRequest = { askAddress = false },
        )
    }
}

@Composable
internal fun InfoText(text: String) {
    Text(
        text = text,
        style = MaterialTheme.typography.bodyLarge,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
}

/** A simple wide button-like tile, e.g. "Connect game library" */
@Composable
internal fun ActionTile(
    title: String,
    subtitle: String,
    onClick: () -> Unit,
) {
    val shape = BenflixShapes.Card
    val calm = GlowfinTheme.calm
    var lit by remember { mutableStateOf(false) }
    Surface(
        onClick = onClick,
        shape = ClickableSurfaceDefaults.shape(shape),
        scale = ClickableSurfaceDefaults.scale(focusedScale = 1f),
        border =
            if (calm) {
                ClickableSurfaceDefaults.border()
            } else {
                ClickableSurfaceDefaults.border(
                    focusedBorder = Border(BorderStroke(3.dp, BenflixColors.Focus), shape = shape),
                )
            },
        colors =
            ClickableSurfaceDefaults.colors(
                containerColor = Glowfin.Raise,
                focusedContainerColor = if (calm) BenflixColors.FocusFill else Glowfin.FocusRow,
            ),
        modifier =
            Modifier
                .then(if (calm) Modifier else Modifier.glowFocus(shape))
                .size(width = 280.dp, height = 84.dp)
                .onFocusChanged { lit = it.isFocused },
    ) {
        Column(
            verticalArrangement = Arrangement.spacedBy(4.dp),
            modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp),
        ) {
            val dark = calm && lit
            Text(
                title,
                fontSize = BenflixType.lead,
                fontWeight = if (calm) FontWeight.Medium else FontWeight.Bold,
                color = if (dark) BenflixColors.OnFocusFill else Glowfin.Text,
            )
            Text(
                subtitle,
                fontSize = BenflixType.small,
                color = if (dark) BenflixColors.OnFocusFill.copy(alpha = .65f) else BenflixColors.Soft,
            )
        }
    }
}

/** A box art card for one of your own games */
@Composable
internal fun ServerGameCard(
    game: ServerGame,
    token: String,
    status: String?,
    onClick: () -> Unit,
    progress: Float? = null,
    playWith: List<PlayWith> = emptyList(),
    modifier: Modifier = Modifier,
) {
    val shape = BenflixShapes.Card
    val context = LocalContext.current
    Surface(
        onClick = onClick,
        shape = ClickableSurfaceDefaults.shape(shape),
        scale = ClickableSurfaceDefaults.scale(focusedScale = 1f),
        border =
            ClickableSurfaceDefaults.border(
                focusedBorder = Border(BorderStroke(3.dp, BenflixColors.Focus), shape = shape),
            ),
        colors = ClickableSurfaceDefaults.colors(containerColor = Glowfin.Raise, focusedContainerColor = Glowfin.Raise),
        // Glowfin glow ring: aqua ring and a soft violet glow, nothing grows
        modifier = Modifier.glowFocus(shape).then(modifier),
    ) {
        Box(Modifier.fillMaxSize()) {
            // Redesign 2 (rc-p-noart): no box art = the dark card with the big white name and a pink line
            com.github.damontecres.wholphin.ui.cards.NoPictureCard(
                name = game.name,
                door = BenflixColors.Games,
                small = true,
            )
            if (game.coverUrl != null) {
                AsyncImage(
                    model =
                        remember(game.coverUrl) {
                            ImageRequest
                                .Builder(context)
                                .data(game.coverUrl)
                                .httpHeaders(NetworkHeaders.Builder().set("X-Benflix-Token", token).build())
                                // Redesign 2 (rc-p-load): box art fades in
                                .crossfade(com.github.damontecres.wholphin.ui.cards.CARD_FADE_MS)
                                .build()
                        },
                    contentDescription = game.name,
                    // The whole cover, never cut off; the card learns the cover's shape the first time it loads
                    contentScale = ContentScale.Fit,
                    onSuccess = { BoxArt.learn(game.coverUrl, it.painter.intrinsicSize) },
                    modifier = Modifier.fillMaxSize(),
                )
            }
            // What it plays with: remote (simple games only), controller, phone
            if (playWith.isNotEmpty()) {
                Row(
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                    modifier =
                        Modifier
                            .align(Alignment.BottomStart)
                            .padding(6.dp),
                ) {
                    playWith.forEach { PlayIcon(it) }
                }
            }
            if (status != null || !game.playable) {
                Box(
                    contentAlignment = Alignment.Center,
                    modifier =
                        Modifier
                            .fillMaxSize()
                            .background(Color.Black.copy(alpha = .65f)),
                ) {
                    if (progress != null) {
                        Box(
                            Modifier
                                .align(Alignment.BottomStart)
                                .fillMaxWidth(progress)
                                .height(6.dp)
                                .background(Color.White),
                        )
                    }
                    Text(
                        text = status ?: "Can't play here yet",
                        fontSize = BenflixType.small,
                        fontWeight = FontWeight.Medium,
                        color = Color.White,
                        textAlign = TextAlign.Center,
                        modifier = Modifier.padding(8.dp),
                    )
                }
            }
        }
    }
}

/** "today", "yesterday", "3 days ago", "last week" or a date */
internal fun playedAgo(time: Long): String {
    val days = ((System.currentTimeMillis() - time) / 86_400_000L).toInt()
    return when {
        days <= 0 -> {
            "today"
        }

        days == 1 -> {
            "yesterday"
        }

        days < 7 -> {
            "$days days ago"
        }

        days < 14 -> {
            "last week"
        }

        else -> {
            java.time.Instant
                .ofEpochMilli(time)
                .atZone(java.time.ZoneId.systemDefault())
                .format(
                    java.time.format.DateTimeFormatter
                        .ofPattern("MMM d"),
                )
        }
    }
}

/** Glowfin G1 tab keys (For you is the frame's own Home) */
private const val TAB_CONSOLES = "consoles"
private const val TAB_EMBER = "ember"
private const val TAB_MOVIE = "movie"
private const val TAB_PARTY = "party"
private const val TAB_TABLE = "table"
private const val TAB_SCORES = "scores"
private const val TAB_MINE = "mylist"

/** New UI 4: the Favourites row on For you, whose games open in place */
private const val FAVOURITES = "favourites"

/** A row's name in the Glowfin look (the same as Music and Books rows) */
@Composable
internal fun RowName(
    text: String,
    isTv: Boolean,
) {
    Text(
        text = text,
        fontSize = if (isTv) BenflixType.rowName else BenflixType.lead,
        fontWeight = if (GlowfinTheme.calm) FontWeight.Medium else FontWeight.Bold,
        color = BenflixColors.Text,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
    )
}

private const val FIRST_FOCUS_SETTLE_MS = 80L
private const val FIRST_FOCUS_WAIT_MS = 4_000L

/** How long a jump waits for the page to settle before focus moves */
private const val JUMP_SETTLE_MS = 90L

/** Within this far of the top counts as "at the top" (for Back) */
private const val TOP_SLACK_PX = 40

/** Coming back within 10 minutes: wait for the rows to be drawn before scrolling down to where you were */
private const val RETURN_WAIT_MS = 450L

/** Idea Box 25: how often the Games page checks controller batteries */
private const val BATTERY_CHECK_MS = 60_000L

/** Glowfin G1: how many games a game page's More like this row shows */
private const val MORE_LIKE_ROW = 20

/** Idea Box 25: how many games the "Games for two" row shows */
private const val FOR_TWO_ROW = 20

/** Idea Box 25: a small "2P" / "4P" tag on the box art of games people can play together */
@Composable
internal fun PlayersTag(
    players: Int,
    modifier: Modifier = Modifier,
) {
    Text(
        text = "${players}P",
        fontSize = BenflixType.tag,
        fontWeight = FontWeight.Medium,
        color = Color.Black,
        maxLines = 1,
        modifier =
            modifier
                .background(
                    Color.White,
                    BenflixShapes.Small,
                ).padding(horizontal = 6.dp, vertical = 2.dp),
    )
}

/**
 * Download or Stream, piece 1: the one word on a game's cover. "Downloaded" is the bright one (it is already
 * on this device); "Download" is quiet.
 */
@Composable
internal fun CoverWord(
    downloaded: Boolean,
    modifier: Modifier = Modifier,
) {
    Text(
        text =
            com.github.damontecres.wholphin.games.GameWords
                .coverWord(downloaded),
        fontSize = BenflixType.tag,
        fontWeight = FontWeight.Medium,
        color = if (downloaded) Color.Black else Color.White,
        maxLines = 1,
        modifier =
            modifier
                .background(
                    if (downloaded) Color.White else Color.Black.copy(alpha = .72f),
                    BenflixShapes.Small,
                ).padding(horizontal = 6.dp, vertical = 2.dp),
    )
}

/** Calm W1: the short top strip under the tabs (name, what it plays with, one line) */
private val CALM_GAMES_TOP = 132.dp

/** Calm W1: covers in the For you rows are 140 wide on TV (as big as the room under the strip allows) */
private val CALM_GAME_WIDTH = 140.dp
