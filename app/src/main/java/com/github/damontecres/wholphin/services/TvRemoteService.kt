package com.github.damontecres.wholphin.services

import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.os.Looper
import androidx.annotation.OptIn
import androidx.core.net.toUri
import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata
import androidx.media3.common.Player
import androidx.media3.common.SimpleBasePlayer
import androidx.media3.common.util.UnstableApi
import androidx.media3.session.CommandButton
import androidx.media3.session.MediaSession
import androidx.media3.session.MediaSessionService
import androidx.media3.session.SessionCommand
import androidx.media3.session.SessionResult
import com.github.damontecres.wholphin.MainActivity
import com.github.damontecres.wholphin.data.ServerRepository
import com.github.damontecres.wholphin.util.launch
import com.google.common.util.concurrent.Futures
import com.google.common.util.concurrent.ListenableFuture
import dagger.hilt.android.AndroidEntryPoint
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import org.jellyfin.sdk.api.client.ApiClient
import org.jellyfin.sdk.api.client.extensions.sessionApi
import org.jellyfin.sdk.model.api.BaseItemDto
import org.jellyfin.sdk.model.api.BaseItemKind
import org.jellyfin.sdk.model.api.PlaystateCommand
import timber.log.Timber
import javax.inject.Inject

/**
 * Batch list 5 (R1) "Remote on your lock screen": after the phone sends something to a Glowfin TV with Play on TV,
 * the phone shows what the TV is playing on its lock screen and in the pull-down, with pause, back 10, ahead 10 and
 * Next episode. The buttons go to the TV the same way the phone's TV remote does. It goes away by itself once the TV
 * stops playing. Android phones only (Chromecast already gets Google's own lock screen buttons).
 */
@AndroidEntryPoint
@OptIn(UnstableApi::class)
class TvRemoteService : MediaSessionService() {
    @Inject
    lateinit var api: ApiClient

    @Inject
    lateinit var serverRepository: ServerRepository

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main)
    private var session: MediaSession? = null
    private var player: TvPlayer? = null
    private var watch: Job? = null
    private var tvSession: String? = null
    private var tvName: String = "TV"

    override fun onCreate() {
        super.onCreate()
        // Its own lock screen number, so it never replaces the music or audiobook buttons
        setMediaNotificationProvider(LockScreenControls.provider(this, LockScreenControls.TV_REMOTE_ID))
    }

    override fun onStartCommand(
        intent: Intent?,
        flags: Int,
        startId: Int,
    ): Int {
        val id = intent?.getStringExtra(EXTRA_SESSION)
        if (id != null) {
            tvSession = id
            tvName = intent.getStringExtra(EXTRA_NAME) ?: "TV"
            ensureSession()
            follow()
        }
        return super.onStartCommand(intent, flags, startId)
    }

    override fun onGetSession(controllerInfo: MediaSession.ControllerInfo): MediaSession? = session

    private fun ensureSession() {
        if (session != null) return
        val p = TvPlayer(::send)
        player = p
        val open =
            PendingIntent.getActivity(
                this,
                0,
                Intent(this, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP),
                PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
            )
        session =
            MediaSession
                .Builder(this, p)
                .setId("glowfin-tv-remote")
                .setSessionActivity(open)
                .setCallback(Callback { send(PlaystateCommand.NEXT_TRACK) })
                .setCustomLayout(BUTTONS)
                .build()
                .also { addSession(it) }
    }

    /** Asks the server every few seconds what the TV is playing, and stops once it has stopped */
    private fun follow() {
        watch?.cancel()
        watch =
            scope.launch {
                var misses = 0
                var seenOnce = false
                val started = System.currentTimeMillis()
                while (true) {
                    val np =
                        try {
                            withContext(Dispatchers.IO) { nowPlaying() }
                        } catch (ex: CancellationException) {
                            throw ex
                        } catch (ex: Exception) {
                            Timber.w(ex, "TV remote: couldn't ask what's playing")
                            null
                        }
                    if (np != null) {
                        seenOnce = true
                        misses = 0
                        player?.show(np)
                    } else {
                        misses++
                        // Not started yet (the TV takes a moment), or it stopped: give up after a while
                        val waited = System.currentTimeMillis() - started
                        if ((seenOnce && misses >= 3) || (!seenOnce && waited > 30_000)) break
                    }
                    delay(POLL_MS)
                }
                stopAll()
            }
    }

    private suspend fun nowPlaying(): NowOnTv? {
        val me = serverRepository.currentUser?.id ?: return null
        val s =
            api.sessionApi
                .getSessions(controllableByUserId = me)
                .content
                .firstOrNull { it.id == tvSession } ?: return null
        val item = s.nowPlayingItem ?: return null
        if (item.type == BaseItemKind.AUDIO) return null // music has its own Play on
        return NowOnTv(
            item = item,
            positionMs = (s.playState?.positionTicks ?: 0L) / TICKS_PER_MS,
            paused = s.playState?.isPaused == true,
            art = api.baseUrl?.let { "$it/Items/${item.seriesId ?: item.id}/Images/Primary?fillHeight=300&quality=90" },
            tvName = tvName,
        )
    }

    private fun send(
        command: PlaystateCommand,
        positionMs: Long? = null,
    ) {
        val id = tvSession ?: return
        scope.launch(Dispatchers.IO) {
            try {
                api.sessionApi.sendPlaystateCommand(
                    id,
                    command,
                    seekPositionTicks = positionMs?.let { it.coerceAtLeast(0) * TICKS_PER_MS },
                )
            } catch (ex: CancellationException) {
                throw ex
            } catch (ex: Exception) {
                Timber.w(ex, "TV remote: couldn't send %s", command)
            }
        }
    }

    private fun stopAll() {
        session?.let {
            removeSession(it)
            it.release()
        }
        session = null
        player?.release()
        player = null
        stopSelf()
    }

    override fun onDestroy() {
        watch?.cancel()
        session?.release()
        session = null
        player?.release()
        player = null
        scope.cancel()
        super.onDestroy()
    }

    /** What the TV is playing, as the server last told us */
    data class NowOnTv(
        val item: BaseItemDto,
        val positionMs: Long,
        val paused: Boolean,
        val art: String?,
        val tvName: String,
    )

    /** A pretend player that shows the TV's state and sends every button press to the TV */
    private class TvPlayer(
        private val send: (PlaystateCommand, Long?) -> Unit,
    ) : SimpleBasePlayer(Looper.getMainLooper()) {
        private var now: NowOnTv? = null
        private var shownAt = 0L

        fun show(np: NowOnTv) {
            now = np
            shownAt = System.currentTimeMillis()
            invalidateState()
        }

        private fun positionNow(): Long {
            val n = now ?: return 0
            return if (n.paused) n.positionMs else n.positionMs + (System.currentTimeMillis() - shownAt)
        }

        override fun getState(): State {
            val n = now
            val commands =
                Player.Commands
                    .Builder()
                    .addAll(
                        Player.COMMAND_PLAY_PAUSE,
                        Player.COMMAND_STOP,
                        Player.COMMAND_GET_CURRENT_MEDIA_ITEM,
                        Player.COMMAND_GET_METADATA,
                        Player.COMMAND_GET_TIMELINE,
                        Player.COMMAND_SEEK_BACK,
                        Player.COMMAND_SEEK_FORWARD,
                        Player.COMMAND_SEEK_IN_CURRENT_MEDIA_ITEM,
                    ).build()
            val b =
                State
                    .Builder()
                    .setAvailableCommands(commands)
                    .setSeekBackIncrementMs(SKIP_MS)
                    .setSeekForwardIncrementMs(SKIP_MS)
            if (n == null) return b.setPlaybackState(Player.STATE_IDLE).build()
            val item = n.item
            val title: String
            val line: String
            if (item.type == BaseItemKind.EPISODE) {
                title = item.seriesName ?: item.name.orEmpty()
                line =
                    listOfNotNull(
                        item.parentIndexNumber?.let { s -> "Season $s" },
                        item.indexNumber?.let { e -> "Episode $e" },
                    ).joinToString(" · ")
            } else {
                title = item.name.orEmpty()
                line = item.productionYear?.toString().orEmpty()
            }
            val meta =
                MediaMetadata
                    .Builder()
                    .setTitle(title)
                    .setArtist(listOf(line, "on ${n.tvName}").filter { s -> s.isNotBlank() }.joinToString(" · "))
                    .setDisplayTitle(title)
                    .apply { n.art?.let { a -> setArtworkUri(a.toUri()) } }
                    .build()
            val media =
                MediaItem
                    .Builder()
                    .setMediaId(item.id.toString())
                    .setMediaMetadata(meta)
                    .build()
            val durationUs = (item.runTimeTicks ?: 0L) / 10
            val data =
                MediaItemData
                    .Builder(item.id.toString())
                    .setMediaItem(media)
                    .setMediaMetadata(meta)
                    .setDurationUs(if (durationUs > 0) durationUs else androidx.media3.common.C.TIME_UNSET)
                    .setIsSeekable(true)
                    .build()
            return b
                .setPlaylist(listOf(data))
                .setCurrentMediaItemIndex(0)
                .setPlaybackState(Player.STATE_READY)
                .setPlayWhenReady(!n.paused, Player.PLAY_WHEN_READY_CHANGE_REASON_REMOTE)
                .setContentPositionMs(
                    PositionSupplier.getExtrapolating(positionNow(), if (n.paused) 0f else 1f),
                ).build()
        }

        override fun handleSetPlayWhenReady(playWhenReady: Boolean): ListenableFuture<*> {
            now = now?.copy(positionMs = positionNow(), paused = !playWhenReady)
            shownAt = System.currentTimeMillis()
            send(if (playWhenReady) PlaystateCommand.UNPAUSE else PlaystateCommand.PAUSE, null)
            return Futures.immediateVoidFuture()
        }

        override fun handleSeek(
            mediaItemIndex: Int,
            positionMs: Long,
            seekCommand: Int,
        ): ListenableFuture<*> {
            now = now?.copy(positionMs = positionMs.coerceAtLeast(0))
            shownAt = System.currentTimeMillis()
            send(PlaystateCommand.SEEK, positionMs)
            return Futures.immediateVoidFuture()
        }

        override fun handleStop(): ListenableFuture<*> {
            send(PlaystateCommand.STOP, null)
            return Futures.immediateVoidFuture()
        }

        override fun handleRelease(): ListenableFuture<*> = Futures.immediateVoidFuture()
    }

    /** Lets the lock screen and pull-down use the buttons, plus Next episode */
    private class Callback(
        private val onNext: () -> Unit,
    ) : MediaSession.Callback {
        override fun onConnect(
            session: MediaSession,
            controller: MediaSession.ControllerInfo,
        ): MediaSession.ConnectionResult =
            MediaSession.ConnectionResult
                .AcceptedResultBuilder(session)
                .setAvailableSessionCommands(
                    MediaSession.ConnectionResult.DEFAULT_SESSION_COMMANDS
                        .buildUpon()
                        .add(NEXT)
                        .build(),
                ).build()

        override fun onCustomCommand(
            session: MediaSession,
            controller: MediaSession.ControllerInfo,
            customCommand: SessionCommand,
            args: Bundle,
        ): ListenableFuture<SessionResult> {
            if (customCommand.customAction == NEXT.customAction) onNext()
            return Futures.immediateFuture(SessionResult(SessionResult.RESULT_SUCCESS))
        }
    }

    companion object {
        private const val EXTRA_SESSION = "tv_session"
        private const val EXTRA_NAME = "tv_name"
        private const val TICKS_PER_MS = 10_000L
        private const val POLL_MS = 3_000L
        private const val SKIP_MS = 10_000L
        private val NEXT = SessionCommand("glowfin.tvremote.next", Bundle.EMPTY)
        private val BUTTONS =
            listOf(
                CommandButton
                    .Builder(CommandButton.ICON_SKIP_BACK_10)
                    .setDisplayName("Back 10 seconds")
                    .setPlayerCommand(Player.COMMAND_SEEK_BACK)
                    .setSlots(CommandButton.SLOT_BACK)
                    .build(),
                CommandButton
                    .Builder(CommandButton.ICON_SKIP_FORWARD_10)
                    .setDisplayName("Ahead 10 seconds")
                    .setPlayerCommand(Player.COMMAND_SEEK_FORWARD)
                    .setSlots(CommandButton.SLOT_FORWARD)
                    .build(),
                CommandButton
                    .Builder(CommandButton.ICON_NEXT)
                    .setDisplayName("Next episode")
                    .setSessionCommand(NEXT)
                    .setSlots(CommandButton.SLOT_OVERFLOW)
                    .build(),
            )

        /** Shows the lock screen remote for the TV that was just sent something. Safe to call again for another TV. */
        fun start(
            context: Context,
            sessionId: String,
            name: String,
        ) {
            try {
                context.startService(
                    Intent(context, TvRemoteService::class.java)
                        .putExtra(EXTRA_SESSION, sessionId)
                        .putExtra(EXTRA_NAME, name),
                )
            } catch (ex: Exception) {
                // Android can refuse while Glowfin is in the background: the TV still plays, just without these buttons
                Timber.w(ex, "Couldn't start the TV remote")
            }
        }
    }
}
