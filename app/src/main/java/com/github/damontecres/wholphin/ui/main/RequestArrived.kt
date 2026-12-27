package com.github.damontecres.wholphin.ui.main

import android.content.Context
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.github.damontecres.wholphin.api.seerr.model.MediaRequest
import com.github.damontecres.wholphin.data.ServerRepository
import com.github.damontecres.wholphin.data.model.RequestStatus
import com.github.damontecres.wholphin.data.model.SeerrAvailability
import com.github.damontecres.wholphin.data.model.SeerrItemType
import com.github.damontecres.wholphin.services.KidsMode
import com.github.damontecres.wholphin.services.SeerrServerRepository
import com.github.damontecres.wholphin.services.SeerrService
import com.github.damontecres.wholphin.services.jellyfinId
import com.github.damontecres.wholphin.services.requestedArrived
import com.github.damontecres.wholphin.ui.components.BenflixNotices
import com.github.damontecres.wholphin.ui.components.RequestReadyNotice
import com.github.damontecres.wholphin.ui.nav.Destination
import com.github.damontecres.wholphin.util.WholphinDispatchers
import com.github.damontecres.wholphin.util.launch
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import org.jellyfin.sdk.api.client.ApiClient
import org.jellyfin.sdk.api.client.extensions.imageApi
import org.jellyfin.sdk.model.api.ImageType
import timber.log.Timber
import java.util.UUID
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Benflix: "Your request is here!" When something a person asked for in Requests has arrived on Benflix,
 * they get a 7-second corner card for each one (one after another) and a Ready to watch row on Home.
 * Each request gets its card once per device. The very first check only remembers what has already
 * arrived, so nobody gets a pile of old bubbles (they still show in the My Benflix row).
 */
@Singleton
class RequestReadyService
    @Inject
    constructor(
        @param:ApplicationContext private val context: Context,
        private val api: ApiClient,
        private val seerrService: SeerrService,
        private val serverRepository: ServerRepository,
        private val showArrival: com.github.damontecres.wholphin.services.ShowArrival,
        private val libraryTmdb: com.github.damontecres.wholphin.services.BenflixLibraryTmdb,
    ) {
        /** One arrived request, newest first */
        data class Ready(
            val requestId: Int,
            val jellyfinId: UUID?,
            val tmdbId: Int,
            val isMovie: Boolean,
        )

        /** One of your requests that isn't here yet, for Home's "On the way" row */
        data class OnTheWay(
            val requestId: Int,
            val title: String,
            /** The status pill words, like "Getting it · about 20 minutes left" or "Asked · waiting for Ben" */
            val line: String,
            val posterUrl: String?,
        )

        private val _ready = MutableStateFlow<List<Ready>>(emptyList())

        private val _onTheWay = MutableStateFlow<List<OnTheWay>>(emptyList())

        /** Your requests still on the way, newest first (empty for Kids) */
        val onTheWay: StateFlow<List<OnTheWay>> = _onTheWay

        /** Your arrived requests, newest first (empty for Kids) */
        val ready: StateFlow<List<Ready>> = _ready

        private val lock = Mutex()
        private var seerrUserId: Int? = null
        private var lastCheck = 0L

        init {
            RequestReadyNotice.onTipShown = { tip -> markTipped(listOf(tip.requestId)) }
        }

        private fun prefs() = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)

        private fun user(): String = serverRepository.currentUser?.id?.toString() ?: "none"

        // "seen" = looked at in My Benflix (no more red number). "tipped" = had its bubble.
        private fun seenKey(): String = "seen-" + user()

        private fun tippedKey(): String = "tipped-" + user()

        /** A new person or profile: forget the last one's notices */
        suspend fun switchTo(id: Int?) {
            lock.withLock {
                seerrUserId = id
                lastCheck = 0L
                _ready.value = emptyList()
                _onTheWay.value = emptyList()
                hereIds = emptyList()
                RequestReadyNotice.clear()
            }
        }

        /** Looks again, unless it looked in the last [minGapMs] */
        suspend fun refresh(minGapMs: Long = 60_000L) {
            val id = seerrUserId ?: return
            if (KidsMode.isActive) return
            lock.withLock {
                if (System.currentTimeMillis() - lastCheck < minGapMs) return
                if (!seerrService.active.first()) return
                check(id)
                lastCheck = System.currentTimeMillis()
            }
        }

        // Every arrived request, not just the newest few in the row, so marking them seen clears the dot fully
        private var hereIds: List<Int> = emptyList()

        /** Requests or My watching was opened (or "Mark all as seen"): every arrival counts as seen, so the dot goes */
        fun markAllSeen() {
            val ids = hereIds.ifEmpty { _ready.value.map { it.requestId } }
            if (ids.isNotEmpty()) OrderedSeen.add(prefs(), seenKey(), ids.map { it.toString() }, MAX_SEEN)
            RequestReadyNotice.setCount(0)
        }

        private fun markTipped(ids: List<Int>) {
            OrderedSeen.add(prefs(), tippedKey(), ids.map { it.toString() }, MAX_SEEN)
        }

        private suspend fun check(seerrUserId: Int) {
            try {
                val mine =
                    seerrService
                        .allRequests(requestedBy = seerrUserId, max = 200)
                        .filter { it.requestedBy?.id == seerrUserId && it.id != null }
                val prefs = prefs()
                // Before this version only one list was kept; it means the same as "had its bubble"
                val oldKey = "seen-" + user()
                val firstTime = !OrderedSeen.has(prefs, tippedKey()) && !OrderedSeen.has(prefs, oldKey)
                val seen = OrderedSeen.read(prefs, seenKey()).toSet()
                val tipped = OrderedSeen.read(prefs, tippedKey()).toSet() + seen
                // Benflix: a show counts once the seasons asked for are in, even if other seasons are still missing
                val here =
                    mine
                        .filter { request ->
                            when (request.media?.status) {
                                SeerrAvailability.AVAILABLE.status -> {
                                    true
                                }

                                // Once known to be here it stays here (no need to look up the seasons again)
                                SeerrAvailability.PARTIALLY_AVAILABLE.status -> {
                                    request.id.toString() in tipped || requestedSeasonsHere(request) ||
                                        showArrival.arrived(request)
                                }

                                // Benflix: Seerr can lag behind Jellyfin, or wait on episodes that haven't aired
                                SeerrAvailability.PROCESSING.status -> {
                                    request.id.toString() in tipped ||
                                        (
                                            SeerrItemType.fromString(request.type) != SeerrItemType.MOVIE &&
                                                showArrival.arrived(request)
                                        )
                                }

                                else -> {
                                    false
                                }
                            }
                        }.sortedByDescending { it.media?.updatedAt ?: it.updatedAt ?: "" }
                if (firstTime) {
                    // The old pop-up already told them about these, so no bubbles and no red number
                    val ids = here.mapNotNull { it.id }
                    markTipped(ids)
                    OrderedSeen.add(prefs, seenKey(), ids.map { it.toString() }, MAX_SEEN)
                }
                val seenNow = OrderedSeen.read(prefs, seenKey()).toSet()
                val tippedNow = OrderedSeen.read(prefs, tippedKey()).toSet() + seenNow
                _ready.value =
                    here.take(MAX_ROW).mapNotNull { request ->
                        val tmdbId = request.media?.tmdbId ?: return@mapNotNull null
                        Ready(
                            requestId = request.id!!,
                            jellyfinId = request.media?.jellyfinId,
                            tmdbId = tmdbId,
                            isMovie = SeerrItemType.fromString(request.type) == SeerrItemType.MOVIE,
                        )
                    }
                hereIds = here.mapNotNull { it.id }
                // Glowfin phone notifications: what you're still waiting for (and isn't on Glowfin at all yet),
                // so the phone can tell you when it lands even while Glowfin is closed
                val library = libraryTmdb.keys()
                com.github.damontecres.wholphin.services.PhoneAlerts.saveWaiting(
                    context,
                    serverRepository.currentUser?.id,
                    mine
                        .filter { r ->
                            r.id !in hereIds &&
                                RequestStatus.from(r.status).let { it == RequestStatus.PENDING || it == RequestStatus.APPROVED }
                        }.mapNotNull { r ->
                            val tmdb = r.media?.tmdbId ?: return@mapNotNull null
                            val kind =
                                if (SeerrItemType.fromString(r.type) ==
                                    SeerrItemType.MOVIE
                                ) {
                                    SeerrItemType.MOVIE
                                } else {
                                    SeerrItemType.TV
                                }
                            "${kind.name}-$tmdb"
                        }.filter { it !in library },
                )
                // Benflix Home: your own requests that aren't here yet (newest first), with how far along they are
                val hereSet = hereIds.toSet()
                _onTheWay.value =
                    mine
                        .filter { r ->
                            r.id !in hereSet &&
                                r.media?.status != SeerrAvailability.AVAILABLE.status &&
                                RequestStatus.from(r.status).let { it == RequestStatus.PENDING || it == RequestStatus.APPROVED }
                        }.sortedByDescending { it.createdAt ?: "" }
                        .take(MAX_ON_THE_WAY)
                        .mapNotNull { onTheWayOf(it) }
                RequestReadyNotice.setCount(here.count { it.id.toString() !in seenNow })
                // Bubbles in the order they arrived: oldest first. Only the newest few, the rest are just remembered.
                val fresh = here.filter { it.id.toString() !in tippedNow }
                val bubbles = fresh.take(MAX_TIPS).reversed()
                markTipped(fresh.drop(MAX_TIPS).mapNotNull { it.id })
                RequestReadyNotice.addTips(
                    bubbles.mapNotNull { request ->
                        val tmdbId = request.media?.tmdbId ?: return@mapNotNull null
                        val title = titleOf(request, tmdbId) ?: return@mapNotNull null
                        RequestReadyNotice.Tip(
                            requestId = request.id!!,
                            title = title,
                            destination =
                                request.media?.jellyfinId?.let {
                                    Destination.MediaItem(
                                        it,
                                        if (SeerrItemType.fromString(request.type) == SeerrItemType.MOVIE) {
                                            org.jellyfin.sdk.model.api.BaseItemKind.MOVIE
                                        } else {
                                            org.jellyfin.sdk.model.api.BaseItemKind.SERIES
                                        },
                                    )
                                },
                            posterUrl =
                                request.media?.jellyfinId?.let {
                                    runCatching {
                                        api.imageApi.getItemImageUrl(itemId = it, imageType = ImageType.PRIMARY, maxHeight = 150)
                                    }.getOrNull()
                                },
                        )
                    },
                )
            } catch (ex: CancellationException) {
                throw ex
            } catch (ex: Exception) {
                Timber.w(ex, "Could not check for arrived requests")
            }
        }

        private fun onTheWayOf(request: MediaRequest): OnTheWay? {
            val tmdbId = request.media?.tmdbId ?: return null
            val movie = SeerrItemType.fromString(request.type) == SeerrItemType.MOVIE
            return try {
                val json =
                    seerrService.api
                        .getRaw("/${if (movie) "movie" else "tv"}/$tmdbId")
                        ?.let {
                            kotlinx.serialization.json.Json
                                .parseToJsonElement(it)
                                .jsonObject
                        }
                        ?: return null
                val title = (json["title"] ?: json["name"])?.jsonPrimitive?.contentOrNull ?: return null
                val poster = json["posterPath"]?.jsonPrimitive?.contentOrNull?.let { "https://image.tmdb.org/t/p/w185$it" }
                val downloads =
                    (json["mediaInfo"] as? JsonObject)
                        ?.get("downloadStatus")
                        ?.let { it as? JsonArray }
                        .orEmpty()
                        .mapNotNull { it as? JsonObject }
                OnTheWay(request.id!!, title, onTheWayLine(RequestStatus.from(request.status), downloads), poster)
            } catch (ex: CancellationException) {
                throw ex
            } catch (ex: Exception) {
                Timber.v(ex, "Could not look up request %s for Home", request.id)
                null
            }
        }

        private suspend fun titleOf(
            request: MediaRequest,
            tmdbId: Int,
        ): String? =
            try {
                if (SeerrItemType.fromString(request.type) == SeerrItemType.MOVIE) {
                    seerrService.api.moviesApi
                        .movieMovieIdGet(movieId = tmdbId)
                        .title
                } else {
                    seerrService.api.tvApi
                        .tvTvIdGet(tvId = tmdbId)
                        .name
                }
            } catch (ex: CancellationException) {
                throw ex
            } catch (ex: Exception) {
                Timber.w(ex, "Could not look up arrived request %s", request.id)
                null
            }

        /** For a show asked for by season that's partly here: are the seasons asked for all in? */
        private suspend fun requestedSeasonsHere(request: MediaRequest): Boolean {
            val tmdbId = request.media?.tmdbId ?: return false
            if (SeerrItemType.fromString(request.type) == SeerrItemType.MOVIE) return false
            return try {
                request.requestedArrived(
                    seerrService.api.tvApi
                        .tvTvIdGet(tvId = tmdbId)
                        .mediaInfo
                        ?.seasons,
                )
            } catch (ex: CancellationException) {
                throw ex
            } catch (ex: Exception) {
                Timber.w(ex, "Could not look up the seasons of %s", tmdbId)
                false
            }
        }

        companion object {
            private const val PREFS = "benflix_request_arrived"
            private const val MAX_SEEN = 300
            private const val MAX_TIPS = 5
            private const val MAX_ROW = 20
            private const val MAX_ON_THE_WAY = 3
        }
    }

/** Minutes until the last of these downloads is done, when the server knows */
internal fun minutesLeft(
    downloads: List<JsonObject>,
    now: java.time.Instant = java.time.Instant.now(),
): Long? =
    downloads
        .mapNotNull { d ->
            d["estimatedCompletionTime"]?.jsonPrimitive?.contentOrNull?.let { runCatching { java.time.Instant.parse(it) }.getOrNull() }
        }.maxOrNull()
        ?.let {
            java.time.Duration
                .between(now, it)
                .toMinutes()
        }

/** Home's words for a request that isn't here yet: how long is left when it's downloading */
internal fun onTheWayLine(
    status: RequestStatus,
    downloads: List<JsonObject>,
    now: java.time.Instant = java.time.Instant.now(),
): String {
    // Redesign 2: the same five status words as Requests (Asked, Getting it, Still looking...)
    if (status == RequestStatus.PENDING) return "Asked · waiting for Ben"
    if (downloads.isEmpty()) return "Still looking"
    val minutes = minutesLeft(downloads, now)
    if (minutes != null) {
        return when {
            minutes < 2 -> "Getting it · almost here"
            minutes < 60 -> "Getting it · about $minutes minutes left"
            minutes < 120 -> "Getting it · about an hour left"
            minutes < 48 * 60 -> "Getting it · about ${minutes / 60} hours left"
            else -> "Getting it"
        }
    }
    val size = downloads.sumOf { it["size"]?.jsonPrimitive?.contentOrNull?.toDoubleOrNull() ?: 0.0 }
    val left = downloads.sumOf { it["sizeLeft"]?.jsonPrimitive?.contentOrNull?.toDoubleOrNull() ?: 0.0 }
    return if (size > 0) "Getting it · ${(((size - left) / size) * 100).toInt().coerceIn(0, 99)}%" else "Getting it"
}

/** Keeps an eye out for arrived requests while Benflix is open: soon after start, then every half hour */
@HiltViewModel
class RequestArrivedViewModel
    @Inject
    constructor(
        private val service: RequestReadyService,
        private val seerrServerRepository: SeerrServerRepository,
        val navigationManager: com.github.damontecres.wholphin.services.NavigationManager,
    ) : ViewModel() {
        init {
            viewModelScope.launch(WholphinDispatchers.IO) {
                seerrServerRepository.currentUserId
                    .combine(KidsMode.active) { id, kids -> if (kids) null else id }
                    .collectLatest { seerrUserId ->
                        service.switchTo(seerrUserId)
                        if (seerrUserId != null) {
                            // Let Home settle first
                            delay(4_000)
                            while (true) {
                                service.refresh(minGapMs = 0L)
                                delay(30 * 60_000L)
                            }
                        }
                    }
            }
        }
    }

/**
 * Starts the watching, and turns each new arrival into a 7-second corner card ("Mickey 17 is ready").
 * It only tells you (Ben 2026-11-21): nothing to press, OK and taps keep going to the page under it.
 * Cards wait while something plays (the notice layer holds them), and each one shows once per device.
 */
@Composable
fun RequestArrivedLayer(
    @Suppress("UNUSED_PARAMETER") currentDestination: Destination?,
    @Suppress("UNUSED_PARAMETER") viewModel: RequestArrivedViewModel = hiltViewModel(),
) {
    val tips by RequestReadyNotice.tips.collectAsState()
    LaunchedEffect(tips) {
        tips.forEach { tip ->
            BenflixNotices.card(
                BenflixNotices.Card(
                    id = "req-${tip.requestId}",
                    title = "${tip.title} is ready",
                    line = "You asked for it",
                    image = tip.posterUrl,
                    onTimeout = { RequestReadyNotice.tipDone(tip) },
                ),
            )
        }
    }
}
