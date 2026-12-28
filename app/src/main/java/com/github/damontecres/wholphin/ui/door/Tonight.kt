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
 * Home's first rows, about tonight: what you're watching, new episodes of it, what arrived and what's coming up. New UI 2 (Ben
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

/** You finished the show called [name]: [pick] comes closest to it (Ben 2026-12-28) */
data class AfterShow(
    val name: String,
    val finishedAt: LocalDateTime,
    val pick: BaseItem,
)

internal object Tonight {
    private const val ARRIVED = 10
    private const val WEEK_DAYS = 7L

    /**
     * Keep watching, New episodes for you, Arrived today (or this week) and Coming up, in that order. A row with nothing
     * in it is empty.
     */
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
        /** Someone who switched New episodes for you off finds those episodes in Keep watching */
        withNewEpisodes: Boolean = true,
        /** A show like the one just finished, in its place in Keep watching ([lastWatched] says when that was) */
        after: AfterShow? = null,
    ): List<DoorRowData> {
        fun BaseItem.added(): LocalDate? = data.dateCreated?.toLocalDate()

        val resuming = partWay.distinctBy { it.titleId }
        val resumingIds = resuming.mapTo(HashSet()) { it.titleId }
        val next = nextUp.distinctBy { it.titleId }.filter { it.titleId !in resumingIds }
        val newEpisodes = newEpisodes(if (withNewEpisodes) next else emptyList(), today)
        val newIds = newEpisodes.items.mapTo(HashSet()) { it.id }

        val following = after?.takeIf { it.pick.id !in resumingIds && next.none { n -> n.titleId == it.pick.id } }
        val watching = (resuming + next + listOfNotNull(following?.pick)).mapTo(HashSet()) { it.titleId }
        val titles = newest.filter { it.titleId !in watching && !it.played }
        val todays = titles.filter { it.added() == today }
        val arrivedToday = todays.filter { it.id in asked } + todays.filter { it.id !in asked }
        val arrived =
            arrivedToday
                .ifEmpty { titles.filter { it.added()?.isAfter(today.minusDays(WEEK_DAYS)) == true } }
                .take(ARRIVED)
        val arrivedIds = arrived.mapTo(HashSet()) { it.titleId }
        val keep =
            WatchingOrder.sort(
                partWay = resuming,
                nextUp = next.filter { it.id !in newIds } + listOfNotNull(following?.pick),
                lastWatched = if (following == null) lastWatched else lastWatched + (following.pick.id to following.finishedAt),
                today = today,
            )
        val coming = soon.filter { it.show.id !in watching && it.show.id !in arrivedIds }.distinctBy { it.show.id }

        return listOf(
            DoorRowData(
                key = DoorViewModel.KEEP,
                title = "Keep watching",
                items = keep,
                chips = following?.let { mapOf(it.pick.id.toString() to "After ${it.name}") }.orEmpty(),
                notes = following?.let { mapOf(it.pick.id.toString() to "You finished ${it.name}. This one comes closest.") }.orEmpty(),
            ),
            newEpisodes,
            DoorRowData(
                key = DoorViewModel.ARRIVED,
                title = if (arrivedToday.isEmpty()) "Arrived this week" else "Arrived today",
                items = arrived,
                chips = arrived.filter { it.id in asked }.associate { it.id.toString() to "You asked" },
                notes = arrived.associate { it.id.toString() to arrivedNote(it, it.id in asked, today) },
            ),
            DoorRowData(
                key = DoorViewModel.COMING,
                title = "Coming up",
                items = coming.map { it.show },
                days = coming.associate { it.show.id.toString() to dayWords(it.day, today) },
                notes =
                    coming.associate { it.show.id.toString() to TopLine.coming(it, today) },
            ),
        )
    }

    /**
     * New episodes for you (Ben 2026-12-27), on Home and Shows: the next episode of each show in [nextUp] that arrived this
     * week, the newest first, with the day it came. Once it's started, or after a week, it stands with the others again.
     */
    fun newEpisodes(
        nextUp: List<BaseItem>,
        today: LocalDate,
    ): DoorRowData {
        val items =
            nextUp
                .filter { WatchingOrder.isNew(it, today) }
                .distinctBy { it.titleId }
                .sortedByDescending { it.data.dateCreated }

        fun line(
            item: BaseItem,
            day: String,
        ) = listOfNotNull(wideCardLine(item), day).joinToString(" · ")

        fun day(item: BaseItem) = item.data.dateCreated?.let { arrivedWords(it.toLocalDate(), today) } ?: "Today"
        return DoorRowData(
            key = DoorViewModel.NEW_EPISODES,
            title = "New episodes for you",
            items = items,
            chips = items.associate { it.id.toString() to line(it, day(it)) },
        )
    }

    /** "Today", "Yesterday" or "Sunday", for something that arrived in the last week */
    fun arrivedWords(
        day: LocalDate,
        today: LocalDate,
    ): String =
        when {
            !day.isBefore(today) -> "Today"
            day == today.minusDays(1) -> "Yesterday"
            else -> day.dayOfWeek.getDisplayName(TextStyle.FULL, Locale.US)
        }

    private fun arrivedNote(
        item: BaseItem,
        asked: Boolean,
        today: LocalDate,
    ): String =
        if (asked) {
            "It's here. You asked for it."
        } else {
            TopLine.came(item.data.dateCreated?.toLocalDate() ?: today, today)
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
