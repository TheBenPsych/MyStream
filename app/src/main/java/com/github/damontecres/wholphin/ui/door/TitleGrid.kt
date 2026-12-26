package com.github.damontecres.wholphin.ui.door

import android.content.Context
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.lazy.layout.LazyLayoutCacheWindow
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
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
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.edit
import androidx.tv.material3.ClickableSurfaceDefaults
import androidx.tv.material3.Text
import com.github.damontecres.wholphin.data.model.BaseItem
import com.github.damontecres.wholphin.services.VoicesFilter
import com.github.damontecres.wholphin.ui.components.BenflixChoice
import com.github.damontecres.wholphin.ui.components.BenflixChoiceDialog
import com.github.damontecres.wholphin.ui.components.GlowfinIcon
import com.github.damontecres.wholphin.ui.components.GlowfinIconImage
import com.github.damontecres.wholphin.ui.nav.ReturnSpot
import com.github.damontecres.wholphin.ui.premiereDay
import com.github.damontecres.wholphin.ui.theme.BenflixColors
import com.github.damontecres.wholphin.ui.theme.BenflixFont
import com.github.damontecres.wholphin.ui.theme.BenflixShapes
import com.github.damontecres.wholphin.ui.theme.BenflixType
import com.github.damontecres.wholphin.ui.touch.rememberIsTv
import com.github.damontecres.wholphin.ui.tryRequestFocus
import com.github.damontecres.wholphin.ui.util.OwnPart
import com.github.damontecres.wholphin.ui.util.Surface
import com.github.damontecres.wholphin.ui.util.items
import com.github.damontecres.wholphin.util.launch
import com.github.damontecres.wholphin.util.rememberCoroutineScope
import kotlinx.coroutines.delay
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
    NEWEST_EPISODE("Newest episode"),
    NEWEST("Newest added"),
    A_TO_Z("A to Z"),
    YEAR("Release year"),
    SCORE("Score"),
    LENGTH("Length"),
}

/** The Anime pick: OK or a tap opens a list of the three (Easier to use e4, Ben 2026-12-26) */
enum class AnimeFilter(
    val label: String,
) {
    ALL("Shown"),
    ONLY("Only anime"),
    HIDE("Hidden"),
}

/** The Shows Watching pick, a list too */
enum class WatchingFilter(
    val label: String,
) {
    ALL("Everything"),
    NOT_STARTED("Not started"),
    WATCHING("Part way through"),
    FINISHED("Finished"),
}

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
 * Calm M3 (Ben 2026-12-02): one quiet line of words on top (Search, sort, Anime, Watching) with the count on the
 * right; the grid has plain headings that follow the sort, and A to Z letters down the right edge. The picks are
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
    /** Cards as big as the For you rows (fewer across) */
    bigCards: Boolean = false,
    /** Calm M3: shown inside a page's tabs (Movies, Shows, Anime), where the tab already names it */
    inTab: Boolean = false,
    /** What an empty list says (My List tells you how to add something) */
    emptyText: String? = null,
    /** Calm M5: Collections says the lit box set's name and how many above the grid */
    boxSetLine: Boolean = false,
    /** Sub and dub D1 (Ben 2026-12-18): Anime's Shows and Movies tabs get the Voices pick (All, Dubbed, Sub only) */
    voices: Boolean = false,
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
    var search by rememberSaveable { mutableStateOf("") }
    var pickSort by remember { mutableStateOf(false) }
    var pickAnime by remember { mutableStateOf(false) }
    var pickWatching by remember { mutableStateOf(false) }
    val save = { key: String, value: String -> prefs.edit { putString("$rememberKey-$key", value) } }

    val shown =
        remember(items, animeIds, sort, anime, watching, search, voicesPick, subDub) {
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
                }.filter {
                    when (watching) {
                        WatchingFilter.ALL -> true
                        WatchingFilter.NOT_STARTED -> it.data.userData?.played != true && !it.started()
                        WatchingFilter.WATCHING -> it.data.userData?.played != true && it.started()
                        WatchingFilter.FINISHED -> it.data.userData?.played == true
                    }
                }.filter { search.isBlank() || it.name?.contains(search.trim(), ignoreCase = true) == true }
                .toList()
                .sortedFor(sort)
        }
    val entries = remember(shown, sort) { withHeadings(shown, sort) }
    val letters =
        remember(entries, sort) {
            if (sort != TitleSort.A_TO_Z) {
                emptyList()
            } else {
                entries.mapIndexedNotNull { index, entry -> (entry as? GridEntry.Heading)?.let { it.text to index } }
            }
        }

    val isTv = rememberIsTv()
    // The next screen of posters is built ahead of time, so scrolling down a big grid shows pictures right away
    val gridState = rememberLazyGridState(cacheWindow = LazyLayoutCacheWindow(aheadFraction = 1f, behindFraction = .5f))
    val scope = rememberCoroutineScope()
    val first = remember { FocusRequester() }
    // Back from a title: the remote goes back to the poster that was opened, not to the top of the grid
    LaunchedEffect(Unit) { if (isTv && items.isNotEmpty() && !ReturnSpot.settle()) first.tryRequestFocus() }

    // D1: the Voices words; on TV they sit in the tool line, on phones on their own line under it
    val voicesWords: @Composable () -> Unit = {
        // D1: three words, the one picked stays bright; remembered per person
        Text(
            text = "Voices",
            color = BenflixColors.Soft,
            fontSize = BenflixType.small,
            maxLines = 1,
            modifier = Modifier.padding(start = 10.dp, end = 2.dp),
        )
        VoicesFilter.entries.forEach { option ->
            ToolWord(
                label = option.label,
                on = voicesPick == option,
                onClick = {
                    voicesPick = option
                    save("voices", option.name)
                    scope.launch { gridState.scrollToItem(0) }
                },
            )
        }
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
        val watched = remember(shown) { shown.count { it.data.userData?.played == true } }
        // Calm M3: the chips become one quiet line of words (Search, sort, Anime, Watching), only the one the remote is
        // on turns into a white pill; the count sits small and grey on the right
        // Easier to use e4: every filter opens its choices, keeps its name, and a filtered page says how many it hides
        val filtered = anime != AnimeFilter.ALL || watching != WatchingFilter.ALL || (voices && voicesPick != VoicesFilter.ALL)
        val hidden = if (filtered && search.isBlank()) items.size - count else 0
        val tools: @Composable () -> Unit = {
            SearchWord(value = search, onValueChange = { search = it })
            ToolWord(label = "Sort: ${sort.label} \u25BE", onClick = { pickSort = true })
            if (voices && isTv) voicesWords()
            if (animeIds.isNotEmpty()) {
                ToolWord(
                    label = "Anime: ${anime.label} \u25BE",
                    on = anime != AnimeFilter.ALL,
                    onClick = { pickAnime = true },
                )
            }
            if (!movies) {
                ToolWord(
                    label = "Watching: ${watching.label} \u25BE",
                    on = watching != WatchingFilter.ALL,
                    onClick = { pickWatching = true },
                )
            }
        }
        val countWords: @Composable () -> Unit = {
            Text(
                text =
                    when {
                        hidden > 0 -> "%,d %s · %,d hidden".format(count, word, hidden)
                        noun == null || watched > 0 -> "%,d %s · %,d watched".format(count, word, watched)
                        else -> "%,d %s".format(count, word)
                    },
                color = BenflixColors.Soft,
                fontSize = BenflixType.small,
                fontWeight = FontWeight.Normal,
                maxLines = 1,
                modifier = Modifier.padding(end = 16.dp),
            )
        }
        val showEverything: @Composable () -> Unit = {
            if (filtered) {
                ToolWord(
                    label = "Show everything",
                    on = true,
                    onClick = {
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
        val line = Modifier.fillMaxWidth().padding(top = 2.dp, bottom = 4.dp)
        if (isTv) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(2.dp), modifier = line) {
                tools()
                showEverything()
                Spacer(Modifier.weight(1f))
                countWords()
            }
        } else {
            // Phones: the picks slide sideways and the count gets its own line, so nothing is cut off
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(2.dp),
                modifier = line.horizontalScroll(rememberScrollState()),
            ) { tools() }
            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(start = 12.dp, bottom = 4.dp)) {
                countWords()
                showEverything()
            }
        }
        if (voices && !isTv) {
            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(bottom = 4.dp)) { voicesWords() }
        }
        if (boxSetLine && isTv) {
            // Calm M5: the box set the remote is on, and how many of it you've watched, in one line above the grid
            OwnPart { BoxSetLine(lit) }
        } else if (isTv && shown.isNotEmpty()) {
            // Jellyfin feel G1 (Ben 2026-12-16): one line above the grid names the cover the remote is on, like
            // Jellyfin's own TV app. Covers still have no names under them. The lit cover is only looked up inside
            // the line, so moving about redraws that one line of words and nothing else.
            LitTitleLine { lit }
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
        Row(Modifier.fillMaxSize()) {
            BoxWithConstraints(Modifier.weight(1f).fillMaxHeight()) {
                val columns =
                    when {
                        // The For you rows' card size: 120dp on TVs, about 3.5 across on phones
                        bigCards && isTv -> ((maxWidth + 12.dp) / (BIG_CARD + 12.dp)).toInt().coerceIn(4, 8)

                        bigCards -> ((maxWidth / 128.dp).toInt()).coerceIn(2, 6)

                        isTv -> 8

                        else -> ((maxWidth / 110.dp).toInt()).coerceIn(3, 8)
                    }
                val width = (maxWidth - 12.dp * (columns - 1) - 8.dp) / columns
                val firstTitle = remember(entries) { entries.indexOfFirst { it is GridEntry.Title } }
                LazyVerticalGrid(
                    state = gridState,
                    columns = GridCells.Fixed(columns),
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                    verticalArrangement = Arrangement.spacedBy(14.dp),
                    contentPadding = PaddingValues(top = 6.dp, bottom = 40.dp, end = 8.dp, start = 4.dp),
                    modifier = Modifier.fillMaxSize(),
                ) {
                    // Speed check (Ben 2026-11-28): one list of entries instead of one entry per poster, so a library
                    // of thousands isn't registered title by title every time the sort or the search box changes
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
                                        onClick = { onClick(entry.item) },
                                        stripes = isTv,
                                        onFocus = if (boxSetLine || isTv) ({ lit = entry.item }) else null,
                                        modifier = if (index == firstTitle) Modifier.focusRequester(first) else Modifier,
                                    )
                                }
                            }
                        }
                    }
                }
            }
            if (letters.size > 1) {
                // Calm M3: A to Z letters sit down the right edge in grey
                LazyColumn(
                    verticalArrangement = Arrangement.spacedBy(0.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    contentPadding = PaddingValues(top = 4.dp, bottom = 24.dp),
                    modifier = Modifier.width(LETTERS_WIDTH).fillMaxHeight(),
                ) {
                    items(letters, key = { it.first }) { (letter, index) ->
                        LetterWord(letter = letter, onClick = { scope.launch { gridState.scrollToItem(index) } })
                    }
                }
            }
        }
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
            title = "Watching",
            choices =
                WatchingFilter.entries.map { option ->
                    BenflixChoice(
                        label = option.label,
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

/** The covers need a moment to be drawn before the remote can go onto one */
private const val FIRST_COVER_MS = 120L

/** Calm M3: one quiet word in the grid's tool line; the remote turns it into a white pill with black words */
@Composable
private fun ToolWord(
    label: String,
    onClick: () -> Unit,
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
 * Calm M3: Search is a word with the search icon, not a box; it opens the same keyboard.
 * Ben 2026-12-10: scrolling onto Search with the remote must never pop the keyboard up. Until OK is pressed (or it is
 * tapped on a phone) Search is a plain button; only then does the typing box take its place and ask for the keyboard.
 * When the remote moves away from the box it turns back into the button.
 */
@Composable
private fun SearchWord(
    value: String,
    onValueChange: (String) -> Unit,
) {
    var focused by remember { mutableStateOf(false) }
    var editing by remember { mutableStateOf(false) }
    val boxFocus = remember { FocusRequester() }
    val keyboard = LocalSoftwareKeyboardController.current
    val shape = BenflixShapes.Pill
    val ink =
        if (focused) {
            BenflixColors.OnFocusFill
        } else if (value.isNotEmpty()) {
            BenflixColors.Text
        } else {
            BenflixColors.Soft
        }
    val width = if (focused || value.isNotEmpty()) 190.dp else 110.dp
    val words: @Composable (inner: @Composable () -> Unit) -> Unit = { inner ->
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
        ) {
            GlowfinIconImage(GlowfinIcon.SEARCH, color = ink, size = 15.dp)
            Box {
                if (value.isEmpty()) {
                    Text(
                        "Search",
                        color = ink,
                        fontSize = BenflixType.small,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                inner()
            }
        }
    }
    if (!editing) {
        Surface(
            onClick = { editing = true },
            shape = ClickableSurfaceDefaults.shape(shape),
            colors =
                ClickableSurfaceDefaults.colors(
                    containerColor = Color.Transparent,
                    focusedContainerColor = BenflixColors.FocusFill,
                    pressedContainerColor = BenflixColors.FocusFill,
                ),
            scale = ClickableSurfaceDefaults.scale(focusedScale = 1f),
            modifier =
                Modifier
                    .width(width)
                    .onFocusChanged { focused = it.isFocused },
        ) {
            words {
                if (value.isNotEmpty()) {
                    Text(
                        value,
                        color = ink,
                        fontFamily = BenflixFont,
                        fontSize = BenflixType.small,
                        fontWeight = FontWeight.Medium,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
        }
    } else {
        var hadFocus by remember { mutableStateOf(false) }
        BasicTextField(
            value = value,
            onValueChange = onValueChange,
            singleLine = true,
            textStyle = TextStyle(fontFamily = BenflixFont, color = ink, fontSize = BenflixType.small, fontWeight = FontWeight.Medium),
            cursorBrush = SolidColor(ink),
            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
            keyboardActions = KeyboardActions(onDone = { keyboard?.hide() }),
            modifier =
                Modifier
                    .width(width)
                    .focusRequester(boxFocus)
                    .onFocusChanged {
                        focused = it.isFocused
                        if (it.isFocused) {
                            hadFocus = true
                        } else if (hadFocus) {
                            // the remote (or a tap elsewhere) left the box: back to the quiet button
                            editing = false
                        }
                    }.background(if (focused) BenflixColors.FocusFill else Color.Transparent, shape),
            decorationBox = { inner -> words(inner) },
        )
        LaunchedEffect(Unit) {
            boxFocus.tryRequestFocus()
            keyboard?.show()
        }
    }
}

/** Calm M3: one letter down the right edge; the remote turns it white */
@Composable
private fun LetterWord(
    letter: String,
    onClick: () -> Unit,
) {
    Surface(
        onClick = onClick,
        shape = ClickableSurfaceDefaults.shape(BenflixShapes.Pill),
        colors =
            ClickableSurfaceDefaults.colors(
                containerColor = Color.Transparent,
                contentColor = BenflixColors.Soft,
                focusedContainerColor = BenflixColors.FocusFill,
                focusedContentColor = BenflixColors.OnFocusFill,
                pressedContainerColor = BenflixColors.FocusFill,
                pressedContentColor = BenflixColors.OnFocusFill,
            ),
        scale = ClickableSurfaceDefaults.scale(focusedScale = 1f),
        modifier = Modifier.size(LETTERS_WIDTH - 4.dp, 20.dp),
    ) {
        Box(contentAlignment = Alignment.Center, modifier = Modifier.fillMaxSize()) {
            Text(text = letter, fontSize = 11.sp, fontWeight = FontWeight.Medium, maxLines = 1)
        }
    }
}

/**
 * Calm M5 (Ben 2026-12-02): the box set the remote is on, with "3 movies · 2 watched", in one line above the grid.
 * Always the same height, so the grid never moves. No names under the covers.
 */
@Composable
private fun BoxSetLine(item: BaseItem?) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
        modifier = Modifier.fillMaxWidth().height(28.dp).padding(start = 4.dp),
    ) {
        if (item == null) return@Row
        Text(
            text = item.title.orEmpty(),
            color = BenflixColors.Text,
            fontSize = BenflixType.body,
            fontWeight = FontWeight.Medium,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f, fill = false),
        )
        boxSetCount(item)?.let {
            Text(text = it, color = BenflixColors.Soft, fontSize = BenflixType.small, maxLines = 1)
        }
    }
}

/**
 * Jellyfin feel G1 (Ben 2026-12-16): the cover the remote is on, by name, with its year, length and score, in one
 * line above the grid. Always the same height, so the grid never moves.
 */
@Composable
private fun LitTitleLine(lit: () -> BaseItem?) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
        modifier = Modifier.fillMaxWidth().height(28.dp).padding(start = 4.dp, end = 16.dp),
    ) {
        val item = lit() ?: return@Row
        Text(
            text = item.title.orEmpty(),
            color = BenflixColors.Text,
            fontSize = BenflixType.body,
            fontWeight = FontWeight.Medium,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f, fill = false),
        )
        val facts = remember(item.id) { litFacts(item) }
        if (facts.isNotBlank()) {
            Text(text = facts, color = BenflixColors.Soft, fontSize = BenflixType.small, maxLines = 1)
        }
    }
}

/** "2016 · 2h 4m · ★ 6.7" for the cover the remote is on (whatever of it is known) */
private fun litFacts(item: BaseItem): String {
    val d = item.data
    val length =
        d.runTimeTicks
            ?.takeIf { d.type == org.jellyfin.sdk.model.api.BaseItemKind.MOVIE && it > 0 }
            ?.let { lengthText(it.ticks) }
    val score = d.communityRating?.takeIf { it > 0f }?.let { "\u2605 %.1f".format(it) }
    return listOfNotNull(d.productionYear?.toString(), length, score).joinToString(" · ")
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

/** Calm M3: the A to Z letters down the right edge */
private val LETTERS_WIDTH = 26.dp

/** A For you row card's width on TVs */
private val BIG_CARD = 120.dp
