package com.github.damontecres.wholphin.ui.door

import com.github.damontecres.wholphin.data.model.BaseItem
import com.github.damontecres.wholphin.ui.detail.collection.collectionNext
import org.jellyfin.sdk.model.api.BaseItemKind
import org.jellyfin.sdk.model.extensions.ticks

/*
 * Movies > Movie sets (Ben 2026-12-28): what the top says about a set. Everything here is worked out from the set and
 * its movies alone, so it can be tested without a TV; the browser says the same (sets.js).
 */
internal object MovieSets {
    /** The covers standing on the lines */
    private const val STANDING = 3

    /** You have seen some of it, but not all */
    fun isStarted(set: BaseItem): Boolean = seen(set).let { it > 0 && it < size(set) }

    fun size(set: BaseItem): Int = set.data.childCount ?: 0

    private fun seen(set: BaseItem): Int =
        set.data.userData
            ?.unplayedItemCount
            ?.let { (size(set) - it).coerceAtLeast(0) } ?: 0

    /** "You've seen two of these. Second Sun is next." [movies] in the order they are watched. */
    fun line(movies: List<BaseItem>): String? {
        val next = collectionNext(movies)?.name ?: return null
        val seen = movies.count { it.played }
        return when {
            seen == movies.size -> if (seen == 1) "You've seen it." else "You've seen all of these."
            seen > 0 -> "You've seen ${TopLine.number(seen)} of these. $next is next."
            movies.size == 1 -> null
            else -> "It starts with $next."
        }
    }

    /** "3 movies · 5 h 41 min" */
    fun facts(movies: List<BaseItem>): String {
        val films = movies.all { it.type == BaseItemKind.MOVIE }
        val word = if (films) "movie" else "title"
        val minutes =
            movies.sumOf {
                it.data.runTimeTicks
                    ?.ticks
                    ?.inWholeMinutes ?: 0L
            }
        return listOfNotNull(
            if (movies.size == 1) "1 $word" else "${movies.size} ${word}s",
            // (one without a length would make the sum wrong)
            if (films && movies.all { (it.data.runTimeTicks ?: 0L) > 0L }) TopLine.lengthLeft(minutes) else null,
        ).joinToString(" · ")
    }

    fun story(movies: List<BaseItem>): String {
        val next = collectionNext(movies)
        val opens = "OK opens the set, every movie in order."
        return if (next?.type == BaseItemKind.MOVIE) "$opens Play there starts ${next.name}." else opens
    }

    /** The covers on the lines, the biggest first: the next one, then those before it, then those after it */
    fun standing(movies: List<BaseItem>): List<BaseItem> {
        val next = collectionNext(movies) ?: return emptyList()
        val at = movies.indexOf(next)
        // (all of it seen, or none: it starts at the beginning)
        return (listOf(next) + movies.subList(0, at).asReversed() + movies.drop(at + 1)).take(STANDING)
    }
}
