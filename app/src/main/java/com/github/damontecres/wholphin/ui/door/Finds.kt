package com.github.damontecres.wholphin.ui.door

import com.github.damontecres.wholphin.data.model.BaseItem
import com.github.damontecres.wholphin.services.AnimeSubDub
import com.github.damontecres.wholphin.ui.theme.BenflixDoor
import org.jellyfin.sdk.model.api.BaseItemKind
import org.jellyfin.sdk.model.extensions.ticks
import java.util.UUID

/** One plain word in Find a movie, Find a show and Find an anime: which titles it finds */
internal class Find(
    val key: String,
    val label: String,
    /** What goes before "movies" in "64 funny movies"; empty for a word that is said another way ([counted]) */
    val kind: String = "",
    /** The whole count, for words that don't stand before "movies": "12 movies for the family" */
    val counted: String? = null,
    /** [known] = what Jellyfin was asked for this word: the true stories, or the shows with short episodes */
    val keeps: (item: BaseItem, known: Set<UUID>) -> Boolean,
) {
    /** "funny movie" and "funny movies", "short episodes" ... for so many of [one] or [many] */
    fun noun(
        one: String,
        many: String,
    ): Pair<String, String> =
        when {
            counted != null -> "$one $counted" to "$many $counted"
            kind.isEmpty() -> one to many
            else -> "$kind $one" to "$kind $many"
        }
}

/**
 * The words in Find (Ben 2026-12-28): Funny, Scary, Short and so on, where All movies, Genres and Famous lists used to
 * be. Everything, Award winners and More are there too, but those are pages ([doorSections]). The browser has the same
 * words (media.js), change both.
 */
internal object Finds {
    /** The section keys of these words start with this */
    const val KEY = "find-"
    const val TRUE = "true"
    const val SHORT = "short"
    val TRUE_TAGS = listOf("based on true story", "based on a true story")

    /** A show with episodes of so many minutes is short */
    private const val SHORT_EPISODE = 30L

    private fun genre(vararg names: String): (BaseItem, Set<UUID>) -> Boolean =
        { item, _ ->
            item.data.genres
                .orEmpty()
                .any { has -> names.any { it.equals(has, ignoreCase = true) } }
        }

    fun minutes(item: BaseItem): Long =
        item.data.runTimeTicks
            ?.ticks
            ?.inWholeMinutes ?: 0L

    private val funny = Find("funny", "Funny", kind = "funny", keeps = genre("Comedy"))
    private val family = Find("family", "Family", counted = "for the family", keeps = genre("Family", "Kids"))

    /** The words the list itself doesn't answer, so Jellyfin is asked */
    fun asks(
        door: BenflixDoor,
        find: Find?,
    ): Boolean = find?.key == TRUE || (find?.key == SHORT && door == BenflixDoor.SHOWS)

    /** The shows (their ids) whose [episodes] are short. Many shows have no length of their own on Jellyfin. */
    fun shortShows(episodes: List<BaseItem>): Set<UUID> =
        episodes.filter { minutes(it) in 1..SHORT_EPISODE }.mapNotNullTo(HashSet()) { it.data.seriesId }

    private val shortMovie = Find(SHORT, "Short", kind = "short", keeps = { it, _ -> minutes(it) in 1..TopLine.SHORT_MINUTES })
    private val shortShow =
        Find(
            SHORT,
            "Short episodes",
            counted = "with short episodes",
            keeps = { it, known -> it.id in known || minutes(it) in 1..SHORT_EPISODE },
        )
    private val trueStory =
        Find(
            TRUE,
            "True stories",
            counted = "about something true",
            keeps = { it, known -> it.id in known || genre("Documentary", "Biography")(it, known) },
        )

    fun of(
        door: BenflixDoor,
        /** The Kids profile */
        easy: Boolean,
    ): List<Find> =
        when (door) {
            BenflixDoor.MOVIES -> {
                listOfNotNull(
                    funny,
                    Find("scary", "Scary", kind = "scary", keeps = genre("Horror")).takeUnless { easy },
                    shortMovie,
                    family,
                    trueStory.takeUnless { easy },
                )
            }

            BenflixDoor.ANIME -> {
                listOf(
                    Find("dubbed", "Dubbed", kind = "dubbed", keeps = { it, _ -> AnimeSubDub.infoFor(it.id)?.dub == true }),
                    funny,
                    Find("action", "Action", kind = "action", keeps = genre("Action", "Action & Adventure")),
                    Find("romance", "Romance", kind = "romance", keeps = genre("Romance")),
                    Find("movies", "Movies", keeps = { it, _ -> it.type == BaseItemKind.MOVIE }),
                )
            }

            else -> {
                listOfNotNull(
                    funny,
                    Find("crime", "Crime", kind = "crime", keeps = genre("Crime", "Mystery")).takeUnless { easy },
                    shortShow,
                    family,
                    trueStory.takeUnless { easy },
                )
            }
        }
}
