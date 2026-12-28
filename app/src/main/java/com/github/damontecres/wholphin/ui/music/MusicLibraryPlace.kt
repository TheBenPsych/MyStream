package com.github.damontecres.wholphin.ui.music

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.State
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import androidx.tv.material3.ClickableSurfaceDefaults
import androidx.tv.material3.Text
import com.github.damontecres.wholphin.data.model.BaseItem
import com.github.damontecres.wholphin.services.BenflixMusic
import com.github.damontecres.wholphin.services.DownloadService
import com.github.damontecres.wholphin.services.DownloadedItem
import com.github.damontecres.wholphin.services.MusicLibrary
import com.github.damontecres.wholphin.services.MusicMe
import com.github.damontecres.wholphin.services.MusicMeState
import com.github.damontecres.wholphin.services.MusicPlace
import com.github.damontecres.wholphin.services.MusicPlaylist
import com.github.damontecres.wholphin.services.MusicService
import com.github.damontecres.wholphin.services.NavigationManager
import com.github.damontecres.wholphin.services.PlaylistCreator
import com.github.damontecres.wholphin.ui.LocalImageUrlService
import com.github.damontecres.wholphin.ui.components.BenflixIcon
import com.github.damontecres.wholphin.ui.components.BenflixNotices
import com.github.damontecres.wholphin.ui.components.EditTextBox
import com.github.damontecres.wholphin.ui.discover.REST_MS
import com.github.damontecres.wholphin.ui.door.DoorChip
import com.github.damontecres.wholphin.ui.door.DoorFilterButton
import com.github.damontecres.wholphin.ui.door.coverLight
import com.github.damontecres.wholphin.ui.launchIO
import com.github.damontecres.wholphin.ui.nav.LocalTopBarOverlap
import com.github.damontecres.wholphin.ui.nav.focusRing
import com.github.damontecres.wholphin.ui.nav.rememberTapAgainGrid
import com.github.damontecres.wholphin.ui.nav.rememberTapAgainList
import com.github.damontecres.wholphin.ui.theme.BenflixColors
import com.github.damontecres.wholphin.ui.theme.BenflixDoor
import com.github.damontecres.wholphin.ui.theme.BenflixShapes
import com.github.damontecres.wholphin.ui.theme.BenflixSpace
import com.github.damontecres.wholphin.ui.theme.BenflixType
import com.github.damontecres.wholphin.ui.touch.rememberIsTv
import com.github.damontecres.wholphin.ui.tryRequestFocus
import com.github.damontecres.wholphin.ui.util.LazyColumn
import com.github.damontecres.wholphin.ui.util.LazyVerticalGrid
import com.github.damontecres.wholphin.ui.util.OwnPart
import com.github.damontecres.wholphin.ui.util.Surface
import com.github.damontecres.wholphin.ui.util.items
import com.github.damontecres.wholphin.ui.util.itemsIndexed
import com.github.damontecres.wholphin.ui.util.rememberStoppedOn
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.update
import org.jellyfin.sdk.model.api.BaseItemKind
import org.jellyfin.sdk.model.api.ItemSortBy
import timber.log.Timber
import java.time.ZoneId
import javax.inject.Inject

/** One thing in Yours: a playlist, an album, an artist, Liked songs or a pinned mix */
data class LibraryEntry(
    val tile: MusicTile,
    /** The same thing as Tower knows it (Recently played and pins) */
    val place: MusicPlace,
    /** When it came into Benflix (milliseconds), for Newest */
    val addedAt: Long = 0L,
)

data class MusicLibraryState(
    /** Liked songs, your playlists and the mixes you keep at the front */
    val playlists: List<LibraryEntry> = emptyList(),
    val albums: List<LibraryEntry>? = null,
    val artists: List<LibraryEntry>? = null,
    /** The albums and artists whose songs you play the most, most first (null: not looked up yet) */
    val most: List<String>? = null,
    val beingFound: List<MusicPlaylist> = emptyList(),
    val loaded: Boolean = false,
)

/**
 * Yours (Music from scratch, Ben 2026-12-27): your playlists with Liked songs first and what you pinned after it, and
 * every album and artist on Glowfin.
 */
@HiltViewModel
class MusicLibraryViewModel
    @Inject
    constructor(
        private val library: MusicLibrary,
        val musicMe: MusicMe,
        private val benflixMusic: BenflixMusic,
        val downloads: DownloadService,
        private val musicService: MusicService,
        private val playlistCreator: PlaylistCreator,
        val navigationManager: NavigationManager,
    ) : ViewModel() {
        private val _state = MutableStateFlow(MusicLibraryState())
        val state: StateFlow<MusicLibraryState> = _state

        fun load() {
            viewModelScope.launchIO {
                try {
                    coroutineScope {
                        val playlists = async { safe { library.playlists() }.orEmpty() }
                        val liked = async { safe { library.likedCount() } ?: 0 }
                        val found = async { safe { benflixMusic.status().playlists.filter { !it.done } }.orEmpty() }
                        safe { musicMe.load() }
                        val pinned =
                            musicMe.state.value.pins
                                .filter { it.kind == "mix" }
                                .map { it.id }
                        val mixes = pinned.mapNotNull { safe { library.mixOrTheme(it) } }
                        val entries =
                            buildList {
                                add(LibraryEntry(MusicTile.Liked(liked.await()), MusicPlace("liked", "", "Liked songs")))
                                mixes.forEach { add(LibraryEntry(MusicTile.Mix(it), MusicPlace("mix", it.key, it.name))) }
                                playlists.await().forEach { add(entryOf(it)) }
                            }.distinctBy { it.place.key }
                        _state.update { it.copy(playlists = entries, beingFound = found.await(), loaded = true) }
                    }
                } catch (ex: Exception) {
                    Timber.w(ex, "Couldn't load Your library")
                    _state.update { it.copy(loaded = true) }
                }
            }
        }

        /** Albums and Artists show every one on Glowfin, loaded the first time you pick them */
        fun loadAll(chip: String) {
            if (chip == "albums" && _state.value.albums == null) {
                viewModelScope.launchIO {
                    val list = safe { library.albums(ItemSortBy.SORT_NAME, limit = MAX) }.orEmpty()
                    _state.update { it.copy(albums = list.map { a -> entryOf(a) }) }
                }
            }
            if (chip == "artists" && _state.value.artists == null) {
                viewModelScope.launchIO {
                    val list = safe { library.artists(limit = MAX) }.orEmpty()
                    _state.update { it.copy(artists = list.map { a -> entryOf(a) }) }
                }
            }
        }

        /** Most played: the albums and artists of the songs you play the most */
        fun loadMost() {
            if (_state.value.most != null) return
            viewModelScope.launchIO {
                val songs = safe { library.mostPlayedSongs(TOP_SONGS) } ?: return@launchIO
                val keys =
                    songs
                        .flatMap { song ->
                            val artists =
                                song.data.albumArtists
                                    .orEmpty()
                                    .map { it.id }
                            (listOfNotNull(song.data.albumId) + artists).map { it.toString() }
                        }.groupingBy { it }
                        .eachCount()
                        .entries
                        .sortedByDescending { it.value }
                        .map { it.key }
                _state.update { it.copy(most = keys) }
            }
        }

        /** The cover something was opened from, so the remote goes back to it (once) */
        var lastKey: String? = null

        /** Disliked (Ben 2026-12-02): take a song's dislike back */
        fun undislike(d: com.github.damontecres.wholphin.services.MusicDislike) {
            val id = runCatching { java.util.UUID.fromString(d.id) }.getOrNull() ?: return
            viewModelScope.launchIO {
                musicMe.dislike(id, d.name, d.artist, false)
                BenflixNotices.pill("\u201c${d.name.ifBlank { "That song" }}\u201d can play in your mixes again")
            }
        }

        /** Disliked > Artists: play this artist in my mixes again */
        fun unblockArtist(name: String) {
            viewModelScope.launchIO {
                musicMe.noArtist(name, false)
                BenflixNotices.pill("$name can play in your mixes again")
            }
        }

        fun newPlaylist(name: String) {
            if (name.isBlank()) return
            viewModelScope.launchIO {
                val id = safe { playlistCreator.createServerPlaylist(name.trim(), emptyList()) }
                if (id == null) {
                    BenflixNotices.pill("Couldn't make that playlist. Try again in a minute.")
                } else {
                    BenflixNotices.pill("Made ${name.trim()}")
                    load()
                }
            }
        }

        fun playDownloaded(
            songs: List<DownloadedItem>,
            index: Int,
        ) = viewModelScope.launchIO { musicService.playDownloaded(songs, index) }

        private fun entryOf(item: BaseItem): LibraryEntry {
            val added =
                item.data.dateCreated
                    ?.atZone(ZoneId.systemDefault())
                    ?.toInstant()
                    ?.toEpochMilli() ?: 0L
            val place = musicPlaceOf(item) ?: MusicPlace("album", item.id.toString(), item.title.orEmpty())
            return LibraryEntry(MusicTile.Item(item), place, added)
        }

        private suspend fun <T> safe(block: suspend () -> T): T? =
            try {
                block()
            } catch (ex: Exception) {
                Timber.w(ex, "Your library: something didn't load")
                null
            }

        companion object {
            private const val MAX = 3000
            private const val TOP_SONGS = 500
        }
    }

/** Playlists has the first three; Albums and Artists have them all */
private enum class YoursSort(
    val label: String,
) {
    LAST("Last played"),
    NEWEST("Newest"),
    NAMES("A to Z"),
    MOST("Most played"),
}

/** What else is at the end of your playlists */
private enum class YoursExtra(
    val label: String,
    val icon: BenflixIcon,
) {
    SAVED("Saved on this phone", BenflixIcon.DOWNLOAD),
    FOUND("Being found", BenflixIcon.SEARCH),
    DISLIKED("Disliked", BenflixIcon.THUMB_DOWN),
    IMPORT("Import", BenflixIcon.PLUS),
}

/** The order picked for each filter, for as long as the app runs */
private val sorts = mutableStateMapOf<String, YoursSort>()

/** What the end of Yours' line of filters and its page share: the order, and whether a new playlist is being named */
@Stable
internal class YoursLine(
    val tab: String,
) {
    var naming by mutableStateOf(false)

    private val choices =
        when (tab) {
            MUSIC_PLAYLISTS -> YoursSort.entries - YoursSort.MOST
            MUSIC_ALBUMS, MUSIC_ARTISTS -> YoursSort.entries
            else -> emptyList()
        }

    internal val sortKey: String get() = (sorts[tab] ?: YoursSort.LAST).name

    /** Null where there is nothing to put in order (Songs, Listen, New music) */
    val buttons: (@Composable RowScope.() -> Unit)? =
        if (choices.isEmpty()) {
            null
        } else {
            {
                val now = sorts[tab] ?: YoursSort.LAST
                DoorFilterButton(
                    label = now.label,
                    selected = false,
                    onClick = { sorts[tab] = choices[(choices.indexOf(now) + 1) % choices.size] },
                )
                if (tab == MUSIC_PLAYLISTS) DoorFilterButton(label = "New playlist", selected = false, onClick = { naming = true })
            }
        }
}

@Composable
internal fun rememberYoursLine(section: String): YoursLine = remember(section) { YoursLine(section) }

/**
 * Yours: a wall of covers. OK plays one (an artist opens), holding OK shows its songs and can keep it at the front. The
 * page takes the colour of the cover you're on.
 */
@Composable
internal fun MusicYoursPage(
    tab: String,
    wide: Boolean,
    line: YoursLine,
    modifier: Modifier = Modifier,
    viewModel: MusicLibraryViewModel = hiltViewModel(),
    starter: MusicStartViewModel = hiltViewModel(),
) {
    LaunchedEffect(Unit) { viewModel.load() }
    LaunchedEffect(tab) { viewModel.loadAll(tab) }
    val sort = YoursSort.valueOf(line.sortKey)
    LaunchedEffect(sort) { if (sort == YoursSort.MOST) viewModel.loadMost() }
    val state by viewModel.state.collectAsState()
    val me by viewModel.musicMe.state.collectAsState()
    val isTv = rememberIsTv()
    var extra by rememberSaveable(tab) { mutableStateOf<String?>(null) }
    val top = if (wide) LocalTopBarOverlap.current else 0.dp
    val side = if (wide) BenflixSpace.tvEdge else BenflixSpace.phoneEdge
    if (line.naming) {
        NewPlaylistDialog(
            onDismiss = { line.naming = false },
            onCreate = {
                line.naming = false
                viewModel.newPlaylist(it)
            },
        )
    }
    val saved =
        if (isTv) {
            emptyList()
        } else {
            val all by viewModel.downloads.items.collectAsState()
            remember(all) { viewModel.downloads.visibleItems(all).filter { it.music } }
        }
    extra?.let { name ->
        BackHandler { extra = null }
        ExtraList(YoursExtra.valueOf(name), viewModel, state, me, saved, side, isTv, modifier.padding(top = top))
        return
    }

    val source =
        when (tab) {
            MUSIC_ALBUMS -> state.albums
            MUSIC_ARTISTS -> state.artists
            else -> state.playlists.takeIf { state.loaded || it.isNotEmpty() }
        }
    if (source == null) {
        MusicEmptyLine("Getting your music…", modifier.padding(horizontal = side).padding(top = top))
        return
    }
    val list =
        remember(source, sort, me.pins, me.recents, state.most) { yoursOrder(source, sort, me.pins, me.recents, state.most.orEmpty()) }
    val extras =
        if (tab != MUSIC_PLAYLISTS) {
            emptyList()
        } else {
            listOfNotNull(
                YoursExtra.SAVED.takeIf { !isTv },
                YoursExtra.FOUND.takeIf { state.beingFound.isNotEmpty() },
                YoursExtra.DISLIKED.takeIf { me.dislikes.isNotEmpty() || me.noArtists.isNotEmpty() },
                YoursExtra.IMPORT,
            )
        }
    val held = remember { HeldTile() }
    held.Menu()
    val lit = remember { mutableStateOf<MusicTile?>(null) }
    if (isTv) YoursLight(rememberStoppedOn(lit, REST_MS), list.firstOrNull()?.tile)

    // Back from what was opened here: the remote goes to its cover again
    val back = remember { FocusRequester() }
    val backTo = remember { viewModel.lastKey }
    LaunchedEffect(list.isEmpty()) {
        if (!isTv || backTo == null || list.isEmpty()) return@LaunchedEffect
        repeat(BACK_TRIES) {
            delay(BACK_MS)
            if (back.tryRequestFocus()) {
                viewModel.lastKey = null
                return@LaunchedEffect
            }
        }
    }
    BoxWithConstraints(modifier) {
        val across =
            when {
                wide -> ((maxWidth - side * 2) / WALL_COVER).toInt().coerceAtLeast(4)
                tab == MUSIC_PLAYLISTS -> 2
                else -> 3
            }
        // (never cut in half by the rounding of a pixel)
        val size = (maxWidth - side - (if (wide) BenflixSpace.tvOuterEdge else side) - WALL_GAP * (across - 1)) / across - 0.5.dp
        LazyVerticalGrid(
            state = rememberTapAgainGrid(),
            columns = GridCells.Fixed(across),
            contentPadding =
                PaddingValues(
                    start = side,
                    end = if (wide) BenflixSpace.tvOuterEdge else side,
                    top = top + 10.dp,
                    bottom = 48.dp,
                ),
            horizontalArrangement = Arrangement.spacedBy(WALL_GAP),
            verticalArrangement = Arrangement.spacedBy(WALL_GAP),
            modifier = Modifier.fillMaxSize(),
        ) {
            items(list, key = { it.place.key }) { entry ->
                MusicTileCard(
                    tile = entry.tile,
                    size = size,
                    onClick = {
                        viewModel.lastKey = entry.place.key
                        if (entry.tile.plays()) starter.play(entry.tile) else openTile(entry.tile, viewModel.navigationManager)
                    },
                    onFocus = { lit.value = entry.tile },
                    onLongClick = {
                        viewModel.lastKey = entry.place.key
                        held.hold(entry.tile)
                    },
                    modifier = if (entry.place.key == backTo) Modifier.focusRequester(back) else Modifier,
                )
            }
            items(extras, key = { it.name }) { more ->
                MusicCardFrame(
                    name = more.label,
                    line = null,
                    size = size,
                    onClick = {
                        viewModel.lastKey = more.name
                        if (more == YoursExtra.IMPORT) MusicPlaceNav.openAsk(import = true) else extra = more.name
                    },
                    modifier = if (more.name == backTo) Modifier.focusRequester(back) else Modifier,
                ) { ActionCover(more.label, more.icon, Modifier.fillMaxSize()) }
            }
        }
    }
}

/** The page in the colour of the cover the remote rests on */
@Composable
private fun YoursLight(
    lit: State<MusicTile?>,
    first: MusicTile?,
) {
    OwnPart {
        val tile = lit.value ?: first ?: return@OwnPart
        val item = (tile as? MusicTile.Item)?.item
        val drawn = item == null || item.type == BaseItemKind.PLAYLIST
        val own =
            if (drawn) {
                playlistCoverColors(tileName(tile), tile is MusicTile.Liked, (tile as? MusicTile.Mix)?.mix, item?.id)
            } else {
                emptyList()
            }
        val images = LocalImageUrlService.current
        coverLight(url = item?.takeIf { !drawn }?.let { images.musicCover(it, LIGHT_PX) }, own = own)
    }
}

/** Liked songs first, then your pins in the order you pinned them, then the rest in the order you picked */
private fun yoursOrder(
    source: List<LibraryEntry>,
    sort: YoursSort,
    pins: List<MusicPlace>,
    recents: List<MusicPlace>,
    most: List<String>,
): List<LibraryEntry> {
    val byKey = source.associateBy { it.place.key }
    val front = source.filter { it.place.kind == "liked" } + pins.mapNotNull { byKey[it.key] }
    val sorted =
        when (sort) {
            YoursSort.NEWEST -> {
                source.sortedByDescending { it.addedAt }
            }

            YoursSort.NAMES -> {
                source.sortedBy { tileName(it.tile).lowercase() }
            }

            YoursSort.MOST -> {
                val place = most.withIndex().associate { (i, id) -> id to i }
                source.sortedBy { place[it.place.id] ?: Int.MAX_VALUE }
            }

            // What you played lately first (newest first), then the rest as they came
            YoursSort.LAST -> {
                val place = recents.sortedByDescending { it.at }.withIndex().associate { (i, r) -> r.key to i }
                source.sortedBy { place[it.place.key] ?: Int.MAX_VALUE }
            }
        }
    // (one cover per album or playlist: a doubled one would close the page on some TVs)
    return (front + sorted).distinctBy { it.place.key }
}

/** One of the covers at the end of your playlists, opened: saved songs, playlists being found, or what you said no to */
@Composable
private fun ExtraList(
    extra: YoursExtra,
    viewModel: MusicLibraryViewModel,
    state: MusicLibraryState,
    me: MusicMeState,
    saved: List<DownloadedItem>,
    side: Dp,
    isTv: Boolean,
    modifier: Modifier = Modifier,
) {
    val first = remember { FocusRequester() }
    LaunchedEffect(Unit) {
        if (!isTv) return@LaunchedEffect
        delay(80)
        first.tryRequestFocus()
    }
    Column(modifier.fillMaxSize()) {
        MusicRowName(extra.label, Modifier.padding(start = side, end = side, top = 10.dp, bottom = 4.dp))
        val body = Modifier.fillMaxWidth().weight(1f)
        when (extra) {
            YoursExtra.DISLIKED -> {
                DislikedList(
                    dislikes = me.dislikes,
                    artists = me.noArtists,
                    side = side,
                    first = first,
                    onSong = viewModel::undislike,
                    onArtist = viewModel::unblockArtist,
                    modifier = body,
                )
            }

            YoursExtra.SAVED -> {
                if (saved.isEmpty()) {
                    MusicEmptyLine(
                        "Nothing saved yet. A song's More menu has Download, and so do albums and playlists.",
                        Modifier.padding(horizontal = side),
                    )
                    return@Column
                }
                LazyColumn(
                    state = rememberTapAgainList(),
                    contentPadding = PaddingValues(start = side, end = side, top = 8.dp, bottom = 48.dp),
                    modifier = body,
                ) {
                    itemsIndexed(saved, key = { _, d -> d.itemId.toString() }) { i, d ->
                        LibraryRow(
                            title = d.title,
                            line = d.subtitle.orEmpty(),
                            cover = { ActionCover(d.title, BenflixIcon.DOWNLOAD, Modifier.fillMaxSize()) },
                            onClick = { viewModel.playDownloaded(saved, i) },
                        )
                    }
                }
            }

            else -> {
                LazyColumn(
                    state = rememberTapAgainList(),
                    contentPadding = PaddingValues(start = side, end = side, top = 8.dp, bottom = 48.dp),
                    modifier = body,
                ) {
                    itemsIndexed(state.beingFound, key = { _, p -> p.id }) { i, p ->
                        LibraryRow(
                            title = p.name,
                            line = p.words,
                            cover = { ActionCover(p.name, BenflixIcon.DOWNLOAD, Modifier.fillMaxSize()) },
                            onClick = { MusicPlaceNav.openAsk() },
                            modifier = if (i == 0) Modifier.focusRequester(first) else Modifier,
                        )
                    }
                }
            }
        }
    }
}

private val WALL_COVER = 129.dp
private val WALL_GAP = 14.dp

/** Pixels of a cover that is only looked at for its colours */
private const val LIGHT_PX = 120
private const val BACK_TRIES = 20
private const val BACK_MS = 60L

/**
 * Yours > Disliked (Ben 2026-12-02): two tabs, Songs (thumbs-down songs) and Artists (Don't play this
 * artist). Pressing one takes it back.
 */
@Composable
private fun DislikedList(
    dislikes: List<com.github.damontecres.wholphin.services.MusicDislike>,
    artists: List<String>,
    side: androidx.compose.ui.unit.Dp,
    first: FocusRequester,
    onSong: (com.github.damontecres.wholphin.services.MusicDislike) -> Unit,
    onArtist: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    var showArtists by rememberSaveable { mutableStateOf(dislikes.isEmpty() && artists.isNotEmpty()) }
    Column(modifier) {
        Row(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            modifier = Modifier.padding(start = side, top = 10.dp),
        ) {
            DoorChip(
                label = "Songs (${dislikes.size})",
                door = BenflixDoor.MUSIC,
                selected = !showArtists,
                onClick = { showArtists = false },
            )
            DoorChip(
                label = "Artists (${artists.size})",
                door = BenflixDoor.MUSIC,
                selected = showArtists,
                onClick = { showArtists = true },
            )
        }
        Text(
            if (showArtists) {
                "These artists stay out of your mixes. Press one to let them back in."
            } else {
                "These songs are skipped in your mixes and shuffles. Press one to take the dislike back."
            },
            color = BenflixColors.Muted,
            fontSize = BenflixType.small,
            modifier = Modifier.padding(start = side, end = 8.dp, top = 8.dp),
        )
        val rows =
            if (showArtists) {
                artists.map { it to "Artist" }
            } else {
                dislikes.asReversed().map {
                    it.name.ifBlank { "A song" } to
                        it.artist
                }
            }
        if (rows.isEmpty()) {
            MusicEmptyLine(
                if (showArtists) "No artists turned off." else "No disliked songs.",
                Modifier.padding(horizontal = side, vertical = 12.dp),
            )
            return@Column
        }
        LazyColumn(
            state = rememberTapAgainList(),
            contentPadding = PaddingValues(start = side, end = 8.dp, top = 8.dp, bottom = 48.dp),
            modifier = Modifier.fillMaxWidth().weight(1f),
        ) {
            itemsIndexed(rows, key = { i, r -> "$showArtists-$i-${r.first}" }) { i, (title, line) ->
                LibraryRow(
                    title = title,
                    line = line,
                    cover = { ActionCover(title, if (showArtists) BenflixIcon.PERSON else BenflixIcon.THUMB_DOWN, Modifier.fillMaxSize()) },
                    onClick = {
                        if (showArtists) {
                            onArtist(artists[i])
                        } else {
                            onSong(dislikes.asReversed()[i])
                        }
                    },
                    modifier = if (i == 0) Modifier.focusRequester(first) else Modifier,
                )
            }
        }
    }
}

/** One line of a list in Yours: a small cover, the name and what it is */
@Composable
private fun LibraryRow(
    title: String,
    line: String,
    cover: @Composable () -> Unit,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val shape = BenflixShapes.Card
    Surface(
        onClick = onClick,
        shape = ClickableSurfaceDefaults.shape(shape),
        colors =
            ClickableSurfaceDefaults.colors(
                containerColor = Color.Transparent,
                contentColor = BenflixColors.Text,
                focusedContainerColor = BenflixColors.FocusRow,
                focusedContentColor = BenflixColors.Text,
            ),
        border = focusRing(shape),
        scale = ClickableSurfaceDefaults.scale(focusedScale = 1f),
        modifier = modifier.fillMaxWidth(),
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            modifier = Modifier.padding(6.dp),
        ) {
            Box(Modifier.size(56.dp)) { cover() }
            Column(Modifier.weight(1f)) {
                Text(
                    title,
                    color = BenflixColors.Text,
                    fontSize = BenflixType.body,
                    fontWeight = FontWeight.Medium,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    line,
                    color = BenflixColors.Muted,
                    fontSize = BenflixType.small,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }
}

/** New playlist: just its name */
@Composable
private fun NewPlaylistDialog(
    onDismiss: () -> Unit,
    onCreate: (String) -> Unit,
) {
    com.github.damontecres.wholphin.ui.touch.Dialog(onDismissRequest = onDismiss) {
        var name by rememberSaveable { mutableStateOf("") }
        val focus = remember { FocusRequester() }
        LaunchedEffect(Unit) { focus.tryRequestFocus() }
        Column(
            verticalArrangement = Arrangement.spacedBy(12.dp),
            modifier =
                Modifier
                    .background(BenflixColors.PanelHigh, BenflixShapes.Panel)
                    .padding(20.dp)
                    .width(360.dp),
        ) {
            Text("New playlist", color = BenflixColors.Text, fontSize = BenflixType.rowName, fontWeight = FontWeight.SemiBold)
            EditTextBox(
                value = name,
                onValueChange = { name = it },
                modifier = Modifier.fillMaxWidth().focusRequester(focus),
            )
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                MusicButton("Make it", BenflixIcon.CHECK, primary = true, onClick = { onCreate(name) })
                MusicButton("Cancel", null, onClick = onDismiss)
            }
        }
    }
}
