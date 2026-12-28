package com.github.damontecres.wholphin.services

import com.github.damontecres.wholphin.data.model.BaseItem
import org.jellyfin.sdk.model.api.BaseItemDto
import org.jellyfin.sdk.model.api.BaseItemKind
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.UUID

/** Live TV's On now rows, its types by number, and finding the right episode (Ben 2026-12-28) */
class LiveRowsTest {
    @Test
    fun `types come from the number, in the old and the new list`() {
        val old = liveTypes(listOf(101, 201, 1302))
        assertEquals("Movies", old(201))
        assertEquals("Holiday", old(1302))
        val new = liveTypes(listOf(101, 201, 301, 2801))
        assertEquals("Local News", new(201))
        assertEquals("Movies", new(499))
        assertEquals("Relax & Scenery", new(2801))
        assertEquals(NO_TYPE, new(5001))
    }

    @Test
    fun `each row holds what its name says`() {
        val channels =
            listOf(
                channel(101, "World News", "News", show("Evening Report", -10, 50)),
                channel(301, "Cinema", "Movies", show("Copper Country", -4, 108)),
                channel(302, "Late Cinema", "Movies", show("Salt Road", -60, 40), show("The Quiet Coast", 20, 130)),
                // Started too long ago, starts too far off, and too short to be a movie
                channel(303, "Old Cinema", "Movies", show("Dry Creek", -40, 60), show("Low Water", 60, 170)),
                channel(304, "Shorts", "Movies", show("A Short One", -5, 20)),
                channel(501, "Night Ferry", "Drama & Crime", show("Night Ferry", -20, 25)),
                channel(502, "Harbor Mysteries", "Drama & Crime", show("The Lantern Room", -12, 48)),
                channel(2801, "Fireplace", "Relax & Scenery", noGuide = true),
            )
        val lantern = KnownTitle(UUID.randomUUID(), watched = true)
        val rows =
            LiveRows.build(
                channels,
                counts = mapOf("live:cinema" to 1, "live:world news" to 2, "live:night ferry" to 9),
                known = mapOf("lanternroom" to lantern),
                now = NOW,
            )
        assertEquals(LiveRowKind.entries, rows.map { it.kind })
        assertEquals(listOf("Night Ferry", "World News"), rows[0].cards.map { it.schedule.title })
        assertEquals(listOf("Copper Country", "The Quiet Coast"), rows[1].cards.map { it.program.showName() })
        assertEquals(listOf(lantern), rows[2].cards.map { it.known })
        assertEquals(listOf("World News"), rows[3].cards.map { it.schedule.title })
        assertEquals(listOf("Night Ferry"), rows[4].cards.map { it.schedule.title })
        assertEquals(listOf("Fireplace"), rows[5].cards.map { it.schedule.title })
    }

    @Test
    fun `rows with nothing in them are left out`() {
        assertTrue(LiveRows.build(emptyList(), emptyMap(), emptyMap(), NOW).isEmpty())
        val one = listOf(channel(501, "Harbor Mysteries", "Drama & Crime", show("The Lantern Room", -12, 48)))
        assertTrue(LiveRows.build(one, emptyMap(), emptyMap(), NOW).isEmpty())
    }

    @Test
    fun `names are compared by their words`() {
        assertEquals(titleKey("The Nanny (1993)"), titleKey("nanny"))
        assertEquals(titleKey("Law & Order"), titleKey("Law and Order"))
        assertTrue(titleKey("Frasier") != titleKey("Frasier Crane"))
        assertTrue(sameYear(1999, 2000) && sameYear(null, 2000) && !sameYear(1984, 2021))
    }

    @Test
    fun `watch from the start never picks a wrong episode`() {
        val episodes = listOf(episode(1, 1, "Pilot"), episode(1, 2, "Low Water"), episode(2, 1, "Pilot"))
        assertEquals("Low Water", pickEpisode(episodes, titleKey("Low Water"), null, null)?.name)
        assertEquals(2, pickEpisode(episodes, titleKey("Pilot"), 2, 1)?.parentIndexNumber)
        // The numbers alone are fine when the guide gives no name
        assertEquals("Low Water", pickEpisode(episodes, "", 1, 2)?.name)
        // Two with that name and no numbers, or a name that isn't there: rather nothing
        assertNull(pickEpisode(episodes, titleKey("Pilot"), null, null))
        assertNull(pickEpisode(episodes, titleKey("Something Else"), 1, 2))
    }

    private fun episode(
        season: Int,
        number: Int,
        name: String,
    ) = BaseItemDto(id = UUID.randomUUID(), type = BaseItemKind.EPISODE, name = name, parentIndexNumber = season, indexNumber = number)

    private fun show(
        name: String,
        from: Int,
        to: Int,
    ) = ChannelProgram(
        BaseItem(BaseItemDto(id = UUID.randomUUID(), type = BaseItemKind.LIVE_TV_PROGRAM, name = name)),
        NOW + from * 60_000L,
        NOW + to * 60_000L,
    )

    private fun channel(
        number: Int,
        name: String,
        type: String,
        vararg shows: ChannelProgram,
        noGuide: Boolean = false,
    ): ChannelSchedule {
        val item = BaseItem(BaseItemDto(id = UUID.randomUUID(), type = BaseItemKind.TV_CHANNEL, name = name))
        val programs = if (noGuide) listOf(ChannelProgram(item, 0L, Long.MAX_VALUE, noGuide = true)) else shows.toList()
        return ChannelSchedule(number, programs, LiveChannel(item.id, name, item), type)
    }

    private companion object {
        const val NOW = 1_800_000_000_000L
    }
}
