package com.github.damontecres.wholphin.ui.music

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.focusGroup
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.wrapContentWidth
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.media3.common.C
import androidx.media3.common.Player
import androidx.tv.material3.ClickableSurfaceDefaults
import androidx.tv.material3.LocalContentColor
import androidx.tv.material3.Text
import com.github.damontecres.wholphin.data.model.AudioItem
import com.github.damontecres.wholphin.ui.components.BenflixIcon
import com.github.damontecres.wholphin.ui.components.BenflixIconImage
import com.github.damontecres.wholphin.ui.door.coverLight
import com.github.damontecres.wholphin.ui.nav.LocalRailBleed
import com.github.damontecres.wholphin.ui.nav.LocalTopBarOverlap
import com.github.damontecres.wholphin.ui.nav.takeFocus
import com.github.damontecres.wholphin.ui.theme.BenflixColors
import com.github.damontecres.wholphin.ui.theme.BenflixShapes
import com.github.damontecres.wholphin.ui.theme.BenflixSpace
import com.github.damontecres.wholphin.ui.theme.BenflixType
import com.github.damontecres.wholphin.ui.theme.BenflixWeight
import com.github.damontecres.wholphin.ui.theme.Glowfin
import com.github.damontecres.wholphin.ui.theme.KidsLook
import com.github.damontecres.wholphin.ui.theme.fadingSurfaceColors
import com.github.damontecres.wholphin.ui.theme.lightAmount
import com.github.damontecres.wholphin.ui.touch.rememberIsTv
import com.github.damontecres.wholphin.ui.util.Surface
import com.github.damontecres.wholphin.ui.util.itemsIndexed

/*
 * Music from scratch (Ben 2026-12-27): the player on a TV and other wide screens. The words of the Music page stay at the
 * top, the page takes the cover's colour, the songs that play sit at the right, the song's wave runs the full width, and
 * every button of the old player is in one row under it. Words turns the left side into big lyrics.
 */

/** What the player shows, so the wide page doesn't need a parameter for each */
internal class PlayerNow(
    val audio: AudioItem?,
    /** The playlist, album or mix it plays from */
    val from: String?,
    val playing: Boolean,
    val liked: Boolean,
    val shuffle: ShuffleMode,
    val queue: List<Pair<Int, AudioItem>>,
)

@Composable
internal fun WideNowPlaying(
    viewModel: MusicNowPlayingViewModel,
    now: PlayerNow,
    tab: PlayerTab,
    tabs: List<PlayerTab>,
    noLyrics: Boolean,
    playFocus: FocusRequester,
    onPlayFocus: () -> Unit,
    /** The progress line, given its height (it reads the time by itself, four times a second) */
    progress: @Composable (Dp) -> Unit,
    /** The big words, or null when this song has none (or Words isn't open) */
    words: (@Composable (Modifier) -> Unit)?,
    panel: @Composable ColumnScope.() -> Unit,
    modifier: Modifier = Modifier,
) {
    val isTv = rememberIsTv()
    // (the player has the whole screen, with no menu beside it: the words need their own line, away from the TV's edge)
    val overlap = LocalTopBarOverlap.current.coerceAtLeast(WORDS_LINE)
    val edge = if (LocalRailBleed.current > 0.dp) BenflixSpace.tvEdge else BenflixSpace.tvOuterEdge
    coverLight(url = now.audio?.imageUrl)
    val songFocus = remember { FocusRequester() }
    val tabFocus = remember { FocusRequester() }
    var above by remember { mutableStateOf(false) }
    // A long list of songs never traps the remote: Back goes to Play first
    BackHandler(enabled = isTv && above) { playFocus.takeFocus() }
    BoxWithConstraints(modifier.fillMaxSize()) {
        val low = maxHeight < LOW_SCREEN
        Column(
            Modifier
                .fillMaxSize()
                .padding(
                    start = edge,
                    end = BenflixSpace.tvOuterEdge,
                    top = overlap + 12.dp,
                    bottom = if (low) 8.dp else 22.dp,
                ),
        ) {
            Row(
                horizontalArrangement = Arrangement.spacedBy(28.dp),
                modifier =
                    Modifier
                        .weight(1f)
                        .fillMaxWidth()
                        .onFocusChanged { above = it.hasFocus }
                        .focusGroup(),
            ) {
                Box(Modifier.weight(1f).fillMaxHeight()) {
                    if (words != null) {
                        words(Modifier.fillMaxSize())
                    } else {
                        SongSide(now)
                    }
                }
                Column(
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.width(SIDE_WIDE).fillMaxHeight(),
                ) {
                    PlayerTabs(
                        tab = tab,
                        tabs = tabs,
                        noLyrics = noLyrics,
                        isTv = isTv,
                        onTab = viewModel::showTab,
                        artist = now.audio?.artistNames,
                        inRow = true,
                        selectedFocus = tabFocus,
                    )
                    Column(Modifier.weight(1f).fillMaxWidth()) {
                        when {
                            words != null -> SmallSong(now.audio)
                            tab == PlayerTab.UP_NEXT -> PlayerSongs(viewModel, now, songFocus)
                            else -> panel()
                        }
                    }
                }
            }
            Spacer(Modifier.height(10.dp))
            // Up from the wave goes to the song that plays (or to the words of the panel), not to the end of the list
            Box(
                Modifier.onPreviewKeyEvent { event ->
                    isTv &&
                        event.type == KeyEventType.KeyDown &&
                        event.key == Key.DirectionUp &&
                        ((tab == PlayerTab.UP_NEXT && songFocus.takeFocus()) || tabFocus.takeFocus())
                },
            ) { progress(if (low) 26.dp else 46.dp) }
            Spacer(Modifier.height(if (low) 6.dp else 12.dp))
            PlayerButtonRow(viewModel, now, playFocus, onPlayFocus, Modifier.align(Alignment.CenterHorizontally))
        }
        // (last, so it is drawn over the page; the page itself starts under it)
        MusicWordsLine(down = playFocus, newMusic = !KidsLook.on, modifier = Modifier.padding(start = edge - BenflixSpace.tvEdge))
    }
}

/** "From Sunday evening", and the mix that starts by itself after the last song: "More like Low Tide" */
internal fun fromWords(place: String): String = if (place.startsWith("More like ")) place else "From $place"

/** The cover with the song's name, who it is by, the album and what it plays from */
@Composable
private fun SongSide(now: PlayerNow) {
    val audio = now.audio
    BoxWithConstraints(Modifier.fillMaxSize()) {
        val cover = minOf(COVER_SIZE, maxHeight, maxWidth * 0.45f)
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(24.dp),
        ) {
            CoverImage(audio?.imageUrl, Modifier.size(cover), shape = BenflixShapes.Card)
            Column(Modifier.weight(1f)) {
                val title = audio?.title.orEmpty()
                val size = if (title.length > LONG_NAME) BenflixType.titleLong else BenflixType.title
                Text(
                    title,
                    color = BenflixColors.Text,
                    fontSize = size,
                    lineHeight = size * 1.15f,
                    fontWeight = BenflixWeight.BigName,
                    maxLines = 3,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    audio?.artistNames.orEmpty(),
                    color = BenflixColors.Text,
                    fontSize = BenflixType.rowName,
                    fontWeight = BenflixWeight.Name,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.padding(top = 10.dp),
                )
                val album = listOfNotNull(audio?.albumTitle?.ifBlank { null }, audio?.year?.toString()).joinToString(" · ")
                if (album.isNotBlank()) QuietLine(album)
                now.from?.takeIf { it.isNotBlank() && it != audio?.albumTitle }?.let { QuietLine(fromWords(it)) }
            }
        }
    }
}

@Composable
private fun QuietLine(words: String) {
    Text(
        words,
        color = BenflixColors.Soft,
        fontSize = BenflixType.body,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
        modifier = Modifier.padding(top = 4.dp),
    )
}

/** Beside the big words: the cover, small, with the song's name */
@Composable
private fun SmallSong(audio: AudioItem?) {
    BoxWithConstraints(Modifier.fillMaxSize()) {
        val cover = minOf(SMALL_COVER, maxHeight - SMALL_NAME).coerceAtLeast(60.dp)
        Column {
            Spacer(Modifier.height(4.dp))
            CoverImage(audio?.imageUrl, Modifier.size(cover), shape = BenflixShapes.Card)
            Text(
                audio?.title.orEmpty(),
                color = BenflixColors.Text,
                fontSize = BenflixType.body,
                fontWeight = BenflixWeight.Name,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.padding(top = 8.dp),
            )
            Text(
                audio?.artistNames.orEmpty(),
                color = BenflixColors.Soft,
                fontSize = BenflixType.small,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

/**
 * The songs that play, in the order they play, the one you hear in aqua at the top. OK plays one from here. Hold one (or
 * the last line) opens the page where songs are moved and taken out.
 */
@Composable
internal fun PlayerSongs(
    viewModel: MusicNowPlayingViewModel,
    now: PlayerNow,
    songFocus: FocusRequester? = null,
) {
    val at = now.queue.indexOfFirst { it.second.key == now.audio?.key }
    val list = rememberLazyListState(initialFirstVisibleItemIndex = at.coerceAtLeast(0))
    var picking by remember { mutableStateOf(false) }
    LaunchedEffect(at, picking, now.queue.size) {
        if (!picking && at >= 0) list.scrollToItem(at)
    }
    LazyColumn(
        state = list,
        verticalArrangement = Arrangement.spacedBy(2.dp),
        contentPadding = PaddingValues(bottom = 8.dp),
        modifier = Modifier.fillMaxSize().onFocusChanged { picking = it.hasFocus },
    ) {
        itemsIndexed(now.queue, key = { _, it -> it.second.key }) { i, (index, song) ->
            PlayerSongLine(
                song = song,
                playing = i == at,
                onClick = { viewModel.playAt(index) },
                onLongClick = viewModel::openUpNext,
                modifier = if (i == at && songFocus != null) Modifier.focusRequester(songFocus) else Modifier,
            )
        }
        item(key = "change") {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.padding(top = 10.dp)) {
                if (at == now.queue.lastIndex) QuietLine("After this song, a mix like it starts by itself.")
                MusicButton("Move or take out songs", BenflixIcon.LIST, onClick = viewModel::openUpNext)
            }
        }
    }
}

@Composable
private fun PlayerSongLine(
    song: AudioItem,
    playing: Boolean,
    onClick: () -> Unit,
    onLongClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    var lit by remember { mutableStateOf(false) }
    Surface(
        onClick = onClick,
        onLongClick = onLongClick,
        shape = ClickableSurfaceDefaults.shape(BenflixShapes.Small),
        colors =
            fadingSurfaceColors(
                amount = lightAmount(lit),
                container = BenflixColors.Tray.copy(alpha = 0f),
                content = if (playing) Glowfin.Aqua else BenflixColors.Text,
                litContainer = BenflixColors.FocusFill,
                litContent = BenflixColors.OnFocusFill,
            ),
        scale = ClickableSurfaceDefaults.scale(focusedScale = 1f),
        modifier = modifier.fillMaxWidth().onFocusChanged { lit = it.isFocused },
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(11.dp),
            modifier = Modifier.padding(end = 8.dp),
        ) {
            CoverImage(song.imageUrl, Modifier.size(42.dp), shape = BenflixShapes.Small)
            Column(Modifier.weight(1f)) {
                Text(song.title.orEmpty(), fontSize = BenflixType.body, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text(
                    song.artistNames.orEmpty(),
                    color = if (lit) BenflixColors.OnFocusFill else BenflixColors.Muted,
                    fontSize = BenflixType.tag,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            Text(
                songLength(song.runtime),
                color = if (lit) BenflixColors.OnFocusFill else BenflixColors.Muted,
                fontSize = BenflixType.small,
                maxLines = 1,
            )
        }
    }
}

/**
 * Every button of the player in one row: the five that run the music, then the five about this song. The remote's button
 * is white with its name under it; with a finger or a mouse every button keeps its name.
 */
@Composable
private fun PlayerButtonRow(
    viewModel: MusicNowPlayingViewModel,
    now: PlayerNow,
    playFocus: FocusRequester,
    onPlayFocus: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val isTv = rememberIsTv()
    val undo = rememberUndoOpen(viewModel)
    val repeat by viewModel.repeat.collectAsState()
    Row(horizontalArrangement = Arrangement.spacedBy(13.dp), modifier = modifier.focusGroup()) {
        PlayerButton(
            icon = BenflixIcon.SHUFFLE,
            name = "Shuffle",
            nameNow =
                when (now.shuffle) {
                    ShuffleMode.OFF -> "Shuffle is off"
                    ShuffleMode.SHUFFLE -> "Shuffle is on"
                    ShuffleMode.SMART -> "Smart shuffle is on"
                },
            on = now.shuffle != ShuffleMode.OFF,
            mark = now.shuffle == ShuffleMode.SMART,
            onClick = viewModel::cycleShuffle,
        )
        PlayerButton(BenflixIcon.PREVIOUS, "Previous", nameNow = "Previous song", onClick = viewModel::previous)
        PlayerButton(
            icon = if (now.playing) BenflixIcon.PAUSE else BenflixIcon.PLAY,
            name = if (now.playing) "Pause" else "Play",
            main = !isTv,
            onClick = viewModel::playPause,
            modifier = Modifier.focusRequester(playFocus).onFocusChanged { if (it.isFocused) onPlayFocus() },
        )
        PlayerButton(BenflixIcon.NEXT, "Next", nameNow = "Next song", onClick = viewModel::next)
        PlayerButton(
            icon = BenflixIcon.REPEAT,
            name = "Repeat",
            nameNow =
                when (repeat) {
                    Player.REPEAT_MODE_ALL -> "Repeat is on"
                    Player.REPEAT_MODE_ONE -> "Repeat this song is on"
                    else -> "Repeat is off"
                },
            on = repeat != Player.REPEAT_MODE_OFF,
            mark = repeat == Player.REPEAT_MODE_ONE,
            onClick = viewModel::cycleRepeat,
        )
        Spacer(Modifier.width(22.dp))
        PlayerButton(BenflixIcon.HEART, if (now.liked) "Liked" else "Like", heart = now.liked, onClick = viewModel::like)
        PlayerButton(
            icon = if (undo) BenflixIcon.UNDO else BenflixIcon.THUMB_DOWN,
            name = if (undo) "Undo" else "Dislike",
            on = undo,
            onClick = { if (undo) viewModel.undoDislike() else viewModel.dislike() },
        )
        PlayerButton(BenflixIcon.TV, "Play on", nameNow = "Play on another screen", onClick = { viewModel.playOnOpen.value = true })
        PlayerButton(BenflixIcon.STOP, "Stop", onClick = viewModel::stop)
        PlayerButton(BenflixIcon.MORE_VERT, "More", onClick = viewModel::openMenu)
    }
}

@Composable
private fun PlayerButton(
    icon: BenflixIcon,
    /** Short, under the button on touch screens */
    name: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    /** What it says while the remote is on it */
    nameNow: String = name,
    /** Turned on: the picture is aqua */
    on: Boolean = false,
    /** A small dot: smart shuffle, repeat this one song */
    mark: Boolean = false,
    heart: Boolean = false,
    /** The one white button at rest (touch only: the remote's own button is the white one on a TV) */
    main: Boolean = false,
) {
    val isTv = rememberIsTv()
    var lit by remember { mutableStateOf(false) }
    Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.width(BUTTON_SIZE)) {
        Surface(
            onClick = onClick,
            shape = ClickableSurfaceDefaults.shape(CircleShape),
            colors =
                fadingSurfaceColors(
                    amount = lightAmount(lit || main),
                    container = BenflixColors.Text.copy(alpha = REST_SHADE),
                    content = if (on) Glowfin.Aqua else BenflixColors.Text,
                    litContainer = BenflixColors.FocusFill,
                    litContent = BenflixColors.OnFocusFill,
                ),
            scale = ClickableSurfaceDefaults.scale(focusedScale = 1f),
            modifier = modifier.onFocusChanged { lit = it.isFocused }.size(BUTTON_SIZE),
        ) {
            Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                if (heart) {
                    androidx.compose.foundation.Image(
                        com.github.damontecres.wholphin.ui.components.BenflixHeartFilled,
                        contentDescription = name,
                        colorFilter =
                            androidx.compose.ui.graphics.ColorFilter
                                .tint(LocalContentColor.current),
                        modifier = Modifier.size(22.dp),
                    )
                } else {
                    BenflixIconImage(icon, color = LocalContentColor.current, size = 21.dp, contentDescription = nameNow)
                }
                if (mark) {
                    Box(
                        Modifier
                            .align(Alignment.TopEnd)
                            .padding(top = 9.dp, end = 9.dp)
                            .size(7.dp)
                            .background(LocalContentColor.current, CircleShape),
                    )
                }
            }
        }
        Box(Modifier.height(NAME_ROOM), contentAlignment = Alignment.BottomCenter) {
            if (lit || !isTv) {
                Text(
                    if (lit) nameNow else name,
                    color = if (lit) BenflixColors.Text else BenflixColors.Soft,
                    fontSize = BenflixType.tag,
                    fontWeight = FontWeight.Normal,
                    maxLines = 1,
                    softWrap = false,
                    modifier = Modifier.wrapContentWidth(unbounded = true),
                )
            }
        }
    }
}

/** Undo is offered for 8 seconds after a dislike */
@Composable
internal fun rememberUndoOpen(viewModel: MusicNowPlayingViewModel): Boolean {
    val last by viewModel.musicService.lastDisliked.collectAsState()
    LaunchedEffect(last) {
        val at = last?.second ?: return@LaunchedEffect
        kotlinx.coroutines.delay((DISLIKE_UNDO_MS - (System.currentTimeMillis() - at)).coerceAtLeast(0L))
        viewModel.musicService.clearLastDisliked()
    }
    return last != null
}

/** The songs in the order they will play (Shuffle has its own order), each with its place in the player's list */
@Composable
internal fun rememberQueue(
    viewModel: MusicNowPlayingViewModel,
    version: Long,
    index: Int,
    size: Int,
): List<Pair<Int, AudioItem>> {
    val shuffled = viewModel.player.shuffleModeEnabled
    return remember(version, index, size, shuffled) {
        val player = viewModel.player
        val timeline = player.currentTimeline
        buildList {
            var i = if (timeline.isEmpty) C.INDEX_UNSET else timeline.getFirstWindowIndex(shuffled)
            while (i != C.INDEX_UNSET && i < player.mediaItemCount && this.size < QUEUE_SHOWN) {
                (player.getMediaItemAt(i).localConfiguration?.tag as? AudioItem)?.let { add(i to it) }
                i = timeline.getNextWindowIndex(i, Player.REPEAT_MODE_OFF, shuffled)
            }
        }.distinctBy { it.second.key }
    }
}

private val COVER_SIZE = 212.dp
private val SMALL_COVER = 170.dp
private val SMALL_NAME = 60.dp
private val SIDE_WIDE = 344.dp

/** The line of the Music page's words along the top */
private val WORDS_LINE = 62.dp
private val BUTTON_SIZE = 50.dp
private val NAME_ROOM = 24.dp

/** A phone on its side */
private val LOW_SCREEN = 420.dp
private const val REST_SHADE = 0.1f
private const val LONG_NAME = 26
private const val QUEUE_SHOWN = 2000
