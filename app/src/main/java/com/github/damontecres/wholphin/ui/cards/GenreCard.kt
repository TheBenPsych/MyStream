package com.github.damontecres.wholphin.ui.cards

import androidx.compose.foundation.background
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.tv.material3.Card
import androidx.tv.material3.CardDefaults
import androidx.tv.material3.MaterialTheme
import androidx.tv.material3.Text
import coil3.compose.AsyncImage
import coil3.request.ImageRequest
import coil3.request.crossfade
import com.github.damontecres.wholphin.ui.AspectRatios
import com.github.damontecres.wholphin.ui.Cards
import com.github.damontecres.wholphin.ui.PreviewTvSpec
import com.github.damontecres.wholphin.ui.components.Genre
import com.github.damontecres.wholphin.ui.setup.rememberIdColor
import com.github.damontecres.wholphin.ui.theme.BenflixColors
import com.github.damontecres.wholphin.ui.theme.BenflixShapes
import com.github.damontecres.wholphin.ui.theme.BenflixType
import com.github.damontecres.wholphin.ui.theme.KidsLook
import com.github.damontecres.wholphin.ui.theme.WholphinTheme
import com.github.damontecres.wholphin.ui.theme.glowFocus
import java.util.UUID

@Composable
fun GenreCard(
    genre: Genre?,
    onClick: () -> Unit,
    onLongClick: () -> Unit,
    modifier: Modifier = Modifier,
    interactionSource: MutableInteractionSource = remember { MutableInteractionSource() },
) = GenreCard(
    genreId = genre?.id,
    name = genre?.name,
    imageUrl = genre?.imageUrl,
    onClick = onClick,
    onLongClick = onLongClick,
    modifier = modifier,
    interactionSource = interactionSource,
)

@Composable
fun GenreCard(
    genreId: UUID?,
    name: String?,
    imageUrl: String?,
    onClick: () -> Unit,
    onLongClick: () -> Unit,
    modifier: Modifier = Modifier,
    interactionSource: MutableInteractionSource = remember { MutableInteractionSource() },
) {
    // Calm M4 (Ben 2026-12-02): the genre's real picture at full strength, no coloured tint, one soft dark fade at the
    // bottom with the name in white at the bottom left. Kids keeps its own look until its own batch.
    val calm = !KidsLook.on
    val background = rememberIdColor(genreId).copy(alpha = .6f)
    Card(
        modifier = modifier.glowFocus(),
        onClick = onClick,
        onLongClick = onLongClick,
        interactionSource = interactionSource,
        colors =
            CardDefaults.colors(
                containerColor = if (calm) BenflixColors.Raised else Color.Transparent,
            ),
        scale = CardDefaults.scale(focusedScale = 1f),
        shape = CardDefaults.shape(Cards.focusShape),
        border = Cards.focusBorder(),
    ) {
        Box(
            contentAlignment = Alignment.Center,
            modifier =
                Modifier
                    .aspectRatio(AspectRatios.WIDE)
                    .fillMaxSize()
                    .clip(BenflixShapes.Card),
        ) {
            if (imageUrl != null) {
                AsyncImage(
                    model =
                        ImageRequest
                            .Builder(LocalContext.current)
                            .data(imageUrl)
                            .crossfade(true)
                            .build(),
                    contentScale = if (calm) ContentScale.Crop else ContentScale.FillBounds,
                    contentDescription = null,
                    modifier =
                        Modifier
                            .then(if (calm) Modifier else Modifier.alpha(.75f))
                            .aspectRatio(AspectRatios.WIDE)
                            .fillMaxSize(),
                )
            }
            if (calm) {
                Box(
                    modifier =
                        Modifier
                            .aspectRatio(AspectRatios.WIDE)
                            .fillMaxSize()
                            .background(GENRE_FADE),
                ) {
                    Text(
                        text = name ?: "",
                        color = Color.White,
                        fontSize = BenflixType.body,
                        fontWeight = FontWeight.Medium,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier =
                            Modifier
                                .align(Alignment.BottomStart)
                                .padding(start = 10.dp, end = 10.dp, bottom = 8.dp),
                    )
                }
                return@Box
            }
            Box(
                modifier =
                    Modifier
                        .aspectRatio(AspectRatios.WIDE)
                        .fillMaxSize()
                        .background(background),
            ) {
                Text(
                    text = name ?: "",
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.SemiBold,
                    textAlign = TextAlign.Center,
                    modifier =
                        Modifier
                            .padding(16.dp)
                            .align(Alignment.Center),
                )
            }
        }
    }
}

/** Calm M4: the one soft dark fade at the bottom of a genre card, so its name reads */
private val GENRE_FADE =
    Brush.verticalGradient(
        .45f to Color.Transparent,
        1f to Color.Black.copy(alpha = .78f),
    )

@PreviewTvSpec
@Composable
private fun GenreCardPreview() {
    WholphinTheme {
        val genre =
            Genre(
                UUID.randomUUID(),
                "Adventure",
                null,
            )
        GenreCard(
            genre = genre,
            onClick = {},
            onLongClick = {},
            modifier = Modifier.width(180.dp),
        )
    }
}
