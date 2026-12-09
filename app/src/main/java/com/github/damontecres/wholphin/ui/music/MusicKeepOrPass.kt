package com.github.damontecres.wholphin.ui.music

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import androidx.tv.material3.Text
import coil3.compose.AsyncImage
import com.github.damontecres.wholphin.data.ServerRepository
import com.github.damontecres.wholphin.data.model.BaseItem
import com.github.damontecres.wholphin.services.BenflixMusic
import com.github.damontecres.wholphin.services.MusicService
import com.github.damontecres.wholphin.services.TryingSong
import com.github.damontecres.wholphin.ui.LocalImageUrlService
import com.github.damontecres.wholphin.ui.components.BenflixIcon
import com.github.damontecres.wholphin.ui.launchIO
import com.github.damontecres.wholphin.ui.theme.BenflixColors
import com.github.damontecres.wholphin.ui.theme.BenflixType
import com.github.damontecres.wholphin.ui.touch.rememberIsTv
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.update
import org.jellyfin.sdk.api.client.ApiClient
import org.jellyfin.sdk.api.client.extensions.itemsApi
import org.jellyfin.sdk.model.api.request.GetItemsRequest
import timber.log.Timber
import javax.inject.Inject

/** Keep or pass (new music picks A3): one tried song at a time, playing from its chorus */
data class KeepOrPassState(
    val songs: List<Pair<TryingSong, BaseItem>> = emptyList(),
    val at: Int = 0,
    val loaded: Boolean = false,
    val busy: Boolean = false,
    /** What happened to the last song ("Kept · it's in your music now") */
    val words: String = "",
)

@HiltViewModel
class KeepOrPassViewModel
    @Inject
    constructor(
        private val benflixMusic: BenflixMusic,
        private val musicService: MusicService,
        private val api: ApiClient,
        private val serverRepository: ServerRepository,
    ) : ViewModel() {
        private val _state = MutableStateFlow(KeepOrPassState())
        val state: StateFlow<KeepOrPassState> = _state

        fun load() =
            viewModelScope.launchIO {
                val songs =
                    try {
                        val tried = benflixMusic.trying()
                        val items =
                            if (tried.isEmpty()) {
                                emptyMap()
                            } else {
                                api.itemsApi
                                    .getItems(
                                        GetItemsRequest(
                                            userId = serverRepository.currentUser?.id,
                                            ids = tried.map { it.id },
                                            fields = com.github.damontecres.wholphin.ui.SongListFields,
                                        ),
                                    ).content.items
                                    .associateBy { it.id }
                            }
                        tried.mapNotNull { t -> items[t.id]?.let { t to BaseItem(it, false) } }
                    } catch (ex: Exception) {
                        Timber.w(ex, "Keep or pass")
                        emptyList()
                    }
                _state.update { KeepOrPassState(songs = songs, loaded = true) }
                playCurrent(fromChorus = true)
            }

        private suspend fun playCurrent(fromChorus: Boolean) {
            val s = _state.value
            val (t, item) = s.songs.getOrNull(s.at) ?: return
            try {
                musicService.playOneFrom(item, if (fromChorus) t.chorus * 1000L else 0L)
            } catch (ex: Exception) {
                Timber.w(ex, "Keep or pass: play %s", t.title)
            }
        }

        fun fromStart() = viewModelScope.launchIO { playCurrent(fromChorus = false) }

        fun decide(keep: Boolean) =
            viewModelScope.launchIO {
                val s = _state.value
                val cur = s.songs.getOrNull(s.at) ?: return@launchIO
                if (s.busy) return@launchIO
                _state.update { it.copy(busy = true) }
                val words =
                    try {
                        if (keep) benflixMusic.keepTrying(cur.first.id) else benflixMusic.passTrying(cur.first.id)
                    } catch (ex: Exception) {
                        Timber.w(ex, "Keep or pass")
                        ex.message ?: "Couldn't reach Tower. Try again in a minute."
                    }
                _state.update { it.copy(at = it.at + 1, words = "${cur.first.title}: $words", busy = false) }
                if (_state.value.at < _state.value.songs.size) {
                    playCurrent(fromChorus = true)
                } else {
                    musicService.stop()
                }
            }
    }

/**
 * Keep or pass (new music picks A3, Ben 2026-12-09): the week's tried songs one big cover at a time, playing from the
 * chorus. Keep moves the song into Music for good, Pass deletes it and it's never suggested again. On a phone, swipe
 * the cover right to keep or left to pass; on TV, Left and Right move between Pass and Keep.
 */
@Composable
fun KeepOrPass(
    onClose: () -> Unit,
    modifier: Modifier = Modifier,
    viewModel: KeepOrPassViewModel = hiltViewModel(),
) {
    LaunchedEffect(Unit) { viewModel.load() }
    val state by viewModel.state.collectAsState()
    BackHandler(onBack = onClose)
    val isTv = rememberIsTv()
    val imageUrlService = LocalImageUrlService.current
    val keepFocus = remember { FocusRequester() }
    var drag by remember(state.at) { mutableFloatStateOf(0f) }
    val cur = state.songs.getOrNull(state.at)
    Box(modifier = modifier.fillMaxSize().background(Color.Black), contentAlignment = Alignment.Center) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center,
            modifier = Modifier.padding(horizontal = 24.dp, vertical = 16.dp),
        ) {
            Text("Keep or pass", fontSize = BenflixType.pageTitle, fontWeight = FontWeight.SemiBold, color = BenflixColors.Text)
            Spacer(Modifier.height(8.dp))
            when {
                !state.loaded -> {
                    Text("Getting this week's songs…", fontSize = BenflixType.body, color = BenflixColors.Soft)
                }

                cur == null -> {
                    Text(
                        if (state.songs.isEmpty()) {
                            "No whole songs to try right now. New ones come in each week when you open Music."
                        } else {
                            "That's all of them for this week."
                        },
                        fontSize = BenflixType.body,
                        color = BenflixColors.Soft,
                        textAlign = TextAlign.Center,
                    )
                    Spacer(Modifier.height(16.dp))
                    MusicButton("Done", BenflixIcon.CHECK, onClick = onClose, primary = true, modifier = Modifier.focusRequester(keepFocus))
                }

                else -> {
                    Text(
                        "${state.at + 1} of ${state.songs.size} · Trying this week",
                        fontSize = BenflixType.small,
                        color = BenflixColors.Soft,
                    )
                    Spacer(Modifier.height(12.dp))
                    val side = if (isTv) 220.dp else 260.dp
                    AsyncImage(
                        model = cur.first.cover.ifBlank { imageUrlService.musicCover(cur.second, 600) },
                        contentDescription = null,
                        contentScale = ContentScale.Crop,
                        modifier =
                            Modifier
                                .size(side)
                                .graphicsLayer {
                                    translationX = drag
                                    rotationZ = drag / 40f
                                }.clip(RoundedCornerShape(12.dp))
                                .background(BenflixColors.Text.copy(alpha = 0.08f))
                                .then(
                                    if (isTv) {
                                        Modifier
                                    } else {
                                        Modifier.pointerInput(state.at) {
                                            detectHorizontalDragGestures(
                                                onDragEnd = {
                                                    when {
                                                        drag > 160f -> viewModel.decide(true)
                                                        drag < -160f -> viewModel.decide(false)
                                                    }
                                                    drag = 0f
                                                },
                                                onDragCancel = { drag = 0f },
                                            ) { _, d -> drag += d }
                                        }
                                    },
                                ),
                    )
                    Spacer(Modifier.height(14.dp))
                    Text(
                        cur.first.title,
                        fontSize = BenflixType.rowName,
                        fontWeight = FontWeight.SemiBold,
                        color = BenflixColors.Text,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Text(
                        cur.first.artist,
                        fontSize = BenflixType.body,
                        color = BenflixColors.Soft,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Spacer(Modifier.height(6.dp))
                    Text(
                        if (cur.first.chorus > 0) "Playing the chorus" else "Playing from the start",
                        fontSize = BenflixType.small,
                        color = BenflixColors.Music,
                    )
                    Spacer(Modifier.height(16.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
                        MusicButton("Pass", BenflixIcon.CLOSE, onClick = { viewModel.decide(false) })
                        MusicButton("From the start", BenflixIcon.PREVIOUS, onClick = viewModel::fromStart)
                        MusicButton(
                            "Keep",
                            BenflixIcon.HEART,
                            onClick = { viewModel.decide(true) },
                            primary = true,
                            modifier = Modifier.focusRequester(keepFocus),
                        )
                    }
                    if (!isTv) {
                        Spacer(Modifier.height(10.dp))
                        Text("Swipe right to keep, left to pass", fontSize = BenflixType.small, color = BenflixColors.Soft)
                    }
                }
            }
            if (state.words.isNotBlank()) {
                Spacer(Modifier.height(14.dp))
                Text(state.words, fontSize = BenflixType.small, color = BenflixColors.Soft, maxLines = 2, textAlign = TextAlign.Center)
            }
        }
    }
    LaunchedEffect(state.at, state.loaded) {
        if (isTv && state.loaded) {
            try {
                keepFocus.requestFocus()
            } catch (_: IllegalStateException) {
            }
        }
    }
}
