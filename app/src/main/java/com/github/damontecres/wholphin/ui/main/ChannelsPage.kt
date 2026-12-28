package com.github.damontecres.wholphin.ui.main

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.key.type
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import androidx.tv.material3.Text
import com.github.damontecres.wholphin.data.ServerRepository
import com.github.damontecres.wholphin.services.ChannelPrefs
import com.github.damontecres.wholphin.services.ChannelProgram
import com.github.damontecres.wholphin.services.ChannelSchedule
import com.github.damontecres.wholphin.services.ChannelSession
import com.github.damontecres.wholphin.services.DiskCache
import com.github.damontecres.wholphin.services.KidsMode
import com.github.damontecres.wholphin.services.KnownTitle
import com.github.damontecres.wholphin.services.LiveChannels
import com.github.damontecres.wholphin.services.LiveMatch
import com.github.damontecres.wholphin.services.LiveRow
import com.github.damontecres.wholphin.services.LiveRows
import com.github.damontecres.wholphin.services.LiveTitles
import com.github.damontecres.wholphin.services.NavigationManager
import com.github.damontecres.wholphin.services.group
import com.github.damontecres.wholphin.ui.LocalImageUrlService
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
import com.github.damontecres.wholphin.ui.util.LastRemoteKey
import com.github.damontecres.wholphin.ui.util.LazyColumn
import com.github.damontecres.wholphin.ui.util.items
import com.github.damontecres.wholphin.util.WholphinDispatchers
import com.github.damontecres.wholphin.util.launch
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.withContext
import org.jellyfin.sdk.api.client.ApiClient
import org.jellyfin.sdk.model.api.BaseItemKind
import org.jellyfin.sdk.model.api.ImageType
import timber.log.Timber
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle
import java.util.UUID
import javax.inject.Inject

@HiltViewModel
class ChannelsViewModel
    @Inject
    constructor(
        private val api: ApiClient,
        private val serverRepository: ServerRepository,
        val navigationManager: NavigationManager,
        private val diskCache: DiskCache,
        private val titles: LiveTitles,
    ) : ViewModel() {
        /** Where you were in Live TV: still there after watching a channel */
        internal val place = LivePlace()

        /** The movies and shows you watched or hearted, for Shows you know */
        private val _known = MutableStateFlow<Map<String, KnownTitle>>(emptyMap())
        val known: StateFlow<Map<String, KnownTitle>> = _known

        /** The next half day of the channels that were on the screen in the guide */
        internal val later = mutableStateMapOf<UUID, List<ChannelProgram>>()
        private val asked = mutableSetOf<UUID>()

        /** False until the guide has said what's on (a TV that never opened Live TV before starts with channels alone) */
        private val _guideIn = MutableStateFlow(false)
        val guideIn: StateFlow<Boolean> = _guideIn
        private var loadedAt = 0L

        /** null while loading */
        private val _channels = MutableStateFlow<List<ChannelSchedule>?>(null)
        val channels: StateFlow<List<ChannelSchedule>?> = _channels

        init {
            reload()
        }

        fun reload() {
            _channels.value = null
            load()
            viewModelScope.launch(WholphinDispatchers.IO) { if (!KidsMode.isActive) _known.value = titles.known() }
        }

        /** The page stays open for hours on some TVs: the guide keeps up without the page starting over */
        fun keepUp() {
            if (_guideIn.value && System.currentTimeMillis() - loadedAt > KEEP_UP_MS) load()
        }

        private fun load() {
            loadedAt = System.currentTimeMillis()
            viewModelScope.launch(WholphinDispatchers.IO) {
                fun show(list: List<ChannelSchedule>) {
                    if (list.isEmpty()) return
                    _channels.value = list
                    if (list.any { s -> s.programs.any { !it.noGuide } }) _guideIn.value = true
                }
                val all =
                    try {
                        ChannelSession.load(
                            api,
                            serverRepository.currentUser?.id,
                            KidsMode.isActive,
                            // The page shows up as soon as the first channels are ready
                            onProgress = ::show,
                            diskCache = diskCache,
                        )
                    } catch (ex: CancellationException) {
                        throw ex
                    } catch (ex: Exception) {
                        Timber.e(ex, "Channels failed")
                        emptyList()
                    }
                // (a server that didn't answer for a moment leaves an open guide as it was)
                if (all.isNotEmpty() || _channels.value == null || !_guideIn.value) _channels.value = all
                _guideIn.value = true
            }
        }

        /** More of the guide for these channels, once each */
        internal fun askLater(ids: List<UUID>) {
            val new = ids.filter { asked.add(it) }
            if (new.isEmpty()) return
            viewModelScope.launch {
                val found = withContext(WholphinDispatchers.IO) { LiveChannels.later(api, serverRepository.currentUser?.id, new) }
                if (found.isEmpty()) asked.removeAll(new.toSet()) else later.putAll(found.filterValues { it.isNotEmpty() })
            }
        }

        internal suspend fun find(
            schedule: ChannelSchedule,
            program: ChannelProgram,
        ): LiveMatch? = titles.find(schedule, program)

        internal fun open(match: LiveMatch) = titles.open(match, navigationManager)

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
    val guideIn by viewModel.guideIn.collectAsState()
    // The types switched off in Edit guide are left out everywhere
    val hidden by ChannelPrefs.hidden.collectAsState()
    val shown = remember(list, hidden) { list.filter { it.group() !in hidden } }
    val place = viewModel.place
    val frame = rememberDoorFrameState(BenflixDoor.LIVE_TV)
    remember(place) { place.recall(frame) }
    DisposableEffect(Unit) { onDispose { place.keep(frame.section) } }
    val isTv = rememberIsTv()
    val config = androidx.compose.ui.platform.LocalConfiguration.current
    val wide = isTv || config.screenWidthDp > config.screenHeightDp
    // Room for the guide with its columns; an upright phone gets a list of cards
    val roomy = isTv || config.screenWidthDp >= ROOMY_WIDTH
    val sections =
        remember {
            listOf(
                DoorSection(DOOR_HOME, "On now", BenflixIcon.LIVE),
                DoorSection(LIVE_GUIDE, "Guide", BenflixIcon.CALENDAR),
                DoorSection(LIVE_ALL, "All channels", BenflixIcon.LIST),
            )
        }
    val popups = remember { LivePopups() }
    val now = rememberMinute()
    LaunchedEffect(now) { viewModel.keepUp() }
    val favourites by ChannelPrefs.favourites.collectAsState()
    // The favorites as they were when the guide opened: making one only fills its heart, the line stays under the remote
    val order = remember(frame.section, popups.editing) { favourites }
    val lines = remember(list, shown, order) { guideChannels(list, shown, order) }
    val rows = rememberLiveRows(shown, viewModel, now)
    val toType: (String) -> Unit = { type ->
        place.from = frame.section
        place.channel = lines.firstOrNull { it.section == type }?.key
        place.go(frame, LIVE_GUIDE)
    }
    DoorFrame(frame, sections, modifier, tabs = true, tabsInHeader = true) { inner ->
        // Each word is its own page
        Box(modifier = inner) {
            androidx.compose.runtime.key(frame.section, popups.editing) {
                when {
                    frame.section == LIVE_ALL && popups.editing -> {
                        LiveEditGuide(
                            all = list,
                            frame = frame,
                            place = place,
                            wide = wide,
                            onAdd = { popups.addChannels = true },
                            onBack = {
                                place.land = true
                                popups.editing = false
                            },
                        )
                    }

                    frame.section == LIVE_ALL -> {
                        LiveAllChannels(
                            shown = shown,
                            frame = frame,
                            place = place,
                            wide = wide,
                            onType = toType,
                            onEdit = {
                                place.land = true
                                popups.editing = true
                            },
                        )
                    }

                    frame.section == LIVE_GUIDE && roomy -> {
                        LiveGuide(lines, viewModel.later, viewModel::askLater, frame, now, popups, place, viewModel::watch)
                    }

                    frame.section == LIVE_GUIDE -> {
                        PhoneLiveGuide(lines, viewModel.later, viewModel::askLater, frame, now, popups, place, viewModel::watch)
                    }

                    // (until the guide says what's on, there is nothing to make rows of)
                    rows == null || !guideIn -> {
                        LoadingPage(Modifier.fillMaxSize().padding(top = LocalTopBarOverlap.current), shape = LoadingShape.ROWS)
                    }

                    else -> {
                        LiveOnNow(
                            rows = rows,
                            now = now,
                            frame = frame,
                            popups = popups,
                            place = place,
                            wide = wide,
                            onWatch = { viewModel.watch(it.schedule) },
                            onMore = toType,
                        )
                    }
                }
            }
        }
    }
    LaunchedEffect(frame.section) { if (frame.section != LIVE_ALL) popups.editing = false }
    LivePopupsHost(popups, list, now, viewModel)
}

/**
 * On now's rows. They are made again when more of the guide comes in, and every few minutes, but never while the remote
 * is moving: a movie that has been on too long to be just starting waits until you've stopped. Null until the first are made.
 */
@Composable
private fun rememberLiveRows(
    shown: List<ChannelSchedule>,
    viewModel: ChannelsViewModel,
    now: Long,
): List<LiveRow>? {
    val counts by ChannelPrefs.counts.collectAsState()
    val known by viewModel.known.collectAsState()
    var rows by remember { mutableStateOf<List<LiveRow>?>(null) }
    val tick = now / ROWS_EVERY_MS
    LaunchedEffect(shown, known, counts, tick) {
        while (rows != null && android.os.SystemClock.uptimeMillis() - LastRemoteKey.pressAt < ROWS_REST_MS) delay(ROWS_REST_MS)
        rows = withContext(WholphinDispatchers.Default) { LiveRows.build(shown, counts, known, System.currentTimeMillis()) }
    }
    return rows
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
    var addChannels by mutableStateOf(false)

    /** Edit guide is open, over All channels */
    var editing by mutableStateOf(false)

    /** A show held on: everything you can do with it */
    var menu by mutableStateOf<LivePick?>(null)

    /** A channel's own page */
    var channel by mutableStateOf<ChannelSchedule?>(null)
}

/** Where you are in Live TV. Nothing draws from it: each page reads it once, when it opens. */
internal class LivePlace {
    private var section: String? = null

    /** On now: the row, and the card in it */
    var row: String? = null
    var index = 0

    /** Guide: the line ([GuideChannel.key]) */
    var channel: String? = null

    /** All channels: the type */
    var type: String? = null

    /** The guide was opened from this page, so Back goes there */
    var from: String? = null

    /** The next page takes the remote (it was opened with OK or Back, not from the words along the top) */
    var land = false

    /** You pressed something since the page opened */
    var moved = false

    fun go(
        frame: DoorFrameState,
        to: String,
    ) {
        land = true
        frame.pick(to)
    }

    /** Back from a channel you're where you were; opening Live TV again within 10 minutes as well */
    fun recall(frame: DoorFrameState) {
        val here = section
        if (here != null) {
            frame.section = here
            return
        }
        val spot = DoorMemory.recall(BenflixDoor.LIVE_TV) ?: return
        if (spot.section == LIVE_GUIDE) {
            channel = spot.row
        } else {
            row = spot.row
            index = spot.index
        }
    }

    fun keep(on: String) {
        section = on
        val spot =
            if (on ==
                LIVE_GUIDE
            ) {
                DoorMemory.Spot(section = on, row = channel)
            } else {
                DoorMemory.Spot(section = on, row = row, index = index)
            }
        DoorMemory.keep(BenflixDoor.LIVE_TV, spot)
    }
}

/** Live TV's words besides On now (the frame's own Home) */
internal const val LIVE_GUIDE = "guide"
internal const val LIVE_ALL = "all-channels"

private const val ROOMY_WIDTH = 600
private const val ROWS_EVERY_MS = 5 * 60_000L
private const val ROWS_REST_MS = 4_000L
private const val KEEP_UP_MS = 30 * 60_000L

@Composable
private fun LivePopupsHost(
    popups: LivePopups,
    all: List<ChannelSchedule>,
    now: Long,
    viewModel: ChannelsViewModel,
) {
    val favourites by ChannelPrefs.favourites.collectAsState()
    if (popups.addChannels) {
        AddChannelsDialog(list = all, favourites = favourites, onDismiss = { popups.addChannels = false })
    }
    popups.menu?.let { (schedule, program) ->
        LiveMenu(
            schedule = schedule,
            program = program,
            now = now,
            find = viewModel::find,
            onWatch = { viewModel.watch(schedule) },
            onMatch = viewModel::open,
            onChannel = { popups.channel = schedule },
            onDismiss = { popups.menu = null },
        )
    }
    popups.channel?.let { schedule ->
        LaunchedEffect(schedule.live.id) { viewModel.askLater(listOf(schedule.live.id)) }
        var match by remember(schedule.live.id) { mutableStateOf<LiveMatch?>(null) }
        LaunchedEffect(schedule.live.id) { match = schedule.programAt(now)?.let { viewModel.find(schedule, it) } }
        ChannelTitleSheet(
            // (the page itself only knows the next two hours)
            schedule = viewModel.later[schedule.live.id]?.let { schedule.copy(programs = it) } ?: schedule,
            now = now,
            match = match,
            onMatch = {
                popups.channel = null
                viewModel.open(it)
            },
            onWatch = {
                popups.channel = null
                viewModel.watch(schedule)
            },
            onDismiss = { popups.channel = null },
        )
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
 * Glowfin L1 watching banner along the bottom after you change channel: the logo and number, the LIVE
 * pill, the channel's name (an aqua star if it's a favourite), what's on with a thin glow line, and
 * what's next. While the channel starts it says "Tuning in…"; it hides 5 seconds after the picture starts.
 */
@Composable
fun ChannelBanner(
    playing: Boolean,
    playingItemId: java.util.UUID?,
    modifier: Modifier = Modifier,
    hidden: Boolean = false,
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
        visible = banner != null && !hidden,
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
