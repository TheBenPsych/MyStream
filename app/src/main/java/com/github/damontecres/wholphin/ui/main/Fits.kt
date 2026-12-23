package com.github.damontecres.wholphin.ui.main

import com.github.damontecres.wholphin.data.model.BaseItem
import org.jellyfin.sdk.model.api.BaseItemKind
import org.jellyfin.sdk.model.extensions.ticks
import java.time.Duration
import java.time.LocalDateTime
import java.time.temporal.ChronoUnit
import java.util.UUID

/** Something that could be watched tonight, how many minutes of it are left, and a few words about it */
data class FitTitle(
    val item: BaseItem,
    val minutes: Int,
    val words: String,
)

/** Someone who could be on the couch */
data class FitPerson(
    val id: UUID,
    val name: String,
)

/**
 * Light Trails (Ben approved 2026-12-23): What fits tonight, the second word at the top of Home. You say when you want
 * to be done and who's here, and it shows what still fits. This file only works it out, so it can be tested without a TV.
 */
object Fits {
    const val STOPS = 6
    private const val HALF_HOUR = 30L

    /** A stop this close is no use: nothing would fit */
    private const val LEAST_MINUTES = 15L
    private const val MOST = 60

    /** The next half hours to be done by (the ones at least a quarter of an hour away) */
    fun stops(now: LocalDateTime): List<LocalDateTime> {
        val hour = now.truncatedTo(ChronoUnit.HOURS)
        val first = generateSequence(hour) { it.plusMinutes(HALF_HOUR) }.first { minutesTo(now, it) >= LEAST_MINUTES }
        return List(STOPS) { first.plusMinutes(HALF_HOUR * it) }
    }

    fun minutesTo(
        now: LocalDateTime,
        stop: LocalDateTime,
    ): Long = Duration.between(now, stop).toMinutes()

    /**
     * What fits in [minutes] (null = as late as you like), the longest first, so the evening is used well.
     * Anything someone who's here has already seen is left out.
     */
    fun fitting(
        titles: List<FitTitle>,
        minutes: Long?,
        seen: Map<UUID, Set<UUID>>,
        here: Set<UUID>,
    ): List<FitTitle> {
        val gone = here.flatMapTo(HashSet()) { seen[it].orEmpty() }
        return titles
            .filter { (minutes == null || it.minutes <= minutes) && it.item.id !in gone }
            .let { fits -> if (minutes == null) fits else fits.sortedByDescending { it.minutes } }
            .take(MOST)
    }

    /** A title with the time it still takes, or null when Jellyfin doesn't know how long it is */
    fun title(item: BaseItem): FitTitle? {
        val total = item.data.runTimeTicks?.ticks ?: return null
        val left = (total - item.playbackPosition).inWholeSeconds
        if (left < LEAST_SECONDS) return null
        val minutes = ((left + 59) / 60).toInt()
        val d = item.data
        val long = lengthWords(minutes)
        val started = item.playbackPosition.inWholeSeconds > 0
        val words =
            when (item.type) {
                BaseItemKind.EPISODE -> {
                    val at = listOfNotNull(d.parentIndexNumber?.let { "S$it" }, d.indexNumber?.let { "E$it" }).joinToString(" ")
                    "$at · $long".removePrefix(" · ")
                }

                BaseItemKind.SERIES -> {
                    "First episode · $long"
                }

                else -> {
                    long
                }
            }
        return FitTitle(item, minutes, if (started) "$words left" else words)
    }

    /** "2h 6m" */
    fun lengthWords(minutes: Int): String = if (minutes >= 60) "${minutes / 60}h ${minutes % 60}m" else "${minutes}m"

    private const val LEAST_SECONDS = 120L

    /** "14 things fit in the next 2 hours and 10 minutes" */
    fun countWords(
        count: Int,
        minutes: Long?,
        together: Boolean,
    ): String {
        if (minutes == null) return "$count that ${if (together) "nobody here has" else "you haven't"} finished"
        val hours = minutes / 60
        val rest = minutes % 60
        val time =
            listOfNotNull(
                hours.takeIf { it > 0 }?.let { if (it == 1L) "hour" else "$it hours" },
                rest.takeIf { it > 0 }?.let { if (it == 1L) "1 minute" else "$it minutes" },
            ).joinToString(" and ")
        return "${if (count == 1) "1 thing fits" else "$count things fit"} in the next $time"
    }
}
