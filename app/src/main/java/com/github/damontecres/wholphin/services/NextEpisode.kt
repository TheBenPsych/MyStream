package com.github.damontecres.wholphin.services

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Deferred
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import org.jellyfin.sdk.api.client.ApiClient
import org.jellyfin.sdk.api.client.extensions.itemsApi
import org.jellyfin.sdk.api.client.extensions.tvShowsApi
import org.jellyfin.sdk.model.api.BaseItemDto
import org.jellyfin.sdk.model.api.BaseItemKind
import org.jellyfin.sdk.model.api.ItemFields
import org.jellyfin.sdk.model.api.ItemSortBy
import org.jellyfin.sdk.model.api.LocationType
import org.jellyfin.sdk.model.api.SortOrder
import org.jellyfin.sdk.model.api.request.GetEpisodesRequest
import org.jellyfin.sdk.model.api.request.GetItemsRequest
import timber.log.Timber
import java.time.LocalDateTime
import java.util.UUID
import java.util.concurrent.ConcurrentHashMap

/**
 * Benflix: which episode a show's Play / Resume button (and Continue Watching) should open.
 *
 * Jellyfin's own "next up" goes by the date an episode was last touched, so an old episode that
 * still has a little saved progress (or was opened again by mistake) can win over the real next
 * one ("Resume S6 E7" when E7 to E23 are all watched). This goes by episode order instead:
 * - find the last watched episode (short specials left out; movie-length ones count, in story order)
 * - if the episode played most recently is part way through, resume that one
 * - otherwise play the first episode after it (R1, Ben 2026-12-17: a stray spot further ahead never wins)
 * Nothing watched yet: the first episode. Everything watched: null (callers keep Jellyfin's answer).
 *
 * Rewatching (Ben 2026-12-04): when the episode you played most recently sits before the furthest one you've
 * watched (you went back to an earlier episode of a show you finished or are far into), that rewatch wins:
 * resume it while it's part way through, else offer the episode right after it (even if it was watched before).
 */
object NextEpisode {
    /** 40 minutes: shorter specials are extras, longer ones are movies */
    private const val MOVIE_TICKS = 40L * 60L * 10_000_000L

    /** A special as long as a movie (anime movies filed in the show's Specials, Ben 2026-11-22) */
    fun isMovieSpecial(item: BaseItemDto): Boolean = item.parentIndexNumber == 0 && (item.runTimeTicks ?: 0L) >= MOVIE_TICKS

    /**
     * The whole show in story order: regular episodes by season and number, with each special slotted
     * where TheTVDB says it airs ("airs after Season 1", "airs before S2 E5"), else where its date falls.
     */
    fun storyOrder(episodes: List<BaseItemDto>): List<BaseItemDto> {
        val out =
            episodes
                .filter { (it.parentIndexNumber ?: 1) > 0 }
                .sortedWith(compareBy({ it.parentIndexNumber ?: 1 }, { it.indexNumber ?: 0 }))
                .toMutableList()
        val specials = episodes.filter { it.parentIndexNumber == 0 }.sortedWith(compareBy({ it.premiereDate }, { it.indexNumber ?: 0 }))
        specials.forEach { sp ->
            val after = sp.airsAfterSeasonNumber
            val beforeSeason = sp.airsBeforeSeasonNumber
            val beforeEp = sp.airsBeforeEpisodeNumber
            val at =
                when {
                    after != null -> {
                        val last = out.indexOfLast { (it.parentIndexNumber ?: 0) in 1..after }
                        // after the season's last episode (and any specials already placed after it)
                        var i = last + 1
                        while (i < out.size && out[i].parentIndexNumber == 0) i++
                        i
                    }

                    beforeSeason != null -> {
                        out
                            .indexOfFirst {
                                val s = it.parentIndexNumber ?: 0
                                s > beforeSeason || (s == beforeSeason && (it.indexNumber ?: 0) >= (beforeEp ?: 1))
                            }.let { if (it < 0) out.size else it }
                    }

                    sp.premiereDate != null -> {
                        out
                            .indexOfFirst { (it.parentIndexNumber ?: 0) > 0 && it.premiereDate?.isAfter(sp.premiereDate) == true }
                            .let { if (it < 0) out.size else it }
                    }

                    else -> {
                        out.size
                    }
                }
            out.add(at.coerceIn(0, out.size), sp)
        }
        return out
    }

    /**
     * The special right before [episodeId] in story order when it's a movie you haven't watched
     * ("Watch Mugen Train first?"), else null
     */
    fun movieBefore(
        episodes: List<BaseItemDto>,
        episodeId: java.util.UUID,
    ): BaseItemDto? {
        val order = storyOrder(episodes.filter { it.locationType != LocationType.VIRTUAL })
        val i = order.indexOfFirst { it.id == episodeId }
        if (i <= 0) return null
        val before = order[i - 1]
        return before.takeIf { isMovieSpecial(it) && it.userData?.played != true && (it.userData?.playbackPositionTicks ?: 0L) == 0L }
    }

    /**
     * Marking a batch of episodes watched stamps them all within moments of each other, so the most recent one
     * only counts as a rewatch when it was played at least this long after the furthest watched episode.
     */
    private const val REWATCH_GAP_MINUTES = 10L

    /**
     * Where a rewatch is up to in [eps] (story order): the episode played most recently, when it comes before the
     * furthest watched episode [lastWatched] and was played clearly after it. Null when you're not rewatching.
     */
    fun rewatchIndex(
        eps: List<BaseItemDto>,
        lastWatched: Int,
    ): Int? {
        if (lastWatched <= 0) return null
        var latest = -1
        eps.forEachIndexed { i, e ->
            val d = e.userData?.lastPlayedDate ?: return@forEachIndexed
            val best = eps.getOrNull(latest)?.userData?.lastPlayedDate
            // Ties go to the later episode, so a batch marked watched together never looks like a rewatch
            if (best == null || !d.isBefore(best)) latest = i
        }
        if (latest < 0 || latest >= lastWatched) return null
        val latestDate = eps[latest].userData?.lastPlayedDate ?: return null
        val furthestDate = eps[lastWatched].userData?.lastPlayedDate
        if (furthestDate != null && !latestDate.isAfter(furthestDate.plusMinutes(REWATCH_GAP_MINUTES))) return null
        return latest
    }

    /** Pure pick from a show's episodes (any order); movie-length specials count, in story order */
    fun choose(episodes: List<BaseItemDto>): BaseItemDto? {
        val eps =
            storyOrder(
                episodes.filter {
                    it.locationType != LocationType.VIRTUAL && ((it.parentIndexNumber ?: 1) > 0 || isMovieSpecial(it))
                },
            )
        if (eps.isEmpty()) return null
        // Ben 2026-12-09 (didn't resume): the episode played most recently, stopped part way, is where you are,
        // whatever is marked watched around it (one you went back to stays "watched" while it has a saved spot)
        val latest =
            eps
                .filter { it.userData?.lastPlayedDate != null }
                .maxWithOrNull(compareBy { it.userData?.lastPlayedDate })
        if (latest != null && (latest.userData?.playbackPositionTicks ?: 0L) > 0L) return latest
        val lastWatched = eps.indexOfLast { it.userData?.played == true }
        rewatchIndex(eps, lastWatched)?.let { at ->
            val current = eps[at]
            // Part way through the episode you went back to: resume it; finished it: the one right after
            return if ((current.userData?.playbackPositionTicks ?: 0L) > 0L) current else eps.getOrNull(at + 1)
        }
        // R1 (Ben 2026-12-17): the first unwatched episode after the last watched one. A saved spot further ahead (an
        // episode opened by mistake once) used to win here ("Resume E9" after finishing E5); a spot only wins when
        // it's the episode played most recently (above)
        return eps.getOrNull(lastWatched + 1)
    }

    /** An episode marked watched that Jellyfin still offers as "resume" or "next up" */
    fun isWatchedEpisode(item: BaseItemDto): Boolean = item.type == BaseItemKind.EPISODE && item.userData?.played == true

    /** Fetch the show's episodes and [choose]; null when it can't tell (callers fall back) */
    suspend fun find(
        api: ApiClient,
        seriesId: UUID,
        userId: UUID? = null,
        fields: List<ItemFields>? = null,
        /**
         * Performance check 2026-12-12 (Z2): the show page passes true to use its one shared episode list
         * ([ShowEpisodes]) instead of downloading the show's episodes again. Players and rows leave it false.
         */
        shared: Boolean = false,
    ): BaseItemDto? =
        try {
            if (shared && fields == null) {
                choose(ShowEpisodes.onTower(api, seriesId, userId))
            } else {
                choose(
                    api.tvShowsApi
                        .getEpisodes(
                            GetEpisodesRequest(
                                seriesId = seriesId,
                                userId = userId,
                                fields = (fields.orEmpty() + ItemFields.SPECIAL_EPISODE_NUMBERS).distinct(),
                                isMissing = false,
                                enableImages = fields != null,
                                imageTypeLimit = if (fields != null) 1 else null,
                                enableUserData = true,
                            ),
                        ).content.items,
                )
            }
        } catch (ex: CancellationException) {
            throw ex
        } catch (ex: Exception) {
            Timber.w(ex, "NextEpisode: could not list episodes of %s", seriesId)
            null
        }

    /**
     * Speed batch 8 (H1): Home, Shows, Anime and the library pages each fix their own Up next and Keep watching,
     * usually at the same moment. A show's answer is shared between them for a few seconds (asked once, even
     * while it's still on its way), instead of each page downloading the same episode list again. Kept only
     * briefly so a just-finished episode is never answered from an old list.
     */
    private class Shared(
        val at: Long,
        val answer: Deferred<BaseItemDto?>,
    )

    private val shared = ConcurrentHashMap<String, Shared>()
    private const val SHARE_MS = 20_000L
    private const val AT_ONCE = 4

    private suspend fun findShared(
        api: ApiClient,
        seriesId: UUID,
        userId: UUID?,
        fields: List<ItemFields>?,
        limit: Semaphore,
    ): BaseItemDto? =
        coroutineScope {
            val key = "$seriesId|$userId|${fields?.joinToString(",")}"
            val now = System.currentTimeMillis()
            shared.entries.removeIf { now - it.value.at > SHARE_MS }
            val mine =
                Shared(
                    now,
                    async(start = CoroutineStart.LAZY) { limit.withPermit { find(api, seriesId, userId, fields) } },
                )
            val use = shared.putIfAbsent(key, mine) ?: mine
            if (use !== mine) mine.answer.cancel()
            try {
                use.answer.await()
            } catch (ex: CancellationException) {
                // The page that started this left; ask for ourselves
                shared.remove(key, use)
                if (use === mine) throw ex
                limit.withPermit { find(api, seriesId, userId, fields) }
            }
        }

    /**
     * Fix a "next up" list: a show offered with an already-watched episode, or offered twice (Jellyfin's rewatching
     * mode adds a second pick after the episode played most recently), gets the show's real next episode from
     * [choose], rewatches included. Only touches shows that need it, so normal lists cost nothing extra.
     * Unless [keepInProgress], a pick that's part way through is left out (it's in Continue watching already).
     */
    suspend fun fixNextUp(
        api: ApiClient,
        items: List<BaseItemDto>,
        userId: UUID? = null,
        fields: List<ItemFields>? = null,
        keepInProgress: Boolean = false,
    ): List<BaseItemDto> {
        val counts = items.groupingBy { it.seriesId }.eachCount()
        val needsCheck = items.filter { isWatchedEpisode(it) || (it.seriesId != null && (counts[it.seriesId] ?: 0) > 1) }
        if (needsCheck.isEmpty()) return items
        val picks = mutableMapOf<UUID, BaseItemDto?>()
        // Speed batch 8 (H1): every show at once (a few at a time), not one after another
        val limit = Semaphore(AT_ONCE)
        val ids = needsCheck.mapNotNull { it.seriesId }.distinct()
        val found = coroutineScope { ids.map { async { findShared(api, it, userId, fields, limit) } }.awaitAll() }
        ids.forEachIndexed { i, id -> picks[id] = found[i] }
        val done = mutableSetOf<UUID>()
        return items
            .mapNotNull { item ->
                val seriesId = item.seriesId
                if (seriesId == null || seriesId !in picks) {
                    item
                } else if (!done.add(seriesId)) {
                    // The show's second pick: it already has its place (Jellyfin lists the most recent first)
                    null
                } else {
                    // Everything watched: drop it instead of offering a finished episode
                    picks[seriesId]?.takeIf { keepInProgress || (it.userData?.playbackPositionTicks ?: 0L) == 0L }
                }
            }.distinctBy { it.id }
    }

    /** The episodes this person played last, newest first (short: no pictures, no extras). Empty when it can't be asked. */
    private suspend fun lastPlayed(
        api: ApiClient,
        userId: UUID?,
        limit: Int = LAST_PLAYED,
    ): List<BaseItemDto> =
        try {
            api.itemsApi
                .getItems(
                    GetItemsRequest(
                        userId = userId,
                        includeItemTypes = listOf(BaseItemKind.EPISODE),
                        recursive = true,
                        isMissing = false,
                        sortBy = listOf(ItemSortBy.DATE_PLAYED),
                        sortOrder = listOf(SortOrder.DESCENDING),
                        enableImages = false,
                        enableUserData = true,
                        enableTotalRecordCount = false,
                        limit = limit,
                    ),
                ).content.items
        } catch (ex: CancellationException) {
            throw ex
        } catch (ex: Exception) {
            Timber.w(ex, "NextEpisode: could not ask what was played last")
            emptyList()
        }

    /** When each show was watched last, for the shows of the last [LAST_PLAYED_SHOWS] episodes played */
    suspend fun lastWatched(
        api: ApiClient,
        userId: UUID?,
    ): Map<UUID, LocalDateTime> {
        val out = HashMap<UUID, LocalDateTime>()
        lastPlayed(api, userId, LAST_PLAYED_SHOWS).forEach { ep ->
            val show = ep.seriesId ?: return@forEach
            val at = ep.userData?.lastPlayedDate ?: return@forEach
            if (out[show]?.isBefore(at) != false) out[show] = at
        }
        return out
    }

    private const val LAST_PLAYED = 100
    private const val LAST_PLAYED_SHOWS = 200

    /**
     * The episodes of [items] that are certainly their show's card: part way through, and the one of that show played
     * most recently in [lastPlayed] ([choose]'s first rule, so the answer is the same without the show's whole list).
     * Short specials never settle a show, because [choose] leaves them out.
     */
    fun settledByLastPlayed(
        items: List<BaseItemDto>,
        lastPlayed: List<BaseItemDto>,
    ): Set<UUID> {
        val latest =
            lastPlayed
                .filter { it.seriesId != null && it.userData?.lastPlayedDate != null }
                .groupBy { it.seriesId }
                .mapValues { (_, eps) -> eps.maxBy { it.userData?.lastPlayedDate ?: LocalDateTime.MIN }.id }
        return items
            .filter {
                it.type == BaseItemKind.EPISODE &&
                    (it.userData?.playbackPositionTicks ?: 0L) > 0L &&
                    ((it.parentIndexNumber ?: 1) > 0 || isMovieSpecial(it)) &&
                    it.seriesId != null &&
                    latest[it.seriesId] == it.id
            }.mapTo(HashSet()) { it.id }
    }

    /**
     * Continue watching: an episode marked watched normally isn't "in progress" (old leftover progress), except the
     * one you went back to and are part way through rewatching ([choose] picks it for its show).
     * R1 (Ben 2026-12-17): an unwatched episode with a stray spot (opened by mistake, further ahead than where you are)
     * is left out too: each show's card is the episode [choose] picks. Kept when the show couldn't be checked.
     */
    suspend fun keepResume(
        api: ApiClient,
        items: List<BaseItemDto>,
        userId: UUID? = null,
    ): List<BaseItemDto> {
        if (items.none { it.type == BaseItemKind.EPISODE }) return items
        // Speed check 2026-12-23: one small question settles nearly every show, so its whole episode list isn't needed
        val settled = settledByLastPlayed(items, lastPlayed(api, userId))
        // Speed batch 8 (H1): all the other shows are checked at once
        val limit = Semaphore(AT_ONCE)
        val ids =
            items
                .filter { it.type == BaseItemKind.EPISODE && it.id !in settled }
                .mapNotNull { it.seriesId }
                .distinct()
        val picks = coroutineScope { ids.map { async { findShared(api, it, userId, null, limit) } }.awaitAll() }
        val pickOf = ids.zip(picks).toMap()
        return items.filter { item ->
            val seriesId = item.seriesId
            val pick = seriesId?.let { pickOf[it] }
            when {
                item.type != BaseItemKind.EPISODE || item.id in settled -> true
                isWatchedEpisode(item) -> pick?.id == item.id
                else -> pick == null || pick.id == item.id
            }
        }
    }
}
