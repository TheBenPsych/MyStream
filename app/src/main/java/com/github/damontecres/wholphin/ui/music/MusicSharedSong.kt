package com.github.damontecres.wholphin.ui.music

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import androidx.tv.material3.Text
import coil3.compose.AsyncImage
import com.github.damontecres.wholphin.services.BenflixMusic
import com.github.damontecres.wholphin.services.MusicSong
import com.github.damontecres.wholphin.services.SongPreview
import com.github.damontecres.wholphin.ui.components.BenflixIcon
import com.github.damontecres.wholphin.ui.launchIO
import com.github.damontecres.wholphin.ui.theme.BenflixColors
import com.github.damontecres.wholphin.ui.theme.BenflixShapes
import com.github.damontecres.wholphin.ui.theme.BenflixType
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.update
import timber.log.Timber
import javax.inject.Inject

/** Share to Glowfin (Ben's pick C1): the song someone shared from another app */
data class SharedSongState(
    val song: MusicSong? = null,
    val loaded: Boolean = false,
    /** Words after Get it or Try it, like "Asked for" or "Trying it this week" */
    val words: String = "",
    val busy: Boolean = false,
)

@HiltViewModel
class SharedSongViewModel
    @Inject
    constructor(
        private val benflixMusic: BenflixMusic,
        val preview: SongPreview,
    ) : ViewModel() {
        private val _state = MutableStateFlow(SharedSongState())
        val state: StateFlow<SharedSongState> = _state
        private var loadedFor: String? = null

        fun load(text: String) {
            if (loadedFor == text) return
            loadedFor = text
            viewModelScope.launchIO {
                val song =
                    try {
                        benflixMusic.shared(text)
                    } catch (ex: CancellationException) {
                        throw ex
                    } catch (ex: Exception) {
                        Timber.w(ex, "Shared song")
                        null
                    }
                _state.update { SharedSongState(song = song, loaded = true) }
            }
        }

        /** Get it: asks for the song to keep (a family profile's ask waits for Ben) */
        fun getIt() = act { benflixMusic.ask("song", it.id).words.ifBlank { "Asked for" } }

        /** Try it: the whole song, for a week, on the Trying shelf */
        fun tryIt() = act { benflixMusic.tryIt(it.id) }

        private fun act(job: suspend (MusicSong) -> String) {
            val song = _state.value.song ?: return
            if (_state.value.busy) return
            preview.stop()
            _state.update { it.copy(busy = true) }
            viewModelScope.launchIO {
                val words =
                    try {
                        job(song)
                    } catch (ex: CancellationException) {
                        throw ex
                    } catch (ex: Exception) {
                        Timber.w(ex, "Shared song")
                        ex.message?.takeIf { it.length < 140 } ?: "Couldn't reach Tower. Try again in a minute."
                    }
                _state.update { it.copy(words = words, busy = false) }
            }
        }

        override fun onCleared() {
            preview.stop()
            super.onCleared()
        }
    }

@Composable
fun MusicSharedSong(
    text: String,
    modifier: Modifier = Modifier,
    viewModel: SharedSongViewModel = hiltViewModel(),
) {
    LaunchedEffect(text) { viewModel.load(text) }
    val state by viewModel.state.collectAsState()
    val heard by viewModel.preview.state.collectAsState()
    val first = remember { FocusRequester() }
    DisposableEffect(Unit) { onDispose { viewModel.preview.stop() } }
    Box(modifier.fillMaxSize().background(BenflixColors.Tray), contentAlignment = Alignment.TopCenter) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(12.dp),
            modifier =
                Modifier
                    .widthIn(max = 560.dp)
                    .verticalScroll(rememberScrollState())
                    .padding(24.dp),
        ) {
            val song = state.song
            when {
                !state.loaded -> {
                    Text("Finding that song…", color = BenflixColors.Soft, fontSize = BenflixType.body)
                }

                song == null -> {
                    Text(
                        "Couldn't find that song. Try Search in Music requests.",
                        color = BenflixColors.Soft,
                        fontSize = BenflixType.body,
                        textAlign = TextAlign.Center,
                    )
                }

                else -> {
                    Text("SHARED TO GLOWFIN", color = BenflixColors.Soft, fontSize = BenflixType.small, fontWeight = FontWeight.Medium)
                    AsyncImage(
                        model = song.cover?.replace("250x250", "500x500"),
                        contentDescription = null,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.size(240.dp).clip(BenflixShapes.Card).background(BenflixColors.Raised),
                    )
                    Text(
                        song.title,
                        color = BenflixColors.Text,
                        fontSize = BenflixType.rowName,
                        fontWeight = FontWeight.SemiBold,
                        textAlign = TextAlign.Center,
                    )
                    Text(
                        listOf(song.artist, song.album).filter { it.isNotBlank() }.joinToString(" · "),
                        color = BenflixColors.Soft,
                        fontSize = BenflixType.body,
                        textAlign = TextAlign.Center,
                    )
                    val playing = heard.songId == song.id
                    MusicButton(
                        if (playing) "Stop" else "Hear 30 seconds",
                        if (playing) BenflixIcon.STOP else BenflixIcon.PLAY,
                        onClick = { viewModel.preview.toggle(song.id) },
                        modifier = Modifier.focusRequester(first),
                    )
                    val done = state.words.ifBlank { song.asked.orEmpty() }
                    when {
                        song.have -> {
                            Text("It's in your music already", color = BenflixColors.Text, fontSize = BenflixType.body)
                        }

                        done.isNotBlank() -> {
                            Text(done, color = BenflixColors.Text, fontSize = BenflixType.body, textAlign = TextAlign.Center)
                        }

                        else -> {
                            MusicButton("Get it", BenflixIcon.PLUS, onClick = viewModel::getIt, primary = true)
                            MusicButton("Try it for a week", BenflixIcon.HEADPHONES, onClick = viewModel::tryIt)
                            Text(
                                "Get it keeps the song. Try it puts the whole song in Trying this week, and it goes " +
                                    "after a week unless you heart it.",
                                color = BenflixColors.Soft,
                                fontSize = BenflixType.small,
                                textAlign = TextAlign.Center,
                            )
                        }
                    }
                    LaunchedEffect(Unit) { runCatching { first.requestFocus() } }
                }
            }
        }
    }
}
