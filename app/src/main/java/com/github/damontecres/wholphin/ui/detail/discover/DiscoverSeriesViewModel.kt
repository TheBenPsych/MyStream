package com.github.damontecres.wholphin.ui.detail.discover

import android.content.Context
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.github.damontecres.wholphin.api.seerr.model.MediaInfo
import com.github.damontecres.wholphin.api.seerr.model.RelatedVideo
import com.github.damontecres.wholphin.api.seerr.model.RequestPostRequest
import com.github.damontecres.wholphin.api.seerr.model.RequestRequestIdPutRequest
import com.github.damontecres.wholphin.api.seerr.model.TvDetails
import com.github.damontecres.wholphin.data.ServerRepository
import com.github.damontecres.wholphin.data.model.DiscoverItem
import com.github.damontecres.wholphin.data.model.DiscoverRating
import com.github.damontecres.wholphin.data.model.RemoteTrailer
import com.github.damontecres.wholphin.data.model.RequestStatus
import com.github.damontecres.wholphin.data.model.SeerrAvailability
import com.github.damontecres.wholphin.data.model.SeerrItemType
import com.github.damontecres.wholphin.data.model.Trailer
import com.github.damontecres.wholphin.data.model.askAvailability
import com.github.damontecres.wholphin.data.model.askMayBeStuck
import com.github.damontecres.wholphin.services.BackdropService
import com.github.damontecres.wholphin.services.KidsMode
import com.github.damontecres.wholphin.services.NavigationManager
import com.github.damontecres.wholphin.services.SeerrServerRepository
import com.github.damontecres.wholphin.services.SeerrService
import com.github.damontecres.wholphin.ui.isNotNullOrBlank
import com.github.damontecres.wholphin.ui.launchDefault
import com.github.damontecres.wholphin.ui.launchIO
import com.github.damontecres.wholphin.ui.nav.Destination
import com.github.damontecres.wholphin.ui.showToast
import com.github.damontecres.wholphin.util.DataLoadingState
import com.github.damontecres.wholphin.util.LoadingState
import com.github.damontecres.wholphin.util.WholphinDispatchers
import com.github.damontecres.wholphin.util.successValue
import dagger.assisted.Assisted
import dagger.assisted.AssistedFactory
import dagger.assisted.AssistedInject
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Deferred
import kotlinx.coroutines.Job
import kotlinx.coroutines.async
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.firstOrNull
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import org.jellyfin.sdk.api.client.ApiClient
import org.jellyfin.sdk.model.api.BaseItemKind
import timber.log.Timber

@HiltViewModel(assistedFactory = DiscoverSeriesViewModel.Factory::class)
class DiscoverSeriesViewModel
    @AssistedInject
    constructor(
        private val api: ApiClient,
        @param:ApplicationContext private val context: Context,
        private val navigationManager: NavigationManager,
        private val backdropService: BackdropService,
        val serverRepository: ServerRepository,
        val seerrService: SeerrService,
        private val seerrServerRepository: SeerrServerRepository,
        @Assisted val item: DiscoverItem,
        // Benflix (2026-11-16): "More like this" leaves out what's already on Benflix
        private val libraryTmdb: com.github.damontecres.wholphin.services.BenflixLibraryTmdb,
        // Glowfin Specials & bonus (Ben 2026-11-27): Tower's labels for the Specials choice, and "Get all specials"
        private val helper: com.github.damontecres.wholphin.services.GameLibraryClient,
        // Ben 2026-11-29: anime split into other seasons on Glowfin (Demon Slayer's arcs) is still all here
        private val showArrival: com.github.damontecres.wholphin.services.ShowArrival,
    ) : ViewModel() {
        @AssistedFactory
        interface Factory {
            fun create(item: DiscoverItem): DiscoverSeriesViewModel
        }

        /** The big picture behind the page */
        val backdrop = kotlinx.coroutines.flow.MutableStateFlow(item.backDropUrl)

        private val _state = MutableStateFlow(DiscoverSeriesState())
        val state: StateFlow<DiscoverSeriesState> = _state

        val userConfig = seerrServerRepository.current.map { it?.config }
        val requestEnabled =
            seerrServerRepository.current
                .map { it?.requestTvEnabled ?: false }
                .stateIn(viewModelScope, SharingStarted.Eagerly, false)
        val request4kEnabled =
            seerrServerRepository.current
                .map { it?.request4kTvEnabled ?: false }
                .stateIn(viewModelScope, SharingStarted.Eagerly, false)

        init {
            init()
            // Benflix: an admin answered a request on this page (Who asked), so the seasons and buttons catch up
            viewModelScope.launchIO {
                RequestAnswered.events.collect { key ->
                    if (key == RequestAnswered.key(false, item.id)) {
                        fetchAndSetItem().await()?.let {
                            updateSeasonStatus(it)
                            updateAvailability()
                        }
                    }
                }
            }
        }

        private fun fetchAndSetItem(): Deferred<TvDetails?> =
            viewModelScope.async(WholphinDispatchers.IO) {
                try {
                    val tv = seerrService.api.tvApi.tvTvIdGet(tvId = item.id)
                    _state.update { it.copy(tvSeries = DataLoadingState.Success(tv)) }
                    tv
                } catch (ex: CancellationException) {
                    throw ex
                } catch (ex: Exception) {
                    Timber.e(ex, "Error updating tv details")
                    null
                }
            }

        fun init(): Job =
            viewModelScope.launchIO {
                Timber.v("Init for tv %s", item.id)
                try {
                    // Benflix: profiles without Requests (Seerr) linked get a plain message, not a "baseUrl" error
                    if (seerrService.api.baseUrl.isBlank()) {
                        _state.update {
                            it.copy(
                                tvSeries = DataLoadingState.Error("Requests aren't set up for this profile yet, so this page can't open."),
                            )
                        }
                        return@launchIO
                    }
                    val tv = seerrService.api.tvApi.tvTvIdGet(tvId = item.id)
                    _state.update { it.copy(tvSeries = DataLoadingState.Success(tv)) }
                    val discoveredItem = seerrService.createDiscoverItem(tv)
                    // Benflix redesign: the page draws its own big picture (like the Movies page)
                    backdropService.clearBackdrop()
                    backdrop.value = discoveredItem.backDropUrl ?: backdrop.value

                    updateSeasonStatus(tv)
                    updateAvailability()

                    viewModelScope.launchIO {
                        val rating =
                            getDiscoverRating(item.id) {
                                DiscoverRating(seerrService.api.tvApi.tvTvIdRatingsGet(tvId = item.id))
                            }
                        _state.update { it.copy(rating = rating) }
                    }
                    // Benflix: no Seerr "More like this" / "Recommended" rows in Kids (they aren't rating-checked)
                    if (state.value.similar.isEmpty() && !KidsMode.isActive) {
                        viewModelScope.launchIO {
                            val result =
                                seerrService.api.tvApi
                                    .tvTvIdSimilarGet(tvId = item.id, page = 1)
                                    .results
                                    ?.map { seerrService.createDiscoverItem(it) }
                                    .orEmpty()
                            _state.update { it.copy(similar = libraryTmdb.notOnBenflix(result)) }
                        }
                        viewModelScope.launchIO {
                            val result =
                                seerrService.api.tvApi
                                    .tvTvIdRecommendationsGet(tvId = item.id, page = 1)
                                    .results
                                    ?.map { seerrService.createDiscoverItem(it) }
                                    .orEmpty()
                            _state.update { it.copy(recommended = libraryTmdb.notOnBenflix(result)) }
                        }
                    }
                    val people =
                        tv.credits
                            ?.cast
                            ?.map { seerrService.createDiscoverItem(it) }
                            .orEmpty() +
                            tv.credits
                                ?.crew
                                ?.map { seerrService.createDiscoverItem(it) }
                                .orEmpty()
                    _state.update { it.copy(people = people) }

                    val trailers =
                        tv.relatedVideos
                            ?.filter { it.type == RelatedVideo.Type.TRAILER }
                            ?.filter { it.name.isNotNullOrBlank() && it.url.isNotNullOrBlank() }
                            ?.map {
                                RemoteTrailer(it.name!!, it.url!!, it.site)
                            }.orEmpty()
                    _state.update { it.copy(trailers = trailers) }
                } catch (ex: CancellationException) {
                    throw ex
                } catch (ex: Exception) {
                    Timber.e(ex, "Error getting tv details")
                    _state.update { it.copy(tvSeries = DataLoadingState.Error(ex)) }
                }
            }

        fun navigateTo(destination: Destination) {
            navigationManager.navigateTo(destination)
        }

        fun goTo(
            mediaInfo: MediaInfo?,
            type: BaseItemKind,
        ) {
            viewModelScope.launchDefault {
                goToButtonDiscover(mediaInfo, type, context, navigationManager)
            }
        }

        private suspend fun updateSeasonStatus(tv: TvDetails) {
            if (request4kEnabled.first()) {
                updateSeasonStatus(tv, true)
            }
            updateSeasonStatus(tv, false)
        }

        private suspend fun updateSeasonStatus(
            tv: TvDetails,
            is4k: Boolean,
        ) {
            Timber.v("updateSeasonStatus: id=%s, is4k=%s", tv.id, is4k)
            val currentUserId = seerrServerRepository.currentUserId.first()
            val seasonStatus = mutableMapOf<Int, RequestStatus>()
            val seasonAvailability = mutableMapOf<Int, SeerrAvailability>()
            val editable = mutableMapOf<Int, Boolean>()
            tv.seasons?.forEach {
                it.seasonNumber?.let { seasonNumber ->
                    seasonStatus[seasonNumber] = RequestStatus.UNKNOWN
                    val status = if (is4k) it.status4k else it.status
                    val availability =
                        SeerrAvailability.from(status) ?: SeerrAvailability.UNKNOWN
                    seasonAvailability[seasonNumber] = availability
                }
            }
            tv.mediaInfo?.seasons?.forEach {
                it.seasonNumber?.let { seasonNumber ->
                    val status = if (is4k) it.status4k else it.status
                    val availability =
                        SeerrAvailability.from(status) ?: SeerrAvailability.UNKNOWN
                    val current =
                        seasonAvailability.getOrDefault(seasonNumber, SeerrAvailability.UNKNOWN)
                    if (availability > current) {
                        seasonAvailability[seasonNumber] = availability
                    }
                }
            }

            tv.mediaInfo
                ?.requests
                ?.filter { it.is4k == is4k }
                ?.forEach { req ->
                    req.seasons?.mapNotNull { season ->
                        season.seasonNumber?.let {
                            val current = seasonStatus[season.seasonNumber]
                            // Not status4k because the request itself is marked as is4k or not
                            val status = season.status
                            val new = RequestStatus.from(status)
                            if (current == null || new.status > current.status) {
                                seasonStatus[season.seasonNumber] = new
                            }
                            val mine =
                                currentUserId == req.requestedBy?.id && (
                                    req.status == RequestStatus.PENDING.status ||
                                        req.status == RequestStatus.DECLINED.status
                                )
                            // Benflix: someone else's request for the same season doesn't lock yours
                            editable[season.seasonNumber] = editable[season.seasonNumber] == true || mine
                        }
                    }
                }
            Timber.v("seasonAvailability=%s", seasonAvailability)
            Timber.v("seasonStatus=%s", seasonStatus)
            val requestSeasons =
                seasonStatus.mapNotNull { (seasonNumber, status) ->
                    tv.seasons?.firstOrNull { it.seasonNumber == seasonNumber }?.let {
                        val availability =
                            when (status) {
                                RequestStatus.PENDING -> {
                                    SeerrAvailability.PENDING
                                }

                                RequestStatus.APPROVED -> {
                                    SeerrAvailability.PROCESSING
                                }

                                RequestStatus.DECLINED -> {
                                    SeerrAvailability.UNKNOWN
                                }

                                // Seerr still holds a failed ask and refuses a second one for the season
                                RequestStatus.FAILURE -> {
                                    SeerrAvailability.PROCESSING
                                }

                                RequestStatus.UNKNOWN,
                                RequestStatus.COMPLETED,
                                -> {
                                    seasonAvailability.getOrDefault(
                                        seasonNumber,
                                        SeerrAvailability.UNKNOWN,
                                    )
                                }
                            }
                        val defaultEditable =
                            availability != SeerrAvailability.AVAILABLE &&
                                availability != SeerrAvailability.PARTIALLY_AVAILABLE &&
                                availability != SeerrAvailability.PROCESSING &&
                                availability != SeerrAvailability.BLOCKLISTED
                        RequestSeason(
                            season = it,
                            status = status,
                            availability = availability,
                            editable = editable.getOrDefault(seasonNumber, defaultEditable),
                        )
                    }
                }
            Timber.v("Got %s seasons, is4k=%s", requestSeasons.size, is4k)
//            requestSeasons.forEach {
//                Timber.v(
//                    "is4k=%s, season %s: availability=%s, status=%s, editable=%s",
//                    is4k,
//                    it.season.seasonNumber,
//                    it.availability,
//                    it.status,
//                    it.editable,
//                )
//            }
            _state.update {
                if (is4k) {
                    it.copy(seasons4k = requestSeasons)
                } else {
                    it.copy(seasons = requestSeasons)
                }
            }
        }

        private suspend fun updateAvailability() {
            val user = userConfig.firstOrNull()
            // Benflix: Jellyfin Enhanced can't delete requests, so no trash button there
            val canCancel =
                !seerrService.api.viaJellyfin &&
                    canUserCancelRequest(
                        user,
                        state.value.tvSeries.successValue
                            ?.mediaInfo
                            ?.requests,
                    )
            val status =
                state.value.tvSeries.successValue
                    ?.mediaInfo
                    .askAvailability()
            val refused = state.value.askedAlready && (status == SeerrAvailability.UNKNOWN || status == SeerrAvailability.DELETED)
            _state.update {
                it.copy(
                    canCancelRequest = canCancel,
                    availability = if (refused) SeerrAvailability.PROCESSING else status,
                    maybeStuck =
                        refused ||
                            it.tvSeries.successValue
                                ?.mediaInfo
                                .askMayBeStuck(),
                )
            }
            if (status == SeerrAvailability.AVAILABLE || status == SeerrAvailability.PARTIALLY_AVAILABLE) {
                viewModelScope.launchIO { checkWholeShow() }
            }
        }

        /**
         * Ben 2026-11-29: Seerr matches seasons by number, so a show filed with other season splits (Demon Slayer's
         * arcs: 4 seasons on Glowfin, 5 on TMDB) looked like it was missing one. When every aired episode is here,
         * the aired seasons count as here and the show as all here.
         */
        private suspend fun checkWholeShow() {
            try {
                val tv =
                    seerrService.api
                        .getRaw("/tv/${item.id}")
                        ?.let {
                            kotlinx.serialization.json.Json
                                .parseToJsonElement(it) as? kotlinx.serialization.json.JsonObject
                        } ?: return
                val jellyfinId = libraryTmdb.keys()["${SeerrItemType.TV.name}-${item.id}"]
                if (showArrival.wholeShowHere(tv, jellyfinId) != true) return
                val aired =
                    com.github.damontecres.wholphin.services.ShowArrival
                        .airedEpisodes(tv)
                        .keys
                _state.update {
                    it.copy(
                        seasonsHere = aired,
                        availability =
                            if (it.availability == SeerrAvailability.PARTIALLY_AVAILABLE) SeerrAvailability.AVAILABLE else it.availability,
                    )
                }
            } catch (ex: CancellationException) {
                throw ex
            } catch (ex: Exception) {
                Timber.d(ex, "Whole show check")
            }
        }

        fun requestOnClick() {
            viewModelScope.launchIO {
                try {
                    val info = helper.getJson("/api/extras/show?tmdb=${item.id}")
                    if (info.optBoolean("known")) {
                        val story = info.optInt("story")
                        val more = info.optInt("nice") + info.optInt("skip")
                        _state.update { it.copy(specials = SpecialsInfo(story, more)) }
                    }
                } catch (ex: CancellationException) {
                    throw ex
                } catch (ex: Exception) {
                    // Older Tower, or the show isn't on Tower yet: the Specials choice just shows Seerr's count
                    Timber.d(ex, "Specials labels")
                }
            }
            viewModelScope.launchIO {
                try {
                    val data = seerrService.getProfilesAndFolders(SeerrItemType.TV)
                    _state.update {
                        it.copy(
                            profileLoading = LoadingState.Success,
                            requestData = data,
                        )
                    }
                } catch (ex: Exception) {
                    Timber.e(ex, "Error getting profiles & folders")
                    showToast(context, "Couldn't get the request choices from Tower. Try again in a minute.")
                    _state.update {
                        it.copy(
                            profileLoading = LoadingState.Success,
                        )
                    }
                }
            }
        }

        fun request(request: TvRequest) {
            if (0 in request.seasons) {
                viewModelScope.launchIO {
                    try {
                        helper.postJson(
                            "/api/extras/want",
                            org.json
                                .JSONObject()
                                .put("tmdb", request.tvId)
                                .put("all", request.allSpecials),
                        )
                    } catch (ex: CancellationException) {
                        throw ex
                    } catch (ex: Exception) {
                        Timber.w(ex, "Tower didn't hear about the Specials ask")
                    }
                }
            }
            viewModelScope.launchIO {
                state.value.tvSeries.successValue?.let { tv ->
                    val currentUserId = seerrServerRepository.currentUserId.first()
                    val currentRequest =
                        tv.mediaInfo?.requests?.firstOrNull {
                            it.status == RequestStatus.PENDING.status &&
                                it.requestedBy?.id == currentUserId
                        }
                    try {
                        if (currentRequest != null) {
                            Timber.v("User has pending request, will update")
                            seerrService.api.requestApi.requestRequestIdPut(
                                requestId = currentRequest.id.toString(),
                                requestRequestIdPutRequest =
                                    RequestRequestIdPutRequest(
                                        is4k = request.is4k,
                                        mediaType = RequestRequestIdPutRequest.MediaType.TV,
                                        seasons = request.seasons,
                                        serverId =
                                            when {
                                                request.profileId == null && request.folder == null -> null
                                                request.is4k -> request.data.server4kId
                                                else -> request.data.serverId
                                            },
                                        profileId = request.profileId,
                                        rootFolder = request.folder,
                                    ),
                            )
                        } else {
                            Timber.v("New request for %s seasons", request.seasons.size)
                            seerrService.api.requestApi.requestPost(
                                RequestPostRequest(
                                    is4k = request.is4k,
                                    mediaId = request.tvId,
                                    mediaType = RequestPostRequest.MediaType.TV,
                                    seasons = request.seasons,
                                    serverId =
                                        when {
                                            request.profileId == null && request.folder == null -> null
                                            request.is4k -> request.data.server4kId
                                            else -> request.data.serverId
                                        },
                                    profileId = request.profileId,
                                    rootFolder = request.folder,
                                    tags = emptyList(),
                                ),
                            )
                        }
                    } catch (ex: CancellationException) {
                        throw ex
                    } catch (ex: Exception) {
                        Timber.e(ex, "Error requesting %s", request.tvId)
                        showToast(context, askFailedWords(ex, "That didn't go through. Try again in a minute."))
                        if (askedAlready(ex)) _state.update { it.copy(askedAlready = true) }
                    }

                    fetchAndSetItem().await()?.let {
                        updateSeasonStatus(it)
                        updateAvailability()
                    }
                }
            }
        }

        fun cancelRequest(id: Int) {
            viewModelScope.launchIO {
                // Benflix: only ever the signed-in user's own request, never someone else's
                ownCancellableRequest(
                    userConfig.firstOrNull(),
                    state.value.tvSeries.successValue
                        ?.mediaInfo
                        ?.requests,
                )?.let {
                    try {
                        seerrService.api.requestApi.requestRequestIdDelete(it.id.toString())
                    } catch (ex: CancellationException) {
                        throw ex
                    } catch (ex: Exception) {
                        Timber.e(ex, "Error requesting %s", id)
                        showToast(context, "That didn't go through. Try again in a minute.")
                    }

                    fetchAndSetItem().await()?.let {
                        updateSeasonStatus(it)
                        updateAvailability()
                    }
                }
            }
        }
    }

data class DiscoverSeriesState(
    val tvSeries: DataLoadingState<TvDetails> = DataLoadingState.Pending,
    val rating: DiscoverRating? = null,
    val seasons: List<RequestSeason> = emptyList(),
    val seasons4k: List<RequestSeason> = emptyList(),
    val trailers: List<Trailer> = emptyList(),
    val people: List<DiscoverItem> = emptyList(),
    val similar: List<DiscoverItem> = emptyList(),
    val recommended: List<DiscoverItem> = emptyList(),
    val canCancelRequest: Boolean = false,
    val profileLoading: LoadingState = LoadingState.Pending,
    val requestData: SeerrRequestData = SeerrRequestData(),
    val availability: SeerrAvailability = SeerrAvailability.UNKNOWN,
    val specials: SpecialsInfo? = null,
    /** Seasons that are all here under another season split (Ben 2026-11-29), so no Ask button for them */
    val seasonsHere: Set<Int> = emptySet(),
    /** Seerr just refused an ask because it holds one already */
    val askedAlready: Boolean = false,
    /** It got a yes, but nothing seems to be getting it */
    val maybeStuck: Boolean = false,
)
