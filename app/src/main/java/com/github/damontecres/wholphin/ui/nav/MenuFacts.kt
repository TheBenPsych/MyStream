package com.github.damontecres.wholphin.ui.nav

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.github.damontecres.wholphin.data.ServerRepository
import com.github.damontecres.wholphin.services.LibraryKind
import com.github.damontecres.wholphin.services.NavDrawerService
import com.github.damontecres.wholphin.util.WholphinDispatchers
import com.github.damontecres.wholphin.util.launch
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import org.jellyfin.sdk.api.client.ApiClient
import org.jellyfin.sdk.api.client.extensions.itemsApi
import org.jellyfin.sdk.model.api.BaseItemKind
import org.jellyfin.sdk.model.api.request.GetItemsRequest
import timber.log.Timber
import java.text.NumberFormat
import java.util.Locale
import java.util.UUID
import javax.inject.Inject

/** How many of each thing this profile has. Null = not known yet (the menu then says something plain instead) */
data class MenuCounts(
    val movies: Int? = null,
    val shows: Int? = null,
    val anime: Int? = null,
    val songs: Int? = null,
)

/** "684 movies", "1 show", or null while it isn't known */
internal fun countWords(
    count: Int?,
    one: String,
    many: String,
): String? =
    when {
        count == null || count <= 0 -> null
        count == 1 -> "1 $one"
        else -> "${NumberFormat.getIntegerInstance(Locale.US).format(count)} $many"
    }

/**
 * Light Trails: the one short fact under each place's name in the menu ("684 movies"). Counted once, the first time
 * the menu is used, and again after half an hour. Jellyfin only sends the numbers, never the titles.
 */
@HiltViewModel
class MenuFactsViewModel
    @Inject
    constructor(
        private val api: ApiClient,
        private val serverRepository: ServerRepository,
        private val navDrawerService: NavDrawerService,
    ) : ViewModel() {
        private val _counts = MutableStateFlow(MenuCounts())
        val counts: StateFlow<MenuCounts> = _counts

        private var countedFor: UUID? = null
        private var countedAt = 0L
        private var job: Job? = null

        fun load() {
            val userId = serverRepository.currentUser?.id ?: return
            val now = System.currentTimeMillis()
            if (job?.isActive == true && countedFor == userId) return
            if (countedFor == userId && now - countedAt < FRESH_MS) return
            if (countedFor != userId) _counts.value = MenuCounts()
            countedFor = userId
            job?.cancel()
            job =
                viewModelScope.launch(WholphinDispatchers.IO) {
                    try {
                        val libraries = navDrawerService.state.value.allLibraries
                        if (libraries.isEmpty()) return@launch

                        suspend fun count(
                            vararg kinds: LibraryKind,
                            type: (LibraryKind) -> BaseItemKind = { it.itemType },
                        ): Int? {
                            val mine = libraries.filter { LibraryKind.from(it.name, it.collectionType) in kinds }
                            if (mine.isEmpty()) return null
                            return mine.sumOf { library ->
                                howMany(userId, library.itemId, type(LibraryKind.from(library.name, library.collectionType)))
                            }
                        }
                        _counts.value =
                            MenuCounts(
                                movies = count(LibraryKind.MOVIES, LibraryKind.STANDUP),
                                shows = count(LibraryKind.SHOWS),
                                anime = count(LibraryKind.ANIME_SHOWS, LibraryKind.ANIME_MOVIES),
                                songs = count(LibraryKind.MUSIC, type = { BaseItemKind.AUDIO }),
                            )
                        countedAt = System.currentTimeMillis()
                    } catch (ex: CancellationException) {
                        throw ex
                    } catch (ex: Exception) {
                        Timber.w(ex, "Could not count for the menu")
                    }
                }
        }

        private suspend fun howMany(
            userId: UUID,
            library: UUID,
            type: BaseItemKind,
        ): Int =
            api.itemsApi
                .getItems(
                    GetItemsRequest(
                        userId = userId,
                        parentId = library,
                        recursive = true,
                        includeItemTypes = listOf(type),
                        limit = 0,
                        enableTotalRecordCount = true,
                    ),
                ).content.totalRecordCount

        private companion object {
            const val FRESH_MS = 30 * 60 * 1000L
        }
    }
