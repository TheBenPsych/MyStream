package com.github.damontecres.wholphin.ui.door

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.tv.material3.ClickableSurfaceDefaults
import androidx.tv.material3.Text
import com.github.damontecres.wholphin.data.model.createGenreDestination
import com.github.damontecres.wholphin.ui.OneTimeLaunchedEffect
import com.github.damontecres.wholphin.ui.cards.GenreCard
import com.github.damontecres.wholphin.ui.components.GenreViewModel
import com.github.damontecres.wholphin.ui.components.LoadingPage
import com.github.damontecres.wholphin.ui.components.LoadingShape
import com.github.damontecres.wholphin.ui.main.settings.Library
import com.github.damontecres.wholphin.ui.nav.Destination
import com.github.damontecres.wholphin.ui.nav.rememberTapAgainGrid
import com.github.damontecres.wholphin.ui.theme.BenflixColors
import com.github.damontecres.wholphin.ui.theme.BenflixDoor
import com.github.damontecres.wholphin.ui.theme.BenflixShapes
import com.github.damontecres.wholphin.ui.theme.BenflixType
import com.github.damontecres.wholphin.ui.touch.rememberIsTv
import com.github.damontecres.wholphin.ui.tryRequestFocus
import com.github.damontecres.wholphin.ui.util.LazyVerticalGrid
import com.github.damontecres.wholphin.ui.util.Surface
import com.github.damontecres.wholphin.ui.util.itemsIndexed
import org.jellyfin.sdk.model.api.BaseItemKind
import org.jellyfin.sdk.model.api.CollectionType

/**
 * Calm M8 (Ben 2026-12-02): Anime's Genres and tags tab. The genres as calm picture cards (real picture, no tint),
 * then every tag as a plain dark pill with white words; the remote turns one white. A tag opens its titles in the
 * shared grid.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun AnimeGenresTags(
    library: Library,
    doorModel: DoorViewModel,
    modifier: Modifier = Modifier,
) {
    val types = remember { listOf(BaseItemKind.SERIES, BaseItemKind.MOVIE) }
    val genreModel: GenreViewModel =
        hiltViewModel<GenreViewModel, GenreViewModel.Factory>(
            key = "anime-genres-${library.itemId}",
            creationCallback = { it.create(library.itemId, types) },
        )
    val isTv = rememberIsTv()
    val columns = if (isTv) 4 else 2
    val density = LocalDensity.current
    val config = LocalConfiguration.current
    OneTimeLaunchedEffect {
        val cardPx = with(density) { ((config.screenWidthDp.dp - 96.dp) / columns).roundToPx() }
        genreModel.init(cardPx)
    }
    val state by genreModel.state.collectAsState()
    var tags by remember { mutableStateOf<List<String>?>(null) }
    LaunchedEffect(Unit) { tags = doorModel.animeTags() }
    val genres = state.genres
    if (genres.isEmpty() && tags == null) {
        LoadingPage(modifier.fillMaxSize(), shape = LoadingShape.WALL)
        return
    }
    val first = remember { FocusRequester() }
    LaunchedEffect(genres.isNotEmpty()) { if (isTv && genres.isNotEmpty()) first.tryRequestFocus() }
    LazyVerticalGrid(
        state = rememberTapAgainGrid(),
        columns = GridCells.Fixed(columns),
        horizontalArrangement = Arrangement.spacedBy(16.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
        contentPadding = PaddingValues(start = 4.dp, end = 16.dp, top = 6.dp, bottom = 40.dp),
        modifier = modifier.fillMaxSize(),
    ) {
        if (genres.isNotEmpty()) {
            item(span = { GridItemSpan(maxLineSpan) }, key = "genres-title", contentType = "title") { Heading("Genres") }
            itemsIndexed(genres, key = { _, g -> g.id.toString() }, contentType = { _, _ -> "genre" }) { index, genre ->
                GenreCard(
                    genre = genre,
                    onClick = {
                        doorModel.navigationManager.navigateTo(
                            createGenreDestination(
                                genreId = genre.id,
                                genreName = genre.name,
                                parentId = library.itemId,
                                parentName = library.name,
                                includeItemTypes = types,
                                collectionType = CollectionType.TVSHOWS,
                            ),
                        )
                    },
                    onLongClick = {},
                    modifier = if (index == 0) Modifier.focusRequester(first) else Modifier,
                )
            }
        }
        val list = tags.orEmpty()
        if (list.isNotEmpty()) {
            item(span = { GridItemSpan(maxLineSpan) }, key = "tags-title", contentType = "title") { Heading("Tags") }
            item(span = { GridItemSpan(maxLineSpan) }, key = "tags", contentType = "tags") {
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    list.forEach { tag ->
                        TagPill(tag) {
                            doorModel.navigationManager.navigateTo(
                                Destination.DoorRowGrid(BenflixDoor.ANIME.name, DoorViewModel.TAG_PREFIX + tag, tag),
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun Heading(text: String) {
    Text(
        text = text,
        color = BenflixColors.Text,
        fontSize = BenflixType.lead,
        fontWeight = FontWeight.Medium,
        modifier = Modifier.padding(top = 6.dp),
    )
}

/** Calm M8: a plain dark pill with white words; the remote turns it white with black words */
@Composable
private fun TagPill(
    tag: String,
    onClick: () -> Unit,
) {
    Surface(
        onClick = onClick,
        shape = ClickableSurfaceDefaults.shape(BenflixShapes.Pill),
        colors =
            ClickableSurfaceDefaults.colors(
                containerColor = BenflixColors.Raised,
                contentColor = BenflixColors.Text,
                focusedContainerColor = BenflixColors.FocusFill,
                focusedContentColor = BenflixColors.OnFocusFill,
                pressedContainerColor = BenflixColors.FocusFill,
                pressedContentColor = BenflixColors.OnFocusFill,
            ),
        border = ClickableSurfaceDefaults.border(),
        scale = ClickableSurfaceDefaults.scale(focusedScale = 1f),
    ) {
        Text(
            text = tag,
            fontSize = BenflixType.small,
            fontWeight = FontWeight.Normal,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 6.dp),
        )
    }
}
