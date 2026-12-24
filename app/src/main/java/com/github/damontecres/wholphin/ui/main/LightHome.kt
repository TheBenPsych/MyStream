package com.github.damontecres.wholphin.ui.main

import android.os.SystemClock
import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.AnimationSpec
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.BringIntoViewSpec
import androidx.compose.foundation.gestures.LocalBringIntoViewSpec
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.layout.LazyLayoutCacheWindow
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.tv.material3.Text
import coil3.compose.AsyncImage
import com.github.damontecres.wholphin.R
import com.github.damontecres.wholphin.data.model.BaseItem
import com.github.damontecres.wholphin.services.LiteMode
import com.github.damontecres.wholphin.ui.LocalImageUrlService
import com.github.damontecres.wholphin.ui.components.rankedLead
import com.github.damontecres.wholphin.ui.door.DoorEntry
import com.github.damontecres.wholphin.ui.door.DoorFrameState
import com.github.damontecres.wholphin.ui.door.DoorPageState
import com.github.damontecres.wholphin.ui.door.DoorRow
import com.github.damontecres.wholphin.ui.door.DoorRowStyle
import com.github.damontecres.wholphin.ui.door.DoorScoreIcons
import com.github.damontecres.wholphin.ui.door.DoorViewModel
import com.github.damontecres.wholphin.ui.door.LEFT_WORDS
import com.github.damontecres.wholphin.ui.door.POSTER_RATIO
import com.github.damontecres.wholphin.ui.door.PrefetchEpisodeArtWidths
import com.github.damontecres.wholphin.ui.door.TopWaiting
import com.github.damontecres.wholphin.ui.door.WaitingRow
import com.github.damontecres.wholphin.ui.door.doorFacts
import com.github.damontecres.wholphin.ui.door.doorTag
import com.github.damontecres.wholphin.ui.door.doorTimeLeft
import com.github.damontecres.wholphin.ui.door.entries
import com.github.damontecres.wholphin.ui.door.titleArtUrl
import com.github.damontecres.wholphin.ui.formatTime
import com.github.damontecres.wholphin.ui.nav.LocalTopBarOverlap
import com.github.damontecres.wholphin.ui.theme.BenflixColors
import com.github.damontecres.wholphin.ui.theme.BenflixMotion
import com.github.damontecres.wholphin.ui.theme.BenflixSpace
import com.github.damontecres.wholphin.ui.theme.BenflixType
import com.github.damontecres.wholphin.ui.theme.BenflixWeight
import com.github.damontecres.wholphin.ui.theme.Glowfin
import com.github.damontecres.wholphin.ui.tryRequestFocus
import com.github.damontecres.wholphin.ui.util.LastRemoteKey
import com.github.damontecres.wholphin.ui.util.LocalClock
import com.github.damontecres.wholphin.ui.util.ScrollSlideSpec
import com.github.damontecres.wholphin.ui.util.onFirstUserMove
import com.github.damontecres.wholphin.ui.util.rememberCoverRowSpec
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withTimeoutOrNull
import org.jellyfin.sdk.model.api.BaseItemKind
import org.jellyfin.sdk.model.extensions.ticks

/**
 * Light Trails, part 1 (Ben approved 2026-12-23): Home on a TV. The words about the cover you're on stand at the top
 * left and its picture at the top right, cut on a curve with the logo's five lines along it. Going down one row turns
 * it into a page of covers: everything slides up as one sheet, the picture is gone, and one plain line at the top
 * names the cover you're on. Back (or Up) brings the top back.
 *
 * Made for browsing fast on an old TV. The words change at once and the picture only after you stop, nothing opens as
 * you pass, and while the page slides only finished layers move (their place is read while drawing).
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
internal fun LightHome(
    state: DoorPageState,
    viewModel: DoorViewModel,
    frame: DoorFrameState,
    onClick: (BaseItem) -> Unit,
    modifier: Modifier,
    /** Right after someone was picked: how much of the light is there, 0 to 1 (only read while drawing) */
    intro: () -> Float,
) {
    // The cover you're on. The words follow it at once; the picture waits until you stop.
    val focused = remember { mutableStateOf<BaseItem?>(null) }
    val rested = remember { mutableStateOf<BaseItem?>(null) }
    val onPage = remember(state.rows) { state.rows.flatMapTo(HashSet()) { r -> r.items.map { it.id } } }
    val firstItem = state.rows.firstNotNullOfOrNull { it.items.firstOrNull() }
    val firstKey = state.rows.firstOrNull()?.key
    val savedRow = viewModel.focusedRow.takeIf { viewModel.userMoved }
    val targetRow = state.rows.firstOrNull { it.key == savedRow }?.key ?: firstKey
    val targetIndex = if (savedRow != null && targetRow == savedRow) viewModel.focusedIndex else 0
    val litRow = remember { mutableStateOf(savedRow) }
    val firstKeyNow = remember { mutableStateOf(firstKey) }
    firstKeyNow.value = state.entries().firstOrNull()?.key
    val onFirst: () -> Boolean = { litRow.value == null || litRow.value == firstKeyNow.value }

    LaunchedEffect(Unit) {
        snapshotFlow { focused.value }.collectLatest { item ->
            if (item == null) return@collectLatest
            if (rested.value != null) delay(REST_MS)
            rested.value = item
            viewModel.rested(item)
        }
    }
    // A title that has left the rows (watched to the end) is not described any more
    LaunchedEffect(onPage) {
        if (focused.value?.id !in onPage) focused.value = null
        if (rested.value?.id !in onPage) rested.value = null
    }

    val restore = remember { FocusRequester() }
    var restored by remember { mutableStateOf(false) }
    var rowsHaveFocus by remember { mutableStateOf(false) }
    var topRequest by remember { mutableIntStateOf(0) }
    LaunchedEffect(Unit) {
        // Wait until the first row has really loaded (not a grey placeholder), so the remote starts on its first cover
        withTimeoutOrNull(FIRST_WAIT_MS) {
            snapshotFlow {
                val st = viewModel.state.value
                st.loaded || st.entries().firstOrNull() is DoorEntry.Real
            }.first { it }
        }
        snapshotFlow {
            viewModel.state.value.rows
                .isNotEmpty()
        }.first { it }
        delay(SETTLE_MS)
        // One request isn't enough when the first cover isn't drawn yet: keep asking until it has the remote or a
        // button is pressed
        val askedAt = SystemClock.uptimeMillis()
        var tries = 0
        while (tries++ < FIRST_TRIES && !rowsHaveFocus && LastRemoteKey.pressAt <= askedAt) {
            restore.tryRequestFocus()
            delay(FIRST_RETRY_MS)
        }
        restored = true
    }
    val context = LocalContext.current
    val short = remember { LiteMode.isShortOfMemory(context) }
    val columnState =
        rememberLazyListState(
            // The rows just below and above are built in spare moments, so Down and Up find them ready
            cacheWindow =
                LazyLayoutCacheWindow(
                    aheadFraction = if (short) ROWS_AHEAD_SHORT else ROWS_AHEAD,
                    behindFraction = if (short) ROWS_BEHIND_SHORT else ROWS_BEHIND,
                ),
            initialFirstVisibleItemIndex = state.rows.indexOfFirst { it.key == targetRow }.coerceAtLeast(0),
        )
    LaunchedEffect(Unit) {
        snapshotFlow { onFirst() }.collect {
            frame.atTop = it
            frame.deep = !it
        }
    }
    frame.toTop = {
        viewModel.focusedRow = firstKey
        viewModel.focusedIndex = 0
        litRow.value = firstKey
        topRequest++
    }
    LaunchedEffect(topRequest) {
        if (topRequest == 0) return@LaunchedEffect
        columnState.scrollToItem(0)
        delay(SETTLE_MS * 2)
        restore.tryRequestFocus()
    }
    // A row that loads in above the first one: go back to the very top and onto its first cover
    LaunchedEffect(firstKey, restored) {
        if (!restored || viewModel.userMoved || firstKey == null) return@LaunchedEffect
        columnState.scrollToItem(0)
        delay(SETTLE_MS)
        restore.tryRequestFocus()
    }
    // A finished title leaves Keep watching while the remote is on it: put the remote back on the same row
    var lostAt by remember { mutableStateOf(0L) }
    val signature = state.rows.map { r -> r.key to r.items.map { it.id } }
    LaunchedEffect(signature) {
        val changedAt = System.currentTimeMillis()
        if (!restored) return@LaunchedEffect
        delay(SETTLE_MS)
        if (!rowsHaveFocus && lostAt >= changedAt - SETTLE_MS) restore.tryRequestFocus()
    }
    PrefetchEpisodeArtWidths(remember(state.rows) { state.rows.flatMap { it.items } })

    BoxWithConstraints(modifier = modifier.fillMaxSize().onFirstUserMove { viewModel.userMoved = true }) {
        // Everything is drawn for a page 828 wide (a 960 TV next to the menu) and grows with a bigger one
        val grow = (maxWidth / PAGE_WIDTH).coerceIn(LEAST_GROW, MOST_GROW)
        val top = TOP_ROOM * grow
        val bar = LocalTopBarOverlap.current.coerceAtLeast(BAR_LEAST)
        val density = LocalDensity.current
        val topPx = with(density) { top.toPx() }
        val stopPx = with(density) { (bar + BAR_GAP).toPx() }
        // How far the page has slid up (only read while drawing)
        val slid = remember(columnState, topPx) { { columnState.slid(topPx) } }

        val notes: (BaseItem) -> String? = { item ->
            state.rows
                .firstOrNull { it.key == (litRow.value ?: firstKey) }
                ?.notes
                ?.get(item.id.toString())
        }

        Box(
            Modifier.fillMaxWidth().height(top).graphicsLayer {
                val up = slid()
                translationY = -up
                alpha = if (up >= topPx) 0f else 1f
            },
        ) {
            HomePicture(
                item = { rested.value?.takeIf { it.id in onPage } ?: firstItem },
                grow = grow,
                intro = intro,
            )
            HomeWords(
                focused = focused,
                rested = rested,
                first = firstItem,
                notes = notes,
                modifier = Modifier.padding(start = SIDE, top = bar).width(WORDS_WIDTH),
            )
        }

        val defaultSpec = LocalBringIntoViewSpec.current
        // The first row stands under the picture; every other row stops right under the plain line
        val rowSpec = remember(topPx, stopPx) { HomeRowSpec { if (onFirst()) topPx else stopPx } }
        CompositionLocalProvider(LocalBringIntoViewSpec provides rowSpec) {
            LazyColumn(
                state = columnState,
                contentPadding = PaddingValues(top = top, bottom = BOTTOM_ROOM),
                verticalArrangement = Arrangement.spacedBy(ROW_GAP),
                modifier =
                    Modifier.fillMaxSize().onFocusChanged {
                        if (rowsHaveFocus && !it.hasFocus) lostAt = System.currentTimeMillis()
                        rowsHaveFocus = it.hasFocus
                    },
            ) {
                state.entries().forEach { entry ->
                    val row = (entry as? DoorEntry.Real)?.row
                    item(key = entry.key) {
                        if (row == null) {
                            WaitingRow(posterWidth = COVER, showName = false)
                            return@item
                        }
                        // A Top 10 cover has its number to its left, so it rests further in
                        val lead = if (row.style == DoorRowStyle.TOP10) rankedLead(SIDE, COVER / POSTER_RATIO) else SIDE
                        CompositionLocalProvider(LocalBringIntoViewSpec provides rememberCoverRowSpec(defaultSpec, lead)) {
                            DoorRow(
                                row = row,
                                posterWidth = COVER,
                                wideWidth = WIDE_COVER,
                                showName = false,
                                onOpen = { viewModel.navigationManager.navigateTo(it) },
                                startIndex = if (row.key == targetRow) targetIndex else 0,
                                focusRequester = if (row.key == targetRow) restore else null,
                                focusIndex = targetIndex,
                                scrollKey = if (row.key == targetRow) topRequest else 0,
                                dim = { rowsHaveFocus && litRow.value != null && litRow.value != row.key },
                                dimBy = DIM,
                                onClick = onClick,
                                onSeeAll = {},
                                onFocus = { index, item ->
                                    focused.value = item
                                    viewModel.focusedRow = row.key
                                    viewModel.focusedIndex = index
                                },
                                // (the row itself says it has the remote, also a row of titles to ask for)
                                modifier = Modifier.onFocusChanged { if (it.hasFocus) litRow.value = row.key },
                            )
                        }
                    }
                }
            }
        }

        HomeLine(
            focused = focused,
            rested = rested,
            notes = notes,
            rowName = {
                state.rows
                    .firstOrNull { it.key == litRow.value }
                    ?.takeIf { it.style == DoorRowStyle.DISCOVER }
                    ?.title
            },
            modifier =
                Modifier
                    .fillMaxWidth()
                    .height(bar)
                    .graphicsLayer { alpha = ((slid() / topPx - BAR_FROM) / BAR_OVER).coerceIn(0f, 1f) }
                    .background(Glowfin.Ink),
        )
    }
}

/** How many pixels the page has slid up: all of the top once the first row is out of sight */
private fun LazyListState.slid(topPx: Float): Float {
    val first = layoutInfo.visibleItemsInfo.firstOrNull { it.index == 0 }
    if (first == null) return if (layoutInfo.totalItemsCount == 0) 0f else topPx
    return (-first.offset).toFloat().coerceIn(0f, topPx)
}

/** Up and down: the row you go to slides to its place in one move */
internal class HomeRowSpec(
    private val place: () -> Float,
) : BringIntoViewSpec {
    @Suppress("OVERRIDE_DEPRECATION", "DEPRECATION")
    override val scrollAnimationSpec: AnimationSpec<Float>
        get() = ScrollSlideSpec

    override fun calculateScrollDistance(
        offset: Float,
        size: Float,
        containerSize: Float,
    ): Float = offset - place()
}

/** The picture at the top right, cut on a curve, with the logo's five lines running along its edge */
@Composable
private fun HomePicture(
    item: () -> BaseItem?,
    grow: Float,
    intro: () -> Float,
) {
    val title = item()
    val images = LocalImageUrlService.current
    val density = LocalDensity.current
    var url by remember { mutableStateOf<String?>(null) }
    LaunchedEffect(title?.id, grow) {
        val fill = with(density) { (PICTURE_FULL_HEIGHT * grow).roundToPx() }
        url = title?.let { titleArtUrl(images, it, fill) }
    }
    val ink = Glowfin.Ink
    Box(
        Modifier
            .offset(x = PICTURE_LEFT * grow, y = PICTURE_TOP * grow)
            .size(PICTURE_WIDTH * grow, PICTURE_HEIGHT * grow)
            .graphicsLayer { alpha = intro() }
            .clip(PictureCurve),
    ) {
        Crossfade(targetState = url, animationSpec = BenflixMotion.slow(), label = "homePicture") { picture ->
            if (picture != null) {
                AsyncImage(
                    model = picture,
                    contentDescription = null,
                    contentScale = ContentScale.Crop,
                    alignment = Alignment.TopCenter,
                    modifier =
                        Modifier
                            .fillMaxSize()
                            .padding(start = PICTURE_INSET * grow)
                            .drawWithContent {
                                drawContent()
                                // Its left side melts into the page before the words begin
                                val melt = size.width * MELT
                                drawRect(
                                    Brush.horizontalGradient(0f to ink, 1f to Color.Transparent, startX = 0f, endX = melt),
                                    size = Size(melt, size.height),
                                )
                            },
                )
            }
        }
    }
    // The five lines: one finished picture. At the start-up they are uncovered from left to right.
    AsyncImage(
        model = R.drawable.light_ribbon,
        contentDescription = null,
        contentScale = ContentScale.FillBounds,
        modifier =
            Modifier
                .offset(x = RIBBON_LEFT * grow, y = PICTURE_TOP * grow)
                .size(RIBBON_WIDTH * grow, RIBBON_HEIGHT * grow)
                .drawWithContent {
                    val shown = intro()
                    if (shown >= 1f) {
                        drawContent()
                    } else {
                        clipRect(right = size.width * shown) { this@drawWithContent.drawContent() }
                    }
                },
    )
}

/** The curve the picture is cut on, for a box of any size */
private val PictureCurve =
    androidx.compose.foundation.shape.GenericShape { size, _ ->
        val w = size.width
        val h = size.height
        moveTo(0f, h)
        cubicTo(w * .3523f, h * .993f, w * .4170f, h * .595f, w * .5131f, 0f)
        lineTo(w, 0f)
        lineTo(w, h)
        close()
    }

/** Name, facts and scores on one line, where you are, and three lines of the story */
@Composable
private fun HomeWords(
    focused: State<BaseItem?>,
    rested: State<BaseItem?>,
    first: BaseItem?,
    notes: (BaseItem) -> String?,
    modifier: Modifier,
) {
    val item = focused.value ?: rested.value ?: first
    if (item == null) {
        TopWaiting(modifier)
        return
    }
    Column(modifier) {
        val name = item.title.orEmpty()
        Text(
            text = name,
            color = BenflixColors.Text,
            fontSize = if (name.length > LONG_NAME) BenflixType.titleLong else BenflixType.title,
            fontWeight = BenflixWeight.Name,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.height(NAME_HEIGHT),
        )
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            modifier = Modifier.height(FACTS_HEIGHT),
        ) {
            val facts = remember(item) { doorFacts(item) }
            Text(
                text = facts,
                color = BenflixColors.Muted,
                fontSize = BenflixType.small,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f, fill = false),
            )
            // (the scores are looked up, so they come with the picture, once you stop; nothing after them moves)
            val still = rested.value ?: first
            if (still?.id == item.id) DoorScoreIcons(item = item)
        }
        HomeNote(item, notes(item))
        val story = item.data.overview
        if (!story.isNullOrBlank()) {
            Text(
                text = story,
                color = LEFT_WORDS,
                fontSize = BenflixType.body,
                lineHeight = BenflixType.body * STORY_LINE,
                maxLines = STORY_LINES,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.padding(top = 8.dp).widthIn(max = STORY_WIDTH),
            )
        }
    }
}

/** "S2 E4 · 31 min left · ends at 8:51 PM", "New movie", "Season 2, episode 2 · Tomorrow" */
@Composable
private fun HomeNote(
    item: BaseItem,
    note: String?,
) {
    val words = note ?: homeNoteNow(item) ?: return
    Text(
        text = words,
        color = Glowfin.Aqua,
        fontSize = BenflixType.body,
        fontWeight = FontWeight.Medium,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
        modifier = Modifier.padding(top = 4.dp),
    )
}

/** [homeNote] by the clock on the wall (made again when its minute changes, not every two seconds) */
@Composable
private fun homeNoteNow(item: BaseItem): String? {
    val context = LocalContext.current
    val minute = LocalClock.current.timeString.value
    return remember(item, minute) {
        homeNote(item) { minutes ->
            formatTime(
                context,
                java.time.LocalTime
                    .now()
                    .plusMinutes(minutes),
            )
        }
    }
}

/** Where you are in a title, or null when there is nothing to say. [at] words the time so many minutes from now. */
internal fun homeNote(
    item: BaseItem,
    at: (Long) -> String,
): String? {
    val d = item.data
    val episode = item.type == BaseItemKind.EPISODE
    val where =
        if (episode) {
            listOfNotNull(d.parentIndexNumber?.let { "S$it" }, d.indexNumber?.let { "E$it" })
                .joinToString(" ")
                .takeIf { it.isNotEmpty() }
        } else {
            null
        }
    val total = d.runTimeTicks?.ticks
    val left = total?.let { (it - item.playbackPosition).inWholeMinutes }?.takeIf { it > 0 }
    val started = item.playbackPosition.inWholeSeconds > 0
    return when {
        started && left != null -> listOfNotNull(where, doorTimeLeft(item), "ends at ${at(left)}").joinToString(" · ")
        episode && where != null -> listOfNotNull(where, d.name?.takeIf { it.isNotBlank() }).joinToString(" · ")
        else -> doorTag(item)
    }
}

/** Further down the page: "Home  Station Nine  S2 E4 · 31 min left  8.7" on one plain line instead of the big top */
@Composable
internal fun PlainLine(
    where: String,
    name: String,
    note: String?,
    modifier: Modifier,
    after: @Composable RowScope.() -> Unit = {},
) {
    Box(modifier) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            modifier = Modifier.fillMaxSize().padding(start = SIDE, end = CLOCK_ROOM, top = CLOCK_LINE),
        ) {
            Text(text = where, color = BenflixColors.Muted, fontSize = BenflixType.body, maxLines = 1)
            Text(
                text = name,
                color = BenflixColors.Text,
                fontSize = BenflixType.rowName,
                fontWeight = BenflixWeight.Name,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f, fill = false),
            )
            if (note != null) {
                Text(text = note, color = Glowfin.Aqua, fontSize = BenflixType.body, maxLines = 1, softWrap = false)
            }
            after()
        }
        Box(
            Modifier
                .align(Alignment.BottomStart)
                .fillMaxWidth()
                .height(1.dp)
                .background(Glowfin.Line),
        )
    }
}

/** The plain line on Home itself: it follows the cover you're on (its own piece, so only this is built again) */
@Composable
private fun HomeLine(
    focused: State<BaseItem?>,
    rested: State<BaseItem?>,
    rowName: () -> String?,
    notes: (BaseItem) -> String?,
    modifier: Modifier,
) {
    val row = rowName()
    val item = focused.value.takeIf { row == null }
    val note = item?.let { notes(it) ?: homeNoteNow(it) }
    PlainLine(where = "Home", name = row ?: item?.title.orEmpty(), note = note, modifier = modifier) {
        if (item != null) {
            if (note == null) {
                Text(
                    text = remember(item) { doorFacts(item) },
                    color = BenflixColors.Soft,
                    fontSize = BenflixType.body,
                    maxLines = 1,
                    softWrap = false,
                )
            }
            if (rested.value?.id == item.id) DoorScoreIcons(item = item)
        }
    }
}

private val SIDE = BenflixSpace.tvEdge

/** The page the design was drawn on: a 960 wide TV without its menu */
private val PAGE_WIDTH = 828.dp
private const val LEAST_GROW = .8f
private const val MOST_GROW = 1.5f

/** Where the first row starts */
private val TOP_ROOM = 292.dp
private val BAR_LEAST = 48.dp

/** Between the plain line and the row you're on */
private val BAR_GAP = 8.dp
private const val BAR_FROM = .45f
private const val BAR_OVER = .25f
private val CLOCK_ROOM = 176.dp

/** The words stand level with the clock, which sits a little under the middle of the header */
private val CLOCK_LINE = 12.dp

private val PICTURE_LEFT = 232.dp

/** Clear of the clock, which ends just above it */
private val PICTURE_TOP = 58.dp
private val PICTURE_WIDTH = 596.dp
private val PICTURE_HEIGHT = 229.dp
private val PICTURE_FULL_HEIGHT = 312.dp

/** The picture starts a little inside the curve's low end */
private val PICTURE_INSET = 42.dp
private const val MELT = .24f
private val RIBBON_LEFT = 22.dp
private val RIBBON_WIDTH = 806.dp
private val RIBBON_HEIGHT = 244.dp

private val COVER = 104.dp
private val WIDE_COVER = 212.dp
private val ROW_GAP = 14.dp
private val BOTTOM_ROOM = 40.dp
private const val DIM = .28f

private val WORDS_WIDTH = 430.dp
private val STORY_WIDTH = 340.dp
private const val STORY_LINES = 3
private const val STORY_LINE = 1.35f
private const val LONG_NAME = 22
private val NAME_HEIGHT = 42.dp
private val FACTS_HEIGHT = 24.dp

private const val REST_MS = 300L
private const val SETTLE_MS = 80L
private const val FIRST_WAIT_MS = 4_000L
private const val FIRST_RETRY_MS = 100L
private const val FIRST_TRIES = 20

/**
 * How much is built ahead, as a share of the page. This page is the whole screen tall (the list on the other pages is
 * only the part under the top), so the same share means twice as many rows: 1.5 and 1 kept nine or ten rows of covers
 * built at once. This is two rows below and one above, and one and one on a TV short of memory.
 */
private const val ROWS_AHEAD = .8f
private const val ROWS_BEHIND = .4f
private const val ROWS_AHEAD_SHORT = .4f
private const val ROWS_BEHIND_SHORT = .3f
