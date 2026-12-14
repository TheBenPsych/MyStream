package com.github.damontecres.wholphin.ui.music

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** Playlist covers (Ben 2026-12-14): a drawing is picked by whole words in the playlist's name */
class PlaylistCoversTest {
    @Test
    fun aWordMustStandOnItsOwn() {
        assertTrue(PlaylistCovers.hasWord("rock", "rock"))
        assertTrue(PlaylistCovers.hasWord("classic rock!", "rock"))
        assertTrue(PlaylistCovers.hasWord("hip-hop/rap", "rap"))
        assertTrue(PlaylistCovers.hasWord("hip-hop/rap", "hip-hop"))
        assertTrue(PlaylistCovers.hasWord("my leg day mix", "leg day"))
        assertFalse(PlaylistCovers.hasWord("popcorn", "pop"))
        assertFalse(PlaylistCovers.hasWord("trapped", "rap"))
        assertFalse(PlaylistCovers.hasWord("carpet", "car"))
    }
}
