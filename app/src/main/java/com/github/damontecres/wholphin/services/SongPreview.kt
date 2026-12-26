package com.github.damontecres.wholphin.services

import android.content.Context
import androidx.media3.common.AudioAttributes
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.exoplayer.ExoPlayer
import com.github.damontecres.wholphin.util.launch
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import org.json.JSONObject
import timber.log.Timber
import javax.inject.Inject
import javax.inject.Singleton

/** What the song preview is doing: which song (by its catalogue id), and whether it's still starting */
data class SongPreviewState(
    val songId: Long? = null,
    val loading: Boolean = false,
    /** The song that had no preview, for a short "No preview" on its button */
    val missingId: Long? = null,
)

/**
 * Benflix: a 30 second taste of a song on Requests > Music and in Search's Ask for it, like Apple Music's previews.
 * Tower's helper hands back a fresh free preview link (Deezer, or Apple's iTunes when Deezer has none) and it plays
 * here. Only one plays at a time; pressing the same song again stops it. Benflix music that was playing pauses
 * for the preview and carries on after.
 */
@Singleton
class SongPreview
    @Inject
    constructor(
        @param:ApplicationContext private val context: Context,
        private val helper: GameLibraryClient,
        private val musicService: MusicService,
    ) {
        private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
        private val _state = MutableStateFlow(SongPreviewState())
        val state: StateFlow<SongPreviewState> = _state

        private var player: ExoPlayer? = null
        private var job: Job? = null
        private var pausedMusic = false

        /** Plays [songId]'s preview, or stops it when it's the one playing */
        fun toggle(songId: Long) {
            if (_state.value.songId == songId) stop() else play(songId)
        }

        /** Music redesign 3 (Discover weekly, Release radar): the previews of [songIds], one after another */
        fun playAll(songIds: List<Long>) {
            if (songIds.isEmpty()) return
            playOne(songIds.first())
            chain = songIds.drop(1)
        }

        /** The songs still to come after this preview (Play previews) */
        private var chain: List<Long> = emptyList()

        private fun nextInChain(): Boolean {
            val next = chain.firstOrNull() ?: return false
            chain = chain.drop(1)
            playOne(next)
            return true
        }

        fun play(songId: Long) {
            chain = emptyList()
            playOne(songId)
        }

        private fun playOne(songId: Long) {
            stopPlayer()
            job?.cancel()
            _state.value = SongPreviewState(songId = songId, loading = true)
            job =
                scope.launch {
                    val url =
                        try {
                            lookUp(songId)
                        } catch (e: kotlinx.coroutines.CancellationException) {
                            throw e
                        } catch (e: Exception) {
                            Timber.w(e, "No preview for %s", songId)
                            null
                        }
                    if (url.isNullOrBlank()) {
                        noPreview(songId)
                        return@launch
                    }
                    start(songId, url)
                }
        }

        /** Find new music radio stations (D1): a station's live stream, until Stop or leaving the page */
        fun listenLive(url: String) {
            chain = emptyList()
            stopPlayer()
            job?.cancel()
            job = null
            _state.value = SongPreviewState(songId = LIVE_ID, loading = true)
            start(LIVE_ID, url)
        }

        /** Stops the preview (leaving the page does this too) and lets paused Benflix music carry on */
        fun stop() {
            chain = emptyList()
            job?.cancel()
            job = null
            stopPlayer()
            if (_state.value.songId != null || _state.value.loading) _state.value = SongPreviewState()
            resumeMusic()
        }

        private suspend fun lookUp(songId: Long): String? {
            val j: JSONObject = helper.getJson("/api/music/preview?id=$songId")
            return j.optString("url").takeIf { it.startsWith("http") }
        }

        private fun start(
            songId: Long,
            url: String,
        ) {
            if (musicService.state.value.status == NowPlayingStatus.PLAYING) {
                try {
                    musicService.player.pause()
                    pausedMusic = true
                } catch (e: Exception) {
                    Timber.w(e, "Couldn't pause music for a preview")
                }
            }
            val p =
                ExoPlayer.Builder(context).build().apply {
                    setAudioAttributes(
                        AudioAttributes
                            .Builder()
                            .setUsage(C.USAGE_MEDIA)
                            .setContentType(C.AUDIO_CONTENT_TYPE_MUSIC)
                            .build(),
                        false,
                    )
                    addListener(
                        object : Player.Listener {
                            override fun onPlaybackStateChanged(playbackState: Int) {
                                if (playbackState == Player.STATE_READY && _state.value.songId == songId) {
                                    _state.value = _state.value.copy(loading = false)
                                }
                                if (playbackState == Player.STATE_ENDED && _state.value.songId == songId && !nextInChain()) stop()
                            }

                            override fun onPlayerError(error: PlaybackException) {
                                Timber.w(error, "Preview couldn't play")
                                if (_state.value.songId == songId) noPreview(songId)
                            }
                        },
                    )
                    setMediaItem(MediaItem.fromUri(url))
                    prepare()
                    play()
                }
            player = p
        }

        private fun noPreview(songId: Long) {
            if (nextInChain()) return
            stopPlayer()
            resumeMusic()
            _state.value = SongPreviewState(missingId = songId)
            scope.launch {
                delay(3_000)
                if (_state.value.missingId == songId) _state.value = _state.value.copy(missingId = null)
            }
        }

        private fun stopPlayer() {
            player?.let {
                try {
                    it.stop()
                    it.release()
                } catch (e: Exception) {
                    Timber.w(e, "Couldn't stop the preview")
                }
            }
            player = null
        }

        companion object {
            /** The "song" a live radio stream plays as */
            const val LIVE_ID = -1L
        }

        private fun resumeMusic() {
            if (!pausedMusic) return
            pausedMusic = false
            try {
                musicService.player.play()
            } catch (e: Exception) {
                Timber.w(e, "Couldn't carry on the music after a preview")
            }
        }
    }

@dagger.hilt.EntryPoint
@dagger.hilt.InstallIn(dagger.hilt.components.SingletonComponent::class)
interface SongPreviewEntryPoint {
    fun songPreview(): SongPreview
}

/** The app's song preview player, for screens without their own view model */
fun songPreview(context: Context): SongPreview =
    dagger.hilt.android.EntryPointAccessors
        .fromApplication(context.applicationContext, SongPreviewEntryPoint::class.java)
        .songPreview()
