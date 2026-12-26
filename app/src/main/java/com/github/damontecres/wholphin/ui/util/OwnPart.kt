package com.github.damontecres.wholphin.ui.util

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.snapshotFlow
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.collectLatest

/**
 * Speed (Ben 2026-12-26: "check for more re-draws that are unnecessary"): a part of a page that is redrawn on its own.
 * What [content] reads (the cover the remote is on, the time in a song) only redraws [content]. Read on the page
 * itself, the same value builds the whole page again, every row included, with every press of an arrow.
 *
 * A Column, Row or Box does not do this: Compose puts those into the page around them.
 */
@Composable
fun OwnPart(content: @Composable () -> Unit) = content()

/**
 * What the remote stopped on: follows [on] once it has rested for [waitMs], and the first one at once. Give the answer
 * on as it is and read its value inside an [OwnPart], so moving along a row redraws nothing but the cards.
 */
@Composable
fun <T : Any> rememberStoppedOn(
    on: State<T?>,
    waitMs: Long,
): State<T?> {
    val shown = remember(on) { mutableStateOf<T?>(null) }
    LaunchedEffect(on) {
        snapshotFlow { on.value }.collectLatest { item ->
            if (item == null) return@collectLatest
            if (shown.value != null) delay(waitMs)
            shown.value = item
        }
    }
    return shown
}
