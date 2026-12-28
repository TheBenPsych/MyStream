package com.github.damontecres.wholphin.ui.main

import androidx.compose.foundation.background
import androidx.compose.foundation.focusGroup
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.focusRestorer
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.times
import androidx.tv.material3.ClickableSurfaceDefaults
import androidx.tv.material3.Icon
import androidx.tv.material3.LocalContentColor
import androidx.tv.material3.Text
import coil3.compose.AsyncImage
import com.github.damontecres.wholphin.services.ChannelPrefs
import com.github.damontecres.wholphin.services.ChannelProgram
import com.github.damontecres.wholphin.services.ChannelSchedule
import com.github.damontecres.wholphin.services.group
import com.github.damontecres.wholphin.ui.LocalImageUrlService
import com.github.damontecres.wholphin.ui.components.BenflixHeartFilled
import com.github.damontecres.wholphin.ui.components.BenflixIcon
import com.github.damontecres.wholphin.ui.components.BenflixIconImage
import com.github.damontecres.wholphin.ui.door.DOOR_HOME
import com.github.damontecres.wholphin.ui.door.DoorFrameState
import com.github.damontecres.wholphin.ui.door.DoorMemory
import com.github.damontecres.wholphin.ui.nav.tabLineDown
import com.github.damontecres.wholphin.ui.theme.BenflixColors
import com.github.damontecres.wholphin.ui.theme.BenflixDoor
import com.github.damontecres.wholphin.ui.theme.BenflixShapes
import com.github.damontecres.wholphin.ui.theme.BenflixSpace
import com.github.damontecres.wholphin.ui.theme.BenflixType
import com.github.damontecres.wholphin.ui.theme.Glowfin
import com.github.damontecres.wholphin.ui.touch.rememberIsTv
import com.github.damontecres.wholphin.ui.tryRequestFocus
import com.github.damontecres.wholphin.ui.util.LastRemoteKey
import com.github.damontecres.wholphin.ui.util.LazyColumn
import com.github.damontecres.wholphin.ui.util.Surface
import com.github.damontecres.wholphin.ui.util.items
import com.github.damontecres.wholphin.ui.util.itemsIndexed
import com.github.damontecres.wholphin.util.launch
import com.github.damontecres.wholphin.util.rememberCoroutineScope
import kotlinx.coroutines.delay
import org.jellyfin.sdk.model.api.BaseItemKind
import org.jellyfin.sdk.model.api.ImageType

/*
 * Live TV on TVs and wide screens (Light Trails, Ben 2026-12-26 "Build it then"): the guide is the page. The words
 * along the top are its pages (Guide, Favourites, Recently watched, then every channel type), the times sit under them
 * with an aqua Now, one slim line for each channel, and a strip at the bottom that tells you about the show you're on.
 * OK watches, holding OK makes the channel a favourite. No big top, no logos and no sports picking.
 * The times and the strip never scroll away; only the channels do.
 */
@Composable
internal fun LiveGuide(
    all: List<ChannelSchedule>,
    /** Without the types switched off in Edit guide */
    list: List<ChannelSchedule>,
    /** The word along the top you're on: Guide (DOOR_HOME), Favourites, Recently watched, a type or Edit guide */
    view: String,
    frame: DoorFrameState,
    now: Long,
    popups: LivePopups,
    onWatch: (ChannelSchedule) -> Unit,
) {
    val isTv = rememberIsTv()
    val edges = Modifier.padding(start = BenflixSpace.tvEdge, end = BenflixSpace.tvEdge)
    if (view == LIVE_EDIT) {
        EditGuide(all, frame, onAdd = { popups.addChannels = true }, modifier = edges)
        return
    }
    val favourites by ChannelPrefs.favourites.collectAsState()
    val recentKeys by ChannelPrefs.recent.collectAsState()
    val reminders by ChannelPrefs.reminders.collectAsState()
    val byKey = remember(all) { all.associateBy { it.key } }
    // The favourites as they were when the page opened (or a channel was added by name): holding OK only fills or empties
    // the heart, it never moves the line away from under the remote
    val order = remember(popups.addChannels) { favourites }
    val channels =
        remember(list, byKey, view, order, recentKeys) {
            when {
                view == LIVE_FAVOURITES -> {
                    order.mapNotNull { byKey[it] }
                }

                view == LIVE_RECENT -> {
                    recentKeys.mapNotNull { byKey[it] }
                }

                view.startsWith(LIVE_TYPE) -> {
                    list.filter { it.group() == view.removePrefix(LIVE_TYPE) }
                }

                // The whole guide: your favourites first, then everything else by number
                else -> {
                    val first = order.mapNotNull { byKey[it] }
                    first + (list - first.toSet())
                }
            }
        }
    val suggestion = rememberSuggestedFavourite(byKey, recentKeys, favourites)
    val offered = suggestion.channel.takeIf { view == DOOR_HOME }

    val windowStart = now - now % HALF_HOUR
    val windowEnd = windowStart + HALF_HOURS * HALF_HOUR
    val listState = rememberLazyListState()
    val firstShow = remember { FocusRequester() }
    val scope = rememberCoroutineScope()
    // The show the remote is on. Read only in the strip, so moving about redraws just that
    val lit = remember { mutableStateOf<LivePick?>(null) }
    var litRow by remember { mutableIntStateOf(0) }
    // Up and Down stay at this time (null = now): the start of the show you last went to with Left or Right
    val litTime = remember { arrayOfNulls<Long>(1) }
    // The line the remote lands on when it hasn't been in the guide yet (later it goes back to the one it left)
    var landing by remember { mutableIntStateOf(0) }

    // Number buttons: wait a moment for more digits, then turn that channel on
    var digits by remember { mutableStateOf("") }
    LaunchedEffect(digits) {
        if (digits.isEmpty()) return@LaunchedEffect
        delay(NUMBER_WAIT_MS)
        val number = digits.toIntOrNull()
        digits = ""
        all.firstOrNull { it.number == number }?.let(onWatch)
    }

    frame.toTop = {
        scope.launch {
            landing = 0
            listState.scrollToItem(0)
            delay(SETTLE_MS)
            firstShow.tryRequestFocus()
        }
    }
    LandHere(frame, firstShow)
    LaunchedEffect(isTv) {
        snapshotFlow { if (isTv) litRow <= 0 else listState.firstVisibleItemIndex == 0 }.collect {
            frame.atTop = it
            // Back up at the first channel: that's the one Down from the words goes to again
            if (it) landing = 0
        }
    }
    RememberLiveSpot(view, listState)
    // Picking a word keeps the remote on the words (like Movies); only opening Live TV lands in the guide
    val opening = remember { frame.picks == 0 }
    LaunchedEffect(Unit) {
        if (!opening) return@LaunchedEffect
        delay(SETTLE_MS)
        // Opening Live TV again within 10 minutes comes back to the same part of the guide
        val spot = DoorMemory.recall(BenflixDoor.LIVE_TV)?.takeIf { it.scroll > 0 && it.section == view }
        if (spot != null && spot.scroll < channels.size) {
            litRow = spot.scroll
            landing = spot.scroll
            listState.scrollToItem(spot.scroll)
            delay(SETTLE_MS)
        }
        firstShow.tryRequestFocus()
    }

    Column(
        modifier =
            Modifier
                .fillMaxSize()
                .then(edges)
                .onPreviewKeyEvent { event ->
                    val digit = digitOf(event) ?: return@onPreviewKeyEvent false
                    if (event.type == KeyEventType.KeyUp && digits.length < 4) digits += digit
                    true
                },
    ) {
        // Watched a channel 3 times and it isn't a favourite yet: offer to add it
        offered?.let {
            Box(Modifier.padding(bottom = 8.dp).tabLineDown(firstShow)) {
                SuggestFavouriteTile(it.title, onAdd = suggestion.add, onNo = suggestion.decline)
            }
        }
        BoxWithConstraints(modifier = Modifier.weight(1f).fillMaxWidth()) {
            val minute = ((maxWidth - CHANNEL_WIDE).coerceAtLeast(1.dp)) / (HALF_HOURS * 30f)
            Column {
                TimeLine(windowStart, now, minute)
                if (channels.isEmpty()) {
                    EmptyGuide(view, firstShow, isTv, onAdd = { popups.addChannels = true })
                    return@Column
                }
                LazyColumn(
                    state = listState,
                    verticalArrangement = Arrangement.spacedBy(ROW_GAP),
                    contentPadding = PaddingValues(bottom = 8.dp),
                    modifier = Modifier.fillMaxSize().focusRestorer(firstShow),
                ) {
                    itemsIndexed(channels, key = { _, it -> it.live.id.toString() }) { index, schedule ->
                        GuideLine(
                            schedule = schedule,
                            now = now,
                            windowStart = windowStart,
                            windowEnd = windowEnd,
                            minute = minute,
                            starred = schedule.key in favourites,
                            reminded = { program -> reminders.any { it.key == schedule.key && it.startMs == program.startMs } },
                            landing = if (index == landing) firstShow else null,
                            at = { litTime[0] ?: now },
                            onLit = { program ->
                                if (!LastRemoteKey.upDownJustNow()) litTime[0] = program.startMs.takeIf { it > now }
                                litRow = index
                                lit.value = schedule to program
                            },
                            onChannel = { popups.channel = schedule },
                            onShow = { program ->
                                if (program.startMs <= now) {
                                    onWatch(schedule)
                                } else {
                                    popups.later = schedule to program
                                }
                            },
                        )
                    }
                }
            }
        }
        // Touch screens have nothing "lit", so they get the whole height for the guide
        if (isTv) {
            ShowStrip(
                pick = { lit.value ?: channels.firstOrNull()?.let { s -> s.programAt(now)?.let { s to it } } },
                now = now,
                favourites = favourites,
            )
        }
    }
}

/** Down from the words along the top goes to [place] while this page is showing */
@Composable
private fun LandHere(
    frame: DoorFrameState,
    place: FocusRequester,
) {
    DisposableEffect(frame, place) {
        frame.landing = place
        onDispose { if (frame.landing === place) frame.landing = null }
    }
}

/** 8:00, 8:30, 9:00, 9:30 and an aqua Now where the time is. A time that Now would cover is left out. */
@Composable
private fun TimeLine(
    windowStart: Long,
    now: Long,
    minute: Dp,
) {
    Box(Modifier.fillMaxWidth().height(TIME_LINE)) {
        val nowAt = CHANNEL_WIDE + minutes(now - windowStart) * minute
        val pillAt = (nowAt - NOW_WIDE / 2).coerceAtLeast(CHANNEL_WIDE)
        repeat(HALF_HOURS) { index ->
            val at = CHANNEL_WIDE + index * 30 * minute
            if (pillAt > at + TIME_WIDE || pillAt + NOW_WIDE < at) {
                Text(
                    text = clock(windowStart + index * HALF_HOUR),
                    fontSize = BenflixType.tag,
                    color = BenflixColors.Muted,
                    maxLines = 1,
                    modifier = Modifier.offset(x = at),
                )
            }
        }
        Box(
            contentAlignment = Alignment.Center,
            modifier =
                Modifier
                    .offset(x = pillAt)
                    .width(NOW_WIDE)
                    .height(20.dp)
                    .background(Glowfin.Aqua, BenflixShapes.Small),
        ) {
            Text("Now", fontSize = BenflixType.tag, fontWeight = FontWeight.SemiBold, color = Glowfin.Ink, maxLines = 1)
        }
    }
}

/** One channel: its number and name (OK opens the channel's page), then its shows */
@Composable
private fun GuideLine(
    schedule: ChannelSchedule,
    now: Long,
    windowStart: Long,
    windowEnd: Long,
    minute: Dp,
    starred: Boolean,
    reminded: (ChannelProgram) -> Boolean,
    landing: FocusRequester?,
    /** The time Up and Down stay at */
    at: () -> Long,
    onLit: (ChannelProgram) -> Unit,
    onChannel: () -> Unit,
    onShow: (ChannelProgram) -> Unit,
) {
    val star = { ChannelPrefs.toggleFavourite(schedule.key) }
    Row(Modifier.fillMaxWidth().height(ROW_TALL)) {
        LineSurface(
            background = Color.Transparent,
            words = BenflixColors.Text,
            onClick = onChannel,
            onLongClick = star,
            modifier =
                Modifier
                    .width(CHANNEL_WIDE - 6.dp)
                    .fillMaxHeight()
                    .onFocusChanged { if (it.isFocused) schedule.programAt(now)?.let(onLit) },
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.fillMaxSize().padding(end = 6.dp),
            ) {
                Text(
                    text = "${schedule.number}",
                    fontSize = BenflixType.tag,
                    color = LocalContentColor.current.copy(alpha = .6f),
                    maxLines = 1,
                    modifier = Modifier.padding(start = 6.dp).width(38.dp),
                )
                Text(
                    text = schedule.title,
                    fontSize = BenflixType.small,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f, fill = false),
                )
                if (starred) {
                    Icon(
                        BenflixHeartFilled,
                        contentDescription = "Favourite",
                        tint = LocalContentColor.current.copy(alpha = .6f),
                        modifier = Modifier.padding(start = 6.dp).width(12.dp).height(12.dp),
                    )
                }
            }
        }
        val shows = remember(schedule, windowStart, windowEnd) { schedule.between(windowStart, windowEnd) }
        val places = remember(shows) { shows.map { FocusRequester() } }
        Box(
            Modifier
                .padding(start = 6.dp)
                .weight(1f)
                .fillMaxHeight()
                .focusProperties {
                    // Under a long show the remote used to drift to later and later shows with every Down
                    onEnter = {
                        val time = at()
                        val there = shows.indexOfLast { it.startMs <= time }.coerceAtLeast(0)
                        if (LastRemoteKey.upDownJustNow()) places.getOrNull(there)?.tryRequestFocus()
                    }
                }.focusGroup(),
        ) {
            shows.forEachIndexed { index, program ->
                val from = maxOf(program.startMs, windowStart)
                val to = minOf(program.endMs, windowEnd)
                val on = now >= program.startMs && now < program.endMs
                val wide = (minutes(to - from) * minute - ROW_GAP).coerceAtLeast(SLIVER)
                LineSurface(
                    background = BenflixColors.Panel,
                    words = if (on) BenflixColors.Text else BenflixColors.Muted,
                    onClick = { onShow(program) },
                    onLongClick = star,
                    modifier =
                        Modifier
                            .offset(x = minutes(from - windowStart) * minute)
                            .width(wide)
                            .fillMaxHeight()
                            .focusRequester(places[index])
                            .then(if (on && landing != null) Modifier.focusRequester(landing) else Modifier)
                            .onFocusChanged { if (it.isFocused) onLit(program) },
                ) {
                    // A show that's nearly over is only a sliver: no squashed "Ki…" in it
                    if (wide >= NAME_FITS) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.fillMaxSize().padding(horizontal = 10.dp),
                        ) {
                            if (reminded(program)) {
                                BenflixIconImage(
                                    BenflixIcon.BELL,
                                    color = LocalContentColor.current,
                                    size = 13.dp,
                                    modifier = Modifier.padding(end = 5.dp),
                                )
                            }
                            Text(
                                text = program.name(),
                                fontSize = BenflixType.small,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                    }
                }
            }
        }
    }
}

/** A part of the guide the remote can be on: white with dark words, no ring and nothing grows */
@Composable
internal fun LineSurface(
    background: Color,
    words: Color,
    onClick: () -> Unit,
    onLongClick: (() -> Unit)?,
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit,
) {
    Surface(
        onClick = onClick,
        onLongClick = onLongClick,
        shape = ClickableSurfaceDefaults.shape(BenflixShapes.Small),
        colors =
            ClickableSurfaceDefaults.colors(
                containerColor = background,
                contentColor = words,
                focusedContainerColor = BenflixColors.FocusFill,
                focusedContentColor = BenflixColors.OnFocusFill,
                pressedContainerColor = BenflixColors.FocusFill,
                pressedContentColor = BenflixColors.OnFocusFill,
            ),
        scale = ClickableSurfaceDefaults.scale(focusedScale = 1f),
        modifier = modifier,
    ) { content() }
}

/** The strip along the bottom: the picture, name, times and story of the show the remote is on */
@Composable
private fun ShowStrip(
    pick: () -> LivePick?,
    now: Long,
    favourites: List<String>,
) {
    Box(Modifier.fillMaxWidth().height(1.dp).background(BenflixColors.Line))
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(16.dp),
        modifier = Modifier.fillMaxWidth().height(STRIP_TALL),
    ) {
        val (schedule, program) = pick() ?: return@Row
        val on = program.startMs <= now
        StripPicture(schedule, program)
        Column(verticalArrangement = Arrangement.spacedBy(3.dp), modifier = Modifier.weight(1f)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                Text(
                    text = program.name(),
                    fontSize = BenflixType.rowName,
                    fontWeight = FontWeight.Medium,
                    color = BenflixColors.Text,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f, fill = false),
                )
                if (!program.noGuide) {
                    Text(
                        text = "${clock(program.startMs)} to ${clock(program.endMs)} · ${howLong(program, now)}",
                        fontSize = BenflixType.small,
                        color = BenflixColors.Muted,
                        maxLines = 1,
                    )
                }
            }
            val data = program.item.data
            val part =
                if (data.type == BaseItemKind.EPISODE || data.parentIndexNumber != null) {
                    data.parentIndexNumber?.let { s -> data.indexNumber?.let { e -> "S$s E$e" } }
                } else {
                    null
                }
            Text(
                text =
                    listOfNotNull(schedule.title, part, data.overview?.trim()?.takeIf { it.isNotEmpty() })
                        .joinToString(". "),
                fontSize = BenflixType.small,
                lineHeight = BenflixType.small * 1.4f,
                color = BenflixColors.Soft,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
        }
        Column(
            horizontalAlignment = Alignment.End,
            verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            ButtonHint("OK", if (on) "Watch" else "Remind me and more")
            ButtonHint("Hold OK", if (schedule.key in favourites) "Not a favourite" else "Favourite")
        }
    }
}

private fun howLong(
    program: ChannelProgram,
    now: Long,
): String {
    if (program.endMs <= now) return "just ended"
    val on = now >= program.startMs
    val left = minutes((if (on) program.endMs else program.startMs) - now).toInt().coerceAtLeast(1)
    val words = if (left < 60) "$left min" else "${left / 60} h" + if (left % 60 > 0) " ${left % 60} min" else ""
    return if (on) "$words left" else "in $words"
}

@Composable
private fun ButtonHint(
    button: String,
    does: String,
) {
    Text(
        text =
            buildAnnotatedString {
                withStyle(SpanStyle(color = BenflixColors.Text, fontWeight = FontWeight.SemiBold)) { append(button) }
                append("  $does")
            },
        fontSize = BenflixType.tag,
        color = BenflixColors.Muted,
        maxLines = 1,
    )
}

/** The show's own picture, else the channel's logo. It waits until the remote has stopped, so passing loads nothing. */
@Composable
private fun StripPicture(
    schedule: ChannelSchedule,
    program: ChannelProgram,
) {
    val images = LocalImageUrlService.current
    var shown by remember { mutableStateOf<LivePick?>(null) }
    LaunchedEffect(schedule.live.id, program.item.id) {
        if (shown != null) delay(PICTURE_WAIT_MS)
        shown = schedule to program
    }
    Box(
        contentAlignment = Alignment.Center,
        modifier =
            Modifier
                .height(PICTURE_TALL)
                .aspectRatio(16f / 9f)
                .clip(BenflixShapes.Card)
                .background(BenflixColors.Panel),
    ) {
        val (channel, show) = shown ?: return@Box
        // The guide is asked for without picture facts (to stay fast), so the show's own picture is tried by its id
        var logo by remember(show.item.id, channel.live.id) { mutableStateOf(show.noGuide) }
        if (logo) {
            ChannelLogo(channel, size = 44.dp, wide = true)
        } else {
            AsyncImage(
                model =
                    remember(show.item.id) {
                        images.getItemImageUrl(
                            itemId = show.item.id,
                            imageType = ImageType.PRIMARY,
                            fillWidth = 320,
                            fillHeight = 180,
                        )
                    },
                contentDescription = null,
                contentScale = ContentScale.Crop,
                onError = { logo = true },
                modifier = Modifier.fillMaxSize(),
            )
        }
    }
}

@Composable
private fun EmptyGuide(
    view: String,
    first: FocusRequester,
    isTv: Boolean,
    onAdd: () -> Unit,
) {
    Column(verticalArrangement = Arrangement.spacedBy(14.dp), modifier = Modifier.padding(top = 24.dp)) {
        Text(
            text =
                when {
                    view != LIVE_FAVOURITES -> "No channels here."
                    isTv -> "No favourites yet. Hold OK on a channel in the guide, or add one by its name."
                    else -> "No favourites yet. Press and hold a channel in the guide, or add one by its name."
                },
            fontSize = BenflixType.body,
            color = BenflixColors.Soft,
        )
        if (view == LIVE_FAVOURITES) {
            EditLine("Add a favourite channel", "By name or number", onAdd, Modifier.widthIn(max = 560.dp).focusRequester(first))
        }
    }
}

/** Edit guide: add a channel to your favourites by its name, and switch off the types you never watch */
@Composable
private fun EditGuide(
    all: List<ChannelSchedule>,
    frame: DoorFrameState,
    onAdd: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val hidden by ChannelPrefs.hidden.collectAsState()
    val types = remember(all) { all.map { it.group() }.distinct() }
    val listState = rememberLazyListState()
    val first = remember { FocusRequester() }
    val scope = rememberCoroutineScope()
    LandHere(frame, first)
    frame.toTop = {
        scope.launch {
            listState.scrollToItem(0)
            first.tryRequestFocus()
        }
    }
    LaunchedEffect(Unit) { snapshotFlow { listState.firstVisibleItemIndex == 0 }.collect { frame.atTop = it } }
    LazyColumn(
        state = listState,
        verticalArrangement = Arrangement.spacedBy(ROW_GAP),
        contentPadding = PaddingValues(top = 14.dp, bottom = 28.dp),
        modifier = modifier.widthIn(max = 560.dp).fillMaxHeight().focusRestorer(first),
    ) {
        item(key = "add") {
            EditLine("Add a favourite channel", "By name or number", onAdd, Modifier.focusRequester(first))
        }
        item(key = "types") {
            Text(
                text = "Switch off the types you never watch. They leave the guide, and you skip them when you change channels.",
                fontSize = BenflixType.small,
                lineHeight = BenflixType.small * 1.4f,
                color = BenflixColors.Muted,
                modifier = Modifier.padding(start = 12.dp, top = 14.dp, bottom = 6.dp),
            )
        }
        items(types, key = { it }) { type ->
            val shown = type !in hidden
            EditLine(liveTypeName(type), if (shown) "On" else "Off", { ChannelPrefs.setHidden(type, shown) })
        }
    }
}

@Composable
private fun EditLine(
    name: String,
    note: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    LineSurface(
        background = BenflixColors.Panel,
        words = BenflixColors.Text,
        onClick = onClick,
        onLongClick = null,
        modifier = modifier.fillMaxWidth().height(EDIT_TALL),
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
            modifier = Modifier.fillMaxSize().padding(horizontal = 14.dp),
        ) {
            Text(name, fontSize = BenflixType.body, maxLines = 1)
            Text(note, fontSize = BenflixType.small, color = LocalContentColor.current.copy(alpha = .7f), maxLines = 1)
        }
    }
}

private fun minutes(ms: Long): Float = ms / 60_000f

/** Two hours across */
private const val HALF_HOURS = 4
private const val HALF_HOUR = 30L * 60_000L
private const val NUMBER_WAIT_MS = 1_500L

/** How long a jump waits for the list to settle before the remote moves onto it */
private const val SETTLE_MS = 90L
private const val PICTURE_WAIT_MS = 300L

private val CHANNEL_WIDE = 190.dp
private val TIME_LINE = 26.dp
private val TIME_WIDE = 62.dp
private val NOW_WIDE = 46.dp
private val ROW_TALL = 34.dp
private val ROW_GAP = 4.dp
private val EDIT_TALL = 42.dp
private val STRIP_TALL = 104.dp
private val PICTURE_TALL = 80.dp

/** The thinnest a show is drawn, and the thinnest one its name still fits in */
private val SLIVER = 3.dp
private val NAME_FITS = 52.dp
