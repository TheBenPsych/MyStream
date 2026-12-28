package com.github.damontecres.wholphin.ui.main

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.focusGroup
import androidx.compose.foundation.gestures.LocalBringIntoViewSpec
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.focusRestorer
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.layout.layout
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.tv.material3.ClickableSurfaceDefaults
import androidx.tv.material3.Text
import com.github.damontecres.wholphin.ui.door.DoorFrameState
import com.github.damontecres.wholphin.ui.door.DoorPoster
import com.github.damontecres.wholphin.ui.door.POSTER_RATIO
import com.github.damontecres.wholphin.ui.formatTime
import com.github.damontecres.wholphin.ui.nav.LocalTopBarOverlap
import com.github.damontecres.wholphin.ui.nav.TitleTrail
import com.github.damontecres.wholphin.ui.nav.rememberTapAgainList
import com.github.damontecres.wholphin.ui.setup.UserIconCardImage
import com.github.damontecres.wholphin.ui.theme.BenflixColors
import com.github.damontecres.wholphin.ui.theme.BenflixShapes
import com.github.damontecres.wholphin.ui.theme.BenflixSpace
import com.github.damontecres.wholphin.ui.theme.BenflixType
import com.github.damontecres.wholphin.ui.theme.BenflixWeight
import com.github.damontecres.wholphin.ui.theme.Glowfin
import com.github.damontecres.wholphin.ui.touch.rememberIsTv
import com.github.damontecres.wholphin.ui.tryRequestFocus
import com.github.damontecres.wholphin.ui.util.LazyColumn
import com.github.damontecres.wholphin.ui.util.LocalClock
import com.github.damontecres.wholphin.ui.util.OwnPart
import com.github.damontecres.wholphin.ui.util.Surface
import com.github.damontecres.wholphin.ui.util.items
import com.github.damontecres.wholphin.ui.util.itemsIndexed
import com.github.damontecres.wholphin.ui.util.scrollAsOneBlock
import kotlinx.coroutines.delay
import java.time.LocalDateTime
import java.time.temporal.ChronoUnit
import java.util.UUID

/**
 * Light Trails, part 1 (Ben approved 2026-12-23): Home > What fits tonight. Move along the light to the time you want
 * to be done by, say who's here, and the covers below are what still fits, each with the time it would end.
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
internal fun HomeFits(
    frame: DoorFrameState,
    modifier: Modifier,
    /** Watching together: who was ticked on Who's watching */
    couch: Set<UUID> = emptySet(),
    viewModel: FitsViewModel = hiltViewModel(),
) {
    var landing by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) {
        viewModel.load()
        if (couch.isNotEmpty() && viewModel.sitDown(couch)) landing = true
    }
    val state by viewModel.state.collectAsState()
    val isTv = rememberIsTv()
    val context = LocalContext.current
    // (made again when the minute on the clock changes, not every two seconds)
    val minute = LocalClock.current.timeString.value
    val now = remember(minute) { LocalDateTime.now().truncatedTo(ChronoUnit.MINUTES) }
    val stops = remember(now) { Fits.stops(now) }
    val at = viewModel.stop.intValue.coerceIn(0, stops.size)
    val stop = stops.getOrNull(at)
    val room = stop?.let { Fits.minutesTo(now, it) }
    val fits =
        remember(state.titles, state.seen, state.here, room) { Fits.fitting(state.titles, room, state.seen, state.here) }

    val list = rememberTapAgainList()
    // The line of the page the remote is on: 0 is the top (people and times), then the rows of covers
    var line by remember { mutableIntStateOf(0) }
    var lit by remember { mutableStateOf<UUID?>(null) }
    var toTop by remember { mutableIntStateOf(0) }
    val times = remember { FocusRequester() }
    // Home opened on this page, so the remote starts on the times
    LaunchedEffect(landing) {
        if (!landing || !isTv) return@LaunchedEffect
        delay(LAND_MS)
        times.tryRequestFocus()
        landing = false
    }
    frame.toTop = { toTop++ }
    LaunchedEffect(toTop) {
        if (toTop == 0) return@LaunchedEffect
        list.scrollToItem(0)
        if (isTv) times.tryRequestFocus()
    }
    LaunchedEffect(line) {
        frame.atTop = line == 0
        frame.deep = isTv && line > 1
    }
    DisposableEffect(Unit) {
        onDispose {
            frame.atTop = true
            frame.deep = false
        }
    }

    BoxWithConstraints(modifier.fillMaxSize()) {
        val overlap = LocalTopBarOverlap.current
        val side = if (isTv) BenflixSpace.tvEdge else BenflixSpace.phoneEdge
        val across = ((maxWidth - side * 2 + GAP) / ((if (isTv) COVER else PHONE_COVER) + GAP)).toInt().coerceAtLeast(3)
        val cover = if (isTv) COVER else (maxWidth - side * 2 - GAP * (across - 1)) / across
        val density = LocalDensity.current
        val restPx = with(density) { overlap.toPx() }
        val firstRowPx = with(density) { (overlap + HEAD_HEIGHT + LINE_GAP).toPx() }
        val stopPx = with(density) { (overlap + ROW_STOP).toPx() }
        // The top and the first row of covers stand still; the rows after it stop right under the plain line
        val spec =
            remember(firstRowPx, stopPx, restPx) {
                HomeRowSpec {
                    when (line) {
                        0 -> restPx
                        1 -> firstRowPx
                        else -> stopPx
                    }
                }
            }
        val defaultSpec = LocalBringIntoViewSpec.current
        CompositionLocalProvider(LocalBringIntoViewSpec provides if (isTv) spec else defaultSpec) {
            LazyColumn(
                state = list,
                contentPadding = PaddingValues(top = overlap, bottom = 40.dp),
                verticalArrangement = Arrangement.spacedBy(LINE_GAP),
                modifier = Modifier.fillMaxSize(),
            ) {
                item(key = "top") {
                    Column(
                        Modifier
                            .fillMaxWidth()
                            .then(if (isTv) Modifier.height(HEAD_HEIGHT) else Modifier.padding(top = 8.dp))
                            .scrollAsOneBlock()
                            .onFocusChanged { if (it.hasFocus) line = 0 },
                    ) {
                        val words: @Composable () -> Unit = {
                            Column {
                                Text(
                                    text = stop?.let { "Be done by ${formatTime(context, it)}" } ?: "Watch as late as you like",
                                    color = BenflixColors.Text,
                                    fontSize = BenflixType.pageTitle,
                                    fontWeight = BenflixWeight.Name,
                                    maxLines = 1,
                                )
                                Text(
                                    text = if (state.loaded) Fits.countWords(fits.size, room, state.here.isNotEmpty()) else " ",
                                    color = BenflixColors.Soft,
                                    fontSize = BenflixType.body,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                        }
                        if (isTv) {
                            Row(Modifier.fillMaxWidth().height(HEAD_WORDS).padding(start = side, end = 20.dp)) {
                                Box(Modifier.weight(1f)) { words() }
                                WhosHere(viewModel, state)
                            }
                        } else {
                            Box(Modifier.padding(horizontal = side)) { words() }
                            Box(Modifier.horizontalScroll(rememberScrollState()).padding(horizontal = side, vertical = 8.dp)) {
                                WhosHere(viewModel, state)
                            }
                        }
                        TimeLine(
                            now = now,
                            stops = stops,
                            at = at,
                            onPick = { viewModel.stop.intValue = it },
                            modifier =
                                Modifier
                                    .then(if (isTv) Modifier else Modifier.horizontalScroll(rememberScrollState()))
                                    .focusRequester(times),
                        )
                    }
                }
                if (!state.loaded) {
                    items(2, key = { "waiting-$it" }) {
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(GAP),
                            modifier = Modifier.padding(horizontal = side),
                        ) {
                            repeat(across) {
                                Box(Modifier.size(cover, cover / POSTER_RATIO).background(BenflixColors.Raised, BenflixShapes.Card))
                            }
                        }
                    }
                } else if (fits.isEmpty()) {
                    item(key = "none") {
                        Text(
                            text =
                                if (state.here.isEmpty()) {
                                    "Nothing you haven't seen is that short. Pick a later time."
                                } else {
                                    "Nothing here is new to everyone and that short. Pick a later time."
                                },
                            color = BenflixColors.Soft,
                            fontSize = BenflixType.body,
                            modifier = Modifier.padding(horizontal = side, vertical = 12.dp),
                        )
                    }
                }
                itemsIndexed(fits.chunked(across), key = { row, _ -> "row-$row" }) { row, titles ->
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(GAP),
                        modifier =
                            Modifier
                                .fillMaxWidth()
                                .scrollAsOneBlock()
                                .onFocusChanged { if (it.hasFocus) line = row + 1 }
                                .padding(horizontal = side),
                    ) {
                        titles.forEach { title ->
                            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                DoorPoster(
                                    item = title.item,
                                    width = cover,
                                    showName = false,
                                    onClick = {
                                        TitleTrail.from(fits.map { it.item }, title.item)
                                        viewModel.navigationManager.navigateTo(title.item.destination())
                                    },
                                    onFocus = { lit = title.item.id },
                                )
                                OwnPart {
                                    Text(
                                        text = doneTime(formatTime(context, now.plusMinutes(title.minutes.toLong()))),
                                        color = if (lit == title.item.id && line == row + 1) BenflixColors.Text else BenflixColors.Muted,
                                        fontSize = BenflixType.small,
                                        maxLines = 1,
                                        modifier = Modifier.padding(top = LABEL_GAP),
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
        // (the title you're on is looked up in here, so moving redraws this line and not the page)
        if (isTv) {
            OwnPart {
                val title = fits.firstOrNull { it.item.id == lit }
                PlainLine(
                    where = stop?.let { "Done by ${formatTime(context, it)}" } ?: "Any time",
                    name = title?.item?.title.orEmpty(),
                    note = title?.words,
                    modifier =
                        Modifier
                            .fillMaxWidth()
                            .height(overlap)
                            .graphicsLayer { alpha = if (line > 1) 1f else 0f }
                            .background(Glowfin.Ink),
                ) {
                    title?.let {
                        Text(
                            text = "ends at ${formatTime(context, now.plusMinutes(it.minutes.toLong()))}",
                            color = BenflixColors.Soft,
                            fontSize = BenflixType.body,
                            maxLines = 1,
                        )
                    }
                }
            }
        }
    }
}

/** "8:30" from "8:30 PM": on the line of times and under the covers the evening is clear */
internal fun shortTime(time: String): String = time.trim().split(' ', '\u00a0', '\u202f').first()

/** "Done 8:30" under a cover: only "8:30" could also be how long it is or when it starts (Easier to use 9) */
internal fun doneTime(time: String): String = "Done ${shortTime(time)}"

/** You, and the others: OK on someone says they're watching along, and what they have seen leaves the page */
@Composable
private fun WhosHere(
    viewModel: FitsViewModel,
    state: FitsState,
) {
    val me = viewModel.me ?: return
    if (state.people.isEmpty()) return
    Row(verticalAlignment = Alignment.CenterVertically) {
        Text(
            text = "Who's here",
            color = BenflixColors.Muted,
            fontSize = BenflixType.small,
            modifier = Modifier.padding(end = 8.dp),
        )
        Box(Modifier.padding(horizontal = 7.dp)) { FitFace(me, "You", viewModel.picture(me.id), here = true) }
        state.people.take(MOST_PEOPLE).forEach { person ->
            Surface(
                onClick = { viewModel.toggle(person.id) },
                shape = ClickableSurfaceDefaults.shape(BenflixShapes.Card),
                colors =
                    ClickableSurfaceDefaults.colors(
                        containerColor = Color.Transparent,
                        contentColor = if (person.id in state.here) BenflixColors.Text else BenflixColors.Muted,
                        focusedContainerColor = BenflixColors.FocusFill,
                        focusedContentColor = BenflixColors.OnFocusFill,
                        pressedContainerColor = BenflixColors.FocusFill,
                        pressedContentColor = BenflixColors.OnFocusFill,
                    ),
                scale = ClickableSurfaceDefaults.scale(focusedScale = 1f),
            ) {
                Box(Modifier.padding(horizontal = 7.dp, vertical = 5.dp)) {
                    FitFace(person, person.name, viewModel.picture(person.id), here = person.id in state.here)
                }
            }
        }
    }
}

@Composable
private fun FitFace(
    person: FitPerson,
    name: String,
    picture: String,
    here: Boolean,
) {
    Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.width(46.dp)) {
        Box(
            Modifier
                .size(38.dp)
                .then(if (here) Modifier.border(2.dp, Glowfin.Aqua, CircleShape) else Modifier)
                .padding(4.dp)
                .alpha(if (here) 1f else AWAY),
        ) {
            UserIconCardImage(id = person.id, name = person.name, imageUrl = picture, modifier = Modifier.fillMaxSize())
        }
        Text(text = name, fontSize = BenflixType.tag, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}

/**
 * The evening as a line of light from now to as late as you like. The remote moves along it and picks as it goes; the
 * light reaches the time you're on. Down goes to the covers.
 */
@Composable
private fun TimeLine(
    now: LocalDateTime,
    stops: List<LocalDateTime>,
    at: Int,
    onPick: (Int) -> Unit,
    modifier: Modifier,
) {
    val context = LocalContext.current
    val isTv = rememberIsTv()
    val picked = remember { FocusRequester() }
    val whole = Fits.minutesTo(now, stops.last()) + AFTER_LAST
    val shares = stops.map { Fits.minutesTo(now, it) / whole.toFloat() } + 1f
    // (the logo's own purple, also in a theme whose glow is all aqua)
    val violet = Glowfin.TrailPurple
    val aqua = Glowfin.Aqua
    BoxWithConstraints(
        modifier
            .then(if (isTv) Modifier.fillMaxWidth() else Modifier)
            .height(LINE_HEIGHT)
            .focusRestorer(picked)
            .focusGroup(),
    ) {
        val width = if (isTv) maxWidth - LINE_START - LINE_END else PHONE_LINE
        Box(
            Modifier
                .width(LINE_START + width + LINE_END)
                .height(LINE_HEIGHT)
                .drawBehind {
                    val left = LINE_START.toPx()
                    val all = width.toPx()
                    val y = 12.dp.toPx()

                    fun bar(
                        to: Float,
                        thick: Float,
                        brush: Brush,
                    ) = drawRoundRect(
                        brush = brush,
                        topLeft = Offset(left, y - thick / 2),
                        size = Size(to, thick),
                        cornerRadius = CornerRadius(thick / 2),
                    )
                    val quiet = BenflixColors.Raised
                    bar(all, 3.dp.toPx(), Brush.horizontalGradient(listOf(quiet, quiet)))
                    bar(all * shares[at], 5.dp.toPx(), Brush.horizontalGradient(listOf(violet, aqua), left, left + all))
                    drawCircle(violet, 5.5.dp.toPx(), Offset(left, y))
                    shares.forEachIndexed { index, share ->
                        val center = Offset(left + all * share, y)
                        when {
                            index < at -> {
                                drawCircle(lerp(violet, aqua, share), 5.5.dp.toPx(), center)
                            }

                            index == at -> {
                                drawCircle(lerp(violet, aqua, share).copy(alpha = .45f), 14.dp.toPx(), center)
                                drawCircle(Color.White, 9.dp.toPx(), center)
                            }

                            else -> {
                                drawCircle(BenflixColors.Outline.copy(alpha = .3f), 5.5.dp.toPx(), center)
                            }
                        }
                    }
                },
        ) {
            Text(
                text = "Now",
                color = BenflixColors.Muted,
                fontSize = BenflixType.body,
                modifier = Modifier.padding(start = LINE_START, top = LABEL_TOP).centeredHere(),
            )
            shares.forEachIndexed { index, share ->
                Surface(
                    onClick = { onPick(index) },
                    shape = ClickableSurfaceDefaults.shape(BenflixShapes.Small),
                    colors =
                        ClickableSurfaceDefaults.colors(
                            containerColor = Color.Transparent,
                            contentColor = if (index == at) BenflixColors.Text else BenflixColors.Soft,
                            focusedContainerColor = BenflixColors.FocusFill,
                            focusedContentColor = BenflixColors.OnFocusFill,
                            pressedContainerColor = BenflixColors.FocusFill,
                            pressedContentColor = BenflixColors.OnFocusFill,
                        ),
                    scale = ClickableSurfaceDefaults.scale(focusedScale = 1f),
                    modifier =
                        Modifier
                            .padding(start = LINE_START + width * share, top = LABEL_TOP)
                            .centeredHere()
                            .then(if (index == at) Modifier.focusRequester(picked) else Modifier)
                            .onFocusChanged { if (it.isFocused) onPick(index) },
                ) {
                    Text(
                        text = stops.getOrNull(index)?.let { shortTime(formatTime(context, it)) } ?: "Any time",
                        fontSize = BenflixType.body,
                        fontWeight = if (index == at) FontWeight.Medium else FontWeight.Normal,
                        maxLines = 1,
                        softWrap = false,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 3.dp),
                    )
                }
            }
        }
    }
}

/** Puts the middle of this at the place it would start */
private fun Modifier.centeredHere(): Modifier =
    layout { measurable, constraints ->
        val placeable = measurable.measure(constraints.copy(minWidth = 0, maxWidth = androidx.compose.ui.unit.Constraints.Infinity))
        layout(0, placeable.height) { placeable.place(-placeable.width / 2, 0) }
    }

/** The page is put together before the remote lands on it */
private const val LAND_MS = 300L

private val COVER = 98.dp
private val PHONE_COVER = 104.dp
private val GAP = 10.dp
private val LINE_GAP = 14.dp
private val LABEL_GAP = 6.dp
private val ROW_STOP = 10.dp
private val HEAD_WORDS = 76.dp
private val LINE_HEIGHT = 62.dp
private val HEAD_HEIGHT = 140.dp
private val LINE_START = 26.dp
private val LINE_END = 58.dp
private val LABEL_TOP = 28.dp
private val PHONE_LINE = 460.dp

/** "Any time" stands this many minutes after the last time on the line */
private const val AFTER_LAST = 34L
private const val AWAY = .35f
private const val MOST_PEOPLE = 5
