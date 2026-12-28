package com.github.damontecres.wholphin.ui.components

import android.view.View
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.node.RootForTest
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsNode
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.SemanticsPropertyKey
import androidx.compose.ui.semantics.SemanticsPropertyReceiver
import androidx.compose.ui.semantics.getOrNull
import timber.log.Timber
import kotlin.math.abs

/**
 * Notes never sit on a button (Ben 2026-12-28: "make sure they never get in the way of important buttons").
 * Before a pill or a corner card shows, it looks at what can be pressed on the page and takes the nearest free spot:
 * the pill upward from the bottom, the card downward from the top. A page that is all buttons gets the spot that
 * covers the fewest, and never the button the remote is on.
 */
internal object NoticeSpot {
    /** Something on the page that can be pressed. [weight]: how bad it is to cover it. */
    data class Button(
        val area: Rect,
        val weight: Int = 1,
    )

    /**
     * How far to move a note that would sit at [home] (minus = up). It stays within the middle of a page
     * [pageHeight] tall, so a note from the bottom never ends up at the very top.
     */
    fun shift(
        home: Rect,
        buttons: List<Button>,
        pageHeight: Float,
        gap: Float,
        up: Boolean,
    ): Float {
        val beside = buttons.filter { it.area.right > home.left && it.area.left < home.right }

        fun covered(top: Float) =
            beside.sumOf { b ->
                if (top < b.area.bottom + gap - 1 && top + home.height > b.area.top - gap + 1) b.weight else 0
            }
        val spots =
            beside
                .map { if (up) it.area.top - gap - home.height else it.area.bottom + gap }
                .filter { if (up) it <= home.top && it >= pageHeight * .2f else it >= home.top && it + home.height <= pageHeight * .8f }
        val best = (spots + home.top).minWith(compareBy<Float> { covered(it) }.thenBy { abs(it - home.top) })
        return best - home.top
    }

    /** Marks a note itself, so it doesn't get out of its own way. It never spreads to the page a note is drawn in. */
    val IsNote = SemanticsPropertyKey<Boolean>("GlowfinNote", mergePolicy = { page, _ -> page })

    /**
     * Everything on [view]'s page that can be pressed or has the remote on it. Anything taller than [tallest] is a
     * cover, a picture or the page itself, not a button. One quick look, only when a note shows.
     */
    fun buttonsOn(
        view: View,
        tallest: Float,
    ): List<Button> =
        try {
            buildList { (view as? RootForTest)?.semanticsOwner?.rootSemanticsNode?.let { collect(it, tallest, this) } }
        } catch (ex: Exception) {
            // The page changed under us: the note keeps its usual spot
            Timber.w(ex, "Could not look for a free spot")
            emptyList()
        }

    private fun collect(
        node: SemanticsNode,
        tallest: Float,
        into: MutableList<Button>,
    ) {
        if (node.config.getOrNull(IsNote) == true) return
        val focused = node.config.getOrNull(SemanticsProperties.Focused)
        if (focused != null || node.config.getOrNull(SemanticsActions.OnClick) != null) {
            val area = node.boundsInRoot
            if (area.height > 0 && area.width > 0 && area.height <= tallest) {
                into += Button(area, if (focused == true) UNDER_THE_REMOTE else 1)
            }
        }
        node.children.forEach { collect(it, tallest, into) }
    }

    private const val UNDER_THE_REMOTE = 100
}

/** This is a note: see [NoticeSpot] */
internal var SemanticsPropertyReceiver.isNote by NoticeSpot.IsNote
