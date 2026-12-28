package com.github.damontecres.wholphin.ui.music

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.tv.material3.Text
import com.github.damontecres.wholphin.data.model.BaseItem
import com.github.damontecres.wholphin.preferences.UserPreferences
import com.github.damontecres.wholphin.services.NowPlayingStatus
import com.github.damontecres.wholphin.ui.LocalImageUrlService
import com.github.damontecres.wholphin.ui.components.BenflixIcon
import com.github.damontecres.wholphin.ui.components.DialogItem
import com.github.damontecres.wholphin.ui.components.DialogPopup
import com.github.damontecres.wholphin.ui.detail.PlaylistDetails
import com.github.damontecres.wholphin.ui.detail.title.rememberTitleWide
import com.github.damontecres.wholphin.ui.door.coverLight
import com.github.damontecres.wholphin.ui.main.COVER_LINES_END
import com.github.damontecres.wholphin.ui.main.COVER_LINES_UNDER
import com.github.damontecres.wholphin.ui.main.CoverOnLines
import com.github.damontecres.wholphin.ui.main.PageLight
import com.github.damontecres.wholphin.ui.nav.Destination
import com.github.damontecres.wholphin.ui.nav.LocalTopBarOverlap
import com.github.damontecres.wholphin.ui.nav.underRail
import com.github.damontecres.wholphin.ui.preferences.StringInput
import com.github.damontecres.wholphin.ui.preferences.StringInputDialog
import com.github.damontecres.wholphin.ui.theme.BenflixColors
import com.github.damontecres.wholphin.ui.theme.BenflixSpace
import com.github.damontecres.wholphin.ui.theme.BenflixType
import com.github.damontecres.wholphin.ui.theme.GlowfinTheme
import com.github.damontecres.wholphin.ui.theme.HomeLight
import com.github.damontecres.wholphin.ui.theme.TitleColors
import com.github.damontecres.wholphin.ui.touch.rememberIsTv
import com.github.damontecres.wholphin.ui.tryRequestFocus
import com.github.damontecres.wholphin.ui.util.LazyColumn
import com.github.damontecres.wholphin.ui.util.items
import kotlinx.coroutines.delay
import org.jellyfin.sdk.model.api.BaseItemKind
import java.time.LocalDateTime
import java.time.temporal.ChronoUnit

/**
 * Benflix music: an album, playlist, made-for-you mix or Liked songs (approved al-hero + pl-same + pl-own).
 * Like the movie page: the cover on the right standing on the lines, the words and buttons on the left
 * (Play, Shuffle, heart, More), and the songs start right under the buttons. Focus starts on Play.
 * Albums end with More by the artist and Similar albums. Easy read: big buttons and big rows (al-big).
 */
@Composable
fun MusicCollectionPage(
    kind: CollectionKind,
    id: String?,
    title: String,
    preferences: UserPreferences,
    modifier: Modifier = Modifier,
    viewModel: MusicCollectionViewModel = hiltViewModel(key = "music-$kind-$id"),
    actions: MusicActionsViewModel = hiltViewModel(),
) {
    LaunchedEffect(kind, id) { viewModel.load(kind, id, title) }
    // Playlist covers (Ben 2026-12-14): the covers picked by hand in Change cover, fresh from Tower
    LaunchedEffect(Unit) { PlaylistCovers.refresh(viewModel.benflixMusic) }
    // A 30-second taste of a Song to add stops when the page closes
    androidx.lifecycle.compose.LifecycleResumeEffect(viewModel.preview) { onPauseOrDispose { viewModel.preview.stop() } }
    val state by viewModel.state.collectAsState()
    val music by actions.musicService.state.collectAsState()
    val isTv = rememberIsTv()
    val config = LocalConfiguration.current
    val wide = isTv || config.screenWidthDp > config.screenHeightDp
    val overlap = LocalTopBarOverlap.current
    val side = if (wide) BenflixSpace.tvEdge else BenflixSpace.phoneEdge

    if (state.notMusic) {
        val item = state.item
        if (item != null) {
            PlaylistDetails(preferences, Destination.MediaItem(item), modifier.padding(start = 40.dp, end = 16.dp, top = overlap))
        }
        return
    }
    if (state.loaded && state.failed) {
        Column(
            modifier = modifier.fillMaxSize().padding(start = side, top = overlap + 40.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Text(
                text = if (kind == CollectionKind.MIX) "This mix has changed" else "Couldn't load this",
                color = BenflixColors.Text,
                fontSize = BenflixType.pageTitle,
                fontWeight = FontWeight.SemiBold,
            )
            Text(
                text =
                    if (kind ==
                        CollectionKind.MIX
                    ) {
                        "Made for you mixes are new every morning. Go back to Music for today's."
                    } else {
                        "Check the TV is online, then try again."
                    },
                color = BenflixColors.Soft,
                fontSize = BenflixType.body,
            )
            val retry = remember { FocusRequester() }
            com.github.damontecres.wholphin.ui.nav
                .RegisterTopBarDown(retry)
            MusicButton(
                "Try again",
                BenflixIcon.REFRESH,
                onClick = viewModel::reload,
                primary = true,
                modifier = Modifier.focusRequester(retry),
            )
            LaunchedEffect(Unit) {
                delay(80)
                if (isTv) retry.tryRequestFocus()
            }
        }
        return
    }

    val songs = state.songs
    val withCover = kind != CollectionKind.ALBUM
    // Disc 1 / Disc 2 headings only make sense on one album (All songs mixes every album's disc numbers)
    val discs =
        remember(songs, kind) {
            kind == CollectionKind.ALBUM && songs.mapNotNull { it.data.parentIndexNumber }.distinct().size > 1
        }
    val playFocus = remember { FocusRequester() }
    // Down from the top bar comes back to Play (Ben got stuck in the top bar on a Daily mix)
    com.github.damontecres.wholphin.ui.nav
        .RegisterTopBarDown(playFocus)
    // Only the first time: coming Back keeps the spot you were on instead of jumping up to Play
    var focusedOnce by androidx.compose.runtime.saveable
        .rememberSaveable { mutableStateOf(false) }
    LaunchedEffect(state.loaded) {
        if (state.loaded && isTv && !focusedOnce) {
            delay(80)
            focusedOnce = playFocus.tryRequestFocus()
        }
    }
    var menuFor by remember { mutableStateOf<Int?>(null) }
    // After a song is taken out (Remove, or Not for this playlist), focus goes to the song that took its place
    // instead of jumping away (a leftover from the music build)
    // (index, how many songs there were): waits until the song has really gone
    var refocus by remember { mutableStateOf<Pair<Int, Int>?>(null) }
    val refocusAt = refocus?.let { (at, before) -> if (songs.size < before) at.coerceAtMost(songs.lastIndex) else null }
    val rowFocus = remember { FocusRequester() }
    LaunchedEffect(refocusAt, songs.size) {
        if (refocus == null || refocusAt == null) return@LaunchedEffect
        delay(80)
        if (songs.isEmpty()) playFocus.tryRequestFocus() else rowFocus.tryRequestFocus()
        refocus = null
    }
    var pageMenu by remember { mutableStateOf(false) }
    // Trying this week (new music picks A3): one song at a time takes the whole page while it's open
    var keepOrPass by remember { mutableStateOf(false) }
    if (keepOrPass) {
        OneSongPage(
            list = OneSongList(TRYING_KEY, "this week"),
            wide = wide,
            onClose = {
                keepOrPass = false
                viewModel.reload()
            },
            modifier = modifier,
        )
        return
    }
    var editing by remember { mutableStateOf(false) }
    var renaming by remember { mutableStateOf(false) }
    var changingCover by remember { mutableStateOf(false) }
    val currentId = music.currentAudio?.id
    val playing = music.status == NowPlayingStatus.PLAYING
    val sourceName = state.title
    // Mixes, Liked songs and All songs have no Jellyfin item, so say what they are for Jump back in
    val place =
        remember(kind, id, state.title) {
            when (kind) {
                CollectionKind.MIX -> {
                    com.github.damontecres.wholphin.services
                        .MusicPlace("mix", id.orEmpty(), state.title)
                }

                CollectionKind.LIKED -> {
                    com.github.damontecres.wholphin.services
                        .MusicPlace("liked", "", "Liked songs")
                }

                CollectionKind.SONGS -> {
                    com.github.damontecres.wholphin.services
                        .MusicPlace("songs", "", "All songs")
                }

                else -> {
                    null
                }
            }
        }
    // Music redesign 3: Find and Sort on playlists, mixes and Liked songs, and style chips on Liked songs
    val tools = kind != CollectionKind.ALBUM && songs.size > 1
    var find by androidx.compose.runtime.saveable
        .rememberSaveable(kind, id) { mutableStateOf("") }
    var sortAt by androidx.compose.runtime.saveable
        .rememberSaveable(kind, id) { androidx.compose.runtime.mutableIntStateOf(0) }
    var style by androidx.compose.runtime.saveable
        .rememberSaveable(kind, id) { mutableStateOf("") }
    var finding by remember { mutableStateOf(false) }
    var lbAsk by remember { mutableStateOf(false) }
    val styles = remember(songs, kind) { if (kind == CollectionKind.LIKED) likedStyles(songs) else emptyList() }
    val shownIdx =
        remember(songs, find, sortAt, style, editing) {
            if (editing) songs.indices.toList() else shownSongs(songs, find, SONG_SORTS[sortAt % SONG_SORTS.size], style)
        }
    val shown = remember(shownIdx, songs) { shownIdx.mapNotNull { songs.getOrNull(it) } }
    val meNow by actions.me.collectAsState()
    val play: (Int, Boolean) -> Unit = { index, shuffle ->
        actions.playList(shown, index, shuffle, state.item, sourceName, place = place, picked = !shuffle)
    }

    // Redesign 2: albums use the shared title page frame (playlists and mixes keep this page, they can be long)
    if (kind == CollectionKind.ALBUM && state.item != null && state.loaded) {
        AlbumTitlePage(
            state = state,
            currentId = currentId,
            playing = playing,
            onPlay = { actions.playList(songs, 0, false, state.item, sourceName, openNow = true, place = place) },
            onShuffle = { actions.playList(songs, 0, true, state.item, sourceName, openNow = true, place = place) },
            onLike = viewModel::toggleAlbumFavourite,
            onMore = { pageMenu = true },
            onSong = { play(it, false) },
            onSongMore = { menuFor = it },
            onAskRest = viewModel::askForRest,
            preview = viewModel.preview,
            onAskSong = viewModel::askForSong,
            onAlbum = { actions.navigationManager.navigateTo(it.destination()) },
            // (the wide page keeps clear of the clock by itself, like a movie's)
            modifier = modifier.fillMaxSize().padding(top = if (rememberTitleWide()) 0.dp else overlap),
        )
    } else {
        val listState =
            androidx.compose.foundation.lazy
                .rememberLazyListState()
        com.github.damontecres.wholphin.ui.nav
            .TapAgainTop(listState)
        val imageUrlService = LocalImageUrlService.current
        val tintUrl =
            remember(state.item?.id, state.collage) {
                state.item?.let { imageUrlService.musicCover(it, 96) }
                    ?: state.collage.firstOrNull()?.let { imageUrlService.albumCover(it, 96) }
            }
        // DT18: an empty playlist keeps the page black (its old picture's colour isn't about these songs)
        val emptyList = state.item?.type == BaseItemKind.PLAYLIST && state.loaded && state.songs.isEmpty()
        val coverTint = rememberCoverTint(tintUrl)
        val tint =
            if (kind == CollectionKind.LIKED) {
                BenflixColors.Music
            } else if (emptyList) {
                null
            } else {
                coverTint
            }
        // Light Trails (Ben 2026-12-23): on a wide page the cover stands on the lines and the page takes its colours
        val drawn =
            if (GlowfinTheme.calm && kind != CollectionKind.SONGS && !state.title.isBlank()) {
                playlistCoverColors(
                    name = if (kind == CollectionKind.LIKED) "Liked songs" else state.title,
                    liked = kind == CollectionKind.LIKED,
                    mix = state.mix,
                    playlistId = state.item?.takeIf { it.type == BaseItemKind.PLAYLIST }?.id,
                )
            } else {
                emptyList()
            }
        val light = if (wide) coverLight(tintUrl, own = drawn) else null
        val plain = GlowfinTheme.glass
        if (wide) PageLight(known = light != null, ground = light?.ground.takeIf { !plain })
        BoxWithConstraints(modifier = modifier.fillMaxSize()) {
            if (wide && !plain) Box(Modifier.fillMaxSize().underRail().drawBehind { drawRect(HomeLight.over(BenflixColors.Tray)) })
            val heroHeight = if (wide) ((maxHeight - overlap) * 0.46f).coerceIn(200.dp, 340.dp) + overlap else 0.dp
            // A little of the cover's colour at the top of the page only (it scrolls away with the top)
            val washShift by remember { androidx.compose.runtime.derivedStateOf { listState.firstVisibleItemIndex == 0 } }
            if (washShift && !wide) {
                CoverWash(tint, 480.dp)
            }
            LazyColumn(
                state = listState,
                contentPadding = PaddingValues(bottom = 48.dp),
                modifier = Modifier.fillMaxSize(),
            ) {
                item(key = "hero") {
                    CollectionHero(
                        state = state,
                        wide = wide,
                        height = heroHeight,
                        overlap = overlap,
                        side = side,
                        light = light,
                        playFocus = playFocus,
                        // Ben: Play or Shuffle on any album, playlist or mix goes straight to Now playing. Discover weekly
                        // and Release radar (songs not on Benflix yet) play their previews one after another instead.
                        onPlay = {
                            if (state.catalogue) {
                                viewModel.playPreviews()
                            } else {
                                actions.playList(shown, 0, false, state.item, sourceName, openNow = true, place = place)
                            }
                        },
                        onShuffle = {
                            if (state.catalogue) {
                                viewModel.playPreviews()
                            } else {
                                actions.playList(shown, 0, true, state.item, sourceName, openNow = true, place = place)
                            }
                        },
                        onHeart = viewModel::toggleAlbumFavourite,
                        onMore = { pageMenu = true },
                        editing = editing,
                        onSaveOnPhone =
                            if (!isTv &&
                                songs.isNotEmpty() &&
                                kind != CollectionKind.SONGS &&
                                kind != CollectionKind.LIKED &&
                                !state.catalogue
                            ) {
                                { actions.download(songs) }
                            } else {
                                null
                            },
                    )
                }
                if (state.trying && songs.isNotEmpty()) {
                    item(key = "trying-tools") {
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                            modifier = Modifier.padding(start = side, end = side, top = 4.dp, bottom = 8.dp),
                        ) {
                            MusicButton("One at a time", BenflixIcon.HEART, onClick = { keepOrPass = true })
                            MusicButton("Keep all I played twice", BenflixIcon.CHECK, onClick = viewModel::keepPlayed)
                        }
                    }
                }
                // ListenBrainz picks (B1): connect with a token (easiest on a phone), or see who is connected
                if (state.findKey == "find-listenbrainz" && state.lbUser != null) {
                    item(key = "listenbrainz") {
                        Column(
                            verticalArrangement = Arrangement.spacedBy(8.dp),
                            modifier = Modifier.padding(start = side, end = side, top = 4.dp, bottom = 8.dp),
                        ) {
                            Text(
                                if (state.lbUser.isNullOrBlank()) {
                                    "ListenBrainz is a free site that learns from what you play and picks new " +
                                        "songs for you every Monday. Make a free account at listenbrainz.org, open " +
                                        "listenbrainz.org/settings, copy your User token and paste it here. " +
                                        "It's easiest on your phone."
                                } else {
                                    "Connected as ${state.lbUser}. What you play goes to ListenBrainz, and up to " +
                                        "10 of these songs join your Discover weekly."
                                },
                                color = BenflixColors.Soft,
                                fontSize = BenflixType.small,
                            )
                            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                if (state.lbUser.isNullOrBlank()) {
                                    MusicButton("Connect ListenBrainz", BenflixIcon.PLUS, onClick = { lbAsk = true })
                                } else {
                                    MusicButton("Disconnect", BenflixIcon.CLOSE, onClick = viewModel::disconnectListenBrainz)
                                }
                            }
                        }
                    }
                }
                // Find new music (Ben's picks D1, D5): Listen live on a radio station, Ask for all on Missing hits
                val askLeft = state.adds.count { it.asked == null && !it.have }
                if (state.live.isNotBlank() || (state.findKey == "find-missing" && askLeft > 0)) {
                    item(key = "find-tools") {
                        val heard by viewModel.preview.state.collectAsState()
                        val onAir = heard.songId == com.github.damontecres.wholphin.services.SongPreview.LIVE_ID
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                            modifier = Modifier.padding(start = side, end = side, top = 4.dp, bottom = 8.dp),
                        ) {
                            if (state.live.isNotBlank()) {
                                MusicButton(
                                    if (onAir) "Stop the radio" else "Listen live",
                                    if (onAir) BenflixIcon.STOP else BenflixIcon.HEADPHONES,
                                    onClick = viewModel::listenLive,
                                )
                            }
                            if (state.findKey == "find-missing" && askLeft > 0) {
                                MusicButton("Ask for all $askLeft", BenflixIcon.PLUS, onClick = viewModel::askAll)
                            }
                        }
                    }
                }
                if (tools && !editing) {
                    item(key = "tools") {
                        SongTools(
                            kind = kind,
                            find = find,
                            sort = SONG_SORTS[sortAt % SONG_SORTS.size],
                            styles = styles,
                            style = style,
                            side = side,
                            onFind = { finding = true },
                            onClearFind = { find = "" },
                            onSort = { sortAt = (sortAt + 1) % SONG_SORTS.size },
                            onStyle = { style = it },
                            onDownloadAll = if (!isTv && kind == CollectionKind.LIKED) ({ actions.download(songs) }) else null,
                        )
                    }
                    if (shownIdx.isEmpty() && songs.isNotEmpty()) {
                        item(key = "none-found") {
                            Text(
                                if (find.isBlank()) "No songs in this style here yet." else "No songs here match \"$find\".",
                                color = BenflixColors.Soft,
                                fontSize = BenflixType.body,
                                modifier = Modifier.padding(start = side, top = 12.dp),
                            )
                        }
                    }
                }
                if (songs.isEmpty() && state.loaded && !state.catalogue) {
                    item(key = "empty") {
                        Text(
                            text =
                                when (kind) {
                                    CollectionKind.LIKED -> {
                                        "Press the heart on a song and it lands here."
                                    }

                                    CollectionKind.PLAYLIST -> {
                                        "No songs in this playlist yet. Use a song's More menu to add some."
                                    }

                                    CollectionKind.MIX -> {
                                        if (state.addsLoading || state.adds.isNotEmpty()) {
                                            "None of your songs fit yet. Ask for some below and they land here."
                                        } else {
                                            "No songs here yet."
                                        }
                                    }

                                    else -> {
                                        "No songs here yet."
                                    }
                                },
                            color = BenflixColors.Soft,
                            fontSize = BenflixType.body,
                            modifier = Modifier.padding(start = side, top = 16.dp),
                        )
                    }
                }
                var lastDisc: Int? = null
                val timesShown = HashMap<String, Int>()
                shownIdx.forEachIndexed { pos, index ->
                    val song = songs[index]
                    val disc = song.data.parentIndexNumber
                    if (discs && shownIdx.size == songs.size && disc != lastDisc) {
                        lastDisc = disc
                        item(key = "disc-$disc-$index") {
                            Text(
                                text = "Disc ${disc ?: 1}",
                                color = BenflixColors.Soft,
                                fontSize = BenflixType.small,
                                fontWeight = FontWeight.Medium,
                                modifier = Modifier.padding(start = side + 10.dp, top = 14.dp, bottom = 4.dp),
                            )
                        }
                    }
                    // A playlist entry keeps its key when it moves, so focus stays on it while editing. A song that is
                    // in the playlist twice has the same entry id both times, and two equal keys crash the app
                    // (found by the test robot, 2026-12-21), so the second one gets a number behind it
                    val entry = song.data.playlistItemId ?: "$index-${song.id}"
                    val again = timesShown[entry] ?: 0
                    timesShown[entry] = again + 1
                    item(key = if (again == 0) "song-$entry" else "song-$entry-again$again") {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            modifier =
                                Modifier
                                    .padding(horizontal = side - 10.dp)
                                    .widthIn(max = if (wide) 980.dp else 2000.dp),
                        ) {
                            SongRow(
                                song = song,
                                number = if (withCover) pos + 1 else (song.data.indexNumber ?: (index + 1)),
                                withCover = withCover,
                                isCurrent = song.id == currentId,
                                isPlaying = playing,
                                liked = song.id in state.liked,
                                onClick = { if (!editing) play(pos, false) },
                                onMore = { if (!editing) menuFor = index },
                                modifier =
                                    Modifier
                                        .weight(1f)
                                        .then(if (index == refocusAt) Modifier.focusRequester(rowFocus) else Modifier),
                            )
                            if (editing) {
                                MusicButton(null, BenflixIcon.DOWN, onClick = { viewModel.move(index, 1) })
                                MusicButton(
                                    null,
                                    BenflixIcon.DOWN,
                                    onClick = { viewModel.move(index, -1) },
                                    modifier = Modifier.rotate(180f),
                                )
                                MusicButton(null, BenflixIcon.CLOSE, onClick = {
                                    refocus = index to songs.size
                                    viewModel.removeFromPlaylist(index)
                                })
                            } else if (!isTv) {
                                MusicButton(null, BenflixIcon.MORE_VERT, onClick = { menuFor = index })
                            }
                        }
                    }
                }
                // Every profile but Kids (Ben okays the others' asks): songs that fit this themed playlist and aren't in Music yet. Asking for one
                // downloads it, and it joins this playlist by itself (Tower remembers which theme it was for)
                val lbOff = state.findKey == "find-listenbrainz" && state.lbUser.isNullOrBlank()
                if (state.findKey.isNotEmpty() && !lbOff && !state.addsLoading && state.adds.isEmpty() && state.loaded) {
                    item(key = "adds-none") {
                        Text(
                            text =
                                if (state.addsFailed) {
                                    "Couldn't load this list right now. Try again in a minute."
                                } else {
                                    "You have every song on this list already, or it isn't out yet. Look again another day."
                                },
                            color = BenflixColors.Soft,
                            fontSize = BenflixType.small,
                            modifier = Modifier.padding(start = side, top = 28.dp, bottom = 8.dp),
                        )
                    }
                }
                if (state.addsLoading || state.adds.isNotEmpty()) {
                    item(key = "adds-head") {
                        val okNote = if (state.askNeedsOk) " Ben okays asks first." else ""
                        Column(
                            verticalArrangement = Arrangement.spacedBy(2.dp),
                            modifier = Modifier.padding(start = side, top = 28.dp, bottom = 8.dp),
                        ) {
                            Text(
                                text =
                                    when {
                                        state.findKey.isNotEmpty() -> "Not on Glowfin yet"
                                        state.catalogue -> "This week's songs"
                                        else -> "Songs to add"
                                    },
                                color = BenflixColors.Text,
                                fontSize = BenflixType.rowName,
                                fontWeight = FontWeight.SemiBold,
                            )
                            Text(
                                text =
                                    if (state.addsLoading) {
                                        "Looking for songs that fit..."
                                    } else if (state.findKey.isNotEmpty()) {
                                        "Press a song to ask for it. Play previews hears 30 seconds of each, one after another.$okNote"
                                    } else if (state.catalogue) {
                                        "Not on Glowfin yet. Press a song to ask for it. " +
                                            "Play previews hears 30 seconds of each, one after another.$okNote"
                                    } else {
                                        if (kind == CollectionKind.PLAYLIST) {
                                            "Songs like the ones here. Ask for one and it joins this playlist once it's in.$okNote"
                                        } else {
                                            "Songs that fit ${state.title}. Ask for one and it joins this playlist once it's in.$okNote"
                                        }
                                    },
                                color = BenflixColors.Soft,
                                fontSize = BenflixType.small,
                            )
                        }
                    }
                    items(
                        state.adds.filterNot { s ->
                            state.catalogue &&
                                meNow.notForMe.any { it.first.equals(s.artist, true) && it.second.equals(s.title, true) }
                        },
                        key = { "add-${it.id}" },
                    ) { song ->
                        // Ben 2026-11-16: each one has a 30-second taste beside it
                        // Dislikes (Ben 2026-12-02): Discover weekly / Release radar songs get "Not for me" beside them
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            modifier = Modifier.padding(bottom = 6.dp),
                        ) {
                            Box(Modifier.padding(start = side - 16.dp).weight(1f, fill = false)) {
                                androidx.compose.runtime.CompositionLocalProvider(
                                    com.github.damontecres.wholphin.ui.discover.LocalSongPreview provides viewModel.preview,
                                ) {
                                    // Ben 2026-11-17: Discover weekly and Release radar work like Songs to add. Pressing a song asks for
                                    // it ("Ask for it" on the row turns into "Asked for"), and the round play button beside it plays 30
                                    // seconds. The heart that used to ask read like a Like, so it's gone.
                                    com.github.damontecres.wholphin.ui.discover.CatalogueSongRow(
                                        song = song,
                                        onClick = { viewModel.askToAdd(song) },
                                    )
                                }
                            }
                            if (state.catalogue) {
                                MusicButton(
                                    label = "Not for me",
                                    icon = BenflixIcon.THUMB_DOWN,
                                    onClick = { actions.setNotForMe(song.artist, song.title, true) },
                                )
                            }
                        }
                    }
                }
                if (state.moreByArtist.isNotEmpty()) {
                    item(key = "more") {
                        AlbumRow(
                            title = "More by ${state.item?.data?.albumArtist ?: "this artist"}",
                            albums = state.moreByArtist,
                            side = side,
                            size = if (wide) 132.dp else 116.dp,
                            onClick = { actions.navigationManager.navigateTo(it.destination()) },
                        )
                    }
                }
                if (state.similar.isNotEmpty()) {
                    item(key = "similar") {
                        AlbumRow(
                            title = "Similar albums on Glowfin",
                            albums = state.similar,
                            side = side,
                            size = if (wide) 132.dp else 116.dp,
                            onClick = { actions.navigationManager.navigateTo(it.destination()) },
                        )
                    }
                }
            }
            // Phones: once the top has scrolled away, a slim bar with the name and Play sticks to the top
            val scrolled by remember { androidx.compose.runtime.derivedStateOf { listState.firstVisibleItemIndex > 0 } }
            if (!isTv && scrolled && shown.isNotEmpty()) {
                StickyPlayBar(
                    title = state.title,
                    tint = tint,
                    top = overlap,
                    onPlay = { actions.playList(shown, 0, false, state.item, sourceName, openNow = true, place = place) },
                )
            }
        }
    }
    if (lbAsk) {
        StringInputDialog(
            input =
                StringInput(
                    title = "Paste your ListenBrainz User token",
                    value = "",
                    keyboardOptions = KeyboardOptions.Default,
                    onSubmit = {},
                ),
            onSave = {
                viewModel.connectListenBrainz(it)
                lbAsk = false
            },
            onDismissRequest = { lbAsk = false },
        )
    }
    if (finding) {
        StringInputDialog(
            input =
                StringInput(
                    title = if (kind == CollectionKind.LIKED) "Find in Liked songs" else "Find in this playlist",
                    value = find,
                    keyboardOptions = KeyboardOptions.Default,
                    onSubmit = { find = it.trim() },
                ),
            onSave = {
                find = it.trim()
                finding = false
            },
            onDismissRequest = { finding = false },
        )
    }

    menuFor?.let { index ->
        songs.getOrNull(index)?.let { song ->
            SongMenu(
                song = song,
                liked = song.id in state.liked,
                onDismiss = { menuFor = null },
                onLikedChanged = { viewModel.likedChanged(song.id, it) },
                onRemoveFromPlaylist =
                    if (state.canEdit) {
                        {
                            refocus = index to songs.size
                            viewModel.removeFromPlaylist(index)
                        }
                    } else {
                        null
                    },
                onNotForThisPlaylist =
                    if (kind == CollectionKind.MIX) {
                        {
                            refocus = index to songs.size
                            viewModel.notForThisPlaylist(index)
                        }
                    } else {
                        null
                    },
                actions = actions,
            )
        }
    }
    if (pageMenu) {
        val item = state.item
        val entries =
            buildList {
                // Playlist covers (Ben 2026-12-14): pick the drawing and colour yourself (the calm look's drawn covers)
                if (com.github.damontecres.wholphin.ui.theme.GlowfinTheme.calm &&
                    kind == CollectionKind.PLAYLIST &&
                    item?.type == BaseItemKind.PLAYLIST
                ) {
                    add(
                        DialogItem(headlineContent = { Text("Change cover") }, onClick = {
                            changingCover = true
                            pageMenu = false
                        }),
                    )
                }
                if (state.canEdit) {
                    add(
                        DialogItem(headlineContent = { Text(if (editing) "Done editing" else "Edit (move or remove songs)") }, onClick = {
                            editing = !editing
                            pageMenu = false
                        }),
                    )
                    add(
                        DialogItem(headlineContent = { Text("Rename") }, onClick = {
                            renaming = true
                            pageMenu = false
                        }),
                    )
                }
                if (item?.type == BaseItemKind.MUSIC_ALBUM) {
                    item.data.albumArtists?.firstOrNull()?.let { artist ->
                        add(
                            DialogItem(headlineContent = { Text("Go to ${artist.name ?: "artist"}") }, onClick = {
                                pageMenu = false
                                actions.navigationManager.navigateTo(Destination.MediaItem(artist.id, BaseItemKind.MUSIC_ARTIST))
                            }),
                        )
                    }
                }
                if (songs.isNotEmpty() && !isTv) {
                    add(
                        DialogItem(headlineContent = { Text("Download all to this phone") }, onClick = {
                            pageMenu = false
                            actions.download(songs)
                        }),
                    )
                }
                if (songs.isNotEmpty()) {
                    add(
                        DialogItem(headlineContent = { Text("Add all to Up next") }, onClick = {
                            pageMenu = false
                            actions.addAllToUpNext(songs)
                        }),
                    )
                }
                // Music redesign 3 (part 4): Smart shuffle mixes in songs like these after every 3 songs
                if ((kind == CollectionKind.PLAYLIST || kind == CollectionKind.LIKED) && shown.size > 3) {
                    add(
                        DialogItem(headlineContent = { Text("Smart shuffle (adds songs like these)") }, onClick = {
                            pageMenu = false
                            actions.smartShuffle(shown, state.item, sourceName, place)
                        }),
                    )
                }
            }
        if (entries.isEmpty()) {
            pageMenu = false
        } else {
            DialogPopup(
                showDialog = true,
                title = state.title,
                dialogItems = entries,
                onDismissRequest = { pageMenu = false },
                dismissOnClick = false,
            )
        }
    }
    val coverOf = state.item
    if (changingCover && coverOf != null) {
        val context = androidx.compose.ui.platform.LocalContext.current
        ChangeCoverPanel(
            playlistId = coverOf.id,
            name = state.title,
            music = viewModel.benflixMusic,
            onDismiss = { changingCover = false },
            onFailed = {
                android.widget.Toast
                    .makeText(
                        context,
                        "Couldn't save the cover. Tower may be busy, try again in a minute.",
                        android.widget.Toast.LENGTH_LONG,
                    ).show()
            },
        )
    }
    if (renaming) {
        StringInputDialog(
            input =
                StringInput(title = "Rename playlist", value = state.title, keyboardOptions = KeyboardOptions.Default, onSubmit = {
                    viewModel.rename(it)
                }),
            onSave = {
                viewModel.rename(it)
                renaming = false
            },
            onDismissRequest = { renaming = false },
        )
    }
}

/** How far under the clock's row the cover starts on a wide page */
private val COVER_TOP = 8.dp

@Composable
private fun CollectionHero(
    state: MusicCollectionState,
    wide: Boolean,
    height: Dp,
    overlap: Dp,
    side: Dp,
    /** The colours of the lines under the cover on a wide page */
    light: TitleColors?,
    playFocus: FocusRequester,
    onPlay: () -> Unit,
    onShuffle: () -> Unit,
    onHeart: () -> Unit,
    onMore: () -> Unit,
    editing: Boolean,
    /** Batch list 3 (J2): phones save the whole album or playlist for listening offline */
    onSaveOnPhone: (() -> Unit)? = null,
) {
    val imageUrlService = LocalImageUrlService.current
    val density = LocalDensity.current
    val coverSize = if (wide) (height - overlap - COVER_TOP - COVER_LINES_UNDER).coerceAtLeast(120.dp) else 280.dp
    val coverPx = with(density) { coverSize.roundToPx() }
    val item = state.item
    val kicker =
        when (state.kind) {
            CollectionKind.ALBUM -> {
                if (item?.data?.childCount == 1 || state.songs.size == 1) "Single" else "Album"
            }

            CollectionKind.PLAYLIST -> {
                "Playlist"
            }

            CollectionKind.MIX -> {
                when {
                    state.findKey.isNotEmpty() -> "Find new music"
                    state.themed -> "Playlist by theme · new every morning"
                    else -> "Made for you · new every morning"
                }
            }

            CollectionKind.LIKED -> {
                "Your playlist"
            }

            CollectionKind.SONGS -> {
                "Every song on Glowfin"
            }
        }
    val line =
        listOfNotNull(
            when (state.kind) {
                CollectionKind.ALBUM -> item?.data?.albumArtist ?: item?.data?.artists?.firstOrNull()
                CollectionKind.MIX -> state.mixLine.takeIf { it.isNotBlank() }
                else -> null
            },
            if (state.kind == CollectionKind.ALBUM) item?.data?.productionYear?.toString() else null,
            // All songs: the full count shows straight away; the length once every song is in
            state.stillLoadingTotal?.let { songCount(it) }
                ?: state.albumTotal?.let { "${state.songs.size} of $it songs" }
                ?: if (state.songs.isNotEmpty()) songCount(state.songs.size) else null,
            if (state.songs.isNotEmpty() && state.stillLoadingTotal == null) totalLength(state.songs) else null,
        ).joinToString(" · ")
    val quiet =
        if (state.kind == CollectionKind.ALBUM && item != null) {
            listOfNotNull(
                item.data.genres?.firstOrNull(),
                item.data.dateCreated?.let { "Added ${ago(it)}" },
                item.data.userData
                    ?.playCount
                    ?.takeIf { it > 0 }
                    ?.let { if (it == 1) "Played once" else "Played $it times" },
            ).joinToString(" · ")
        } else {
            ""
        }
    val cover: @Composable (Modifier) -> Unit = { m ->
        when {
            state.kind == CollectionKind.LIKED -> {
                LikedCover(m, coverSize)
            }

            // Playlist covers (Ben 2026-12-14): a playlist's page shows its drawn cover, the same as its card
            com.github.damontecres.wholphin.ui.theme.GlowfinTheme.calm && item?.type == BaseItemKind.PLAYLIST -> {
                PlaylistCover(name = state.title, playlistId = item.id, size = coverSize, modifier = m)
            }

            state.kind == CollectionKind.ALBUM && item != null -> {
                CoverImage(
                    remember(item.id) {
                        imageUrlService.musicCover(item, coverPx)
                    },
                    m,
                )
            }

            // DT18: no songs yet, so the calm playlist cover (like Liked songs), not an old picture
            item?.type == BaseItemKind.PLAYLIST && state.loaded && state.songs.isEmpty() -> {
                PlaylistCover(name = state.title, playlistId = item.id, size = coverSize, modifier = m)
            }

            item?.type == BaseItemKind.PLAYLIST && state.collage.size < 4 -> {
                CoverImage(remember(item.id) { imageUrlService.musicCover(item, coverPx) }, m)
            }

            else -> {
                MixCover(
                    name = state.title,
                    coverUrls = remember(state.collage) { state.collage.map { imageUrlService.albumCover(it, coverPx / 2) } },
                    size = coverSize,
                    modifier = m,
                    mix = state.mix,
                )
            }
        }
    }
    val nothingYet = item?.type == BaseItemKind.PLAYLIST && state.loaded && state.songs.isEmpty()
    val buttons: @Composable () -> Unit = {
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically) {
            MusicButton(
                label = "Play",
                icon = null,
                filledPlay = true,
                primary = true,
                onClick = onPlay,
                // DT18: nothing to play yet
                off = nothingYet,
                modifier = Modifier.focusRequester(playFocus),
            )
            MusicButton(null, BenflixIcon.SHUFFLE, onClick = onShuffle, off = nothingYet)
            if (onSaveOnPhone != null && !editing) MusicButton("Save on phone", BenflixIcon.DOWNLOAD, onClick = onSaveOnPhone)
            if (state.kind == CollectionKind.ALBUM && item != null) {
                MusicButton(
                    label = null,
                    icon = BenflixIcon.HEART,
                    filledHeart = item.favorite,
                    onClick = onHeart,
                )
            }
            if (state.canEdit || state.kind == CollectionKind.ALBUM || state.songs.isNotEmpty()) {
                MusicButton(
                    if (editing) "Done" else null,
                    if (editing) BenflixIcon.CHECK else BenflixIcon.MORE,
                    onClick = onMore,
                )
            }
        }
    }
    if (wide) {
        // The words never go up under the top bar: the area grows taller when they need more room (Ben's photo)
        Box(Modifier.fillMaxWidth().heightIn(min = height)) {
            CoverOnLines(
                colors = light,
                size = coverSize,
                modifier = Modifier.align(Alignment.TopEnd).padding(top = overlap + COVER_TOP),
                cover = cover,
            )
            Column(
                modifier =
                    Modifier
                        .align(Alignment.BottomStart)
                        .padding(start = side, end = coverSize + COVER_LINES_END + 24.dp, top = overlap + 20.dp, bottom = 12.dp)
                        .widthIn(max = 640.dp),
            ) {
                MusicKicker(
                    kicker,
                    color =
                        if (state.kind == CollectionKind.MIX ||
                            state.kind == CollectionKind.LIKED ||
                            state.kind == CollectionKind.SONGS
                        ) {
                            BenflixColors.Music
                        } else {
                            BenflixColors.Soft
                        },
                )
                Text(
                    text = state.title,
                    color = BenflixColors.Text,
                    fontSize = BenflixType.hero,
                    lineHeight = 44.sp,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.padding(top = 4.dp),
                )
                if (line.isNotBlank()) {
                    Text(
                        line,
                        color = BenflixColors.Soft,
                        fontSize = BenflixType.lead,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.padding(top = 6.dp),
                    )
                }
                if (quiet.isNotBlank()) {
                    Text(
                        quiet,
                        color = BenflixColors.Muted,
                        fontSize = BenflixType.small,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.padding(top = 4.dp),
                    )
                }
                Box(Modifier.padding(top = 16.dp)) { buttons() }
            }
        }
    } else {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            modifier = Modifier.fillMaxWidth().padding(horizontal = side, vertical = 8.dp),
        ) {
            cover(Modifier.size(260.dp))
            MusicKicker(
                kicker,
                Modifier.padding(top = 14.dp),
                color =
                    if (state.kind ==
                        CollectionKind.MIX
                    ) {
                        BenflixColors.Music
                    } else {
                        BenflixColors.Soft
                    },
            )
            Text(
                text = state.title,
                color = BenflixColors.Text,
                fontSize = BenflixType.hero,
                lineHeight = 34.sp,
                fontWeight = FontWeight.SemiBold,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.padding(top = 4.dp),
            )
            if (line.isNotBlank()) {
                Text(
                    line,
                    color = BenflixColors.Soft,
                    fontSize = BenflixType.small,
                    fontWeight = FontWeight.Medium,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.padding(top = 4.dp),
                )
            }
            Box(Modifier.padding(top = 14.dp, bottom = 8.dp)) { buttons() }
        }
    }
}

@Composable
fun AlbumRow(
    title: String,
    albums: List<BaseItem>,
    side: Dp,
    size: Dp,
    onClick: (BaseItem) -> Unit,
) {
    Column(Modifier.padding(top = 28.dp)) {
        MusicRowName(title, Modifier.padding(start = side, bottom = 8.dp))
        LazyRow(contentPadding = PaddingValues(horizontal = side), horizontalArrangement = Arrangement.spacedBy(14.dp)) {
            items(albums, key = { it.id.toString() }) { album ->
                MusicCard(item = album, size = size, onClick = { onClick(album) })
            }
        }
    }
}

/** "3 days ago" */
fun ago(time: LocalDateTime): String {
    val days = ChronoUnit.DAYS.between(time, LocalDateTime.now())
    return when {
        days <= 0 -> "today"
        days == 1L -> "yesterday"
        days < 14 -> "$days days ago"
        days < 60 -> "${days / 7} weeks ago"
        days < 730 -> "${days / 30} months ago"
        else -> "${days / 365} years ago"
    }
}

/** How a playlist can be sorted (Music redesign 3) */
val SONG_SORTS = listOf("Custom order", "Title", "Artist", "Album", "Recently added")

/** The songs to show, as places in [songs]: matching the Find words and the style chip, in the picked order */
fun shownSongs(
    songs: List<BaseItem>,
    find: String,
    sort: String,
    style: String,
): List<Int> {
    val words = find.trim().lowercase()
    val keep =
        songs.indices.filter { i ->
            val s = songs[i]
            (
                words.isEmpty() ||
                    s.title
                        .orEmpty()
                        .lowercase()
                        .contains(words) ||
                    s.data.artists
                        .orEmpty()
                        .any { it.lowercase().contains(words) } ||
                    s.data.album
                        .orEmpty()
                        .lowercase()
                        .contains(words)
            ) &&
                (style.isEmpty() || styleOf(s) == style)
        }
    return when (sort) {
        "Title" -> {
            keep.sortedBy { songs[it].title.orEmpty().lowercase() }
        }

        "Artist" -> {
            keep.sortedBy { (songs[it].data.albumArtist ?: songs[it].data.artists?.firstOrNull()).orEmpty().lowercase() }
        }

        "Album" -> {
            keep.sortedWith(
                compareBy({
                    songs[it]
                        .data.album
                        .orEmpty()
                        .lowercase()
                }, { songs[it].data.indexNumber ?: 0 }),
            )
        }

        "Recently added" -> {
            keep.sortedByDescending { songs[it].data.dateCreated }
        }

        else -> {
            keep
        }
    }
}

/** The style chips on Liked songs: the kinds of music you like most, from the songs' genres */
private val STYLE_WORDS =
    listOf(
        "Rap" to listOf("hip hop", "hip-hop", "rap", "trap", "drill"),
        "R&B" to listOf("r&b", "rnb", "soul", "funk"),
        "Metal" to listOf("metal", "metalcore", "hardcore"),
        "Rock" to listOf("rock", "grunge", "alternative", "punk"),
        "Country" to listOf("country", "americana", "bluegrass"),
        "Dance" to listOf("electronic", "edm", "dance", "house", "techno", "trance", "dubstep"),
        "Latin" to listOf("latin", "reggaeton", "salsa"),
        "Indie" to listOf("indie", "folk", "acoustic", "singer-songwriter"),
        "Pop" to listOf("pop", "k-pop", "j-pop", "synthpop"),
        "Jazz" to listOf("jazz", "blues", "swing"),
        "Classical" to listOf("classical", "soundtrack", "score", "orchestral"),
    )

/** A song's style for the chips (null when its genres don't say) */
fun styleOf(song: BaseItem): String? {
    val gs =
        song.data.genres
            .orEmpty()
            .joinToString(" | ") { it.lowercase() }
    if (gs.isBlank()) return null
    return STYLE_WORDS
        .firstOrNull { (_, words) ->
            words.any { w -> Regex("(?<![a-z0-9])" + Regex.escape(w) + "(?![a-z0-9])").containsMatchIn(gs) }
        }?.first
}

/** The styles with the most liked songs (at most 6, each with at least 3 songs) */
fun likedStyles(songs: List<BaseItem>): List<String> =
    songs
        .mapNotNull { styleOf(it) }
        .groupingBy { it }
        .eachCount()
        .filter { it.value >= 3 }
        .entries
        .sortedByDescending { it.value }
        .take(6)
        .map { it.key }

/** Find, Sort, the style chips (Liked songs) and Download all (phones, Liked songs) */
@Composable
private fun SongTools(
    kind: CollectionKind,
    find: String,
    sort: String,
    styles: List<String>,
    style: String,
    side: Dp,
    onFind: () -> Unit,
    onClearFind: () -> Unit,
    onSort: () -> Unit,
    onStyle: (String) -> Unit,
    onDownloadAll: (() -> Unit)?,
) {
    Column(
        verticalArrangement = Arrangement.spacedBy(10.dp),
        modifier = Modifier.padding(start = side, end = side, top = 4.dp, bottom = 8.dp),
    ) {
        if (styles.isNotEmpty()) {
            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                item(key = "all") { MusicButton("All", null, onClick = { onStyle("") }, picked = style.isEmpty()) }
                items(styles, key = { it }) { st -> MusicButton(st, null, onClick = { onStyle(st) }, picked = style == st) }
            }
        }
        LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
            item(key = "find") {
                MusicButton(
                    find.ifBlank { if (kind == CollectionKind.LIKED) "Find in Liked songs" else "Find in playlist" },
                    BenflixIcon.SEARCH,
                    onClick = onFind,
                )
            }
            if (find.isNotBlank()) item(key = "clear") { MusicButton(null, BenflixIcon.CLOSE, onClick = onClearFind) }
            item(key = "sort") { MusicButton("Sort: $sort", BenflixIcon.LIST, onClick = onSort) }
            if (onDownloadAll != null) item(key = "dl") { MusicButton("Save on phone", BenflixIcon.DOWNLOAD, onClick = onDownloadAll) }
        }
    }
}

/** Phones: the slim bar with the name and Play once you scroll down a long list */
@Composable
private fun StickyPlayBar(
    title: String,
    tint: Color?,
    top: Dp,
    onPlay: () -> Unit,
) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        modifier =
            Modifier
                .fillMaxWidth()
                .background((tint?.forPageTop() ?: BenflixColors.Panel).copy(alpha = .97f))
                .padding(start = 16.dp, end = 12.dp, top = top + 6.dp, bottom = 6.dp),
    ) {
        Text(
            title,
            color = BenflixColors.Text,
            fontSize = BenflixType.lead,
            fontWeight = FontWeight.SemiBold,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f),
        )
        MusicButton(null, null, onClick = onPlay, primary = true, filledPlay = true)
    }
}
