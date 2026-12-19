package com.github.damontecres.wholphin.services

import org.jellyfin.sdk.model.api.BaseItemDto
import java.util.UUID

/**
 * Ben 2026-12-07: opening a show from Continue watching showed plain "Play" until the show page had worked out
 * the episode again, so pressing Play early flashed "Resume S2 · E5" and then started. The card you pressed already
 * knows that episode, so it is remembered here (episodes part way through only) and the show page's Play button
 * names it and plays it straight away. The page still checks in the background and wins if it finds otherwise.
 */
object ClickedEpisode {
    private const val KEEP = 64
    private val clicked = LinkedHashMap<UUID, BaseItemDto>()

    /** A card is about to open its show's page: remember the episode when it's part way through */
    fun remember(episode: BaseItemDto) {
        if (!isPartWay(episode)) return
        synchronized(clicked) {
            clicked.remove(episode.id)
            clicked[episode.id] = episode
            while (clicked.size > KEEP) clicked.remove(clicked.keys.first())
        }
    }

    private val pinned = LinkedHashMap<UUID, BaseItemDto>()

    /**
     * Ben 2026-12-19: a card that stands for one episode on its own (a Christmas special in the holiday row) is about
     * to open its show's page: Play names that episode, watched or not, instead of the show's next episode
     */
    fun pin(episode: BaseItemDto) {
        synchronized(clicked) {
            pinned.remove(episode.id)
            pinned[episode.id] = episode
            while (pinned.size > KEEP) pinned.remove(pinned.keys.first())
        }
    }

    /** The pinned episode for [episodeId], used once (the page that opens takes it) */
    fun takePinned(episodeId: UUID?): BaseItemDto? = episodeId?.let { synchronized(clicked) { pinned.remove(it) } }

    /** The episode remembered for [episodeId] (the one in the show page's address), if any */
    fun take(episodeId: UUID?): BaseItemDto? = episodeId?.let { synchronized(clicked) { clicked[it] } }

    fun isPartWay(episode: BaseItemDto): Boolean = episode.userData?.played != true && (episode.userData?.playbackPositionTicks ?: 0L) > 0L

    /** "Resume S2 · E5", "Play S2 · E6", "Play Mugen Train" (a movie in Specials); null when it can't tell */
    fun playLabel(episode: BaseItemDto): String? {
        val where =
            if (episode.parentIndexNumber == 0) {
                episode.name?.take(28).orEmpty()
            } else {
                listOfNotNull(
                    episode.parentIndexNumber?.let { "S$it" },
                    episode.indexNumber?.let { "E$it" },
                ).joinToString(" · ")
            }
        if (where.isBlank()) return null
        // A saved spot means Resume, also on an episode marked watched that you went back to (Ben 2026-12-09)
        return (if ((episode.userData?.playbackPositionTicks ?: 0L) > 0L) "Resume " else "Play ") + where
    }

    internal fun clear() =
        synchronized(clicked) {
            clicked.clear()
            pinned.clear()
        }
}
