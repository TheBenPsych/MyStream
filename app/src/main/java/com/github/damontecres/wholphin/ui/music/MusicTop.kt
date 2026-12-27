package com.github.damontecres.wholphin.ui.music

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.Composable
import androidx.compose.runtime.State
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.github.damontecres.wholphin.data.model.BaseItem
import com.github.damontecres.wholphin.services.MusicMix
import com.github.damontecres.wholphin.ui.LocalImageUrlService
import com.github.damontecres.wholphin.ui.discover.ForYouWords
import com.github.damontecres.wholphin.ui.discover.OnForYou
import com.github.damontecres.wholphin.ui.door.coverLight
import com.github.damontecres.wholphin.ui.main.CoverOnLines
import com.github.damontecres.wholphin.ui.main.HOME_COVER_SIZE
import com.github.damontecres.wholphin.ui.main.HOME_PICTURE_WIDTH
import com.github.damontecres.wholphin.ui.main.LightPicture
import com.github.damontecres.wholphin.ui.main.PICTURE_END
import com.github.damontecres.wholphin.ui.main.homeGrow
import com.github.damontecres.wholphin.ui.main.homeTopTall
import com.github.damontecres.wholphin.ui.main.recordsSize
import com.github.damontecres.wholphin.ui.theme.BenflixSpace
import com.github.damontecres.wholphin.ui.theme.GlowfinTheme
import com.github.damontecres.wholphin.ui.util.OwnPart
import org.jellyfin.sdk.model.api.BaseItemKind
import org.jellyfin.sdk.model.extensions.ticks
import java.time.DayOfWeek
import java.time.Instant
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneId
import java.time.temporal.ChronoUnit
import java.util.UUID

/*
 * Music from scratch (Ben 2026-12-27): the top of Listen and New music on a TV is Home's. A big thin line says why this
 * is here, the name stands under it, and the cover stands on the five lines. A mix shows three records from inside it
 * instead of its own drawn cover, which is already in the row.
 */

/** What stands on the lines */
internal sealed interface MusicArt {
    /** Three albums out of a mix */
    data class Records(
        val albums: List<UUID>,
    ) : MusicArt

    /** An album, an artist or a song */
    data class Cover(
        val item: BaseItem,
    ) : MusicArt

    /** A cover on the internet: a song Glowfin doesn't have */
    data class Address(
        val url: String?,
    ) : MusicArt

    /** A playlist's own drawn cover */
    data class Drawn(
        val tile: MusicTile,
    ) : MusicArt
}

/** What the top of a Music page says about the cover the remote is on */
internal class MusicOn(
    val key: String,
    /** The big words: why it is here */
    reason: String,
    title: String,
    facts: String,
    story: String?,
    val art: MusicArt?,
) {
    val words = OnForYou(reason = reason, title = title, facts = facts, story = story, picture = null)
}

/** The top half of the page: the words at the left, the cover on the lines out to the right edge */
@Composable
internal fun MusicTop(
    page: Dp,
    /** How far down the header (and the words in it) reach */
    top: Dp,
    on: State<MusicOn?>,
    first: MusicOn?,
) {
    val grow = homeGrow(page)
    Box(Modifier.fillMaxWidth().height(homeTopTall(page))) {
        OwnPart { (on.value ?: first)?.let { ArtOnLines(it, grow) } }
        OwnPart {
            (on.value ?: first)?.let { now ->
                Column(
                    Modifier
                        .padding(start = BenflixSpace.tvEdge, top = top)
                        .width(page - (now.art.wide() + PICTURE_END).dp * grow - BenflixSpace.tvEdge - WORDS_GAP),
                ) {
                    ForYouWords(now.words)
                }
            }
        }
    }
}

private fun MusicArt?.wide(): Float =
    when (this) {
        is MusicArt.Records -> recordsSize(albums.size).wide

        // (a drawn cover, an album: square, but its words keep the width they have everywhere else)
        else -> HOME_PICTURE_WIDTH
    }

@Composable
private fun BoxScope.ArtOnLines(
    now: MusicOn,
    grow: Float,
) {
    val images = LocalImageUrlService.current
    val art = now.art
    if (art is MusicArt.Drawn) {
        val tile = art.tile
        val mix = (tile as? MusicTile.Mix)?.mix
        val item = (tile as? MusicTile.Item)?.item
        val own = playlistCoverColors(tileName(tile), tile is MusicTile.Liked, mix, item?.id)
        val tall = HOME_COVER_SIZE.tall.dp * grow
        CoverOnLines(
            colors = coverLight(url = null, own = own),
            size = tall,
            grow = grow,
            modifier = Modifier.align(Alignment.TopEnd).padding(top = HOME_COVER_SIZE.top.dp * grow),
        ) { place ->
            // (TileCover would ask Jellyfin for the playlist's picture, and most have none: an empty square)
            if (item != null && GlowfinTheme.calm) {
                PlaylistCover(name = tileName(tile), playlistId = item.id, size = tall, modifier = place)
            } else {
                TileCover(tile, tall, place)
            }
        }
        return
    }
    LightPicture(
        title = now.key,
        url = { tall ->
            when (art) {
                is MusicArt.Cover -> images.musicCover(art.item, tall)
                is MusicArt.Address -> art.url
                else -> null
            }
        },
        place = if (art is MusicArt.Records) recordsSize(art.albums.size) else HOME_COVER_SIZE,
        grow = grow,
        records = (art as? MusicArt.Records)?.let { mix -> { tall -> mix.albums.mapNotNull { images.albumCover(it, tall) } } },
    )
}

/** What stands on the lines for a cover in a row */
internal fun MusicTile.art(): MusicArt? =
    when (this) {
        is MusicTile.Mix -> mix.coverAlbumIds.takeIf { it.isNotEmpty() }?.let { MusicArt.Records(it.take(3)) } ?: MusicArt.Drawn(this)
        is MusicTile.Item -> if (item.type == BaseItemKind.PLAYLIST) MusicArt.Drawn(this) else MusicArt.Cover(item)
        is MusicTile.Liked -> MusicArt.Drawn(this)
        else -> null
    }

/** The words for a cover on Listen. [playedAt]: when you last played it, in seconds. */
internal fun listenWords(
    tile: MusicTile,
    row: String,
    playedAt: Double?,
    /** The very first cover also says what OK does */
    first: Boolean,
    now: LocalDateTime = LocalDateTime.now(),
): MusicOn {
    val played = playedAt?.takeIf { row == "start" && it > 0 }?.let { playedWords(it, now) }
    val mix = (tile as? MusicTile.Mix)?.mix
    val reason =
        when (tile) {
            is MusicTile.Mix -> mixReason(tile.mix, played, now)
            is MusicTile.Liked -> played ?: "Every song you gave a heart."
            is MusicTile.Item -> played ?: itemReason(tile.item, row, now)
            else -> "Everything new on Glowfin, newest first."
        }
    val facts =
        when (tile) {
            is MusicTile.Mix -> songCount(tile.mix.songIds.size)
            is MusicTile.Liked -> songCount(tile.count)
            is MusicTile.Item -> itemFacts(tile.item)
            else -> ""
        }
    // (who is in a daily mix; every other mix says all it has to say in the big words)
    val inside = mix?.line?.takeIf { it.isNotBlank() && it != reason.trimEnd('.') }
    val story =
        when {
            first && tile.plays() -> "Press OK and it plays. Hold OK to see the songs first."
            else -> inside
        }
    return MusicOn(
        key = tile.key,
        reason = reason,
        title = tileName(tile),
        facts = facts,
        story = story,
        art = tile.art(),
    )
}

private fun mixReason(
    mix: MusicMix,
    played: String?,
    now: LocalDateTime,
): String {
    val key = mix.key
    return when {
        key == "daylist" -> "It's ${dayName(now.dayOfWeek)} ${partOfDay(now.hour)}. Here's what you like about now."
        played != null -> played
        key.startsWith("daily-") -> "Songs you love, with a few you forgot."
        mix.line.isBlank() -> "Made from your music."
        else -> mix.line.trimEnd('.') + "."
    }
}

private fun itemReason(
    item: BaseItem,
    row: String,
    now: LocalDateTime,
): String {
    val came = item.data.dateCreated?.toLocalDate()
    return when {
        row == "recent" && came != null -> cameWords(came, now.toLocalDate())
        item.type == BaseItemKind.PLAYLIST -> "One of your playlists."
        else -> "A good one to start with."
    }
}

private fun itemFacts(item: BaseItem): String {
    val d = item.data
    val minutes =
        d.runTimeTicks
            ?.ticks
            ?.inWholeMinutes
            ?.takeIf { it > 0 && item.type == BaseItemKind.MUSIC_ALBUM }
    return listOfNotNull(
        (d.albumArtist ?: d.artists?.firstOrNull()).takeIf { item.type == BaseItemKind.MUSIC_ALBUM },
        d.productionYear?.toString().takeIf { item.type == BaseItemKind.MUSIC_ALBUM },
        d.childCount?.let { songCount(it) },
        minutes?.let { if (it >= 60) "${it / 60} hr ${it % 60} min" else "$it min" },
    ).joinToString(" · ")
}

/** "You played this yesterday." */
internal fun playedWords(
    atSeconds: Double,
    now: LocalDateTime,
): String {
    val at = Instant.ofEpochSecond(atSeconds.toLong()).atZone(ZoneId.systemDefault()).toLocalDateTime()
    val days = ChronoUnit.DAYS.between(at.toLocalDate(), now.toLocalDate())
    return when {
        days <= 0 && ChronoUnit.HOURS.between(at, now) < 1 -> "You just played this."
        days <= 0 -> "You played this earlier today."
        days == 1L -> "You played this yesterday."
        days < 7 -> "You played this on ${dayName(at.dayOfWeek)}."
        days < 14 -> "You played this last week."
        days < 60 -> "You played this ${days / 7} weeks ago."
        else -> "It's been a while since you played this."
    }
}

private fun cameWords(
    came: LocalDate,
    today: LocalDate,
): String {
    val days = ChronoUnit.DAYS.between(came, today)
    return when {
        days <= 0 -> "This came in today."
        days == 1L -> "This came in yesterday."
        days < 7 -> "This came in on ${dayName(came.dayOfWeek)}."
        days < 14 -> "This came in last week."
        else -> "One of the newest albums on Glowfin."
    }
}

private fun dayName(day: DayOfWeek): String = day.name.lowercase().replaceFirstChar { it.uppercase() }

private fun partOfDay(hour: Int): String =
    when (hour) {
        in 5..11 -> "morning"
        in 12..16 -> "afternoon"
        in 17..21 -> "evening"
        else -> "night"
    }

private val WORDS_GAP = 20.dp
