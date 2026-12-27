package com.github.damontecres.wholphin.ui.discover

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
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
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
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
import com.github.damontecres.wholphin.data.model.SeerrAvailability
import com.github.damontecres.wholphin.services.BenflixCantFind
import com.github.damontecres.wholphin.services.CantFindEntry
import com.github.damontecres.wholphin.ui.main.BROWSE_COVER_SIZE
import com.github.damontecres.wholphin.ui.main.BROWSE_SIZE
import com.github.damontecres.wholphin.ui.main.DIM
import com.github.damontecres.wholphin.ui.main.HOME_COVER_SIZE
import com.github.damontecres.wholphin.ui.main.HOME_SIZE
import com.github.damontecres.wholphin.ui.main.LightPicture
import com.github.damontecres.wholphin.ui.main.WIDE_COVER
import com.github.damontecres.wholphin.ui.main.homeGrow
import com.github.damontecres.wholphin.ui.main.homeTopTall
import com.github.damontecres.wholphin.ui.main.homeWordsWide
import com.github.damontecres.wholphin.ui.theme.BenflixColors
import com.github.damontecres.wholphin.ui.theme.BenflixShapes
import com.github.damontecres.wholphin.ui.theme.BenflixSpace
import com.github.damontecres.wholphin.ui.theme.BenflixType
import com.github.damontecres.wholphin.ui.theme.BenflixWeight
import com.github.damontecres.wholphin.ui.theme.Glowfin
import com.github.damontecres.wholphin.ui.theme.HomeLight
import com.github.damontecres.wholphin.ui.theme.glowFocus
import com.github.damontecres.wholphin.ui.util.OwnPart
import com.github.damontecres.wholphin.ui.util.Surface
import com.github.damontecres.wholphin.ui.util.items
import com.github.damontecres.wholphin.ui.util.scrollAsOneBlock

/*
 * Light Trails part 5, Requests (Ben 2026-12-26; he likes "the request lines"): every ask is one line of light with the
 * five places it passes. The same line is under your asks at the top of every Requests tab, beside every row of Your
 * asks and Manage, and on the page of a title you asked for.
 */

/** The five places an ask passes on its way to Glowfin */
internal val ASK_PLACES = listOf("Asked", "Said yes", "Found", "Coming", "Ready")

private const val ASKED = 0
private const val SAID_YES = 1
private const val FOUND = 2
private const val COMING = 3
internal const val ASK_COMING = COMING
private const val READY = 4

internal enum class AskMood {
    FINE,

    /** Waiting for Ben's yes */
    WAITING,

    /** Turned down, or no copy to be found */
    STUCK,
    ;

    /** The colour of its words; null = the usual one */
    val color: Color?
        get() =
            when (this) {
                FINE -> null
                WAITING -> CALM_YELLOW
                STUCK -> CALM_RED_ORANGE
            }
}

/** Where an ask is now: one of the [ASK_PLACES], and what to say about it */
internal data class AskWhere(
    val place: Int,
    val words: String,
    val mood: AskMood = AskMood.FINE,
) {
    /** On Glowfin now */
    val here: Boolean get() = place == READY

    /** A copy was found, or some of it is here */
    val started: Boolean get() = place == FOUND || place == COMING

    /** It got a no */
    val isNo: Boolean get() = place == ASKED && mood == AskMood.STUCK
}

/** Where a movie or show ask is. [toBen] = Ben is the one looking, so "Waiting for you" instead of "Waiting for Ben". */
internal fun RequestEntry.askWhere(
    cantFind: CantFindEntry?,
    toBen: Boolean,
): AskWhere {
    val percent = downloadPercent?.takeIf { it in 1..99 }
    val days = manageStuckDays() ?: 0L
    return when {
        available -> AskWhere(READY, "Here now")
        status == RequestStatus.DECLINED -> AskWhere(ASKED, if (toBen) "You said no" else "Ben said no", AskMood.STUCK)
        cantFind != null -> AskWhere(SAID_YES, "No good copy yet", AskMood.STUCK)
        status == RequestStatus.PENDING -> AskWhere(ASKED, if (toBen) "Waiting for you" else "Waiting for Ben", AskMood.WAITING)
        status == RequestStatus.FAILURE -> AskWhere(SAID_YES, "Stuck", AskMood.STUCK)
        downloading && percent != null -> AskWhere(COMING, "$percent% here")
        downloading -> AskWhere(FOUND, "Found a copy")
        request.media?.status == SeerrAvailability.PARTIALLY_AVAILABLE.status -> AskWhere(COMING, "Some of it is here")
        manageNotOut() != null -> AskWhere(SAID_YES, manageNotOut().orEmpty())
        days >= MANAGE_STUCK_DAYS -> AskWhere(SAID_YES, "Looking for $days days", AskMood.STUCK)
        else -> AskWhere(SAID_YES, "Looking for a good copy")
    }
}

/** The same for a song, album, book or manga */
internal fun AskLine.askWhere(): AskWhere =
    when (pill.state) {
        AskState.READY -> AskWhere(READY, pill.words)
        AskState.GETTING -> AskWhere(if ('%' in pill.words) COMING else FOUND, pill.words)
        AskState.LOOKING -> AskWhere(SAID_YES, pill.words)
        AskState.CANT -> AskWhere(SAID_YES, pill.words, AskMood.STUCK)
        AskState.ASKED -> AskWhere(ASKED, pill.words, if (onYes != null || "waiting" in pill.words) AskMood.WAITING else AskMood.FINE)
    }

/**
 * The line itself: lit from violet to aqua up to where the ask is, a white mark there and small dots for the places still
 * to come. Amber while it waits for a yes, red-orange when it is stuck.
 */
@Composable
internal fun AskTrack(
    where: AskWhere,
    modifier: Modifier = Modifier,
    /** The row it is on is lit white */
    onWhite: Boolean = false,
) {
    val violet = Glowfin.Violet
    val aqua = Glowfin.Aqua
    val ink = Glowfin.Ink
    Spacer(
        modifier.height(TRACK_TALL).drawBehind {
            val halo = TRACK_EDGE.toPx()
            val y = size.height / 2
            val last = ASK_PLACES.lastIndex

            fun x(place: Int) = halo + (size.width - halo * 2) * place / last
            val rest = if (onWhite) ink.copy(alpha = .28f) else BenflixColors.Text.copy(alpha = .2f)
            val mood = where.mood.color
            drawLine(rest, Offset(x(where.place), y), Offset(x(last), y), 2.dp.toPx())
            if (where.place > 0) {
                val lit =
                    if (mood == null) {
                        Brush.horizontalGradient(listOf(violet, aqua), startX = x(0), endX = x(last))
                    } else {
                        Brush.horizontalGradient(listOf(rest, mood), startX = x(0), endX = x(where.place))
                    }
                drawLine(lit, Offset(x(0), y), Offset(x(where.place), y), 2.5.dp.toPx())
            }
            for (place in 0..last) {
                val at = Offset(x(place), y)
                val color = mood ?: lerp(violet, aqua, place / last.toFloat())
                when {
                    place < where.place -> {
                        drawCircle(if (mood == null) color else rest, 3.dp.toPx(), at)
                    }

                    place > where.place -> {
                        drawCircle(rest, 3.dp.toPx(), at)
                    }

                    else -> {
                        drawCircle(color.copy(alpha = .4f), halo, at)
                        drawCircle(mood ?: if (onWhite) ink else Color.White, 4.5.dp.toPx(), at)
                    }
                }
            }
        },
    )
}

/** Where an ask is, in words and as its line */
@Composable
internal fun AskNow(
    where: AskWhere,
    modifier: Modifier = Modifier,
) {
    Column(modifier) {
        Text(
            text = where.words,
            color = where.mood.color ?: Glowfin.Aqua,
            fontSize = BenflixType.body,
            fontWeight = FontWeight.Medium,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
        AskTrack(where, Modifier.padding(top = 4.dp).width(TOP_TRACK))
    }
}

/** The line on the page of a title that has been asked for, with the name of every place over it */
@Composable
internal fun AskPlaces(
    where: AskWhere,
    modifier: Modifier = Modifier,
) {
    Column(verticalArrangement = Arrangement.spacedBy(5.dp), modifier = modifier.widthIn(max = PLACES_WIDE).fillMaxWidth()) {
        Text(
            text = where.words,
            color = where.mood.color ?: Glowfin.Aqua,
            fontSize = BenflixType.body,
            fontWeight = FontWeight.Medium,
        )
        BoxWithConstraints(Modifier.fillMaxWidth()) {
            // (each name stands over the middle of its own place)
            val each = maxWidth / ASK_PLACES.size
            Column {
                Row(Modifier.fillMaxWidth()) {
                    ASK_PLACES.forEachIndexed { i, name ->
                        Text(
                            text = name,
                            color = if (i <= where.place) BenflixColors.Text else BenflixColors.Muted,
                            fontSize = BenflixType.tag,
                            textAlign = TextAlign.Center,
                            maxLines = 1,
                            softWrap = false,
                            modifier = Modifier.width(each),
                        )
                    }
                }
                AskTrack(where, Modifier.padding(top = 3.dp, start = each / 2 - TRACK_EDGE, end = each / 2 - TRACK_EDGE).fillMaxWidth())
            }
        }
    }
}

/** One of your own asks, as a card in the Your asks row */
internal class AskCard(
    val key: String,
    val title: String,
    val facts: String,
    val where: AskWhere,
    /** Its wide picture, or null: the [cover] then stands whole at the card's left */
    val wide: String?,
    val cover: String?,
    val story: String?,
    val onOpen: () -> Unit,
    /** A square cover (music) */
    val square: Boolean = false,
    val item: DiscoverItem? = null,
)

/** Your own asks for one tab ([kind] = "Movies", "Shows" or "Anime"), newest first; what arrived stays for a week */
@Composable
internal fun rememberAskCards(
    viewModel: BenflixRequestsViewModel,
    kind: String,
): List<AskCard> {
    val all by viewModel.requests.collectAsState()
    val cantFind by viewModel.cantFind.collectAsState()
    val myId by viewModel.mySeerrId.collectAsState(initial = null)
    LaunchedEffect(Unit) { if (viewModel.requests.value == null) viewModel.loadRequests(mineOnly = !viewModel.isAdmin) }
    return remember(all, cantFind, myId, kind) {
        all
            .orEmpty()
            .filter { it.manageKind() == kind && it.askedByMe(viewModel.isAdmin, myId) && it.stillNews() }
            .sortedByDescending { it.request.createdAt.orEmpty() }
            .take(ROW_MOST)
            .mapNotNull { entry ->
                val item = entry.item ?: return@mapNotNull null
                AskCard(
                    key = "ask-${entry.request.id ?: item.id}",
                    title = item.title.orEmpty(),
                    facts = listOfNotNull(entry.manageKindOne(), item.releaseDate?.year?.toString()).joinToString(" · "),
                    where =
                        entry.askWhere(
                            cantFind = if (entry.available) null else entry.cantFindKey()?.let { cantFind[it] },
                            toBen = viewModel.isAdmin,
                        ),
                    wide = item.backDropUrl,
                    cover = item.posterUrl,
                    story = item.overview,
                    onOpen = { viewModel.navigationManager.navigateTo(item.destination) },
                    item = item,
                )
            }
    }
}

/** Ben's list holds everyone's asks; everyone else only ever gets their own */
internal fun RequestEntry.askedByMe(
    admin: Boolean,
    myId: Int?,
): Boolean = !admin || (myId != null && request.requestedBy?.id == myId)

/** Something that arrived, or got a no, stops being news after a week */
internal fun RequestEntry.stillNews(): Boolean =
    (!available && status != RequestStatus.DECLINED) ||
        (BenflixCantFind.daysSince(request.updatedAt ?: request.createdAt) ?: Long.MAX_VALUE) <= NEWS_DAYS

/** "Movie", "Show" or "Anime" */
internal fun RequestEntry.manageKindOne(): String = manageKind().let { if (it == "Anime") it else it.dropLast(1) }

/** Your song, book or manga asks as cards. Asks from a list that doesn't say when keep only the ones still coming. */
internal fun List<AskLine>.askCards(): List<AskCard> =
    filter { it.pill.state != AskState.READY }
        .take(ROW_MOST)
        .map { line ->
            AskCard(
                key = "ask-${line.key}",
                title = line.title,
                facts = line.sub,
                where = line.askWhere(),
                wide = null,
                cover = line.cover,
                story = line.why.ifBlank { null },
                onOpen = { line.onOpen?.invoke() },
                square = line.square,
            )
        }

/** The Your asks row: wide cards with the name inside and the line under each one */
@Composable
internal fun AskCardsRow(
    cards: List<AskCard>,
    isTv: Boolean,
    onFocus: (AskCard) -> Unit,
    modifier: Modifier = Modifier,
    name: String = YOUR_ASKS,
) {
    Column(modifier.fillMaxWidth().scrollAsOneBlock()) {
        RequestRowName(name, isTv)
        LazyRow(
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            contentPadding = PaddingValues(horizontal = BenflixSpace.tvEdge),
        ) {
            items(cards, key = { it.key }) { card -> AskWideCard(card, if (isTv) WIDE_COVER else PHONE_CARD, onFocus) }
        }
    }
}

/** A row's name on the Requests tabs, the same as on Home */
@Composable
internal fun RequestRowName(
    name: String,
    isTv: Boolean,
    modifier: Modifier = Modifier,
) {
    Text(
        text = name,
        color = BenflixColors.Text,
        fontSize = if (isTv) BenflixType.rowName else BenflixType.lead,
        fontWeight = FontWeight.Medium,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
        modifier = modifier.padding(start = BenflixSpace.tvEdge, end = BenflixSpace.tvEdge, bottom = 8.dp),
    )
}

@Composable
private fun AskWideCard(
    card: AskCard,
    width: Dp,
    onFocus: (AskCard) -> Unit,
) {
    val height = width * 9f / 16f
    val shape = BenflixShapes.Card
    // (the name goes beside a cover, and at the bottom of a wide picture)
    val beside = if (card.wide != null) 0.dp else height * if (card.square) 1f else COVER_SHAPE
    Column(Modifier.width(width)) {
        Surface(
            onClick = card.onOpen,
            shape = ClickableSurfaceDefaults.shape(shape),
            colors =
                ClickableSurfaceDefaults.colors(
                    containerColor = BenflixColors.Raised,
                    focusedContainerColor = BenflixColors.Raised,
                    pressedContainerColor = BenflixColors.Raised,
                ),
            scale = ClickableSurfaceDefaults.scale(focusedScale = 1f),
            modifier =
                Modifier
                    .glowFocus(shape, cover = true)
                    .size(width, height)
                    .onFocusChanged { if (it.isFocused) onFocus(card) },
        ) {
            Box(Modifier.fillMaxSize()) {
                AsyncImage(
                    model = card.wide ?: card.cover,
                    contentDescription = null,
                    contentScale = ContentScale.Crop,
                    modifier = if (card.wide != null) Modifier.fillMaxSize() else Modifier.fillMaxHeight().width(beside),
                )
                Column(
                    modifier =
                        Modifier
                            .align(Alignment.BottomStart)
                            .padding(start = beside)
                            .fillMaxWidth()
                            .then(if (card.wide != null) Modifier.wordShade() else Modifier)
                            .padding(start = 10.dp, end = 10.dp, top = 26.dp, bottom = 9.dp),
                ) {
                    Text(
                        text = card.title,
                        color = BenflixColors.Text,
                        fontSize = BenflixType.small,
                        fontWeight = BenflixWeight.Press,
                        maxLines = if (card.wide != null) 1 else 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Text(
                        text = card.where.words,
                        color = card.where.mood.color ?: BenflixColors.Soft,
                        fontSize = BenflixType.tag,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
        }
        AskTrack(card.where, Modifier.padding(top = 9.dp).fillMaxWidth())
    }
}

/** The painted shade the words on a wide card stand on, the same as on a Keep watching card */
private fun Modifier.wordShade(): Modifier =
    drawWithCache {
        val shade =
            Brush.verticalGradient(
                0f to Color.Transparent,
                .45f to Color.Black.copy(alpha = .6f),
                1f to Color.Black.copy(alpha = .86f),
            )
        onDrawBehind { drawRect(shade) }
    }

/** The picture of what the top describes: a wide one, or a cover that stands there in its own shape */
internal data class RequestPicture(
    val url: String?,
    val cover: Boolean = false,
)

/**
 * The top half of a Requests tab on a TV [page] wide, the same as Home's: the words at the left, the picture on the lines
 * at the right. It never scrolls away. [picture] and [words] are read in parts of their own, so moving along a row draws
 * nothing else again.
 */
@Composable
internal fun RequestTop(
    page: Dp,
    top: Dp,
    picture: () -> RequestPicture?,
    words: @Composable (Modifier) -> Unit,
) {
    // On Browse the kinds and words stand here until the remote goes into the covers
    val browse = LocalBrowseHead.current != null
    if (browseHeadShows()) {
        Spacer(Modifier.fillMaxWidth().height(top + BROWSE_TOP))
        return
    }
    Box(Modifier.fillMaxWidth().height(if (browse) top + BROWSE_TOP else homeTopTall(page))) {
        val grow = homeGrow(page)
        OwnPart {
            val now = picture()
            LightPicture(
                title = now?.let { it.url ?: NO_PICTURE },
                url = { now?.url },
                place =
                    when {
                        browse -> if (now?.cover == true) BROWSE_COVER_SIZE else BROWSE_SIZE
                        now?.cover == true -> HOME_COVER_SIZE
                        else -> HOME_SIZE
                    },
                grow = grow,
            )
        }
        OwnPart { words(Modifier.padding(start = BenflixSpace.tvEdge, top = top).width(homeWordsWide(page))) }
    }
}

/**
 * Where a tab's rows are. Your asks arrive a moment after the other rows and go above them, and a list keeps showing the
 * row it was on: so it goes back up to show them, unless you are already in the rows.
 */
@Composable
internal fun rememberRowsUnderAsks(
    hasAsks: Boolean,
    lit: LitRow,
): LazyListState {
    val rows = rememberLazyListState()
    var had by remember { mutableStateOf(hasAsks) }
    LaunchedEffect(hasAsks) {
        if (hasAsks && !had && !lit.isIn && rows.firstVisibleItemIndex <= 1) rows.scrollToItem(0)
        had = hasAsks
    }
    return rows
}

/** Which row of a tab the remote is on */
internal class LitRow {
    private val key = mutableStateOf<String?>(null)

    val isIn: Boolean get() = key.value != null

    fun dims(row: String): Boolean = key.value != null && key.value != row

    fun land(row: String) {
        key.value = row
    }

    fun leave() {
        key.value = null
    }
}

/** One row of a Requests tab: the others go a little darker while the remote is on one, like on Home */
@Composable
internal fun DimmedRow(
    key: String,
    lit: LitRow,
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit,
) {
    Box(
        modifier
            .onFocusChanged { if (it.hasFocus) lit.land(key) }
            .drawWithContent {
                drawContent()
                if (lit.dims(key)) drawRect(HomeLight.over(BenflixColors.Tray).copy(alpha = DIM))
            },
    ) { content() }
}

internal const val YOUR_ASKS = "Your asks"
private const val NO_PICTURE = "none"
private const val COVER_SHAPE = 2f / 3f
private const val ROW_MOST = 20
private const val NEWS_DAYS = 7L

private val TRACK_TALL = 16.dp
private val TOP_TRACK = 270.dp
private val PLACES_WIDE = 460.dp

/** From the end of the line to its first place, room for the glow */
private val TRACK_EDGE = 7.dp
private val PHONE_CARD = 200.dp
