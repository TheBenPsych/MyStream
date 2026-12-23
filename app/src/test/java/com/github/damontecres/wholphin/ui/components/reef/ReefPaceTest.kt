package com.github.damontecres.wholphin.ui.components.reef

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ReefPaceTest {
    private fun ReefPace.run(
        pictures: Int,
        seconds: (Int) -> Float,
    ) = (0 until pictures).count { struggling(seconds(it)) }

    @Test
    fun `a TV that keeps up is left alone, at any refresh rate`() {
        for (seconds in listOf(1 / 30f, 1 / 25f, 1 / 23.976f)) {
            assertEquals(0, ReefPace().run(5_000) { seconds })
        }
    }

    @Test
    fun `a slow start or a hiccup now and then doesn't count`() {
        assertEquals(0, ReefPace().run(5_000) { if (it < 40 || it % 10 == 0) .2f else 1 / 30f })
    }

    @Test
    fun `a TV that is often late steps down within seconds, then gets time to settle`() {
        val pace = ReefPace()
        val first = (0..1_000).first { pace.struggling(.05f) }
        assertTrue("Took $first pictures", first in 100..200)
        val second = (0..1_000).first { pace.struggling(.05f) }
        assertTrue("Took $second pictures", second in 100..200)
    }

    @Test
    fun `it starts at the step that worked last time and tries a better one after two weeks`() {
        assertEquals(ReefStep.FULL, ReefMemory.start(0, 20_000, lite = false))
        assertEquals(ReefStep.LITTLE, ReefMemory.start(3, 3, lite = false))
        assertEquals(ReefStep.LESS, ReefMemory.start(3, 14, lite = false))
        assertEquals(ReefStep.LESS, ReefMemory.start(0, 3, lite = true))
        assertEquals(ReefStep.SMALLEST, ReefMemory.start(5, 3, lite = true))
        assertEquals(ReefStep.SMALLEST, ReefMemory.start(99, 3, lite = false))
    }

    @Test
    fun `every step asks less of the TV than the one before`() {
        val steps = generateSequence(ReefStep.FULL) { it.lighter }.toList()
        assertEquals(ReefStep.entries, steps)
        assertNull(ReefStep.SMALLEST.lighter)
        steps.zipWithNext { a, b ->
            assertTrue(b.longestSide <= a.longestSide)
            assertTrue(b.backdrop <= a.backdrop && b.backdrop <= b.longestSide)
            assertTrue(b.animals < a.animals && b.visitors < a.visitors && b.fish < a.fish)
            assertTrue(b.far <= a.far && b.jellies <= a.jellies && b.rough >= a.rough)
            assertFalse(!a.smoothEdges && b.smoothEdges)
            assertFalse(!a.reflections && b.reflections)
        }
    }

    @Test
    fun `a slow TV gets fewer things before the picture gets less sharp`() {
        val sharp = ReefStep.entries.filter { it.longestSide == ReefStep.FULL.longestSide }
        assertEquals(ReefStep.entries.take(4), sharp)
        assertTrue(sharp.last().visitors <= ReefStep.FULL.visitors / 3)
        assertTrue(sharp.all { it.smoothEdges })
    }
}
