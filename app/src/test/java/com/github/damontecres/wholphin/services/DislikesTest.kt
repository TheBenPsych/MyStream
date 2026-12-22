package com.github.damontecres.wholphin.services

import org.jellyfin.sdk.model.api.BaseItemDto
import org.jellyfin.sdk.model.api.BaseItemKind
import org.jellyfin.sdk.model.api.UserItemDataDto
import org.junit.Assert.assertEquals
import org.junit.Test
import java.util.UUID

class DislikesTest {
    private fun movie(likes: Boolean?) =
        BaseItemDto(
            id = UUID.randomUUID(),
            type = BaseItemKind.MOVIE,
            userData =
                UserItemDataDto(
                    playbackPositionTicks = 0L,
                    playCount = 0,
                    isFavorite = false,
                    likes = likes,
                    played = false,
                    key = "k",
                    itemId = UUID.randomUUID(),
                ),
        )

    @Test
    fun titlesWithoutARatingAreNotDisliked() {
        // Jellyfin 12.4's "Dislikes" filter answers with these too, which emptied the rows (2026-12-21)
        val no = movie(false)
        val answer = listOf(movie(null), no, movie(null), movie(true), BaseItemDto(id = UUID.randomUUID(), type = BaseItemKind.SERIES))
        assertEquals(setOf(no.id), answer.thumbsDown())
    }
}
