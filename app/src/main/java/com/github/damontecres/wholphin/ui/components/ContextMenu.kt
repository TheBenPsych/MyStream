package com.github.damontecres.wholphin.ui.components

import android.content.res.Resources
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.tv.material3.MaterialTheme
import com.github.damontecres.wholphin.R
import com.github.damontecres.wholphin.data.ChosenStreams
import com.github.damontecres.wholphin.data.model.AudioItem
import com.github.damontecres.wholphin.data.model.BaseItem
import com.github.damontecres.wholphin.data.model.ItemPlayback
import com.github.damontecres.wholphin.data.model.Person
import com.github.damontecres.wholphin.preferences.PlayerBackend
import com.github.damontecres.wholphin.services.BenflixProblems
import com.github.damontecres.wholphin.services.ReportProblemViewModel
import com.github.damontecres.wholphin.ui.letNotEmpty
import com.github.damontecres.wholphin.ui.nav.Destination
import com.github.damontecres.wholphin.util.supportedPlayableTypes
import com.github.damontecres.wholphin.util.supportedShufflableTypes
import org.jellyfin.sdk.model.UUID
import org.jellyfin.sdk.model.api.BaseItemDto
import org.jellyfin.sdk.model.api.BaseItemKind
import org.jellyfin.sdk.model.api.MediaSourceInfo
import org.jellyfin.sdk.model.api.MediaStreamType
import org.jellyfin.sdk.model.serializer.toUUIDOrNull
import kotlin.time.Duration

sealed interface ContextMenu {
    data class ForBaseItem(
        val fromLongClick: Boolean,
        val item: BaseItem,
        val index: Int = UNSPECIFIED_INDEX,
        val chosenStreams: ChosenStreams?,
        val showGoTo: Boolean,
        val showStreamChoices: Boolean,
        val canDelete: Boolean,
        val canRemoveContinueWatching: Boolean,
        val canRemoveNextUp: Boolean,
        val actions: ContextMenuActions,
        val showRemoveFromPlaylist: Boolean = false,
    ) : ContextMenu

    data class ForPerson(
        val fromLongClick: Boolean,
        val person: Person,
        val actions: PersonContextActions,
    ) : ContextMenu

    data class ForMusic(
        val fromLongClick: Boolean,
        val item: BaseItem,
        val index: Int,
        val canDelete: Boolean,
        val canRemoveFromQueue: Boolean,
        val actions: MusicContextActions,
        val showRemoveFromPlaylist: Boolean = false,
        val showGoTo: Boolean = false,
    ) : ContextMenu

    data class ForQueue(
        val fromLongClick: Boolean,
        val item: AudioItem,
        val index: Int,
        val actions: QueueContextActions,
    ) : ContextMenu

    companion object {
        const val UNSPECIFIED_INDEX = -12
    }
}

data class ContextMenuActions(
    val navigateTo: (Destination) -> Unit,
    val onShowOverview: (BaseItem) -> Unit,
    val onClickWatch: (UUID, Boolean) -> Unit,
    val onClickFavorite: (UUID, Boolean) -> Unit,
    val onClickAddPlaylist: (UUID) -> Unit,
    val onSendMediaInfo: (UUID) -> Unit,
    val onDeleteItem: (BaseItem) -> Unit,
    val onChooseVersion: (BaseItem, MediaSourceInfo) -> Unit,
    val onChooseTracks: (ChosenTrackResult) -> Unit,
    val onClearChosenStreams: (ChosenStreams?) -> Unit,
    val onClickGoTo: (BaseItem) -> Unit = { navigateTo(it.destination()) },
    val onClickRemoveFromNextUp: (BaseItem) -> Unit = {},
    // Glowfin: clears only the saved spot (see FavoriteWatchManager.removeContinueWatching)
    val onClickRemoveContinueWatching: (BaseItem) -> Unit = { onClickWatch(it.id, false) },
    val onClickAddToQueue: (BaseItem) -> Unit = {},
    val onRemoveFromPlaylist: (Int, UUID) -> Unit = { _, _ -> },
)

data class PersonContextActions(
    val navigateTo: (Destination) -> Unit,
    val onClickFavorite: (UUID, Boolean) -> Unit,
)

data class MusicContextActions(
    val navigateTo: (Destination) -> Unit,
    val onClickPlay: (Int, BaseItem) -> Unit,
    val onClickPlayNext: (Int, BaseItem) -> Unit,
    val onClickFavorite: (UUID, Boolean) -> Unit,
    val onClickAddPlaylist: (UUID) -> Unit,
    val onDeleteItem: (BaseItem) -> Unit,
    val onClickAddToQueue: (BaseItem) -> Unit,
    val onClickRemoveFromQueue: (Int, BaseItem) -> Unit,
    val onClickGoToAlbum: (UUID) -> Unit = {
        navigateTo.invoke(Destination.MediaItem(itemId = it, type = BaseItemKind.MUSIC_ALBUM))
    },
    val onClickGoToArtist: (UUID) -> Unit = {
        navigateTo.invoke(Destination.MediaItem(itemId = it, type = BaseItemKind.MUSIC_ARTIST))
    },
    val onRemoveFromPlaylist: (Int, UUID) -> Unit = { _, _ -> },
)

data class QueueContextActions(
    val onNavigate: (Destination) -> Unit,
    val onClickPlay: (Int, AudioItem) -> Unit,
    val onClickPlayNext: (Int, AudioItem) -> Unit,
    val onClickGoToAlbum: (java.util.UUID) -> Unit = {
        onNavigate.invoke(Destination.MediaItem(itemId = it, type = BaseItemKind.MUSIC_ALBUM))
    },
    val onClickGoToArtist: (java.util.UUID) -> Unit = {
        onNavigate.invoke(Destination.MediaItem(itemId = it, type = BaseItemKind.MUSIC_ARTIST))
    },
    val onClickRemoveFromQueue: (Int, AudioItem) -> Unit,
)

data class ChosenTrackResult(
    val item: BaseItem,
    val streamType: MediaStreamType,
    val trackIndex: Int,
    val itemPlayback: ItemPlayback?,
)

@Composable
fun ContextMenuDialog(
    onDismissRequest: () -> Unit,
    contextMenu: ContextMenu,
    getMediaSource: ((dto: BaseItemDto, itemPlayback: ItemPlayback?) -> MediaSourceInfo?)?,
    preferredSubtitleLanguage: String?,
) {
    when (contextMenu) {
        is ContextMenu.ForBaseItem -> {
            ContextMenu(
                onDismissRequest,
                contextMenu,
                getMediaSource,
                preferredSubtitleLanguage,
                contextMenu.actions,
            )
        }

        is ContextMenu.ForPerson -> {
            ContextMenu(
                onDismissRequest = onDismissRequest,
                item = contextMenu,
                actions = contextMenu.actions,
            )
        }

        is ContextMenu.ForMusic -> {
            ContextMenu(
                onDismissRequest = onDismissRequest,
                item = contextMenu,
                actions = contextMenu.actions,
            )
        }

        is ContextMenu.ForQueue -> {
            ContextMenu(
                onDismissRequest = onDismissRequest,
                item = contextMenu,
                actions = contextMenu.actions,
            )
        }
    }
}

@Composable
fun ContextMenu(
    onDismissRequest: () -> Unit,
    contextMenu: ContextMenu.ForBaseItem,
    getMediaSource: ((dto: BaseItemDto, itemPlayback: ItemPlayback?) -> MediaSourceInfo?)?,
    preferredSubtitleLanguage: String?,
    actions: ContextMenuActions,
) {
    val item = contextMenu.item
    val chosenStreams = contextMenu.chosenStreams
    val resources = LocalResources.current
    var chooseVersion by remember { mutableStateOf<DialogParams?>(null) }
    var showMore by remember { mutableStateOf(false) }
    var showDeleteDialog by remember { mutableStateOf(false) }
    var showPlayWithDialog by remember { mutableStateOf(false) }
    // Benflix "Report a problem"
    val reportViewModel: ReportProblemViewModel = hiltViewModel()
    // Benflix "Mark watched up to here"
    val markUpToViewModel: com.github.damontecres.wholphin.services.MarkWatchedUpToViewModel = hiltViewModel()
    var showFixMatch by remember { mutableStateOf(false) }
    // Benflix (admins): refresh info and pictures, file details
    val adminTitle: com.github.damontecres.wholphin.ui.main.AdminTitleViewModel = hiltViewModel()

    val menu =
        remember(resources, item, chosenStreams) {
            buildContextMenuItems(
                resources = resources,
                item = item,
                watched = item.played,
                favorite = item.favorite,
                seriesId = item.data.seriesId,
                sourceId = chosenStreams?.source?.id?.toUUIDOrNull(),
                canClearChosenStreams =
                    chosenStreams.let {
                        it?.itemPlayback != null ||
                            it?.audioStc?.isNotEmpty() == true ||
                            it?.subtitleStc?.isNotEmpty() == true
                    },
                contextMenu = contextMenu,
                actions = actions,
                onChooseVersion = {
                    chooseVersion =
                        chooseVersionParams(
                            resources,
                            item.data.mediaSources.orEmpty(),
                            chosenStreams?.source?.id?.toUUIDOrNull(),
                        ) { idx ->
                            val source = item.data.mediaSources!![idx]
                            actions.onChooseVersion.invoke(item, source)
                            onDismissRequest.invoke()
                        }
                },
                onChooseTracks = { type ->
                    getMediaSource
                        ?.invoke(
                            item.data,
                            chosenStreams?.itemPlayback,
                        )?.let { source ->
                            chooseVersion =
                                chooseStream(
                                    resources = resources,
                                    streams = source.mediaStreams.orEmpty(),
                                    type = type,
                                    streamChoice =
                                        if (type == MediaStreamType.AUDIO) {
                                            chosenStreams?.audioStream
                                        } else {
                                            chosenStreams?.subtitleStream
                                        },
                                    onClick = { trackIndex ->
                                        actions.onChooseTracks.invoke(
                                            ChosenTrackResult(
                                                item = item,
                                                streamType = type,
                                                trackIndex = trackIndex,
                                                itemPlayback = chosenStreams?.itemPlayback,
                                            ),
                                        )
                                        onDismissRequest.invoke()
                                    },
                                    preferredSubtitleLanguage = preferredSubtitleLanguage,
                                )
                        }
                },
                onShowOverview = { actions.onShowOverview.invoke(item) },
                onClearChosenStreams = {
                    actions.onClearChosenStreams.invoke(chosenStreams)
                },
                onClickDelete = { showDeleteDialog = true },
                onClickPlayWith = { showPlayWithDialog = true },
                onMarkUpTo = { markUpToViewModel.markUpTo(item) },
                onFixMatch =
                    if (markUpToViewModel.isAdmin &&
                        (item.type == BaseItemKind.MOVIE || item.type == BaseItemKind.SERIES)
                    ) {
                        { showFixMatch = true }
                    } else {
                        null
                    },
                onRefreshInfo =
                    if (markUpToViewModel.isAdmin && item.type != BaseItemKind.AUDIO) {
                        {
                            adminTitle.refresh(item.id, item.title ?: item.name ?: "this")
                            onDismissRequest.invoke()
                        }
                    } else {
                        null
                    },
                onChangePoster =
                    if (markUpToViewModel.isAdmin && item.type in POSTER_TYPES) {
                        {
                            onDismissRequest.invoke()
                            adminTitle.changePoster(item.id)
                        }
                    } else {
                        null
                    },
                // Finish W1 (Ben 2026-12-15): the wide Keep watching and Up next cards show the show's (or film's)
                // background wallpaper, and the main profile can change it from any of that title's cards
                onChangeWide =
                    if (markUpToViewModel.isAdmin && item.type in WIDE_PICTURE_TYPES) {
                        {
                            onDismissRequest.invoke()
                            adminTitle.changePoster(
                                item.data.seriesId?.takeIf { item.type == BaseItemKind.EPISODE } ?: item.id,
                                "BACKGROUND",
                            )
                        }
                    } else {
                        null
                    },
                onFileDetails =
                    if (markUpToViewModel.isAdmin &&
                        (item.type in supportedPlayableTypes || item.type == BaseItemKind.SERIES || item.type == BaseItemKind.SEASON)
                    ) {
                        { adminTitle.fileDetails(item.id) }
                    } else {
                        null
                    },
                onFixDetails =
                    if (markUpToViewModel.isAdmin && item.type in FIX_DETAILS_TYPES) {
                        { adminTitle.openFixDetails(item.id) }
                    } else {
                        null
                    },
                onKidsChoice =
                    if (markUpToViewModel.isAdmin &&
                        !com.github.damontecres.wholphin.services.KidsMode.isActive &&
                        item.type in KIDS_CHOICE_TYPES
                    ) {
                        { adminTitle.openKids(item.id) }
                    } else {
                        null
                    },
                isAdmin = markUpToViewModel.isAdmin,
                onReportProblem = {
                    val title = item.title ?: item.name ?: "this"
                    chooseVersion =
                        DialogParams(
                            fromLongClick = false,
                            title = "What's wrong with $title?",
                            items =
                                BenflixProblems.PROBLEMS.map { problem ->
                                    DialogItem(
                                        headlineContent = { androidx.tv.material3.Text(problem) },
                                        onClick = {
                                            reportViewModel.report(item.id, title, problem)
                                            onDismissRequest.invoke()
                                        },
                                        supportingContent =
                                            if (problem == BenflixProblems.PROBLEMS.first()) {
                                                { androidx.tv.material3.Text("This sends Ben a fix request") }
                                            } else {
                                                null
                                            },
                                    )
                                },
                        )
                },
            )
        }
    val isTv =
        com.github.damontecres.wholphin.ui.touch
            .rememberIsTv()
    DialogPopup(
        showDialog = true,
        title = item.title ?: "",
        // A title page's own More button is already one step in, so it shows the whole list at once
        dialogItems =
            remember(menu, contextMenu.fromLongClick) {
                if (contextMenu.fromLongClick) menu.short(onMore = { showMore = true }) else menu.whole()
            },
        onDismissRequest = onDismissRequest,
        dismissOnClick = false,
        waitToLoad = contextMenu.fromLongClick,
        anchor = LocalHoldAnchor.current,
        // Benflix on phones: holding a poster shows quick info (rating, length, story) above the choices
        header =
            if (!isTv) {
                {
                    androidx.compose.foundation.layout.Column(
                        verticalArrangement = Arrangement.spacedBy(6.dp),
                        modifier = Modifier.padding(bottom = 4.dp),
                    ) {
                        QuickDetails(
                            details = item.ui.quickDetails,
                            timeRemaining = item.timeRemainingOrRuntime,
                            textStyle = MaterialTheme.typography.bodyMedium,
                        )
                        item.data.overview?.takeIf { it.isNotBlank() }?.let {
                            androidx.tv.material3.Text(
                                text = it,
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 4,
                                overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis,
                            )
                        }
                    }
                }
            } else {
                null
            },
    )
    if (showMore) {
        DialogPopup(
            showDialog = true,
            title = "More",
            dialogItems = remember(menu) { menu.rest(closeAll = onDismissRequest) },
            // Back goes to the short menu
            onDismissRequest = { showMore = false },
            dismissOnClick = false,
            waitToLoad = false,
            elevation = 3.dp,
            anchor = LocalHoldAnchor.current,
        )
    }
    if (chooseVersion != null) {
        chooseVersion?.let { params ->
            DialogPopup(
                showDialog = true,
                title = params.title,
                dialogItems = params.items,
                onDismissRequest = { chooseVersion = null },
                dismissOnClick = true,
                waitToLoad = params.fromLongClick,
                elevation = 3.dp,
            )
        }
    }
    if (showDeleteDialog) {
        ConfirmDeleteDialog(
            itemTitle = item.title ?: "",
            onCancel = { showDeleteDialog = false },
            onConfirm = {
                actions.onDeleteItem.invoke(item)
                onDismissRequest.invoke()
            },
            elevation = 3.dp,
        )
    }
    com.github.damontecres.wholphin.ui.main
        .AdminTitleDialogs(adminTitle)
    if (showFixMatch) {
        com.github.damontecres.wholphin.ui.detail.FixMatchDialog(
            item = item,
            onDismissRequest = { showFixMatch = false },
            onFixed = {
                showFixMatch = false
                onDismissRequest.invoke()
            },
        )
    }
    if (showPlayWithDialog) {
        val dialogItems =
            remember {
                buildPlayWith(resources) { transcode, backend ->
                    onDismissRequest.invoke()
                    actions.navigateTo(
                        Destination.Playback(
                            itemId = item.id,
                            positionMs = item.resumeMs,
                            forceTranscoding = transcode,
                            backend = backend,
                        ),
                    )
                }
            }
        DialogPopup(
            showDialog = true,
            title = stringResource(R.string.play_with),
            dialogItems = dialogItems,
            onDismissRequest = { showPlayWithDialog = false },
            dismissOnClick = true,
            waitToLoad = false,
            elevation = 3.dp,
        )
    }
}

/** Titles whose name, year, age rating and description the admin can fix from the hold menu */
private val FIX_DETAILS_TYPES = setOf(BaseItemKind.MOVIE, BaseItemKind.SERIES, BaseItemKind.EPISODE)

/** Titles the "Kids profile" choice is offered on (an episode or season opens its show) */
private val KIDS_CHOICE_TYPES =
    setOf(BaseItemKind.MOVIE, BaseItemKind.SERIES, BaseItemKind.SEASON, BaseItemKind.EPISODE)

private fun buildContextMenuItems(
    resources: Resources,
    contextMenu: ContextMenu.ForBaseItem,
    item: BaseItem,
    seriesId: UUID?,
    sourceId: UUID?,
    watched: Boolean,
    favorite: Boolean,
    canClearChosenStreams: Boolean,
    actions: ContextMenuActions,
    onChooseVersion: () -> Unit,
    onChooseTracks: (MediaStreamType) -> Unit,
    onShowOverview: () -> Unit,
    onClearChosenStreams: () -> Unit,
    onClickDelete: () -> Unit,
    onClickPlayWith: () -> Unit,
    onReportProblem: () -> Unit = {},
    onMarkUpTo: () -> Unit = {},
    onFixMatch: (() -> Unit)? = null,
    onRefreshInfo: (() -> Unit)? = null,
    onChangePoster: (() -> Unit)? = null,
    onChangeWide: (() -> Unit)? = null,
    onFileDetails: (() -> Unit)? = null,
    onKidsChoice: (() -> Unit)? = null,
    onFixDetails: (() -> Unit)? = null,
    isAdmin: Boolean = false,
): HoldMenu =
    holdMenu {
        // Songs should not show Go to
        if (contextMenu.showGoTo && item.type != BaseItemKind.AUDIO) {
            line(
                HoldLine.OPEN,
                DialogItem(
                    if (item.type == BaseItemKind.EPISODE) "Open this episode" else resources.getString(R.string.go_to),
                    BenflixIcon.ARROW.vector,
                    dismissOnClick = true,
                ) {
                    actions.onClickGoTo(item)
                },
            )
        }
        if (item.type in supportedPlayableTypes) {
            if (item.playbackPosition > Duration.ZERO) {
                line(
                    HoldLine.PLAY,
                    DialogItem(
                        resources.getString(R.string.resume),
                        BenflixPlayFilled,
                        dismissOnClick = true,
                    ) {
                        actions.navigateTo(
                            Destination.Playback(
                                item.id,
                                item.playbackPosition.inWholeMilliseconds,
                            ),
                        )
                    },
                )
                line(
                    HoldLine.RESTART,
                    DialogItem(
                        resources.getString(R.string.restart),
                        BenflixIcon.REFRESH.vector,
                        dismissOnClick = true,
                    ) {
                        actions.navigateTo(
                            Destination.Playback(
                                item.id,
                                0L,
                            ),
                        )
                    },
                )
            } else {
                line(
                    HoldLine.PLAY,
                    DialogItem(
                        resources.getString(R.string.play),
                        BenflixPlayFilled,
                        dismissOnClick = true,
                    ) {
                        actions.navigateTo(
                            Destination.Playback(
                                item.id,
                                0L,
                            ),
                        )
                    },
                )
            }
        }
        if (item.type in supportedShufflableTypes) {
            line(
                HoldLine.SHUFFLE,
                DialogItem(
                    resources.getString(R.string.shuffle),
                    R.string.fa_shuffle,
                    dismissOnClick = true,
                ) {
                    actions.navigateTo(
                        Destination.PlaybackList(
                            itemId = item.id,
                            shuffle = true,
                        ),
                    )
                },
            )
        }
        if (contextMenu.showStreamChoices) {
            item.data.mediaSources?.letNotEmpty { sources ->
                val source =
                    sourceId?.let { sources.firstOrNull { it.id?.toUUIDOrNull() == sourceId } }
                        ?: sources.firstOrNull()
                source?.mediaStreams?.letNotEmpty { streams ->
                    val audioCount = streams.count { it.type == MediaStreamType.AUDIO }
                    val subtitleCount = streams.count { it.type == MediaStreamType.SUBTITLE }
                    if (audioCount > 1) {
                        line(
                            HoldLine.AUDIO,
                            DialogItem(
                                resources.getString(
                                    R.string.choose_stream,
                                    resources.getString(R.string.audio),
                                ),
                                R.string.fa_volume_low,
                                dismissOnClick = false,
                            ) {
                                onChooseTracks.invoke(MediaStreamType.AUDIO)
                            },
                        )
                    }
                    if (subtitleCount > 0) {
                        line(
                            HoldLine.SUBTITLES,
                            DialogItem(
                                resources.getString(
                                    R.string.choose_stream,
                                    resources.getString(R.string.subtitles),
                                ),
                                R.string.fa_closed_captioning,
                                dismissOnClick = false,
                            ) {
                                onChooseTracks.invoke(MediaStreamType.SUBTITLE)
                            },
                        )
                    }
                }
                if (sources.size > 1) {
                    line(
                        HoldLine.VERSION,
                        DialogItem(
                            resources.getString(
                                R.string.choose_stream,
                                resources.getString(R.string.version),
                            ),
                            R.string.fa_file_video,
                            dismissOnClick = false,
                        ) {
                            onChooseVersion.invoke()
                        },
                    )
                }
            }
        }
        if (item.type == BaseItemKind.MUSIC_ALBUM || item.type == BaseItemKind.AUDIO) {
            line(
                HoldLine.QUEUE,
                DialogItem(
                    resources.getString(R.string.add_to_queue),
                    BenflixIcon.PLUS.vector,
                    dismissOnClick = true,
                ) {
                    actions.onClickAddToQueue(item)
                },
            )
        }
        if (contextMenu.showRemoveFromPlaylist) {
            line(
                HoldLine.OUT_OF_PLAYLIST,
                DialogItem(
                    text = R.string.remove_from_playlist,
                    iconStringRes = R.string.fa_circle_xmark,
                    dismissOnClick = true,
                ) {
                    actions.onRemoveFromPlaylist.invoke(contextMenu.index, item.id)
                },
            )
        }
        line(
            HoldLine.PLAYLIST,
            DialogItem(
                text = R.string.add_to_playlist,
                iconStringRes = R.string.fa_list_ul,
                dismissOnClick = true,
            ) {
                actions.onClickAddPlaylist.invoke(item.id)
            },
        )
        if (contextMenu.canDelete) {
            line(
                HoldLine.DELETE,
                DialogItem(
                    resources.getString(R.string.delete),
                    BenflixIcon.TRASH.vector,
                    iconColor = Color.Red.copy(alpha = .8f),
                    dismissOnClick = false,
                ) {
                    onClickDelete.invoke()
                },
            )
        }
        if (contextMenu.canRemoveContinueWatching && !watched && item.playbackPosition > Duration.ZERO) {
            line(
                HoldLine.OUT_OF_KEEP_WATCHING,
                DialogItem(
                    text = R.string.remove_continue_watching,
                    iconStringRes = R.string.fa_eye,
                    dismissOnClick = true,
                ) {
                    actions.onClickRemoveContinueWatching.invoke(item)
                },
            )
        }
        if (contextMenu.canRemoveNextUp && item.type == BaseItemKind.EPISODE && item.data.seriesId != null) {
            line(
                HoldLine.OUT_OF_UP_NEXT,
                DialogItem(
                    text = R.string.remove_next_up,
                    iconStringRes = R.string.fa_tag,
                    dismissOnClick = true,
                ) {
                    actions.onClickRemoveFromNextUp.invoke(item)
                },
            )
        }
        line(
            HoldLine.WATCHED,
            DialogItem(
                text = if (watched) R.string.mark_unwatched else R.string.mark_watched,
                iconStringRes = if (watched) R.string.fa_eye else R.string.fa_eye_slash,
                dismissOnClick = true,
            ) {
                actions.onClickWatch.invoke(item.id, !watched)
            },
        )
        // Benflix (admins): matched to the wrong movie or show on the internet
        if (onFixMatch != null) {
            line(
                HoldLine.FIX_MATCH,
                DialogItem(
                    text = R.string.benflix_fix_match,
                    iconStringRes = R.string.fa_magnifying_glass,
                    dismissOnClick = false,
                ) {
                    onFixMatch.invoke()
                },
            )
        }
        // Benflix (admins): get fresh info and pictures from the internet
        if (onRefreshInfo != null) {
            line(
                HoldLine.REFRESH,
                DialogItem(
                    "Refresh info and pictures",
                    BenflixIcon.REFRESH.vector,
                    dismissOnClick = false,
                    onClick = onRefreshInfo,
                ),
            )
        }
        // Benflix (main profile): pick a different poster, season poster, background or title logo
        if (onChangePoster != null) {
            line(
                HoldLine.PICTURE,
                DialogItem(
                    "Pick a picture",
                    BenflixIcon.IMAGE.vector,
                    dismissOnClick = false,
                    onClick = onChangePoster,
                ),
            )
        }
        // Finish W1: the wallpaper the wide Keep watching and Up next cards (and the top of the page) show
        if (onChangeWide != null) {
            line(
                HoldLine.WIDE_PICTURE,
                DialogItem(
                    "Change the wide picture",
                    BenflixIcon.IMAGE.vector,
                    dismissOnClick = false,
                    onClick = onChangeWide,
                ),
            )
        }
        // Glowfin (admins, 2026-11-22): fix a wrong name, year, age rating or description
        if (onFixDetails != null) {
            line(
                HoldLine.FIX_DETAILS,
                DialogItem(
                    "Fix details",
                    BenflixIcon.INFO.vector,
                    dismissOnClick = false,
                    onClick = onFixDetails,
                ),
            )
        }
        // Benflix (admins, Idea Box 25): let a title into Kids, hide it, or put it on the Kids home
        if (onKidsChoice != null) {
            line(
                HoldLine.KIDS,
                DialogItem(
                    "Kids profile",
                    BenflixIcon.STAR.vector,
                    dismissOnClick = false,
                    onClick = onKidsChoice,
                ),
            )
        }
        // Benflix (admins): the file's size, quality, sound and subtitle tracks
        if (onFileDetails != null) {
            line(
                HoldLine.FILE_DETAILS,
                DialogItem(
                    "File details",
                    BenflixIcon.INFO.vector,
                    dismissOnClick = false,
                    onClick = onFileDetails,
                ),
            )
        }
        // Benflix: catch up a show you watched somewhere else in one go
        if (item.type == BaseItemKind.EPISODE && seriesId != null) {
            line(
                HoldLine.WATCHED_UP_TO,
                DialogItem(
                    text = R.string.benflix_mark_watched_up_to_here,
                    iconStringRes = R.string.fa_eye,
                    dismissOnClick = true,
                ) {
                    onMarkUpTo.invoke()
                },
            )
        }
        line(
            HoldLine.MY_LIST,
            DialogItem(
                myListWords(item.type, favorite)?.let(resources::getString)
                    ?: resources.getString(if (favorite) R.string.remove_favorite else R.string.add_favorite),
                when {
                    item.type in HEART_TYPES -> BenflixIcon.HEART.vector
                    favorite -> BenflixIcon.CHECK.vector
                    else -> BenflixIcon.PLUS.vector
                },
                iconColor = if (favorite && item.type in HEART_TYPES) Color.Red else null,
                dismissOnClick = true,
            ) {
                actions.onClickFavorite.invoke(item.id, !favorite)
            },
        )
        item.data.albumId?.let { albumId ->
            line(
                HoldLine.ALBUM,
                DialogItem(
                    resources.getString(R.string.go_to_album),
                    R.string.fa_compact_disc,
                    dismissOnClick = true,
                ) {
                    actions.navigateTo(
                        Destination.MediaItem(
                            albumId,
                            BaseItemKind.MUSIC_ALBUM,
                            null,
                        ),
                    )
                },
            )
        }
        item.data.artistItems?.firstOrNull()?.id?.let { artistId ->
            line(
                HoldLine.ARTIST,
                DialogItem(
                    resources.getString(R.string.go_to_artist),
                    R.string.fa_user,
                    dismissOnClick = true,
                ) {
                    actions.navigateTo(
                        Destination.MediaItem(
                            artistId,
                            BaseItemKind.MUSIC_ARTIST,
                            null,
                        ),
                    )
                },
            )
        }
        seriesId?.let {
            line(
                HoldLine.SHOW,
                DialogItem(
                    resources.getString(R.string.go_to_series),
                    BenflixIcon.ARROW.vector,
                    dismissOnClick = true,
                ) {
                    actions.navigateTo(
                        Destination.MediaItem(
                            seriesId,
                            BaseItemKind.SERIES,
                            null,
                        ),
                    )
                },
            )
        }
        if (item.data.mediaSources?.isNotEmpty() == true) {
            line(
                HoldLine.ABOUT_FILE,
                DialogItem(
                    resources.getString(R.string.media_information),
                    BenflixIcon.INFO.vector,
                    dismissOnClick = true,
                ) {
                    onShowOverview.invoke()
                },
            )
        }
        if (contextMenu.showStreamChoices && canClearChosenStreams) {
            line(
                HoldLine.CLEAR_TRACKS,
                DialogItem(
                    resources.getString(R.string.clear_track_choices),
                    BenflixIcon.TRASH.vector,
                    dismissOnClick = true,
                ) {
                    onClearChosenStreams()
                },
            )
        }
        if (item.type in supportedPlayableTypes) {
            line(
                HoldLine.PLAY_WITH,
                DialogItem(
                    resources.getString(R.string.play_with),
                    BenflixPlayFilled,
                    dismissOnClick = false,
                    onClick = onClickPlayWith,
                ),
            )
        }
        // Benflix: "Something's wrong" sends Ben a fix request
        if (item.type in supportedPlayableTypes || item.type == BaseItemKind.SERIES) {
            line(
                HoldLine.REPORT,
                DialogItem(
                    "Report a problem",
                    BenflixIcon.WARNING.vector,
                    dismissOnClick = false,
                    onClick = onReportProblem,
                ),
            )
        }
        // Only helps whoever looks after Tower, so the family doesn't see it
        if (isAdmin && item.data.mediaSources?.isNotEmpty() == true) {
            line(
                HoldLine.SEND_LOG,
                DialogItem(
                    text = R.string.send_media_info_log_to_server,
                    iconStringRes = R.string.fa_file_video,
                    dismissOnClick = true,
                ) {
                    actions.onSendMediaInfo.invoke(item.id)
                },
            )
        }
    }

private fun buildPlayWith(
    resources: Resources,
    onClick: (Boolean, PlayerBackend?) -> Unit,
) = buildList {
    val entries =
        PlayerBackend.entries
            .filterNot { it == PlayerBackend.UNRECOGNIZED }
            .zip(resources.getStringArray(R.array.player_backend_options))
            .filterNot { it.first == PlayerBackend.PREFER_MPV || it.first == PlayerBackend.MPV }
    entries.forEach { (backend, title) ->
        add(
            DialogItem(
                title,
                dismissOnClick = true,
            ) {
                onClick.invoke(false, backend)
            },
        )
    }
    add(
        DialogItem(
            resources.getString(R.string.transcoding),
            dismissOnClick = true,
        ) {
            onClick.invoke(true, null)
        },
    )
}

@Composable
fun ContextMenu(
    onDismissRequest: () -> Unit,
    item: ContextMenu.ForPerson,
    actions: PersonContextActions,
) {
    val person = item.person
    val dialogItems =
        buildList {
            val itemId = person.id
            add(
                DialogItem(
                    stringResource(R.string.go_to),
                    BenflixIcon.ARROW.vector,
                ) {
                    actions.navigateTo(Destination.MediaItem(itemId, BaseItemKind.PERSON, null))
                },
            )
            add(
                DialogItem(
                    text = if (person.favorite) R.string.remove_favorite else R.string.add_favorite,
                    iconStringRes = R.string.fa_heart,
                    iconColor = if (person.favorite) Color.Red else Color.Unspecified,
                ) {
                    actions.onClickFavorite.invoke(itemId, !person.favorite)
                },
            )
        }
    DialogPopup(
        showDialog = true,
        title = person.name ?: "",
        dialogItems = dialogItems,
        onDismissRequest = onDismissRequest,
        dismissOnClick = true,
        waitToLoad = item.fromLongClick,
    )
}

@Composable
fun ContextMenu(
    onDismissRequest: () -> Unit,
    item: ContextMenu.ForMusic,
    actions: MusicContextActions,
) {
    val resources = LocalResources.current
    var showDeleteDialog by remember { mutableStateOf(false) }
    val dialogItems =
        remember(resources, item, actions) {
            buildContextForMusic(resources, item, actions, onClickDelete = {
                showDeleteDialog = true
            })
        }
    DialogPopup(
        showDialog = true,
        title = item.item.title ?: "",
        dialogItems = dialogItems,
        onDismissRequest = onDismissRequest,
        dismissOnClick = false,
        waitToLoad = item.fromLongClick,
    )
    if (showDeleteDialog) {
        ConfirmDeleteDialog(
            itemTitle = item.item.title ?: "",
            onCancel = { showDeleteDialog = false },
            onConfirm = {
                actions.onDeleteItem.invoke(item.item)
                onDismissRequest.invoke()
            },
        )
    }
}

fun buildContextForMusic(
    resources: Resources,
    music: ContextMenu.ForMusic,
    actions: MusicContextActions,
    onClickDelete: () -> Unit,
): List<DialogItem> =
    buildList {
        val item = music.item
        val index = music.index
        // Songs should not show Go to
        if (music.showGoTo && item.type != BaseItemKind.AUDIO) {
            add(
                DialogItem(
                    resources.getString(R.string.go_to),
                    BenflixIcon.ARROW.vector,
                    dismissOnClick = true,
                ) {
                    actions.navigateTo(item.destination())
                },
            )
        }
        add(
            DialogItem(
                resources.getString(R.string.play),
                BenflixPlayFilled,
                dismissOnClick = true,
            ) {
                actions.onClickPlay(index, item)
            },
        )
        add(
            DialogItem(
                resources.getString(R.string.play_next),
                BenflixPlayFilled,
                dismissOnClick = true,
            ) {
                actions.onClickPlayNext(index, item)
            },
        )
        if (music.canRemoveFromQueue) {
            add(
                DialogItem(
                    resources.getString(R.string.remove_from_queue),
                    BenflixIcon.TRASH.vector,
                    dismissOnClick = true,
                ) {
                    actions.onClickRemoveFromQueue(index, item)
                },
            )
        } else {
            add(
                DialogItem(
                    resources.getString(R.string.add_to_queue),
                    BenflixIcon.PLUS.vector,
                    dismissOnClick = true,
                ) {
                    actions.onClickAddToQueue(item)
                },
            )
        }
        if (music.showRemoveFromPlaylist) {
            add(
                DialogItem(
                    text = R.string.remove_from_playlist,
                    iconStringRes = R.string.fa_circle_xmark,
                    dismissOnClick = true,
                ) {
                    actions.onRemoveFromPlaylist.invoke(index, item.id)
                },
            )
        }
        add(
            DialogItem(
                text = R.string.add_to_playlist,
                iconStringRes = R.string.fa_list_ul,
                dismissOnClick = true,
            ) {
                actions.onClickAddPlaylist.invoke(item.id)
            },
        )
        if (music.canDelete) {
            add(
                DialogItem(
                    resources.getString(R.string.delete),
                    BenflixIcon.TRASH.vector,
                    iconColor = Color.Red.copy(alpha = .8f),
                    dismissOnClick = false,
                ) {
                    onClickDelete.invoke()
                },
            )
        }
        add(
            DialogItem(
                text = if (item.favorite) R.string.remove_favorite else R.string.add_favorite,
                iconStringRes = R.string.fa_heart,
                iconColor = if (item.favorite) Color.Red else Color.Unspecified,
                dismissOnClick = true,
            ) {
                actions.onClickFavorite.invoke(item.id, !item.favorite)
            },
        )
        if (item.type == BaseItemKind.AUDIO && item.data.albumId != null) {
            add(
                DialogItem(
                    resources.getString(R.string.go_to_album),
                    R.string.fa_compact_disc,
                    dismissOnClick = true,
                ) {
                    actions.onClickGoToAlbum.invoke(item.data.albumId!!)
                },
            )
        }
        if ((item.type == BaseItemKind.AUDIO || item.type == BaseItemKind.MUSIC_ALBUM) && item.data.artistItems?.isNotEmpty() == true) {
            add(
                DialogItem(
                    resources.getString(R.string.go_to_artist),
                    R.string.fa_user,
                    dismissOnClick = true,
                ) {
                    actions.onClickGoToArtist.invoke(
                        item.data.artistItems!!
                            .first()
                            .id,
                    )
                },
            )
        }
    }

@Composable
fun ContextMenu(
    onDismissRequest: () -> Unit,
    item: ContextMenu.ForQueue,
    actions: QueueContextActions,
) {
    val resources = LocalResources.current
    val dialogItems =
        remember(resources, item, actions) {
            buildContextForMusicQueue(
                resources,
                item.item,
                item.index,
                actions,
            )
        }
    DialogPopup(
        showDialog = true,
        title = item.item.title ?: "",
        dialogItems = dialogItems,
        onDismissRequest = onDismissRequest,
        dismissOnClick = false,
        waitToLoad = item.fromLongClick,
    )
}

fun buildContextForMusicQueue(
    resources: Resources,
    item: AudioItem,
    index: Int,
    actions: QueueContextActions,
): List<DialogItem> =
    buildList {
        add(
            DialogItem(
                resources.getString(R.string.play),
                BenflixPlayFilled,
                dismissOnClick = true,
            ) {
                actions.onClickPlay(index, item)
            },
        )
        add(
            DialogItem(
                resources.getString(R.string.play_next),
                BenflixPlayFilled,
                dismissOnClick = true,
            ) {
                actions.onClickPlayNext(index, item)
            },
        )
        add(
            DialogItem(
                resources.getString(R.string.remove_from_queue),
                BenflixIcon.TRASH.vector,
                dismissOnClick = true,
            ) {
                actions.onClickRemoveFromQueue(index, item)
            },
        )
        if (item.albumId != null) {
            add(
                DialogItem(
                    resources.getString(R.string.go_to_album),
                    BenflixIcon.ARROW.vector,
                    dismissOnClick = true,
                ) {
                    actions.onClickGoToAlbum.invoke(item.albumId)
                },
            )
        }
        if (item.artistId != null) {
            add(
                DialogItem(
                    resources.getString(R.string.go_to_artist),
                    BenflixIcon.ARROW.vector,
                    dismissOnClick = true,
                ) {
                    actions.onClickGoToArtist.invoke(item.artistId)
                },
            )
        }
    }

/** Finish W1: titles with a background wallpaper of their own (an episode changes its show's) */
private val WIDE_PICTURE_TYPES = setOf(BaseItemKind.MOVIE, BaseItemKind.SERIES, BaseItemKind.EPISODE)

/** Benflix: titles whose picture the main profile can change (Redesign 2 rc-q-fix: every kind of card) */
private val POSTER_TYPES =
    setOf(
        BaseItemKind.MOVIE,
        BaseItemKind.SERIES,
        BaseItemKind.SEASON,
        BaseItemKind.BOX_SET,
        BaseItemKind.EPISODE,
        BaseItemKind.MUSIC_ALBUM,
        BaseItemKind.MUSIC_ARTIST,
        BaseItemKind.BOOK,
        BaseItemKind.AUDIO_BOOK,
        BaseItemKind.PERSON,
        BaseItemKind.TV_CHANNEL,
    )
