package com.github.damontecres.wholphin.ui.util

import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.TextUnit

/*
 * Words that fit their place without being cut (Ben 2026-12-28).
 */

/** How big a name is written, and over how many lines */
internal data class NameFit(
    val size: TextUnit,
    val lines: Int,
)

/** The first of [ways] that shows all of [name] in [wide] pixels. The last one when none does. */
internal fun TextMeasurer.fitName(
    name: String,
    style: TextStyle,
    wide: Int,
    ways: List<NameFit>,
): NameFit =
    ways.firstOrNull { way ->
        !measure(name, style.copy(fontSize = way.size), maxLines = way.lines, constraints = Constraints(maxWidth = wide)).hasVisualOverflow
    } ?: ways.last()

/** [words] as far as they fit in [lines], ending after a whole word: "family and his…", never "family and his girlfr…" */
internal fun TextMeasurer.wholeWords(
    words: String,
    style: TextStyle,
    wide: Int,
    lines: Int,
): String {
    fun fits(text: String) = !measure(text, style, maxLines = lines, constraints = Constraints(maxWidth = wide)).hasVisualOverflow
    if (lines < 1) return ""
    val all = measure(words, style, maxLines = lines, constraints = Constraints(maxWidth = wide))
    if (!all.hasVisualOverflow) return words
    var end = all.getLineEnd(all.lineCount - 1).coerceAtMost(words.length)
    repeat(TRIES) {
        // (back to the end of the word before; a language without spaces keeps its letters)
        val space = words.lastIndexOf(' ', (end - 1).coerceAtLeast(0))
        end = if (space > 0) space else end - 1
        if (end <= 0) return words
        val short = words.take(end).trimEnd(' ', ',', ';', ':', '-', '.') + "\u2026"
        if (fits(short)) return short
    }
    return words
}

/** Facts between dots ("2026 · 2h 26m · PG-13 · IMDb 7.8"): the last ones are left out when they don't all fit one line */
internal fun TextMeasurer.factsThatFit(
    facts: String,
    style: TextStyle,
    wide: Int,
): String {
    val parts = facts.split(BETWEEN)
    for (count in parts.size downTo FACTS_LEAST) {
        val some = parts.take(count).joinToString(BETWEEN)
        if (!measure(some, style, maxLines = 1, constraints = Constraints(maxWidth = wide)).hasVisualOverflow) return some
    }
    return facts
}

private const val BETWEEN = " · "

/** The season, number and name of an episode always stay */
private const val FACTS_LEAST = 3
private const val TRIES = 12
