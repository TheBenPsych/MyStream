package com.github.damontecres.wholphin.games

/**
 * Games "Download or Stream", piece 1 (Ben 2026-12-15): the plain words every game uses. The family never
 * reads "Tower" or "this TV": a game is Download, Downloaded or (later) Stream, and that is the whole vocabulary.
 */
object GameWords {
    /** A downloaded game nobody played for this long may be tidied away when the device runs low on space */
    const val TIDY_DAYS = 60

    /** Below this much free space the device counts as running low */
    const val TIDY_LOW_SPACE = 2L * 1024 * 1024 * 1024

    private const val DAY_MS = 24L * 60 * 60 * 1000

    /** The one word on a game's cover */
    fun coverWord(downloaded: Boolean): String = if (downloaded) "Downloaded" else "Download"

    /**
     * Why Stream is greyed on a game's page. Small consoles never stream (they download in seconds and play
     * with no delay), and neither do PlayStation 1 sized ones (bigger downloads, so no "in seconds" there);
     * for the heavier ones streaming isn't built yet.
     */
    fun streamOffReason(need: PowerNeed?): String =
        when (need) {
            PowerNeed.HEAVY -> "Streaming is coming soon. For now this game downloads."
            PowerNeed.MEDIUM -> "This game plays best downloaded, with no delay, so it doesn't stream."
            else -> "This is a small game. It downloads in seconds and plays best that way, so it never streams."
        }

    /**
     * The quiet line under Keep playing and Start over. A game that isn't on this device any more (tidied away, or
     * last played on another one) says that it downloads first; otherwise how long it has been played.
     */
    fun keepPlayingNote(
        downloaded: Boolean,
        size: String?,
        played: String?,
    ): String? =
        when {
            downloaded -> played
            size != null -> "Downloads first ($size), then picks up where you stopped"
            else -> "Downloads first, then picks up where you stopped"
        }

    /**
     * The downloads to tidy away: only when space is low, only games not played for [TIDY_DAYS] days, never
     * ones kept for trips. Longest unplayed first.
     */
    fun tidyPicks(
        games: List<DownloadedGame>,
        now: Long,
        freeBytes: Long,
    ): List<Int> {
        if (freeBytes >= TIDY_LOW_SPACE) return emptyList()
        val cutOff = now - TIDY_DAYS * DAY_MS
        return games
            .filter { !it.pinned && it.lastPlayed in 1 until cutOff }
            .sortedBy { it.lastPlayed }
            .map { it.ref.id }
    }
}
