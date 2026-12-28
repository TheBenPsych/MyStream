package com.github.damontecres.wholphin.ui.main

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.focusGroup
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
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
import androidx.tv.material3.Border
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
import com.github.damontecres.wholphin.ui.util.LazyColumn
import com.github.damontecres.wholphin.ui.util.Surface
import com.github.damontecres.wholphin.ui.util.itemsIndexed
import java.util.UUID

/**
 * Light Trails, part 1 (Ben approved 2026-12-23): Home > Choose your rows. Every row a page can have, in its order, with
 * On or Off beside it. OK on one goes to its choices at the bottom; Back (or Up) returns to the list. Better rows (Ben
 * 2026-12-26): Home, Movies, Shows and Anime are all chosen here, and the choice follows the profile to every TV, phone
 * and browser. Settings > Look shows the same lists.
 */
@Composable
internal fun HomeRows(
    userId: UUID,
    frame: DoorFrameState,
    /** Looks for rows chosen on another TV, phone or browser */
    askFresh: suspend () -> Unit,
    modifier: Modifier,
) {
    val context = LocalContext.current
    val isTv = rememberIsTv()
    var page by rememberSaveable { mutableStateOf(PageRows.Page.HOME) }
    val changes = PageRows.changes.intValue
    var rows by remember(userId, page, changes) { mutableStateOf(PageRows.choices(context, userId, page)) }
    var at by remember(page) { mutableStateOf(rows.firstOrNull()?.key) }
    LaunchedEffect(userId) { askFresh() }
    var choosing by remember { mutableStateOf(false) }
    val lines = remember { HashMap<String, FocusRequester>() }
    val choices = remember { FocusRequester() }
    val list = remember(page) { LazyListState() }
    val index = rows.indexOfFirst { it.key == at }.coerceAtLeast(0)
    val row = rows.getOrNull(index) ?: return
    val overlap = LocalTopBarOverlap.current
    val side = if (isTv) BenflixSpace.tvEdge else BenflixSpace.phoneEdge

    fun keep(next: List<PageRows.Choice>) {
        rows = next
        PageRows.save(context, userId, page, next)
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

    val chips = remember { PageRows.Page.entries.associateWith { FocusRequester() } }
    Column(modifier.fillMaxSize().padding(top = overlap)) {
        Row(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            modifier =
                Modifier
                    .horizontalScroll(rememberScrollState())
                    .padding(horizontal = side, vertical = 8.dp)
                    .focusRestorer(chips.getValue(page))
                    .focusGroup(),
        ) {
            PageRows.Page.entries.forEach { p ->
                PageChip(
                    label = p.title,
                    picked = p == page,
                    onClick = { page = p },
                    modifier = Modifier.focusRequester(chips.getValue(p)),
                )
            }
        }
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
                    text = whereShown(page, row, rows.take(index + 1).count { it.on }),
                    color = BenflixColors.Soft,
                    fontSize = BenflixType.body,
                    maxLines = 1,
                )
                Text(
                    text = "Same on all your TVs, phones and browsers",
                    color = BenflixColors.Muted,
                    fontSize = BenflixType.small,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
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

/** "Shown in place 2." On Movies, Shows and Anime the rows stand under Keep watching, which always stays */
private fun whereShown(
    page: PageRows.Page,
    row: PageRows.Choice,
    place: Int,
): String =
    when {
        !row.on -> "Not shown on ${page.title}."
        page == PageRows.Page.HOME -> "Shown in place $place."
        else -> "Shown in place $place, under Keep watching."
    }

/** Which page's rows the list shows: the one picked has an outline in Glowfin's aqua */
@Composable
private fun PageChip(
    label: String,
    picked: Boolean,
    onClick: () -> Unit,
    modifier: Modifier,
) {
    Surface(
        onClick = onClick,
        shape = ClickableSurfaceDefaults.shape(BenflixShapes.Pill),
        colors =
            ClickableSurfaceDefaults.colors(
                containerColor = BenflixColors.Raised,
                contentColor = if (picked) BenflixColors.Text else BenflixColors.Soft,
                focusedContainerColor = BenflixColors.FocusFill,
                focusedContentColor = BenflixColors.OnFocusFill,
                pressedContainerColor = BenflixColors.FocusFill,
                pressedContentColor = BenflixColors.OnFocusFill,
            ),
        border =
            ClickableSurfaceDefaults.border(
                border = if (picked) Border(BorderStroke(2.dp, Glowfin.Aqua), shape = BenflixShapes.Pill) else Border.None,
                focusedBorder = Border.None,
                pressedBorder = Border.None,
            ),
        scale = ClickableSurfaceDefaults.scale(focusedScale = 1f),
        modifier = modifier,
    ) {
        Text(
            text = label,
            fontSize = BenflixType.body,
            maxLines = 1,
            modifier = Modifier.padding(horizontal = 16.dp, vertical = 7.dp),
        )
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
