package com.github.damontecres.wholphin.ui.music

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import androidx.tv.material3.Text
import com.github.damontecres.wholphin.data.model.BaseItem
import com.github.damontecres.wholphin.services.MusicLibrary
import com.github.damontecres.wholphin.services.NavigationManager
import com.github.damontecres.wholphin.ui.door.BrowseTile
import com.github.damontecres.wholphin.ui.launchIO
import com.github.damontecres.wholphin.ui.nav.Destination
import com.github.damontecres.wholphin.ui.theme.BenflixColors
import com.github.damontecres.wholphin.ui.theme.BenflixType
import com.github.damontecres.wholphin.ui.touch.rememberIsTv
import com.github.damontecres.wholphin.ui.tryRequestFocus
import com.github.damontecres.wholphin.ui.util.LazyVerticalGrid
import com.github.damontecres.wholphin.ui.util.itemsIndexed
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import org.jellyfin.sdk.model.api.ItemSortBy
import org.jellyfin.sdk.model.serializer.toUUIDOrNull
import timber.log.Timber
import javax.inject.Inject

data class MusicListState(
    val items: List<BaseItem> = emptyList(),
    /** Browse > Decades, Genres, Moods or Throwbacks: Tower's themed playlists in that group */
    val mixes: List<com.github.damontecres.wholphin.services.MusicMix> = emptyList(),
    val loaded: Boolean = false,
)

@HiltViewModel
class MusicListViewModel
    @Inject
    constructor(
        private val library: MusicLibrary,
        val navigationManager: NavigationManager,
    ) : ViewModel() {
        private val _state = MutableStateFlow(MusicListState())
        val state: StateFlow<MusicListState> = _state
        private var loadedFor: String? = null

        fun load(
            kind: String,
            id: String?,
        ) {
            val key = "$kind-$id"
            if (loadedFor == key) return
            loadedFor = key
            viewModelScope.launchIO {
                if (kind == "themes") {
                    val mixes =
                        try {
                            library.themes().themes.filter { it.group == id }
                        } catch (ex: Exception) {
                            Timber.w(ex, "Music themes %s", id)
                            emptyList()
                        }
                    _state.value = MusicListState(mixes = mixes, loaded = true)
                    return@launchIO
                }
                val items =
                    try {
                        when (kind) {
                            "recent" -> {
                                library.albums(ItemSortBy.DATE_CREATED, descending = true, limit = MAX)
                            }

                            "artists" -> {
                                library.artists(limit = MAX)
                            }

                            "genres" -> {
                                library.genres()
                            }

                            "genre" -> {
                                library.albums(genreId = id?.toUUIDOrNull(), limit = MAX)
                            }

                            "playlists" -> {
                                library.playlists()
                            }

                            // New to you (approved x-filter): albums that came in during the last two weeks
                            "new" -> {
                                val since =
                                    java.time.LocalDateTime
                                        .now()
                                        .minusDays(NEW_DAYS)
                                library
                                    .albums(ItemSortBy.DATE_CREATED, descending = true, limit = 300)
                                    .filter { it.data.dateCreated?.isAfter(since) == true }
                            }

                            else -> {
                                library.albums(limit = MAX)
                            }
                        }
                    } catch (ex: Exception) {
                        Timber.w(ex, "Music list %s", kind)
                        emptyList()
                    }
                _state.value = MusicListState(items, loaded = true)
            }
        }

        companion object {
            private const val MAX = 3000
            private const val NEW_DAYS = 14L
        }
    }

/** Benflix music: all albums, artists, playlists or genres as a grid ("See all" and "Browse by") */
@Composable
fun MusicListPage(
    destination: Destination.MusicList,
    modifier: Modifier = Modifier,
    showTitle: Boolean = true,
    viewModel: MusicListViewModel = hiltViewModel(key = "music-list-${destination.kind}-${destination.id}"),
) {
    LaunchedEffect(destination) { viewModel.load(destination.kind, destination.id) }
    val state by viewModel.state.collectAsState()
    val isTv = rememberIsTv()
    val config = LocalConfiguration.current
    val wide = isTv || config.screenWidthDp > config.screenHeightDp
    val first = remember { FocusRequester() }
    LaunchedEffect(state.loaded) {
        if (state.loaded && isTv && state.items.isNotEmpty()) {
            delay(80)
            first.tryRequestFocus()
        }
    }
    val genres = destination.kind == "genres"
    Column(modifier = modifier.fillMaxSize().padding(top = 8.dp)) {
        if (showTitle) {
            Text(
                text = destination.title.ifBlank { "Music" },
                color = BenflixColors.Text,
                fontSize = BenflixType.pageTitle,
                fontWeight = FontWeight.SemiBold,
                modifier = Modifier.padding(bottom = 12.dp),
            )
        }
        if (state.loaded && state.items.isEmpty() && state.mixes.isEmpty()) {
            Text(
                if (destination.kind == "new") "Nothing new in the last two weeks." else "Nothing here yet.",
                color = BenflixColors.Soft,
                fontSize = BenflixType.body,
            )
            return@Column
        }
        val size = if (wide) 132.dp else 104.dp
        LazyVerticalGrid(
            columns = if (genres) GridCells.Adaptive(if (wide) 220.dp else 150.dp) else GridCells.Adaptive(size + 14.dp),
            contentPadding = PaddingValues(bottom = 48.dp, end = 8.dp),
            horizontalArrangement = Arrangement.spacedBy(14.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
            modifier = Modifier.fillMaxWidth().weight(1f),
        ) {
            itemsIndexed(state.mixes, key = { _, it -> "mix-${it.key}" }) { i, mix ->
                MusicTileCard(
                    tile = MusicTile.Mix(mix),
                    size = size,
                    onClick = { viewModel.navigationManager.navigateTo(Destination.MusicList("mix", mix.key, mix.name)) },
                    modifier = if (i == 0) Modifier.focusRequester(first) else Modifier,
                )
            }
            itemsIndexed(state.items, key = { _, it -> it.id.toString() }) { i, item ->
                val mod = if (i == 0) Modifier.focusRequester(first) else Modifier
                if (genres) {
                    BrowseTile(
                        title = item.title.orEmpty(),
                        onClick = {
                            viewModel.navigationManager.navigateTo(
                                Destination.MusicList("genre", item.id.toString(), item.title.orEmpty()),
                            )
                        },
                        modifier = mod,
                    )
                } else {
                    MusicCard(
                        item = item,
                        size = size,
                        onClick = { viewModel.navigationManager.navigateTo(item.destination()) },
                        modifier = mod,
                    )
                }
            }
        }
    }
}
