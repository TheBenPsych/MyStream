package com.github.damontecres.wholphin.ui.main

import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.tv.material3.ClickableSurfaceDefaults
import androidx.tv.material3.LocalContentColor
import androidx.tv.material3.Text
import com.github.damontecres.wholphin.services.HarborAlert
import com.github.damontecres.wholphin.services.HarborComing
import com.github.damontecres.wholphin.ui.components.BoardAct
import com.github.damontecres.wholphin.ui.components.BoardFoot
import com.github.damontecres.wholphin.ui.components.BoardHead
import com.github.damontecres.wholphin.ui.components.BoardRow
import com.github.damontecres.wholphin.ui.components.FootLine
import com.github.damontecres.wholphin.ui.components.GroupWord
import com.github.damontecres.wholphin.ui.components.ListBoard
import com.github.damontecres.wholphin.ui.components.LocalBoardFoot
import com.github.damontecres.wholphin.ui.components.toTheRight
import com.github.damontecres.wholphin.ui.preferences.goesLeftTo
import com.github.damontecres.wholphin.ui.theme.BenflixColors
import com.github.damontecres.wholphin.ui.theme.BenflixShapes
import com.github.damontecres.wholphin.ui.theme.BenflixType
import com.github.damontecres.wholphin.ui.theme.Glowfin
import com.github.damontecres.wholphin.ui.theme.GlowfinDisplayFont
import com.github.damontecres.wholphin.ui.tryRequestFocus
import com.github.damontecres.wholphin.ui.util.OwnPart
import com.github.damontecres.wholphin.ui.util.Surface
import com.github.damontecres.wholphin.ui.util.items
import com.github.damontecres.wholphin.util.launch
import com.github.damontecres.wholphin.util.rememberCoroutineScope

/*
 * Light Trails, the TV's Server page (Ben approved 2026-12-23): the groups on the left, every page in one list with
 * the Dashboard first, and what the lit line does at the bottom with its buttons. The pages themselves are as before.
 */

/** What the Dashboard shows, read by the page */
internal class DashboardNow(
    val tiles: List<GlanceTile>,
    val needs: List<NeedLine>,
    val alerts: List<HarborAlert>,
    val coming: List<HarborComing>,
    /** Nothing needs you: said in one grey line */
    val calmWords: String,
    /** How fresh the numbers are */
    val fresh: String?,
    val setupCard: (@Composable () -> Unit)?,
    /** The things you do most */
    val most: @Composable () -> Unit,
)

@Composable
internal fun ServerBoard(
    now: DashboardNow,
    query: String,
    listState: LazyListState,
    status: (ServerLine) -> ToolStatus?,
    onOpen: (ServerLine) -> Unit,
    onHealth: () -> Unit,
    onDownloads: () -> Unit,
    onRefresh: () -> Unit,
    onAll: () -> Unit,
    /** The page's first spot */
    firstFocus: FocusRequester,
    /** Each line's spot, so Back from its page lands on it */
    focusOf: (String) -> FocusRequester,
    modifier: Modifier = Modifier,
) {
    val foot = remember { BoardFoot() }
    val scope = rememberCoroutineScope()
    val words = remember { ServerGroup.entries.associateWith { FocusRequester() } }
    var here by rememberSaveable { mutableStateOf(ServerGroup.DASHBOARD) }
    val found = remember(query) { ServerGroup.find(query) }
    val firstOf: (ServerGroup) -> FocusRequester = { g -> g.lines.firstOrNull()?.let { focusOf(it.key) } ?: firstFocus }
    ListBoard(
        foot = foot,
        modifier = modifier,
        groups = {
            if (query.isNotBlank()) {
                val toFound = { found.firstOrNull()?.let { focusOf(it.key).tryRequestFocus() } == true }
                GroupWord("Found", found.size, hot = false, here = true, onClick = { toFound() }, modifier = Modifier.toTheRight(toFound))
                GroupWord("Every tool", null, hot = false, here = false, onClick = onAll, modifier = Modifier)
                return@ListBoard
            }
            ServerGroup.entries.forEach { g ->
                val waiting = g.lines.mapNotNull(status).count { it.light == Light.WARN || it.light == Light.BAD }
                val board = g == ServerGroup.DASHBOARD
                val things = now.needs.size + now.alerts.size
                OwnPart {
                    GroupWord(
                        name = g.title,
                        count = if (board) things.takeIf { it > 0 } else g.lines.size,
                        hot = if (board) things > 0 else waiting > 0,
                        here = here == g,
                        onClick = { firstOf(g).tryRequestFocus() },
                        modifier =
                            Modifier
                                .focusRequester(words.getValue(g))
                                .onFocusChanged {
                                    if (!it.isFocused || here == g) return@onFocusChanged
                                    // (its first line has to be on screen before Right can go to it)
                                    here = g
                                    scope.launch { listState.scrollToItem(startOf(g, listState.layoutInfo.totalItemsCount)) }
                                }.toTheRight { firstOf(g).tryRequestFocus() },
                        explain = GROUP_WORDS[g],
                    )
                }
            }
        },
    ) {
        LazyColumn(state = listState, contentPadding = PaddingValues(bottom = 8.dp), modifier = Modifier.fillMaxSize()) {
            if (query.isNotBlank()) {
                item(key = "found-name") { BoardHead(if (found.isEmpty()) "No tool by that name" else "Found for \"$query\"") }
                items(found, key = { "found-" + it.key }) { line ->
                    ServerLineRow(
                        line,
                        status(line),
                        { onOpen(line) },
                        Modifier.focusRequester(focusOf(line.key)),
                        where = line.group.title,
                    )
                }
                return@LazyColumn
            }
            val toBoard =
                Modifier
                    .goesLeftTo(words.getValue(ServerGroup.DASHBOARD))
                    .onFocusChanged { if (it.hasFocus) here = ServerGroup.DASHBOARD }
            item(
                key = "tiles",
            ) { BoardTiles(now.tiles, firstFocus, Modifier.onFocusChanged { if (it.hasFocus) here = ServerGroup.DASHBOARD }) }
            now.setupCard?.let { card -> item(key = "setup-card") { card() } }
            item(key = "needs-name") { BoardHead(if (now.needs.isEmpty() && now.alerts.isEmpty()) now.calmWords else "Needs you") }
            items(now.alerts, key = { "alert-" + it.title }) { alert ->
                BoardRow(
                    title = alert.title,
                    value = null,
                    explain = alert.text,
                    onClick = onHealth,
                    acts = listOf(BoardAct("Open", onClick = onHealth)),
                    hot = true,
                    hotColor = lightColor(if (alert.red) Light.BAD else Light.WARN),
                    modifier = toBoard,
                )
            }
            items(now.needs, key = { "need-" + it.key }) { need ->
                BoardRow(
                    title = need.text,
                    value = null,
                    explain = need.supporting,
                    onClick = {
                        need.actions
                            .singleOrNull()
                            ?.second
                            ?.invoke()
                    },
                    acts = need.actions.map { (name, press) -> BoardAct(name, onClick = press) },
                    hot = true,
                    hotColor = lightColor(need.light),
                    choose = need.actions.size > 1,
                    modifier = toBoard,
                )
            }
            item(key = "most") { Column(toBoard) { now.most() } }
            item(key = "refresh") {
                BoardRow(
                    title = "Refresh",
                    value = now.fresh,
                    explain = "Asks Tower for new numbers right now. They also come in by themselves.",
                    onClick = onRefresh,
                    acts = listOf(BoardAct("Refresh", stays = true, onClick = onRefresh)),
                    modifier = toBoard,
                )
            }
            if (now.coming.isNotEmpty()) item(key = "coming-name") { BoardHead("Coming in") }
            items(now.coming, key = { "coming-" + it.name }) { c ->
                BoardRow(
                    title = c.name,
                    value = c.words(),
                    explain = "On its way to your library. Downloads shows all of them.",
                    onClick = onDownloads,
                    acts = listOf(BoardAct("Open Downloads", onClick = onDownloads)),
                    hot = c.stuck,
                    modifier = toBoard,
                )
            }
            // Test drive (E1) walks one new thing at a time; the Fix list (E2) gathers Not right and Report a problem
            towerCardItems("try", "Test drive", max = 7, hideWhenEmpty = true)
            towerCardItems("fixlist", "Fix list for Claude", max = 6, hideWhenEmpty = true)
            // From here on every line is its own piece, counted from the end by startOf
            ServerGroup.entries.filter { it != ServerGroup.DASHBOARD }.forEach { g ->
                item(key = "group-" + g.name) { BoardHead(g.title) }
                items(g.lines, key = { "line-" + it.key }) { line ->
                    ServerLineRow(
                        line = line,
                        status = status(line),
                        onClick = { onOpen(line) },
                        modifier =
                            Modifier
                                .focusRequester(focusOf(line.key))
                                .goesLeftTo(words.getValue(g))
                                .onFocusChanged { if (it.hasFocus) here = g },
                    )
                }
            }
        }
    }
}

/** The list's piece a group starts at: its name, then its lines, with nothing after the last group */
private fun startOf(
    group: ServerGroup,
    pieces: Int,
): Int =
    if (group == ServerGroup.DASHBOARD) {
        0
    } else {
        (pieces - ServerGroup.entries.filter { it.ordinal >= group.ordinal }.sumOf { it.lines.size + 1 }).coerceAtLeast(0)
    }

private val GROUP_WORDS =
    mapOf(
        ServerGroup.DASHBOARD to "How Tower is doing, what needs you, and the things you do most.",
        ServerGroup.SERVER to "This week, problems, and the health of every part of Tower.",
        ServerGroup.WATCHING to "Who is watching right now, and who watched what.",
        ServerGroup.PEOPLE to "Accounts, messages, and the versions everyone is on.",
        ServerGroup.LIBRARY to "Your movies and shows, downloads, and the space they take.",
        ServerGroup.PLAYBACK to "For when something doesn't play the way it should.",
        ServerGroup.TOWER to "Tower's apps, chores and drives, and restarting.",
    )

/** Five numbers side by side: the small name, the number big, and one grey line */
@Composable
private fun BoardTiles(
    tiles: List<GlanceTile>,
    firstFocus: FocusRequester,
    modifier: Modifier,
) {
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = modifier.fillMaxWidth().padding(top = 2.dp)) {
        tiles.forEachIndexed { i, tile ->
            BoardTile(tile, Modifier.weight(1f).then(if (i == 0) Modifier.focusRequester(firstFocus) else Modifier))
        }
    }
}

@Composable
private fun BoardTile(
    tile: GlanceTile,
    modifier: Modifier,
) {
    val foot = LocalBoardFoot.current
    val source = remember { MutableInteractionSource() }
    // (.value, not `by`: read here, so the row is told when the remote comes; a read inside SideEffect isn't followed)
    val lit = source.collectIsFocusedAsState().value
    val who = remember { Any() }
    // (no buttons at the bottom: Right goes to the next number)
    SideEffect {
        foot?.follow(
            who,
            lit,
        ) { FootLine(tile.label, listOf(tile.value, tile.line).filter { it.isNotBlank() }.joinToString(". ")) }
    }
    Surface(
        onClick = tile.onClick,
        interactionSource = source,
        shape = ClickableSurfaceDefaults.shape(BenflixShapes.Card),
        colors =
            ClickableSurfaceDefaults.colors(
                containerColor = BenflixColors.Raised,
                contentColor = Glowfin.Text,
                focusedContainerColor = BenflixColors.FocusFill,
                focusedContentColor = BenflixColors.OnFocusFill,
            ),
        scale = ClickableSurfaceDefaults.scale(focusedScale = 1f),
        modifier = modifier,
    ) {
        val own = LocalContentColor.current
        val white = own == BenflixColors.OnFocusFill
        Column(
            verticalArrangement = Arrangement.spacedBy(2.dp),
            modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 10.dp),
        ) {
            Text(
                text = tile.label,
                fontSize = BenflixType.small,
                color = own.copy(alpha = .7f),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                text = tile.value,
                fontSize = BenflixType.pageTitle,
                fontFamily = GlowfinDisplayFont,
                fontWeight = FontWeight.SemiBold,
                color = tile.valueLight?.takeIf { it != Light.GOOD }?.let { lightOn(it, white) } ?: own,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                text = tile.line,
                fontSize = BenflixType.small,
                color = tile.lineLight?.let { lightOn(it, white) } ?: own.copy(alpha = .7f),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}
