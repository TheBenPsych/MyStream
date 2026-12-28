package com.github.damontecres.wholphin.ui.main

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.focusRestorer
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.tv.material3.LocalContentColor
import androidx.tv.material3.Text
import com.github.damontecres.wholphin.services.ChannelPrefs
import com.github.damontecres.wholphin.services.ChannelSchedule
import com.github.damontecres.wholphin.services.group
import com.github.damontecres.wholphin.ui.door.DOOR_HOME
import com.github.damontecres.wholphin.ui.door.DoorFrameState
import com.github.damontecres.wholphin.ui.nav.LocalTopBarOverlap
import com.github.damontecres.wholphin.ui.nav.TapAgainTop
import com.github.damontecres.wholphin.ui.theme.BenflixColors
import com.github.damontecres.wholphin.ui.theme.BenflixSpace
import com.github.damontecres.wholphin.ui.theme.BenflixType
import com.github.damontecres.wholphin.ui.touch.rememberIsTv
import com.github.damontecres.wholphin.ui.tryRequestFocus
import com.github.damontecres.wholphin.ui.util.LazyColumn
import com.github.damontecres.wholphin.ui.util.LazyVerticalGrid
import com.github.damontecres.wholphin.ui.util.items
import com.github.damontecres.wholphin.util.launch
import com.github.damontecres.wholphin.util.rememberCoroutineScope
import kotlinx.coroutines.delay
import java.text.NumberFormat

/**
 * All channels (Ben 2026-12-28, "Build it with all four"): every type with how many channels it has. OK opens the guide
 * at that type; Back comes back here. Edit guide, at the end, switches off the types you never watch.
 */
@Composable
internal fun LiveAllChannels(
    shown: List<ChannelSchedule>,
    frame: DoorFrameState,
    place: LivePlace,
    wide: Boolean,
    onType: (String) -> Unit,
    onEdit: () -> Unit,
) {
    val isTv = rememberIsTv()
    val types = remember(shown) { shown.groupingBy { it.group() }.eachCount().toList() }
    val grid = rememberLazyGridState()
    val landing = remember { FocusRequester() }
    var focused by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()
    LandHere(frame, landing)
    if (!isTv) TapAgainTop(grid)
    frame.toTop = {
        scope.launch {
            place.type = null
            grid.scrollToItem(0)
            delay(LIVE_SETTLE_MS)
            if (isTv) landing.tryRequestFocus()
        }
    }
    BackHandler { place.go(frame, DOOR_HOME) }
    val target = types.indexOfFirst { it.first == place.type }.coerceAtLeast(0)
    TakeTheRemote(frame, place, landing, focused = { focused }) { if (target > 0) grid.scrollToItem(target) }
    LaunchedEffect(Unit) { snapshotFlow { grid.firstVisibleItemIndex == 0 }.collect { frame.atTop = it } }
    val side = if (wide) BenflixSpace.tvEdge else BenflixSpace.phoneEdge
    LazyVerticalGrid(
        columns = GridCells.Fixed(if (wide) 4 else 2),
        state = grid,
        horizontalArrangement = Arrangement.spacedBy(11.dp),
        verticalArrangement = Arrangement.spacedBy(11.dp),
        contentPadding =
            PaddingValues(
                start = side,
                end = if (wide) 40.dp else side,
                top = if (wide) LocalTopBarOverlap.current else 12.dp,
                bottom = 28.dp,
            ),
        modifier = Modifier.fillMaxSize().onFocusChanged { focused = it.hasFocus },
    ) {
        item(key = "count", span = { GridItemSpan(maxLineSpan) }) {
            Text(
                text = "${NumberFormat.getIntegerInstance().format(shown.size)} channels, all in English",
                fontSize = BenflixType.titleLong,
                fontWeight = FontWeight.Light,
                color = BenflixColors.Text,
                modifier = Modifier.padding(top = 4.dp, bottom = 8.dp),
            )
        }
        items(types.size, key = { types[it].first }) { i ->
            val (type, count) = types[i]
            LiveSurface(
                onClick = {
                    place.type = type
                    onType(type)
                },
                onLongClick = null,
                modifier =
                    Modifier
                        .fillMaxWidth()
                        .height(TYPE_TALL)
                        .then(if (i == target) Modifier.focusRequester(landing) else Modifier)
                        .onFocusChanged { if (it.isFocused) place.type = type },
            ) {
                Column(verticalArrangement = Arrangement.Center, modifier = Modifier.fillMaxSize().padding(horizontal = 14.dp)) {
                    NameLine(typeWords(type))
                    QuietLine("$count", Modifier.padding(top = 4.dp))
                }
            }
        }
        item(key = "edit") {
            LiveSurface(onClick = onEdit, onLongClick = null, modifier = Modifier.fillMaxWidth().height(TYPE_TALL)) {
                Column(verticalArrangement = Arrangement.Center, modifier = Modifier.fillMaxSize().padding(horizontal = 14.dp)) {
                    NameLine("Edit guide")
                    QuietLine("Types and favorites", Modifier.padding(top = 4.dp))
                }
            }
        }
    }
}

/** Edit guide: add a channel to your favorites by its name, and switch off the types you never watch */
@Composable
internal fun LiveEditGuide(
    all: List<ChannelSchedule>,
    frame: DoorFrameState,
    place: LivePlace,
    wide: Boolean,
    onAdd: () -> Unit,
    onBack: () -> Unit,
) {
    val hidden by ChannelPrefs.hidden.collectAsState()
    val types = remember(all) { all.map { it.group() }.distinct() }
    val listState = rememberLazyListState()
    val first = remember { FocusRequester() }
    var focused by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()
    LandHere(frame, first)
    BackHandler { onBack() }
    frame.toTop = {
        scope.launch {
            listState.scrollToItem(0)
            first.tryRequestFocus()
        }
    }
    TakeTheRemote(frame, place, first, focused = { focused })
    val side = if (wide) BenflixSpace.tvEdge else BenflixSpace.phoneEdge
    LazyColumn(
        state = listState,
        verticalArrangement = Arrangement.spacedBy(6.dp),
        contentPadding = PaddingValues(top = 14.dp, bottom = 28.dp),
        modifier =
            Modifier
                .padding(top = if (wide) LocalTopBarOverlap.current else 0.dp, start = side, end = side)
                .widthIn(max = 560.dp)
                .fillMaxHeight()
                .onFocusChanged { focused = it.hasFocus }
                .focusRestorer(first),
    ) {
        item(key = "add") {
            EditLine("Add a favorite channel", "By name or number", onAdd, Modifier.focusRequester(first))
        }
        item(key = "types") {
            Text(
                text = "Switch off the types you never watch. They leave Live TV, and you skip them when you change channels.",
                fontSize = BenflixType.small,
                lineHeight = BenflixType.small * 1.4f,
                color = BenflixColors.Muted,
                modifier = Modifier.padding(start = 12.dp, top = 14.dp, bottom = 6.dp),
            )
        }
        items(types, key = { it }) { type ->
            val on = type !in hidden
            EditLine(typeWords(type), if (on) "On" else "Off", { ChannelPrefs.setHidden(type, on) })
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
    LiveSurface(onClick = onClick, onLongClick = null, modifier = modifier.fillMaxWidth().height(46.dp)) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
            modifier = Modifier.fillMaxSize().padding(horizontal = 14.dp),
        ) {
            Text(name, fontSize = BenflixType.body, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(note, fontSize = BenflixType.small, color = LocalContentColor.current.copy(alpha = .72f), maxLines = 1)
        }
    }
}

private val TYPE_TALL = 69.dp
