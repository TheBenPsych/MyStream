package com.github.damontecres.wholphin.services

import org.jellyfin.sdk.model.api.MediaSegmentDto
import org.jellyfin.sdk.model.api.MediaSegmentType

/**
 * Glowfin (Ben 2026-12-10, Overlord S2 E9): lots of anime and shows have a scene after the end credits.
 * The credits are not the end of the episode, so:
 * - "Skip credits" stops where the credits stop. When the video's own chapters start a new part (like
 *   "Epilogue" or "Preview") before the credits time says they end, the skip lands at that chapter.
 * - When the credits finish with real video still to come ([hasContentAfter]), Up next waits for the
 *   end of the video instead of popping up (and counting down) while the credits roll.
 * The same rules are in the browser player (web/js/player.js) and on Tower (benflix_skips.py).
 */
object CreditsEnd {
    /** More than this much video after the credits (15 s) counts as a scene after them */
    const val CONTENT_AFTER_TICKS = 150_000_000L

    /** A chapter has to start this long (10 s) into the credits to end them */
    private const val CHAPTER_INTO_TICKS = 100_000_000L

    /** Chapter names that are still the credits ("Ending", "ED", "End Credits") */
    private val CREDITS_NAMES = Regex("""\b(credits|ending|ed|end titles|outro|closing)\b""", RegexOption.IGNORE_CASE)

    /**
     * The video's own chapters as (start, name), or empty when there are none or they were made from the
     * skip times (see SegmentChapters, which names them [segmentNames]).
     */
    fun fileChapters(
        chapters: List<Pair<Long, String?>>,
        segmentNames: Set<String>,
    ): List<Pair<Long, String?>> = if (chapters.size < 2 || chapters.all { it.second in segmentNames }) emptyList() else chapters

    /** Names a video gets by itself that say nothing about what's in it: "Chapter 12", "Chapter 03", "12", "00:05:00" */
    private val PLAIN_NAMES =
        Regex(
            """^\s*(chapter|chapitre|kapitel|cap[ií]tulo|scene|part)?\s*#?\d+\s*$|^\s*[\d:.]+\s*$""",
            RegexOption.IGNORE_CASE,
        )

    /**
     * Bug check B3 (Ben 2026-12-12): only a chapter with a real name ("Epilogue", "Preview", "Next time") can end
     * the credits. Lots of files only have plain marks ("Chapter 12", or one every 5 minutes); one of those inside
     * the credits made Skip credits stop part way and hid Up next until the very end of the file.
     */
    fun namedChapter(name: String?): Boolean = !name.isNullOrBlank() && !PLAIN_NAMES.matches(name)

    /** Credits end no later than the next chapter of the video that isn't more credits */
    fun clampToChapters(
        segments: List<MediaSegmentDto>,
        chapters: List<Pair<Long, String?>>,
    ): List<MediaSegmentDto> {
        if (chapters.isEmpty() || segments.none { it.type == MediaSegmentType.OUTRO }) return segments
        return segments.map { seg ->
            if (seg.type != MediaSegmentType.OUTRO) return@map seg
            val cut =
                chapters
                    .filter { (start, name) ->
                        start >= seg.startTicks + CHAPTER_INTO_TICKS &&
                            start < seg.endTicks - 20_000_000L &&
                            namedChapter(name) &&
                            !CREDITS_NAMES.containsMatchIn(name.orEmpty())
                    }.minOfOrNull { it.first }
            if (cut != null) seg.copy(endTicks = cut) else seg
        }
    }

    /** True when real video comes after these credits, so they aren't the end of the episode */
    fun hasContentAfter(
        outro: MediaSegmentDto,
        lengthTicks: Long,
    ): Boolean = lengthTicks > 0 && outro.endTicks < lengthTicks - CONTENT_AFTER_TICKS
}
