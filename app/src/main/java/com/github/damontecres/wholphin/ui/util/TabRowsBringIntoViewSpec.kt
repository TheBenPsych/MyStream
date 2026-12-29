package com.github.damontecres.wholphin.ui.util

import androidx.compose.animation.core.AnimationSpec
import androidx.compose.foundation.gestures.BringIntoViewSpec

/**
 * The up and down rule for the rows under a title page's tabs (Ben 2026-12-28: a row's name was cut in half there).
 *
 * Such a tab is so short that [usual]'s share of it above a row was less than a row's name is tall. Here the tab stays at
 * its very top for as long as the lit row shows whole that way, and any row further down goes to [spacePx] under the
 * top. That is the row with its name, because the two are one block ([scrollAsOneBlock]).
 *
 * [scrolled] is how far the tab has scrolled, so the place of the lit thing inside the tab is known.
 */
class TabRowsBringIntoViewSpec(
    private val scrolled: () -> Int,
    private val usual: BringIntoViewSpec,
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
        return when {
            offset + at + size <= containerSize -> -at.toFloat()
            size >= containerSize * ROW_LEAST -> offset - spacePx
            else -> usual.calculateScrollDistance(offset, size, containerSize)
        }
    }

    private companion object {
        /** Anything at least this tall (as a share of the tab) is a row of things, not a line in a list */
        const val ROW_LEAST = .4f
    }
}
