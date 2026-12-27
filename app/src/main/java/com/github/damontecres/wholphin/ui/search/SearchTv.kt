package com.github.damontecres.wholphin.ui.search

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.focusGroup
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.tv.material3.Text
import coil3.compose.AsyncImage
import coil3.request.ImageRequest
import coil3.request.crossfade
import com.github.damontecres.wholphin.services.CantFindBlocked
import com.github.damontecres.wholphin.services.ImageUrlService
import com.github.damontecres.wholphin.services.KidsMode
import com.github.damontecres.wholphin.ui.LocalImageUrlService
import com.github.damontecres.wholphin.ui.door.coverLight
import com.github.damontecres.wholphin.ui.door.doorFacts
import com.github.damontecres.wholphin.ui.door.titleArtUrl
import com.github.damontecres.wholphin.ui.theme.BenflixColors
import com.github.damontecres.wholphin.ui.theme.BenflixShapes
import com.github.damontecres.wholphin.ui.theme.BenflixType
import com.github.damontecres.wholphin.ui.theme.Glowfin
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.collectLatest
import org.jellyfin.sdk.model.api.BaseItemKind

/** What the pages do when something is pressed; the same on a TV and on a phone */
internal class SearchPresses(
    val onOpen: (ResultLine, CoverSpot) -> Unit,
    /** Holding OK on a song; null for everything else */
    val onMore: (ResultLine) -> (() -> Unit)?,
    val isHidden: (ResultLine) -> Boolean,
    /** A finished name: takes it, looks for it at once, and goes to what it finds */
    val onPick: (String) -> Unit,
)

/**
 * Search on a TV (Ben 2026-12-26): what you type is the title of the page, the letters are always at the left, and
 * everything found is at the right. A letter changes the word at the top and the names under the letters; nothing else
 * on the page is drawn again until you pause.
 */
@Composable
internal fun SearchTv(
    query: State<String>,
    onType: (String) -> Unit,
    talk: State<(() -> Unit)?>,
    presses: SearchPresses,
    /** After a name was picked or said: the words whose first cover the remote goes to once they are found */
    landOn: String?,
    onLanded: () -> Unit,
    viewModel: SearchViewModel,
    modifier: Modifier = Modifier,
) {
    PhoneKeysHere(query, onType)
    val shown by viewModel.shown.collectAsState()
    val rows = coverRows(shown, viewModel, phone = false)
    val letters = remember { LetterKeysState() }
    val spots = remember { CoverSpots().apply { comeBack = viewModel.lastOpened } }
    val lit = remember(shown.typed) { mutableStateOf<ResultLine?>(null) }
    var inCovers by remember { mutableStateOf(false) }
    var all by rememberSaveable { mutableStateOf<String?>(null) }
    val allRow = all?.let { name -> rows.firstOrNull { it.key == name } }

    // Search opens on the letters; coming back from a title lands on its cover, or on the letters when it's gone
    LaunchedEffect(Unit) {
        viewModel.lastOpened = null
        delay(FIRST_FOCUS_MS)
        if (spots.comeBack != null) {
            delay(COME_BACK_GIVE_UP_MS)
            spots.comeBack = null
            if (inCovers) return@LaunchedEffect
        }
        if (all == null && !inCovers) letters.focusLast()
    }
    // New results (typed on a phone or a keyboard, say) while the remote is on a cover that is gone now
    LaunchedEffect(shown.typed) {
        val gone = spots.last != null && spots.comeBack == null && rows.none { row -> row.lines.any { it.key == spots.last?.key } }
        if (!gone) return@LaunchedEffect
        spots.forget()
        all = null
        if (inCovers) letters.focusLast()
    }
    LaunchedEffect(landOn, shown.typed, shown.looking) {
        if (landOn == null || shown.looking || shown.typed != landOn) return@LaunchedEffect
        val first = rows.firstOrNull()
        if (first != null) {
            repeat(LAND_TRIES) {
                delay(LAND_WAIT_MS)
                if (spots.focus(CoverSpot(first.key, first.lines.first().key))) {
                    onLanded()
                    return@LaunchedEffect
                }
            }
        }
        onLanded()
    }

    val toCovers: () -> Unit = {
        val first = rows.firstOrNull()
        val last = spots.last
        if ((last == null || !spots.focus(last)) && first != null) spots.focus(CoverSpot(first.key, first.lines.first().key))
    }
    val toLetters: () -> Unit = { letters.focusLast() }

    Box(
        modifier
            .fillMaxSize()
            // Coming in from the side menu goes to the key (or the wall of covers) you were on
            .focusProperties {
                onEnter = {
                    val back = spots.comeBack
                    if (back == null || !spots.focus(back)) {
                        if (allRow == null) letters.focusLast() else spots.last?.let { spots.focus(it) }
                    }
                }
            }.focusGroup(),
    ) {
        if (allRow != null) {
            BackHandler {
                all = null
                spots.comeBack = CoverSpot(allRow.key, SEE_ALL)
            }
            SeeAllPage(
                row = allRow,
                words = shown.fixed ?: shown.typed,
                isTv = true,
                top = WORD_TOP,
                spots = spots,
                onOpen = presses.onOpen,
                onMore = presses.onMore,
                isHidden = presses.isHidden,
            )
            return@Box
        }
        BackHandler(inCovers) { letters.focusLast() }
        if (shown.typed.isNotEmpty() && rows.isNotEmpty()) {
            LitTitle(lit, rows.first().lines.first(), presses.isHidden)
        } else {
            coverLight(null)
        }
        BigWord(query, shown, Modifier.padding(start = WORD_START, top = WORD_TOP, end = CLOCK_ROOM))
        LetterKeys(
            query = query,
            onType = onType,
            talk = talk.value,
            state = letters,
            onRight = toCovers,
            under = { viewModel.names.value.isNotEmpty() && query.value.isNotBlank() },
            modifier = Modifier.padding(start = LETTERS_START, top = LETTERS_TOP),
        )
        UnderLetters(
            query = query,
            talks = talk.value != null,
            onPick = { name ->
                // (the name's own line goes away with the new word, so the remote waits on the letters)
                letters.focusLast()
                presses.onPick(name)
            },
            onRight = toCovers,
            viewModel = viewModel,
            modifier = Modifier.padding(start = LETTERS_START, top = NAMES_TOP),
        )
        val start = shown.typed.isEmpty()
        Box(
            Modifier
                .fillMaxSize()
                .padding(start = COVERS_START, top = if (start) LETTERS_TOP else ROWS_TOP)
                .onFocusChanged { inCovers = it.hasFocus },
        ) {
            if (rows.isNotEmpty()) {
                // (new words are a new list, which starts at its first cover)
                key(shown.typed) {
                    CoverRows(
                        rows = rows,
                        tall = if (start) START_COVER else RESULT_COVER,
                        isTv = true,
                        spots = spots,
                        onOpen = presses.onOpen,
                        onMore = presses.onMore,
                        onSeeAll = { all = it.key },
                        isHidden = presses.isHidden,
                        onLit = { lit.value = it },
                        onLeave = toLetters,
                    )
                }
            } else if (!start && !shown.looking) {
                NothingFound(shown, Modifier.padding(start = ROW_LEAD))
            }
        }
        if (shown.askFailed) AskFailedLine(Modifier.align(Alignment.BottomEnd).padding(end = 24.dp, bottom = 12.dp))
    }
}

/** The rows for what is on the page now: what was found, or what shows before you type */
@Composable
internal fun coverRows(
    shown: SearchShown,
    viewModel: SearchViewModel,
    phone: Boolean,
): List<CoverRowData> {
    val lately by viewModel.lately.collectAsState()
    val popular by viewModel.popular.collectAsState()
    val newest by viewModel.newest.collectAsState()
    return remember(shown.typed, shown.rows, lately, popular, newest, phone) {
        if (shown.typed.isNotEmpty()) {
            shown.rows.map { CoverRowData(it.kind.name, it.title, it.lines) }
        } else {
            listOfNotNull(
                CoverRowData("lately", "Found lately", lately),
                CoverRowData("popular", "Popular on Glowfin", popular.map { ResultLine.Item(it) }),
                CoverRowData("newest", "New this week", newest.map { ResultLine.Item(it) }).takeIf { phone },
            ).filter { it.lines.isNotEmpty() }
        }
    }
}

/** A phone with Glowfin open can type here too (its own part, so a letter only draws this again) */
@Composable
private fun PhoneKeysHere(
    query: State<String>,
    onType: (String) -> Unit,
) = PhoneKeysForTv(query = query.value, onQueryChange = onType)

/** The typed word, as the title of the page. When it was spelled wrong the name it found stands beside it. */
@Composable
private fun BigWord(
    query: State<String>,
    shown: SearchShown,
    modifier: Modifier,
) {
    val typed = query.value
    // (a long one gets smaller, so all of it shows)
    val size =
        when {
            typed.length <= WORD_FITS -> BenflixType.title
            typed.length <= WORD_FITS_SMALLER -> BenflixType.titleLong
            else -> 20.sp
        }
    Row(verticalAlignment = Alignment.CenterVertically, modifier = modifier.height(WORD_TALL)) {
        if (typed.isEmpty()) {
            Text(
                "What are you looking for?",
                color = BenflixColors.Muted,
                fontSize = BenflixType.title,
                fontWeight = FontWeight.Light,
                maxLines = 1,
            )
        } else {
            Text(
                text = typed,
                color = BenflixColors.Text,
                fontSize = size,
                fontWeight = FontWeight.Light,
                maxLines = 1,
                softWrap = false,
                modifier = Modifier.weight(1f, fill = false),
            )
        }
        // The caret stays lit (no blinking, so nothing is drawn again and again on a slow TV)
        Box(Modifier.padding(start = 5.dp).size(width = 2.dp, height = WORD_TALL - 8.dp).background(Glowfin.Aqua))
        ShowingWords(shown, typed, Modifier.padding(start = 22.dp))
    }
}

/** "Showing harbor songs", for a name that was spelled wrong or an idea; "Looking" when an answer takes long */
@Composable
internal fun ShowingWords(
    shown: SearchShown,
    typed: String,
    modifier: Modifier = Modifier,
) {
    var slow by remember { mutableStateOf(false) }
    LaunchedEffect(shown.looking) {
        slow = false
        if (shown.looking) {
            delay(SLOW_MS)
            slow = true
        }
    }
    // (while you type on, what it said about the older letters goes away)
    val about = (shown.fixed ?: shown.plainWords)?.takeIf { shown.typed == typed.trim() && !shown.looking }
    if (about == null && !slow) return
    Row(horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = modifier) {
        Text(if (about != null) "Showing" else "Looking", color = BenflixColors.Muted, fontSize = BenflixType.body, maxLines = 1)
        if (about != null) Text(about, color = BenflixColors.Text, fontSize = BenflixType.body, maxLines = 1)
    }
}

@Composable
private fun UnderLetters(
    query: State<String>,
    talks: Boolean,
    onPick: (String) -> Unit,
    onRight: () -> Unit,
    viewModel: SearchViewModel,
    modifier: Modifier,
) {
    if (query.value.isBlank()) {
        val say =
            when {
                !talks -> null
                KidsMode.isActive -> "Press Talk and say a name."
                else -> "Press Talk and say a name, or an idea like “funny 90s movies”."
            }
        Text(
            text =
                listOfNotNull(
                    say,
                    if (say ==
                        null
                    ) {
                        "You can type on your phone."
                    } else {
                        "You can type on your phone too."
                    },
                ).joinToString(" "),
            color = BenflixColors.Muted,
            fontSize = BenflixType.small,
            lineHeight = 21.sp,
            modifier = modifier.width(LETTERS_WIDE).padding(horizontal = 8.dp, vertical = 4.dp),
        )
        return
    }
    val names by viewModel.names.collectAsState()
    FinishedNames(names = names, query = query, onPick = onPick, onRight = onRight, modifier = modifier)
}

/** The picture and cover of a title, for the top right and the color of the page */
private class LitArt(
    val wide: String?,
    val cover: String?,
    val game: SearchGame?,
)

/**
 * The cover the remote is on, or the best match while you are still on the letters. Its words change at once; its
 * picture and the page's color once you rest on it.
 */
@Composable
private fun BoxScope.LitTitle(
    lit: State<ResultLine?>,
    best: ResultLine,
    isHidden: (ResultLine) -> Boolean,
) {
    val now = lit.value ?: best
    val hidden = isHidden(now)
    val images = LocalImageUrlService.current
    val tallPx = with(LocalDensity.current) { PICTURE_TALL.roundToPx() }
    var art by remember { mutableStateOf<LitArt?>(null) }
    val latest = remember { mutableStateOf(now) }
    latest.value = now
    LaunchedEffect(tallPx) {
        snapshotFlow { latest.value }.collectLatest { line ->
            if (art != null) delay(REST_MS)
            art = if (isHidden(line)) LitArt(null, null, null) else artOf(images, line, tallPx)
        }
    }
    val a = art
    coverLight(
        url = a?.let { it.wide ?: it.cover },
        token = a?.game?.token,
        own =
            a
                ?.game
                ?.takeIf { it.coverUrl == null }
                ?.colors
                .orEmpty(),
    )
    Column(Modifier.padding(start = COVERS_START + ROW_LEAD, top = DETAILS_TOP).width(WORDS_WIDE)) {
        Text(
            text = now.name,
            color = BenflixColors.Text,
            fontSize = if (now.name.length > LONG_NAME) 20.sp else 26.sp,
            lineHeight = if (now.name.length > LONG_NAME) 24.sp else 32.sp,
            fontWeight = FontWeight.SemiBold,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
        )
        val facts = remember(now) { factsOf(now) }
        if (facts.isNotBlank()) {
            Text(
                text = facts,
                color = BenflixColors.Muted,
                fontSize = BenflixType.body,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.padding(top = 5.dp),
            )
        }
        val story = if (hidden) null else storyOf(now)
        if (!story.isNullOrBlank()) {
            Text(
                text = story,
                color = BenflixColors.Text.copy(alpha = .86f),
                fontSize = BenflixType.body,
                lineHeight = 21.sp,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.padding(top = 7.dp),
            )
        }
        Spacer(Modifier.height(8.dp))
        val cantFind by CantFindBlocked.keys.collectAsState()
        statusOf(now, cantFind, hidden)?.let { (words, color) ->
            Text(words, color = color, fontSize = BenflixType.body, fontWeight = FontWeight.Medium, maxLines = 1)
        }
    }
    if (a?.wide != null) {
        val context = LocalContext.current
        AsyncImage(
            model =
                remember(a.wide) {
                    ImageRequest
                        .Builder(context)
                        .data(a.wide)
                        .crossfade(PICTURE_FADE_MS)
                        .build()
                },
            contentDescription = null,
            contentScale = ContentScale.Crop,
            modifier =
                Modifier
                    .align(Alignment.TopEnd)
                    .padding(top = DETAILS_TOP)
                    .size(PICTURE_WIDE, PICTURE_TALL)
                    .clip(PICTURE_SHAPE),
        )
    }
}

private suspend fun artOf(
    images: ImageUrlService,
    line: ResultLine,
    tallPx: Int,
): LitArt {
    val wide =
        when (line) {
            is ResultLine.Item -> if (line.item.type in WITH_WIDE_ART) titleArtUrl(images, line.item, tallPx) else null
            is ResultLine.Ask -> (line.entry as? AskEntry.Title)?.item?.backDropUrl
            else -> null
        }
    return LitArt(wide, coverOf(images, line, tallPx), (line as? ResultLine.Game)?.game)
}

/** "Movie · 2019 · 1h 52m · Drama" */
internal fun factsOf(line: ResultLine): String {
    val item = (line as? ResultLine.Item)?.item
    if (item == null || item.type !in WITH_WIDE_ART || item.type == BaseItemKind.BOX_SET) return subLine(line)
    return listOf(kindOf(item.type), doorFacts(item)).filter { it.isNotBlank() }.joinToString(" · ")
}

private fun storyOf(line: ResultLine): String? =
    when (line) {
        is ResultLine.Item -> line.item.data.overview
        is ResultLine.Ask -> (line.entry as? AskEntry.Title)?.item?.overview
        else -> null
    }

/** Whether it is here, or can be asked for */
private fun statusOf(
    line: ResultLine,
    cantFind: Set<String>,
    hidden: Boolean,
): Pair<String, Color>? {
    if (hidden) return "Its cover is hidden. Press OK to read why." to BenflixColors.Soft
    if (line is ResultLine.Item && line.item.type in NOT_KEPT) return null
    val label = askLabelFor(line, cantFind) ?: return "On Glowfin" to Glowfin.Aqua
    return when {
        label == ASK_LABEL -> "Not here yet. Press OK to ask for it." to ASK_YELLOW
        label.words == "On Glowfin" -> label.words to Glowfin.Aqua
        label.words == "Asked" -> "Asked for already" to BenflixColors.Soft
        else -> label.words to label.color
    }
}

@Composable
internal fun NothingFound(
    shown: SearchShown,
    modifier: Modifier = Modifier,
) {
    Column(verticalArrangement = Arrangement.spacedBy(6.dp), modifier = modifier) {
        Text(
            text = if (shown.failed) "Couldn’t reach Tower" else "Nothing called “${shown.typed}”",
            color = BenflixColors.Text,
            fontSize = BenflixType.rowName,
            fontWeight = FontWeight.Medium,
        )
        Text(
            text = if (shown.failed) "Try again in a moment." else "Try fewer letters, or another way to spell it.",
            color = BenflixColors.Muted,
            fontSize = BenflixType.body,
        )
    }
}

/** Find it or ask for it (Ben 2026-12-12): "nothing to ask for" and "couldn't look" are not the same thing */
@Composable
internal fun AskFailedLine(modifier: Modifier = Modifier) {
    Text(
        text = "Couldn’t reach Requests just now, so things to ask for aren’t showing.",
        color = BenflixColors.Muted,
        fontSize = BenflixType.small,
        modifier = modifier.background(Glowfin.Deep, BenflixShapes.Small).padding(horizontal = 10.dp, vertical = 5.dp),
    )
}

private val WITH_WIDE_ART = setOf(BaseItemKind.MOVIE, BaseItemKind.SERIES, BaseItemKind.BOX_SET, BaseItemKind.EPISODE)

/** "On Glowfin" means nothing for a person, or for what is on TV right now */
private val NOT_KEPT =
    setOf(BaseItemKind.PERSON, BaseItemKind.TV_CHANNEL, BaseItemKind.LIVE_TV_PROGRAM, BaseItemKind.TV_PROGRAM)

/** Drawn at the TCL's 960 by 540; the side menu is 60 of that, so these count from its right edge */
private val LETTERS_START = 16.dp
private val LETTERS_TOP = 100.dp
private val NAMES_TOP = 393.dp
private val WORD_START = 24.dp
private val WORD_TOP = 30.dp
private val WORD_TALL = 46.dp
private val CLOCK_ROOM = 150.dp
private val COVERS_START = 268.dp
private val DETAILS_TOP = 98.dp
private val ROWS_TOP = 286.dp
private val WORDS_WIDE = 330.dp
private val PICTURE_WIDE = 270.dp
private val PICTURE_TALL = 160.dp
private val PICTURE_SHAPE = RoundedCornerShape(topStart = 12.dp, bottomStart = 12.dp)
private val RESULT_COVER = 132.dp
private val START_COVER = 150.dp

private const val WORD_FITS = 32
private const val WORD_FITS_SMALLER = 46
private const val LONG_NAME = 44
private const val PICTURE_FADE_MS = 200
private const val REST_MS = 300L
private const val SLOW_MS = 900L
private const val FIRST_FOCUS_MS = 60L
private const val COME_BACK_GIVE_UP_MS = 2_500L
private const val LAND_TRIES = 12
private const val LAND_WAIT_MS = 50L
