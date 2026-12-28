package com.github.damontecres.wholphin.ui.music

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.github.damontecres.wholphin.data.ServerRepository
import com.github.damontecres.wholphin.data.model.BaseItem
import com.github.damontecres.wholphin.services.MusicLibrary
import com.github.damontecres.wholphin.services.MusicMix
import com.github.damontecres.wholphin.services.MusicService
import com.github.damontecres.wholphin.services.MusicThemes
import com.github.damontecres.wholphin.services.NavigationManager
import com.github.damontecres.wholphin.ui.launchIO
import com.github.damontecres.wholphin.util.launch
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.joinAll
import kotlinx.coroutines.withTimeoutOrNull
import kotlinx.serialization.Serializable
import kotlinx.serialization.builtins.ListSerializer
import org.jellyfin.sdk.model.api.ItemSortBy
import org.jellyfin.sdk.model.serializer.toUUIDOrNull
import timber.log.Timber
import java.util.UUID
import javax.inject.Inject

/** One tile in a row on the Music page */
@Serializable
sealed interface MusicTile {
    val key: String

    @Serializable
    data class Mix(
        val mix: MusicMix,
    ) : MusicTile {
        override val key get() = "mix-${mix.key}"
    }

    @Serializable
    data class Item(
        val item: BaseItem,
    ) : MusicTile {
        override val key get() = item.id.toString()
    }

    @Serializable
    data class Liked(
        val count: Int,
    ) : MusicTile {
        override val key get() = "liked"
    }

    /** Ben's "Ask for music" tile (Requests > Music) */
    @Serializable
    data object Ask : MusicTile {
        override val key get() = "ask"
    }

    /** Music redesign 3: a tile in the Browse row (Decades, Genres, Moods, Throwbacks), opens that group */
    @Serializable
    data class Browse(
        val group: String,
        val title: String,
        val coverAlbumIds: List<String> = emptyList(),
    ) : MusicTile {
        override val key get() = "browse-$group"
    }

    /** All songs, A to Z (Your library) */
    @Serializable
    data object AllSongs : MusicTile {
        override val key get() = "all-songs"
    }

    /** The end of a row: opens the whole list */
    @Serializable
    data class SeeAll(
        val kind: String,
        val title: String,
    ) : MusicTile {
        override val key get() = "see-all-$kind"
    }
}

@Serializable
data class MusicRow(
    val key: String,
    val title: String,
    val tiles: List<MusicTile>,
)

data class MusicDoorState(
    val rows: List<MusicRow> = emptyList(),
    /** When you last played a tile (its key), in seconds: the words at the top say so */
    val playedAt: Map<String, Double> = emptyMap(),
    val loaded: Boolean = false,
    /** No music library on the server */
    val noMusic: Boolean = false,
    val offline: Boolean = false,
)

/**
 * Music from scratch (Ben 2026-12-27), the Listen page: Start here (the mix for this time of day, then what you played
 * lately), the mixes made for you, moods for right now, what's in season, decades and styles, and what's new.
 */
@HiltViewModel
class MusicDoorViewModel
    @Inject
    constructor(
        private val library: MusicLibrary,
        private val serverRepository: ServerRepository,
        private val diskCache: com.github.damontecres.wholphin.services.DiskCache,
        val musicService: MusicService,
        val navigationManager: NavigationManager,
        val musicMe: com.github.damontecres.wholphin.services.MusicMe,
        private val arrivals: com.github.damontecres.wholphin.services.MusicArrivals,
        private val benflixMusic: com.github.damontecres.wholphin.services.BenflixMusic,
    ) : ViewModel() {
        private val _state = MutableStateFlow(MusicDoorState())
        val state: StateFlow<MusicDoorState> = _state

        init {
            // Playlist covers (Ben 2026-12-14): the covers picked by hand in Change cover, fresh from Tower
            viewModelScope.launchIO { PlaylistCovers.refresh(benflixMusic) }
        }

        private var loadedAt = 0L

        /** The card you were on, so coming Back to Music lands on it again (-1 = the first one) */
        var lastRow = -1
        var lastIndex = 0

        /** The row you were on, by name, so rows loading in above it don't move you to another row */
        var lastRowKey: String? = null

        /** The cover you were on */
        var lastKey: String? = null

        /** True once you pressed a button on the remote (or touched the screen) on the Music page */
        var userMoved = false

        /** Last time's rows are on screen while fresh ones load behind them */
        @Volatile
        private var fromSnapshot = false

        private fun snapshotKey() =
            serverRepository.currentUser?.id?.let {
                "${com.github.damontecres.wholphin.services.DiskCache.MUSIC_PAGE}$it-${com.github.damontecres.wholphin.services.KidsMode.level}-$SNAPSHOT_FORMAT"
            }

        fun start() {
            // Music redesign 3: a song you asked for just came in? A corner card offers to play it next (once)
            arrivals.check()
            // Benflix speed: Music used to start from nothing every time, waiting on Tower's mixes before
            // anything showed. Last time's page now shows at once and the fresh one replaces it when it's in.
            val key = snapshotKey()
            if (!_state.value.loaded && key != null) {
                memory[key]?.let { (at, rows) ->
                    _state.value = _state.value.copy(rows = rows, loaded = true)
                    fromSnapshot = true
                    if (musicQuiet(at)) loadedAt = at
                }
            }
            bringForward()
            // The mixes change each morning, the rest whenever something is added; a few minutes is fresh enough
            if (_state.value.loaded && musicQuiet(loadedAt)) {
                // The Liked songs count changes as soon as you press a heart, so it is always fresh; what you
                // just played moves to the front of Start here
                viewModelScope.launchIO {
                    refreshLiked()
                    refreshRecents()
                }
                return
            }
            viewModelScope.launchIO {
                if (!_state.value.loaded && key != null) {
                    val saved = diskCache.read(key, ListSerializer(MusicRow.serializer()), SNAPSHOT_MAX_AGE_MS)
                    if (!saved.isNullOrEmpty() && !_state.value.loaded) {
                        fromSnapshot = true
                        _state.value = _state.value.copy(rows = saved, loaded = true)
                    }
                }
                load()
            }
        }

        override fun onCleared() {
            // Leaving Music closes Ask for music, so the tabs show next time
            MusicPlaceNav.ask = null
            super.onCleared()
        }

        /** Y1: the rows stay while nothing new arrived on Tower (the live link says so); mixes still change each morning */
        private fun musicQuiet(at: Long): Boolean {
            val today =
                java.time.Instant
                    .ofEpochMilli(at)
                    .atZone(java.time.ZoneId.systemDefault())
                    .toLocalDate() == java.time.LocalDate.now()
            return today &&
                com.github.damontecres.wholphin.services.LiveChanges
                    .quiet(at, RELOAD_MS, heardNothing = true, libraryOnly = true)
        }

        fun retry() {
            loadedAt = 0L
            _state.value = MusicDoorState()
            start()
        }

        /**
         * Back from the player: what you just played is at the front of Start here before the page is drawn, and the
         * remote goes back to that same cover. Only covers that are on the page already, so nothing is waited for.
         */
        private fun bringForward() {
            val st = _state.value
            val at = st.rows.indexOfFirst { it.key == START }
            if (at < 0) return
            val known = st.rows.flatMap { it.tiles }.associateBy { it.place()?.key }
            val played =
                musicMe.state.value.recents
                    .sortedByDescending { it.at }
                    .mapNotNull { known[it.key] }
                    .filter { it.plays() }
            val newest = played.firstOrNull { it.key != "mix-$DAYLIST" } ?: return
            val old = st.rows[at].tiles
            val front = old.takeWhile { it.key == "mix-$DAYLIST" }
            val tiles = (front + newest + old.drop(front.size)).distinctBy { it.key }.take(ROW)
            _state.update { it.copy(rows = it.rows.toMutableList().also { rows -> rows[at] = rows[at].copy(tiles = tiles) }) }
            if (lastRowKey == START) tiles.indexOfFirst { it.key == lastKey }.takeIf { it >= 0 }?.let { lastIndex = it }
        }

        private suspend fun refreshLiked() {
            val count = safe { library.likedCount() } ?: return
            found.liked = count
            _state.update { st ->
                st.copy(
                    rows =
                        st.rows.map { row ->
                            row.copy(tiles = row.tiles.map { if (it is MusicTile.Liked) MusicTile.Liked(count) else it })
                        },
                )
            }
        }

        /** Everything the rows are made of, as far as it has come in */
        private class Found {
            @Volatile var mixes: List<MusicMix> = emptyList()

            @Volatile var themes = MusicThemes()

            @Volatile var playlists: List<BaseItem> = emptyList()

            @Volatile var liked = 0

            @Volatile var recent: List<BaseItem> = emptyList()

            /** The albums whose songs you play the most */
            @Volatile var top: List<BaseItem> = emptyList()

            /** What you played lately on any screen, newest first, with when */
            @Volatile var played: List<Pair<MusicTile, Double>> = emptyList()

            /** The albums and playlists behind [played], so each is asked for once per load */
            @Volatile var playedItems: Map<UUID, BaseItem> = emptyMap()
        }

        private val found = Found()

        private fun rowsOf(found: Found): List<MusicRow> {
            val rows = mutableListOf<MusicRow>()

            fun add(
                key: String,
                title: String,
                tiles: List<MusicTile>,
            ) {
                if (tiles.isNotEmpty()) rows += MusicRow(key, title, tiles.distinctBy { it.key })
            }

            add("start", "Start here", startTiles(found))
            val name = serverRepository.currentUser?.name.orEmpty()
            add(
                "mixes",
                if (name.isBlank()) "Made for you" else "Made for $name",
                found.mixes.filter { it.key !in NOT_IN_MIXES }.map { MusicTile.Mix(it) },
            )

            fun themes(vararg groups: String) =
                groups.flatMap { group -> found.themes.themes.filter { it.group == group } }.map { MusicTile.Mix(it) }
            add("theme-mood", "For right now", themes("mood"))
            add("theme-season", "In season", themes("season"))
            add("styles", "Decades and styles", themes("decade", "genre", "lofi", "throwback"))
            add(
                "recent",
                "New on Glowfin",
                if (found.recent.isEmpty()) {
                    emptyList()
                } else {
                    found.recent.map { MusicTile.Item(it) } + MusicTile.SeeAll("recent", "New on Glowfin")
                },
            )
            return rows
        }

        /** The mix for this time of day, what you played lately with Liked songs among it, and enough else to fill the row */
        private fun startTiles(found: Found): List<MusicTile> {
            val day =
                found.mixes
                    .firstOrNull { it.key == DAYLIST && it.songIds.isNotEmpty() }
                    ?.let { MusicTile.Mix(it.copy(name = daylistName(it.name))) }
            val lately = found.played.map { it.first }.filter { it.plays() }
            val liked = MusicTile.Liked(found.liked).takeIf { found.liked > 0 }
            val first = lately.take(LIKED_AT).let { if (liked == null || it.any { t -> t is MusicTile.Liked }) it else it + liked }
            val tiles = (listOfNotNull(day) + first + lately.filter { it !is MusicTile.Liked }).distinctBy { it.key }
            if (tiles.size >= START_LEAST) return tiles.take(ROW)
            // Someone new to Glowfin's music: their playlists and the albums everyone plays, then what just came in
            val more = (found.playlists + found.top + found.recent).map { MusicTile.Item(it) }.filter { it.plays() }
            return (tiles + more).distinctBy { it.key }.take(START_LEAST)
        }

        /** "daylist · feel-good Sunday evening" is said as "Feel-good Sunday evening" */
        private fun daylistName(name: String): String =
            name
                .substringAfter("· ")
                .trim()
                .replaceFirstChar { it.uppercase() }
                .ifBlank { "Right now" }

        private suspend fun load() {
            try {
                val libraries = library.libraries()
                if (libraries.isEmpty()) {
                    _state.update { it.copy(loaded = true, noMusic = true, rows = emptyList()) }
                    loadedAt = System.currentTimeMillis()
                    return
                }
                found.playedItems = emptyMap()
                coroutineScope {
                    val tower =
                        listOf(
                            launch { found.mixes = library.mixes().ifEmpty { found.mixes } },
                            launch { found.themes = library.themes().takeIf { it.themes.isNotEmpty() } ?: found.themes },
                        )
                    val mine =
                        listOf(
                            launch { safe { library.playlists() }?.let { found.playlists = it } },
                            launch { safe { library.likedCount() }?.let { found.liked = it } },
                            launch {
                                safe { library.albums(ItemSortBy.DATE_CREATED, descending = true, limit = ROW) }?.let { found.recent = it }
                            },
                            launch {
                                val ids =
                                    safe { library.mostPlayedSongs(TOP_SONGS) }
                                        .orEmpty()
                                        .mapNotNull { it.data.albumId }
                                        .distinct()
                                        .take(ROW)
                                if (ids.isNotEmpty()) safe { library.albums(ids = ids) }?.let { found.top = it }
                            },
                            launch { safe { musicMe.load() } },
                        )
                    // Ben 2026-12-28: nothing saved to show (a new install, or the first time after an update) left the
                    // page empty until the slowest answer was in. Now everything gets a short moment to come in
                    // together, then what's here shows and the rest slots in as it arrives. Over last time's page
                    // everything swaps in at once instead.
                    if (!fromSnapshot) {
                        val all = mine + tower
                        val came = Channel<Unit>(Channel.CONFLATED)
                        all.forEach { job -> job.invokeOnCompletion { came.trySend(Unit) } }
                        withTimeoutOrNull(FIRST_WAIT_MS) { all.joinAll() }
                        showSoFar()
                        while (all.any { it.isActive }) {
                            came.receive()
                            showSoFar()
                        }
                    }
                    (mine + tower).joinAll()
                    safe { findPlayed() }
                }
                val rows = rowsOf(found)
                // Ben 2026-11-26 (TV): a row that didn't come back this time (a slow Tower) stays where it was, so the
                // row you're on never vanishes under you and throws you back to the top
                if (rows.isNotEmpty()) show(rows)
                fromSnapshot = false
                loadedAt = System.currentTimeMillis()
                _state.update { it.copy(loaded = true, noMusic = false, offline = false) }
            } catch (ex: CancellationException) {
                throw ex
            } catch (ex: Exception) {
                Timber.w(ex, "Couldn't load the Music page")
                fromSnapshot = false
                _state.update { it.copy(loaded = true, offline = it.rows.isEmpty()) }
            }
        }

        /** The rows that are in already, while the rest is on its way */
        private suspend fun showSoFar() {
            safe { findPlayed() }
            val early = rowsOf(found)
            if (early.isNotEmpty()) put(early)
        }

        /** Puts [fresh] on the page and keeps it for next time */
        private fun show(fresh: List<MusicRow>) {
            put(fresh)
            val key = snapshotKey() ?: return
            memory[key] = System.currentTimeMillis() to fresh
            viewModelScope.launchIO { diskCache.write(key, ListSerializer(MusicRow.serializer()), fresh) }
        }

        /**
         * Puts [fresh] on the page. Start here keeps its order while someone is going through the rows (covers that
         * came in later go at its end).
         */
        private fun put(fresh: List<MusicRow>) {
            _state.update { st ->
                val rows = keepMissingRows(st.rows, fresh)
                val before = st.rows.firstOrNull { it.key == START }
                val kept = if (userMoved && before != null) rows.map { if (it.key == START) before.plus(it.tiles) else it } else rows
                st.copy(rows = kept, playedAt = playedAt())
            }
        }

        private fun MusicRow.plus(more: List<MusicTile>) = copy(tiles = (tiles + more).distinctBy { it.key }.take(ROW))

        private fun playedAt(): Map<String, Double> = found.played.associate { it.first.key to it.second }

        /**
         * The fresh rows, plus any row on screen now that the fresh load didn't bring back (it failed or timed
         * out), each kept right after the row it followed before.
         */
        private fun keepMissingRows(
            old: List<MusicRow>,
            fresh: List<MusicRow>,
        ): List<MusicRow> {
            val out = fresh.toMutableList()
            old.forEachIndexed { i, row ->
                if (out.any { it.key == row.key }) return@forEachIndexed
                val before = old.subList(0, i).lastOrNull { prev -> out.any { it.key == prev.key } }
                val at = before?.let { b -> out.indexOfFirst { it.key == b.key } + 1 } ?: 0
                out.add(at, row)
            }
            return out
        }

        /** What you played on any screen, turned into covers */
        private suspend fun findPlayed() {
            val recents =
                musicMe.state.value.recents
                    .sortedByDescending { it.at }
            val mixes = (found.mixes + found.themes.themes).associateBy { it.key }
            val ids =
                recents
                    .filter { it.kind == "album" || it.kind == "playlist" }
                    .mapNotNull { it.id.toUUIDOrNull() }
                    .distinct()
                    .take(ROW * 2)
            val unknown = ids.filter { it !in found.playedItems }
            if (unknown.isNotEmpty()) found.playedItems += library.byIds(unknown).associateBy { it.id }
            val items = found.playedItems
            found.played =
                recents
                    .mapNotNull { place ->
                        val tile =
                            when (place.kind) {
                                "mix" -> {
                                    mixes[place.id]?.takeIf { it.key != DAYLIST }?.let { MusicTile.Mix(it) }
                                }

                                "liked" -> {
                                    MusicTile.Liked(found.liked)
                                }

                                else -> {
                                    place.id
                                        .toUUIDOrNull()
                                        ?.let { items[it] }
                                        ?.let { MusicTile.Item(it) }
                                }
                            }
                        tile?.let { it to place.at }
                    }.distinctBy { it.first.key }
        }

        /** Back on the page with nothing new on Tower: only what you played since moves to the front */
        private suspend fun refreshRecents() {
            safe { musicMe.load() }
            // (a page that came from memory has no mixes yet to find what you played in)
            if (found.mixes.isEmpty() && found.themes.themes.isEmpty()) {
                found.mixes = library.mixes()
                found.themes = library.themes()
            }
            safe { findPlayed() } ?: return
            val start = startTiles(found)
            if (start.isEmpty()) return
            _state.update { st ->
                val at = st.rows.indexOfFirst { it.key == START }
                if (at < 0 || userMoved) return@update st.copy(playedAt = playedAt())
                st.copy(
                    rows = st.rows.toMutableList().also { it[at] = it[at].copy(tiles = start) },
                    playedAt = playedAt(),
                )
            }
        }

        private suspend fun <T> safe(block: suspend () -> T): T? =
            try {
                block()
            } catch (ex: CancellationException) {
                throw ex
            } catch (ex: Exception) {
                Timber.w(ex, "A Music row didn't load")
                null
            }

        companion object {
            const val ROW = 20
            private const val RELOAD_MS = 5 * 60_000L

            /** Nothing saved to show: how long the answers get to come in together before the first rows are drawn */
            private const val FIRST_WAIT_MS = 700L
            private const val SNAPSHOT_MAX_AGE_MS = 7L * 24 * 60 * 60 * 1000
            private const val SNAPSHOT_FORMAT = 4
            private const val TOP_SONGS = 300
            private const val START = "start"
            private const val DAYLIST = "daylist"

            /** Start here has at least this many covers, and Liked songs is never further along than this */
            private const val START_LEAST = 12
            private const val LIKED_AT = 3

            /** The mix for this time of day leads Start here; the rest of these are under New music */
            private val NOT_IN_MIXES = setOf(DAYLIST, "discover-weekly", "release-radar", TRYING_KEY)

            /** Each profile's Music page in memory for this run of the app, with when it was saved */
            private val memory = java.util.concurrent.ConcurrentHashMap<String, Pair<Long, List<MusicRow>>>()
        }
    }
