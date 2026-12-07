package com.github.damontecres.wholphin.services

import android.content.Context
import com.github.damontecres.wholphin.R
import com.github.damontecres.wholphin.data.ServerRepository
import com.github.damontecres.wholphin.data.model.BaseItem
import com.github.damontecres.wholphin.data.model.GetItemsFilter
import com.github.damontecres.wholphin.data.model.Playlist
import com.github.damontecres.wholphin.data.model.PlaylistInfo
import com.github.damontecres.wholphin.data.model.PlaylistItem
import com.github.damontecres.wholphin.ui.DetailItemFields
import com.github.damontecres.wholphin.ui.components.baseItemKinds
import com.github.damontecres.wholphin.ui.data.SortAndDirection
import com.github.damontecres.wholphin.ui.gt
import com.github.damontecres.wholphin.ui.indexOfFirstOrNull
import com.github.damontecres.wholphin.ui.playback.playable
import com.github.damontecres.wholphin.ui.toServerString
import com.github.damontecres.wholphin.util.GetEpisodesRequestHandler
import com.github.damontecres.wholphin.util.GetItemsRequestHandler
import com.github.damontecres.wholphin.util.SpecialsOrder
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CancellationException
import org.jellyfin.sdk.api.client.ApiClient
import org.jellyfin.sdk.api.client.exception.InvalidStatusException
import org.jellyfin.sdk.api.client.extensions.itemsApi
import org.jellyfin.sdk.api.client.extensions.playlistsApi
import org.jellyfin.sdk.api.client.extensions.tvShowsApi
import org.jellyfin.sdk.api.client.extensions.userLibraryApi
import org.jellyfin.sdk.api.client.extensions.videosApi
import org.jellyfin.sdk.model.api.BaseItemDto
import org.jellyfin.sdk.model.api.BaseItemKind
import org.jellyfin.sdk.model.api.CreatePlaylistDto
import org.jellyfin.sdk.model.api.ImageType
import org.jellyfin.sdk.model.api.ItemFields
import org.jellyfin.sdk.model.api.ItemSortBy
import org.jellyfin.sdk.model.api.LocationType
import org.jellyfin.sdk.model.api.MediaType
import org.jellyfin.sdk.model.api.PlaylistUserPermissions
import org.jellyfin.sdk.model.api.SortOrder
import org.jellyfin.sdk.model.api.request.GetEpisodesRequest
import org.jellyfin.sdk.model.api.request.GetItemsRequest
import org.jellyfin.sdk.model.serializer.toUUIDOrNull
import timber.log.Timber
import java.util.UUID
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Create [Playlist]s (not Jellyfin server playlist) for playback
 *
 * Used to create a queue of episodes or from Play All button
 */
@Singleton
class PlaylistCreator
    @Inject
    constructor(
        @param:ApplicationContext private val context: Context,
        private val api: ApiClient,
        private val serverRepository: ServerRepository,
    ) {
        /**
         * Creates a playlist of next up episodes for the given series starting with the given episode
         */
        private suspend fun createFromEpisode(
            seriesId: UUID,
            episodeId: UUID?,
            seasonId: UUID? = null,
            shuffled: Boolean = false,
        ): Playlist {
            val request =
                GetEpisodesRequest(
                    seriesId = seriesId,
                    seasonId = seasonId,
                    // Benflix: path + genres so the next episodes are known to be anime (Japanese audio)
                    fields = DetailItemFields + listOf(ItemFields.PATH, ItemFields.GENRES),
                    startItemId = episodeId,
                    sortBy = if (shuffled) ItemSortBy.RANDOM else null,
                    limit = Playlist.MAX_SIZE,
                )
            val fromServer =
                GetEpisodesRequestHandler
                    .execute(api, request)
                    .content.items
            // Benflix: specials slotted in where they aired, so Watch next plays them at the right point
            val ordered =
                if (!shuffled && seasonId == null) {
                    SpecialsOrder
                        .withSpecials(api, seriesId, fromServer, DetailItemFields + listOf(ItemFields.PATH, ItemFields.GENRES))
                        .take(Playlist.MAX_SIZE)
                } else {
                    fromServer
                }
            val episodes = ordered.convertAndAddParts(false)
            val startIndex =
                episodeId?.let { episodes.indexOfFirstOrNull { it.id == episodeId } } ?: 0
            return Playlist(episodes.subList(startIndex, episodes.size))
        }

        /**
         * Create from a server playlist ID
         */
        private suspend fun createFromPlaylistId(
            playlistId: UUID,
            startIndex: Int?,
            sortAndDirection: SortAndDirection,
            filter: GetItemsFilter,
        ): Playlist {
            val request =
                filter.applyTo(
                    GetItemsRequest(
                        userId = serverRepository.currentUser?.id,
                        parentId = playlistId,
                        fields = DetailItemFields,
                        startIndex = startIndex,
                        limit = Playlist.MAX_SIZE,
                        sortBy = listOf(sortAndDirection.sort),
                        sortOrder = listOf(sortAndDirection.direction),
                        excludeLocationTypes = listOf(LocationType.VIRTUAL),
                    ),
                )
            val items = GetItemsRequestHandler.execute(api, request).content.items
            return Playlist(items.convertAndAddParts())
        }

        private suspend fun createFromCollection(
            item: BaseItemDto,
            startIndex: Int = 0,
            sortAndDirection: SortAndDirection?,
            filter: GetItemsFilter,
        ): Playlist {
            val includeItemTypes =
                item.collectionType
                    ?.baseItemKinds
                    ?.filter { it.playable }
                    ?.takeIf { it.isNotEmpty() }
                    ?: BaseItemKind.entries.filter { it.playable }
            val request =
                filter.applyTo(
                    overwriteIncludeTypes = false,
                    req =
                        GetItemsRequest(
                            parentId = item.id,
                            enableImageTypes =
                                listOf(
                                    ImageType.PRIMARY,
                                    ImageType.THUMB,
                                    ImageType.LOGO,
                                ),
                            includeItemTypes = includeItemTypes,
                            recursive = true,
                            excludeItemIds = listOf(item.id),
                            sortBy = sortAndDirection?.let { listOf(sortAndDirection.sort) },
                            sortOrder = sortAndDirection?.let { listOf(sortAndDirection.direction) },
                            fields = DetailItemFields,
                            startIndex = startIndex,
                            limit = Playlist.MAX_SIZE,
                            excludeLocationTypes = listOf(LocationType.VIRTUAL),
                        ),
                )
            val items =
                GetItemsRequestHandler
                    .execute(api, request)
                    .content.items
                    .convertAndAddParts()
            return Playlist(items)
        }

        /**
         * Create a [Playlist] contextually based on the given item.
         *
         * For example, an episode creates a queue of next up episodes in the series, or a movie creates one for its parts if needed
         */
        suspend fun createFrom(
            item: BaseItemDto,
            startIndex: Int = 0,
            sortAndDirection: SortAndDirection? = SortAndDirection.DEFAULT,
            shuffled: Boolean = false,
            recursive: Boolean = false,
            filter: GetItemsFilter = GetItemsFilter(),
        ): PlaylistCreationResult =
            when (item.type) {
                BaseItemKind.BOX_SET,
                BaseItemKind.COLLECTION_FOLDER,
                BaseItemKind.USER_VIEW,
                -> {
                    PlaylistCreationResult.Success(
                        createFromCollection(
                            item = item,
                            startIndex = startIndex,
                            sortAndDirection =
                                if (shuffled) {
                                    SortAndDirection(ItemSortBy.RANDOM, SortOrder.ASCENDING)
                                } else {
                                    sortAndDirection
                                },
                            filter = filter,
                        ),
                    )
                }

                BaseItemKind.EPISODE -> {
                    val seriesId = item.seriesId
                    if (seriesId != null) {
                        PlaylistCreationResult.Success(
                            createFromEpisode(
                                seriesId = seriesId,
                                seasonId = null,
                                episodeId = item.id,
                                shuffled = shuffled,
                            ),
                        )
                    } else {
                        PlaylistCreationResult.Error(null, "Episode has no seriesId")
                    }
                }

                BaseItemKind.SEASON -> {
                    val seriesId = item.seriesId
                    if (seriesId != null) {
                        if (shuffled) {
                            api.tvShowsApi
                                .getEpisodes(
                                    seriesId = seriesId,
                                    seasonId = item.id,
                                    limit = Playlist.MAX_SIZE,
                                    sortBy = ItemSortBy.RANDOM,
                                    fields = DetailItemFields,
                                ).content.items
                                .convertAndAddParts()
                                .let {
                                    PlaylistCreationResult.Success(Playlist(it))
                                }
                        } else {
                            PlaylistCreationResult.Success(
                                createFromEpisode(
                                    seriesId = seriesId,
                                    seasonId = item.id,
                                    episodeId = null,
                                    shuffled = shuffled,
                                ),
                            )
                        }
                    } else {
                        PlaylistCreationResult.Error(null, "Episode has no seriesId")
                    }
                }

                BaseItemKind.SERIES -> {
                    if (shuffled) {
                        api.tvShowsApi
                            .getEpisodes(
                                seriesId = item.id,
                                limit = Playlist.MAX_SIZE,
                                sortBy = ItemSortBy.RANDOM,
                                fields = DetailItemFields,
                                enableUserData = true,
                            ).content.items
                            .freshFirst()
                            .convertAndAddParts()
                            .let {
                                PlaylistCreationResult.Success(Playlist(it))
                            }
                    } else {
                        val result by api.tvShowsApi.getNextUp(seriesId = item.id)
                        val nextUp =
                            NextEpisode.find(api, item.id) ?: result.items.firstOrNull() ?: api.tvShowsApi
                                .getEpisodes(
                                    item.id,
                                    limit = 1,
                                ).content.items
                                .firstOrNull()
                        if (nextUp != null) {
                            PlaylistCreationResult.Success(
                                createFromEpisode(
                                    seriesId = item.id,
                                    seasonId = null,
                                    episodeId = nextUp.id,
                                    shuffled = shuffled,
                                ),
                            )
                        } else {
                            PlaylistCreationResult.Error(
                                null,
                                "Could not determine next up episode for series: " + item.id,
                            )
                        }
                    }
                }

                BaseItemKind.PLAYLIST -> {
                    PlaylistCreationResult.Success(
                        createFromPlaylistId(
                            playlistId = item.id,
                            startIndex = startIndex,
                            sortAndDirection =
                                if (shuffled) {
                                    SortAndDirection(ItemSortBy.RANDOM, SortOrder.ASCENDING)
                                } else {
                                    sortAndDirection ?: SortAndDirection(
                                        ItemSortBy.DEFAULT,
                                        SortOrder.ASCENDING,
                                    )
                                },
                            filter = filter,
                        ),
                    )
                }

                BaseItemKind.MOVIE,
                BaseItemKind.VIDEO,
                BaseItemKind.MUSIC_VIDEO,
                BaseItemKind.TRAILER,
                -> {
                    val list =
                        buildList {
                            add(PlaylistItem.Media(BaseItem(item, false)))

                            if (item.partCount.gt(1)) {
                                api.videosApi
                                    .getAdditionalPart(item.id)
                                    .content.items
                                    .map {
                                        PlaylistItem.Media(BaseItem(it, false))
                                    }.let(::addAll)
                            }
                            // Benflix: the next movie in its collection comes up next
                            if (item.type == BaseItemKind.MOVIE) {
                                nextInCollection(item)?.let { add(PlaylistItem.Media(BaseItem(it, false))) }
                            }
                        }
                    PlaylistCreationResult.Success(Playlist(list))
                }

                // Not support yet
//                BaseItemKind.AGGREGATE_FOLDER -> TODO()
//                BaseItemKind.FOLDER -> TODO()
//                BaseItemKind.GENRE -> TODO()
//                BaseItemKind.MANUAL_PLAYLISTS_FOLDER -> TODO()
//                BaseItemKind.MUSIC_ALBUM -> TODO()
//                BaseItemKind.MUSIC_ARTIST -> TODO()

                else -> {
                    PlaylistCreationResult.Error(null, "Unsupported type: ${item.type}")
                }
            }

        /**
         * Benflix: the movie that comes after this one in its collection (by release date), using
         * the TMDB collection id that Jellyfin saves on both the movie and the collection
         */
        private suspend fun nextInCollection(movie: BaseItemDto): BaseItemDto? =
            try {
                val userId = serverRepository.currentUser?.id
                val full = movie.providerIds?.let { movie } ?: api.userLibraryApi.getItem(movie.id, userId).content
                val collectionTmdb = full.providerIds?.get("TmdbCollection")
                if (collectionTmdb.isNullOrBlank()) {
                    null
                } else {
                    val collection =
                        api.itemsApi
                            .getItems(
                                GetItemsRequest(
                                    enableTotalRecordCount = false,
                                    userId = userId,
                                    includeItemTypes = listOf(BaseItemKind.BOX_SET),
                                    recursive = true,
                                    fields = listOf(ItemFields.PROVIDER_IDS),
                                    enableImages = false,
                                ),
                            ).content
                            .items
                            .firstOrNull { set ->
                                set.providerIds?.get("Tmdb") == collectionTmdb ||
                                    set.providerIds?.get("TmdbCollection") == collectionTmdb
                            }
                    collection?.let { set ->
                        val movies =
                            api.itemsApi
                                .getItems(
                                    GetItemsRequest(
                                        enableTotalRecordCount = false,
                                        userId = userId,
                                        parentId = set.id,
                                        includeItemTypes = listOf(BaseItemKind.MOVIE),
                                        sortBy = listOf(ItemSortBy.PREMIERE_DATE, ItemSortBy.PRODUCTION_YEAR),
                                        sortOrder = listOf(SortOrder.ASCENDING),
                                        fields = DetailItemFields,
                                    ),
                                ).content
                                .items
                        val index = movies.indexOfFirst { it.id == movie.id }
                        if (index >= 0) movies.getOrNull(index + 1) else null
                    }
                }
            } catch (ex: CancellationException) {
                throw ex
            } catch (ex: Exception) {
                Timber.w(ex, "Could not find the next movie in the collection")
                null
            }

        /**
         * Benflix random episodes: still random, but episodes watched in the last month go
         * to the end, so it feels fresh.
         */
        private fun List<BaseItemDto>.freshFirst(): List<BaseItemDto> {
            val monthAgo =
                java.time.LocalDateTime
                    .now()
                    .minusDays(FRESH_DAYS)
            val (recent, fresh) = partition { it.userData?.lastPlayedDate?.isAfter(monthAgo) == true }
            return fresh + recent
        }

        private suspend fun List<BaseItemDto>.convertAndAddParts(useSeriesForPrimary: Boolean = false): List<PlaylistItem> =
            buildList {
                this@convertAndAddParts
                    .filter { it.locationType != LocationType.VIRTUAL }
                    .forEach { ep ->
                        add(PlaylistItem.Media(BaseItem(ep, useSeriesForPrimary)))
                        if (ep.partCount.gt(1)) {
                            val parts =
                                api.videosApi.getAdditionalPart(ep.id).content.items.map { part ->
                                    PlaylistItem.Media(BaseItem(part, useSeriesForPrimary))
                                }
                            addAll(parts)
                        }
                    }
            }

        /**
         * Get the playlists on the server for a given media type
         */
        suspend fun getServerPlaylists(
            query: String,
            mediaType: MediaType?,
        ): List<PlaylistInfo> {
            val userId =
                serverRepository.currentUser?.id ?: throw IllegalStateException("No user found")
            val request =
                GetItemsRequest(
                    searchTerm = query.takeIf { it.isNotBlank() },
                    includeItemTypes = listOf(BaseItemKind.PLAYLIST),
                    mediaTypes = mediaType?.let { listOf(mediaType) },
                    recursive = true,
                    limit = 25,
                    sortBy = listOf(ItemSortBy.DATE_LAST_CONTENT_ADDED),
                    sortOrder = listOf(SortOrder.DESCENDING),
                )
            val playlists = GetItemsRequestHandler.execute(api, request).content.items
            return playlists
                .mapNotNull { playlist ->
                    try {
                        val response = api.playlistsApi.getPlaylistUser(playlist.id, userId).content
                        if (response.canEdit) {
                            PlaylistInfo(
                                id = playlist.id,
                                name = playlist.name ?: context.getString(R.string.unknown),
                                count = playlist.childCount ?: 0,
                                mediaType = playlist.mediaType,
                            )
                        } else {
                            null
                        }
                    } catch (ex: InvalidStatusException) {
                        if (ex.status == 404) {
                            null
                        } else {
                            throw ex
                        }
                    }
                }
//                .sortedWith(
//                    compareBy<PlaylistInfo> {
//                        SearchRelevance.score(it.name, BaseItemKind.PLAYLIST, query)
//                    }.thenBy { it.name },
//                )
        }

        suspend fun createServerPlaylist(
            name: String,
            initialItems: List<UUID>,
        ): UUID? =
            serverRepository.currentUser?.let { user ->
                api.playlistsApi
                    .createPlaylist(
                        CreatePlaylistDto(
                            name = name,
                            ids = initialItems,
                            users = listOf(PlaylistUserPermissions(user.id, true)),
                            isPublic = false,
                        ),
                    ).content.id
                    .toUUIDOrNull()
            }

        suspend fun addToServerPlaylist(
            playlistId: UUID,
            itemId: UUID,
        ) {
            api.playlistsApi.addItemToPlaylist(playlistId, listOf(itemId))
        }

        suspend fun removeFromServerPlaylist(
            playlistId: UUID,
            itemId: UUID,
        ) {
            api.playlistsApi.removeItemFromPlaylist(
                playlistId.toServerString(),
                listOf(itemId.toServerString()),
            )
        }
    }

sealed interface PlaylistCreationResult {
    data class Success(
        val playlist: Playlist,
    ) : PlaylistCreationResult

    data class Error(
        val ex: Exception?,
        val message: String?,
    ) : PlaylistCreationResult
}

private const val FRESH_DAYS = 30L
