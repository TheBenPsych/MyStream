package com.github.damontecres.wholphin.ui.main

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.BiasAlignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.tv.material3.ClickableSurfaceDefaults
import coil3.compose.AsyncImage
import coil3.request.ImageRequest
import coil3.request.allowHardware
import coil3.toBitmap
import com.github.damontecres.wholphin.services.ChannelProgram
import com.github.damontecres.wholphin.services.ChannelSchedule
import com.github.damontecres.wholphin.services.LiveCard
import com.github.damontecres.wholphin.services.LiveRowKind
import com.github.damontecres.wholphin.services.showName
import com.github.damontecres.wholphin.ui.LocalImageUrlService
import com.github.damontecres.wholphin.ui.theme.BenflixColors
import com.github.damontecres.wholphin.ui.theme.BenflixShapes
import com.github.damontecres.wholphin.ui.theme.Glowfin
import com.github.damontecres.wholphin.ui.util.Surface
import org.jellyfin.sdk.model.api.ImageType
import java.util.Collections
import java.util.UUID

/*
 * Live TV (Ben 2026-12-28, "Build it with all four"): the parts its three pages (On now, Guide, All channels) share.
 */

/** A card on Live TV's pages, see-through so it takes the page's colour */
@Composable
internal fun LiveSurface(
    onClick: () -> Unit,
    onLongClick: (() -> Unit)?,
    modifier: Modifier = Modifier,
    background: Color = BenflixColors.LiveCard,
    words: Color = BenflixColors.Text,
    shape: Shape = BenflixShapes.Panel,
    content: @Composable () -> Unit,
) = LineSurface(background, words, onClick, onLongClick, modifier, shape, content)

/** Something the remote can be on: white with dark words, no ring, and nothing grows */
@Composable
internal fun LineSurface(
    background: Color,
    words: Color,
    onClick: () -> Unit,
    onLongClick: (() -> Unit)?,
    modifier: Modifier = Modifier,
    shape: Shape = BenflixShapes.Small,
    content: @Composable () -> Unit,
) {
    Surface(
        onClick = onClick,
        onLongClick = onLongClick,
        shape = ClickableSurfaceDefaults.shape(shape),
        colors =
            ClickableSurfaceDefaults.colors(
                containerColor = background,
                contentColor = words,
                focusedContainerColor = BenflixColors.FocusFill,
                focusedContentColor = BenflixColors.OnFocusFill,
                pressedContainerColor = BenflixColors.FocusFill,
                pressedContentColor = BenflixColors.OnFocusFill,
            ),
        scale = ClickableSurfaceDefaults.scale(focusedScale = 1f),
        modifier = modifier,
    ) { content() }
}

/** How far along the show is. [lit]: on a white card. */
@Composable
internal fun LiveBar(
    program: ChannelProgram,
    now: Long,
    lit: Boolean,
    modifier: Modifier = Modifier,
) {
    val along = ((now - program.startMs).toFloat() / (program.endMs - program.startMs).coerceAtLeast(1L)).coerceIn(.02f, 1f)
    Box(
        modifier
            .fillMaxWidth()
            .height(4.dp)
            .background(if (lit) BenflixColors.LiveTrackOnLight else BenflixColors.LiveTrack, BenflixShapes.Round),
    ) {
        Box(
            Modifier
                .fillMaxHeight()
                .fillMaxWidth(along)
                .background(if (lit) BenflixColors.AquaOnLight else Glowfin.Aqua, BenflixShapes.Round),
        )
    }
}

/** Shows whose picture couldn't be had, so scrolling past them again doesn't ask again */
private val noPicture: MutableSet<UUID> = Collections.synchronizedSet(mutableSetOf())

/** Does this show come with a picture? About a third of them don't. */
internal fun ChannelProgram.hasPicture(): Boolean {
    if (noGuide || item.id in noPicture) return false
    // (null = the server didn't say, so it is worth a try)
    val tags = item.data.imageTags ?: return true
    return tags.containsKey(ImageType.PRIMARY)
}

/**
 * The show's own picture. It fills one wide spot, the same for every show (Ben 2026-12-28: "Build it", no bars beside it);
 * without one the spot holds the channel's logo.
 */
@Composable
internal fun LivePicture(
    schedule: ChannelSchedule,
    program: ChannelProgram,
    modifier: Modifier = Modifier,
) {
    val images = LocalImageUrlService.current
    var plain by remember(program.item.id) { mutableStateOf(!program.hasPicture()) }
    val place = modifier.aspectRatio(PICTURE_SHAPE).clip(BenflixShapes.Small)
    if (plain) {
        LogoSpot(schedule, place)
        return
    }
    AsyncImage(
        model =
            remember(program.item.id) {
                images.getItemImageUrl(
                    itemId = program.item.id,
                    imageType = ImageType.PRIMARY,
                    fillWidth = PICTURE_PIXELS_WIDE,
                    fillHeight = PICTURE_PIXELS_TALL,
                )
            },
        contentDescription = null,
        contentScale = ContentScale.Crop,
        // The odd square picture loses its foot, not the heads
        alignment = HeadsStay,
        onError = {
            noPicture += program.item.id
            plain = true
        },
        modifier = place.background(BenflixColors.LiveSpot),
    )
}

/** The channel's logo on a quiet spot; a light spot for a logo with dark letters */
@Composable
private fun LogoSpot(
    schedule: ChannelSchedule,
    modifier: Modifier,
) {
    val images = LocalImageUrlService.current
    val context = LocalContext.current
    val id = schedule.live.id
    val url = remember(id) { images.getItemImageUrl(itemId = id, imageType = ImageType.PRIMARY, maxWidth = 300) }
    var dark by remember(url) { mutableStateOf(url?.let { LogoTone.knownDark[it] } ?: false) }
    Box(
        modifier.background(if (dark) BenflixColors.LiveSpotLight else BenflixColors.LiveSpot),
        contentAlignment = Alignment.Center,
    ) {
        AsyncImage(
            // (a software picture, so its colours can be read; logos are tiny)
            model =
                remember(url) {
                    ImageRequest
                        .Builder(context)
                        .data(url)
                        .allowHardware(false)
                        .build()
                },
            contentDescription = null,
            contentScale = ContentScale.Fit,
            onSuccess = { state ->
                if (url != null) dark = LogoTone.knownDark.getOrPut(url) { LogoTone.isDarkLogo { state.result.image.toBitmap() } }
            },
            modifier = Modifier.fillMaxWidth(.68f).fillMaxHeight(.62f),
        )
    }
}

/** "48 min left", "1 h 5 min left"; for a later show "in 33 min" */
internal fun leftWords(
    program: ChannelProgram,
    now: Long,
): String {
    if (program.noGuide) return "On all day"
    if (program.endMs <= now) return "Just ended"
    val on = now >= program.startMs
    val words = lengthWords(minutesUntil(if (on) program.endMs else program.startMs, now))
    return if (on) "$words left" else "in $words"
}

internal fun minutesUntil(
    at: Long,
    now: Long,
): Int = ((at - now + 59_000L) / 60_000L).toInt().coerceAtLeast(1)

private fun lengthWords(minutes: Int): String =
    when {
        minutes < 60 -> "$minutes min"
        minutes % 60 == 0 -> "${minutes / 60} h"
        else -> "${minutes / 60} h ${minutes % 60} min"
    }

/** "48 minutes", "1 hour", "2 hours and 5 minutes" for the big words */
internal fun spokenLength(minutes: Int): String {
    val hours = minutes / 60
    val rest = minutes % 60
    val h = if (hours == 1) "1 hour" else "$hours hours"
    val m = if (rest == 1) "1 minute" else "$rest minutes"
    return when {
        hours == 0 -> m
        rest == 0 -> h
        else -> "$h and $m"
    }
}

/** The big thin line over On now: the one useful thing about the card the remote is on */
internal fun liveReason(
    kind: LiveRowKind,
    card: LiveCard,
    now: Long,
): String {
    val program = card.program
    val left = minutesUntil(program.endMs, now)
    return when (kind) {
        LiveRowKind.MOVIES -> {
            val since = ((now - program.startMs) / 60_000L).toInt()
            when {
                program.startMs > now -> "Starts in ${spokenLength(minutesUntil(program.startMs, now))}. Right from the beginning."
                since < 1 -> "Starting right now."
                since <= HARDLY_MISSED -> "Started ${spokenLength(since)} ago. You’ve hardly missed a thing."
                else -> "Started ${spokenLength(since)} ago. Easy to catch up."
            }
        }

        LiveRowKind.KNOWN -> {
            if (card.known?.watched == true) "You watched this one. It’s on right now." else "You gave this one a heart. It’s on right now."
        }

        LiveRowKind.NEWS -> {
            "What’s happening right now."
        }

        LiveRowKind.ONE_SHOW -> {
            "One after the other, all day long."
        }

        LiveRowKind.BACKGROUND -> {
            "Nothing to follow. Just leave it on."
        }

        LiveRowKind.YOURS -> {
            if (program.noGuide) return "On right now, all day long."
            if (program.endMs <= now) return "Something new just started."
            val next = card.schedule.programs.firstOrNull { it.startMs >= program.endMs && !it.noGuide }
            val then =
                when {
                    next == null -> ""
                    next.showName() == program.showName() -> " Another one starts at ${clock(next.startMs)}."
                    else -> " The next show starts at ${clock(next.startMs)}."
                }
            "${spokenLength(left).replaceFirstChar { it.uppercase() }} left.$then"
        }
    }
}

private const val HARDLY_MISSED = 7

private const val PICTURE_SHAPE = 16f / 9f
private const val PICTURE_PIXELS_WIDE = 384
private const val PICTURE_PIXELS_TALL = 216
private val HeadsStay = BiasAlignment(0f, -.6f)
