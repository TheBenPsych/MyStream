package com.github.damontecres.wholphin.ui.door

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.github.damontecres.wholphin.data.ServerRepository
import com.github.damontecres.wholphin.data.model.BaseItem
import com.github.damontecres.wholphin.services.AniListLibraries
import com.github.damontecres.wholphin.services.KidsMode
import com.github.damontecres.wholphin.services.LibraryKind
import com.github.damontecres.wholphin.services.LiteMode
import com.github.damontecres.wholphin.services.LiveChanges
import com.github.damontecres.wholphin.services.NavDrawerService
import com.github.damontecres.wholphin.services.NavigationManager
import com.github.damontecres.wholphin.ui.launchIO
import com.github.damontecres.wholphin.ui.main.settings.Library
import com.github.damontecres.wholphin.ui.nav.Destination
import com.github.damontecres.wholphin.ui.theme.BenflixDoor
import com.github.damontecres.wholphin.ui.touch.isTvDevice
import com.github.damontecres.wholphin.util.launch
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.Job
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withTimeoutOrNull
import org.jellyfin.sdk.model.api.BaseItemKind
import org.jellyfin.sdk.model.api.CollectionType
import org.jellyfin.sdk.model.api.ItemSortBy
import java.util.UUID
import javax.inject.Inject

/** How a door row draws its items */
@kotlinx.serialization.Serializable
enum class DoorRowStyle {
    POSTERS,
    TOP10,

    /** Titles that aren't on the server yet (Trending, not on Glowfin): request cards */
    DISCOVER,
}

/** One row inside a door. An empty row is hidden. */
@kotlinx.serialization.Serializable
data class DoorRowData(
    val key: String,
    val title: String,
    val items: List<BaseItem>,
    val style: DoorRowStyle = DoorRowStyle.POSTERS,
    /** Shows a "See all" tile at the end that opens the whole list (phones have it beside the row's name too) */
    val seeAll: Boolean = false,
    /** [DoorRowStyle.DISCOVER] rows: the titles to ask for */
    val discover: List<com.github.damontecres.wholphin.data.model.DiscoverItem> = emptyList(),
    /** Small grey words after the row name, like "You have 112 of 250" (Famous lists) */
    val note: String? = null,
    /** [DoorRowStyle.DISCOVER] rows: titles not on Glowfin yet say "Ask for it" in the corner (Famous lists) */
    val askNote: Boolean = false,
    /** Just released: each title's release day ("2026-11-24"), keyed by its id, drawn as a date chip on its cover */
    val dates: Map<String, String> = emptyMap(),
    /** A small chip on a cover ("You asked"), keyed by its id */
    val chips: Map<String, String> = emptyMap(),
    /** Home's Coming up: the day each one comes, written over its cover, keyed by its id */
    val days: Map<String, String> = emptyMap(),
    /** Home: one short line about a title for the words at the top ("New episode · S2 E4"), keyed by its id */
    val notes: Map<String, String> = emptyMap(),
    /**
     * Several short rows side by side in one ([sideBySide]): the words over a cover, keyed by its id. They stand where
     * the row's own name would.
     */
    val heads: Map<String, String> = emptyMap(),
    /** Movie sets and This week: other words for the story and the facts at the top, keyed by the title's id */
    val stories: Map<String, String> = emptyMap(),
    val facts: Map<String, String> = emptyMap(),
    /** Movie sets: the covers that stand on the lines for each set, the biggest first */
    val standing: Map<String, List<BaseItem>> = emptyMap(),
) {
    val isEmpty: Boolean get() = items.isEmpty() && discover.isEmpty()

    /** Better rows (Ben 2026-12-26): a row shows this many covers and ends in See all when there are more */
    fun cut(most: Int = DoorDataService.ROW): DoorRowData = if (items.size > most) copy(items = items.take(most), seeAll = true) else this
}

/** A "Browse by" tile at the bottom of a door */
@kotlinx.serialization.Serializable
data class DoorBrowseTile(
    val title: String,
    val destination: Destination,
)

/** A page of Movies or Anime with rows of its own, beside For you (Ben 2026-12-28) */
enum class DoorPart(
    val door: BenflixDoor,
) {
    SETS(BenflixDoor.MOVIES),
    WEEK(BenflixDoor.ANIME),
}

/** New UI 1: which card is opened in place */
data class OpenedCard(
    val row: String,
    val id: UUID,
)

data class DoorPageState(
    val rows: List<DoorRowData> = emptyList(),
    val browse: List<DoorBrowseTile> = emptyList(),
    /** The first load finished (rows may still be empty) */
    val loaded: Boolean = false,
    /** Phones: the "Picked for you" card */
    val pick: BaseItem? = null,
    /** Every row this door can have, in page order */
    val order: List<String> = emptyList(),
    /** Rows still loading: they show as grey placeholder rows in their place, so nothing jumps (Ben) */
    val pending: Set<String> = emptySet(),
    /** Nothing came back and the server's libraries couldn't be read either: it's out of reach, not empty */
    val offline: Boolean = false,
)

/**
 * Benflix speed: what a door showed last time, saved in memory and on disk, so the door opens straight
 * away (even right after an update) while fresh rows load behind it.
 */
@kotlinx.serialization.Serializable
data class DoorSnapshot(
    val rows: List<DoorRowData>,
    val browse: List<DoorBrowseTile>,
    val order: List<String>,
    val pick: BaseItem? = null,
    val savedAt: Long = 0L,
)

/**
 * Benflix redesign: the Movies and Shows doors. Both have the same layout: a top area that describes
 * the poster you're on, a few rows, then "Browse by" tiles.
 */
@HiltViewModel
class DoorViewModel
    @Inject
    constructor(
        private val data: DoorDataService,
        private val serverRepository: ServerRepository,
        private val navDrawerService: NavDrawerService,
        private val aniListLibraries: AniListLibraries,
        private val hiddenGenresStore: com.github.damontecres.wholphin.services.HiddenGenresStore,
        private val diskCache: com.github.damontecres.wholphin.services.DiskCache,
        @param:dagger.hilt.android.qualifiers.ApplicationContext private val context: android.content.Context,
        val navigationManager: NavigationManager,
        private val detailsPrefetch: com.github.damontecres.wholphin.services.DetailsPrefetch,
        private val subDub: com.github.damontecres.wholphin.services.AnimeSubDub,
        private val dubIndex: com.github.damontecres.wholphin.services.AnimeDubIndex,
        private val arrivedRequests: com.github.damontecres.wholphin.ui.main.RequestReadyService,
        private val settingsSync: com.github.damontecres.wholphin.services.BenflixSettingsSync,
    ) : ViewModel() {
        private val _state = MutableStateFlow(DoorPageState())
        val state: StateFlow<DoorPageState> = _state

        /**
         * Speed batch 6 (F1): resting on a movie or show gets its title page's details ready, so pressing OK opens
         * the page without waiting (this head start had been unplugged in the redesign)
         */
        fun rested(item: BaseItem) = detailsPrefetch.prefetch(viewModelScope, item.id, item.type)

        /** Which poster had focus, so coming back to the door lands on it again */
        var focusedRow: String? = null
        var focusedIndex: Int = 0

        /** False until you press a button or touch the page; until then the door keeps you on the first card of the top row */
        var userMoved = false

        /**
         * New UI 1: a title is opened in place on this page. Kept here so coming back from its video finds it still
         * open: the row and card it was opened from, and whether it stands for that one episode (the holiday row).
         */
        val opened = androidx.compose.runtime.mutableStateOf<OpenedCard?>(null)

        private var door: BenflixDoor? = null

        /** Names this page's own opened title ("home", "MOVIES"...) */
        val pageKey: String get() = (door?.name ?: "home") + (part?.let { "-${it.name}" } ?: "")

        /** This model is Movie sets or This week, not the door's For you */
        private var part: DoorPart? = null

        /** Glowfin: this model is Home's rows (no door) */
        private var home = false
        private var loadJob: Job? = null
        private var loadedAt = 0L
        private var loadedFor: Pair<UUID, String>? = null

        /** The rows on screen came from last time's snapshot (fresh ones are loading behind them) */
        private var fromSnapshot = false

        /**
         * Rows that came back empty while last time's rows are on screen. A plain synchronized set:
         * ConcurrentHashMap's key set needs Android 7, and Benflix runs on 6.
         */
        private val emptied: MutableSet<String> =
            java.util.Collections
                .synchronizedSet(mutableSetOf())

        /** Whether any row came back fresh this load */
        @Volatile
        private var gotFresh = false

        /** The "Picked for you" title this load chose (shown next time if last time's is on screen now) */
        @Volatile
        private var nextPick: BaseItem? = null

        /** Fresh copies of the shuffled rows, held back while last time's are on screen */
        private val freshShuffled = java.util.concurrent.ConcurrentHashMap<String, DoorRowData>()

        /** Glowfin (S1): this page is on screen now (set by the page as it starts and stops) */
        private var onScreen = false

        /** Glowfin (S1): something changed on Jellyfin while this page wasn't on screen */
        private var changedWhileAway = false

        init {
            // Glowfin (S1): watched marks, favourites and arrivals from any device update the rows on screen
            viewModelScope.launch {
                LiveChanges.changes.collect { change ->
                    if (loadedFor == null) return@collect
                    // Performance check 2026-12-12 (Z1): this used to load every row again on any change at all.
                    if (change.library) {
                        libraryChanged()
                    } else if (onScreen) {
                        // A watched mark or a finished episode: only Keep watching and Up next can change
                        refreshWatching()
                    } else {
                        watchingChangedWhileAway = true
                    }
                }
            }
        }

        /** Glowfin (S1): the page says when it comes on screen and goes away */
        fun onScreen(shown: Boolean) {
            onScreen = shown
            if (!shown) return
            if (changedWhileAway) {
                loadAgain()
            } else if (watchingChangedWhileAway) {
                refreshWatching()
            }
        }

        /** Z1: a watched mark changed while this page wasn't on screen (only Keep watching and Up next need a look) */
        private var watchingChangedWhileAway = false
        private var watchingJob: Job? = null
        private var libraryJob: Job? = null
        private var lastLibraryLoad = 0L

        /**
         * Z1: titles arrived, left or were updated on Tower. A scan or a batch of downloads sends these for many
         * minutes, and each one used to reload every row (every 3 to 15 seconds for as long as the scan ran). Now
         * the page reloads at once for the first, then at most once every [LiveChanges.LIBRARY_GAP_MS].
         */
        private fun libraryChanged() {
            if (!onScreen) {
                changedWhileAway = true
                return
            }
            val wait = LiveChanges.LIBRARY_GAP_MS - (System.currentTimeMillis() - lastLibraryLoad)
            if (wait <= 0) {
                lastLibraryLoad = System.currentTimeMillis()
                loadAgain()
            } else if (libraryJob?.isActive != true) {
                libraryJob =
                    viewModelScope.launch {
                        delay(wait)
                        lastLibraryLoad = System.currentTimeMillis()
                        if (onScreen) loadAgain() else changedWhileAway = true
                    }
            }
        }

        /**
         * Z1: loads only Keep watching and Up next again, the two rows a watched mark or a finished episode can
         * change. The other rows stay exactly as they are (they refresh the usual way, next time the page does).
         */
        private fun refreshWatching() {
            val userId = serverRepository.currentUser?.id ?: return
            watchingChangedWhileAway = false
            // Kids has neither row
            if (KidsMode.isActive) return
            // A full load is on its way (or the page has nothing yet): it brings these rows itself
            if (loadJob?.isActive == true || _state.value.rows.isEmpty()) return
            if (part != null) {
                // (a movie you finished changes which one of its set is next)
                loadAgain()
                return
            }
            val door = door
            watchingJob?.cancel()
            watchingJob =
                viewModelScope.launchIO {
                    val order = _state.value.order
                    val libs = libraries()
                    when (door) {
                        null -> {
                            if (!home) return@launchIO
                            tonightRows(order, userId, allIds(libs), data.disliked(userId))
                        }

                        BenflixDoor.MOVIES -> {
                            val skip = data.idsIn(userId, libs.ofKind(LibraryKind.ANIME_MOVIES), BaseItemKind.MOVIE)
                            putOrRemove(order, DoorRowData(KEEP, "Keep watching", data.resumeMovies(userId).filter { it.id !in skip }))
                        }

                        BenflixDoor.SHOWS -> {
                            val skip = data.idsIn(userId, libs.ofKind(LibraryKind.ANIME_SHOWS), BaseItemKind.SERIES)

                            fun notAnime(list: List<BaseItem>) = list.filter { (it.data.seriesId ?: it.id) !in skip }
                            val keep = notAnime(data.continueEpisodes(userId))
                            putOrRemove(order, DoorRowData(KEEP, "Keep watching", keep))
                            nextRows(order, keep, notAnime(data.nextUpInOrder(userId)))
                        }

                        BenflixDoor.ANIME -> {
                            val series = data.idsIn(userId, libs.ofKind(LibraryKind.ANIME_SHOWS), BaseItemKind.SERIES)
                            val films = data.idsIn(userId, libs.ofKind(LibraryKind.ANIME_MOVIES), BaseItemKind.MOVIE)
                            val keep = data.watching(userId).filter { it.titleId in films || it.titleId in series }
                            putOrRemove(order, DoorRowData(KEEP, "Keep watching", keep))
                        }

                        else -> {
                            Unit
                        }
                    }
                }
        }

        /** Loads the rows again behind what's on screen (nothing jumps; new rows replace old ones as they come) */
        private fun loadAgain() {
            if (loadJob?.isActive == true) {
                changedWhileAway = true
                return
            }
            changedWhileAway = false
            loadedAt = 0L
            if (home) start(null) else door?.let { start(it) }
        }

        /** Who is watching (Home > Choose your rows keeps each person's own rows) */
        val userId: UUID? get() = serverRepository.currentUser?.id

        /** Glowfin: starts (or refreshes) Home's rows: the same top area and rows as the doors */
        fun startHome() {
            home = true
            start(null)
        }

        /** Starts (or refreshes) Movie sets or This week */
        fun startPart(part: DoorPart) {
            this.part = part
            start(part.door)
        }

        /** Starts (or refreshes) the door. Coming back within a short while keeps the rows as they are. */
        fun start(door: BenflixDoor?) {
            val userId = serverRepository.currentUser?.id ?: return
            if (door == null && !home) return
            // Each profile (and Kids) keeps its own rows; picking rows in Settings loads again
            val key = userId to "${KidsMode.level}-${PageRows.changes.intValue}"
            // Y1: while Jellyfin's live link is up, this page hears of every change itself (see init), so coming
            // back after more than a minute no longer loads every row again for nothing
            val fresh = LiveChanges.quiet(loadedAt, REFRESH_MS)
            if (this.door == door && loadedFor == key && (fresh || loadJob?.isActive == true)) return
            // The first start keeps a spot recalled from DoorMemory; another profile starts at the top
            if (loadedFor != null && loadedFor != key) {
                _state.value = DoorPageState()
                opened.value = null
                lastSoon = emptyList()
                focusedRow = null
                focusedIndex = 0
                userMoved = false
            }
            this.door = door
            loadedFor = key
            rowsChosen = PageRows.changes.intValue
            val snapKey = snapshotKey(door, userId)
            // Benflix speed: every trip through a door used to start from nothing and wait for ~10 server
            // answers while the door colour held the screen. Last time's rows now show at once instead.
            if (_state.value.rows.isEmpty()) {
                val saved = memory[snapKey]
                val sameRows = memoryRows[snapKey] == PageRows.changes.intValue
                if (saved != null && sameRows && LiveChanges.quiet(saved.savedAt, REFRESH_MS, heardNothing = true)) {
                    // Just looked at (Home and back): nothing to ask the server again
                    show(saved)
                    loadedAt = saved.savedAt
                    return
                }
            }
            loadJob?.cancel()
            loadJob =
                viewModelScope.launchIO {
                    val loadStartedAt = System.currentTimeMillis()
                    if (_state.value.rows.isEmpty()) {
                        val saved =
                            memory[snapKey]
                                ?: diskCache.read(snapKey, DoorSnapshot.serializer(), SNAPSHOT_MAX_AGE_MS)
                        if (saved != null && saved.rows.isNotEmpty()) show(saved)
                    }
                    // Sub and dub (Ben 2026-12-18, D2): the DUB / SUB tags on anime covers come from Tower's one list
                    viewModelScope.launchIO { ensureSubDub() }
                    when {
                        part == DoorPart.SETS -> loadSets(userId)
                        part == DoorPart.WEEK -> loadWeek(userId)
                        door == BenflixDoor.MOVIES -> loadMovies(userId)
                        door == BenflixDoor.SHOWS -> loadShows(userId)
                        door == BenflixDoor.ANIME -> loadAnime(userId)
                        door == null -> loadHome(userId)
                        else -> Unit
                    }
                    if (fromSnapshot) {
                        if (gotFresh) {
                            _state.update { st -> st.copy(rows = st.rows.filter { it.key !in emptied }) }
                        } else {
                            // Nothing came back: keep last time's rows on screen, and try again next time
                            fromSnapshot = false
                            _state.update { it.copy(loaded = true, pending = emptySet()) }
                            return@launchIO
                        }
                    }
                    // Nothing at all and no libraries means the server couldn't be reached: say so, and try again next time.
                    // The same when nothing came back and a row failed along the way (seen on the robot's TV pictures,
                    // 2026-12-15: an empty Shows page beside a show in Keep watching): that isn't an empty library.
                    val offline =
                        _state.value.rows.isEmpty() &&
                            (libraries().isEmpty() || data.lastRowFailureAt >= loadStartedAt)
                    loadedAt = if (offline) 0L else System.currentTimeMillis()
                    _state.update { it.copy(loaded = true, offline = offline, pending = emptySet()) }
                    if (offline) {
                        tryAgainSoon()
                    } else {
                        triesAlone = 0
                        save(snapKey)
                    }
                    fromSnapshot = false
                    freshShuffled.clear()
                }
        }

        private fun show(saved: DoorSnapshot) {
            fromSnapshot = true
            freshShuffled.clear()
            emptied.clear()
            gotFresh = false
            _state.value =
                DoorPageState(
                    // (kept from this evening, opened again tonight: the short movies go first now)
                    rows =
                        saved.rows.map { row ->
                            if (row.key != BECAUSE || home) {
                                row
                            } else {
                                row.copy(
                                    items =
                                        TopLine.shortFirst(row.items, hourNow()),
                                )
                            }
                        },
                    browse = saved.browse,
                    loaded = true,
                    pick = saved.pick,
                    order = saved.order,
                )
        }

        /** The choice of rows ([PageRows.changes]) this page was loaded with */
        @Volatile
        private var rowsChosen = 0

        private fun save(snapKey: String) {
            val st = _state.value
            if (st.rows.isEmpty()) return
            val snap =
                DoorSnapshot(
                    rows =
                        st.rows.map { shown ->
                            val r = freshShuffled[shown.key] ?: shown
                            r.copy(items = r.items.take(DoorDataService.ROW))
                        },
                    browse = st.browse,
                    order = st.order,
                    // The phone's "Picked for you" card changes from one visit to the next
                    pick = nextPick ?: st.pick,
                    savedAt = System.currentTimeMillis(),
                )
            memory[snapKey] = snap
            memoryRows[snapKey] = rowsChosen
            diskCache.write(snapKey, DoorSnapshot.serializer(), snap)
        }

        private fun snapshotKey(
            door: BenflixDoor?,
            userId: UUID,
        ) = "door-${door?.name ?: "HOME"}${part?.let { "-$it" }.orEmpty()}-$userId-${KidsMode.level}-all-$SNAPSHOT_FORMAT"

        private var retryJob: Job? = null

        /** How many times in a row this page looked again by itself */
        private var triesAlone = 0

        /**
         * Full check (2026-12-21): the test robot's TV sat on "Tower is restarting or offline" for minutes after the
         * server was back, because only the button loaded the page again. Now the page looks again by itself. Coming
         * back to a page that isn't on screen loads it anyway (see [start]).
         */
        private fun tryAgainSoon() {
            val wait = RETRY_WAITS_MS[triesAlone.coerceAtMost(RETRY_WAITS_MS.lastIndex)]
            triesAlone++
            retryJob?.cancel()
            retryJob =
                viewModelScope.launch {
                    delay(wait)
                    if (onScreen && _state.value.offline && loadJob?.isActive != true) loadAgain()
                }
        }

        /** "Try again" on the can't-reach-the-server note */
        fun retry() {
            val door = door
            if (door == null && !home) return
            loadedAt = 0L
            retryJob?.cancel()
            triesAlone = 0
            loadJob?.cancel()
            loadedFor = null
            _state.update { it.copy(loaded = false, offline = false) }
            start(door)
        }

        private suspend fun libraries(): List<Library> =
            navDrawerService.state.value.allLibraries
                .takeIf { it.isNotEmpty() }
                ?: withTimeoutOrNull(LIBRARY_WAIT_MS) { navDrawerService.state.first { it.allLibraries.isNotEmpty() }.allLibraries }
                // The menu hasn't filled in yet (slow or just-started server): ask the server itself rather than
                // showing "Nothing in Movies yet" over a full library
                ?: serverRepository.currentUser?.id?.let { userId ->
                    runCatching { navDrawerService.getAllUserLibraries(userId, tvAccess = false) }.getOrNull()
                }
                ?: emptyList()

        private fun List<Library>.ofKind(vararg kinds: LibraryKind) =
            filter { LibraryKind.from(it.name, it.collectionType) in kinds }.map { it.itemId }

        /**
         * Design check (Ben 2026-11-24): the Shows page uses every TV library that isn't anime, the same way the
         * browser does, so the app never says "Nothing in Shows yet" while the browser shows a show
         */
        private fun List<Library>.showLibraries() =
            filter {
                it.collectionType == CollectionType.TVSHOWS &&
                    LibraryKind.from(it.name, it.collectionType) != LibraryKind.ANIME_SHOWS
            }.map { it.itemId }

        /** Puts a finished row in place, keeping the page's row order */
        private fun put(
            order: List<String>,
            row: DoorRowData,
        ) {
            // Rows picked at random stay as they were on screen, so posters don't swap under you as it refreshes
            if (fromSnapshot && row.key in SHUFFLED && _state.value.rows.any { it.key == row.key }) {
                // ...and the fresh pick is what next time's snapshot shows
                freshShuffled[row.key] = row.copy(items = row.items.distinctBy { it.id })
                gotFresh = true
                _state.update { st -> st.copy(pending = st.pending - row.key) }
                return
            }
            val clean = row.copy(items = row.items.distinctBy { it.id })
            gotFresh = true
            _state.update { st ->
                // Speed (Ben 2026-12-26): the same row again keeps the one on screen, so nothing is drawn anew for it
                val same = st.rows.firstOrNull { it.key == row.key && it == clean }
                val rows = (st.rows.filter { it.key != row.key } + (same ?: clean)).sortedBy { order.indexOf(it.key) }
                st.copy(rows = rows, pending = st.pending - row.key)
            }
        }

        private fun remove(key: String) {
            if (fromSnapshot) {
                // Over last time's rows, an empty answer might just mean the server is out of reach: only
                // take the row away at the end, once another row has really come back fresh
                emptied += key
                _state.update { st -> st.copy(pending = st.pending - key) }
                return
            }
            _state.update { st -> st.copy(rows = st.rows.filter { it.key != key }, pending = st.pending - key) }
        }

        /** Marks every row as loading, so the page draws grey placeholder rows until each one arrives */
        private fun startRows(order: List<String>) =
            _state.update {
                // Rows switched off in Settings (or gone from the page) leave straight away
                val kept = it.rows.filter { r -> r.key in order }
                // Over last time's rows, nothing turns grey: each row just swaps to its fresh copy when it's in
                if (fromSnapshot) it.copy(rows = kept, order = order) else it.copy(rows = kept, order = order, pending = order.toSet())
            }

        private fun putOrRemove(
            order: List<String>,
            row: DoorRowData,
        ) = if (row.isEmpty || row.key !in order) remove(row.key) else put(order, row)

        /**
         * The rows this person switched on for [page] (Home > Choose your rows), after the ones that always stay. In
         * exactly their order (better rows, Ben 2026-12-26: Top 10 and Just released no longer jump to the top).
         */
        private fun picked(
            userId: UUID,
            page: PageRows.Page,
            fixed: List<String>,
        ): List<String> = fixed + PageRows.shown(context, userId, page).filter { it !in fixed }

        /** Rows chosen on another TV, phone or browser since this one last looked */
        suspend fun freshRowChoices() = settingsSync.readRows()

        /**
         * Glowfin Movies, For you (ui-7): Continue watching, Top 10 this week, Because you watched, Recently added,
         * Top rated you haven't seen, Stand-up, Trending not on Glowfin. No anime: that has its own page now.
         */
        private suspend fun loadMovies(userId: UUID) {
            val libs = libraries()
            val main = libs.ofKind(LibraryKind.MOVIES)
            val anime = libs.ofKind(LibraryKind.ANIME_MOVIES)
            val standUp = libs.ofKind(LibraryKind.STANDUP)
            val easy = KidsMode.isActive
            warmAnimeScores(libs, userId)
            val holiday = Holiday.forDate(java.time.LocalDate.now())
            val order =
                (
                    if (easy) {
                        listOf(HOLIDAY, WATCH_AGAIN) + KidsRows.NAMES.keys + NEW
                    } else {
                        picked(userId, PageRows.Page.MOVIES, listOf(KEEP))
                    }
                ).withHoliday(holiday)
            startRows(order)
            var newPick: BaseItem? = null
            var becausePick: BaseItem? = null
            coroutineScope {
                val disliked = async { data.disliked(userId) }
                val animeIds = async { data.idsIn(userId, anime, BaseItemKind.MOVIE) }
                if (easy) {
                    launch { kidsRows(order, userId, BaseItemKind.MOVIE, animeIds.await(), disliked.await()) }
                } else {
                    launch {
                        val skip = animeIds.await()
                        putOrRemove(order, DoorRowData(KEEP, "Keep watching", data.resumeMovies(userId).filter { it.id !in skip }))
                    }
                }
                launch {
                    val skip = animeIds.await()
                    holidayRow(order, userId, holiday, disliked.await()) { it.id !in skip }
                }
                launch {
                    val dislikes = disliked.await()
                    val items = data.newest(userId, main + standUp, BaseItemKind.MOVIE).filter { it.id !in dislikes }
                    putOrRemove(order, DoorRowData(NEW, "Recently added", items, seeAll = true).cut())
                    newPick = pickFrom(items)
                }
                if (!easy) {
                    launch {
                        val dislikes = disliked.await()
                        val items = data.top10(userId, BaseItemKind.MOVIE, animeIds.await(), anime = false, exclude = dislikes)
                        putOrRemove(order, DoorRowData(TOP_10, "Top 10 movies this week", items, style = DoorRowStyle.TOP10))
                    }
                    launch {
                        val skip = animeIds.await()
                        justReleasedRow(order, userId, main + standUp, emptyList(), disliked.await()) { it.id !in skip }
                    }
                    launch {
                        val dislikes = disliked.await()
                        val skip = animeIds.await()
                        val row = forTonight(userId, BaseItemKind.MOVIE, "Good for tonight", main, dislikes) { it !in skip }
                        putOrRemove(order, row)
                        becausePick = pickFrom(row.items)
                    }
                    launch {
                        val dislikes = disliked.await()
                        val items = data.topRatedUnseen(userId, main, BaseItemKind.MOVIE, dislikes)
                        putOrRemove(order, DoorRowData(TOP_RATED, "Top rated you haven't seen", items).cut())
                    }
                    launch {
                        val items = data.fromLibrary(userId, standUp, BaseItemKind.MOVIE)
                        putOrRemove(order, DoorRowData(STAND_UP, "Stand-up", items, seeAll = true).cut())
                    }
                    launch {
                        val missing = data.trendingMissing(com.github.damontecres.wholphin.data.model.SeerrItemType.MOVIE)
                        putOrRemove(
                            order,
                            DoorRowData(
                                TRENDING_MISSING,
                                "Trending, not on Glowfin",
                                emptyList(),
                                DoorRowStyle.DISCOVER,
                                discover = missing,
                                seeAll = missing.isNotEmpty(),
                            ),
                        )
                    }
                }
            }
            nextPick = becausePick ?: newPick
            _state.update { st -> st.copy(pick = st.pick ?: nextPick) }
        }

        /**
         * Glowfin Shows, For you (ui-7): Keep watching, New episodes for you, Up next,
         * Because you watched, Recently added, Top rated you haven't seen, Trending not on Glowfin. No anime.
         */
        private suspend fun loadShows(userId: UUID) {
            val libs = libraries()
            val main = libs.showLibraries()
            val anime = libs.ofKind(LibraryKind.ANIME_SHOWS)
            val easy = KidsMode.isActive
            warmAnimeScores(libs, userId)
            val order =
                if (easy) {
                    listOf(WATCH_AGAIN) + (KidsRows.NAMES.keys - KidsRows.SETS) + NEW
                } else {
                    picked(userId, PageRows.Page.SHOWS, listOf(KEEP, NEW_EPISODES, NEXT_UP))
                }
            startRows(order)
            var newPick: BaseItem? = null
            var becausePick: BaseItem? = null
            coroutineScope {
                val disliked = async { data.disliked(userId) }
                val animeIds = async { data.idsIn(userId, anime, BaseItemKind.SERIES) }

                suspend fun notAnime(list: List<BaseItem>): List<BaseItem> {
                    val skip = animeIds.await()
                    return list.filter { (it.data.seriesId ?: it.id) !in skip }
                }
                if (easy) launch { kidsRows(order, userId, BaseItemKind.SERIES, animeIds.await(), disliked.await()) }
                if (!easy) {
                    val keep = async { notAnime(data.continueEpisodes(userId)) }
                    launch { putOrRemove(order, DoorRowData(KEEP, "Keep watching", keep.await())) }
                    launch {
                        val next = notAnime(data.nextUpInOrder(userId))
                        nextRows(order, keep.await(), next)
                    }
                    launch {
                        val dislikes = disliked.await()
                        val items = data.top10(userId, BaseItemKind.SERIES, animeIds.await(), anime = false, exclude = dislikes)
                        putOrRemove(order, DoorRowData(TOP_10, "Top 10 shows this week", items, style = DoorRowStyle.TOP10))
                    }
                    launch {
                        val skip = animeIds.await()
                        justReleasedRow(order, userId, emptyList(), main, disliked.await()) { it.id !in skip }
                    }
                }
                launch {
                    val dislikes = disliked.await()
                    val items = data.newest(userId, main, BaseItemKind.SERIES).filter { it.id !in dislikes }
                    putOrRemove(order, DoorRowData(NEW, "Recently added", items, seeAll = true).cut())
                    newPick = pickFrom(items)
                }
                if (!easy) {
                    launch {
                        val dislikes = disliked.await()
                        val skip = animeIds.await()
                        val row = forTonight(userId, BaseItemKind.SERIES, "Start something new", main, dislikes) { it !in skip }
                        putOrRemove(order, row)
                        becausePick = pickFrom(row.items)
                    }
                    launch {
                        val dislikes = disliked.await()
                        val items = data.topRatedUnseen(userId, main, BaseItemKind.SERIES, dislikes)
                        putOrRemove(order, DoorRowData(TOP_RATED, "Top rated you haven't seen", items).cut())
                    }
                    launch {
                        val missing = data.trendingMissing(com.github.damontecres.wholphin.data.model.SeerrItemType.TV)
                        putOrRemove(
                            order,
                            DoorRowData(
                                TRENDING_MISSING,
                                "Trending, not on Glowfin",
                                emptyList(),
                                DoorRowStyle.DISCOVER,
                                discover = missing,
                                seeAll = missing.isNotEmpty(),
                            ),
                        )
                    }
                }
            }
            nextPick = becausePick ?: newPick
            _state.update { st -> st.copy(pick = st.pick ?: nextPick) }
        }

        /** Shows: New episodes for you ([Tonight.newEpisodes]) and Up next with the rest, so no episode stands in both */
        private fun nextRows(
            order: List<String>,
            keep: List<BaseItem>,
            next: List<BaseItem>,
        ) {
            val watching = keep.mapTo(HashSet()) { it.titleId }
            val fresh = Tonight.newEpisodes(next.filter { it.titleId !in watching }, java.time.LocalDate.now())
            val freshIds = fresh.items.mapTo(HashSet()) { it.id }
            putOrRemove(order, fresh)
            putOrRemove(order, DoorRowData(NEXT_UP, "Up next", next.filter { it.id !in freshIds }))
        }

        /** Kids (Ben 2026-12-26): Watch it again, the Top rows and one row for each age ([KidsRows]). [type] null = Home */
        private suspend fun kidsRows(
            order: List<String>,
            userId: UUID,
            type: BaseItemKind?,
            anime: Set<UUID>,
            dislikes: Set<UUID>,
        ) = coroutineScope {
            launch {
                val again = data.kidsWatchAgain(userId, type, anime, dislikes)
                putOrRemove(order, DoorRowData(WATCH_AGAIN, "Watch it again", again).cut())
            }
            val rows = data.kidsRows(userId, type, anime, dislikes).associateBy { it.key }
            KidsRows.NAMES.keys.filter { it in order }.forEach { key ->
                rows[key]?.let { putOrRemove(order, it) } ?: remove(key)
            }
        }

        /**
         * Ben 2026-11-24: anime showed only IMDb after the app was opened, until the Anime tab had been visited,
         * because only that tab matched the anime to AniList. Every main page does it now (saved scores first).
         */
        private fun warmAnimeScores(
            libs: List<Library>,
            userId: UUID,
        ) = aniListLibraries.warm(libs.ofKind(LibraryKind.ANIME_SHOWS) + libs.ofKind(LibraryKind.ANIME_MOVIES), userId)

        /**
         * Sub and dub (Ben 2026-12-18): Tower's list of which anime have English voices and which are Japanese with
         * subtitles. Backup (fallbacks rule): when Tower has no list yet, this device works it out from each show's
         * first episode, as it used to.
         */
        suspend fun ensureSubDub() {
            subDub.ensure()
            if (com.github.damontecres.wholphin.services.AnimeSubDub.items
                    .isNotEmpty()
            ) {
                return
            }
            val userId = serverRepository.currentUser?.id ?: return
            try {
                val libs = libraries()
                libs.ofKind(LibraryKind.ANIME_SHOWS).forEach { subDub.fillFrom(dubIndex.index(it, userId, shows = true)) }
                libs.ofKind(LibraryKind.ANIME_MOVIES).forEach { subDub.fillFrom(dubIndex.index(it, userId, shows = false)) }
            } catch (ex: kotlinx.coroutines.CancellationException) {
                throw ex
            } catch (ex: Exception) {
                timber.log.Timber.w(ex, "Could not work out sub and dub on this device")
            }
        }

        /** D3: every dubbed anime show and movie, the ones you haven't finished first, in a new order each day */
        private suspend fun dubbedAnime(
            userId: UUID,
            limit: Int,
        ): List<BaseItem> {
            ensureSubDub()
            val day =
                java.time.LocalDate
                    .now()
                    .toEpochDay()
            if (limit < FULL) {
                // Speed check 2026-12-23: the row shows 20, so ask for a handful of the dubbed ones (Tower's list says
                // which they are) and not for every anime title there is
                val dubbed =
                    com.github.damontecres.wholphin.services.AnimeSubDub
                        .dubbedIds()
                val some = data.byIds(userId, dubbed.shuffled(java.util.Random(day)).take(limit * 2))
                if (some.size >= limit) return some.sortedBy { it.data.userData?.played == true }.take(limit)
                // Too few came back (hidden from this person, or gone): look through the libraries as before
            }
            val libs = libraries()
            val all =
                data.fromLibrary(
                    userId,
                    libs.ofKind(LibraryKind.ANIME_SHOWS),
                    BaseItemKind.SERIES,
                    sortBy = ItemSortBy.SORT_NAME,
                    limit = FULL,
                ) +
                    data.fromLibrary(
                        userId,
                        libs.ofKind(LibraryKind.ANIME_MOVIES),
                        BaseItemKind.MOVIE,
                        sortBy = ItemSortBy.SORT_NAME,
                        limit = FULL,
                    )
            return all
                .filter {
                    com.github.damontecres.wholphin.services.AnimeSubDub
                        .infoFor(it.id)
                        ?.dub == true
                }.distinctBy { it.id }
                .shuffled(java.util.Random(day))
                .sortedBy { it.data.userData?.played == true }
                .take(limit)
        }

        /**
         * Glowfin Anime, For you (ui-7, Ben's pick A): Continue watching, Airing this season, Top 10 anime,
         * Because you watched, Hidden gem anime, Anime movies, Recently added, Trending not on Glowfin. Anime shows and movies together.
         */
        private suspend fun loadAnime(userId: UUID) {
            val libs = libraries()
            val shows = libs.ofKind(LibraryKind.ANIME_SHOWS)
            val movies = libs.ofKind(LibraryKind.ANIME_MOVIES)
            val order = picked(userId, PageRows.Page.ANIME, listOf(KEEP))
            startRows(order)
            aniListLibraries.warm(shows + movies, userId)
            var newPick: BaseItem? = null
            var becausePick: BaseItem? = null
            coroutineScope {
                val disliked = async { data.disliked(userId) }
                val showIds = async { data.idsIn(userId, shows, BaseItemKind.SERIES) }
                val movieIds = async { data.idsIn(userId, movies, BaseItemKind.MOVIE) }
                launch {
                    val series = showIds.await()
                    val films = movieIds.await()
                    val items = data.watching(userId).filter { it.titleId in films || it.titleId in series }
                    putOrRemove(order, DoorRowData(KEEP, "Keep watching", items))
                }
                launch {
                    val dislikes = disliked.await()
                    val items = data.animeTop10(userId, shows + movies, showIds.await(), exclude = dislikes)
                    putOrRemove(order, DoorRowData(TOP_10_ANIME, "Top 10 anime this week", items, style = DoorRowStyle.TOP10))
                }
                launch { justReleasedRow(order, userId, movies, shows, disliked.await()) }
                launch {
                    val dislikes = disliked.await()
                    val series = showIds.await()
                    val row = forTonight(userId, BaseItemKind.SERIES, "Start something new", shows, dislikes) { it in series }
                    putOrRemove(order, row)
                    becausePick = pickFrom(row.items)
                }
                launch {
                    val dislikes = disliked.await()
                    val items = data.hiddenGems(userId, shows, BaseItemKind.SERIES).filter { it.id !in dislikes }
                    putOrRemove(order, DoorRowData(GEMS, "Hidden gem anime", items).cut())
                }
                launch {
                    val dislikes = disliked.await()
                    val items = data.newest(userId, movies, BaseItemKind.MOVIE).filter { it.id !in dislikes }
                    putOrRemove(order, DoorRowData(ANIME_MOVIES, "Anime movies", items, seeAll = true).cut())
                }
                launch {
                    // D3 (Ben 2026-12-18): dubbed shows and movies mixed, ones you haven't finished first
                    val dislikes = disliked.await()
                    val items = dubbedAnime(userId, DoorDataService.ROW + 10).filter { it.id !in dislikes }.take(DoorDataService.ROW)
                    putOrRemove(order, DoorRowData(DUBBED, "Dubbed anime", items, seeAll = true))
                }
                launch {
                    val dislikes = disliked.await()
                    val items =
                        (data.newest(userId, shows, BaseItemKind.SERIES) + data.newest(userId, movies, BaseItemKind.MOVIE))
                            .filter { it.id !in dislikes }
                            .sortedByDescending { it.data.dateCreated }
                    putOrRemove(order, DoorRowData(NEW, "Recently added", items).cut())
                    newPick = pickFrom(items)
                }
                if (!KidsMode.isActive) {
                    launch {
                        val missing = data.trendingAnimeMissing()
                        putOrRemove(
                            order,
                            DoorRowData(
                                TRENDING_MISSING,
                                "Trending, not on Glowfin",
                                emptyList(),
                                DoorRowStyle.DISCOVER,
                                discover = missing,
                                seeAll = missing.isNotEmpty(),
                            ),
                        )
                    }
                }
            }
            nextPick = becausePick ?: newPick
            _state.update { st -> st.copy(pick = st.pick ?: nextPick) }
        }

        /**
         * Glowfin Home: tonight's rows first ([Tonight]), then the holiday row and the rows this person switched on
         * at Home > Choose your rows, in their order.
         */
        private suspend fun loadHome(userId: UUID) {
            val libs = libraries()
            if (KidsMode.isActive) {
                loadKidsHome(userId, libs)
                return
            }
            aniListLibraries.warm(libs.ofKind(LibraryKind.ANIME_SHOWS) + libs.ofKind(LibraryKind.ANIME_MOVIES), userId)
            val holiday = Holiday.forDate(java.time.LocalDate.now())
            val order = PageRows.shown(context, userId, PageRows.Page.HOME).withHoliday(holiday)
            startRows(order)
            coroutineScope {
                val disliked = async { data.disliked(userId) }
                // Keep watching, New episodes, Arrived today and Coming up are sorted together, so no title shows twice
                if (order.any { it in TONIGHT }) launch { tonightRows(order, userId, allIds(libs), disliked.await()) }
                // Last time's rows are on screen already: let the page draw and the remote land on it before the rest
                // of the rows are asked for again, instead of doing it all in the same busy seconds
                if (fromSnapshot) delay(if (LiteMode.isShortOfMemory(context)) SETTLE_FIRST_SHORT_MS else SETTLE_FIRST_MS)
                // On a weak TV the rows further down load two at a time, so the first ones aren't held up by them
                val turns = Semaphore(if (LiteMode.isShortOfMemory(context)) ROWS_AT_ONCE_SHORT else ROWS_AT_ONCE)
                (order - TONIGHT).forEach { key ->
                    launch { turns.withPermit { homeRow(key, order, userId, libs, holiday, disliked.await()) } }
                }
            }
            _state.update { st -> st.copy(pick = st.pick ?: nextPick) }
        }

        /**
         * The Kids Home (Ben 2026-12-26): Picked for you (the titles Ben put there), then the Kids rows. The page
         * itself is everyone's Home, so the top tells about the cover you're on here too. No Keep watching or Up next
         * anywhere on Kids: it's one profile every kid shares, so each TV showed what the others had started.
         */
        private suspend fun loadKidsHome(
            userId: UUID,
            libs: List<Library>,
        ) {
            val order = listOf(KIDS_PICKS, WATCH_AGAIN) + KidsRows.NAMES.keys
            startRows(order)
            coroutineScope {
                launch { putOrRemove(order, DoorRowData(KIDS_PICKS, "Picked for you", data.kidsPicks(userId))) }
                launch {
                    val shows = async { data.idsIn(userId, libs.ofKind(LibraryKind.ANIME_SHOWS), BaseItemKind.SERIES) }
                    val movies = async { data.idsIn(userId, libs.ofKind(LibraryKind.ANIME_MOVIES), BaseItemKind.MOVIE) }
                    kidsRows(order, userId, null, shows.await() + movies.await(), data.disliked(userId))
                }
            }
        }

        /** Loads one of Home's rows and puts it in its place */
        private suspend fun homeRow(
            key: String,
            order: List<String>,
            userId: UUID,
            libs: List<Library>,
            holiday: Holiday?,
            dislikes: Set<UUID>,
        ) {
            val animeShows = libs.ofKind(LibraryKind.ANIME_SHOWS)
            when (key) {
                HOLIDAY -> {
                    holidayRow(order, userId, holiday, dislikes) { true }
                }

                MY_LIST -> {
                    val items =
                        (data.myList(userId, BaseItemKind.MOVIE) + data.myList(userId, BaseItemKind.SERIES))
                            .sortedByDescending { it.data.dateCreated }
                    putOrRemove(order, DoorRowData(MY_LIST, "My List", items).cut())
                }

                TOP_10 -> {
                    val animeIds =
                        data.idsIn(userId, libs.ofKind(LibraryKind.ANIME_MOVIES), BaseItemKind.MOVIE) +
                            data.idsIn(userId, animeShows, BaseItemKind.SERIES)
                    val movies = data.top10(userId, BaseItemKind.MOVIE, animeIds, anime = false, exclude = dislikes)
                    val shows = data.top10(userId, BaseItemKind.SERIES, animeIds, anime = false, exclude = dislikes)
                    // Movies and shows take turns, so both are in the ten
                    val items =
                        (0 until maxOf(movies.size, shows.size))
                            .flatMap { listOfNotNull(movies.getOrNull(it), shows.getOrNull(it)) }
                            .filter { it.id !in dislikes }
                            .take(DoorDataService.TOP)
                    putOrRemove(order, DoorRowData(TOP_10, "Top 10 this week", items, style = DoorRowStyle.TOP10))
                }

                BECAUSE -> {
                    val picks = data.picked(userId, dislikes)
                    putOrRemove(
                        order,
                        DoorRowData(
                            BECAUSE,
                            "Picked for tonight",
                            picks.map { it.item },
                            notes = picks.associate { it.item.id.toString() to it.why },
                        ).cut(),
                    )
                }

                NEW -> {
                    putOrRemove(order, DoorRowData(NEW, "Recently added", newest(userId, allIds(libs), dislikes)).cut())
                }

                JUST_RELEASED -> {
                    justReleasedRow(order, userId, allIds(libs), allIds(libs), dislikes)
                }

                TRENDING_MISSING -> {
                    val missing = data.trendingMissing(null)
                    putOrRemove(
                        order,
                        DoorRowData(
                            TRENDING_MISSING,
                            "Trending, not on Glowfin",
                            emptyList(),
                            DoorRowStyle.DISCOVER,
                            discover = missing,
                            seeAll = missing.isNotEmpty() && !KidsMode.isActive,
                        ),
                    )
                }

                AIRING -> {
                    val found = data.airing(userId, animeShows).filter { it.show.id !in dislikes }
                    putOrRemove(order, airingRow("Anime airing this season", found))
                }

                WATCH_AGAIN -> {
                    val items = data.watchAgain(userId).filter { it.id !in dislikes }
                    putOrRemove(order, DoorRowData(WATCH_AGAIN, "Watch it again", items).cut())
                }
            }
        }

        /** The newest movies and shows on Glowfin together, newest first */
        private suspend fun newest(
            userId: UUID,
            libs: List<UUID>,
            dislikes: Set<UUID>,
        ): List<BaseItem> =
            (data.newest(userId, libs, BaseItemKind.MOVIE) + data.newest(userId, libs, BaseItemKind.SERIES))
                .filter { it.id !in dislikes }
                .sortedByDescending { it.data.dateCreated }

        /**
         * Good for tonight on Movies, and Start something new on Shows and Anime (Ben 2026-12-28): what comes closest to
         * the last ones you watched and to one you love. Someone new, who hasn't watched much, gets the best rated ones.
         */
        private suspend fun forTonight(
            userId: UUID,
            type: BaseItemKind,
            title: String,
            parents: List<UUID>,
            dislikes: Set<UUID>,
            within: (UUID) -> Boolean,
        ) = DoorRowData(BECAUSE, title, picksFor(userId, type, parents, dislikes, within)).cut()

        private suspend fun picksFor(
            userId: UUID,
            type: BaseItemKind,
            parents: List<UUID>,
            dislikes: Set<UUID>,
            within: (UUID) -> Boolean,
        ): List<BaseItem> {
            val picks = data.picked(userId, dislikes, listOf(type), within).map { it.item }
            val more = if (picks.size < PICKS_LEAST) data.topRatedUnseen(userId, parents, type, dislikes) else emptyList()
            return TopLine.shortFirst((picks + more).distinctBy { it.id }, hourNow())
        }

        private fun hourNow(): Int =
            java.time.LocalTime
                .now()
                .hour

        /**
         * Movies > Movie sets (Ben 2026-12-28): the sets you've started beside the ones you haven't, then all of them.
         * What the top says about a set (which movie is next, how long it all is) comes from the movies in it, so those
         * are asked for the sets on the page, a few at a time.
         */
        private suspend fun loadSets(userId: UUID) {
            val tv = isTvDevice(context)
            val order = if (tv) listOf(SETS_SIDE, SETS_ALL) else listOf(SETS_STARTED, SETS_MORE, SETS_ALL)
            startRows(order)
            val sets = boxSets().filter { MovieSets.size(it) > 0 }
            val started = sets.filter(MovieSets::isStarted).take(DoorDataService.ROW)
            val day =
                java.time.LocalDate
                    .now()
                    .toEpochDay()
            val more =
                sets
                    .filter { !MovieSets.isStarted(it) && !it.played }
                    .shuffled(java.util.Random(day))
                    .take(DoorDataService.ROW)
            val movies = java.util.concurrent.ConcurrentHashMap<UUID, List<BaseItem>>()

            suspend fun lookIn(list: List<BaseItem>) =
                coroutineScope {
                    val turns = Semaphore(if (LiteMode.isShortOfMemory(context)) ROWS_AT_ONCE_SHORT else SETS_AT_ONCE)
                    list.filterNot { movies.containsKey(it.id) }.forEach { set ->
                        launch { turns.withPermit { movies[set.id] = data.inSet(userId, set.id) } }
                    }
                }

            fun row(
                key: String,
                title: String,
                list: List<BaseItem>,
            ): DoorRowData {
                val known = list.mapNotNull { set -> movies[set.id]?.takeIf { it.isNotEmpty() }?.let { set.id.toString() to it } }
                return DoorRowData(
                    key = key,
                    title = title,
                    items = list,
                    notes = known.mapNotNull { (id, films) -> MovieSets.line(films)?.let { id to it } }.toMap(),
                    facts = known.associate { (id, films) -> id to MovieSets.facts(films) },
                    stories = known.associate { (id, films) -> id to MovieSets.story(films) },
                    standing = known.associate { (id, films) -> id to MovieSets.standing(films) },
                )
            }
            val all = row(SETS_ALL, "Every set, A to Z", sets).cut()
            if (!fromSnapshot) putOrRemove(order, all)
            lookIn(started + more)
            // The one you watched something of last comes first
            val lately =
                started.sortedByDescending { set -> movies[set.id].orEmpty().mapNotNull { it.data.userData?.lastPlayedDate }.maxOrNull() }
            val rows = listOf(row(SETS_STARTED, "Sets you've started", lately), row(SETS_MORE, "More sets", more))
            if (tv) {
                sideBySide(SETS_SIDE, rows)?.let { put(order, it) } ?: remove(SETS_SIDE)
            } else {
                rows.forEach { putOrRemove(order, it) }
            }
            lookIn(all.items)
            putOrRemove(order, row(SETS_ALL, all.title, sets.take(all.items.size)).copy(seeAll = all.seeAll))
        }

        /** Anime > This week (Ben 2026-12-28): what airs on which day, then what just finished and is all here */
        private suspend fun loadWeek(userId: UUID) {
            val tv = isTvDevice(context)
            if (tv) startRows(listOf(WEEK_SIDE, FINISHED))
            val shows = libraries().ofKind(LibraryKind.ANIME_SHOWS)
            aniListLibraries.warm(shows, userId)
            val dislikes = data.disliked(userId)
            val days = ThisWeek.days(data.airing(userId, shows).filter { it.show.id !in dislikes }, java.time.LocalDate.now())
            val order = if (tv) listOf(WEEK_SIDE, FINISHED) else days.map { it.key } + FINISHED
            if (tv) {
                sideBySide(WEEK_SIDE, days)?.let { put(order, it) } ?: remove(WEEK_SIDE)
            } else {
                startRows(order)
                days.forEach { put(order, it) }
            }
            val airing = days.flatMapTo(HashSet()) { row -> row.items.map { it.id } }
            val done = data.justFinished(userId, shows).filter { it.id !in dislikes && it.id !in airing }
            putOrRemove(order, DoorRowData(FINISHED, "Finished this season, ready to binge", done).cut())
        }

        /** Airing this season, with the day of the next episode over each cover that has one */
        private fun airingRow(
            title: String,
            found: List<AiringShow>,
        ): DoorRowData {
            val today = java.time.LocalDate.now()
            val next = found.mapNotNull { it.next }
            return DoorRowData(
                key = AIRING,
                title = title,
                items = found.map { it.show },
                days = next.associate { it.show.id.toString() to Tonight.dayWords(it.day, today) },
                notes = next.associate { it.show.id.toString() to TopLine.coming(it, today) },
            ).cut()
        }

        /** What was coming up last time, so the row never waits long for Tower */
        @Volatile
        private var lastSoon: List<SoonShow> = emptyList()

        /** Home's first rows: what you're watching, new episodes of it, what arrived and what's coming up ([Tonight]) */
        private suspend fun tonightRows(
            order: List<String>,
            userId: UUID,
            libs: List<UUID>,
            dislikes: Set<UUID>,
        ) = coroutineScope {
            val soon = async { data.soon(userId).filter { it.show.id !in dislikes } }
            val movies = async { data.resumeMovies(userId) }
            val episodes = async { data.continueEpisodes(userId) }
            val next = async { data.nextUp(userId) }
            val last = async { data.lastWatched(userId) }
            val fresh = async { newest(userId, libs, dislikes).take(DoorDataService.ROW) }
            val after = async { data.afterShow(userId, last.await(), dislikes) }
            val partWay = (movies.await() + episodes.await()).sortedByDescending { it.data.userData?.lastPlayedDate }
            val newest = fresh.await()
            nextPick = pickFrom(newest)
            val asked = arrivedRequests.ready.value.mapNotNullTo(HashSet()) { it.jellyfinId }

            suspend fun show(coming: List<SoonShow>) =
                Tonight
                    .rows(
                        partWay = partWay,
                        nextUp = next.await(),
                        newest = newest,
                        asked = asked,
                        soon = coming,
                        today = java.time.LocalDate.now(),
                        lastWatched = last.await(),
                        withNewEpisodes = NEW_EPISODES in order,
                        after = after.await(),
                    ).forEach { putOrRemove(order, it) }
            // Tower may have to look for a while the first time: the row shows without waiting, and what's coming up
            // joins it once it's known
            val quick = withTimeoutOrNull(SOON_WAIT_MS) { soon.await() }
            show(quick ?: lastSoon)
            if (quick == null) show(soon.await())
            lastSoon = soon.await()
        }

        private fun allIds(libs: List<Library>): List<UUID> = libs.map { it.itemId }

        /**
         * Ben 2026-12-02: the holiday row under Up next, on Home and Movies. Only movies (Ben 2026-12-26); Movies
         * leaves out anime ([keep]). Hidden when fewer than 4 fit.
         */
        private suspend fun holidayRow(
            order: List<String>,
            userId: UUID,
            holiday: Holiday?,
            dislikes: Set<UUID>,
            keep: (BaseItem) -> Boolean,
        ) {
            if (holiday == null) {
                remove(HOLIDAY)
                return
            }
            val items =
                data
                    .holiday(userId, holiday)
                    .filter { it.id !in dislikes && keep(it) }
            if (items.size < DoorDataService.HOLIDAY_MIN) {
                remove(HOLIDAY)
            } else {
                putOrRemove(order, DoorRowData(HOLIDAY, holiday.rowName, items).cut(DoorDataService.rowLimit))
            }
        }

        /** The page's rows, without the holiday row when no holiday is near (so no grey placeholder row shows for it) */
        private fun List<String>.withHoliday(holiday: Holiday?) = if (holiday == null) this - HOLIDAY else this

        /** Just released: this year's movies and shows on Glowfin, newest release (or newest episode) first */
        private suspend fun justReleasedRow(
            order: List<String>,
            userId: UUID,
            movieLibs: List<UUID>,
            showLibs: List<UUID>,
            dislikes: Set<UUID>,
            keep: (BaseItem) -> Boolean = { true },
        ) {
            val found = data.justReleased(userId, movieLibs, showLibs).filter { (item, _) -> item.id !in dislikes && keep(item) }
            putOrRemove(
                order,
                DoorRowData(
                    JUST_RELEASED,
                    "Just released",
                    found.map { it.first },
                    dates = found.associate { (item, day) -> item.id.toString() to day.toString() },
                ).cut(),
            )
        }

        /** Something unwatched with a wide picture, for the phone's "Picked for you" card */
        private fun pickFrom(items: List<BaseItem>): BaseItem? =
            items
                .filter { !it.played && !it.data.backdropImageTags.isNullOrEmpty() }
                .randomOrNull()

        /** The door's main library (not anime), for its Browse by pages */
        suspend fun mainLibrary(door: BenflixDoor): Library? {
            val kind = if (door == BenflixDoor.MOVIES) LibraryKind.MOVIES else LibraryKind.SHOWS
            val libs = libraries()
            return libs.firstOrNull { LibraryKind.from(it.name, it.collectionType) == kind }
                ?: libs.firstOrNull {
                    it.collectionType ==
                        (if (door == BenflixDoor.MOVIES) CollectionType.MOVIES else CollectionType.TVSHOWS)
                }
        }

        /** Where a grid's chips are remembered: per person, per door, per list */
        fun gridKey(
            door: BenflixDoor?,
            list: String,
        ) = "${serverRepository.currentUser?.id}-${door?.name ?: HOME}-$list"

        /**
         * Everything behind a door, for the All movies / All shows grid. Glowfin: anime lives on its own page now,
         * so Movies and Shows leave it out, and the Anime page's Shows and Movies tabs show only anime ([movies]).
         */
        suspend fun everything(
            door: BenflixDoor,
            movies: Boolean = door == BenflixDoor.MOVIES,
            firstPage: Boolean = false,
        ): List<BaseItem> {
            val userId = serverRepository.currentUser?.id ?: return emptyList()
            val libs = libraries()
            val type = if (movies) BaseItemKind.MOVIE else BaseItemKind.SERIES
            val parents =
                when {
                    door == BenflixDoor.ANIME -> libs.ofKind(if (movies) LibraryKind.ANIME_MOVIES else LibraryKind.ANIME_SHOWS)
                    movies -> libs.ofKind(LibraryKind.MOVIES) + libs.ofKind(LibraryKind.STANDUP)
                    else -> libs.showLibraries()
                }
            if (firstPage) return data.everything(userId, parents, type, limit = FIRST_PAGE)
            return data.everything(userId, parents, type).also { data.keepList(listKey("all-${door.name}-$movies"), it) }
        }

        /** All that Find looks through on a page: its movies, its shows, or both on Anime */
        suspend fun findable(
            door: BenflixDoor,
            firstPage: Boolean = false,
        ): List<BaseItem> =
            if (door == BenflixDoor.ANIME) {
                everything(door, movies = false, firstPage) + everything(door, movies = true, firstPage)
            } else {
                everything(door, firstPage = firstPage)
            }

        fun keptFindable(door: BenflixDoor): DoorDataService.Kept? {
            if (door != BenflixDoor.ANIME) return keptEverything(door)
            val shows = keptEverything(door, movies = false) ?: return null
            val movies = keptEverything(door, movies = true) ?: return null
            return DoorDataService.Kept(minOf(shows.at, movies.at), shows.items + movies.items)
        }

        private fun listKey(what: String) = "${serverRepository.currentUser?.id}-${KidsMode.level}-$what"

        /** The list a grid showed last time, if it is still fresh enough to show at once ([DoorDataService.keptList]) */
        fun keptEverything(
            door: BenflixDoor,
            movies: Boolean = door == BenflixDoor.MOVIES,
        ): DoorDataService.Kept? = data.keptList(listKey("all-${door.name}-$movies"))

        fun keptRow(
            door: BenflixDoor?,
            key: String,
        ): DoorDataService.Kept? = data.keptList(listKey("row-${door?.name ?: HOME}-$key"))

        fun keepRow(
            door: BenflixDoor?,
            key: String,
            items: List<BaseItem>,
        ) = data.keepList(listKey("row-${door?.name ?: HOME}-$key"), items)

        /** See all: the row's whole list as a grid, or Requests for the row of titles to ask for */
        fun seeAll(
            door: BenflixDoor?,
            row: DoorRowData,
        ) = navigationManager.navigateTo(
            if (row.key == TRENDING_MISSING) {
                Destination.Requests
            } else {
                Destination.DoorRowGrid(door?.name ?: HOME, row.key, row.title)
            },
        )

        /** Movies > Movie sets: every box set on Tower (Harry Potter Collection and so on) */
        suspend fun boxSets(): List<BaseItem> {
            val userId = serverRepository.currentUser?.id ?: return emptyList()
            return data.boxSets(userId).also { data.keepList(listKey("boxsets"), it) }
        }

        /** The words Jellyfin is asked about: what is tagged "based on a true story", and the shows with short episodes */
        suspend fun knownFor(
            door: BenflixDoor,
            find: String?,
        ): Set<UUID> {
            val userId = serverRepository.currentUser?.id ?: return emptySet()
            val libs = libraries()
            val parents = if (door == BenflixDoor.MOVIES) libs.ofKind(LibraryKind.MOVIES) else libs.showLibraries()
            if (find == Finds.SHORT) return Finds.shortShows(data.secondEpisodes(userId, parents))
            return Finds.TRUE_TAGS.flatMapTo(HashSet()) { tag -> data.withTag(userId, parents, tag).map { it.id } }
        }

        /** The anime library for the Anime page's Genres tab (shows first, else movies) */
        suspend fun animeLibrary(): Library? {
            val libs = libraries()
            return libs.firstOrNull { LibraryKind.from(it.name, it.collectionType) == LibraryKind.ANIME_SHOWS }
                ?: libs.firstOrNull { LibraryKind.from(it.name, it.collectionType) == LibraryKind.ANIME_MOVIES }
        }

        /** Calm M8 (Ben 2026-12-02): every tag in the anime libraries (shows and movies), A to Z, for Genres and tags */
        suspend fun animeTags(): List<String> {
            val userId = serverRepository.currentUser?.id ?: return emptyList()
            val libs = libraries().ofKind(LibraryKind.ANIME_SHOWS, LibraryKind.ANIME_MOVIES)
            return data.tags(userId, libs)
        }

        /** The whole list behind a row's "See all" tile, on Home ([door] null) or on Movies, Shows or Anime */
        suspend fun fullRow(
            door: BenflixDoor?,
            key: String,
        ): List<BaseItem> {
            val userId = serverRepository.currentUser?.id ?: return emptyList()
            val libs = libraries()
            // (what you put on your list or watched stays there, also with a thumbs down)
            val dislikes = if (key == MY_LIST || key == HISTORY) emptySet() else data.disliked(userId)
            return fullRow(userId, libs, door, key, dislikes).filter { it.id !in dislikes }
        }

        private suspend fun fullRow(
            userId: UUID,
            libs: List<Library>,
            door: BenflixDoor?,
            key: String,
            dislikes: Set<UUID>,
        ): List<BaseItem> {
            val movies = door == BenflixDoor.MOVIES
            val type = if (movies) BaseItemKind.MOVIE else BaseItemKind.SERIES
            val main = if (movies) libs.ofKind(LibraryKind.MOVIES) else libs.showLibraries()
            val animeShows = libs.ofKind(LibraryKind.ANIME_SHOWS)
            val animeMovies = libs.ofKind(LibraryKind.ANIME_MOVIES)
            val standUp = libs.ofKind(LibraryKind.STANDUP)
            val movieLibs =
                when (door) {
                    null -> allIds(libs)
                    BenflixDoor.ANIME -> animeMovies
                    BenflixDoor.MOVIES -> main + standUp
                    else -> emptyList()
                }
            val showLibs =
                when (door) {
                    null -> allIds(libs)
                    BenflixDoor.ANIME -> animeShows
                    BenflixDoor.MOVIES -> emptyList()
                    else -> main
                }

            /** The titles that belong on this page: anime on Anime, the rest on Movies and Shows, all of it on Home */
            suspend fun List<BaseItem>.here(): List<BaseItem> {
                if (door == null) return this
                val anime =
                    data.idsIn(userId, animeShows, BaseItemKind.SERIES) + data.idsIn(userId, animeMovies, BaseItemKind.MOVIE)
                return filter { (it.id in anime) == (door == BenflixDoor.ANIME) }
            }
            if (key in KidsRows.NAMES || (key == WATCH_AGAIN && KidsMode.isActive)) {
                val only = if (door == null) null else type
                val anime =
                    data.idsIn(userId, animeShows, BaseItemKind.SERIES) + data.idsIn(userId, animeMovies, BaseItemKind.MOVIE)
                return if (key == WATCH_AGAIN) {
                    data.kidsWatchAgain(userId, only, anime, dislikes, limit = FULL)
                } else {
                    data.kidsRowAll(userId, key, only, anime, dislikes)
                }
            }
            if (key.startsWith(TAG_PREFIX)) {
                // Calm M8: one anime tag's titles (shows and movies together)
                return data.withTag(userId, animeShows + animeMovies, key.removePrefix(TAG_PREFIX))
            }
            return when (key.substringBefore(':')) {
                BECAUSE -> {
                    if (door == null) return data.picked(userId, dislikes).map { it.item }
                    val anime =
                        data.idsIn(userId, animeShows, BaseItemKind.SERIES) + data.idsIn(userId, animeMovies, BaseItemKind.MOVIE)
                    val onAnime = door == BenflixDoor.ANIME
                    picksFor(userId, type, if (onAnime) animeShows else main, dislikes) { (it in anime) == onAnime }
                }

                GENRE_OF -> {
                    data.allLike(userId, type, genre = key.substringAfter(':'))
                }

                STUDIO_OF -> {
                    data.allLike(userId, type, studio = key.substringAfter(':'))
                }

                MY_LIST -> {
                    if (movies || door == BenflixDoor.SHOWS) {
                        data.myList(userId, type, limit = FULL)
                    } else {
                        // New UI 4: Anime has a My List too, its shows and movies together (Home's holds everything)
                        (data.myList(userId, BaseItemKind.SERIES, limit = FULL) + data.myList(userId, BaseItemKind.MOVIE, limit = FULL))
                            .here()
                            .sortedByDescending { it.data.dateCreated }
                    }
                }

                HISTORY -> {
                    data.history(userId)
                }

                NEW, NEW_SHOWS -> {
                    (
                        data.newest(userId, movieLibs, BaseItemKind.MOVIE, limit = FULL) +
                            data.newest(userId, showLibs, BaseItemKind.SERIES, limit = FULL)
                    ).sortedByDescending { it.data.dateCreated }
                }

                JUST_RELEASED -> {
                    data.justReleased(userId, movieLibs, showLibs, limit = FULL).map { it.first }.here()
                }

                HOLIDAY -> {
                    Holiday
                        .forDate(java.time.LocalDate.now())
                        ?.let { data.holiday(userId, it) }
                        .orEmpty()
                        .here()
                }

                TOP_RATED -> {
                    data.topRatedAll(userId, main, type)
                }

                GEMS -> {
                    data.hiddenGems(userId, animeShows, BaseItemKind.SERIES, all = true)
                }

                AIRING -> {
                    data.airing(userId, animeShows).map { it.show }
                }

                SETS_ALL -> {
                    boxSets().filter { MovieSets.size(it) > 0 }
                }

                FINISHED -> {
                    data.justFinished(userId, animeShows)
                }

                WATCH_AGAIN -> {
                    data.watchAgain(userId, limit = FULL)
                }

                ANIME_MOVIES -> {
                    data.newest(userId, animeMovies, BaseItemKind.MOVIE, limit = FULL)
                }

                DUBBED -> {
                    dubbedAnime(userId, FULL)
                }

                ANIME -> {
                    data
                        .fromLibrary(userId, if (movies) animeMovies else animeShows, type, sortBy = ItemSortBy.SORT_NAME, limit = FULL)
                        .sortedBy { it.sortName }
                }

                STAND_UP -> {
                    data.fromLibrary(userId, standUp, type, sortBy = ItemSortBy.SORT_NAME, limit = FULL).sortedBy { it.sortName }
                }

                else -> {
                    emptyList()
                }
            }
        }

        companion object {
            private const val FIRST_PAGE = 100

            /** How many of Home's further rows load at the same time, and on a TV short of memory */
            private const val ROWS_AT_ONCE = 4
            private const val ROWS_AT_ONCE_SHORT = 2

            /** How long Home's further rows wait before they're asked for again, over last time's rows */
            private const val SETTLE_FIRST_MS = 1_000L
            private const val SETTLE_FIRST_SHORT_MS = 3_000L

            /** Home's name where a page is named (it isn't a door) */
            const val HOME = "HOME"

            const val KEEP = "keep"

            /** Movies > Movie sets: on a TV the first two stand side by side ([SETS_SIDE]) */
            const val SETS_SIDE = "sets"
            const val SETS_STARTED = "setsstarted"
            const val SETS_MORE = "setsmore"
            const val SETS_ALL = "setsall"
            private const val SETS_AT_ONCE = 5

            /** Anime > This week: the days side by side on a TV, and what just came to its end */
            const val WEEK_SIDE = "week"
            const val FINISHED = "finished"

            /** With fewer picks than this, Good for tonight goes on with the best rated ones */
            private const val PICKS_LEAST = 8
            const val MY_LIST = "mylist"

            /** Calm M8: a "See all" key for one anime tag's titles ("tag:Mecha") */
            const val TAG_PREFIX = "tag:"

            /** Easier to use 24: a genre or a studio pressed on a title's page ("genre-of:Comedy") */
            const val GENRE_OF = "genre-of"
            const val STUDIO_OF = "studio-of"
            const val NEW = "new"
            const val NEW_SHOWS = "newshows"
            const val TOP_10 = "top10"
            const val TOP_10_ANIME = "top10anime"
            const val BECAUSE = "because"

            /** Watch history: not a row, only the full page opened from My watching */
            const val HISTORY = "history"
            const val MORE_GENRE = "moregenre"
            const val ANIME = "anime"
            const val STAND_UP = "standup"

            /** Sub and dub D3 (Ben 2026-12-18): the Anime page's Dubbed anime row */
            const val DUBBED = "dubbed"
            const val NEXT_UP = "nextup"

            /** Ben 2026-12-27: the next episodes that arrived this week, on Home and Shows */
            const val NEW_EPISODES = "newepisodes"

            /** Home: what came in today (or this week), and the next episodes on their way */
            const val ARRIVED = "arrived"
            const val COMING = "coming"
            private val TONIGHT = setOf(KEEP, NEW_EPISODES, ARRIVED, COMING)

            /** Ben 2026-11-24: this year's releases, newest first, right under Top 10 on Home, Movies, Shows and Anime */
            const val JUST_RELEASED = "justreleased"

            /** Ben 2026-12-02: the holiday row (Christmas movies all December, and so on) */
            const val HOLIDAY = "holiday"
            const val TOP_RATED = "toprated"
            const val TRENDING_MISSING = "trendingmissing"
            const val AIRING = "airing"
            const val GEMS = "gems"
            const val ANIME_MOVIES = "animemovies"
            const val WATCH_AGAIN = "watchagain"

            /** The Kids Home's first row: the titles Ben put there */
            const val KIDS_PICKS = "kidspicks"

            const val BROWSE_GENRES = "genres"
            const val BROWSE_STUDIOS = "studios"

            private const val REFRESH_MS = 60_000L

            /** How long an out-of-reach page waits before it looks again by itself (the last one repeats) */
            private val RETRY_WAITS_MS = longArrayOf(5_000L, 10_000L, 20_000L, 30_000L)

            /** Last time's snapshot is shown for up to a week (fresh rows replace it as they load) */
            private const val SNAPSHOT_MAX_AGE_MS = 7L * 24 * 60 * 60 * 1000
            private const val SNAPSHOT_FORMAT = 5

            /** Rows that come out different every time; a refresh keeps the copy already on screen */
            private val SHUFFLED = setOf(BECAUSE, MORE_GENRE, ANIME, STAND_UP, GEMS, WATCH_AGAIN, DUBBED)

            /** The doors' snapshots in memory, for this run of the app */
            private val memory = java.util.concurrent.ConcurrentHashMap<String, DoorSnapshot>()

            /** Which choice of rows ([PageRows.changes]) each page in [memory] was loaded with */
            private val memoryRows = java.util.concurrent.ConcurrentHashMap<String, Int>()
            private const val LIBRARY_WAIT_MS = 5_000L
            private const val FULL = 300
            private const val SOON_WAIT_MS = 1_500L
        }
    }
