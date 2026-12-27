package com.github.damontecres.wholphin.ui.music

import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.github.damontecres.wholphin.data.model.BaseItem
import com.github.damontecres.wholphin.services.MusicLibrary
import com.github.damontecres.wholphin.services.MusicMe
import com.github.damontecres.wholphin.services.MusicPlace
import com.github.damontecres.wholphin.services.MusicService
import com.github.damontecres.wholphin.services.NavigationManager
import com.github.damontecres.wholphin.services.NowPlayingStatus
import com.github.damontecres.wholphin.ui.components.BenflixIcon
import com.github.damontecres.wholphin.ui.components.BenflixNotices
import com.github.damontecres.wholphin.ui.components.DialogItem
import com.github.damontecres.wholphin.ui.components.DialogPopup
import com.github.damontecres.wholphin.ui.components.PosterHoldMenu
import com.github.damontecres.wholphin.ui.launchIO
import com.github.damontecres.wholphin.ui.nav.Destination
import com.github.damontecres.wholphin.ui.onMain
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import org.jellyfin.sdk.model.api.BaseItemKind
import org.jellyfin.sdk.model.api.MediaType
import timber.log.Timber
import javax.inject.Inject

/*
 * Music from scratch (Ben 2026-12-27, "Build it, OK plays"): OK on a cover plays it and opens the player with its songs
 * beside it. Holding OK opens a short menu, with See the songs on top.
 */

/** Does OK play this? Artists, lists of songs Glowfin doesn't have, and lists for watching open their page. */
internal fun MusicTile.plays(): Boolean =
    when (this) {
        is MusicTile.Mix -> {
            mix.songIds.isNotEmpty() && !mix.catalogue && mix.key != TRYING_KEY
        }

        is MusicTile.Item -> {
            item.type == BaseItemKind.MUSIC_ALBUM ||
                (item.type == BaseItemKind.PLAYLIST && item.data.mediaType != MediaType.VIDEO)
        }

        is MusicTile.Liked -> {
            count > 0
        }

        else -> {
            false
        }
    }

/** Tower's list of whole songs to try this week */
internal const val TRYING_KEY = "trying"

/** This tile as Tower knows it (Recently played and pins) */
internal fun MusicTile.place(): MusicPlace? =
    when (this) {
        is MusicTile.Mix -> MusicPlace("mix", mix.key, mix.name)
        is MusicTile.Item -> musicPlaceOf(item)
        is MusicTile.Liked -> MusicPlace("liked", "", "Liked songs")
        MusicTile.AllSongs -> MusicPlace("songs", "", "All songs")
        else -> null
    }

@HiltViewModel
class MusicStartViewModel
    @Inject
    constructor(
        private val library: MusicLibrary,
        private val musicService: MusicService,
        private val musicMe: MusicMe,
        val navigationManager: NavigationManager,
    ) : ViewModel() {
        val me get() = musicMe.state

        private var starting: Job? = null

        /** Plays the tile and opens the player. What plays already just opens (and goes on, when it was paused). */
        fun play(
            tile: MusicTile,
            shuffled: Boolean = false,
        ) {
            val now = musicService.state.value
            if (!shuffled && nowFrom == tile.key && now.queueSize > 0 && now.thenTitle == tileName(tile)) {
                if (now.status != NowPlayingStatus.PLAYING) musicService.resume()
                navigationManager.navigateTo(Destination.NowPlaying)
                return
            }
            starting?.cancel()
            starting =
                viewModelScope.launchIO {
                    // A slow server: say that the press was heard
                    val word =
                        viewModelScope.launchIO {
                            delay(SAY_AFTER_MS)
                            BenflixNotices.pill("Starting ${tileName(tile)}")
                        }
                    val songs = songsOf(tile)
                    word.cancel()
                    if (songs == null) {
                        BenflixNotices.pill("Couldn't start ${tileName(tile)}. Try again in a moment.")
                        return@launchIO
                    }
                    if (songs.isEmpty()) {
                        // (its page says why: an empty playlist, songs still on their way)
                        onMain { openTile(tile, navigationManager) }
                        return@launchIO
                    }
                    val item = (tile as? MusicTile.Item)?.item
                    musicService.playList(songs, 0, shuffled, item?.id ?: songs.first().id, tileName(tile), picked = false)
                    nowFrom = tile.key
                    tile.place()?.let { musicMe.played(it) }
                    onMain { navigationManager.navigateTo(Destination.NowPlaying) }
                }
        }

        fun addToUpNext(tile: MusicTile) {
            viewModelScope.launchIO {
                val songs = songsOf(tile)
                if (songs.isNullOrEmpty()) {
                    BenflixNotices.pill("Couldn't add ${tileName(tile)}. Try again in a moment.")
                } else {
                    musicService.addAllToUpNext(songs)
                }
            }
        }

        fun pin(place: MusicPlace) {
            val on = !musicMe.isPinned(place)
            viewModelScope.launchIO {
                val problem = musicMe.pin(place, on)
                BenflixNotices.pill(problem ?: if (on) "${place.name} stays at the front of Yours" else "Unpinned ${place.name}")
            }
        }

        /** Null when the server can't be reached */
        private suspend fun songsOf(tile: MusicTile): List<BaseItem>? =
            try {
                when (tile) {
                    is MusicTile.Mix -> {
                        library.songs(tile.mix.songIds)
                    }

                    is MusicTile.Item -> {
                        if (tile.item.type == BaseItemKind.MUSIC_ALBUM) {
                            library.albumSongs(tile.item.id)
                        } else {
                            library.playlistSongs(tile.item.id)
                        }
                    }

                    is MusicTile.Liked -> {
                        library.likedSongs()
                    }

                    else -> {
                        emptyList()
                    }
                }
            } catch (ex: CancellationException) {
                throw ex
            } catch (ex: Exception) {
                Timber.w(ex, "Couldn't get the songs of %s", tile.key)
                null
            }

        private companion object {
            const val SAY_AFTER_MS = 600L

            /** The tile the music was started from, for as long as the app runs */
            @Volatile
            var nowFrom: String? = null
        }
    }

/** What holding OK (or a finger) on a cover opens. [timesHeld] counts up with every hold. */
@Composable
internal fun MusicTileMenu(
    tile: MusicTile,
    onDismiss: () -> Unit,
    viewModel: MusicStartViewModel = hiltViewModel(),
) {
    var more by remember(tile.key) { mutableIntStateOf(0) }
    val item = (tile as? MusicTile.Item)?.item
    if (more > 0 && item != null) {
        // The usual menu of an album, artist or playlist
        PosterHoldMenu(item, more)
        return
    }
    val me by viewModel.me.collectAsState()
    val place = tile.place()

    fun then(job: () -> Unit): () -> Unit =
        {
            onDismiss()
            job()
        }
    val lines =
        buildList {
            val songs = if (item?.type == BaseItemKind.MUSIC_ARTIST) "Go to the artist" else "See the songs"
            add(DialogItem(songs, BenflixIcon.LIST.vector, onClick = then { openTile(tile, viewModel.navigationManager) }))
            if (tile.plays()) {
                add(DialogItem("Shuffle", BenflixIcon.SHUFFLE.vector, onClick = then { viewModel.play(tile, shuffled = true) }))
                add(DialogItem("Add to Up next", BenflixIcon.PLUS.vector, onClick = then { viewModel.addToUpNext(tile) }))
            }
            if (place != null && place.kind != "liked" && place.kind != "songs") {
                val pinned = me.pins.any { it.key == place.key }
                add(
                    DialogItem(
                        if (pinned) "Unpin" else "Keep at the front of Yours",
                        BenflixIcon.STAR.vector,
                        onClick = then { viewModel.pin(place) },
                    ),
                )
            }
            if (item != null) add(DialogItem("More", BenflixIcon.MORE.vector, onClick = { more = 1 }))
        }
    DialogPopup(
        showDialog = true,
        title = tileName(tile),
        dialogItems = lines,
        onDismissRequest = onDismiss,
        dismissOnClick = false,
    )
}

/** The cover whose menu is open. Hand [hold] to the covers and call [Menu] once on the page. */
internal class HeldTile {
    private var tile by mutableStateOf<MusicTile?>(null)
    private var times by mutableIntStateOf(0)

    fun hold(on: MusicTile) {
        tile = on
        times++
    }

    @Composable
    fun Menu() {
        val on = tile ?: return
        androidx.compose.runtime.key(times) { MusicTileMenu(on, onDismiss = { tile = null }) }
    }
}

/** Opens the page of a tile: its songs, the artist, the whole list */
internal fun openTile(
    tile: MusicTile,
    nav: NavigationManager,
) {
    when (tile) {
        is MusicTile.Mix -> nav.navigateTo(Destination.MusicList("mix", tile.mix.key, tile.mix.name))
        is MusicTile.Item -> nav.navigateTo(tile.item.destination())
        is MusicTile.Liked -> nav.navigateTo(Destination.MusicList("liked", title = "Liked songs"))
        MusicTile.Ask -> MusicPlaceNav.openAsk()
        is MusicTile.SeeAll -> nav.navigateTo(Destination.MusicList(tile.kind, title = tile.title))
        is MusicTile.Browse -> nav.navigateTo(Destination.MusicList("themes", tile.group, tile.title))
        MusicTile.AllSongs -> nav.navigateTo(Destination.MusicList("songs", title = "All songs"))
    }
}
