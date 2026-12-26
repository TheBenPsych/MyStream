package com.github.damontecres.wholphin.ui.detail.collection

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.LifecycleResumeEffect
import com.github.damontecres.wholphin.R
import com.github.damontecres.wholphin.data.model.BaseItem
import com.github.damontecres.wholphin.data.model.DiscoverItem
import com.github.damontecres.wholphin.services.KidsMode
import com.github.damontecres.wholphin.ui.components.BenflixIcon
import com.github.damontecres.wholphin.ui.components.ConfirmDeleteDialog
import com.github.damontecres.wholphin.ui.components.ErrorMessage
import com.github.damontecres.wholphin.ui.components.LoadingPage
import com.github.damontecres.wholphin.ui.components.LoadingShape
import com.github.damontecres.wholphin.ui.components.rememberLogoUrl
import com.github.damontecres.wholphin.ui.data.AddPlaylistViewModel
import com.github.damontecres.wholphin.ui.data.SortAndDirection
import com.github.damontecres.wholphin.ui.detail.PlaylistDialog
import com.github.damontecres.wholphin.ui.detail.title.TitleButton
import com.github.damontecres.wholphin.ui.detail.title.TitleEmpty
import com.github.damontecres.wholphin.ui.detail.title.TitleGrid
import com.github.damontecres.wholphin.ui.detail.title.TitleMoreItem
import com.github.damontecres.wholphin.ui.detail.title.TitleMorePanel
import com.github.damontecres.wholphin.ui.detail.title.TitleOverview
import com.github.damontecres.wholphin.ui.detail.title.TitlePage
import com.github.damontecres.wholphin.ui.detail.title.TitlePicture
import com.github.damontecres.wholphin.ui.detail.title.TitleTab
import com.github.damontecres.wholphin.ui.detail.title.TitleTabScope
import com.github.damontecres.wholphin.ui.discover.RequestPoster
import com.github.damontecres.wholphin.ui.door.DoorPoster
import com.github.damontecres.wholphin.ui.door.lengthText
import com.github.damontecres.wholphin.ui.nav.Destination
import com.github.damontecres.wholphin.ui.theme.BenflixColors
import com.github.damontecres.wholphin.ui.util.CoverRowMotion
import com.github.damontecres.wholphin.ui.util.itemsIndexed
import com.github.damontecres.wholphin.util.DataLoadingState
import org.jellyfin.sdk.model.api.BaseItemKind
import org.jellyfin.sdk.model.api.ItemSortBy
import org.jellyfin.sdk.model.api.SortOrder
import org.jellyfin.sdk.model.extensions.ticks
import java.time.LocalDate
import java.util.UUID
import kotlin.time.Duration

/**
 * A collection's page (full check 2E, Ben 2026-12-21): the same page as a movie's. Play goes on where you are,
 * the covers stand in release order with no words under them, and movies that aren't here yet keep their own spot.
 */
@Composable
fun CollectionDetails(
    itemId: UUID,
    modifier: Modifier = Modifier,
    viewModel: CollectionViewModel =
        hiltViewModel<CollectionViewModel, CollectionViewModel.Factory>(
            creationCallback = { it.create(itemId) },
        ),
    playlistViewModel: AddPlaylistViewModel = hiltViewModel(),
) {
    val state by viewModel.state.collectAsState()
    val kids by KidsMode.active.collectAsState()
    var showMore by remember { mutableStateOf(false) }
    var showPlaylists by remember { mutableStateOf(false) }
    var showDelete by remember { mutableStateOf(false) }

    LifecycleResumeEffect(itemId) {
        viewModel.onResumePage()
        onPauseOrDispose { }
    }

    val collection =
        when (val s = state.loading) {
            is DataLoadingState.Error -> {
                ErrorMessage(s, modifier)
                return
            }

            DataLoadingState.Loading, DataLoadingState.Pending -> {
                LoadingPage(modifier, shape = LoadingShape.TITLE)
                return
            }

            is DataLoadingState.Success -> {
                s.data
            }
        }

    CollectionPage(
        collection = collection,
        state = state,
        kids = kids,
        onOpen = viewModel::navigateTo,
        onMyList = { viewModel.setFavorite(!collection.favorite) },
        onMore = { showMore = true },
        modifier = modifier,
    )

    if (showMore) {
        val ask = state.canAsk()
        TitleMorePanel(
            title = collection.name.orEmpty(),
            onDismiss = { showMore = false },
            items =
                buildList {
                    add(
                        TitleMoreItem(
                            if (collection.played) "Mark all as not watched" else "Mark all as watched",
                            BenflixIcon.CHECK,
                            { viewModel.setWatched(!collection.played) },
                        ),
                    )
                    if (ask.isNotEmpty()) {
                        add(
                            TitleMoreItem(
                                if (ask.size == 1) "Ask for the 1 you don't have" else "Ask for the ${ask.size} you don't have",
                                BenflixIcon.PLUS,
                                viewModel::askForMissing,
                            ),
                        )
                    }
                    add(
                        TitleMoreItem(
                            "Add to a playlist",
                            BenflixIcon.PLUS,
                            {
                                playlistViewModel.loadPlaylists()
                                showPlaylists = true
                            },
                        ),
                    )
                    if (state.canDelete) {
                        add(TitleMoreItem("Delete this collection", BenflixIcon.TRASH, { showDelete = true }, youOnly = true))
                    }
                },
        )
    }
    if (showDelete) {
        ConfirmDeleteDialog(
            itemTitle = collection.name.orEmpty(),
            onCancel = { showDelete = false },
            onConfirm = {
                showDelete = false
                viewModel.delete()
            },
        )
    }
    if (showPlaylists) {
        val playlistState by playlistViewModel.playlistState.collectAsState()
        PlaylistDialog(
            title = stringResource(R.string.add_to_playlist),
            state = playlistState,
            onDismissRequest = { showPlaylists = false },
            onClick = {
                playlistViewModel.addToPlaylist(it.id, itemId)
                showPlaylists = false
            },
            createEnabled = true,
            onCreatePlaylist = {
                playlistViewModel.createPlaylistAndAddItem(it, itemId)
                showPlaylists = false
            },
            onSearch = playlistViewModel::loadPlaylists,
            elevation = 3.dp,
        )
    }
}

@Composable
private fun CollectionPage(
    collection: BaseItem,
    state: CollectionState,
    kids: Boolean,
    onOpen: (Destination) -> Unit,
    onMyList: () -> Unit,
    onMore: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val items = state.items
    val next = remember(items) { collectionNext(items) }
    val buttons =
        buildList {
            if (next != null) add(playButton(next, state, onOpen))
            // Glowfin Kids (K1): just Play, big and round
            if (kids) return@buildList
            add(
                TitleButton(
                    label = "My List",
                    icon = if (collection.favorite) BenflixIcon.CHECK else BenflixIcon.PLUS,
                    onClick = onMyList,
                    note = if (collection.favorite) "On your list" else null,
                ),
            )
            if (items.size > 1) {
                add(
                    TitleButton(
                        label = "Shuffle",
                        icon = BenflixIcon.SHUFFLE,
                        onClick = {
                            onOpen(
                                Destination.PlaybackList(
                                    itemId = collection.id,
                                    startIndex = 0,
                                    shuffle = true,
                                    recursive = true,
                                    sortAndDirection = SortAndDirection(ItemSortBy.PREMIERE_DATE, SortOrder.ASCENDING),
                                ),
                            )
                        },
                    ),
                )
            }
            add(TitleButton(label = "More", icon = BenflixIcon.MORE, onClick = onMore))
        }
    // A collection without a wide picture of its own borrows one from the first of its movies that has one
    val picture =
        remember(collection, items) {
            (listOf(collection) + items).firstOrNull { !it.data.backdropImageTags.isNullOrEmpty() } ?: collection
        }
    TitlePage(
        title = collection.name.orEmpty(),
        accent = BenflixColors.Movies,
        picture = TitlePicture.Backdrop(picture),
        info = remember(state) { collectionInfo(state) },
        buttons = buttons,
        tabs =
            listOf(
                TitleTab(collectionTabName(items)) { scope ->
                    if (state.parts.isEmpty()) {
                        TitleEmpty("Nothing in this collection yet.", scope)
                    } else {
                        CollectionCovers(scope, state.parts, onOpen)
                    }
                },
                TitleTab("About", info = true) { scope ->
                    TitleOverview(
                        scope = scope,
                        title = collection.name.orEmpty(),
                        story = collection.data.overview,
                        strip = emptyList(),
                        details = remember(state) { collectionFacts(state) },
                    )
                },
            ),
        rating = if (kids) null else collection.data.officialRating,
        big = kids,
        rows = true,
        story = collection.data.overview,
        logoUrl = rememberLogoUrl(collection),
        modifier = modifier,
    )
}

/** Resume or Play the part you're at. After it, Up next goes on to the next part by itself. */
private fun playButton(
    next: BaseItem,
    state: CollectionState,
    onOpen: (Destination) -> Unit,
): TitleButton {
    // A whole show can't be started from here, its own page knows which episode is next
    if (next.type == BaseItemKind.SERIES) {
        return TitleButton(
            label = "Go to ${shortName(next, state)}",
            icon = BenflixIcon.ARROW,
            onClick = { onOpen(next.destination()) },
        )
    }
    val resume = next.playbackPosition
    val canResume = resume.inWholeSeconds > 30 && !next.played
    val left =
        next.data.runTimeTicks
            ?.ticks
            ?.minus(resume)
            ?.takeIf { canResume && it.isPositive() }
    // The first part (or everything seen already) is just "Play"
    val name = if (canResume || (!next.played && state.items.any { it.played })) " " + shortName(next, state) else ""
    return TitleButton(
        label = (if (canResume) "Resume" else "Play") + name,
        icon = BenflixIcon.PLAY,
        onClick = { onOpen(Destination.Playback(next.id, if (canResume) resume.inWholeMilliseconds else 0L)) },
        note = left?.let { "${lengthText(it)} left" },
        progress =
            if (canResume) {
                next.data.userData
                    ?.playedPercentage
                    ?.let { (it / 100.0).toFloat() }
            } else {
                null
            },
    )
}

/** The name when it fits on a button, else what comes after its colon ("Embers"), else "part 2" */
private fun shortName(
    item: BaseItem,
    state: CollectionState,
): String {
    val name = item.name.orEmpty()
    listOf(name, name.substringAfterLast(": ", ""))
        .firstOrNull { it.isNotBlank() && it.length <= MAX_BUTTON_NAME }
        ?.let { return it }
    return "part ${state.parts.indexOfFirst { it.item?.id == item.id } + 1}"
}

/** The covers in release order: one row on TV, three across on phones, and never a name under them */
@Composable
private fun CollectionCovers(
    scope: TitleTabScope,
    parts: List<CollectionPart>,
    onOpen: (Destination) -> Unit,
) {
    val cover: @Composable (CollectionPart, Dp) -> Unit = { part, width ->
        val item = part.item
        val missing = part.missing
        if (item != null) {
            DoorPoster(item = item, width = width, showName = false, onClick = { onOpen(item.destination()) })
        } else if (missing != null) {
            RequestPoster(
                item = missing,
                width = width,
                showName = false,
                subtitle = null,
                cornerNote = if (missing.canAskFor()) "Ask for it" else null,
                onClick = { onOpen(missing.destination) },
                onLongClick = {},
                onFocus = {},
            )
        }
    }
    Column(Modifier.fillMaxWidth().padding(bottom = if (scope.wide) 16.dp else 20.dp)) {
        if (scope.wide) {
            CoverRowMotion(scope.side) {
                LazyRow(
                    contentPadding = PaddingValues(horizontal = scope.side),
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    itemsIndexed(parts, key = { _, part -> part.key }) { _, part -> cover(part, 120.dp) }
                }
            }
        } else {
            TitleGrid(scope, parts.size) { index, width -> cover(parts[index], width) }
        }
    }
}

private val CollectionPart.key: String get() = item?.id?.toString() ?: "missing-${missing?.id}"

private fun List<BaseItem>.allAre(kind: BaseItemKind) = isNotEmpty() && all { it.type == kind }

/** What the things in it are called: "movie", "show", or "title" when it's a mix */
private fun collectionWord(
    items: List<BaseItem>,
    count: Int,
): String {
    val one =
        when {
            items.allAre(BaseItemKind.MOVIE) -> "movie"
            items.allAre(BaseItemKind.SERIES) -> "show"
            else -> "title"
        }
    return if (count == 1) one else one + "s"
}

private fun collectionTabName(items: List<BaseItem>): String =
    when {
        items.allAre(BaseItemKind.MOVIE) -> "Movies in order"
        items.allAre(BaseItemKind.SERIES) -> "Shows in order"
        else -> "In order"
    }

/** "2000 to 2027" (or just "2019" when they're all from one year) */
internal fun collectionYears(dates: List<LocalDate?>): String? {
    val years = dates.mapNotNull { it?.year }
    val first = years.minOrNull() ?: return null
    val last = years.max()
    return if (first == last) "$first" else "$first to $last"
}

private fun collectionLength(items: List<BaseItem>): String? {
    if (!items.allAre(BaseItemKind.MOVIE)) return null
    val all = items.fold(Duration.ZERO) { sum, it -> sum + (it.data.runTimeTicks?.ticks ?: Duration.ZERO) }
    return if (all.inWholeMinutes > 0) lengthText(all) else null
}

/** "2000 to 2027 · 4 movies, 3 on Glowfin · 1 watched · 4h 30m" */
private fun collectionInfo(state: CollectionState): String {
    val total = state.parts.size
    val here = state.items.size
    val watched = state.items.count { it.played }
    return listOfNotNull(
        collectionYears(state.parts.map { it.date }),
        "$total ${collectionWord(state.items, total)}" + if (here < total) ", $here on Glowfin" else "",
        when (watched) {
            0 -> null
            here -> "All watched"
            else -> "$watched watched"
        },
        collectionLength(state.items),
    ).joinToString(" · ")
}

private fun collectionFacts(state: CollectionState): List<Pair<String, String>> {
    val here = state.items.size
    val notHere = state.missing
    return buildList {
        collectionYears(state.parts.map { it.date })?.let { add("Years" to it) }
        add("On Glowfin" to "$here ${collectionWord(state.items, here)}")
        add("Watched" to "${state.items.count { it.played }} of $here")
        collectionLength(state.items)?.let { add("All together" to it) }
        notHere.names { it.isOut() }?.let { add("Not here yet" to it) }
        notHere.names { !it.isOut() }?.let { add("Not out yet" to it) }
    }
}

private fun List<DiscoverItem>.names(which: (DiscoverItem) -> Boolean): String? =
    filter(which).mapNotNull { it.title }.takeIf { it.isNotEmpty() }?.joinToString(", ")

/** Longer names would push the other buttons off the line */
private const val MAX_BUTTON_NAME = 20
