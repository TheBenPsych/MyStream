package com.github.damontecres.wholphin.ui.discover

import com.github.damontecres.wholphin.services.FRESH_WAIT_MS
import com.github.damontecres.wholphin.services.NO_COPY_WAIT_MS
import com.github.damontecres.wholphin.services.freshOrKept
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.async
import kotlinx.coroutines.delay
import kotlinx.coroutines.test.currentTime
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.json.Json
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import java.util.UUID

/** Ben 2026-12-28: the Isekai Top 10 first had shows he already has, then took them away */
@OptIn(ExperimentalCoroutinesApi::class)
class OwnedBeforeRowsTest {
    @Test
    fun freshListWinsWhenTowerIsQuick() =
        runTest {
            val fresh =
                async {
                    delay(1_000)
                    "fresh"
                }
            assertEquals("fresh", freshOrKept(fresh) { "kept" })
        }

    @Test
    fun slowTowerGivesTheKeptCopy() =
        runTest {
            val fresh = CompletableDeferred<String>()
            assertEquals("kept", freshOrKept(fresh) { "kept" })
            assertEquals(FRESH_WAIT_MS, currentTime)
        }

    @Test
    fun withoutACopyItWaitsLongerButNotForever() =
        runTest {
            val slow =
                async {
                    delay(FRESH_WAIT_MS + 2_000)
                    "fresh"
                }
            assertEquals("fresh", freshOrKept(slow) { null })
            val before = currentTime
            assertNull(freshOrKept(CompletableDeferred<String>()) { null })
            assertEquals(FRESH_WAIT_MS + NO_COPY_WAIT_MS, currentTime - before)
        }

    @Test
    fun theKeptCopyReadsBackTheSame() {
        val owned =
            OwnedAnime(
                ids = setOf(1),
                malIds = setOf(5),
                names = setOf("slime"),
                shows = mapOf("al:1" to OwnedShow(UUID.randomUUID(), 456, true)),
                library = setOf("TV-456"),
                mapped = mapOf("mal:5" to "TV-456"),
            )
        val text = Json.encodeToString(OwnedAnime.serializer(), owned)
        assertEquals(owned, Json.decodeFromString(OwnedAnime.serializer(), text))
    }
}
