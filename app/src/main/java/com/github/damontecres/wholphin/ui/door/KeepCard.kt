package com.github.damontecres.wholphin.ui.door

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.layout.onPlaced
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.tv.material3.ClickableSurfaceDefaults
import androidx.tv.material3.LocalContentColor
import androidx.tv.material3.Text
import com.github.damontecres.wholphin.data.model.BaseItem
import com.github.damontecres.wholphin.ui.LocalImageUrlService
import com.github.damontecres.wholphin.ui.cards.CardPicture
import com.github.damontecres.wholphin.ui.cards.doorColor
import com.github.damontecres.wholphin.ui.components.BenflixIcon
import com.github.damontecres.wholphin.ui.components.BenflixIconImage
import com.github.damontecres.wholphin.ui.components.LocalHoldAnchor
import com.github.damontecres.wholphin.ui.components.PosterHoldMenu
import com.github.damontecres.wholphin.ui.components.PosterPlace
import com.github.damontecres.wholphin.ui.discover.litWhite
import com.github.damontecres.wholphin.ui.nav.playButtonPlays
import com.github.damontecres.wholphin.ui.theme.BenflixShapes
import com.github.damontecres.wholphin.ui.theme.BenflixType
import com.github.damontecres.wholphin.ui.theme.BenflixWeight
import com.github.damontecres.wholphin.ui.theme.Glowfin
import com.github.damontecres.wholphin.ui.util.Surface
import org.jellyfin.sdk.model.api.BaseItemKind
import org.jellyfin.sdk.model.api.ImageType
import org.jellyfin.sdk.model.extensions.ticks

/*
 * Keep watching, New episodes for you and Up next (Ben 2026-12-28): cards with the cover on the left and the words beside
 * it, the same as Keep reading in Books. They were wide pictures, and the top of the page then showed the same picture a
 * second time. The card the remote is on is white with dark words. Kids keeps its tall covers.
 */

/** The size of a wide picture (episodes on a show's page): 16 by 9 */
val WIDE_CARD_WIDTH = 232.dp

/** A Keep watching card on a TV */
internal val KEEP_CARD_WIDTH = 268.dp
internal val KEEP_CARD_HEIGHT = 126.dp

/** "S2 · E5" for an episode, nothing for anything else */
private fun wideCardWhere(item: BaseItem): String =
    if (item.type == BaseItemKind.EPISODE) {
        val d = item.data
        listOfNotNull(d.parentIndexNumber?.let { "S$it" }, d.indexNumber?.let { "E$it" }).joinToString(" · ")
    } else {
        ""
    }

/** "S2 · E5 · 14 min left", "S2 · E5" for an episode not started, or "40 min left" for a film */
internal fun wideCardLine(item: BaseItem): String? {
    val where = wideCardWhere(item)
    val left = if (item.progress() != null) doorTimeLeft(item) else null
    return listOfNotNull(where.takeIf { it.isNotEmpty() }, left).joinToString(" · ").takeIf { it.isNotEmpty() }
}

/** The two lines under a card's name: "S1 · E6" and "22 min left", or "Movie" and "1 h 5 min left" */
internal fun keepCardLines(
    item: BaseItem,
    /** Said instead: "S1 · E7 · Today" in New episodes for you, "After Night Ferry" on the pick in Keep watching */
    note: String? = null,
): List<String> {
    val where = wideCardWhere(item)
    val length =
        item.data.runTimeTicks
            ?.ticks
            ?.let(::lengthText)
    if (note != null) {
        val words = note.removePrefix("$where · ")
        return if (words == note) listOf(note, "Start something new") else listOf(where, listOfNotNull(words, length).joinToString(" · "))
    }
    return when {
        item.progress() != null -> {
            listOfNotNull(where.ifEmpty { "Movie" }, doorTimeLeft(item))
        }

        item.type == BaseItemKind.EPISODE -> {
            listOfNotNull(
                where.ifEmpty { null },
                listOfNotNull("Next episode", length).joinToString(" · "),
            )
        }

        else -> {
            listOfNotNull(length)
        }
    }
}

@Composable
internal fun KeepCard(
    item: BaseItem,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    onFocus: (() -> Unit)? = null,
    height: Dp = KEEP_CARD_HEIGHT,
    note: String? = null,
    /** Phones: a round button that starts it at once (a tap anywhere else opens the title) */
    onPlay: (() -> Unit)? = null,
) {
    // Holding the card (OK on TV) opens the same menu as a cover, beside the card
    var timesHeld by remember(item.id) { mutableIntStateOf(0) }
    val place = remember { PosterPlace() }
    if (timesHeld > 0) {
        CompositionLocalProvider(LocalHoldAnchor provides place) { PosterHoldMenu(item, timesHeld) }
    }
    Surface(
        onClick = onClick,
        onLongClick = { timesHeld += 1 },
        shape = ClickableSurfaceDefaults.shape(BenflixShapes.Panel),
        colors = litWhite(),
        scale = ClickableSurfaceDefaults.scale(focusedScale = 1f),
        modifier =
            modifier
                .playButtonPlays(item)
                .onPlaced { place.coordinates = it }
                .height(height)
                .onFocusChanged { if (it.isFocused) onFocus?.invoke() },
    ) {
        val ink = LocalContentColor.current
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(14.dp),
            modifier = Modifier.fillMaxSize().padding(PAD),
        ) {
            KeepCover(item, height - PAD * 2)
            Column(Modifier.weight(1f)) {
                Text(
                    text = item.title.orEmpty(),
                    fontSize = BenflixType.lead,
                    lineHeight = BenflixType.lead * NAME_LINE,
                    fontWeight = BenflixWeight.Press,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.padding(bottom = 3.dp),
                )
                val lines = remember(item, note) { keepCardLines(item, note) }
                (if (onPlay != null) listOf(lines.joinToString(" · ")) else lines).forEach { words ->
                    Text(
                        text = words,
                        color = ink.copy(alpha = QUIET),
                        fontSize = BenflixType.small,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                val progress = remember(item) { item.progress() }
                if (progress != null) KeepBar(progress, ink)
            }
            if (onPlay != null) PlayRound(onPlay)
        }
    }
}

@Composable
private fun KeepCover(
    item: BaseItem,
    tall: Dp,
) {
    val images = LocalImageUrlService.current
    val density = LocalDensity.current
    val url =
        remember(item.id, tall) {
            images.getItemImageUrl(
                item,
                ImageType.PRIMARY,
                fillHeight = with(density) { tall.roundToPx() },
                useSeriesForPrimary = true,
            )
        }
    CardPicture(
        model = url,
        name = item.title.orEmpty(),
        door = item.doorColor(),
        small = true,
        modifier = Modifier.height(tall).aspectRatio(POSTER_RATIO).clip(BenflixShapes.Small),
    )
}

@Composable
private fun KeepBar(
    progress: Float,
    ink: Color,
) {
    Box(
        Modifier
            .padding(top = 9.dp)
            .fillMaxWidth()
            .height(4.dp)
            .clip(BenflixShapes.Round)
            .background(ink.copy(alpha = TRACK)),
    ) {
        Box(
            Modifier
                .fillMaxWidth(progress.coerceIn(LEAST_BAR, 1f))
                .fillMaxHeight()
                // (a darker aqua on the white card, so it can be seen)
                .background(if (ink == Glowfin.Ink) lerp(Glowfin.Aqua, Glowfin.Ink, DARKER) else Glowfin.Aqua),
        )
    }
}

@Composable
private fun PlayRound(onPlay: () -> Unit) {
    Surface(
        onClick = onPlay,
        shape = ClickableSurfaceDefaults.shape(CircleShape),
        colors =
            ClickableSurfaceDefaults.colors(
                containerColor = Color.White,
                contentColor = Glowfin.Ink,
                focusedContainerColor = Color.White,
                focusedContentColor = Glowfin.Ink,
                pressedContainerColor = Color.White,
                pressedContentColor = Glowfin.Ink,
            ),
        scale = ClickableSurfaceDefaults.scale(focusedScale = 1f),
        modifier = Modifier.size(44.dp),
    ) {
        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            BenflixIconImage(BenflixIcon.PLAY, color = Glowfin.Ink, size = 18.dp)
        }
    }
}

private val PAD = 10.dp
private const val NAME_LINE = 1.2f
private const val QUIET = .72f
private const val TRACK = .22f
private const val LEAST_BAR = .03f
private const val DARKER = .35f
