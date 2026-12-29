package com.github.damontecres.wholphin.ui.util

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.focusGroup
import androidx.compose.foundation.focusable
import androidx.compose.foundation.gestures.BringIntoViewSpec
import androidx.compose.foundation.gestures.LocalBringIntoViewSpec
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.relocation.BringIntoViewResponder
import androidx.compose.foundation.relocation.bringIntoViewResponder
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusDirection
import androidx.compose.ui.focus.FocusEnterExitScope
import androidx.compose.ui.focus.FocusManager
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.github.damontecres.wholphin.ui.nav.takeFocus
import com.github.damontecres.wholphin.util.launch
import com.github.damontecres.wholphin.util.rememberCoroutineScope
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlin.math.roundToInt

/*
 * Words you can scroll with the remote (Ben 2026-12-27: on a title's Overview in Requests you couldn't scroll to see
 * everything).
 *
 * On a TV a page only scrolls to the next thing you can press. Words can't be pressed, so words after the last link
 * could never be reached, a page of only words didn't scroll at all, and a link far down jumped past everything in
 * between. In a [RemoteScrollColumn], Down and Up move from link to link as always, but never past words you haven't
 * seen: then they scroll most of a screen instead, all the way to the end and back to the top.
 */

/** Where a [RemoteScrollColumn] is, and how the remote gets into it. */
class RemoteScroll internal constructor(
    val scroll: ScrollState,
    private val scope: CoroutineScope,
    /** Nothing above it to go to (a panel), so Up stops at the top */
    private val closedTop: Boolean,
    /** Only words, inside a bigger page: the whole box takes the remote, and lets go of it at either end */
    internal val wordsOnly: Boolean,
) {
    internal val body = FocusRequester()
    internal val top = FocusRequester()

    /** The very top can hold the remote (without lighting anything) only when it's sent there */
    internal var topOpen by mutableStateOf(false)

    /** Where the lit thing is inside the words. Asked for again each time, because things load in above it. */
    private var lit: (() -> Rect?)? = null

    /** Where it is scrolling to right now */
    private var goal: Int? = null
    private var job: Job? = null

    /** The arrows moved the remote, so the page follows a step at a time */
    private var byArrow = false
    private var stayedInside = false
    private var wentUp = false

    private val view get() = scroll.viewportSize
    private val now get() = goal ?: scroll.value
    private val end get() = if (view > 0) scroll.maxValue else 0

    /** Empty room under the last words, so a row of things there can still go to the top. Pressing on never shows it. */
    internal var tail = 0
    private val wordsEnd get() = (end - tail).coerceAtLeast(0)

    /** Into the words: the first thing to press, or their top when there's nothing to press */
    fun enter(): Boolean {
        byArrow = true
        if (body.takeFocus()) return true
        byArrow = false
        return enterTop()
    }

    /** To the very top, with nothing lit. False when everything already fits. */
    fun enterTop(): Boolean {
        if (wordsEnd <= 0) return false
        topOpen = true
        return top.takeFocus().also { if (!it) topOpen = false }
    }

    fun toTop() {
        go(0)
    }

    internal fun onLit(where: () -> Rect?) {
        lit = where
        val rect = where() ?: return
        val steps = byArrow
        byArrow = false
        go(towards(rect, if (steps) step() else Int.MAX_VALUE))
    }

    /**
     * The remote is about to leave. It stays while there are still words that way, and Down never leaves: once the
     * first line has scrolled off the top, the rest of the page counts as "below" it. Up goes to [up] (the tab line) by
     * name, because Android's own guess can prefer a button above that.
     */
    internal fun FocusEnterExitScope.leaving(up: FocusRequester?) {
        when (requestedFocusDirection) {
            FocusDirection.Down -> {
                stayedInside = true
                cancelFocusChange()
            }

            FocusDirection.Up -> {
                if (now > 0) {
                    stayedInside = true
                    cancelFocusChange()
                } else if (up != null) {
                    wentUp = up.takeFocus()
                }
            }

            else -> {}
        }
    }

    internal fun press(
        direction: FocusDirection,
        focus: FocusManager,
    ): Boolean {
        val down = direction == FocusDirection.Down
        val onward = if (down) minOf(now + step(), maxOf(now, wordsEnd)) else now - step()
        if (wordsOnly) return go(onward)
        // The lit thing is still further on: keep going towards it
        lit?.invoke()?.let {
            val next = towards(it, step())
            if ((down && next > now) || (!down && next < now)) return go(next)
        }
        if (closedTop && !down && topOpen && now == 0) return true
        stayedInside = false
        wentUp = false
        byArrow = true
        val moved = focus.moveFocus(direction)
        if (wentUp || (moved && !stayedInside)) return true
        byArrow = false
        // Down at the very end stays where it is
        return go(onward) || down
    }

    private fun step() = (view * STEP).roundToInt().coerceAtLeast(1)

    private fun towards(
        rect: Rect,
        step: Int,
    ): Int {
        // Room above and below it, so the name over a row of covers comes along
        // (a row that brings its own name needs less: only the gap over it, so no words above it show cut in half)
        val named = rect.height > view * ROW_LEAST
        val room = minOf(view * if (named) ROW_ROOM else ROOM, (view - rect.height) / 2).roundToInt().coerceAtLeast(0)
        val top = (rect.top.roundToInt() - room).coerceAtLeast(0)
        val bottom = (rect.bottom.roundToInt() + room / 2).coerceAtMost(end + view)
        return scrollTowards(top, bottom, now, view, step, toTop = named)
    }

    private fun go(to: Int): Boolean {
        val next = to.coerceIn(0, end)
        if (next == now) return false
        goal = next
        job?.cancel()
        job =
            scope.launch {
                try {
                    scroll.animateScrollTo(next)
                } finally {
                    if (goal == next) goal = null
                }
            }
        return true
    }

    private companion object {
        const val STEP = .75f
        const val ROOM = .12f
        const val ROW_ROOM = .05f
        const val ROW_LEAST = .5f
    }
}

/**
 * Where to scroll so the thing between [top] and [bottom] shows, from [now] in a window [view] tall. When that would
 * jump past words nobody has seen yet, it's only one [step] that way. [toTop]: a row with its name goes to the top of the
 * window and not only just into it, so what was above it doesn't stay there cut in half.
 */
internal fun scrollTowards(
    top: Int,
    bottom: Int,
    now: Int,
    view: Int,
    step: Int,
    toTop: Boolean = false,
): Int =
    when {
        view <= 0 -> {
            now
        }

        bottom > now + view && top > now -> {
            val all = if (toTop) top else minOf(bottom - view, top)
            if (step == Int.MAX_VALUE || all <= now + view) all else now + step
        }

        top < now && (bottom < now + view || bottom - top > view) -> {
            if (step == Int.MAX_VALUE || now - top <= view) top.coerceAtLeast(0) else now - step
        }

        else -> {
            now
        }
    }

@Composable
fun rememberRemoteScroll(
    closedTop: Boolean = false,
    wordsOnly: Boolean = false,
): RemoteScroll {
    val scroll = rememberScrollState()
    val scope = rememberCoroutineScope()
    return remember(scroll, scope, wordsOnly) { RemoteScroll(scroll, scope, closedTop, wordsOnly) }
}

@OptIn(ExperimentalFoundationApi::class)
private object StandStill : BringIntoViewSpec {
    override fun calculateScrollDistance(
        offset: Float,
        size: Float,
        containerSize: Float,
    ): Float = 0f
}

/** TV: a column of words and links that the remote can scroll from top to bottom. See the note at the top. */
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun RemoteScrollColumn(
    state: RemoteScroll,
    modifier: Modifier = Modifier,
    spacing: Dp = 0.dp,
    /** Where Up goes from the first line, like the tab line this is under */
    up: FocusRequester? = null,
    /** Empty room at the end, for a last row that is shorter than the page (see [RemoteScroll.tail]) */
    tail: Dp = 0.dp,
    content: @Composable () -> Unit,
) {
    state.tail = with(LocalDensity.current) { tail.roundToPx() }
    val focus = LocalFocusManager.current
    val usual = LocalBringIntoViewSpec.current
    val responder =
        remember(state) {
            object : BringIntoViewResponder {
                override fun calculateRectForParent(localRect: Rect): Rect = localRect

                override suspend fun bringChildIntoView(localRect: () -> Rect?) = state.onLit(localRect)
            }
        }
    // [RemoteScroll] does the scrolling, so the column itself stands still when something lights up
    CompositionLocalProvider(LocalBringIntoViewSpec provides StandStill) {
        Column(
            modifier
                .onKeyEvent { event ->
                    when {
                        event.type != KeyEventType.KeyDown -> false
                        event.key == Key.DirectionDown -> state.press(FocusDirection.Down, focus)
                        event.key == Key.DirectionUp -> state.press(FocusDirection.Up, focus)
                        else -> false
                    }
                }.then(
                    if (state.wordsOnly) {
                        Modifier.focusable()
                    } else {
                        Modifier.focusProperties { onExit = { with(state) { leaving(up) } } }.focusGroup()
                    },
                ).focusRequester(state.body)
                .verticalScroll(state.scroll)
                .bringIntoViewResponder(responder),
        ) {
            Box(
                Modifier
                    .fillMaxWidth()
                    .height(1.dp)
                    .focusRequester(state.top)
                    .onFocusChanged { if (!it.isFocused) state.topOpen = false }
                    .focusProperties { canFocus = state.topOpen }
                    .focusable(),
            )
            CompositionLocalProvider(LocalBringIntoViewSpec provides usual) {
                Column(
                    verticalArrangement = Arrangement.spacedBy(spacing),
                    modifier = Modifier.fillMaxWidth().padding(bottom = tail),
                ) { content() }
            }
        }
    }
}
