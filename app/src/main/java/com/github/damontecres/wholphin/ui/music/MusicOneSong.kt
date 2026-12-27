package com.github.damontecres.wholphin.ui.music

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import androidx.tv.material3.Text
import coil3.compose.AsyncImage
import com.github.damontecres.wholphin.data.ServerRepository
import com.github.damontecres.wholphin.data.model.BaseItem
import com.github.damontecres.wholphin.services.BenflixMusic
import com.github.damontecres.wholphin.services.MusicLibrary
import com.github.damontecres.wholphin.services.MusicMe
import com.github.damontecres.wholphin.services.MusicService
import com.github.damontecres.wholphin.services.MusicSong
import com.github.damontecres.wholphin.services.SongPreview
import com.github.damontecres.wholphin.services.TryingSong
import com.github.damontecres.wholphin.ui.LocalImageUrlService
import com.github.damontecres.wholphin.ui.components.BenflixIcon
import com.github.damontecres.wholphin.ui.door.SongWave
import com.github.damontecres.wholphin.ui.door.coverLight
import com.github.damontecres.wholphin.ui.launchIO
import com.github.damontecres.wholphin.ui.nav.LocalTopBarOverlap
import com.github.damontecres.wholphin.ui.onMain
import com.github.damontecres.wholphin.ui.theme.BenflixColors
import com.github.damontecres.wholphin.ui.theme.BenflixShapes
import com.github.damontecres.wholphin.ui.theme.BenflixSpace
import com.github.damontecres.wholphin.ui.theme.BenflixType
import com.github.damontecres.wholphin.ui.theme.BenflixWeight
import com.github.damontecres.wholphin.ui.theme.TitleColors
import com.github.damontecres.wholphin.ui.touch.rememberIsTv
import com.github.damontecres.wholphin.ui.tryRequestFocus
import com.github.damontecres.wholphin.ui.util.OwnPart
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.update
import timber.log.Timber
import javax.inject.Inject

/*
 * Music from scratch (Ben 2026-12-27): new music one song at a time. A song Tower put here for the week plays in full,
 * its best part first: Keep it, Not for me, From the start. A song Glowfin doesn't have plays 30 seconds: Get it, Not
 * for me, Next. On a phone the cover can be swiped, right to keep and left to pass.
 */

/** A song you may not know yet: a whole one that is here for the week, or one Glowfin doesn't have */
data class NewSong(
    val key: String,
    val title: String,
    val artist: String,
    val cover: String?,
    /** Here in full until Monday */
    val whole: Pair<TryingSong, BaseItem>? = null,
    val away: MusicSong? = null,
) {
    companion object {
        fun of(song: MusicSong) = NewSong("a-${song.id}", song.title, song.artist, song.cover, away = song)
    }
}

/** A list to go through one song at a time */
data class OneSongList(
    /** Tower's name for it ("trying" = this week's whole songs) */
    val key: String,
    /** "this week", "in Hot 100 this week": after "1 of 10" */
    val where: String,
    /** Start on this song */
    val from: String? = null,
)

data class OneSongState(
    val list: OneSongList? = null,
    val songs: List<NewSong> = emptyList(),
    val at: Int = 0,
    val loaded: Boolean = false,
    val failed: Boolean = false,
    val busy: Boolean = false,
    /** From its best part (false: from the start) */
    val bestPart: Boolean = true,
    /** Has started playing (a phone waits for a tap) */
    val started: Boolean = false,
    /** What happened to the last song */
    val words: String = "",
) {
    val song: NewSong? get() = songs.getOrNull(at)
}

/** This week's whole songs, each with its item on Tower */
internal suspend fun wholeSongs(
    music: BenflixMusic,
    library: MusicLibrary,
): List<NewSong> {
    val trying = music.trying()
    if (trying.isEmpty()) return emptyList()
    val items = library.songs(trying.map { it.id }).associateBy { it.id }
    return trying
        .mapNotNull { t -> items[t.id]?.let { NewSong("w-${t.id}", t.title, t.artist, t.cover.ifBlank { null }, whole = t to it) } }
        .distinctBy { it.key }
}

@HiltViewModel
class OneSongViewModel
    @Inject
    constructor(
        private val music: BenflixMusic,
        private val library: MusicLibrary,
        private val musicService: MusicService,
        private val musicMe: MusicMe,
        private val preview: SongPreview,
        private val serverRepository: ServerRepository,
    ) : ViewModel() {
        private val _state = MutableStateFlow(OneSongState())
        val state: StateFlow<OneSongState> = _state

        private var playing: Job? = null

        fun open(
            list: OneSongList,
            play: Boolean,
        ) {
            _state.value = OneSongState(list = list)
            viewModelScope.launchIO {
                val songs =
                    try {
                        if (list.key == TRYING_KEY) {
                            wholeSongs(music, library)
                        } else {
                            music
                                .themeAdds(list.key)
                                .filter { !it.have && it.asked == null && !musicMe.isNotForMe(it.artist, it.title) }
                                .map { NewSong.of(it) }
                        }
                    } catch (ex: CancellationException) {
                        throw ex
                    } catch (ex: Exception) {
                        Timber.w(ex, "New music: %s", list.key)
                        null
                    }
                val at = songs.orEmpty().indexOfFirst { it.key == list.from }.coerceAtLeast(0)
                _state.value = OneSongState(list, songs.orEmpty(), at, loaded = true, failed = songs == null)
                if (play) onMain { start(bestPart = true) }
            }
        }

        fun start(bestPart: Boolean) {
            val song = _state.value.song ?: return
            _state.update { it.copy(bestPart = bestPart, started = true) }
            playing?.cancel()
            playing =
                viewModelScope.launchIO {
                    try {
                        val whole = song.whole
                        if (whole != null) {
                            onMain { preview.stop() }
                            musicService.playOneFrom(whole.second, if (bestPart) whole.first.chorus * 1000L else 0L)
                        } else {
                            song.away?.let { away -> onMain { preview.play(away.id) } }
                        }
                    } catch (ex: CancellationException) {
                        throw ex
                    } catch (ex: Exception) {
                        Timber.w(ex, "New music: play %s", song.title)
                    }
                }
        }

        fun decide(keep: Boolean) {
            val song = _state.value.song ?: return
            if (_state.value.busy) return
            _state.update { it.copy(busy = true) }
            viewModelScope.launchIO {
                val words =
                    try {
                        val whole = song.whole
                        val away = song.away
                        when {
                            whole != null -> {
                                if (keep) music.keepTrying(whole.first.id) else music.passTrying(whole.first.id)
                            }

                            away != null && keep -> {
                                music.ask("song", away.id)
                                val admin = serverRepository.currentUserDto?.policy?.isAdministrator == true
                                if (admin) "it's on its way to Glowfin" else "asked for. It comes in after a yes"
                            }

                            else -> {
                                musicMe.notForMe(song.artist, song.title, true)
                                "won't be picked for you again"
                            }
                        }
                    } catch (ex: CancellationException) {
                        throw ex
                    } catch (ex: Exception) {
                        Timber.w(ex, "New music: %s", song.title)
                        // (the song stays, so it can be tried again)
                        _state.update { it.copy(busy = false, words = ex.message ?: "Couldn't reach Tower. Try again in a minute.") }
                        return@launchIO
                    }
                _state.update { it.copy(busy = false, words = "${song.title}: $words") }
                onMain { next() }
            }
        }

        fun next() {
            val st = _state.value
            _state.value = st.copy(at = st.at + 1, started = false)
            if (_state.value.song != null) {
                if (st.started) start(bestPart = true)
            } else if (st.started) {
                preview.stop()
                if (st.song?.whole != null) viewModelScope.launchIO { musicService.stop() }
            }
        }

        /** Leaving: a song that was only being tried stops. On the main thread, like [next]. */
        fun leave() {
            playing?.cancel()
            val whole = _state.value.song?.whole
            _state.update { it.copy(started = false) }
            preview.stop()
            viewModelScope.launchIO {
                if (whole != null && musicService.state.value.currentAudio
                        ?.id == whole.second.id
                ) {
                    musicService.stop()
                }
            }
        }

        /** How far the song is, 0 to 1. Call on the main thread. */
        internal fun progress(previewSince: Long): Float {
            if (_state.value.song?.whole == null) {
                return if (previewSince == 0L) 0f else (System.currentTimeMillis() - previewSince) / PREVIEW_MS
            }
            val player = musicService.player
            val length = player.duration.takeIf { it > 0 } ?: return 0f
            return player.currentPosition.toFloat() / length
        }

        val previewState get() = preview.state

        private companion object {
            const val PREVIEW_MS = 30_000f
        }
    }

/** One list of new songs, one at a time, over the whole page. Back closes it. */
@Composable
internal fun OneSongPage(
    list: OneSongList,
    wide: Boolean,
    onClose: () -> Unit,
    modifier: Modifier = Modifier,
    viewModel: OneSongViewModel = hiltViewModel(key = "one-song"),
) {
    LaunchedEffect(list) { viewModel.open(list, play = true) }
    DisposableEffect(viewModel) { onDispose { viewModel.leave() } }
    BackHandler(onBack = onClose)
    val state by viewModel.state.collectAsState()
    val isTv = rememberIsTv()
    val main = remember { FocusRequester() }
    val mine = state.list == list
    val song = state.song.takeIf { mine }
    LaunchedEffect(state.loaded, song?.key, mine) {
        if (!isTv || !mine || !state.loaded) return@LaunchedEffect
        delay(FOCUS_MS)
        main.tryRequestFocus()
    }
    if (song == null) {
        Column(
            verticalArrangement = Arrangement.spacedBy(16.dp),
            modifier =
                modifier
                    .fillMaxSize()
                    .padding(horizontal = if (wide) BenflixSpace.tvEdge else BenflixSpace.phoneEdge)
                    .padding(top = (if (wide) LocalTopBarOverlap.current else 0.dp) + 24.dp),
        ) {
            Text(
                text =
                    when {
                        !mine || !state.loaded -> "Getting the songs…"
                        state.failed -> "Tower isn't answering right now. Try again in a minute."
                        state.songs.isEmpty() -> "Nothing new in here right now. New songs come in every week."
                        else -> "That's all of them for now."
                    },
                color = BenflixColors.Text,
                fontSize = BenflixType.titleLong,
                lineHeight = BenflixType.titleLong * 1.2f,
                fontWeight = FontWeight.Light,
            )
            if (state.words.isNotBlank() && mine) Text(state.words, color = BenflixColors.Soft, fontSize = BenflixType.body)
            if (mine && state.loaded) {
                MusicButton("Done", BenflixIcon.CHECK, onClick = onClose, primary = true, modifier = Modifier.focusRequester(main))
            }
        }
        return
    }
    if (wide) {
        OneSongWide(state, song, viewModel, main, modifier)
    } else {
        Column(
            modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = BenflixSpace.phoneEdge, vertical = 12.dp),
        ) { OneSongPhone(state, song, viewModel) }
    }
}

@Composable
private fun songCover(
    song: NewSong,
    px: Int,
): String? {
    val images = LocalImageUrlService.current
    return song.cover?.ifBlank { null } ?: remember(song.key) { song.whole?.let { images.musicCover(it.second, px) } }
}

/** "1 of 10 this week" */
private fun OneSongState.count(): String = "${at + 1} of ${songs.size} ${list?.where.orEmpty()}".trim()

private fun OneSongState.how(song: NewSong): String =
    when {
        song.whole == null -> "30 seconds of it. Glowfin doesn't have this song yet."
        !started -> "It's here in full until Monday. Keep it and it stays."
        !bestPart -> "Playing from the start."
        song.whole.first.chorus > 0 -> "Playing the best part first."
        else -> "It's here in full until Monday. Keep it and it stays."
    }

@Composable
private fun OneSongWave(
    song: NewSong,
    started: Boolean,
    viewModel: OneSongViewModel,
    colors: TitleColors?,
    modifier: Modifier = Modifier,
) {
    OwnPart {
        val preview by viewModel.previewState.collectAsState()
        val at = remember(song.key) { mutableFloatStateOf(0f) }
        val on = song.whole != null || (preview.songId == song.away?.id && !preview.loading)
        LaunchedEffect(song.key, on, started) {
            if (!on || !started) return@LaunchedEffect
            val since = System.currentTimeMillis()
            while (true) {
                at.floatValue = viewModel.progress(since)
                delay(WAVE_MS)
            }
        }
        SongWave(
            song = song.key,
            progress = { at.floatValue },
            modifier = modifier,
            colors = (colors ?: TitleColors.Glowfin).lines,
        )
    }
}

@Composable
private fun OneSongWide(
    state: OneSongState,
    song: NewSong,
    viewModel: OneSongViewModel,
    main: FocusRequester,
    modifier: Modifier,
) {
    val colors = coverLight(songCover(song, SMALL_PX))
    BoxWithConstraints(modifier.fillMaxSize()) {
        val top = LocalTopBarOverlap.current
        // (a TV has room for the drawing's 250; a phone on its side gets what is left)
        val cover = minOf(COVER_WIDE, maxHeight - top - UNDER_COVER).coerceAtLeast(COVER_LEAST)
        val px = with(LocalDensity.current) { cover.roundToPx() }
        Column(
            Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(start = BenflixSpace.tvEdge, end = BenflixSpace.tvOuterEdge, top = top + 14.dp, bottom = 24.dp),
        ) {
            Row(horizontalArrangement = Arrangement.spacedBy(30.dp)) {
                AsyncImage(
                    model = songCover(song, px),
                    contentDescription = null,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.size(cover).clip(BenflixShapes.Card),
                )
                Column(Modifier.weight(1f).padding(top = 12.dp)) {
                    Text(state.count(), color = BenflixColors.Muted, fontSize = BenflixType.body)
                    Text(
                        text = song.title,
                        color = BenflixColors.Text,
                        fontSize = BenflixType.hero,
                        lineHeight = BenflixType.hero * 1.15f,
                        fontWeight = FontWeight.Light,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.padding(top = 6.dp),
                    )
                    Text(
                        text = song.artist,
                        color = BenflixColors.Text,
                        fontSize = BenflixType.rowName,
                        fontWeight = BenflixWeight.Press,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.padding(top = 6.dp),
                    )
                    Text(
                        text = state.how(song),
                        color = BenflixColors.Soft,
                        fontSize = BenflixType.body,
                        modifier = Modifier.padding(top = 10.dp),
                    )
                    if (state.words.isNotBlank()) {
                        Text(
                            text = state.words,
                            color = BenflixColors.Muted,
                            fontSize = BenflixType.small,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.padding(top = 10.dp),
                        )
                    }
                }
            }
            OneSongWave(song, state.started, viewModel, colors, Modifier.fillMaxWidth().padding(top = 24.dp).height(50.dp))
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                modifier = Modifier.fillMaxWidth().padding(top = 22.dp),
            ) {
                MusicButton(
                    if (song.whole != null) "Keep it" else "Get it",
                    if (song.whole != null) BenflixIcon.HEART else BenflixIcon.PLUS,
                    onClick = { viewModel.decide(true) },
                    primary = true,
                    modifier = Modifier.focusRequester(main),
                )
                MusicButton("Not for me", BenflixIcon.CLOSE, onClick = { viewModel.decide(false) })
                if (song.whole != null) {
                    MusicButton("From the start", BenflixIcon.PREVIOUS, onClick = { viewModel.start(bestPart = false) })
                } else {
                    MusicButton("Next", BenflixIcon.NEXT, onClick = viewModel::next)
                }
                Spacer(Modifier.weight(1f))
                val coming = state.songs.drop(state.at + 1).take(3)
                if (coming.isNotEmpty()) {
                    Text("Next", color = BenflixColors.Muted, fontSize = BenflixType.body)
                    coming.forEach { CoverImage(songCover(it, SMALL_PX), Modifier.size(40.dp), shape = BenflixShapes.Small) }
                }
            }
        }
    }
}

/** A phone: the cover to swipe, the name, the wave and two big buttons. It plays when the cover is tapped. */
@Composable
internal fun OneSongPhone(
    state: OneSongState,
    song: NewSong,
    viewModel: OneSongViewModel,
) {
    val colors = coverLight(songCover(song, SMALL_PX))
    var drag by remember(song.key) { mutableFloatStateOf(0f) }
    val far = with(LocalDensity.current) { SWIPE_FAR.toPx() }
    Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.fillMaxWidth()) {
        Row(Modifier.fillMaxWidth().padding(bottom = 12.dp)) {
            Text(
                if (state.list?.key == TRYING_KEY) "Try this week" else state.list?.where.orEmpty(),
                color = BenflixColors.Soft,
                fontSize = BenflixType.body,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f),
            )
            Text("${state.at + 1} of ${state.songs.size}", color = BenflixColors.Soft, fontSize = BenflixType.body)
        }
        BoxWithConstraints(contentAlignment = Alignment.Center, modifier = Modifier.fillMaxWidth()) {
            val side: Dp = minOf(maxWidth - 32.dp, COVER_PHONE)
            val px = with(LocalDensity.current) { side.roundToPx() }
            state.songs.getOrNull(state.at + 1)?.let { after ->
                CoverImage(
                    songCover(after, px),
                    Modifier
                        .size(side)
                        .graphicsLayer {
                            rotationZ = 2.5f
                            alpha = .3f
                        },
                    shape = BenflixShapes.Panel,
                )
            }
            Box(
                Modifier
                    .size(side)
                    .graphicsLayer {
                        translationX = drag
                        rotationZ = drag / 40f
                    }.pointerInput(song.key) {
                        detectHorizontalDragGestures(
                            onDragEnd = {
                                val at = drag
                                drag = 0f
                                if (at > far) {
                                    viewModel.decide(true)
                                } else if (at < -far) {
                                    viewModel.decide(false)
                                }
                            },
                            onDragCancel = { drag = 0f },
                        ) { change, moved ->
                            change.consume()
                            drag += moved
                        }
                    },
            ) {
                CoverImage(songCover(song, px), Modifier.fillMaxSize(), shape = BenflixShapes.Panel)
                if (!state.started) {
                    Box(Modifier.align(Alignment.Center)) {
                        MusicButton(
                            if (song.whole != null) "Hear it" else "Hear 30 seconds",
                            BenflixIcon.PLAY,
                            onClick = { viewModel.start(bestPart = true) },
                            primary = true,
                        )
                    }
                }
            }
        }
        Column(Modifier.fillMaxWidth().padding(top = 16.dp)) {
            Text(
                text = song.title,
                color = BenflixColors.Text,
                fontSize = BenflixType.titleLong,
                fontWeight = FontWeight.Light,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                text = song.artist,
                color = BenflixColors.Text,
                fontSize = BenflixType.body,
                fontWeight = BenflixWeight.Press,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            OneSongWave(song, state.started, viewModel, colors, Modifier.fillMaxWidth().padding(top = 8.dp).height(30.dp))
        }
        Row(
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.padding(top = 14.dp),
        ) {
            MusicButton("Not for me", BenflixIcon.CLOSE, onClick = { viewModel.decide(false) })
            MusicButton(
                if (song.whole != null) "Keep it" else "Get it",
                if (song.whole != null) BenflixIcon.HEART else BenflixIcon.PLUS,
                onClick = { viewModel.decide(true) },
                primary = true,
            )
            if (song.whole != null) {
                if (state.started) MusicButton(null, BenflixIcon.PREVIOUS, onClick = { viewModel.start(bestPart = false) })
            } else {
                MusicButton(null, BenflixIcon.NEXT, onClick = viewModel::next)
            }
        }
        Text(
            text = state.words.ifBlank { "You can swipe too" },
            color = BenflixColors.Muted,
            fontSize = BenflixType.small,
            textAlign = TextAlign.Center,
            maxLines = 2,
            modifier = Modifier.padding(PaddingValues(top = 10.dp)),
        )
    }
}

private const val FOCUS_MS = 80L
private const val WAVE_MS = 500L

/** Pixels of the small covers, also enough for the page's colours */
private const val SMALL_PX = 120
private val COVER_WIDE = 250.dp
private val COVER_LEAST = 120.dp
private val COVER_PHONE = 340.dp

/** The wave and the buttons under the cover */
private val UNDER_COVER = 190.dp
private val SWIPE_FAR = 80.dp
