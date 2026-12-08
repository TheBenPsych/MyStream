package com.github.damontecres.wholphin.services

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.launch
import java.util.UUID

/**
 * Glowfin (Ben 2026-12-08, S1 "every screen updates the moment something changes"): Jellyfin tells every open app
 * when something is marked watched or unwatched, played to the end, made a favourite, or when titles arrive or
 * leave. Glowfin used to ignore those messages, so Continue watching, watched ticks and new arrivals only changed
 * when a page loaded again. Now [ServerEventListener] passes them here, and Home, the doors and show pages that are
 * on screen load their rows again quietly behind what's shown (pages that aren't on screen do it when they come back).
 *
 * Messages that come in a burst (a library scan adds a whole season) are gathered for [SETTLE_MS] and sent as one.
 */
object LiveChanges {
    private val _changes = MutableSharedFlow<Set<UUID>>(extraBufferCapacity = 4)

    /** The ids of what changed (may be empty when Jellyfin didn't say which), once things settle */
    val changes: SharedFlow<Set<UUID>> = _changes

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private val pending = mutableSetOf<UUID>()
    private var firstPendingAt = 0L
    private var job: Job? = null

    fun changed(ids: Collection<UUID>) {
        synchronized(pending) {
            if (firstPendingAt == 0L) firstPendingAt = System.currentTimeMillis()
            pending.addAll(ids.take(MAX_IDS))
            job?.cancel()
            // A long scan keeps sending: never hold changes back longer than MAX_WAIT_MS
            val waited = System.currentTimeMillis() - firstPendingAt
            val wait = if (waited >= MAX_WAIT_MS) 0L else SETTLE_MS
            job =
                scope.launch {
                    delay(wait)
                    val ready =
                        synchronized(pending) {
                            firstPendingAt = 0L
                            pending.toSet().also { pending.clear() }
                        }
                    _changes.emit(ready)
                }
        }
    }

    /** Jellyfin's ids come without dashes; anything that isn't an id is left out */
    fun ids(raw: Collection<String>?): List<UUID> =
        raw.orEmpty().mapNotNull { s ->
            val plain = s.replace("-", "")
            if (plain.length != 32) return@mapNotNull null
            runCatching {
                UUID.fromString(
                    "${plain.substring(0, 8)}-${plain.substring(8, 12)}-${plain.substring(12, 16)}-" +
                        "${plain.substring(16, 20)}-${plain.substring(20)}",
                )
            }.getOrNull()
        }

    /** Changes are gathered this long before pages load again */
    const val SETTLE_MS = 3_000L

    /** ...but never longer than this, even while a scan keeps sending */
    const val MAX_WAIT_MS = 15_000L

    private const val MAX_IDS = 500
}
