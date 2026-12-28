package com.github.damontecres.wholphin.ui.door

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.tv.material3.Text
import com.github.damontecres.wholphin.services.AnimeSubDub
import com.github.damontecres.wholphin.ui.components.GenreCardGrid
import com.github.damontecres.wholphin.ui.components.LoadingPage
import com.github.damontecres.wholphin.ui.components.LoadingShape
import com.github.damontecres.wholphin.ui.components.StudioCardGrid
import com.github.damontecres.wholphin.ui.main.settings.Library
import com.github.damontecres.wholphin.ui.nav.Destination
import com.github.damontecres.wholphin.ui.theme.BenflixColors
import com.github.damontecres.wholphin.ui.theme.BenflixDoor
import com.github.damontecres.wholphin.ui.theme.BenflixType
import com.github.damontecres.wholphin.ui.touch.rememberIsTv
import org.jellyfin.sdk.model.api.BaseItemKind
import org.jellyfin.sdk.model.api.CollectionType
import java.util.UUID

/** A door's "Browse by" page: Genres, or Studios / Networks */
@Composable
fun DoorBrowsePage(
    destination: Destination.DoorBrowse,
    modifier: Modifier = Modifier,
    /** Calm M3: shown inside the page's tabs, which already name it */
    inTab: Boolean = false,
    viewModel: DoorViewModel = hiltViewModel(key = "browse-${destination.door}-${destination.what}"),
) {
    val door = BenflixDoor.entries.firstOrNull { it.name == destination.door } ?: BenflixDoor.MOVIES
    val anime = door == BenflixDoor.ANIME
    val movies = door == BenflixDoor.MOVIES
    var library by remember { mutableStateOf<Library?>(null) }
    var looked by remember { mutableStateOf(false) }
    LaunchedEffect(door) {
        library = if (anime) viewModel.animeLibrary() else viewModel.mainLibrary(door)
        looked = true
    }
    val lib = library
    if (lib == null) {
        if (looked) {
            // New look: the soft picture and one plain sentence instead of grey text
            com.github.damontecres.wholphin.ui.components.EmptyPage(
                icon = com.github.damontecres.wholphin.ui.components.BenflixIcon.FILM,
                title = "Nothing here yet",
                line = "Once Tower has some, they show up here.",
                modifier = modifier,
            )
        } else {
            LoadingPage(modifier, shape = LoadingShape.WALL)
        }
        return
    }
    val type = if (movies) BaseItemKind.MOVIE else BaseItemKind.SERIES
    val collectionType = if (movies) CollectionType.MOVIES else CollectionType.TVSHOWS
    val title =
        when (destination.what) {
            DoorViewModel.BROWSE_GENRES -> if (anime) "Genres and tags" else "Genres"
            else -> if (movies) "Studios" else "Networks"
        }
    // Calm M8 (Ben 2026-12-02): Anime's Genres and tags: calm genre cards, then every tag as a plain pill
    if (anime && destination.what == DoorViewModel.BROWSE_GENRES) {
        AnimeGenresTags(lib, viewModel, modifier)
        return
    }
    Column(modifier = modifier.fillMaxSize()) {
        // Calm M3: inside the page's tabs the tab already names it
        if (!inTab) PageTitle(title)
        val content = Modifier.fillMaxSize()
        when (destination.what) {
            DoorViewModel.BROWSE_GENRES -> {
                GenreCardGrid(
                    itemId = lib.itemId,
                    includeItemTypes = if (anime) listOf(BaseItemKind.SERIES, BaseItemKind.MOVIE) else listOf(type),
                    collectionType = collectionType,
                    modifier = content,
                )
            }

            else -> {
                StudioCardGrid(itemId = lib.itemId, includeItemTypes = listOf(type), modifier = content)
            }
        }
    }
}

/**
 * Find a movie, Find a show and Find an anime (Ben 2026-12-28): everything there is, or what one plain word finds, in the
 * shared [TitleGrid]. Every word looks through the same list, so going from one to the next shows it at once.
 */
@Composable
internal fun FindPage(
    door: BenflixDoor,
    /** Null = Everything */
    find: Find?,
    modifier: Modifier = Modifier,
    viewModel: DoorViewModel = hiltViewModel(key = "find-${door.name}"),
) {
    val anime = door == BenflixDoor.ANIME
    val movies = door == BenflixDoor.MOVIES
    // Speed check (Ben 2026-11-28): the list from a moment ago shows at once (also when you come Back from a title);
    // Tower is only asked again when that list is more than half a minute old, and the answer swaps in quietly
    val kept = remember(door) { viewModel.keptFindable(door) }
    var loaded by remember(door) { mutableStateOf(kept?.items) }
    LaunchedEffect(door) {
        if (kept.isStale()) {
            // Speed batch 4 (D2): with nothing kept, the newest 100 draw first and the full list swaps in after
            if (loaded == null && find == null) {
                val first = viewModel.findable(door, firstPage = true)
                if (first.isNotEmpty() && loaded == null) loaded = first
            }
            val fresh = viewModel.findable(door)
            if (fresh.isNotEmpty() || loaded == null) loaded = fresh
        }
    }
    val asks = Finds.asks(door, find)
    var known by remember(door, find?.key) { mutableStateOf<Set<UUID>?>(null) }
    LaunchedEffect(door, find?.key) { if (asks && known == null) known = viewModel.knownFor(door, find?.key) }
    // Sub and dub: Dubbed and the Voices pick read Tower's list
    if (anime) LaunchedEffect(Unit) { viewModel.ensureSubDub() }
    val all = loaded
    if (all == null || (asks && known == null)) {
        LoadingPage(modifier.fillMaxSize(), shape = LoadingShape.WALL)
        return
    }
    val items =
        remember(all, find, known, AnimeSubDub.items) {
            if (find == null) all else all.filter { find.keeps(it, known.orEmpty()) }
        }
    val (one, many) =
        when {
            movies -> "movie" to "movies"
            anime && find?.key == "movies" -> "anime movie" to "anime movies"
            anime -> "anime" to "anime"
            else -> "show" to "shows"
        }
    val plain = find != null
    key(find?.key) {
        TitleGrid(
            title = find?.label ?: "Everything",
            items = items,
            animeIds = emptySet(),
            movies = movies,
            rememberKey = viewModel.gridKey(door, find?.let { Finds.KEY + it.key } ?: "all"),
            // What a word finds comes best first; everything comes newest first, as it always did
            sorts =
                listOfNotNull(
                    TitleSort.SCORE.takeIf { plain },
                    TitleSort.NEWEST_EPISODE.takeIf { !movies },
                    TitleSort.NEWEST,
                    TitleSort.A_TO_Z,
                    TitleSort.YEAR,
                    TitleSort.SCORE.takeIf { !plain },
                    TitleSort.LENGTH.takeIf { movies },
                ),
            onClick = { viewModel.navigationManager.navigateTo(it.destination()) },
            modifier = modifier,
            noun = find?.noun(one, many) ?: (one to many),
            inTab = true,
            voices = anime && find?.key != "dubbed",
            genrePick = find == null,
            headed = !plain,
        )
    }
}

/** A door row's "See all" (and My List): every title in that row, in the shared [TitleGrid] */
@Composable
fun DoorRowGridPage(
    destination: Destination.DoorRowGrid,
    modifier: Modifier = Modifier,
    /** Calm M3: shown inside the page's tabs (My List), which already name it */
    inTab: Boolean = false,
    viewModel: DoorViewModel = hiltViewModel(key = "grid-${destination.door}-${destination.key}"),
) {
    val door = BenflixDoor.entries.firstOrNull { it.name == destination.door }
    val movies = door == BenflixDoor.MOVIES || destination.key == DoorViewModel.ANIME_MOVIES
    // Better rows (Ben 2026-12-26): Home's rows (no door) and some of Anime's hold movies and shows together
    val mixed =
        when (door) {
            null -> destination.key != DoorViewModel.AIRING
            BenflixDoor.ANIME -> destination.key in ANIME_MIXED
            else -> false
        }
    // (My List is small and changes whenever you add or remove a title, so it is always asked for fresh)
    val mine = destination.key == DoorViewModel.MY_LIST
    val kept = remember(destination) { if (mine) null else viewModel.keptRow(door, destination.key) }
    var items by remember(destination) { mutableStateOf(kept?.items) }
    LaunchedEffect(destination) {
        if (kept.isStale()) {
            val fresh = viewModel.fullRow(door, destination.key).distinctBy { it.id }
            if (!mine) viewModel.keepRow(door, destination.key, fresh)
            if (mine || fresh.isNotEmpty() || items == null) items = fresh
        }
    }
    val list = items ?: return LoadingPage(modifier.fillMaxSize(), shape = LoadingShape.WALL)
    // Top 10 and "Because you watched" keep their own order first; the rest open on the person's last sort
    val history = destination.key == DoorViewModel.HISTORY
    val sorts =
        listOf(TitleSort.AS_LISTED) +
            if (history || destination.key == DoorViewModel.SETS_ALL) {
                listOf(TitleSort.A_TO_Z)
            } else if (movies) {
                listOf(TitleSort.NEWEST, TitleSort.A_TO_Z, TitleSort.YEAR, TitleSort.SCORE, TitleSort.LENGTH)
            } else if (mixed) {
                listOf(TitleSort.NEWEST, TitleSort.A_TO_Z, TitleSort.YEAR, TitleSort.SCORE)
            } else {
                listOf(TitleSort.NEWEST_EPISODE, TitleSort.NEWEST, TitleSort.A_TO_Z, TitleSort.YEAR, TitleSort.SCORE)
            }
    TitleGrid(
        title = destination.title,
        items = list,
        animeIds = emptySet(),
        movies = movies,
        // (one memory for every "Because you watched" or genre, not one for each title or genre it was ever about)
        rememberKey =
            viewModel.gridKey(
                door,
                destination.key.substringBefore(':').takeIf { it in ONE_MEMORY } ?: destination.key,
            ),
        sorts = sorts,
        onClick = { viewModel.navigationManager.navigateTo(it.destination()) },
        modifier = modifier,
        noun =
            when {
                destination.key == KidsRows.SETS || destination.key == DoorViewModel.SETS_ALL -> "set" to "sets"
                history || mixed -> "title" to "titles"
                else -> null
            },
        boxSetLine = destination.key == KidsRows.SETS || destination.key == DoorViewModel.SETS_ALL,
        inTab = inTab,
        // Calm M7 (Ben 2026-12-02): an empty My List says how to add something, in one sentence
        emptyText = if (mine) myListEmpty(rememberIsTv()) else null,
    )
}

/** Calm M7: what an empty My List says (a remote holds OK, a finger holds the poster) */
internal fun myListEmpty(tv: Boolean): String =
    if (tv) {
        "Nothing on your list yet. Press and hold OK on any poster and pick Add to My List."
    } else {
        "Nothing on your list yet. Press and hold any poster and pick Add to My List."
    }

@Composable
private fun PageTitle(title: String) {
    Text(
        text = title,
        color = BenflixColors.Text,
        fontSize = BenflixType.rowName,
        fontWeight = FontWeight.SemiBold,
        modifier =
            Modifier
                .fillMaxWidth()
                .padding(top = 4.dp, bottom = 14.dp),
    )
}

/** These lists share one saved sort and filter each, whatever they're about */
private val ONE_MEMORY = setOf(DoorViewModel.BECAUSE, DoorViewModel.GENRE_OF, DoorViewModel.STUDIO_OF)

/** Anime's See all lists with movies and shows together */
private val ANIME_MIXED =
    setOf(
        DoorViewModel.MY_LIST,
        DoorViewModel.NEW,
        DoorViewModel.JUST_RELEASED,
        DoorViewModel.DUBBED,
    )

/** A kept list older than this is shown at once but also asked for again in the background */
private const val FRESH_MS = 30_000L

private fun DoorDataService.Kept?.isStale() = this == null || System.currentTimeMillis() - at > FRESH_MS
