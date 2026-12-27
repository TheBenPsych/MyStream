package com.github.damontecres.wholphin.ui.music

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.tv.material3.ClickableSurfaceDefaults
import androidx.tv.material3.Text
import com.github.damontecres.wholphin.ui.components.BenflixIcon
import com.github.damontecres.wholphin.ui.door.CLOCK_ROOM
import com.github.damontecres.wholphin.ui.door.DOOR_ALL
import com.github.damontecres.wholphin.ui.door.DOOR_HOME
import com.github.damontecres.wholphin.ui.door.DoorSection
import com.github.damontecres.wholphin.ui.door.DoorTabs
import com.github.damontecres.wholphin.ui.door.HEADER_ROW_GAP
import com.github.damontecres.wholphin.ui.door.HEADER_ROW_TOP
import com.github.damontecres.wholphin.ui.door.SongWave
import com.github.damontecres.wholphin.ui.door.doorTopTabs
import com.github.damontecres.wholphin.ui.nav.LocalTopBarOverlap
import com.github.damontecres.wholphin.ui.theme.BenflixColors
import com.github.damontecres.wholphin.ui.theme.BenflixShapes
import com.github.damontecres.wholphin.ui.theme.BenflixType
import com.github.damontecres.wholphin.ui.theme.Glowfin
import com.github.damontecres.wholphin.ui.theme.GlowfinDisplayFont
import com.github.damontecres.wholphin.ui.theme.fadingSurfaceColors
import com.github.damontecres.wholphin.ui.theme.lightAmount
import com.github.damontecres.wholphin.ui.util.Surface
import kotlinx.coroutines.delay

/*
 * Music from scratch (Ben 2026-12-27): the words along the top are Listen, Yours, New music, and while music plays the
 * song itself: its cover, a small wave and its name. The player shows the same line, with the song in aqua.
 */

/** The word that holds Playlists, Albums, Artists and Songs */
internal const val MUSIC_YOURS = "Yours"

/** New music: whole songs to try, songs you're missing, charts and live radio */
internal const val MUSIC_NEW = "new"

/** The places of Music. [newMusic]: not on a Kids profile. */
internal fun musicSections(newMusic: Boolean): List<DoorSection> =
    listOfNotNull(
        DoorSection(DOOR_HOME, "Listen", BenflixIcon.NOTE),
        DoorSection(MUSIC_PLAYLISTS, "Playlists", BenflixIcon.LIST, inAll = true),
        DoorSection(MUSIC_ALBUMS, "Albums", BenflixIcon.NOTE, inAll = true),
        DoorSection(MUSIC_ARTISTS, "Artists", BenflixIcon.PERSON, inAll = true),
        DoorSection(MUSIC_SONGS, "Songs", BenflixIcon.HEADPHONES, inAll = true),
        DoorSection(MUSIC_NEW, "New music", BenflixIcon.STAR).takeIf { newMusic },
    )

/** The song that plays, as the last word of the line. Nothing when no music is on. */
@Composable
internal fun PlayingWord(
    /** You are on the player */
    selected: Boolean,
    modifier: Modifier = Modifier,
    viewModel: MusicPillViewModel = hiltViewModel(),
) {
    val music by viewModel.musicService.state.collectAsState()
    val audio = music.currentAudio
    if (music.queueSize == 0 || audio == null) return
    var lit by remember { mutableStateOf(false) }
    val at = remember(audio.key) { mutableFloatStateOf(0f) }
    LaunchedEffect(audio.key) {
        val player = viewModel.musicService.player
        while (true) {
            val length = player.duration.takeIf { it > 0 } ?: audio.runtime?.inWholeMilliseconds ?: 0L
            at.floatValue = if (length > 0) player.currentPosition.toFloat() / length else 0f
            delay(ONE_SECOND_MS)
        }
    }
    Surface(
        onClick = { if (!selected) viewModel.open() },
        shape = ClickableSurfaceDefaults.shape(BenflixShapes.Pill),
        colors =
            fadingSurfaceColors(
                amount = lightAmount(lit),
                container = BenflixColors.Tray.copy(alpha = 0f),
                content = if (selected) Glowfin.Aqua else BenflixColors.Soft,
                litContainer = BenflixColors.FocusFill,
                litContent = BenflixColors.OnFocusFill,
            ),
        scale = ClickableSurfaceDefaults.scale(focusedScale = 1f),
        modifier = modifier.onFocusChanged { lit = it.isFocused },
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            modifier = Modifier.padding(start = 6.dp, end = 14.dp, top = 4.dp, bottom = 4.dp),
        ) {
            CoverImage(audio.imageUrl, Modifier.size(24.dp), shape = BenflixShapes.Small)
            if (!lit) {
                // (its white mark can't be seen on the white button)
                SongWave(
                    song = audio.id.toString(),
                    progress = { at.floatValue },
                    modifier = Modifier.size(width = 34.dp, height = 14.dp),
                )
            }
            Text(
                text = audio.title.orEmpty(),
                fontFamily = GlowfinDisplayFont,
                fontSize = BenflixType.body,
                fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.widthIn(max = if (lit) NAME_WIDE + WAVE_ROOM else NAME_WIDE),
            )
        }
    }
}

/** Music's words over the player (TV and wide screens): the same line as on the Music page, with the song lit */
@Composable
internal fun MusicWordsLine(
    /** Where Down goes: Play */
    down: FocusRequester,
    newMusic: Boolean,
    modifier: Modifier = Modifier,
    places: MusicPlacesViewModel = hiltViewModel(),
) {
    val overlap = LocalTopBarOverlap.current
    val sections = remember(newMusic) { doorTopTabs(musicSections(newMusic), MUSIC_YOURS) }
    val song = remember { FocusRequester() }
    DoorTabs(
        open = MUSIC_PLAYING,
        sections = sections,
        wide = true,
        onPick = { key -> places.go(if (key == DOOR_ALL) MUSIC_PLAYLISTS else key, onDoor = false) },
        down = down,
        endRoom = CLOCK_ROOM,
        last = { PlayingWord(selected = true, modifier = Modifier.focusRequester(song)) },
        lastFocus = song,
        modifier = modifier.padding(top = HEADER_ROW_TOP).height((overlap - HEADER_ROW_GAP).coerceAtLeast(WORDS_LEAST)),
    )
}

private const val MUSIC_PLAYING = "playing"
private const val ONE_SECOND_MS = 1_000L
private val NAME_WIDE = 150.dp
private val WAVE_ROOM = 42.dp
private val WORDS_LEAST = 36.dp
