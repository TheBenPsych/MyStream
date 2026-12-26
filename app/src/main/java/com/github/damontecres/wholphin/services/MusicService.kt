package com.github.damontecres.wholphin.services

import android.content.Context
import androidx.annotation.OptIn
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.remember
import androidx.media3.common.MediaItem
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.common.Timeline
import androidx.media3.common.util.UnstableApi
import androidx.media3.common.util.Util
import androidx.media3.session.MediaSession
import com.github.damontecres.wholphin.data.ServerRepository
import com.github.damontecres.wholphin.data.model.AudioItem
import com.github.damontecres.wholphin.data.model.BaseItem
import com.github.damontecres.wholphin.preferences.enabled
import com.github.damontecres.wholphin.preferences.get
import com.github.damontecres.wholphin.services.hilt.DefaultCoroutineScope
import com.github.damontecres.wholphin.ui.SongListFields
import com.github.damontecres.wholphin.ui.gt
import com.github.damontecres.wholphin.ui.main.settings.MoveDirection
import com.github.damontecres.wholphin.ui.onMain
import com.github.damontecres.wholphin.ui.seekBack
import com.github.damontecres.wholphin.ui.seekForward
import com.github.damontecres.wholphin.ui.toServerString
import com.github.damontecres.wholphin.util.BlockingList
import com.github.damontecres.wholphin.util.LoadingState
import com.github.damontecres.wholphin.util.PlaybackItemState
import com.github.damontecres.wholphin.util.TrackActivityPlaybackListener
import com.github.damontecres.wholphin.util.WholphinDispatchers
import com.github.damontecres.wholphin.util.launch
import com.github.damontecres.wholphin.util.profile.Codec
import com.github.damontecres.wholphin.util.profile.supportedAudioCodecs
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.launchIn
import kotlinx.coroutines.flow.onEach
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import org.jellyfin.sdk.api.client.ApiClient
import org.jellyfin.sdk.api.client.extensions.instantMixApi
import org.jellyfin.sdk.api.client.extensions.universalAudioApi
import org.jellyfin.sdk.api.client.extensions.userLibraryApi
import org.jellyfin.sdk.api.sockets.subscribe
import org.jellyfin.sdk.model.api.BaseItemKind
import org.jellyfin.sdk.model.api.ImageType
import org.jellyfin.sdk.model.api.MediaStreamType
import org.jellyfin.sdk.model.api.PlayMethod
import org.jellyfin.sdk.model.api.PlaystateCommand
import org.jellyfin.sdk.model.api.PlaystateMessage
import org.jellyfin.sdk.model.extensions.ticks
import org.jellyfin.sdk.model.serializer.toUUID
import org.jellyfin.sdk.model.serializer.toUUIDOrNull
import timber.log.Timber
import java.util.UUID
import javax.inject.Inject
import javax.inject.Singleton
import kotlin.time.Duration.Companion.milliseconds
import kotlin.time.Duration.Companion.seconds

/**
 * Manage the global state for playing music
 *
 * Has functions for modifying the queue
 */
@OptIn(UnstableApi::class)
@Singleton
class MusicService
    @Inject
    constructor(
        @param:ApplicationContext private val context: Context,
        @param:DefaultCoroutineScope private val defaultScope: CoroutineScope,
        private val api: ApiClient,
        private val playerFactory: PlayerFactory,
        private val serverRepository: ServerRepository,
        private val imageUrlService: ImageUrlService,
        private val userPreferencesService: UserPreferencesService,
        private val downloadService: DownloadService,
        private val carLibraryLazy: dagger.Lazy<MusicCarLibrary>,
        private val musicMeLazy: dagger.Lazy<MusicMe>,
    ) {
        /**
         * Next song, pressed by the person. Skip learning (Music redesign 3): a song skipped in its first 30 seconds
         * is noted on Tower, and after 3 times it stays out of the mixes.
         */
        fun skipToNext() {
            val audio = _state.value.currentAudio
            if (audio != null && player.currentPosition < SKIP_LEARN_MS && !KidsMode.isActive) {
                defaultScope.launch { musicMeLazy.get().skipped(audio.id) }
            }
            movedForward = true
            player.seekToNext()
            wake()
        }

        // ---------- Dislikes (Ben 2026-12-02) ----------

        /** This profile's music likes and dislikes on Tower (song rows read it to fade disliked songs) */
        val musicMe: MusicMe get() = musicMeLazy.get()

        /** The song the person picked on purpose (OK on it, or Undo): it plays even when disliked */
        @Volatile
        private var pickedKey: Long? = null

        /** The last move was forward (Next, or a song ending), so a disliked song there is passed over */
        @Volatile
        private var movedForward = false

        /** The song just disliked on Now playing and when (for its 8 seconds of Undo), or null */
        private val _lastDisliked = MutableStateFlow<Pair<AudioItem, Long>?>(null)
        val lastDisliked: StateFlow<Pair<AudioItem, Long>?> = _lastDisliked

        private fun isDisliked(id: UUID) = !KidsMode.isActive && musicMeLazy.get().isDisliked(id)

        /** Drops disliked songs from [songs], but keeps [keep] (a song picked on purpose) */
        private fun withoutDisliked(
            songs: List<BaseItem>,
            keep: UUID? = null,
        ): List<BaseItem> {
            if (KidsMode.isActive) return songs
            val gone = musicMeLazy.get().dislikedIds()
            if (gone.isEmpty()) return songs
            return songs.filter { it.id == keep || it.id !in gone }
        }

        /**
         * The Dislike button on Now playing: the playing song gets a thumbs-down (and leaves Liked songs), and the
         * next song starts straight away. [undoDislike] within 8 seconds brings it back.
         */
        fun dislikeCurrent() {
            val audio = _state.value.currentAudio ?: return
            val name = audio.title.orEmpty()
            val artist = audio.artistNames.orEmpty()
            _lastDisliked.value = audio to System.currentTimeMillis()
            defaultScope.launch(WholphinDispatchers.IO) {
                musicMeLazy.get().dislike(audio.id, name, artist, true)
                if (audio.id in likedIds) setLiked(audio.id, false)
            }
            onMainNow {
                movedForward = true
                if (player.hasNextMediaItem()) {
                    player.seekToNext()
                    wake()
                } else {
                    player.pause()
                }
            }
        }

        /** Undo on Now playing: the dislike is taken back and the song plays again from the start */
        fun undoDislike() {
            val (audio, _) = _lastDisliked.value ?: return
            _lastDisliked.value = null
            defaultScope.launch(WholphinDispatchers.IO) {
                musicMeLazy.get().dislike(audio.id, audio.title.orEmpty(), audio.artistNames.orEmpty(), false)
            }
            onMainNow {
                val at =
                    (0 until player.mediaItemCount).lastOrNull {
                        (player.getMediaItemAt(it).localConfiguration?.tag as? AudioItem)?.key ==
                            audio.key
                    }
                if (at != null) {
                    pickedKey = audio.key
                    movedForward = false
                    player.seekTo(at, 0L)
                    wake()
                    player.play()
                }
            }
        }

        /** Undo's time is up */
        fun clearLastDisliked() {
            _lastDisliked.value = null
        }

        /** Takes back a dislike from a song list or Your library (nothing skips) */
        suspend fun setDisliked(
            song: BaseItem,
            disliked: Boolean,
        ) {
            val artist = song.data.albumArtist ?: song.data.artists?.firstOrNull() ?: ""
            musicMeLazy.get().dislike(song.id, song.title.orEmpty(), artist, disliked)
            if (disliked && (song.id in likedIds || song.data.userData?.isFavorite == true)) setLiked(song.id, false)
        }

        private fun onMainNow(block: () -> Unit) {
            defaultScope.launch(WholphinDispatchers.Main) { block() }
        }

        /** After a song failed to load the player sits stopped: get it ready again (skips and jumps then work) */
        fun wake() {
            if (player.playbackState == Player.STATE_IDLE && player.mediaItemCount > 0) player.prepare()
        }

        /**
         * Play/Pause from any music button. After a song fails to load (lots of quick skips and far jumps can make
         * Tower drop a stream) the player sits stopped and a plain play() does nothing; this gets it going again.
         */
        fun playPause() {
            Util.handlePlayPauseButtonAction(player)
        }

        /** Play from any music button, waking the player up first if a song failed to load or the list ended */
        fun resume() {
            Util.handlePlayButtonAction(player)
        }

        /** The song that last failed to load and when, so a song that keeps failing is skipped instead of retried */
        private var failedKey: Long? = null
        private var failedAt = 0L
        private var failedCount = 0

        /**
         * A song couldn't load (often a far jump or a fast skip that Tower dropped). Before: the player just stopped
         * until you left Now playing. Now: try the same song again from where it was, and if it keeps failing move
         * on to the next song.
         */
        private fun recoverFromError(error: PlaybackException) {
            Timber.w(error, "Music couldn't play (%s)", error.errorCodeName)
            if (player.mediaItemCount == 0) return
            if (MusicLoadErrors.gaveUpWaiting(error)) {
                // No connection for half an hour: stay on this song, and Play carries on from here
                player.pause()
                return
            }
            val index = player.currentMediaItemIndex.coerceIn(0, player.mediaItemCount - 1)
            val key = (player.getMediaItemAt(index).localConfiguration?.tag as? AudioItem)?.key
            val now = android.os.SystemClock.elapsedRealtime()
            if (key != failedKey || now - failedAt > 60_000) failedCount = 0
            failedKey = key
            failedAt = now
            failedCount++
            val position = player.currentPosition.coerceAtLeast(0)
            val gen = generation
            val wanted = player.playWhenReady
            defaultScope.launch {
                // A short breath so a busy Tower can catch up
                kotlinx.coroutines.delay(if (failedCount == 1) 500L else 1500L)
                onMain {
                    if (gen != generation || player.mediaItemCount == 0 || player.playerError == null) return@onMain
                    when {
                        failedCount <= 2 -> {
                            player.seekTo(index.coerceAtMost(player.mediaItemCount - 1), position)
                        }

                        index + 1 < player.mediaItemCount -> {
                            failedCount = 0
                            player.seekTo(index + 1, 0L)
                        }

                        else -> {
                            // The last song won't load: wait for a press of Play (which tries again) instead of looping
                            player.pause()
                            return@onMain
                        }
                    }
                    player.prepare()
                    player.playWhenReady = wanted
                }
            }
        }

        private val carLibrary: MusicCarLibrary get() = carLibraryLazy.get()

        private val _state = MutableStateFlow(MusicServiceState.EMPTY)
        val state: StateFlow<MusicServiceState> = _state

        private val audioFormats by lazy { listOf(*supportedAudioCodecs) }

        val player: Player by lazy {
            val disableAudioOffload =
                runBlocking {
                    userPreferencesService
                        .getCurrent()
                        .appPreferences.experimentalPreferences
                        .get { disableAudioOffload } ?: false
                }
            playerFactory
                .createAudioPlayer(disableAudioOffload = disableAudioOffload)
                .also {
                    it.addListener(MusicPlayerListener(it, _state))
                    it.addListener(BenflixMusicListener())
                    it.addListener(MusicComeBack(context, it, defaultScope))
                    // Batch list 1 (B1): fade between songs (off unless turned on)
                    it.addListener(
                        MusicFade(it, defaultScope) {
                            userPreferencesService
                                .getCurrent()
                                .appPreferences.benflixPreferences.musicFadeOn
                        },
                    )
                }
        }

        /**
         * Benflix: the songs waiting in Up next that the person added themselves (Play next / Add to Up next),
         * by [AudioItem.key]. Everything else after the playing song is the list or mix it came from ("Then plays").
         */
        private val added = java.util.Collections.synchronizedSet(mutableSetOf<Long>())

        /** True for a queued song the person added themselves */
        fun isAdded(item: AudioItem): Boolean = item.key in added

        /** Benflix: what the queue came from, so it can keep going with a matching mix when it ends */
        private var sourceId: UUID? = null

        /** The [generation] a "keep going" mix is being fetched for, or -1 */
        @Volatile
        private var extendingFor = -1

        /** Goes up whenever a new list starts or music stops, so a slow "keep going" mix can't land in the wrong queue */
        @Volatile
        private var generation = 0

        private inner class BenflixMusicListener : Player.Listener {
            override fun onMediaItemTransition(
                mediaItem: MediaItem?,
                reason: Int,
            ) {
                val audio = mediaItem?.localConfiguration?.tag as? AudioItem
                // Dislikes: a disliked song reached by the list playing on (or Next) is passed over, unless it was
                // picked on purpose. Previous never skips, so you can always go back to one.
                val forward =
                    reason == Player.MEDIA_ITEM_TRANSITION_REASON_AUTO ||
                        (reason == Player.MEDIA_ITEM_TRANSITION_REASON_SEEK && movedForward)
                movedForward = false
                if (audio != null && forward && audio.key != pickedKey && isDisliked(audio.id) && player.hasNextMediaItem()) {
                    movedForward = true
                    player.seekToNext()
                    return
                }
                if (audio != null && audio.key != pickedKey) pickedKey = null
                if (audio != null) added.remove(audio.key)
                if (audio != null) ArtistSpread.heard(context, audio.id.toString())
                _state.update { it.copy(currentAudio = audio, liked = audio?.let { a -> a.id in likedIds } ?: false) }
                audio?.let { checkLiked(it.id) }
                // The last song has started: keep going with a matching mix (Ben: albums and playlists don't just stop)
                if (player.mediaItemCount > 0 && player.currentMediaItemIndex == player.mediaItemCount - 1) {
                    keepGoing(audio)
                }
            }

            override fun onPlayerError(error: PlaybackException) {
                recoverFromError(error)
            }
        }

        /** Songs liked this session, so the heart shows straight away */
        private val likedIds = java.util.Collections.synchronizedSet(mutableSetOf<UUID>())

        private fun checkLiked(id: UUID) {
            defaultScope.launch(WholphinDispatchers.IO) {
                try {
                    val liked =
                        api.userLibraryApi
                            .getItem(id)
                            .content.userData
                            ?.isFavorite == true
                    if (liked) likedIds.add(id) else likedIds.remove(id)
                    _state.update { if (it.currentAudio?.id == id) it.copy(liked = liked) else it }
                    if (state.value.currentAudio?.id == id) {
                        onMain { mediaSession?.setCustomLayout(MusicSessionButtons.buttons(liked)) }
                    }
                } catch (ex: Exception) {
                    Timber.w(ex, "Couldn't check if %s is liked", id)
                }
            }
        }

        /** The heart: like or unlike a song (liked songs go in Liked songs) */
        suspend fun setLiked(
            id: UUID,
            liked: Boolean,
        ) {
            try {
                if (liked) {
                    api.userLibraryApi.markFavoriteItem(id)
                    likedIds.add(id)
                } else {
                    api.userLibraryApi.unmarkFavoriteItem(id)
                    likedIds.remove(id)
                }
                _state.update { if (it.currentAudio?.id == id) it.copy(liked = liked) else it }
                onMain { mediaSession?.setCustomLayout(MusicSessionButtons.buttons(liked)) }
            } catch (ex: Exception) {
                Timber.w(ex, "Couldn't change the like for %s", id)
            }
        }

        private fun keepGoing(last: AudioItem?) {
            val gen = generation
            if (extendingFor == gen) return
            val from = sourceId ?: last?.id ?: return
            extendingFor = gen
            defaultScope.launch(WholphinDispatchers.IO) {
                try {
                    // The Wi-Fi can be out just when the last song starts, which used to end the music there
                    for (attempt in 1..KEEP_GOING_TRIES) {
                        try {
                            addMoreLike(from, last, gen)
                            break
                        } catch (ex: kotlinx.coroutines.CancellationException) {
                            throw ex
                        } catch (ex: Exception) {
                            Timber.w(ex, "Couldn't keep the music going (try %s)", attempt)
                        }
                        if (attempt < KEEP_GOING_TRIES) kotlinx.coroutines.delay(KEEP_GOING_WAIT_MS)
                        if (gen != generation || state.value.currentAudio?.key != last?.key) break
                    }
                } finally {
                    if (extendingFor == gen) extendingFor = -1
                }
            }
        }

        private suspend fun addMoreLike(
            from: UUID,
            last: AudioItem?,
            gen: Int,
        ) {
            val queued = state.value.queuedIds
            val items =
                api.instantMixApi
                    .getInstantMixFromItem(
                        userId = serverRepository.currentUser?.id,
                        itemId = from,
                        limit = 60,
                        fields = SongListFields,
                    ).content.items
                    .map { BaseItem(it, false) }
                    .filter { it.id !in queued }
                    .let { withoutDisliked(it) }
                    .take(40)
            if (items.isNotEmpty()) {
                val ac3 = preferAc3Surround()
                val mediaItems = items.filter { it.type == BaseItemKind.AUDIO }.map { convert(it, ac3) }
                if (gen != generation) return
                onMain {
                    if (gen == generation) {
                        // The last song can be over by now when the connection was out: go straight on to the mix
                        val ended = player.playbackState == Player.STATE_ENDED && player.playWhenReady
                        player.addMediaItems(mediaItems)
                        if (ended) player.seekToNextMediaItem()
                    }
                }
                if (gen != generation) return
                updateQueueSize()
                _state.update { it.copy(thenTitle = "More like ${last?.title ?: "this"}") }
            }
            // The mix itself keeps going from its own last song next time
            if (gen == generation) sourceId = null
        }

        /**
         * Benflix: play a list of songs (an album, playlist, mix or Liked songs) from [startIndex]. Songs the
         * person added to Up next stay, right after the first song (Ben: a new album only replaces "Then plays").
         */
        suspend fun playList(
            items: List<BaseItem>,
            startIndex: Int,
            shuffled: Boolean,
            sourceId: UUID?,
            sourceName: String?,
            picked: Boolean = startIndex > 0,
        ) {
            val all = items.filter { it.type == BaseItemKind.AUDIO }
            if (all.isEmpty()) return
            // Dislikes (Ben 2026-12-02): disliked songs are left out, except the one song picked on purpose.
            // A list where every song is disliked still plays (that was asked for).
            musicMeLazy.get().load()
            val chosen = all.getOrNull(startIndex.coerceIn(0, all.size - 1))?.takeIf { picked }
            val songs = withoutDisliked(all, keep = chosen?.id).ifEmpty { all }
            val start =
                (
                    chosen?.let { c -> songs.indexOfFirst { it.id == c.id } }
                        ?: if (startIndex >
                            0
                        ) {
                            songs.indexOfFirst { it.id == all[startIndex.coerceAtMost(all.size - 1)].id }
                        } else {
                            0
                        }
                ).coerceIn(0, songs.size - 1)
            val ac3 = preferAc3Surround()
            val ordered =
                if (shuffled) {
                    val first = if (chosen != null) songs[start] else songs.random()
                    // Batch list 2 (G1): artists spread out, songs heard lately wait until the end
                    listOf(first) +
                        ArtistSpread.spread(
                            songs - first,
                            artistOf = ::songArtist,
                            recent = ArtistSpread.recent(context),
                            idOf = { it.id.toString() },
                            after = songArtist(first),
                        )
                } else {
                    songs.drop(start)
                }
            val mediaItems = ordered.map { convert(it, ac3) }
            generation++
            pickedKey = if (chosen != null) (mediaItems.first().localConfiguration?.tag as? AudioItem)?.key else null
            this.sourceId = sourceId
            withContext(WholphinDispatchers.Main) {
                // The person's own Up next songs that haven't played yet
                val keep =
                    (player.currentMediaItemIndex + 1 until player.mediaItemCount)
                        .map { player.getMediaItemAt(it) }
                        .filter { (it.localConfiguration?.tag as? AudioItem)?.key in added }
                added.retainAll(keep.mapNotNull { (it.localConfiguration?.tag as? AudioItem)?.key }.toSet())
                player.shuffleModeEnabled = false
                player.setMediaItems(listOf(mediaItems.first()) + keep + mediaItems.drop(1), 0, 0L)
                _state.update { it.copy(thenTitle = sourceName) }
                updateQueueSize()
                start()
            }
        }

        /**
         * Benflix on phones: play songs saved in Downloads, even with no internet, starting at [startIndex].
         * Replaces the whole queue (nothing is fetched from Tower).
         */
        suspend fun playDownloaded(
            songs: List<DownloadedItem>,
            startIndex: Int,
        ) {
            val mediaItems =
                songs.drop(startIndex.coerceIn(0, (songs.size - 1).coerceAtLeast(0))).mapNotNull { d ->
                    val f = downloadService.file(d)
                    if (!f.exists()) return@mapNotNull null
                    val poster = downloadService.posterFile(d.itemId)
                    val artist = d.subtitle?.substringBefore(" · ")
                    MediaItem
                        .Builder()
                        .setUri(android.net.Uri.fromFile(f))
                        .setMediaId(d.itemId.toServerString())
                        .setTag(
                            AudioItem(
                                id = d.itemId,
                                albumId = d.albumId,
                                artistId = null,
                                title = d.title,
                                albumTitle = d.subtitle?.substringAfter(" · ", "")?.ifBlank { null },
                                artistNames = artist,
                                runtime = d.runtimeMs.takeIf { it > 0 }?.milliseconds,
                                imageUrl =
                                    if (poster.exists()) {
                                        android.net.Uri
                                            .fromFile(poster)
                                            .toString()
                                    } else {
                                        null
                                    },
                                hasLyrics = false,
                            ),
                        ).build()
                }
            if (mediaItems.isEmpty()) return
            generation++
            sourceId = null
            withContext(WholphinDispatchers.Main) {
                added.clear()
                player.shuffleModeEnabled = false
                player.setMediaItems(mediaItems, 0, 0L)
                _state.update { it.copy(thenTitle = "Your downloads") }
                updateQueueSize()
                start()
            }
        }

        /** Add to Up next: after the songs you already added, before the rest of the list */
        suspend fun addToUpNext(song: BaseItem) = addAllToUpNext(listOf(song))

        /** Several songs to Up next at once, in their own order (a whole album or playlist) */
        suspend fun addAllToUpNext(songs: List<BaseItem>) {
            val ac3 = preferAc3Surround()
            val mediaItems = songs.filter { it.type == BaseItemKind.AUDIO }.map { convert(it, ac3) }
            if (mediaItems.isEmpty()) return
            mediaItems.forEach { m -> (m.localConfiguration?.tag as? AudioItem)?.let { added.add(it.key) } }
            onMain {
                if (player.mediaItemCount == 0) {
                    player.setMediaItems(mediaItems)
                    start()
                } else {
                    var at = player.currentMediaItemIndex + 1
                    while (at < player.mediaItemCount &&
                        (player.getMediaItemAt(at).localConfiguration?.tag as? AudioItem)?.key in added
                    ) {
                        at++
                    }
                    player.addMediaItems(at, mediaItems)
                }
            }
            updateQueueSize()
        }

        /** Play next: straight after the playing song */
        suspend fun playNextSong(song: BaseItem) {
            if (song.type != BaseItemKind.AUDIO) return
            val mediaItem = convert(song, preferAc3Surround())
            (mediaItem.localConfiguration?.tag as? AudioItem)?.let { added.add(it.key) }
            onMain {
                if (player.mediaItemCount == 0) {
                    player.setMediaItems(listOf(mediaItem))
                    start()
                } else {
                    player.addMediaItem(player.currentMediaItemIndex + 1, mediaItem)
                }
            }
            updateQueueSize()
        }

        private val mutex = Mutex()
        var mediaSession: MediaSession? = null
            private set
        private var activityTracker: TrackActivityPlaybackListener? = null
        private var websocketJob: Job? = null

        private suspend fun preferAc3Surround() =
            userPreferencesService
                .getCurrent()
                .appPreferences.experimentalPreferences
                .enabled { preferAc3Surround }

        /**
         * Start music playback
         *
         * Sets up the media session, activity tracking, and actual playback
         */
        suspend fun start() {
            // Benflix Books: music stops the audiobook (its place is saved)
            AudiobookService.stopForOther()
            onMain { ensureSession() }
            mutex.withLock {
                if (activityTracker == null) {
                    onMain {
                        activityTracker =
                            // Music time counts for My watching (this week's bar and the Music card), not the movie hours
                            TrackActivityPlaybackListener(api, player, watchDoor = "music") {
                                state.value.currentItemId?.let { itemId ->
                                    PlaybackItemState(
                                        itemId = itemId,
                                        playMethod = PlayMethod.DIRECT_PLAY,
                                    )
                                }
                            }.also { player.addListener(it) }
                    }
                }
                if (websocketJob == null) websocketJob = subscribe()
            }
            onMain {
                player.prepare()
                player.play()
                // The lock screen controls, and music that keeps going with the screen off (they come back too if
                // Android stopped the service while paused)
                BenflixMusicPlaybackService.start(context)
            }
        }

        /**
         * Benflix: the music session, made once and kept (also while stopped), so Android Auto can always browse
         * and play music, and the lock screen controls work. Call from any thread.
         */
        fun ensureSession(): MediaSession {
            synchronized(this) {
                mediaSession?.let { return it }
                Timber.i("Starting music MediaSession")
                val session =
                    androidx.media3.session.MediaLibraryService.MediaLibrarySession
                        .Builder(
                            context,
                            player,
                            MusicSessionCallback(
                                onLike = {
                                    state.value.currentAudio?.let { audio ->
                                        defaultScope.launch { setLiked(audio.id, !state.value.liked) }
                                    }
                                },
                                onStop = { defaultScope.launch { stop() } },
                                car = carLibrary,
                                playFromCar = ::playFromCar,
                            ),
                        ).setId("benflix-music")
                        .setCustomLayout(MusicSessionButtons.buttons(false))
                        .build()
                mediaSession = session
                return session
            }
        }

        /**
         * Benflix in the car: gets the songs picked on the car's screen ready, the same way the phone plays a list.
         * The car's session puts them in the player; then the music starts like on the phone.
         */
        private suspend fun playFromCar(toPlay: MusicCarLibrary.ToPlay): List<MediaItem> {
            val ac3 = preferAc3Surround()
            val items = toPlay.songs.drop(toPlay.start).map { convert(it, ac3) }
            generation++
            added.clear()
            sourceId = toPlay.sourceId
            _state.update { it.copy(thenTitle = null) }
            defaultScope.launch {
                // After the car's session has put the songs in: the lock screen, My watching and Up next
                kotlinx.coroutines.delay(400)
                start()
                withContext(WholphinDispatchers.Main) { updateQueueSize() }
            }
            return items
        }

        /**
         * Stop music playback
         */
        suspend fun stop() {
            generation++
            // Clear what shows on screen first: a Stop from the server runs inside the socket job that this cancels
            added.clear()
            sourceId = null
            _state.update { MusicServiceState.EMPTY }
            likedIds.clear()
            kotlinx.coroutines.withContext(kotlinx.coroutines.NonCancellable) { stopNow() }
        }

        private suspend fun stopNow() {
            mutex.withLock {
                Timber.i("Stopping music")
                // Benflix: the session stays (Android Auto and the lock screen use it); only the music stops
                onMain { BenflixMusicPlaybackService.stop(context) }
                onMain {
                    websocketJob?.cancel()
                    websocketJob = null
                    activityTracker?.let {
                        it.release()
                        player.removeListener(it)
                    }
                    activityTracker = null
                    player.stop()
                    player.setMediaItems(emptyList())
                }
                added.clear()
                sourceId = null
                _state.update {
                    MusicServiceState.EMPTY
                }
            }
        }

        /**
         * Fetches instant mix items, replaces the queue, and begins playback
         */
        suspend fun startInstantMix(itemId: UUID) =
            loading {
                val items =
                    api.instantMixApi
                        .getInstantMixFromItem(
                            userId = serverRepository.currentUser?.id,
                            itemId = itemId,
                            limit = 200,
                            fields = SongListFields,
                        ).content.items
                        .map { BaseItem(it, false) }
                // Dislikes stay out of radios (the song the radio started from always plays)
                musicMeLazy.get().load()
                setQueue(withoutDisliked(items, keep = itemId), false)
            }

        /**
         * Replace the queue with the given list and starting playing the song as startIndex as soon as its ready
         *
         * Fetches each item in a blocking way and adds to the queue
         */
        suspend fun setQueue(
            items: BlockingList<BaseItem?>,
            startIndex: Int,
            shuffled: Boolean,
        ) = withContext(WholphinDispatchers.IO) {
            Timber.d("setQueue: %s items, startIndex=%s, shuffled=%s", items.size, startIndex, shuffled)
            withContext(WholphinDispatchers.Main) {
                player.setMediaItems(emptyList())
                player.shuffleModeEnabled = shuffled
            }
            start()
            addAllToQueue(items, startIndex)
        }

        /**
         * Replace the queue with the given items
         */
        suspend fun setQueue(
            items: List<BaseItem>,
            shuffled: Boolean,
        ) {
            Timber.d("setQueue: %s items, shuffled=%s", items.size, shuffled)
            val preferAc3Surround = preferAc3Surround()
            val mediaItems =
                items
                    .filter { it.type == BaseItemKind.AUDIO }
                    .map { convert(it, preferAc3Surround) }
            withContext(WholphinDispatchers.Main) {
                player.setMediaItems(mediaItems)
                if (shuffled) spreadShuffleOrder()
                player.shuffleModeEnabled = shuffled
                updateQueueSize()
                start()
            }
        }

        /** Keep or pass (new music picks A3, Ben 2026-12-09): plays just [item], from [startMs] (where its chorus starts) */
        suspend fun playOneFrom(
            item: BaseItem,
            startMs: Long,
        ) {
            val media = convert(item, preferAc3Surround())
            withContext(WholphinDispatchers.Main) {
                player.shuffleModeEnabled = false
                player.setMediaItems(listOf(media), 0, startMs.coerceAtLeast(0L))
                updateQueueSize()
                start()
            }
        }

        private fun songArtist(item: BaseItem): String? = item.data.albumArtist ?: item.data.artists?.firstOrNull()

        /**
         * Batch list 2 (G1): the order Shuffle plays the queue in, with artists spread out (the song playing now
         * first). Call on the main thread, before turning shuffle on.
         */
        @androidx.annotation.OptIn(UnstableApi::class)
        fun spreadShuffleOrder() {
            val exo = player as? androidx.media3.exoplayer.ExoPlayer ?: return
            val count = exo.mediaItemCount
            if (count < 3) return
            val now = exo.currentMediaItemIndex.coerceIn(0, count - 1)
            val artistAt = { i: Int -> (exo.getMediaItemAt(i).localConfiguration?.tag as? AudioItem)?.artistNames }
            val rest =
                ArtistSpread.spread(
                    (0 until count).filter { it != now },
                    artistOf = artistAt,
                    recent = ArtistSpread.recent(context),
                    idOf = { i -> (exo.getMediaItemAt(i).localConfiguration?.tag as? AudioItem)?.id?.toString() },
                    after = artistAt(now),
                )
            exo.setShuffleOrder(
                androidx.media3.exoplayer.source.ShuffleOrder
                    .DefaultShuffleOrder((listOf(now) + rest).toIntArray(), System.nanoTime()),
            )
        }

        /**
         * Add an item to the specified index of the queue. If no index specified, it will be added to the end.
         */
        suspend fun addToQueue(
            item: BaseItem,
            index: Int? = null,
        ) {
            if (item.type == BaseItemKind.AUDIO) {
                val preferAc3Surround = preferAc3Surround()
                val mediaItem = convert(item, preferAc3Surround)
                withContext(WholphinDispatchers.Main) {
                    if (index != null) {
                        player.addMediaItem(index, mediaItem)
                    } else {
                        player.addMediaItem(mediaItem)
                    }
                    updateQueueSize()
                    if (player.mediaItemCount == 1) {
                        // Start playing if this was the first time added
                        start()
                    }
                }
            } else {
                Timber.w("Tried to add non-audio type %s: %s", item.type, item.id)
            }
        }

        /**
         *  Add all the items in teh list to end of the queue
         *
         *  @param startIndex The index to start from within the source list
         */
        suspend fun addAllToQueue(
            list: BlockingList<BaseItem?>,
            startIndex: Int,
        ) = loading {
            val preferAc3Surround = preferAc3Surround()
            var remaining = startIndex
            list.indices
                .chunked(25)
                .forEach {
                    val mediaItems =
                        it.mapNotNull {
                            if (remaining == 0) {
                                list
                                    .getBlocking(it)
                                    ?.takeIf { it.type == BaseItemKind.AUDIO }
                                    ?.let { convert(it, preferAc3Surround) }
                            } else {
                                Timber.v("Skipping $remaining")
                                remaining--
                                null
                            }
                        }
                    onMain { player.addMediaItems(mediaItems) }
                }
            updateQueueSize()
            start()
        }

        /**
         * Converts a [BaseItem] into a [MediaItem] setting an [AudioItem] as its tag
         */
        private fun convert(
            audio: BaseItem,
            preferAc3Surround: Boolean,
        ): MediaItem {
            val needsAc3Transcode =
                preferAc3Surround &&
                    // Long song lists only ask for the streams (much faster), not the full media sources
                    (
                        audio.data.mediaSources
                            ?.firstOrNull()
                            ?.mediaStreams ?: audio.data.mediaStreams
                    )?.any { stream ->
                        stream.type == MediaStreamType.AUDIO &&
                            stream.channels.gt(2) &&
                            stream.codec != Codec.Audio.AC3
                    } == true
            val url =
                if (needsAc3Transcode) {
                    api.universalAudioApi.getUniversalAudioStreamUrl(
                        itemId = audio.id,
                        container = listOf("mka"),
                        transcodingContainer = "mka",
                        maxAudioChannels = 6,
                        transcodingAudioChannels = 6,
                        audioCodec = Codec.Audio.AC3,
                    )
                } else {
                    api.universalAudioApi.getUniversalAudioStreamUrl(
                        itemId = audio.id,
                        container = audioFormats,
                    )
                }
            // Benflix: a song saved on this phone plays from the saved copy (works with no internet)
            val local = downloadService.localFile(audio.id)
            Timber.i("url=%s local=%s", url, local != null)
            val imageUrl =
                audio.data.albumId?.let { albumId ->
                    imageUrlService.getItemImageUrl(
                        itemId = albumId,
                        imageType = ImageType.PRIMARY,
                        tag = audio.data.albumPrimaryImageTag,
                    )
                }
            return MediaItem
                .Builder()
                .setUri(local?.let { android.net.Uri.fromFile(it) } ?: android.net.Uri.parse(url))
                .setMediaId(audio.id.toServerString())
                .setTag(AudioItem.from(audio, imageUrl))
                .build()
        }

        /**
         * Updates the state for when the queue changes
         */
        private suspend fun updateQueueSize() {
//            val ids =
//                withContext(WholphinDispatchers.Default) {
//                    (0..<player.mediaItemCount).map { player.getMediaItemAt(it).mediaId.toUUID() }
//                }
            val timeline = onMain { player.currentTimeline }
            val window = Timeline.Window()
            val ids =
                (0..<timeline.windowCount)
                    .map {
                        timeline.getWindow(it, window)
                        window.mediaItem.mediaId.toUUID()
                    }.toSet()
            withContext(WholphinDispatchers.Main) {
                _state.update {
                    it.copy(
                        queueVersion = it.queueVersion + 1,
                        queueSize = player.mediaItemCount,
                        queuedIds = ids,
                    )
                }
            }
        }

        /**
         * Move an item within the queue
         */
        suspend fun moveQueue(
            index: Int,
            direction: MoveDirection,
        ) = withContext(WholphinDispatchers.Main) {
            player.moveMediaItem(index, if (direction == MoveDirection.UP) index - 1 else index + 1)
            updateQueueSize()
        }

        /**
         * Move an item within the queue
         */
        suspend fun moveQueue(
            index: Int,
            newIndex: Int,
        ) = withContext(WholphinDispatchers.Main) {
            player.moveMediaItem(index, newIndex)
            updateQueueSize()
        }

        /**
         * Start playback at the given index of the queue
         */
        suspend fun playIndex(index: Int) {
            onMain {
                // Picked on purpose from Up next: plays even when disliked
                if (index in 0 until player.mediaItemCount) {
                    pickedKey = (player.getMediaItemAt(index).localConfiguration?.tag as? AudioItem)?.key
                }
                player.seekTo(index, 0L)
                wake()
                player.play()
            }
            // MusicPlayerListener will update state
        }

        /**
         * Play this item next after the current, ie add the item as the next index in the queue
         */
        suspend fun playNext(song: BaseItem) {
            val mediaItem = convert(song, preferAc3Surround())
            onMain {
                player.addMediaItem(state.value.currentIndex + 1, mediaItem)
                if (player.mediaItemCount == 1) {
                    start()
                }
            }
            updateQueueSize()
        }

        /**
         * From the item at the given index from the queue
         */
        suspend fun removeFromQueue(index: Int) {
            onMain { player.removeMediaItem(index) }
            updateQueueSize()
        }

        private suspend fun <T> loading(block: suspend () -> T): T {
            _state.update { it.copy(loadingState = LoadingState.Loading) }
            val result = block.invoke()
            _state.update { it.copy(loadingState = LoadingState.Success) }
            return result
        }

        /**
         * Subscribes to the server websocket to receive playback commands
         */
        private fun subscribe(): Job =
            api.webSocket
                .subscribe<PlaystateMessage>()
                .onEach { message ->
                    message.data?.let {
                        withContext(WholphinDispatchers.Main) {
                            when (it.command) {
                                PlaystateCommand.STOP -> {
                                    stop()
                                }

                                PlaystateCommand.PAUSE -> {
                                    player.pause()
                                }

                                PlaystateCommand.UNPAUSE -> {
                                    resume()
                                }

                                PlaystateCommand.NEXT_TRACK -> {
                                    player.seekToNext()
                                }

                                PlaystateCommand.PREVIOUS_TRACK -> {
                                    player.seekToPrevious()
                                }

                                PlaystateCommand.SEEK -> {
                                    it.seekPositionTicks?.ticks?.let {
                                        player.seekTo(
                                            it.inWholeMilliseconds,
                                        )
                                    }
                                }

                                PlaystateCommand.REWIND -> {
                                    player.seekBack(10.seconds)
                                }

                                PlaystateCommand.FAST_FORWARD -> {
                                    player.seekForward(30.seconds)
                                }

                                PlaystateCommand.PLAY_PAUSE -> {
                                    playPause()
                                }
                            }
                        }
                    }
                }.catch { ex ->
                    Timber.e(ex, "Error in websocket subscription")
                }.launchIn(defaultScope)
    }

@Stable
data class MusicServiceState(
    val queueVersion: Long,
    val queueSize: Int,
    val currentIndex: Int,
    val currentItemId: UUID?,
    val status: NowPlayingStatus,
    val currentItemTitle: String?,
    val loadingState: LoadingState = LoadingState.Pending,
    val queuedIds: Set<UUID>,
    /** Benflix: the song playing now */
    val currentAudio: AudioItem? = null,
    /** Benflix: whether the playing song is in Liked songs */
    val liked: Boolean = false,
    /** Benflix: the name of what plays after your Up next songs, like "Night Drive" */
    val thenTitle: String? = null,
) {
    companion object {
        val EMPTY =
            MusicServiceState(
                0L,
                0,
                0,
                null,
                NowPlayingStatus.IDLE,
                null,
                LoadingState.Pending,
                emptySet(),
            )
    }
}

enum class NowPlayingStatus {
    PLAYING,
    PAUSED,
    IDLE,
}

/**
 * Listens to [Player] events and updates the [StateFlow]
 */
private class MusicPlayerListener(
    private val player: Player,
    private val state: MutableStateFlow<MusicServiceState>,
) : Player.Listener {
    init {
        Timber.v("MusicPlayerListener init")
        state.update {
            it.copy(
                queueSize = player.mediaItemCount,
                currentIndex = player.currentMediaItemIndex,
                status = if (player.isPlaying) NowPlayingStatus.PLAYING else NowPlayingStatus.IDLE,
            )
        }
    }

    override fun onIsPlayingChanged(isPlaying: Boolean) {
        Timber.v("MusicPlayerListener onIsPlayingChanged")
        state.update {
            it.copy(
                status = if (isPlaying) NowPlayingStatus.PLAYING else NowPlayingStatus.PAUSED,
            )
        }
    }

    override fun onMediaItemTransition(
        mediaItem: MediaItem?,
        reason: Int,
    ) {
        Timber.v("MusicPlayerListener onMediaItemTransition")
        updateCurrentIndex()
    }

    override fun onTimelineChanged(
        timeline: Timeline,
        reason: Int,
    ) {
//        Timber.v("MusicPlayerListener onTimelineChanged")
        if (reason == Player.TIMELINE_CHANGE_REASON_PLAYLIST_CHANGED) {
            updateCurrentIndex()
        }
    }

    private fun updateCurrentIndex() {
        state.update { state ->
            player.currentMediaItemIndex.takeIf { it >= 0 }?.let { currentMediaItemIndex ->
                if (currentMediaItemIndex in (0..<player.mediaItemCount)) {
                    val item =
                        player.getMediaItemAt(currentMediaItemIndex).localConfiguration?.tag as? AudioItem
                    state.copy(
                        currentIndex = currentMediaItemIndex,
                        currentItemId = player.getMediaItemAt(currentMediaItemIndex).mediaId.toUUIDOrNull(),
                        currentItemTitle = item?.title,
                    )
                } else {
                    state
                }
            } ?: state
        }
    }
}

/**
 * Remember the queue currently playing
 *
 * @see MusicServiceState
 */
@Composable
fun rememberQueue(
    player: Player,
    queueVersion: Long,
    queueSize: Int,
): List<AudioItem> =
    remember(queueVersion, queueSize) {
        object : AbstractList<AudioItem>() {
            override val size: Int
                get() = player.mediaItemCount

            override fun get(index: Int): AudioItem = player.getMediaItemAt(index).localConfiguration?.tag as AudioItem
        }
    }

/** Skip learning: a skip before this far into a song counts */
private const val SKIP_LEARN_MS = 30_000L

/** Fetching more songs when the last one starts: this many tries, this far apart */
private const val KEEP_GOING_TRIES = 6
private const val KEEP_GOING_WAIT_MS = 10_000L

@dagger.hilt.EntryPoint
@dagger.hilt.InstallIn(dagger.hilt.components.SingletonComponent::class)
interface MusicServiceEntryPoint {
    fun musicService(): MusicService
}

/** The one MusicService, for small pieces that aren't on a page with a view model (swipe to queue) */
fun musicService(context: Context): MusicService =
    dagger.hilt.android.EntryPointAccessors
        .fromApplication(context.applicationContext, MusicServiceEntryPoint::class.java)
        .musicService()
