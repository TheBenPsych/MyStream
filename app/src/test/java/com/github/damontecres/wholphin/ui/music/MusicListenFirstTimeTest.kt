package com.github.damontecres.wholphin.ui.music

import android.content.Context
import com.github.damontecres.wholphin.data.ServerRepository
import com.github.damontecres.wholphin.data.model.BaseItem
import com.github.damontecres.wholphin.data.model.JellyfinUser
import com.github.damontecres.wholphin.services.DiskCache
import com.github.damontecres.wholphin.services.MusicLibrary
import com.github.damontecres.wholphin.services.MusicMe
import com.github.damontecres.wholphin.services.MusicMeState
import com.github.damontecres.wholphin.services.MusicMix
import com.github.damontecres.wholphin.services.MusicThemes
import com.github.damontecres.wholphin.services.UpdateChecker
import io.mockk.coEvery
import io.mockk.every
import io.mockk.mockk
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.jellyfin.sdk.model.api.BaseItemDto
import org.jellyfin.sdk.model.api.BaseItemKind
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import java.io.File
import java.util.UUID

/**
 * Ben 2026-12-28: "Listen tab in music takes a long time to load ... it is a blank page for a while". With nothing saved
 * the rows that are in show at once, the slow ones slot in, and an app update no longer throws the saved page away.
 */
@RunWith(RobolectricTestRunner::class)
@Config(manifest = Config.NONE, sdk = [30])
class MusicListenFirstTimeTest {
    private val context: Context get() = RuntimeEnvironment.getApplication()
    private val me = mockk<JellyfinUser>(relaxed = true) { every { id } returns UUID.randomUUID() }
    private val server = mockk<ServerRepository> { every { currentUser } returns me }
    private val slowMixes = CompletableDeferred<List<MusicMix>>()
    private val slowSongs = CompletableDeferred<List<BaseItem>>()
    private val albums =
        (1..14).map {
            BaseItem(BaseItemDto(id = UUID.randomUUID(), type = BaseItemKind.MUSIC_ALBUM, name = "Album $it"), false)
        }
    private val library =
        mockk<MusicLibrary> {
            coEvery { libraries() } returns listOf(mockk(relaxed = true))
            coEvery { playlists() } returns emptyList()
            coEvery { likedCount() } returns 3
            coEvery { albums(any(), any(), any(), any(), any(), any(), any()) } returns albums
            coEvery { mostPlayedSongs(any()) } coAnswers { slowSongs.await() }
            coEvery { mixes() } coAnswers { slowMixes.await() }
            coEvery { themes() } returns MusicThemes()
        }

    private fun page() =
        MusicDoorViewModel(
            library = library,
            serverRepository = server,
            diskCache = DiskCache(context),
            musicService = mockk(relaxed = true),
            navigationManager = mockk(relaxed = true),
            musicMe = mockk<MusicMe>(relaxed = true) { every { state } returns MutableStateFlow(MusicMeState()) },
            arrivals = mockk(relaxed = true),
            benflixMusic = mockk(relaxed = true),
        )

    private fun mix(
        key: String,
        name: String,
    ) = MusicMix(key, name, "", listOf(UUID.randomUUID()), emptyList())

    @Test
    fun `quick rows show while slow answers are on their way`() =
        runBlocking {
            val vm = page()
            vm.start()
            val early = withTimeout(5_000) { vm.state.first { it.rows.isNotEmpty() } }
            assertFalse(early.loaded)
            assertEquals(listOf("start", "recent"), early.rows.map { it.key })

            slowMixes.complete(listOf(mix("daylist", "daylist · calm night"), mix("daily-1", "Daily mix 1")))
            val more = withTimeout(5_000) { vm.state.first { it.rows.size == 3 } }
            assertFalse(more.loaded)
            assertEquals(
                "mix-daylist",
                more.rows
                    .first()
                    .tiles
                    .first()
                    .key,
            )

            slowSongs.complete(emptyList())
            val done = withTimeout(5_000) { vm.state.first { it.loaded } }
            assertEquals(listOf("start", "mixes", "recent"), done.rows.map { it.key })
        }

    @Test
    fun `covers you are among keep their place when more come in`() =
        runBlocking {
            val vm = page()
            vm.start()
            val before = withTimeout(5_000) { vm.state.first { it.rows.isNotEmpty() } }.rows.first().tiles
            vm.userMoved = true
            slowMixes.complete(listOf(mix("daylist", "daylist · calm night")))
            slowSongs.complete(emptyList())
            val after = withTimeout(5_000) { vm.state.first { it.loaded } }.rows.first().tiles
            assertEquals(before, after.take(before.size))
            assertEquals("mix-daylist", after.last().key)
        }

    @Test
    fun `an app update keeps the saved Listen page and clears the rest`() {
        val saved = File(context.cacheDir, DiskCache.FOLDER).apply { mkdirs() }
        val music = File(saved, "${DiskCache.MUSIC_PAGE}someone-0-4.json").apply { writeText("[]") }
        val other = File(saved, "other.json").apply { writeText("[]") }
        val books = File(context.cacheDir, "books").apply { mkdirs() }
        val updater = UpdateChecker(context, mockk(relaxed = true), mockk(relaxed = true))
        updater.makeRoomForInstall(null)
        assertTrue(music.exists())
        assertFalse(other.exists())
        assertFalse(books.exists())
    }
}
