package com.github.damontecres.wholphin.ui.music

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.gestures.LocalBringIntoViewSpec
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import androidx.tv.material3.Text
import com.github.damontecres.wholphin.data.ServerRepository
import com.github.damontecres.wholphin.services.BenflixMusic
import com.github.damontecres.wholphin.services.MusicLibrary
import com.github.damontecres.wholphin.services.MusicMe
import com.github.damontecres.wholphin.services.MusicMix
import com.github.damontecres.wholphin.services.NavigationManager
import com.github.damontecres.wholphin.services.SongPreview
import com.github.damontecres.wholphin.ui.LocalImageUrlService
import com.github.damontecres.wholphin.ui.cards.CardPicture
import com.github.damontecres.wholphin.ui.cards.LocalCardNamesOff
import com.github.damontecres.wholphin.ui.components.BenflixNotices
import com.github.damontecres.wholphin.ui.components.StillPosters
import com.github.damontecres.wholphin.ui.discover.REST_MS
import com.github.damontecres.wholphin.ui.launchIO
import com.github.damontecres.wholphin.ui.nav.Destination
import com.github.damontecres.wholphin.ui.nav.LocalTopBarOverlap
import com.github.damontecres.wholphin.ui.nav.rememberTapAgainList
import com.github.damontecres.wholphin.ui.theme.BenflixColors
import com.github.damontecres.wholphin.ui.theme.BenflixShapes
import com.github.damontecres.wholphin.ui.theme.BenflixSpace
import com.github.damontecres.wholphin.ui.theme.BenflixType
import com.github.damontecres.wholphin.ui.touch.rememberIsTv
import com.github.damontecres.wholphin.ui.tryRequestFocus
import com.github.damontecres.wholphin.ui.util.LazyColumn
import com.github.damontecres.wholphin.ui.util.ScrollToTopBringIntoViewSpec
import com.github.damontecres.wholphin.ui.util.itemsIndexed
import com.github.damontecres.wholphin.ui.util.rememberCoverRowSpec
import com.github.damontecres.wholphin.ui.util.rememberStoppedOn
import com.github.damontecres.wholphin.ui.util.scrollAsOneBlock
import com.github.damontecres.wholphin.util.WholphinDispatchers
import com.github.damontecres.wholphin.util.launch
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.withContext
import timber.log.Timber
import javax.inject.Inject

/*
 * Music from scratch (Ben 2026-12-27), New music: the week's whole songs to try, the hits you're missing, lists people
 * love and live radio. OK goes through a list one song at a time (MusicOneSong.kt); on a phone the first whole song is
 * right there to hear and swipe.
 */

data class MusicNewState(
    /** This week's whole songs (null: not looked up yet) */
    val whole: List<NewSong>? = null,
    /** The best-known songs of artists you love that aren't on Glowfin */
    val missing: List<NewSong>? = null,
    val lists: List<MusicMix> = emptyList(),
    val radio: List<MusicMix> = emptyList(),
    val loaded: Boolean = false,
)

@HiltViewModel
class MusicNewViewModel
    @Inject
    constructor(
        private val music: BenflixMusic,
        private val library: MusicLibrary,
        private val musicMe: MusicMe,
        private val preview: SongPreview,
        private val serverRepository: ServerRepository,
        val navigationManager: NavigationManager,
    ) : ViewModel() {
        private val _state = MutableStateFlow(MusicNewState())
        val state: StateFlow<MusicNewState> = _state

        /** The station that is on (its key), and what the preview player does */
        val station = MutableStateFlow<String?>(null)
        val previewState get() = preview.state

        /** The cover something was opened from, so the remote goes back to it (once) */
        var lastKey: String? = null

        val name: String get() = serverRepository.currentUser?.name.orEmpty()

        fun load() {
            viewModelScope.launchIO {
                coroutineScope {
                    launch { safe { musicMe.load() } }
                    launch {
                        val whole = safe { wholeSongs(music, library) }
                        _state.update { it.copy(whole = whole ?: it.whole.orEmpty()) }
                    }
                    launch {
                        val missing =
                            safe {
                                music
                                    .themeAdds(MISSING)
                                    .filter { !it.have && it.asked == null && !musicMe.isNotForMe(it.artist, it.title) }
                                    .map { NewSong.of(it) }
                            }
                        _state.update { it.copy(missing = missing ?: it.missing.orEmpty()) }
                    }
                    launch {
                        val weekly = library.mixes().filter { it.catalogue }
                        val find = library.themes().themes.filter { it.group == "find" && it.key != MISSING }
                        _state.update { st ->
                            if (weekly.isEmpty() && find.isEmpty()) return@update st
                            st.copy(
                                lists = (weekly + find.filter { it.live.isBlank() }).distinctBy { it.key },
                                radio = find.filter { it.live.isNotBlank() }.distinctBy { it.key },
                            )
                        }
                    }
                }
                _state.update { it.copy(loaded = true) }
            }
        }

        /** OK on a list: one song at a time, or its page when it has to be set up first (ListenBrainz) */
        fun openList(
            mix: MusicMix,
            oneAtATime: (OneSongList) -> Unit,
        ) {
            stopRadio()
            if (mix.key != LISTENBRAINZ) {
                oneAtATime(OneSongList(mix.key, "in ${mix.name}"))
                return
            }
            viewModelScope.launch {
                val connected = safe { withContext(WholphinDispatchers.IO) { music.listenBrainz() } }
                if (connected.isNullOrBlank()) {
                    openTile(MusicTile.Mix(mix), navigationManager)
                } else {
                    oneAtATime(OneSongList(mix.key, "in ${mix.name}"))
                }
            }
        }

        /** OK on a station: live, and again to stop */
        fun radio(mix: MusicMix) {
            if (station.value == mix.key && preview.state.value.songId == SongPreview.LIVE_ID) {
                stopRadio()
                return
            }
            station.value = mix.key
            preview.listenLive(mix.live)
            BenflixNotices.pill("${stationName(mix)} is live. Press again to stop.")
        }

        fun stopRadio() {
            if (station.value == null) return
            station.value = null
            preview.stop()
        }

        private suspend fun <T> safe(block: suspend () -> T): T? =
            try {
                block()
            } catch (ex: CancellationException) {
                throw ex
            } catch (ex: Exception) {
                Timber.w(ex, "New music: something didn't load")
                null
            }

        internal companion object {
            const val MISSING = "find-missing"
            const val LISTENBRAINZ = "find-listenbrainz"
        }
    }

/** "KEXP just played" is the list's name; the station is KEXP */
private fun stationName(mix: MusicMix): String = mix.name.removeSuffix(" just played")

/** One row of New music */
private class NewRow(
    val key: String,
    val title: String,
    /** Small words after the name */
    val note: String,
    val cards: List<NewCard>,
)

private class NewCard(
    val key: String,
    val words: MusicOn,
    val onClick: () -> Unit,
    /** Holding OK: the whole list on its page */
    val onHold: () -> Unit,
    val picture: @Composable (Dp) -> Unit,
    val name: String,
    val line: String,
)

@OptIn(ExperimentalFoundationApi::class)
@Composable
internal fun MusicNewPage(
    wide: Boolean,
    modifier: Modifier = Modifier,
    viewModel: MusicNewViewModel = hiltViewModel(),
    inline: OneSongViewModel = hiltViewModel(key = "one-song-inline"),
) {
    LaunchedEffect(Unit) { viewModel.load() }
    DisposableEffect(viewModel) { onDispose { viewModel.stopRadio() } }
    val state by viewModel.state.collectAsState()
    val isTv = rememberIsTv()
    var one by remember { mutableStateOf<OneSongList?>(null) }
    one?.let { list ->
        OneSongPage(
            list = list,
            wide = wide,
            onClose = {
                one = null
                viewModel.load()
            },
            modifier = modifier,
        )
        return
    }

    // Phones: the week's first whole song, right on the page
    val phoneCard = !wide
    val inlineState by inline.state.collectAsState()
    if (phoneCard) {
        LaunchedEffect(Unit) { if (inline.state.value.song == null) inline.open(OneSongList(TRYING_KEY, "this week"), play = false) }
        DisposableEffect(inline) { onDispose { inline.leave() } }
    }

    val station by viewModel.station.collectAsState()
    val rows = newRows(state, viewModel, station, phoneCard, openList = { one = it })
    val first = rows.firstOrNull()?.cards?.firstOrNull()
    val lit = remember { mutableStateOf<MusicOn?>(null) }

    // Back from a list: the remote goes to the cover it was opened from
    val back = remember { FocusRequester() }
    val backTo = remember { viewModel.lastKey }
    LaunchedEffect(rows.isEmpty()) {
        if (!isTv || backTo == null || rows.isEmpty()) return@LaunchedEffect
        repeat(BACK_TRIES) {
            delay(BACK_MS)
            if (back.tryRequestFocus()) {
                viewModel.lastKey = null
                return@LaunchedEffect
            }
        }
    }

    BoxWithConstraints(modifier) {
        val pageWide = maxWidth
        val side = if (wide) BenflixSpace.tvEdge else BenflixSpace.phoneEdge
        Column(Modifier.fillMaxSize()) {
            if (isTv) {
                val empty = if (state.loaded) nothingNew() else gettingNew()
                MusicTop(pageWide, LocalTopBarOverlap.current, rememberStoppedOn(lit, REST_MS), first?.words ?: empty)
            } else if (wide) {
                Spacer(Modifier.height(LocalTopBarOverlap.current))
            }
            if (!isTv && rows.isEmpty() && inlineState.song == null) {
                if (state.loaded) {
                    MusicEmptyLine(NOTHING_NEW, Modifier.padding(horizontal = side))
                } else {
                    StillPosters(square = true)
                }
                return@Column
            }
            val defaultSpec = LocalBringIntoViewSpec.current
            val listTop = if (wide) 4.dp else 10.dp
            val listTopPx = with(LocalDensity.current) { listTop.toPx() }
            val toTop = remember(listTopPx) { ScrollToTopBringIntoViewSpec(listTopPx) }
            CompositionLocalProvider(
                LocalBringIntoViewSpec provides if (isTv) toTop else defaultSpec,
                LocalCardNamesOff provides isTv,
            ) {
                LazyColumn(
                    state = rememberTapAgainList(),
                    contentPadding = PaddingValues(top = listTop, bottom = 48.dp),
                    verticalArrangement = Arrangement.spacedBy(if (wide) 26.dp else 20.dp),
                    modifier = Modifier.fillMaxWidth().weight(1f),
                ) {
                    if (phoneCard) {
                        inlineState.song?.let { song ->
                            item(key = "first-song") {
                                Column(Modifier.padding(horizontal = side)) { OneSongPhone(inlineState, song, inline) }
                            }
                        }
                    }
                    rows.forEach { row ->
                        item(key = row.key) {
                            CompositionLocalProvider(LocalBringIntoViewSpec provides rememberCoverRowSpec(defaultSpec, side)) {
                                NewRowView(row, side, wide, isTv, lit, backTo, back) { viewModel.lastKey = it }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun NewRowView(
    row: NewRow,
    side: Dp,
    wide: Boolean,
    isTv: Boolean,
    lit: androidx.compose.runtime.MutableState<MusicOn?>,
    backTo: String?,
    back: FocusRequester,
    onOpen: (String) -> Unit,
) {
    val size = if (wide) 136.dp else 118.dp
    Column(Modifier.fillMaxWidth().scrollAsOneBlock()) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(14.dp),
            modifier = Modifier.padding(start = side, end = side, bottom = 8.dp),
        ) {
            MusicRowName(row.title)
            if (row.note.isNotBlank()) {
                Text(
                    text = row.note,
                    color = BenflixColors.Muted,
                    fontSize = BenflixType.small,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
        // (back from a list: the row stands where it was opened, also when that cover is far along it)
        val at = row.cards.indexOfFirst { it.key == backTo }.coerceAtLeast(0)
        LazyRow(
            state = rememberLazyListState(initialFirstVisibleItemIndex = at),
            contentPadding = PaddingValues(horizontal = side),
            horizontalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            itemsIndexed(row.cards, key = { _, card -> card.key }) { _, card ->
                MusicCardFrame(
                    name = card.name,
                    line = card.line,
                    size = size,
                    onClick = {
                        onOpen(card.key)
                        card.onClick()
                    },
                    onFocus = { lit.value = card.words },
                    onLongClick = {
                        onOpen(card.key)
                        card.onHold()
                    },
                    // (on a TV the top says what it is, and a drawn cover has its name on it)
                    nameUnder = !isTv && card.line.isNotBlank(),
                    modifier = if (card.key == backTo) Modifier.focusRequester(back) else Modifier,
                ) { card.picture(size) }
            }
        }
    }
}

@Composable
private fun newRows(
    state: MusicNewState,
    viewModel: MusicNewViewModel,
    station: String?,
    phone: Boolean,
    openList: (OneSongList) -> Unit,
): List<NewRow> =
    remember(state, station, phone) {
        val nav = viewModel.navigationManager

        fun song(
            song: NewSong,
            list: OneSongList,
            reason: String,
            story: String,
            onHold: () -> Unit,
        ) = NewCard(
            key = song.key,
            words =
                MusicOn(
                    key = song.key,
                    reason = reason,
                    title = song.title,
                    facts =
                        listOfNotNull(
                            song.artist,
                            (
                                song.away?.album ?: song.whole
                                    ?.second
                                    ?.data
                                    ?.productionYear
                                    ?.toString()
                            )?.takeIf { it.isNotBlank() && it != song.title },
                        ).joinToString(" · "),
                    story = story,
                    art = if (song.cover != null) MusicArt.Address(song.cover) else song.whole?.let { MusicArt.Cover(it.second) },
                ),
            onClick = {
                viewModel.stopRadio()
                openList(list.copy(from = song.key))
            },
            onHold = onHold,
            picture = { size -> SongPicture(song, size) },
            name = song.title,
            line = song.artist,
        )

        fun mix(
            mix: MusicMix,
            name: String,
            reason: String,
            story: String,
            onClick: () -> Unit,
        ) = NewCard(
            key = mix.key,
            words =
                MusicOn(
                    key = mix.key,
                    reason = reason,
                    title = name,
                    facts = "",
                    story = story,
                    art = MusicArt.Drawn(MusicTile.Mix(mix.copy(name = name))),
                ),
            onClick = onClick,
            onHold = { openTile(MusicTile.Mix(mix), nav) },
            picture = { size -> MixCover(name, emptyList(), Modifier.fillMaxSize(), size, mix = mix.copy(name = name)) },
            name = name,
            line = "",
        )

        listOfNotNull(
            // (a phone has them on the big card above)
            state.whole?.takeIf { it.isNotEmpty() && !phone }?.let { songs ->
                val count = if (songs.size == 1) "1 whole song" else "${songs.size} whole songs"
                NewRow(
                    "try",
                    "Try this week",
                    if (viewModel.name.isBlank()) "$count, picked for you" else "$count, picked for ${viewModel.name}",
                    songs.map {
                        song(
                            it,
                            OneSongList(TRYING_KEY, "this week"),
                            reason = "Picked for you, and here in full until Monday.",
                            story = "Press OK to hear its best part first. Keep it and it stays.",
                        ) { nav.navigateTo(Destination.MusicList("mix", TRYING_KEY, "Trying this week")) }
                    },
                )
            },
            state.missing?.takeIf { it.isNotEmpty() }?.let { songs ->
                NewRow(
                    "missing",
                    "Songs you're missing",
                    "",
                    songs.map {
                        song(
                            it,
                            OneSongList(MusicNewViewModel.MISSING, "you're missing"),
                            reason = "You love ${it.artist}, and don't have this one yet.",
                            story = "Press OK for 30 seconds of it. Get it brings the whole song to Glowfin.",
                        ) {
                            nav.navigateTo(Destination.MusicList("mix", MusicNewViewModel.MISSING, "Songs you're missing"))
                        }
                    },
                )
            },
            state.lists.takeIf { it.isNotEmpty() }?.let { lists ->
                NewRow(
                    "lists",
                    "Lists to go through",
                    "",
                    lists.map { list ->
                        mix(
                            list,
                            list.name,
                            reason = list.line.trimEnd('.') + ".",
                            story = "Press OK to hear them one at a time. Hold OK to see the whole list.",
                        ) { viewModel.openList(list, openList) }
                    },
                )
            },
            state.radio.takeIf { it.isNotEmpty() }?.let { stations ->
                NewRow(
                    "radio",
                    "Live radio",
                    "",
                    stations.map { list ->
                        val on = station == list.key
                        mix(
                            list,
                            stationName(list),
                            reason = if (on) "On now. Press OK to stop." else list.line.trimEnd('.') + ".",
                            story = "Press OK to listen live. Hold OK to see what it just played.",
                        ) { viewModel.radio(list) }
                    },
                )
            },
        )
    }

@Composable
private fun SongPicture(
    song: NewSong,
    size: Dp,
) {
    val images = LocalImageUrlService.current
    val px = with(LocalDensity.current) { size.roundToPx() }
    CardPicture(
        model = song.cover ?: song.whole?.let { images.musicCover(it.second, px) },
        name = song.title,
        door = BenflixColors.Music,
        small = true,
        modifier = Modifier.fillMaxSize().clip(BenflixShapes.Card),
    )
}

private fun nothingNew() = MusicOn("nothing", "Nothing new right now.", "", "", NOTHING_NEW, null)

private fun gettingNew() = MusicOn("getting", "Looking for new music…", "", "", "This can take a few seconds.", null)

private const val NOTHING_NEW = "Tower picks new songs every week from what you play. They show up here by themselves."
private const val BACK_TRIES = 20
private const val BACK_MS = 60L
