package com.github.damontecres.wholphin.services

import com.github.damontecres.wholphin.data.ServerRepository
import com.github.damontecres.wholphin.util.WholphinDispatchers
import com.github.damontecres.wholphin.util.launch
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.withContext
import org.jellyfin.sdk.api.client.ApiClient
import org.jellyfin.sdk.api.client.extensions.itemsApi
import org.jellyfin.sdk.api.client.extensions.playStateApi
import org.jellyfin.sdk.api.client.extensions.tvShowsApi
import org.jellyfin.sdk.model.api.BaseItemDto
import org.jellyfin.sdk.model.api.BaseItemKind
import org.jellyfin.sdk.model.api.ItemFields
import org.jellyfin.sdk.model.api.request.GetEpisodesRequest
import org.jellyfin.sdk.model.api.request.GetItemsRequest
import timber.log.Timber
import java.util.UUID
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Glowfin (Ben 2026-12-07): one press brings in what's marked watched on the person's MyAnimeList
 * list. Every anime show on Glowfin is matched to its MyAnimeList entries (season by season, through
 * AniList's sequel links) and its episodes are marked watched up to the count on the list.
 * Only ever marks watched, never unwatched. [AniListSync] still sends what you watch the other way.
 */
@Singleton
class MalImport
    @Inject
    constructor(
        private val api: ApiClient,
        private val serverRepository: ServerRepository,
        private val aniList: AniListService,
        private val mal: MalSync,
    ) {
        /** What the import is doing right now, in plain words, or null when it isn't running */
        private val _status = MutableStateFlow<String?>(null)
        val status: StateFlow<String?> = _status

        private val _result = MutableStateFlow<String?>(null)

        /** What the last import did, in plain words (null while one runs or before the first) */
        val result: StateFlow<String?> = _result

        /** Lives as long as the app, so leaving Settings (or the TV's Back) doesn't stop an import half way */
        private val scope = CoroutineScope(SupervisorJob() + WholphinDispatchers.IO)

        /**
         * Issue hunt 2026-12-07 (R5): starts the import in the background for the whole app. When it's done, the
         * result shows in the Anime list panel and as a small corner card wherever you are.
         */
        fun start() {
            if (_status.value != null) return
            _result.value = null
            _status.value = "Reading your MyAnimeList list"
            scope.launch {
                val words = run()
                _result.value = words
                com.github.damontecres.wholphin.ui.components.BenflixNotices.card(
                    com.github.damontecres.wholphin.ui.components.BenflixNotices.Card(
                        id = "mal-import-${System.currentTimeMillis()}",
                        title = "MyAnimeList list",
                        line = words,
                    ),
                )
            }
        }

        /** Returns a plain-words result for the person */
        private suspend fun run(): String =
            withContext(WholphinDispatchers.IO) {
                _status.value = "Reading your MyAnimeList list"
                try {
                    val userId = serverRepository.currentUser?.id ?: return@withContext "Sign in to Glowfin first"
                    val list = mal.watchedList(userId) ?: return@withContext "Sign in to MyAnimeList first"
                    if (list.isEmpty()) return@withContext "Nothing on your MyAnimeList list is marked watched yet"
                    val shows =
                        api.itemsApi
                            .getItems(
                                GetItemsRequest(
                                    enableTotalRecordCount = false,
                                    userId = userId,
                                    includeItemTypes = listOf(BaseItemKind.SERIES),
                                    recursive = true,
                                    enableImages = false,
                                    enableUserData = false,
                                    fields = listOf(ItemFields.PATH, ItemFields.PROVIDER_IDS, ItemFields.GENRES),
                                ),
                            ).content.items
                            .filter { BenflixAnimeTracks.isAnime(it) }
                    var showsDone = 0
                    var marked = 0
                    shows.forEachIndexed { i, show ->
                        _status.value = "Checking ${i + 1} of ${shows.size}: ${show.name.orEmpty()}"
                        try {
                            val n = importShow(userId, show, list)
                            if (n > 0) {
                                showsDone++
                                marked += n
                            }
                        } catch (ex: CancellationException) {
                            throw ex
                        } catch (ex: MalSignedOutException) {
                            throw ex
                        } catch (ex: Exception) {
                            Timber.w(ex, "MyAnimeList import: skipped %s", show.name)
                        }
                    }
                    if (marked == 0) {
                        "All caught up: Glowfin already had everything from your list"
                    } else {
                        val eps = if (marked == 1) "episode" else "episodes"
                        val showWord = if (showsDone == 1) "show" else "shows"
                        "Marked $marked $eps watched in $showsDone $showWord"
                    }
                } catch (ex: CancellationException) {
                    throw ex
                } catch (ex: MalSignedOutException) {
                    mal.signedOut(serverRepository.currentUser?.id ?: return@withContext "Sign in to MyAnimeList again")
                    "MyAnimeList signed you out. Sign in again, then try once more"
                } catch (ex: Exception) {
                    Timber.w(ex, "MyAnimeList import failed")
                    "Couldn't reach MyAnimeList just now. Try again in a minute"
                } finally {
                    _status.value = null
                }
            }

        /** Marks one show's episodes watched up to its MyAnimeList counts; returns how many were marked */
        private suspend fun importShow(
            userId: UUID,
            show: BaseItemDto,
            list: Map<Int, MalSync.WatchedEntry>,
        ): Int {
            val info = aniList.infoFor(show) ?: return 0
            // Episode numbers counted from the very first one (like AniListSync), one range per AniList season
            // Each range carries the date it was watched on MyAnimeList, so the episodes are marked on that day
            // (issue hunt 2026-12-07, R4: marked "today", every imported show jumped to the front of Up next)
            val ranges = mutableListOf<Pair<IntRange, java.time.LocalDateTime?>>()
            var offset = 0
            var mediaId = info.id.takeIf { it > 0 } ?: return 0
            for (season in 0 until MAX_SEASONS) {
                val malId = (if (season == 0) info.idMal?.takeIf { it > 0 } else null) ?: aniList.malIdOf(mediaId)
                val entry = malId?.let { list[it] }
                val watched = entry?.episodes ?: 0
                if (watched > 0) ranges += ((offset + 1)..(offset + watched)) to entry?.watchedAt
                val (sequel, count) = aniList.sequelOf(mediaId)
                if (count == null || sequel == null) break
                offset += count
                mediaId = sequel
            }
            if (ranges.isEmpty()) return 0
            val episodes =
                api.tvShowsApi
                    .getEpisodes(GetEpisodesRequest(seriesId = show.id, userId = userId, enableImages = false, enableUserData = true))
                    .content.items
                    .filter { (it.parentIndexNumber ?: 1) > 0 && it.indexNumber != null }
            val numbers = AnimeEpisodeNumbers.workOut(episodes)
            var marked = 0
            episodes.forEach { ep ->
                if (ep.userData?.played == true) return@forEach
                val number = numbers[ep.id] ?: ep.indexNumberEnd ?: ep.indexNumber ?: return@forEach
                val range = ranges.firstOrNull { number in it.first } ?: return@forEach
                // No date on the list: a year back, so it still doesn't land at the front of Up next
                val day =
                    range.second ?: java.time.LocalDateTime
                        .now(java.time.ZoneOffset.UTC)
                        .minusYears(1)
                api.playStateApi.markPlayedItem(itemId = ep.id, userId = userId, datePlayed = day)
                marked++
            }
            return marked
        }

        private companion object {
            const val MAX_SEASONS = 12
        }
    }
