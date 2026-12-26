package com.github.damontecres.wholphin.ui.main

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.focusGroup
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.focusRestorer
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.tv.material3.ClickableSurfaceDefaults
import androidx.tv.material3.Text
import com.github.damontecres.wholphin.ui.components.BenflixIcon
import com.github.damontecres.wholphin.ui.door.DoorFrameState
import com.github.damontecres.wholphin.ui.door.PageRows
import com.github.damontecres.wholphin.ui.music.MusicButton
import com.github.damontecres.wholphin.ui.nav.LocalTopBarOverlap
import com.github.damontecres.wholphin.ui.theme.BenflixColors
import com.github.damontecres.wholphin.ui.theme.BenflixShapes
import com.github.damontecres.wholphin.ui.theme.BenflixSpace
import com.github.damontecres.wholphin.ui.theme.BenflixType
import com.github.damontecres.wholphin.ui.theme.BenflixWeight
import com.github.damontecres.wholphin.ui.theme.Glowfin
import com.github.damontecres.wholphin.ui.touch.rememberIsTv
import com.github.damontecres.wholphin.ui.tryRequestFocus
import com.github.damontecres.wholphin.ui.util.Surface
import com.github.damontecres.wholphin.ui.util.itemsIndexed
import java.util.UUID

/**
 * Light Trails, part 1 (Ben approved 2026-12-23): Home > Choose your rows. Every row Home can have, in its order, with
 * On or Off beside it. OK on one goes to its choices at the bottom; Back (or Up) returns to the list. Each profile
 * keeps its own, and Settings > Look > Home rows shows the same list.
 */
@Composable
internal fun HomeRows(
    userId: UUID,
    frame: DoorFrameState,
    modifier: Modifier,
) {
    val context = LocalContext.current
    val isTv = rememberIsTv()
    var rows by remember(userId) { mutableStateOf(PageRows.choices(context, userId, PageRows.Page.HOME)) }
    var at by remember { mutableStateOf(rows.firstOrNull()?.key) }
    var choosing by remember { mutableStateOf(false) }
    val lines = remember { HashMap<String, FocusRequester>() }
    val choices = remember { FocusRequester() }
    val list = rememberLazyListState()
    val index = rows.indexOfFirst { it.key == at }.coerceAtLeast(0)
    val row = rows.getOrNull(index) ?: return
    val overlap = LocalTopBarOverlap.current
    val side = if (isTv) BenflixSpace.tvEdge else BenflixSpace.phoneEdge

    fun keep(next: List<PageRows.Choice>) {
        rows = next
        PageRows.save(context, userId, PageRows.Page.HOME, next)
    }

    fun move(by: Int) {
        val to = index + by
        if (to in rows.indices) keep(rows.toMutableList().also { it.add(to, it.removeAt(index)) })
    }
    frame.toTop = {}
    // A moved row stays in sight while its choices have the remote
    LaunchedEffect(index) {
        if (choosing && list.layoutInfo.visibleItemsInfo.none { it.index == index }) list.animateScrollToItem(index)
    }
    BackHandler(enabled = choosing) { lines[row.key]?.tryRequestFocus() }

    Column(modifier.fillMaxSize().padding(top = overlap)) {
        LazyColumn(
            state = list,
            contentPadding = PaddingValues(vertical = 6.dp),
            modifier =
                Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .focusRestorer(lines[row.key] ?: FocusRequester.Default),
        ) {
            itemsIndexed(rows, key = { _, it -> it.key }) { _, choice ->
                val mine = remember(choice.key) { lines.getOrPut(choice.key) { FocusRequester() } }
                RowLine(
                    choice = choice,
                    // (the row whose choices are open keeps a quiet mark)
                    picked = choice.key == at && (choosing || !isTv),
                    onClick = {
                        at = choice.key
                        choices.tryRequestFocus()
                    },
                    onFocus = { at = choice.key },
                    modifier = Modifier.focusRequester(mine).padding(horizontal = side - LINE_HANG),
                )
            }
        }
        Box(
            Modifier
                .padding(horizontal = side)
                .fillMaxWidth()
                .height(1.dp)
                .background(Glowfin.Line),
        )
        val about: @Composable (Modifier) -> Unit = { mod ->
            Column(mod) {
                Text(
                    text = row.label,
                    color = BenflixColors.Text,
                    fontSize = BenflixType.rowName,
                    fontWeight = BenflixWeight.Name,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    text = if (row.on) "Shown in place ${rows.take(index + 1).count { it.on }}." else "Not shown on Home.",
                    color = BenflixColors.Soft,
                    fontSize = BenflixType.body,
                    maxLines = 1,
                )
            }
        }
        val buttons: @Composable () -> Unit = {
            Row(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                modifier =
                    Modifier
                        .onFocusChanged { choosing = it.hasFocus }
                        .focusRequester(choices)
                        .focusGroup(),
            ) {
                MusicButton(
                    label = if (row.on) "Turn off" else "Turn on",
                    icon = if (row.on) BenflixIcon.CLOSE else BenflixIcon.CHECK,
                    onClick = { keep(rows.toMutableList().also { it[index] = row.copy(on = !row.on) }) },
                )
                MusicButton(label = "Up", icon = null, onClick = { move(-1) }, off = index == 0)
                MusicButton(label = "Down", icon = null, onClick = { move(1) }, off = index == rows.lastIndex)
            }
        }
        if (isTv) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.fillMaxWidth().padding(start = side, end = 28.dp, top = 18.dp, bottom = 30.dp),
            ) {
                about(Modifier.weight(1f))
                buttons()
            }
        } else {
            Column(
                verticalArrangement = Arrangement.spacedBy(12.dp),
                modifier = Modifier.fillMaxWidth().padding(horizontal = side, vertical = 14.dp),
            ) {
                about(Modifier)
                buttons()
            }
        }
    }
}

/** One plain line of the list: its name, and On or Off at the right */
@Composable
private fun RowLine(
    choice: PageRows.Choice,
    picked: Boolean,
    onClick: () -> Unit,
    onFocus: () -> Unit,
    modifier: Modifier,
) {
    Surface(
        onClick = onClick,
        shape = ClickableSurfaceDefaults.shape(BenflixShapes.Card),
        colors =
            ClickableSurfaceDefaults.colors(
                containerColor = if (picked) BenflixColors.Raised else Color.Transparent,
                contentColor = if (choice.on) BenflixColors.Text else BenflixColors.Muted,
                focusedContainerColor = BenflixColors.FocusFill,
                focusedContentColor = BenflixColors.OnFocusFill,
                pressedContainerColor = BenflixColors.FocusFill,
                pressedContentColor = BenflixColors.OnFocusFill,
            ),
        scale = ClickableSurfaceDefaults.scale(focusedScale = 1f),
        modifier = modifier.fillMaxWidth().height(LINE).onFocusChanged { if (it.isFocused) onFocus() },
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.fillMaxSize().padding(horizontal = LINE_HANG + 2.dp),
        ) {
            Text(
                text = choice.label,
                fontSize = BenflixType.body,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f),
            )
            Text(text = if (choice.on) "On" else "Off", fontSize = BenflixType.small, maxLines = 1)
        }
    }
}

private val LINE = 44.dp
private val LINE_HANG = 12.dp
