package com.github.damontecres.wholphin.ui.door

import com.github.damontecres.wholphin.data.model.BaseItem
import org.jellyfin.sdk.model.api.BaseItemDto
import org.jellyfin.sdk.model.api.BaseItemKind
import org.jellyfin.sdk.model.extensions.ticks
import java.time.LocalDate
import java.time.format.TextStyle
import java.util.Locale
import kotlin.math.roundToInt

/*
 * The big thin words at the top of Home, Movies, Shows and Anime and on a title's own page (Ben 2026-12-28): one short
 * sentence that helps you choose ("22 minutes left. Done by 8:04."). It is always true, and there is none when there is
 * nothing useful to say. This file only words them, so it can be tested without a TV; the browser says the same.
 */
internal object TopLine {
    private const val NIGHTS_A_WEEK = 7
    private const val NIGHTS_A_MONTH = 30.4f
    private const val NIGHTS_A_YEAR = 365f
    private const val WEEKS_UP_TO = 60
    private const val MONTHS_UP_TO = 330
    private const val LONG_AGO_DAYS = 7L
    private val NUMBERS = listOf("No", "One", "Two", "Three", "Four", "Five", "Six", "Seven", "Eight", "Nine", "Ten")

    /** What there is to say about [item] by itself, in any row. [at] words the time so many minutes from now ("8:04"). */
    fun about(
        item: BaseItem,
        today: LocalDate,
        at: (Long) -> String,
        /** This episode is the one to watch next (Keep watching and Up next), not just any one */
        next: Boolean = false,
    ): String? {
        val d = item.data
        val left = minutesLeft(d)
        return when {
            item.playbackPosition.inWholeSeconds > 0 && left != null -> "${lengthLeft(left)} left. Done by ${at(left)}."
            item.type == BaseItemKind.EPISODE -> episode(item, today, left, at, next)
            item.type == BaseItemKind.SERIES -> show(d)
            item.played -> watched(d, today)
            left != null -> "Start now, done by ${at(left)}."
            else -> null
        }
    }

    /** Good for tonight late in the evening: "Short enough for tonight. You'd be done by 12:48." Null for a long one. */
    fun late(
        item: BaseItem,
        at: (Long) -> String,
    ): String? =
        minutesLeft(item.data)
            ?.takeIf { item.type == BaseItemKind.MOVIE && it <= SHORT_MINUTES && item.playbackPosition.inWholeSeconds == 0L }
            ?.let { "Short enough for tonight. You'd be done by ${at(it)}." }

    /** From ten in the evening until four in the morning a short movie is the better idea */
    fun isLate(hour: Int): Boolean = hour >= LATE_FROM || hour < LATE_UNTIL

    /** Late in the evening the short movies go first; the rest keep their order */
    fun shortFirst(
        items: List<BaseItem>,
        hour: Int,
    ): List<BaseItem> = if (isLate(hour)) items.sortedBy { (minutesLeft(it.data) ?: Long.MAX_VALUE) > SHORT_MINUTES } else items

    private fun episode(
        item: BaseItem,
        today: LocalDate,
        left: Long?,
        at: (Long) -> String,
        next: Boolean,
    ): String? {
        val airs = item.data.premiereDate?.toLocalDate()
        val came =
            item.data.dateCreated
                ?.takeIf { WatchingOrder.isNew(item, today) }
                ?.let { came(it.toLocalDate(), today) }
        val first =
            when {
                item.played -> return watched(item.data, today)
                airs != null && airs.isAfter(today) -> return "It comes ${day(airs, today)}."
                came != null -> came
                next -> "The next episode."
                else -> left?.let { "${lengthLeft(it)}." }
            }
        return listOfNotNull(first, left?.let { "Done by ${at(it)}." }).joinToString(" ").takeIf { it.isNotEmpty() }
    }

    /** "It came today.", "It came on Sunday." */
    fun came(
        day: LocalDate,
        today: LocalDate,
    ): String {
        val said = Tonight.arrivedWords(day, today)
        return if (said == "Today" || said == "Yesterday") "It came ${said.lowercase(Locale.US)}." else "It came on $said."
    }

    /** "The next episode comes tomorrow.", "Season 2 starts on Sunday." */
    fun coming(
        next: SoonShow,
        today: LocalDate,
    ): String {
        val day = day(next.day, today)
        return if (next.episode == 1) "Season ${next.season} starts $day." else "The next episode comes $day."
    }

    /** "today", "tomorrow", "on Sunday", "on January 9" */
    private fun day(
        day: LocalDate,
        today: LocalDate,
    ): String =
        when (val said = Tonight.dayWords(day, today)) {
            "Today", "Tomorrow", "Any day now" -> said.replaceFirstChar { it.lowercase(Locale.US) }
            else -> "on $said"
        }

    /** Just released: "It came out yesterday." */
    fun released(
        day: String?,
        today: LocalDate,
    ): String? {
        val date = day?.let { runCatching { LocalDate.parse(it) }.getOrNull() } ?: return null
        val said =
            when {
                date == today -> "today"
                date == today.minusDays(1) -> "yesterday"
                date.isAfter(today) -> return null
                date.isAfter(today.minusDays(LONG_AGO_DAYS)) -> "on ${date.dayOfWeek.getDisplayName(TextStyle.FULL, Locale.US)}"
                else -> "on ${date.month.getDisplayName(TextStyle.FULL, Locale.US)} ${date.dayOfMonth}"
            }
        return "It came out $said."
    }

    private fun show(d: BaseItemDto): String? {
        val data = d.userData
        val all = d.recursiveItemCount?.takeIf { it > 0 }
        val unseen = data?.unplayedItemCount
        return when {
            data?.played == true -> "You've seen all of it."

            all != null && unseen != null && unseen in 1 until all -> "${episodes(unseen)} left."

            all != null -> nights(all)

            // (how many there are in all isn't known here, so this is all that is sure)
            unseen != null && unseen > 0 -> "${episodes(unseen)} you haven't seen."

            else -> null
        }
    }

    /** "21 episodes. One a night is three weeks." */
    fun nights(count: Int): String =
        when {
            count == 1 -> {
                "Just one episode."
            }

            count < NIGHTS_A_WEEK -> {
                "$count episodes. One a night is ${number(count)} nights."
            }

            count <= WEEKS_UP_TO -> {
                "$count episodes. One a night is ${span((count / NIGHTS_A_WEEK.toFloat()).roundToInt(), "week")}."
            }

            count <= MONTHS_UP_TO -> {
                "$count episodes. One a night is ${span((count / NIGHTS_A_MONTH).roundToInt(), "month")}."
            }

            else -> {
                "$count episodes. One a night is ${span((count / NIGHTS_A_YEAR).roundToInt().coerceAtLeast(1), "year")}."
            }
        }

    private fun span(
        many: Int,
        word: String,
    ) = if (many == 1) "about a $word" else "about ${number(many)} ${word}s"

    /** On a show's own page: how far along you are, or how much there is of a show you haven't started */
    fun showPage(
        series: BaseItem,
        next: BaseItemDto?,
        /** The episodes of the season on the page */
        season: List<BaseItem>,
        started: Boolean,
        episodesLeft: Int?,
        minutesLeft: Long,
        today: LocalDate,
        at: (Long) -> String,
    ): String? {
        val nextItem = next?.let { BaseItem(it, true) }
        // (also when you watch it again: every episode is seen then, but you are part way through this one)
        if (nextItem != null && nextItem.playbackPosition.inWholeSeconds > 0) {
            return about(nextItem, today, at, next = true)
        }
        if (series.played) return "You've seen all of it."
        if (nextItem != null && WatchingOrder.isNew(nextItem, today)) return about(nextItem, today, at, next = true)
        if (started) {
            val here = season.filter { it.data.parentIndexNumber != 0 }
            val left = here.count { !it.played }
            val same = next != null && here.any { it.id == next.id }
            return when {
                same && left == 1 && here.size > 1 -> "The last one of the season."
                same && left in 2..SOON_DONE -> "${number(left, big = true)} episodes left this season."
                episodesLeft != null && episodesLeft > 0 -> "${episodes(episodesLeft)} left."
                else -> null
            }
        }
        val all = episodesLeft?.takeIf { it > 0 } ?: series.data.recursiveItemCount?.takeIf { it > 0 } ?: return null
        val hours = (minutesLeft / 60f).roundToInt()
        return if (hours >= 1) "${episodes(all)}, about ${if (hours == 1) "an hour" else "$hours hours"}." else "${episodes(all)}."
    }

    private fun watched(
        d: BaseItemDto,
        today: LocalDate,
    ): String {
        val day = d.userData?.lastPlayedDate?.toLocalDate() ?: return "You've seen this one."
        val month = day.month.getDisplayName(TextStyle.FULL, Locale.US)
        return when {
            day == today -> "You watched it today."
            day == today.minusDays(1) -> "You watched it yesterday."
            day.year == today.year -> "You watched it in $month."
            else -> "You watched it in $month ${day.year}."
        }
    }

    private fun minutesLeft(d: BaseItemDto): Long? {
        val total = d.runTimeTicks?.ticks ?: return null
        val at = d.userData?.playbackPositionTicks?.ticks
        return (if (at == null) total else total - at).inWholeMinutes.takeIf { it > 0 }
    }

    /** "22 minutes", "1 hour", "1 h 12 min" */
    fun lengthLeft(minutes: Long): String {
        val hours = minutes / 60
        val rest = minutes % 60
        return when {
            minutes == 1L -> "1 minute"
            hours == 0L -> "$minutes minutes"
            rest == 0L -> if (hours == 1L) "1 hour" else "$hours hours"
            else -> "$hours h $rest min"
        }
    }

    fun episodes(count: Int) = if (count == 1) "1 episode" else "$count episodes"

    fun number(
        count: Int,
        big: Boolean = false,
    ): String = NUMBERS.getOrNull(count)?.let { if (big) it else it.lowercase(Locale.US) } ?: "$count"

    /** With this many or fewer to go, the season's end is in sight */
    private const val SOON_DONE = 5

    /** A movie this long still fits late in the evening */
    const val SHORT_MINUTES = 95L
    private const val LATE_FROM = 22
    private const val LATE_UNTIL = 4
}
