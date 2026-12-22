package com.github.damontecres.wholphin.ui.door

import com.github.damontecres.wholphin.data.model.BaseItem
import org.jellyfin.sdk.model.api.BaseItemKind
import java.time.LocalDate
import java.time.format.TextStyle
import java.time.temporal.ChronoUnit
import java.util.Locale
import java.util.UUID

/*
 * New UI 2 (Ben 2026-12-21, "Home about tonight"): Home's first row is about tonight. One row of wide cards holds what
 * you're watching, what arrived today and what's coming up, each part under its own small name. Up next moved in with
 * Keep watching, and a day's new titles no longer need Recently added. The rest of what you're watching stands at the
 * end, so nothing is lost. This file only sorts and words it, so it can be tested without a TV.
 */

/** A named part of a row, starting at card [at] */
@kotlinx.serialization.Serializable
data class RowPart(
    val name: String,
    val at: Int,
)

/** The next episode of a show on its way, from Tower: [show] is the show's card */
data class SoonShow(
    val show: BaseItem,
    val season: Int,
    val episode: Int,
    val day: LocalDate,
)

internal object Tonight {
    /** So many cards of what you're watching come first (part-way titles, then next episodes); the rest go last */
    const val WATCHING = 7
    private const val PART_WAY = 4
    private const val ARRIVED = 10
    private const val WEEK_DAYS = 7L

    private val BaseItem.titleId: UUID get() = data.seriesId ?: id

    fun row(
        partWay: List<BaseItem>,
        nextUp: List<BaseItem>,
        /** The newest movies and shows on Glowfin, newest first */
        newest: List<BaseItem>,
        /** Titles this person asked for that are here now */
        asked: Set<UUID>,
        soon: List<SoonShow>,
        today: LocalDate,
    ): DoorRowData {
        fun BaseItem.added(): LocalDate? = data.dateCreated?.toLocalDate()

        val resuming = partWay.distinctBy { it.titleId }
        val resumingIds = resuming.mapTo(HashSet()) { it.titleId }
        val next = nextUp.distinctBy { it.titleId }.filter { it.titleId !in resumingIds }
        // An episode that came in today of a show you watch belongs with today's arrivals, not with the older ones
        val (freshEpisodes, laterEpisodes) = next.partition { it.added() == today }

        val first = resuming.take(PART_WAY).toMutableList()
        first += laterEpisodes.take(WATCHING - first.size)
        first += resuming.drop(PART_WAY).take(WATCHING - first.size)

        val watching = (resuming + next).mapTo(HashSet()) { it.titleId }
        val titles = newest.filter { it.titleId !in watching && !it.played }
        val todays = titles.filter { it.added() == today }
        val arrivedToday = (todays.filter { it.id in asked } + freshEpisodes + todays.filter { it.id !in asked }).take(ARRIVED)
        val arrived =
            arrivedToday.ifEmpty {
                titles.filter { it.added()?.isAfter(today.minusDays(WEEK_DAYS)) == true }.take(ARRIVED)
            }
        val arrivedIds = arrived.mapTo(HashSet()) { it.titleId }
        val firstIds = first.mapTo(HashSet()) { it.titleId }
        val rest = (resuming + next).filter { it.titleId !in firstIds && it.titleId !in arrivedIds }
        val coming = soon.filter { it.show.id !in watching && it.show.id !in arrivedIds }.distinctBy { it.show.id }

        val cards = mutableListOf<BaseItem>()
        val parts = mutableListOf<RowPart>()

        fun part(
            name: String,
            items: List<BaseItem>,
        ) {
            if (items.isEmpty()) return
            parts += RowPart(name, cards.size)
            cards += items
        }
        part("Keep watching", first)
        part(if (arrivedToday.isEmpty()) "Arrived this week" else "Arrived today", arrived)
        part("Coming up", coming.map { it.show })
        part("More you're watching", rest)

        val notes = HashMap<String, String>()
        arrived.forEach { notes[it.id.toString()] = arrivedNote(it, it.id in asked) }
        coming.forEach { notes[it.show.id.toString()] = "${dayWords(it.day, today)} · S${it.season} · E${it.episode}" }
        return DoorRowData(
            key = DoorViewModel.TONIGHT,
            title = "",
            items = cards,
            parts = parts,
            chips = notes,
            note = line(arrivedToday.size, coming.size),
        )
    }

    private fun arrivedNote(
        item: BaseItem,
        asked: Boolean,
    ): String {
        val d = item.data
        return when {
            asked -> "You asked for this"
            item.type == BaseItemKind.EPISODE -> "New episode · S${d.parentIndexNumber ?: 1} · E${d.indexNumber ?: 1}"
            item.type == BaseItemKind.SERIES -> "New show"
            else -> "New movie"
        }
    }

    /** "Two new things today, three on the way." (null when there is nothing to say) */
    fun line(
        arrived: Int,
        coming: Int,
    ): String? {
        val new =
            when (arrived) {
                0 -> "Nothing new today"
                1 -> "One new thing today"
                else -> "${number(arrived).replaceFirstChar { it.uppercase() }} new things today"
            }
        return when {
            coming > 0 -> "$new, ${number(coming)} on the way."
            arrived > 0 -> "$new."
            else -> null
        }
    }

    private fun number(n: Int): String = NUMBERS.getOrNull(n) ?: n.toString()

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

    private val NUMBERS = listOf("none", "one", "two", "three", "four", "five", "six", "seven", "eight", "nine", "ten")
}
