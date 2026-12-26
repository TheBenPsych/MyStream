package com.github.damontecres.wholphin.ui.components

import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import com.github.damontecres.wholphin.services.LovedTitles
import java.util.UUID

// Easier to use 16 and 21 (Ben 2026-12-26): the thumb matches your answer, and a save that fails says which one

/** The word on the Rate button */
fun rateWord(
    likes: Boolean?,
    loved: Boolean,
): String =
    when (likes) {
        true -> if (loved) "Loved" else "Liked"
        false -> "Not for me"
        null -> "Rate"
    }

/** Thumbs down for "Not for me", thumbs up for the rest */
fun rateIcon(likes: Boolean?): BenflixIcon = if (likes == false) BenflixIcon.THUMB_DOWN else BenflixIcon.THUMB

/** True when "Love it" was picked for this title, on any device */
@Composable
fun rememberLoved(itemId: UUID): Boolean {
    val ids by LovedTitles.ids.collectAsState()
    return LovedTitles.key(itemId) in ids
}

const val RATING_NOT_SAVED = "Couldn't save your rating. Try again in a minute."

fun myListNotSaved(adding: Boolean): String =
    if (adding) "Couldn't add it to My List. Try again in a minute." else "Couldn't take it off My List. Try again in a minute."

fun watchedNotSaved(watched: Boolean): String =
    if (watched) "Couldn't mark it watched. Try again in a minute." else "Couldn't mark it unwatched. Try again in a minute."
