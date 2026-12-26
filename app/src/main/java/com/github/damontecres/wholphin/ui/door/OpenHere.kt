package com.github.damontecres.wholphin.ui.door

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.wrapContentHeight
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.zIndex
import androidx.tv.material3.ClickableSurfaceDefaults
import androidx.tv.material3.Text
import coil3.compose.AsyncImage
import com.github.damontecres.wholphin.services.LiteMode
import com.github.damontecres.wholphin.ui.components.BenflixIcon
import com.github.damontecres.wholphin.ui.components.BenflixIconImage
import com.github.damontecres.wholphin.ui.detail.title.CalmPhoneIconButton
import com.github.damontecres.wholphin.ui.detail.title.CalmTitleButton
import com.github.damontecres.wholphin.ui.detail.title.TitleButton
import com.github.damontecres.wholphin.ui.music.rememberCoverGlow
import com.github.damontecres.wholphin.ui.nav.rememberRowSpot
import com.github.damontecres.wholphin.ui.nav.rowSpot
import com.github.damontecres.wholphin.ui.theme.BenflixColors
import com.github.damontecres.wholphin.ui.theme.BenflixMotion
import com.github.damontecres.wholphin.ui.theme.BenflixShapes
import com.github.damontecres.wholphin.ui.theme.BenflixType
import com.github.damontecres.wholphin.ui.theme.BenflixWeight
import com.github.damontecres.wholphin.ui.theme.Glowfin
import com.github.damontecres.wholphin.ui.theme.glowFocus
import com.github.damontecres.wholphin.ui.tryRequestFocus
import com.github.damontecres.wholphin.ui.util.CoverRowMotion
import com.github.damontecres.wholphin.ui.util.LastRemoteKey
import com.github.damontecres.wholphin.ui.util.Surface
import com.github.damontecres.wholphin.ui.util.itemsIndexed
import com.github.damontecres.wholphin.util.launch
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.collectLatest

/*
 * New UI 4 (Ben 2026-12-21): albums, mixes, books and games open right where they are, the same way movies and shows do
 * (TitleOpen.kt). TV: buttons and one line of songs or chapters appear under the words at the top, and the row slides
 * down but stays, so Left and Right there flip through. Phones and tablets: a tap opens a panel under the row.
 */

/** A card that can open: its [row], its own [key], and whether it has a [line] of songs or chapters under its buttons */
data class HereCard(
    val row: String,
    val key: String,
    val line: Boolean,
)

/** What an opened card shows */
class HereOpen(
    val key: String,
    val name: String,
    val facts: String,
    /** The first one is the big one (Play, Read) */
    val buttons: List<TitleButton>,
    val tiles: List<HereTile> = emptyList(),
    /** Still coming in: grey stand-ins hold the line's place, and pressing the first button waits for it */
    val waiting: Boolean = false,
    /** Phones and tablets: a little about it, and the cover its shade comes from */
    val about: String = "",
    val cover: String? = null,
    val coverToken: String? = null,
)

/** One song or chapter */
class HereTile(
    val key: String,
    val name: String,
    val number: String,
    val time: String = "",
    val image: String? = null,
    /** Playing now, or the one you are up to */
    val on: Boolean = false,
    val seen: Boolean = false,
    val progress: Float = 0f,
    val onClick: () -> Unit,
)

/** Which card is open on this page. The page tells it what is pressed and where the remote moves. */
@Stable
class HereState internal constructor() {
    /** The open card, or the last one that was (its cover still gets the remote back after closing) */
    var at by mutableStateOf<HereCard?>(null)
        private set
    var isOpen by mutableStateOf(false)
        private set
    internal val slide = Animatable(0f)
    internal val playFocus = FocusRequester()
    internal val cardFocus = FocusRequester()
    internal var dockHasFocus by mutableStateOf(false)
    internal var moved by mutableStateOf<HereMove?>(null)

    /** (the buttons stay while they fade out, so the remote is never left on something that is gone) */
    internal val shown by derivedStateOf { isOpen || slide.value > 0f }

    fun isOn(
        row: String,
        key: String,
    ): Boolean = at?.let { it.row == row && it.key == key } == true

    /** OK on a card (TV): opens it, or goes to its buttons when it is open already */
    private fun press(card: HereCard) {
        moved = null
        if (isOpen && at == card) {
            playFocus.tryRequestFocus()
        } else {
            at = card
            isOpen = true
        }
    }

    /** A tap on a card (phones and tablets): opens it, a second tap shuts it */
    private fun tap(card: HereCard) {
        if (isOpen && at == card) {
            isOpen = false
        } else {
            at = card
            isOpen = true
        }
    }

    /** A card that opens here was pressed or tapped */
    fun pick(
        card: HereCard,
        isTv: Boolean,
    ) = if (isTv) press(card) else tap(card)

    /** The remote is on another card of [row]. Left and Right flip through; another row, or a card that can't open, closes */
    fun onFocus(
        row: String,
        card: HereCard?,
    ) {
        if (!isOpen) return
        if (row != at?.row) close() else moved = HereMove(card)
    }

    fun close() {
        moved = null
        isOpen = false
    }

    internal fun follow(move: HereMove) {
        if (!isOpen) return
        if (move.card == null) close() else at = move.card
    }
}

internal class HereMove(
    val card: HereCard?,
)

/** Back closes what is open. Goes inside the page's frame: the frame's own Back (up to the top) would win over it. */
@Composable
fun HereBack(here: HereState) {
    BackHandler(enabled = here.isOpen) { here.close() }
}

/** The page's [HereState], with the slide and the remote taken care of */
@Composable
fun rememberHere(isTv: Boolean): HereState {
    val here = remember { HereState() }
    val lite = LocalContext.current.let { context -> remember { LiteMode.isOn(context) } }
    LaunchedEffect(here) {
        // The same short rest as the words at the top, so both change together
        snapshotFlow { here.moved }.collectLatest { move ->
            if (move == null) return@collectLatest
            delay(HERE_REST_MS)
            here.follow(move)
        }
    }
    val isOpen = here.isOpen
    LaunchedEffect(isOpen) {
        if (!isTv) return@LaunchedEffect
        if (isOpen) {
            launch {
                var tries = 0
                while (tries++ < HERE_FOCUS_TRIES && !here.dockHasFocus) {
                    here.playFocus.tryRequestFocus()
                    delay(HERE_FOCUS_RETRY_MS)
                }
            }
        } else if (here.dockHasFocus) {
            here.cardFocus.tryRequestFocus()
        }
        val to = if (isOpen) 1f else 0f
        if (lite) here.slide.snapTo(to) else here.slide.animateTo(to, BenflixMotion.slow())
    }
    return here
}

/** On a card: the remote comes back here after closing, and Up goes to the buttons while its row is open */
fun Modifier.hereCard(
    here: HereState,
    row: String,
    key: String,
): Modifier =
    this
        .then(if (here.isOn(row, key)) Modifier.focusRequester(here.cardFocus) else Modifier)
        .then(if (here.isOpen && here.at?.row == row) Modifier.onArrow(Key.DirectionUp) { here.playFocus.tryRequestFocus() } else Modifier)

/** The remote's [arrow] goes where [go] says, not to whatever happens to be nearest */
internal fun Modifier.onArrow(
    arrow: Key,
    go: () -> Boolean,
): Modifier = this.onPreviewKeyEvent { it.type == KeyEventType.KeyDown && it.key == arrow && go() }

/** On the page's rows (TV): they slide down for the buttons and the line. Only the finished layer moves. */
@Composable
fun Modifier.hereRows(here: HereState): Modifier {
    val room by animateDpAsState(if (here.at?.line == false) HERE_BUTTONS_ROOM else HERE_LINE_ROOM, label = "here room")
    return this.graphicsLayer { translationY = here.slide.value * room.toPx() }
}

/** Pressing Play before the songs have come in starts it the moment they are here */
@Composable
private fun rememberButtons(open: HereOpen): List<TitleButton> {
    var asked by remember(open.key) { mutableStateOf(false) }
    LaunchedEffect(open.key, open.waiting, asked) {
        if (asked && !open.waiting) {
            asked = false
            open.buttons
                .firstOrNull()
                ?.takeIf { it.off == null }
                ?.onClick
                ?.invoke()
        }
    }
    if (!open.waiting) return open.buttons
    return open.buttons.mapIndexed { index, b ->
        TitleButton(
            label = b.label,
            icon = b.icon,
            onClick = if (index == 0) ({ asked = true }) else b.onClick,
            off = b.off,
            note = b.note,
            progress = b.progress,
        )
    }
}

/**
 * TV: the buttons and the line of the opened card, over the place the rows slid away from. It goes in the page's column
 * right above the rows and takes no room there.
 */
@Composable
fun HereDock(
    here: HereState,
    side: Dp,
    content: @Composable (HereCard) -> HereOpen?,
) {
    if (!here.shown) return
    val card = here.at ?: return
    val open = content(card)
    // (the card left its row while it was open: nothing to show, so it closes)
    if (open == null) LaunchedEffect(card) { here.close() }
    if (open == null) return
    Column(
        Modifier
            .zIndex(1f)
            .fillMaxWidth()
            .height(0.dp)
            .wrapContentHeight(Alignment.Top, unbounded = true)
            .graphicsLayer { alpha = here.slide.value }
            .onFocusChanged { here.dockHasFocus = it.hasFocus },
    ) {
        OpenButtonRow(
            buttons = rememberButtons(open),
            playFocus = here.playFocus,
            side = side,
            modifier =
                if (card.line && open.tiles.isNotEmpty()) {
                    Modifier
                } else {
                    Modifier.onArrow(Key.DirectionDown) { here.cardFocus.tryRequestFocus() }
                },
        )
        if (card.line) {
            // Down goes back to the open card, not to the cover that happens to be under the song you're on
            Box(Modifier.padding(top = HERE_GAP).onArrow(Key.DirectionDown) { here.cardFocus.tryRequestFocus() }) {
                HereLine(open = open, side = side, width = HERE_TILE)
            }
        }
    }
}

/** Phones and tablets: what a tap opens right under [row]. Goes under the row in the page's list. */
@Composable
fun HerePanel(
    here: HereState,
    row: String,
    side: Dp,
    content: @Composable (HereCard) -> HereOpen?,
) {
    val card = here.at?.takeIf { it.row == row }
    AnimatedVisibility(
        visible = here.isOpen && card != null,
        enter = expandVertically(BenflixMotion.enter()) + fadeIn(BenflixMotion.enter()),
        exit = shrinkVertically(BenflixMotion.exit()) + fadeOut(BenflixMotion.exit()),
    ) {
        // (the last card keeps showing while the panel closes)
        val last = remember { mutableStateOf(card) }
        if (card != null) last.value = card
        val showing = last.value ?: return@AnimatedVisibility
        val open = content(showing) ?: return@AnimatedVisibility
        PanelInside(open = open, line = showing.line, side = side, onClose = here::close)
    }
}

@Composable
private fun PanelInside(
    open: HereOpen,
    line: Boolean,
    side: Dp,
    onClose: () -> Unit,
) {
    val buttons = rememberButtons(open)
    val offTap = rememberOffTap()
    // New UI 3: the page takes a deep shade from the cover you tapped
    val shade = rememberCoverGlow(open.cover, BenflixColors.Tray, open.coverToken).main.copy(alpha = SHADE)
    val wash =
        remember(shade) {
            Brush.verticalGradient(0f to Color.Transparent, .2f to shade, .7f to shade, 1f to Color.Transparent)
        }
    Column(
        verticalArrangement = Arrangement.spacedBy(14.dp),
        modifier =
            Modifier
                .padding(top = 14.dp)
                .fillMaxWidth()
                .background(wash)
                .padding(vertical = 12.dp),
    ) {
        Row(verticalAlignment = Alignment.Top, modifier = Modifier.padding(start = side, end = 8.dp)) {
            Column(verticalArrangement = Arrangement.spacedBy(4.dp), modifier = Modifier.weight(1f)) {
                Text(
                    text = open.name,
                    color = BenflixColors.Text,
                    fontSize = BenflixType.pageTitle,
                    lineHeight = BenflixType.pageTitle * 1.15f,
                    fontWeight = BenflixWeight.BigName,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
                if (open.facts.isNotBlank()) {
                    Text(
                        text = open.facts,
                        color = BenflixColors.Soft,
                        fontSize = BenflixType.body,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                if (open.about.isNotBlank()) {
                    Text(
                        text = open.about,
                        color = BenflixColors.Soft,
                        fontSize = BenflixType.body,
                        lineHeight = BenflixType.body * 1.4f,
                        maxLines = 4,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.padding(top = 4.dp),
                    )
                }
            }
            CloseButton(onClose)
        }
        Column(
            verticalArrangement = Arrangement.spacedBy(12.dp),
            // (as wide as a phone on tablets too: a button across a whole tablet is hard to look at)
            modifier = Modifier.padding(horizontal = side).width(PANEL_BUTTONS),
        ) {
            buttons.firstOrNull()?.let {
                CalmTitleButton(
                    button = it,
                    primary = true,
                    big = false,
                    lit = true,
                    fill = true,
                    noteInside = true,
                    showProgress = true,
                    onFocus = {},
                    onOffTap = offTap,
                )
            }
            Row(horizontalArrangement = Arrangement.SpaceEvenly, modifier = Modifier.fillMaxWidth()) {
                buttons.drop(1).forEach { CalmPhoneIconButton(it, offTap) }
            }
        }
        if (line) HereLine(open = open, side = side, width = HERE_PANEL_TILE)
    }
}

/** One line of songs or chapters. It starts on the one you are up to. */
@Composable
private fun HereLine(
    open: HereOpen,
    side: Dp,
    width: Dp,
) {
    val height = width * 9f / 16f
    if (open.waiting) {
        Row(horizontalArrangement = Arrangement.spacedBy(HERE_BETWEEN), modifier = Modifier.padding(start = side)) {
            repeat(HERE_WAITING) {
                Box(Modifier.size(width, height).background(BenflixColors.Raised, BenflixShapes.Card))
            }
        }
        return
    }
    if (open.tiles.isEmpty()) return
    // A row of its own for every card, so it always opens on the right song or chapter
    key(open.key) {
        val start = remember { open.tiles.indexOfFirst { it.on }.coerceAtLeast(0) }
        // The one before it stays in sight on the left, so you can see there is more that way
        val list = rememberLazyListState(initialFirstVisibleItemIndex = (start - 1).coerceAtLeast(0))
        val spot = rememberRowSpot(start)
        CoverRowMotion(side + if (start > 0) width + HERE_BETWEEN else 0.dp) {
            LazyRow(
                state = list,
                contentPadding = PaddingValues(horizontal = side),
                horizontalArrangement = Arrangement.spacedBy(HERE_BETWEEN),
                modifier =
                    Modifier.focusProperties {
                        onEnter = {
                            if (LastRemoteKey.upDownJustNow()) spot.land()
                        }
                    },
            ) {
                itemsIndexed(open.tiles, key = { _, it -> it.key }) { index, tile ->
                    HereTileCard(
                        tile = tile,
                        width = width,
                        modifier = Modifier.rowSpot(spot, index),
                    )
                }
            }
        }
    }
}

/** A song or chapter: its number (or its album's cover), how long it is, how far you are, and its name under it */
@Composable
private fun HereTileCard(
    tile: HereTile,
    width: Dp,
    modifier: Modifier = Modifier,
) {
    val shape = BenflixShapes.Card
    var lit by remember { mutableStateOf(false) }
    Column(modifier.width(width)) {
        Surface(
            onClick = tile.onClick,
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
            modifier =
                Modifier
                    .glowFocus(shape, cover = true)
                    .size(width, width * 9f / 16f)
                    .onFocusChanged { lit = it.isFocused },
        ) {
            Box(Modifier.fillMaxSize()) {
                if (tile.image != null) {
                    AsyncImage(
                        model = tile.image,
                        contentDescription = null,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxSize(),
                    )
                    // (the time stays readable on a bright cover)
                    if (tile.time.isNotBlank()) Box(Modifier.fillMaxSize().background(TIME_SHADE))
                } else {
                    Text(
                        text = tile.number,
                        color = if (tile.on) Glowfin.Aqua else BenflixColors.Text,
                        fontSize = BenflixType.pageTitle,
                        fontWeight = BenflixWeight.BigName,
                        maxLines = 1,
                        modifier = Modifier.align(Alignment.Center).alpha(if (tile.seen) .45f else 1f),
                    )
                }
                if (tile.time.isNotBlank()) {
                    Text(
                        text = tile.time,
                        color = BenflixColors.Text,
                        fontSize = BenflixType.tag,
                        maxLines = 1,
                        modifier = Modifier.align(Alignment.BottomEnd).padding(horizontal = 8.dp, vertical = 6.dp),
                    )
                }
                if (tile.seen) {
                    Box(Modifier.align(Alignment.TopEnd).padding(6.dp)) {
                        BenflixIconImage(BenflixIcon.CHECK, color = BenflixColors.Text, size = 14.dp)
                    }
                }
                if (tile.progress > 0f) {
                    Box(
                        Modifier
                            .align(Alignment.BottomStart)
                            .fillMaxWidth()
                            .height(3.dp)
                            .background(BenflixColors.Dim),
                    ) {
                        Box(
                            Modifier
                                .fillMaxHeight()
                                .fillMaxWidth(tile.progress.coerceIn(0f, 1f))
                                .background(Glowfin.Aqua),
                        )
                    }
                }
            }
        }
        Text(
            text = tile.name,
            color =
                when {
                    tile.on -> Glowfin.Aqua
                    lit -> BenflixColors.Text
                    else -> BenflixColors.Soft
                },
            fontSize = BenflixType.small,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.padding(top = 7.dp),
        )
    }
}

/** How far the rows slide down: for the buttons alone (a book to read, a game), and with a line under them */
private val HERE_BUTTONS_ROOM = 72.dp
private val HERE_LINE_ROOM = 168.dp

private val HERE_GAP = 6.dp
private val HERE_TILE = 120.dp
private val HERE_PANEL_TILE = 148.dp
private val HERE_BETWEEN = 12.dp
private val PANEL_BUTTONS = 360.dp
private const val HERE_WAITING = 6

private const val HERE_REST_MS = 500L
private const val HERE_FOCUS_TRIES = 20
private const val HERE_FOCUS_RETRY_MS = 60L

private val TIME_SHADE = Brush.verticalGradient(.45f to Color.Transparent, 1f to Color.Black.copy(alpha = .7f))
