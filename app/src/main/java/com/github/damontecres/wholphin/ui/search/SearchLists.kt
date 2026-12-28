package com.github.damontecres.wholphin.ui.search

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.gestures.BringIntoViewSpec
import androidx.compose.foundation.gestures.LocalBringIntoViewSpec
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
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.tv.material3.Text
import com.github.damontecres.wholphin.ui.main.HomeRowSpec
import com.github.damontecres.wholphin.ui.nav.playButtonPlays
import com.github.damontecres.wholphin.ui.theme.BenflixColors
import com.github.damontecres.wholphin.ui.theme.BenflixType
import com.github.damontecres.wholphin.ui.tryRequestFocus
import com.github.damontecres.wholphin.ui.util.LazyColumn
import com.github.damontecres.wholphin.ui.util.LazyVerticalGrid
import com.github.damontecres.wholphin.ui.util.items
import com.github.damontecres.wholphin.ui.util.itemsIndexed
import com.github.damontecres.wholphin.ui.util.rememberCoverRowSpec
import kotlinx.coroutines.delay

// The rows of covers in Search, the page behind See all, and where the remote is in them.

/** One row on the page, of results or of what shows before you type */
internal data class CoverRowData(
    val key: String,
    val title: String,
    val lines: List<ResultLine>,
)

/** One cover on the page */
internal data class CoverSpot(
    /** The row it is in, or [SEE_ALL_PAGE] and the row on the page behind See all */
    val row: String,
    val key: String,
)

internal const val SEE_ALL_PAGE = "all-"
internal const val SEE_ALL = "see-all"

/** Where the remote is, or was, in the covers. Nothing here draws the page again when it changes. */
internal class CoverSpots {
    private val here = HashMap<CoverSpot, FocusRequester>()

    /** The cover the remote is on, or was on before it left the rows */
    var last: CoverSpot? = null
        private set

    /** Its place in its row */
    var place = 0
        private set

    /** The cover to land on again, once it is drawn */
    var comeBack: CoverSpot? = null

    fun add(
        spot: CoverSpot,
        focus: FocusRequester,
    ) {
        here[spot] = focus
    }

    fun remove(
        spot: CoverSpot,
        focus: FocusRequester,
    ) {
        if (here[spot] === focus) here.remove(spot)
    }

    fun on(
        spot: CoverSpot,
        at: Int,
    ) {
        last = spot
        place = at
    }

    fun forget() {
        last = null
        place = 0
    }

    fun focus(spot: CoverSpot): Boolean = here[spot]?.tryRequestFocus() == true
}

/** Makes this cover one the remote can be sent to, and remembers when it is there */
@Composable
private fun Modifier.coverSpot(
    spots: CoverSpots,
    row: String,
    key: String,
    place: Int,
    onLit: () -> Unit = {},
): Modifier {
    val focus = remember { FocusRequester() }
    val spot = remember(row, key) { CoverSpot(row, key) }
    DisposableEffect(spot) {
        spots.add(spot, focus)
        onDispose { spots.remove(spot, focus) }
    }
    return focusRequester(focus).onFocusChanged {
        if (it.isFocused) {
            spots.on(spot, place)
            onLit()
        }
    }
}

/**
 * The rows. On a TV the lit cover stays at the left line and its row at the top, and the remote never slips out of the
 * rows by itself: Left from a first cover goes to the letters ([onLeave]), and the ends are ends.
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
internal fun CoverRows(
    rows: List<CoverRowData>,
    /** How high posters are */
    tall: Dp,
    isTv: Boolean,
    spots: CoverSpots,
    onOpen: (ResultLine, CoverSpot) -> Unit,
    onMore: (ResultLine) -> (() -> Unit)?,
    onSeeAll: (CoverRowData) -> Unit,
    modifier: Modifier = Modifier,
    /** An explicit title nobody said yes to yet */
    isHidden: (ResultLine) -> Boolean = { false },
    onLit: (ResultLine?) -> Unit = {},
    onLeave: () -> Unit = {},
    under: @Composable (() -> Unit)? = null,
) {
    val side = if (isTv) ROW_LEAD else PHONE_SIDE
    val list = rememberLazyListState()
    LaunchedEffect(Unit) {
        val back = spots.comeBack ?: return@LaunchedEffect
        val at = rows.indexOfFirst { it.key == back.row }
        if (at < 0) return@LaunchedEffect
        list.scrollToItem(at)
        repeat(COME_BACK_TRIES) {
            delay(COME_BACK_WAIT_MS)
            if (spots.comeBack != back) return@LaunchedEffect
            if (isTv && spots.focus(back)) {
                spots.comeBack = null
                return@LaunchedEffect
            }
        }
        spots.comeBack = null
    }
    val usual = LocalBringIntoViewSpec.current
    val top = with(LocalDensity.current) { (NAME_LINE + NAME_GAP).toPx() }
    val up: BringIntoViewSpec = remember(top, isTv) { if (isTv) HomeRowSpec { top } else usual }
    CompositionLocalProvider(LocalBringIntoViewSpec provides up) {
        LazyColumn(
            state = list,
            verticalArrangement = Arrangement.spacedBy(ROW_GAP),
            contentPadding = PaddingValues(bottom = 28.dp),
            modifier =
                modifier.onPreviewKeyEvent { event ->
                    val at = spots.last
                    if (!isTv || at == null || event.type != KeyEventType.KeyDown) return@onPreviewKeyEvent false
                    val row = rows.firstOrNull { it.key == at.row } ?: return@onPreviewKeyEvent false
                    when (event.key) {
                        Key.DirectionLeft -> {
                            // (holding Left stops at the first cover)
                            if (spots.place == 0 && event.nativeKeyEvent.repeatCount == 0) onLeave()
                            spots.place == 0
                        }

                        Key.DirectionRight -> {
                            spots.place >= if (row.lines.size > TV_ROW_MAX) TV_SHOWN else row.lines.lastIndex
                        }

                        Key.DirectionUp -> {
                            row === rows.first()
                        }

                        Key.DirectionDown -> {
                            row === rows.last()
                        }

                        else -> {
                            false
                        }
                    }
                },
        ) {
            items(rows, key = { it.key }) { row ->
                CoverRow(row, tall, isTv, side, usual, spots, onOpen, onMore, onSeeAll, isHidden, onLit)
            }
            if (under != null) item(key = "under") { under() }
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun CoverRow(
    row: CoverRowData,
    tall: Dp,
    isTv: Boolean,
    side: Dp,
    usual: BringIntoViewSpec,
    spots: CoverSpots,
    onOpen: (ResultLine, CoverSpot) -> Unit,
    onMore: (ResultLine) -> (() -> Unit)?,
    onSeeAll: (CoverRowData) -> Unit,
    isHidden: (ResultLine) -> Boolean,
    onLit: (ResultLine?) -> Unit,
) {
    val more = row.lines.size > if (isTv) TV_ROW_MAX else PHONE_ROW_MAX
    val shown =
        remember(row.lines, isTv) {
            row.lines.take(
                when {
                    !more -> row.lines.size
                    isTv -> TV_SHOWN
                    else -> PHONE_ROW_MAX
                },
            )
        }
    val list = rememberLazyListState()
    LaunchedEffect(Unit) {
        val back = spots.comeBack?.takeIf { it.row == row.key } ?: return@LaunchedEffect
        val at = shown.indexOfFirst { it.key == back.key }
        if (at > 0) list.scrollToItem(at)
    }
    Column(verticalArrangement = Arrangement.spacedBy(NAME_GAP)) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.fillMaxWidth().height(NAME_LINE).padding(start = side, end = PHONE_SIDE),
        ) {
            Text(
                text = row.title,
                color = BenflixColors.Text,
                fontSize = ROW_NAME,
                fontWeight = FontWeight.Medium,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f),
            )
            // (three covers fit next to each other on a phone)
            if (!isTv && row.lines.size > PHONE_FITS) SeeAllWords { onSeeAll(row) }
        }
        CompositionLocalProvider(LocalBringIntoViewSpec provides rememberCoverRowSpec(usual, side)) {
            LazyRow(
                state = list,
                horizontalArrangement = Arrangement.spacedBy(if (isTv) 15.dp else 10.dp),
                contentPadding = PaddingValues(start = side, end = PHONE_SIDE),
            ) {
                itemsIndexed(shown, key = { _, line -> line.key }) { index, line ->
                    SearchCover(
                        line = line,
                        tall = tall,
                        hidden = isHidden(line),
                        onClick = { onOpen(line, CoverSpot(row.key, line.key)) },
                        onLongClick = onMore(line),
                        modifier =
                            Modifier
                                .coverSpot(spots, row.key, line.key, index) { onLit(line) }
                                .playButtonPlays((line as? ResultLine.Item)?.item),
                    )
                }
                if (isTv && more) {
                    item(key = SEE_ALL) {
                        SeeAllCard(
                            tall = tall,
                            count = row.lines.size,
                            like = shown.last(),
                            onClick = { onSeeAll(row) },
                            modifier = Modifier.coverSpot(spots, row.key, SEE_ALL, TV_SHOWN),
                        )
                    }
                }
            }
        }
    }
}

/** Everything in one row, as a wall of covers */
@Composable
internal fun SeeAllPage(
    row: CoverRowData,
    /** The typed word it belongs to */
    words: String,
    isTv: Boolean,
    top: Dp,
    spots: CoverSpots,
    onOpen: (ResultLine, CoverSpot) -> Unit,
    onMore: (ResultLine) -> (() -> Unit)?,
    isHidden: (ResultLine) -> Boolean,
    modifier: Modifier = Modifier,
) {
    val page = SEE_ALL_PAGE + row.key
    val side = if (isTv) TV_SIDE else PHONE_SIDE
    val grid = rememberLazyGridState()
    var opened by rememberSaveable { mutableStateOf(false) }
    LaunchedEffect(Unit) {
        val back = spots.comeBack?.takeIf { it.row == page }
        val at = back?.let { b -> row.lines.indexOfFirst { it.key == b.key } }?.takeIf { it >= 0 }
        if (at != null && !opened) grid.scrollToItem(at)
        opened = true
        val to = CoverSpot(page, row.lines[at ?: 0].key)
        if (isTv) {
            for (i in 0 until COME_BACK_TRIES) {
                delay(COME_BACK_WAIT_MS)
                if (spots.focus(to)) break
            }
        }
        spots.comeBack = null
    }
    Column(modifier.fillMaxSize().padding(top = top)) {
        Row(
            verticalAlignment = Alignment.Bottom,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            modifier = Modifier.padding(start = side, end = side, bottom = 12.dp),
        ) {
            Text(row.title, color = BenflixColors.Text, fontSize = BenflixType.titleLong, fontWeight = FontWeight.Medium, maxLines = 1)
            if (words.isNotBlank()) {
                Text(
                    text = words,
                    color = BenflixColors.Muted,
                    fontSize = BenflixType.body,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.padding(bottom = 3.dp),
                )
            }
        }
        BoxWithConstraints {
            val across = ((maxWidth - side * 2 + GRID_GAP) / (GRID_COVER + GRID_GAP)).toInt().coerceAtLeast(3)
            val wide = (maxWidth - side * 2 - GRID_GAP * (across - 1)) / across
            LazyVerticalGrid(
                columns = GridCells.Fixed(across),
                state = grid,
                horizontalArrangement = Arrangement.spacedBy(GRID_GAP),
                verticalArrangement = Arrangement.spacedBy(GRID_GAP),
                // (room above the first line for a lit cover to lift)
                contentPadding = PaddingValues(start = side, end = side, top = 12.dp, bottom = 32.dp),
                modifier = Modifier.fillMaxSize(),
            ) {
                itemsIndexed(row.lines, key = { _, line -> line.key }) { index, line ->
                    Box(contentAlignment = Alignment.BottomCenter) {
                        SearchCover(
                            line = line,
                            tall = tallFor(line, wide),
                            hidden = isHidden(line),
                            onClick = { onOpen(line, CoverSpot(page, line.key)) },
                            onLongClick = onMore(line),
                            modifier =
                                Modifier
                                    .coverSpot(spots, page, line.key, index)
                                    .playButtonPlays((line as? ResultLine.Item)?.item),
                        )
                    }
                }
            }
        }
    }
}

/** With more than this many, a TV's row shows [TV_SHOWN] and then See all, which all fit next to each other */
private const val TV_ROW_MAX = 6
private const val TV_SHOWN = 5
private const val PHONE_ROW_MAX = 20
private const val PHONE_FITS = 3
private const val COME_BACK_TRIES = 25
private const val COME_BACK_WAIT_MS = 80L

/** Room at the left of a row for its first cover to lift */
internal val ROW_LEAD = 12.dp
private val PHONE_SIDE = 16.dp
private val TV_SIDE = 24.dp
private val ROW_NAME = 19.sp
private val NAME_LINE = 24.dp
private val NAME_GAP = 9.dp
private val ROW_GAP = 22.dp
private val GRID_COVER = 104.dp
private val GRID_GAP = 14.dp
