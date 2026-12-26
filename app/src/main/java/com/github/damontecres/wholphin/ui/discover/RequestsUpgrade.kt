package com.github.damontecres.wholphin.ui.discover

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.draggable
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
import androidx.compose.runtime.collectAsState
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
import com.github.damontecres.wholphin.ui.util.Surface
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
    // Ben 2026-12-23: a movie's label says its digital or disc day (or that it's a cinema day); no second date under it
    if (item.homeChecked) return null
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
    val shape = BenflixShapes.Panel
    Surface(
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
                    fontWeight = FontWeight.Medium,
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
        shape = ButtonDefaults.shape(BenflixShapes.Panel),
        border =
            com.github.damontecres.wholphin.ui.theme
                .glowfinButtonBorder(BenflixShapes.Panel),
        contentPadding = PaddingValues(horizontal = 14.dp, vertical = 6.dp),
        colors =
            ButtonDefaults.colors(
                // Redesign: greys and white, no red
                containerColor = Color.White,
                contentColor = Color.Black,
                focusedContainerColor = com.github.damontecres.wholphin.ui.theme.BenflixColors.FocusFill,
                focusedContentColor = com.github.damontecres.wholphin.ui.theme.BenflixColors.OnFocusFill,
            ),
        modifier = Modifier.benflixOuterFocusRing(BenflixShapes.Panel).height(36.dp),
        scale = ButtonDefaults.scale(focusedScale = 1f),
    ) {
        Text(text = "$label  ✕", fontSize = BenflixType.small, fontWeight = FontWeight.Medium)
    }
}

/**
 * Search box on the Requests page.
 *
 * Steady Search (Ben 2026-12-09): it's a button now. Tapping it opens the one search page (full screen, no tabs over
 * it), which finds movies, shows, anime, music, books and manga together. Every tab's own little search is gone.
 */
@Composable
fun RequestsSearchBox(
    @Suppress("UNUSED_PARAMETER") query: String,
    @Suppress("UNUSED_PARAMETER") onQuery: (String) -> Unit,
    modifier: Modifier = Modifier,
    @Suppress("UNUSED_PARAMETER") placeholder: String = "",
) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier =
            modifier
                .widthIn(max = 640.dp)
                .fillMaxWidth()
                .padding(horizontal = 16.dp)
                .height(48.dp)
                .clip(BenflixShapes.Card)
                .background(PANEL)
                .clickable(onClick = RequestsSearch::ask)
                .padding(horizontal = 16.dp),
    ) {
        Text(
            text = "Search everything you can ask for",
            color = BenflixColors.Muted,
            fontSize = BenflixType.body,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

/** Hold OK (or long-press) on a card: Ask for it, More info, Hide this */
@Composable
fun QuickMenuDialog(
    item: DiscoverItem,
    onDismiss: () -> Unit,
    onAsk: () -> Unit,
    onInfo: () -> Unit,
    /** Null where there's no list to hide it from (Search) */
    onHide: (() -> Unit)?,
    /** The show's seasons are being fetched for the season picker (TV panel only; bug batch 1, N4) */
    busy: Boolean = false,
) {
    // Bug batch 1 (N7): a title Ben couldn't find can't be asked for again, and the panel says so
    val cantFindKeys by com.github.damontecres.wholphin.services.CantFindBlocked.keys
        .collectAsState()
    val cantFind = item.requestKey() in cantFindKeys
    val canAsk = item.canAskFor() && !cantFind
    val isTv = rememberIsTv()
    // Find it or ask for it (Ben 2026-12-12): a TV gets the panel on the right, in every theme
    if (isTv) {
        AskSidePanel(item, canAsk, onDismiss, onAsk, onInfo, onHide, busy = busy, cantFind = cantFind)
        return
    }
    if (com.github.damontecres.wholphin.ui.theme.GlowfinTheme.calm || onHide == null) {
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
                    fontWeight = FontWeight.SemiBold,
                    color = Color.White,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
                if (canAsk) {
                    Button(onClick = onAsk, scale = ButtonDefaults.scale(focusedScale = 1f)) { Text("Ask for it") }
                }
                Button(onClick = onInfo, scale = ButtonDefaults.scale(focusedScale = 1f)) { Text("More info") }
                onHide?.let { hide ->
                    Button(onClick = hide, scale = ButtonDefaults.scale(focusedScale = 1f)) { Text("Hide this") }
                }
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
    onHide: (() -> Unit)?,
) {
    // Ben 2026-12-13: Ask for it / More info / Hide this did nothing on phones. The buttons are TV buttons that
    // only hear the remote; the app's own Dialog adds finger taps (touchTaps), the plain Compose one didn't. The
    // sheet also must not swallow the tap (a clickable on it did), so the dimmed page behind is its own layer.
    com.github.damontecres.wholphin.ui.touch.Dialog(
        onDismissRequest = onDismiss,
        properties =
            androidx.compose.ui.window
                .DialogProperties(usePlatformDefaultWidth = false),
    ) {
        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.BottomCenter) {
            // Tapping the dimmed page closes the sheet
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
            )
            var dragged by remember { androidx.compose.runtime.mutableFloatStateOf(0f) }
            Column(
                verticalArrangement = Arrangement.spacedBy(14.dp),
                modifier =
                    Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(topStart = 22.dp, topEnd = 22.dp))
                        .background(com.github.damontecres.wholphin.ui.theme.Glowfin.Deep)
                        // Swipe down to close; also keeps taps on the sheet from reaching the page behind
                        .draggable(
                            orientation = androidx.compose.foundation.gestures.Orientation.Vertical,
                            state =
                                androidx.compose.foundation.gestures.rememberDraggableState { delta ->
                                    dragged = (dragged + delta).coerceAtLeast(0f)
                                },
                            onDragStopped = {
                                if (dragged > 160f) onDismiss()
                                dragged = 0f
                            },
                        ).padding(start = 20.dp, end = 20.dp, top = 10.dp, bottom = 28.dp),
            ) {
                Box(
                    Modifier
                        .align(Alignment.CenterHorizontally)
                        .size(width = 36.dp, height = 4.dp)
                        .background(Color.White.copy(alpha = .3f), BenflixShapes.Small),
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
                    onHide?.let { hide ->
                        Button(onClick = hide, scale = ButtonDefaults.scale(focusedScale = 1f), modifier = Modifier.weight(1f)) {
                            Text("Hide this")
                        }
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
    val shape = BenflixShapes.Small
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
        fontWeight = FontWeight.SemiBold,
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
            Text("Say yes to all $count?", fontSize = BenflixType.rowName, fontWeight = FontWeight.SemiBold, color = Color.White)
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
