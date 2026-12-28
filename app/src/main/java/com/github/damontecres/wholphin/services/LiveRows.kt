package com.github.damontecres.wholphin.services

import java.util.UUID

/*
 * Live TV's first page, On now (Ben 2026-12-28, "Build it with all four"): what goes into each of its rows. The browser
 * makes the same rows in server/web/js/livetv.js (liveRows), so change both.
 */

enum class LiveRowKind(
    val title: String,
) {
    /** The channels you watch most, in that order */
    YOURS("Your channels"),
    MOVIES("Movies just starting"),

    /** On now, and you watched it on Glowfin or gave it a heart */
    KNOWN("Shows you know"),
    NEWS("News right now"),

    /** A channel that plays the same show around the clock */
    ONE_SHOW("One show, all day"),
    BACKGROUND("Something in the background"),
}

/** One card: a channel and the show it is about */
data class LiveCard(
    val schedule: ChannelSchedule,
    val program: ChannelProgram,
    /** Shows you know: the title on Glowfin, for its cover */
    val known: KnownTitle? = null,
)

data class LiveRow(
    val kind: LiveRowKind,
    val cards: List<LiveCard>,
    /** There are more than fit: the type the card at the end opens in the guide */
    val more: String? = null,
)

/** A movie or show you watched or hearted on Glowfin */
data class KnownTitle(
    val id: UUID,
    val watched: Boolean,
)

/** What the guide calls a show: the show's name for an episode */
internal fun ChannelProgram.showName(): String = item.data.seriesName ?: item.title.orEmpty()

internal fun ChannelProgram.lengthMs(): Long = endMs - startMs

/** A name two lists can be compared by: "The Nanny (1993)" and "Nanny" are the same */
internal fun titleKey(name: String?): String =
    name
        .orEmpty()
        .lowercase()
        .replace(YEAR_AT_END, "")
        .replace("&", " and ")
        .replace(NOT_LETTERS, " ")
        .trim()
        .removePrefix("the ")
        .replace(" ", "")

/** The guide often doesn't say that something is a movie: a long one on a movie channel is */
internal fun ChannelProgram.isMovie(type: String): Boolean =
    !noGuide &&
        lengthMs() >= MOVIE_LEAST_MS &&
        lengthMs() <= MOVIE_MOST_MS &&
        item.data.isSeries != true &&
        item.data.indexNumber == null &&
        (item.data.isMovie == true || type in MOVIE_TYPES)

object LiveRows {
    fun build(
        /** Every channel in the guide, without the types switched off */
        channels: List<ChannelSchedule>,
        /** How often each channel was watched, by [ChannelSchedule.key] */
        counts: Map<String, Int>,
        /** By [titleKey] */
        known: Map<String, KnownTitle>,
        now: Long,
    ): List<LiveRow> =
        listOfNotNull(
            yours(channels, counts, now),
            movies(channels, now),
            shows(channels, known, now),
            ofTypes(LiveRowKind.NEWS, channels, listOf("News"), now),
            oneShow(channels, now),
            ofTypes(LiveRowKind.BACKGROUND, channels, BACKGROUND_TYPES, now),
        ).filter { it.cards.isNotEmpty() }

    private fun yours(
        channels: List<ChannelSchedule>,
        counts: Map<String, Int>,
        now: Long,
    ) = LiveRow(
        LiveRowKind.YOURS,
        channels
            .filter { (counts[it.key] ?: 0) >= YOURS_LEAST }
            .sortedByDescending { counts[it.key] ?: 0 }
            .take(YOURS_MOST)
            .mapNotNull { s -> s.programAt(now)?.let { LiveCard(s, it) } },
    )

    private fun movies(
        channels: List<ChannelSchedule>,
        now: Long,
    ) = LiveRow(
        LiveRowKind.MOVIES,
        channels
            .flatMap { s ->
                s.programs
                    .filter { it.startMs in (now - JUST_STARTED_MS)..(now + STARTS_SOON_MS) && it.isMovie(s.type) }
                    .map { LiveCard(s, it) }
            }
            // The one that began last is the one you missed least of; then the ones about to start, soonest first
            .sortedWith(compareBy({ it.program.startMs > now }, { kotlin.math.abs(it.program.startMs - now) }))
            .distinctBy { titleKey(it.program.showName()) }
            .take(ROW_MOST),
    )

    private fun shows(
        channels: List<ChannelSchedule>,
        known: Map<String, KnownTitle>,
        now: Long,
    ): LiveRow {
        if (known.isEmpty()) return LiveRow(LiveRowKind.KNOWN, emptyList())
        return LiveRow(
            LiveRowKind.KNOWN,
            channels
                .mapNotNull { s ->
                    val on = s.programAt(now)?.takeIf { !it.noGuide } ?: return@mapNotNull null
                    known[titleKey(on.showName())]?.let { LiveCard(s, on, it) }
                }
                // Several channels can play the same show: the one that began last wins
                .sortedByDescending { it.program.startMs }
                .distinctBy { it.known?.id }
                .take(ROW_MOST),
        )
    }

    private fun ofTypes(
        kind: LiveRowKind,
        channels: List<ChannelSchedule>,
        types: List<String>,
        now: Long,
    ): LiveRow {
        val all = channels.filter { it.type in types }.sortedBy { types.indexOf(it.type) }
        return LiveRow(
            kind,
            all.take(ROW_MOST).mapNotNull { s -> s.programAt(now)?.let { LiveCard(s, it) } },
            more = types.first().takeIf { all.size > ROW_MOST },
        )
    }

    private fun oneShow(
        channels: List<ChannelSchedule>,
        now: Long,
    ) = LiveRow(
        LiveRowKind.ONE_SHOW,
        channels
            .filter { it.type !in NEVER_ONE_SHOW }
            .mapNotNull { s ->
                val on = s.programAt(now)?.takeIf { !it.noGuide } ?: return@mapNotNull null
                val show = titleKey(on.showName())
                val channel = titleKey(s.title)
                val same = show == channel || (show.length >= NAME_LEAST && channel.contains(show))
                if (same) LiveCard(s, on) else null
            }.distinctBy { titleKey(it.program.showName()) }
            .take(ROW_MOST),
    )

    /** Once by accident doesn't make it one of your channels */
    private const val YOURS_LEAST = 2
    private const val YOURS_MOST = 12
    private const val ROW_MOST = 24
    private const val NAME_LEAST = 5
    private const val JUST_STARTED_MS = 15 * 60_000L
    private const val STARTS_SOON_MS = 30 * 60_000L
}

/** Channels to leave on without following them; only these offer the sleep timer */
val BACKGROUND_TYPES = listOf("Relax & Scenery", "Music")

private val MOVIE_TYPES = setOf("Movies", "Westerns")

/** A news or music channel is called what its show is called too, but it isn't one show all day */
private val NEVER_ONE_SHOW = BACKGROUND_TYPES + listOf("News", "Local News", "Movies", "Sports", "Holiday", "Shopping & Faith", NO_TYPE)

private const val MOVIE_LEAST_MS = 75 * 60_000L

/** Longer than this is a marathon or a channel without a real guide */
private const val MOVIE_MOST_MS = 5 * 3_600_000L
private val YEAR_AT_END = Regex("""\s*\((19|20)\d\d\)\s*$""")
private val NOT_LETTERS = Regex("""[^\p{L}\p{N}]+""")
