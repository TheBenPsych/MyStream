package com.github.damontecres.wholphin.ui.discover

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.wrapContentSize
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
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
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.focusRestorer
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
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
import com.github.damontecres.wholphin.ui.theme.BenflixWeight
import com.github.damontecres.wholphin.ui.util.LazyColumn
import com.github.damontecres.wholphin.ui.util.items
import com.github.damontecres.wholphin.ui.util.itemsIndexed
import com.github.damontecres.wholphin.ui.util.scrollAsOneBlock

/*
 * Requests > Manage (Ben 2026-12-26), only for whoever says yes and no: who is waiting, as cards with Yes and No right on
 * them, then what is stuck and needs a different copy, then everything else. OK on a line opens what can be done with it.
 */

/** What Manage can do */
internal interface ManageActs {
    fun open(item: DiscoverItem)

    fun answer(
        entry: RequestEntry,
        yes: Boolean,
    )

    fun yesToAll(
        entries: List<RequestEntry>,
        lines: List<AskLine>,
    )

    fun cantFind(entry: RequestEntry)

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

/** Whose asks and what kind, and the two lists only an admin has */
internal class ManagePicks(
    val people: List<String>,
    val who: String?,
    val onWho: (String?) -> Unit,
    val kinds: List<String>,
    val kind: String?,
    val onKind: (String?) -> Unit,
    val onAutoYes: () -> Unit,
    val onHidden: () -> Unit,
) {
    val any: Boolean get() = who != null || kind != null

    /** What the button says: the choices that are on, or that there are some */
    val words: String get() = listOfNotNull(who, kind).joinToString(" · ").ifBlank { "Choices" }
}

/** Someone waiting for a yes */
internal class WaitingAsk(
    val key: String,
    val who: String,
    val asked: String,
    val title: String,
    val facts: String,
    val wide: String?,
    val cover: String?,
    val onYes: () -> Unit,
    val onNo: () -> Unit,
    val onDetails: (() -> Unit)?,
)

/** One line under a group's name */
internal class ManageLine(
    val key: String,
    val title: String,
    /** "Ann · looking for 12 days, every copy is too big" */
    val under: String,
    val picture: String?,
    val square: Boolean,
    val where: AskWhere?,
    /** The panel OK opens says this under the title */
    val why: String?,
    val choices: List<BenflixChoice>,
    /** Asks Tower why it is stuck */
    val onShown: (() -> Unit)? = null,
)

internal class ManageGroup(
    val lane: ManageLane,
    val lines: List<ManageLine>,
)

/** Everything Manage shows, worked out from the lists */
internal class ManageAsks(
    val entries: List<RequestEntry>,
    val lines: List<AskLine>,
    /** When Tower said yes by itself, by request number */
    val autoAt: Map<Int, Long>,
    /** Auto-yes lines whose request has left Seerr's list */
    val autoOnly: List<AutoYes>,
    /** "Couldn't find it" cards whose request has left Seerr's list */
    val oldCards: List<CantFindEntry>,
    val cantFind: Map<String, CantFindEntry>,
    val holds: Map<String, String>,
    val reasons: Map<String, String>,
    /** Age ratings, by title */
    val ages: Map<String, String>,
    val acts: ManageActs,
) {
    private fun RequestEntry.lost() = if (available) null else cantFindKey()?.let { cantFind[it] }

    private val newest = entries.sortedByDescending { it.request.createdAt.orEmpty() }
    private val byLane = newest.groupBy { it.manageLane(it.lost() != null) }

    val waiting: List<WaitingAsk> =
        byLane[ManageLane.NEEDS].orEmpty().map { entry ->
            WaitingAsk(
                key = "wait-${entry.request.id ?: entry.hashCode()}",
                who = entry.who,
                asked = listOfNotNull("${entry.who} asked", ago(entry.request.createdAt)).joinToString(" "),
                title = entry.item?.title ?: "Unknown title",
                facts = entry.facts(),
                wide = entry.item?.backDropUrl,
                cover = entry.item?.posterUrl,
                onYes = { acts.answer(entry, true) },
                onNo = { acts.answer(entry, false) },
                onDetails = entry.item?.let { { acts.open(it) } },
            )
        } +
            lines.filter { it.manageLane() == ManageLane.NEEDS }.map { line ->
                WaitingAsk(
                    key = "wait-${line.key}",
                    who = line.who ?: "Ben",
                    asked = "${line.who ?: "Someone"} asked",
                    title = line.title,
                    facts = line.sub.substringAfter(" · ").replaceFirstChar { it.uppercase() },
                    wide = null,
                    cover = line.cover,
                    onYes = { line.onYes?.invoke() },
                    onNo = { line.onNo?.invoke() },
                    onDetails = line.onOpen,
                )
            }

    val groups: List<ManageGroup> =
        listOf(ManageLane.STUCK, ManageLane.WAY, ManageLane.READY, ManageLane.NO, ManageLane.AUTO).map { lane ->
            val here =
                if (lane == ManageLane.AUTO) {
                    entries
                        .filter { it.request.id in autoAt }
                        .sortedByDescending { autoAt[it.request.id] }
                        .map { it.line(lane) } + autoOnly.map { it.line() }
                } else {
                    byLane[lane].orEmpty().map { it.line(lane) } +
                        lines.filter { it.manageLane() == lane }.map { it.line(lane) } +
                        (if (lane == ManageLane.STUCK) oldCards.map { it.line() } else emptyList())
                }
            ManageGroup(lane, here.distinctBy { it.key })
        }

    fun yesToAll() = acts.yesToAll(byLane[ManageLane.NEEDS].orEmpty(), lines.filter { it.manageLane() == ManageLane.NEEDS })

    private fun RequestEntry.facts(): String {
        val seasons = request.seasons.orEmpty().mapNotNull { it.seasonNumber }
        return listOfNotNull(
            manageKindOne(),
            when (seasons.size) {
                0 -> item?.releaseDate?.year?.toString()
                1 -> "Season ${seasons.first()}"
                else -> "${seasons.size} seasons"
            },
            item?.requestKey()?.let { ages[it] },
        ).joinToString(" · ")
    }

    private fun RequestEntry.line(lane: ManageLane): ManageLine {
        val lost = lost()
        val now = askWhere(lost, toBen = true)
        val saidAt = request.id?.let { autoAt[it] }
        val said = saidAt?.let { "Tower said yes ${autoYesDay(it).lowercaseDay()} ${autoYesTime(it)}" }
        val movie = item?.type == SeerrItemType.MOVIE
        val holdKind = if (movie) "movie" else "tv"
        val tmdb = request.media?.tmdbId
        val hold = tmdb?.let { holds["$holdKind:$it"] }?.takeIf { it.isNotBlank() }
        val reason = request.id?.let { reasons[DeclineWhy.key(it)] }
        val yes = !available && status == RequestStatus.APPROVED
        val searching = lane == ManageLane.STUCK && yes && lost == null && tmdb != null
        val whenAsked = listOfNotNull("$who asked", ago(request.createdAt)).joinToString(" ")
        return ManageLine(
            key = "${lane.name}-seerr-${request.id ?: hashCode()}",
            title = item?.title ?: "Unknown title",
            under =
                when (lane) {
                    ManageLane.AUTO -> listOfNotNull(who, said).joinToString(" · ")
                    ManageLane.STUCK -> "$who · " + (lost?.note ?: hold ?: now.words.replaceFirstChar { it.lowercase() })
                    ManageLane.NO -> listOfNotNull(whenAsked, reason).joinToString(" · ")
                    ManageLane.WAY -> "$whenAsked · ${timeLeft(minutesLeft) ?: now.words}"
                    else -> whenAsked
                },
            picture = item?.backDropUrl ?: item?.posterUrl,
            square = item?.backDropUrl == null,
            where = now.takeIf { lane == ManageLane.WAY },
            why =
                listOfNotNull(
                    facts(),
                    whenAsked,
                    said.takeIf { lane != ManageLane.AUTO },
                    hold,
                    reason?.let { "You said: $it" },
                ).joinToString(". "),
            choices =
                buildList {
                    if (searching) {
                        add(BenflixChoice("Try another copy", { acts.lookAgain(holdKind, tmdb) }, note = "Looks again for one that fits"))
                    }
                    if (lost != null) add(BenflixChoice("Try again", { acts.tryAgain(lost.key) }))
                    item?.let { add(BenflixChoice(if (available) "Open" else "Details", { acts.open(it) })) }
                    if (searching) {
                        add(
                            BenflixChoice("Say it can't be found", { acts.cantFind(this@line) }, note = "$who sees that you looked"),
                        )
                    }
                    if (yes) add(BenflixChoice("Stop looking for it", { acts.stop(this@line) }))
                    val id = request.id
                    if (status == RequestStatus.DECLINED && id != null) add(BenflixChoice("Change to yes", { acts.changeToYes(id) }))
                },
            onShown = if (searching) ({ acts.whyStuck(holdKind, tmdb) }) else null,
        )
    }

    private fun AskLine.line(lane: ManageLane): ManageLine {
        val now = askWhere()
        return ManageLine(
            key = "${lane.name}-$key",
            title = title,
            under =
                listOf(
                    sub,
                    why.ifBlank {
                        if (lane ==
                            ManageLane.READY
                        ) {
                            ""
                        } else {
                            now.words
                        }
                    },
                ).filter { it.isNotBlank() }.joinToString(" · "),
            picture = cover,
            square = true,
            where = now.takeIf { lane == ManageLane.WAY },
            why = why.ifBlank { null },
            choices =
                listOfNotNull(
                    onRetry?.let { BenflixChoice("Try another copy", it) },
                    onOpen?.let { BenflixChoice("Open", it) },
                    onRemove?.let { BenflixChoice("Take it off the list", it) },
                ).ifEmpty { listOf(BenflixChoice("OK", onClick = {})) },
        )
    }

    private fun CantFindEntry.line(): ManageLine {
        val item = discoverItem()
        return ManageLine(
            key = "old-$key",
            title = item.title ?: "Unknown title",
            under = note ?: "Looked everywhere, no good copy",
            picture = item.backDropUrl ?: item.posterUrl,
            square = item.backDropUrl == null,
            where = null,
            why = "Ben couldn't find a good copy.",
            choices =
                listOf(
                    BenflixChoice("Try again", { acts.tryAgain(key) }),
                    BenflixChoice("Details", { acts.open(item) }),
                ),
        )
    }

    private fun AutoYes.line() =
        ManageLine(
            key = "auto-$id",
            title = title,
            under = "$who · $what · Tower said yes ${autoYesDay(at).lowercaseDay()} ${autoYesTime(at)}",
            picture = null,
            square = true,
            where = null,
            why = "It has left the list since.",
            choices = listOf(BenflixChoice("OK", onClick = {})),
        )
}

/** "Today" becomes "today", "Dec 3" stays as it is */
private fun String.lowercaseDay(): String = if (this == "Today" || this == "Yesterday") lowercase() else this

@Composable
internal fun ManagePage(
    asks: ManageAsks,
    picks: ManagePicks,
    isTv: Boolean,
) {
    val waiting = asks.waiting
    var choosing by remember { mutableStateOf<String?>(null) }
    var sure by remember { mutableStateOf(false) }
    var opened by remember { mutableStateOf<ManageLine?>(null) }
    choosing?.let { ManageChoices(picks, it, onOpen = { next -> choosing = next }) }
    if (sure) {
        BenflixChoiceDialog(
            title = "Yes to all ${inWords(waiting.size)}?",
            subtitle = "Tower starts looking for them right away.",
            choices = listOf(BenflixChoice("Yes to all ${inWords(waiting.size)}", asks::yesToAll), BenflixChoice("Not now", onClick = {})),
            onDismissRequest = { sure = false },
        )
    }
    opened?.let { line ->
        BenflixChoiceDialog(title = line.title, subtitle = line.why, choices = line.choices, onDismissRequest = { opened = null })
    }

    // A card you answered goes away: the remote goes to the one that took its place, or up to the choices after the last
    var answeredAt by remember { mutableStateOf<Int?>(null) }
    var landAt by remember { mutableStateOf(0) }
    val landing = remember { FocusRequester() }
    val choices = remember { FocusRequester() }
    LaunchedEffect(waiting.map { it.key }) {
        val at = answeredAt ?: return@LaunchedEffect
        answeredAt = null
        if (!isTv) return@LaunchedEffect
        if (waiting.isEmpty()) {
            choices.focusSoon()
        } else {
            landAt = at.coerceAtMost(waiting.lastIndex)
            landing.focusSoon()
        }
    }
    var whole by rememberSaveable { mutableStateOf(listOf<String>()) }
    val list = rememberLazyListState()
    val cards = rememberLazyListState()
    val edge = if (isTv) BenflixSpace.tvEdge else BenflixSpace.phoneEdge

    BoxWithConstraints(Modifier.fillMaxSize()) {
        val cardWide = if (isTv) (maxWidth - edge * 2 - CARD_GAP * 2) / 3 else maxWidth - edge * 2
        LazyColumn(
            state = list,
            contentPadding = PaddingValues(top = 10.dp, bottom = 48.dp),
            modifier = Modifier.fillMaxSize(),
        ) {
            item(key = "head") {
                ManageHead(
                    words = waitingWords(waiting, picks.any),
                    all = waiting.size,
                    picks = picks.words,
                    isTv = isTv,
                    onAll = { sure = true },
                    onChoices = { choosing = CHOICES },
                    choices = choices,
                )
            }
            if (waiting.isNotEmpty() && isTv) {
                item(key = "waiting") {
                    LazyRow(
                        state = cards,
                        horizontalArrangement = Arrangement.spacedBy(CARD_GAP),
                        contentPadding = PaddingValues(horizontal = edge),
                        // (a card is seen whole when the remote is on its Yes or No)
                        modifier =
                            Modifier
                                .fillMaxWidth()
                                .scrollAsOneBlock()
                                .padding(top = 14.dp)
                                .focusRestorer(landing),
                    ) {
                        itemsIndexed(waiting, key = { _, w -> w.key }) { i, ask ->
                            WaitingCard(
                                ask = ask,
                                isTv = true,
                                onAnswer = { answeredAt = i },
                                yes = if (i == landAt.coerceAtMost(waiting.lastIndex)) Modifier.focusRequester(landing) else Modifier,
                                modifier = Modifier.width(cardWide),
                            )
                        }
                    }
                }
            } else {
                items(waiting, key = { it.key }) { ask ->
                    WaitingCard(
                        ask = ask,
                        isTv = false,
                        onAnswer = {},
                        yes = Modifier,
                        modifier = Modifier.padding(horizontal = edge, vertical = 7.dp).fillMaxWidth(),
                    )
                }
            }
            asks.groups.filter { it.lines.isNotEmpty() }.forEach { group ->
                val name = group.lane.name
                val shown = if (name in whole) group.lines else group.lines.take(FIRST_LINES)
                item(key = "group-$name") { GroupName(group, edge) }
                items(shown, key = { it.key }) { line ->
                    LaunchedEffect(line.key) { line.onShown?.invoke() }
                    ManageRow(line, group.lane, isTv, Modifier.padding(horizontal = edge - ROW_EDGE)) { opened = line }
                }
                if (group.lines.size > shown.size) {
                    item(key = "all-$name") {
                        ManageButton(
                            words = "Show all ${group.lines.size}",
                            onClick = { whole = whole + name },
                            modifier = Modifier.padding(horizontal = edge, vertical = 8.dp),
                        )
                    }
                }
            }
        }
    }
}

/** "Three people are waiting for you" */
private fun waitingWords(
    waiting: List<WaitingAsk>,
    chosen: Boolean,
): String {
    val people = waiting.map { it.who }.distinct()
    return when {
        people.size > 1 -> "${inWords(people.size).replaceFirstChar { it.uppercase() }} people are waiting for you"
        people.size == 1 -> "${people.first()} is waiting for you"
        chosen -> "Nobody here is waiting for you"
        else -> "Nobody is waiting for you"
    }
}

@Composable
private fun ManageHead(
    words: String,
    all: Int,
    picks: String,
    isTv: Boolean,
    onAll: () -> Unit,
    onChoices: () -> Unit,
    choices: FocusRequester,
) {
    val said: @Composable (Modifier) -> Unit = { modifier ->
        Text(
            text = words,
            color = BenflixColors.Text,
            fontSize = BenflixType.titleLong,
            lineHeight = BenflixType.titleLong * 1.2f,
            fontWeight = FontWeight.Light,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
            modifier = modifier,
        )
    }
    val buttons: @Composable () -> Unit = {
        if (all > 1) ManageButton("Yes to all ${inWords(all)}", onAll)
        ManageButton(picks, onChoices, Modifier.focusRequester(choices))
    }
    if (isTv) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            modifier = Modifier.fillMaxWidth().padding(horizontal = BenflixSpace.tvEdge),
        ) {
            said(Modifier.weight(1f))
            buttons()
        }
    } else {
        Column(Modifier.fillMaxWidth().padding(horizontal = BenflixSpace.phoneEdge, vertical = 6.dp)) {
            said(Modifier)
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.padding(top = 12.dp, bottom = 6.dp)) { buttons() }
        }
    }
}

@Composable
private fun ManageButton(
    words: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    /** The one most people press, on a phone */
    main: Boolean = false,
    fill: Boolean = false,
) {
    LineSurface(
        background = if (main) BenflixColors.FocusFill else BenflixColors.Text.copy(alpha = .1f),
        words = if (main) BenflixColors.OnFocusFill else BenflixColors.Text,
        onClick = onClick,
        onLongClick = null,
        modifier = modifier.height(BUTTON_TALL),
    ) {
        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier.fillMaxHeight().then(if (fill) Modifier.fillMaxWidth() else Modifier.padding(horizontal = 16.dp)),
        ) {
            Text(words, fontSize = BenflixType.body, fontWeight = FontWeight.Medium, maxLines = 1, softWrap = false)
        }
    }
}

/** Who is waiting and what for, with Yes and No on the card */
@Composable
private fun WaitingCard(
    ask: WaitingAsk,
    isTv: Boolean,
    onAnswer: () -> Unit,
    yes: Modifier,
    modifier: Modifier,
) {
    Column(modifier.clip(BenflixShapes.Panel).background(BenflixColors.Raised)) {
        Box(Modifier.fillMaxWidth().height(if (isTv) CARD_PICTURE else PHONE_PICTURE).background(BenflixColors.Panel)) {
            AsyncImage(
                model = ask.wide ?: ask.cover,
                contentDescription = null,
                contentScale = if (ask.wide != null) ContentScale.Crop else ContentScale.Fit,
                modifier = Modifier.fillMaxSize(),
            )
        }
        Column(Modifier.padding(start = CARD_EDGE, end = CARD_EDGE, bottom = CARD_EDGE)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                // (the face stands half over the picture)
                Box(
                    Modifier
                        .height(FACE / 2 + 6.dp)
                        .width(FACE + 6.dp),
                ) {
                    WhoAskedFace(
                        ask.who,
                        FACE,
                        Modifier
                            .align(Alignment.BottomStart)
                            .wrapContentSize(Alignment.BottomStart, unbounded = true)
                            .background(BenflixColors.Raised, CircleShape)
                            .padding(3.dp),
                    )
                }
                Text(
                    text = ask.asked,
                    color = BenflixColors.Soft,
                    fontSize = BenflixType.small,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            Text(
                text = ask.title,
                color = BenflixColors.Text,
                fontSize = BenflixType.rowName,
                fontWeight = BenflixWeight.Press,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.padding(top = 4.dp),
            )
            Text(
                text = ask.facts,
                color = BenflixColors.Muted,
                fontSize = BenflixType.small,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth().padding(top = 10.dp)) {
                ManageButton("Yes", {
                    onAnswer()
                    ask.onYes()
                }, yes.weight(1f), main = !isTv, fill = true)
                ManageButton("No", {
                    onAnswer()
                    ask.onNo()
                }, Modifier.weight(1f), fill = true)
                ask.onDetails?.let { ManageButton("Details", it, Modifier.weight(1.2f), fill = true) }
            }
        }
    }
}

@Composable
private fun GroupName(
    group: ManageGroup,
    edge: Dp,
) {
    Row(
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        modifier = Modifier.padding(start = edge, end = edge, top = 22.dp, bottom = 6.dp),
    ) {
        Text(
            text = group.lane.title,
            fontSize = BenflixType.rowName,
            fontWeight = FontWeight.Medium,
            maxLines = 1,
            modifier = Modifier.alignByBaseline(),
        )
        Text(
            text = group.lane.sub,
            color = BenflixColors.Muted,
            fontSize = BenflixType.small,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.alignByBaseline(),
        )
    }
}

@Composable
private fun ManageRow(
    line: ManageLine,
    lane: ManageLane,
    isTv: Boolean,
    modifier: Modifier,
    onClick: () -> Unit,
) {
    LineSurface(
        background = Color.Transparent,
        words = BenflixColors.Text,
        onClick = onClick,
        onLongClick = null,
        modifier = modifier.fillMaxWidth(),
    ) {
        val own = LocalContentColor.current
        val lit = own == BenflixColors.OnFocusFill
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(14.dp),
            modifier = Modifier.fillMaxWidth().padding(horizontal = ROW_EDGE, vertical = 7.dp),
        ) {
            Box(Modifier.width(ROW_PICTURE), contentAlignment = Alignment.Center) {
                AsyncImage(
                    model = line.picture,
                    contentDescription = null,
                    contentScale = ContentScale.Crop,
                    modifier =
                        Modifier
                            .size(if (line.square) ROW_PICTURE_TALL else ROW_PICTURE, ROW_PICTURE_TALL)
                            .clip(BenflixShapes.Small)
                            .background(BenflixColors.Raised),
                )
            }
            Column(Modifier.weight(1f)) {
                Text(
                    text = line.title,
                    color = if (lane == ManageLane.STUCK && !lit) CALM_RED_ORANGE else own,
                    fontSize = BenflixType.lead,
                    fontWeight = FontWeight.Medium,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    text = line.under,
                    color = own.copy(alpha = .7f),
                    fontSize = BenflixType.small,
                    maxLines = if (isTv) 1 else 2,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            if (isTv) {
                when {
                    line.where != null -> {
                        AskTrack(line.where, Modifier.width(TRACK_WIDE), onWhite = lit)
                    }

                    lane == ManageLane.STUCK -> {
                        Text(line.choices.first().label, color = own.copy(alpha = .8f), fontSize = BenflixType.small, maxLines = 1)
                    }
                }
            }
        }
    }
}

/** The panel behind the Choices button: whose asks, what kind, who gets a yes by itself, and the titles that were hidden */
@Composable
private fun ManageChoices(
    picks: ManagePicks,
    open: String,
    /** The panel to show instead, or null = none */
    onOpen: (String?) -> Unit,
) {
    when (open) {
        WHO -> {
            BenflixChoiceDialog(
                title = "Whose asks?",
                choices =
                    listOf(BenflixChoice("Everyone", { picks.onWho(null) }, selected = picks.who == null)) +
                        picks.people.map { BenflixChoice(it, { picks.onWho(it) }, selected = picks.who == it) },
                onDismissRequest = { onOpen(null) },
            )
        }

        KIND -> {
            BenflixChoiceDialog(
                title = "What kind?",
                choices =
                    listOf(BenflixChoice("All kinds", { picks.onKind(null) }, selected = picks.kind == null)) +
                        picks.kinds.map { BenflixChoice(it, { picks.onKind(it) }, selected = picks.kind == it) },
                onDismissRequest = { onOpen(null) },
            )
        }

        else -> {
            BenflixChoiceDialog(
                title = "Choices",
                choices =
                    listOf(
                        BenflixChoice("Whose asks", { onOpen(WHO) }, value = picks.who ?: "Everyone"),
                        BenflixChoice("What kind", { onOpen(KIND) }, value = picks.kind ?: "All kinds"),
                        BenflixChoice("Who gets a yes by itself", picks.onAutoYes),
                        BenflixChoice("Hidden titles", picks.onHidden, note = "What you hid, for you or for everyone"),
                    ),
                onDismissRequest = { onOpen(null) },
            )
        }
    }
}

private const val CHOICES = "choices"
private const val WHO = "who"
private const val KIND = "kind"

/** How many lines of a group show before "Show all" */
private const val FIRST_LINES = 5

private val CARD_GAP = 14.dp
private val CARD_PICTURE = 118.dp
private val PHONE_PICTURE = 170.dp
private val CARD_EDGE = 14.dp
private val FACE = 46.dp
private val BUTTON_TALL = 38.dp
private val ROW_EDGE = 10.dp
private val ROW_PICTURE = 80.dp
private val ROW_PICTURE_TALL = 45.dp
private val TRACK_WIDE = 220.dp
