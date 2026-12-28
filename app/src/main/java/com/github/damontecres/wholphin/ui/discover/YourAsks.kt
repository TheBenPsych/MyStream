package com.github.damontecres.wholphin.ui.discover

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.wrapContentWidth
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.focusRestorer
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.tv.material3.ClickableSurfaceDefaults
import androidx.tv.material3.Text
import coil3.compose.AsyncImage
import com.github.damontecres.wholphin.data.model.DiscoverItem
import com.github.damontecres.wholphin.data.model.RequestStatus
import com.github.damontecres.wholphin.services.CantFindEntry
import com.github.damontecres.wholphin.ui.components.BenflixChoice
import com.github.damontecres.wholphin.ui.components.BenflixChoiceDialog
import com.github.damontecres.wholphin.ui.detail.discover.AdultContentFlags
import com.github.damontecres.wholphin.ui.main.homeTopTall
import com.github.damontecres.wholphin.ui.theme.BenflixColors
import com.github.damontecres.wholphin.ui.theme.BenflixShapes
import com.github.damontecres.wholphin.ui.theme.BenflixSpace
import com.github.damontecres.wholphin.ui.theme.BenflixType
import com.github.damontecres.wholphin.ui.theme.BenflixWeight
import com.github.damontecres.wholphin.ui.theme.Glowfin
import com.github.damontecres.wholphin.ui.theme.coverBorder
import com.github.damontecres.wholphin.ui.theme.coverLift
import com.github.damontecres.wholphin.ui.theme.coverScale
import com.github.damontecres.wholphin.ui.util.CoverRowMotion
import com.github.damontecres.wholphin.ui.util.LazyColumn
import com.github.damontecres.wholphin.ui.util.Surface
import com.github.damontecres.wholphin.ui.util.itemsIndexed
import com.github.damontecres.wholphin.ui.util.rememberStoppedOn

/*
 * Requests > Your asks (Ben 2026-12-26, "Build For you and Browse" and what follows it). Everything you asked for, of
 * every kind, on one line of light: what is here now, then what is coming, what is being looked for and what waits for a
 * yes. The words at the top say how the one you are on is doing. Phones have the same line going down the page.
 */

/** One thing you asked for */
internal class MyAsk(
    val key: String,
    val group: AskGroup,
    /** Under its cover */
    val caption: String,
    val stuck: Boolean,
    val top: OnForYou,
    val cover: String?,
    val square: Boolean,
    /** Its page; null = there is none, so OK shows what the top says */
    val onOpen: (() -> Unit)?,
    val item: DiscoverItem? = null,
    /** The place in its own group: the smallest comes first */
    val order: Long = 0,
)

/** Everything you asked for, closest to ready first */
internal fun myAsks(
    entries: List<RequestEntry>,
    lines: List<AskLine>,
    /** "Couldn't find it" cards whose request has left Seerr's list */
    old: List<CantFindEntry>,
    cantFind: Map<String, CantFindEntry>,
    reasons: Map<String, String>,
    toBen: Boolean,
    onOpen: (DiscoverItem) -> Unit,
): List<MyAsk> {
    val titles =
        entries
            .sortedByDescending { it.request.updatedAt ?: it.request.createdAt.orEmpty() }
            .mapNotNull { it.myAsk(cantFind, reasons, toBen, onOpen) }
    val others = lines.map { it.myAsk(toBen) }
    val gone =
        old.map { card ->
            val item = card.discoverItem()
            MyAsk(
                key = "old-${card.key}",
                group = AskGroup.LOOKING,
                caption = "No copy yet",
                stuck = true,
                top =
                    OnForYou(
                        reason = "No good copy of ${item.title ?: "this one"} yet.",
                        title = item.title.orEmpty(),
                        facts = "You asked for it a while ago",
                        story = card.note?.let { "Ben couldn't find it: $it" },
                        picture = item.backDropUrl,
                        cover = item.posterUrl.takeIf { item.backDropUrl == null },
                    ),
                cover = item.posterUrl,
                square = false,
                onOpen = { onOpen(item) },
                item = item,
            )
        }
    return (titles + others + gone)
        .distinctBy { it.key }
        .groupBy { it.group }
        .toSortedMap()
        .flatMap { (group, asks) ->
            asks.sortedBy { it.order }.let { if (group == AskGroup.BEFORE || group == AskGroup.NO) it.take(MOST_OLD) else it }
        }
}

private fun RequestEntry.myAsk(
    cantFind: Map<String, CantFindEntry>,
    reasons: Map<String, String>,
    toBen: Boolean,
    onOpen: (DiscoverItem) -> Unit,
): MyAsk? {
    val title = item ?: return null
    val lost = if (available) null else cantFindKey()?.let { cantFind[it] }
    val where = askWhere(lost, toBen)
    val group = where.group(stillNews())
    val seasons = request.seasons.orEmpty().mapNotNull { it.seasonNumber }
    val asked = request.createdAt?.let(::dayAsked)?.let { "you asked $it" }
    val reason = request.id?.let { reasons[DeclineWhy.key(it)] }
    return MyAsk(
        key = "ask-${request.id ?: title.id}",
        group = group,
        caption = askCaption(where, group),
        stuck = where.mood == AskMood.STUCK,
        top =
            OnForYou(
                reason = askSentence(where, lost, toBen),
                title = title.title.orEmpty(),
                facts = listOfNotNull(manageKindOne(), seasonWords(seasons), asked).joinToString(" · "),
                story =
                    when {
                        status == RequestStatus.DECLINED -> reason?.let { "Why: $it" }
                        lost?.note != null -> "Ben looked for it: ${lost.note}"
                        else -> title.overview
                    },
                picture = title.backDropUrl,
                cover = title.posterUrl.takeIf { title.backDropUrl == null },
            ),
        cover = title.posterUrl,
        square = false,
        onOpen = { onOpen(title) },
        item = title,
        order = if (group == AskGroup.COMING) minutesLeft ?: (NO_CLOCK - (downloadPercent ?: 0)) else 0,
    )
}

private fun AskLine.myAsk(toBen: Boolean): MyAsk {
    val where = askWhere()
    val group = where.group(news = days == null || days <= NEWS_DAYS)
    return MyAsk(
        key = "ask-$key",
        group = group,
        caption = askCaption(group),
        stuck = where.mood == AskMood.STUCK,
        top =
            OnForYou(
                reason = askSentence(where, toBen),
                title = title,
                facts = sub.replaceFirstChar { it.uppercase() },
                story = why.ifBlank { null },
                picture = null,
                cover = cover,
            ),
        cover = cover,
        square = square,
        onOpen = onOpen,
        order = NO_CLOCK,
    )
}

/** "season 2", "seasons 1 and 2" or "5 seasons"; null for a movie */
private fun seasonWords(seasons: List<Int>): String? =
    when (seasons.size) {
        0 -> null
        1 -> "season ${seasons.first()}"
        2 -> "seasons ${seasons.min()} and ${seasons.max()}"
        else -> "${seasons.size} seasons"
    }

@Composable
internal fun YourAsksPage(
    asks: List<MyAsk>,
    isTv: Boolean,
    /** TV: how far down the header (and the words in it) reach */
    top: Dp,
) {
    // (a song has no page of its own)
    var telling by remember { mutableStateOf<MyAsk?>(null) }
    telling?.let {
        BenflixChoiceDialog(
            title = it.top.reason,
            subtitle = listOfNotNull(it.top.facts, it.top.story).joinToString(". "),
            choices = listOf(BenflixChoice("OK", onClick = {})),
            onDismissRequest = { telling = null },
        )
    }
    val open: (MyAsk) -> Unit = { ask -> ask.onOpen?.invoke() ?: run { telling = ask } }
    if (isTv) AsksOnTv(asks, top, open) else AsksOnPhone(asks, open)
}

// ---------------------------------------------------------------- TV: one row

@Composable
private fun AsksOnTv(
    asks: List<MyAsk>,
    top: Dp,
    onOpen: (MyAsk) -> Unit,
) {
    val focused = remember { mutableStateOf<OnForYou?>(null) }
    val first = remember { FocusRequester() }
    BoxWithConstraints(Modifier.fillMaxSize()) {
        val page = maxWidth
        // (the row takes what the top half leaves, so all of it is on screen on every TV)
        val tall = (maxHeight - homeTopTall(page) - AROUND_COVER).coerceIn(LEAST_COVER, MOST_COVER)
        Column(Modifier.fillMaxSize()) {
            ForYouTop(page, top, rememberStoppedOn(focused, REST_MS), asks.firstOrNull()?.top)
            CoverRowMotion(BenflixSpace.tvEdge) {
                LazyRow(
                    contentPadding = PaddingValues(horizontal = BenflixSpace.tvEdge),
                    modifier = Modifier.fillMaxWidth().focusRestorer(first),
                ) {
                    itemsIndexed(asks, key = { _, a -> a.key }) { i, ask ->
                        AskOnLine(
                            ask = ask,
                            starts = asks.getOrNull(i - 1)?.group != ask.group,
                            ends = asks.getOrNull(i + 1)?.group != ask.group,
                            isLast = i == asks.lastIndex,
                            tall = tall,
                            onClick = { onOpen(ask) },
                            onFocus = { focused.value = ask.top },
                            modifier = if (i == 0) Modifier.focusRequester(first) else Modifier,
                        )
                    }
                }
            }
        }
    }
}

/** One cover with its piece of the line over it; the first of a group has the group's name and dot */
@Composable
private fun AskOnLine(
    ask: MyAsk,
    starts: Boolean,
    ends: Boolean,
    isLast: Boolean,
    tall: Dp,
    onClick: () -> Unit,
    onFocus: () -> Unit,
    modifier: Modifier,
) {
    val wide = if (ask.square) tall else tall * POSTER_SHAPE
    val gap = if (ends) GROUP_GAP else COVER_GAP
    // (a group's name is never cut by the next one's)
    val least = if (starts && ends) NAME_ROOM else 0.dp
    Column(Modifier.width(if (isLast) maxOf(wide, least) else maxOf(wide + gap, least))) {
        Box(Modifier.height(NAME_TALL)) {
            if (starts) {
                Text(
                    text = ask.group.title,
                    color = if (ask.group.lit) BenflixColors.Text else BenflixColors.Soft,
                    fontSize = BenflixType.body,
                    fontWeight = FontWeight.Medium,
                    maxLines = 1,
                    softWrap = false,
                    modifier = Modifier.wrapContentWidth(Alignment.Start, unbounded = true),
                )
            }
        }
        Spacer(
            Modifier.fillMaxWidth().height(LINE_TALL).drawBehind {
                val y = size.height / 2
                val from = if (starts) DOT.toPx() * 2 + DOT_GAP.toPx() else 0f
                val to = size.width - if (ends && !isLast) DOT_GAP.toPx() else 0f
                drawLine(lineColor(ask.group), Offset(from, y), Offset(to, y), LINE_THICK.toPx())
                if (starts) drawCircle(dotColor(ask.group), DOT.toPx(), Offset(DOT.toPx(), y))
            },
        )
        AskCover(ask, wide, tall, onClick, modifier.padding(top = LINE_GAP), onFocus)
        Text(
            text = ask.caption,
            color = if (ask.stuck) CALM_RED_ORANGE else BenflixColors.Soft,
            fontSize = BenflixType.small,
            textAlign = TextAlign.Center,
            maxLines = 1,
            softWrap = false,
            modifier = Modifier.padding(top = CAPTION_GAP).width(wide).wrapContentWidth(unbounded = true),
        )
    }
}

@Composable
private fun AskCover(
    ask: MyAsk,
    wide: Dp,
    tall: Dp,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    onFocus: () -> Unit = {},
) {
    val adults by AdultContentFlags.flagged.collectAsState()
    var failed by remember(ask.cover) { mutableStateOf(false) }
    val shape = BenflixShapes.Card
    Surface(
        onClick = onClick,
        shape = ClickableSurfaceDefaults.shape(shape),
        colors =
            ClickableSurfaceDefaults.colors(
                containerColor = BenflixColors.Raised,
                focusedContainerColor = BenflixColors.Raised,
                pressedContainerColor = BenflixColors.Raised,
            ),
        border = coverBorder(shape),
        scale = coverScale(),
        modifier =
            modifier
                .coverLift(shape)
                .size(wide, tall)
                .onFocusChanged { if (it.isFocused) onFocus() },
    ) {
        Box(Modifier.fillMaxSize()) {
            if (ask.cover != null && !failed) {
                AsyncImage(
                    model = ask.cover,
                    contentDescription = ask.top.title,
                    contentScale = ContentScale.Crop,
                    onError = { failed = true },
                    modifier = Modifier.fillMaxSize(),
                )
            } else {
                Text(
                    text = ask.top.title,
                    color = BenflixColors.Text,
                    fontSize = BenflixType.small,
                    textAlign = TextAlign.Center,
                    maxLines = 4,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.align(Alignment.Center).padding(8.dp),
                )
            }
            RqCoverLabels(
                label = null,
                adult = ask.item?.requestKey()?.let { it in adults } == true,
                modifier = Modifier.align(Alignment.TopStart).padding(6.dp),
            )
        }
    }
}

// ---------------------------------------------------------------- phones: the line goes down the page

@Composable
private fun AsksOnPhone(
    asks: List<MyAsk>,
    onOpen: (MyAsk) -> Unit,
) {
    LazyColumn(
        contentPadding = PaddingValues(start = BenflixSpace.phoneEdge, end = BenflixSpace.phoneEdge, top = 14.dp, bottom = 48.dp),
        modifier = Modifier.fillMaxSize(),
    ) {
        itemsIndexed(asks, key = { _, a -> a.key }) { i, ask ->
            val starts = asks.getOrNull(i - 1)?.group != ask.group
            val isLast = i == asks.lastIndex
            Column(
                Modifier
                    .fillMaxWidth()
                    .drawBehind {
                        val x = DOT.toPx()
                        val dot = NAME_TALL.toPx() / 2
                        drawLine(
                            lineColor(ask.group),
                            Offset(x, if (starts) dot + x + DOT_GAP.toPx() else 0f),
                            Offset(x, size.height - if (isLast) PHONE_GAP.toPx() else 0f),
                            LINE_THICK.toPx(),
                        )
                        if (starts) drawCircle(dotColor(ask.group), x, Offset(x, dot))
                    }.padding(start = PHONE_LEAD, bottom = PHONE_GAP),
            ) {
                if (starts) {
                    Box(Modifier.height(NAME_TALL).padding(bottom = 2.dp), contentAlignment = Alignment.CenterStart) {
                        Text(ask.group.title, fontSize = BenflixType.rowName, fontWeight = FontWeight.Medium, maxLines = 1)
                    }
                    Spacer(Modifier.height(8.dp))
                }
                AskOnPhone(ask) { onOpen(ask) }
            }
        }
    }
}

@Composable
private fun AskOnPhone(
    ask: MyAsk,
    onClick: () -> Unit,
) {
    Surface(
        onClick = onClick,
        shape = ClickableSurfaceDefaults.shape(BenflixShapes.Card),
        colors =
            ClickableSurfaceDefaults.colors(
                containerColor = Color.Transparent,
                contentColor = BenflixColors.Text,
                focusedContainerColor = BenflixColors.Raised,
                focusedContentColor = BenflixColors.Text,
                pressedContainerColor = BenflixColors.Raised,
                pressedContentColor = BenflixColors.Text,
            ),
        scale = ClickableSurfaceDefaults.scale(focusedScale = 1f),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Row(horizontalArrangement = Arrangement.spacedBy(14.dp), verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.width(PHONE_COVER), contentAlignment = Alignment.Center) {
                AsyncImage(
                    model = ask.cover,
                    contentDescription = null,
                    contentScale = ContentScale.Crop,
                    modifier =
                        Modifier
                            .size(PHONE_COVER, if (ask.square) PHONE_COVER else PHONE_COVER / POSTER_SHAPE)
                            .clip(BenflixShapes.Small)
                            .background(BenflixColors.Raised),
                )
            }
            Column(verticalArrangement = Arrangement.spacedBy(3.dp), modifier = Modifier.weight(1f)) {
                Text(
                    text = ask.top.reason,
                    color = if (ask.stuck) CALM_RED_ORANGE else BenflixColors.Text,
                    fontSize = BenflixType.lead,
                    lineHeight = BenflixType.lead * 1.25f,
                    fontWeight = BenflixWeight.Press,
                    maxLines = 3,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    text = ask.top.facts,
                    color = BenflixColors.Muted,
                    fontSize = BenflixType.small,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
                // (a no and a copy that can't be found say why)
                if ((ask.stuck || ask.group == AskGroup.NO) && !ask.top.story.isNullOrBlank()) {
                    Text(
                        text = ask.top.story,
                        color = BenflixColors.Soft,
                        fontSize = BenflixType.small,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
        }
    }
}

private fun lineColor(group: AskGroup): Color = if (group.lit) Glowfin.Aqua else BenflixColors.Text.copy(alpha = .25f)

private fun dotColor(group: AskGroup): Color =
    when (group) {
        AskGroup.HERE -> BenflixColors.Text
        AskGroup.COMING -> Glowfin.Aqua
        AskGroup.WAITING -> CALM_YELLOW
        else -> BenflixColors.Muted
    }

private const val POSTER_SHAPE = 2f / 3f

/** How many old ones (arrived before, or a no) stay at the end of the line */
private const val MOST_OLD = 12
private const val NEWS_DAYS = 7

/** On its way without a time: after everything that has one */
private const val NO_CLOCK = 1_000_000L

private val COVER_GAP = 12.dp
private val GROUP_GAP = 26.dp
private val NAME_ROOM = 148.dp
private val NAME_TALL = 24.dp
private val LINE_TALL = 14.dp
private val LINE_THICK = 2.5.dp
private val LINE_GAP = 12.dp
private val CAPTION_GAP = 12.dp
private val DOT = 5.5.dp
private val DOT_GAP = 4.dp

/** The name, the line, the words under a cover and the space around them */
private val AROUND_COVER = 96.dp
private val LEAST_COVER = 104.dp
private val MOST_COVER = 156.dp
private val PHONE_LEAD = 26.dp
private val PHONE_GAP = 16.dp
private val PHONE_COVER = 58.dp
