package com.github.damontecres.wholphin.ui.door

import com.github.damontecres.wholphin.data.model.BaseItem
import com.github.damontecres.wholphin.data.model.DiscoverItem
import com.github.damontecres.wholphin.data.model.SeerrAvailability
import com.github.damontecres.wholphin.data.model.SeerrItemType
import com.github.damontecres.wholphin.services.KidsMode
import com.github.damontecres.wholphin.services.LovedTitles
import com.github.damontecres.wholphin.services.NextEpisode
import com.github.damontecres.wholphin.services.SeerrService
import com.github.damontecres.wholphin.services.SharedAnimeScores
import com.github.damontecres.wholphin.services.dislikedTitles
import com.github.damontecres.wholphin.ui.SlimItemFields
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import org.jellyfin.sdk.api.client.ApiClient
import org.jellyfin.sdk.api.client.extensions.filterApi
import org.jellyfin.sdk.api.client.extensions.itemsApi
import org.jellyfin.sdk.api.client.extensions.libraryApi
import org.jellyfin.sdk.api.client.extensions.tvShowsApi
import org.jellyfin.sdk.model.api.BaseItemDto
import org.jellyfin.sdk.model.api.BaseItemKind
import org.jellyfin.sdk.model.api.ImageType
import org.jellyfin.sdk.model.api.ItemFields
import org.jellyfin.sdk.model.api.ItemSortBy
import org.jellyfin.sdk.model.api.LocationType
import org.jellyfin.sdk.model.api.MediaType
import org.jellyfin.sdk.model.api.SortOrder
import org.jellyfin.sdk.model.api.request.GetItemsRequest
import org.jellyfin.sdk.model.api.request.GetNextUpRequest
import org.jellyfin.sdk.model.api.request.GetResumeItemsRequest
import org.jellyfin.sdk.model.api.request.GetSimilarItemsRequest
import org.jellyfin.sdk.model.serializer.toUUIDOrNull
import timber.log.Timber
import java.time.LocalDate
import java.time.LocalDateTime
import java.util.UUID
import javax.inject.Inject
import javax.inject.Singleton

/** A title in Picked for tonight, and why it is there: "Because you watched The Quiet Coast" */
data class Pick(
    val item: BaseItem,
    val why: String,
)

/** A show in Airing this season, and its next episode when Sonarr (or Harbor) knows the day */
data class AiringShow(
    val show: BaseItem,
    val next: SoonShow?,
)

/**
 * Benflix redesign: the rows inside the Movies and Shows doors. Every function returns an empty
 * list when something goes wrong, so one bad row never stops the page.
 */
@Singleton
class DoorDataService
    @Inject
    constructor(
        private val api: ApiClient,
        private val seerrService: SeerrService,
        private val towerAnime: SharedAnimeScores,
        private val tower: com.github.damontecres.wholphin.services.GameLibraryClient,
        private val lovedTitles: LovedTitles,
    ) {
        private val dislikeLock = Mutex()
        private var dislikes: Triple<UUID, Long, Set<UUID>>? = null

        /** Titles this profile gave a thumbs down, kept out of every row (remembered for 10 minutes) */
        suspend fun disliked(userId: UUID): Set<UUID> =
            dislikeLock.withLock {
                dislikes?.let { (id, at, set) ->
                    if (id == userId &&
                        System.currentTimeMillis() - at < DISLIKE_CACHE_MS
                    ) {
                        return@withLock set
                    }
                }
                val set = safe { api.dislikedTitles(userId).toList() }.toSet()
                dislikes = Triple(userId, System.currentTimeMillis(), set)
                set
            }

        /** Movies started but not finished, newest first */
        suspend fun resumeMovies(userId: UUID): List<BaseItem> =
            safe {
                api.itemsApi
                    .getResumeItems(
                        GetResumeItemsRequest(
                            imageTypeLimit = 1,
                            userId = userId,
                            fields = SlimItemFields,
                            limit = ROW,
                            mediaTypes = listOf(MediaType.VIDEO),
                            includeItemTypes = listOf(BaseItemKind.MOVIE),
                            enableTotalRecordCount = false,
                        ),
                    ).content.items
                    .map { BaseItem(it) }
            }

        /**
         * New UI 2 (Ben 2026-12-21): the next episode on its way of each show you've started or hearted, soonest first.
         * Tower asks Sonarr (or Harbor); its last answer is kept for when it can't be reached.
         */
        suspend fun soon(userId: UUID): List<SoonShow> {
            val coming =
                try {
                    tower.getJsonKept("/api/home/soon").optJSONArray("shows")
                } catch (ex: kotlinx.coroutines.CancellationException) {
                    throw ex
                } catch (ex: Exception) {
                    // A Tower that hasn't updated itself yet doesn't know this question: the row just has no Coming up
                    Timber.i("Coming up isn't known: %s", ex.message)
                    null
                } ?: return emptyList()
            val today = LocalDate.now()
            val shows = LinkedHashMap<UUID, Triple<Int, Int, LocalDate>>()
            for (i in 0 until coming.length()) {
                val o = coming.optJSONObject(i) ?: continue
                val id = o.optString("id").toUUIDOrNull() ?: continue
                val day = dayAt(o.optLong("at"))
                if (!day.isBefore(today)) shows[id] = Triple(o.optInt("season"), o.optInt("episode"), day)
            }
            if (shows.isEmpty()) return emptyList()
            val found =
                items(
                    GetItemsRequest(
                        imageTypeLimit = 1,
                        userId = userId,
                        ids = shows.keys.toList(),
                        fields = SlimItemFields,
                        enableUserData = true,
                    ),
                ).associateBy { it.id }
            return shows.mapNotNull { (id, next) -> found[id]?.let { SoonShow(it, next.first, next.second, next.third) } }
        }

        /** My List (favourites) of this kind, most recently added to the server first */
        suspend fun myList(
            userId: UUID,
            type: BaseItemKind,
            limit: Int = ASK,
        ): List<BaseItem> =
            items(
                GetItemsRequest(
                    imageTypeLimit = 1,
                    userId = userId,
                    includeItemTypes = listOf(type),
                    recursive = true,
                    isFavorite = true,
                    sortBy = listOf(ItemSortBy.DATE_CREATED),
                    sortOrder = listOf(SortOrder.DESCENDING),
                    fields = SlimItemFields,
                    enableUserData = true,
                    limit = limit,
                ),
            )

        /**
         * Watch history (Ben 2026-11-21): the movies and shows this person watched, newest first.
         * A show counts once, at the last time one of its episodes was watched.
         */
        suspend fun history(
            userId: UUID,
            limit: Int = HISTORY_MAX,
        ): List<BaseItem> {
            val played =
                safe {
                    api.itemsApi
                        .getItems(
                            GetItemsRequest(
                                enableTotalRecordCount = false,
                                userId = userId,
                                includeItemTypes = listOf(BaseItemKind.MOVIE, BaseItemKind.EPISODE),
                                recursive = true,
                                isPlayed = true,
                                sortBy = listOf(ItemSortBy.DATE_PLAYED),
                                sortOrder = listOf(SortOrder.DESCENDING),
                                enableImages = false,
                                limit = limit * 4,
                            ),
                        ).content.items
                }
            val order =
                played
                    .mapNotNull { if (it.type == BaseItemKind.EPISODE) it.seriesId else it.id }
                    .distinct()
                    .take(limit)
            if (order.isEmpty()) return emptyList()
            val found =
                order
                    .chunked(40)
                    .flatMap { ids ->
                        safe {
                            api.itemsApi
                                .getItems(
                                    GetItemsRequest(
                                        imageTypeLimit = 1,
                                        enableTotalRecordCount = false,
                                        userId = userId,
                                        ids = ids,
                                        fields = SlimItemFields,
                                        enableUserData = true,
                                    ),
                                ).content.items
                        }
                    }.associateBy { it.id }
            return order.mapNotNull { id -> found[id]?.let { BaseItem(it) } }
        }

        /** Newest of this kind in these libraries */
        suspend fun newest(
            userId: UUID,
            parentIds: List<UUID>,
            type: BaseItemKind,
            limit: Int = ASK,
        ): List<BaseItem> =
            fromLibraries(parentIds) { parentId ->
                GetItemsRequest(
                    imageTypeLimit = 1,
                    userId = userId,
                    parentId = parentId,
                    includeItemTypes = listOf(type),
                    recursive = true,
                    sortBy = listOf(ItemSortBy.DATE_CREATED),
                    sortOrder = listOf(SortOrder.DESCENDING),
                    fields = SlimItemFields,
                    enableUserData = true,
                    limit = limit,
                )
                // (a Collections library answers with its collections, whatever was asked for)
            }.filter { it.type == type }
                .sortedByDescending { it.data.dateCreated }
                .take(limit)

        /**
         * Top 10: what is trending now (from Seerr) that is on the server, topped up to a full ten with
         * the best rated of this year and last, then the best rated of any year. [anime] picks anime
         * only; otherwise anime is left out. [exclude] (thumbs-down titles) never takes one of the ten spots.
         */
        suspend fun top10(
            userId: UUID,
            type: BaseItemKind,
            animeIds: Set<UUID>,
            anime: Boolean,
            exclude: Set<UUID> = emptySet(),
        ): List<BaseItem> {
            fun keep(id: UUID) = (if (anime) id in animeIds else id !in animeIds) && id !in exclude
            val seerrType = if (type == BaseItemKind.MOVIE) SeerrItemType.MOVIE else SeerrItemType.TV
            val trendingIds =
                safe {
                    if (!seerrService.active.first()) return@safe emptyList()
                    trending()
                        .filter { it.type == seerrType }
                        .mapNotNull { it.jellyfinItemId }
                        .distinct()
                        .filter { keep(it) }
                        // More than ten: some may be hidden from this profile, the next ones take their place
                        .take(TOP * 3)
                }
            val trending =
                if (trendingIds.isEmpty()) {
                    emptyList()
                } else {
                    val found =
                        safe {
                            items(GetItemsRequest(userId = userId, ids = trendingIds, fields = SlimItemFields, enableUserData = true))
                        }.associateBy { it.id }
                    trendingIds.mapNotNull { found[it] }.take(TOP)
                }
            if (trending.size >= TOP) return trending

            suspend fun best(years: List<Int>?) =
                safe {
                    items(
                        GetItemsRequest(
                            imageTypeLimit = 1,
                            userId = userId,
                            includeItemTypes = listOf(type),
                            recursive = true,
                            years = years,
                            imageTypes = listOf(ImageType.PRIMARY),
                            sortBy = listOf(ItemSortBy.COMMUNITY_RATING),
                            sortOrder = listOf(SortOrder.DESCENDING),
                            fields = SlimItemFields,
                            enableUserData = true,
                            limit = TOP * 6,
                        ),
                    )
                }.filter { keep(it.id) }

            val year = LocalDate.now().year
            val recent = (trending + best(if (anime) null else listOf(year, year - 1))).distinctBy { it.id }
            if (anime || recent.size >= TOP) return recent.take(TOP)
            // Still short (few new titles on the server): fill the rest with the best rated of any year
            return (recent + best(null)).distinctBy { it.id }.take(TOP)
        }

        /**
         * Top 10 anime (Ben 2026-12-07: "Anime has been showing Pokemon for a while"): MyAnimeList's Top airing list,
         * then this season's most watched, then MyAnimeList's all-time top (kept by Tower, AniList trending as its
         * backup), the anime shows and movies on Glowfin in that order. Thumbs-down titles never take a spot. When
         * Tower has no list (or fewer than ten match), the old way fills the rest.
         */
        suspend fun animeTop10(
            userId: UUID,
            libraries: List<UUID>,
            animeIds: Set<UUID>,
            exclude: Set<UUID> = emptySet(),
        ): List<BaseItem> {
            val keys = towerAnime.topAnime().orEmpty()
            val ranked =
                if (keys.isEmpty()) {
                    emptyList()
                } else {
                    val byTmdb = tmdbKeys(userId, libraries)
                    val ids =
                        keys
                            .mapNotNull { byTmdb[it] }
                            .distinct()
                            .filter { it !in exclude }
                            // More than ten: some may be hidden from this profile, the next ones take their place
                            .take(TOP * 3)
                    if (ids.isEmpty()) {
                        emptyList()
                    } else {
                        val found =
                            safe { items(GetItemsRequest(userId = userId, ids = ids, fields = SlimItemFields, enableUserData = true)) }
                                .associateBy { it.id }
                        ids.mapNotNull { found[it] }.take(TOP)
                    }
                }
            if (ranked.size >= TOP) return ranked
            val rest = top10(userId, BaseItemKind.SERIES, animeIds, anime = true, exclude = exclude)
            return (ranked + rest).distinctBy { it.id }.take(TOP)
        }

        /** "tv:123" / "movie:456" (TMDB) -> the anime show or movie with that number, for [animeTop10] */
        private suspend fun tmdbKeys(
            userId: UUID,
            libraries: List<UUID>,
        ): Map<String, UUID> {
            val key = "$userId-${libraries.sorted().joinToString()}"
            tmdbCache[key]?.let { (at, map) -> if (System.currentTimeMillis() - at < ID_CACHE_MS) return map }
            val out = mutableMapOf<String, UUID>()
            libraries.forEach { parentId ->
                safe {
                    api.itemsApi
                        .getItems(
                            GetItemsRequest(
                                userId = userId,
                                parentId = parentId,
                                includeItemTypes = listOf(BaseItemKind.SERIES, BaseItemKind.MOVIE),
                                recursive = true,
                                fields = listOf(ItemFields.PROVIDER_IDS),
                                enableImages = false,
                                enableUserData = false,
                            ),
                        ).content.items
                }.forEach { dto ->
                    val tmdb =
                        dto.providerIds
                            ?.entries
                            ?.firstOrNull { it.key.equals("Tmdb", true) }
                            ?.value
                    if (!tmdb.isNullOrBlank()) {
                        val kind = if (dto.type == BaseItemKind.MOVIE) "movie" else "tv"
                        out.putIfAbsent("$kind:$tmdb", dto.id)
                    }
                }
            }
            if (out.isNotEmpty()) tmdbCache[key] = System.currentTimeMillis() to out
            return out
        }

        private val tmdbCache = java.util.concurrent.ConcurrentHashMap<String, Pair<Long, Map<String, UUID>>>()

        private val trendingLock = Mutex()

        /** Seerr's trending pages, shared with Home's cache so they are asked for once in a while */
        private suspend fun trending(): List<DiscoverItem> =
            trendingLock.withLock {
                trendingCache?.takeIf { System.currentTimeMillis() - it.first < TRENDING_CACHE_MS }?.let { return@withLock it.second }
                val found =
                    coroutineScope {
                        (1..TRENDING_PAGES)
                            .map { page -> async { safe { seerrService.trending(page) } } }
                            .awaitAll()
                            .flatten()
                            .distinctBy { it.type to it.id }
                    }
                if (found.isNotEmpty()) trendingCache = System.currentTimeMillis() to found
                found
            }

        /**
         * Speed batch 4 (D4): Jellyfin's "similar titles" is one of its slowest answers, and Because you watched /
         * Because you loved asked it up to 4 times in a row on every visit. The answer for a title hardly changes,
         * so it's kept for 6 hours per profile. What's shown is still filtered fresh each time.
         */
        private val similarKept = java.util.concurrent.ConcurrentHashMap<String, Pair<Long, List<BaseItemDto>>>()

        private suspend fun similarTo(
            userId: UUID,
            itemId: UUID,
        ): List<BaseItemDto> {
            val key = "$userId|$itemId"
            val now = System.currentTimeMillis()
            similarKept[key]?.let { (at, list) -> if (now - at < SIMILAR_KEEP_MS) return list }
            val list =
                safe {
                    api.libraryApi
                        .getSimilarItems(
                            GetSimilarItemsRequest(
                                userId = userId,
                                itemId = itemId,
                                fields = SlimItemFields,
                                limit = SIMILAR,
                            ),
                        ).content.items
                }
            // Only answers that worked are kept (safe gives an empty list on a failure)
            if (list.isNotEmpty()) similarKept[key] = now to list
            return list
        }

        /** Titles like this one that you haven't finished (asked about now: the kept answer can be hours old) */
        suspend fun unfinishedLike(
            userId: UUID,
            itemId: UUID,
            type: BaseItemKind,
            exclude: Set<UUID>,
            within: ((UUID) -> Boolean)? = null,
        ): List<BaseItem> {
            val ids =
                similarTo(userId, itemId)
                    .filter { it.type == type && it.id !in exclude && (within == null || within(it.id)) }
                    .map { it.id }
            return byIds(userId, ids, if (type == BaseItemKind.SERIES) ShowFields else SlimItemFields).filter { !it.played }
        }

        /** Titles this person loves, in a new order every time, with their names */
        private suspend fun lovedOf(
            userId: UUID,
            type: BaseItemKind,
            within: ((UUID) -> Boolean)?,
        ): List<Pair<UUID, String>> {
            val favourites =
                safe {
                    api.itemsApi
                        .getItems(
                            GetItemsRequest(
                                enableTotalRecordCount = false,
                                userId = userId,
                                includeItemTypes = listOf(type),
                                recursive = true,
                                isFavorite = true,
                                sortBy = listOf(ItemSortBy.RANDOM),
                                enableImages = false,
                                enableUserData = true,
                                limit = 40,
                            ),
                        ).content.items
                }
            lovedTitles.load()
            val marked =
                byIds(
                    userId,
                    LovedTitles.ids.value
                        .mapNotNull { it.toUUIDOrNull() }
                        .takeLast(LOVED_ASKED),
                )
            return (favourites.filter { it.userData?.likes == true } + marked.map { it.data })
                .filter { it.type == type && (within == null || within(it.id)) }
                .distinctBy { it.id }
                .mapNotNull { dto -> dto.name?.let { dto.id to it } }
                .shuffled()
                .take(BECAUSE_TRIES)
        }

        /** The last titles of this kind watched, the latest first, with their names */
        private suspend fun watchedLately(
            userId: UUID,
            type: BaseItemKind,
            exclude: Set<UUID>,
            within: ((UUID) -> Boolean)?,
        ): List<Pair<UUID, String>> {
            val watchType = if (type == BaseItemKind.SERIES) BaseItemKind.EPISODE else BaseItemKind.MOVIE
            val played =
                safe {
                    api.itemsApi
                        .getItems(
                            GetItemsRequest(
                                enableTotalRecordCount = false,
                                userId = userId,
                                includeItemTypes = listOf(watchType),
                                recursive = true,
                                isPlayed = true,
                                sortBy = listOf(ItemSortBy.DATE_PLAYED),
                                sortOrder = listOf(SortOrder.DESCENDING),
                                enableImages = false,
                                limit = 30,
                            ),
                        ).content.items
                }
            return played
                .mapNotNull { dto ->
                    if (watchType == BaseItemKind.EPISODE) {
                        dto.seriesId?.let { id -> dto.seriesName?.let { id to it } }
                    } else {
                        dto.name?.let { dto.id to it }
                    }
                }.distinctBy { it.first }
                .filter { it.first !in exclude && (within == null || within(it.first)) }
                .take(BECAUSE_TRIES)
        }

        /**
         * Picked for tonight on Home (Ben 2026-12-28): one row in place of a row for each title you watched. The best
         * matches of the last movies and shows you watched, and of something you love, take turns ([Picks.mix]).
         * Good for tonight on Movies and Start something new on Shows and Anime are the same with only their own titles
         * ([kinds], [within]).
         */
        suspend fun picked(
            userId: UUID,
            exclude: Set<UUID>,
            kinds: List<BaseItemKind> = listOf(BaseItemKind.MOVIE, BaseItemKind.SERIES),
            within: ((UUID) -> Boolean)? = null,
        ): List<Pick> =
            coroutineScope {
                val watched =
                    kinds
                        .map { type ->
                            async { watchedLately(userId, type, exclude, within).map { type to it } }
                        }.map { it.await() }
                val loved = kinds.map { type -> async { lovedOf(userId, type, within).take(1).map { type to it } } }.map { it.await() }

                fun like(
                    from: List<Pair<BaseItemKind, Pair<UUID, String>>>,
                    words: String,
                ) = from.map { (type, title) ->
                    async {
                        unfinishedLike(
                            userId,
                            title.first,
                            type,
                            exclude,
                            within,
                        ).filter { !it.started }.map { Pick(it, "$words ${title.second}") }
                    }
                }
                // (the latest movie, the latest show, the movie before it...)
                val turns = (0 until PICK_FROM).flatMap { i -> watched.mapNotNull { it.getOrNull(i) } }
                val lists = like(turns, "Because you watched") + like(loved.flatten(), "Because you loved")
                Picks.mix(lists.map { it.await() }, (watched.flatten() + loved.flatten()).mapTo(HashSet()) { it.second.first })
            }

        /**
         * The show finished in the last week, and the closest one to it, for its place in Keep watching (Ben 2026-12-28).
         * It is only ever that one: started, seen or not for you, and the place is gone.
         */
        suspend fun afterShow(
            userId: UUID,
            lastWatched: Map<UUID, LocalDateTime>,
            dislikes: Set<UUID>,
        ): AfterShow? {
            val since = LocalDateTime.now().minusDays(AFTER_DAYS)
            val lately = lastWatched.filterValues { it.isAfter(since) }.entries.sortedByDescending { it.value }
            val shows = byIds(userId, lately.take(AFTER_LOOK).map { it.key })
            val done = shows.firstOrNull { it.played } ?: return null
            val pick = similarTo(userId, done.id).firstOrNull { it.type == BaseItemKind.SERIES } ?: return null
            val now = byIds(userId, listOf(pick.id)).firstOrNull() ?: return null
            if (now.started || now.id in dislikes || now.id in lastWatched) return null
            return AfterShow(done.name.orEmpty(), lastWatched.getValue(done.id), now)
        }

        /** Glowfin "Continue watching" for shows: only episodes you're partway through, one per show */
        suspend fun continueEpisodes(userId: UUID): List<BaseItem> =
            safe {
                api.itemsApi
                    .getResumeItems(
                        GetResumeItemsRequest(
                            imageTypeLimit = 1,
                            userId = userId,
                            fields = SlimItemFields,
                            limit = ROW,
                            mediaTypes = listOf(MediaType.VIDEO),
                            includeItemTypes = listOf(BaseItemKind.EPISODE),
                            enableTotalRecordCount = false,
                        ),
                    ).content.items
                    .let { NextEpisode.keepResume(api, it, userId) }
                    .map { BaseItem(it, true) }
                    .distinctBy { it.data.seriesId ?: it.id }
            }

        /**
         * Light Trails (Ben 2026-12-23), Home > What fits tonight: the best movies you haven't seen, and shows you haven't
         * started (their first episode counts), from every library
         */
        suspend fun unseenForTonight(userId: UUID): List<BaseItem> =
            coroutineScope {
                fun best(
                    type: BaseItemKind,
                    limit: Int,
                ) = async {
                    items(
                        GetItemsRequest(
                            imageTypeLimit = 1,
                            userId = userId,
                            includeItemTypes = listOf(type),
                            recursive = true,
                            isPlayed = false,
                            imageTypes = listOf(ImageType.PRIMARY),
                            sortBy = listOf(ItemSortBy.COMMUNITY_RATING),
                            sortOrder = listOf(SortOrder.DESCENDING),
                            fields = if (type == BaseItemKind.SERIES) STARTED_FIELDS else SlimItemFields,
                            enableUserData = true,
                            limit = limit,
                        ),
                    )
                }
                val movies = best(BaseItemKind.MOVIE, TONIGHT_MOVIES)
                val shows = best(BaseItemKind.SERIES, TONIGHT_SHOWS)
                movies.await() + shows.await().filter { !it.started }
            }

        /** Glowfin "Next up": the next episode of each show you're watching (not ones you're partway through) */
        suspend fun nextUp(userId: UUID): List<BaseItem> =
            safe {
                api.tvShowsApi
                    .getNextUp(
                        GetNextUpRequest(
                            imageTypeLimit = 1,
                            userId = userId,
                            fields = SlimItemFields,
                            // (more than a row: a show with a brand new episode may stand far down Jellyfin's own order)
                            limit = NEXT_UP,
                            enableResumable = false,
                            enableUserData = true,
                            enableRewatching = true,
                            nextUpDateCutoff = LocalDateTime.now().minusDays(NEXT_UP_DAYS),
                            enableTotalRecordCount = false,
                        ),
                    ).content.items
                    .let { NextEpisode.fixNextUp(api, it, userId, SlimItemFields) }
                    .map { BaseItem(it, true) }
                    .distinctBy { it.data.seriesId ?: it.id }
            }

        /** When each show was watched last, for [WatchingOrder] */
        suspend fun lastWatched(userId: UUID): Map<UUID, LocalDateTime> = NextEpisode.lastWatched(api, userId)

        /** Up next on Shows: the next episodes, last watched first, and a brand new one in front ([WatchingOrder]) */
        suspend fun nextUpInOrder(userId: UUID): List<BaseItem> =
            coroutineScope {
                val last = async { lastWatched(userId) }
                WatchingOrder.sort(emptyList(), nextUp(userId), last.await(), LocalDate.now())
            }

        /** Movies and episodes part of the way through and the next episodes, in one order ([WatchingOrder]) */
        suspend fun watching(userId: UUID): List<BaseItem> =
            coroutineScope {
                val movies = async { resumeMovies(userId) }
                val episodes = async { continueEpisodes(userId) }
                val next = async { nextUp(userId) }
                val last = async { lastWatched(userId) }
                WatchingOrder.sort(movies.await() + episodes.await(), next.await(), last.await(), LocalDate.now())
            }

        /**
         * Ben 2026-11-24 "Just released": movies and shows on Glowfin that came out this year, newest first, with the
         * day each came out. A show counts only when it is brand new: the day season 1 episode 1 aired.
         */
        suspend fun justReleased(
            userId: UUID,
            movieLibs: List<UUID>,
            showLibs: List<UUID>,
            limit: Int = ASK,
        ): List<Pair<BaseItem, LocalDate>> =
            coroutineScope {
                val today = LocalDate.now()
                val from = today.withDayOfYear(1).atStartOfDay()
                val until = today.atTime(23, 59, 59)
                val movies =
                    async {
                        fromLibraries(movieLibs) { parentId ->
                            GetItemsRequest(
                                imageTypeLimit = 1,
                                userId = userId,
                                parentId = parentId,
                                includeItemTypes = listOf(BaseItemKind.MOVIE),
                                recursive = true,
                                minPremiereDate = from,
                                maxPremiereDate = until,
                                sortBy = listOf(ItemSortBy.PREMIERE_DATE),
                                sortOrder = listOf(SortOrder.DESCENDING),
                                fields = SlimItemFields,
                                enableUserData = true,
                                limit = limit,
                            )
                        }.mapNotNull { m -> m.data.premiereDate?.let { m to it.toLocalDate() } }
                    }
                val shows =
                    async {
                        // Ben 2026-11-24: only brand new shows count, on the day season 1 episode 1 aired (not new
                        // seasons or weekly episodes). Jellyfin dates each season by its first episode.
                        // Speed check 2026-11-24: the seasons are only needed for their show and date, so Jellyfin
                        // isn't asked to work out watched counts and pictures for 300 seasons (that took seconds on
                        // every Home, Shows and Anime visit). The list is kept for 10 minutes.
                        val cacheKey = "$userId/${showLibs.joinToString(",")}"
                        val kept =
                            newSeasonsCache[cacheKey]?.takeIf { System.currentTimeMillis() - it.first < JUST_RELEASED_CACHE_MS }
                        val seasons =
                            kept?.second ?: fromLibraries(showLibs) { parentId ->
                                GetItemsRequest(
                                    userId = userId,
                                    parentId = parentId,
                                    includeItemTypes = listOf(BaseItemKind.SEASON),
                                    recursive = true,
                                    minPremiereDate = from,
                                    maxPremiereDate = until,
                                    sortBy = listOf(ItemSortBy.PREMIERE_DATE),
                                    sortOrder = listOf(SortOrder.DESCENDING),
                                    enableUserData = false,
                                    enableImages = false,
                                    enableTotalRecordCount = false,
                                    limit = JUST_RELEASED_EPISODES,
                                )
                            }
                        if (kept == null && seasons.isNotEmpty()) {
                            newSeasonsCache[cacheKey] = System.currentTimeMillis() to seasons
                        }
                        val newest =
                            seasons
                                .filter { s -> s.data.indexNumber == 1 && s.data.locationType != LocationType.VIRTUAL }
                                .mapNotNull { e -> e.data.seriesId?.let { id -> e.data.premiereDate?.let { id to it.toLocalDate() } } }
                                .sortedByDescending { it.second }
                                .distinctBy { it.first }
                                .take(limit)
                        if (newest.isEmpty()) return@async emptyList<Pair<BaseItem, LocalDate>>()
                        val byId =
                            items(
                                GetItemsRequest(
                                    imageTypeLimit = 1,
                                    userId = userId,
                                    ids = newest.map { it.first },
                                    fields = SlimItemFields,
                                    enableUserData = true,
                                ),
                            ).associateBy { it.id }
                        newest.mapNotNull { (id, day) -> byId[id]?.let { it to day } }
                    }
                (movies.await() + shows.await())
                    .distinctBy { it.first.id }
                    .sortedByDescending { it.second }
                    .take(limit)
            }

        /**
         * Glowfin "Top rated you haven't seen". Better rows (Ben 2026-12-26): it used to be the same twenty best scores
         * every day. Now it is twenty of the best [BEST] you haven't started, another mix each day and the same all day.
         */
        suspend fun topRatedUnseen(
            userId: UUID,
            parentIds: List<UUID>,
            type: BaseItemKind,
            exclude: Set<UUID> = emptySet(),
        ): List<BaseItem> {
            val best = bestIds(userId, parentIds, type).filter { it !in exclude }
            val day = LocalDate.now().toEpochDay()
            val some = best.sortedBy { mixOf(it, day) }.take(ROW * 2)
            return notStarted(byIds(userId, some, STARTED_FIELDS))
        }

        /** Top rated's See all: the best [BEST] you haven't started, best first */
        suspend fun topRatedAll(
            userId: UUID,
            parentIds: List<UUID>,
            type: BaseItemKind,
        ): List<BaseItem> = byIds(userId, bestIds(userId, parentIds, type), STARTED_FIELDS).filter { !it.started }

        /** The best [BEST] you haven't finished, only their ids: pictures and how far you are are asked for the ones shown */
        private suspend fun bestIds(
            userId: UUID,
            parentIds: List<UUID>,
            type: BaseItemKind,
        ): List<UUID> =
            fromLibraries(parentIds) { parentId ->
                GetItemsRequest(
                    userId = userId,
                    parentId = parentId,
                    includeItemTypes = listOf(type),
                    recursive = true,
                    isPlayed = false,
                    imageTypes = listOf(ImageType.PRIMARY),
                    sortBy = listOf(ItemSortBy.COMMUNITY_RATING),
                    sortOrder = listOf(SortOrder.DESCENDING),
                    enableImages = false,
                    enableUserData = false,
                    limit = BEST,
                )
            }.sortedByDescending { it.data.communityRating ?: 0f }
                .take(BEST)
                .map { it.id }

        /** The ones you haven't started; too few to be worth a row is no row at all */
        private fun notStarted(items: List<BaseItem>): List<BaseItem> =
            items
                .filter { !it.started }
                .takeIf { it.size >= ROW_LEAST }
                .orEmpty()

        /**
         * Glowfin "Airing this season". Better rows (Ben 2026-12-26): only anime MyAnimeList says is airing now (Tower
         * keeps that list), the next episode soonest first. Sonarr or Harbor only adds the day: a show whose day isn't
         * known stands after the others. While Tower has no list yet, it's what Jellyfin calls "Continuing", as before.
         */
        suspend fun airing(
            userId: UUID,
            parentIds: List<UUID>,
        ): List<AiringShow> {
            val animeIds = idsIn(userId, parentIds, BaseItemKind.SERIES)
            if (animeIds.isEmpty()) return emptyList()
            val list =
                try {
                    tower.getJsonKept("/api/home/airing").optJSONArray("shows")
                } catch (ex: kotlinx.coroutines.CancellationException) {
                    throw ex
                } catch (ex: Exception) {
                    Timber.i("Tower doesn't know what is airing: %s", ex.message)
                    null
                }
            val airing =
                (0 until (list?.length() ?: 0)).mapNotNull { i ->
                    list?.optJSONObject(i)?.let { o ->
                        o
                            .optString("id")
                            .toUUIDOrNull()
                            ?.takeIf { it in animeIds }
                            ?.let { it to o }
                    }
                }
            if (airing.isEmpty()) return continuing(userId, parentIds).map { AiringShow(it, null) }
            val today = LocalDate.now()
            val found = byIds(userId, airing.map { it.first }, ShowFields).associateBy { it.id }
            return airing.mapNotNull { (id, o) ->
                found[id]?.let { show ->
                    val day = if (o.optLong("at") > 0) dayAt(o.optLong("at")) else null
                    val next =
                        if (day == null || day.isBefore(today)) null else SoonShow(show, o.optInt("season"), o.optInt("episode"), day)
                    AiringShow(show, next)
                }
            }
        }

        /**
         * Anime > This week: the anime MyAnimeList says came to its end this season (Tower keeps that list), the ones you
         * haven't seen all of, the one that ended last first.
         */
        suspend fun justFinished(
            userId: UUID,
            parentIds: List<UUID>,
        ): List<BaseItem> {
            val animeIds = idsIn(userId, parentIds, BaseItemKind.SERIES)
            if (animeIds.isEmpty()) return emptyList()
            val done =
                try {
                    tower.getJsonKept("/api/home/airing").optJSONArray("done")
                } catch (ex: kotlinx.coroutines.CancellationException) {
                    throw ex
                } catch (ex: Exception) {
                    Timber.i("Tower doesn't know what finished: %s", ex.message)
                    null
                }
            val ids = (0 until (done?.length() ?: 0)).mapNotNull { done?.optString(it)?.toUUIDOrNull() }.filter { it in animeIds }
            return byIds(userId, ids, ShowFields).filter { !it.played }
        }

        private fun dayAt(seconds: Long): LocalDate =
            java.time.Instant
                .ofEpochSecond(seconds)
                .atZone(java.time.ZoneId.systemDefault())
                .toLocalDate()

        /** The anime Jellyfin calls "Continuing" (also shows waiting for their next season), newest episodes first */
        private suspend fun continuing(
            userId: UUID,
            parentIds: List<UUID>,
        ): List<BaseItem> =
            fromLibraries(parentIds) { parentId ->
                GetItemsRequest(
                    imageTypeLimit = 1,
                    userId = userId,
                    parentId = parentId,
                    includeItemTypes = listOf(BaseItemKind.SERIES),
                    recursive = true,
                    seriesStatus = listOf(org.jellyfin.sdk.model.api.SeriesStatus.CONTINUING),
                    imageTypes = listOf(ImageType.PRIMARY),
                    sortBy = listOf(ItemSortBy.DATE_LAST_CONTENT_ADDED),
                    sortOrder = listOf(SortOrder.DESCENDING),
                    fields = SlimItemFields,
                    enableUserData = true,
                    limit = AIRING,
                )
            }.sortedByDescending { it.data.dateLastMediaAdded }
                .take(AIRING)

        /** Glowfin "Hidden gem anime": well scored, unwatched, picked at random */
        suspend fun hiddenGems(
            userId: UUID,
            parentIds: List<UUID>,
            type: BaseItemKind,
            /** See all: every one of them, best first */
            all: Boolean = false,
        ): List<BaseItem> =
            fromLibraries(parentIds) { parentId ->
                GetItemsRequest(
                    imageTypeLimit = 1,
                    userId = userId,
                    parentId = parentId,
                    includeItemTypes = listOf(type),
                    recursive = true,
                    isPlayed = false,
                    minCommunityRating = GEM_MIN_SCORE,
                    imageTypes = listOf(ImageType.PRIMARY),
                    sortBy = listOf(if (all) ItemSortBy.COMMUNITY_RATING else ItemSortBy.RANDOM),
                    sortOrder = listOf(SortOrder.DESCENDING),
                    fields = STARTED_FIELDS,
                    enableUserData = true,
                    limit = if (all) BEST * 2 else ROW * 2,
                )
            }.shuffledIf(!all)
                .let { notStarted(it) }

        /** Glowfin Home "Watch it again": favourites you've finished, picked at random */
        suspend fun watchAgain(
            userId: UUID,
            limit: Int = ASK,
        ): List<BaseItem> =
            items(
                GetItemsRequest(
                    imageTypeLimit = 1,
                    userId = userId,
                    includeItemTypes = listOf(BaseItemKind.MOVIE, BaseItemKind.SERIES),
                    recursive = true,
                    isPlayed = true,
                    minCommunityRating = AGAIN_MIN_SCORE,
                    imageTypes = listOf(ImageType.PRIMARY),
                    sortBy = listOf(ItemSortBy.RANDOM),
                    fields = SlimItemFields,
                    enableUserData = true,
                    limit = limit,
                ),
            )

        /**
         * Glowfin "Trending, not on Glowfin": what's trending (from Requests) that isn't here yet. [type] picks
         * movies or shows (null = both); anime is left out (the Anime page has its own, [trendingAnimeMissing]).
         */
        suspend fun trendingMissing(type: SeerrItemType?): List<DiscoverItem> =
            safe {
                if (!seerrService.active.first()) return@safe emptyList()
                trending()
                    .filter { (type == null || it.type == type) && it.jellyfinItemId == null && !it.isAnime }
                    // Glowfin: Seerr can know a title is here even without a Jellyfin id, and an "ON GLOWFIN"
                    // card doesn't belong in a row called "not on Glowfin"
                    .filter { it.availability != SeerrAvailability.AVAILABLE }
                    .filter { it.type == SeerrItemType.MOVIE || it.type == SeerrItemType.TV }
                    .take(ROW)
            }

        /**
         * Glowfin "Trending, not on Glowfin" for the Anime page: popular anime shows and anime movies that aren't
         * here yet (TMDB's Animation genre with its "anime" tag), two shows then one movie so both show up early.
         * Anything anime on Seerr's trending list goes first.
         */
        suspend fun trendingAnimeMissing(): List<DiscoverItem> =
            safe {
                if (!seerrService.active.first()) return@safe emptyList()
                val missing = { d: DiscoverItem ->
                    d.jellyfinItemId == null && d.posterUrl != null && d.availability != SeerrAvailability.AVAILABLE
                }
                coroutineScope {
                    val hot = async { trending().filter { it.isAnime } }
                    val shows =
                        async {
                            (1..2).flatMap { page ->
                                safe {
                                    seerrService.api.searchApi
                                        .discoverTvGet(
                                            page = page,
                                            genre = ANIMATION_GENRE,
                                            keywords = ANIME_KEYWORD,
                                            sortBy = "popularity.desc",
                                        ).results
                                        ?.map { seerrService.createDiscoverItem(it) }
                                        .orEmpty()
                                }
                            }
                        }
                    val films =
                        async {
                            safe {
                                seerrService.api.searchApi
                                    .discoverMoviesGet(
                                        page = 1,
                                        genre = ANIMATION_GENRE,
                                        keywords = ANIME_KEYWORD,
                                        sortBy = "popularity.desc",
                                    ).results
                                    ?.map { seerrService.createDiscoverItem(it) }
                                    .orEmpty()
                            }
                        }
                    val s = shows.await().filter(missing)
                    val m = films.await().filter(missing)
                    val mixed =
                        buildList {
                            var i = 0
                            var j = 0
                            while (i < s.size || j < m.size) {
                                repeat(2) { if (i < s.size) add(s[i++]) }
                                if (j < m.size) add(m[j++])
                            }
                        }
                    (hot.await().filter(missing) + mixed)
                        .filter { it.type == SeerrItemType.MOVIE || it.type == SeerrItemType.TV }
                        .distinctBy { it.type to it.id }
                        .take(ROW)
                }
            }

        /** A row from one library (Anime, Stand-up): unwatched first, best rated */
        suspend fun fromLibrary(
            userId: UUID,
            parentIds: List<UUID>,
            type: BaseItemKind,
            sortBy: ItemSortBy = ItemSortBy.RANDOM,
            limit: Int = ROW,
        ): List<BaseItem> =
            fromLibraries(parentIds) { parentId ->
                GetItemsRequest(
                    imageTypeLimit = 1,
                    userId = userId,
                    parentId = parentId,
                    includeItemTypes = listOf(type),
                    recursive = true,
                    isPlayed = if (sortBy == ItemSortBy.RANDOM) false else null,
                    imageTypes = listOf(ImageType.PRIMARY),
                    sortBy = listOf(sortBy),
                    sortOrder = listOf(SortOrder.DESCENDING),
                    fields = SlimItemFields,
                    enableUserData = true,
                    limit = limit,
                )
            }.shuffledIf(sortBy == ItemSortBy.RANDOM)
                .take(limit)

        /** Unwatched titles in one genre, in a random order ("More of this" genres from setup) */
        suspend fun inGenre(
            userId: UUID,
            type: BaseItemKind,
            genre: String,
        ): List<BaseItem> =
            items(
                GetItemsRequest(
                    imageTypeLimit = 1,
                    userId = userId,
                    includeItemTypes = listOf(type),
                    recursive = true,
                    genres = listOf(genre),
                    isPlayed = false,
                    imageTypes = listOf(ImageType.PRIMARY),
                    sortBy = listOf(ItemSortBy.RANDOM),
                    fields = SlimItemFields,
                    enableUserData = true,
                    limit = ROW,
                ),
            )

        /** Calm M8 (Ben 2026-12-02): every tag used in these libraries, A to Z (Anime's Genres and tags) */
        suspend fun tags(
            userId: UUID,
            parentIds: List<UUID>,
        ): List<String> =
            safe {
                parentIds
                    .flatMap { parentId ->
                        api.filterApi
                            .getQueryFiltersLegacy(
                                userId = userId,
                                parentId = parentId,
                                includeItemTypes = listOf(BaseItemKind.SERIES, BaseItemKind.MOVIE),
                            ).content.tags
                            .orEmpty()
                    }.map { it.trim() }
                    .filter { it.isNotEmpty() }
                    .distinctBy { it.lowercase() }
                    .sortedBy { it.lowercase() }
            }

        /** Calm M8: the shows and movies in these libraries with one tag, A to Z */
        suspend fun withTag(
            userId: UUID,
            parentIds: List<UUID>,
            tag: String,
        ): List<BaseItem> =
            fromLibraries(parentIds) { parentId ->
                GetItemsRequest(
                    imageTypeLimit = 1,
                    userId = userId,
                    parentId = parentId,
                    includeItemTypes = listOf(BaseItemKind.SERIES, BaseItemKind.MOVIE),
                    recursive = true,
                    tags = listOf(tag),
                    sortBy = listOf(ItemSortBy.SORT_NAME),
                    sortOrder = listOf(SortOrder.ASCENDING),
                    fields = SlimItemFields,
                    enableUserData = true,
                    limit = EVERYTHING_LIMIT,
                )
            }.distinctBy { it.id }
                .sortedBy { it.sortName.ifBlank { it.name.orEmpty() }.lowercase() }

        /** One episode of every show, for how long its episodes are: the second, since a first one is often double */
        suspend fun secondEpisodes(
            userId: UUID,
            parentIds: List<UUID>,
        ): List<BaseItem> =
            fromLibraries(parentIds) { parentId ->
                GetItemsRequest(
                    userId = userId,
                    parentId = parentId,
                    includeItemTypes = listOf(BaseItemKind.EPISODE),
                    recursive = true,
                    parentIndexNumber = 1,
                    indexNumber = 2,
                    enableImages = false,
                    enableUserData = false,
                    enableTotalRecordCount = false,
                    limit = EVERYTHING_LIMIT,
                )
            }

        /** Easier to use 24 (Ben 2026-12-26): every movie or show with this genre, or from this studio or network */
        suspend fun allLike(
            userId: UUID,
            type: BaseItemKind,
            genre: String? = null,
            studio: String? = null,
        ): List<BaseItem> =
            items(
                GetItemsRequest(
                    imageTypeLimit = 1,
                    userId = userId,
                    includeItemTypes = listOf(type),
                    recursive = true,
                    genres = genre?.let { listOf(it) },
                    studios = studio?.let { listOf(it) },
                    sortBy = listOf(ItemSortBy.COMMUNITY_RATING, ItemSortBy.SORT_NAME),
                    sortOrder = listOf(SortOrder.DESCENDING, SortOrder.ASCENDING),
                    fields = listOf(ItemFields.SORT_NAME, ItemFields.DATE_CREATED, ItemFields.DATE_LAST_MEDIA_ADDED, ItemFields.GENRES),
                    enableUserData = true,
                    limit = EVERYTHING_LIMIT,
                ),
            ).distinctBy { it.id }

        /** Every title in these libraries for the All movies / All shows grid (no stories, to stay light) */
        suspend fun everything(
            userId: UUID,
            parentIds: List<UUID>,
            type: BaseItemKind,
            // Speed batch 4 (D2): the first screenful can be asked on its own so the grid draws before the whole list
            limit: Int = EVERYTHING_LIMIT,
        ): List<BaseItem> =
            fromLibraries(parentIds) { parentId ->
                GetItemsRequest(
                    imageTypeLimit = 1,
                    userId = userId,
                    parentId = parentId,
                    includeItemTypes = listOf(type),
                    recursive = true,
                    sortBy = listOf(ItemSortBy.DATE_CREATED),
                    sortOrder = listOf(SortOrder.DESCENDING),
                    // Shows also ask for their episode count, which lets the server say how much of each was watched
                    fields =
                        listOf(ItemFields.SORT_NAME, ItemFields.DATE_CREATED, ItemFields.DATE_LAST_MEDIA_ADDED, ItemFields.GENRES) +
                            if (type == BaseItemKind.SERIES) listOf(ItemFields.RECURSIVE_ITEM_COUNT) else emptyList(),
                    enableUserData = true,
                    limit = limit,
                )
            }

        /**
         * Every movie box set this person can see (Harry Potter Collection and so on), wherever Jellyfin keeps it.
         * Box sets live in Jellyfin's own Collections folder, not inside the Movies library, so this asks for all of them.
         */
        suspend fun boxSets(userId: UUID): List<BaseItem> =
            items(
                GetItemsRequest(
                    imageTypeLimit = 1,
                    userId = userId,
                    includeItemTypes = listOf(BaseItemKind.BOX_SET),
                    recursive = true,
                    sortBy = listOf(ItemSortBy.SORT_NAME),
                    sortOrder = listOf(SortOrder.ASCENDING),
                    fields = listOf(ItemFields.SORT_NAME, ItemFields.DATE_CREATED, ItemFields.CHILD_COUNT),
                    enableUserData = true,
                    limit = EVERYTHING_LIMIT,
                ),
            ).distinctBy { it.id }

        /** The movies of one set in the order they came out, which is the order Glowfin plays them in */
        suspend fun inSet(
            userId: UUID,
            setId: UUID,
        ): List<BaseItem> =
            items(
                GetItemsRequest(
                    enableTotalRecordCount = false,
                    imageTypeLimit = 1,
                    userId = userId,
                    parentId = setId,
                    sortBy = listOf(ItemSortBy.PREMIERE_DATE, ItemSortBy.PRODUCTION_YEAR, ItemSortBy.SORT_NAME),
                    sortOrder = listOf(SortOrder.ASCENDING),
                    enableUserData = true,
                ),
            )

        /** Every id in these libraries (used to tell anime apart), remembered for an hour */
        suspend fun idsIn(
            userId: UUID,
            parentIds: List<UUID>,
            type: BaseItemKind,
        ): Set<UUID> {
            if (parentIds.isEmpty()) return emptySet()
            val key = "$userId-$type-${parentIds.sorted().joinToString()}"
            idCache[key]?.let { (at, ids) -> if (System.currentTimeMillis() - at < ID_CACHE_MS) return ids }
            val ids =
                parentIds
                    .flatMap { parentId ->
                        safe {
                            api.itemsApi
                                .getItems(
                                    GetItemsRequest(
                                        enableTotalRecordCount = false,
                                        userId = userId,
                                        parentId = parentId,
                                        includeItemTypes = listOf(type),
                                        recursive = true,
                                        enableImages = false,
                                        enableUserData = false,
                                    ),
                                ).content.items
                                .map { it.id }
                        }
                    }.toSet()
            idCache[key] = System.currentTimeMillis() to ids
            return ids
        }

        private val idCache = java.util.concurrent.ConcurrentHashMap<String, Pair<Long, Set<UUID>>>()

        private suspend fun fromLibraries(
            parentIds: List<UUID>,
            request: (UUID) -> GetItemsRequest,
        ): List<BaseItem> =
            if (parentIds.isEmpty()) {
                emptyList()
            } else {
                coroutineScope {
                    parentIds
                        .map { id -> async { items(request(id)) } }
                        .awaitAll()
                        .flatten()
                        .distinctBy { it.id }
                }
            }

        /** Idea Box 25: titles Ben put on the Kids home ("Picked for you"). Kids only gets back the ones it may see. */
        suspend fun kidsPicks(userId: UUID): List<BaseItem> =
            items(
                GetItemsRequest(
                    imageTypeLimit = 1,
                    userId = userId,
                    tags = listOf(KidsMode.PICK_TAG),
                    includeItemTypes = listOf(BaseItemKind.MOVIE, BaseItemKind.SERIES),
                    recursive = true,
                    sortBy = listOf(ItemSortBy.SORT_NAME),
                    fields = SlimItemFields,
                    enableUserData = true,
                    limit = 30,
                ),
            )

        /**
         * Kids rows (Ben 2026-12-26): every movie and show Kids may see, with only what sorts them into rows. Pictures
         * are asked for the covers a row really shows. Kept for a few minutes: Home, Movies and Shows all use it.
         */
        private suspend fun kidsTitles(userId: UUID): List<KidsTitle> =
            kidsLock.withLock {
                kidsKept?.let { (id, at, list) ->
                    if (id == userId && System.currentTimeMillis() - at < KEEP_MS) return@withLock list
                }
                val list =
                    items(
                        GetItemsRequest(
                            userId = userId,
                            includeItemTypes = listOf(BaseItemKind.MOVIE, BaseItemKind.SERIES),
                            recursive = true,
                            imageTypes = listOf(ImageType.PRIMARY),
                            fields = listOf(ItemFields.CUSTOM_RATING, ItemFields.GENRES, ItemFields.TAGS, ItemFields.PROVIDER_IDS),
                            enableImages = false,
                            enableUserData = false,
                            limit = EVERYTHING_LIMIT,
                        ),
                    ).map {
                        KidsTitle(
                            id = it.id,
                            name = it.name.orEmpty(),
                            show = it.type == BaseItemKind.SERIES,
                            rating = it.data.customRating?.takeIf { r -> r.isNotBlank() } ?: it.data.officialRating,
                            score = it.data.communityRating ?: 0f,
                            genres = it.data.genres.orEmpty(),
                            tags = it.data.tags.orEmpty(),
                            set = it.data.providerIds?.get("TmdbCollection"),
                        )
                    }
                if (list.isNotEmpty() && KidsMode.isActive) kidsKept = Triple(userId, System.currentTimeMillis(), list)
                list
            }

        private val kidsLock = Mutex()
        private var kidsKept: Triple<UUID, Long, List<KidsTitle>>? = null

        /** Which titles each Kids row holds, the whole of it. [type] = only movies or only shows (null = both, for Home) */
        private suspend fun kidsPicked(
            userId: UUID,
            keys: Collection<String>,
            type: BaseItemKind?,
            anime: Set<UUID>,
            exclude: Set<UUID>,
        ): Map<String, List<UUID>> {
            // (Home's age rows have anime too; Movies and Shows leave it out, as in their other rows)
            val titles =
                kidsTitles(userId).filter {
                    it.id !in exclude && (type == null || (it.show == (type == BaseItemKind.SERIES) && it.id !in anime))
                }
            val trending =
                if (KidsRows.CARTOONS in keys || KidsRows.TOP in keys) {
                    safe { if (seerrService.active.first()) trending().mapNotNull { it.jellyfinItemId } else emptyList() }
                } else {
                    emptyList()
                }
            return keys.associateWith {
                if (it == KidsRows.SETS) kidsSets(userId, titles) else KidsRows.pick(it, titles, trending, anime)
            }
        }

        /** The movie sets Kids has at least two movies of, another mix each day */
        private suspend fun kidsSets(
            userId: UUID,
            titles: List<KidsTitle>,
        ): List<UUID> {
            val wanted = KidsRows.sets(titles)
            if (wanted.isEmpty()) return emptyList()
            val day = LocalDate.now().toEpochDay()
            return items(
                GetItemsRequest(
                    userId = userId,
                    includeItemTypes = listOf(BaseItemKind.BOX_SET),
                    recursive = true,
                    imageTypes = listOf(ImageType.PRIMARY),
                    fields = listOf(ItemFields.CUSTOM_RATING, ItemFields.PROVIDER_IDS),
                    enableImages = false,
                    enableUserData = false,
                    limit = EVERYTHING_LIMIT,
                ),
            ).filter { set -> set.data.providerIds?.let { it["Tmdb"] ?: it["TmdbCollection"] } in wanted }
                .map { it.id }
                .distinct()
                .sortedBy { mixOf(it, day) }
        }

        /** The Kids rows of a page, ready to show; a row with too few titles isn't one */
        suspend fun kidsRows(
            userId: UUID,
            type: BaseItemKind?,
            anime: Set<UUID>,
            exclude: Set<UUID>,
        ): List<DoorRowData> {
            val keys = KidsRows.NAMES.keys.filter { it != KidsRows.SETS || type != BaseItemKind.SERIES }
            val picked = kidsPicked(userId, keys, type, anime, exclude).filterValues { it.size >= ROW_LEAST }
            // Every cover of every row in one go (a title can be in two rows)
            val found = byIds(userId, picked.values.flatMap { it.take(ASK) }.distinct()).associateBy { it.id }
            return picked
                .map { (key, ids) ->
                    DoorRowData(
                        key = key,
                        title = KidsRows.NAMES.getValue(key),
                        items = ids.take(ASK).mapNotNull { found[it] },
                    ).cut()
                }.filter { it.items.isNotEmpty() }
        }

        /** A Kids row's See all */
        suspend fun kidsRowAll(
            userId: UUID,
            key: String,
            type: BaseItemKind?,
            anime: Set<UUID>,
            exclude: Set<UUID>,
        ): List<BaseItem> = byIds(userId, kidsPicked(userId, listOf(key), type, anime, exclude)[key].orEmpty())

        /** Kids' Watch it again (Ben 2026-12-26): what was already finished, the last one first, whatever its score */
        suspend fun kidsWatchAgain(
            userId: UUID,
            type: BaseItemKind?,
            anime: Set<UUID>,
            exclude: Set<UUID>,
            limit: Int = ASK,
        ): List<BaseItem> =
            items(
                GetItemsRequest(
                    imageTypeLimit = 1,
                    userId = userId,
                    includeItemTypes = type?.let { listOf(it) } ?: listOf(BaseItemKind.MOVIE, BaseItemKind.SERIES),
                    recursive = true,
                    isPlayed = true,
                    imageTypes = listOf(ImageType.PRIMARY),
                    sortBy = listOf(ItemSortBy.DATE_PLAYED),
                    sortOrder = listOf(SortOrder.DESCENDING),
                    fields = SlimItemFields,
                    enableUserData = true,
                    limit = limit,
                ),
            ).filter { it.id !in exclude && (type == null || it.id !in anime) }
                // (one started again is in Keep watching)
                .filter { (it.data.userData?.playbackPositionTicks ?: 0L) == 0L }

        /**
         * Ben 2026-12-02: every movie on Tower that fits [holiday] (see [Holiday]). Only movies (Ben 2026-12-26), never
         * a show or a show's holiday episode. Fitting titles come first in a mix that stays the same all day (so
         * posters don't swap under you), unwatched ones first, then genre picks for Halloween and Valentine's.
         * Kept for a few hours per profile, since it's the same all day and asks Tower a handful of questions.
         */
        suspend fun holiday(
            userId: UUID,
            holiday: Holiday,
        ): List<BaseItem> {
            val today = LocalDate.now()
            val cacheKey = "$userId/${KidsMode.level}/${holiday.key}/$today"
            holidayCache[cacheKey]?.takeIf { System.currentTimeMillis() - it.first < HOLIDAY_CACHE_MS }?.let { return it.second }
            val found =
                coroutineScope {
                    val kinds = listOf(BaseItemKind.MOVIE)
                    // Every movie name (no pictures or watched marks), to match the hand-picked list and the
                    // holiday words in names in one go instead of one search per title
                    val names =
                        async {
                            items(
                                GetItemsRequest(
                                    userId = userId,
                                    includeItemTypes = kinds,
                                    recursive = true,
                                    enableImages = false,
                                    enableUserData = false,
                                    limit = EVERYTHING_LIMIT,
                                ),
                            ).filter { holiday.isPicked(it.data.name) || holiday.hasWord(it.data.name) }
                                .map { it.id }
                        }
                    val tagged =
                        async {
                            if (holiday.tags.isEmpty()) {
                                emptyList()
                            } else {
                                items(
                                    GetItemsRequest(
                                        userId = userId,
                                        includeItemTypes = kinds,
                                        recursive = true,
                                        tags = holiday.tags,
                                        enableImages = false,
                                        enableUserData = false,
                                        limit = HOLIDAY_FETCH,
                                    ),
                                ).map { it.id }
                            }
                        }
                    val byGenre =
                        async {
                            if (holiday.genres.isEmpty()) {
                                emptyList()
                            } else {
                                items(
                                    GetItemsRequest(
                                        userId = userId,
                                        includeItemTypes = kinds,
                                        recursive = true,
                                        genres = holiday.genres,
                                        sortBy = listOf(ItemSortBy.RANDOM),
                                        enableImages = false,
                                        enableUserData = false,
                                        limit = HOLIDAY_FETCH,
                                    ),
                                ).map { it.id }
                            }
                        }
                    // The same mix all day for this profile
                    val mix = kotlin.random.Random((today.toEpochDay() * 31 + userId.hashCode()).toInt())
                    val titles = (names.await() + tagged.await()).distinct()
                    val fitting = titles.shuffled(mix).take(HOLIDAY_MAX)
                    val genre = byGenre.await().filter { it !in fitting }.take(HOLIDAY_GENRE_FILL)
                    val all = byIds(userId, fitting + genre)
                    val fits = fitting.toSet()
                    // Fitting titles first, then genre picks; each group unwatched first
                    all.sortedWith(compareBy<BaseItem>({ it.id !in fits }, { it.played }))
                }
            if (found.isNotEmpty()) holidayCache[cacheKey] = System.currentTimeMillis() to found
            return found
        }

        /** These titles, in this order (ones that aren't there any more are left out) */
        suspend fun byIds(
            userId: UUID,
            ids: List<UUID>,
            fields: List<ItemFields> = SlimItemFields,
        ): List<BaseItem> {
            if (ids.isEmpty()) return emptyList()
            val found =
                // (a web address can only be so long, so many titles are asked for in a few goes)
                ids
                    .chunked(IDS_AT_ONCE)
                    .flatMap { items(GetItemsRequest(userId = userId, ids = it, fields = fields, enableUserData = true)) }
                    .associateBy { it.id }
            return ids.mapNotNull { found[it] }
        }

        /** A big list kept in memory for a short while (All movies, All shows, Collections, See all) */
        class Kept(
            val at: Long,
            val items: List<BaseItem>,
        )

        private val kept = java.util.concurrent.ConcurrentHashMap<String, Kept>()

        /**
         * Speed check (Ben 2026-11-28): the big grids asked Tower for the whole library on every visit, and again
         * each time you came Back from a title. The last answer is kept for [KEEP_MS] so the grid shows at once.
         */
        fun keptList(key: String): Kept? = kept[key]?.takeIf { System.currentTimeMillis() - it.at < KEEP_MS }

        /** Remembers a list for [keptList]. An empty answer (Tower didn't reply) never replaces a good one. */
        fun keepList(
            key: String,
            items: List<BaseItem>,
        ) {
            if (items.isNotEmpty() || kept[key] == null) kept[key] = Kept(System.currentTimeMillis(), items)
        }

        private suspend fun items(request: GetItemsRequest): List<BaseItem> =
            safe {
                api.itemsApi
                    // Jellyfin's "Group movies into collections" would swap movies for their box sets in library
                    // lists (All movies and rows), so ask for plain movies. Box sets only show on the Collections tab.
                    .getItems(
                        request.copy(
                            enableTotalRecordCount = false,
                            collapseBoxSetItems = request.collapseBoxSetItems ?: false,
                        ),
                    ).content.items
                    .map { BaseItem(it) }
            }

        private fun <T> List<T>.shuffledIf(shuffle: Boolean) = if (shuffle) shuffled() else this

        private suspend fun <T> safe(block: suspend () -> List<T>): List<T> =
            try {
                block()
            } catch (ex: CancellationException) {
                throw ex
            } catch (ex: Exception) {
                Timber.w(ex, "Door row failed")
                lastRowFailureAt = System.currentTimeMillis()
                emptyList()
            }

        /**
         * When a row last failed to load (not "came back empty"). A page whose rows all came back with nothing
         * reads this, so it says the server couldn't be reached instead of "Nothing in Shows yet".
         */
        @Volatile
        var lastRowFailureAt = 0L
            private set

        companion object {
            const val ROW = 20

            /** What a show needs for its line and its facts: how many episodes and seasons there are */
            private val ShowFields = SlimItemFields + listOf(ItemFields.RECURSIVE_ITEM_COUNT, ItemFields.CHILD_COUNT)

            /** What a row asks for: a few more than it shows, so it knows whether there is more behind See all */
            const val ASK = ROW + 10
            const val TOP = 10

            /** Top rated you haven't seen is picked from this many of the best */
            private const val BEST = 150

            /** Fewer titles than this don't make a row */
            private const val ROW_LEAST = 3
            private const val SIMILAR = 40
            private const val NEXT_UP = 40
            private const val AIRING = 60
            private const val IDS_AT_ONCE = 80

            /** With the episode count, Jellyfin also says how much of a show you've seen ([started]) */
            private val STARTED_FIELDS = SlimItemFields + ItemFields.RECURSIVE_ITEM_COUNT
            private const val TONIGHT_MOVIES = 140
            private const val TONIGHT_SHOWS = 40

            /** Just released: enough of this year's newest seasons to find 20 different shows */
            private const val JUST_RELEASED_EPISODES = 300
            private const val JUST_RELEASED_CACHE_MS = 10L * 60 * 1000
            private const val EVERYTHING_LIMIT = 5000

            /** Holiday row: how many tagged or genre titles to ask for, and the most kept */
            private const val HOLIDAY_FETCH = 100
            private const val HOLIDAY_GENRE_FILL = 30
            private const val HOLIDAY_MAX = 80
            private const val HOLIDAY_CACHE_MS = 3L * 60 * 60 * 1000

            /** A holiday row needs at least this many fitting titles, or it isn't shown */
            const val HOLIDAY_MIN = 4

            /** How long a big grid's list is shown from memory before it must be asked for again */
            private const val KEEP_MS = 10 * 60_000L
            private const val BECAUSE_TRIES = 4

            /** Picked for tonight goes by this many of the last movies and as many shows */
            private const val PICK_FROM = 3

            /** How long the closest show stands in a finished show's place, and how many shows are looked at */
            private const val AFTER_DAYS = 7L
            private const val AFTER_LOOK = 8

            /** The newest titles they love, looked up for the row */
            private const val LOVED_ASKED = 40
            private const val SIMILAR_KEEP_MS = 6 * 60 * 60_000L
            private const val HISTORY_MAX = 120

            // Ben 2026-12-07: five pages (100 titles), so more of the ten come from what's trending before the top-up
            private const val TRENDING_PAGES = 5

            /** TMDB's Animation genre and its "anime" tag, which together mean anime */
            private const val ANIMATION_GENRE = "16"
            private const val ANIME_KEYWORD = "210024"
            private const val TRENDING_CACHE_MS = 30L * 60 * 1000
            private const val DISLIKE_CACHE_MS = 10L * 60 * 1000
            private const val ID_CACHE_MS = 60L * 60 * 1000
            private const val NEXT_UP_DAYS = 60L
            private const val GEM_MIN_SCORE = 7.5
            private const val AGAIN_MIN_SCORE = 7.0

            /** Kids rows ask for a little less */
            val rowLimit: Int get() = if (KidsMode.isActive) 15 else ROW
        }
    }

/** Holiday row: what fits today's holiday, per profile, and when it was fetched */
private val holidayCache = java.util.concurrent.ConcurrentHashMap<String, Pair<Long, List<BaseItem>>>()

/** Just released: this year's newest seasons per person and libraries, and when they were fetched */
private val newSeasonsCache = java.util.concurrent.ConcurrentHashMap<String, Pair<Long, List<BaseItem>>>()

/** Benflix: Seerr's trending list and when it was fetched */
@Volatile private var trendingCache: Pair<Long, List<DiscoverItem>>? = null
