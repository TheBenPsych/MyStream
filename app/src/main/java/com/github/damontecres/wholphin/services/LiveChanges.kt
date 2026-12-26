package com.github.damontecres.wholphin.services

import com.github.damontecres.wholphin.util.launch
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.SharedFlow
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
    /**
     * What changed, once things settle. [ids] may be empty when Jellyfin didn't say which. [library] is true when
     * titles arrived, left or were updated on Tower (a scan, a download coming in); false when it was only this
     * person's own marks (watched, favourite, played to the end).
     *
     * Performance check 2026-12-12 (Z1): pages used to load everything again on any change at all. Now they look
     * at what changed: marks only refresh Keep watching and Up next, a show page only reloads for its own show,
     * and library changes reload a page at most once every few minutes (a scan sends changes for many minutes).
     */
    data class Change(
        val ids: Set<UUID>,
        val library: Boolean,
    ) {
        /** Whether this change is (or may be) about any of [mine]; a change with no ids could be about anything */
        fun touches(mine: Collection<UUID>): Boolean = ids.isEmpty() || mine.any { it in ids }
    }

    private val _changes = MutableSharedFlow<Change>(extraBufferCapacity = 4)

    val changes: SharedFlow<Change> = _changes

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private val pending = mutableSetOf<UUID>()
    private var pendingLibrary = false
    private var pendingMarks = false

    /** A change came without ids, so the gathered change must not name any either ("could be anything") */
    private var pendingUnknown = false
    private var firstPendingAt = 0L
    private var job: Job? = null

    /**
     * Deeper performance check 2026-12-12 (Y1): pages used to load every row again whenever you came back to them
     * more than a minute later, because nothing told them whether anything had changed. Now Jellyfin's live link
     * does, so while that link is up a page that has heard of no change keeps its rows for [LINKED_QUIET_MS].
     * When the link is down (or dropped since the page loaded) the old short rule applies.
     */
    @Volatile
    private var linkedSince = 0L

    @Volatile
    private var lastChangeAt = 0L

    @Volatile
    private var lastLibraryAt = 0L

    /** [ServerEventListener] says when the live link to Jellyfin comes up and goes down */
    fun linked(on: Boolean) {
        if (!on) {
            linkedSince = 0L
        } else if (linkedSince == 0L) {
            linkedSince = System.currentTimeMillis()
        }
    }

    /**
     * True when rows loaded at [loadedAt] can stay as they are: either they are younger than [plainMs] (the old
     * rule), or the live link has been up since they loaded and they are younger than [LINKED_QUIET_MS].
     * [heardNothing]: also ask that no change at all arrived since (for pages that don't follow changes themselves).
     * [libraryOnly]: with [heardNothing], only titles arriving or leaving count, not watched marks.
     */
    fun quiet(
        loadedAt: Long,
        plainMs: Long,
        heardNothing: Boolean = false,
        libraryOnly: Boolean = false,
        now: Long = System.currentTimeMillis(),
    ): Boolean {
        val age = now - loadedAt
        if (age < 0) return false
        if (age < plainMs) return true
        val since = linkedSince
        if (since == 0L || loadedAt < since || age >= LINKED_QUIET_MS) return false
        if (!heardNothing) return true
        return loadedAt > (if (libraryOnly) lastLibraryAt else lastChangeAt)
    }

    fun changed(
        ids: Collection<UUID>,
        library: Boolean = false,
    ) {
        val at = System.currentTimeMillis()
        lastChangeAt = at
        if (library) lastLibraryAt = at
        synchronized(pending) {
            if (firstPendingAt == 0L) firstPendingAt = System.currentTimeMillis()
            if (ids.isEmpty()) pendingUnknown = true
            if (library) pendingLibrary = true else pendingMarks = true
            if (pending.size < MAX_IDS) pending.addAll(ids.take(MAX_IDS - pending.size)) else pendingUnknown = true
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
                            val ids = if (pendingUnknown) emptySet() else pending.toSet()
                            val out = mutableListOf<Change>()
                            // Marks and library changes go out separately, so a scan never hides a watched mark
                            if (pendingMarks) out += Change(ids, library = false)
                            if (pendingLibrary) out += Change(ids, library = true)
                            pending.clear()
                            pendingLibrary = false
                            pendingMarks = false
                            pendingUnknown = false
                            out
                        }
                    ready.forEach { _changes.emit(it) }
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

    /** Pages reload for library changes (scans, downloads coming in) at most this often */
    const val LIBRARY_GAP_MS = 3 * 60_000L

    /** Y1: how long a page that heard of no change keeps its rows while the live link is up */
    const val LINKED_QUIET_MS = 30 * 60_000L

    private const val MAX_IDS = 500
}
