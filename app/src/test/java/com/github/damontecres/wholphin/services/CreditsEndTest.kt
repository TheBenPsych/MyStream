package com.github.damontecres.wholphin.services

import org.jellyfin.sdk.model.UUID
import org.jellyfin.sdk.model.api.MediaSegmentDto
import org.jellyfin.sdk.model.api.MediaSegmentType
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class CreditsEndTest {
    private val item = UUID.randomUUID()
    private val sec = 10_000_000L

    private fun seg(
        type: MediaSegmentType,
        start: Long,
        end: Long,
    ) = MediaSegmentDto(id = UUID.randomUUID(), itemId = item, type = type, startTicks = start * sec, endTicks = end * sec)

    @Test
    fun `credits stop where the video's next chapter starts`() {
        val credits = seg(MediaSegmentType.OUTRO, 1290, 1420)
        val chapters = listOf(0L to "Part A", 1290 * sec to "Ending", 1380 * sec to "Epilogue")
        val out = CreditsEnd.clampToChapters(listOf(credits), chapters)
        assertEquals(1380 * sec, out.single().endTicks)
    }

    @Test
    fun `a chapter that is still the credits doesn't cut them short`() {
        val credits = seg(MediaSegmentType.OUTRO, 1290, 1380)
        val chapters = listOf(0L to "Part A", 1290 * sec to "Ending", 1320 * sec to "End Credits")
        assertEquals(credits, CreditsEnd.clampToChapters(listOf(credits), chapters).single())
    }

    @Test
    fun `chapters made from the skip times are not the video's own`() {
        val made = listOf(0L to "Episode", 90L * sec to "Intro", 1290 * sec to "Credits")
        assertTrue(CreditsEnd.fileChapters(made, setOf("Episode", "Recap", "Intro", "Credits", "Preview")).isEmpty())
    }

    @Test
    fun `a scene after the credits is noticed`() {
        val length = 1420 * sec
        assertTrue(CreditsEnd.hasContentAfter(seg(MediaSegmentType.OUTRO, 1290, 1380), length))
        assertFalse(CreditsEnd.hasContentAfter(seg(MediaSegmentType.OUTRO, 1290, 1415), length))
    }

    @Test
    fun `a next time preview after the credits is not a scene`() {
        val length = 1420 * sec
        val credits = seg(MediaSegmentType.OUTRO, 1290, 1390)
        val byChapter = listOf(0L to "Part A", 1290 * sec to "Ending", 1390 * sec to "Preview")
        assertFalse(CreditsEnd.hasContentAfter(credits, length, chapters = byChapter))
        val byTime = listOf(credits, seg(MediaSegmentType.PREVIEW, 1391, 1420))
        assertFalse(CreditsEnd.hasContentAfter(credits, length, segments = byTime))
        val epilogue = listOf(0L to "Part A", 1290 * sec to "Ending", 1390 * sec to "Epilogue")
        assertTrue(CreditsEnd.hasContentAfter(credits, length, chapters = epilogue))
    }

    @Test
    fun `a plain numbered chapter inside the credits doesn't end them`() {
        val credits = seg(MediaSegmentType.OUTRO, 1290, 1420)
        listOf("Chapter 12", "12", "00:22:00", "", null).forEach { name ->
            val chapters = listOf(0L to "Chapter 1", 1290 * sec to "Chapter 11", 1350 * sec to name)
            assertEquals(credits, CreditsEnd.clampToChapters(listOf(credits), chapters).single())
        }
        assertTrue(CreditsEnd.namedChapter("Epilogue"))
        assertFalse(CreditsEnd.namedChapter("Chapter 03"))
    }
}
