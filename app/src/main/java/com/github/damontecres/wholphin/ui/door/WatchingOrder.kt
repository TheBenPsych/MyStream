package com.github.damontecres.wholphin.ui.door

import com.github.damontecres.wholphin.data.model.BaseItem
import org.jellyfin.sdk.model.api.BaseItemKind
import java.time.LocalDate
import java.time.LocalDateTime
import java.util.UUID

/** The show an episode belongs to, or the title itself */
internal val BaseItem.titleId: UUID get() = data.seriesId ?: id

/** Finished or part of the way through. A show only says how far you are when its episode count was asked for too. */
internal val BaseItem.started: Boolean
    get() =
        played ||
            (data.userData?.playbackPositionTicks ?: 0L) > 0L ||
            (data.userData?.playedPercentage ?: 0.0) > 0.0

/**
 * Better rows (Ben 2026-12-26): the order of Keep watching and Up next. What you watched last comes first, whether you
 * stopped part of the way or are on to the next episode. A show whose next episode has just arrived counts from the day
 * it arrived, so it comes to the front instead of waiting behind everything you watched since.
 */
internal object WatchingOrder {
    /** An episode counts as new for this long after it arrived... */
    private const val NEW_DAYS = 7L

    /** ...unless it aired long ago (an old episode whose file was replaced isn't a new episode) */
    private const val AIRED_DAYS = 30L

    fun isNew(
        item: BaseItem,
        today: LocalDate,
    ): Boolean {
        if (item.type != BaseItemKind.EPISODE || item.started) return false
        val arrived = item.data.dateCreated?.toLocalDate() ?: return false
        val aired = item.data.premiereDate?.toLocalDate()
        return arrived.isAfter(today.minusDays(NEW_DAYS)) && (aired == null || aired.isAfter(today.minusDays(AIRED_DAYS)))
    }

    /** One card per show. [lastWatched] says when each show was watched last; one it doesn't know keeps its place at the end. */
    fun sort(
        partWay: List<BaseItem>,
        nextUp: List<BaseItem>,
        lastWatched: Map<UUID, LocalDateTime>,
        today: LocalDate,
    ): List<BaseItem> {
        fun at(item: BaseItem): LocalDateTime {
            val watched = item.data.userData?.lastPlayedDate
            val show = lastWatched[item.titleId]
            val arrived = item.data.dateCreated?.takeIf { isNew(item, today) }
            return listOfNotNull(watched, show, arrived).maxOrNull() ?: LocalDateTime.MIN
        }
        return (partWay + nextUp)
            .distinctBy { it.titleId }
            .sortedByDescending { at(it) }
    }
}
