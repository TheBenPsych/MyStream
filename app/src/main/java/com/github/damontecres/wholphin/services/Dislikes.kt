package com.github.damontecres.wholphin.services

import org.jellyfin.sdk.api.client.ApiClient
import org.jellyfin.sdk.api.client.extensions.itemsApi
import org.jellyfin.sdk.model.api.BaseItemDto
import org.jellyfin.sdk.model.api.BaseItemKind
import org.jellyfin.sdk.model.api.ItemFilter
import org.jellyfin.sdk.model.api.request.GetItemsRequest
import java.util.UUID

/**
 * The movies and shows this profile gave a thumbs down.
 *
 * Full check (2026-12-21): Jellyfin 12.4's own "Dislikes" filter also answers with every title that has no rating at
 * all. The app believed it, so rows like Recently added and Top 10 left almost everything out, and Movies said
 * "Nothing in Movies yet" over a full library. So the thumb on each title is what counts. There is no limit on the
 * list: the few real thumbs-downs can be anywhere in it.
 */
suspend fun ApiClient.dislikedTitles(userId: UUID): Set<UUID> =
    itemsApi
        .getItems(
            GetItemsRequest(
                userId = userId,
                includeItemTypes = listOf(BaseItemKind.MOVIE, BaseItemKind.SERIES),
                recursive = true,
                filters = listOf(ItemFilter.DISLIKES),
                enableUserData = true,
                enableImages = false,
                enableTotalRecordCount = false,
            ),
        ).content.items
        .thumbsDown()

/** Only the titles whose thumb really points down ("no rating" is not a thumbs down) */
internal fun List<BaseItemDto>.thumbsDown(): Set<UUID> = filter { it.userData?.likes == false }.map { it.id }.toSet()
