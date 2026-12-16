package com.github.damontecres.wholphin.ui.util

import androidx.compose.animation.core.AnimationSpec
import androidx.compose.foundation.gestures.BringIntoViewSpec

/**
 * Jellyfin feel E1 (Ben 2026-12-16): the up and down rule for a title page tab that opens with a short line of
 * words and then one row of pictures (a show's Episodes: the season line, then the episodes).
 *
 * The remote on the opening line: the tab sits at its very top, as it opens. The remote on the first row: that
 * row slides up to [spacePx] under the top, which hides the opening line and leaves room under the row for the
 * words about the lit picture. Anything further down moves by [usual], the rule it always had.
 *
 * [scrolled] is how far the tab has scrolled, so the place of the lit thing inside the tab is known.
 */
class FirstRowPinBringIntoViewSpec(
    private val scrolled: () -> Int,
    private val usual: BringIntoViewSpec,
    private val topPx: Float,
    private val rowPx: Float,
    private val spacePx: Float,
) : BringIntoViewSpec {
    @Suppress("OVERRIDE_DEPRECATION", "DEPRECATION")
    override val scrollAnimationSpec: AnimationSpec<Float>
        get() = ScrollSlideSpec

    override fun calculateScrollDistance(
        offset: Float,
        size: Float,
        containerSize: Float,
    ): Float {
        val at = scrolled()
        val inTab = offset + at
        return when {
            inTab < topPx -> -at.toFloat()
            inTab < rowPx -> offset - spacePx
            else -> usual.calculateScrollDistance(offset, size, containerSize)
        }
    }
}
