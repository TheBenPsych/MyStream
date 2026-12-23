package com.github.damontecres.wholphin.services

import android.net.Uri
import androidx.media3.common.C
import androidx.media3.common.PlaybackException
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.DataSpec
import androidx.media3.datasource.HttpDataSource
import androidx.media3.datasource.HttpDataSource.HttpDataSourceException
import androidx.media3.exoplayer.source.LoadEventInfo
import androidx.media3.exoplayer.source.MediaLoadData
import androidx.media3.exoplayer.upstream.LoadErrorHandlingPolicy
import com.github.damontecres.wholphin.services.MusicComeBack.Step
import okhttp3.OkHttpClient
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import java.io.File
import java.io.IOException
import java.net.ConnectException
import java.net.SocketTimeoutException

/** Ben 2026-12-22: music stopped by itself on a locked phone, with the Wi-Fi going in and out and other apps' sounds */
@UnstableApi
@RunWith(RobolectricTestRunner::class)
@Config(manifest = Config.NONE, sdk = [30])
class MusicKeepPlayingTest {
    private val song = "/Audio/0123456789abcdef0123456789abcdef/universal?container=mp3&userId=1"
    private val spec = DataSpec(Uri.parse("http://192.168.1.105:8096$song"))

    private fun retry(
        error: IOException,
        count: Int,
    ) = MusicLoadErrors().getRetryDelayMsFor(
        LoadErrorHandlingPolicy.LoadErrorInfo(LoadEventInfo(1L, spec, 0L), MediaLoadData(C.DATA_TYPE_MEDIA), error, count),
    )

    private fun lost(
        cause: IOException,
        type: Int = HttpDataSourceException.TYPE_OPEN,
    ) = HttpDataSourceException.createForIOException(cause, spec, type)

    private fun answered(code: Int) = HttpDataSource.InvalidResponseCodeException(code, null, null, emptyMap(), spec, ByteArray(0))

    @Test
    fun keepsTryingWhileTheConnectionIsLost() {
        for (error in listOf(lost(ConnectException()), lost(SocketTimeoutException()), answered(503))) {
            assertEquals(5_000L, retry(error, 200))
        }
    }

    @Test
    fun givesUpOnASongThatCannotPlay() {
        val cutOff = lost(IOException("unexpected end of stream"), HttpDataSourceException.TYPE_READ)
        val badAddress =
            HttpDataSourceException(
                "Malformed URL",
                spec,
                PlaybackException.ERROR_CODE_FAILED_RUNTIME_CHECK,
                HttpDataSourceException.TYPE_OPEN,
            )
        for (error in listOf(answered(404), answered(500), cutOff, badAddress)) {
            assertNotEquals(C.TIME_UNSET, retry(error, 1))
            assertEquals(C.TIME_UNSET, retry(error, 4))
        }
    }

    @Test
    fun songsAreAskedForAtTheAddressInUse() {
        val home = "http://192.168.1.105:8096"
        val away = "https://tower.example.org/jellyfin"
        assertEquals(away + song, MusicConnection.atServer(home + song, "$away/"))
        assertEquals(home + song, MusicConnection.atServer(away + song, home))
        assertEquals(home + song, MusicConnection.atServer(home + song, null))
        assertEquals("http://radio.example.org/live", MusicConnection.atServer("http://radio.example.org/live", away))
        assertEquals("file:///music$song", MusicConnection.atServer("file:///music$song", away))
    }

    @Test
    fun downloadedSongsOpenFromThePhone() {
        val file = File.createTempFile("song", ".mp3").apply { writeBytes(byteArrayOf(1, 2, 3)) }
        val source = MusicConnection.dataSourceFactory(RuntimeEnvironment.getApplication(), OkHttpClient()).createDataSource()
        try {
            assertEquals(3L, source.open(DataSpec(Uri.fromFile(file))))
            val bytes = ByteArray(3)
            assertEquals(3, source.read(bytes, 0, 3))
            assertArrayEquals(byteArrayOf(1, 2, 3), bytes)
        } finally {
            source.close()
            file.delete()
        }
    }

    @Test
    fun comesBackAfterAShortSoundOnALockedPhone() {
        fun step(
            quietMs: Long = 0L,
            leftMs: Long = 60_000L,
            locked: Boolean = true,
            headphones: Boolean = true,
            songs: Boolean = true,
        ) = MusicComeBack.nextStep(quietMs, leftMs, locked, headphones, songs)

        assertEquals(Step.WAIT, step())
        assertEquals(Step.PLAY, step(quietMs = MusicComeBack.QUIET_MS))
        assertEquals(Step.STAY_PAUSED, step(leftMs = 0L))
        assertEquals(Step.STAY_PAUSED, step(quietMs = MusicComeBack.QUIET_MS, locked = false))
        assertEquals(Step.STAY_PAUSED, step(quietMs = MusicComeBack.QUIET_MS, headphones = false))
        assertEquals(Step.STAY_PAUSED, step(quietMs = MusicComeBack.QUIET_MS, songs = false))
    }
}
