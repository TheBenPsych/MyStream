package com.github.damontecres.wholphin.ui.main

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.gestures.BringIntoViewSpec
import androidx.compose.foundation.gestures.LocalBringIntoViewSpec
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.State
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.tv.material3.LocalContentColor
import androidx.tv.material3.Text
import com.github.damontecres.wholphin.services.ChannelPrefs
import com.github.damontecres.wholphin.services.ChannelProgram
import com.github.damontecres.wholphin.services.ChannelReminder
import com.github.damontecres.wholphin.services.ChannelSchedule
import com.github.damontecres.wholphin.services.FAVOURITES_GROUP
import com.github.damontecres.wholphin.services.showName
import com.github.damontecres.wholphin.ui.components.BenflixHeartFilled
import com.github.damontecres.wholphin.ui.components.BenflixIcon
import com.github.damontecres.wholphin.ui.components.BenflixIconImage
import com.github.damontecres.wholphin.ui.door.DOOR_HOME
import com.github.damontecres.wholphin.ui.door.DoorFrameState
import com.github.damontecres.wholphin.ui.music.MusicRowName
import com.github.damontecres.wholphin.ui.nav.LocalTopBarOverlap
import com.github.damontecres.wholphin.ui.nav.TapAgainTop
import com.github.damontecres.wholphin.ui.theme.BenflixColors
import com.github.damontecres.wholphin.ui.theme.BenflixShapes
import com.github.damontecres.wholphin.ui.theme.BenflixSpace
import com.github.damontecres.wholphin.ui.theme.BenflixType
import com.github.damontecres.wholphin.ui.theme.Glowfin
import com.github.damontecres.wholphin.ui.touch.rememberIsTv
import com.github.damontecres.wholphin.ui.tryRequestFocus
import com.github.damontecres.wholphin.ui.util.LastRemoteKey
import com.github.damontecres.wholphin.ui.util.LazyColumn
import com.github.damontecres.wholphin.ui.util.OwnPart
import com.github.damontecres.wholphin.ui.util.itemsIndexed
import com.github.damontecres.wholphin.util.launch
import com.github.damontecres.wholphin.util.rememberCoroutineScope
import kotlinx.coroutines.delay
import java.util.UUID

/** One line of the guide: a channel under its heading. A favourite is under Your favorites and under its own type. */
internal data class GuideChannel(
    val schedule: ChannelSchedule,
    val section: String,
) {
    val key: String get() = "$section ${schedule.live.id}"
}

/** Your favorites first, then every type */
internal fun guideChannels(
    all: List<ChannelSchedule>,
    /** Without the types switched off */
    shown: List<ChannelSchedule>,
    favourites: List<String>,
): List<GuideChannel> {
    val byKey = all.associateBy { it.key }
    return favourites.mapNotNull { byKey[it] }.map { GuideChannel(it, FAVOURITES_GROUP) } +
        shown.map { GuideChannel(it, it.type) }
}

/** What the guide calls a heading */
internal fun sectionWords(section: String): String = if (section == FAVOURITES_GROUP) "Your favorites" else typeWords(section)

/** A show in the guide the remote is on: its channel, and how many shows after the one on now (0 = on now) */
private data class LitShow(
    val schedule: ChannelSchedule,
    val program: ChannelProgram?,
    val ahead: Int,
)

/**
 * The guide on TVs and wide screens (Ben 2026-12-28: the first one was "way too compact to be truly useful and look at").
 * Four big channels at a time, what's on now with its picture, and the next two shows beside it, all the same width, so
 * a short show's name is never squashed. Right goes on to later shows, for every channel at once, and what's on now
 * always stays. The heading at the top left names the part of the guide you're in.
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
internal fun LiveGuide(
    channels: List<GuideChannel>,
    /** More of the guide for the channels on the screen, by the channel's id */
    later: Map<UUID, List<ChannelProgram>>,
    askLater: (List<UUID>) -> Unit,
    frame: DoorFrameState,
    now: Long,
    popups: LivePopups,
    place: LivePlace,
    onWatch: (ChannelSchedule) -> Unit,
) {
    val isTv = rememberIsTv()
    val favourites by ChannelPrefs.favourites.collectAsState()
    val reminders by ChannelPrefs.reminders.collectAsState()
    val start = remember { channels.indexOfFirst { it.key == place.channel }.coerceAtLeast(0) }
    val listState = rememberLazyListState(start)
    val landing = remember { FocusRequester() }
    LandHere(frame, landing)
    if (!isTv) TapAgainTop(listState)
    val scope = rememberCoroutineScope()

    /** The line Down from the words goes to */
    var target by remember { mutableIntStateOf(start) }
    var litRow by remember { mutableIntStateOf(start) }

    /** How many shows the two later columns have moved on */
    var shift by remember { mutableIntStateOf(0) }
    val lit = remember { mutableStateOf<LitShow?>(null) }
    var focused by remember { mutableStateOf(false) }

    val goTop = {
        shift = 0
        target = 0
        scope.launch {
            listState.scrollToItem(0)
            delay(LIVE_SETTLE_MS)
            if (isTv) landing.tryRequestFocus()
        }
        Unit
    }
    frame.toTop = goTop
    // Opened from All channels, Back goes back there; else up to the first channel, then to On now
    BackHandler {
        val from = place.from
        when {
            from != null -> {
                place.from = null
                place.go(frame, from)
            }

            if (isTv) litRow > 0 || shift > 0 else listState.firstVisibleItemIndex > 0 -> {
                goTop()
            }

            else -> {
                place.go(frame, DOOR_HOME)
            }
        }
    }
    TakeTheRemote(frame, place, landing, focused = { focused })
    // Once a line has rested on the screen, its later shows are asked for
    LaunchedEffect(channels) {
        snapshotFlow { listState.layoutInfo.visibleItemsInfo.map { it.index } }.collect { on ->
            delay(LATER_WAIT_MS)
            if (on.isNotEmpty()) {
                val from = (on.first() - 1).coerceAtLeast(0)
                val to = (on.last() + LINES).coerceAtMost(channels.lastIndex)
                askLater((from..to).map { channels[it].schedule.live.id }.distinct())
            }
        }
    }

    // Number buttons: wait a moment for more digits, then turn that channel on
    var digits by remember { mutableStateOf("") }
    LaunchedEffect(digits) {
        if (digits.isEmpty()) return@LaunchedEffect
        delay(NUMBER_WAIT_MS)
        val number = digits.toIntOrNull()
        digits = ""
        channels.firstOrNull { it.schedule.number == number }?.let { onWatch(it.schedule) }
    }

    BoxWithConstraints(
        modifier =
            Modifier
                .fillMaxSize()
                .padding(top = LocalTopBarOverlap.current, start = BenflixSpace.tvEdge, end = GUIDE_END)
                .onFocusChanged { focused = it.hasFocus }
                .onPreviewKeyEvent { event ->
                    val digit = digitOf(event) ?: return@onPreviewKeyEvent false
                    if (event.type == KeyEventType.KeyUp && digits.length < 4) digits += digit
                    true
                },
    ) {
        if (channels.isEmpty()) {
            QuietLine("Every type is switched off. All channels > Edit guide brings them back.", Modifier.padding(top = 24.dp))
            return@BoxWithConstraints
        }
        val tall = ((maxHeight - HEADINGS_TALL - STORY_TALL - LINE_GAP * (LINES - 1)) / LINES).coerceIn(72.dp, 104.dp)
        // A narrow tablet has room for one later show
        val slots = if (maxWidth < 680.dp) 1 else 2
        Column {
            GuideHeadings(
                section = {
                    val at = if (isTv) litRow else listState.firstVisibleItemIndex
                    channels.getOrNull(at)?.section.orEmpty()
                },
                shift = shift,
                slots = slots,
                typed = digits,
            )
            val usual = LocalBringIntoViewSpec.current
            CompositionLocalProvider(LocalBringIntoViewSpec provides if (isTv) WholeLines else usual) {
                LazyColumn(
                    state = listState,
                    verticalArrangement = Arrangement.spacedBy(LINE_GAP),
                    contentPadding = PaddingValues(bottom = 2.dp),
                    modifier =
                        Modifier.fillMaxWidth().then(
                            if (isTv) Modifier.height(tall * LINES + LINE_GAP * (LINES - 1)) else Modifier.weight(1f),
                        ),
                ) {
                    itemsIndexed(channels, key = { _, it -> it.key }) { row, line ->
                        val schedule = line.schedule
                        val programs = later[schedule.live.id] ?: schedule.programs
                        GuideLine(
                            schedule = schedule,
                            programs = programs,
                            now = now,
                            tall = tall,
                            shift = shift,
                            slots = slots,
                            starred = schedule.key in favourites,
                            reminded = { p -> reminders.any { it.key == schedule.key && it.startMs == p.startMs } },
                            landing = landing.takeIf { row == target },
                            onShift = { shift = (shift + it).coerceAtLeast(0) },
                            onLit = { program, ahead ->
                                litRow = row
                                target = row
                                place.channel = line.key
                                place.moved = true
                                frame.atTop = row == 0 && shift == 0
                                lit.value = LitShow(schedule, program, ahead)
                            },
                            onWatch = {
                                place.channel = line.key
                                onWatch(schedule)
                            },
                            onLater = { program ->
                                if (isTv) {
                                    ChannelPrefs.toggleReminder(ChannelReminder(schedule.key, program.startMs, program.showName()))
                                } else {
                                    popups.menu = schedule to program
                                }
                            },
                            onChannel = { popups.channel = schedule },
                            onHold = { program -> popups.menu = schedule to program },
                        )
                    }
                }
            }
            if (isTv) {
                StoryLine(lit, now, reminded = { s, p -> reminders.any { it.key == s.key && it.startMs == p.startMs } })
            }
        }
    }
}

@Composable
private fun GuideHeadings(
    section: () -> String,
    shift: Int,
    slots: Int,
    typed: String,
) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(COLUMN_GAP),
        modifier = Modifier.fillMaxWidth().height(HEADINGS_TALL),
    ) {
        OwnPart {
            Text(
                text = if (typed.isNotEmpty()) "Channel $typed" else sectionWords(section()),
                fontSize = BenflixType.lead,
                fontWeight = FontWeight.Medium,
                color = BenflixColors.Text,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.width(CHANNEL_WIDE),
            )
        }
        ColumnName("On now", Glowfin.Aqua, Modifier.weight(NOW_SHARE))
        repeat(slots) { slot ->
            ColumnName(
                when (shift + slot) {
                    0 -> "Next"
                    1 -> "After that"
                    else -> "Later"
                },
                BenflixColors.Muted,
                Modifier.weight(LATER_SHARE),
            )
        }
    }
}

@Composable
private fun ColumnName(
    text: String,
    color: Color,
    modifier: Modifier,
) {
    Text(text, fontSize = BenflixType.small, fontWeight = FontWeight.Medium, color = color, maxLines = 1, modifier = modifier)
}

@Composable
private fun GuideLine(
    schedule: ChannelSchedule,
    programs: List<ChannelProgram>,
    now: Long,
    tall: Dp,
    shift: Int,
    slots: Int,
    starred: Boolean,
    reminded: (ChannelProgram) -> Boolean,
    landing: FocusRequester?,
    onShift: (Int) -> Unit,
    onLit: (ChannelProgram?, Int) -> Unit,
    onWatch: () -> Unit,
    onLater: (ChannelProgram) -> Unit,
    onChannel: () -> Unit,
    onHold: (ChannelProgram) -> Unit,
) {
    val on = programs.firstOrNull { now >= it.startMs && now < it.endMs } ?: schedule.programAt(now)
    val coming = remember(programs, now) { programs.filter { it.startMs > now && !it.noGuide } }
    // The channel's name is bold while the remote is anywhere on its line
    var lineLit by remember { mutableStateOf(false) }
    Row(
        horizontalArrangement = Arrangement.spacedBy(COLUMN_GAP),
        modifier = Modifier.fillMaxWidth().height(tall).onFocusChanged { lineLit = it.hasFocus },
    ) {
        LiveSurface(
            onClick = onChannel,
            onLongClick = { on?.let(onHold) },
            background = Color.Transparent,
            modifier = Modifier.width(CHANNEL_WIDE).fillMaxHeight().onFocusChanged { if (it.isFocused) onLit(on, 0) },
        ) {
            ChannelName(schedule, starred, lineLit)
        }
        var nowLit by remember { mutableStateOf(false) }
        LiveSurface(
            onClick = onWatch,
            onLongClick = { on?.let(onHold) },
            modifier =
                Modifier
                    .weight(NOW_SHARE)
                    .fillMaxHeight()
                    .then(if (landing != null) Modifier.focusRequester(landing) else Modifier)
                    .onFocusChanged {
                        nowLit = it.isFocused
                        if (it.isFocused) onLit(on, 0)
                    },
        ) {
            if (on != null) OnNowTile(schedule, on, now, nowLit)
        }
        repeat(slots) { slot ->
            val at = shift + slot
            LaterTile(
                program = coming.getOrNull(at),
                allDay = on?.noGuide == true,
                reminded = reminded,
                onClick = { p -> if (p == null) onWatch() else onLater(p) },
                onHold = { p -> (p ?: on)?.let(onHold) },
                modifier =
                    Modifier
                        .onPreviewKeyEvent { event ->
                            // Right from the last column moves every channel on to its next show, and Left back again
                            val right = event.key == Key.DirectionRight && slot == slots - 1 && at + 1 < coming.size
                            val left = event.key == Key.DirectionLeft && slot == 0 && shift > 0
                            if (event.type == KeyEventType.KeyDown && (right || left)) onShift(if (right) 1 else -1)
                            right || left
                        }.onFocusChanged { if (it.isFocused) onLit(coming.getOrNull(at), at + 1) },
                // (the same tile shows another show after a move)
                key = at,
                onNew = { onLit(it, at + 1) },
            )
        }
    }
}

@Composable
private fun ChannelName(
    schedule: ChannelSchedule,
    starred: Boolean,
    lit: Boolean,
) {
    Column(verticalArrangement = Arrangement.Center, modifier = Modifier.fillMaxSize().padding(end = 8.dp)) {
        Text(
            text = schedule.title,
            fontSize = BenflixType.lead,
            lineHeight = BenflixType.lead * 1.2f,
            fontWeight = if (lit) FontWeight.SemiBold else FontWeight.Normal,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
        )
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            modifier = Modifier.padding(top = 3.dp),
        ) {
            QuietLine("${schedule.number}")
            if (starred) {
                androidx.tv.material3.Icon(
                    BenflixHeartFilled,
                    contentDescription = "Favorite",
                    tint = LocalContentColor.current.copy(alpha = .72f),
                    modifier = Modifier.width(12.dp).height(12.dp),
                )
            }
        }
    }
}

@Composable
private fun OnNowTile(
    schedule: ChannelSchedule,
    program: ChannelProgram,
    now: Long,
    lit: Boolean,
) {
    Row(Modifier.fillMaxSize()) {
        LivePicture(schedule, program, logo = 44.dp, modifier = Modifier.fillMaxHeight().aspectRatio(PICTURE_SHAPE))
        Column(
            verticalArrangement = Arrangement.Center,
            modifier = Modifier.weight(1f).fillMaxHeight().padding(horizontal = 14.dp),
        ) {
            NameLine(if (program.noGuide) "Live" else program.showName(), lines = 2)
            QuietLine(leftWords(program, now), Modifier.padding(top = 3.dp))
            if (!program.noGuide) LiveBar(program, now, lit, Modifier.padding(top = 9.dp))
        }
    }
}

@Composable
private fun RowScope.LaterTile(
    program: ChannelProgram?,
    /** The channel is one thing around the clock, so nothing else is coming */
    allDay: Boolean,
    reminded: (ChannelProgram) -> Boolean,
    onClick: (ChannelProgram?) -> Unit,
    onHold: (ChannelProgram?) -> Unit,
    modifier: Modifier,
    key: Int,
    onNew: (ChannelProgram?) -> Unit,
) {
    var lit by remember { mutableStateOf(false) }
    LaunchedEffect(key, program?.item?.id) { if (lit) onNew(program) }
    LiveSurface(
        onClick = { onClick(program) },
        onLongClick = { onHold(program) },
        background = BenflixColors.LiveCardLater,
        words = BenflixColors.Soft,
        modifier =
            Modifier
                .weight(LATER_SHARE)
                .fillMaxHeight()
                .onFocusChanged { lit = it.isFocused }
                .then(modifier),
    ) {
        Column(verticalArrangement = Arrangement.Center, modifier = Modifier.fillMaxSize().padding(horizontal = 14.dp)) {
            if (program == null) {
                QuietLine(if (allDay) "The same all day" else "Not in the guide yet")
                return@Column
            }
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                QuietLine(clock(program.startMs))
                if (reminded(program)) BenflixIconImage(BenflixIcon.BELL, color = LocalContentColor.current, size = 14.dp)
            }
            Text(
                text = program.showName(),
                fontSize = BenflixType.body,
                lineHeight = BenflixType.body * 1.2f,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.padding(top = 2.dp),
            )
        }
    }
}

/** Along the bottom: the story of what's on now, or what OK does for a later show */
@Composable
private fun StoryLine(
    lit: State<LitShow?>,
    now: Long,
    reminded: (ChannelSchedule, ChannelProgram) -> Boolean,
) {
    Box(contentAlignment = Alignment.CenterStart, modifier = Modifier.fillMaxWidth().height(STORY_TALL)) {
        OwnPart {
            val (schedule, program, ahead) = lit.value ?: return@OwnPart
            val story =
                program
                    ?.item
                    ?.data
                    ?.overview
                    ?.trim()
                    ?.takeIf { it.isNotEmpty() }
            Text(
                text =
                    when {
                        program == null -> "Press OK to watch ${schedule.title}."

                        ahead > 0 &&
                            reminded(
                                schedule,
                                program,
                            )
                        -> "Glowfin reminds you a minute before it starts. Press OK to take that back."

                        ahead > 0 -> "Starts in ${spokenLength(minutesUntil(program.startMs, now))}. Press OK and Glowfin reminds you."

                        else -> story ?: "Press OK to watch. Hold OK for more."
                    },
                fontSize = BenflixType.body,
                color = BenflixColors.Soft,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

/** The guide on a phone: a card for each channel, under its heading. Tap watches, press and hold has the rest. */
@OptIn(ExperimentalFoundationApi::class)
@Composable
internal fun PhoneLiveGuide(
    channels: List<GuideChannel>,
    later: Map<UUID, List<ChannelProgram>>,
    askLater: (List<UUID>) -> Unit,
    frame: DoorFrameState,
    now: Long,
    popups: LivePopups,
    place: LivePlace,
    onWatch: (ChannelSchedule) -> Unit,
) {
    // Headings are lines of the list too
    val entries =
        remember(channels) {
            buildList<Any> {
                channels.forEachIndexed { i, c ->
                    if (i == 0 || channels[i - 1].section != c.section) add(c.section)
                    add(c)
                }
            }
        }
    val start =
        remember {
            // (a type picked in All channels starts at its heading)
            val at = entries.indexOfFirst { it is GuideChannel && it.key == place.channel }
            if (at > 0 && entries[at - 1] is String) at - 1 else at.coerceAtLeast(0)
        }
    val listState = rememberLazyListState(start)
    val scope = rememberCoroutineScope()
    TapAgainTop(listState)
    frame.toTop = { scope.launch { listState.animateScrollToItem(0) } }
    KeepPlace(listState) { i ->
        (entries.getOrNull(i) as? GuideChannel ?: entries.getOrNull(i + 1) as? GuideChannel)?.let {
            place.channel =
                it.key
        }
    }
    BackHandler {
        val from = place.from
        place.from = null
        place.go(frame, from ?: DOOR_HOME)
    }
    LaunchedEffect(entries) {
        snapshotFlow { listState.layoutInfo.visibleItemsInfo.map { it.index } }.collect { on ->
            delay(LATER_WAIT_MS)
            // (only the ones whose next show isn't known yet)
            askLater(
                on
                    .mapNotNull { (entries.getOrNull(it) as? GuideChannel)?.schedule }
                    .filter { s -> s.programs.none { it.startMs > now } }
                    .map { it.live.id }
                    .distinct(),
            )
        }
    }
    LazyColumn(
        state = listState,
        verticalArrangement = Arrangement.spacedBy(10.dp),
        contentPadding = PaddingValues(start = BenflixSpace.phoneEdge, end = BenflixSpace.phoneEdge, top = 12.dp, bottom = 28.dp),
        modifier = Modifier.fillMaxSize(),
    ) {
        itemsIndexed(entries, key = { _, e -> if (e is GuideChannel) e.key else "heading $e" }) { _, entry ->
            when (entry) {
                is String -> {
                    MusicRowName(sectionWords(entry), Modifier.padding(top = 10.dp))
                }

                is GuideChannel -> {
                    val schedule = entry.schedule
                    PhoneChannel(
                        schedule = schedule,
                        programs = later[schedule.live.id] ?: schedule.programs,
                        now = now,
                        onClick = { onWatch(schedule) },
                        onHold = { p -> popups.menu = schedule to p },
                    )
                }
            }
        }
    }
}

@Composable
private fun PhoneChannel(
    schedule: ChannelSchedule,
    programs: List<ChannelProgram>,
    now: Long,
    onClick: () -> Unit,
    onHold: (ChannelProgram) -> Unit,
) {
    val on = programs.firstOrNull { now >= it.startMs && now < it.endMs } ?: schedule.programAt(now) ?: return
    val next = programs.firstOrNull { it.startMs >= on.endMs && !it.noGuide }
    LiveSurface(onClick = onClick, onLongClick = { onHold(on) }, modifier = Modifier.fillMaxWidth().height(PHONE_CARD)) {
        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxSize()) {
            LivePicture(
                schedule,
                on,
                logo = 44.dp,
                modifier =
                    Modifier
                        .padding(start = 12.dp)
                        .width(PHONE_PICTURE)
                        .aspectRatio(PICTURE_SHAPE)
                        .clip(BenflixShapes.Small),
            )
            Column(
                verticalArrangement = Arrangement.spacedBy(3.dp, Alignment.CenterVertically),
                modifier = Modifier.weight(1f).fillMaxHeight().padding(horizontal = 13.dp),
            ) {
                QuietLine("${schedule.title} · ${schedule.number}")
                NameLine(if (on.noGuide) "Live" else on.showName())
                QuietLine(leftWords(on, now))
                if (!on.noGuide) LiveBar(on, now, lit = false, modifier = Modifier.padding(vertical = 4.dp))
                next?.let { QuietLine("${clock(it.startMs)} · ${it.showName()}") }
            }
        }
    }
}

/** Keeps the place in a phone's list for when you come back to it */
@Composable
internal fun KeepPlace(
    listState: LazyListState,
    keep: (Int) -> Unit,
) {
    DisposableEffect(listState) { onDispose { keep(listState.firstVisibleItemIndex) } }
}

/** Down from the words along the top goes to [place] while this page is showing */
@Composable
internal fun LandHere(
    frame: DoorFrameState,
    place: FocusRequester,
) {
    DisposableEffect(frame, place) {
        frame.landing = place
        onDispose { if (frame.landing === place) frame.landing = null }
    }
}

/**
 * Opening Live TV, or coming here from another of its pages with OK or Back, puts the remote on the page. Picking a word
 * along the top leaves it on that word, like everywhere else.
 */
@Composable
internal fun TakeTheRemote(
    frame: DoorFrameState,
    place: LivePlace,
    landing: FocusRequester,
    focused: () -> Boolean,
    before: suspend () -> Unit = {},
) {
    val isTv = rememberIsTv()
    val take = remember { frame.picks == 0 || place.land }
    var startedAt by remember { mutableLongStateOf(0L) }
    LaunchedEffect(Unit) {
        place.land = false
        if (!isTv || !take) return@LaunchedEffect
        startedAt = android.os.SystemClock.uptimeMillis()
        before()
        var steady = 0
        repeat(LAND_TRIES) {
            delay(LAND_WAIT_MS)
            // It stops the moment you press a button, so it never pulls you back while you move
            if (LastRemoteKey.pressAt > startedAt) return@LaunchedEffect
            if (focused()) {
                if (++steady >= LAND_STEADY) return@LaunchedEffect
            } else {
                steady = 0
                landing.tryRequestFocus()
            }
        }
    }
}

/** How long a jump waits for the list to settle before the remote moves onto it */
internal const val LIVE_SETTLE_MS = 90L
private const val LAND_TRIES = 40
private const val LAND_WAIT_MS = 60L
private const val LAND_STEADY = 4
private const val NUMBER_WAIT_MS = 1_500L
private const val LATER_WAIT_MS = 250L

/** Moves the guide only as far as it takes to show the whole line, so four whole channels always show and never a slice */
@OptIn(ExperimentalFoundationApi::class)
private object WholeLines : BringIntoViewSpec {
    override fun calculateScrollDistance(
        offset: Float,
        size: Float,
        containerSize: Float,
    ): Float =
        when {
            offset < 0f -> offset
            offset + size > containerSize -> offset + size - containerSize
            else -> 0f
        }
}

/** Four channels at a time */
private const val LINES = 4
private const val NOW_SHARE = 348f
private const val LATER_SHARE = 160f
private const val PICTURE_SHAPE = 16f / 9f
private val CHANNEL_WIDE = 146.dp
private val COLUMN_GAP = 10.dp
private val LINE_GAP = 6.dp
private val HEADINGS_TALL = 28.dp
private val STORY_TALL = 42.dp
private val GUIDE_END = 40.dp
private val PHONE_CARD = 118.dp
private val PHONE_PICTURE = 128.dp
