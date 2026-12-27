package com.github.damontecres.wholphin.ui.door

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.tv.material3.Text
import com.github.damontecres.wholphin.data.model.BaseItem
import com.github.damontecres.wholphin.data.model.CollectionFolderFilter
import com.github.damontecres.wholphin.data.model.GetItemsFilter
import com.github.damontecres.wholphin.preferences.UserPreferences
import com.github.damontecres.wholphin.ui.components.CollectionFolderView
import com.github.damontecres.wholphin.ui.components.GenreCardGrid
import com.github.damontecres.wholphin.ui.components.LoadingPage
import com.github.damontecres.wholphin.ui.components.LoadingShape
import com.github.damontecres.wholphin.ui.components.StudioCardGrid
import com.github.damontecres.wholphin.ui.components.ViewOptionsPoster
import com.github.damontecres.wholphin.ui.data.BoxSetSortOptions
import com.github.damontecres.wholphin.ui.main.settings.Library
import com.github.damontecres.wholphin.ui.nav.Destination
import com.github.damontecres.wholphin.ui.theme.BenflixColors
import com.github.damontecres.wholphin.ui.theme.BenflixDoor
import com.github.damontecres.wholphin.ui.theme.BenflixType
import com.github.damontecres.wholphin.ui.touch.rememberIsTv
import org.jellyfin.sdk.model.api.BaseItemKind
import org.jellyfin.sdk.model.api.CollectionType

/** A door's "Browse by" page: Genres, Collections, Studios / Networks, or everything */
@Composable
fun DoorBrowsePage(
    destination: Destination.DoorBrowse,
    preferences: UserPreferences,
    modifier: Modifier = Modifier,
    /** Calm M3: shown inside the page's tabs, which already name it */
    inTab: Boolean = false,
    viewModel: DoorViewModel = hiltViewModel(key = "browse-${destination.door}-${destination.what}"),
) {
    val door = BenflixDoor.entries.firstOrNull { it.name == destination.door } ?: BenflixDoor.MOVIES
    val anime = door == BenflixDoor.ANIME
    val movies = door == BenflixDoor.MOVIES
    when (destination.what) {
        DoorViewModel.BROWSE_ALL -> {
            AllTitlesPage(door, movies, viewModel, modifier, inTab)
            return
        }

        // Glowfin Anime page: its Shows and Movies tabs
        DoorViewModel.BROWSE_ANIME_SHOWS -> {
            AllTitlesPage(door, false, viewModel, modifier, inTab)
            return
        }

        DoorViewModel.BROWSE_ANIME_MOVIES -> {
            AllTitlesPage(door, true, viewModel, modifier, inTab)
            return
        }

        // Ben 2026-11-18: every movie box set, one card each (opens to its movies)
        DoorViewModel.BROWSE_COLLECTIONS -> {
            BoxSetsPage(door, viewModel, modifier, inTab)
            return
        }
    }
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
            DoorViewModel.BROWSE_STUDIOS -> if (movies) "Studios" else "Networks"
            else -> "Collections"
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

            DoorViewModel.BROWSE_STUDIOS -> {
                StudioCardGrid(itemId = lib.itemId, includeItemTypes = listOf(type), modifier = content)
            }

            else -> {
                CollectionFolderView(
                    preferences = preferences,
                    onClickItem = { _, item -> viewModel.navigationManager.navigateTo(item.destination()) },
                    itemId = lib.itemId,
                    viewModelKey = "${lib.itemId}_door_collections",
                    initialFilter = CollectionFolderFilter(filter = GetItemsFilter(includeItemTypes = listOf(BaseItemKind.BOX_SET))),
                    showTitle = false,
                    recursive = true,
                    sortOptions = BoxSetSortOptions,
                    defaultViewOptions = ViewOptionsPoster,
                    playEnabled = false,
                    modifier = content,
                )
            }
        }
    }
}

/**
 * Benflix redesign: All movies / All shows, in the shared [TitleGrid] (Sort, Filter and the letter jump).
 * Glowfin: the Anime page uses the same grid for its Shows and Movies tabs.
 */
@Composable
private fun AllTitlesPage(
    door: BenflixDoor,
    movies: Boolean,
    viewModel: DoorViewModel,
    modifier: Modifier = Modifier,
    inTab: Boolean = false,
) {
    // Speed check (Ben 2026-11-28): the list from a moment ago shows at once (also when you come Back from a title);
    // Tower is only asked again when that list is more than half a minute old, and the answer swaps in quietly
    val kept = remember(door, movies) { viewModel.keptEverything(door, movies) }
    var loaded by remember(door, movies) { mutableStateOf(kept?.items) }
    LaunchedEffect(door, movies) {
        if (kept.isStale()) {
            // Speed batch 4 (D2): with nothing kept, the newest 100 draw first and the full list swaps in after
            if (loaded == null) {
                val first = viewModel.everything(door, movies, firstPage = true)
                if (first.isNotEmpty() && loaded == null) loaded = first
            }
            val fresh = viewModel.everything(door, movies)
            if (fresh.isNotEmpty() || loaded == null) loaded = fresh
        }
    }
    val items = loaded ?: return LoadingPage(modifier.fillMaxSize(), shape = LoadingShape.WALL)
    val anime = door == BenflixDoor.ANIME
    // Sub and dub D1: the Voices pick reads Tower's list
    if (anime) LaunchedEffect(Unit) { viewModel.ensureSubDub() }
    TitleGrid(
        title =
            when {
                anime && movies -> "Anime movies"
                anime -> "Anime shows"
                movies -> "All movies"
                else -> "All shows"
            },
        items = items,
        animeIds = emptySet(),
        movies = movies,
        rememberKey = viewModel.gridKey(door, if (anime && movies) "allmovies" else "all"),
        sorts =
            if (movies) {
                listOf(TitleSort.NEWEST, TitleSort.A_TO_Z, TitleSort.YEAR, TitleSort.SCORE, TitleSort.LENGTH)
            } else {
                listOf(TitleSort.NEWEST_EPISODE, TitleSort.NEWEST, TitleSort.A_TO_Z, TitleSort.YEAR, TitleSort.SCORE)
            },
        onClick = { viewModel.navigationManager.navigateTo(it.destination()) },
        modifier = modifier,
        // Ben 2026-11-18: Anime's Shows and Movies tabs use the same big cards as its For you rows
        bigCards = anime,
        inTab = inTab,
        voices = anime,
    )
}

/** Movies > Collections: all of Tower's box sets in the shared [TitleGrid], one card per box set */
@Composable
private fun BoxSetsPage(
    door: BenflixDoor,
    viewModel: DoorViewModel,
    modifier: Modifier = Modifier,
    inTab: Boolean = false,
) {
    val kept = remember(door) { viewModel.keptBoxSets() }
    var loaded by remember(door) { mutableStateOf(kept?.items) }
    LaunchedEffect(door) {
        if (kept.isStale()) {
            val fresh = viewModel.boxSets()
            if (fresh.isNotEmpty() || loaded == null) loaded = fresh
        }
    }
    val items = loaded ?: return LoadingPage(modifier.fillMaxSize(), shape = LoadingShape.WALL)
    TitleGrid(
        title = "Collections",
        items = items,
        animeIds = emptySet(),
        movies = true,
        rememberKey = viewModel.gridKey(door, "collections"),
        sorts = listOf(TitleSort.A_TO_Z, TitleSort.NEWEST, TitleSort.YEAR),
        onClick = { viewModel.navigationManager.navigateTo(it.destination()) },
        modifier = modifier,
        noun = "collection" to "collections",
        inTab = inTab,
        boxSetLine = true,
    )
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
            if (history) {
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
                destination.key == KidsRows.SETS -> "set" to "sets"
                history || mixed -> "title" to "titles"
                else -> null
            },
        boxSetLine = destination.key == KidsRows.SETS,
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
