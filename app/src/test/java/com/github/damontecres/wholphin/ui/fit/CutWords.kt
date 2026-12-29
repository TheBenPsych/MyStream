package com.github.damontecres.wholphin.ui.fit

import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.findRootCoordinates
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsNode
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.unit.toSize

/**
 * Finds words that are cut off on a page (Ben 2026-12-28: "Does in a details page cut off again. We deal with this every
 * time we do any kind of overhaul"). Part of the normal tests, so a change that cuts words off can't go in.
 *
 *  - SLICED: the top or bottom part of the words is hidden, like a row's name half under the tab line
 *  - SHORTENED: the words end in "…" because they didn't fit
 *  - ON TOP: two pieces of words are drawn over each other
 *
 * Words partly past the left or right edge of a row that slides sideways are fine: the row goes on there.
 */
object CutWords {
    /** [root] must be the unmerged tree. [mayShorten]: words that are allowed to end in "…". [mayScroll]: long reading
     * that scrolls line by line, where a line can be half way past the edge. */
    fun on(
        root: SemanticsNode,
        mayShorten: (String) -> Boolean = { false },
        mayScroll: (String) -> Boolean = { false },
    ): List<String> {
        val found = mutableListOf<String>()
        val seen = mutableListOf<Pair<String, Rect>>()

        fun look(node: SemanticsNode) {
            val words = node.config.getOrNull(SemanticsProperties.Text)?.joinToString(" ") { it.text }
            val at = node.layoutInfo.coordinates
            // (an icon is a letter of its own font, not a word)
            if (words != null && words.any { it.isLetterOrDigit() } && at.isAttached) {
                val whole = Rect(at.positionInRoot(), at.size.toSize())
                val shown = at.boundsInRoot()
                if (shown.width > EDGE && shown.height > EDGE) {
                    seen += words to shown
                    if (whole.height - shown.height > EDGE && !mayScroll(words)) {
                        val side = if (shown.top > whole.top + EDGE) "top" else "bottom"
                        found += "SLICED at the $side: \"$words\""
                    }
                    layoutOf(node)?.let { r ->
                        val dots = (0 until r.lineCount).any { r.isLineEllipsized(it) }
                        if ((dots || r.hasVisualOverflow) && !mayShorten(words)) found += "SHORTENED: \"$words\""
                    }
                }
            }
            node.children.forEach(::look)
        }
        look(root)
        seen.forEachIndexed { i, (words, box) ->
            seen.drop(i + 1).forEach { (others, other) ->
                val both = box.intersect(other)
                if (both.width > EDGE && both.height > minOf(box.height, other.height) * TOUCHING) {
                    found += "ON TOP of each other: \"$words\" and \"$others\""
                }
            }
        }
        return found
    }

    /** What the remote is on must show whole from top to bottom */
    fun litThing(root: SemanticsNode): String? {
        val lit = root.all().lastOrNull { it.config.getOrNull(SemanticsProperties.Focused) == true } ?: return null
        val at = lit.layoutInfo.coordinates
        val whole = at.findRootCoordinates().localBoundingBoxOf(at, clipBounds = false)
        val gone = whole.height - at.boundsInRoot().height
        return if (gone > EDGE) "the lit thing is cut by ${gone.toInt()} pixels" else null
    }

    private fun SemanticsNode.all(): Sequence<SemanticsNode> = sequenceOf(this) + children.asSequence().flatMap { it.all() }

    private fun layoutOf(node: SemanticsNode): TextLayoutResult? {
        val layouts = mutableListOf<TextLayoutResult>()
        node.config
            .getOrNull(SemanticsActions.GetTextLayoutResult)
            ?.action
            ?.invoke(layouts)
        return layouts.firstOrNull()
    }

    /** Less than this many pixels is a rounding, not a cut */
    private const val EDGE = 4f

    /** Lines of words may touch a little: letters don't fill their line */
    private const val TOUCHING = .3f
}
