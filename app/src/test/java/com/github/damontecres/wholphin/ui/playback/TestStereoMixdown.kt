package com.github.damontecres.wholphin.ui.playback

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** Surround is mixed to two speakers in the app, and the voices (centre channel) must survive it */
class TestStereoMixdown {
    @Test
    fun `mono and stereo are left alone`() {
        assertNull(StereoMixdown.mixFor(1))
        assertNull(StereoMixdown.mixFor(2))
        assertNull(StereoMixdown.mixFor(12))
    }

    @Test
    fun `every surround size from 3 to 8 channels gets a mix`() {
        for (channels in 3..8) {
            val mix = StereoMixdown.mixFor(channels)
            assertNotNull(mix)
            assertEquals(channels, mix!!.toLeft.size)
            assertEquals(channels, mix.toRight.size)
        }
    }

    @Test
    fun `voices in the centre of a 5_1 track reach both speakers as loud as the front pair`() {
        val mix = StereoMixdown.mixFor(6)!!
        // Left, Right, Centre, Rumble, Back left, Back right
        val onlyCentre = floatArrayOf(0f, 0f, 1000f, 0f, 0f, 0f)
        val onlyLeft = floatArrayOf(1000f, 0f, 0f, 0f, 0f, 0f)
        assertTrue(mix.left(onlyCentre) > 0f)
        assertEquals(mix.left(onlyCentre), mix.right(onlyCentre), 0.001f)
        assertEquals(mix.left(onlyLeft), mix.left(onlyCentre), 0.001f)
    }

    @Test
    fun `left stays left and right stays right`() {
        for (channels in listOf(6, 8)) {
            val mix = StereoMixdown.mixFor(channels)!!
            val left = FloatArray(channels).also { it[0] = 1000f }
            val backRight = FloatArray(channels).also { it[5] = 1000f }
            assertEquals(0f, mix.right(left), 0.001f)
            assertTrue(mix.left(left) > 0f)
            assertEquals(0f, mix.left(backRight), 0.001f)
            assertTrue(mix.right(backRight) > 0f)
        }
    }
}
