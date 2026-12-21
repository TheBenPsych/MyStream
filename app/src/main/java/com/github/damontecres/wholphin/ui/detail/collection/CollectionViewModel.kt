package com.github.damontecres.wholphin.ui.detail.collection

import android.content.Context
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.github.damontecres.wholphin.api.seerr.model.RequestPostRequest
import com.github.damontecres.wholphin.data.ServerRepository
import com.github.damontecres.wholphin.data.model.BaseItem
import com.github.damontecres.wholphin.data.model.DiscoverItem
import com.github.damontecres.wholphin.data.model.SeerrAvailability
import com.github.damontecres.wholphin.data.model.SeerrItemType
import com.github.damontecres.wholphin.services.FavoriteWatchManager
import com.github.damontecres.wholphin.services.KidsMode
import com.github.damontecres.wholphin.services.MediaManagementService
import com.github.damontecres.wholphin.services.NavigationManager
import com.github.damontecres.wholphin.services.SeerrService
import com.github.damontecres.wholphin.services.deleteItem
import com.github.damontecres.wholphin.ui.SlimItemFields
import com.github.damontecres.wholphin.ui.detail.discover.str
import com.github.damontecres.wholphin.ui.launchIO
import com.github.damontecres.wholphin.ui.nav.Destination
import com.github.damontecres.wholphin.ui.showToast
import com.github.damontecres.wholphin.util.DataLoadingState
import dagger.assisted.Assisted
import dagger.assisted.AssistedFactory
import dagger.assisted.AssistedInject
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.jsonObject
import org.jellyfin.sdk.api.client.ApiClient
import org.jellyfin.sdk.api.client.extensions.itemsApi
import org.jellyfin.sdk.api.client.extensions.userLibraryApi
import org.jellyfin.sdk.model.api.ImageType
import org.jellyfin.sdk.model.api.ItemFields
import org.jellyfin.sdk.model.api.ItemSortBy
import org.jellyfin.sdk.model.api.SortOrder
import org.jellyfin.sdk.model.api.request.GetItemsRequest
import timber.log.Timber
import java.time.LocalDate
import java.util.UUID

/** One spot in a collection: something you have ([item]) or a movie that isn't on Glowfin yet ([missing]) */
data class CollectionPart(
    val date: LocalDate?,
    val item: BaseItem? = null,
    val missing: DiscoverItem? = null,
)

data class CollectionState(
    val loading: DataLoadingState<BaseItem> = DataLoadingState.Pending,
    /** Everything in it that's on Glowfin, oldest first */
    val items: List<BaseItem> = emptyList(),
    /** The movies of the set that aren't on Glowfin (asked for and not out yet ones too) */
    val missing: List<DiscoverItem> = emptyList(),
    val canDelete: Boolean = false,
) {
    /** Yours and the missing ones together, oldest first (a missing one without a date goes last) */
    val parts: List<CollectionPart> by lazy {
        collectionOrder(
            items.map { CollectionPart(date = it.outOn(), item = it) } +
                missing.map { CollectionPart(date = it.releaseDate, missing = it) },
        )
    }

    /** The missing ones you could ask for right now: out, and nobody asked yet */
    fun canAsk(today: LocalDate = LocalDate.now()): List<DiscoverItem> = missing.filter { it.canAskFor(today) }
}

private fun BaseItem.outOn(): LocalDate? =
    data.premiereDate?.toLocalDate()
        ?: data.productionYear?.let { LocalDate.of(it, 1, 1) }

/** Oldest first; no date goes last */
internal fun collectionOrder(parts: List<CollectionPart>): List<CollectionPart> = parts.sortedBy { it.date ?: LocalDate.MAX }

internal fun DiscoverItem.isOut(today: LocalDate = LocalDate.now()): Boolean = releaseDate?.isAfter(today) == false

/** Out, and nobody asked for it yet */
internal fun DiscoverItem.canAskFor(today: LocalDate = LocalDate.now()): Boolean =
    isOut(today) &&
        (availability == SeerrAvailability.UNKNOWN || availability == SeerrAvailability.DELETED)

/**
 * Where Play starts (Idea Box 31): the half-watched one first, else the first one you haven't seen, else the first.
 */
internal fun collectionNext(items: List<BaseItem>): BaseItem? =
    items.firstOrNull { (it.data.userData?.playbackPositionTicks ?: 0L) > 0L && !it.played }
        ?: items.firstOrNull { !it.played }
        ?: items.firstOrNull()

/** A collection's page (full check 2E, Ben 2026-12-21): the collection, what's in it, and the movies still missing */
@HiltViewModel(assistedFactory = CollectionViewModel.Factory::class)
class CollectionViewModel
    @AssistedInject
    constructor(
        @param:ApplicationContext private val context: Context,
        private val api: ApiClient,
        private val serverRepository: ServerRepository,
        private val navigationManager: NavigationManager,
        private val mediaManagementService: MediaManagementService,
        private val favoriteWatchManager: FavoriteWatchManager,
        private val seerrService: SeerrService,
        @Assisted private val itemId: UUID,
    ) : ViewModel() {
        @AssistedFactory
        interface Factory {
            fun create(itemId: UUID): CollectionViewModel
        }

        private val _state = MutableStateFlow(CollectionState())
        val state: StateFlow<CollectionState> = _state

        init {
            viewModelScope.launchIO {
                try {
                    load()
                } catch (ex: CancellationException) {
                    throw ex
                } catch (ex: Exception) {
                    Timber.e(ex, "Error getting collection %s", itemId)
                    _state.update { it.copy(loading = DataLoadingState.Error(ex)) }
                    return@launchIO
                }
                loadMissing()
            }
        }

        private suspend fun load() {
            val userId = serverRepository.currentUser?.id
            val collection = BaseItem(api.userLibraryApi.getItem(itemId, userId).content, false)
            val items =
                api.itemsApi
                    .getItems(
                        GetItemsRequest(
                            userId = userId,
                            parentId = itemId,
                            recursive = false,
                            enableTotalRecordCount = false,
                            sortBy = listOf(ItemSortBy.PREMIERE_DATE, ItemSortBy.PRODUCTION_YEAR, ItemSortBy.SORT_NAME),
                            sortOrder = listOf(SortOrder.ASCENDING),
                            fields = SlimItemFields + ItemFields.PROVIDER_IDS,
                        ),
                    ).content
                    .items
                    .map { BaseItem(it, false) }
            val canDelete = mediaManagementService.canDelete(collection)
            _state.update {
                it.copy(
                    loading = DataLoadingState.Success(collection),
                    items = items,
                    canDelete = canDelete,
                )
            }
        }

        /** The other movies of the set, from Seerr's list. Never in Kids, and only when requests are set up. */
        private suspend fun loadMissing() {
            try {
                if (KidsMode.isActive || !seerrService.active.first()) return
                val state = _state.value
                val ids = (state.loading as? DataLoadingState.Success)?.data?.data?.providerIds
                val tmdb = ids?.get("Tmdb") ?: ids?.get("TmdbCollection") ?: return
                val json = seerrService.api.getRaw("/collection/$tmdb")?.let { Json.parseToJsonElement(it).jsonObject } ?: return
                val here =
                    state.items
                        .mapNotNull {
                            it.data.providerIds
                                ?.get("Tmdb")
                                ?.toIntOrNull()
                        }.toSet()
                val missing =
                    (json["parts"] as? JsonArray)
                        .orEmpty()
                        .mapNotNull { (it as? JsonObject)?.let { part -> missingPart(part) } }
                        // (4 and 5 are on Glowfin already, only not in this collection)
                        .filter { it.id !in here && it.availability.status !in 4..5 }
                _state.update { it.copy(missing = missing) }
            } catch (ex: CancellationException) {
                throw ex
            } catch (ex: Exception) {
                Timber.w(ex, "Could not check what's missing from collection %s", itemId)
            }
        }

        private suspend fun missingPart(part: JsonObject): DiscoverItem? {
            val id = part["id"].str()?.toIntOrNull() ?: return null
            val title = part["title"].str() ?: part["name"].str() ?: return null
            val status = (part["mediaInfo"] as? JsonObject)?.get("status").str()?.toIntOrNull()
            return DiscoverItem(
                id = id,
                type = SeerrItemType.MOVIE,
                title = title,
                subtitle = null,
                overview = part["overview"].str(),
                availability = SeerrAvailability.from(status) ?: SeerrAvailability.UNKNOWN,
                releaseDate = part["releaseDate"].str()?.let { runCatching { LocalDate.parse(it.take(10)) }.getOrNull() },
                posterUrl = seerrService.createImageUrl(ImageType.PRIMARY, part["posterPath"].str(), null),
                backDropUrl = seerrService.createImageUrl(ImageType.BACKDROP, part["backdropPath"].str(), null),
                logoUrl = null,
                jellyfinItemId = null,
            )
        }

        fun askForMissing() {
            val parts = _state.value.canAsk()
            if (parts.isEmpty()) return
            viewModelScope.launchIO {
                val asked = mutableSetOf<Int>()
                parts.forEach { part ->
                    try {
                        seerrService.api.requestApi.requestPost(
                            RequestPostRequest(
                                mediaId = part.id,
                                mediaType = RequestPostRequest.MediaType.MOVIE,
                                is4k = false,
                                tags = emptyList(),
                            ),
                        )
                        asked += part.id
                    } catch (ex: CancellationException) {
                        throw ex
                    } catch (ex: Exception) {
                        Timber.w(ex, "Could not ask for %s", part.title)
                    }
                }
                _state.update { s ->
                    s.copy(missing = s.missing.map { if (it.id in asked) it.copy(availability = SeerrAvailability.PENDING) else it })
                }
                showToast(
                    context,
                    when (asked.size) {
                        0 -> "Couldn't ask for those. Try again in a minute."
                        1 -> "Asked for 1 movie"
                        else -> "Asked for ${asked.size} movies"
                    },
                )
            }
        }

        fun navigateTo(destination: Destination) {
            navigationManager.navigateTo(destination)
        }

        fun setWatched(played: Boolean) = change { favoriteWatchManager.setWatched(itemId, played) }

        fun setFavorite(favorite: Boolean) = change { favoriteWatchManager.setFavorite(itemId, favorite) }

        private fun change(block: suspend () -> Unit) {
            viewModelScope.launchIO {
                try {
                    block()
                    load()
                } catch (ex: CancellationException) {
                    throw ex
                } catch (ex: Exception) {
                    Timber.w(ex, "Could not change collection %s", itemId)
                    showToast(context, "That didn't work. Try again in a minute.")
                }
            }
        }

        fun delete() {
            val collection = (_state.value.loading as? DataLoadingState.Success)?.data ?: return
            deleteItem(context, mediaManagementService, collection) { navigationManager.goBack() }
        }

        /** The first resume is the page opening, which has just loaded everything */
        private var firstResume = true

        /** Coming back from the player or a movie's page: fresh resume spots and watched marks */
        fun onResumePage() {
            if (firstResume) {
                firstResume = false
                return
            }
            viewModelScope.launchIO {
                // The player may still be reporting "stopped"
                delay(1_000L)
                try {
                    load()
                } catch (ex: CancellationException) {
                    throw ex
                } catch (ex: Exception) {
                    Timber.w(ex, "Could not refresh collection %s", itemId)
                }
            }
        }
    }
