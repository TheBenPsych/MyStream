package com.github.damontecres.wholphin.services

import android.app.KeyguardManager
import android.content.Context
import android.media.AudioDeviceInfo
import android.media.AudioManager
import android.os.PowerManager
import android.os.SystemClock
import androidx.core.net.toUri
import androidx.media3.common.C
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.common.util.StuckPlayerException
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.DataSource
import androidx.media3.datasource.DefaultDataSource
import androidx.media3.datasource.HttpDataSource
import androidx.media3.datasource.ResolvingDataSource
import androidx.media3.datasource.okhttp.OkHttpDataSource
import androidx.media3.exoplayer.DefaultLoadControl
import androidx.media3.exoplayer.LoadControl
import androidx.media3.exoplayer.upstream.DefaultLoadErrorHandlingPolicy
import androidx.media3.exoplayer.upstream.LoadErrorHandlingPolicy
import com.github.damontecres.wholphin.ui.touch.isTvDevice
import com.github.damontecres.wholphin.util.WholphinDispatchers
import com.github.damontecres.wholphin.util.launch
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import okhttp3.OkHttpClient
import timber.log.Timber
import java.io.IOException

/*
 * Music that keeps playing on a locked phone (Ben 2026-12-22: "sometimes it stops playing or gets interrupted by
 * other apps", "could have been my wifi going in and out too"). The pieces here are used by the music player only.
 */

/** How far ahead music loads, how long it waits for a lost connection, and where its songs come from */
@UnstableApi
object MusicConnection {
    /** With no connection at all, music waits this long on the same song before it pauses there */
    const val WAIT_FOR_CONNECTION_MS = 30 * 60_000

    /** Songs load this far ahead on phones, so a Wi-Fi drop shorter than this is never heard */
    private const val AHEAD_MS = 5 * 60_000
    private const val AHEAD_BYTES = 24 * 1024 * 1024

    private const val START_MS = 1_000
    private const val AFTER_STALL_MS = 2_000

    /** TVs keep the player's own amount: they have little memory to spare and don't walk away from the Wi-Fi */
    fun loadControl(isTv: Boolean): LoadControl {
        if (isTv) return DefaultLoadControl()
        return DefaultLoadControl
            .Builder()
            .setBufferDurationsMs(AHEAD_MS, AHEAD_MS, START_MS, AFTER_STALL_MS)
            .setTargetBufferBytes(AHEAD_BYTES)
            .build()
    }

    /**
     * Songs from Tower or, for downloaded ones, from this phone. (Tower's web client alone can't open files, so
     * downloaded songs used to fail and get skipped.)
     */
    fun dataSourceFactory(
        context: Context,
        client: OkHttpClient,
    ): DataSource.Factory =
        DefaultDataSource.Factory(
            context,
            ResolvingDataSource.Factory(OkHttpDataSource.Factory(client)) { spec ->
                val url = spec.uri.toString()
                val now = atServer(url, ServerNap.serverUrl())
                if (now == url) spec else spec.withUri(now.toUri())
            },
        )

    /**
     * The song at [url], asked for at [server], the address in use right now. Songs are lined up with the address of
     * that moment; after leaving the house (or coming back) the home or internet address in them stops answering.
     */
    internal fun atServer(
        url: String,
        server: String?,
    ): String {
        if (server.isNullOrBlank() || !url.startsWith("http")) return url
        val song = SONG_PATH.find(url) ?: return url
        return server.trimEnd('/') + url.substring(song.range.first)
    }

    private val SONG_PATH = Regex("/Audio/[0-9a-fA-F-]{32,36}/universal")
}

/**
 * Lost connections: keep trying the same song until it's back, instead of giving up after a few seconds and running
 * through the list. Anything else (a broken or missing file) still gives up after a few tries, so it can be skipped.
 */
@UnstableApi
class MusicLoadErrors : DefaultLoadErrorHandlingPolicy() {
    /** The real limit is in [getRetryDelayMsFor], which knows what went wrong */
    override fun getMinimumLoadableRetryCount(dataType: Int): Int = Int.MAX_VALUE

    override fun getRetryDelayMsFor(loadErrorInfo: LoadErrorHandlingPolicy.LoadErrorInfo): Long =
        if (loadErrorInfo.errorCount <= OTHER_TRIES || isConnectionLost(loadErrorInfo.exception)) {
            super.getRetryDelayMsFor(loadErrorInfo)
        } else {
            C.TIME_UNSET
        }

    companion object {
        private const val OTHER_TRIES = 3

        /** Tower couldn't be reached at all (no Wi-Fi, no internet, Tower restarting) */
        internal fun isConnectionLost(error: IOException): Boolean {
            val http =
                generateSequence<Throwable>(error) { it.cause }
                    .filterIsInstance<HttpDataSource.HttpDataSourceException>()
                    .firstOrNull()
            return when {
                http == null -> false

                // The proxy in front of Tower says Tower isn't answering
                http is HttpDataSource.InvalidResponseCodeException -> http.responseCode in 502..504

                // Cut off halfway: only a lost connection when asking again can't get through either
                http.type != HttpDataSource.HttpDataSourceException.TYPE_OPEN -> false

                else -> http.reason in LOST
            }
        }

        private val LOST =
            setOf(
                PlaybackException.ERROR_CODE_IO_NETWORK_CONNECTION_FAILED,
                PlaybackException.ERROR_CODE_IO_NETWORK_CONNECTION_TIMEOUT,
            )

        /** The player waited [MusicConnection.WAIT_FOR_CONNECTION_MS] for a song and nothing came */
        fun gaveUpWaiting(error: PlaybackException): Boolean =
            (error.cause as? StuckPlayerException)?.stuckType in
                setOf(StuckPlayerException.STUCK_BUFFERING_NO_PROGRESS, StuckPlayerException.STUCK_BUFFERING_NOT_LOADING)
    }
}

/**
 * Another app took the sound for good. Calls, alarms and directions only borrow it and Android gives it back, but many
 * apps take it outright for one short sound, which left music stopped on a locked phone until Play was pressed.
 *
 * When that happens while the phone is locked, music comes back once the other app has gone quiet. It stays paused when
 * the phone was in use (something else was started on purpose), when the other sound goes on for more than
 * [LIMIT_MS], when the phone gets unlocked, and when the headphones it was playing on are gone.
 */
@UnstableApi
class MusicComeBack(
    context: Context,
    private val player: Player,
    private val scope: CoroutineScope,
) : Player.Listener {
    private val isTv = isTvDevice(context)
    private val audio = context.getSystemService(Context.AUDIO_SERVICE) as AudioManager
    private val power = context.getSystemService(Context.POWER_SERVICE) as PowerManager
    private val keyguard = context.getSystemService(Context.KEYGUARD_SERVICE) as KeyguardManager

    private var job: Job? = null
    private var until = 0L
    private var cameBackAt = -AGAIN_MS

    override fun onPlayWhenReadyChanged(
        playWhenReady: Boolean,
        reason: Int,
    ) {
        job?.cancel()
        job = null
        if (playWhenReady || reason != Player.PLAY_WHEN_READY_CHANGE_REASON_AUDIO_FOCUS_LOSS) return
        if (isTv || !isLocked()) return
        val now = SystemClock.elapsedRealtime()
        // Stopped again straight after coming back: still the same interruption, so its time keeps running
        if (now - cameBackAt >= AGAIN_MS) until = now + LIMIT_MS
        job = scope.launch(WholphinDispatchers.Main) { waitForQuiet() }
    }

    private suspend fun waitForQuiet() {
        Timber.i("Another app stopped the music on a locked phone, waiting for it to finish")
        val headphones = headphones()
        // Paused music lets the phone sleep, and a sleeping phone wouldn't notice the quiet
        val awake = power.newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "glowfin:music-comeback")
        awake.acquire(LIMIT_MS + CHECK_MS)
        try {
            var quietMs = 0L
            while (true) {
                delay(CHECK_MS)
                quietMs = if (audio.isMusicActive || audio.mode != AudioManager.MODE_NORMAL) 0L else quietMs + CHECK_MS
                val step =
                    nextStep(
                        quietMs = quietMs,
                        leftMs = until - SystemClock.elapsedRealtime(),
                        stillLocked = isLocked(),
                        sameHeadphones = headphones().containsAll(headphones),
                        hasSongs = player.mediaItemCount > 0,
                    )
                if (step == Step.WAIT) continue
                Timber.i("Music after another app's sound: %s", step)
                if (step == Step.PLAY) {
                    cameBackAt = SystemClock.elapsedRealtime()
                    player.play()
                }
                return
            }
        } finally {
            if (awake.isHeld) awake.release()
        }
    }

    private fun isLocked() = !power.isInteractive || keyguard.isKeyguardLocked

    private fun headphones(): Set<Int> =
        audio
            .getDevices(AudioManager.GET_DEVICES_OUTPUTS)
            .filter { it.type !in BUILT_IN }
            .map { it.id }
            .toSet()

    enum class Step { WAIT, PLAY, STAY_PAUSED }

    companion object {
        const val LIMIT_MS = 2 * 60_000L
        const val QUIET_MS = 3_000L
        private const val CHECK_MS = 1_000L
        private const val AGAIN_MS = 5_000L

        private val BUILT_IN =
            setOf(
                AudioDeviceInfo.TYPE_BUILTIN_EARPIECE,
                AudioDeviceInfo.TYPE_BUILTIN_SPEAKER,
                AudioDeviceInfo.TYPE_TELEPHONY,
            )

        internal fun nextStep(
            quietMs: Long,
            leftMs: Long,
            stillLocked: Boolean,
            sameHeadphones: Boolean,
            hasSongs: Boolean,
        ): Step =
            when {
                !hasSongs || !stillLocked || !sameHeadphones -> Step.STAY_PAUSED
                quietMs >= QUIET_MS -> Step.PLAY
                leftMs <= 0 -> Step.STAY_PAUSED
                else -> Step.WAIT
            }
    }
}
