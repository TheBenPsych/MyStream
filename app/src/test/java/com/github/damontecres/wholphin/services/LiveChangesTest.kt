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
}
