package com.github.damontecres.wholphin.services

import com.github.damontecres.wholphin.data.model.BaseItem
import org.jellyfin.sdk.api.client.ApiClient
import org.jellyfin.sdk.api.client.extensions.itemsApi
import org.jellyfin.sdk.api.client.extensions.playStateApi
import org.jellyfin.sdk.api.client.extensions.userLibraryApi
import org.jellyfin.sdk.model.api.UpdateUserItemDataDto
import org.jellyfin.sdk.model.api.UserItemDataDto
import java.util.UUID
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Handles toggling media as favorited or watched
 */
@Singleton
class FavoriteWatchManager
    @Inject
    constructor(
        private val api: ApiClient,
        private val datePlayedService: DatePlayedService,
        private val lovedTitles: LovedTitles,
    ) {
        suspend fun setWatched(
            itemId: UUID,
            played: Boolean,
        ): UserItemDataDto {
            datePlayedService.invalidate(itemId)
            DetailsPrefetch.marked()
            return (
                if (played) {
                    api.playStateApi.markPlayedItem(itemId).content.also {
                        // Benflix: an anime episode marked watched is ticked off on AniList too
                        AniListSync.instance?.markedWatched(itemId)
                    }
                } else {
                    api.playStateApi.markUnplayedItem(itemId).content
                }
            ).also { DetailsPrefetch.marked() }
        }

        suspend fun setFavorite(
            itemId: UUID,
            favorite: Boolean,
        ): UserItemDataDto {
            DetailsPrefetch.marked()
            return (
                if (favorite) {
                    api.userLibraryApi.markFavoriteItem(itemId).content
                } else {
                    api.userLibraryApi.unmarkFavoriteItem(itemId).content
                }
            ).also { DetailsPrefetch.marked() }
        }

        /**
         * Thumbs up (true), thumbs down (false) or clear (null), using Jellyfin's built-in Likes.
         * [loved] = "Love it" was picked (or not); null leaves that as it is.
         */
        suspend fun setLikes(
            itemId: UUID,
            likes: Boolean?,
            loved: Boolean? = null,
        ): UserItemDataDto {
            DetailsPrefetch.marked()
            if (loved != null) lovedTitles.set(itemId, loved && likes == true)
            return (
                if (likes == null) {
                    api.userLibraryApi.deleteUserItemRating(itemId).content
                } else {
                    api.userLibraryApi.updateUserItemRating(itemId, likes = likes).content
                }
            ).also { DetailsPrefetch.marked() }
        }

        /** Which titles were picked as "Love it", ready before a Rate button shows */
        suspend fun loadLoved() = lovedTitles.load()

        /**
         * Glowfin (Idea Box 26, Ben 2026-11-22): take a title out of Keep watching without marking it
         * watched. Only the saved spot is cleared, so it stays unwatched and keeps its play count.
         */
        suspend fun removeContinueWatching(item: BaseItem) {
            DetailsPrefetch.marked()
            api.itemsApi.updateItemUserData(
                itemId = item.id,
                data = UpdateUserItemDataDto(playbackPositionTicks = 0L),
            )
        }
    }
