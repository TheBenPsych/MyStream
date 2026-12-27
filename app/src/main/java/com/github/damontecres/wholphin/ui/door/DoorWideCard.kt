package com.github.damontecres.wholphin.ui.door

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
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
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.onPlaced
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.tv.material3.ClickableSurfaceDefaults
import androidx.tv.material3.Text
import com.github.damontecres.wholphin.data.model.BaseItem
import com.github.damontecres.wholphin.ui.LocalImageUrlService
import com.github.damontecres.wholphin.ui.cards.CardPicture
import com.github.damontecres.wholphin.ui.cards.doorColor
import com.github.damontecres.wholphin.ui.components.LocalHoldAnchor
import com.github.damontecres.wholphin.ui.components.PosterHoldMenu
import com.github.damontecres.wholphin.ui.components.PosterPlace
import com.github.damontecres.wholphin.ui.nav.playButtonPlays
import com.github.damontecres.wholphin.ui.theme.BenflixColors
import com.github.damontecres.wholphin.ui.theme.BenflixShapes
import com.github.damontecres.wholphin.ui.theme.BenflixType
import com.github.damontecres.wholphin.ui.theme.BenflixWeight
import com.github.damontecres.wholphin.ui.theme.Glowfin
import com.github.damontecres.wholphin.ui.theme.GlowfinTheme
import com.github.damontecres.wholphin.ui.theme.focusStripes
import com.github.damontecres.wholphin.ui.theme.glowFocus
import com.github.damontecres.wholphin.ui.util.Surface
import org.jellyfin.sdk.model.api.BaseItemKind
import org.jellyfin.sdk.model.api.ImageType

/*
 * Glowfin Finish W1 (Ben 2026-12-15): Keep watching and Up next are wide cards (TV, phones and tablets; Kids keeps
 * its tall covers), so the two rows you come back
 * to most stand out from the rows of tall covers. The picture is the show's own background wallpaper (a film's own
 * for a film), never the episode's still, and the main profile can change it: hold the card, "Change the wide
 * picture". The name, the episode and how far you are sit inside the card, so nothing is written under it.
 * One picture loaded at the card's own size, one painted shade for the words. Nothing moves or grows.
 */

/** The wide card's size on TV: 16 by 9, a little shorter than a tall cover so the next row shows more */
val WIDE_CARD_WIDTH = 232.dp
val WIDE_CARD_HEIGHT = 130.dp

/** The wide picture's own version tag (it changes when the picture is changed, so the new one loads) */
private fun BaseItem.wideTag(): String? =
    if (type == BaseItemKind.EPISODE || type == BaseItemKind.SEASON) {
        data.parentBackdropImageTags?.firstOrNull()
    } else {
        data.backdropImageTags?.firstOrNull()
    }

/** "S2 · E5 · 14 min left", "S2 · E5" for an episode not started, or "40 min left" for a film */
internal fun wideCardLine(item: BaseItem): String? {
    val where =
        if (item.type == BaseItemKind.EPISODE) {
            val d = item.data
            listOfNotNull(d.parentIndexNumber?.let { "S$it" }, d.indexNumber?.let { "E$it" }).joinToString(" · ")
        } else {
            ""
        }
    val left = if (item.progress() != null) doorTimeLeft(item) else null
    return listOfNotNull(where.takeIf { it.isNotEmpty() }, left).joinToString(" · ").takeIf { it.isNotEmpty() }
}

@Composable
fun DoorWideCard(
    item: BaseItem,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    onFocus: (() -> Unit)? = null,
    /** The logo stripes under the card while the remote is on it (only where the row keeps room for them) */
    stripes: Boolean = false,
    /** The card's size: the TV's own unless the page gives one (phones show one card and a bit of the next) */
    width: Dp = WIDE_CARD_WIDTH,
    height: Dp = WIDE_CARD_HEIGHT,
    /** Said under the name instead of the usual "S2 · E5 · 14 min left" ("S1 · E7 · Today" in New episodes for you) */
    note: String? = null,
) {
    var focused by remember { mutableStateOf(false) }
    val imageUrlService = LocalImageUrlService.current
    val density = LocalDensity.current
    val tag = item.wideTag()
    val url =
        remember(item.id, tag, height) {
            val pixels = with(density) { height.roundToPx() }
            if (tag != null) {
                imageUrlService.getItemImageUrl(item, ImageType.BACKDROP, fillHeight = pixels)
            } else {
                // No wallpaper: the cover stands on the left instead (see below)
                imageUrlService.getItemImageUrl(item, ImageType.PRIMARY, fillHeight = pixels, useSeriesForPrimary = true)
            }
        }
    val name = item.title.orEmpty()
    val line = note ?: remember(item) { wideCardLine(item) }
    // Better rows (Ben 2026-12-26): a brand new episode says so here, where it has no row of its own (Anime)
    val fresh = remember(item, note) { note == null && WatchingOrder.isNew(item, java.time.LocalDate.now()) }
    val progress = remember(item, note) { if (note == null) item.progress() else null }
    val shape = BenflixShapes.Card
    // Holding the card (OK on TV) opens the same menu as a cover, beside the card
    var timesHeld by remember(item.id) { mutableIntStateOf(0) }
    val place = remember { PosterPlace() }
    if (timesHeld > 0) {
        CompositionLocalProvider(LocalHoldAnchor provides place) { PosterHoldMenu(item, timesHeld) }
    }
    Surface(
        onClick = onClick,
        onLongClick = { timesHeld += 1 },
        shape = ClickableSurfaceDefaults.shape(shape),
        colors =
            ClickableSurfaceDefaults.colors(
                containerColor = BenflixColors.Raised,
                focusedContainerColor = BenflixColors.Raised,
                pressedContainerColor = BenflixColors.Raised,
            ),
        // Jellyfin feel J3: on the calm look the frame, shadow and small lift fade on together (see DoorPoster)
        border = if (GlowfinTheme.calm) ClickableSurfaceDefaults.border() else doorFocusBorder(shape),
        scale = ClickableSurfaceDefaults.scale(focusedScale = 1f),
        modifier =
            modifier
                .playButtonPlays(item)
                .then(if (GlowfinTheme.calm) Modifier.glowFocus(shape, cover = true) else Modifier)
                .onPlaced { place.coordinates = it }
                .size(width, height)
                .then(if (stripes) Modifier.focusStripes { focused } else Modifier)
                .onFocusChanged {
                    focused = it.isFocused
                    if (it.isFocused) onFocus?.invoke()
                },
    ) {
        Box(Modifier.fillMaxSize()) {
            if (tag != null) {
                // (no name passed: the card's own words below already say it, so a failed picture stays a plain dark card)
                CardPicture(model = url, name = "", door = item.doorColor(), modifier = Modifier.fillMaxSize())
            } else {
                // No wallpaper for this title: its cover stands whole on the left and the rest of the card is a
                // soft wash of the title's own colour, so the card is never a stretched cover
                val door = item.doorColor()
                Row(
                    Modifier.fillMaxSize().drawWithCache {
                        val wash = Brush.horizontalGradient(0f to door.copy(alpha = .28f), 1f to door.copy(alpha = .06f))
                        onDrawBehind { drawRect(wash) }
                    },
                ) {
                    CardPicture(
                        model = url,
                        name = "",
                        door = door,
                        small = true,
                        modifier = Modifier.fillMaxHeight().aspectRatio(POSTER_RATIO),
                    )
                }
            }
            // The words sit on one painted shade along the bottom of the card
            Column(
                modifier =
                    Modifier
                        .align(Alignment.BottomStart)
                        .fillMaxWidth()
                        .drawWithCache {
                            val shade =
                                Brush.verticalGradient(
                                    0f to Color.Transparent,
                                    .45f to Color.Black.copy(alpha = .6f),
                                    1f to Color.Black.copy(alpha = .86f),
                                )
                            onDrawBehind { drawRect(shade) }
                        }.padding(
                            start = if (tag == null) height * POSTER_RATIO + 10.dp else 10.dp,
                            end = 10.dp,
                            top = 26.dp,
                            bottom = if (progress != null) 16.dp else 9.dp,
                        ),
            ) {
                Text(
                    text = name,
                    color = BenflixColors.Text,
                    fontSize = BenflixType.small,
                    fontWeight = BenflixWeight.Press,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                if (line != null) {
                    Text(
                        text =
                            buildAnnotatedString {
                                if (fresh) {
                                    withStyle(SpanStyle(color = Glowfin.Aqua)) { append("New episode") }
                                    append(" · ")
                                }
                                append(line)
                            },
                        color = BenflixColors.Soft,
                        fontSize = BenflixType.tag,
                        fontWeight = BenflixWeight.Read,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
            if (progress != null) {
                Box(
                    Modifier
                        .align(Alignment.BottomStart)
                        .padding(start = 10.dp, end = 10.dp, bottom = 8.dp)
                        .fillMaxWidth()
                        .height(4.dp)
                        .clip(BenflixShapes.Small)
                        .background(Color.Black.copy(alpha = .6f)),
                ) {
                    Box(
                        Modifier
                            .fillMaxWidth(progress)
                            .height(4.dp)
                            .background(if (GlowfinTheme.calm) Glowfin.Aqua else BenflixColors.Text),
                    )
                }
            }
        }
    }
}
