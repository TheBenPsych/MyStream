package com.github.damontecres.wholphin.services

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Deferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.async
import org.jellyfin.sdk.api.client.ApiClient
import org.jellyfin.sdk.api.client.extensions.tvShowsApi
import org.jellyfin.sdk.model.api.BaseItemDto
import org.jellyfin.sdk.model.api.ItemFields
import org.jellyfin.sdk.model.api.LocationType
import org.jellyfin.sdk.model.api.request.GetEpisodesRequest
import java.util.UUID
import java.util.concurrent.ConcurrentHashMap

/**
 * Performance check 2026-12-12 (Z2): a show page used to download the show's whole episode list three to four
 * times when it opened (your progress, which episode Play starts, story order, finale tags), each part asking
 * for its own copy, and again when you came back from a video. On a long show (One Piece has over 1,000
 * episodes) each copy is a very large list for a TV to download and read.
 *
 * Now the page's parts share ONE list per show and person. It is asked for once, even while the first ask is
 * still on its way, and kept for a few minutes. [forget] drops it as soon as something about the show changes
 * (an episode was watched, a new one arrived), so nothing is ever answered from an out-of-date list.
 */
object ShowEpisodes {
    private class Kept(
        val at: Long,
        val list: Deferred<List<BaseItemDto>>,
    )

    private val kept = ConcurrentHashMap<String, Kept>()
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    /** Every episode and special of the show, with this person's watched marks (episodes not on Tower included) */
    suspend fun all(
        api: ApiClient,
        seriesId: UUID,
        userId: UUID?,
    ): List<BaseItemDto> {
        val key = key(seriesId, userId)
        val now = System.currentTimeMillis()
        kept.entries.removeIf { now - it.value.at > KEEP_MS }
        val mine =
            Kept(
                now,
                scope.async(start = kotlinx.coroutines.CoroutineStart.LAZY) {
                    api.tvShowsApi
                        .getEpisodes(
                            GetEpisodesRequest(
                                seriesId = seriesId,
                                userId = userId,
                                fields = listOf(ItemFields.SPECIAL_EPISODE_NUMBERS),
                                enableImages = false,
                                enableUserData = true,
                            ),
                        ).content.items
                },
            )
        val use = kept.putIfAbsent(key, mine) ?: mine
        if (use !== mine) mine.list.cancel()
        return try {
            use.list.await()
        } catch (ex: kotlinx.coroutines.CancellationException) {
            // The page that asked left. The list itself is kept unless its own download was stopped.
            if (use.list.isCancelled) kept.remove(key, use)
            throw ex
        } catch (ex: Exception) {
            // A failed ask is never kept (the next one tries again)
            kept.remove(key, use)
            throw ex
        }
    }

    /** Only the episodes that are really on Tower (what Jellyfin's "not missing" filter gives) */
    suspend fun onTower(
        api: ApiClient,
        seriesId: UUID,
        userId: UUID?,
    ): List<BaseItemDto> = all(api, seriesId, userId).filter { it.locationType != LocationType.VIRTUAL }

    /** The episode and season ids of a list that is in memory now (empty when there is none) */
    fun knownIds(
        seriesId: UUID,
        userId: UUID?,
    ): Set<UUID> {
        val key = key(seriesId, userId)
        return idsOf(kept[key]) ?: lastIds[key] ?: emptySet()
    }

    @OptIn(kotlinx.coroutines.ExperimentalCoroutinesApi::class)
    private fun idsOf(k: Kept?): Set<UUID>? {
        val list = k?.list ?: return null
        if (!list.isCompleted || list.isCancelled) return null
        return runCatching {
            list.getCompleted().flatMap { listOfNotNull(it.id, it.seasonId) }.toSet()
        }.getOrNull()
    }

    /** Something about this show changed: the next ask downloads the list again */
    fun forget(seriesId: UUID) {
        kept.entries.removeIf {
            val mine = it.key.startsWith("$seriesId|")
            // The ids stay known, so a live change about one of this show's episodes is still seen as this show's
            if (mine) idsOf(it.value)?.let { ids -> lastIds[it.key] = ids }
            mine
        }
        if (lastIds.size > 12) lastIds.keys.take(lastIds.size - 12).forEach(lastIds::remove)
    }

    private val lastIds = ConcurrentHashMap<String, Set<UUID>>()

    private fun key(
        seriesId: UUID,
        userId: UUID?,
    ) = "$seriesId|$userId"

    private const val KEEP_MS = 3 * 60_000L
}
