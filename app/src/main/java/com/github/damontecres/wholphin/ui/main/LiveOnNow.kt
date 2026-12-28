package com.github.damontecres.wholphin.ui.main

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.gestures.LocalBringIntoViewSpec
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.tv.material3.LocalContentColor
import androidx.tv.material3.Text
import coil3.compose.AsyncImage
import com.github.damontecres.wholphin.services.LiveCard
import com.github.damontecres.wholphin.services.LiveRow
import com.github.damontecres.wholphin.services.LiveRowKind
import com.github.damontecres.wholphin.services.showName
import com.github.damontecres.wholphin.ui.LocalImageUrlService
import com.github.damontecres.wholphin.ui.discover.ForYouWords
import com.github.damontecres.wholphin.ui.discover.OnForYou
import com.github.damontecres.wholphin.ui.discover.REST_MS
import com.github.damontecres.wholphin.ui.door.DoorFrameState
import com.github.damontecres.wholphin.ui.music.MusicRowName
import com.github.damontecres.wholphin.ui.nav.LocalTopBarOverlap
import com.github.damontecres.wholphin.ui.nav.TapAgainTop
import com.github.damontecres.wholphin.ui.theme.BenflixShapes
import com.github.damontecres.wholphin.ui.theme.BenflixSpace
import com.github.damontecres.wholphin.ui.theme.BenflixType
import com.github.damontecres.wholphin.ui.touch.rememberIsTv
import com.github.damontecres.wholphin.ui.tryRequestFocus
import com.github.damontecres.wholphin.ui.util.LazyColumn
import com.github.damontecres.wholphin.ui.util.OwnPart
import com.github.damontecres.wholphin.ui.util.ScrollToTopBringIntoViewSpec
import com.github.damontecres.wholphin.ui.util.itemsIndexed
import com.github.damontecres.wholphin.ui.util.onFirstUserMove
import com.github.damontecres.wholphin.ui.util.rememberCoverRowSpec
import com.github.damontecres.wholphin.ui.util.rememberStoppedOn
import com.github.damontecres.wholphin.ui.util.scrollAsOneBlock
import kotlinx.coroutines.delay
import org.jellyfin.sdk.model.api.ImageType

/** The card the remote is on, and the row it is in */
private data class OnLive(
    val kind: LiveRowKind,
    val card: LiveCard,
) {
    /** The same channel in the same row, with what's on it now */
    fun freshFrom(rows: List<LiveRow>): OnLive? =
        rows
            .firstOrNull { it.kind == kind }
            ?.cards
            ?.firstOrNull { it.schedule.key == card.schedule.key }
            ?.let { OnLive(kind, it) }
}

/**
 * Live TV's first page (Ben 2026-12-28, "Build it with all four"), built like Home and Music: the top says the one useful
 * thing about the show you're on, with its picture on the five lines, and only the rows under it move. Every row is
 * there for a reason you can say in a word, and an empty one is left out. Phones have the same rows and no top.
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
internal fun LiveOnNow(
    rows: List<LiveRow>,
    now: Long,
    frame: DoorFrameState,
    popups: LivePopups,
    place: LivePlace,
    wide: Boolean,
    onWatch: (LiveCard) -> Unit,
    /** The card at the end of a long row: the guide, at that type */
    onMore: (String) -> Unit,
) {
    val isTv = rememberIsTv()
    val overlap = LocalTopBarOverlap.current
    val listState = rememberLazyListState()
    val landing = remember { FocusRequester() }
    LandHere(frame, landing)
    if (!isTv) TapAgainTop(listState)

    var row by remember { mutableStateOf(place.row) }
    var index by remember { mutableIntStateOf(place.index) }
    val targetRow = rows.indexOfFirst { it.kind.name == row }.coerceAtLeast(0)

    var focused by remember { mutableStateOf(false) }
    var lostAt by remember { mutableLongStateOf(0L) }
    var toTop by remember { mutableIntStateOf(0) }
    val goTop = {
        row = null
        index = 0
        place.row = null
        place.index = 0
        frame.atTop = true
        toTop += 1
    }
    frame.toTop = goTop
    LaunchedEffect(toTop) {
        if (toTop == 0) return@LaunchedEffect
        listState.scrollToItem(0)
        delay(LIVE_SETTLE_MS)
        if (isTv) landing.tryRequestFocus()
    }
    LaunchedEffect(Unit) {
        if (isTv) {
            frame.atTop = place.row == null
        } else {
            snapshotFlow { listState.firstVisibleItemIndex == 0 }.collect { frame.atTop = it }
        }
    }
    TakeTheRemote(frame, place, landing, focused = { focused }) {
        if (targetRow > 0) listState.scrollToItem(targetRow)
    }
    // Your channels can come in a moment later, over the row you landed on: until you press something, the page starts
    // at its top
    val top = rows.firstOrNull()?.kind
    LaunchedEffect(top) { if (isTv && focused && !place.moved) goTop() }
    // A row that changes under the remote (a movie that has been on too long to be just starting) gives it back
    val names = rows.map { r -> r.kind to r.cards.map { it.schedule.key } }
    LaunchedEffect(names) {
        val at = System.currentTimeMillis()
        if (!isTv) return@LaunchedEffect
        delay(LIVE_SETTLE_MS)
        if (!focused && lostAt >= at - LIVE_SETTLE_MS) landing.tryRequestFocus()
    }

    val lit = remember { mutableStateOf<OnLive?>(null) }
    BoxWithConstraints(Modifier.fillMaxSize()) {
        val page = maxWidth
        Column(
            Modifier
                .fillMaxSize()
                .onFirstUserMove { place.moved = true }
                .onFocusChanged {
                    if (focused && !it.hasFocus) lostAt = System.currentTimeMillis()
                    focused = it.hasFocus
                },
        ) {
            if (isTv) {
                val first = rows.firstOrNull()?.let { r -> r.cards.firstOrNull()?.let { OnLive(r.kind, it) } }
                val on = rememberStoppedOn(lit, REST_MS)
                // The guide can come in, or a new show start, while the remote stays where it is
                val fresh = { on.value?.let { it.freshFrom(rows) } ?: first }
                LiveTop(page, overlap, fresh, now)
            } else if (wide) {
                Spacer(Modifier.height(overlap))
            }
            val side = if (wide) BenflixSpace.tvEdge else BenflixSpace.phoneEdge
            val usual = LocalBringIntoViewSpec.current
            val listTop = if (isTv) 4.dp else 12.dp
            val listTopPx = with(LocalDensity.current) { listTop.toPx() }
            val whole = remember(listTopPx) { ScrollToTopBringIntoViewSpec(listTopPx) }
            var litRow by remember { mutableStateOf<LiveRowKind?>(null) }
            CompositionLocalProvider(LocalBringIntoViewSpec provides if (isTv) whole else usual) {
                LazyColumn(
                    state = listState,
                    contentPadding = PaddingValues(top = listTop, bottom = 48.dp),
                    verticalArrangement = Arrangement.spacedBy(if (isTv) 26.dp else 20.dp),
                    modifier = Modifier.fillMaxWidth().weight(1f),
                ) {
                    itemsIndexed(rows, key = { _, r -> r.kind.name }) { rowIndex, line ->
                        // A row that is partly under the top is hidden, so no strip of cards shows above the one you're on
                        val under by remember(line.kind) {
                            derivedStateOf {
                                isTv && litRow != line.kind &&
                                    (
                                        listState.layoutInfo.visibleItemsInfo
                                            .firstOrNull { it.key == line.kind.name }
                                            ?.let { it.offset < -2 } ?: false
                                    )
                            }
                        }
                        CompositionLocalProvider(LocalBringIntoViewSpec provides rememberCoverRowSpec(usual, side)) {
                            Column(Modifier.graphicsLayer { alpha = if (under) 0f else 1f }.scrollAsOneBlock()) {
                                MusicRowName(line.kind.title, Modifier.padding(start = side, bottom = 8.dp))
                                val start = if (rowIndex == targetRow) index.coerceIn(0, line.cards.lastIndex) else 0
                                val rowState = rememberLazyListState(start)
                                if (rowIndex == 0) LaunchedEffect(toTop) { if (toTop > 0) rowState.scrollToItem(0) }
                                LazyRow(
                                    state = rowState,
                                    contentPadding = PaddingValues(horizontal = side),
                                    horizontalArrangement = Arrangement.spacedBy(if (isTv) 14.dp else 12.dp),
                                ) {
                                    itemsIndexed(line.cards, key = { _, c -> c.schedule.key }) { i, card ->
                                        OnNowCard(
                                            kind = line.kind,
                                            card = card,
                                            now = now,
                                            onClick = {
                                                place.row = line.kind.name
                                                place.index = i
                                                onWatch(card)
                                            },
                                            onHold = { popups.menu = card.schedule to card.program },
                                            modifier =
                                                Modifier
                                                    .then(
                                                        if (rowIndex == targetRow && i == start) {
                                                            Modifier.focusRequester(landing)
                                                        } else {
                                                            Modifier
                                                        },
                                                    ).onFocusChanged {
                                                        if (!it.isFocused) return@onFocusChanged
                                                        row = line.kind.name
                                                        index = i
                                                        place.row = row
                                                        place.index = i
                                                        frame.atTop = rowIndex == 0 && i == 0
                                                        litRow = line.kind
                                                        lit.value = OnLive(line.kind, card)
                                                    },
                                        )
                                    }
                                    line.more?.let { type ->
                                        item(key = "more") { MoreCard(type) { onMore(type) } }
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

/** The top of the page: the words at the left, the show's picture on the lines at the right. It never scrolls away. */
@Composable
private fun LiveTop(
    page: Dp,
    top: Dp,
    on: () -> OnLive?,
    now: Long,
) {
    val images = LocalImageUrlService.current
    val grow = homeGrow(page)
    Box(Modifier.fillMaxWidth().height(homeTopTall(page))) {
        OwnPart {
            on()?.let { (_, card) ->
                // A title you know has its own wide picture on Glowfin, sharper than the guide's
                val known = card.known
                val program = card.program
                LightPicture(
                    title = known?.id ?: if (program.hasPicture()) program.item.id else card.schedule.live.id,
                    url = { tall ->
                        when {
                            known != null -> images.getItemImageUrl(known.id, ImageType.BACKDROP, fillHeight = tall)
                            program.hasPicture() -> images.getItemImageUrl(program.item.id, ImageType.PRIMARY, maxHeight = tall)
                            else -> null
                        }
                    },
                    place = if (known != null) HOME_SIZE else HOME_COVER_SIZE,
                    grow = grow,
                )
            }
        }
        OwnPart {
            on()?.let { (kind, card) ->
                Column(
                    Modifier
                        .padding(start = BenflixSpace.tvEdge, top = top)
                        .width(page - (HOME_PICTURE_WIDTH + PICTURE_END).dp * grow - BenflixSpace.tvEdge - WORDS_GAP),
                ) {
                    ForYouWords(liveWords(kind, card, now))
                }
            }
        }
    }
}

private fun liveWords(
    kind: LiveRowKind,
    card: LiveCard,
    now: Long,
): OnForYou {
    val program = card.program
    val time =
        when {
            program.noGuide -> null

            kind == LiveRowKind.MOVIES -> "ends at ${clock(program.endMs)}"

            // (the big words already say it)
            kind == LiveRowKind.YOURS -> null

            else -> leftWords(program, now)
        }
    return OnForYou(
        reason = liveReason(kind, card, now),
        title = if (program.noGuide) card.schedule.title else program.showName(),
        facts =
            listOfNotNull(
                card.schedule.title.takeIf { !program.noGuide },
                "channel ${card.schedule.number}",
                time,
            ).joinToString(" · "),
        story =
            program.item.data.overview
                ?.trim()
                ?.takeIf { it.isNotEmpty() },
        picture = null,
    )
}

@Composable
private fun OnNowCard(
    kind: LiveRowKind,
    card: LiveCard,
    now: Long,
    onClick: () -> Unit,
    onHold: () -> Unit,
    modifier: Modifier,
) {
    val covers = kind == LiveRowKind.MOVIES || kind == LiveRowKind.KNOWN
    var lit by remember { mutableStateOf(false) }
    LiveSurface(
        onClick = onClick,
        onLongClick = onHold,
        modifier =
            modifier
                .onFocusChanged { lit = it.isFocused }
                .width(if (covers) COVER_CARD else CHANNEL_CARD)
                .height(CARD_TALL),
    ) {
        if (covers) CoverCard(kind, card, now) else ChannelCard(card, now, lit)
    }
}

/** A channel, what's on it and how much of that is left */
@Composable
private fun ChannelCard(
    card: LiveCard,
    now: Long,
    lit: Boolean,
) {
    // (the page can stay open past the end of a show)
    val program = card.schedule.programAt(now) ?: card.program
    Column(Modifier.fillMaxSize().padding(horizontal = 16.dp, vertical = 14.dp)) {
        QuietLine(if (program.noGuide) "channel ${card.schedule.number}" else card.schedule.title)
        NameLine(if (program.noGuide) card.schedule.title else program.showName(), Modifier.padding(top = 3.dp))
        Spacer(Modifier.weight(1f))
        if (program.noGuide) {
            QuietLine("On all day")
        } else {
            QuietLine(leftWords(program, now))
            LiveBar(program, now, lit, Modifier.padding(top = 7.dp))
        }
    }
}

/** A movie about to start, or a show you know: its cover, and when */
@Composable
private fun CoverCard(
    kind: LiveRowKind,
    card: LiveCard,
    now: Long,
) {
    val images = LocalImageUrlService.current
    val program = card.program
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(13.dp),
        modifier = Modifier.fillMaxSize().padding(10.dp),
    ) {
        val place = Modifier.width(71.dp).fillMaxHeight().clip(BenflixShapes.Small)
        val known = card.known
        if (known != null) {
            AsyncImage(
                model = remember(known.id) { images.getItemImageUrl(known.id, ImageType.PRIMARY, fillWidth = 213, fillHeight = 318) },
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier = place,
            )
        } else {
            // Most movies here come with a cover; one with a wide picture gets a wide place
            var wide by remember(program.item.id) { mutableStateOf(false) }
            LivePicture(
                card.schedule,
                program,
                logo = 32.dp,
                modifier = if (wide) Modifier.width(116.dp).aspectRatio(16f / 9f).clip(BenflixShapes.Small) else place,
                onShape = { wide = it > 1.1f },
            )
        }
        Column(verticalArrangement = Arrangement.spacedBy(3.dp), modifier = Modifier.weight(1f)) {
            NameLine(program.showName(), lines = 2)
            if (kind == LiveRowKind.MOVIES) {
                QuietLine((if (program.startMs > now) "Starts " else "Started ") + clock(program.startMs))
                QuietLine("Ends " + clock(program.endMs))
            } else {
                QuietLine(card.schedule.title)
                QuietLine(leftWords(program, now))
            }
        }
    }
}

@Composable
private fun MoreCard(
    type: String,
    onClick: () -> Unit,
) {
    LiveSurface(onClick = onClick, onLongClick = null, modifier = Modifier.width(CHANNEL_CARD).height(CARD_TALL)) {
        Column(verticalArrangement = Arrangement.Center, modifier = Modifier.fillMaxSize().padding(horizontal = 16.dp)) {
            NameLine("More")
            QuietLine("${typeWords(type)} in the guide")
        }
    }
}

@Composable
internal fun NameLine(
    text: String,
    modifier: Modifier = Modifier,
    lines: Int = 1,
) {
    Text(
        text = text,
        fontSize = BenflixType.lead,
        lineHeight = BenflixType.lead * 1.2f,
        fontWeight = FontWeight.Medium,
        maxLines = lines,
        overflow = TextOverflow.Ellipsis,
        modifier = modifier,
    )
}

@Composable
internal fun QuietLine(
    text: String,
    modifier: Modifier = Modifier,
) {
    Text(
        text = text,
        fontSize = BenflixType.small,
        color = LocalContentColor.current.copy(alpha = .72f),
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
        modifier = modifier,
    )
}

private val CHANNEL_CARD = 228.dp
private val COVER_CARD = 268.dp
private val CARD_TALL = 126.dp
private val WORDS_GAP = 24.dp
