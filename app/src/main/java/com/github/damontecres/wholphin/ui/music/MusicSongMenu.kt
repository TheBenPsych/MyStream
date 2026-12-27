package com.github.damontecres.wholphin.ui.music

import android.content.Context
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import androidx.tv.material3.Text
import com.github.damontecres.wholphin.R
import com.github.damontecres.wholphin.data.ServerRepository
import com.github.damontecres.wholphin.data.model.BaseItem
import com.github.damontecres.wholphin.services.BenflixMusic
import com.github.damontecres.wholphin.services.DownloadService
import com.github.damontecres.wholphin.services.MusicService
import com.github.damontecres.wholphin.services.NavigationManager
import com.github.damontecres.wholphin.ui.components.BenflixIcon
import com.github.damontecres.wholphin.ui.components.ConfirmDialog
import com.github.damontecres.wholphin.ui.components.DialogItem
import com.github.damontecres.wholphin.ui.components.DialogPopup
import com.github.damontecres.wholphin.ui.components.HoldLine
import com.github.damontecres.wholphin.ui.components.holdMenu
import com.github.damontecres.wholphin.ui.data.AddPlaylistViewModel
import com.github.damontecres.wholphin.ui.detail.PlaylistDialog
import com.github.damontecres.wholphin.ui.launchIO
import com.github.damontecres.wholphin.ui.nav.Destination
import com.github.damontecres.wholphin.ui.onMain
import com.github.damontecres.wholphin.ui.showToast
import com.github.damontecres.wholphin.ui.touch.rememberIsTv
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import org.jellyfin.sdk.api.client.extensions.instantMixApi
import org.jellyfin.sdk.api.client.extensions.itemsApi
import org.jellyfin.sdk.model.api.BaseItemKind
import org.jellyfin.sdk.model.api.request.GetItemsRequest
import timber.log.Timber
import javax.inject.Inject

/** What the music pages can do with a song (the More menu, the heart, playing lists) */
@HiltViewModel
class MusicActionsViewModel
    @Inject
    constructor(
        val musicService: MusicService,
        val navigationManager: NavigationManager,
        private val serverRepository: ServerRepository,
        val downloads: DownloadService,
        private val benflixMusic: BenflixMusic,
        @param:ApplicationContext private val context: Context,
        private val musicMe: com.github.damontecres.wholphin.services.MusicMe,
        private val api: org.jellyfin.sdk.api.client.ApiClient,
    ) : ViewModel() {
        /**
         * Ben only: deletes this song's file on Tower and has Lidarr (or Soulseek) find a better copy. The bad
         * copy is never picked again. Shows Tower's answer as a short message; [then] runs once it's deleted.
         */
        fun deleteAndFindAgain(
            song: BaseItem,
            then: () -> Unit = {},
        ) = viewModelScope.launchIO {
            try {
                val words = benflixMusic.deleteAndFindAgain(song.id)
                showToast(context, words)
                onMain { then() }
            } catch (ex: Exception) {
                Timber.w(ex, "Delete and find again")
                showToast(context, ex.message ?: "Couldn't delete that song. Try again in a minute.")
            }
        }

        /** Admins only: deletes this song from Tower, Jellyfin and Lidarr for good (nothing is found again) */
        fun deleteSong(
            song: BaseItem,
            then: () -> Unit = {},
        ) = viewModelScope.launchIO {
            try {
                val words = benflixMusic.deleteSong(song.id)
                showToast(context, words)
                onMain { then() }
            } catch (ex: Exception) {
                Timber.w(ex, "Delete song")
                showToast(context, ex.message ?: "Couldn't delete that song. Try again in a minute.")
            }
        }

        /** Benflix on phones: save songs for listening with no internet (Wi-Fi only, like movies) */
        fun download(songs: List<BaseItem>) =
            viewModelScope.launchIO {
                downloads.startAll(songs)
                // Batch list 3 (J2): say so, since the page itself doesn't change
                val n = songs.count { it.type == org.jellyfin.sdk.model.api.BaseItemKind.AUDIO }
                if (n > 1) showToast(context, "Saving $n songs on this phone. They play with no internet, from Downloads too.")
            }

        fun removeDownload(song: BaseItem) = downloads.delete(song.id)

        val isAdmin: Boolean get() = serverRepository.currentUserDto?.policy?.isAdministrator == true

        fun playList(
            songs: List<BaseItem>,
            startIndex: Int,
            shuffled: Boolean,
            source: BaseItem?,
            sourceName: String?,
            openNow: Boolean = false,
            place: com.github.damontecres.wholphin.services.MusicPlace? = null,
            /** OK on one song: it plays even if disliked (the rest of a disliked list is skipped) */
            picked: Boolean = startIndex > 0,
        ) {
            viewModelScope.launchIO {
                musicService.playList(
                    songs,
                    startIndex,
                    shuffled,
                    source?.id ?: songs.getOrNull(startIndex)?.id,
                    sourceName,
                    picked = picked,
                )
                // Music redesign 3: what you played from goes to the top of Jump back in and Recently played
                (place ?: source?.let { musicPlaceOf(it, sourceName) })?.let { musicMe.played(it) }
                // Ben: Play or Shuffle goes straight to Now playing (once the music has started)
                if (openNow) onMain { navigationManager.navigateTo(Destination.NowPlaying) }
            }
        }

        /**
         * Music redesign 3 (part 4): Smart shuffle. The songs shuffled, with a song like them from your music (not
         * already in the list) after every 3 songs.
         */
        fun smartShuffle(
            songs: List<BaseItem>,
            source: BaseItem?,
            sourceName: String?,
            place: com.github.damontecres.wholphin.services.MusicPlace? = null,
        ) = viewModelScope.launchIO {
            val have = songs.map { it.id }.toMutableSet()
            val extra = mutableListOf<BaseItem>()
            songs.shuffled().take(SMART_SEEDS).forEach { seed ->
                try {
                    api.instantMixApi
                        .getInstantMixFromItem(
                            userId = serverRepository.currentUser?.id,
                            itemId = seed.id,
                            limit = 15,
                            fields = com.github.damontecres.wholphin.ui.SongListFields,
                        ).content.items
                        .filter { it.type == BaseItemKind.AUDIO && have.add(it.id) }
                        .forEach { extra.add(BaseItem(it, false)) }
                } catch (ex: Exception) {
                    Timber.w(ex, "Smart shuffle: songs like %s", seed.title)
                }
            }
            val more = extra.shuffled().toMutableList()
            val mixed =
                buildList {
                    songs.shuffled().forEachIndexed { i, s ->
                        add(s)
                        if (i % 3 == 2 && more.isNotEmpty()) add(more.removeAt(0))
                    }
                }
            musicService.playList(mixed, 0, false, source?.id, listOfNotNull(sourceName, "Smart shuffle").joinToString(" · "))
            (place ?: source?.let { musicPlaceOf(it, sourceName) })?.let { musicMe.played(it) }
            com.github.damontecres.wholphin.ui.components.BenflixNotices.pill(
                if (extra.isEmpty()) {
                    "Shuffling (no similar songs found yet)"
                } else {
                    "Smart shuffle: songs like these join in after every 3 songs"
                },
            )
            onMain { navigationManager.navigateTo(Destination.NowPlaying) }
        }

        /** Runs [block] in the background (for things that load songs first, like Play top songs) */
        fun viewModelScopeLaunch(block: suspend () -> Unit) = viewModelScope.launchIO { block() }

        fun playNext(song: BaseItem) = viewModelScope.launchIO { musicService.playNextSong(song) }

        /** Ben 2026-11-16: Start a radio plays this song, then songs like it from your music */
        fun startRadio(song: BaseItem) =
            viewModelScope.launchIO {
                musicService.startInstantMix(song.id)
                onMain { navigationManager.navigateTo(Destination.NowPlaying) }
            }

        /**
         * Discovery radio (new music picks A2, Ben 2026-12-09): songs like this from your music, with whole new
         * songs from Trying this week mixed in (about 1 in 3). A normal radio when Tower can't make one.
         */
        fun startDiscoveryRadio(song: BaseItem) =
            viewModelScope.launchIO {
                val items =
                    try {
                        val ids = benflixMusic.discoveryRadio(song.id)
                        if (ids.isEmpty()) {
                            emptyList()
                        } else {
                            val got =
                                api.itemsApi
                                    .getItems(
                                        GetItemsRequest(
                                            userId = serverRepository.currentUser?.id,
                                            ids = ids,
                                            fields = com.github.damontecres.wholphin.ui.SongListFields,
                                        ),
                                    ).content.items
                                    .associateBy { it.id }
                            ids.mapNotNull { got[it] }.map { BaseItem(it, false) }
                        }
                    } catch (ex: Exception) {
                        Timber.w(ex, "Discovery radio")
                        emptyList()
                    }
                if (items.size < 2) {
                    showToast(context, "No new songs to try yet, so this is a normal radio for now.")
                    musicService.startInstantMix(song.id)
                } else {
                    musicService.setQueue(items, false)
                }
                onMain { navigationManager.navigateTo(Destination.NowPlaying) }
            }

        fun addToUpNext(song: BaseItem) = viewModelScope.launchIO { musicService.addToUpNext(song) }

        fun addAllToUpNext(songs: List<BaseItem>) = viewModelScope.launchIO { musicService.addAllToUpNext(songs) }

        fun setLiked(
            song: BaseItem,
            liked: Boolean,
            then: () -> Unit = {},
        ) = viewModelScope.launchIO {
            musicService.setLiked(song.id, liked)
            onMain { then() }
        }

        /** Dislikes (Ben 2026-12-02): this profile's thumbs-downs, for fading song rows */
        val me get() = musicMe.state

        fun isDisliked(song: BaseItem): Boolean = musicMe.isDisliked(song.id)

        /** Dislike a song from a list (it stays in the list, faded) or take a dislike back */
        fun setDisliked(
            song: BaseItem,
            disliked: Boolean,
        ) = viewModelScope.launchIO {
            musicService.setDisliked(song, disliked)
            com.github.damontecres.wholphin.ui.components.BenflixNotices.pill(
                if (disliked) "Disliked. It won't play in your mixes or shuffles." else "Dislike taken back",
            )
        }

        fun songArtist(song: BaseItem): String? = song.data.albumArtist ?: song.data.artists?.firstOrNull()

        fun isNoArtist(name: String) = musicMe.isNoArtist(name)

        fun setNoArtist(
            name: String,
            on: Boolean,
        ) = viewModelScope.launchIO {
            musicMe.noArtist(name, on)
            com.github.damontecres.wholphin.ui.components.BenflixNotices.pill(
                if (on) "$name won't play in your mixes" else "$name can play in your mixes again",
            )
        }

        /** "Not for me" on a Discover weekly / Release radar song */
        fun setNotForMe(
            artist: String,
            title: String,
            on: Boolean,
        ) = viewModelScope.launchIO {
            musicMe.notForMe(artist, title, on)
            com.github.damontecres.wholphin.ui.components.BenflixNotices.pill(
                if (on) "Got it. That one won't be suggested again." else "It can be suggested again",
            )
        }

        fun isNotForMe(
            artist: String,
            title: String,
        ) = musicMe.isNotForMe(artist, title)

        fun goToArtist(song: BaseItem) {
            val artist = song.data.albumArtists?.firstOrNull() ?: song.data.artistItems?.firstOrNull() ?: return
            navigationManager.navigateTo(Destination.MediaItem(artist.id, BaseItemKind.MUSIC_ARTIST))
        }

        fun goToAlbum(song: BaseItem) {
            val album = song.data.albumId ?: return
            navigationManager.navigateTo(Destination.MediaItem(album, BaseItemKind.MUSIC_ALBUM))
        }

        fun songInfo(song: BaseItem) = navigationManager.navigateTo(Destination.MediaItem(song.id, BaseItemKind.AUDIO))
    }

/**
 * A song's menu (Easier to use 12, Ben 2026-12-26: short, like a cover's): Play next, Add to Up next, Add to a
 * playlist, Like, Start a radio and Go to artist, the rest behind More, and Song info, "Delete and find again" and
 * "Delete song" under "Only you" there (admins only). Own playlists also get
 * "Remove from this playlist". [onDeleted] runs once Tower has deleted a bad copy (so the page can drop the song).
 */
@Composable
fun SongMenu(
    song: BaseItem,
    liked: Boolean,
    onDismiss: () -> Unit,
    onLikedChanged: (Boolean) -> Unit = {},
    onRemoveFromPlaylist: (() -> Unit)? = null,
    onNotForThisPlaylist: (() -> Unit)? = null,
    /** Now playing: songs like this one that aren't on Benflix yet, to hear and ask for */
    onSongsLikeThis: (() -> Unit)? = null,
    /** Now playing: the page where the songs that play are moved and taken out */
    onChangeList: (() -> Unit)? = null,
    onDeleted: () -> Unit = {},
    actions: MusicActionsViewModel = hiltViewModel(),
    playlistViewModel: AddPlaylistViewModel = hiltViewModel(),
) {
    var pickPlaylist by remember { mutableStateOf(false) }
    var confirmRedo by remember { mutableStateOf(false) }
    var confirmDelete by remember { mutableStateOf(false) }
    val isTv = rememberIsTv()
    if (confirmRedo) {
        ConfirmDialog(
            title = "Delete and find again?",
            body =
                "This deletes \"${song.title.orEmpty()}\" from Tower and finds a new copy. The bad copy won't be " +
                    "picked again. It shows up again in a few minutes (Requests > Music shows how it's going).",
            onCancel = {
                confirmRedo = false
                onDismiss()
            },
            onConfirm = {
                actions.deleteAndFindAgain(song, onDeleted)
                confirmRedo = false
                onDismiss()
            },
            confirmStringRes = R.string.delete,
        )
        return
    }
    if (confirmDelete) {
        ConfirmDialog(
            title = "Delete this song?",
            body =
                "This deletes \"${song.title.orEmpty()}\" from Tower for everyone and tells Lidarr not to get it " +
                    "again. It can't be undone (you can still ask for it again later).",
            onCancel = {
                confirmDelete = false
                onDismiss()
            },
            onConfirm = {
                actions.deleteSong(song, onDeleted)
                confirmDelete = false
                onDismiss()
            },
            confirmStringRes = R.string.delete,
        )
        return
    }
    if (pickPlaylist) {
        val playlistState by playlistViewModel.playlistState.collectAsState()
        PlaylistDialog(
            title = "Add to a playlist",
            state = playlistState,
            onDismissRequest = {
                pickPlaylist = false
                onDismiss()
            },
            onClick = {
                playlistViewModel.addToPlaylist(it.id, song.id)
                pickPlaylist = false
                onDismiss()
            },
            onSearch = playlistViewModel::loadPlaylists,
            createEnabled = true,
            onCreatePlaylist = {
                playlistViewModel.createPlaylistAndAddItem(it, song.id)
                pickPlaylist = false
                onDismiss()
            },
        )
        return
    }
    var showMore by remember { mutableStateOf(false) }
    // Every line closes the menu, then does its job
    val then: (() -> Unit) -> () -> Unit = { job ->
        {
            job()
            onDismiss()
        }
    }
    val menu =
        holdMenu {
            line(HoldLine.SONG_NEXT, DialogItem("Play next", BenflixIcon.PLAY.vector, onClick = then { actions.playNext(song) }))
            line(HoldLine.SONG_UP_NEXT, DialogItem("Add to Up next", BenflixIcon.PLUS.vector, onClick = then { actions.addToUpNext(song) }))
            line(
                HoldLine.SONG_PLAYLIST,
                DialogItem("Add to a playlist", BenflixIcon.LIST.vector, onClick = {
                    playlistViewModel.loadPlaylists()
                    pickPlaylist = true
                }),
            )
            line(
                HoldLine.SONG_LIKE,
                DialogItem(
                    if (liked) "Unlike" else "Like",
                    BenflixIcon.HEART.vector,
                    onClick = then { actions.setLiked(song, !liked) { onLikedChanged(!liked) } },
                ),
            )
            line(HoldLine.SONG_RADIO, DialogItem("Start a radio", BenflixIcon.REFRESH.vector, onClick = then { actions.startRadio(song) }))
            if (!song.data.albumArtists.isNullOrEmpty() || !song.data.artistItems.isNullOrEmpty()) {
                line(
                    HoldLine.SONG_ARTIST,
                    DialogItem("Go to artist", BenflixIcon.ARROW.vector, onClick = then { actions.goToArtist(song) }),
                )
            }
            if (onRemoveFromPlaylist != null) {
                line(
                    HoldLine.SONG_OUT_OF_PLAYLIST,
                    DialogItem("Remove from this playlist", BenflixIcon.CLOSE.vector, onClick = then(onRemoveFromPlaylist)),
                )
            }
            if (onNotForThisPlaylist != null) {
                line(
                    HoldLine.SONG_NOT_HERE,
                    DialogItem("Not for this playlist", BenflixIcon.CLOSE.vector, onClick = then(onNotForThisPlaylist)),
                )
            }

            if (!isTv) {
                val saved = actions.downloads.find(song.id) != null
                line(
                    HoldLine.SONG_ON_PHONE,
                    DialogItem(
                        if (saved) "Remove from this phone" else "Download to this phone",
                        onClick = then { if (saved) actions.removeDownload(song) else actions.download(listOf(song)) },
                    ),
                )
            }
            // Dislikes (Ben 2026-12-02): kept out of mixes, radios and shuffles; disliking takes it out of Liked songs
            val disliked = actions.isDisliked(song)
            line(
                HoldLine.SONG_DISLIKE,
                DialogItem(
                    if (disliked) "Remove dislike" else "Dislike song",
                    onClick =
                        then {
                            actions.setDisliked(song, !disliked)
                            if (!disliked && liked) onLikedChanged(false)
                        },
                ),
            )
            actions.songArtist(song)?.takeIf { it.isNotBlank() }?.let { who ->
                val off = actions.isNoArtist(who)
                line(
                    HoldLine.SONG_NO_ARTIST,
                    DialogItem(
                        if (off) "Play $who in my mixes again" else "Don't play this artist",
                        onClick = then { actions.setNoArtist(who, !off) },
                    ),
                )
            }
            line(HoldLine.SONG_DISCOVERY, DialogItem("Start a discovery radio", onClick = then { actions.startDiscoveryRadio(song) }))
            if (onSongsLikeThis != null) {
                line(HoldLine.SONG_LIKE_THIS, DialogItem("Songs like this to ask for", onClick = { onSongsLikeThis() }))
            }
            if (onChangeList != null) {
                line(HoldLine.SONG_QUEUE, DialogItem("Move or take out songs", onClick = { onChangeList() }))
            }
            if (song.data.albumId != null) {
                line(HoldLine.SONG_ALBUM, DialogItem("Go to album", onClick = then { actions.goToAlbum(song) }))
            }

            if (actions.isAdmin) {
                line(HoldLine.SONG_INFO, DialogItem("Song info", onClick = then { actions.songInfo(song) }))
                // A bad copy (wrong song, cut off, bad sound): Tower deletes it and finds another one
                line(HoldLine.SONG_FIND_AGAIN, DialogItem("Delete and find again", onClick = { confirmRedo = true }))
                // A song Ben just doesn't want: gone from Tower, Jellyfin and Lidarr for good
                line(HoldLine.SONG_DELETE, DialogItem("Delete song", onClick = { confirmDelete = true }))
            }
        }
    DialogPopup(
        showDialog = true,
        title = song.title.orEmpty(),
        dialogItems = menu.short(onMore = { showMore = true }),
        onDismissRequest = onDismiss,
        // "Add to a playlist" opens the playlist picker in place of this menu
        dismissOnClick = false,
    )
    if (showMore) {
        DialogPopup(
            showDialog = true,
            title = "More",
            dialogItems = menu.rest(closeAll = onDismiss),
            // Back goes to the short menu
            onDismissRequest = { showMore = false },
            dismissOnClick = false,
            waitToLoad = false,
            elevation = 3.dp,
        )
    }
}

/** The album, playlist or artist [item] as a place you played music from */
fun musicPlaceOf(
    item: BaseItem,
    name: String? = null,
): com.github.damontecres.wholphin.services.MusicPlace? {
    val kind =
        when (item.type) {
            org.jellyfin.sdk.model.api.BaseItemKind.MUSIC_ALBUM -> "album"
            org.jellyfin.sdk.model.api.BaseItemKind.PLAYLIST -> "playlist"
            org.jellyfin.sdk.model.api.BaseItemKind.MUSIC_ARTIST -> "artist"
            else -> return null
        }
    return com.github.damontecres.wholphin.services
        .MusicPlace(kind, item.id.toString(), name?.ifBlank { null } ?: item.title.orEmpty())
}

/** Smart shuffle: how many songs of the list it finds songs like */
private const val SMART_SEEDS = 3
