package com.github.damontecres.wholphin.ui.games.quiz

import android.content.Context
import android.media.AudioAttributes
import android.media.MediaPlayer
import com.github.damontecres.wholphin.services.GameLibraryClient
import com.github.damontecres.wholphin.ui.games.puzzles.PuzzleTitle
import com.github.damontecres.wholphin.util.launch
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.delay
import timber.log.Timber
import java.io.File
import java.util.UUID
import javax.inject.Inject

/** Name that intro: opening songs from Tower, ready to play, and the player for them */
class IntroSongs
    @Inject
    constructor(
        @param:ApplicationContext private val context: Context,
        private val helper: GameLibraryClient,
    ) {
        private val ready = ArrayDeque<Pair<PuzzleTitle, File>>()
        private val tried = mutableSetOf<UUID>()
        private var warming: Job? = null
        private var player: MediaPlayer? = null

        private fun folder() = File(context.cacheDir, "party-intros").also { it.mkdirs() }

        /**
         * Fetches opening songs in the background until [want] are ready. Tower cuts each one from where Skip intro says
         * the intro is, the first time a show is asked for (a few seconds), then keeps it.
         */
        private fun warm(
            scope: CoroutineScope,
            shows: List<PuzzleTitle>,
            want: Int,
        ) {
            if (warming?.isActive == true) return
            warming =
                scope.launch {
                    // Three shows at a time: one at a time, a run of shows with no song could use up the whole wait
                    for (few in shows.filter { it.id !in tried }.shuffled().chunked(AT_ONCE)) {
                        if (ready.size >= want) break
                        few
                            .map { t ->
                                tried += t.id
                                async { fetch(t) }
                            }.awaitAll()
                            .filterNotNull()
                            .forEach { ready.addLast(it) }
                    }
                }
        }

        private suspend fun fetch(t: PuzzleTitle): Pair<PuzzleTitle, File>? {
            val file = File(folder(), "${t.id}.m4a")
            val ok =
                try {
                    (file.isFile && file.length() > SMALLEST) ||
                        helper.download("/api/scenes/${t.id.toString().replace("-", "")}/intro.m4a", file)
                } catch (ex: CancellationException) {
                    throw ex
                } catch (ex: Exception) {
                    Timber.w(ex, "No opening song for %s", t.name)
                    false
                }
            return if (ok) t to file else null
        }

        /** The next [count] songs, so everyone gets one, or null when Tower doesn't have that many more */
        internal suspend fun take(
            scope: CoroutineScope,
            shows: List<PuzzleTitle>,
            count: Int,
        ): List<Pair<PuzzleTitle, File>>? {
            warm(scope, shows, count * 2)
            val end = System.currentTimeMillis() + WAIT_MS
            while (ready.size < count && System.currentTimeMillis() < end) {
                if (warming?.isActive != true) {
                    if (shows.all { it.id in tried }) break
                    warm(scope, shows, count * 2)
                }
                delay(300)
            }
            return if (ready.size < count) null else List(count) { ready.removeFirst() }
        }

        /** Songs that were heard can come back in the next game */
        fun again() {
            if (ready.isEmpty()) tried.clear()
        }

        fun play(
            file: File,
            onEnd: () -> Unit,
        ) {
            stop()
            try {
                player =
                    MediaPlayer().apply {
                        setAudioAttributes(
                            AudioAttributes
                                .Builder()
                                .setUsage(AudioAttributes.USAGE_GAME)
                                .setContentType(AudioAttributes.CONTENT_TYPE_MUSIC)
                                .build(),
                        )
                        setDataSource(file.path)
                        setOnCompletionListener { onEnd() }
                        prepare()
                        start()
                    }
            } catch (ex: Exception) {
                Timber.w(ex, "Couldn't play the opening song")
                stop()
            }
        }

        fun stop() {
            player?.let {
                try {
                    it.stop()
                } catch (_: Exception) {
                }
                it.release()
            }
            player = null
        }

        private companion object {
            const val AT_ONCE = 3
            const val WAIT_MS = 90_000L
            const val SMALLEST = 8_000L
        }
    }
