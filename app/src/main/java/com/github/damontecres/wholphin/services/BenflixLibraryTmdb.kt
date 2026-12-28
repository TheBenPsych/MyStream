package com.github.damontecres.wholphin.services

import com.github.damontecres.wholphin.data.ServerRepository
import com.github.damontecres.wholphin.data.model.DiscoverItem
import com.github.damontecres.wholphin.data.model.SeerrAvailability
import com.github.damontecres.wholphin.data.model.SeerrItemType
import com.github.damontecres.wholphin.util.WholphinDispatchers
import com.github.damontecres.wholphin.util.launch
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext
import kotlinx.serialization.builtins.MapSerializer
import kotlinx.serialization.builtins.serializer
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonObject
import org.jellyfin.sdk.api.client.ApiClient
import org.jellyfin.sdk.api.client.extensions.itemsApi
import org.jellyfin.sdk.model.api.BaseItemKind
import org.jellyfin.sdk.model.api.ItemFields
import org.jellyfin.sdk.model.api.request.GetItemsRequest
import timber.log.Timber
import java.util.UUID
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Benflix (Ben, 2026-11-16): what's really on Benflix, straight from Jellyfin, by TMDB number. Seerr's own
 * "available" often runs behind or is wrong, so Requests lists use this to leave out what you already have.
 * Keys are "MOVIE-123" / "TV-456" (the same as a request key), each to the title's Jellyfin id.
 */
@Singleton
class BenflixLibraryTmdb
    @Inject
    constructor(
        private val api: ApiClient,
        private val serverRepository: ServerRepository,
        private val seerrService: SeerrService,
        private val showArrival: ShowArrival,
        private val helper: GameLibraryClient,
        private val diskCache: DiskCache,
    ) {
        private val lock = Mutex()

        @Volatile
        private var cached: Pair<Long, Map<String, UUID>>? = null

        /** Whose list [cached] is: another profile (Kids, library limits) never gets it */
        @Volatile
        private var cachedFor: UUID? = null

        @Volatile
        private var refreshing = false

        /**
         * Looked up again after 2 minutes. Deeper performance check 2026-12-12 (Y7): a list up to half an hour old is
         * handed over at once and a fresh one is fetched behind it, so Requests, the Ask for rows and Search no
         * longer wait on it each time 2 minutes have passed.
         */
        suspend fun keys(): Map<String, UUID> {
            val now = System.currentTimeMillis()
            val me = serverRepository.currentUser?.id
            if (cachedFor != me) {
                cached = null
                cachedFor = me
            }
            val kept = cached
            if (kept != null && now - kept.first < FRESH_MS) return kept.second
            if (kept != null && now - kept.first < STALE_OK_MS) {
                if (!refreshing) {
                    refreshing = true
                    background.launch {
                        try {
                            lock.withLock {
                                val found = load()
                                if (found != null && cachedFor == me) {
                                    cached = System.currentTimeMillis() to found
                                    keep(me, found)
                                }
                            }
                        } catch (ex: Exception) {
                            Timber.v(ex, "Could not refresh what's on Glowfin")
                        } finally {
                            refreshing = false
                        }
                    }
                }
                return kept.second
            }
            return lock.withLock {
                cached?.takeIf { System.currentTimeMillis() - it.first < FRESH_MS }?.let { return@withLock it.second }
                val found = load() ?: return@withLock cached?.second ?: keptCopy(me) ?: emptyMap()
                cached = System.currentTimeMillis() to found
                keep(me, found)
                found
            }
        }

        /** The same list for a page about to show its rows: never waits long, see [freshOrKept] */
        suspend fun soon(): Map<String, UUID> {
            val me = serverRepository.currentUser?.id
            return freshOrKept(background.async { keys() }) { keptCopy(me) } ?: emptyMap()
        }

        /** Whose list was last saved on this device, and the list, so nothing is written again while it stays the same */
        @Volatile
        private var saved: Pair<UUID, Map<String, UUID>>? = null

        private suspend fun keep(
            user: UUID?,
            found: Map<String, UUID>,
        ) {
            if (user == null || saved?.let { it.first == user && it.second === found } == true) return
            withContext(WholphinDispatchers.IO) { diskCache.write("on-glowfin-$user", KEPT, found.mapValues { it.value.toString() }) }
            saved = user to found
        }

        private suspend fun keptCopy(user: UUID?): Map<String, UUID>? =
            withContext(WholphinDispatchers.IO) {
                diskCache
                    .read("on-glowfin-$user", KEPT, Long.MAX_VALUE)
                    ?.mapNotNull { (key, id) -> runCatching { UUID.fromString(id) }.getOrNull()?.let { key to it } }
                    ?.toMap()
                    ?.takeIf { it.isNotEmpty() }
            }

        private val background = kotlinx.coroutines.CoroutineScope(kotlinx.coroutines.SupervisorJob() + kotlinx.coroutines.Dispatchers.IO)

        /**
         * Glowfin (S2): MyAnimeList / AniList numbers of the anime that are here, from Tower's one list:
         * "mal:5114" / "al:5114" -> "TV-31910"
         */
        @Volatile
        var towerAnimeIds: Map<String, String> = emptyMap()
            private set

        /** The list Tower last sent whole, and its code (16A) */
        @Volatile
        private var towerList: Map<String, UUID>? = null

        @Volatile
        private var towerCode: String = ""

        private suspend fun load(): Map<String, UUID>? = fromTower() ?: fromJellyfin()

        /**
         * Glowfin (Ben 2026-12-08, S2): Tower keeps ONE "do we have it?" list (/api/have) that the app, the browser and
         * Requests all use, so they can't disagree. Asking Jellyfin here is only for when Tower doesn't answer.
         */
        private suspend fun fromTower(): Map<String, UUID>? =
            withContext(WholphinDispatchers.IO) {
                try {
                    // Speed batch 16 (16A): Tower is told the code of the list this device holds, and answers
                    // "same" (a few bytes) while it still matches instead of sending the whole list again. The
                    // code is made from the list's contents, so another profile's list never counts as the same.
                    val heldCode = towerCode
                    val held = towerList
                    val ask = if (heldCode.isNotEmpty() && held != null) "/api/have?code=$heldCode" else "/api/have"
                    val have = helper.getJson(ask)
                    if (have.optBoolean("same") && held != null) return@withContext held
                    val tmdb = have.optJSONObject("tmdb") ?: return@withContext null
                    val out = HashMap<String, UUID>()
                    tmdb.keys().forEach { k ->
                        val key = towerKey(k) ?: return@forEach
                        runCatching { UUID.fromString(dashed(tmdb.optString(k))) }.getOrNull()?.let { out[key] = it }
                    }
                    val anime = HashMap<String, String>()
                    listOf("mal" to "mal", "anilist" to "al").forEach { (field, prefix) ->
                        val ids = have.optJSONObject(field) ?: return@forEach
                        ids.keys().forEach { id -> towerKey(ids.optString(id))?.let { anime["$prefix:$id"] = it } }
                    }
                    towerAnimeIds = anime
                    towerList = out
                    towerCode = have.optString("code").filter { it.isLetterOrDigit() }
                    out
                } catch (ex: CancellationException) {
                    throw ex
                } catch (ex: Exception) {
                    Timber.w(ex, "Tower's what's-on-Glowfin list didn't answer, asking Jellyfin")
                    null
                }
            }

        /** "movie:123" -> "MOVIE-123", "tv:456" -> "TV-456" */
        private fun towerKey(tower: String): String? {
            val tmdb = tower.substringAfter(':', "").toIntOrNull() ?: return null
            return when (tower.substringBefore(':')) {
                "movie" -> "${SeerrItemType.MOVIE.name}-$tmdb"
                "tv" -> "${SeerrItemType.TV.name}-$tmdb"
                else -> null
            }
        }

        private suspend fun fromJellyfin(): Map<String, UUID>? =
            withContext(WholphinDispatchers.IO) {
                try {
                    val userId = serverRepository.currentUser?.id ?: return@withContext null
                    api.itemsApi
                        .getItems(
                            GetItemsRequest(
                                userId = userId,
                                includeItemTypes = listOf(BaseItemKind.MOVIE, BaseItemKind.SERIES),
                                recursive = true,
                                fields = listOf(ItemFields.PROVIDER_IDS),
                                enableImages = false,
                                enableUserData = false,
                                enableTotalRecordCount = false,
                            ),
                        ).content.items
                        .mapNotNull { dto ->
                            val tmdb = dto.providerIds?.get("Tmdb")?.takeIf { it.isNotBlank() } ?: return@mapNotNull null
                            val kind = if (dto.type == BaseItemKind.MOVIE) SeerrItemType.MOVIE else SeerrItemType.TV
                            "${kind.name}-$tmdb" to dto.id
                        }.toMap() + movedIntoShows()
                } catch (ex: CancellationException) {
                    throw ex
                } catch (ex: Exception) {
                    Timber.w(ex, "Couldn't list what's already on Benflix")
                    null
                }
            }

        /** Anime movies Tower moved into their show's Specials (Ben 2026-11-22): still here, as an episode now */
        private suspend fun movedIntoShows(): Map<String, UUID> =
            try {
                val items = helper.getJson("/api/specials/moved").optJSONObject("items")
                items
                    ?.keys()
                    ?.asSequence()
                    ?.mapNotNull { tmdb ->
                        val id = runCatching { UUID.fromString(dashed(items.optString(tmdb))) }.getOrNull()
                        id?.let { "${SeerrItemType.MOVIE.name}-$tmdb" to it }
                    }?.toMap()
                    .orEmpty()
            } catch (ex: CancellationException) {
                throw ex
            } catch (ex: Exception) {
                emptyMap()
            }

        private fun dashed(id: String): String =
            if (id.length == 32 && '-' !in id) {
                listOf(0..7, 8..11, 12..15, 16..19, 20..31).joinToString("-") { id.substring(it) }
            } else {
                id
            }

        /**
         * For a short row like "More like this": leaves out what's already on Benflix. A show that's here but
         * missing aired episodes stays, marked partly here (its card says "MISSING EPISODES").
         */
        suspend fun notOnBenflix(items: List<DiscoverItem>): List<DiscoverItem> =
            withContext(WholphinDispatchers.IO) {
                val library = keys()
                val semaphore = Semaphore(4)
                coroutineScope {
                    items
                        .map { item ->
                            async {
                                val key = "${item.type.name}-${item.id}"
                                val inJellyfin = library[key]
                                val seerrSays =
                                    item.availability == SeerrAvailability.AVAILABLE ||
                                        item.availability == SeerrAvailability.PARTIALLY_AVAILABLE
                                when {
                                    inJellyfin == null && !seerrSays -> {
                                        item
                                    }

                                    item.type == SeerrItemType.TV -> {
                                        val whole =
                                            semaphore.withPermit {
                                                try {
                                                    seerrService.api
                                                        .getRaw("/tv/${item.id}")
                                                        ?.let { Json.parseToJsonElement(it).jsonObject }
                                                        ?.let { showArrival.wholeShowHere(it, inJellyfin) }
                                                } catch (ex: CancellationException) {
                                                    throw ex
                                                } catch (ex: Exception) {
                                                    null
                                                }
                                            }
                                        when (whole) {
                                            false -> item.copy(availability = SeerrAvailability.PARTIALLY_AVAILABLE)

                                            true -> null

                                            // Couldn't check: here per Jellyfin means here
                                            null -> if (inJellyfin != null) null else item
                                        }
                                    }

                                    else -> {
                                        null
                                    }
                                }
                            }
                        }.awaitAll()
                        .filterNotNull()
                }
            }
    }

private val KEPT = MapSerializer(String.serializer(), String.serializer())
private const val FRESH_MS = 2 * 60_000L
private const val STALE_OK_MS = 30 * 60_000L
