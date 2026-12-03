package com.github.damontecres.wholphin.ui.discover

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.tv.material3.ButtonDefaults
import androidx.tv.material3.Text
import coil3.compose.AsyncImage
import com.github.damontecres.wholphin.data.model.DiscoverItem
import com.github.damontecres.wholphin.data.model.SeerrAvailability
import com.github.damontecres.wholphin.data.model.SeerrItemType
import com.github.damontecres.wholphin.ui.components.BasicDialog
import com.github.damontecres.wholphin.ui.theme.BenflixColors
import com.github.damontecres.wholphin.ui.theme.BenflixShapes
import com.github.damontecres.wholphin.ui.theme.BenflixType
import com.github.damontecres.wholphin.ui.theme.Button
import com.github.damontecres.wholphin.ui.theme.benflixOuterFocusRing
import com.github.damontecres.wholphin.ui.theme.glowFocus
import com.github.damontecres.wholphin.ui.touch.rememberIsTv
import java.time.LocalDate
import java.time.Year
import java.time.format.DateTimeFormatter
import java.util.Locale

private val RED get() = BenflixColors.Text
private val PANEL = Color(0xFF18181C)
private val CHIP = Color(0xFF2C2C33)
private val MUTED = Color(0xFFA1A1AA)

/** Benflix Requests filters: decade */
enum class FindDecade(
    val label: String,
    val from: String?,
    val to: String?,
) {
    NEW("New this year", "${Year.now().value}-01-01", null),
    TENS("2010s", "2010-01-01", "2019-12-31"),
    NOUGHTS("2000s", "2000-01-01", "2009-12-31"),
    NINETIES("90s", "1990-01-01", "1999-12-31"),
    EIGHTIES("80s", "1980-01-01", "1989-12-31"),
    OLDER("Older", null, "1979-12-31"),
}

/** Benflix Requests filters: sort order (TMDB's names, which differ for movies and shows) */
enum class FindSort(
    val label: String,
    val movie: String,
    val tv: String,
) {
    POPULAR("Most popular", "popularity.desc", "popularity.desc"),
    RATED("Highest rated", "vote_average.desc", "vote_average.desc"),
    NEWEST("Newest", "primary_release_date.desc", "first_air_date.desc"),
    OLDEST("Oldest", "primary_release_date.asc", "first_air_date.asc"),
}

/** Benflix Requests filters: the language a title was made in */
enum class FindLanguage(
    val label: String,
    val code: String,
) {
    KOREAN("Korean", "ko"),
    JAPANESE("Japanese", "ja"),
    SPANISH("Spanish", "es"),
    FRENCH("French", "fr"),
    HINDI("Indian (Hindi)", "hi"),
    CHINESE("Chinese", "zh"),
    ITALIAN("Italian", "it"),
    GERMAN("German", "de"),
}

/** Everything picked in the Filters panel */
data class FindFilters(
    val genre: FindGenre? = null,
    val decade: FindDecade? = null,
    val minScore: Int? = null,
    val sort: FindSort? = null,
    val language: FindLanguage? = null,
) {
    /** More than a genre: show one list of results instead of the usual shelves */
    val narrowed: Boolean get() = decade != null || minScore != null || sort != null || language != null

    val isEmpty: Boolean get() = genre == null && !narrowed
}

/** "MOVIE-123", used to remember requested and hidden titles */
fun DiscoverItem.requestKey(): String = "${type.name}-$id"

/** Ages that count as family-friendly */
private val FAMILY_MOVIE = setOf("G", "PG", "PG-13", "U", "12", "12A")
private val FAMILY_TV = setOf("TV-Y", "TV-Y7", "TV-Y7-FV", "TV-G", "TV-PG")

/** An age rating and whether its tags look grown-up, for the Family-friendly switch */
data class ItemRating(
    val age: String?,
    val adultTags: Boolean,
) {
    fun familyFriendly(type: SeerrItemType): Boolean =
        !adultTags &&
            age != null &&
            (if (type == SeerrItemType.TV) age in FAMILY_TV else age in FAMILY_MOVIE)
}

private val COMING_DATE = DateTimeFormatter.ofPattern("MMM d", Locale.getDefault())

/** "DEC 18" for a Coming soon card, or "2027" when it's far away */
fun comingSoonNote(item: DiscoverItem): String? {
    val date = item.releaseDate ?: return null
    if (date.isBefore(LocalDate.now())) return null
    return if (date.year == LocalDate.now().year || date.isBefore(LocalDate.now().plusMonths(6))) {
        date.format(COMING_DATE).uppercase()
    } else {
        date.year.toString()
    }
}

@Composable
fun RequestsChip(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    /** A small aqua number after the words (Waiting for you) */
    count: Int? = null,
) {
    // Glowfin (R1): the chip you're on is filled with the glow, the others sit on the raised colour.
    // The remote gets the glow ring (no grow), like every other Glowfin button.
    val shape = RoundedCornerShape(20.dp)
    androidx.tv.material3.Surface(
        onClick = onClick,
        shape =
            androidx.tv.material3.ClickableSurfaceDefaults
                .shape(shape),
        colors =
            androidx.tv.material3.ClickableSurfaceDefaults.colors(
                containerColor = Color.Transparent,
                contentColor = if (selected) Color.White else com.github.damontecres.wholphin.ui.theme.Glowfin.Dim,
                focusedContainerColor = Color.Transparent,
                focusedContentColor = com.github.damontecres.wholphin.ui.theme.Glowfin.Text,
                pressedContainerColor = Color.Transparent,
            ),
        border =
            com.github.damontecres.wholphin.ui.nav
                .focusRing(shape),
        scale =
            androidx.tv.material3.ClickableSurfaceDefaults
                .scale(focusedScale = 1f),
        modifier =
            modifier
                .glowFocus(shape, spread = 8.dp)
                .height(40.dp),
    ) {
        androidx.compose.foundation.layout.Row(
            verticalAlignment = androidx.compose.ui.Alignment.CenterVertically,
            horizontalArrangement = androidx.compose.foundation.layout.Arrangement.Center,
            modifier =
                Modifier
                    .then(
                        if (selected) {
                            Modifier.background(com.github.damontecres.wholphin.ui.theme.Glowfin.GlowAcross, shape)
                        } else {
                            Modifier.background(com.github.damontecres.wholphin.ui.theme.Glowfin.Raise, shape)
                        },
                    ).fillMaxHeight()
                    .padding(horizontal = 16.dp),
        ) {
            Text(
                text = label,
                fontSize = BenflixType.body,
                fontWeight = if (selected) FontWeight.Bold else FontWeight.SemiBold,
                maxLines = 1,
                overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis,
            )
            if (count != null) {
                Text(
                    text = "  $count",
                    fontSize = BenflixType.body,
                    fontWeight = FontWeight.Bold,
                    color = if (selected) Color.White else com.github.damontecres.wholphin.ui.theme.Glowfin.Aqua,
                    maxLines = 1,
                )
            }
        }
    }
}

/** A chip for a filter that's on, with an X to take it off */
@Composable
fun ActiveFilterChip(
    label: String,
    onRemove: () -> Unit,
) {
    Button(
        onClick = onRemove,
        shape = ButtonDefaults.shape(RoundedCornerShape(20.dp)),
        border =
            com.github.damontecres.wholphin.ui.theme
                .glowfinButtonBorder(RoundedCornerShape(20.dp)),
        contentPadding = PaddingValues(horizontal = 14.dp, vertical = 6.dp),
        colors =
            ButtonDefaults.colors(
                // Redesign: greys and white, no red
                containerColor = Color.White,
                contentColor = Color.Black,
                focusedContainerColor = com.github.damontecres.wholphin.ui.theme.BenflixColors.FocusFill,
                focusedContentColor = com.github.damontecres.wholphin.ui.theme.BenflixColors.OnFocusFill,
            ),
        modifier = Modifier.benflixOuterFocusRing(RoundedCornerShape(20.dp)).height(36.dp),
        scale = ButtonDefaults.scale(focusedScale = 1f),
    ) {
        Text(text = "$label  ✕", fontSize = BenflixType.small, fontWeight = FontWeight.Bold)
    }
}

/** The Filters panel: pick several things together, then press Show */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun FiltersDialog(
    section: FindSection,
    current: FindFilters,
    onDismiss: () -> Unit,
    onApply: (FindFilters) -> Unit,
    showLanguage: Boolean,
) {
    var draft by remember(current) { mutableStateOf(current) }
    val genres =
        remember(section) {
            FindGenres.filter { if (section == FindSection.MOVIES) it.movieId != null else it.tvId != null }
        }
    BasicDialog(onDismissRequest = onDismiss) {
        Column(
            verticalArrangement = Arrangement.spacedBy(14.dp),
            modifier =
                Modifier
                    .widthIn(max = 720.dp)
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState())
                    .padding(24.dp),
        ) {
            Text("Filters", fontSize = BenflixType.rowName, fontWeight = FontWeight.Bold, color = Color.White)

            FilterGroup("Genre") {
                RequestsChip("Any", draft.genre == null, { draft = draft.copy(genre = null) })
                genres.forEach { g ->
                    RequestsChip(g.label, draft.genre == g, { draft = draft.copy(genre = if (draft.genre == g) null else g) })
                }
            }
            FilterGroup("When") {
                RequestsChip("Any", draft.decade == null, { draft = draft.copy(decade = null) })
                FindDecade.entries.forEach { d ->
                    RequestsChip(d.label, draft.decade == d, { draft = draft.copy(decade = if (draft.decade == d) null else d) })
                }
            }
            FilterGroup("Score at least") {
                RequestsChip("Any", draft.minScore == null, { draft = draft.copy(minScore = null) })
                listOf(6, 7, 8).forEach { score ->
                    RequestsChip("$score+", draft.minScore == score, {
                        draft = draft.copy(minScore = if (draft.minScore == score) null else score)
                    })
                }
            }
            FilterGroup("Sort by") {
                FindSort.entries.forEach { sort ->
                    val picked = (draft.sort ?: FindSort.POPULAR) == sort
                    RequestsChip(sort.label, picked, { draft = draft.copy(sort = sort.takeIf { it != FindSort.POPULAR }) })
                }
            }
            if (showLanguage) {
                FilterGroup("Made in") {
                    RequestsChip("Any language", draft.language == null, { draft = draft.copy(language = null) })
                    FindLanguage.entries.forEach { lang ->
                        RequestsChip(lang.label, draft.language == lang, {
                            draft = draft.copy(language = if (draft.language == lang) null else lang)
                        })
                    }
                }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp), modifier = Modifier.padding(top = 6.dp)) {
                Button(onClick = { onApply(draft) }, scale = ButtonDefaults.scale(focusedScale = 1f)) { Text("Show") }
                Button(onClick = { onApply(FindFilters()) }, scale = ButtonDefaults.scale(focusedScale = 1f)) { Text("Clear all") }
                Button(onClick = onDismiss, scale = ButtonDefaults.scale(focusedScale = 1f)) { Text("Cancel") }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun FilterGroup(
    title: String,
    content: @Composable () -> Unit,
) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(title, fontSize = BenflixType.body, fontWeight = FontWeight.Bold, color = MUTED)
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            content()
        }
    }
}

/**
 * Search box on the Requests page.
 *
 * Phones type as soon as you tap it. On TV it can be passed over with the remote without the keyboard
 * popping up: press OK on it to start typing, Back to put the keyboard away.
 */
@Composable
fun RequestsSearchBox(
    query: String,
    onQuery: (String) -> Unit,
    modifier: Modifier = Modifier,
    placeholder: String = "Search any movie or show to ask for",
) {
    val isTv = rememberIsTv()
    val keyboardController = LocalSoftwareKeyboardController.current
    var typing by remember { mutableStateOf(false) }
    var focused by remember { mutableStateOf(false) }
    BackHandler(isTv && focused && typing) {
        typing = false
        keyboardController?.hide()
    }
    OutlinedTextField(
        value = query,
        onValueChange = {
            typing = true
            onQuery(it)
        },
        singleLine = true,
        readOnly = isTv && !typing,
        placeholder = { androidx.compose.material3.Text(placeholder) },
        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
        keyboardActions = KeyboardActions(onSearch = { keyboardController?.hide() }),
        colors =
            OutlinedTextFieldDefaults.colors(
                focusedTextColor = Color.White,
                unfocusedTextColor = Color.White,
                focusedBorderColor = Color.White,
                unfocusedBorderColor = Color(0xFF3F3F46),
                focusedContainerColor = PANEL,
                unfocusedContainerColor = PANEL,
                cursorColor = RED,
            ),
        shape = BenflixShapes.Card,
        modifier =
            modifier
                .widthIn(max = 640.dp)
                .fillMaxWidth()
                .padding(horizontal = 16.dp)
                .onFocusChanged {
                    focused = it.isFocused
                    if (!it.isFocused) typing = false
                }.onPreviewKeyEvent { event ->
                    val ok = event.key == Key.DirectionCenter || event.key == Key.Enter
                    if (isTv && ok && !typing && event.type == KeyEventType.KeyUp) {
                        typing = true
                        keyboardController?.show()
                        true
                    } else {
                        false
                    }
                },
    )
}

/** Hold OK (or long-press) on a card: Ask for it, More info, Hide this */
@Composable
fun QuickMenuDialog(
    item: DiscoverItem,
    onDismiss: () -> Unit,
    onAsk: () -> Unit,
    onInfo: () -> Unit,
    onHide: () -> Unit,
) {
    val canAsk = item.availability == SeerrAvailability.UNKNOWN || item.availability == SeerrAvailability.DELETED
    if (com.github.damontecres.wholphin.ui.theme.GlowfinTheme.calm &&
        !com.github.damontecres.wholphin.ui.touch
            .rememberIsTv()
    ) {
        CalmAskSheet(item, canAsk, onDismiss, onAsk, onInfo, onHide)
        return
    }
    BasicDialog(onDismissRequest = onDismiss) {
        Row(
            horizontalArrangement = Arrangement.spacedBy(18.dp),
            verticalAlignment = Alignment.CenterVertically,
            modifier =
                Modifier
                    .widthIn(max = 560.dp)
                    .padding(22.dp),
        ) {
            AsyncImage(
                model = item.posterUrl,
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier =
                    Modifier
                        .width(96.dp)
                        .height(144.dp)
                        .clip(BenflixShapes.Card)
                        .background(CHIP),
            )
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(
                    text = item.title.orEmpty(),
                    fontSize = BenflixType.rowName,
                    fontWeight = FontWeight.Bold,
                    color = Color.White,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
                if (canAsk) {
                    Button(onClick = onAsk, scale = ButtonDefaults.scale(focusedScale = 1f)) { Text("Ask for it") }
                }
                Button(onClick = onInfo, scale = ButtonDefaults.scale(focusedScale = 1f)) { Text("More info") }
                Button(onClick = onHide, scale = ButtonDefaults.scale(focusedScale = 1f)) { Text("Hide this") }
            }
        }
    }
}

/**
 * Calm R14 (Ben 2026-12-02): on a phone, tapping a cover brings up a sheet from the bottom: the cover, name, year and
 * story, then Ask for it (one tap), More info and Hide this. Tap outside or Back closes it.
 */
@Composable
private fun CalmAskSheet(
    item: DiscoverItem,
    canAsk: Boolean,
    onDismiss: () -> Unit,
    onAsk: () -> Unit,
    onInfo: () -> Unit,
    onHide: () -> Unit,
) {
    androidx.compose.ui.window.Dialog(
        onDismissRequest = onDismiss,
        properties =
            androidx.compose.ui.window
                .DialogProperties(usePlatformDefaultWidth = false),
    ) {
        Box(
            Modifier
                .fillMaxSize()
                .clickable(
                    interactionSource =
                        remember {
                            androidx.compose.foundation.interaction
                                .MutableInteractionSource()
                        },
                    indication = null,
                    onClick = onDismiss,
                ),
            contentAlignment = Alignment.BottomCenter,
        ) {
            Column(
                verticalArrangement = Arrangement.spacedBy(14.dp),
                modifier =
                    Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(topStart = 22.dp, topEnd = 22.dp))
                        .background(com.github.damontecres.wholphin.ui.theme.Glowfin.Deep)
                        .clickable(
                            interactionSource =
                                remember {
                                    androidx.compose.foundation.interaction
                                        .MutableInteractionSource()
                                },
                            indication = null,
                            onClick = {},
                        ).padding(start = 20.dp, end = 20.dp, top = 10.dp, bottom = 28.dp),
            ) {
                Box(
                    Modifier
                        .align(Alignment.CenterHorizontally)
                        .size(width = 36.dp, height = 4.dp)
                        .background(Color.White.copy(alpha = .3f), RoundedCornerShape(2.dp)),
                )
                Row(horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                    AsyncImage(
                        model = item.posterUrl,
                        contentDescription = null,
                        contentScale = ContentScale.Crop,
                        modifier =
                            Modifier
                                .width(80.dp)
                                .height(120.dp)
                                .clip(BenflixShapes.Card)
                                .background(CHIP),
                    )
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.weight(1f)) {
                        Text(
                            text = item.title.orEmpty(),
                            fontSize = BenflixType.rowName,
                            fontWeight = FontWeight.SemiBold,
                            color = Color.White,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                        )
                        item.releaseDate?.year?.let {
                            Text(
                                it.toString(),
                                fontSize = BenflixType.small,
                                color = com.github.damontecres.wholphin.ui.theme.BenflixColors.Soft,
                            )
                        }
                        item.overview?.takeIf { it.isNotBlank() }?.let {
                            Text(
                                it,
                                fontSize = BenflixType.small,
                                color = com.github.damontecres.wholphin.ui.theme.BenflixColors.Soft,
                                maxLines = 4,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                    }
                }
                if (canAsk) {
                    Button(onClick = onAsk, scale = ButtonDefaults.scale(focusedScale = 1f), modifier = Modifier.fillMaxWidth()) {
                        Text("Ask for it")
                    }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    Button(onClick = onInfo, scale = ButtonDefaults.scale(focusedScale = 1f), modifier = Modifier.weight(1f)) {
                        Text("More info")
                    }
                    Button(onClick = onHide, scale = ButtonDefaults.scale(focusedScale = 1f), modifier = Modifier.weight(1f)) {
                        Text("Hide this")
                    }
                }
            }
        }
    }
}

/**
 * Glowfin R1 (Ben 2026-11-18): Your requests says where an ask is in plain words (the pill above), with one
 * thin violet > aqua bar under it that fills as it goes: asked, said yes, downloading (with its %), ready.
 */
@Composable
fun RequestSteps(
    approved: Boolean,
    downloading: Boolean,
    percent: Int?,
    ready: Boolean,
    declined: Boolean,
) {
    if (declined) return
    val fill =
        when {
            ready -> 1f
            downloading -> 0.45f + 0.5f * ((percent ?: 0).coerceIn(0, 100) / 100f)
            approved -> 0.35f
            else -> 0.12f
        }
    val shape = RoundedCornerShape(2.dp)
    Box(
        Modifier
            .padding(top = 2.dp)
            .widthIn(max = 320.dp)
            .fillMaxWidth()
            .height(4.dp)
            .clip(shape)
            .background(com.github.damontecres.wholphin.ui.theme.Glowfin.Line),
    ) {
        Box(
            Modifier
                .fillMaxWidth(fill)
                .height(4.dp)
                .background(com.github.damontecres.wholphin.ui.theme.Glowfin.GlowAcross, shape),
        )
    }
}

/** A heading between groups in the request lists */
@Composable
fun RequestGroupTitle(
    text: String,
    count: Int,
) {
    Text(
        text = "$text  ($count)",
        fontSize = BenflixType.lead,
        fontWeight = FontWeight.Bold,
        color = Color.White,
        modifier = Modifier.padding(top = 12.dp, bottom = 2.dp),
    )
}

/** "Are you sure?" before approving every waiting request */
@Composable
fun ApproveAllDialog(
    count: Int,
    onDismiss: () -> Unit,
    onConfirm: () -> Unit,
) {
    BasicDialog(onDismissRequest = onDismiss) {
        Column(
            verticalArrangement = Arrangement.spacedBy(16.dp),
            modifier =
                Modifier
                    .widthIn(max = 460.dp)
                    .padding(24.dp),
        ) {
            Text("Say yes to all $count?", fontSize = BenflixType.rowName, fontWeight = FontWeight.Bold, color = Color.White)
            Text(
                "Everything waiting for you gets a yes and starts downloading.",
                fontSize = BenflixType.body,
                color = MUTED,
            )
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                Button(onClick = onConfirm, scale = ButtonDefaults.scale(focusedScale = 1f)) { Text("Yes to all") }
                Button(onClick = onDismiss, scale = ButtonDefaults.scale(focusedScale = 1f)) { Text("Cancel") }
            }
        }
    }
}

/** One season in the season picker */
data class PickableSeason(
    val number: Int,
    val name: String,
    val episodes: Int?,
    // Already on Benflix, downloading or asked for
    val taken: Boolean,
)

/** A show and its seasons, waiting for the person to pick which ones to ask for */
data class SeasonPick(
    val item: DiscoverItem,
    val seasons: List<PickableSeason>,
)

/** Pick which seasons of a show to ask for */
@Composable
fun SeasonPickDialog(
    pick: SeasonPick,
    onDismiss: () -> Unit,
    onAsk: (List<Int>) -> Unit,
) {
    val open = remember(pick) { pick.seasons.filter { !it.taken }.map { it.number } }
    var chosen by remember(pick) { mutableStateOf(setOf<Int>()) }
    BasicDialog(onDismissRequest = onDismiss) {
        Column(
            verticalArrangement = Arrangement.spacedBy(12.dp),
            modifier =
                Modifier
                    .widthIn(max = 460.dp)
                    .fillMaxWidth()
                    .padding(22.dp),
        ) {
            Text(
                text = pick.item.title.orEmpty(),
                fontSize = BenflixType.rowName,
                fontWeight = FontWeight.Bold,
                color = Color.White,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
            Text("Pick the seasons you want", fontSize = BenflixType.body, color = MUTED)
            if (open.size > 1) {
                val all = chosen.containsAll(open)
                Button(onClick = { chosen = if (all) emptySet() else open.toSet() }, scale = ButtonDefaults.scale(focusedScale = 1f)) {
                    Text(if (all) "Clear all" else "All seasons (${open.size})", maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
            }
            Column(
                verticalArrangement = Arrangement.spacedBy(8.dp),
                modifier =
                    Modifier
                        .heightIn(max = 300.dp)
                        .verticalScroll(rememberScrollState()),
            ) {
                pick.seasons.forEach { season ->
                    val picked = season.number in chosen
                    Button(
                        onClick = { chosen = if (picked) chosen - season.number else chosen + season.number },
                        enabled = !season.taken,
                        modifier = Modifier.fillMaxWidth(),
                        scale = ButtonDefaults.scale(focusedScale = 1f),
                    ) {
                        val extra =
                            when {
                                season.taken -> "already asked for or on Glowfin"
                                season.episodes != null && season.episodes > 0 -> "${season.episodes} episodes"
                                else -> null
                            }
                        Text(
                            text = listOfNotNull((if (picked) "✓  " else "") + season.name, extra).joinToString("  ·  "),
                            fontWeight = if (picked) FontWeight.Bold else FontWeight.Normal,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                Button(
                    onClick = { onAsk(chosen.sorted()) },
                    enabled = chosen.isNotEmpty(),
                    scale = ButtonDefaults.scale(focusedScale = 1f),
                ) {
                    Text(
                        when (chosen.size) {
                            0 -> "Ask"
                            1 -> "Ask for 1 season"
                            else -> "Ask for ${chosen.size} seasons"
                        },
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                Button(onClick = onDismiss, scale = ButtonDefaults.scale(focusedScale = 1f)) {
                    Text("Cancel", maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
            }
        }
    }
}
