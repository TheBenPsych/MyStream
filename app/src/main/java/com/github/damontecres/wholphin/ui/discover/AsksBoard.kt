package com.github.damontecres.wholphin.ui.discover

import android.os.SystemClock
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.focusGroup
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.wrapContentWidth
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.focusRestorer
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.tv.material3.LocalContentColor
import androidx.tv.material3.Text
import coil3.compose.AsyncImage
import com.github.damontecres.wholphin.data.model.DiscoverItem
import com.github.damontecres.wholphin.data.model.RequestStatus
import com.github.damontecres.wholphin.data.model.SeerrItemType
import com.github.damontecres.wholphin.services.CantFindEntry
import com.github.damontecres.wholphin.ui.components.BenflixChoice
import com.github.damontecres.wholphin.ui.components.BenflixChoiceDialog
import com.github.damontecres.wholphin.ui.main.LineSurface
import com.github.damontecres.wholphin.ui.theme.BenflixColors
import com.github.damontecres.wholphin.ui.theme.BenflixShapes
import com.github.damontecres.wholphin.ui.theme.BenflixSpace
import com.github.damontecres.wholphin.ui.theme.BenflixType
import com.github.damontecres.wholphin.ui.theme.Glowfin
import com.github.damontecres.wholphin.ui.tryRequestFocus
import com.github.damontecres.wholphin.ui.util.OwnPart
import com.github.damontecres.wholphin.ui.util.items
import com.github.damontecres.wholphin.util.launch
import com.github.damontecres.wholphin.util.rememberCoroutineScope
import kotlinx.coroutines.delay

/*
 * Light Trails part 5 (Ben 2026-12-26): Your asks, and Ben's Manage, on a TV. The groups are at the left, every ask is one
 * row with its line of light in one long list, and one fixed place at the bottom explains the row you are on and has its
 * buttons. OK (or Right) on a row goes to its buttons, Up or Back goes back to the row.
 */

/** What the buttons under the list can do */
internal interface BoardActs {
    fun open(item: DiscoverItem)

    fun answer(
        entries: List<RequestEntry>,
        yes: Boolean,
    )

    fun cantFind(entry: RequestEntry)

    fun tryAgain(entry: RequestEntry)

    fun tryAgain(key: String)

    fun lookAgain(
        kind: String,
        tmdb: Int,
    )

    /** Asks Tower why a stuck one is stuck */
    fun whyStuck(
        kind: String,
        tmdb: Int,
    )

    fun stop(entry: RequestEntry)

    fun changeToYes(requestId: Int)
}

/** Ben's choices for the whole board: whose asks, what kind, and who gets a yes by itself */
internal class ManagePicks(
    val entries: List<RequestEntry>,
    val lines: List<AskLine>,
    val who: String?,
    val onWho: (String?) -> Unit,
    val kind: String?,
    val onKind: (String?) -> Unit,
    val onAutoYes: () -> Unit,
)

private class BoardButton(
    val words: String,
    val onClick: () -> Unit,
)

private class BoardLine(
    val key: String,
    val title: String,
    /** "62% here · Maya asked 2 days ago" */
    val under: String,
    val picture: String?,
    val square: Boolean,
    val where: AskWhere?,
    /** What the place at the bottom says about it */
    val why: String,
    val buttons: List<BoardButton>,
    /** Waiting for Ben's yes: what a press does with it when several are picked at once */
    val entry: RequestEntry? = null,
    val line: AskLine? = null,
    val onLit: () -> Unit = {},
)

private class BoardGroup(
    val lane: ManageLane,
    val lines: List<BoardLine>,
) {
    /** Its number is amber: these need Ben */
    val hot: Boolean get() = lines.isNotEmpty() && (lane == ManageLane.NEEDS || lane == ManageLane.STUCK)
}

@Composable
internal fun AsksBoardPage(
    mineOnly: Boolean,
    entries: List<RequestEntry>,
    lines: List<AskLine>,
    /** When Tower said yes by itself, by request number */
    autoAt: Map<Int, Long>,
    /** Auto-yes lines whose request has left Seerr's list */
    autoOnly: List<AutoYes>,
    /** "Couldn't find it" cards whose request has left Seerr's list */
    oldCards: List<CantFindEntry>,
    cantFind: Map<String, CantFindEntry>,
    holds: Map<String, String>,
    reasons: Map<String, String>,
    filters: ManagePicks?,
    acts: BoardActs,
) {
    val groups =
        remember(mineOnly, entries, lines, autoAt, autoOnly, oldCards, cantFind, holds, reasons) {
            boardGroups(mineOnly, entries, lines, autoAt, autoOnly, oldCards, cantFind, holds, reasons, acts)
        }
    var asking by remember { mutableStateOf<String?>(null) }
    if (filters != null && asking != null) ManagePickDialog(filters, asking == WHO, onDismiss = { asking = null })
    AsksBoard(
        groups = groups,
        choices =
            if (filters == null) {
                emptyList()
            } else {
                listOf(
                    BoardButton(filters.who ?: "Everyone") { asking = WHO },
                    BoardButton(filters.kind ?: "All kinds") { asking = KIND },
                    BoardButton("Who gets a yes", filters.onAutoYes),
                )
            },
        empty = if (filters?.who != null || filters?.kind != null) "Nothing here with these choices." else null,
        nothing = if (mineOnly) NOTHING_ASKED_YET else "When someone asks for something, it shows up here.",
        onAnswer = { picked, yes ->
            picked.forEach { (if (yes) it.line?.onYes else it.line?.onNo)?.invoke() }
            picked.mapNotNull { it.entry }.takeIf { it.isNotEmpty() }?.let { acts.answer(it, yes) }
        },
    )
}

private fun boardGroups(
    mineOnly: Boolean,
    entries: List<RequestEntry>,
    lines: List<AskLine>,
    autoAt: Map<Int, Long>,
    autoOnly: List<AutoYes>,
    oldCards: List<CantFindEntry>,
    cantFind: Map<String, CantFindEntry>,
    holds: Map<String, String>,
    reasons: Map<String, String>,
    acts: BoardActs,
): List<BoardGroup> {
    fun RequestEntry.lost() = if (available) null else cantFindKey()?.let { cantFind[it] }
    val byLane =
        entries
            .sortedByDescending { it.request.createdAt.orEmpty() }
            .groupBy { it.manageLane(it.lost() != null).shownAs(mineOnly) }
    val linesByLane = lines.groupBy { it.manageLane().shownAs(mineOnly) }

    fun line(
        entry: RequestEntry,
        lane: ManageLane,
    ): BoardLine {
        val lost = entry.lost()
        val movie = entry.item?.type == SeerrItemType.MOVIE
        val holdKind = if (movie) "movie" else "tv"
        val tmdb = entry.request.media?.tmdbId
        return entry.boardLine(
            key = "${lane.name}-seerr-${entry.request.id ?: entry.hashCode()}",
            lane = lane,
            mineOnly = mineOnly,
            lost = lost,
            saidAt = entry.request.id?.let { autoAt[it] },
            hold = tmdb?.let { holds["$holdKind:$it"] }?.takeIf { it.isNotBlank() },
            reason = entry.request.id?.let { reasons[DeclineWhy.key(it)] },
            acts = acts,
            holdKind = holdKind,
        )
    }
    val lanes = if (mineOnly) listOf(ManageLane.WAY, ManageLane.READY, ManageLane.NO) else ManageLane.entries
    return lanes
        .map { lane ->
            val here =
                if (lane == ManageLane.AUTO) {
                    entries
                        .filter { it.request.id in autoAt }
                        .sortedByDescending { autoAt[it.request.id] }
                        .map { line(it, lane) } + autoOnly.map { it.boardLine() }
                } else {
                    val old = ManageLane.STUCK.shownAs(mineOnly) == lane
                    byLane[lane].orEmpty().map { line(it, lane) } +
                        linesByLane[lane].orEmpty().map { it.boardLine(lane) } +
                        (if (old) oldCards.map { it.boardLine(mineOnly, acts) } else emptyList())
                }
            BoardGroup(lane, here.distinctBy { it.key })
        }.filter { !mineOnly || it.lines.isNotEmpty() }
}

/** Your own asks need fewer groups: everything that isn't here yet is on its way */
private fun ManageLane.shownAs(mineOnly: Boolean): ManageLane =
    if (mineOnly && (this == ManageLane.NEEDS || this == ManageLane.STUCK)) ManageLane.WAY else this

private fun RequestEntry.boardLine(
    key: String,
    lane: ManageLane,
    mineOnly: Boolean,
    lost: CantFindEntry?,
    saidAt: Long?,
    hold: String?,
    reason: String?,
    acts: BoardActs,
    holdKind: String,
): BoardLine {
    val title = item
    val now = askWhere(lost, toBen = !mineOnly)
    val whenAsked = ago(request.createdAt)
    val asked = listOfNotNull(if (mineOnly) "asked" else "$who asked", whenAsked).joinToString(" ")
    val said = if (saidAt == null) null else "Tower said yes ${autoYesDay(saidAt)} ${autoYesTime(saidAt)}"
    val tmdb = request.media?.tmdbId
    val yes = !available && status == RequestStatus.APPROVED
    val stuck = now.mood == AskMood.STUCK && status != RequestStatus.DECLINED
    val details = title?.let { BoardButton(if (available) "Open" else "Details") { acts.open(it) } }
    val waits = !mineOnly && status == RequestStatus.PENDING && !available
    return BoardLine(
        key = key,
        title = title?.title ?: "Unknown title",
        under =
            when {
                lane == ManageLane.AUTO -> listOfNotNull(asked, said).joinToString(" · ")
                waits || lane == ManageLane.READY -> asked.replaceFirstChar { it.uppercase() }
                else -> "${now.words} · $asked"
            },
        picture = title?.backDropUrl ?: title?.posterUrl,
        square = title?.backDropUrl == null,
        where = now,
        why =
            when {
                status == RequestStatus.DECLINED -> {
                    val by = if (mineOnly) "Ben" else "You"
                    if (reason != null) "$by said no: $reason" else "$by said no."
                }

                lost != null -> {
                    lost.note?.let { "Ben couldn't find it: $it" } ?: "Ben looked but couldn't find a copy."
                }

                stuck -> {
                    hold ?: "No good copy found yet. Tower keeps looking."
                }

                else -> {
                    listOfNotNull(
                        said.takeIf { lane != ManageLane.AUTO },
                        title?.overview?.takeIf { it.isNotBlank() },
                    ).joinToString(". ")
                }
            },
        buttons =
            buildList {
                if (waits) {
                    add(BoardButton("Say yes") { acts.answer(listOf(this@boardLine), true) })
                    add(BoardButton("Say no") { acts.answer(listOf(this@boardLine), false) })
                }
                if (!mineOnly && stuck && yes && lost == null && tmdb != null) {
                    add(BoardButton("Look again") { acts.lookAgain(holdKind, tmdb) })
                }
                if (!mineOnly && lost != null) add(BoardButton("Try again") { acts.tryAgain(this@boardLine) })
                details?.let { add(it) }
                if (!mineOnly && stuck && yes && lost == null) add(BoardButton("Can't find") { acts.cantFind(this@boardLine) })
                if (!mineOnly && yes) add(BoardButton("Stop") { acts.stop(this@boardLine) })
                val id = request.id
                if (!mineOnly && status == RequestStatus.DECLINED && id != null) {
                    add(BoardButton("Change to yes") { acts.changeToYes(id) })
                }
            },
        entry = if (waits) this else null,
        onLit = { if (!mineOnly && stuck && yes && tmdb != null) acts.whyStuck(holdKind, tmdb) },
    )
}

private fun AskLine.boardLine(lane: ManageLane): BoardLine {
    val now = askWhere()
    return BoardLine(
        key = "${lane.name}-$key",
        title = title,
        under = listOf(if (onYes != null) "" else now.words, sub).filter { it.isNotBlank() }.joinToString(" · "),
        picture = cover,
        square = true,
        where = now,
        why = why,
        buttons =
            listOfNotNull(
                onYes?.let { BoardButton("Say yes", it) },
                onNo?.let { BoardButton("Say no", it) },
                onRetry?.let { BoardButton("Look again", it) },
                onOpen?.let { BoardButton("Open", it) },
                onRemove?.let { BoardButton("Take off the list", it) },
            ),
        line = if (onYes != null) this else null,
    )
}

private fun CantFindEntry.boardLine(
    mineOnly: Boolean,
    acts: BoardActs,
): BoardLine {
    val item = discoverItem()
    return BoardLine(
        key = "old-$key",
        title = item.title ?: "Unknown title",
        under = "No good copy yet",
        picture = item.posterUrl,
        square = true,
        where = AskWhere(1, "No good copy yet", AskMood.STUCK),
        why = note?.let { "Ben couldn't find it: $it" } ?: "Ben looked but couldn't find a copy.",
        buttons =
            listOfNotNull(
                if (mineOnly) null else BoardButton("Try again") { acts.tryAgain(key) },
                BoardButton("Details") { acts.open(item) },
            ),
    )
}

private fun AutoYes.boardLine() =
    BoardLine(
        key = "auto-$id",
        title = title,
        under = "$who · $what · Tower said yes ${autoYesDay(at)} ${autoYesTime(at)}",
        picture = null,
        square = true,
        where = null,
        why = "It has left the list since.",
        buttons = emptyList(),
    )

/** Whose asks, or what kind */
@Composable
private fun ManagePickDialog(
    picks: ManagePicks,
    people: Boolean,
    onDismiss: () -> Unit,
) {
    val choices =
        if (people) {
            val names = (picks.entries.map { it.who } + picks.lines.map { it.who ?: "Ben" }).distinct().sorted()
            listOf(BenflixChoice("Everyone", { picks.onWho(null) }, selected = picks.who == null)) +
                names.map { name -> BenflixChoice(name, { picks.onWho(name) }, selected = picks.who == name) }
        } else {
            val kinds =
                MANAGE_KINDS.filter { k -> picks.entries.any { it.manageKind() == k } || picks.lines.any { it.manageKind() == k } }
            listOf(BenflixChoice("All kinds", { picks.onKind(null) }, selected = picks.kind == null)) +
                kinds.map { kind -> BenflixChoice(kind, { picks.onKind(kind) }, selected = picks.kind == kind) }
        }
    BenflixChoiceDialog(title = if (people) "Whose asks?" else "What kind?", choices = choices, onDismissRequest = onDismiss)
}

/** A row of the long list: a group's name, one ask, or that the group is empty */
private class BoardRow(
    val group: BoardGroup,
    val line: BoardLine?,
)

@Composable
private fun AsksBoard(
    groups: List<BoardGroup>,
    choices: List<BoardButton>,
    /** Said in an empty group instead of its own words */
    empty: String?,
    nothing: String,
    onAnswer: (List<BoardLine>, Boolean) -> Unit,
) {
    val rows = remember(groups) { groups.flatMap { g -> listOf(BoardRow(g, null)) + g.lines.map { BoardRow(g, it) } } }
    val all = remember(groups) { groups.flatMap { it.lines } }
    // The ask the remote is on, or was on last. Its buttons are at the bottom.
    var litKey by rememberSaveable { mutableStateOf<String?>(null) }
    var litAt by remember { mutableStateOf(0) }
    val lit = all.firstOrNull { it.key == litKey } ?: all.getOrNull(litAt.coerceAtMost(all.lastIndex))
    val here = lit?.let { l -> groups.firstOrNull { l in it.lines } } ?: groups.firstOrNull()
    val landing = remember { FocusRequester() }
    val firstButton = remember { FocusRequester() }
    val words = remember(groups.size) { List(groups.size) { FocusRequester() } }
    val listState = rememberLazyListState()
    val scope = rememberCoroutineScope()
    var buttonsHaveFocus by remember { mutableStateOf(false) }
    var onBoard by remember { mutableStateOf(false) }
    var leftBoardAt by remember { mutableStateOf(0L) }
    // Several at once: the ones that are ticked, or null while you aren't picking
    var ticks by remember { mutableStateOf<Set<String>?>(null) }
    val waiting = all.filter { it.entry != null || it.line != null }
    BackHandler(enabled = buttonsHaveFocus) { landing.tryRequestFocus() }
    BackHandler(enabled = ticks != null && !buttonsHaveFocus) { ticks = null }

    // An ask you answered leaves its group: the remote goes to the one that took its place
    LaunchedEffect(all) {
        if (litKey == null || all.any { it.key == litKey }) return@LaunchedEffect
        litKey = all.getOrNull(litAt.coerceAtMost(all.lastIndex))?.key
        delay(SETTLE_MS)
        // (only when the remote was on the board: the list can also change while you are on the words at the top)
        if (onBoard || SystemClock.uptimeMillis() - leftBoardAt < JUST_LEFT_MS) landing.tryRequestFocus()
    }

    fun show(group: BoardGroup) {
        scope.launch {
            val at = rows.indexOfFirst { it.group === group }.coerceAtLeast(0)
            group.lines.firstOrNull()?.let { line ->
                litKey = line.key
                litAt = all.indexOf(line)
            }
            listState.scrollToItem(at)
        }
    }

    Column(
        Modifier
            .fillMaxSize()
            .onFocusChanged {
                if (onBoard && !it.hasFocus) leftBoardAt = SystemClock.uptimeMillis()
                onBoard = it.hasFocus
            }.padding(horizontal = BenflixSpace.tvEdge),
    ) {
        Row(Modifier.weight(1f).fillMaxWidth()) {
            Column(
                verticalArrangement = Arrangement.spacedBy(2.dp),
                modifier =
                    Modifier
                        .padding(top = STEPS_TALL)
                        .width(GROUPS_WIDE)
                        .focusRestorer()
                        .focusGroup(),
            ) {
                groups.forEachIndexed { i, group ->
                    GroupWord(
                        name = group.lane.title,
                        count = group.lines.size,
                        hot = group.hot,
                        here = group === here,
                        onClick = { if (group.lines.isNotEmpty()) landing.tryRequestFocus() },
                        modifier =
                            Modifier
                                .focusRequester(words[i])
                                .onFocusChanged { if (it.isFocused && group !== here) show(group) }
                                .toTheRight { group.lines.isNotEmpty() && landing.tryRequestFocus() },
                    )
                }
                if (choices.isNotEmpty()) {
                    Spacer(Modifier.height(10.dp))
                    choices.forEach { choice ->
                        GroupWord(
                            choice.words,
                            null,
                            hot = false,
                            here = false,
                            onClick = choice.onClick,
                            modifier = Modifier.toTheRight { lit != null && landing.tryRequestFocus() },
                        )
                    }
                }
            }
            Column(Modifier.padding(start = 20.dp).weight(1f).fillMaxHeight()) {
                PlaceNames()
                if (all.isEmpty() && groups.all { it.lane != ManageLane.AUTO }) {
                    Text(nothing, fontSize = BenflixType.body, color = BenflixColors.Soft, modifier = Modifier.padding(12.dp))
                    return@Column
                }
                LazyColumn(
                    state = listState,
                    verticalArrangement = Arrangement.spacedBy(2.dp),
                    contentPadding = PaddingValues(bottom = 8.dp),
                    modifier = Modifier.fillMaxSize().focusRestorer(landing),
                ) {
                    items(rows, key = { row -> row.line?.key ?: "group-${row.group.lane.name}" }) { row ->
                        val line = row.line
                        if (line == null) {
                            GroupHead(row.group, empty)
                            return@items
                        }
                        BoardRowView(
                            line = line,
                            ticked = ticks?.takeIf { line in waiting }?.contains(line.key),
                            onClick = {
                                val picked = ticks
                                when {
                                    picked != null && line in waiting -> {
                                        ticks = if (line.key in picked) picked - line.key else picked + line.key
                                    }

                                    line.buttons.isNotEmpty() -> {
                                        firstButton.tryRequestFocus()
                                    }
                                }
                            },
                            modifier =
                                Modifier
                                    .then(if (line === lit) Modifier.focusRequester(landing) else Modifier)
                                    .focusProperties { left = words.getOrNull(groups.indexOf(row.group)) ?: FocusRequester.Default }
                                    .toTheRight {
                                        litKey == line.key && (line.buttons.isNotEmpty() || ticks != null) && firstButton.tryRequestFocus()
                                    }.onFocusChanged {
                                        if (it.isFocused) {
                                            litKey = line.key
                                            litAt = all.indexOf(line)
                                            line.onLit()
                                        }
                                    },
                        )
                    }
                }
            }
        }
        Box(Modifier.fillMaxWidth().height(1.dp).background(BenflixColors.Line))
        OwnPart {
            val picked = ticks
            BoardStrip(
                line = lit,
                buttons =
                    if (picked != null) {
                        val chosen = waiting.filter { it.key in picked }

                        fun answer(yes: Boolean) {
                            if (chosen.isEmpty()) return
                            ticks = null
                            onAnswer(chosen, yes)
                        }
                        listOf(
                            BoardButton("Yes to ${chosen.size}") { answer(true) },
                            BoardButton("No to ${chosen.size}") { answer(false) },
                            BoardButton("Done picking") {
                                ticks = null
                                landing.tryRequestFocus()
                            },
                        )
                    } else {
                        val many =
                            if (lit != null && lit in waiting && waiting.size > 1) {
                                listOf(
                                    BoardButton("Yes to all ${waiting.size}") { onAnswer(waiting, true) },
                                    BoardButton("Pick several") {
                                        ticks = setOf(lit.key)
                                        landing.tryRequestFocus()
                                    },
                                )
                            } else {
                                emptyList()
                            }
                        lit?.buttons.orEmpty() + many
                    },
                picking = picked != null,
                first = firstButton,
                back = landing,
                modifier = Modifier.onFocusChanged { buttonsHaveFocus = it.hasFocus },
            )
        }
    }
}

/** Right goes where [go] sends the remote. False = nothing there, the remote moves as usual. */
private fun Modifier.toTheRight(go: () -> Boolean): Modifier =
    onPreviewKeyEvent { it.key == Key.DirectionRight && it.type == KeyEventType.KeyDown && go() }

/** The names over the lines of light: Asked, Said yes, Found, Coming, Ready */
@Composable
private fun PlaceNames() {
    Box(Modifier.fillMaxWidth().height(STEPS_TALL).padding(end = 12.dp)) {
        Row(Modifier.align(Alignment.CenterEnd).width(TRACK_WIDE + NAME_WIDE)) {
            ASK_PLACES.forEach { name ->
                Text(
                    text = name,
                    fontSize = BenflixType.tag,
                    color = BenflixColors.Muted,
                    maxLines = 1,
                    softWrap = false,
                    // (a name a hair wider than its place stays whole, over the middle of its dot)
                    modifier = Modifier.weight(1f).wrapContentWidth(unbounded = true),
                )
            }
        }
    }
}

/** A group's name at the left; the one the remote is in has the aqua mark */
@Composable
private fun GroupWord(
    name: String,
    count: Int?,
    hot: Boolean,
    here: Boolean,
    onClick: () -> Unit,
    modifier: Modifier,
) {
    LineSurface(
        background = Color.Transparent,
        words = if (here) BenflixColors.Text else BenflixColors.Muted,
        onClick = onClick,
        onLongClick = null,
        modifier = modifier.fillMaxWidth().height(GROUP_TALL),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxSize().padding(end = 12.dp)) {
            Box(
                Modifier
                    .width(3.dp)
                    .height(18.dp)
                    .background(if (here) Glowfin.Aqua else Color.Transparent, BenflixShapes.Small),
            )
            Text(
                text = name,
                fontSize = BenflixType.body,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.padding(start = 9.dp).weight(1f),
            )
            if (count != null) {
                // (on the lit white row the amber is too light to read)
                val own = LocalContentColor.current
                Text(
                    text = count.toString(),
                    fontSize = BenflixType.small,
                    color = if (hot && own != BenflixColors.OnFocusFill) CALM_YELLOW else own.copy(alpha = .7f),
                    maxLines = 1,
                )
            }
        }
    }
}

@Composable
private fun GroupHead(
    group: BoardGroup,
    empty: String?,
) {
    Column(Modifier.padding(start = 12.dp, top = 8.dp, bottom = 4.dp)) {
        Text(group.lane.title, fontSize = BenflixType.small, color = BenflixColors.Muted, maxLines = 1)
        if (group.lines.isEmpty()) {
            Text(
                text = empty ?: group.lane.empty,
                fontSize = BenflixType.small,
                color = BenflixColors.Soft,
                modifier = Modifier.padding(top = 6.dp, bottom = 4.dp),
            )
        }
    }
}

/** One ask: its picture, name, what is happening, and its line */
@Composable
private fun BoardRowView(
    line: BoardLine,
    /** Null while you aren't picking several */
    ticked: Boolean?,
    onClick: () -> Unit,
    modifier: Modifier,
) {
    LineSurface(
        background = Color.Transparent,
        words = BenflixColors.Text,
        onClick = onClick,
        onLongClick = null,
        modifier = modifier.fillMaxWidth().height(LINE_TALL),
    ) {
        val own = LocalContentColor.current
        val lit = own == BenflixColors.OnFocusFill
        val mood = line.where?.mood?.color
        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxSize().padding(horizontal = 12.dp)) {
            if (ticked != null) {
                Text(
                    text = if (ticked) "✓" else "○",
                    fontSize = BenflixType.lead,
                    fontWeight = FontWeight.SemiBold,
                    color = own,
                    modifier = Modifier.width(26.dp),
                )
            }
            Box(Modifier.width(PICTURE_WIDE), contentAlignment = Alignment.Center) {
                AsyncImage(
                    model = line.picture,
                    contentDescription = null,
                    contentScale = ContentScale.Crop,
                    modifier =
                        Modifier
                            .size(if (line.square) PICTURE_TALL else PICTURE_WIDE, PICTURE_TALL)
                            .clip(BenflixShapes.Small)
                            .background(BenflixColors.Raised),
                )
            }
            Column(Modifier.padding(start = 12.dp).weight(1f)) {
                Text(
                    text = line.title,
                    fontSize = BenflixType.body,
                    fontWeight = FontWeight.Medium,
                    color = if (mood != null && !lit) mood else own,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    text = line.under,
                    fontSize = BenflixType.tag,
                    color = own.copy(alpha = .65f),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            if (line.where != null) {
                AskTrack(line.where, Modifier.padding(horizontal = NAME_WIDE / 2 - 7.dp).width(TRACK_WIDE + 14.dp), onWhite = lit)
            }
        }
    }
}

/** The fixed place at the bottom: what is going on with the ask you are on, and its buttons */
@Composable
private fun BoardStrip(
    line: BoardLine?,
    buttons: List<BoardButton>,
    picking: Boolean,
    first: FocusRequester,
    back: FocusRequester,
    modifier: Modifier,
) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(20.dp),
        modifier = modifier.fillMaxWidth().height(STRIP_TALL),
    ) {
        if (line == null) return@Row
        Column(verticalArrangement = Arrangement.spacedBy(3.dp), modifier = Modifier.weight(1f)) {
            Text(
                text = if (picking) "Pick several" else line.title,
                fontSize = BenflixType.rowName,
                fontWeight = FontWeight.Medium,
                color = BenflixColors.Text,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                text = if (picking) "OK on a row picks it. Right goes to the answers." else line.why,
                fontSize = BenflixType.small,
                lineHeight = BenflixType.small * 1.4f,
                color = BenflixColors.Soft,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
        }
        Row(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            modifier = Modifier.focusProperties { up = back }.focusGroup(),
        ) {
            buttons.forEachIndexed { i, button ->
                LineSurface(
                    background = BenflixColors.Raised,
                    words = BenflixColors.Text,
                    onClick = button.onClick,
                    onLongClick = null,
                    modifier =
                        Modifier
                            .height(BUTTON_TALL)
                            .focusProperties {
                                up = back
                                if (i == 0) left = back
                            }.then(if (i == 0) Modifier.focusRequester(first) else Modifier),
                ) {
                    Box(Modifier.fillMaxHeight().padding(horizontal = 14.dp), contentAlignment = Alignment.Center) {
                        Text(button.words, fontSize = BenflixType.small, maxLines = 1, softWrap = false)
                    }
                }
            }
        }
    }
}

private const val WHO = "who"
private const val KIND = "kind"

/** How long the list settles before the remote moves onto it */
private const val SETTLE_MS = 90L

/** The row the remote was on is gone: the board had it until just now */
private const val JUST_LEFT_MS = 1_000L

private val GROUPS_WIDE = 176.dp
private val GROUP_TALL = 36.dp
private val STEPS_TALL = 28.dp
private val LINE_TALL = 46.dp
private val PICTURE_WIDE = 58.dp
private val PICTURE_TALL = 33.dp

/** From the first place on a line to the last, and the room one name over it takes */
private val TRACK_WIDE = 236.dp
private val NAME_WIDE = 59.dp
private val STRIP_TALL = 92.dp
private val BUTTON_TALL = 36.dp
