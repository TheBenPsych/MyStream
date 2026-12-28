package com.github.damontecres.wholphin.services

import kotlinx.coroutines.Deferred
import kotlinx.coroutines.withTimeoutOrNull

/**
 * Ben 2026-12-28 (Requests showed titles he already has, then took them away): a page waits for what's on Glowfin before
 * it shows a row. The fresh list gets [FRESH_WAIT_MS]; when Tower is slower than that (it was just updated), the copy
 * [kept] on this device is used. Only a device with no copy waits longer. Null = nothing came at all.
 */
internal suspend fun <T : Any> freshOrKept(
    fresh: Deferred<T>,
    kept: suspend () -> T?,
): T? =
    withTimeoutOrNull(FRESH_WAIT_MS) { fresh.await() }
        ?: kept()
        ?: withTimeoutOrNull(NO_COPY_WAIT_MS) { fresh.await() }

internal const val FRESH_WAIT_MS = 4_000L
internal const val NO_COPY_WAIT_MS = 15_000L
