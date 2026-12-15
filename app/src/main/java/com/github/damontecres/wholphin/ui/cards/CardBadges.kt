package com.github.damontecres.wholphin.ui.cards

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.tv.material3.LocalTextStyle
import androidx.tv.material3.Text
import com.github.damontecres.wholphin.R
import com.github.damontecres.wholphin.data.model.BaseItem
import com.github.damontecres.wholphin.services.AniListFacts
import com.github.damontecres.wholphin.services.NewSeasonBack
import com.github.damontecres.wholphin.ui.Cards
import com.github.damontecres.wholphin.ui.FontAwesome
import com.github.damontecres.wholphin.ui.theme.BenflixColors
import com.github.damontecres.wholphin.ui.theme.BenflixShapes
import com.github.damontecres.wholphin.ui.theme.BenflixType
import com.github.damontecres.wholphin.ui.theme.GlowfinTheme
import com.github.damontecres.wholphin.ui.touch.rememberIsTv
import org.jellyfin.sdk.model.api.BaseItemKind
import java.time.LocalDateTime

/*
 * Benflix card badges, all in one place so every card looks the same.
 * Picked by Ben (2026-11-02): one word badge per card in the top-left corner,
 * a small white tick for watched, a red bar for part-watched. No heart, no counts.
 */

private const val NEW_DAYS = 7L

/**
 * The one word badge a card shows in its top-left corner, or nothing.
 * "New episode" / "New" wins; otherwise a rating reason like "TOP RATED".
 * On TV the rating only shows on the tile you're on, so rows stay calm.
 */
@Composable
fun CardWordBadge(
    item: BaseItem?,
    focused: Boolean,
    modifier: Modifier = Modifier,
) {
    if (item == null) return
    val isTv = rememberIsTv()
    // Benflix "Your show is back": a show you finished got a new season this week
    // Benflix "Part 2 is here": the next movie in a set you've started just arrived
    val sequel =
        remember(item) {
            com.github.damontecres.wholphin.services.SequelArrived
                .label(item)
        }
    if (sequel != null) {
        CardBadge(
            text = sequel,
            background = BenflixColors.Text,
            textColor = BenflixColors.Tray,
            modifier = modifier,
        )
        return
    }
    val newSeason = remember(item) { NewSeasonBack.has(item) }
    if (newSeason) {
        CardBadge(
            text = "NEW SEASON",
            background = BenflixColors.Text,
            textColor = BenflixColors.Tray,
            modifier = modifier,
        )
        return
    }
    val isNew = remember(item) { item.isNew }
    if (isNew) {
        // The same short white NEW pill as the Movies and Shows pages (the longer word didn't fit small posters)
        CardBadge(
            text = stringResource(R.string.new_badge),
            background = BenflixColors.Text,
            textColor = BenflixColors.Tray,
            modifier = modifier,
        )
        return
    }
    val reason = remember(item) { item.reasonTag() }
    if (reason != null && (!isTv || focused)) {
        CardBadge(text = reason, modifier = modifier)
    }
}

/**
 * Benflix: an anime's fan genres from AniList, like "Isekai · Shounen", along the bottom of its card,
 * so it's easier to pick. On TV only on the tile you're on, like the rating badge; on phones always.
 */
@Composable
fun CardAnimeTags(
    item: BaseItem?,
    focused: Boolean,
    modifier: Modifier = Modifier,
) {
    if (item == null || (item.type != BaseItemKind.SERIES && item.type != BaseItemKind.MOVIE)) return
    val isTv = rememberIsTv()
    if (isTv && !focused) return
    val facts by AniListFacts.cards.collectAsState()
    val tags = facts[item.id]?.cardTags(if (isTv) 3 else 2).orEmpty()
    if (tags.isEmpty()) return
    Text(
        text = tags.joinToString(" · "),
        fontSize = BenflixType.tag,
        fontWeight = FontWeight.Medium,
        color = Color.White,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
        modifier =
            modifier
                .background(Color.Black.copy(alpha = .78f), BenflixShapes.Small)
                .padding(horizontal = 6.dp, vertical = 2.dp),
    )
}

/** A small white tick (no circle) for something you've finished */
@Composable
fun CardWatchedTick(modifier: Modifier = Modifier) {
    val fill = GlowfinTheme.pieces.tickFill
    if (fill != null) {
        // A theme's tick in a filled circle (Classic)
        Box(contentAlignment = Alignment.Center, modifier = modifier.padding(2.dp).size(20.dp).background(fill, CircleShape)) {
            Text(
                text = stringResource(R.string.fa_check),
                fontFamily = FontAwesome,
                fontSize = 11.sp,
                color = GlowfinTheme.look.onAccent,
            )
        }
        return
    }
    Text(
        text = stringResource(R.string.fa_check),
        fontFamily = FontAwesome,
        fontSize = 14.sp,
        color = Color.White,
        style = LocalTextStyle.current.copy(shadow = Shadow(color = Color.Black, blurRadius = 6f)),
        modifier = modifier.padding(2.dp),
    )
}

/** A theme's dark track behind a card's part-watched line (Classic), so the bottom edge reads as one bar */
@Composable
fun BoxScope.CardProgressTrack() {
    if (!GlowfinTheme.pieces.progressTrack) return
    Box(
        Modifier
            .align(Alignment.BottomStart)
            .fillMaxWidth()
            .height(Cards.playedPercentHeight)
            .background(Color.Black.copy(alpha = .6f)),
    )
}

/**
 * One small badge in a card's top-left corner. Every badge uses this so they all look the same.
 */
@Composable
fun CardBadge(
    text: String,
    modifier: Modifier = Modifier,
    background: Color = Color.Black.copy(alpha = .78f),
    textColor: Color = Color.White,
) = Text(
    text = text,
    fontSize = BenflixType.tag,
    fontWeight = FontWeight.Medium,
    letterSpacing = .5.sp,
    color = textColor,
    maxLines = 1,
    overflow = TextOverflow.Ellipsis,
    modifier =
        modifier
            .background(background, BenflixShapes.Small)
            .padding(horizontal = 6.dp, vertical = 2.dp),
)

/**
 * Whether to show a "New" badge: a series with unwatched episodes added recently,
 * or an unwatched episode added recently
 */
private val BaseItem.isNew: Boolean
    get() {
        val cutoff = LocalDateTime.now().minusDays(NEW_DAYS)
        return when (type) {
            BaseItemKind.SERIES -> {
                (data.userData?.unplayedItemCount ?: 0) > 0 &&
                    data.dateLastMediaAdded?.isAfter(cutoff) == true
            }

            BaseItemKind.EPISODE -> {
                data.userData?.played != true && data.dateCreated?.isAfter(cutoff) == true
            }

            else -> {
                false
            }
        }
    }

/**
 * A short reason tag for a tile, like "CRITICS 94%" or "TOP RATED", or null when nothing stands out.
 */
private fun BaseItem.reasonTag(): String? {
    if (type != BaseItemKind.MOVIE && type != BaseItemKind.SERIES) return null
    val critic = data.criticRating?.toInt()
    val community = data.communityRating
    val year = data.productionYear
    val thisYear =
        java.time.Year
            .now()
            .value
    return when {
        critic != null && critic >= 90 -> "CRITICS $critic%"
        community != null && community >= 8.0f -> "TOP RATED"
        year != null && year <= thisYear - 25 && community != null && community >= 7.3f -> "CLASSIC"
        else -> null
    }
}
