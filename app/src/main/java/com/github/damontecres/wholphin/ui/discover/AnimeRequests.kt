package com.github.damontecres.wholphin.ui.discover

import android.content.Context
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.focusGroup
import androidx.compose.foundation.gestures.LocalBringIntoViewSpec
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import androidx.tv.material3.ButtonDefaults
import androidx.tv.material3.ClickableSurfaceDefaults
import androidx.tv.material3.Text
import coil3.compose.AsyncImage
import com.github.damontecres.wholphin.data.ServerRepository
import com.github.damontecres.wholphin.data.model.DiscoverItem
import com.github.damontecres.wholphin.data.model.RequestStatus
import com.github.damontecres.wholphin.data.model.SeerrAvailability
import com.github.damontecres.wholphin.services.ANIME_FEELS
import com.github.damontecres.wholphin.services.AniListBrowseItem
import com.github.damontecres.wholphin.services.AniListLibraries
import com.github.damontecres.wholphin.services.AniListService
import com.github.damontecres.wholphin.services.AniListTagChoice
import com.github.damontecres.wholphin.services.AnimeAiringCard
import com.github.damontecres.wholphin.services.AnimeCard
import com.github.damontecres.wholphin.services.AnimeDiscover
import com.github.damontecres.wholphin.services.AnimeFeel
import com.github.damontecres.wholphin.services.AnimeSeasonPick
import com.github.damontecres.wholphin.services.DiskCache
import com.github.damontecres.wholphin.services.MalFacts
import com.github.damontecres.wholphin.services.NavigationManager
import com.github.damontecres.wholphin.services.SeerrService
import com.github.damontecres.wholphin.services.TowerNotReadyException
import com.github.damontecres.wholphin.services.freshOrKept
import com.github.damontecres.wholphin.ui.components.GlowRanked
import com.github.damontecres.wholphin.ui.components.LoadingPage
import com.github.damontecres.wholphin.ui.components.rankedLead
import com.github.damontecres.wholphin.ui.detail.discover.findAnimeInRequests
import com.github.damontecres.wholphin.ui.detail.discover.isExplicitAge
import com.github.damontecres.wholphin.ui.detail.discover.searchNameFor
import com.github.damontecres.wholphin.ui.detail.title.StripPart
import com.github.damontecres.wholphin.ui.nav.Destination
import com.github.damontecres.wholphin.ui.theme.BenflixColors
import com.github.damontecres.wholphin.ui.theme.BenflixShapes
import com.github.damontecres.wholphin.ui.theme.BenflixType
import com.github.damontecres.wholphin.ui.theme.Button
import com.github.damontecres.wholphin.ui.theme.GlowfinDisplayFont
import com.github.damontecres.wholphin.ui.theme.coverBorder
import com.github.damontecres.wholphin.ui.theme.coverLift
import com.github.damontecres.wholphin.ui.theme.coverScale
import com.github.damontecres.wholphin.ui.touch.rememberIsTv
import com.github.damontecres.wholphin.ui.tryRequestFocus
import com.github.damontecres.wholphin.ui.util.CoverRowMotion
import com.github.damontecres.wholphin.ui.util.LazyColumn
import com.github.damontecres.wholphin.ui.util.ScrollToTopBringIntoViewSpec
import com.github.damontecres.wholphin.ui.util.Surface
import com.github.damontecres.wholphin.ui.util.items
import com.github.damontecres.wholphin.ui.util.itemsIndexed
import com.github.damontecres.wholphin.ui.util.rememberStoppedOn
import com.github.damontecres.wholphin.ui.util.scrollAsOneBlock
import com.github.damontecres.wholphin.util.WholphinDispatchers
import com.github.damontecres.wholphin.util.launch
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.flow.updateAndGet
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import org.jellyfin.sdk.api.client.ApiClient
import org.jellyfin.sdk.api.client.extensions.userViewsApi
import org.jellyfin.sdk.model.serializer.UUIDSerializer
import timber.log.Timber
import java.time.Instant
import java.time.LocalDate
import java.time.YearMonth
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.format.TextStyle
import java.util.Locale
import javax.inject.Inject
import javax.inject.Singleton

/** One list on the anime tab: null items while it loads */
data class AnimeListState(
    val items: List<AnimeCard>? = null,
    val failed: Boolean = false,
    /** Tower's plain words when it has no copy yet ("Tower is getting these ready") */
    val note: String? = null,
)

/** What's already on Benflix, from the anime libraries (their AniList matches and their names) */
@Serializable
data class OwnedAnime(
    val ids: Set<Int>,
    val malIds: Set<Int>,
    val names: Set<String>,
    /** Benflix (2026-11-18): each show here, by "al:<AniList id>", "mal:<id>" and "n:<clean name>" */
    val shows: Map<String, OwnedShow> = emptyMap(),
    /** Ben 2026-12-08: everything on Glowfin, any library, by request key ("MOVIE-123" / "TV-456") */
    val library: Set<String> = emptySet(),
    /** Tower's anime id list: "al:<AniList id>" / "mal:<id>" -> its request key ("MOVIE-123" / "TV-456") */
    val mapped: Map<String, String> = emptyMap(),
) {
    /**
     * Ben 2026-12-08 (Sword Art Online Ordinal Scale had the yellow "not on Glowfin" dot, then opened on Watch
     * now): the same TMDB number the title page uses, checked against everything on Glowfin. Catches anime movies
     * in the Movies library or moved into their show's Specials, and names that don't match.
     */
    fun onGlowfin(
        aniListId: Int?,
        malId: Int?,
    ): Boolean =
        listOfNotNull(aniListId?.takeIf { it > 0 }?.let { "al:$it" }, malId?.takeIf { it > 0 }?.let { "mal:$it" })
            .any { k -> mapped[k]?.let { it in library } == true }

    fun has(card: AnimeCard): Boolean {
        if (card.id > 0 && card.id in ids) return true
        if (onGlowfin(card.id, card.malId)) return true
        if (card.malId?.let { it in malIds } == true) return true
        val cleaned = card.titles.map { AniListService.clean(it) }.filter { it.isNotEmpty() }
        if (cleaned.any { it in names }) return true
        if (baseNames(card.titles).any { it in names }) return true
        // A new season of a show that's here ("Show Season 2") counts as here
        return card.later && cleaned.any { t -> names.any { n -> n.length >= 5 && t.startsWith(n) } }
    }

    /** The same check for a Mix and match tags poster (later seasons are already folded into their first) */
    fun has(item: AniListBrowseItem): Boolean {
        if (item.id > 0 && item.id in ids) return true
        if (onGlowfin(item.id, null)) return true
        if (item.titles.map { AniListService.clean(it) }.any { it.isNotEmpty() && it in names }) return true
        // "Show Season 2" when "Show" is here (Ben 2026-11-18: Slime Season 2 showed up though Slime is here)
        return baseNames(item.titles).any { it in names }
    }

    /** The show on Benflix this poster belongs to, when it's here */
    fun showFor(item: AniListBrowseItem): OwnedShow? {
        if (item.id > 0) shows["al:${item.id}"]?.let { return it }
        item.titles
            .map { AniListService.clean(it) }
            .firstNotNullOfOrNull { n -> n.takeIf { it.isNotEmpty() }?.let { shows["n:$it"] } }
            ?.let { return it }
        return baseNames(item.titles).firstNotNullOfOrNull { shows["n:$it"] }
    }

    private fun baseNames(titles: List<String>) =
        titles
            .mapNotNull { AniListService.seasonBase(it) }
            .map { AniListService.clean(it) }
            .filter { it.length >= 3 }
}

/** One show on Benflix: its Jellyfin id and TMDB number (null when Jellyfin doesn't know it) */
@Serializable
data class OwnedShow(
    @Serializable(with = UUIDSerializer::class) val jellyfinId: java.util.UUID,
    val tmdb: Int?,
    val isSeries: Boolean,
)

/**
 * Benflix (Ben, 2026-11-16): what anime is already on Benflix, shared by the Anime tab and the Mix and match
 * tags page so neither shows what you already have. Looked up again after 10 minutes.
 */
@Singleton
class OwnedAnimeIndex
    @Inject
    constructor(
        private val api: ApiClient,
        private val serverRepository: ServerRepository,
        private val aniList: AniListService,
        private val aniListLibraries: AniListLibraries,
        private val libraryTmdb: com.github.damontecres.wholphin.services.BenflixLibraryTmdb,
        private val helper: com.github.damontecres.wholphin.services.GameLibraryClient,
        private val diskCache: DiskCache,
    ) {
        private val lock = Mutex()
        private val background = CoroutineScope(SupervisorJob() + WholphinDispatchers.IO)

        @Volatile
        private var cached: Pair<Long, OwnedAnime>? = null

        /** Whose list [cached] is: another profile never gets it */
        @Volatile
        private var cachedFor: java.util.UUID? = null

        suspend fun get(): OwnedAnime {
            val library = getLibrary()
            // Glowfin (S2): Tower's one list already names the MyAnimeList / AniList number of every anime that's here
            return library.copy(mapped = library.mapped + libraryTmdb.towerAnimeIds + idMap)
        }

        /**
         * The same for a page about to show its rows (Ben 2026-12-28: the Isekai Top 10 first had shows he already has).
         * What this app run knows is handed over at once, otherwise see [freshOrKept]. Follow it with [get] for the newest.
         */
        suspend fun soon(): OwnedAnime {
            val me = serverRepository.currentUser?.id
            cached?.takeIf { cachedFor == me }?.let { return it.second.copy(mapped = it.second.mapped + idMap) }
            return freshOrKept(background.async { get() }) { keptCopy(me) } ?: OwnedAnime(emptySet(), emptySet(), emptySet())
        }

        private suspend fun getLibrary(): OwnedAnime =
            lock.withLock {
                val me = serverRepository.currentUser?.id
                if (cachedFor != me) {
                    cached = null
                    cachedFor = me
                }
                cached?.takeIf { System.currentTimeMillis() - it.first < 10 * 60_000 }?.let { return@withLock it.second }
                coroutineScope {
                    val everything =
                        async {
                            try {
                                libraryTmdb.keys().keys
                            } catch (ex: CancellationException) {
                                throw ex
                            } catch (ex: Exception) {
                                emptySet()
                            }
                        }
                    val anime = load()
                    val library = everything.await()
                    val before = if (anime == null || library.isEmpty()) cached?.second ?: keptCopy(me) else null
                    val found =
                        (anime ?: before ?: OwnedAnime(emptySet(), emptySet(), emptySet()))
                            .copy(library = library.ifEmpty { before?.library.orEmpty() })
                    // (half an answer is used, but asked for again next time)
                    if (anime != null && library.isNotEmpty()) {
                        val whole = found.copy(mapped = libraryTmdb.towerAnimeIds)
                        cached = System.currentTimeMillis() to whole
                        diskCache.write(keptName(me), OwnedAnime.serializer(), whole)
                    }
                    found
                }
            }

        private fun keptName(user: java.util.UUID?) = "anime-on-glowfin-$user"

        private suspend fun keptCopy(user: java.util.UUID?): OwnedAnime? =
            withContext(WholphinDispatchers.IO) { diskCache.read(keptName(user), OwnedAnime.serializer(), Long.MAX_VALUE) }

        /** "al:1" / "mal:5" -> "MOVIE-123" / "TV-456", from Tower's anime id list; kept while the app runs */
        private val idMap = java.util.concurrent.ConcurrentHashMap<String, String>()
        private val askedIds =
            java.util.concurrent.ConcurrentHashMap
                .newKeySet<String>()

        private val mapping = Mutex()

        /**
         * Asks Tower which TMDB title each of these anime is (100 at a time, each id once), so a row can leave out
         * what's on Glowfin even when its name doesn't match. Returns everything known so far. One at a time: a row
         * whose anime another row is already asking about waits for that answer instead of going on without it.
         */
        suspend fun mapIds(
            aniListIds: Collection<Int>,
            malIds: Collection<Int>,
        ): Map<String, String> = mapping.withLock { askTower(aniListIds, malIds) }

        private suspend fun askTower(
            aniListIds: Collection<Int>,
            malIds: Collection<Int>,
        ): Map<String, String> {
            val al = aniListIds.filter { it > 0 && askedIds.add("al:$it") }.distinct()
            val mal = malIds.filter { it > 0 && askedIds.add("mal:$it") }.distinct()
            val chunks = maxOf((al.size + 99) / 100, (mal.size + 99) / 100)
            for (i in 0 until chunks) {
                val a = al.drop(i * 100).take(100)
                val m = mal.drop(i * 100).take(100)
                val query =
                    listOfNotNull(
                        a.takeIf { it.isNotEmpty() }?.let { "anilist=" + it.joinToString(",") },
                        m.takeIf { it.isNotEmpty() }?.let { "mal=" + it.joinToString(",") },
                    ).joinToString("&")
                try {
                    val answer = helper.getJson("/api/anime/tmdb?$query")
                    listOf("anilist" to "al", "mal" to "mal").forEach { (field, prefix) ->
                        val found = answer.optJSONObject(field) ?: return@forEach
                        found.keys().forEach { id ->
                            requestKey(found.optString(id))?.let { idMap["$prefix:$id"] = it }
                        }
                    }
                } catch (ex: CancellationException) {
                    a.forEach { askedIds.remove("al:$it") }
                    m.forEach { askedIds.remove("mal:$it") }
                    throw ex
                } catch (ex: Exception) {
                    // Tower didn't answer: names still work, and these are asked again next time
                    a.forEach { askedIds.remove("al:$it") }
                    m.forEach { askedIds.remove("mal:$it") }
                    Timber.w(ex, "Tower's anime id list didn't answer")
                }
            }
            return HashMap(idMap)
        }

        private fun requestKey(tower: String): String? {
            val tmdb = tower.substringAfter(':', "").toIntOrNull() ?: return null
            return when (tower.substringBefore(':')) {
                "movie" -> "MOVIE-$tmdb"
                "tv" -> "TV-$tmdb"
                else -> null
            }
        }

        private suspend fun load(): OwnedAnime? =
            try {
                val userId = serverRepository.currentUser?.id ?: return null
                val libraries =
                    api.userViewsApi
                        .getUserViews(userId = userId)
                        .content.items
                        .filter { it.name?.contains("anime", ignoreCase = true) == true }
                        .map { it.id }
                val ids = mutableSetOf<Int>()
                val malIds = mutableSetOf<Int>()
                val names = mutableSetOf<String>()
                val shows = mutableMapOf<String, OwnedShow>()
                libraries.forEach { lib ->
                    val dtos = aniListLibraries.titlesIn(lib, userId)
                    val showOf =
                        dtos.associate { dto ->
                            dto.id to
                                OwnedShow(
                                    jellyfinId = dto.id,
                                    tmdb = dto.providerIds?.get("Tmdb")?.toIntOrNull(),
                                    isSeries = dto.type == org.jellyfin.sdk.model.api.BaseItemKind.SERIES,
                                )
                        }
                    aniList.knownIndex(lib).forEach { (jellyfinId, e) ->
                        if (e.id > 0) {
                            ids += e.id
                            showOf[jellyfinId]?.let { shows.putIfAbsent("al:${e.id}", it) }
                        }
                        e.malId?.takeIf { it > 0 }?.let { malIds += it }
                    }
                    dtos.forEach { dto ->
                        val show = showOf.getValue(dto.id)
                        listOfNotNull(dto.name, dto.originalTitle)
                            .map { AniListService.clean(it) }
                            .filter { it.isNotEmpty() }
                            .forEach {
                                names += it
                                shows.putIfAbsent("n:$it", show)
                            }
                        dto.providerIds
                            ?.get("AniList")
                            ?.toIntOrNull()
                            ?.let {
                                ids += it
                                shows.putIfAbsent("al:$it", show)
                            }
                        dto.providerIds
                            ?.get("MyAnimeList")
                            ?.toIntOrNull()
                            ?.let { malIds += it }
                    }
                }
                OwnedAnime(ids, malIds, names, shows)
            } catch (ex: CancellationException) {
                throw ex
            } catch (ex: Exception) {
                Timber.w(ex, "Anime Requests: couldn't list what's already on Benflix")
                null
            }
    }

/** The numbers a card goes by: "al:<AniList id>" and "mal:<MyAnimeList id>" */
private fun AnimeCard.numbers(): List<String> =
    listOfNotNull(id.takeIf { it > 0 }?.let { "al:$it" }, malId?.takeIf { it > 0 }?.let { "mal:$it" })

/**
 * What was hidden with "Hide this" (Ben 2026-12-27: it did nothing on Anime). Hidden titles are kept by their request key
 * ("TV-456"), which an anime cover doesn't carry, so its numbers are looked up in what Tower knows and in what was found
 * when the cover was opened.
 */
internal class HiddenAnime(
    private val hidden: Set<String>,
    private val mapped: Map<String, String> = emptyMap(),
    private val found: Map<String, String> = emptyMap(),
) {
    fun has(card: AnimeCard): Boolean = hidden.isNotEmpty() && card.numbers().any { mapped[it] in hidden || found[it] in hidden }
}

@HiltViewModel
class AnimeRequestsViewModel
    @Inject
    constructor(
        @param:ApplicationContext private val context: Context,
        private val discover: AnimeDiscover,
        private val aniList: AniListService,
        private val ownedIndex: OwnedAnimeIndex,
        private val seerrService: SeerrService,
        private val helper: com.github.damontecres.wholphin.services.GameLibraryClient,
        val navigationManager: NavigationManager,
    ) : ViewModel() {
        private val _lists = MutableStateFlow<Map<String, AnimeListState>>(emptyMap())
        val lists: StateFlow<Map<String, AnimeListState>> = _lists

        private val _week = MutableStateFlow<List<AnimeAiringCard>?>(null)
        val week: StateFlow<List<AnimeAiringCard>?> = _week
        private val _weekFailed = MutableStateFlow(false)
        val weekFailed: StateFlow<Boolean> = _weekFailed
        private val _weekNote = MutableStateFlow<String?>(null)
        val weekNote: StateFlow<String?> = _weekNote

        private val _dubs = MutableStateFlow<Set<Int>?>(null)

        /** MyAnimeList numbers with an English dub (null while it loads, empty if it couldn't be had) */
        val dubs: StateFlow<Set<Int>?> = _dubs

        private val _owned = MutableStateFlow(OwnedAnime(emptySet(), emptySet(), emptySet()))
        val owned: StateFlow<OwnedAnime> = _owned

        private val _catalog = MutableStateFlow<List<AniListTagChoice>>(emptyList())

        /** AniList's live tag list, so feels and tag buttons AniList no longer has are hidden */
        val catalog: StateFlow<List<AniListTagChoice>> = _catalog

        private val _found =
            MutableStateFlow(
                prefs()
                    .getStringSet(FOUND_KEY, emptySet())
                    .orEmpty()
                    .associate { it.substringBefore('=') to it.substringAfter('=') },
            )

        /**
         * The request key each opened cover turned out to be, by its AniList and MyAnimeList numbers, for the ones Tower's
         * list doesn't know. Kept on this device, so what was hidden stays hidden.
         */
        val found: StateFlow<Map<String, String>> = _found

        private fun prefs() = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)

        private fun keepFound(
            card: AnimeCard,
            item: DiscoverItem,
        ) {
            val key = item.requestKey()
            val new = card.numbers().filter { _owned.value.mapped[it] != key && _found.value[it] != key }
            if (new.isEmpty()) return
            val all = _found.updateAndGet { it + new.associateWith { key } }
            prefs().edit().putStringSet(FOUND_KEY, all.mapTo(HashSet()) { "${it.key}=${it.value}" }).apply()
        }

        private val _opening = MutableStateFlow<Int?>(null)
        val opening: StateFlow<Int?> = _opening

        /** Ben 2026-12-28: no row shows before this is in, so what's already here never comes up first and then goes */
        private val ownedReady = viewModelScope.async(WholphinDispatchers.IO) { putOwned(ownedIndex.soon()) }

        init {
            viewModelScope.launch(WholphinDispatchers.IO) { _dubs.value = discover.dubbed() }
            viewModelScope.launch(WholphinDispatchers.IO) { _catalog.value = aniList.tagCatalog() }
            viewModelScope.launch(WholphinDispatchers.IO) {
                ownedReady.await()
                putOwned(ownedIndex.get())
            }
        }

        private fun putOwned(got: OwnedAnime) = _owned.update { got.copy(mapped = it.mapped + got.mapped) }

        /** Ben 2026-12-08: learns each card's TMDB title (a few seconds at most) so ones on Glowfin stay out */
        private suspend fun mapCards(cards: List<AnimeCard>) {
            ownedReady.await()
            if (cards.isEmpty()) return
            val known =
                kotlinx.coroutines.withTimeoutOrNull(6_000) {
                    ownedIndex.mapIds(cards.map { it.id }, cards.mapNotNull { it.malId })
                } ?: return
            _owned.update { it.copy(mapped = it.mapped + known) }
        }

        fun load(
            ask: AnimeDiscover.Ask,
            again: Boolean = false,
        ) {
            val now = _lists.value[ask.key]
            // Already here (or on its way); one that failed is tried again
            if (now != null && (now.items == null || (!now.failed && !again))) return
            _lists.update { it + (ask.key to AnimeListState()) }
            viewModelScope.launch(WholphinDispatchers.IO) {
                val state =
                    try {
                        AnimeListState(discover.list(ask).also { mapCards(it) })
                    } catch (ex: CancellationException) {
                        throw ex
                    } catch (ex: Exception) {
                        Timber.w(ex, "Anime list %s didn't load", ask.key)
                        AnimeListState(emptyList(), failed = true, note = (ex as? TowerNotReadyException)?.message)
                    }
                _lists.update { it + (ask.key to state) }
            }
        }

        fun loadWeek(again: Boolean = false) {
            if (_week.value != null && !again) return
            _week.value = null
            _weekFailed.value = false
            viewModelScope.launch(WholphinDispatchers.IO) {
                try {
                    _week.value = discover.thisWeek().also { w -> mapCards(w.map { it.card }) }
                } catch (ex: CancellationException) {
                    throw ex
                } catch (ex: Exception) {
                    Timber.w(ex, "Anime calendar didn't load")
                    _weekNote.value = (ex as? TowerNotReadyException)?.message
                    _weekFailed.value = true
                    _week.value = emptyList()
                }
            }
        }

        fun seasonAsk(pick: AnimeSeasonPick) = discover.seasonAsk(pick)

        val topAsk get() = discover.topAsk
        val upcomingAsk get() = discover.upcomingAsk
        val trendingAsk get() = discover.trendingAsk
        val malTrendingAsk get() = discover.malTrendingAsk
        val kitsuTrendingAsk get() = discover.kitsuTrendingAsk
        val gemsAsk get() = discover.gemsAsk
        val finishedAsk get() = discover.finishedAsk
        val moviesAsk get() = discover.moviesAsk

        fun nextAsk() = discover.nextSeasonAsk()

        fun feelAsk(feel: AnimeFeel) = discover.feelAsk(feel, _catalog.value)

        /**
         * Finds [card] in Requests (AniList and Requests don't share numbers), then opens its request page,
         * or hands it to [then] (Ask, or the hold-down menu).
         */
        fun open(
            card: AnimeCard,
            then: ((DiscoverItem) -> Unit)? = null,
        ) {
            if (_opening.value != null) return
            _opening.value = card.id
            viewModelScope.launch(WholphinDispatchers.IO) {
                val found =
                    try {
                        findAnimeInRequests(
                            seerrService,
                            card.titles,
                            card.year,
                            card.isMovie,
                            anilistId = card.id.takeIf { it > 0 },
                            malId = card.idMal ?: (-card.id).takeIf { it > 0 },
                            helper = helper,
                        )
                    } catch (ex: CancellationException) {
                        throw ex
                    } catch (ex: Exception) {
                        Timber.w(ex, "Could not find %s in Requests", card.title)
                        null
                    }
                if (found != null) keepFound(card, found)
                withContext(WholphinDispatchers.Main) {
                    _opening.value = null
                    if (found != null) {
                        if (then != null) then(found) else navigationManager.navigateTo(found.destination)
                    } else {
                        // Benflix (Ben, 2026-11-18): never a dead end. Search shows it with everything to ask for
                        navigationManager.navigateTo(Destination.Search(searchNameFor(card.titles)))
                    }
                }
            }
        }

        /**
         * Find it or ask for it (Ben 2026-12-12): OK on a TV. Something that isn't on Glowfin goes to [menu] (the ask
         * panel on the right) instead of loading its page; something already here still opens.
         */
        fun openOrAsk(
            card: AnimeCard,
            menu: (DiscoverItem) -> Unit,
        ) = open(card) { found ->
            if (found.availability == SeerrAvailability.AVAILABLE || found.jellyfinItemId != null) {
                navigationManager.navigateTo(found.destination)
            } else {
                menu(found)
            }
        }

        private companion object {
            const val PREFS = "benflix_requests_anime"
            const val FOUND_KEY = "found"
        }
    }

/**
 * Find it or ask for it (Ben 2026-12-12): the asks that are still on their way, by plain name, so the Anime tab's
 * covers can say Asked or Coming like every other tab (they come from MyAnimeList, which knows nothing of asks).
 */
internal object AnimeAsks {
    val labels = MutableStateFlow<Map<String, RqLabel>>(emptyMap())

    fun from(entries: List<RequestEntry>?): Map<String, RqLabel> =
        entries
            .orEmpty()
            .mapNotNull { e ->
                val name =
                    e.item
                        ?.title
                        ?.let(::plainAskTitle)
                        ?.takeIf { it.isNotEmpty() } ?: return@mapNotNull null
                val label =
                    when {
                        e.available -> null
                        e.status == RequestStatus.PENDING -> RqLabels.asked
                        e.status == RequestStatus.APPROVED -> RqLabels.coming
                        else -> null
                    }
                label?.let { name to it }
            }.toMap()
}

/** Top 10 out now (Ben 2026-12-23): a movie only counts with a digital or disc day that has come (Tower looks it up) */
internal fun AnimeCard.outNow(today: LocalDate = LocalDate.now()): Boolean =
    status != "NOT_YET_RELEASED" && (!isMovie || (!cinema && outOn?.let(::cardDay)?.isAfter(today) == false))

/** When an anime that isn't out yet starts: "Out Jan 6", "Out Jan '27", "Out in 2027", "In cinemas"; null = it's out */
internal fun AnimeCard.waitLabel(today: LocalDate = LocalDate.now()): RqLabel? {
    val text = outOn ?: return null
    val day = cardDay(text)
    val waiting = status == "NOT_YET_RELEASED"
    return when {
        cinema && day != null && day.isAfter(today) -> RqLabels.cinemas(day)
        cinema && waiting -> partDate(text)
        cinema -> RqLabels.inCinemas
        day != null -> if (day.isAfter(today)) RqLabels.out(day) else null
        waiting -> partDate(text)
        else -> null
    }
}

/** A start date with only its month or year known, or none at all */
private fun partDate(text: String): RqLabel {
    val month = runCatching { YearMonth.parse(text) }.getOrNull()
    return when {
        month != null -> RqLabels.words("Out ${month.format(MONTH)}")
        text.length == 4 -> RqLabels.words("Out in $text")
        else -> RqLabels.noDate
    }
}

private val MONTH = DateTimeFormatter.ofPattern("MMM ''yy", Locale.getDefault())

private fun cardDay(text: String): LocalDate? = text.takeIf { it.length == 10 }?.let { runCatching { LocalDate.parse(it) }.getOrNull() }

internal fun plainAskTitle(name: String): String = name.lowercase().filter { it.isLetterOrDigit() }

/** One row on the Anime tab */
private class AnimeRowSpec(
    val key: String,
    val title: String,
    val note: String?,
    val ask: AnimeDiscover.Ask,
    val ranked: Boolean = false,
    val keep: ((AnimeCard) -> Boolean)? = null,
    /** More lists that say the same thing, dealt into this row in turn */
    val also: List<AnimeDiscover.Ask> = emptyList(),
) {
    val asks: List<AnimeDiscover.Ask> get() = listOf(ask) + also

    fun copyKeep(keep: (AnimeCard) -> Boolean) = AnimeRowSpec(key, title, note, ask, ranked, keep, also)
}

/** Everything a row's lists have so far, one from each in turn and each anime once; null while there is nothing yet */
private fun animeAll(
    spec: AnimeRowSpec,
    lists: Map<String, AnimeListState>,
): List<AnimeCard>? {
    val loaded = spec.asks.mapNotNull { lists[it.key]?.items }
    if (loaded.isEmpty() || (loaded.all { it.isEmpty() } && loaded.size < spec.asks.size)) return null
    if (loaded.size == 1) return loaded.first()
    val seen = HashSet<Int>()
    return (0 until loaded.maxOf { it.size })
        .flatMap { i -> loaded.mapNotNull { it.getOrNull(i) } }
        .filter { card -> seen.add(card.malId?.let { -it } ?: card.id) }
}

/**
 * The page of one word (Action, Isekai...): its list, dealt into rows so each anime is there once. The list comes with the
 * most watched first.
 */
private fun dealFeel(
    feel: AnimeFeel,
    ask: AnimeDiscover.Ask,
    lists: Map<String, AnimeListState>,
    owned: OwnedAnime,
    hidden: HiddenAnime,
): List<AnimeRowSpec> {
    val name = feel.name
    val top = AnimeRowSpec("feel-$name-top", "Top 10 in $name", null, ask, ranked = true)
    val cards = animeShown(top, lists, owned, hidden)
    // (still loading, or it didn't load: the first row says so)
    if (cards.isEmpty()) return listOf(top)
    val newest = LocalDate.now().year - 1
    val left = cards.drop(10).toMutableList()

    fun deal(which: (AnimeCard) -> Boolean): Set<Int> {
        val taken = left.filter(which)
        left.removeAll(taken)
        return taken.mapTo(HashSet()) { it.id }
    }
    val best = cards.take(10).mapTo(HashSet()) { it.id }
    val fresh = deal { (it.year ?: 0) >= newest }
    val movies = deal { it.isMovie }
    val loved = deal { (it.malScore ?: it.score?.let { s -> s / 10.0 } ?: 0.0) >= LOVED }
    val more = deal { true }
    return listOf(
        top.copyKeep { it.id in best },
        AnimeRowSpec("feel-$name-new", "New in $name", null, ask, keep = { it.id in fresh }),
        AnimeRowSpec("feel-$name-loved", "Scores of 8 and up", null, ask, keep = { it.id in loved }),
        AnimeRowSpec("feel-$name-movies", "$name movies", null, ask, keep = { it.id in movies }),
        AnimeRowSpec("feel-$name-more", "More $name", null, ask, keep = { it.id in more }),
    ).filter { row -> cards.any { row.keep?.invoke(it) != false } }
}

private const val LOVED = 8.0

/** What a row shows: not what is on Glowfin already or was hidden, and never hentai */
private fun animeShown(
    spec: AnimeRowSpec,
    lists: Map<String, AnimeListState>,
    owned: OwnedAnime,
    hidden: HiddenAnime,
): List<AnimeCard> =
    animeAll(spec, lists)
        .orEmpty()
        .filter { spec.keep?.invoke(it) != false && !owned.has(it) && !hidden.has(it) && !isExplicitAge(it.age) }
        .distinctBy { it.id }

/**
 * Where the remote goes after "Hide this": the cover that moved into the hidden one's place. Without it the remote has
 * nothing to stand on and jumps to the top of the page.
 */
private class HideSpot {
    /** The cover the remote is on: its row and its place in it. Not state, so moving along a row redraws nothing. */
    var row: String? = null
    var place = 0

    /** The title the panel was opened for, and where the remote was */
    var asked: Pair<String, Pair<String, Int>>? = null

    /** The row and place to go to, while it is on its way there */
    var goTo by mutableStateOf<Pair<String, Int>?>(null)
    val requester = FocusRequester()

    fun on(
        row: String,
        place: Int,
    ) {
        this.row = row
        this.place = place
        if (goTo == row to place) goTo = null
    }

    /** For the cover at [place] of [count] in [row] */
    fun mark(
        row: String,
        place: Int,
        count: Int,
    ): Modifier {
        val to = goTo ?: return Modifier
        val here = to.first == row && place == to.second.coerceAtMost(count - 1)
        return if (here) Modifier.focusRequester(requester).focusGroup() else Modifier
    }
}

private const val HIDE_FOCUS_TRIES = 8
private const val HIDE_FOCUS_WAIT_MS = 60L

/**
 * Benflix: the Requests > Anime tab. Glowfin new look (Ben approved 2026-11-22): it lands straight on a row, like
 * Movies and Shows. On TV the art of the anime you're on (its AniList banner) fills the page and the top describes
 * it. Rows: Top 10 out now, Top 10 not out yet (Ben 2026-12-23), This season, This week in anime, Trending on
 * AniList, Trending on MyAnimeList (Ben asked for both), a Moods pill row with the picked mood's row under it, Mix and match tags, Finished and dubbed,
 * Hidden gems, Anime movies, Coming next season and Last season. Shows already on Glowfin are left out.
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
internal fun AnimeShelf(
    isTv: Boolean,
    onAsk: (DiscoverItem) -> Unit,
    onMenu: (DiscoverItem) -> Unit,
    /** Request keys hidden with "Hide this" */
    hiddenKeys: Set<String>,
    modifier: Modifier = Modifier,
    top: Dp = 0.dp,
    viewModel: AnimeRequestsViewModel = hiltViewModel(),
) {
    val nowSeason = remember { AnimeSeasonPick.now() }
    val catalog by viewModel.catalog.collectAsState()
    val dubState by viewModel.dubs.collectAsState()
    val week by viewModel.week.collectAsState()
    val owned by viewModel.owned.collectAsState()
    val lists by viewModel.lists.collectAsState()
    val found by viewModel.found.collectAsState()
    val hidden = remember(hiddenKeys, owned, found) { HiddenAnime(hiddenKeys, owned.mapped, found) }
    val feels =
        remember(catalog) {
            ANIME_FEELS.filter { f -> catalog.isEmpty() || f.tags.all { AniListService.resolveName(it, catalog) != null } }
        }
    var feelName by rememberSaveable { mutableStateOf<String?>(null) }
    val feel = feels.firstOrNull { it.name == feelName }
    BrowseWords(
        listOf(BrowseWord(EVERYTHING, on = feel == null) { feelName = null }) +
            feels.map { f -> BrowseWord(f.name, on = f.name == feel?.name) { feelName = f.name } } +
            BrowseWord(MORE_CHOICES, on = false) { viewModel.navigationManager.navigateTo(Destination.AnimeGenres(emptyList())) },
    )
    LaunchedEffect(Unit) { viewModel.loadWeek() }
    val dubs = dubState
    val firstRows =
        remember(nowSeason) {
            listOf(
                AnimeRowSpec(
                    "top",
                    TOP_OUT_NOW,
                    "MyAnimeList's top anime airing now",
                    viewModel.topAsk,
                    ranked = true,
                    keep = { it.outNow() },
                ),
                AnimeRowSpec(
                    "upcoming",
                    TOP_NOT_OUT,
                    "MyAnimeList's most wanted",
                    viewModel.upcomingAsk,
                    ranked = true,
                ),
            )
        }
    val seasonRows =
        remember(nowSeason) {
            listOf(AnimeRowSpec("season", "This season", "${nowSeason.label} · airing now", viewModel.seasonAsk(nowSeason)))
        }
    // Ben 2026-12-26: the three Trending rows (AniList, MyAnimeList, Kitsu) are one, MyAnimeList's first
    val trendRow =
        remember {
            AnimeRowSpec(
                "trending",
                "Trending",
                "On MyAnimeList, AniList and Kitsu",
                viewModel.malTrendingAsk,
                also = listOf(viewModel.trendingAsk, viewModel.kitsuTrendingAsk),
            )
        }
    val laterRows =
        remember(nowSeason, dubs) {
            listOfNotNull(
                if (!dubs.isNullOrEmpty()) {
                    AnimeRowSpec(
                        "dubbed",
                        "Finished and dubbed",
                        "Every episode out, with English voices",
                        viewModel.finishedAsk,
                        keep = { c -> c.malId?.let { it in dubs } == true },
                    )
                } else {
                    null
                },
                AnimeRowSpec("gems", "Hidden gems", "Scores of 8 and up that few people have found", viewModel.gemsAsk),
                AnimeRowSpec("movies", "Anime movies", null, viewModel.moviesAsk),
                AnimeRowSpec("next", "Coming next season", nowSeason.next().label, viewModel.nextAsk()),
                AnimeRowSpec("last", "Last season", nowSeason.previous().label, viewModel.seasonAsk(nowSeason.previous())),
            )
        }
    // A word over the covers fills the whole page with that kind (Ben 2026-12-27: "Isekai does nothing")
    val feelAsk = remember(feel, catalog) { feel?.let { viewModel.feelAsk(it) } }
    LaunchedEffect(feelAsk) { feelAsk?.let { viewModel.load(it) } }
    val feelRows =
        remember(feel, feelAsk, lists, owned, hidden) {
            if (feel == null || feelAsk == null) emptyList() else dealFeel(feel, feelAsk, lists, owned, hidden)
        }
    // Ben 2026-12-08 (TV: only the first rows showed, the rest took a minute or more): every row starts loading as the
    // page opens, all at once, instead of one by one as you scroll to it (a row still spinning can't be moved past)
    LaunchedEffect(firstRows, seasonRows, trendRow, laterRows) {
        (firstRows + seasonRows + trendRow + laterRows).flatMap { it.asks }.forEach { viewModel.load(it) }
    }

    // The anime the top describes: follows focus once you've stopped on a cover for a moment
    val focused = remember { mutableStateOf<OnAnime?>(null) }
    val litRow = remember { LitRow() }
    val shown = rememberStoppedOn(focused, SHOW_DELAY_MS)
    val firstCard =
        (if (feel != null) feelRows else firstRows + seasonRows).firstNotNullOfOrNull { spec ->
            lists[spec.ask.key]?.items?.firstOrNull { spec.keep?.invoke(it) != false && !owned.has(it) && !hidden.has(it) }
        }
    val first = firstCard?.let { OnAnime(it) }
    val described = { shown.value ?: first }
    // The rows further down leave out what the two Top 10s already show
    val topIds =
        remember(lists, owned, hidden) {
            // Crash fix 2026-12-07: find rows by their key, never by a fixed place in a list (rows come and go)
            firstRows
                .filter { it.ranked }
                .flatMap { spec ->
                    lists[spec.ask.key]
                        ?.items
                        .orEmpty()
                        .filter { spec.keep?.invoke(it) != false && !owned.has(it) && !hidden.has(it) }
                        .distinctBy { it.id }
                        .take(10)
                }.flatMap { listOfNotNull(it.id, it.malId?.let { m -> -m }) }
                .toSet()
        }
    val spot = remember { HideSpot() }
    val onFocus: (AnimeCard, String, Int) -> Unit = { card, row, place ->
        focused.value = OnAnime(card)
        spot.on(row, place)
    }
    val onPanel: (DiscoverItem) -> Unit = { item ->
        spot.asked = spot.row?.let { item.requestKey() to (it to spot.place) }
        onMenu(item)
    }
    LaunchedEffect(hiddenKeys) {
        val (key, place) = spot.asked ?: return@LaunchedEffect
        if (!isTv || key !in hiddenKeys) return@LaunchedEffect
        spot.asked = null
        spot.goTo = place
        // (the panel is still closing, so it is asked for a few times)
        repeat(HIDE_FOCUS_TRIES) {
            delay(HIDE_FOCUS_WAIT_MS)
            if (spot.goTo == null) return@LaunchedEffect
            spot.requester.tryRequestFocus("hide")
        }
        spot.goTo = null
    }

    BoxWithConstraints(modifier.fillMaxSize()) {
        val page = maxWidth
        Column(Modifier.fillMaxSize().padding(top = if (isTv) 0.dp else top)) {
            if (isTv) {
                RequestTop(page = page, top = top, picture = { described()?.picture }) { place ->
                    val card = described()?.card
                    if (card != null) {
                        RequestTopText(
                            title = card.title,
                            facts =
                                listOfNotNull(
                                    if (card.isMovie) "Anime movie" else "Anime",
                                    card.year?.toString(),
                                    card.episodes?.takeIf { it > 0 && !card.isMovie }?.let { "$it episodes" },
                                    card.age,
                                    dubWord(card, dubs),
                                ).joinToString(" · "),
                            tags =
                                listOfNotNull(
                                    if (
                                        com.github.damontecres.wholphin.ui.detail.discover
                                            .isAdultAge(card.age)
                                    ) {
                                        RqTag(RqTagKind.PROBLEM, "Adult")
                                    } else {
                                        null
                                    },
                                    card.waitLabel()?.let { RqTag(RqTagKind.OUT_LATER, it.words) }
                                        ?: RqTag(RqTagKind.NOT_YET, "Not on Glowfin yet"),
                                    card.airingLine?.let { RqTag(RqTagKind.ON_WAY, "Airing now · $it") },
                                ),
                            story = card.story,
                            modifier = place,
                            // Calm R6: a MyAnimeList score shows as the MAL mark and its number.
                            // Ben 2026-12-05: MyAnimeList first, then AniList (both when known)
                            scores =
                                if (card.id < 0) {
                                    listOfNotNull(card.scoreText?.let { StripPart("mal", it) })
                                } else {
                                    listOfNotNull(
                                        card.malScore?.let { StripPart("mal", MalFacts.text(it)) },
                                        card.scoreText?.let { StripPart("anilist", it) },
                                    )
                                },
                        )
                    }
                }
            }
            val defaultSpec = LocalBringIntoViewSpec.current
            val toTop = remember { ScrollToTopBringIntoViewSpec(0f) }
            val skipTop: (AnimeCard) -> Boolean = { c ->
                val mal = c.malId
                c.id !in topIds && (mal == null || -mal !in topIds)
            }
            // The calendar stands after This season
            val before = if (feel != null) feelRows else firstRows + seasonRows.map { it.copyKeep(skipTop) }
            val after = if (feel != null) emptyList() else listOf(trendRow.copyKeep(skipTop)) + laterRows
            val list = rememberLazyListState()
            BackToTop(feel?.name, list)
            val head = LocalBrowseHead.current
            val wall =
                rememberWall(list) { key ->
                    val order = before.map { it.key } + "week" + after.map { it.key }
                    order.indexOf(key) + if (isTv) 0 else 1
                }
            val open = (before + after).firstOrNull { it.key == wall.open }
            CompositionLocalProvider(LocalBringIntoViewSpec provides if (isTv) toTop else defaultSpec) {
                LazyColumn(
                    state = list,
                    verticalArrangement = Arrangement.spacedBy(if (isTv) 18.dp else 14.dp),
                    contentPadding = PaddingValues(top = 6.dp, bottom = 48.dp),
                    modifier = Modifier.fillMaxWidth().weight(1f).onFocusChanged { if (!it.hasFocus) litRow.leave() },
                ) {
                    fun rows(list: List<AnimeRowSpec>) {
                        items(list, key = { "anrow-${it.key}" }) { spec ->
                            CompositionLocalProvider(LocalBringIntoViewSpec provides defaultSpec) {
                                DimmedRow(spec.key, litRow, Modifier.wallRow(wall, spec.key)) {
                                    AnimeRow(spec, isTv, viewModel, hidden, spot, onPanel, onFocus, onAll = { wall.show(spec.key) })
                                }
                            }
                        }
                    }
                    if (open != null) {
                        val covers = animeShown(open, lists, owned, hidden)
                        coverWall(wall, open.title, covers, isTv) { card, place ->
                            val at = covers.indexOf(card)
                            Box(place.then(spot.mark(open.key, at, covers.size)).focusGroup()) {
                                AnimeCover(card, isTv, viewModel, onPanel, onFocus = { onFocus(it, open.key, at) })
                            }
                        }
                        return@LazyColumn
                    }
                    browseHeadItem(head, isTv)
                    rows(before)
                    if (feel == null) {
                        item(key = "anrow-week") {
                            CompositionLocalProvider(LocalBringIntoViewSpec provides defaultSpec) {
                                DimmedRow("week", litRow) { AnimeWeekRow(week, isTv, viewModel, hidden, spot, onAsk, onFocus, onPanel) }
                            }
                        }
                    }
                    rows(after)
                }
            }
        }
    }
}

/** One anime row: its name (with how many are already on Glowfin) and the covers, loaded when it comes on screen */
@Composable
private fun AnimeRow(
    spec: AnimeRowSpec,
    isTv: Boolean,
    viewModel: AnimeRequestsViewModel,
    hidden: HiddenAnime,
    spot: HideSpot,
    onMenu: (DiscoverItem) -> Unit,
    /** The cover, its row and its place in it */
    onFocus: (AnimeCard, String, Int) -> Unit,
    onAll: () -> Unit,
) {
    LaunchedEffect(spec.ask.key) { spec.asks.forEach { viewModel.load(it) } }
    val lists by viewModel.lists.collectAsState()
    val owned by viewModel.owned.collectAsState()
    val state = lists[spec.ask.key]
    val all = animeAll(spec, lists)?.let { l -> spec.keep?.let { l.filter(it) } ?: l }
    val shown = if (all == null) null else animeShown(spec, lists, owned, hidden)
    val here = all.orEmpty().count { owned.has(it) }
    val line = listOfNotNull(spec.note, if (here > 0) "$here already on Glowfin" else null).joinToString(" · ")
    val width = 104.dp
    Column(Modifier.fillMaxWidth().scrollAsOneBlock()) {
        AnimeRowName(spec.title, line)
        when {
            shown == null -> {
                Box(Modifier.fillMaxWidth().height(width * 1.5f + 40.dp)) {
                    LoadingPage(Modifier.fillMaxSize(), focusEnabled = false)
                }
            }

            state?.failed == true && shown.isEmpty() -> {
                LoadFailed(
                    state.note ?: "These didn't load. ${spec.ask.source} may be busy.",
                    onRetry = { spec.asks.forEach { viewModel.load(it, again = true) } },
                )
            }

            shown.isEmpty() -> {
                Text(
                    if (here > 0) "You already have all of these on Glowfin." else "Nothing here right now.",
                    fontSize = BenflixType.body,
                    color = BenflixColors.Muted,
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp),
                )
            }

            else -> {
                val list = shown.take(if (spec.ranked) 10 else ROW_SHOWS)
                CoverRowMotion(if (spec.ranked) rankedLead(16.dp, width * 1.5f) else 16.dp) {
                    LazyRow(
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                        contentPadding = PaddingValues(horizontal = 16.dp),
                    ) {
                        itemsIndexed(list, key = { _, c -> "an-${spec.key}-${c.id}" }) { index, card ->
                            val poster: @Composable () -> Unit = {
                                Box(spot.mark(spec.key, index, list.size)) {
                                    AnimeCover(card, isTv, viewModel, onMenu, onFocus = { onFocus(it, spec.key, index) })
                                }
                            }
                            // Glowfin Top 10 rule: each number fully beside its poster
                            if (spec.ranked) GlowRanked(rank = index + 1, posterHeight = width * 1.5f) { poster() } else poster()
                        }
                        if (!spec.ranked && shown.size > ROW_SHOWS) {
                            item(key = "an-${spec.key}-all") { SeeAllCover(width, width * 1.5f, onAll) }
                        }
                    }
                }
            }
        }
    }
}

/** One anime of a row or of a row's page */
@Composable
private fun AnimeCover(
    card: AnimeCard,
    isTv: Boolean,
    viewModel: AnimeRequestsViewModel,
    onMenu: (DiscoverItem) -> Unit,
    onFocus: (AnimeCard) -> Unit,
) {
    val dubs by viewModel.dubs.collectAsState()
    val opening by viewModel.opening.collectAsState()
    AnimeCardPoster(
        card = card,
        width = 104.dp,
        rank = null,
        dub = dubWord(card, dubs),
        busy = opening == card.id,
        onClick = { if (isTv) viewModel.openOrAsk(card, onMenu) else viewModel.open(card) },
        onLongClick = { viewModel.open(card, onMenu) },
        onFocus = { onFocus(card) },
    )
}

@Composable
private fun AnimeRowName(
    title: String,
    line: String,
) {
    Row(verticalAlignment = Alignment.Bottom, modifier = Modifier.padding(start = 16.dp, end = 16.dp, bottom = 8.dp)) {
        Text(
            title,
            fontFamily = GlowfinDisplayFont,
            fontSize = BenflixType.lead,
            fontWeight = FontWeight.SemiBold,
            color = BenflixColors.Text,
            maxLines = 1,
        )
        if (line.isNotEmpty()) {
            Text(
                line,
                fontSize = BenflixType.small,
                color = BenflixColors.Muted,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.padding(start = 12.dp, bottom = 2.dp),
            )
        }
    }
}

private val TIME = DateTimeFormatter.ofPattern("h:mm a", Locale.US)

/**
 * This week in anime: the next new episodes for shows not on Glowfin, in the order they air, each cover saying
 * "Today 9:30 pm · Ep 7". Phones get a small Ask under each.
 */
@Composable
private fun AnimeWeekRow(
    week: List<AnimeAiringCard>?,
    isTv: Boolean,
    viewModel: AnimeRequestsViewModel,
    hidden: HiddenAnime,
    spot: HideSpot,
    onAsk: (DiscoverItem) -> Unit,
    onFocus: (AnimeCard, String, Int) -> Unit,
    onMenu: (DiscoverItem) -> Unit,
) {
    val failed by viewModel.weekFailed.collectAsState()
    val weekNote by viewModel.weekNote.collectAsState()
    val owned by viewModel.owned.collectAsState()
    val dubs by viewModel.dubs.collectAsState()
    val opening by viewModel.opening.collectAsState()
    val zone = remember { ZoneId.systemDefault() }
    val today = remember { LocalDate.now(zone) }
    val now = remember { Instant.now().epochSecond }
    val list =
        remember(week, owned, hidden) {
            week
                .orEmpty()
                .filterNot { owned.has(it.card) || hidden.has(it.card) || isExplicitAge(it.card.age) }
                .filter { it.airingAt >= now - 6 * 3600 }
                .sortedBy { it.airingAt }
                .distinctBy { it.card.id }
        }

    fun whenOf(a: AnimeAiringCard): String {
        val at = Instant.ofEpochSecond(a.airingAt).atZone(zone)
        val d = at.toLocalDate()
        val day =
            when (d) {
                today -> "Today"
                today.plusDays(1) -> "Tomorrow"
                else -> d.dayOfWeek.getDisplayName(TextStyle.SHORT, Locale.US)
            }
        return "$day ${at.format(TIME).lowercase()} · Ep ${a.episode}"
    }
    val width = 104.dp
    Column(Modifier.fillMaxWidth().scrollAsOneBlock()) {
        AnimeRowName("This week in anime", "New episodes, for shows you don't have yet")
        when {
            week == null -> {
                Box(Modifier.fillMaxWidth().height(width * 1.5f + 40.dp)) {
                    LoadingPage(Modifier.fillMaxSize(), focusEnabled = false)
                }
            }

            failed -> {
                LoadFailed(weekNote ?: "The calendar didn't load. AniList may be busy.", onRetry = { viewModel.loadWeek(again = true) })
            }

            list.isEmpty() -> {
                Text(
                    "Nothing new this week.",
                    fontSize = BenflixType.body,
                    color = BenflixColors.Muted,
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp),
                )
            }

            else -> {
                CoverRowMotion(16.dp) {
                    LazyRow(
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                        contentPadding = PaddingValues(horizontal = 16.dp),
                    ) {
                        itemsIndexed(list, key = { _, a -> "wk-${a.card.id}-${a.episode}" }) { index, a ->
                            Column(
                                verticalArrangement = Arrangement.spacedBy(6.dp),
                                modifier = spot.mark("week", index, list.size),
                            ) {
                                AnimeCardPoster(
                                    card = a.card,
                                    width = width,
                                    rank = null,
                                    dub = dubWord(a.card, dubs),
                                    busy = opening == a.card.id,
                                    onClick = { if (isTv) viewModel.openOrAsk(a.card, onMenu) else viewModel.open(a.card) },
                                    onLongClick = { viewModel.open(a.card, onAsk) },
                                    onFocus = { onFocus(a.card, "week", index) },
                                    caption = whenOf(a),
                                )
                                if (!isTv) {
                                    Button(
                                        onClick = { viewModel.open(a.card, onAsk) },
                                        scale = ButtonDefaults.scale(focusedScale = 1f),
                                        colors = ButtonDefaults.colors(containerColor = Color.White, contentColor = Color.Black),
                                        modifier = Modifier.width(width),
                                    ) { Text("Ask", maxLines = 1, overflow = TextOverflow.Ellipsis) }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

/** The anime the top describes */
private class OnAnime(
    val card: AnimeCard,
) {
    val picture: RequestPicture get() = RequestPicture(card.banner ?: card.cover, cover = card.banner == null)
}

private const val SHOW_DELAY_MS = 450L

/** "Sub" or "Sub+Dub" (English dub), once the dub list is in */
private fun dubWord(
    card: AnimeCard,
    dubs: Set<Int>?,
): String? {
    if (dubs.isNullOrEmpty()) return null
    return if (card.malId?.let { it in dubs } == true) "Sub+Dub" else "Sub"
}

/** An anime poster: AniList score top right, Sub / Sub+Dub bottom left, "Ep 6 of 12" under the name while airing */
@Composable
private fun AnimeCardPoster(
    card: AnimeCard,
    width: Dp,
    rank: Int?,
    dub: String?,
    busy: Boolean,
    onClick: () -> Unit,
    onLongClick: () -> Unit,
    modifier: Modifier = Modifier,
    onFocus: (() -> Unit)? = null,
    /** Words under the name in place of the year ("Today 9:30 pm · Ep 7") */
    caption: String? = null,
) {
    val shape = BenflixShapes.Card
    Column(modifier.width(width).then(if (onFocus != null) Modifier.onFocusChanged { if (it.hasFocus) onFocus() } else Modifier)) {
        Surface(
            onClick = onClick,
            onLongClick = onLongClick,
            shape = ClickableSurfaceDefaults.shape(shape),
            colors =
                ClickableSurfaceDefaults.colors(
                    containerColor = BenflixColors.Raised,
                    focusedContainerColor = BenflixColors.Raised,
                    pressedContainerColor = BenflixColors.Raised,
                ),
            border = coverBorder(shape),
            scale = coverScale(),
            modifier = Modifier.coverLift(shape).size(width, width * 1.5f),
        ) {
            Box(Modifier.fillMaxSize()) {
                if (card.cover != null) {
                    AsyncImage(
                        model = card.cover,
                        contentDescription = card.title,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxSize(),
                    )
                } else {
                    Text(
                        card.title,
                        color = BenflixColors.Text,
                        fontSize = BenflixType.body,
                        fontWeight = FontWeight.Medium,
                        textAlign = TextAlign.Center,
                        maxLines = 4,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.align(Alignment.Center).padding(10.dp),
                    )
                }
                // Calm R1/R6: covers stay clean (the score is in the top). Ben 2026-12-08: no "not on Glowfin" dot
                // either, since everything in these rows can be asked for
                val calm = com.github.damontecres.wholphin.ui.theme.GlowfinTheme.calm
                // Find it or ask for it (Ben 2026-12-12): an anime somebody asked for says Asked or Coming
                val asks by AnimeAsks.labels.collectAsState()
                val askLabel = if (asks.isEmpty()) null else card.titles.firstNotNullOfOrNull { asks[plainAskTitle(it)] }
                if (!calm) card.scoreText?.let { Badge(it, Modifier.align(Alignment.TopEnd).padding(6.dp)) }
                // Ben 2026-12-08: adults-only anime (MyAnimeList's R+) say "Adult" in the top-left spot, under any badge
                val adult =
                    com.github.damontecres.wholphin.ui.detail.discover
                        .isAdultAge(card.age)
                Column(
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                    modifier = Modifier.align(Alignment.TopStart).padding(6.dp),
                ) {
                    if (rank != null) {
                        Badge("No. $rank", light = true)
                    } else if (card.isMovie && !calm) {
                        Badge("Movie")
                    }
                    // Ben 2026-12-23: anime that isn't out yet says when it is, like movies and shows
                    (askLabel ?: card.waitLabel())?.let { RqCoverLabel(it) }
                    if (adult) RqCoverLabel(RqLabels.adult)
                }
                dub?.let { Badge(it, Modifier.align(Alignment.BottomStart).padding(6.dp)) }
                if (busy) {
                    Text(
                        "Opening…",
                        color = Color.White,
                        fontSize = BenflixType.small,
                        modifier =
                            Modifier
                                .align(Alignment.Center)
                                .background(Color.Black.copy(alpha = .75f), BenflixShapes.Small)
                                .padding(horizontal = 10.dp, vertical = 5.dp),
                    )
                }
            }
        }
        if (rememberIsTv()) {
            // (no names under covers on a TV, the top says it; only when a new episode is on)
            caption?.let {
                Text(
                    it,
                    color = BenflixColors.Muted,
                    fontSize = BenflixType.tag,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.padding(top = 9.dp),
                )
            }
            return@Column
        }
        Column(
            modifier =
                Modifier
                    .fillMaxWidth()
                    .padding(top = 4.dp)
                    .background(BenflixColors.Panel, BenflixShapes.Small)
                    .padding(horizontal = 6.dp, vertical = 4.dp),
        ) {
            Text(
                card.title,
                color = BenflixColors.Text,
                fontSize = BenflixType.tag,
                fontWeight = FontWeight.Medium,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            (caption ?: card.airingLine ?: card.year?.toString())?.let {
                Text(it, color = BenflixColors.Muted, fontSize = BenflixType.tag, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
        }
    }
}

@Composable
private fun Badge(
    text: String,
    modifier: Modifier = Modifier,
    light: Boolean = false,
) {
    Text(
        text = text,
        color = if (light) BenflixColors.Tray else Color.White,
        fontSize = BenflixType.tag,
        fontWeight = FontWeight.Medium,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
        modifier =
            modifier
                .background(if (light) BenflixColors.Text else Color.Black.copy(alpha = .75f), BenflixShapes.Small)
                .padding(horizontal = 5.dp, vertical = 1.dp),
    )
}
