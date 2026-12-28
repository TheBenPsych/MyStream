package com.github.damontecres.wholphin.ui.door

import android.content.Context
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
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.lazy.layout.LazyLayoutCacheWindow
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.core.content.edit
import androidx.tv.material3.ClickableSurfaceDefaults
import androidx.tv.material3.Text
import com.github.damontecres.wholphin.data.model.BaseItem
import com.github.damontecres.wholphin.services.VoicesFilter
import com.github.damontecres.wholphin.ui.components.BenflixChoice
import com.github.damontecres.wholphin.ui.components.BenflixChoiceDialog
import com.github.damontecres.wholphin.ui.main.rememberSaidNow
import com.github.damontecres.wholphin.ui.nav.ReturnSpot
import com.github.damontecres.wholphin.ui.nav.TapAgainTop
import com.github.damontecres.wholphin.ui.nav.TitleTrail
import com.github.damontecres.wholphin.ui.premiereDay
import com.github.damontecres.wholphin.ui.theme.BenflixColors
import com.github.damontecres.wholphin.ui.theme.BenflixShapes
import com.github.damontecres.wholphin.ui.theme.BenflixType
import com.github.damontecres.wholphin.ui.theme.KidsLook
import com.github.damontecres.wholphin.ui.touch.rememberIsTv
import com.github.damontecres.wholphin.ui.tryRequestFocus
import com.github.damontecres.wholphin.ui.util.LazyVerticalGrid
import com.github.damontecres.wholphin.ui.util.OwnPart
import com.github.damontecres.wholphin.ui.util.Surface
import com.github.damontecres.wholphin.ui.util.items
import com.github.damontecres.wholphin.util.launch
import com.github.damontecres.wholphin.util.rememberCoroutineScope
import kotlinx.coroutines.delay
import org.jellyfin.sdk.model.api.BaseItemKind
import org.jellyfin.sdk.model.extensions.ticks
import java.time.LocalDate
import java.util.Locale
import java.util.UUID
import java.time.format.TextStyle as DateTextStyle

/** How the All movies / All shows grid is ordered */
enum class TitleSort(
    val label: String,
) {
    /** The order the list came in (See all / My List). Anime and Stand-up rows come A to Z, so not "Recently added". */
    AS_LISTED("Usual order"),
    NEWEST_EPISODE("Newest episode first"),
    NEWEST("Newest first"),
    A_TO_Z("A to Z"),
    YEAR("By year"),
    SCORE("Best first"),
    LENGTH("Shortest first"),
    ;

    /** After the count: "64 funny movies · best first" */
    val said: String get() = if (this == A_TO_Z) label else label.replaceFirstChar { it.lowercase(Locale.US) }
}

/** The Anime pick: OK or a tap opens a list of the three (Easier to use e4, Ben 2026-12-26) */
enum class AnimeFilter(
    val label: String,
) {
    ALL("Shown"),
    ONLY("Only anime"),
    HIDE("Hidden"),
}

/** The Watching pick (Watched on movies), a list too */
enum class WatchingFilter(
    val label: String,
) {
    ALL("Everything"),
    NOT_STARTED("Not started"),
    WATCHING("Part way through"),
    FINISHED("Finished"),
    ;

    /** Movies say it their own way (Easier to use 23) */
    fun words(movies: Boolean): String =
        when {
            !movies -> label
            this == NOT_STARTED -> "Not seen yet"
            this == FINISHED -> "Seen"
            else -> label
        }
}

/** The genres these titles have, A to Z */
internal fun gridGenres(items: List<BaseItem>): List<String> =
    items
        .flatMap { it.data.genres.orEmpty() }
        .filter { it.isNotBlank() }
        .distinct()
        .sorted()

private sealed interface GridEntry {
    data class Heading(
        val text: String,
    ) : GridEntry

    data class Title(
        val item: BaseItem,
    ) : GridEntry
}

/**
 * Benflix redesign: the combined title grid used by All movies, All shows, See all and My List.
 * Calm M3 (Ben 2026-12-02): one quiet line of words on top (sort, Anime, Watching) with the count on the
 * right; the grid has plain headings that follow the sort, and places to jump to down the right edge. The picks are
 * remembered per person.
 */
@OptIn(androidx.compose.foundation.ExperimentalFoundationApi::class)
@Composable
fun TitleGrid(
    title: String,
    items: List<BaseItem>,
    animeIds: Set<UUID>,
    movies: Boolean,
    /** Where the picks are saved, e.g. "<user>-MOVIES-all" */
    rememberKey: String,
    sorts: List<TitleSort>,
    onClick: (BaseItem) -> Unit,
    modifier: Modifier = Modifier,
    /** What one title / many titles are called in the count line; null = movie(s) or show(s) */
    noun: Pair<String, String>? = null,
    /** Calm M3: shown inside a page's tabs (Movies, Shows, Anime), where the tab already names it */
    inTab: Boolean = false,
    /** What an empty list says (My List tells you how to add something) */
    emptyText: String? = null,
    /** Calm M5: Collections says the lit box set's name and how many above the grid */
    boxSetLine: Boolean = false,
    /** Sub and dub D1 (Ben 2026-12-18): Anime's Shows and Movies tabs get the Voices pick (All, Dubbed, Sub only) */
    voices: Boolean = false,
    /** Whether the order and filters offer a genre too */
    genrePick: Boolean = !boxSetLine,
    /** False: no headings between the covers ("8 and up"), also when the order has them */
    headed: Boolean = true,
) {
    val context = LocalContext.current
    val prefs = remember { context.getSharedPreferences(PREFS, Context.MODE_PRIVATE) }
    var sort by remember(rememberKey) {
        mutableStateOf(
            prefs
                .getString("$rememberKey-sort", null)
                ?.let { name -> sorts.firstOrNull { it.name == name } }
                ?: sorts.first(),
        )
    }
    var anime by remember(rememberKey) {
        mutableStateOf(AnimeFilter.entries.firstOrNull { it.name == prefs.getString("$rememberKey-anime", null) } ?: AnimeFilter.ALL)
    }
    var watching by remember(rememberKey) {
        mutableStateOf(
            WatchingFilter.entries.firstOrNull { it.name == prefs.getString("$rememberKey-watching", null) } ?: WatchingFilter.ALL,
        )
    }
    var voicesPick by remember(rememberKey) {
        mutableStateOf(
            VoicesFilter.entries
                .firstOrNull { it.name == prefs.getString("$rememberKey-voices", null) }
                ?: VoicesFilter.ALL,
        )
    }
    val subDub = if (voices) com.github.damontecres.wholphin.services.AnimeSubDub.items else emptyMap()
    // Easier to use 23 (Ben 2026-12-26): one genre at a time, on top of the other picks (it goes when you leave the page)
    var genre by rememberSaveable(rememberKey) { mutableStateOf("") }
    val genres = remember(items) { if (genrePick) gridGenres(items) else emptyList() }
    var pickGenre by remember { mutableStateOf(false) }
    var pickSort by remember { mutableStateOf(false) }
    var pickVoices by remember { mutableStateOf(false) }
    // The one button at the end of the line over the grid: it says the count and the order, and opens the picks
    var pickAny by remember { mutableStateOf(false) }
    val anyFocus = remember { FocusRequester() }
    var pickAnime by remember { mutableStateOf(false) }
    var pickWatching by remember { mutableStateOf(false) }
    val save = { key: String, value: String -> prefs.edit { putString("$rememberKey-$key", value) } }

    val shown =
        remember(items, animeIds, sort, anime, watching, voicesPick, subDub, genre) {
            items
                .asSequence()
                .filter {
                    !voices ||
                        voicesPick.keeps(
                            subDub[
                                com.github.damontecres.wholphin.services.AnimeSubDub
                                    .key(it.id),
                            ],
                        )
                }.filter {
                    when (anime) {
                        AnimeFilter.ALL -> true
                        AnimeFilter.ONLY -> it.id in animeIds
                        AnimeFilter.HIDE -> it.id !in animeIds
                    }
                }.filter { genre.isEmpty() || genre in it.data.genres.orEmpty() }
                .filter {
                    when (watching) {
                        WatchingFilter.ALL -> true

                        // (a movie you stopped part way through isn't seen yet either)
                        WatchingFilter.NOT_STARTED -> it.data.userData?.played != true && (movies || !it.started())

                        WatchingFilter.WATCHING -> it.data.userData?.played != true && it.started()

                        WatchingFilter.FINISHED -> it.data.userData?.played == true
                    }
                }.toList()
                .sortedFor(sort)
        }
    val entries = remember(shown, sort, headed) { if (headed) withHeadings(shown, sort) else shown.map { GridEntry.Title(it) } }
    // Easier to use 22 (Ben 2026-12-26): every order has places to jump to, not only A to Z
    val jumps =
        remember(entries, sort) {
            gridJumps(
                entries.mapIndexedNotNull { index, entry -> (entry as? GridEntry.Heading)?.let { it.text to index } },
                sort,
                LocalDate.now(),
            )
        }

    val isTv = rememberIsTv()
    // The next screen of posters is built ahead of time, so scrolling down a big grid shows pictures right away
    val gridState = rememberLazyGridState(cacheWindow = LazyLayoutCacheWindow(aheadFraction = 1f, behindFraction = .5f))
    val scope = rememberCoroutineScope()
    TapAgainTop(gridState)
    val first = remember { FocusRequester() }
    // 22: where the remote is in the grid, the cover a jump goes to, and the place a finger slides over
    var litAt by remember { mutableIntStateOf(0) }
    var jumpTo by remember { mutableIntStateOf(-1) }
    var jumpLanded by remember { mutableStateOf(false) }
    val jumpFocus = remember { FocusRequester() }
    val listFocus = remember { FocusRequester() }
    var sliding by remember { mutableStateOf<Pair<String, Float>?>(null) }
    // Back from a title: the remote goes back to the poster that was opened, not to the top of the grid
    LaunchedEffect(Unit) {
        if (!isTv || items.isEmpty()) return@LaunchedEffect
        // (after Next on a title page, the title you stopped at may be further down than the grid shows)
        ReturnSpot
            .movedTo(
                entries.map {
                    (it as? GridEntry.Title)
                        ?.item
                        ?.id
                        ?.toString()
                        .orEmpty()
                },
            )?.let { gridState.scrollToItem((it - ROW_BEFORE).coerceAtLeast(0)) }
        if (!ReturnSpot.settle()) first.tryRequestFocus()
    }

    // The poster the remote is on (Collections says its name and how many above the grid)
    var lit by remember { mutableStateOf<BaseItem?>(null) }
    Column(modifier = modifier.fillMaxSize()) {
        // Calm M3 (Ben 2026-12-02): inside a page's tabs the tab already says what this is, so no big title
        if (!inTab) {
            Text(
                text = title,
                color = BenflixColors.Text,
                fontSize = BenflixType.rowName,
                fontWeight = FontWeight.SemiBold,
                modifier = Modifier.padding(top = 4.dp, bottom = 6.dp),
            )
        }
        val count = shown.size
        val (one, many) = noun ?: if (movies) ("movie" to "movies") else ("show" to "shows")
        val word = if (count == 1) one else many
        // Ben 2026-12-28: one line over the grid. At its left the cover the remote is on, at its right one button with
        // the count and the order; it opens the picks. A filtered page says how many it hides (Easier to use e4).
        val filtered =
            genre.isNotEmpty() || anime != AnimeFilter.ALL || watching != WatchingFilter.ALL || (voices && voicesPick != VoicesFilter.ALL)
        val hidden = if (filtered) items.size - count else 0
        val counted = "%,d %s".format(count, word) + if (hidden > 0) " · %,d hidden".format(hidden) else ""
        val showEverything: @Composable () -> Unit = {
            if (filtered) {
                ToolWord(
                    label = "Show everything",
                    on = true,
                    onClick = {
                        genre = ""
                        anime = AnimeFilter.ALL
                        watching = WatchingFilter.ALL
                        voicesPick = VoicesFilter.ALL
                        save("anime", anime.name)
                        save("watching", watching.name)
                        save("voices", voicesPick.name)
                        scope.launch {
                            gridState.scrollToItem(0)
                            // This button goes away now, so the remote moves on to the first cover
                            if (isTv) {
                                delay(FIRST_COVER_MS)
                                first.tryRequestFocus()
                            }
                        }
                    },
                )
            }
        }
        if (isTv) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.fillMaxWidth().height(LINE_TALL).padding(end = 4.dp),
            ) {
                // The lit cover is only looked up inside the line, so moving about redraws that one line of words
                Box(Modifier.weight(1f)) { OwnPart { LitLine(lit = { lit }, sets = boxSetLine) } }
                showEverything()
                ToolWord(
                    label = "$counted · ${sort.said} \u25BE",
                    onClick = { pickAny = true },
                    modifier = Modifier.focusRequester(anyFocus),
                )
            }
        } else {
            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth().padding(end = 4.dp, bottom = 4.dp)) {
                Text(
                    text = counted,
                    color = BenflixColors.Soft,
                    fontSize = BenflixType.small,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f).padding(start = 4.dp),
                )
                showEverything()
                ToolWord(label = "${sort.label} \u25BE", onClick = { pickAny = true })
            }
        }
        if (shown.isEmpty()) {
            Text(
                text =
                    when {
                        items.isEmpty() -> emptyText ?: "Nothing here yet"
                        hidden > 0 -> "Your picks above hide all %,d. Show everything brings them back.".format(hidden)
                        else -> "Nothing matches"
                    },
                color = BenflixColors.Soft,
                fontSize = BenflixType.body,
                modifier = Modifier.padding(top = 16.dp).widthIn(max = 640.dp),
            )
            return@Column
        }
        Box(Modifier.fillMaxSize()) {
            Row(Modifier.fillMaxSize()) {
                BoxWithConstraints(Modifier.weight(1f).fillMaxHeight()) {
                    val columns =
                        when {
                            isTv -> TV_ACROSS
                            else -> ((maxWidth / 110.dp).toInt()).coerceIn(3, 8)
                        }
                    val gap = if (isTv) TV_GAP else 12.dp
                    val width = (maxWidth - gap * (columns - 1) - 12.dp) / columns
                    // TV: Right from the last cover of a line goes to the jump list
                    val ends =
                        remember(entries, columns, jumps) {
                            if (isTv && jumps.size > 1) lineEnds(entries.map { it is GridEntry.Heading }, columns) else emptySet()
                        }
                    val firstTitle = remember(entries) { entries.indexOfFirst { it is GridEntry.Title } }
                    // Up from any cover of the first line goes to the button with the order
                    val firstLine =
                        remember(entries, columns) {
                            (firstTitle until firstTitle + columns).takeWhile { entries.getOrNull(it) is GridEntry.Title }.toSet()
                        }
                    LazyVerticalGrid(
                        state = gridState,
                        columns = GridCells.Fixed(columns),
                        horizontalArrangement = Arrangement.spacedBy(gap),
                        verticalArrangement = Arrangement.spacedBy(if (isTv) TV_GAP else 14.dp),
                        contentPadding = PaddingValues(top = 6.dp, bottom = 40.dp, end = 8.dp, start = 4.dp),
                        modifier = Modifier.fillMaxSize(),
                    ) {
                        // Speed check (Ben 2026-11-28): one list of entries instead of one entry per poster, so a library
                        // of thousands isn't registered title by title every time the sort changes
                        items(
                            count = entries.size,
                            key = { index ->
                                when (val entry = entries[index]) {
                                    is GridEntry.Heading -> "h-${entry.text}-$index"
                                    is GridEntry.Title -> entry.item.id.toString()
                                }
                            },
                            span = { index -> if (entries[index] is GridEntry.Heading) GridItemSpan(maxLineSpan) else GridItemSpan(1) },
                            contentType = { index -> if (entries[index] is GridEntry.Heading) "heading" else "title" },
                        ) { index ->
                            when (val entry = entries[index]) {
                                is GridEntry.Heading -> {
                                    // Calm M3: headings ("This week", "A", "1990s") are plain white words
                                    Text(
                                        text = entry.text,
                                        color = BenflixColors.Text,
                                        fontSize = BenflixType.lead,
                                        fontWeight = FontWeight.Medium,
                                        modifier = Modifier.padding(top = 8.dp),
                                    )
                                }

                                is GridEntry.Title -> {
                                    Box(contentAlignment = Alignment.TopCenter) {
                                        DoorPoster(
                                            item = entry.item,
                                            width = width,
                                            showName = !isTv,
                                            onClick = {
                                                if (isTv) TitleTrail.from(shown, entry.item)
                                                onClick(entry.item)
                                            },
                                            stripes = isTv,
                                            // (a TV says "Watched" on the line over the grid)
                                            tick = !isTv,
                                            onFocus =
                                                if (boxSetLine || isTv) {
                                                    {
                                                        lit = entry.item
                                                        litAt = index
                                                        if (index == jumpTo) jumpLanded = true
                                                    }
                                                } else {
                                                    null
                                                },
                                            modifier =
                                                Modifier
                                                    .then(if (index == firstTitle) Modifier.focusRequester(first) else Modifier)
                                                    .then(if (index == jumpTo) Modifier.focusRequester(jumpFocus) else Modifier)
                                                    .then(if (index in ends) Modifier.focusProperties { right = listFocus } else Modifier)
                                                    .then(
                                                        if (isTv && index in firstLine) {
                                                            Modifier.focusProperties { up = anyFocus }
                                                        } else {
                                                            Modifier
                                                        },
                                                    ),
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
                if (jumps.size > 1) {
                    // Easier to use 22 (Ben 2026-12-26): places to jump to down the right edge, in every order
                    val edge = Modifier.width(jumpsWidth(jumps, isTv))
                    if (isTv) {
                        JumpList(
                            jumps = jumps,
                            at = { litAt },
                            onJump = { jump ->
                                scope.launch {
                                    gridState.scrollToItem(jump.index)
                                    // (the cover right after that place's heading)
                                    jumpTo = jump.index + 1
                                    jumpLanded = false
                                    // (the grid can hand the remote to the cover it was last on, so ask until it is right)
                                    var tries = 0
                                    while (!jumpLanded && tries++ < JUMP_TRIES) {
                                        delay(JUMP_WAIT_MS)
                                        jumpFocus.tryRequestFocus()
                                    }
                                }
                            },
                            landing = listFocus,
                            modifier = edge.fillMaxHeight(),
                        )
                    } else {
                        JumpSlide(
                            jumps = jumps,
                            at = { gridState.firstVisibleItemIndex },
                            onSlide = { jump, y ->
                                sliding = jump?.let { it.label to y }
                                if (jump != null) scope.launch { gridState.scrollToItem(jump.index) }
                            },
                            modifier = edge,
                        )
                    }
                }
            }
            // The place the finger is on, big, beside it (the finger covers the small one)
            sliding?.let { (label, y) ->
                Box(
                    contentAlignment = Alignment.Center,
                    modifier =
                        Modifier
                            .align(Alignment.TopEnd)
                            .offset {
                                IntOffset(
                                    -(jumpsWidth(jumps, false) + 12.dp).roundToPx(),
                                    (y - 28.dp.toPx()).toInt().coerceAtLeast(0),
                                )
                            }.background(BenflixColors.FocusFill, BenflixShapes.Pill)
                            .widthIn(min = 64.dp)
                            .padding(horizontal = 16.dp, vertical = 10.dp),
                ) {
                    Text(
                        text = label,
                        color = BenflixColors.OnFocusFill,
                        fontSize = BenflixType.pageTitle,
                        fontWeight = FontWeight.SemiBold,
                    )
                }
            }
        }
    }
    if (pickAny) {
        BenflixChoiceDialog(
            title = "Order and filters",
            choices =
                listOfNotNull(
                    BenflixChoice("Order", { pickSort = true }, value = sort.label),
                    if (genres.size > 1 || genre.isNotEmpty()) {
                        BenflixChoice("Genre", { pickGenre = true }, value = genre.ifEmpty { "Every genre" })
                    } else {
                        null
                    },
                    if (voices) BenflixChoice("Voices", { pickVoices = true }, value = voicesPick.label) else null,
                    if (animeIds.isNotEmpty()) BenflixChoice("Anime", { pickAnime = true }, value = anime.label) else null,
                    if (boxSetLine) {
                        null
                    } else {
                        BenflixChoice(if (movies) "Watched" else "Watching", { pickWatching = true }, value = watching.words(movies))
                    },
                ),
            onDismissRequest = { pickAny = false },
        )
    }
    if (pickVoices) {
        BenflixChoiceDialog(
            title = "Voices",
            choices =
                VoicesFilter.entries.map { option ->
                    BenflixChoice(
                        label = option.label,
                        selected = option == voicesPick,
                        onClick = {
                            voicesPick = option
                            save("voices", option.name)
                            scope.launch { gridState.scrollToItem(0) }
                        },
                    )
                },
            onDismissRequest = { pickVoices = false },
        )
    }
    if (pickGenre) {
        BenflixChoiceDialog(
            title = "Genre",
            choices =
                (listOf("") + genres).map { option ->
                    BenflixChoice(
                        label = option.ifEmpty { "Every genre" },
                        selected = option == genre,
                        onClick = {
                            genre = option
                            scope.launch { gridState.scrollToItem(0) }
                        },
                    )
                },
            onDismissRequest = { pickGenre = false },
        )
    }
    if (pickSort) {
        BenflixChoiceDialog(
            title = "Sort by",
            choices =
                sorts.map { option ->
                    BenflixChoice(
                        label = option.label,
                        selected = option == sort,
                        onClick = {
                            sort = option
                            save("sort", option.name)
                            scope.launch { gridState.scrollToItem(0) }
                        },
                    )
                },
            onDismissRequest = { pickSort = false },
        )
    }
    if (pickAnime) {
        BenflixChoiceDialog(
            title = "Anime",
            choices =
                AnimeFilter.entries.map { option ->
                    BenflixChoice(
                        label = option.label,
                        selected = option == anime,
                        onClick = {
                            anime = option
                            save("anime", option.name)
                            scope.launch { gridState.scrollToItem(0) }
                        },
                    )
                },
            onDismissRequest = { pickAnime = false },
        )
    }
    if (pickWatching) {
        BenflixChoiceDialog(
            title = if (movies) "Watched" else "Watching",
            choices =
                WatchingFilter.entries.map { option ->
                    BenflixChoice(
                        label = option.words(movies),
                        selected = option == watching,
                        onClick = {
                            watching = option
                            save("watching", option.name)
                            scope.launch { gridState.scrollToItem(0) }
                        },
                    )
                },
            onDismissRequest = { pickWatching = false },
        )
    }
}

/**
 * A show counts as started when some of it was watched. Jellyfin only fills a show's own "last played" when
 * the whole show was marked, so the share of episodes watched is checked too.
 */
private fun BaseItem.started(): Boolean = data.userData?.lastPlayedDate != null || (data.userData?.playedPercentage ?: 0.0) > 0.0

private fun List<BaseItem>.sortedFor(sort: TitleSort): List<BaseItem> =
    when (sort) {
        TitleSort.AS_LISTED -> {
            this
        }

        TitleSort.NEWEST_EPISODE -> {
            sortedByDescending { it.data.dateLastMediaAdded ?: it.data.dateCreated }
        }

        TitleSort.NEWEST -> {
            sortedByDescending { it.data.dateCreated }
        }

        TitleSort.A_TO_Z -> {
            sortedBy { (it.sortName.ifBlank { it.name.orEmpty() }).lowercase() }
        }

        TitleSort.YEAR -> {
            sortedByDescending {
                it.data.premiereDay
                    ?: it.data.productionYear?.let { y -> LocalDate.of(y, 1, 1) }
            }
        }

        TitleSort.SCORE -> {
            sortedByDescending { it.data.communityRating ?: -1f }
        }

        TitleSort.LENGTH -> {
            sortedBy { it.data.runTimeTicks ?: Long.MAX_VALUE }
        }
    }

private fun withHeadings(
    items: List<BaseItem>,
    sort: TitleSort,
): List<GridEntry> {
    if (sort == TitleSort.AS_LISTED) return items.map { GridEntry.Title(it) }
    val today = LocalDate.now()
    val out = ArrayList<GridEntry>(items.size + 40)
    var last: String? = null
    items.forEach { item ->
        val heading = headingFor(item, sort, today)
        if (heading != last) {
            out.add(GridEntry.Heading(heading))
            last = heading
        }
        out.add(GridEntry.Title(item))
    }
    return out
}

private fun headingFor(
    item: BaseItem,
    sort: TitleSort,
    today: LocalDate,
): String =
    when (sort) {
        TitleSort.AS_LISTED -> {
            ""
        }

        TitleSort.NEWEST, TitleSort.NEWEST_EPISODE -> {
            val date =
                (if (sort == TitleSort.NEWEST_EPISODE) item.data.dateLastMediaAdded ?: item.data.dateCreated else item.data.dateCreated)
                    ?.toLocalDate()
            when {
                date == null -> "Some time ago"
                !date.isBefore(today.minusDays(7)) -> "This week"
                date.year == today.year && date.month == today.month -> "This month"
                else -> date.month.getDisplayName(DateTextStyle.FULL, Locale.getDefault()) + " " + date.year
            }
        }

        TitleSort.A_TO_Z -> {
            val c = (item.sortName.ifBlank { item.name.orEmpty() }).firstOrNull()?.uppercaseChar()
            if (c != null && c.isLetter()) c.toString() else "#"
        }

        TitleSort.YEAR -> {
            val year = item.data.premiereDay?.year ?: item.data.productionYear
            when {
                year == null -> "Year unknown"
                year >= today.year - 1 -> year.toString()
                else -> "${year / 10 * 10}s"
            }
        }

        TitleSort.SCORE -> {
            val score = item.data.communityRating
            when {
                score == null -> "No score"
                score >= 8f -> "8 and up"
                score >= 7f -> "7 to 8"
                score >= 6f -> "6 to 7"
                else -> "Under 6"
            }
        }

        TitleSort.LENGTH -> {
            val minutes = item.data.runTimeTicks?.let { it / 600_000_000L }
            when {
                minutes == null -> "Length unknown"
                minutes < 90 -> "Under 90 minutes"
                minutes <= 120 -> "90 minutes to 2 hours"
                else -> "Over 2 hours"
            }
        }
    }

/** A jump asks for its cover this often, and this many times at most */
private const val JUMP_WAIT_MS = 120L
private const val JUMP_TRIES = 8

/** The covers need a moment to be drawn before the remote can go onto one */
private const val FIRST_COVER_MS = 120L

/** Calm M3: one quiet word in the grid's tool line; the remote turns it into a white pill with black words */
@Composable
private fun ToolWord(
    label: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    on: Boolean = false,
) {
    val shape = BenflixShapes.Pill
    Surface(
        onClick = onClick,
        shape = ClickableSurfaceDefaults.shape(shape),
        colors =
            ClickableSurfaceDefaults.colors(
                containerColor = Color.Transparent,
                contentColor = if (on) BenflixColors.Text else BenflixColors.Soft,
                focusedContainerColor = BenflixColors.FocusFill,
                focusedContentColor = BenflixColors.OnFocusFill,
                pressedContainerColor = BenflixColors.FocusFill,
                pressedContentColor = BenflixColors.OnFocusFill,
            ),
        scale = ClickableSurfaceDefaults.scale(focusedScale = 1f),
        modifier = modifier,
    ) {
        Text(
            text = label,
            fontSize = BenflixType.small,
            fontWeight = if (on) FontWeight.SemiBold else FontWeight.Normal,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
        )
    }
}

/**
 * Jellyfin feel G1 (Ben 2026-12-16): the cover the remote is on, by name with a few facts, in the line above the grid.
 * Covers have no names under them. For a set it says how many movies there are and how many you've watched.
 */
@Composable
private fun LitLine(
    lit: () -> BaseItem?,
    sets: Boolean,
) {
    val item = lit() ?: return
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        modifier = Modifier.fillMaxWidth().padding(start = 4.dp),
    ) {
        Text(
            text = item.title.orEmpty(),
            color = BenflixColors.Text,
            fontSize = BenflixType.lead,
            fontWeight = FontWeight.Medium,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f, fill = false),
        )
        val kids = KidsLook.on
        val facts = if (sets) boxSetCount(item) else rememberSaidNow(item, kids) { _, at -> litFacts(item, at.takeUnless { kids }) }
        if (!facts.isNullOrBlank()) {
            Text(text = facts, color = BenflixColors.Soft, fontSize = BenflixType.small, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
    }
}

/** "2024 · 1h 38m · PG · done by 9:20", or what is known of it. [at] words the time so many minutes from now. */
internal fun litFacts(
    item: BaseItem,
    at: ((Long) -> String)?,
): String {
    val d = item.data
    val length = d.runTimeTicks?.takeIf { d.type == BaseItemKind.MOVIE && it > 0 }?.ticks
    val seen = d.userData?.played == true
    return listOfNotNull(
        d.productionYear?.toString(),
        length?.let { lengthText(it) },
        d.officialRating?.takeIf { it.isNotBlank() },
        if (seen) "Watched" else length?.let { l -> at?.let { "done by ${it(l.inWholeMinutes)}" } },
    ).joinToString(" · ")
}

/** "3 movies · 2 watched" for a box set (just "3 movies" when nothing is watched yet) */
internal fun boxSetCount(item: BaseItem): String? {
    val total = item.data.childCount ?: return null
    if (total <= 0) return null
    val unwatched = item.data.userData?.unplayedItemCount
    val watched = if (unwatched != null) (total - unwatched).coerceIn(0, total) else 0
    val movies = if (total == 1) "1 movie" else "$total movies"
    return if (watched > 0) "$movies · $watched watched" else movies
}

private const val PREFS = "benflix-grid"

/** Covers across on a TV, and the room between them for the lit one's lift */
private const val TV_ACROSS = 7
private val TV_GAP = 16.dp

/** A cover further down opens with about a row above it */
private const val ROW_BEFORE = TV_ACROSS

/** The line over the grid: the lit cover's name, and the button with the count and the order */
private val LINE_TALL = 38.dp
