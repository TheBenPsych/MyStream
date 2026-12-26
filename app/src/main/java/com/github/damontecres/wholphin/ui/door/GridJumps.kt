package com.github.damontecres.wholphin.ui.door

import androidx.compose.foundation.focusGroup
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.tv.material3.ClickableSurfaceDefaults
import androidx.tv.material3.Text
import com.github.damontecres.wholphin.ui.theme.BenflixColors
import com.github.damontecres.wholphin.ui.theme.BenflixShapes
import com.github.damontecres.wholphin.ui.theme.Glowfin
import com.github.damontecres.wholphin.ui.util.Surface
import java.time.LocalDate
import java.time.format.TextStyle
import java.util.Locale

/** One place to jump to down a grid's right edge: its short name, and where its heading sits in the grid */
internal data class GridJump(
    val label: String,
    val index: Int,
)

/**
 * Easier to use 22 (Ben 2026-12-26): every order of a long list has places to jump to, not only A to Z. [headings] are
 * the grid's own headings with where they sit. Older months fold into their year, so the list stays short.
 */
internal fun gridJumps(
    headings: List<Pair<String, Int>>,
    sort: TitleSort,
    today: LocalDate,
): List<GridJump> {
    val out = ArrayList<GridJump>()
    headings.forEach { (heading, index) ->
        val label = jumpLabel(heading, sort, today)
        if (out.lastOrNull()?.label != label) out.add(GridJump(label, index))
    }
    return out
}

private fun jumpLabel(
    heading: String,
    sort: TitleSort,
    today: LocalDate,
): String =
    when (sort) {
        TitleSort.NEWEST, TitleSort.NEWEST_EPISODE -> {
            when (heading) {
                "This week" -> {
                    "New"
                }

                "This month" -> {
                    today.month.getDisplayName(TextStyle.SHORT, Locale.getDefault())
                }

                "Some time ago" -> {
                    "Older"
                }

                // "November 2026" is Nov this year, and just 2025 for anything older
                else -> {
                    val year = heading.substringAfterLast(' ')
                    if (year == today.year.toString()) heading.take(MONTH_LETTERS) else year
                }
            }
        }

        TitleSort.YEAR -> {
            if (heading == "Year unknown") "?" else heading
        }

        TitleSort.SCORE -> {
            when (heading) {
                "8 and up" -> "8+"
                "7 to 8" -> "7+"
                "6 to 7" -> "6+"
                "Under 6" -> "Low"
                else -> "?"
            }
        }

        TitleSort.LENGTH -> {
            when (heading) {
                "Under 90 minutes" -> "Short"
                "90 minutes to 2 hours" -> "2h"
                "Over 2 hours" -> "Long"
                else -> "?"
            }
        }

        TitleSort.A_TO_Z, TitleSort.AS_LISTED -> {
            heading
        }
    }

/** Which entries are the last cover of a line, in a grid [columns] wide where every heading ([heads]) has its own line */
internal fun lineEnds(
    heads: List<Boolean>,
    columns: Int,
): Set<Int> {
    val out = HashSet<Int>()
    var column = 0
    heads.forEachIndexed { index, head ->
        if (head) {
            column = 0
            return@forEachIndexed
        }
        column++
        if (column == columns || heads.getOrNull(index + 1) != false) {
            out.add(index)
            column = 0
        }
    }
    return out
}

/** How wide the places down the right edge are: single letters need less room than years */
internal fun jumpsWidth(
    jumps: List<GridJump>,
    tv: Boolean,
): Dp =
    when {
        jumps.all { it.label.length <= 1 } -> 26.dp
        tv -> 52.dp
        else -> 40.dp
    }

/**
 * TV: the places down the right edge. The one you're in is aqua and has [landing] on it, so Right from the last cover
 * of a line can go straight there (left to itself the remote took whichever place sat beside the cover). OK puts the
 * remote on that place's first cover. [at] is where in the grid you are; only this list reads it.
 */
@Composable
internal fun JumpList(
    jumps: List<GridJump>,
    at: () -> Int,
    onJump: (GridJump) -> Unit,
    landing: FocusRequester,
    modifier: Modifier = Modifier,
) {
    val here by remember(jumps) { derivedStateOf { jumps.indexOfLast { it.index <= at() }.coerceAtLeast(0) } }
    val scroll = rememberScrollState()
    val line = with(LocalDensity.current) { JUMP_LINE.roundToPx() }
    var hasFocus by remember { mutableStateOf(false) }
    // The place you're in stays in sight in a list too long for the screen
    LaunchedEffect(here, jumps) { if (!hasFocus) scroll.scrollTo((here - LINES_ABOVE) * line) }
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier =
            modifier
                .onFocusChanged { hasFocus = it.hasFocus }
                .focusGroup()
                .verticalScroll(scroll)
                .padding(top = 4.dp, bottom = 24.dp),
    ) {
        jumps.forEachIndexed { index, jump ->
            Surface(
                onClick = { onJump(jump) },
                shape = ClickableSurfaceDefaults.shape(BenflixShapes.Pill),
                colors =
                    ClickableSurfaceDefaults.colors(
                        containerColor = Color.Transparent,
                        contentColor = if (index == here) Glowfin.Aqua else BenflixColors.Soft,
                        focusedContainerColor = BenflixColors.FocusFill,
                        focusedContentColor = BenflixColors.OnFocusFill,
                        pressedContainerColor = BenflixColors.FocusFill,
                        pressedContentColor = BenflixColors.OnFocusFill,
                    ),
                scale = ClickableSurfaceDefaults.scale(focusedScale = 1f),
                modifier =
                    Modifier
                        .fillMaxWidth()
                        .height(JUMP_LINE)
                        .then(if (index == here) Modifier.focusRequester(landing) else Modifier),
            ) {
                Box(contentAlignment = Alignment.Center, modifier = Modifier.fillMaxSize()) {
                    Text(text = jump.label, fontSize = JUMP_WORDS, fontWeight = FontWeight.Medium, maxLines = 1)
                }
            }
        }
    }
}

/**
 * Phones: the same places, for a finger. Tap one or slide down the edge and the grid follows; [onSlide] says which one
 * the finger is on and how far down the edge it is (null when it lets go). A list too long for the screen leaves
 * some names out, but the finger still reaches every place.
 */
@Composable
internal fun JumpSlide(
    jumps: List<GridJump>,
    at: () -> Int,
    onSlide: (GridJump?, Float) -> Unit,
    modifier: Modifier = Modifier,
) {
    val here by remember(jumps) { derivedStateOf { jumps.indexOfLast { it.index <= at() }.coerceAtLeast(0) } }
    val slide by rememberUpdatedState(onSlide)
    BoxWithConstraints(modifier.fillMaxHeight().padding(top = 6.dp, bottom = 12.dp)) {
        val most = (maxHeight / JUMP_TOUCH_LEAST).toInt().coerceAtLeast(2)
        val every = (jumps.size + most - 1) / most
        val line = minOf(maxHeight / ((jumps.size + every - 1) / every), JUMP_TOUCH_MOST)
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            modifier =
                Modifier.fillMaxWidth().pointerInput(jumps) {
                    awaitEachGesture {
                        var last = -1

                        fun pick(y: Float) {
                            val index = (y / size.height * jumps.size).toInt().coerceIn(jumps.indices)
                            if (index != last) {
                                last = index
                                slide(jumps[index], y.coerceIn(0f, size.height.toFloat()))
                            }
                        }
                        val down = awaitFirstDown()
                        down.consume()
                        pick(down.position.y)
                        do {
                            val event = awaitPointerEvent()
                            event.changes.firstOrNull { it.pressed }?.let { pick(it.position.y) }
                            event.changes.forEach { it.consume() }
                        } while (event.changes.any { it.pressed })
                        slide(null, 0f)
                    }
                },
        ) {
            jumps.forEachIndexed { index, jump ->
                if (index % every != 0) return@forEachIndexed
                Box(contentAlignment = Alignment.Center, modifier = Modifier.fillMaxWidth().height(line)) {
                    Text(
                        text = jump.label,
                        color = if (here in index until index + every) Glowfin.Aqua else BenflixColors.Soft,
                        fontSize = JUMP_WORDS,
                        fontWeight = FontWeight.Medium,
                        maxLines = 1,
                    )
                }
            }
        }
    }
}

private const val MONTH_LETTERS = 3
private const val LINES_ABOVE = 5
private val JUMP_LINE = 24.dp
private val JUMP_WORDS = 12.sp
private val JUMP_TOUCH_LEAST = 18.dp
private val JUMP_TOUCH_MOST = 30.dp
