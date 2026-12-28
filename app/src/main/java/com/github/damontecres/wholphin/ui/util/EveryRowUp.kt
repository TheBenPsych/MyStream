package com.github.damontecres.wholphin.ui.util

import androidx.compose.foundation.OverscrollEffect
import androidx.compose.foundation.gestures.FlingBehavior
import androidx.compose.foundation.gestures.ScrollableDefaults
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyGridScope
import androidx.compose.foundation.lazy.grid.LazyGridState
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberOverscrollEffect
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusDirection
import androidx.compose.ui.focus.FocusManager
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.unit.dp
import com.github.damontecres.wholphin.util.launch
import com.github.damontecres.wholphin.util.rememberCoroutineScope
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job

/*
 * Glowfin (Ben 2026-12-28): "if you are far down rows and hold up it will skip to the top tabs instead of going
 * through every row". A list only builds the rows near the screen. When a held arrow moves faster than the TV can
 * draw, the row above isn't built yet, so Android looked past the whole list and landed on the tabs.
 *
 * These stand in for Compose's own LazyColumn and LazyVerticalGrid: Up can't leave the list while there are rows
 * above the screen. The press waits for the next row to be drawn and then goes there. At the top, Up leaves as always.
 *
 * Use these everywhere instead of Compose's own (SafeListsTest checks it).
 */

@Composable
fun LazyColumn(
    modifier: Modifier = Modifier,
    state: LazyListState = rememberLazyListState(),
    contentPadding: PaddingValues = PaddingValues(0.dp),
    reverseLayout: Boolean = false,
    verticalArrangement: Arrangement.Vertical = if (!reverseLayout) Arrangement.Top else Arrangement.Bottom,
    horizontalAlignment: Alignment.Horizontal = Alignment.Start,
    flingBehavior: FlingBehavior = ScrollableDefaults.flingBehavior(),
    userScrollEnabled: Boolean = true,
    overscrollEffect: OverscrollEffect? = rememberOverscrollEffect(),
    content: LazyListScope.() -> Unit,
) = androidx.compose.foundation.lazy.LazyColumn(
    modifier =
        if (reverseLayout) {
            modifier
        } else {
            modifier.everyRowUp(state, first = { state.firstVisibleItemIndex }, scrollTo = { state.scrollToItem(it) })
        },
    state = state,
    contentPadding = contentPadding,
    reverseLayout = reverseLayout,
    verticalArrangement = verticalArrangement,
    horizontalAlignment = horizontalAlignment,
    flingBehavior = flingBehavior,
    userScrollEnabled = userScrollEnabled,
    overscrollEffect = overscrollEffect,
    content = content,
)

@Composable
fun LazyVerticalGrid(
    columns: GridCells,
    modifier: Modifier = Modifier,
    state: LazyGridState = rememberLazyGridState(),
    contentPadding: PaddingValues = PaddingValues(0.dp),
    reverseLayout: Boolean = false,
    verticalArrangement: Arrangement.Vertical = if (!reverseLayout) Arrangement.Top else Arrangement.Bottom,
    horizontalArrangement: Arrangement.Horizontal = Arrangement.Start,
    flingBehavior: FlingBehavior = ScrollableDefaults.flingBehavior(),
    userScrollEnabled: Boolean = true,
    overscrollEffect: OverscrollEffect? = rememberOverscrollEffect(),
    content: LazyGridScope.() -> Unit,
) = androidx.compose.foundation.lazy.grid.LazyVerticalGrid(
    columns = columns,
    modifier =
        if (reverseLayout) {
            modifier
        } else {
            modifier.everyRowUp(state, first = { state.firstVisibleItemIndex }, scrollTo = { state.scrollToItem(it) })
        },
    state = state,
    contentPadding = contentPadding,
    reverseLayout = reverseLayout,
    verticalArrangement = verticalArrangement,
    horizontalArrangement = horizontalArrangement,
    flingBehavior = flingBehavior,
    userScrollEnabled = userScrollEnabled,
    overscrollEffect = overscrollEffect,
    content = content,
)

/** [first] is the first thing of the list on screen, [scrollTo] puts one at the top */
@Composable
private fun Modifier.everyRowUp(
    state: Any,
    first: () -> Int,
    scrollTo: suspend (Int) -> Unit,
): Modifier {
    val focus = LocalFocusManager.current
    val scope = rememberCoroutineScope()
    val up = remember(state, focus, scope) { RowUp(focus, scope, first, scrollTo) }
    return this.focusProperties {
        onExit = { if (requestedFocusDirection == FocusDirection.Up && up.hold()) cancelFocusChange() }
    }
}

private class RowUp(
    private val focus: FocusManager,
    private val scope: CoroutineScope,
    private val first: () -> Int,
    private val scrollTo: suspend (Int) -> Unit,
) {
    private var job: Job? = null
    private var held = false

    /** Up is about to leave the list: true when there are rows above it still has to go through */
    fun hold(): Boolean {
        if (first() <= 0) return false
        held = true
        if (job?.isActive != true) job = scope.launch { goUp() }
        return true
    }

    /** Makes good on the press that was held back, once the row above is there */
    private suspend fun goUp() {
        val pressedAt = LastRemoteKey.arrowAt
        repeat(MOST_STEPS) {
            withFrameNanos { }
            // (another press came in the meantime: that one moves the remote now)
            if (LastRemoteKey.arrowAt != pressedAt) return
            held = false
            focus.moveFocus(FocusDirection.Up)
            if (!held) return
            // Nothing to land on in what's drawn (a line of words, a row still loading): look one further up
            scrollTo((first() - 1).coerceAtLeast(0))
        }
    }

    private companion object {
        /** Never keeps looking for good */
        const val MOST_STEPS = 60
    }
}
