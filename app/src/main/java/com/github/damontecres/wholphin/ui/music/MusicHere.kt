package com.github.damontecres.wholphin.ui.music

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import com.github.damontecres.wholphin.services.MusicPlace
import com.github.damontecres.wholphin.ui.LocalImageUrlService
import com.github.damontecres.wholphin.ui.components.BenflixIcon
import com.github.damontecres.wholphin.ui.detail.title.TitleButton
import com.github.damontecres.wholphin.ui.door.HereOpen
import com.github.damontecres.wholphin.ui.door.HereTile
import org.jellyfin.sdk.model.api.BaseItemKind

/*
 * New UI 4 (Ben 2026-12-21): an album, mix, playlist or Liked songs opened in place on Music: Play, Shuffle, Like (albums),
 * Full page, and the songs in one line.
 */

/** Songs that aren't on Glowfin yet (Discover weekly, Find new music) and Trying this week keep their own page */
internal fun MusicTile.opensHere(): Boolean =
    when (this) {
        is MusicTile.Mix -> !mix.catalogue && mix.group != "find" && mix.key != "trying"
        is MusicTile.Item -> item.type == BaseItemKind.MUSIC_ALBUM || item.type == BaseItemKind.PLAYLIST
        is MusicTile.Liked -> true
        else -> false
    }

@Composable
internal fun musicHere(
    tile: MusicTile,
    onFullPage: () -> Unit,
    viewModel: MusicCollectionViewModel = hiltViewModel(key = "open-music"),
    actions: MusicActionsViewModel = hiltViewModel(),
): HereOpen {
    val kind =
        when (tile) {
            is MusicTile.Mix -> CollectionKind.MIX
            is MusicTile.Item -> if (tile.item.type == BaseItemKind.MUSIC_ALBUM) CollectionKind.ALBUM else CollectionKind.PLAYLIST
            else -> CollectionKind.LIKED
        }
    val id =
        when (tile) {
            is MusicTile.Mix -> tile.mix.key
            is MusicTile.Item -> tile.item.id.toString()
            else -> null
        }
    val words = remember(tile) { musicTopWords(tile) }
    // Until this card's own songs are asked for, the songs held here are still the last card's
    var asked by remember { mutableStateOf<String?>(null) }
    LaunchedEffect(tile.key) {
        viewModel.load(kind, id, words.title)
        asked = tile.key
    }
    val held by viewModel.state.collectAsState()
    val state = held.takeIf { asked == tile.key && it.loaded }
    val music by actions.musicService.state.collectAsState()
    val songs = state?.songs.orEmpty()
    val place =
        when (kind) {
            CollectionKind.MIX -> MusicPlace("mix", id.orEmpty(), words.title)
            CollectionKind.LIKED -> MusicPlace("liked", "", "Liked songs")
            else -> null
        }
    val play: (Boolean) -> Unit = { shuffle ->
        actions.playList(songs, 0, shuffle, state?.item, words.title, openNow = true, place = place)
    }
    val off =
        when {
            state == null -> null
            state.failed -> "Couldn't load this. Check the TV is online, then try again."
            state.notMusic -> "This list is for watching. Full page opens it."
            songs.isEmpty() -> "No songs here yet"
            else -> null
        }
    val imageUrlService = LocalImageUrlService.current
    val coverPx = with(LocalDensity.current) { SONG_COVER.roundToPx() }
    val covers =
        remember(songs, coverPx) {
            // An album's songs all have the same cover, so there the song's number says more
            if (kind == CollectionKind.ALBUM) emptyList() else songs.take(SONGS_SHOWN).map { imageUrlService.musicCover(it, coverPx) }
        }
    val playingId = music.currentAudio?.id
    return HereOpen(
        key = tile.key,
        name = words.title,
        facts = listOfNotNull(words.by, words.facts.takeIf { it.isNotBlank() }).joinToString(" · "),
        buttons =
            buildList {
                add(
                    TitleButton(
                        label = "Play",
                        icon = BenflixIcon.PLAY,
                        onClick = { play(false) },
                        off = off,
                        note = if (songs.isEmpty()) null else "${songCount(songs.size)} · ${totalLength(songs)}",
                    ),
                )
                add(TitleButton("Shuffle", BenflixIcon.SHUFFLE, { play(true) }, off = off))
                if (kind == CollectionKind.ALBUM) {
                    val liked = state?.item?.favorite == true
                    add(
                        TitleButton(
                            label = if (liked) "Liked" else "Like",
                            icon = if (liked) BenflixIcon.CHECK else BenflixIcon.HEART,
                            onClick = viewModel::toggleAlbumFavourite,
                        ),
                    )
                }
                add(TitleButton("Full page", BenflixIcon.ARROW, onFullPage))
            },
        tiles =
            songs.take(SONGS_SHOWN).mapIndexed { index, song ->
                HereTile(
                    // (a playlist can hold the same song twice)
                    key = "$index-${song.id}",
                    name = song.title.orEmpty(),
                    number = ((if (kind == CollectionKind.ALBUM) song.data.indexNumber else null) ?: (index + 1)).toString(),
                    time = song.songLength(),
                    image = covers.getOrNull(index),
                    on = song.id == playingId,
                    onClick = { actions.playList(songs, index, false, state?.item, words.title, place = place, picked = true) },
                )
            },
        waiting = state == null,
        cover = rememberTileGlowUrl(tile),
    )
}

/** One line holds this many songs; Full page has them all */
private const val SONGS_SHOWN = 60
private val SONG_COVER = 100.dp
