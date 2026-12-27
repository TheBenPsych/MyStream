package com.github.damontecres.wholphin.ui.discover

import com.github.damontecres.wholphin.data.model.DiscoverItem
import com.github.damontecres.wholphin.data.model.SeerrItemType
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.intOrNull
import java.time.LocalDate

/*
 * Ben 2026-12-23: Requests has two Top 10s, what's out now that Glowfin doesn't have and what's trending but not out
 * yet. "If it is in Cinemas I think we count that as not out yet. I only want to go by official digital and physical
 * copy releases": so a movie is out on its first listed US digital or disc day, never by a guess from its cinema day.
 * The browser (B.homeOut in requests.js) and Tower (_movie_home_day, for anime movies) follow the same rule.
 */

internal const val TOP_OUT_NOW = "Top 10 out now"
internal const val TOP_NOT_OUT = "Top 10 not out yet"

/** TMDB release types: 4 = digital, 5 = disc */
private val OFFICIAL_HOME_TYPES = setOf(4, 5)

/** "In cinemas" is only said this long after the cinema day; after that a movie with no date says "No date yet" */
private const val IN_CINEMAS_DAYS = 120L

/** In cinemas longer ago than this with no digital or disc day: the list is missing it, so it's in neither Top 10 */
private const val UNLISTED_AFTER_DAYS = 365L

/** The first official US digital or disc day in Seerr's /movie/{id} answer, or null when none is listed */
internal fun homeReleaseDay(details: JsonObject): LocalDate? =
    ((details["releases"] as? JsonObject)?.get("results") as? JsonArray)
        .orEmpty()
        .mapNotNull { it as? JsonObject }
        .filter { (it["iso_3166_1"] as? JsonPrimitive)?.contentOrNull == "US" }
        .flatMap { country -> (country["release_dates"] as? JsonArray).orEmpty() }
        .mapNotNull { it as? JsonObject }
        .filter { (it["type"] as? JsonPrimitive)?.intOrNull in OFFICIAL_HOME_TYPES }
        .mapNotNull { (it["release_date"] as? JsonPrimitive)?.contentOrNull?.let(::plainDay) }
        .minOrNull()

private fun plainDay(text: String): LocalDate? = runCatching { LocalDate.parse(text.take(10)) }.getOrNull()

internal enum class OutState { OUT, LATER, UNKNOWN }

/** Which Top 10 a title belongs in; [OutState.UNKNOWN] (not looked up, or no dates anywhere) goes in neither */
internal fun DiscoverItem.outState(today: LocalDate = LocalDate.now()): OutState {
    val first = releaseDate
    if (type != SeerrItemType.MOVIE) {
        return when {
            first == null -> OutState.UNKNOWN
            first.isAfter(today) -> OutState.LATER
            else -> OutState.OUT
        }
    }
    homeDate?.let { return if (it.isAfter(today)) OutState.LATER else OutState.OUT }
    return when {
        first == null -> OutState.UNKNOWN
        first.isAfter(today) -> OutState.LATER
        first.isBefore(today.minusDays(UNLISTED_AFTER_DAYS)) -> OutState.UNKNOWN
        homeChecked -> OutState.LATER
        else -> OutState.UNKNOWN
    }
}

/** Why a title can't be had yet, for its cover's label and the words at the top */
internal sealed interface NotOut {
    /** Out on [day]: a show's first episode, or a movie's digital or disc day */
    data class Out(
        val day: LocalDate,
    ) : NotOut

    /** Only a cinema day is known, and it's still to come */
    data class Cinemas(
        val day: LocalDate,
    ) : NotOut

    data object InCinemas : NotOut

    data object NoDate : NotOut
}

internal fun DiscoverItem.notOut(today: LocalDate = LocalDate.now()): NotOut? {
    val first = releaseDate
    if (type == SeerrItemType.MOVIE && (homeChecked || homeDate != null)) {
        if (outState(today) != OutState.LATER) return null
        val home = homeDate
        return when {
            home != null -> NotOut.Out(home)
            first == null -> null
            first.isAfter(today) -> NotOut.Cinemas(first)
            first.isBefore(today.minusDays(IN_CINEMAS_DAYS)) -> NotOut.NoDate
            else -> NotOut.InCinemas
        }
    }
    // Shows, and movies whose dates weren't looked up (search results)
    return first?.takeIf { it.isAfter(today) }?.let { NotOut.Out(it) }
}

/**
 * The two Top 10s: trending first, then the popular ones, so each has ten; what's not out yet is topped up from
 * Coming soon ([coming], best known first). Lists come with owned and hidden titles already left out.
 */
internal fun topTens(
    trending: List<DiscoverItem>,
    popular: List<DiscoverItem>,
    coming: List<DiscoverItem>,
    today: LocalDate = LocalDate.now(),
): Pair<List<DiscoverItem>, List<DiscoverItem>> {
    val known = (trending + popular).distinctBy { it.requestKey() }
    val out = known.filter { it.outState(today) == OutState.OUT }.take(10)
    val later =
        (known + coming)
            .distinctBy { it.requestKey() }
            .filter { it.outState(today) == OutState.LATER }
            .take(10)
    return out to later
}
