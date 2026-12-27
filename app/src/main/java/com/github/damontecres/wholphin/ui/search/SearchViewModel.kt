package com.github.damontecres.wholphin.ui.search

import android.content.Context
import android.os.SystemClock
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.github.damontecres.wholphin.data.ServerRepository
import com.github.damontecres.wholphin.data.model.BaseItem
import com.github.damontecres.wholphin.data.model.DiscoverItem
import com.github.damontecres.wholphin.data.model.SeerrAvailability
import com.github.damontecres.wholphin.data.model.SeerrItemType
import com.github.damontecres.wholphin.services.KidsMode
import com.github.damontecres.wholphin.services.LiveTvService
import com.github.damontecres.wholphin.services.NavigationManager
import com.github.damontecres.wholphin.services.SeerrService
import com.github.damontecres.wholphin.services.UserPreferencesService
import com.github.damontecres.wholphin.services.tvAccess
import com.github.damontecres.wholphin.ui.SlimItemFields
import com.github.damontecres.wholphin.ui.components.VoiceInputManager
import com.github.damontecres.wholphin.ui.detail.livetv.ProgramDialogState
import com.github.damontecres.wholphin.ui.discover.requestKey
import com.github.damontecres.wholphin.ui.launchDefault
import com.github.damontecres.wholphin.ui.launchIO
import com.github.damontecres.wholphin.ui.nav.Destination
import com.github.damontecres.wholphin.util.DataLoadingState
import com.github.damontecres.wholphin.util.FuzzyTitles
import com.github.damontecres.wholphin.util.SearchRelevance
import com.github.damontecres.wholphin.util.WholphinDispatchers
import com.github.damontecres.wholphin.util.launch
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.joinAll
import kotlinx.coroutines.withTimeoutOrNull
import kotlinx.serialization.Serializable
import org.jellyfin.sdk.api.client.ApiClient
import org.jellyfin.sdk.api.client.extensions.itemsApi
import org.jellyfin.sdk.api.client.extensions.libraryApi
import org.jellyfin.sdk.model.api.BaseItemKind
import org.jellyfin.sdk.model.api.ItemFields
import org.jellyfin.sdk.model.api.ItemSortBy
import org.jellyfin.sdk.model.api.SortOrder
import org.jellyfin.sdk.model.api.request.GetItemsRequest
import org.jellyfin.sdk.model.api.request.GetSimilarItemsRequest
import org.jellyfin.sdk.model.serializer.toUUIDOrNull
import timber.log.Timber
import java.time.LocalDateTime
import java.util.UUID
import javax.inject.Inject

/** What the page shows for the words you typed. It changes in one go, never a piece at a time. */
internal data class SearchShown(
    /** The words this is the answer to */
    val typed: String = "",
    /** The name it looked for instead, when what was typed was spelled wrong */
    val fixed: String? = null,
    val rows: List<SearchRowData> = emptyList(),
    /** What an idea like "funny 90s movies" was understood as */
    val plainWords: String? = null,
    val askFailed: Boolean = false,
    val failed: Boolean = false,
    /** Newer words are being looked up; these rows stay until that answer is in */
    val looking: Boolean = false,
)

/**
 * One Search (Ben 2026-12-26). A letter press ([typing]) only looks through the names already on the device; Tower is
 * asked once you pause ([search]), everything at the same time, and the page then changes once. An answer that takes
 * longer joins at the end of its row or underneath, and typing again stops what was still running.
 */
@HiltViewModel
class SearchViewModel
    @Inject
    constructor(
        @param:ApplicationContext private val context: Context,
        val api: ApiClient,
        val navigationManager: NavigationManager,
        private val seerrService: SeerrService,
        val voiceInputManager: VoiceInputManager,
        val userPreferencesService: UserPreferencesService,
        private val serverRepository: ServerRepository,
        private val liveTvService: LiveTvService,
        private val doorData: com.github.damontecres.wholphin.ui.door.DoorDataService,
        private val gameLibrary: com.github.damontecres.wholphin.services.GameLibraryClient,
        private val music: com.github.damontecres.wholphin.services.BenflixMusic,
        private val bookShelf: com.github.damontecres.wholphin.services.BenflixBooks,
        private val libraryTmdb: com.github.damontecres.wholphin.services.BenflixLibraryTmdb,
        private val cantFind: com.github.damontecres.wholphin.services.BenflixCantFind,
        private val subDub: com.github.damontecres.wholphin.services.AnimeSubDub,
    ) : ViewModel() {
        /** Benflix: recent searches are kept per account */
        val recentAccount: String? get() = serverRepository.currentUser?.id?.toString()

        private val userId: UUID? get() = serverRepository.currentUser?.id

        /** The cover opened last, so Back from its page lands on it again */
        internal var lastOpened: CoverSpot? = null

        init {
            addCloseable(voiceInputManager)
            // The list of names is fetched quietly once the page is open, so the names under the letters are there
            // from the first letters on
            viewModelScope.launchIO {
                delay(NAMES_WARM_MS)
                FuzzyTitles.warm(api, userId)
            }
            // The first look at what there is to ask for after a while is slow on Tower; this wakes it up
            if (!KidsMode.isActive) {
                viewModelScope.launchIO { quietly("what couldn't be found", Unit) { cantFind.refresh() } }
            }
        }

        // ---- While you type ----

        private val _names = MutableStateFlow<List<String>>(emptyList())

        /** Whole names for the letters typed so far, under the letters */
        val names: StateFlow<List<String>> = _names
        private var namesJob: Job? = null

        /** Every letter: only the names that are on the device already, and an older look-up stops */
        fun typing(text: String) {
            if (text.trim() != asked) stop()
            namesJob?.cancel()
            namesJob = viewModelScope.launchDefault { _names.value = FuzzyTitles.names(userId, text, MAX_NAMES) }
        }

        // ---- After you pause ----

        private val shownNow = MutableStateFlow(SearchShown())
        internal val shown: StateFlow<SearchShown> = shownNow

        /** The words being looked up, or that were looked up last */
        @Volatile
        private var asked: String? = null
        private var running: Job? = null

        /** Everything found for the words on screen */
        @Volatile
        private var foundNow: SearchFound? = null

        /** Answers from the last couple of minutes, so going back to words already searched is instant */
        private val answers = RecentAnswers<SearchFound>()

        private fun stop() {
            if (running?.isActive != true) return
            running?.cancel()
            asked = null
            shownNow.update { it.copy(looking = false) }
        }

        fun search(text: String) {
            val words = text.trim()
            if (words == asked && !shownNow.value.failed) return
            running?.cancel()
            asked = words
            if (words.isEmpty()) {
                foundNow = null
                shownNow.value = SearchShown()
                return
            }
            shownNow.update { it.copy(looking = true) }
            running =
                viewModelScope.launchDefault {
                    val kept = answers.get(words)
                    if (kept != null) {
                        show(words, kept)
                        return@launchDefault
                    }
                    val fixed = lookUp(typed = words, words = words, mayFix = true)
                    if (fixed != null) lookUp(typed = words, words = fixed, mayFix = false)
                }
        }

        /**
         * Looks for [words] everywhere at once and shows it. Returns the right name, and shows nothing, when nothing
         * anywhere has these words in it but a well-known name is only a typing mistake away.
         */
        private suspend fun lookUp(
            typed: String,
            words: String,
            mayFix: Boolean,
        ): String? =
            coroutineScope {
                val startedAt = SystemClock.elapsedRealtime()
                val found = MutableStateFlow(SearchFound(words))
                val kids = KidsMode.isActive
                val library = launch(WholphinDispatchers.IO) { findOnGlowfin(words, found) }
                val others =
                    if (kids) {
                        emptyList()
                    } else {
                        listOf<suspend () -> Unit>(
                            { findToAskFor(words, found) },
                            { findMusicToAskFor(words, found) },
                            { findBooksToAskFor(words, found) },
                            { findMangaToAskFor(words, found) },
                            { findBooks(words, found) },
                            { findGames(words, found) },
                        ).map { look -> launch(WholphinDispatchers.IO) { look() } }
                    }
                withTimeoutOrNull(LIBRARY_WAIT_MS) { library.join() }
                val left = TOGETHER_MS - (SystemClock.elapsedRealtime() - startedAt)
                if (left > 0) withTimeoutOrNull(left) { others.joinAll() }
                if (mayFix && !found.value.spelledRight()) {
                    library.join()
                    others.joinAll()
                    if (!found.value.spelledRight()) {
                        val right = rightSpelling(words)
                        if (right != null) return@coroutineScope right
                    }
                }
                val late =
                    launch {
                        found.collect {
                            show(typed, it)
                            // (answers that come close together join together)
                            delay(LATE_TOGETHER_MS)
                        }
                    }
                library.join()
                others.joinAll()
                if (!mayFix) findMoreLike(found, kids)
                late.cancel()
                late.join()
                show(typed, found.value)
                if (!found.value.failed && !found.value.askFailed) answers.put(typed, found.value)
                topUpNames(typed, words)
                null
            }

        @Synchronized
        private fun show(
            typed: String,
            found: SearchFound,
        ) {
            if (typed != asked) return
            foundNow = found
            val rows = searchRows(found, KidsMode.isActive)
            shownNow.update { old ->
                SearchShown(
                    typed = typed,
                    fixed = found.words.takeIf { it != typed },
                    rows = if (old.typed == typed) keepPlaces(old.rows, rows) else rows,
                    plainWords = found.plainWords,
                    askFailed = found.askFailed,
                    failed = found.failed,
                )
            }
        }

        /** The names under the letters: when fewer than three of your own fit, names that were found fill up the rest */
        private fun topUpNames(
            typed: String,
            words: String,
        ) {
            if (typed != asked || _names.value.size >= MAX_NAMES) return
            val more =
                suggestionsFor(
                    words,
                    shownNow.value.rows
                        .filter { it.kind != SearchKind.PEOPLE && it.kind != SearchKind.MORE_LIKE }
                        .flatMap { row -> row.lines.map { it.name } },
                )
            _names.update { old -> (old + more).distinctBy { searchPlain(it) }.take(MAX_NAMES) }
        }

        // ---- What is on Glowfin ----

        private suspend fun findOnGlowfin(
            words: String,
            found: MutableStateFlow<SearchFound>,
        ) = coroutineScope {
            val kids = KidsMode.isActive
            val idea = PlainWordsQuery.parse(words)
            // Asked for apart from each other, so a word like "star" can't fill every place with movies
            val titles = async { find(words, TITLE_TYPES, SearchRowFields) }
            val songs =
                async { if (kids) emptyList() else quietly("music", emptyList()) { find(words, MUSIC_KINDS.toList(), SlimItemFields) } }
            val rest =
                async {
                    val live = if (serverRepository.currentUserDto?.tvAccess == true && !kids) LIVE_TYPES else emptyList()
                    val types = listOf(BaseItemKind.EPISODE) + (if (kids) emptyList() else listOf(BaseItemKind.PERSON)) + live
                    quietly("episodes, live TV and people", emptyList()) { find(words, types, SearchRowFields) }
                }
            val byIdea =
                async {
                    if (!idea.understood) return@async emptyList()
                    // Sub and dub D7: "dubbed" and "subbed" read Tower's sub and dub list
                    if (idea.voices != null) subDub.ensure()
                    quietly("an idea", emptyList()) { PlainWordsQuery.search(api, userId, idea) }
                }
            try {
                val named = withCloseMatches(words, titles.await())
                val byScore = compareBy<BaseItem> { SearchRelevance.score(it, words) }
                val sorted = (named + rest.await() + songs.await()).sortedWith(byScore)
                val meant = byIdea.await()
                val all =
                    when {
                        meant.isEmpty() -> sorted

                        // Few titles have the words in their name: what the words describe comes first
                        sorted.size < FEW -> meant + sorted

                        else -> sorted + meant
                    }.distinctBy { it.id }
                found.update {
                    it.copy(items = all, plainWords = idea.label.takeIf { meant.isNotEmpty() && idea.label.isNotBlank() })
                }
            } catch (ex: CancellationException) {
                throw ex
            } catch (ex: Exception) {
                if (ex.isCancellation()) return@coroutineScope
                Timber.w(ex, "Search: what is on Glowfin")
                found.update { it.copy(failed = true) }
            }
        }

        /** One search of Tower for these kinds, without the slow "how many are there in total" count */
        private suspend fun find(
            words: String,
            types: List<BaseItemKind>,
            fields: List<ItemFields>,
        ): List<BaseItem> =
            api.itemsApi
                .getItems(
                    GetItemsRequest(
                        searchTerm = words,
                        recursive = true,
                        includeItemTypes = types,
                        fields = fields,
                        limit = SEARCH_LIMIT,
                        enableTotalRecordCount = false,
                    ),
                ).content.items
                .map { BaseItem(it, false) }

        private suspend fun byIds(ids: List<UUID>): List<BaseItem> =
            api.itemsApi
                .getItems(
                    GetItemsRequest(userId = userId, ids = ids, fields = SearchRowFields, enableTotalRecordCount = false),
                ).content.items
                .map { BaseItem(it, false) }
                .sortedBy { ids.indexOf(it.id) }

        /** With fewer than 3 titles found, titles that are only a letter or two off are added ("avengrs" finds Avengers) */
        private suspend fun withCloseMatches(
            words: String,
            items: List<BaseItem>,
        ): List<BaseItem> {
            if (items.size >= FEW) return items
            return items +
                quietly("close names", emptyList()) {
                    val have = items.map { it.id }.toSet()
                    val ids = FuzzyTitles.closeMatches(api, userId, words, TITLE_TYPES).filter { it !in have }
                    if (ids.isEmpty()) emptyList() else byIds(ids)
                }
        }

        private var bookLibrary: List<com.github.damontecres.wholphin.services.BookTile>? = null

        private suspend fun findBooks(
            words: String,
            found: MutableStateFlow<SearchFound>,
        ) {
            val q = searchPlain(words)
            if (q.isEmpty()) return
            val all = bookLibrary ?: quietly("books", null) { bookShelf.library().titles.also { bookLibrary = it } }.orEmpty()
            val books =
                all
                    .filter { !it.notHere }
                    .filter { t -> listOf(t.name, t.author, t.series).any { searchPlain(it).contains(q) } }
                    .sortedWith(
                        compareBy({ !searchPlain(it.name).startsWith(q) }, { !searchPlain(it.name).contains(q) }, { it.name.length }),
                    ).take(SEARCH_LIMIT)
            found.update { it.copy(books = books) }
        }

        private var romGames: List<SearchGame>? = null

        private suspend fun romGames(): List<SearchGame> {
            romGames?.let { return it }
            val power =
                com.github.damontecres.wholphin.games.DevicePower
                    .get(context)
            val list =
                gameLibrary
                    .savedLibrary()
                    .orEmpty()
                    .flatMap { c ->
                        val local =
                            com.github.damontecres.wholphin.games.LocalConsole
                                .forSlug(c.slug)
                        if (local == null ||
                            power.fit(local.power) == com.github.damontecres.wholphin.games.DevicePower.Fit.TOO_MUCH
                        ) {
                            emptyList()
                        } else {
                            c.games.map { g ->
                                SearchGame(
                                    key = "rom-${g.id}",
                                    title = g.name,
                                    kind = c.name,
                                    coverUrl = g.coverUrl,
                                    token = gameLibrary.token,
                                    romId = g.id,
                                )
                            }
                        }
                    }
            romGames = list
            return list
        }

        private suspend fun findGames(
            words: String,
            found: MutableStateFlow<SearchFound>,
        ) {
            val q = words.lowercase()
            val own =
                com.github.damontecres.wholphin.ui.games.MovieGame.entries
                    .filter { it.visibleNow(false) }
                    .map {
                        SearchGame(
                            key = "movie-${it.name}",
                            title = it.title,
                            kind = "Glowfin game",
                            destination = Destination.GameInfo("movie:${it.name}"),
                            colors = it.colors,
                            icon = it.icon,
                        )
                    } + SearchGame(key = "ember", title = "Ember Road", kind = "Adventure", destination = Destination.EmberRoad)
            val games =
                (own + quietly("your games", emptyList()) { romGames() })
                    .filter { it.title.lowercase().contains(q) }
                    .sortedWith(compareBy({ !it.title.lowercase().startsWith(q) }, { it.title.length }))
            found.update { it.copy(games = games) }
        }

        // ---- What can be asked for ----

        private suspend fun findToAskFor(
            words: String,
            found: MutableStateFlow<SearchFound>,
        ) {
            if (!seerrService.active.first()) return
            try {
                // What's really on Glowfin comes from Tower's own list too, since Requests often runs behind and
                // offered titles you already have
                val owned = quietly("what's on Glowfin", emptyMap()) { libraryTmdb.keys() }
                var titles =
                    seerrService
                        .search(words)
                        .map { seerrService.createDiscoverItem(it) }
                        .filter { it.type == SeerrItemType.MOVIE || it.type == SeerrItemType.TV }
                val exact: (DiscoverItem) -> Boolean = { Closeness.of(it.title, words) == Closeness.EXACT }
                // Porn and hentai only by their exact name (Ben 2026-12-26), and only when that name isn't something else
                if (words.length >= EXPLICIT_LEAST && titles.none(exact)) {
                    titles = quietly("exact names", emptyList()) { seerrService.explicitCalled(words) }.filter(exact) + titles
                }
                val ask =
                    titles
                        .filter { !it.explicit || exact(it) }
                        .filter { it.availability != SeerrAvailability.AVAILABLE && it.availability != SeerrAvailability.BLOCKLISTED }
                        .filter { "${it.type.name}-${it.id}" !in owned }
                        .distinctBy { it.requestKey() }
                found.update { it.copy(ask = ask) }
            } catch (ex: CancellationException) {
                throw ex
            } catch (ex: Exception) {
                if (ex.isCancellation()) return
                Timber.w(ex, "Search: ask for it")
                found.update { it.copy(askFailed = true) }
            }
        }

        private suspend fun findMusicToAskFor(
            words: String,
            found: MutableStateFlow<SearchFound>,
        ) {
            if (words.length < 2) return
            val f = quietly("music catalogue", null) { music.search(words) } ?: return
            val songs =
                f.songs.filter { !it.have }.take(MUSIC_ASK_SONGS).map {
                    SearchMusicAsk("song", it.id, it.title, it.artist, it.cover, it.asked, it.albumId, it.album)
                }
            val albums =
                f.albums.take(MUSIC_ASK_ALBUMS).map {
                    SearchMusicAsk("album", it.id, it.title, it.artist, it.cover, it.asked, it.id, it.title)
                }
            found.update { it.copy(music = (albums + songs).filter { m -> m.asked != "In your music" }) }
        }

        private suspend fun findBooksToAskFor(
            words: String,
            found: MutableStateFlow<SearchFound>,
        ) {
            if (words.length < 2) return
            val books =
                quietly("book catalogue", emptyList()) {
                    bookShelf.search(words).take(READ_ASK_MAX).map {
                        SearchReadAsk(false, it.key, it.name, it.author, it.year, it.cover, it.asked, it.have)
                    }
                }
            found.update { old -> old.copy(read = old.read.filter { it.manga } + books) }
        }

        private suspend fun findMangaToAskFor(
            words: String,
            found: MutableStateFlow<SearchFound>,
        ) {
            if (words.length < 2) return
            val manga =
                quietly("manga catalogue", emptyList()) {
                    bookShelf.mangaSearch(words).take(READ_ASK_MAX).map {
                        SearchReadAsk(true, it.key, it.name, it.author, it.year, it.cover, it.asked, it.have)
                    }
                }
            found.update { old -> old.copy(read = old.read.filter { !it.manga } + manga) }
        }

        /** Marks titles that were just asked for from here, so their covers say so straight away */
        fun asked(keys: Set<String>) {
            val now = foundNow ?: return
            if (keys.isEmpty()) return
            val ask =
                now.ask.map {
                    if (it.availability == SeerrAvailability.UNKNOWN && it.requestKey() in keys) {
                        it.copy(availability = SeerrAvailability.PENDING)
                    } else {
                        it
                    }
                }
            if (ask != now.ask) changed(now.copy(ask = ask))
        }

        private fun changed(found: SearchFound) {
            val typed = asked ?: return
            answers.put(typed, found)
            show(typed, found)
        }

        /** A short line after asking for music, shown as a pill */
        val musicNote = MutableStateFlow<String?>(null)

        private val admin: Boolean get() = serverRepository.currentUserDto?.policy?.isAdministrator == true

        /** [kind] is "song" or "album" */
        fun askForMusic(
            item: SearchMusicAsk,
            kind: String = item.kind,
        ) {
            viewModelScope.launchIO {
                try {
                    val id = if (kind == "album") item.albumId else item.id
                    music.ask(kind, id)
                    val name = if (kind == "album") item.albumTitle else item.title
                    musicNote.value =
                        if (admin) "Asked for $name. Tower is getting it." else "Asked Ben for $name. He says yes before it downloads."
                    foundNow?.let { now ->
                        changed(
                            now.copy(
                                music =
                                    now.music.map {
                                        if (it.key == item.key || (kind == "album" && it.albumId == item.albumId)) {
                                            it.copy(asked = "Asked")
                                        } else {
                                            it
                                        }
                                    },
                            ),
                        )
                    }
                } catch (ex: CancellationException) {
                    throw ex
                } catch (ex: Exception) {
                    Timber.w(ex, "Search: ask for music")
                    musicNote.value = ex.message ?: "Couldn't ask Tower for it."
                }
            }
        }

        /** A book or manga to ask for: its page on Glowfin when it's here, its Requests page when not */
        fun openReadAsk(item: SearchReadAsk) {
            val have = item.have
            when {
                have != null -> {
                    navigationManager.navigateTo(Destination.BookTitle(have))
                }

                item.manga -> {
                    item.id
                        .removePrefix("al:")
                        .toIntOrNull()
                        ?.let { navigationManager.navigateTo(Destination.MangaAbout(it, item.title)) }
                }

                else -> {
                    navigationManager.navigateTo(Destination.BookAbout(item.id, item.title, item.author))
                }
            }
        }

        // ---- Spelled wrong ----

        /** The name that was meant: one of your own, or a well-known one from Tower's list, whichever is closer */
        private suspend fun rightSpelling(words: String): String? {
            if (words.length < SPELLING_LEAST) return null
            val mine = quietly("close names", null) { FuzzyTitles.closest(api, userId, words) }
            if (KidsMode.isActive || mine?.second == 1) return mine?.first
            val known =
                quietly("spelling", null) {
                    val answer = gameLibrary.getJson("/api/search/spelling?q=" + android.net.Uri.encode(words))
                    answer.optString("name").takeIf { it.isNotBlank() }?.let { it to answer.optInt("off", FAR_OFF) }
                }
            return listOfNotNull(mine, known).minByOrNull { it.second }?.first
        }

        private suspend fun findMoreLike(
            found: MutableStateFlow<SearchFound>,
            kids: Boolean,
        ) {
            val best = searchRows(found.value, kids).firstOrNull { it.kind == SearchKind.TITLES }?.lines?.firstOrNull() ?: return
            val more: List<ResultLine> =
                quietly("more like it", emptyList()) {
                    when (best) {
                        is ResultLine.Item -> {
                            api.libraryApi
                                .getSimilarItems(
                                    GetSimilarItemsRequest(userId = userId, itemId = best.item.id, fields = SlimItemFields, limit = 20),
                                ).content.items
                                .map { ResultLine.Item(BaseItem(it, false)) }
                        }

                        is ResultLine.Ask -> {
                            val title = (best.entry as? AskEntry.Title)?.item
                            title?.let { seerrService.like(it) }.orEmpty().map { ResultLine.Ask(AskEntry.Title(it)) }
                        }

                        else -> {
                            emptyList()
                        }
                    }
                }
            found.update { it.copy(moreLike = best.name, more = more) }
        }

        // ---- Before you type ----

        private val _popular = MutableStateFlow<List<BaseItem>>(emptyList())

        /** Before you type: the Top 10 movies and shows, mixed (approved Popular row) */
        val popular: StateFlow<List<BaseItem>> = _popular
        private var popularAsked = false

        /**
         * Find it or ask for it (Ben 2026-12-12): the TV's Search opens with one Popular on Glowfin row under the
         * letters (it used to open nearly empty). Asked for once, and kept for a while so it's there at once next time.
         */
        fun loadPopular() {
            if (popularAsked || KidsMode.isActive) return
            popularAsked = true
            val userId = serverRepository.currentUser?.id ?: return
            // Kept per person (bug batch 1, N2: after a profile switch the row was the last person's for 10 minutes)
            val key = "$userId-${KidsMode.level}-$POPULAR_KEY"
            doorData.keptList(key)?.let {
                _popular.value = it.items
                return
            }
            viewModelScope.launch(WholphinDispatchers.IO) {
                try {
                    // 12D: both asked at the same time (the shows used to wait for the movies)
                    val (movies, shows) =
                        kotlinx.coroutines.coroutineScope {
                            val m = async { doorData.top10(userId, BaseItemKind.MOVIE, emptySet(), anime = false) }
                            val t = async { doorData.top10(userId, BaseItemKind.SERIES, emptySet(), anime = false) }
                            m.await() to t.await()
                        }
                    // Movies and shows take turns, so both are in the row
                    val items =
                        (0 until maxOf(movies.size, shows.size))
                            .flatMap { listOfNotNull(movies.getOrNull(it), shows.getOrNull(it)) }
                            .distinctBy { it.id }
                            .take(POPULAR_MAX)
                    doorData.keepList(key, items)
                    _popular.value = items
                } catch (ex: CancellationException) {
                    throw ex
                } catch (ex: Exception) {
                    Timber.i("Search: no Popular row (%s)", ex.message)
                }
            }
        }

        private val latelyNow = MutableStateFlow<List<ResultLine>>(emptyList())

        /** The covers you opened from Search, newest first */
        internal val lately: StateFlow<List<ResultLine>> = latelyNow

        private val _newest = MutableStateFlow<List<BaseItem>>(emptyList())

        /** Movies and shows that arrived this week */
        val newest: StateFlow<List<BaseItem>> = _newest

        fun loadStart() {
            loadPopular()
            viewModelScope.launchIO {
                val kept = FoundLately.get(context, recentAccount)
                val ids = kept.mapNotNull { it.item?.toUUIDOrNull() }
                val items = if (ids.isEmpty()) emptyMap() else quietly("found lately", emptyList()) { byIds(ids) }.associateBy { it.id }
                latelyNow.value =
                    kept.mapNotNull { entry ->
                        when {
                            entry.item != null -> items[entry.item.toUUIDOrNull()]?.let { ResultLine.Item(it) }
                            entry.ask != null -> ResultLine.Ask(AskEntry.Title(entry.ask))
                            entry.read != null -> ResultLine.Ask(AskEntry.Read(entry.read))
                            else -> null
                        }
                    }
            }
            if (_newest.value.isEmpty()) {
                viewModelScope.launchIO {
                    val since = LocalDateTime.now().minusDays(7)
                    _newest.value =
                        quietly("new this week", emptyList()) {
                            api.itemsApi
                                .getItems(
                                    GetItemsRequest(
                                        userId = userId,
                                        recursive = true,
                                        includeItemTypes = listOf(BaseItemKind.MOVIE, BaseItemKind.SERIES),
                                        sortBy = listOf(ItemSortBy.DATE_CREATED),
                                        sortOrder = listOf(SortOrder.DESCENDING),
                                        fields = SlimItemFields,
                                        limit = POPULAR_MAX,
                                        enableTotalRecordCount = false,
                                    ),
                                ).content.items
                                .filter { it.dateCreated?.isAfter(since) == true }
                                .map { BaseItem(it, false) }
                        }
                }
            }
        }

        /** Remembers a cover that was opened from Search, and where it stood */
        internal fun opened(
            line: ResultLine,
            spot: CoverSpot?,
        ) {
            lastOpened = spot
            val entry =
                when (line) {
                    is ResultLine.Item -> {
                        FoundLately(item = line.item.id.toString()).takeIf { line.item.type !in LIVE_TYPES }
                    }

                    is ResultLine.Book -> {
                        val b = line.book
                        FoundLately(read = SearchReadAsk(b.isManga, b.id, b.name, b.author, b.year, b.cover, null, b.id))
                    }

                    is ResultLine.Ask -> {
                        when (val e = line.entry) {
                            is AskEntry.Title -> if (e.item.explicit) null else FoundLately(ask = e.item)
                            is AskEntry.Read -> FoundLately(read = e.item)
                            is AskEntry.Music -> null
                        }
                    }

                    is ResultLine.Game -> {
                        null
                    }
                } ?: return
            FoundLately.add(context, recentAccount, entry)
        }

        private val _programDialogState = MutableStateFlow(ProgramDialogState())
        val programDialogState: StateFlow<ProgramDialogState> = _programDialogState

        fun fetchProgramForDialog(programId: UUID) {
            _programDialogState.update { it.copy(loading = DataLoadingState.Loading) }
            viewModelScope.launchDefault {
                try {
                    val result = liveTvService.fetchProgramForDialog(programId)
                    _programDialogState.update { it.copy(loading = DataLoadingState.Success(result)) }
                } catch (ex: CancellationException) {
                    throw ex
                } catch (ex: Exception) {
                    Timber.e(ex, "Error fetching program $programId")
                    _programDialogState.update { it.copy(loading = DataLoadingState.Error(ex)) }
                }
            }
        }

        /** A side search that fails just finds nothing; everything else still shows */
        private suspend fun <T> quietly(
            what: String,
            none: T,
            block: suspend () -> T,
        ): T =
            try {
                block()
            } catch (ex: CancellationException) {
                throw ex
            } catch (ex: Exception) {
                if (!ex.isCancellation()) Timber.w(ex, "Search: %s", what)
                none
            }
    }

/** How many finished names stand under the letters */
internal const val MAX_NAMES = 3

/** Everything found within this time shows together; what takes longer joins at the end */
private const val TOGETHER_MS = 900L

/** How long the page waits for what is on Glowfin before it shows the rest */
private const val LIBRARY_WAIT_MS = 4_000L
private const val LATE_TOGETHER_MS = 300L
private const val NAMES_WARM_MS = 300L
private const val SEARCH_LIMIT = 50
private const val FEW = 3
private const val EXPLICIT_LEAST = 4
private const val SPELLING_LEAST = 4
private const val FAR_OFF = 9

/** Search rows also need where a title lives and its genres */
private val SearchRowFields = SlimItemFields + ItemFields.PATH + ItemFields.GENRES

private val TITLE_TYPES = listOf(BaseItemKind.MOVIE, BaseItemKind.SERIES, BaseItemKind.BOX_SET)
private val LIVE_TYPES = listOf(BaseItemKind.TV_CHANNEL, BaseItemKind.LIVE_TV_PROGRAM)

/** A small memory of the newest answers; each is forgotten after [keepMs] */
internal class RecentAnswers<T>(
    private val keepMs: Long = 120_000L,
    private val max: Int = 24,
    private val now: () -> Long = System::currentTimeMillis,
) {
    private val answers = LinkedHashMap<String, Pair<Long, T>>()

    @Synchronized
    fun get(key: String): T? {
        val (at, answer) = answers[key] ?: return null
        if (now() - at > keepMs) {
            answers.remove(key)
            return null
        }
        return answer
    }

    @Synchronized
    fun put(
        key: String,
        answer: T,
    ) {
        answers.remove(key)
        answers[key] = now() to answer
        while (answers.size > max) answers.remove(answers.keys.first())
    }

    @Synchronized
    fun clear() = answers.clear()
}

private val MARKS = Regex("\\p{M}")
private val NOT_PLAIN = Regex("[^a-z0-9]+")

/** For matching names: no capitals, accents or punctuation */
internal fun searchPlain(text: String?): String =
    java.text.Normalizer
        .normalize(text.orEmpty(), java.text.Normalizer.Form.NFKD)
        .replace(MARKS, "")
        .lowercase()
        .replace(NOT_PLAIN, " ")
        .trim()

/**
 * Up to 6 whole names for what was typed: the exact name first, then names starting with it, then names that have it.
 * Ben 2026-11-19: typing "Mulan" only offered "Mulan II", because the name that matched exactly was left out.
 */
internal fun suggestionsFor(
    query: String,
    names: List<String>,
): List<String> {
    val q = searchPlain(query)
    if (q.isEmpty()) return emptyList()
    val seen = mutableSetOf<String>()
    return names
        .map { it.trim() }
        .filter { it.isNotEmpty() && searchPlain(it).contains(q) && seen.add(searchPlain(it)) }
        .withIndex()
        .sortedBy { (i, n) -> suggestionRank(searchPlain(n), q) * 10_000 + i }
        .map { it.value }
        .take(6)
}

private fun suggestionRank(
    name: String,
    q: String,
): Int =
    when {
        name == q -> 0
        name.startsWith(q) -> 1
        else -> 2
    }

/** A book or manga to ask for ([have]: its id on Glowfin when it's already here) */
@Serializable
data class SearchReadAsk(
    val manga: Boolean,
    val id: String,
    val title: String,
    val author: String,
    val year: Int?,
    val cover: String?,
    val asked: String?,
    val have: String?,
) {
    val key get() = (if (manga) "manga-" else "book-") + id
}

/** Most books, and most manga, to ask for */
private const val READ_ASK_MAX = 30

/** A song or album from the music catalogue that can be asked for from search */
data class SearchMusicAsk(
    /** song or album */
    val kind: String,
    val id: Long,
    val title: String,
    val artist: String,
    val cover: String?,
    /** Words when it's already been asked for, like "Downloading, 40%" */
    val asked: String?,
    val albumId: Long,
    val albumTitle: String,
) {
    val key: String get() = "$kind-$id"
}

private const val MUSIC_ASK_SONGS = 12
private const val MUSIC_ASK_ALBUMS = 6

/** A game in the search results' Games door */
data class SearchGame(
    val key: String,
    val title: String,
    /** "NES", "Arcade", "Benflix game" */
    val kind: String,
    /** Where a Benflix game opens; null for your own games (they open on the Games page) */
    val destination: Destination? = null,
    val coverUrl: String? = null,
    val token: String? = null,
    val colors: List<androidx.compose.ui.graphics.Color> = emptyList(),
    val icon: Int? = null,
    /** Your own game on Tower */
    val romId: Int? = null,
)

/** True when this failure only happened because the search was stopped (often wrapped by the network library) */
internal fun Throwable.isCancellation(): Boolean {
    var e: Throwable? = this
    var depth = 0
    while (e != null && depth < 8) {
        if (e is CancellationException) return true
        e = e.cause
        depth++
    }
    return false
}

/** The Popular on Glowfin row on the TV's Search start */
private const val POPULAR_KEY = "search-popular"
private const val POPULAR_MAX = 14
