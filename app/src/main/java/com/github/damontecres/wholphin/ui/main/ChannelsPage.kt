package com.github.damontecres.wholphin.ui.main

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.key.type
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import androidx.tv.material3.ClickableSurfaceDefaults
import androidx.tv.material3.Text
import coil3.compose.AsyncImage
import com.github.damontecres.wholphin.data.ServerRepository
import com.github.damontecres.wholphin.services.ChannelPrefs
import com.github.damontecres.wholphin.services.ChannelProgram
import com.github.damontecres.wholphin.services.ChannelReminder
import com.github.damontecres.wholphin.services.ChannelSchedule
import com.github.damontecres.wholphin.services.ChannelSession
import com.github.damontecres.wholphin.services.DiskCache
import com.github.damontecres.wholphin.services.FAVOURITES_GROUP
import com.github.damontecres.wholphin.services.KidsMode
import com.github.damontecres.wholphin.services.NavigationManager
import com.github.damontecres.wholphin.services.group
import com.github.damontecres.wholphin.ui.LocalImageUrlService
import com.github.damontecres.wholphin.ui.components.BenflixChoice
import com.github.damontecres.wholphin.ui.components.BenflixChoiceDialog
import com.github.damontecres.wholphin.ui.components.BenflixIcon
import com.github.damontecres.wholphin.ui.components.LoadingPage
import com.github.damontecres.wholphin.ui.components.LoadingShape
import com.github.damontecres.wholphin.ui.components.ProblemPage
import com.github.damontecres.wholphin.ui.door.DOOR_HOME
import com.github.damontecres.wholphin.ui.door.DoorFrame
import com.github.damontecres.wholphin.ui.door.DoorFrameState
import com.github.damontecres.wholphin.ui.door.DoorMemory
import com.github.damontecres.wholphin.ui.door.DoorSection
import com.github.damontecres.wholphin.ui.door.rememberDoorFrameState
import com.github.damontecres.wholphin.ui.nav.LocalTopBarOverlap
import com.github.damontecres.wholphin.ui.nav.tabLineDown
import com.github.damontecres.wholphin.ui.theme.BenflixColors
import com.github.damontecres.wholphin.ui.theme.BenflixDoor
import com.github.damontecres.wholphin.ui.theme.BenflixMotion
import com.github.damontecres.wholphin.ui.theme.BenflixShapes
import com.github.damontecres.wholphin.ui.theme.BenflixSpace
import com.github.damontecres.wholphin.ui.theme.BenflixType
import com.github.damontecres.wholphin.ui.theme.Glowfin
import com.github.damontecres.wholphin.ui.theme.GlowfinDisplayFont
import com.github.damontecres.wholphin.ui.theme.GlowfinTheme
import com.github.damontecres.wholphin.ui.touch.rememberIsTv
import com.github.damontecres.wholphin.ui.tryRequestFocus
import com.github.damontecres.wholphin.ui.util.Surface
import com.github.damontecres.wholphin.ui.util.items
import com.github.damontecres.wholphin.ui.util.scrollAsOneBlock
import com.github.damontecres.wholphin.util.WholphinDispatchers
import com.github.damontecres.wholphin.util.launch
import com.github.damontecres.wholphin.util.rememberCoroutineScope
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import org.jellyfin.sdk.api.client.ApiClient
import org.jellyfin.sdk.model.api.BaseItemKind
import org.jellyfin.sdk.model.api.ImageType
import timber.log.Timber
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle
import javax.inject.Inject

@HiltViewModel
class ChannelsViewModel
    @Inject
    constructor(
        private val api: ApiClient,
        private val serverRepository: ServerRepository,
        val navigationManager: NavigationManager,
        private val diskCache: DiskCache,
    ) : ViewModel() {
        /** null while loading */
        private val _channels = MutableStateFlow<List<ChannelSchedule>?>(null)
        val channels: StateFlow<List<ChannelSchedule>?> = _channels

        init {
            reload()
        }

        fun reload() {
            _channels.value = null
            viewModelScope.launch(WholphinDispatchers.IO) {
                _channels.value =
                    try {
                        ChannelSession.load(
                            api,
                            serverRepository.currentUser?.id,
                            KidsMode.isActive,
                            // The guide shows up as soon as the first channels are ready
                            onProgress = { if (it.isNotEmpty()) _channels.value = it },
                            diskCache = diskCache,
                        )
                    } catch (ex: CancellationException) {
                        throw ex
                    } catch (ex: Exception) {
                        Timber.e(ex, "Channels failed")
                        emptyList()
                    }
            }
        }

        fun watch(schedule: ChannelSchedule) = ChannelSession.tune(navigationManager, schedule)
    }

/** What a program is called in the guide: the show's name for an episode */
internal fun ChannelProgram.name(): String =
    if (noGuide) {
        "Live"
    } else if (item.type == BaseItemKind.EPISODE) {
        item.data.seriesName ?: item.title.orEmpty()
    } else {
        item.title.orEmpty()
    }

/** A row of the phone's list: a group heading, or a channel */
private sealed interface GuideEntry {
    data class Heading(
        val name: String,
    ) : GuideEntry

    data class Channel(
        val schedule: ChannelSchedule,
        /** A copy of a favourite at the top of the guide (it still shows in its own type too) */
        val favourite: Boolean = false,
    ) : GuideEntry
}

private val timeFormat = DateTimeFormatter.ofLocalizedTime(FormatStyle.SHORT)

internal fun clock(ms: Long): String = timeFormat.format(Instant.ofEpochMilli(ms).atZone(ZoneId.systemDefault()))

/**
 * Live TV. Light Trails (Ben 2026-12-26 "Build it then"): on TVs and wide screens the page opens straight on the guide
 * ([LiveGuide]) and every channel type is a page of its own along the top. An upright phone keeps its Now / Next list
 * ([NowNextGuide]). Real live channels only (Ben, Nov 2026): the old home-made channels and "Make a channel" are gone.
 * Pick what's on now to jump in where the channel is; in the player, Up/Down changes channel.
 */
@Composable
fun ChannelsPage(
    modifier: Modifier = Modifier,
    viewModel: ChannelsViewModel = hiltViewModel(),
) {
    val channels by viewModel.channels.collectAsState()
    // Back in the guide means you're not flipping channels any more
    LaunchedEffect(Unit) { ChannelSession.stopWatching() }
    val list = channels
    // Opening from Home: the door colour waits for the channels, then fades onto the page
    LaunchedEffect(list != null) { if (list != null) DoorWipe.ready() }
    if (list == null) {
        LoadingPage(modifier.fillMaxSize().padding(top = LocalTopBarOverlap.current), shape = LoadingShape.GUIDE)
        return
    }
    if (list.isEmpty()) {
        // Design check (Ben 2026-11-24): the same friendly empty page as everywhere else, not a plain line of text
        ProblemPage(
            title = if (KidsMode.isActive) "Live TV isn't on for Kids" else "No live channels yet",
            line =
                if (KidsMode.isActive) {
                    "Ask a grown-up to switch profiles to watch Live TV."
                } else {
                    "Tower adds them when Live TV is set up. If it already is, try again in a moment."
                },
            icon = BenflixIcon.LIVE,
            modifier = modifier,
            onClick = if (KidsMode.isActive) null else viewModel::reload,
        )
        return
    }
    // Hidden channel types ("Edit types") are left out of the guide.
    val hidden by ChannelPrefs.hidden.collectAsState()
    val shown = remember(list, hidden) { list.filter { it.group() !in hidden } }
    val frame = rememberDoorFrameState(BenflixDoor.LIVE_TV)
    val recentKeys by ChannelPrefs.recent.collectAsState()
    val hasRecent = remember(recentKeys, list) { recentKeys.any { k -> list.any { it.key == k } } }
    val isTv = rememberIsTv()
    val config = androidx.compose.ui.platform.LocalConfiguration.current
    val wide = isTv || config.screenWidthDp > config.screenHeightDp
    // Room for the guide with its times; an upright phone gets the Now / Next list
    val roomy = isTv || config.screenWidthDp >= ROOMY_WIDTH
    val sections =
        remember(hasRecent, shown, roomy) {
            buildList {
                add(DoorSection(DOOR_HOME, "Guide", BenflixIcon.CALENDAR))
                add(DoorSection(LIVE_FAVOURITES, "Favourites", BenflixIcon.STAR))
                // Calm E1 (Ben 2026-12-03): the Sports tab and Follow your teams are removed for good; sports
                // channels stay in the guide as a normal type
                if (hasRecent) add(DoorSection(LIVE_RECENT, "Recently watched", BenflixIcon.REFRESH))
                if (roomy) {
                    val types = shown.map { it.group() }.distinct()
                    if (types.size > 1) {
                        types.forEach { add(DoorSection(LIVE_TYPE + it, liveTypeName(it), BenflixIcon.LIVE)) }
                    }
                    if (!KidsMode.isActive) add(DoorSection(LIVE_EDIT, "Edit guide", BenflixIcon.LIST))
                }
            }
        }
    val popups = remember { LivePopups() }
    val now = rememberMinute()
    DoorFrame(frame, sections, modifier, tabs = true, tabsInHeader = true) { inner ->
        // TV and wide screens: the tabs sit over the top of the page, so the page starts under them.
        // Phones: the usual side margins (the tabs already sit above the page)
        val placed =
            if (wide) {
                Modifier.padding(top = LocalTopBarOverlap.current)
            } else {
                Modifier.padding(start = BenflixSpace.phoneEdge, end = 8.dp)
            }
        // Each tab is its own page, so switching starts it at the top
        Box(modifier = inner.then(placed)) {
            androidx.compose.runtime.key(frame.section) {
                if (roomy) {
                    LiveGuide(
                        all = list,
                        list = shown,
                        view = frame.section,
                        frame = frame,
                        now = now,
                        popups = popups,
                        onWatch = viewModel::watch,
                    )
                } else {
                    NowNextGuide(list, shown, frame.section, frame, now, popups, viewModel::watch)
                }
            }
        }
    }
    LivePopupsHost(popups, list, now, viewModel::watch)
}

/** The time now, moved on at each whole minute, so "on now" keeps up while the guide stays open */
@Composable
private fun rememberMinute(): Long {
    var now by remember { mutableLongStateOf(System.currentTimeMillis()) }
    LaunchedEffect(Unit) {
        while (true) {
            delay(60_000L - System.currentTimeMillis() % 60_000L)
            now = System.currentTimeMillis()
        }
    }
    return now
}

/** The panels and boxes that open over Live TV; one at a time */
@Stable
internal class LivePopups {
    var types by mutableStateOf(false)
    var addChannels by mutableStateOf(false)

    /** A later show: Remind me, watch the channel now, or star it */
    var later by mutableStateOf<LivePick?>(null)

    /** A channel's own page */
    var channel by mutableStateOf<ChannelSchedule?>(null)
}

/** Live TV's tabs besides Guide (the frame's own Home) */
internal const val LIVE_FAVOURITES = "favourites"
internal const val LIVE_RECENT = "recent"
internal const val LIVE_EDIT = "edit"

/** Each channel type is a page of its own: this and the type's name */
internal const val LIVE_TYPE = "type:"

/** What a type is called along the top (channels with a number that fits no type have none) */
internal fun liveTypeName(group: String): String = if (group == "Live TV") "More channels" else group

private const val ROOMY_WIDTH = 600

/** Upright phones: what's on your channel, Recently watched, then a plain Now / Next list by type */
@OptIn(androidx.compose.foundation.ExperimentalFoundationApi::class)
@Composable
private fun NowNextGuide(
    all: List<ChannelSchedule>,
    list: List<ChannelSchedule>,
    view: String,
    frame: DoorFrameState,
    now: Long,
    popups: LivePopups,
    onWatch: (ChannelSchedule) -> Unit,
) {
    val onlyFavourites = view == LIVE_FAVOURITES
    val onlyRecent = view == LIVE_RECENT
    val calm = GlowfinTheme.calm
    // Headings between the types (only when more than one shows, like in Favourites)
    val severalTypes = remember(list) { list.map { it.group() }.distinct().size > 1 }
    val favourites by ChannelPrefs.favourites.collectAsState()
    val listState = rememberLazyListState()
    val byKey = remember(all) { all.associateBy { it.key } }
    val favouriteChannels = remember(favourites, byKey) { favourites.mapNotNull { byKey[it] } }
    val recentKeys by ChannelPrefs.recent.collectAsState()
    val recentChannels = remember(recentKeys, byKey) { recentKeys.mapNotNull { byKey[it] } }
    // Favourites are the guide's first group, then every type as before.
    // The Favourites and Recently watched tabs show only those channels, with no headings.
    val entries =
        remember(list, favouriteChannels, recentChannels, view) {
            buildList<GuideEntry> {
                if (onlyFavourites) {
                    favouriteChannels.forEach { add(GuideEntry.Channel(it, favourite = true)) }
                    return@buildList
                }
                if (onlyRecent) {
                    recentChannels.forEach { add(GuideEntry.Channel(it)) }
                    return@buildList
                }
                if (favouriteChannels.isNotEmpty()) {
                    add(GuideEntry.Heading(FAVOURITES_GROUP))
                    favouriteChannels.forEach { add(GuideEntry.Channel(it, favourite = true)) }
                }
                var last: String? = null
                list.forEach { schedule ->
                    val group = schedule.group()
                    if ((severalTypes || favouriteChannels.isNotEmpty()) && group != last) add(GuideEntry.Heading(group))
                    last = group
                    add(GuideEntry.Channel(schedule))
                }
            }
        }
    // Glowfin L1: the type chips beside "Guide" jump to that type's first channel
    val groupStarts =
        remember(entries) { entries.mapIndexedNotNull { i, e -> if (e is GuideEntry.Heading) e.name to i else null } }
    var pickedGroup by remember { mutableStateOf<String?>(null) }
    val suggestion = rememberSuggestedFavourite(byKey, recentKeys, favourites)
    // The Recently watched row only shows on the Guide tab (its own tab lists those channels instead)
    val showRecent = view == DOOR_HOME && recentChannels.isNotEmpty()
    // The guide's heading comes after the Recently watched row (when there is one), then its column names
    val titleIndex = if (showRecent) 1 else 0
    val scope = rememberCoroutineScope()
    frame.toTop = { scope.launch { listState.animateScrollToItem(0) } }
    LaunchedEffect(Unit) { snapshotFlow { listState.firstVisibleItemIndex == 0 }.collect { frame.atTop = it } }
    RememberLiveSpot(view, listState)
    val firstOpen = remember { frame.picks == 0 }
    LaunchedEffect(Unit) {
        if (!firstOpen) return@LaunchedEffect
        // Opening Live TV again within 10 minutes comes back to the same tab and part of the page
        DoorMemory.recall(BenflixDoor.LIVE_TV)?.takeIf { it.scroll > 0 && it.section == view }?.let {
            listState.scrollToItem(it.scroll, it.scrollOffset)
        }
    }
    Column(
        verticalArrangement = Arrangement.spacedBy(10.dp),
        modifier = Modifier.padding(top = 12.dp, start = 8.dp),
    ) {
        // What's on the first favourite (or the first channel)
        val first =
            remember(favouriteChannels, list, now) {
                (favouriteChannels.firstOrNull() ?: list.firstOrNull())?.let { s -> s.programAt(now)?.let { s to it } }
            }
        GuideHeader(pair = first, now = now)
        LazyColumn(
            state = listState,
            verticalArrangement = Arrangement.spacedBy(6.dp),
            modifier = Modifier.fillMaxSize(),
        ) {
            // Recently watched, then the full guide (favourites first)
            if (showRecent) {
                item(key = "row-recent") {
                    ChannelTileRow(title = "Recently watched") {
                        items(recentChannels, key = { "r-${it.key}" }) { schedule ->
                            RecentCard(
                                schedule = schedule,
                                width = 132.dp,
                                onClick = { onWatch(schedule) },
                                onLongClick = { ChannelPrefs.toggleFavourite(schedule.key) },
                            )
                        }
                    }
                }
            }
            // "Guide", a chip for each type (favourites first), Edit types and Add channels
            item(key = "guide-title") {
                Column {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        // The chips slide sideways rather than squash
                        modifier =
                            Modifier
                                .padding(top = 10.dp, bottom = 4.dp)
                                .tabLineDown(null)
                                .horizontalScroll(rememberScrollState()),
                    ) {
                        Text(
                            text =
                                when {
                                    onlyFavourites -> "Favourites"
                                    onlyRecent -> "Recently watched"
                                    else -> "Guide"
                                },
                            fontFamily = GlowfinDisplayFont,
                            fontSize = BenflixType.rowName,
                            fontWeight = if (calm) FontWeight.Medium else FontWeight.Bold,
                            color = Glowfin.Text,
                            modifier = Modifier.padding(end = 8.dp),
                        )
                        if (view == DOOR_HOME) {
                            groupStarts.forEach { (name, index) ->
                                LiveChip(
                                    label = groupLabel(name),
                                    selected = pickedGroup == name,
                                    onClick = {
                                        pickedGroup = name
                                        scope.launch { listState.animateScrollToItem(titleIndex + 2 + index) }
                                    },
                                )
                            }
                        }
                        // Calm V2: Edit types and Add channels are grey words after a thin divider, so they don't look
                        // like channel types
                        if (calm) {
                            Box(
                                Modifier
                                    .padding(horizontal = 4.dp)
                                    .width(1.dp)
                                    .height(18.dp)
                                    .background(Glowfin.Line),
                            )
                        }
                        if (view == DOOR_HOME) {
                            LiveChip("Edit types", selected = false, onClick = { popups.types = true }, quiet = true)
                        }
                        LiveChip(
                            if (calm) "Add channels" else "+  Add channels",
                            selected = false,
                            onClick = { popups.addChannels = true },
                            quiet = true,
                        )
                    }
                    // Watched a channel 3 times and it isn't a favourite yet: offer to add it
                    suggestion.channel?.let { schedule ->
                        Box(Modifier.padding(top = 8.dp)) {
                            SuggestFavouriteTile(schedule.title, onAdd = suggestion.add, onNo = suggestion.decline)
                        }
                    }
                }
            }
            if (entries.isEmpty()) {
                item(key = "empty") {
                    Text(
                        text =
                            if (onlyFavourites) {
                                "No favourites yet. Press and hold a channel, or pick Add channels."
                            } else {
                                "No channels here yet."
                            },
                        fontSize = BenflixType.body,
                        color = Glowfin.Dim,
                        modifier = Modifier.padding(vertical = 12.dp),
                    )
                }
            }
            stickyHeader(key = "ruler") { NowNextHeader() }
            items(
                entries,
                key = {
                    when (it) {
                        is GuideEntry.Heading -> "h-${it.name}"
                        is GuideEntry.Channel -> (if (it.favourite) "fav-" else "") + it.schedule.live.id
                    }
                },
            ) { entry ->
                when (entry) {
                    is GuideEntry.Heading -> {
                        GroupHeading(entry.name)
                    }

                    is GuideEntry.Channel -> {
                        NowNextRow(
                            schedule = entry.schedule,
                            now = now,
                            starred = entry.schedule.key in favourites,
                            onClick = { onWatch(entry.schedule) },
                            onLongClick = { popups.channel = entry.schedule },
                        )
                    }
                }
            }
        }
    }
}

/** Keeps which tab and how far down you were, for opening Live TV again within 10 minutes */
@Composable
internal fun RememberLiveSpot(
    view: String,
    listState: LazyListState,
) {
    DisposableEffect(Unit) {
        onDispose {
            DoorMemory.keep(
                BenflixDoor.LIVE_TV,
                DoorMemory.Spot(
                    section = view,
                    scroll = listState.firstVisibleItemIndex,
                    scrollOffset = listState.firstVisibleItemScrollOffset,
                ),
            )
        }
    }
}

/** A channel watched 3 times that isn't a favourite yet, and what its two answers do */
internal class SuggestedFavourite(
    val channel: ChannelSchedule?,
    val add: () -> Unit,
    val decline: () -> Unit,
)

@Composable
internal fun rememberSuggestedFavourite(
    byKey: Map<String, ChannelSchedule>,
    recentKeys: List<String>,
    favourites: List<String>,
): SuggestedFavourite {
    var declined by remember { mutableStateOf(emptySet<String>()) }
    return remember(recentKeys, favourites, byKey, declined) {
        val channel = ChannelPrefs.suggestion(recentKeys)?.takeIf { it !in declined }?.let { byKey[it] }
        SuggestedFavourite(
            channel,
            add = { channel?.let { ChannelPrefs.toggleFavourite(it.key) } },
            decline = {
                channel?.let {
                    ChannelPrefs.declineSuggestion(it.key)
                    declined = declined + it.key
                }
            },
        )
    }
}

@Composable
private fun LivePopupsHost(
    popups: LivePopups,
    all: List<ChannelSchedule>,
    now: Long,
    onWatch: (ChannelSchedule) -> Unit,
) {
    val favourites by ChannelPrefs.favourites.collectAsState()
    val reminders by ChannelPrefs.reminders.collectAsState()
    val calm = GlowfinTheme.calm
    if (popups.types) {
        val groups = remember(all) { all.map { it.group() }.distinct() }
        val hiddenNow by ChannelPrefs.hidden.collectAsState()
        HideTypesDialog(groups = groups, hidden = hiddenNow) { popups.types = false }
    }
    if (popups.addChannels) {
        AddChannelsDialog(list = all, favourites = favourites, onDismiss = { popups.addChannels = false })
    }
    popups.later?.let { (schedule, program) ->
        val reminded = reminders.any { it.key == schedule.key && it.startMs == program.startMs }
        val starred = schedule.key in favourites
        if (calm) {
            // Calm V5 (Ben 2026-12-02): the same plain side panel as More on title pages, rows of words with a line icon
            LiveShowPanel(
                title = program.name(),
                subtitle = "${schedule.number}  ${schedule.title}  ·  ${clock(program.startMs)} – ${clock(program.endMs)}",
                story = program.item.data.overview,
                rows =
                    listOfNotNull(
                        if (KidsMode.isActive) {
                            null
                        } else {
                            LiveShowRow(
                                if (reminded) "Cancel the reminder" else "Remind me",
                                BenflixIcon.BELL,
                            ) { ChannelPrefs.toggleReminder(ChannelReminder(schedule.key, program.startMs, program.name())) }
                        },
                        if (KidsMode.isActive || program.noGuide) {
                            null
                        } else {
                            val every = ChannelPrefs.isEveryTime(schedule.key, program.name())
                            LiveShowRow(if (every) "Stop reminding me every time" else "Remind me every time", BenflixIcon.REFRESH) {
                                ChannelPrefs.toggleEveryTime(schedule.key, program.name())
                                ChannelPrefs.addEveryTime(ChannelSession.lineup)
                            }
                        },
                        LiveShowRow("Watch this channel now", BenflixIcon.PLAY) { onWatch(schedule) },
                        LiveShowRow(if (starred) "Remove from favourites" else "Add to favourites", BenflixIcon.STAR) {
                            ChannelPrefs.toggleFavourite(schedule.key)
                        },
                    ),
                onDismiss = { popups.later = null },
            )
            return@let
        }
        BenflixChoiceDialog(
            title = program.name(),
            subtitle = "${schedule.number}  ${schedule.title}  ·  ${clock(program.startMs)} – ${clock(program.endMs)}",
            choices =
                listOfNotNull(
                    if (KidsMode.isActive) {
                        null
                    } else {
                        BenflixChoice(
                            label = if (reminded) "Cancel the reminder" else "Remind me",
                            note = if (reminded) null else "A small note shows a minute before it starts",
                            onClick = { ChannelPrefs.toggleReminder(ChannelReminder(schedule.key, program.startMs, program.name())) },
                        )
                    },
                    if (KidsMode.isActive || program.noGuide) {
                        null
                    } else {
                        val every = ChannelPrefs.isEveryTime(schedule.key, program.name())
                        BenflixChoice(
                            label = if (every) "Stop reminding me every time" else "Remind me every time",
                            note = if (every) null else "Every time ${program.name()} is on this channel",
                            onClick = {
                                ChannelPrefs.toggleEveryTime(schedule.key, program.name())
                                ChannelPrefs.addEveryTime(ChannelSession.lineup)
                            },
                        )
                    },
                    BenflixChoice("Watch this channel now", { onWatch(schedule) }),
                    BenflixChoice(
                        if (starred) "Remove from favourites" else "Add to favourites",
                        { ChannelPrefs.toggleFavourite(schedule.key) },
                    ),
                ),
            onDismissRequest = { popups.later = null },
        )
    }
    popups.channel?.let { schedule ->
        ChannelTitleSheet(
            schedule = schedule,
            now = now,
            onWatch = {
                popups.channel = null
                onWatch(schedule)
            },
            onDismiss = { popups.channel = null },
        )
    }
}

/** A titled row of channel tiles on the Live TV page */
@Composable
private fun ChannelTileRow(
    title: String,
    content: androidx.compose.foundation.lazy.LazyListScope.() -> Unit,
) {
    Column(verticalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.padding(bottom = 6.dp).scrollAsOneBlock()) {
        Text(
            text = title,
            fontSize = BenflixType.small,
            fontWeight = FontWeight.Medium,
            color = BenflixColors.Soft,
        )
        androidx.compose.foundation.lazy.LazyRow(
            horizontalArrangement = Arrangement.spacedBy(14.dp),
            contentPadding =
                androidx.compose.foundation.layout
                    .PaddingValues(end = 32.dp),
            content = content,
        )
    }
}

/** "Add <channel>?" with Add and No thanks, after a channel was watched 3 times */
@Composable
internal fun SuggestFavouriteTile(
    name: String,
    onAdd: () -> Unit,
    onNo: () -> Unit,
) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        modifier =
            Modifier
                .height(64.dp)
                .background(Glowfin.Raise, BenflixShapes.Card)
                .padding(horizontal = 12.dp),
    ) {
        Text(
            "Add $name?",
            fontSize = BenflixType.small,
            // Calm V7: a quiet dark card
            fontWeight = if (GlowfinTheme.calm) FontWeight.Medium else FontWeight.Bold,
            color = Color.White,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
        LiveChip("Add", selected = true, onClick = onAdd)
        LiveChip("No thanks", selected = false, onClick = onNo)
    }
}

/** Type a channel's name or number to add it to (or take it off) Favourites */
@Composable
private fun AddChannelsDialog(
    list: List<ChannelSchedule>,
    favourites: List<String>,
    onDismiss: () -> Unit,
) {
    var query by remember { mutableStateOf("") }
    val results = remember(query, list) { searchChannels(list, query).take(30) }
    val calm = GlowfinTheme.calm
    val isTv = rememberIsTv()
    com.github.damontecres.wholphin.ui.touch.Dialog(onDismissRequest = onDismiss) {
        Column(
            verticalArrangement = Arrangement.spacedBy(8.dp),
            modifier =
                Modifier
                    .widthIn(max = 520.dp)
                    .background(BenflixColors.Panel, BenflixShapes.Panel)
                    .padding(18.dp),
        ) {
            Text(
                "Add channels",
                fontSize = BenflixType.rowName,
                fontWeight = if (calm) FontWeight.SemiBold else FontWeight.ExtraBold,
                color = BenflixColors.Text,
            )
            Text(
                "Type a channel's name or number, then pick it.",
                fontSize = BenflixType.small,
                color = BenflixColors.Muted,
            )
            val box = remember { FocusRequester() }
            val letters =
                remember {
                    com.github.damontecres.wholphin.ui.search
                        .LetterLineState()
                }
            LaunchedEffect(Unit) {
                delay(80)
                if (calm && isTv) letters.focusLast() else box.tryRequestFocus()
            }
            if (calm && isTv) {
                // Calm V7 (Ben 2026-12-02): the same box and line of letters as Search
                com.github.damontecres.wholphin.ui.search
                    .SearchPill(query = query, modifier = Modifier.fillMaxWidth())
                com.github.damontecres.wholphin.ui.search.LetterLine(
                    query = query,
                    onQueryChange = { query = it },
                    onMic = null,
                    state = letters,
                )
            } else {
                com.github.damontecres.wholphin.ui.components.SearchEditTextBox(
                    value = query,
                    onValueChange = { query = it },
                    onSearchClick = {},
                    modifier = Modifier.fillMaxWidth().focusRequester(box),
                )
            }
            LazyColumn(
                verticalArrangement = Arrangement.spacedBy(4.dp),
                modifier = Modifier.height(320.dp),
            ) {
                items(results, key = { it.key }) { schedule ->
                    val starred = schedule.key in favourites
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        ChannelRow(
                            schedule,
                            onClick = { ChannelPrefs.toggleFavourite(schedule.key) },
                            modifier = Modifier.weight(1f),
                        )
                        // Calm V7: a gold star only on the ones already in Favourites
                        if (starred || !calm) {
                            Text(
                                text = if (starred) "★" else "☆",
                                fontSize = BenflixType.lead,
                                color = if (starred) StarGold else BenflixColors.Muted,
                                modifier = Modifier.padding(start = 10.dp),
                            )
                        }
                    }
                }
            }
        }
    }
}

/** Glowfin L1: the aqua LIVE pill */
@Composable
internal fun LivePill(modifier: Modifier = Modifier) {
    Text(
        text = "● LIVE",
        fontSize = BenflixType.tag,
        fontWeight = FontWeight.Medium,
        letterSpacing = .8.sp,
        color = Glowfin.Ink,
        modifier =
            modifier
                .background(Glowfin.Aqua, BenflixShapes.Pill)
                .padding(horizontal = 8.dp, vertical = 1.dp),
    )
}

/**
 * Glowfin L1 top area: what's on the channel (or show) the remote is on. The words sit on the left;
 * the show's picture (or the station's logo) fills the right and fades into the page.
 */
@Composable
private fun GuideHeader(
    pair: LivePick?,
    now: Long,
) {
    val imageUrlService = LocalImageUrlService.current
    Box(
        modifier =
            Modifier
                .fillMaxWidth()
                .height(PHONE_HEADER_HEIGHT),
    ) {
        if (pair != null) {
            val (schedule, program) = pair
            // The guide loads its shows without picture info (to stay fast), so ask the server
            // for the show's own picture by its id, else the station's logo
            val urls =
                remember(program.item.id) {
                    fun url(itemId: java.util.UUID) =
                        imageUrlService.getItemImageUrl(
                            itemId = itemId,
                            imageType = ImageType.PRIMARY,
                            fillWidth = 480,
                            fillHeight = 270,
                        )
                    listOfNotNull(if (program.noGuide) null else url(program.item.id), url(schedule.live.id))
                }
            var attempt by remember(program.item.id) { mutableIntStateOf(0) }
            val isLogo = attempt == urls.lastIndex
            Box(
                modifier =
                    Modifier
                        .align(Alignment.CenterEnd)
                        .fillMaxHeight()
                        .aspectRatio(16f / 9f),
            ) {
                AsyncImage(
                    model = urls.getOrNull(attempt),
                    contentDescription = null,
                    contentScale = if (isLogo) ContentScale.Fit else ContentScale.Crop,
                    onError = { if (attempt < urls.lastIndex) attempt++ },
                    modifier =
                        Modifier
                            .fillMaxSize()
                            .padding(if (isLogo) 28.dp else 0.dp),
                )
                // The fade into the page on the left and along the bottom
                Box(
                    Modifier
                        .fillMaxSize()
                        .background(Brush.horizontalGradient(0f to BenflixColors.Tray, .55f to Color.Transparent)),
                )
                Box(
                    Modifier
                        .fillMaxSize()
                        .background(Brush.verticalGradient(.6f to Color.Transparent, 1f to BenflixColors.Tray)),
                )
            }
        }
        Column(
            verticalArrangement = Arrangement.spacedBy(4.dp, Alignment.CenterVertically),
            modifier =
                Modifier
                    .fillMaxHeight()
                    .fillMaxWidth(.62f),
        ) {
            if (pair == null) return@Column
            val (schedule, program) = pair
            val live = now >= program.startMs && now < program.endMs
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                if (live) LivePill()
                Text(
                    text = "${schedule.number}  ·  ${schedule.title}",
                    fontSize = BenflixType.tag,
                    fontWeight = FontWeight.Medium,
                    color = Glowfin.Dim,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            Text(
                text = program.name(),
                fontFamily = GlowfinDisplayFont,
                fontWeight = FontWeight.SemiBold,
                fontSize = BenflixType.lead,
                lineHeight = 22.sp,
                color = Glowfin.Text,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            if (!program.noGuide) {
                val next = schedule.programs.firstOrNull { it.startMs >= program.endMs && !it.noGuide }
                Text(
                    text =
                        "${clock(program.startMs)} – ${clock(program.endMs)}" +
                            (next?.let { "  ·  Next: ${it.name()}" } ?: ""),
                    fontSize = BenflixType.small,
                    color = BenflixColors.Soft,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            if (program.item.type == BaseItemKind.EPISODE) {
                val season = program.item.data.parentIndexNumber
                val episode = program.item.data.indexNumber
                Text(
                    text =
                        listOfNotNull(
                            if (season != null && episode != null) "S$season E$episode" else null,
                            program.item.name,
                        ).joinToString("  ·  "),
                    fontSize = BenflixType.small,
                    fontWeight = FontWeight.Medium,
                    color = Glowfin.Text,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            program.item.data.overview?.let {
                Text(
                    text = it,
                    fontSize = BenflixType.small,
                    color = BenflixColors.Soft,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            if (live && !program.noGuide) {
                val progress = ((now - program.startMs).toFloat() / (program.endMs - program.startMs)).coerceIn(0f, 1f)
                Box(
                    modifier =
                        Modifier
                            .padding(top = 4.dp)
                            .width(220.dp)
                            .height(4.dp)
                            .background(Color.White.copy(alpha = .14f), BenflixShapes.Small),
                ) {
                    Box(
                        Modifier
                            .fillMaxHeight()
                            .fillMaxWidth(progress)
                            .background(Glowfin.GlowAcross, BenflixShapes.Small),
                    )
                }
            }
        }
    }
}

/** Glowfin L1 phones: the Now / Next list's column names (stays at the top while scrolling) */
@Composable
private fun NowNextHeader() {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier.fillMaxWidth().background(BenflixColors.Tray).padding(vertical = 4.dp),
    ) {
        Text("Channel", fontSize = BenflixType.tag, color = Glowfin.Dim, modifier = Modifier.width(NOW_NEXT_CHANNEL))
        Text("Now", fontSize = BenflixType.tag, color = Glowfin.Dim, modifier = Modifier.weight(1.3f))
        Text("Next", fontSize = BenflixType.tag, color = Glowfin.Dim, modifier = Modifier.weight(1f))
    }
}

/** Glowfin L1 phones: one channel in the Now / Next list. Tap to watch, hold for the channel's page */
@Composable
private fun NowNextRow(
    schedule: ChannelSchedule,
    now: Long,
    starred: Boolean,
    onClick: () -> Unit,
    onLongClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val on = schedule.programAt(now)
    val next = on?.let { current -> schedule.programs.firstOrNull { it.startMs >= current.endMs && !it.noGuide } }
    // Calm V10 (Ben 2026-12-02): a plain Now / Next list. One tap plays the channel, hold for its page; what's on now
    // in white with a thin aqua line for how far in, what's next in grey
    val calm = GlowfinTheme.calm
    Surface(
        onClick = onClick,
        onLongClick = onLongClick,
        shape = ClickableSurfaceDefaults.shape(BenflixShapes.Card),
        colors =
            ClickableSurfaceDefaults.colors(
                containerColor = Color.Transparent,
                contentColor = Glowfin.Text,
                focusedContainerColor = Glowfin.FocusRow,
                focusedContentColor = Glowfin.Text,
            ),
        border =
            if (calm) {
                ClickableSurfaceDefaults.border()
            } else {
                com.github.damontecres.wholphin.ui.nav
                    .focusRing(BenflixShapes.Card)
            },
        scale = ClickableSurfaceDefaults.scale(focusedScale = 1f),
        modifier = modifier.fillMaxWidth().height(52.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxSize()) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                modifier = Modifier.width(NOW_NEXT_CHANNEL),
            ) {
                ChannelLogo(schedule, size = 36.dp, wide = true)
                Text(
                    text = (if (starred) "★ " else "") + schedule.number,
                    fontSize = BenflixType.tag,
                    color = if (starred) StarGold else Glowfin.Dim,
                    maxLines = 1,
                )
            }
            Column(modifier = Modifier.weight(1.3f).padding(end = 6.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(
                    text = on?.name().orEmpty(),
                    fontSize = BenflixType.small,
                    fontWeight = if (calm) FontWeight.Medium else FontWeight.SemiBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                if (calm && on != null && !on.noGuide && on.endMs > on.startMs) {
                    com.github.damontecres.wholphin.ui.detail.title.CalmProgressBar(
                        progress = ((now - on.startMs).toFloat() / (on.endMs - on.startMs)).coerceIn(0f, 1f),
                        width = 72.dp,
                    )
                }
            }
            Text(
                text = next?.name().orEmpty(),
                fontSize = BenflixType.small,
                color = Glowfin.Dim,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f).padding(end = 6.dp),
            )
        }
    }
}

private val NOW_NEXT_CHANNEL = 116.dp

/**
 * Glowfin L1 watching banner along the bottom after you change channel: the logo and number, the LIVE
 * pill, the channel's name (an aqua star if it's a favourite), what's on with a thin glow line, and
 * what's next. While the channel starts it says "Tuning in…"; it hides 5 seconds after the picture starts.
 */
@Composable
fun ChannelBanner(
    playing: Boolean,
    playingItemId: java.util.UUID?,
    modifier: Modifier = Modifier,
) {
    val rawBanner by ChannelSession.banner.collectAsState()
    // Only while the player is showing the channel that was tuned in. A banner left over from
    // Live TV must never show over a movie or episode started from somewhere else.
    val watching = ChannelSession.isWatching(playingItemId)
    // (Hidden, not cleared: while flipping channels the old player can still be on screen for a moment)
    val banner = rawBanner?.takeIf { watching }
    LaunchedEffect(banner, playing) {
        if (banner != null) {
            // If the channel never starts, don't leave "Tuning in…" up forever
            delay(if (playing) BANNER_MS else 20_000L)
            ChannelSession.clearBanner()
        }
    }
    val favourites by ChannelPrefs.favourites.collectAsState()
    val imageUrlService = LocalImageUrlService.current
    AnimatedVisibility(
        visible = banner != null,
        enter = fadeIn(BenflixMotion.enter()),
        exit = fadeOut(BenflixMotion.exit()),
        modifier = modifier,
    ) {
        val info = banner ?: return@AnimatedVisibility
        val now = remember(info) { System.currentTimeMillis() }
        Row(
            verticalAlignment = Alignment.Bottom,
            horizontalArrangement = Arrangement.spacedBy(18.dp),
            modifier =
                Modifier
                    .fillMaxWidth()
                    // Calm V4 (Ben 2026-12-02): a plain black fade at the bottom, no panel or glow
                    .background(Brush.verticalGradient(listOf(Color.Transparent, Color.Black.copy(alpha = .92f))))
                    .padding(start = BenflixSpace.tvOuterEdge, end = BenflixSpace.tvOuterEdge, top = 40.dp, bottom = 28.dp),
        ) {
            Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(4.dp)) {
                val logo =
                    remember(info.channelId) {
                        imageUrlService.getItemImageUrl(itemId = info.channelId, imageType = ImageType.PRIMARY, maxWidth = 300)
                    }
                LogoPlate(
                    url = logo,
                    modifier = Modifier.width(108.dp).height(72.dp),
                    corner = 8.dp,
                    inset = 6.dp,
                )
                Text(info.number.toString(), fontSize = BenflixType.rowName, fontWeight = FontWeight.SemiBold, color = Glowfin.Text)
            }
            Column(verticalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.weight(1f)) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    if (GlowfinTheme.calm) LiveDotWords() else LivePill()
                    Text(
                        info.name,
                        fontSize = BenflixType.small,
                        color = Glowfin.Dim,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    if (info.key in favourites) Text("★", fontSize = BenflixType.body, color = StarGold)
                }
                if (!playing) {
                    Text("Tuning in…", fontSize = BenflixType.lead, color = BenflixColors.Soft)
                } else if (info.now != null) {
                    val left = ((info.endMs - now) / 60_000L).coerceAtLeast(0L)
                    Text(
                        text = info.now,
                        fontFamily = GlowfinDisplayFont,
                        fontSize = BenflixType.pageTitle,
                        fontWeight = if (GlowfinTheme.calm) FontWeight.SemiBold else FontWeight.Bold,
                        color = Glowfin.Text,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    val length = (info.endMs - info.startMs).coerceAtLeast(1L)
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        Text(clock(info.startMs), fontSize = BenflixType.small, color = BenflixColors.Soft)
                        Box(
                            Modifier
                                .widthIn(max = 420.dp)
                                .weight(1f, fill = false)
                                .fillMaxWidth()
                                .height(4.dp)
                                .clip(BenflixShapes.Small)
                                .background(Color.White.copy(alpha = .2f)),
                        ) {
                            Box(
                                Modifier
                                    .fillMaxWidth(((now - info.startMs).toFloat() / length).coerceIn(0f, 1f))
                                    .height(4.dp)
                                    .then(
                                        if (GlowfinTheme.calm) {
                                            Modifier.background(Glowfin.Aqua)
                                        } else {
                                            Modifier.background(Glowfin.GlowAcross)
                                        },
                                    ),
                            )
                        }
                        Text(clock(info.endMs), fontSize = BenflixType.small, color = BenflixColors.Soft)
                        Text(
                            text = (if (left >= 60) "${left / 60} h ${left % 60} min" else "$left min") + " left",
                            fontSize = BenflixType.small,
                            color = Glowfin.Dim,
                            maxLines = 1,
                        )
                    }
                    info.next?.let { next ->
                        Text(
                            "Next at ${clock(info.nextStartMs)}  ·  $next",
                            fontSize = BenflixType.small,
                            color = Glowfin.Dim,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
            }
        }
    }
}

private const val BANNER_MS = 5_000L

/** On phones the header (and so its 16:9 picture) is shorter, leaving room for the title */
private val PHONE_HEADER_HEIGHT = 110.dp

/** Glowfin L1: a type's name between the groups in the guide (an aqua star for Favourites) */
@Composable
private fun GroupHeading(name: String) {
    // Calm V3: small grey words; Favourites keeps its small gold star
    val calm = GlowfinTheme.calm
    Text(
        text =
            buildAnnotatedString {
                if (name == FAVOURITES_GROUP) {
                    withStyle(SpanStyle(color = StarGold)) { append("★  ") }
                    append("Favourites")
                } else {
                    append(name)
                }
            },
        fontSize = BenflixType.small,
        fontWeight = if (calm) FontWeight.Normal else FontWeight.SemiBold,
        color =
            if (calm) {
                BenflixColors.Soft
            } else if (name == FAVOURITES_GROUP) {
                StarGold
            } else {
                BenflixColors.Soft
            },
        modifier = Modifier.padding(top = 10.dp, bottom = 2.dp),
    )
}

/** One row in the calm show panel (V5) */
private data class LiveShowRow(
    val label: String,
    val icon: BenflixIcon,
    val onClick: () -> Unit,
)

/**
 * Calm V5 (Ben 2026-12-02): a later show's pop-up as the same plain panel as More on title pages. The name, the
 * channel and times in grey, the story, then rows of words with a line icon; the remote is a white bar. Back closes it.
 */
@Composable
private fun LiveShowPanel(
    title: String,
    subtitle: String,
    story: String?,
    rows: List<LiveShowRow>,
    onDismiss: () -> Unit,
) {
    com.github.damontecres.wholphin.ui.components.BenflixPanelDialog(onDismissRequest = onDismiss) {
        val first = remember { FocusRequester() }
        LaunchedEffect(Unit) { first.tryRequestFocus() }
        Column(verticalArrangement = Arrangement.spacedBy(2.dp), modifier = Modifier.fillMaxWidth()) {
            Text(
                title,
                color = BenflixColors.Text,
                fontSize = BenflixType.rowName,
                fontWeight = FontWeight.SemiBold,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
            Text(subtitle, color = BenflixColors.Soft, fontSize = BenflixType.small, maxLines = 1, overflow = TextOverflow.Ellipsis)
            if (!story.isNullOrBlank()) {
                Text(
                    story,
                    color = BenflixColors.Soft,
                    fontSize = BenflixType.small,
                    lineHeight = BenflixType.small * 1.4f,
                    maxLines = 3,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.padding(top = 6.dp),
                )
            }
            Box(Modifier.height(10.dp))
            rows.forEachIndexed { index, row ->
                var lit by remember { mutableStateOf(false) }
                Surface(
                    onClick = {
                        onDismiss()
                        row.onClick()
                    },
                    shape = ClickableSurfaceDefaults.shape(BenflixShapes.Card),
                    colors =
                        ClickableSurfaceDefaults.colors(
                            containerColor = Color.Transparent,
                            contentColor = BenflixColors.Text,
                            focusedContainerColor = BenflixColors.FocusFill,
                            focusedContentColor = BenflixColors.OnFocusFill,
                            pressedContainerColor = BenflixColors.FocusFill,
                            pressedContentColor = BenflixColors.OnFocusFill,
                        ),
                    scale = ClickableSurfaceDefaults.scale(focusedScale = 1f),
                    modifier =
                        Modifier
                            .fillMaxWidth()
                            .onFocusChanged { lit = it.isFocused }
                            .then(if (index == 0) Modifier.focusRequester(first) else Modifier),
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                        modifier = Modifier.fillMaxWidth().height(44.dp).padding(horizontal = 14.dp),
                    ) {
                        com.github.damontecres.wholphin.ui.components.BenflixIconImage(
                            row.icon,
                            if (lit) BenflixColors.OnFocusFill else BenflixColors.Soft,
                            18.dp,
                        )
                        Text(row.label, fontSize = BenflixType.body, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                }
            }
        }
    }
}
