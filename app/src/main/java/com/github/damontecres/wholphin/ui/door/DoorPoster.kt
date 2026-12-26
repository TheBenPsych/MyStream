package com.github.damontecres.wholphin.ui.door

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.onPlaced
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.tv.material3.Border
import androidx.tv.material3.ClickableSurfaceDefaults
import androidx.tv.material3.Text
import com.github.damontecres.wholphin.data.model.BaseItem
import com.github.damontecres.wholphin.services.AnimeSubDub
import com.github.damontecres.wholphin.ui.LocalImageUrlService
import com.github.damontecres.wholphin.ui.cards.doorColor
import com.github.damontecres.wholphin.ui.components.BenflixIcon
import com.github.damontecres.wholphin.ui.components.BenflixIconImage
import com.github.damontecres.wholphin.ui.components.LocalHoldAnchor
import com.github.damontecres.wholphin.ui.components.PosterHoldMenu
import com.github.damontecres.wholphin.ui.components.PosterPlace
import com.github.damontecres.wholphin.ui.nav.playButtonPlays
import com.github.damontecres.wholphin.ui.theme.BenflixColors
import com.github.damontecres.wholphin.ui.theme.BenflixShapes
import com.github.damontecres.wholphin.ui.theme.BenflixType
import com.github.damontecres.wholphin.ui.theme.Glowfin
import com.github.damontecres.wholphin.ui.theme.GlowfinTheme
import com.github.damontecres.wholphin.ui.theme.focusStripes
import com.github.damontecres.wholphin.ui.theme.glowFocus
import com.github.damontecres.wholphin.ui.util.Surface
import org.jellyfin.sdk.model.api.BaseItemKind
import org.jellyfin.sdk.model.api.ImageType
import java.time.LocalDateTime

/** Posters are 2:3 */
const val POSTER_RATIO = 2f / 3f

private val PosterShape get() = BenflixShapes.Card

/** The redesign's focus: a white outline only, no growing or dimming */
@Composable
fun doorFocusBorder(shape: androidx.compose.ui.graphics.Shape = PosterShape) =
    ClickableSurfaceDefaults.border(
        // Calm C2 (Ben 2026-12-03): just outside the poster, past a thin black gap (painted by calmShadow)
        focusedBorder =
            Border(
                border = BorderStroke(3.dp, BenflixColors.Outline),
                inset =
                    com.github.damontecres.wholphin.ui.theme
                        .calmRingInset(),
                shape = shape,
            ),
    )

/** How far through it is, 0 to 1 (null when not started or finished) */
fun BaseItem.progress(): Float? {
    // A watched film being watched again still shows how far through it is
    if (played && (data.userData?.playbackPositionTicks ?: 0L) <= 0L) return null
    val pct = data.userData?.playedPercentage ?: return null
    return (pct / 100.0).toFloat().takeIf { it > 0.01f && it < 0.99f }
}

/**
 * The white NEW pill: added in the last week and not watched yet. Shows with several new episodes
 * say how many ("3 NEW", "9+ NEW").
 */
fun BaseItem.newLabel(): String? {
    if (played) return null
    val weekAgo = LocalDateTime.now().minusDays(NEW_DAYS)
    return when (type) {
        BaseItemKind.SERIES -> {
            val added = data.dateLastMediaAdded ?: data.dateCreated ?: return null
            if (!added.isAfter(weekAgo)) return null
            val created = data.dateCreated
            if (created != null && created.isAfter(weekAgo)) return "NEW"
            val unplayed = data.userData?.unplayedItemCount ?: 0
            when {
                unplayed <= 0 -> null
                unplayed == 1 -> "NEW"
                unplayed > 9 -> "9+ NEW"
                else -> "$unplayed NEW"
            }
        }

        else -> {
            data.dateCreated?.takeIf { it.isAfter(weekAgo) }?.let { "NEW" }
        }
    }
}

private const val NEW_DAYS = 7L

const val RELEASED_TODAY = "Today"

/** Just released date chip: "Today", "Yesterday", or "Nov 21" for a release day like "2026-11-21" */
fun releasedChip(day: String?): String? {
    val date = day?.let { runCatching { java.time.LocalDate.parse(it) }.getOrNull() } ?: return null
    val today = java.time.LocalDate.now()
    return when (date) {
        today -> {
            RELEASED_TODAY
        }

        today.minusDays(1) -> {
            "Yesterday"
        }

        else -> {
            date.format(
                java.time.format.DateTimeFormatter
                    .ofPattern("MMM d", java.util.Locale.US),
            )
        }
    }
}

/**
 * One poster (approved pc-clean + bd-few): on TV just the picture, nothing drawn over it except a
 * progress line, a small white tick when watched, and a white NEW pill. Phones add a dark strip
 * with the name and year under it. No picture = a dark card with the name in big white letters.
 */
@Composable
fun DoorPoster(
    item: BaseItem,
    width: Dp,
    showName: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    onLongClick: (() -> Unit)? = null,
    onFocus: (() -> Unit)? = null,
    /** The logo stripes under the poster while the remote is on it (only where the row keeps room for them) */
    stripes: Boolean = false,
    /** Just released: "Today", "Yesterday" or "Nov 21" in a small chip at the bottom left of the cover */
    dateChip: String? = null,
) {
    var focused by remember { mutableStateOf(false) }
    val calm = GlowfinTheme.calm
    val height = width / POSTER_RATIO
    val imageUrlService = LocalImageUrlService.current
    val density = LocalDensity.current
    val url =
        remember(item.id, height) {
            imageUrlService.getItemImageUrl(
                item,
                ImageType.PRIMARY,
                fillHeight = with(density) { height.roundToPx() },
                useSeriesForPrimary = true,
            )
        }
    val progress = remember(item) { item.progress() }
    val newLabel = remember(item) { item.newLabel() }
    var ready by remember(url) { mutableStateOf(false) }
    // Benflix: holding a poster (finger on phones, OK on TV) opens its menu, unless the page has its own
    var timesHeld by remember(item.id) { mutableIntStateOf(0) }
    // Calm D6 (Ben 2026-12-02): the hold menu opens right beside this poster on TV
    val place = remember { PosterPlace() }
    if (onLongClick == null && timesHeld > 0) {
        CompositionLocalProvider(LocalHoldAnchor provides place) { PosterHoldMenu(item, timesHeld) }
    }
    Column(modifier = modifier.playButtonPlays(item).width(width)) {
        Surface(
            onClick = onClick,
            onLongClick = onLongClick ?: { timesHeld += 1 },
            shape = ClickableSurfaceDefaults.shape(PosterShape),
            colors =
                ClickableSurfaceDefaults.colors(
                    containerColor = BenflixColors.Raised,
                    focusedContainerColor = BenflixColors.Raised,
                    pressedContainerColor = BenflixColors.Raised,
                ),
            // Jellyfin feel J3 (Ben 2026-12-15): on the calm look the white frame, the shadow under the poster and a
            // small lift fade on together, drawn by glowFocus. Other looks keep their own border.
            border = if (calm) ClickableSurfaceDefaults.border() else doorFocusBorder(),
            scale = ClickableSurfaceDefaults.scale(focusedScale = 1f),
            modifier =
                Modifier
                    .then(if (calm) Modifier.glowFocus(PosterShape, cover = true) else Modifier)
                    .onPlaced { place.coordinates = it }
                    .size(width, height)
                    .then(if (stripes) Modifier.focusStripes { focused } else Modifier)
                    .onFocusChanged {
                        focused = it.isFocused
                        if (it.isFocused) onFocus?.invoke()
                    },
        ) {
            Box(Modifier.fillMaxSize()) {
                // Redesign 2 (rc-p-load, rc-p-noart): dark first, the poster fades in; no poster = big white name
                com.github.damontecres.wholphin.ui.cards.CardPicture(
                    model = url,
                    name = item.title.orEmpty(),
                    door = item.doorColor(),
                    small = width <= 90.dp,
                    onReady = { ready = true },
                    // Speed batch 4 (D3): the blurry preview Jellyfin already sent (episodes show their show's poster, so none)
                    blurHash =
                        remember(item.id) {
                            item.data.imageBlurHashes
                                ?.get(ImageType.PRIMARY)
                                ?.let { hashes ->
                                    item.data.imageTags
                                        ?.get(ImageType.PRIMARY)
                                        ?.let { hashes[it] }
                                }?.takeIf { item.type != BaseItemKind.EPISODE }
                        },
                    modifier = Modifier.fillMaxSize(),
                )
                // Glass theme (Ben 2026-12-12): the lit poster gets the glass shine across its top corner, like every
                // other card on Glass. Painted only on the lit poster; the rest skip it.
                if (GlowfinTheme.glass) {
                    Box(
                        Modifier.fillMaxSize().drawWithCache {
                            val shine =
                                androidx.compose.ui.graphics.Brush.linearGradient(
                                    0f to com.github.damontecres.wholphin.ui.theme.GlassPieces.Shine,
                                    com.github.damontecres.wholphin.ui.theme.GlassPieces.SHINE_END to Color.Transparent,
                                    start = androidx.compose.ui.geometry.Offset.Zero,
                                    end =
                                        androidx.compose.ui.geometry
                                            .Offset(size.width, size.height),
                                )
                            onDrawBehind { if (focused) drawRect(shine) }
                        },
                    )
                }
                // DT4: the dot, ticks, chips and progress line arrive together with the poster, never on an empty tile
                if (ready) {
                    // Calm A2 (Ben 2026-12-03): one dot at most in the corner; a watched tick wins over the NEW dot
                    if (newLabel != null && GlowfinTheme.calm && !(item.played && progress == null)) {
                        // Calm H11 (Ben 2026-12-02): a small dot in the corner instead of the NEW pill
                        Box(
                            Modifier
                                .align(Alignment.TopEnd)
                                .padding(7.dp)
                                .size(12.dp)
                                .background(Color.Black, CircleShape)
                                .padding(2.dp)
                                .background(Glowfin.Mark, CircleShape),
                        )
                    } else if (newLabel != null) {
                        Text(
                            text = newLabel,
                            color = BenflixColors.Tray,
                            fontSize = BenflixType.tag,
                            fontWeight = FontWeight.Medium,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier =
                                Modifier
                                    .align(Alignment.TopStart)
                                    .padding(6.dp)
                                    .background(BenflixColors.Text, BenflixShapes.Small)
                                    .padding(horizontal = 5.dp, vertical = 1.dp),
                        )
                    }
                    if (item.played && progress == null) {
                        Box(
                            contentAlignment = Alignment.Center,
                            modifier =
                                Modifier
                                    .align(Alignment.TopEnd)
                                    .padding(6.dp)
                                    .size(18.dp)
                                    .background(BenflixColors.Text, CircleShape),
                        ) {
                            BenflixIconImage(BenflixIcon.CHECK, color = BenflixColors.Tray, size = 13.dp)
                        }
                    }
                    if (dateChip != null) {
                        val today = dateChip == RELEASED_TODAY
                        Text(
                            text = dateChip,
                            color = if (today) BenflixColors.Tray else BenflixColors.Text,
                            fontSize = BenflixType.tag,
                            fontWeight = FontWeight.Medium,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier =
                                Modifier
                                    .align(Alignment.BottomStart)
                                    .padding(start = 6.dp, end = 6.dp, bottom = if (progress != null) 16.dp else 6.dp)
                                    .background(
                                        if (today) com.github.damontecres.wholphin.ui.theme.Glowfin.Mark else Color(0xE00B0D1A),
                                        BenflixShapes.Small,
                                    ).padding(horizontal = 6.dp, vertical = 1.dp),
                        )
                    }
                    // Sub and dub D2 (Ben 2026-12-18): a small dark DUB or SUB tag in an anime cover's bottom-left corner
                    val voicesTag = if (dateChip == null) AnimeSubDub.tagFor(item) else null
                    if (voicesTag != null) {
                        Text(
                            text = voicesTag,
                            color = if (voicesTag == "DUB") BenflixColors.Text else BenflixColors.Soft,
                            fontSize = BenflixType.tag,
                            fontWeight = FontWeight.SemiBold,
                            maxLines = 1,
                            modifier =
                                Modifier
                                    .align(Alignment.BottomStart)
                                    .padding(start = 6.dp, bottom = if (progress != null) 16.dp else 6.dp)
                                    .background(BenflixColors.Tray.copy(alpha = 0.85f), BenflixShapes.Small)
                                    .padding(horizontal = 5.dp, vertical = 1.dp),
                        )
                    }
                    if (progress != null) {
                        Box(
                            Modifier
                                .align(Alignment.BottomStart)
                                .padding(start = 8.dp, end = 8.dp, bottom = 8.dp)
                                .fillMaxWidth()
                                .height(4.dp)
                                .clip(BenflixShapes.Small)
                                .background(Color(0x99000000)),
                        ) {
                            Box(
                                Modifier
                                    .fillMaxWidth(progress)
                                    .height(4.dp)
                                    // Calm H1: aqua is for progress
                                    .background(if (GlowfinTheme.calm) Glowfin.Aqua else BenflixColors.Text),
                            )
                        }
                    }
                }
            }
        }
        if (showName) {
            // Redesign 2 (rc-p-phone): the name in up to 2 lines, then the year or episode in grey
            com.github.damontecres.wholphin.ui.cards.CardNameUnder(
                name = item.title.orEmpty(),
                line = yearText(item),
                strip = true,
            )
        }
    }
}

/** "2023", or for an episode "S2 E5" */
fun yearText(item: BaseItem): String? =
    when (item.type) {
        BaseItemKind.EPISODE -> {
            val s = item.data.parentIndexNumber
            val e = item.data.indexNumber
            if (s != null && e != null) "S$s E$e" else null
        }

        BaseItemKind.SERIES -> {
            item.data.productionYear?.toString()
        }

        else -> {
            item.data.productionYear?.toString()
        }
    }

/**
 * A Top 10 poster (Ben's T1 pick): the glowing Anton number in its own equal-width box BESIDE the poster,
 * never tucked behind it, so every number (even the thin "1") is fully seen.
 */
@Composable
fun DoorTop10Poster(
    rank: Int,
    item: BaseItem,
    width: Dp,
    showName: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    onFocus: (() -> Unit)? = null,
    stripes: Boolean = false,
) {
    val nameStrip =
        com.github.damontecres.wholphin.ui.cards
            .cardNameHeight(strip = true)
    val posterHeight = width / POSTER_RATIO
    // Ben's Glow outline: always hollow, even on the poster you're on (Ben 2026-11-23)
    Row(
        verticalAlignment = Alignment.Top,
        modifier = modifier,
    ) {
        com.github.damontecres.wholphin.ui.components.GlowRankNumber(
            rank = rank,
            posterHeight = posterHeight,
            modifier = Modifier.padding(end = com.github.damontecres.wholphin.ui.components.RankGap),
        )
        DoorPoster(
            item = item,
            width = width,
            showName = showName,
            onClick = onClick,
            onFocus = onFocus,
            stripes = stripes,
        )
    }
}

/** The tile at the end of a row that opens the whole list */
@Composable
fun SeeAllTile(
    width: Dp,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    // DT7 (calm): a thin grey outline with the page colour inside and grey words, instead of a solid grey block. The remote
    // still lights it up with the white ring like any poster.
    val calm = GlowfinTheme.calm
    var lit by remember { mutableStateOf(false) }
    val words = if (calm && !lit) BenflixColors.Soft else BenflixColors.Text
    Surface(
        onClick = onClick,
        shape = ClickableSurfaceDefaults.shape(PosterShape),
        colors =
            ClickableSurfaceDefaults.colors(
                containerColor = if (calm) Glowfin.Ink else BenflixColors.Raised,
                contentColor = words,
                focusedContainerColor = if (calm) Glowfin.Ink else BenflixColors.FocusRow,
                focusedContentColor = BenflixColors.Text,
            ),
        border =
            if (calm) {
                ClickableSurfaceDefaults.border(
                    border = Border(border = BorderStroke(1.dp, Color.White.copy(alpha = .22f)), shape = PosterShape),
                    focusedBorder =
                        Border(
                            border = BorderStroke(3.dp, BenflixColors.Outline),
                            inset =
                                com.github.damontecres.wholphin.ui.theme
                                    .calmRingInset(),
                            shape = PosterShape,
                        ),
                )
            } else {
                doorFocusBorder()
            },
        scale = ClickableSurfaceDefaults.scale(focusedScale = 1f),
        modifier = modifier.size(width, width / POSTER_RATIO).onFocusChanged { lit = it.isFocused },
    ) {
        Column(
            verticalArrangement = Arrangement.Center,
            horizontalAlignment = Alignment.CenterHorizontally,
            modifier = Modifier.fillMaxSize(),
        ) {
            BenflixIconImage(BenflixIcon.ARROW, color = words, size = 26.dp)
            Text(
                text = "See all",
                color = words,
                fontSize = BenflixType.body,
                fontWeight = FontWeight.Medium,
                modifier = Modifier.padding(top = 8.dp),
            )
        }
    }
}

/** A dark "Browse by" tile with its name (approved gb-tiles) */
@Composable
fun BrowseTile(
    title: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    big: Boolean = false,
) {
    val shape = BenflixShapes.Card
    Surface(
        onClick = onClick,
        shape = ClickableSurfaceDefaults.shape(shape),
        colors =
            ClickableSurfaceDefaults.colors(
                containerColor = BenflixColors.Raised,
                contentColor = BenflixColors.Text,
                focusedContainerColor = BenflixColors.FocusRow,
                focusedContentColor = BenflixColors.Text,
            ),
        border = doorFocusBorder(shape),
        scale = ClickableSurfaceDefaults.scale(focusedScale = 1f),
        modifier = modifier.height(if (big) 96.dp else 76.dp),
    ) {
        Box(Modifier.fillMaxSize().padding(horizontal = 16.dp), contentAlignment = Alignment.CenterStart) {
            Text(
                text = title,
                color = BenflixColors.Text,
                fontSize = if (big) BenflixType.rowName else BenflixType.lead,
                fontWeight = FontWeight.SemiBold,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}
