package com.github.damontecres.wholphin.services

import org.junit.Assert
import org.junit.Test
import java.util.UUID

class LiveChangesTest {
    @Test
    fun `Jellyfin ids without dashes become ids, anything else is left out`() {
        val id = UUID.fromString("0f8fad5b-d9cb-469f-a165-70867728950e")
        Assert.assertEquals(
            listOf(id, id),
            LiveChanges.ids(listOf("0f8fad5bd9cb469fa16570867728950e", id.toString(), "not-an-id", "")),
        )
        Assert.assertEquals(emptyList<UUID>(), LiveChanges.ids(null))
    }

    @Test
    fun aChangeOnlyTouchesWhatItNames() {
        val mine = UUID.randomUUID()
        val other = UUID.randomUUID()
        Assert.assertTrue(LiveChanges.Change(setOf(mine), library = false).touches(listOf(mine)))
        Assert.assertFalse(LiveChanges.Change(setOf(other), library = false).touches(listOf(mine)))
        // Jellyfin didn't say what changed: it could be anything, so every page takes it
        Assert.assertTrue(LiveChanges.Change(emptySet(), library = true).touches(listOf(mine)))
    }
}
