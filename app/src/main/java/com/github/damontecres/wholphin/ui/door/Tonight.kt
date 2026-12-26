package com.github.damontecres.wholphin.ui.door

import com.github.damontecres.wholphin.data.model.BaseItem
import org.jellyfin.sdk.model.api.BaseItemKind
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.format.TextStyle
import java.time.temporal.ChronoUnit
import java.util.Locale
import java.util.UUID

/*
 * Home's first three rows, about tonight: what you're watching, what arrived and what's coming up. New UI 2 (Ben
 * 2026-12-21) had them as three parts of one row; Light Trails (Ben 2026-12-23) gives each its own row. This file only
 * sorts and words them, so it can be tested without a TV.
 */

/** The next episode of a show on its way, from Tower: [show] is the show's card */
data class SoonShow(
    val show: BaseItem,
    val season: Int,
    val episode: Int,
    val day: LocalDate,
)

internal object Tonight {
    private const val ARRIVED = 10
    private const val WEEK_DAYS = 7L

    /** Keep watching, Arrived today (or this week) and Coming up, in that order. A row with nothing in it is empty. */
    fun rows(
        partWay: List<BaseItem>,
        nextUp: List<BaseItem>,
        /** The newest movies and shows on Glowfin, newest first */
        newest: List<BaseItem>,
        /** Titles this person asked for that are here now */
        asked: Set<UUID>,
        soon: List<SoonShow>,
        today: LocalDate,
        /** When each show was watched last ([WatchingOrder]) */
        lastWatched: Map<UUID, LocalDateTime> = emptyMap(),
    ): List<DoorRowData> {
        fun BaseItem.added(): LocalDate? = data.dateCreated?.toLocalDate()

        val resuming = partWay.distinctBy { it.titleId }
        val resumingIds = resuming.mapTo(HashSet()) { it.titleId }
        val next = nextUp.distinctBy { it.titleId }.filter { it.titleId !in resumingIds }
        // An episode that came in today of a show you watch belongs with today's arrivals, not with the older ones
        val (freshEpisodes, laterEpisodes) = next.partition { it.added() == today }

        val watching = (resuming + next).mapTo(HashSet()) { it.titleId }
        val titles = newest.filter { it.titleId !in watching && !it.played }
        val todays = titles.filter { it.added() == today }
        val arrivedToday = todays.filter { it.id in asked } + freshEpisodes + todays.filter { it.id !in asked }
        val arrived =
            arrivedToday
                .ifEmpty { titles.filter { it.added()?.isAfter(today.minusDays(WEEK_DAYS)) == true } }
                .take(ARRIVED)
        val arrivedIds = arrived.mapTo(HashSet()) { it.titleId }
        // (more arrived today than the row holds: an episode that didn't fit stays with what you're watching)
        val keep =
            WatchingOrder.sort(
                partWay = resuming,
                nextUp = laterEpisodes + freshEpisodes.filter { it.titleId !in arrivedIds },
                lastWatched = lastWatched,
                today = today,
            )
        val coming = soon.filter { it.show.id !in watching && it.show.id !in arrivedIds }.distinctBy { it.show.id }

        return listOf(
            DoorRowData(DoorViewModel.KEEP, "Keep watching", keep),
            DoorRowData(
                key = DoorViewModel.ARRIVED,
                title = if (arrivedToday.isEmpty()) "Arrived this week" else "Arrived today",
                items = arrived,
                chips = arrived.filter { it.id in asked }.associate { it.id.toString() to "You asked" },
                notes = arrived.associate { it.id.toString() to arrivedNote(it, it.id in asked) },
            ),
            DoorRowData(
                key = DoorViewModel.COMING,
                title = "Coming up",
                items = coming.map { it.show },
                days = coming.associate { it.show.id.toString() to dayWords(it.day, today) },
                notes =
                    coming.associate { it.show.id.toString() to soonNote(it, today) },
            ),
        )
    }

    /** "Season 2, episode 5 · Tomorrow" */
    fun soonNote(
        next: SoonShow,
        today: LocalDate,
    ): String = "Season ${next.season}, episode ${next.episode} · ${dayWords(next.day, today)}"

    private fun arrivedNote(
        item: BaseItem,
        asked: Boolean,
    ): String {
        val d = item.data
        return when {
            asked -> "You asked for this, and it's here"
            item.type == BaseItemKind.EPISODE -> "New episode · S${d.parentIndexNumber ?: 1} E${d.indexNumber ?: 1}"
            item.type == BaseItemKind.SERIES -> "New show"
            else -> "New movie"
        }
    }

    /** "Today", "Tomorrow", "Sunday" within a week, else "January 9" */
    fun dayWords(
        day: LocalDate,
        today: LocalDate,
    ): String =
        when (val days = ChronoUnit.DAYS.between(today, day)) {
            0L -> "Today"
            1L -> "Tomorrow"
            in 2L until WEEK_DAYS -> day.dayOfWeek.getDisplayName(TextStyle.FULL, Locale.US)
            else -> "${day.month.getDisplayName(TextStyle.FULL, Locale.US)} ${day.dayOfMonth}".takeIf { days > 0 } ?: "Any day now"
        }
}
