package com.github.damontecres.wholphin.ui.detail.series

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.LifecycleResumeEffect
import com.github.damontecres.wholphin.R
import com.github.damontecres.wholphin.data.model.BaseItem
import com.github.damontecres.wholphin.preferences.UserPreferences
import com.github.damontecres.wholphin.services.KidsMode
import com.github.damontecres.wholphin.services.TrailerService
import com.github.damontecres.wholphin.ui.components.ConfirmDialog
import com.github.damontecres.wholphin.ui.components.ContextMenu
import com.github.damontecres.wholphin.ui.components.ContextMenuActions
import com.github.damontecres.wholphin.ui.components.ContextMenuDialog
import com.github.damontecres.wholphin.ui.components.ErrorMessage
import com.github.damontecres.wholphin.ui.components.LoadingPage
import com.github.damontecres.wholphin.ui.components.LoadingShape
import com.github.damontecres.wholphin.ui.components.Optional
import com.github.damontecres.wholphin.ui.data.AddPlaylistViewModel
import com.github.damontecres.wholphin.ui.data.ItemDetailsDialog
import com.github.damontecres.wholphin.ui.data.ItemDetailsDialogInfo
import com.github.damontecres.wholphin.ui.detail.PlaylistDialog
import com.github.damontecres.wholphin.ui.nav.Destination
import com.github.damontecres.wholphin.util.DataLoadingState
import com.github.damontecres.wholphin.util.launch
import com.github.damontecres.wholphin.util.rememberCoroutineScope
import org.jellyfin.sdk.model.api.BaseItemKind
import org.jellyfin.sdk.model.serializer.toUUIDOrNull
import java.util.UUID

@Composable
fun SeriesDetails(
    preferences: UserPreferences,
    destination: Destination.MediaItem,
    modifier: Modifier = Modifier,
    startSeasonId: UUID? = null,
    /** The episode card that opened the page (Continue watching): Play names it straight away */
    startEpisodeId: UUID? = null,
    viewModel: SeriesViewModel =
        hiltViewModel<SeriesViewModel, SeriesViewModel.Factory>(
            creationCallback = {
                it.create(destination.itemId, null, SeriesPageType.DETAILS)
            },
        ),
    playlistViewModel: AddPlaylistViewModel = hiltViewModel(),
) {
    val context = LocalContext.current

    remember(startEpisodeId) {
        val clicked = com.github.damontecres.wholphin.services.ClickedEpisode
        // Ben 2026-12-19: the episode row starts on the episode you picked, and a holiday-row episode is what Play plays
        viewModel.landOn(startEpisodeId)
        clicked.takePinned(startEpisodeId)?.let(viewModel::pinStart)
            ?: clicked.take(startEpisodeId)?.let(viewModel::startFrom)
    }
    val state by viewModel.state.collectAsState()
    val playlistState by playlistViewModel.playlistState.collectAsState()

    var overviewDialog by remember { mutableStateOf<ItemDetailsDialogInfo?>(null) }
    var showContextMenu by remember { mutableStateOf<ContextMenu?>(null) }

    var showWatchConfirmation by remember { mutableStateOf(false) }
    var showFixMatch by remember { mutableStateOf(false) }
    var showPlaylistDialog by remember { mutableStateOf<Optional<UUID>>(Optional.absent()) }
    val story: StoryViewModel = hiltViewModel(key = "story-${destination.itemId}")
    val scope = rememberCoroutineScope()
    var firstAsk by remember { mutableStateOf<Triple<BaseItem, Boolean, org.jellyfin.sdk.model.api.BaseItemDto>?>(null) }

    val contextActions =
        remember {
            ContextMenuActions(
                navigateTo = viewModel::navigateTo,
                onClickWatch = { itemId, watched ->
                    if (itemId == destination.itemId) {
                        // Confirm if marking whole series
                        showWatchConfirmation = true
                    } else {
                        viewModel.setWatched(itemId, watched, null)
                    }
                },
                onClickFavorite = { itemId, favorite ->
                    viewModel.setFavorite(itemId, favorite, null)
                },
                onClickAddPlaylist = { itemId ->
                    playlistViewModel.loadPlaylists()
                    showPlaylistDialog = Optional.present(itemId)
                },
                onSendMediaInfo = viewModel.serverReportService::sendMediaReportFor,
                onDeleteItem = viewModel::deleteItem,
                onChooseVersion = { item, source ->
                    source.id?.toUUIDOrNull()?.let { viewModel.savePlayVersion(item, it) }
                },
                onChooseTracks = { result ->
                    viewModel.saveTrackSelection(
                        result.item,
                        result.itemPlayback,
                        result.trackIndex,
                        result.streamType,
                    )
                },
                onShowOverview = { overviewDialog = ItemDetailsDialogInfo(it) },
                onClearChosenStreams = {},
            )
        }

    LifecycleResumeEffect(destination.itemId) {
        viewModel.refresh()

        onPauseOrDispose { }
    }

    when (val st = state.series) {
        is DataLoadingState.Error -> {
            ErrorMessage(st, modifier)
        }

        DataLoadingState.Loading,
        DataLoadingState.Pending,
        -> {
            LoadingPage(modifier, shape = LoadingShape.TITLE)
        }

        is DataLoadingState.Success<BaseItem> -> {
            LifecycleResumeEffect(destination.itemId) {
                viewModel.onResumePage()

                onPauseOrDispose {}
            }
            val series = st.data
            val played = series.data.userData?.played ?: false
            // Glowfin Specials & bonus (Ben 2026-11-27): Tower's labels for the Specials tiles
            LaunchedEffect(series.id) { story.loadSpecialLabels(series) }
            LaunchedEffect(state.seasons) {
                if (state.inlineSeasonIndex < 0 && state.seasons.isNotEmpty()) {
                    // Opened from an episode or season: that season, else the first one not finished
                    val picked = startSeasonId?.let { id -> state.seasons.indexOfFirst { it?.id == id } } ?: -1
                    val firstUnwatched =
                        state.seasons.indexOfFirst { it?.data?.userData?.played == false }
                    viewModel.showSeasonEpisodes(if (picked >= 0) picked else firstUnwatched.coerceAtLeast(0))
                }
            }
            val kids by KidsMode.active.collectAsState()
            val easy = kids
            SeriesHeroContent(
                series = series,
                state = state,
                easy = easy,
                modifier = modifier,
                actions =
                    SeriesHeroActions(
                        playNext = viewModel::playNextUp,
                        shuffle = { viewModel.navigateTo(Destination.PlaybackList(itemId = series.id, shuffle = true)) },
                        rewatch = if (played && state.progress?.firstEpisodeId != null) viewModel::rewatch else null,
                        playEpisode = { episode, fromStart ->
                            // Ben 2026-11-22: a movie comes right before this episode and you haven't seen it? Ask once.
                            scope.launch {
                                val movie =
                                    kotlinx.coroutines.withContext(com.github.damontecres.wholphin.util.WholphinDispatchers.IO) {
                                        story.movieFirst(series.id, episode.id)
                                    }
                                if (movie != null) {
                                    firstAsk = Triple(episode, fromStart, movie)
                                } else {
                                    viewModel.navigateTo(Destination.Playback(episode.id, if (fromStart) 0L else episode.resumeMs))
                                }
                            }
                        },
                        setEpisodeWatched = { episode, watched -> viewModel.setWatched(episode.id, watched, null) },
                        trailer = { TrailerService.onClick(context, it, viewModel::navigateTo) },
                        setMyList = { viewModel.setFavorite(series.id, it, null) },
                        rate = { likes, loved -> viewModel.setLikes(series.id, likes, loved) },
                        markShowWatched = { showWatchConfirmation = true },
                        pickSeason = viewModel::showSeasonEpisodes,
                        openItem = { viewModel.navigateTo(it.destination()) },
                        openPerson = { viewModel.navigateTo(Destination.MediaItem(it.id, BaseItemKind.PERSON)) },
                        fixMatch = if (state.isAdmin) ({ showFixMatch = true }) else null,
                        request = state.discoverSeries?.let { d -> { viewModel.navigateTo(Destination.DiscoveredItem(d)) } },
                        openAsk = { viewModel.navigateTo(it.destination) },
                        openLink = { viewModel.navigateTo(it) },
                        pickPoster = if (state.isAdmin) ({ viewModel.navigateTo(Destination.PosterPicker(series.id)) }) else null,
                        pickLogo = if (state.isAdmin) ({ viewModel.navigateTo(Destination.PosterPicker(series.id, "LOGO")) }) else null,
                        openExtra = { viewModel.navigateTo(it) },
                    ),
            )
            firstAsk?.let { (episode, fromStart, movie) ->
                com.github.damontecres.wholphin.ui.components.BenflixChoiceDialog(
                    title = "Watch ${movie.name} first?",
                    subtitle = "It comes right before this in the story",
                    choices =
                        listOf(
                            com.github.damontecres.wholphin.ui.components.BenflixChoice(
                                label = "Watch ${movie.name} first",
                                icon = com.github.damontecres.wholphin.ui.components.BenflixIcon.PLAY,
                                onClick = { viewModel.navigateTo(Destination.Playback(movie.id, 0L)) },
                            ),
                            com.github.damontecres.wholphin.ui.components.BenflixChoice(
                                label = "Play ${episode.name ?: "this episode"}",
                                onClick = {
                                    viewModel.navigateTo(Destination.Playback(episode.id, if (fromStart) 0L else episode.resumeMs))
                                },
                            ),
                        ),
                    onDismissRequest = { firstAsk = null },
                )
            }
            if (showFixMatch) {
                com.github.damontecres.wholphin.ui.detail.FixMatchDialog(
                    item = series,
                    onDismissRequest = { showFixMatch = false },
                    onFixed = { showFixMatch = false },
                )
            }
            if (showWatchConfirmation) {
                ConfirmDialog(
                    title = series.name ?: "",
                    body =
                        stringResource(if (played) R.string.mark_entire_series_as_unplayed else R.string.mark_entire_series_as_played),
                    onCancel = {
                        showWatchConfirmation = false
                    },
                    onConfirm = {
                        viewModel.setWatchedSeries(!played)
                        showWatchConfirmation = false
                    },
                )
            }
        }
    }
    showContextMenu?.let { contextMenu ->
        ContextMenuDialog(
            onDismissRequest = { showContextMenu = null },
            getMediaSource = viewModel.streamChoiceService::chooseSource,
            contextMenu = contextMenu,
            preferredSubtitleLanguage = null,
        )
    }
    overviewDialog?.let { info ->
        ItemDetailsDialog(
            info = info,
            showFilePath = false,
            onDismissRequest = { overviewDialog = null },
        )
    }
    showPlaylistDialog.compose { itemId ->
        PlaylistDialog(
            title = stringResource(R.string.add_to_playlist),
            state = playlistState,
            onDismissRequest = { showPlaylistDialog.makeAbsent() },
            onClick = {
                playlistViewModel.addToPlaylist(it.id, itemId)
                showPlaylistDialog.makeAbsent()
            },
            createEnabled = true,
            onCreatePlaylist = {
                playlistViewModel.createPlaylistAndAddItem(it, itemId)
                showPlaylistDialog.makeAbsent()
            },
            onSearch = playlistViewModel::loadPlaylists,
            elevation = 3.dp,
        )
    }
}
