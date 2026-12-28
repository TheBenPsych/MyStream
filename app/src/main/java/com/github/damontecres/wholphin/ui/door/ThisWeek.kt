package com.github.damontecres.wholphin.ui.door

import com.github.damontecres.wholphin.data.model.BaseItem
import java.time.LocalDate

/** Anime > This week (Ben 2026-12-28): the shows that are airing, day by day, and what the top says about each */
internal object ThisWeek {
    private const val WEEK_DAYS = 7L
    private const val LATER = "Later"
    private const val UNKNOWN = "Any day now"

    /** One row for each day that has a show: today's first, then the ones further away, and those whose day isn't known */
    fun days(
        airing: List<AiringShow>,
        today: LocalDate,
    ): List<DoorRowData> {
        fun heading(show: AiringShow): String {
            val day = show.next?.day ?: return UNKNOWN
            return if (day.isBefore(today.plusDays(WEEK_DAYS))) Tonight.dayWords(day, today) else LATER
        }
        val sorted = airing.sortedBy { it.next?.day ?: LocalDate.MAX }
        return sorted.groupBy(::heading).map { (day, shows) ->
            DoorRowData(
                key = "$DAY_KEY$day",
                title = day,
                items = shows.map { it.show },
                notes = shows.mapNotNull { s -> s.next?.let { s.show.id.toString() to TopLine.coming(it, today) } }.toMap(),
                stories = shows.mapNotNull { s -> story(s.show)?.let { s.show.id.toString() to it } }.toMap(),
            )
        }
    }

    /** Where you are in it, for a show you watch; one you haven't started says its own story */
    fun story(show: BaseItem): String? {
        val data = show.data.userData ?: return null
        val left = data.unplayedItemCount
        val all = show.data.recursiveItemCount
        return when {
            show.played || left == 0 -> "You're all caught up on this one. It shows up here as soon as it's ready to play."

            left != null && all != null && left < all -> "${TopLine.episodes(
                left,
            )} you haven't seen ${if (left == 1) "is" else "are"} ready to play."

            else -> null
        }
    }

    const val DAY_KEY = "day-"
}

/**
 * On a TV several short rows stand side by side in one, each name over its own first cover (Sets you've started beside
 * More sets, and the days of the week). A phone keeps them under each other. Null when there is nothing in them.
 */
internal fun sideBySide(
    key: String,
    rows: List<DoorRowData>,
): DoorRowData? {
    val full = rows.filter { it.items.isNotEmpty() }
    if (full.isEmpty()) return null
    return DoorRowData(
        key = key,
        title = "",
        items = full.flatMap { it.items }.distinctBy { it.id },
        heads =
            full.associate {
                it.items
                    .first()
                    .id
                    .toString() to it.title
            },
        notes = full.fold(emptyMap()) { all, row -> all + row.notes },
        stories = full.fold(emptyMap()) { all, row -> all + row.stories },
        facts = full.fold(emptyMap()) { all, row -> all + row.facts },
        standing = full.fold(emptyMap()) { all, row -> all + row.standing },
    )
}
