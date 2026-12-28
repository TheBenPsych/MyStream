package com.github.damontecres.wholphin.ui.main

import android.os.SystemClock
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
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.tv.material3.Text
import com.github.damontecres.wholphin.data.model.BaseItem
import com.github.damontecres.wholphin.data.model.DiscoverItem
import com.github.damontecres.wholphin.data.model.SeerrItemType
import com.github.damontecres.wholphin.services.LiteMode
import com.github.damontecres.wholphin.ui.components.rankedLead
import com.github.damontecres.wholphin.ui.door.DoorEntry
import com.github.damontecres.wholphin.ui.door.DoorFrameState
import com.github.damontecres.wholphin.ui.door.DoorPageState
import com.github.damontecres.wholphin.ui.door.DoorRow
import com.github.damontecres.wholphin.ui.door.DoorRowData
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
import com.github.damontecres.wholphin.ui.formatTime
import com.github.damontecres.wholphin.ui.nav.LocalTopBarOverlap
import com.github.damontecres.wholphin.ui.theme.BenflixColors
import com.github.damontecres.wholphin.ui.theme.BenflixSpace
import com.github.damontecres.wholphin.ui.theme.BenflixType
import com.github.damontecres.wholphin.ui.theme.BenflixWeight
import com.github.damontecres.wholphin.ui.theme.Glowfin
import com.github.damontecres.wholphin.ui.theme.KidsLook
import com.github.damontecres.wholphin.ui.tryRequestFocus
import com.github.damontecres.wholphin.ui.util.LastRemoteKey
import com.github.damontecres.wholphin.ui.util.LazyColumn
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
 * left and its picture at the top right, standing on the logo's five lines ([HomePicture]). That top half
 * never moves (Ben 2026-12-24): only the rows under it scroll, one at a time, and it always describes the cover you're on,
 * also a title to ask for that isn't on Glowfin yet.
 *
 * Made for browsing fast on an old TV. The words change at once and the picture only after you stop, nothing opens as
 * you pass, and only the rows are drawn again while they slide.
 *
 * Part 2 (Ben 2026-12-26): For you on Movies, Shows and Anime is this same page with its own rows.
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
    intro: () -> Float = { 1f },
    onSeeAll: (DoorRowData) -> Unit = {},
) {
    // The cover you're on. The words follow it at once; the picture waits until you stop.
    val focused = remember { mutableStateOf<BaseItem?>(null) }
    val rested = remember { mutableStateOf<BaseItem?>(null) }
    // The same for a title to ask for (Trending, not on Glowfin); null while you're on a cover of your own
    val asked = remember { mutableStateOf<DiscoverItem?>(null) }
    val restedAsk = remember { mutableStateOf<DiscoverItem?>(null) }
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
    LaunchedEffect(Unit) {
        snapshotFlow { asked.value }.collectLatest { item ->
            delay(REST_MS)
            restedAsk.value = item
        }
    }
    // A title that has left the rows (watched to the end) is not described any more
    LaunchedEffect(onPage) {
        if (focused.value?.id !in onPage) focused.value = null
        if (rested.value?.id !in onPage) rested.value = null
        if (state.rows.none { row -> row.discover.any { it.id == asked.value?.id } }) asked.value = null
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
        val grow = homeGrow(maxWidth)
        val top = homeTopTall(maxWidth)
        // The words end before the picture begins
        val words = homeWordsWide(maxWidth)
        val bar = LocalTopBarOverlap.current.coerceAtLeast(BAR_LEAST)
        val density = LocalDensity.current

        val notes: (BaseItem) -> String? = { item ->
            state.rows
                .firstOrNull { it.key == (litRow.value ?: firstKey) }
                ?.notes
                ?.get(item.id.toString())
        }

        Box(Modifier.fillMaxWidth().height(top)) {
            HomePicture(
                item = { rested.value?.takeIf { it.id in onPage } ?: firstItem },
                ask = { restedAsk.value },
                grow = grow,
                intro = intro,
            )
            HomeWords(
                focused = focused,
                rested = rested,
                asked = asked,
                first = firstItem,
                notes = notes,
                modifier = Modifier.padding(start = SIDE, top = bar).width(words),
            )
        }

        val defaultSpec = LocalBringIntoViewSpec.current
        // The row you're on stands right under the top half, whole down to the frame of its lit cover
        val rowSpec = remember(density) { HomeRowSpec(under = with(density) { UNDER_ROW.toPx() }) { 0f } }
        CompositionLocalProvider(LocalBringIntoViewSpec provides rowSpec) {
            LazyColumn(
                state = columnState,
                contentPadding = PaddingValues(bottom = BOTTOM_ROOM),
                verticalArrangement = Arrangement.spacedBy(ROW_GAP),
                modifier =
                    Modifier.fillMaxSize().padding(top = top).onFocusChanged {
                        if (rowsHaveFocus && !it.hasFocus) lostAt = System.currentTimeMillis()
                        rowsHaveFocus = it.hasFocus
                    },
            ) {
                state.entries().forEach { entry ->
                    val row = (entry as? DoorEntry.Real)?.row
                    item(key = entry.key) {
                        if (row == null) {
                            WaitingRow(posterWidth = LIGHT_COVER, showName = false)
                            return@item
                        }
                        // A Top 10 cover has its number to its left, so it rests further in
                        val lead = if (row.style == DoorRowStyle.TOP10) rankedLead(SIDE, LIGHT_COVER / POSTER_RATIO) else SIDE
                        CompositionLocalProvider(LocalBringIntoViewSpec provides rememberCoverRowSpec(defaultSpec, lead)) {
                            DoorRow(
                                row = row,
                                posterWidth = LIGHT_COVER,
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
                                onSeeAll = { onSeeAll(row) },
                                onFocusAsk = { asked.value = it },
                                onFocus = { index, item ->
                                    asked.value = null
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
    }
}

/** Up and down: the row you go to slides to its place in one move */
internal class HomeRowSpec(
    /** Room to keep under a row that is as tall as the page: it then goes up that little further. Null = never */
    private val under: Float? = null,
    private val place: () -> Float,
) : BringIntoViewSpec {
    @Suppress("OVERRIDE_DEPRECATION", "DEPRECATION")
    override val scrollAnimationSpec: AnimationSpec<Float>
        get() = ScrollSlideSpec

    override fun calculateScrollDistance(
        offset: Float,
        size: Float,
        containerSize: Float,
    ): Float = offset - place() + (under?.let { (size + it - containerSize).coerceAtLeast(0f) } ?: 0f)
}

/** Name, facts and scores on one line, where you are, and three lines of the story */
@Composable
private fun HomeWords(
    focused: State<BaseItem?>,
    rested: State<BaseItem?>,
    asked: State<DiscoverItem?>,
    first: BaseItem?,
    notes: (BaseItem) -> String?,
    modifier: Modifier,
) {
    val ask = asked.value
    if (ask != null) {
        val kind = if (ask.type == SeerrItemType.TV) "Show" else "Movie"
        TopWords(
            name = ask.title.orEmpty(),
            facts =
                listOfNotNull(
                    ask.releaseDate?.year?.toString(),
                    kind,
                ).joinToString(" · "),
            story = ask.overview,
            note = { if (ask.jellyfinItemId == null) NoteLine("Not on Glowfin yet") },
            modifier = modifier,
        )
        return
    }
    val item = focused.value ?: rested.value ?: first
    if (item == null) {
        TopWaiting(modifier)
        return
    }
    TopWords(
        name = item.title.orEmpty(),
        facts = remember(item) { doorFacts(item) },
        story = item.data.overview,
        // (the scores are looked up, so they come with the picture, once you stop; nothing after them moves. Kids has none)
        scores = { if (!KidsLook.on && (rested.value ?: first)?.id == item.id) DoorScoreIcons(item = item) },
        note = { HomeNote(item, notes(item)) },
        modifier = modifier,
    )
}

/** The words at the top left of Home, Movies, Shows, Anime and Requests */
@Composable
internal fun TopWords(
    name: String,
    facts: String,
    story: String?,
    modifier: Modifier,
    note: @Composable () -> Unit,
    storyLines: Int = STORY_LINES,
    scores: @Composable () -> Unit = {},
) {
    Column(modifier) {
        val size = if (name.length > LONG_NAME) BenflixType.titleLong else BenflixType.title
        Text(
            text = name,
            color = BenflixColors.Text,
            fontSize = size,
            lineHeight = size * NAME_LINE,
            fontWeight = BenflixWeight.Name,
            // (a long name gets a second line, so it is there in full)
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.padding(bottom = 4.dp),
        )
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            modifier = Modifier.height(FACTS_HEIGHT),
        ) {
            Text(
                text = facts,
                color = BenflixColors.Muted,
                fontSize = BenflixType.small,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f, fill = false),
            )
            scores()
        }
        note()
        if (!story.isNullOrBlank()) {
            Text(
                text = story,
                color = LEFT_WORDS,
                fontSize = BenflixType.body,
                lineHeight = BenflixType.body * STORY_LINE,
                maxLines = storyLines,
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
    NoteLine(note ?: homeNoteNow(item) ?: return)
}

@Composable
private fun NoteLine(words: String) {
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

/** What fits tonight, further down the page: the title you're on, on one plain line instead of the words along the top */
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

private val SIDE = BenflixSpace.tvEdge

/** The page the design was drawn on: a 960 wide TV without its menu */
private val PAGE_WIDTH = 828.dp
private const val LEAST_GROW = .8f
private const val MOST_GROW = 1.5f

/** How much bigger than on a 960 wide TV everything on Home is, on a page this wide */
internal fun homeGrow(page: Dp): Float = (page / PAGE_WIDTH).coerceIn(LEAST_GROW, MOST_GROW)

/** Where the first row starts */
private val TOP_ROOM = 292.dp

/** How tall the top half is on a page this wide, and how wide its words may be next to the picture */
internal fun homeTopTall(page: Dp): Dp = TOP_ROOM * homeGrow(page)

internal fun homeWordsWide(page: Dp): Dp =
    (page - (HOME_PICTURE_WIDTH + PICTURE_END).dp * homeGrow(page) - SIDE - WORDS_GAP).coerceAtMost(WORDS_WIDTH)

private val BAR_LEAST = 48.dp
private val CLOCK_ROOM = 176.dp

/** The words stand level with the clock, which sits a little under the middle of the header */
private val CLOCK_LINE = 12.dp

internal val LIGHT_COVER = 104.dp
internal val WIDE_COVER = 212.dp
private val ROW_GAP = 14.dp
private val BOTTOM_ROOM = 40.dp
internal const val DIM = .28f

/** Under the lit cover: its frame */
private val UNDER_ROW = 6.dp

private val WORDS_WIDTH = 430.dp
private val STORY_WIDTH = 340.dp
private const val STORY_LINES = 3
private const val STORY_LINE = 1.35f
private val WORDS_GAP = 16.dp
private const val LONG_NAME = 40
private const val NAME_LINE = 1.12f
private val FACTS_HEIGHT = 24.dp

private const val REST_MS = 300L
private const val SETTLE_MS = 80L
private const val FIRST_WAIT_MS = 4_000L
private const val FIRST_RETRY_MS = 100L
private const val FIRST_TRIES = 20

/**
 * How much is built ahead, as a share of the list, which is only the part of the screen under the top (about one row):
 * two rows below and one above, and one and one on a TV short of memory.
 */
private const val ROWS_AHEAD = 1.9f
private const val ROWS_BEHIND = 1f
private const val ROWS_AHEAD_SHORT = 1f
private const val ROWS_BEHIND_SHORT = .7f
