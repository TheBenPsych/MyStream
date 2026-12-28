package com.github.damontecres.wholphin.ui.detail.series

import android.content.Context
import android.widget.Toast
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.github.damontecres.wholphin.data.ChosenStreams
import com.github.damontecres.wholphin.data.ExtrasItem
import com.github.damontecres.wholphin.data.ItemPlaybackRepository
import com.github.damontecres.wholphin.data.ServerRepository
import com.github.damontecres.wholphin.data.model.BaseItem
import com.github.damontecres.wholphin.data.model.DiscoverItem
import com.github.damontecres.wholphin.data.model.ItemPlayback
import com.github.damontecres.wholphin.data.model.Person
import com.github.damontecres.wholphin.data.model.Trailer
import com.github.damontecres.wholphin.preferences.AppPreferences
import com.github.damontecres.wholphin.services.AskKind
import com.github.damontecres.wholphin.services.AskMore
import com.github.damontecres.wholphin.services.BackdropService
import com.github.damontecres.wholphin.services.BenflixAnimeTracks
import com.github.damontecres.wholphin.services.BenflixLibraryTmdb
import com.github.damontecres.wholphin.services.ClickedEpisode
import com.github.damontecres.wholphin.services.DetailsPrefetch
import com.github.damontecres.wholphin.services.EpisodeFacts
import com.github.damontecres.wholphin.services.ExtrasService
import com.github.damontecres.wholphin.services.FavoriteWatchManager
import com.github.damontecres.wholphin.services.FillerService
import com.github.damontecres.wholphin.services.LiveChanges
import com.github.damontecres.wholphin.services.MediaManagementService
import com.github.damontecres.wholphin.services.NavigationManager
import com.github.damontecres.wholphin.services.NextEpisode
import com.github.damontecres.wholphin.services.PeopleFavorites
import com.github.damontecres.wholphin.services.PlaybackPrep
import com.github.damontecres.wholphin.services.SeerrService
import com.github.damontecres.wholphin.services.ServerReportService
import com.github.damontecres.wholphin.services.ShowEpisodes
import com.github.damontecres.wholphin.services.ShowProgress
import com.github.damontecres.wholphin.services.StreamChoiceService
import com.github.damontecres.wholphin.services.TrailerService
import com.github.damontecres.wholphin.services.UserPreferencesService
import com.github.damontecres.wholphin.services.deleteItem
import com.github.damontecres.wholphin.services.loadShowProgress
import com.github.damontecres.wholphin.ui.ItemRowFields
import com.github.damontecres.wholphin.ui.components.RATING_NOT_SAVED
import com.github.damontecres.wholphin.ui.components.SubDub
import com.github.damontecres.wholphin.ui.components.myListNotSaved
import com.github.damontecres.wholphin.ui.components.watchedNotSaved
import com.github.damontecres.wholphin.ui.equalsNotNull
import com.github.damontecres.wholphin.ui.gt
import com.github.damontecres.wholphin.ui.launchDefault
import com.github.damontecres.wholphin.ui.launchIO
import com.github.damontecres.wholphin.ui.letNotEmpty
import com.github.damontecres.wholphin.ui.lt
import com.github.damontecres.wholphin.ui.nav.Destination
import com.github.damontecres.wholphin.ui.showToast
import com.github.damontecres.wholphin.util.ApiRequestPager
import com.github.damontecres.wholphin.util.BlockingList
import com.github.damontecres.wholphin.util.DataLoadingState
import com.github.damontecres.wholphin.util.ExceptionHandler
import com.github.damontecres.wholphin.util.GetEpisodesRequestHandler
import com.github.damontecres.wholphin.util.GetItemsRequestHandler
import com.github.damontecres.wholphin.util.SpecialsOrder
import com.github.damontecres.wholphin.util.WholphinDispatchers
import com.github.damontecres.wholphin.util.launch
import com.github.damontecres.wholphin.util.successValue
import com.google.common.cache.CacheBuilder
import dagger.assisted.Assisted
import dagger.assisted.AssistedFactory
import dagger.assisted.AssistedInject
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Deferred
import kotlinx.coroutines.Job
import kotlinx.coroutines.async
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.launchIn
import kotlinx.coroutines.flow.onEach
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.withContext
import org.jellyfin.sdk.api.client.ApiClient
import org.jellyfin.sdk.api.client.extensions.itemsApi
import org.jellyfin.sdk.api.client.extensions.libraryApi
import org.jellyfin.sdk.api.client.extensions.tvShowsApi
import org.jellyfin.sdk.api.client.extensions.userLibraryApi
import org.jellyfin.sdk.model.api.BaseItemDto
import org.jellyfin.sdk.model.api.BaseItemKind
import org.jellyfin.sdk.model.api.ItemFields
import org.jellyfin.sdk.model.api.ItemSortBy
import org.jellyfin.sdk.model.api.MediaStreamType
import org.jellyfin.sdk.model.api.SortOrder
import org.jellyfin.sdk.model.api.request.GetEpisodesRequest
import org.jellyfin.sdk.model.api.request.GetItemsRequest
import org.jellyfin.sdk.model.api.request.GetSimilarItemsRequest
import timber.log.Timber
import java.util.UUID

@HiltViewModel(assistedFactory = SeriesViewModel.Factory::class)
class SeriesViewModel
    @AssistedInject
    constructor(
        private val api: ApiClient,
        @param:ApplicationContext val context: Context,
        val serverRepository: ServerRepository,
        private val navigationManager: NavigationManager,
        private val itemPlaybackRepository: ItemPlaybackRepository,
        private val favoriteWatchManager: FavoriteWatchManager,
        private val peopleFavorites: PeopleFavorites,
        private val trailerService: TrailerService,
        private val extrasService: ExtrasService,
        val streamChoiceService: StreamChoiceService,
        val serverReportService: ServerReportService,
        private val userPreferencesService: UserPreferencesService,
        private val backdropService: BackdropService,
        private val seerrService: SeerrService,
        private val libraryTmdb: BenflixLibraryTmdb,
        private val mediaManagementService: MediaManagementService,
        private val detailsPrefetch: DetailsPrefetch,
        private val fillerService: FillerService,
        private val playbackPrep: PlaybackPrep,
        @Assisted val seriesId: UUID,
        @Assisted val seasonEpisodeIds: SeasonEpisodeIds?,
        @Assisted val seriesPageType: SeriesPageType,
    ) : ViewModel() {
        @AssistedFactory
        interface Factory {
            fun create(
                seriesId: UUID,
                seasonEpisodeIds: SeasonEpisodeIds?,
                seriesPageType: SeriesPageType,
            ): SeriesViewModel
        }

        private val _state = MutableStateFlow(SeriesState())
        val state: StateFlow<SeriesState> = _state

        val position = MutableStateFlow(SeriesOverviewPosition(0, 0))

        init {
            viewModelScope.launchIO { favoriteWatchManager.loadLoved() }
            viewModelScope.launchIO {
                Timber.v("Start")
                val series =
                    try {
                        (detailsPrefetch.take(seriesId) ?: api.userLibraryApi.getItem(seriesId).content)
                            .let { BaseItem(it) }
                    } catch (ex: CancellationException) {
                        throw ex
                    } catch (ex: Exception) {
                        Timber.e(ex, "Error fetching series %s", seriesId)
                        _state.update { it.copy(series = DataLoadingState.Error(ex)) }
                        return@launchIO
                    }
                viewModelScope.launchDefault {
                    mediaManagementService.collectCanDelete(flowOf(series)) { canDelete ->
                        _state.update { it.copy(canDeleteSeries = canDelete) }
                    }
                }
                // Benflix redesign: the show page draws its own full-screen picture
                if (seriesPageType == SeriesPageType.DETAILS) {
                    backdropService.clearBackdrop()
                } else {
                    backdropService.submit(series, strongGlow = true)
                }
                // Benflix: FILLER / MIXED tags on anime episode cards
                viewModelScope.launchIO { fillerService.load(api, series, serverRepository.currentUser?.id) }
                // Benflix: finale tags, time left and the first episode
                viewModelScope.launchIO { loadProgress(series) }
                _state.update { it.copy(isAdmin = serverRepository.currentUserDto?.policy?.isAdministrator == true) }
                // Benflix: "Mark watched up to here" from a long-press menu, so refresh what's shown
                viewModelScope.launchIO {
                    EpisodeFacts.watchedChanged.collect { changed ->
                        if (changed == seriesId) {
                            loadProgress(series)
                            refresh()
                            state.value.inlineSeasonIndex
                                .takeIf { it >= 0 }
                                ?.let { showSeasonEpisodes(it) }
                        }
                    }
                }
                // Glowfin (S1): marked watched or played on another device (or this one): the page shows it at once
                viewModelScope.launchIO {
                    LiveChanges.changes.collect { change ->
                        // Performance check 2026-12-12 (Z1): only when the change is about THIS show. Every open
                        // show page (the ones behind the page on screen too) used to reload on any change at all.
                        val mine = ShowEpisodes.knownIds(seriesId, serverRepository.currentUser?.id) + seriesId
                        if (!change.touches(mine)) return@collect
                        if (change.library) {
                            // A scan or download keeps sending changes: reload at most once every few minutes
                            val now = System.currentTimeMillis()
                            if (now - lastLibraryReload < LiveChanges.LIBRARY_GAP_MS) return@collect
                            lastLibraryReload = now
                        }
                        ShowEpisodes.forget(seriesId)
                        loadProgress(series)
                        refresh()
                        state.value.inlineSeasonIndex
                            .takeIf { it >= 0 }
                            ?.let { showSeasonEpisodes(it) }
                    }
                }
                // Benflix: get the episode Play will start ready while the page is open
                nextUpJob = lookUpNextUp(series.data)

                // Speed batch 4 (D1/B5): the show page draws its top (picture, name, Play) as soon as the show itself
                // arrives, like Jellyfin's own apps; the seasons and episodes fill in under it when they come
                if (seriesPageType == SeriesPageType.DETAILS) {
                    _state.update { it.copy(series = DataLoadingState.Success(series)) }
                }
                val seasonsDeferred = getSeasons(series, seasonEpisodeIds?.seasonNumber)

                val episodeListDeferred =
                    if (seriesPageType == SeriesPageType.OVERVIEW) {
                        viewModelScope.async(WholphinDispatchers.IO) {
                            if (seasonEpisodeIds != null) {
                                loadEpisodesInternal(
                                    seasonEpisodeIds.seasonId,
                                    seasonEpisodeIds.seasonNumber,
                                    seasonEpisodeIds.episodeId,
                                    seasonEpisodeIds.episodeNumber,
                                )
                            } else {
                                seasonsDeferred.await().firstOrNull()?.let {
                                    loadEpisodesInternal(
                                        it.id,
                                        it.indexNumber,
                                        null,
                                        null,
                                    )
                                } ?: EpisodeList.Error(message = "Could not determine season")
                            }
                        }
                    } else {
                        CompletableDeferred(value = EpisodeList.Loading)
                    }
                val (seasons, episodes) =
                    try {
                        val seasons = seasonsDeferred.await()
                        val episodes = episodeListDeferred.await()
                        seasons to episodes
                    } catch (ex: CancellationException) {
                        throw ex
                    } catch (ex: Exception) {
                        Timber.e(ex, "Exception fetching seasons/episodes for series %s", seriesId)
                        _state.update { it.copy(series = DataLoadingState.Error(ex)) }
                        return@launchIO
                    }
                Timber.v("Done")

                if (seriesPageType == SeriesPageType.OVERVIEW && seasonEpisodeIds != null) {
                    viewModelScope.launchIO {
                        val index =
                            (seasons as? ApiRequestPager<*>)?.let {
                                findIndexByNumberOrIdFast(
                                    targetNum = seasonEpisodeIds.seasonNumber,
                                    targetId = seasonEpisodeIds.seasonId,
                                    list = it,
                                    parentId = null,
                                    parentIndex = null,
                                )
                            } ?: 0
                        Timber.v("Got initial season index: $index")
                        position.update {
                            it.copy(seasonTabIndex = index.coerceAtLeast(0))
                        }
                    }
                    viewModelScope.launchIO {
                        val extras = extrasService.getExtras(seasonEpisodeIds.seasonId)
                        _state.update { it.copy(extras = extras) }
                    }
                }
                val remoteTrailers = trailerService.getRemoteTrailers(series)
                this@SeriesViewModel.position.update {
                    it.copy(
                        episodeRowIndex =
                            (episodes as? EpisodeList.Success)?.initialEpisodeIndex ?: 0,
                    )
                }
                _state.update {
                    it.copy(
                        series = DataLoadingState.Success(series),
                        seasons = seasons,
                        episodes = episodes,
                        trailers = remoteTrailers,
                    )
                }

                if (seriesPageType == SeriesPageType.DETAILS) {
                    viewModelScope.launchIO {
                        trailerService.getLocalTrailers(series).letNotEmpty { localTrailers ->
                            _state.update { it.copy(trailers = localTrailers + remoteTrailers) }
                        }
                    }
                    viewModelScope.launchIO {
                        val people = peopleFavorites.getPeopleFor(series)
                        _state.update { it.copy(people = people) }
                    }
                    viewModelScope.launchIO {
                        val extras = extrasService.getExtras(series.id)
                        _state.update { it.copy(seriesExtras = extras) }
                    }
                    // Benflix: the show's best-rated episodes, to play one straight away
                    viewModelScope.launchIO {
                        try {
                            val faves =
                                api.itemsApi
                                    .getItems(
                                        GetItemsRequest(
                                            enableTotalRecordCount = false,
                                            userId = serverRepository.currentUser?.id,
                                            parentId = seriesId,
                                            recursive = true,
                                            includeItemTypes = listOf(BaseItemKind.EPISODE),
                                            sortBy = listOf(ItemSortBy.COMMUNITY_RATING),
                                            sortOrder = listOf(SortOrder.DESCENDING),
                                            fields = ItemRowFields,
                                            limit = 10,
                                        ),
                                    ).content
                                    .items
                                    .filter { (it.communityRating ?: 0f) > 0f && (it.parentIndexNumber ?: 1) > 0 }
                                    .map { BaseItem(it, true) }
                            if (faves.size >= 5) _state.update { it.copy(fanFavourites = faves) }
                        } catch (ex: CancellationException) {
                            throw ex
                        } catch (ex: Exception) {
                            Timber.w(ex, "Could not load fan favourite episodes")
                        }
                    }
                    if (state.value.similar.isEmpty()) {
                        viewModelScope.launchIO {
                            val similar =
                                api.libraryApi
                                    .getSimilarItems(
                                        GetSimilarItemsRequest(
                                            userId = serverRepository.currentUser?.id,
                                            itemId = seriesId,
                                            fields = ItemRowFields,
                                            limit = 25,
                                        ),
                                    ).content.items
                                    .map { BaseItem(it, true) }
                            _state.update { it.copy(similar = similar) }
                        }
                    }
                    viewModelScope.launchIO {
                        val ask = seerrService.moreToAsk(series) ?: AskMore.EMPTY
                        // Benflix: the real library check (Seerr's own "available" runs behind)
                        val best = libraryTmdb.notOnBenflix(ask.best)
                        val more = libraryTmdb.notOnBenflix(ask.more)
                        _state.update { it.copy(discovered = best, discoveredMore = more, askKind = ask.kind) }
                    }
                    viewModelScope.launchIO {
                        seerrService.active.collectLatest { active ->
                            val tv =
                                if (active) {
                                    try {
                                        seerrService
                                            .getTvSeries(series)
                                            ?.let { seerrService.createDiscoverItem(it) }
                                    } catch (ex: Exception) {
                                        Timber.e(ex)
                                        null
                                    }
                                } else {
                                    null
                                }
                            _state.update { it.copy(discoverSeries = tv) }
                        }
                    }
                }
                mediaManagementService.deletedItemFlow
                    .onEach { deletedItem ->
                        if (deletedItem.item.data.seriesId == seriesId) {
                            Timber.d(
                                "Item %s deleted from series %s",
                                deletedItem.item.id,
                                seriesId,
                            )
                            val seasons = getSeasons(series, seasonEpisodeIds?.seasonNumber).await()
                            _state.update { it.copy(seasons = seasons) }
                        }
                    }.catch { ex ->
                        Timber.e(ex, "Error refreshing after deleted item")
                    }.launchIn(viewModelScope)
            }
        }

        /** When this page last reloaded because of a library change (see [LiveChanges.LIBRARY_GAP_MS]) */
        @Volatile
        private var lastLibraryReload = 0L

        private suspend fun loadProgress(series: BaseItem) {
            val progress = loadShowProgress(api, series.data, serverRepository.currentUser?.id)
            _state.update { it.copy(progress = progress) }
        }

        /** Benflix "Rewatch from the start": plays the first episode from the beginning */
        fun rewatch() {
            val first = state.value.progress?.firstEpisodeId ?: return
            navigationManager.navigateTo(Destination.Playback(first, 0L))
        }

        /** Benflix: the first resume is the page opening, which has just loaded everything */
        private var firstResume = true

        fun onResumePage() {
            state.value.series.successValue?.let { item ->
                // The show page draws its own picture: only the old overview page uses the shared one
                if (seriesPageType == SeriesPageType.OVERVIEW) {
                    viewModelScope.launchDefault { backdropService.submit(item) }
                }
                val returning = !firstResume
                firstResume = false
                // Benflix: something may have been watched since, so find the next episode again. Not on the page's
                // first showing: the page is already looking it up, and the episode from the card you pressed
                // (Continue watching) must not be wiped (Ben 2026-12-07: the button said plain "Play")
                if (returning) {
                    nextUpReady = null
                    pinnedEpisode = null
                    // Back from a video: the shared episode list (Z2) is out of date, so it is asked for once more
                    ShowEpisodes.forget(seriesId)
                    // Coming back from the player, which may still be reporting "stopped"
                    nextUpJob = lookUpNextUp(item.data, RESUME_REFRESH_DELAY_MS)
                }
                viewModelScope.launchIO {
                    if (returning) delay(RESUME_REFRESH_DELAY_MS)
                    loadProgress(item)
                }
                if (returning) {
                    viewModelScope.launchIO {
                        delay(RESUME_REFRESH_DELAY_MS)
                        refreshAfterReturn()
                    }
                }
            }
        }

        /** Benflix: reload what playback may have changed (watched state and resume spots) */
        private suspend fun refreshAfterReturn() {
            try {
                val series =
                    api.userLibraryApi
                        .getItem(seriesId)
                        .content
                        .let(::BaseItem)
                _state.update { it.copy(series = DataLoadingState.Success(series)) }
            } catch (ex: CancellationException) {
                throw ex
            } catch (ex: Exception) {
                Timber.w(ex, "Could not refresh series %s", seriesId)
            }
            state.value.inlineSeasonIndex
                .takeIf { it >= 0 }
                ?.let { showSeasonEpisodes(it) }
            (state.value.episodes as? EpisodeList.Success)?.let { eps ->
                try {
                    (state.value.seasons as? ApiRequestPager<*>)?.refresh()
                    eps.episodes.refresh()
                    _state.update { it.copy(episodes = eps) }
                } catch (ex: CancellationException) {
                    throw ex
                } catch (ex: Exception) {
                    Timber.w(ex, "Could not refresh episodes for %s", seriesId)
                }
            }
        }

        fun refresh() {
            state.value.series.successValue?.let { item ->
                viewModelScope.launchIO {
                    (state.value.seasons as? ApiRequestPager<*>)?.refresh()
                }
            }
        }

        private fun getSeasons(
            series: BaseItem,
            seasonNum: Int?,
        ): Deferred<List<BaseItem?>> =
            viewModelScope.async(WholphinDispatchers.IO) {
                Timber.v("getSeasons for %s", series.id)
                val request =
                    GetItemsRequest(
                        parentId = series.id,
                        recursive = false,
                        includeItemTypes = listOf(BaseItemKind.SEASON),
                        sortBy = listOf(ItemSortBy.INDEX_NUMBER),
                        sortOrder = listOf(SortOrder.ASCENDING),
                        enableUserData = seriesPageType == SeriesPageType.DETAILS,
                        fields =
                            if (seriesPageType == SeriesPageType.DETAILS) {
                                listOf(
                                    ItemFields.PRIMARY_IMAGE_ASPECT_RATIO,
                                    ItemFields.CAN_DELETE,
                                    // Season buttons show how much of each season you've watched
                                    ItemFields.CHILD_COUNT,
                                )
                            } else {
                                listOf(
                                    ItemFields.CAN_DELETE,
                                )
                            },
                    )
                val pager =
                    ApiRequestPager(
                        api,
                        request,
                        GetItemsRequestHandler,
                        viewModelScope,
                        pageSize = 20,
                    ).init(seasonNum ?: 0)
                pager
            }

        private suspend fun loadEpisodesInternal(
            seasonId: UUID,
            seasonNum: Int?,
            episodeId: UUID?,
            episodeNumber: Int?,
        ): EpisodeList {
            val request =
                GetEpisodesRequest(
                    seriesId = seriesId,
                    seasonId = seasonId,
                    sortBy = ItemSortBy.INDEX_NUMBER,
                    fields =
                        listOf(
                            ItemFields.MEDIA_SOURCES,
                            ItemFields.MEDIA_SOURCE_COUNT,
                            ItemFields.OVERVIEW,
                            ItemFields.CUSTOM_RATING,
                            ItemFields.PRIMARY_IMAGE_ASPECT_RATIO,
                            ItemFields.CAN_DELETE,
                            ItemFields.PARENT_ID,
                        ),
                )
            Timber.v(
                "loadEpisodesInternal: episodeId=%s, episodeNumber=%s",
                episodeId,
                episodeNumber,
            )
            // Performance check 2026-12-12 (Z4): these episodes come with their full file details (every video,
            // sound and subtitle track), which the page needs for the episode in focus. 100 at a time made a
            // season several times heavier than what's on screen; now 25 at a time, more as you move along.
            val pager = ApiRequestPager(api, request, GetEpisodesRequestHandler, viewModelScope, pageSize = EPISODE_PAGE)
            pager.init(episodeNumber ?: 0)
            val initialIndex =
                if (episodeId != null || episodeNumber != null) {
                    findIndexByNumberOrIdFast(
                        targetNum = episodeNumber,
                        targetId = episodeId,
                        list = pager,
                        parentId = seasonId,
                        parentIndex = seasonNum,
                    ).coerceAtLeast(0)
                } else {
                    // Force the first page to be fetched
                    if (pager.isNotEmpty()) {
                        pager.getBlocking(0)
                    }
                    0
                }
            Timber.v("Loaded ${pager.size} episodes for season $seasonId, initialIndex=$initialIndex")
            return EpisodeList.Success(seasonId, pager, initialIndex)
        }

        /** The episode row starts on the episode whose card opened the page (holiday row, Search, Keep watching) */
        fun landOn(episodeId: UUID?) {
            if (episodeId != null) _state.update { it.copy(landEpisodeId = episodeId) }
        }

        /**
         * Netflix-style episode list on the show page: load the episodes of the season at [index]
         */
        fun showSeasonEpisodes(index: Int) {
            val season = state.value.seasons.getOrNull(index) ?: return
            _state.update { it.copy(inlineSeasonIndex = index) }
            viewModelScope.launchIO(ExceptionHandler()) {
                val fields =
                    listOf(
                        ItemFields.OVERVIEW,
                        ItemFields.PRIMARY_IMAGE_ASPECT_RATIO,
                    )
                // Benflix: no sort here, so Jellyfin keeps specials where they aired inside the season
                val request =
                    GetEpisodesRequest(
                        seriesId = seriesId,
                        seasonId = season.id,
                        fields = fields,
                    )
                val placed =
                    season.indexNumber?.let { number ->
                        SpecialsOrder.seasonWithSpecials(api, seriesId, number, fields)
                    }
                val episodes =
                    (
                        placed ?: api.tvShowsApi
                            .getEpisodes(request)
                            .content.items
                    ).map { BaseItem(it) }
                _state.update {
                    if (it.inlineSeasonIndex == index) it.copy(inlineEpisodes = episodes) else it
                }
            }
        }

        fun loadEpisodes(
            seasonId: UUID,
            seasonNum: Int?,
        ) {
            val currentEpisodes = (state.value.episodes as? EpisodeList.Success)
            if (currentEpisodes == null || currentEpisodes.seasonId != seasonId) {
                _state.update {
                    it.copy(
                        peopleInEpisode = PeopleInItem(),
                        episodes = EpisodeList.Loading,
                        extras = emptyList(),
                    )
                }
            }
            viewModelScope.launchIO(ExceptionHandler(true)) {
                val episodes =
                    try {
                        loadEpisodesInternal(seasonId, seasonNum, null, null)
                    } catch (e: Exception) {
                        Timber.e(e, "Error loading episodes for $seriesId for season $seasonId")
                        EpisodeList.Error(e)
                    }
                _state.update { it.copy(episodes = episodes) }
            }
            viewModelScope.launchIO {
                val extras = extrasService.getExtras(seasonId)
                _state.update { it.copy(extras = extras) }
            }
        }

        /** Easier to use 21: a save that didn't reach Tower says so (it used to stay quiet), then stops as before */
        private suspend fun saying(
            words: String,
            save: suspend () -> Unit,
        ) {
            try {
                save()
            } catch (ex: CancellationException) {
                throw ex
            } catch (ex: Exception) {
                showToast(context, words)
                throw ex
            }
        }

        fun setWatched(
            itemId: UUID,
            played: Boolean,
            listIndex: Int?,
        ) = viewModelScope.launch(WholphinDispatchers.IO + ExceptionHandler()) {
            saying(watchedNotSaved(played)) { favoriteWatchManager.setWatched(itemId, played) }
            ShowEpisodes.forget(seriesId)
            listIndex?.let {
                refreshEpisode(itemId, listIndex)
            }
        }

        private fun updateSeries() {
            viewModelScope.launchIO {
                try {
                    val series =
                        api.userLibraryApi
                            .getItem(seriesId)
                            .content
                            .let(::BaseItem)
                    _state.update { it.copy(series = DataLoadingState.Success(series)) }
                    viewModelScope.launchIO {
                        val people = peopleFavorites.getPeopleFor(series)
                        _state.update { it.copy(people = people) }
                    }
                    viewModelScope.launchIO {
                        val seasons = getSeasons(series, null).await()
                        _state.update { it.copy(seasons = seasons) }
                    }
                } catch (ex: Exception) {
                    Timber.e(ex, "Error updating series")
                    showToast(context, "Saved, but this page didn't refresh. Go back and open it again.")
                }
            }
        }

        fun setFavorite(
            itemId: UUID,
            favorite: Boolean,
            listIndex: Int?,
        ) = viewModelScope.launch(ExceptionHandler() + WholphinDispatchers.IO) {
            saying(myListNotSaved(favorite)) { favoriteWatchManager.setFavorite(itemId, favorite) }
            if (listIndex != null) {
                refreshEpisode(itemId, listIndex)
            } else {
                updateSeries()
            }
        }

        fun setLikes(
            itemId: UUID,
            likes: Boolean?,
            loved: Boolean,
        ) = viewModelScope.launch(ExceptionHandler() + WholphinDispatchers.IO) {
            saying(RATING_NOT_SAVED) { favoriteWatchManager.setLikes(itemId, likes, loved) }
            updateSeries()
        }

        fun setSeasonWatched(
            seasonId: UUID,
            played: Boolean,
        ) = viewModelScope.launch(WholphinDispatchers.IO + ExceptionHandler()) {
            setWatched(seasonId, played, null)
            updateSeries()
        }

        /** Benflix: the season page's "Mark season watched", then shows the ticks on every episode */
        fun markSeasonWatched(
            seasonId: UUID,
            seasonNum: Int?,
            played: Boolean,
        ) = viewModelScope.launch(WholphinDispatchers.IO + ExceptionHandler()) {
            favoriteWatchManager.setWatched(seasonId, played)
            ShowEpisodes.forget(seriesId)
            val episodes =
                try {
                    loadEpisodesInternal(seasonId, seasonNum, null, null)
                } catch (ex: CancellationException) {
                    throw ex
                } catch (ex: Exception) {
                    Timber.w(ex, "Could not reload season %s", seasonId)
                    null
                }
            if (episodes != null) _state.update { it.copy(episodes = episodes) }
            updateSeries()
        }

        fun setWatchedSeries(played: Boolean) =
            viewModelScope.launch(ExceptionHandler() + WholphinDispatchers.IO) {
                favoriteWatchManager.setWatched(seriesId, played)
                ShowEpisodes.forget(seriesId)
                updateSeries()
            }

        fun refreshEpisode(
            itemId: UUID,
            listIndex: Int,
        ) = viewModelScope.launch(ExceptionHandler() + WholphinDispatchers.IO) {
            val eps = state.value.episodes
            if (eps is EpisodeList.Success) {
                eps.episodes.refreshItem(listIndex, itemId)
                _state.update { it.copy(episodes = eps) }
            }
            // Kind of hack to ensure the backdrop is reloaded if needed
            if (seriesPageType == SeriesPageType.OVERVIEW) {
                state.value.series.successValue
                    ?.let { backdropService.submit(it) }
            }
        }

        /** Benflix: the next-up episode found when the page opened */
        @Volatile private var nextUpReady: BaseItemDto? = null

        /** The lookup of the next episode under way (Play waits for it instead of asking again) */
        @Volatile private var nextUpJob: Deferred<BaseItemDto?>? = null

        /** Ben 2026-12-19: the episode picked on its own (holiday row), which Play names instead of the next one */
        @Volatile private var pinnedEpisode: BaseItemDto? = null

        /** The page has its own answer, so a card's episode no longer applies */
        @Volatile private var nextUpChecked = false

        private fun lookUpNextUp(
            series: BaseItemDto,
            wait: Long = 0L,
        ): Deferred<BaseItemDto?> =
            viewModelScope.async(ExceptionHandler() + WholphinDispatchers.IO) {
                if (wait > 0) delay(wait)
                val looked = findNextUp()
                // Ben 2026-12-19: an episode picked from the holiday row stays the one Play names
                val found = pinnedEpisode ?: looked
                if (found != null) {
                    nextUpChecked = true
                    prepareNextUp(found, series)
                }
                found
            }

        /**
         * Ben 2026-12-07: opened from a Continue watching card, Play names that episode ("Resume S2 · E5") and plays
         * it at once, instead of saying "Play" until the page has worked it out again. The page's own lookup still
         * runs and wins if it finds a different episode.
         */
        fun startFrom(episode: BaseItemDto) {
            if (nextUpChecked || episode.seriesId != seriesId) return
            nextUpReady = episode
            ClickedEpisode.playLabel(episode)?.let { label -> _state.update { it.copy(nextUpLabel = label, nextUp = episode) } }
        }

        /**
         * Ben 2026-12-19: an episode picked on its own (a Christmas special in the holiday row) opened the page, so Play
         * names and plays that episode whatever the show's next episode is, until you come back from watching
         */
        fun pinStart(episode: BaseItemDto) {
            if (episode.seriesId != seriesId) return
            pinnedEpisode = episode
            nextUpReady = episode
            ClickedEpisode.playLabel(episode)?.let { label -> _state.update { it.copy(nextUpLabel = label, nextUp = episode) } }
            val series = state.value.series.successValue
            if (nextUpChecked && series != null) {
                viewModelScope.launchIO { prepareNextUp(episode, series.data) }
            }
        }

        /** Keep the next episode ready to play, and read SUB / DUB from it on anime */
        private suspend fun prepareNextUp(
            episode: BaseItemDto,
            series: BaseItemDto,
        ) {
            nextUpReady = episode
            // Benflix look A: the show page's Play button names the episode ("Resume S2 · E4", "Play Mugen Train")
            _state.update { it.copy(nextUpLabel = ClickedEpisode.playLabel(episode), nextUp = episode) }
            val full =
                try {
                    api.userLibraryApi.getItem(episode.id).content
                } catch (ex: CancellationException) {
                    throw ex
                } catch (ex: Exception) {
                    Timber.v(ex, "Could not get %s", episode.id)
                    return
                }
            playbackPrep.hold(full)
            if (BenflixAnimeTracks.isAnime(series)) {
                _state.update { it.copy(subDub = SubDub.label(full)) }
            }
        }

        private suspend fun findNextUp(): BaseItemDto? {
            // Benflix: go by episode order (in progress, else the next unwatched after the last watched)
            NextEpisode.find(api, seriesId, serverRepository.currentUser?.id, shared = true)?.let { return it }
            val result by api.tvShowsApi.getNextUp(seriesId = seriesId)
            return result.items.firstOrNull() ?: api.tvShowsApi
                .getEpisodes(
                    seriesId,
                    limit = 1,
                ).content.items
                .firstOrNull()
        }

        /**
         * Play whichever episode is next up for series or else the first episode
         */
        fun playNextUp() {
            viewModelScope.launch(ExceptionHandler() + WholphinDispatchers.IO) {
                // The episode the button names; while the page is still working it out, wait for that answer
                // instead of asking a second time (Ben 2026-12-07)
                val pending =
                    try {
                        nextUpJob?.await()
                    } catch (ex: CancellationException) {
                        throw ex
                    } catch (ex: Exception) {
                        Timber.w(ex, "Next episode lookup failed")
                        null
                    }
                val nextUp = nextUpReady ?: pending ?: findNextUp()
                nextUpReady = null
                if (nextUp != null) {
                    withContext(WholphinDispatchers.Main) {
                        navigateTo(Destination.Playback(BaseItem(nextUp)))
                    }
                } else {
                    showToast(
                        context,
                        "Could not find an episode to play",
                        Toast.LENGTH_SHORT,
                    )
                }
            }
        }

        fun navigateTo(destination: Destination) {
            navigationManager.navigateTo(destination)
        }

        private var chosenStreamsJob: Job? = null

        fun lookUpChosenTracks(
            itemId: UUID,
            item: BaseItem,
        ) {
            chosenStreamsJob?.cancel()
            chosenStreamsJob =
                viewModelScope.launchIO {
                    val result =
                        itemPlaybackRepository.getSelectedTracks(
                            itemId,
                            item,
                            userPreferencesService.getCurrent(),
                        )
                    _state.update { it.copy(chosenStreams = result) }
                }
        }

        fun savePlayVersion(
            item: BaseItem,
            sourceId: UUID,
        ) {
            viewModelScope.launchIO {
                val prefs = userPreferencesService.getCurrent()
                val result = itemPlaybackRepository.savePlayVersion(item.id, sourceId)
                val chosen =
                    result?.let {
                        itemPlaybackRepository.getChosenItemFromPlayback(item, result, prefs)
                    }
                _state.update { it.copy(chosenStreams = chosen) }
            }
        }

        fun saveTrackSelection(
            item: BaseItem,
            itemPlayback: ItemPlayback?,
            trackIndex: Int,
            type: MediaStreamType,
        ) {
            viewModelScope.launchIO {
                val prefs = userPreferencesService.getCurrent()
                val result =
                    itemPlaybackRepository.saveTrackSelection(
                        item = item,
                        itemPlayback = itemPlayback,
                        trackIndex = trackIndex,
                        type = type,
                    )
                val chosen = itemPlaybackRepository.getChosenItemFromPlayback(item, result, prefs)
                _state.update { it.copy(chosenStreams = chosen) }
            }
        }

        private var peopleInEpisodeJob: Job? = null
        private val peopleInEpisodeCache =
            CacheBuilder
                .newBuilder()
                .maximumSize(25)
                .build<UUID, Deferred<PeopleInItem>>()

        suspend fun lookupPeopleInEpisode(item: BaseItem) {
            peopleInEpisodeJob?.cancel()
            if (state.value.peopleInEpisode.itemId != item.id) {
                _state.update { it.copy(peopleInEpisode = PeopleInItem()) }
                val result =
                    peopleInEpisodeCache
                        .get(item.id) {
                            viewModelScope.async(WholphinDispatchers.IO) {
                                val list =
                                    api.userLibraryApi
                                        .getItem(item.id)
                                        .content.people
                                        ?.map { Person.fromDto(context, it, api) }
                                        .orEmpty()

                                PeopleInItem(item.id, list)
                            }
                        }
                peopleInEpisodeJob =
                    viewModelScope.launch(ExceptionHandler()) {
                        delay(250)
                        val peopleInEpisode = result.await()
                        _state.update { it.copy(peopleInEpisode = peopleInEpisode) }
                    }
            }
        }

        fun clearChosenStreams(
            item: BaseItem,
            chosenStreams: ChosenStreams?,
        ) {
            viewModelScope.launchIO {
                itemPlaybackRepository.deleteChosenStreams(chosenStreams)
                lookUpChosenTracks(item.id, item)
            }
        }

        fun deleteItem(item: BaseItem) {
            deleteItem(context, mediaManagementService, item) {
                viewModelScope.launchDefault {
                    if (item.type == BaseItemKind.SERIES) {
                        navigationManager.goBack()
                    } else if (seriesPageType == SeriesPageType.DETAILS) {
                        state.value.series.successValue?.let { series ->
                            val seasons = getSeasons(series, null).await()
                            if (seasons.isEmpty()) {
                                navigationManager.goBack()
                            } else {
                                _state.update { it.copy(seasons = seasons) }
                            }
                        }
                    } else {
                        position.value.let { (_, episodeIndex) ->
                            val eps = state.value.episodes as? EpisodeList.Success
                            if (eps != null) {
                                val pager = eps.episodes
                                val lastIndex = pager.lastIndex
                                pager.refreshPagesAfter(episodeIndex)
                                if (pager.isEmpty()) {
                                    navigationManager.goBack()
                                } else {
                                    if (episodeIndex == lastIndex) {
                                        // Deleted last episode, so need to move left
                                        _state.update {
                                            it.copy(
                                                episodes =
                                                    EpisodeList.Success(
                                                        eps.seasonId,
                                                        pager,
                                                        episodeIndex - 1,
                                                    ),
                                            )
                                        }
                                        position.update { it.copy(episodeRowIndex = episodeIndex - 1) }
                                    } else {
                                        _state.update {
                                            it.copy(
                                                episodes =
                                                    EpisodeList.Success(
                                                        eps.seasonId,
                                                        pager,
                                                        episodeIndex,
                                                    ),
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }

        suspend fun canDelete(item: BaseItem): Boolean = mediaManagementService.canDelete(item)

        fun canDelete(
            item: BaseItem,
            appPreferences: AppPreferences,
        ): Boolean = mediaManagementService.canDelete(item, appPreferences)
    }

/** Benflix: wait for the player to finish reporting before re-reading progress */
private const val RESUME_REFRESH_DELAY_MS = 1_000L

/** Episodes fetched at a time on the season page (they carry full file details, see Z4) */
private const val EPISODE_PAGE = 25

sealed interface EpisodeList {
    data object Loading : EpisodeList

    data class Error(
        val message: String? = null,
        val exception: Throwable? = null,
    ) : EpisodeList {
        constructor(exception: Throwable) : this(null, exception)
    }

    data class Success(
        val seasonId: UUID,
        val episodes: ApiRequestPager<GetEpisodesRequest>,
        val initialEpisodeIndex: Int,
    ) : EpisodeList
}

data class PeopleInItem(
    val itemId: UUID? = null,
    val people: List<Person> = listOf(),
)

enum class SeriesPageType {
    DETAILS,
    OVERVIEW,
}

private fun checkNumberOrId(
    targetNum: Int?,
    targetId: UUID?,
    indexNumber: Int?,
    id: UUID?,
): Boolean = equalsNotNull(targetId, id) || equalsNotNull(indexNumber, targetNum)

private fun checkParent(
    parentId: UUID?,
    parentIndex: Int?,
    item: BaseItem?,
) = if (parentId != null || parentIndex != null) {
    equalsNotNull(parentId, item?.data?.parentId) ||
        equalsNotNull(parentIndex, item?.data?.parentIndexNumber)
} else {
    true
}

/**
 * Find the index in the [list] where the item's `indexNumber`==[targetNum] or `id`==[targetId]
 *
 * If the list is smaller than its page size, then the entire dataset is cached and
 * [BlockingList.indexOfBlocking] is used, otherwise this function calls [findIndexByNumberOrId]
 */
suspend fun findIndexByNumberOrIdFast(
    targetNum: Int?,
    targetId: UUID?,
    list: ApiRequestPager<*>,
    parentId: UUID?,
    parentIndex: Int?,
): Int =
    if (list.size <= list.pageSize) {
        Timber.v("Using findIndexByNumberOrIdFast indexOfBlocking method")
        list.indexOfBlocking {
            checkNumberOrId(targetNum, targetId, it?.indexNumber, it?.id) &&
                checkParent(parentId, parentIndex, it)
        }
    } else {
        findIndexByNumberOrId(
            targetNum,
            targetId,
            list as BlockingList<BaseItem?>,
            parentId,
            parentIndex,
        )
    }

/**
 * Find the index in the [list] where the item's `indexNumber`==[targetNum] or `id`==[targetId]
 *
 * This is necessary in cases where items are missing. E.g. if looking for episode 4 but
 * episodes 2 & 3 is missing, then the index in the list for episode 4 will be `1`.
 *
 * @param targetNum the 1-index season or episode number
 * @param targetId the season or episode ID
 *
 * @return the index within [list] that matches, or zero if no match is found
 */
suspend fun findIndexByNumberOrId(
    targetNum: Int?,
    targetId: UUID?,
    list: BlockingList<BaseItem?>,
    parentId: UUID? = null,
    parentIndex: Int? = null,
): Int {
    Timber.v("Using findIndexByNumberOrId")
    // Adjust for 1-based numbers
    val listIndex = targetNum?.minus(1)?.coerceAtLeast(0)
    val index =
        if (targetId != null && (targetNum == null || listIndex !in list.indices)) {
            // No hint info, so have to check everything
            list
                .indexOfBlocking {
                    checkNumberOrId(targetNum, targetId, it?.indexNumber, it?.id)
                }.coerceAtLeast(0)
        } else if (listIndex != null && listIndex in list.indices) {
            searchList(listIndex, targetNum, targetId, list, parentId, parentIndex)
        } else {
            0
        }
    return index
}

private suspend fun searchList(
    listIndex: Int,
    targetNum: Int,
    targetId: UUID?,
    list: BlockingList<BaseItem?>,
    parentId: UUID?,
    parentIndex: Int?,
): Int {
    var index = listIndex
    var item = list.getBlocking(index)
    if ((parentId != null || parentIndex != null) && !checkParent(parentId, parentIndex, item)) {
        var leftIndex = listIndex - 1
        var rightIndex = listIndex + 1
        // Search before & after to find an episode with the right parent
        while (leftIndex in list.indices || rightIndex in list.indices) {
            if (leftIndex in list.indices) {
                val left = list.getBlocking(leftIndex)
                if (checkParent(parentId, parentIndex, left)) {
                    index = leftIndex
                    break
                }
            }
            if (rightIndex in list.indices) {
                val right = list.getBlocking(rightIndex)
                if (checkParent(parentId, parentIndex, right)) {
                    index = rightIndex
                    break
                }
            }
            leftIndex--
            rightIndex++
        }
        // Search for the right episode starting from this new one
        item = list.getBlocking(index)
    }
    val num = item?.indexNumber
    if (num.lt(targetNum)) {
        for (i in listIndex + 1 until list.size) {
            val item = list.getBlocking(i)
            if (checkNumberOrId(targetNum, targetId, item?.indexNumber, item?.id) &&
                checkParent(parentId, parentIndex, item)
            ) {
                return i
            }
        }
        return 0
    } else if (num.gt(targetNum)) {
        for (i in listIndex - 1 downTo 0) {
            val item = list.getBlocking(i)
            if (checkNumberOrId(targetNum, targetId, item?.indexNumber, item?.id) &&
                checkParent(parentId, parentIndex, item)
            ) {
                return i
            }
        }
        return 0
    } else if (checkNumberOrId(targetNum, targetId, item?.indexNumber, item?.id) &&
        checkParent(parentId, parentIndex, item)
    ) {
        return index
    } else {
        return list
            .indexOfBlocking {
                checkNumberOrId(targetNum, targetId, it?.indexNumber, it?.id) &&
                    checkParent(parentId, parentIndex, item)
            }.coerceAtLeast(0)
    }
}

data class SeriesState(
    val series: DataLoadingState<BaseItem> = DataLoadingState.Pending,
    val seasons: List<BaseItem?> = emptyList(),
    val episodes: EpisodeList = EpisodeList.Loading,
    val trailers: List<Trailer> = emptyList(),
    val extras: List<ExtrasItem> = emptyList(),
    /** The show's own Bonus videos (extras holds the open season's) */
    val seriesExtras: List<ExtrasItem> = emptyList(),
    val people: List<Person> = emptyList(),
    val similar: List<BaseItem> = emptyList(),
    // Benflix: best-rated episodes
    val fanFavourites: List<BaseItem> = emptyList(),
    /** Benflix: "SUB", "DUB" or "SUB | DUB" on anime */
    val subDub: String? = null,
    val canDeleteSeries: Boolean = false,
    val peopleInEpisode: PeopleInItem = PeopleInItem(),
    val discovered: List<DiscoverItem> = emptyList(),
    /** Benflix "Ask for similar" tab: popular titles of the same kind, after [discovered]'s closest matches */
    val discoveredMore: List<DiscoverItem> = emptyList(),
    val askKind: AskKind = AskKind.LIVE,
    val discoverSeries: DiscoverItem? = null,
    val chosenStreams: ChosenStreams? = null,
    val inlineSeasonIndex: Int = -1,
    val inlineEpisodes: List<BaseItem> = emptyList(),
    /** Ben 2026-12-19: the episode card that opened the page; the episode row starts on it */
    val landEpisodeId: UUID? = null,
    /** Benflix: how much is left to watch, and the first episode for Rewatch */
    val progress: ShowProgress? = null,
    /** Benflix: the Jellyfin user is an admin (shows "Wrong match? Fix it") */
    val isAdmin: Boolean = false,
    /** Benflix look A: "Resume S2 · E4" on the show page's Play button */
    val nextUpLabel: String? = null,
    /** The episode Play starts, for the big line at the top ("22 minutes left") */
    val nextUp: BaseItemDto? = null,
)
