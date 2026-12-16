package com.github.damontecres.wholphin.ui.util

import androidx.compose.animation.core.AnimationSpec
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.gestures.BringIntoViewSpec
import androidx.compose.foundation.gestures.LocalBringIntoViewSpec
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Dp
import com.github.damontecres.wholphin.ui.theme.BenflixSpace
import com.github.damontecres.wholphin.ui.touch.rememberIsTv

/**
 * Jellyfin feel J1 (Ben 2026-12-15): in a row of covers the highlight stays in one place, on the row's left
 * line, and the covers slide to it. Before, the highlight walked across the first covers and then parked about
 * a third of the way across the screen (Compose's own TV rule), so your eyes had three resting places.
 *
 * [leadPx] is where the row's first cover sits before anything has scrolled (the row's start padding). At the
 * very end of a row there is nothing left to slide, so the highlight walks across the last covers.
 */
class RowPinBringIntoViewSpec(
    private val leadPx: Float,
) : BringIntoViewSpec {
    @Suppress("OVERRIDE_DEPRECATION", "DEPRECATION")
    override val scrollAnimationSpec: AnimationSpec<Float>
        get() = ScrollSlideSpec

    override fun calculateScrollDistance(
        offset: Float,
        size: Float,
        containerSize: Float,
    ): Float = offset - leadPx
}

/**
 * The sideways rule for a row of covers: the pinned highlight on a TV, [fallback] (the usual rule) on phones and
 * tablets, which have no highlight. [lead] must be the row's own start padding.
 */
@Composable
fun rememberCoverRowSpec(
    fallback: BringIntoViewSpec,
    lead: Dp = BenflixSpace.tvEdge,
): BringIntoViewSpec {
    if (!rememberIsTv()) return fallback
    val px = with(LocalDensity.current) { lead.toPx() }
    return remember(px) { RowPinBringIntoViewSpec(px) }
}

/** Wrap a row of covers in this and it moves the J1 way on a TV. [lead] must be the row's own start padding. */
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun CoverRowMotion(
    lead: Dp = BenflixSpace.tvEdge,
    content: @Composable () -> Unit,
) {
    CompositionLocalProvider(
        LocalBringIntoViewSpec provides rememberCoverRowSpec(LocalBringIntoViewSpec.current, lead),
        content = content,
    )
}
