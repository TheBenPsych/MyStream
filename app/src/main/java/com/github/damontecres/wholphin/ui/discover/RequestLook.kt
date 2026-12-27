package com.github.damontecres.wholphin.ui.discover

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.focusGroup
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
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
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.focusRestorer
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.coerceAtLeast
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.DialogProperties
import androidx.tv.material3.ClickableSurfaceDefaults
import androidx.tv.material3.Text
import com.github.damontecres.wholphin.data.model.DiscoverItem
import com.github.damontecres.wholphin.data.model.SeerrAvailability
import com.github.damontecres.wholphin.data.model.SeerrItemType
import com.github.damontecres.wholphin.ui.detail.title.ScoreIcons
import com.github.damontecres.wholphin.ui.detail.title.StripPart
import com.github.damontecres.wholphin.ui.door.DoorTab
import com.github.damontecres.wholphin.ui.door.TAB_PAD
import com.github.damontecres.wholphin.ui.main.TopWords
import com.github.damontecres.wholphin.ui.nav.tabLineDown
import com.github.damontecres.wholphin.ui.preferences.GlowfinSettingRow
import com.github.damontecres.wholphin.ui.theme.BenflixColors
import com.github.damontecres.wholphin.ui.theme.BenflixShapes
import com.github.damontecres.wholphin.ui.theme.BenflixSpace
import com.github.damontecres.wholphin.ui.theme.BenflixType
import com.github.damontecres.wholphin.ui.theme.Glowfin
import com.github.damontecres.wholphin.ui.theme.GlowfinDisplayFont
import com.github.damontecres.wholphin.ui.theme.GlowfinTheme
import com.github.damontecres.wholphin.ui.touch.Dialog
import com.github.damontecres.wholphin.ui.touch.rememberIsTv
import com.github.damontecres.wholphin.ui.tryRequestFocus
import com.github.damontecres.wholphin.ui.util.Surface
import com.github.damontecres.wholphin.ui.util.items
import com.github.damontecres.wholphin.ui.util.itemsIndexed
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.util.Locale

/*
 * Glowfin new look, Requests (Ben approved 2026-11-22, every tab YES). Drawn for the TCL TVs first:
 * - the tabs are see-through pills in the header's own row, then a round Search pill, a round Filters pill and,
 *   for Ben, the yellow Waiting pill with its number
 * - Movies and Shows land straight on a row; the top only describes the cover you're on: its art fills the page,
 *   the name, a facts line, a coloured status tag, a 2-line story and what OK does
 * - covers already asked for get a small coloured dot (amber waiting, aqua on its way, green here, red couldn't find)
 * - Filters open in one right-hand panel instead of chip rows at the bottom
 * Nothing grows and nothing blurs, so it stays smooth on the weak TCL TVs.
 */

/** The kinds of status tag, each with its own colour */
enum class RqTagKind(
    private val loud: Color,
    private val quiet: Color,
) {
    /** Not on Glowfin yet, nobody asked */
    NOT_YET(Color(0xFFF2B33D), CALM_YELLOW),

    /** Asked, waiting for Ben's yes */
    WAITING(Color(0xFFF2B33D), Color.White),

    /** Ben said yes, Tower is getting it */
    ON_WAY(Glowfin.Aqua, Glowfin.Aqua),

    /** Not out yet */
    OUT_LATER(Glowfin.Violet, CALM_GREY),

    /** On Glowfin, but a show is missing episodes, or Ben couldn't find it */
    PROBLEM(Color(0xFFFF6B6B), CALM_RED_ORANGE),

    /** On Glowfin */
    HERE(Color(0xFF57D68D), Color.White),
    ;

    /** Calm R2 (Ben 2026-12-02): yellow not on Glowfin, white asked, aqua on its way, grey out later, red-orange couldn't find */
    val dot: Color get() = if (GlowfinTheme.calm) quiet else loud
}

/** Calm R2 colours: only two colours ever (yellow and red-orange), aqua is only for on its way */
internal val CALM_YELLOW = Color(0xFFF2B33D)
internal val CALM_RED_ORANGE = Color(0xFFFF7A45)
internal val CALM_GREY = Color(0xFF8A8F98)

/** A coloured status tag: its kind and words ("On its way · asked by Mia 2 days ago") */
data class RqTag(
    val kind: RqTagKind,
    val words: String,
)

private val OUT_DATE = DateTimeFormatter.ofPattern("MMM d", Locale.getDefault())
private val FAR_DATE = DateTimeFormatter.ofPattern("MMM ''yy", Locale.getDefault())

/**
 * The status tag for a cover. [askedBy] is "Mia 2 days ago" when the ask is known on this device,
 * [cantFind] = Ben looked but couldn't find it.
 */
fun DiscoverItem.rqTag(
    isAdmin: Boolean,
    cantFind: Boolean,
    askedBy: String?,
): RqTag {
    val by = askedBy?.let { " · asked by $it" }.orEmpty()
    val wait = notOut()
    return when {
        cantFind && availability != SeerrAvailability.AVAILABLE -> {
            RqTag(RqTagKind.PROBLEM, "Ben couldn't find it yet")
        }

        // New seasons for shows you watch: "Season 4 is out" (the show itself is on Glowfin)
        newSeasonOut() -> {
            RqTag(RqTagKind.NOT_YET, subtitle.orEmpty())
        }

        availability == SeerrAvailability.AVAILABLE -> {
            RqTag(RqTagKind.HERE, "On Glowfin")
        }

        availability == SeerrAvailability.PARTIALLY_AVAILABLE -> {
            RqTag(RqTagKind.PROBLEM, if (type == SeerrItemType.TV) "Missing episodes" else "Partly on Glowfin")
        }

        availability == SeerrAvailability.PENDING -> {
            RqTag(RqTagKind.WAITING, (if (isAdmin) "Waiting for you" else "Waiting for Ben") + by)
        }

        availability == SeerrAvailability.PROCESSING && wait is NotOut.Out -> {
            RqTag(RqTagKind.OUT_LATER, "Out ${wait.day.format(OUT_DATE)} · Glowfin gets it then$by")
        }

        availability == SeerrAvailability.PROCESSING && wait != null -> {
            RqTag(RqTagKind.OUT_LATER, "${wait.words()} · Glowfin gets it when it's out at home$by")
        }

        availability == SeerrAvailability.PROCESSING -> {
            RqTag(RqTagKind.ON_WAY, "On its way$by")
        }

        wait != null -> {
            RqTag(RqTagKind.OUT_LATER, wait.words() + if (wait is NotOut.InCinemas) " · Not out at home yet" else "")
        }

        else -> {
            RqTag(RqTagKind.NOT_YET, "Not on Glowfin yet")
        }
    }
}

/** "Out Mar 14", "In cinemas Mar 14, 2027", "In cinemas" or "No date yet", for the words at the top */
private fun NotOut.words(): String {
    fun day(date: LocalDate) = date.format(OUT_DATE) + if (date.year != LocalDate.now().year) ", ${date.year}" else ""
    return when (this) {
        is NotOut.Out -> "Out ${day(day)}"
        is NotOut.Cinemas -> "In cinemas ${day(day)}"
        NotOut.InCinemas -> "In cinemas"
        NotOut.NoDate -> "No date yet"
    }
}

/** A show on the New seasons row whose newer season nobody has asked for yet */
private fun DiscoverItem.newSeasonOut(): Boolean =
    type == SeerrItemType.TV &&
        availability != SeerrAvailability.PENDING &&
        availability != SeerrAvailability.PROCESSING &&
        subtitle?.let { it.endsWith(" is out") || it.endsWith(" are out") } == true

/**
 * Ben 2026-12-08 ("the dots are still confusing", approved words-not-dots page): a cover in a Requests row carries
 * a short word instead of a coloured dot, and only when something is already happening. No label = not on Glowfin
 * yet, you can ask for it. Things already on Glowfin are left out of the rows.
 */
data class RqLabel(
    val words: String,
    val color: Color,
)

/** Who is looking: Ben (the admin) sees "Needs your OK" where everyone else sees "Asked" */
object RqViewer {
    @Volatile
    var admin: Boolean = false
}

object RqLabels {
    val asked: RqLabel get() = RqLabel(if (RqViewer.admin) "Needs your OK" else "Asked", Color.White)
    val coming = RqLabel("Coming", Glowfin.Aqua)
    val someHere = RqLabel("Some here", CALM_YELLOW)
    val cantFind = RqLabel("Can't find", CALM_RED_ORANGE)
    val stuck = RqLabel("Stuck", CALM_RED_ORANGE)
    val turnedDown = RqLabel("Turned down", LABEL_GREY)

    /** Ben 2026-12-08: adults-only titles say "Adult" in the same top-left spot (see [isAdultAge]) */
    val adult = RqLabel("Adult", ADULT_RED)

    fun out(date: LocalDate) =
        RqLabel(
            "Out ${date.format(OUT_DATE)}" + if (date.year != LocalDate.now().year) " '${date.year % 100}" else "",
            LABEL_GREY,
        )

    /** Ben 2026-12-23: only a digital or disc release counts as out, so a movie in cinemas says so instead of "Out" */
    val inCinemas = RqLabel("In cinemas", LABEL_GREY)
    val noDate = RqLabel("No date yet", LABEL_GREY)

    /** "Out Jan '27", when the day itself isn't known */
    internal fun words(text: String) = RqLabel(text, LABEL_GREY)

    /** "Cinemas Mar 14", or "Cinemas Mar '28" when it's far off (all of it has to fit on a cover) */
    fun cinemas(date: LocalDate) =
        RqLabel(
            "Cinemas " +
                if (date.isBefore(LocalDate.now().plusDays(300))) date.format(OUT_DATE) else date.format(FAR_DATE),
            LABEL_GREY,
        )

    internal fun of(wait: NotOut): RqLabel =
        when (wait) {
            is NotOut.Out -> out(wait.day)
            is NotOut.Cinemas -> cinemas(wait.day)
            NotOut.InCinemas -> inCinemas
            NotOut.NoDate -> noDate
        }
}

/** A light grey that still reads on a black label */
internal val LABEL_GREY = Color(0xFFC3C9CD)

/** The Adult label's red, light enough to read on black */
internal val ADULT_RED = Color(0xFFFF6B6B)

/**
 * A cover's top-left labels, one under the other: the status word (Asked, Coming...) and, for adults-only titles,
 * "Adult" (Ben 2026-12-08: "The card should have one labeled Adult in the same area we put the other tags")
 */
@Composable
fun RqCoverLabels(
    label: RqLabel?,
    adult: Boolean,
    modifier: Modifier = Modifier,
) {
    if (label == null && !adult) return
    Column(
        verticalArrangement = Arrangement.spacedBy(4.dp),
        modifier = modifier,
    ) {
        label?.let { RqCoverLabel(it) }
        if (adult) RqCoverLabel(RqLabels.adult)
    }
}

/** The word on a Movies / Shows cover, or null for no label */
fun DiscoverItem.rqLabel(cantFind: Boolean): RqLabel? {
    val wait = notOut()
    return when {
        cantFind && availability != SeerrAvailability.AVAILABLE -> RqLabels.cantFind
        newSeasonOut() -> null
        availability == SeerrAvailability.AVAILABLE -> null
        availability == SeerrAvailability.PARTIALLY_AVAILABLE -> if (type == SeerrItemType.TV) RqLabels.someHere else null
        availability == SeerrAvailability.PENDING -> RqLabels.asked
        availability == SeerrAvailability.PROCESSING && wait is NotOut.Out -> RqLabels.out(wait.day)
        availability == SeerrAvailability.PROCESSING -> RqLabels.coming
        wait != null -> RqLabels.of(wait)
        else -> null
    }
}

/** The label at a cover's top left: a black tag with the word and a thin edge in its colour */
@Composable
fun RqCoverLabel(
    label: RqLabel,
    modifier: Modifier = Modifier,
) {
    val shape = BenflixShapes.Small
    Text(
        text = label.words,
        color = label.color,
        fontSize = BenflixType.tag,
        fontWeight = FontWeight.Medium,
        maxLines = 1,
        softWrap = false,
        overflow = TextOverflow.Ellipsis,
        modifier =
            modifier
                .background(Color.Black.copy(alpha = .86f), shape)
                .border(1.dp, label.color.copy(alpha = .85f), shape)
                .padding(horizontal = 7.dp, vertical = 2.dp),
    )
}

/** The status tag: a see-through pill in its colour, with a dot and the words */
@Composable
fun RqStatusTag(
    tag: RqTag,
    modifier: Modifier = Modifier,
) {
    val shape = BenflixShapes.Pill
    val color = tag.kind.dot
    if (GlowfinTheme.calm) {
        // Calm R2: the words on the top line with the same dot, no pill or border
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(7.dp),
            modifier = modifier,
        ) {
            // Ben 2026-12-08: words only, no dot; the word takes the label's colour (asked white, coming aqua...)
            Text(
                text = tag.words,
                color =
                    when (tag.kind) {
                        RqTagKind.NOT_YET, RqTagKind.HERE -> BenflixColors.Soft
                        RqTagKind.OUT_LATER -> LABEL_GREY
                        RqTagKind.PROBLEM -> if (tag.words.startsWith("Missing")) CALM_YELLOW else CALM_RED_ORANGE
                        else -> color
                    },
                fontSize = BenflixType.tag,
                fontWeight = FontWeight.Medium,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        return
    }
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp),
        modifier =
            modifier
                .background(Glowfin.Ink.copy(alpha = .55f), shape)
                .background(color.copy(alpha = .18f), shape)
                .border(1.dp, color.copy(alpha = .65f), shape)
                .padding(horizontal = 9.dp, vertical = 2.dp),
    ) {
        Box(Modifier.size(6.dp).background(color, CircleShape))
        Text(
            text = tag.words,
            color = lerpWhite(color),
            fontSize = BenflixType.tag,
            fontWeight = FontWeight.Medium,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

/** The tag's words: its colour, made very light so it reads on any art */
private fun lerpWhite(c: Color): Color =
    Color(
        red = c.red + (1f - c.red) * .72f,
        green = c.green + (1f - c.green) * .72f,
        blue =
            c.blue + (1f - c.blue) * .72f,
    )

/** The small coloured dot at a cover's top right, with a dark edge so it shows on any poster */
@Composable
fun RqCoverDot(
    color: Color,
    modifier: Modifier = Modifier,
    size: androidx.compose.ui.unit.Dp? = null,
) {
    if (GlowfinTheme.calm) {
        // Calm R2A: one bigger dot with a black ring, readable from the couch
        Box(
            modifier
                .size(size ?: 17.dp)
                .background(Color.Black, CircleShape)
                .padding(if (size != null) 2.dp else 3.dp)
                .background(color, CircleShape),
        )
        return
    }
    Box(
        modifier
            .size(14.dp)
            .background(Glowfin.Ink.copy(alpha = .8f), CircleShape)
            .padding(2.dp)
            .background(color, CircleShape),
    )
}

/**
 * The words at the top about the cover you're on: the name, "Movie · 2014 · PG-13", the coloured status tag,
 * a 2-line story and what OK does
 */
@Composable
internal fun RequestTopWords(
    item: DiscoverItem,
    tag: RqTag,
    age: String?,
    modifier: Modifier = Modifier,
    scores: String? = null,
    /** Where it is, when it has been asked for */
    where: AskWhere? = null,
) {
    val scoreParts = remember(scores) { requestScoreParts(scores) }
    val adultFlags by com.github.damontecres.wholphin.ui.detail.discover.AdultContentFlags.flagged
        .collectAsState()
    val facts =
        listOfNotNull(
            when (item.type) {
                SeerrItemType.MOVIE -> if (item.isAnime) "Anime movie" else "Movie"
                SeerrItemType.TV -> if (item.isAnime) "Anime" else "Show"
                else -> null
            },
            item.releaseDate?.year?.toString(),
            age,
        ).joinToString(" · ")
    RequestTopText(
        title = item.title.orEmpty(),
        facts = facts,
        // Ben 2026-12-08: adults-only titles say "Adult" next to where they are
        tags =
            if (
                com.github.damontecres.wholphin.ui.detail.discover
                    .isAdultAge(age) ||
                item.requestKey() in adultFlags
            ) {
                listOfNotNull(RqTag(RqTagKind.PROBLEM, "Adult"), tag.takeIf { where == null })
            } else {
                listOfNotNull(tag.takeIf { where == null })
            },
        where = where,
        story = item.overview,
        modifier = modifier,
        scores = scoreParts,
    )
}

/** The top words themselves, for any kind of cover: the same as Home's, with where an ask is as a line of light */
@Composable
internal fun RequestTopText(
    title: String,
    facts: String,
    tags: List<RqTag>,
    story: String?,
    modifier: Modifier = Modifier,
    scores: List<StripPart> = emptyList(),
    /** Where it is, when it has been asked for */
    where: AskWhere? = null,
) {
    TopWords(
        name = title,
        facts = facts,
        story = story,
        storyLines = if (where == null) 3 else 2,
        modifier = modifier,
        scores = { if (scores.isNotEmpty()) ScoreIcons(rating = null, scores = scores) },
        note = {
            Column(Modifier.padding(top = 4.dp)) {
                if (tags.isNotEmpty()) {
                    Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) { tags.forEach { RqStatusTag(it) } }
                }
                where?.let { AskNow(it) }
            }
        },
    )
}

/** What the top says about one of your own asks */
@Composable
internal fun AskTopWords(
    card: AskCard,
    modifier: Modifier,
) = RequestTopText(card.title, card.facts, emptyList(), card.story, modifier, where = card.where)

/** "IMDb 7.4 · 🍅 91%" from Tower, as score parts for [ScoreIcons] */
fun requestScoreParts(scores: String?): List<StripPart> =
    scores
        ?.split(" · ")
        ?.mapNotNull { part ->
            when {
                part.startsWith("IMDb ") -> StripPart("imdb", part.removePrefix("IMDb ").trim())
                part.startsWith("🍅 ") -> StripPart("rotten", part.removePrefix("🍅 ").trim())
                else -> null
            }
        }.orEmpty()

/*
 * The pills along the top: the tabs, a little gap, then the round Search and Filters pills and Ben's yellow
 * Waiting pill. On TV they sit in the header's own row; phones get them as one sideways row under the header.
 */

/** The top pills press these, and the tab that's showing answers (like [RequestsSearch]) */
internal object RequestsFilters {
    private val _presses = MutableStateFlow(0)
    val presses: StateFlow<Int> = _presses

    fun ask() {
        _presses.value += 1
    }
}

/** Runs [open] when Filters on the top pills is pressed while this tab is showing */
@Composable
internal fun OnRequestsFilters(open: () -> Unit) {
    val presses by RequestsFilters.presses.collectAsState()
    val seen = remember { RequestsFilters.presses.value }
    LaunchedEffect(presses) {
        if (presses != seen) open()
    }
}

@Composable
internal fun RequestsPillBar(
    tabs: List<String>,
    selected: Int,
    onTab: (Int) -> Unit,
    showFilters: Boolean,
    waitingCount: Int?,
    onWaiting: () -> Unit,
    wide: Boolean,
    modifier: Modifier = Modifier,
    /** Where Down goes from the bar's last line: the tab's page (the tab bar rule, see [tabLineDown]) */
    down: FocusRequester? = null,
) {
    val picked = remember(tabs.size) { List(tabs.size) { FocusRequester() } }
    val waiting = waitingCount?.takeIf { it > 0 }
    if (GlowfinTheme.calm && !wide) {
        CalmPhoneBar(tabs, selected, onTab, showFilters, waiting, onWaiting, picked, modifier, down)
        return
    }
    // Light Trails (Ben 2026-12-26): on a TV everything is a word on one line, and how many asks wait for Ben stands on
    // Manage. Search is in the side menu.
    LazyRow(
        horizontalArrangement =
            Arrangement.spacedBy(
                if (GlowfinTheme.calm) {
                    // (eight words, the count and the clock just fit on one line)
                    0.dp
                } else if (wide) {
                    8.dp
                } else {
                    6.dp
                },
            ),
        contentPadding =
            PaddingValues(
                start = if (wide) BenflixSpace.tvEdge - (if (GlowfinTheme.calm) TAB_PAD else 0.dp) else BenflixSpace.phoneEdge,
                end = if (wide) BenflixSpace.tvEdge else BenflixSpace.phoneEdge,
            ),
        verticalAlignment = Alignment.CenterVertically,
        modifier =
            modifier
                .fillMaxWidth()
                .tabLineDown(down)
                .then(picked.getOrNull(selected)?.let { Modifier.focusRestorer(it) } ?: Modifier),
    ) {
        itemsIndexed(tabs, key = { i, _ -> "tab-$i" }) { i, label ->
            Row(verticalAlignment = Alignment.CenterVertically) {
                DoorTab(
                    label = label,
                    selected = i == selected,
                    wide = wide,
                    onClick = { if (i != selected) onTab(i) },
                    modifier = Modifier.focusRequester(picked[i]),
                )
                if (label == MANAGE_TAB && waiting != null) WaitingCount(waiting)
            }
        }
        if (showFilters) {
            item(key = "filters") {
                DoorTab(label = "Filters", selected = false, wide = wide, onClick = RequestsFilters::ask)
            }
        }
    }
}

/** How many asks wait for Ben's yes, on the word Manage */
@Composable
private fun WaitingCount(count: Int) {
    Box(
        contentAlignment = Alignment.Center,
        modifier =
            Modifier
                .height(18.dp)
                .widthIn(min = 18.dp)
                .background(CALM_YELLOW, CircleShape)
                .padding(horizontal = 5.dp),
    ) {
        Text(
            text = count.toString(),
            color = Glowfin.Ink,
            fontSize = BenflixType.tag,
            lineHeight = BenflixType.tag,
            fontWeight = FontWeight.SemiBold,
            maxLines = 1,
        )
    }
}

/**
 * Phones, Calm R1 (Ben 2026-12-02): plain word tabs, then Filters and "2 waiting for you" as a quiet line of words under
 * them
 */
@Composable
private fun CalmPhoneBar(
    tabs: List<String>,
    selected: Int,
    onTab: (Int) -> Unit,
    showFilters: Boolean,
    waiting: Int?,
    onWaiting: () -> Unit,
    picked: List<FocusRequester>,
    modifier: Modifier,
    down: FocusRequester?,
) {
    val edge = BenflixSpace.phoneEdge
    val hasTools = showFilters || waiting != null
    val tools = remember { FocusRequester() }
    // (one focus group for both lines, so the buttons never pick up the page's own way of putting the remote back)
    Column(modifier.fillMaxWidth().focusGroup()) {
        LazyRow(
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            contentPadding = PaddingValues(horizontal = edge),
            verticalAlignment = Alignment.CenterVertically,
            modifier =
                Modifier
                    .fillMaxWidth()
                    .tabLineDown(if (hasTools) tools else down)
                    .then(picked.getOrNull(selected)?.let { Modifier.focusRestorer(it) } ?: Modifier),
        ) {
            itemsIndexed(tabs, key = { i, _ -> "tab-$i" }) { i, label ->
                DoorTab(
                    label = label,
                    selected = i == selected,
                    wide = false,
                    onClick = { if (i != selected) onTab(i) },
                    modifier = Modifier.focusRequester(picked[i]),
                )
            }
        }
        if (hasTools) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(2.dp),
                modifier =
                    Modifier
                        .padding(start = (edge - 10.dp).coerceAtLeast(0.dp), top = 2.dp)
                        .tabLineDown(down)
                        .focusRequester(tools),
            ) {
                if (showFilters) QuietWord("Filters", null, false, RequestsFilters::ask)
                if (waiting != null) QuietWord("$waiting waiting for you", CALM_YELLOW, false, onWaiting)
            }
        }
    }
}

/** Ben's board of everyone's asks, the last word on Requests */
internal const val MANAGE_TAB = "Manage"

/** One quiet word on the calm tools line: grey, white pill with dark words when the remote is on it */
@Composable
internal fun QuietWord(
    word: String,
    dot: Color?,
    wide: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Surface(
        onClick = onClick,
        shape = ClickableSurfaceDefaults.shape(BenflixShapes.Pill),
        colors =
            ClickableSurfaceDefaults.colors(
                containerColor = Color.Transparent,
                contentColor = BenflixColors.Soft,
                focusedContainerColor = Color.White,
                focusedContentColor = Glowfin.Ink,
                pressedContainerColor = Color.White,
                pressedContentColor = Glowfin.Ink,
            ),
        scale = ClickableSurfaceDefaults.scale(focusedScale = 1f),
        modifier = modifier.height(if (wide) 30.dp else 32.dp),
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            modifier = Modifier.fillMaxHeight().padding(horizontal = 10.dp),
        ) {
            if (dot != null) Box(Modifier.size(8.dp).background(dot, CircleShape))
            Text(
                text = word,
                fontSize = if (wide) BenflixType.small else BenflixType.body,
                fontWeight = FontWeight.Medium,
                maxLines = 1,
            )
        }
    }
}

/*
 * The Filters panel (Movies and Shows): one tall panel on the right, like Settings. Switches flip straight away;
 * Genre, Decade, Score, Sort and Language open their choices in the same panel. Back closes it.
 */

/** Everything the Filters panel changes on a Movies or Shows tab */
data class RequestFilterState(
    val filters: FindFilters,
    val hideOwned: Boolean,
    val hideAsked: Boolean,
    val familyOnly: Boolean,
)

@Composable
fun RequestFiltersPanel(
    section: FindSection,
    state: RequestFilterState,
    isAdmin: Boolean,
    showLanguage: Boolean,
    onChange: (RequestFilterState) -> Unit,
    onDismiss: () -> Unit,
) {
    val isTv = rememberIsTv()
    var picking by remember { mutableStateOf<String?>(null) }
    val genres =
        remember(section) {
            FindGenres.filter { if (section == FindSection.MOVIES) it.movieId != null else it.tvId != null }
        }
    Dialog(
        onDismissRequest = { if (picking != null) picking = null else onDismiss() },
        properties = DialogProperties(usePlatformDefaultWidth = false),
    ) {
        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.CenterEnd) {
            Column(
                modifier =
                    Modifier
                        .fillMaxHeight()
                        .then(if (isTv) Modifier.width(380.dp) else Modifier.fillMaxWidth(.92f))
                        .background(PANEL_FADE)
                        .padding(start = 28.dp, end = 22.dp, top = 24.dp, bottom = 12.dp),
            ) {
                val f = state.filters
                val title =
                    when (picking) {
                        null -> "Filters"
                        else -> picking.orEmpty()
                    }
                Text(
                    text = title,
                    color = Glowfin.Text,
                    fontFamily = GlowfinDisplayFont,
                    fontWeight = FontWeight.SemiBold,
                    fontSize = BenflixType.rowName,
                    maxLines = 1,
                )
                Text(
                    text =
                        if (picking ==
                            null
                        ) {
                            "${if (section == FindSection.MOVIES) "Movies" else "Shows"} tab. Changes show straight away."
                        } else {
                            "Back goes to Filters"
                        },
                    color = Glowfin.Dim,
                    fontSize = BenflixType.small,
                    maxLines = 1,
                    modifier = Modifier.padding(top = 2.dp, bottom = 10.dp),
                )
                val first = remember(picking) { FocusRequester() }
                LaunchedEffect(picking) { first.tryRequestFocus() }
                LazyColumn(modifier = Modifier.weight(1f).fillMaxWidth()) {
                    when (picking) {
                        null -> {
                            item(key = "owned") {
                                GlowfinSettingRow(
                                    title = "Hide what's already on Glowfin",
                                    value = onOff(state.hideOwned),
                                    explain = "Shows with missing episodes always stay",
                                    onClick = { onChange(state.copy(hideOwned = !state.hideOwned)) },
                                    modifier = Modifier.focusRequester(first),
                                )
                            }
                            item(key = "asked") {
                                GlowfinSettingRow(
                                    title = "Hide what's already asked for",
                                    value = onOff(state.hideAsked),
                                    explain = null,
                                    onClick = { onChange(state.copy(hideAsked = !state.hideAsked)) },
                                )
                            }
                            item(key = "family") {
                                GlowfinSettingRow(
                                    title = "Family-friendly only",
                                    value = onOff(state.familyOnly),
                                    explain = if (isAdmin) "On by default for everyone but you" else "Up to PG-13 and TV-PG",
                                    onClick = { onChange(state.copy(familyOnly = !state.familyOnly)) },
                                )
                            }
                            item(key = "genre") {
                                GlowfinSettingRow("Genre", f.genre?.label ?: "Any", null, { picking = "Genre" })
                            }
                            item(key = "decade") {
                                GlowfinSettingRow("Decade", f.decade?.label ?: "Any", null, { picking = "Decade" })
                            }
                            item(key = "score") {
                                GlowfinSettingRow(
                                    "Score at least",
                                    f.minScore?.let { "$it+" } ?: "Any",
                                    null,
                                    { picking = "Score at least" },
                                )
                            }
                            item(key = "sort") {
                                GlowfinSettingRow("Sort by", (f.sort ?: FindSort.POPULAR).label, null, { picking = "Sort by" })
                            }
                            if (showLanguage) {
                                item(key = "lang") {
                                    GlowfinSettingRow("Spoken language", f.language?.label ?: "Any", null, { picking = "Spoken language" })
                                }
                            }
                            if (!f.isEmpty) {
                                item(key = "clear") {
                                    GlowfinSettingRow("Clear genre, decade, score and sort", null, null, {
                                        onChange(state.copy(filters = FindFilters()))
                                    })
                                }
                            }
                        }

                        else -> {
                            val choices: List<Pair<String, FindFilters>> =
                                when (picking) {
                                    "Genre" -> {
                                        listOf("Any" to f.copy(genre = null)) + genres.map { it.label to f.copy(genre = it) }
                                    }

                                    "Decade" -> {
                                        listOf("Any" to f.copy(decade = null)) +
                                            FindDecade.entries.map { it.label to f.copy(decade = it) }
                                    }

                                    "Score at least" -> {
                                        listOf("Any" to f.copy(minScore = null)) +
                                            listOf(6, 7, 8).map { "$it+" to f.copy(minScore = it) }
                                    }

                                    "Sort by" -> {
                                        FindSort.entries.map { it.label to f.copy(sort = it.takeIf { s -> s != FindSort.POPULAR }) }
                                    }

                                    else -> {
                                        listOf("Any" to f.copy(language = null)) +
                                            FindLanguage.entries.map { it.label to f.copy(language = it) }
                                    }
                                }
                            items(choices, key = { it.first }) { (label, next) ->
                                val on = next == f
                                GlowfinSettingRow(
                                    title = label,
                                    value = if (on) "✓" else null,
                                    explain = null,
                                    onClick = {
                                        onChange(state.copy(filters = next))
                                        picking = null
                                    },
                                    modifier =
                                        if (on ||
                                            (label == choices.first().first && choices.none { it.second == f })
                                        ) {
                                            Modifier.focusRequester(first)
                                        } else {
                                            Modifier
                                        },
                                )
                            }
                        }
                    }
                }
                Text(
                    text = "Back closes it",
                    color = Glowfin.Dim,
                    fontSize = BenflixType.tag,
                    modifier = Modifier.padding(top = 8.dp),
                )
            }
        }
    }
}

private fun onOff(on: Boolean) = if (on) "On" else "Off"

/** The panel: nearly solid on the right, fading in from the left so the page shows faintly beside it */
private val PANEL_FADE
    get() =
        Brush.horizontalGradient(
            0f to Glowfin.Deep.copy(alpha = .9f),
            .2f to Glowfin.Deep.copy(alpha = .97f),
            1f to Glowfin.Deep,
        )
