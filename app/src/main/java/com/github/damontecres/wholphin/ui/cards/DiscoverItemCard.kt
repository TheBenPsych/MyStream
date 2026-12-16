package com.github.damontecres.wholphin.ui.cards

import androidx.compose.animation.core.animateDpAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.tv.material3.Card
import androidx.tv.material3.CardDefaults
import androidx.tv.material3.MaterialTheme
import androidx.tv.material3.Text
import com.github.damontecres.wholphin.R
import com.github.damontecres.wholphin.data.model.DiscoverItem
import com.github.damontecres.wholphin.data.model.SeerrAvailability
import com.github.damontecres.wholphin.services.CantFindBlocked
import com.github.damontecres.wholphin.ui.AppColors
import com.github.damontecres.wholphin.ui.AspectRatios
import com.github.damontecres.wholphin.ui.Cards
import com.github.damontecres.wholphin.ui.FontAwesome
import com.github.damontecres.wholphin.ui.PreviewTvSpec
import com.github.damontecres.wholphin.ui.detail.discover.AdultContentFlags
import com.github.damontecres.wholphin.ui.discover.CantFindStrip
import com.github.damontecres.wholphin.ui.enableMarquee
import com.github.damontecres.wholphin.ui.theme.BenflixColors
import com.github.damontecres.wholphin.ui.theme.BenflixShapes
import com.github.damontecres.wholphin.ui.theme.BenflixType
import com.github.damontecres.wholphin.ui.theme.WholphinTheme
import com.github.damontecres.wholphin.ui.theme.coverCardBorder
import com.github.damontecres.wholphin.ui.theme.glowFocus
import kotlinx.coroutines.delay

@Composable
fun DiscoverItemCard(
    item: DiscoverItem?,
    onClick: () -> Unit,
    onLongClick: () -> Unit,
    modifier: Modifier = Modifier,
    showOverlay: Boolean = true,
    interactionSource: MutableInteractionSource = remember { MutableInteractionSource() },
    width: Dp = Cards.height2x3 * AspectRatios.TALL,
    // Benflix: a small note pinned to the bottom of the poster, like a release date
    cornerNote: String? = null,
    // Benflix: replaces the year line under the card, like "2024 · IMDb 7.8"
    subtitleOverride: String? = null,
    // Benflix: show the red "Adult content" strip (only the Requests page turns this on)
    showAdultBanner: Boolean = false,
) {
    val focused by interactionSource.collectIsFocusedAsState()
    var focusedAfterDelay by remember { mutableStateOf(false) }

    val hideOverlayDelay = 500L
    if (focused) {
        LaunchedEffect(Unit) {
            delay(hideOverlayDelay)
            if (focused) {
                focusedAfterDelay = true
            } else {
                focusedAfterDelay = false
            }
        }
    } else {
        focusedAfterDelay = false
    }
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(4.dp),
        modifier = modifier.size(width, Dp.Unspecified),
    ) {
        Card(
            modifier =
                Modifier
                    .glowFocus(cover = true)
                    .size(width, Dp.Unspecified)
                    .aspectRatio(AspectRatios.TALL),
            onClick = onClick,
            onLongClick = onLongClick,
            interactionSource = interactionSource,
            colors =
                CardDefaults.colors(
                    containerColor = Color.Transparent,
                ),
            // Benflix redesign: a white outline when focused, no growing (like every other poster)
            shape =
                CardDefaults.shape(
                    BenflixShapes.Card,
                ),
            scale = CardDefaults.scale(focusedScale = 1f),
            border =
                coverCardBorder(
                    CardDefaults.border(
                        focusedBorder =
                            androidx.tv.material3.Border(
                                border =
                                    androidx.compose.foundation.BorderStroke(
                                        3.dp,
                                        com.github.damontecres.wholphin.ui.theme.BenflixColors.Focus,
                                    ),
                                shape =
                                    BenflixShapes.Card,
                            ),
                    ),
                ),
        ) {
            Box(
                modifier =
                    Modifier
                        .fillMaxSize(),
            ) {
                ItemCardImage(
                    imageUrl = item?.posterUrl,
                    name = item?.title,
                    showOverlay = false,
                    favorite = false,
                    watched = false,
                    unwatchedCount = 0,
                    watchedPercent = null,
                    numberOfVersions = -1,
                    useFallbackText = false,
                    contentScale = ContentScale.FillBounds,
                    modifier =
                        Modifier
                            .fillMaxSize(),
                )
                // Benflix: the request status as one small word badge in the top-left corner,
                // the same style as every other card (Ben's pick, 2026-11-02)
                val status =
                    when (item?.availability) {
                        SeerrAvailability.PENDING,
                        SeerrAvailability.PROCESSING,
                        -> {
                            stringResource(R.string.badge_requested) to Color(0xFFA16207)
                        }

                        SeerrAvailability.PARTIALLY_AVAILABLE -> {
                            stringResource(R.string.badge_some_on_benflix) to AppColors.Discover.Green
                        }

                        SeerrAvailability.AVAILABLE -> {
                            stringResource(R.string.badge_on_benflix) to AppColors.Discover.Green
                        }

                        else -> {
                            null
                        }
                    }
                if (status != null) {
                    CardBadge(
                        text = status.first,
                        background = status.second,
                        modifier =
                            Modifier
                                .align(Alignment.TopStart)
                                .padding(6.dp),
                    )
                }
                // Benflix: red "ADULT CONTENT" strip across the bottom for porn, hentai, softcore or erotica,
                // once the title's details have been looked up. Requests page only (Ben asked, 2026-11-02)
                val adultFlags by AdultContentFlags.flagged.collectAsState()
                val adult = showAdultBanner && item != null && "${item.type.name}-${item.id}" in adultFlags
                // Benflix: orange "COULDN'T FIND" strip, also Requests page only
                val cantFindKeys by CantFindBlocked.keys.collectAsState()
                val cantFind = showAdultBanner && item != null && "${item.type.name}-${item.id}" in cantFindKeys
                if (adult) {
                    AdultContentBanner(modifier = Modifier.align(Alignment.BottomCenter))
                } else if (cantFind) {
                    CantFindStrip(modifier = Modifier.align(Alignment.BottomCenter))
                }
                if (cornerNote != null) {
                    CardBadge(
                        text = cornerNote,
                        background = Color.Black.copy(alpha = .75f),
                        modifier =
                            Modifier
                                .align(Alignment.BottomStart)
                                .padding(start = 6.dp, end = 6.dp, bottom = if (adult || cantFind) 24.dp else 6.dp),
                    )
                }
            }
        }
        SlidingCardText(focused) {
            Text(
                text = item?.title ?: "",
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                textAlign = TextAlign.Center,
                style = MaterialTheme.typography.bodyMedium,
                fontWeight = FontWeight.Medium,
                modifier =
                    Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 4.dp)
                        .enableMarquee(focusedAfterDelay),
            )
            Text(
                text = subtitleOverride ?: item?.releaseDate?.year?.toString() ?: "",
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                textAlign = TextAlign.Center,
                style = MaterialTheme.typography.bodySmall,
                fontWeight = FontWeight.Normal,
                modifier =
                    Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 4.dp)
                        .enableMarquee(focusedAfterDelay),
            )
        }
    }
}

/**
 * Benflix: a red strip across the bottom of a poster for adult content (porn, hentai, softcore, erotica).
 * [short] says just "ADULT" for small thumbnails.
 */
@Composable
fun AdultContentBanner(
    modifier: Modifier = Modifier,
    short: Boolean = false,
) {
    Text(
        text = if (short) "ADULT" else "ADULT CONTENT",
        fontSize = BenflixType.tag,
        fontWeight = FontWeight.Medium,
        letterSpacing = .5.sp,
        color = Color.White,
        maxLines = 1,
        softWrap = false,
        overflow = TextOverflow.Clip,
        textAlign = TextAlign.Center,
        modifier =
            modifier
                .fillMaxWidth()
                .background(Color(0xFFB3261E).copy(alpha = .92f))
                .padding(vertical = if (short) 2.dp else 4.dp),
    )
}

@Composable
fun PendingIndicator(modifier: Modifier = Modifier) {
    Box(
        modifier =
            modifier
                .padding(4.dp)
                .border(
                    width = .5.dp,
                    color = AppColors.Discover.Yellow,
                    shape = CircleShape,
                ).background(
                    color = BenflixColors.Soft,
                    shape = CircleShape,
                ).size(16.dp),
    ) {
        Text(
            text = stringResource(R.string.fa_bell),
            fontFamily = FontAwesome,
            fontSize = 10.sp,
            color = AppColors.Discover.Yellow,
            modifier = Modifier.align(Alignment.Center),
        )
    }
}

@Composable
fun AvailableIndicator(modifier: Modifier = Modifier) {
    Box(
        modifier =
            modifier
                .padding(4.dp)
                .border(
                    width = .5.dp,
                    color = Color.White,
                    shape = CircleShape,
                ).background(
                    color = AppColors.Discover.Green.copy(alpha = .85f),
                    shape = CircleShape,
                ).size(16.dp),
    ) {
        Text(
            text = stringResource(R.string.fa_check),
            fontFamily = FontAwesome,
            fontSize = 10.sp,
            color = Color.White,
            modifier = Modifier.align(Alignment.Center),
        )
    }
}

@Composable
fun PartiallyAvailableIndicator(modifier: Modifier = Modifier) {
    Box(
        modifier =
            modifier
                .padding(4.dp)
                .border(
                    width = .5.dp,
                    color = Color.White,
                    shape = CircleShape,
                ).background(
                    color = AppColors.Discover.Green.copy(alpha = .85f),
                    shape = CircleShape,
                ).size(16.dp),
    ) {
        Box(
            modifier =
                Modifier
                    .align(Alignment.Center)
                    .size(width = 10.dp, height = 2.dp)
                    .background(
                        color = Color.White,
                        shape = CircleShape,
                    ),
        )
    }
}

@Composable
fun BlocklistedIndicator(modifier: Modifier = Modifier) {
    Box(
        modifier =
            modifier
                .padding(4.dp)
                .border(
                    width = .5.dp,
                    color = Color.White,
                    shape = CircleShape,
                ).background(
                    color = AppColors.Discover.Red.copy(alpha = .85f),
                    shape = CircleShape,
                ).size(16.dp),
    ) {
        Text(
            text = stringResource(R.string.fa_xmark),
            fontFamily = FontAwesome,
            fontSize = 10.sp,
            color = Color.White,
            modifier = Modifier.align(Alignment.Center),
        )
    }
}

@PreviewTvSpec
@Composable
private fun Preview() {
    WholphinTheme {
        Column {
            PendingIndicator()
            AvailableIndicator()
            PartiallyAvailableIndicator()
            BlocklistedIndicator()
        }
    }
}
