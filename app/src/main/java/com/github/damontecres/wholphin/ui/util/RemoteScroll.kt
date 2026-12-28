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
import androidx.compose.foundation.layout.size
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
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusDirection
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
    /** Only words inside a bigger page: the arrows can go in from above and out again at the end */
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

    /** The floor under the last line can be found only while Down is looking for the next thing to press */
    internal var floorOpen = false
        private set

    private val view get() = scroll.viewportSize
    private val now get() = goal ?: scroll.value
    private val end get() = if (view > 0) scroll.maxValue else 0

    /** Into the words: the first thing to press, or their top when there's nothing to press */
    fun enter(): Boolean {
        byArrow = true
        if (body.takeFocus()) return true
        byArrow = false
        return enterTop()
    }

    /** To the very top, with nothing lit. False when everything already fits. */
    fun enterTop(): Boolean {
        if (end <= 0) return false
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

    /** Keeps the remote inside while there are still words that way */
    internal fun keepsInside(direction: FocusDirection): Boolean {
        val keep = (direction == FocusDirection.Down && now < end) || (direction == FocusDirection.Up && now > 0)
        if (keep) stayedInside = true
        return keep
    }

    internal fun press(
        direction: FocusDirection,
        focus: FocusManager,
    ): Boolean {
        val down = direction == FocusDirection.Down
        // The lit thing is still further on: keep going towards it
        lit?.invoke()?.let {
            val next = towards(it, step())
            if ((down && next > now) || (!down && next < now)) return go(next)
        }
        if (closedTop && !down && topOpen && now == 0) return true
        stayedInside = false
        byArrow = true
        floorOpen = down && !wordsOnly
        val moved = focus.moveFocus(direction)
        floorOpen = false
        if (moved && !stayedInside) return true
        byArrow = false
        val scrolled = go(if (down) now + step() else now - step())
        // Down at the very end stays where it is
        return scrolled || (down && !wordsOnly)
    }

    /** Down found nothing more to press */
    internal fun hitFloor() {
        stayedInside = true
    }

    private fun step() = (view * STEP).roundToInt().coerceAtLeast(1)

    private fun towards(
        rect: Rect,
        step: Int,
    ): Int {
        // Room above and below it, so the name over a row of covers comes along
        val room = (view * ROOM).roundToInt()
        val top = (rect.top.roundToInt() - room).coerceAtLeast(0)
        val bottom = (rect.bottom.roundToInt() + room / 2).coerceAtMost(end + view)
        return scrollTowards(top, bottom, now, view, step)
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
    }
}

/**
 * Where to scroll so the thing between [top] and [bottom] shows, from [now] in a window [view] tall. When that would
 * jump past words nobody has seen yet, it's only one [step] that way.
 */
internal fun scrollTowards(
    top: Int,
    bottom: Int,
    now: Int,
    view: Int,
    step: Int,
): Int =
    when {
        view <= 0 -> {
            now
        }

        bottom > now + view && top > now -> {
            val all = minOf(bottom - view, top)
            if (step == Int.MAX_VALUE || all <= now + view) all else now + step
        }

        top < now && bottom < now + view -> {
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
    content: @Composable () -> Unit,
) {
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
                }.focusProperties { onExit = { if (state.keepsInside(requestedFocusDirection)) cancelFocusChange() } }
                .focusGroup()
                .focusRequester(state.body)
                .verticalScroll(state.scroll)
                .bringIntoViewResponder(responder),
        ) {
            Box(
                Modifier
                    .fillMaxWidth()
                    .height(1.dp)
                    .focusRequester(state.top)
                    .onFocusChanged { if (!it.isFocused) state.topOpen = false }
                    .focusProperties { canFocus = state.topOpen || state.wordsOnly }
                    .focusable(),
            )
            CompositionLocalProvider(LocalBringIntoViewSpec provides usual) {
                Column(verticalArrangement = Arrangement.spacedBy(spacing), modifier = Modifier.fillMaxWidth()) { content() }
            }
            // The floor: when a search for something further down finds nothing at all, Android starts over at the
            // first button of the page. This is always there to be found last, and never takes the remote.
            Box(
                Modifier
                    .align(Alignment.End)
                    .focusProperties {
                        onEnter = {
                            state.hitFloor()
                            cancelFocusChange()
                        }
                    }.focusGroup(),
            ) {
                Box(Modifier.size(1.dp).focusProperties { canFocus = state.floorOpen }.focusable())
            }
        }
    }
}
