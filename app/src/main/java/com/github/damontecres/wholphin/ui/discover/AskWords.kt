package com.github.damontecres.wholphin.ui.discover

import com.github.damontecres.wholphin.data.model.RequestStatus
import com.github.damontecres.wholphin.services.CantFindEntry
import java.time.LocalDate
import java.time.OffsetDateTime
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.format.DateTimeParseException
import java.time.format.TextStyle
import java.util.Locale

/*
 * What Requests says about an ask in plain words (Ben 2026-12-26): the big sentence at the top of Your asks, and the few
 * words under its cover.
 */

/** The groups of Your asks, closest to ready first */
internal enum class AskGroup(
    val title: String,
) {
    HERE("Here now"),
    COMING("Coming"),
    LOOKING("Looking"),
    WAITING("Waiting for a yes"),
    NO("Said no"),
    BEFORE("Arrived before"),
    ;

    /** The line of light reaches this far */
    val lit: Boolean get() = this == HERE || this == COMING
}

/** [news] = it happened in the last week */
internal fun AskWhere.group(news: Boolean): AskGroup =
    when {
        here -> if (news) AskGroup.HERE else AskGroup.BEFORE
        mood == AskMood.WAITING -> AskGroup.WAITING
        isNo -> AskGroup.NO
        mood == AskMood.STUCK -> AskGroup.LOOKING
        started -> AskGroup.COMING
        else -> AskGroup.LOOKING
    }

/** "20 min left" or "3 hours left"; null when it's days away or not known */
internal fun timeLeft(minutes: Long?): String? =
    when {
        minutes == null || minutes >= 48 * 60 -> null
        minutes < 2 -> "Almost here"
        minutes < 60 -> "$minutes min left"
        minutes < 120 -> "1 hour left"
        else -> "${minutes / 60} hours left"
    }

/** The big words about a movie or show ask */
internal fun RequestEntry.askSentence(
    where: AskWhere,
    lost: CantFindEntry?,
    toBen: Boolean,
): String {
    val name = item?.title ?: "This one"
    val days = manageStuckDays() ?: 0L
    val minutes = minutesLeft
    val percent = downloadPercent?.takeIf { it in 1..99 }
    return when {
        available -> "$name is here. You can watch it now."
        status == RequestStatus.DECLINED -> if (toBen) "You said no to $name." else "Ben said no to $name."
        lost != null -> if (toBen) "No good copy of $name yet." else "Ben couldn't find a good copy of $name yet."
        status == RequestStatus.PENDING -> if (toBen) "$name is waiting for your yes." else "$name is waiting for Ben's yes."
        status == RequestStatus.FAILURE -> if (toBen) "$name is stuck." else "$name is stuck. Ben will have a look."
        downloading && minutes != null && minutes < 2 -> "$name is almost here."
        downloading && minutes != null && minutes < 60 -> "$name is almost here. About $minutes minutes left."
        downloading && minutes != null && minutes < 120 -> "$name is on its way. About an hour left."
        downloading && minutes != null && minutes < 48 * 60 -> "$name is on its way. About ${minutes / 60} hours left."
        downloading && percent != null -> "$name is on its way. $percent% of it is here."
        downloading -> "Found a copy of $name. It's on its way."
        where.started -> "Some of $name is here already."
        manageNotOut() != null -> clock?.outOn?.let { "$name isn't out yet. It comes out ${monthDay(it)}." } ?: "$name isn't out yet."
        days >= MANAGE_STUCK_DAYS -> "Still no good copy of $name after $days days."
        else -> "Looking for a good copy of $name."
    }
}

/** The few words under the cover of a movie or show ask */
internal fun RequestEntry.askCaption(
    where: AskWhere,
    group: AskGroup,
): String =
    when (group) {
        AskGroup.HERE, AskGroup.BEFORE -> {
            "Watch it"
        }

        AskGroup.COMING -> {
            timeLeft(minutesLeft.takeIf { downloading }) ?: downloadPercent?.takeIf { it in 1..99 }?.let { "$it% here" }
                ?: "On its way"
        }

        AskGroup.WAITING -> {
            "Asked ${shortDay(request.createdAt) ?: "for"}"
        }

        AskGroup.NO -> {
            "No"
        }

        AskGroup.LOOKING -> {
            when {
                manageNotOut() != null -> "Not out yet"
                where.mood == AskMood.STUCK -> "No copy yet"
                else -> "Since ${shortDay(request.updatedAt ?: request.createdAt) ?: "today"}"
            }
        }
    }

/** The big words about a song, album, book or manga ask */
internal fun AskLine.askSentence(
    where: AskWhere,
    toBen: Boolean,
): String =
    when (pill.state) {
        AskState.READY -> {
            if (isMusic) "$title is here. You can play it now." else "$title is here. You can read it now."
        }

        AskState.GETTING -> {
            if (where.place ==
                ASK_COMING
            ) {
                "$title is on its way. ${where.words}."
            } else {
                "Found a copy of $title. It's on its way."
            }
        }

        AskState.LOOKING -> {
            "Looking for a good copy of $title."
        }

        AskState.CANT -> {
            "No good copy of $title yet."
        }

        AskState.ASKED -> {
            if (toBen) "$title is waiting for your yes." else "$title is waiting for Ben's yes."
        }
    }

/** The few words under its cover */
internal fun AskLine.askCaption(group: AskGroup): String =
    when (group) {
        AskGroup.HERE, AskGroup.BEFORE -> if (isMusic) "Play it" else "Read it"
        AskGroup.COMING -> "On its way"
        AskGroup.WAITING -> "Asked"
        AskGroup.NO -> "No"
        AskGroup.LOOKING -> if (pill.state == AskState.CANT) "No copy yet" else "Looking"
    }

internal val AskLine.isMusic: Boolean get() = key.startsWith("music-")

/** "one" to "ten", then the number itself */
internal fun inWords(count: Int): String = NUMBER_WORDS.getOrNull(count - 1) ?: count.toString()

/** "Dec 3" */
private fun monthDay(day: LocalDate): String = day.format(DateTimeFormatter.ofPattern("MMM d", Locale.US))

/** "today", "yesterday", "Friday" or "Dec 3" */
internal fun shortDay(stamp: String?): String? {
    val day =
        try {
            stamp?.let { OffsetDateTime.parse(it).atZoneSameInstant(ZoneId.systemDefault()).toLocalDate() } ?: return null
        } catch (_: DateTimeParseException) {
            return null
        }
    val today = LocalDate.now()
    return when {
        day == today -> "today"
        day == today.minusDays(1) -> "yesterday"
        day.isAfter(today.minusDays(7)) -> day.dayOfWeek.getDisplayName(TextStyle.FULL, Locale.US)
        else -> monthDay(day)
    }
}

private val NUMBER_WORDS = listOf("one", "two", "three", "four", "five", "six", "seven", "eight", "nine", "ten")
