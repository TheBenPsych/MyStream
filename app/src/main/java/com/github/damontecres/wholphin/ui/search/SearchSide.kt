package com.github.damontecres.wholphin.ui.search

import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.withStyle
import androidx.tv.material3.Text

/**
 * Calm Q2 (Ben 2026-12-02): a finished name with the letters you typed in white and the rest in grey. On the pill
 * the remote is on ([lit]) the whole name is black, so it reads on white.
 */
internal fun withTypedWhite(
    name: String,
    query: String,
    lit: Boolean,
): AnnotatedString {
    val q = query.trim()
    val at = if (q.isEmpty()) -1 else name.indexOf(q, ignoreCase = true)
    val strong = if (lit) com.github.damontecres.wholphin.ui.theme.Glowfin.Ink else com.github.damontecres.wholphin.ui.theme.Glowfin.Text
    val rest = if (lit) com.github.damontecres.wholphin.ui.theme.Glowfin.Ink else com.github.damontecres.wholphin.ui.theme.Glowfin.Dim
    return buildAnnotatedString {
        if (at < 0) {
            withStyle(SpanStyle(color = strong)) { append(name) }
        } else {
            withStyle(SpanStyle(color = rest)) { append(name.substring(0, at)) }
            withStyle(SpanStyle(color = strong, fontWeight = FontWeight.SemiBold)) { append(name.substring(at, at + q.length)) }
            withStyle(SpanStyle(color = rest)) { append(name.substring(at + q.length)) }
        }
    }
}
