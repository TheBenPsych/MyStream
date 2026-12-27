package com.github.damontecres.wholphin.ui.nav

import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.grid.LazyGridState
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import com.github.damontecres.wholphin.ui.touch.rememberIsTv
import com.github.damontecres.wholphin.util.launch
import com.github.damontecres.wholphin.util.rememberCoroutineScope

/**
 * Easier to use 27 (Ben 2026-12-26): on a phone, tapping the place you're already in on the bottom bar takes the list
 * you're in back to its top first. Only a second tap goes to For you (it used to throw you out of All right away).
 * The list on the screen says how to do that; the newest one wins.
 */
object TapAgain {
    private val lists = ArrayList<() -> Boolean>()

    /** @return true when there was something to scroll back up */
    fun toTop(): Boolean = lists.lastOrNull()?.invoke() == true

    internal fun add(list: () -> Boolean) {
        lists.add(list)
    }

    internal fun remove(list: () -> Boolean) {
        lists.remove(list)
    }
}

@Composable
private fun TapAgainTop(
    state: Any,
    toTop: () -> Boolean,
) {
    if (rememberIsTv()) return
    DisposableEffect(state) {
        TapAgain.add(toTop)
        onDispose { TapAgain.remove(toTop) }
    }
}

/** This list goes back to its top when its place on the bottom bar is tapped again */
@Composable
fun TapAgainTop(state: LazyListState) {
    val scope = rememberCoroutineScope()
    TapAgainTop(state) {
        val down = state.firstVisibleItemIndex > 0 || state.firstVisibleItemScrollOffset > 0
        if (down) {
            scope.launch {
                // (from far down it jumps most of the way, so it never takes long)
                if (state.firstVisibleItemIndex > NEAR_ROWS) state.scrollToItem(NEAR_ROWS)
                state.animateScrollToItem(0)
            }
        }
        down
    }
}

/** The same for a grid of covers */
@Composable
fun TapAgainTop(state: LazyGridState) {
    val scope = rememberCoroutineScope()
    TapAgainTop(state) {
        val down = state.firstVisibleItemIndex > 0 || state.firstVisibleItemScrollOffset > 0
        if (down) {
            scope.launch {
                if (state.firstVisibleItemIndex > NEAR_COVERS) state.scrollToItem(NEAR_COVERS)
                state.animateScrollToItem(0)
            }
        }
        down
    }
}

/** A list's scroll state that already knows about [TapAgainTop] */
@Composable
fun rememberTapAgainList(): LazyListState = rememberLazyListState().also { TapAgainTop(it) }

/** A grid's scroll state that already knows about [TapAgainTop] */
@Composable
fun rememberTapAgainGrid(): LazyGridState = rememberLazyGridState().also { TapAgainTop(it) }

private const val NEAR_ROWS = 8
private const val NEAR_COVERS = 24
