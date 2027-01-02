package com.github.damontecres.wholphin.ui.detail.title

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.focus.FocusRequester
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
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.tv.material3.ClickableSurfaceDefaults
import androidx.tv.material3.Text
import coil3.compose.AsyncImage
import com.github.damontecres.wholphin.data.model.BaseItem
import com.github.damontecres.wholphin.ui.LocalImageUrlService
import com.github.damontecres.wholphin.ui.components.BenflixIcon
import com.github.damontecres.wholphin.ui.components.BenflixIconImage
import com.github.damontecres.wholphin.ui.components.BenflixPanelDialog
import com.github.damontecres.wholphin.ui.door.DoorPoster
import com.github.damontecres.wholphin.ui.door.doorFocusBorder
import com.github.damontecres.wholphin.ui.nav.ReturnSpot
import com.github.damontecres.wholphin.ui.nav.TitleTrail
import com.github.damontecres.wholphin.ui.nav.tabLineDown
import com.github.damontecres.wholphin.ui.theme.BenflixColors
import com.github.damontecres.wholphin.ui.theme.BenflixShade
import com.github.damontecres.wholphin.ui.theme.BenflixShapes
import com.github.damontecres.wholphin.ui.theme.BenflixSpace
import com.github.damontecres.wholphin.ui.theme.BenflixType
import com.github.damontecres.wholphin.ui.theme.GlassWashFrom
import com.github.damontecres.wholphin.ui.theme.GlowfinTheme
import com.github.damontecres.wholphin.ui.theme.mainAtRest
import com.github.damontecres.wholphin.ui.theme.plainAtRest
import com.github.damontecres.wholphin.ui.theme.rememberGlassWashOn
import com.github.damontecres.wholphin.ui.theme.surfaceBorder
import com.github.damontecres.wholphin.ui.theme.surfaceColors
import com.github.damontecres.wholphin.ui.touch.rememberIsTv
import com.github.damontecres.wholphin.ui.tryRequestFocus
import com.github.damontecres.wholphin.ui.util.CoverRowMotion
import com.github.damontecres.wholphin.ui.util.LazyColumn
import com.github.damontecres.wholphin.ui.util.RemoteScroll
import com.github.damontecres.wholphin.ui.util.RemoteScrollColumn
import com.github.damontecres.wholphin.ui.util.Surface
import com.github.damontecres.wholphin.ui.util.itemsIndexed
import com.github.damontecres.wholphin.ui.util.rememberRemoteScroll
import com.github.damontecres.wholphin.ui.util.scrollAsOneBlock
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import org.jellyfin.sdk.model.api.ImageType

/*
 * Benflix Redesign 2, section 1 (approved 2026-11-10): ONE title page frame for every kind of title
 * (movie, show, episode, anime, requests, book, album, game, actor, channel).
 *
 * TV (and phones on their side), drawn to fixed places so nothing on the page ever scrolls or jumps:
 *   - a still picture fills the screen, shaded on the left and at the bottom (no trailer behind it)
 *   - the title 9% down (up to 2 lines, long names shrink, never cut) with a short line in the door's
 *     colour under it; a different original name shows small and grey
 *   - the info line 28% down
 *   - up to 5 buttons always start 36% down. Greyed-out buttons are faded but can be reached, and the
 *     line under the buttons says why
 *   - the tab line 50% down. A tab opens as soon as you land on it; empty tabs are left out
 *   - the tab's content fills the rest, from 60% down (it scrolls inside itself if it's long)
 * Phones: the picture across the top 30%, then the words, a full width Play button, a row of icon
 * buttons, tabs you can swipe, and the tab's content. Once Play scrolls away a slim Play bar shows at
 * the bottom.
 */

/** A button on a title page. [off] greys it out: it can still be reached and the page says [off] (why). */
class TitleButton(
    val label: String,
    val icon: BenflixIcon,
    val onClick: () -> Unit,
    val off: String? = null,
    /** A quiet line shown under the buttons while this one is focused ("1h 12m left") */
    val note: String? = null,
    /** Pressing it opens this tab instead (like Episodes on a show) */
    val opensTab: String? = null,
    /** Resume: how far you are, 0 to 1. A thin line inside the button's bottom edge (the button keeps its size). */
    val progress: Float? = null,
    /**
     * TV: the note goes on the quiet line under the buttons instead of inside this one. For a show's "366 episodes
     * left · 132 h 41 m", which made Resume so long that the other buttons sat on the big picture (Ben 2026-12-26).
     */
    val noteUnder: Boolean = false,
    /** Shorter words for the same button, longest first, for when they don't all fit beside the picture (a TV) */
    val shorter: List<String> = emptyList(),
    /** What the quiet line says instead once the button only says the shortest of them ("S1 · E4 · The Long Crossing") */
    val which: String? = null,
) {
    /** The words after [step] times shorter */
    fun words(step: Int): String = if (step == 0) label else shorter.getOrNull(step - 1) ?: shorter.lastOrNull() ?: label
}

/**
 * "Resume S1 · E4" when it doesn't all fit: "Resume S1 E4", then "Resume E4" (Ben 2027-01-02: the button itself says which
 * episode it plays), and only when even that is too long "Resume". A special has a name instead of a number.
 */
internal fun shorterPlayWords(label: String): List<String> {
    val verb = label.substringBefore(' ')
    val episode = label.substringAfterLast(' ').takeIf { EPISODE_NUMBER.matches(it) }
    return listOfNotNull(label.replace(" · ", " "), episode?.let { "$verb $it" }, verb)
}

private val EPISODE_NUMBER = Regex("E\\d+")

/** One tab: [content] is only drawn (and so only fetched) once you land on it */
class TitleTab(
    val name: String,
    /** Glowfin rows pages: false leaves out the row name (Episodes brings its own season chips) */
    val heading: Boolean = true,
    /** Glowfin rows pages: a quiet note beside the row name ("Not on Glowfin yet") */
    val note: String? = null,
    /** Glowfin rows pages: only words, nothing to press (About), so the page scrolls it in for the row above */
    val info: Boolean = false,
    /** Calm title pages: false when the tab brings its own scrolling list (Watch order) */
    val scrolls: Boolean = true,
    /**
     * Jellyfin feel E1 (Ben 2026-12-16): the tab opens with one short line of words and then a row of pictures
     * with words about the lit one under it (Episodes). On a TV the row slides up to just under the tab line while
     * the remote is on it, so those words have room above the bottom of the screen.
     */
    val pinFirstRow: Boolean = false,
    val content: @Composable (TitleTabScope) -> Unit,
)

/** TV: how far a title page starts from the side menu. The same as Home's rows, so every page lines up. */
internal val TitleTvSide = 16.dp

/** What a tab's content needs to know about where it is */
class TitleTabScope(
    /** Space at the left and right edge of the page */
    val side: Dp,
    /** True for the fixed TV layout (tabs content sits in the bottom 40%), false on phones */
    val wide: Boolean,
    /** How wide a row of covers has them: a little smaller where they stand lower on the page */
    val cover: Dp = 120.dp,
    /** The same in a row with its name over it */
    val namedCover: Dp = cover,
    /** The round faces of the cast */
    val face: Dp = 100.dp,
)

/** What fills the picture area */
sealed interface TitlePicture {
    /** The title's wide picture (movies, shows, episodes) */
    data class Backdrop(
        val item: BaseItem,
    ) : TitlePicture

    /** A picture from an address (requests, channels) */
    data class Wide(
        val url: String?,
    ) : TitlePicture

    /** A cover standing where the picture goes (books, albums, games, actors). [ratio] = width / height */
    data class Cover(
        val url: String?,
        val ratio: Float,
        val tint: Color,
        /** An image request to load instead of [url] (for pictures that need a sign-in header, like games) */
        val model: Any? = null,
    ) : TitlePicture
}

/** One part of the slim strip under the story: "IMDb **8.5**", "English", "Director **Denis Villeneuve**" */
class StripPart(
    val label: String,
    val value: String? = null,
)

/** One line in the More panel. [youOnly] marks admin-only items with a quiet "You only" */
class TitleMoreItem(
    val label: String,
    val icon: BenflixIcon,
    val onClick: () -> Unit,
    val youOnly: Boolean = false,
)

/** "Use the name instead" / "Use the logo again" in More (Ben's "fresh" pick, item 12). Kept on this device. */
fun logoChoiceItem(
    context: android.content.Context,
    id: java.util.UUID,
    nameInstead: Boolean,
): TitleMoreItem =
    TitleMoreItem(
        if (nameInstead) "Use the logo again" else "Use the name instead",
        BenflixIcon.IMAGE,
        {
            com.github.damontecres.wholphin.ui.components.LogoChoice
                .set(context, id, !nameInstead)
        },
    )

/** True when the page should use the fixed TV layout (TVs, and phones or tablets turned on their side) */
@Composable
fun rememberTitleWide(): Boolean {
    val isTv = rememberIsTv()
    val config = LocalConfiguration.current
    return isTv || config.screenWidthDp > config.screenHeightDp
}

@Composable
fun TitlePage(
    title: String,
    accent: Color,
    picture: TitlePicture,
    info: String,
    buttons: List<TitleButton>,
    tabs: List<TitleTab>,
    modifier: Modifier = Modifier,
    originalTitle: String? = null,
    /** A boxed age rating at the start of the info line ("PG-13") */
    rating: String? = null,
    /** A small extra under the info line on phones and beside it on TV (like "Part 1 of 3 · Collection") */
    infoExtra: (@Composable () -> Unit)? = null,
    /** The quiet line under the buttons when nothing greyed out is focused ("S2 E4 · 20 min left") */
    statusLine: String? = null,
    /** The tab the page opens on (by name). Falls back to the first tab. */
    openTab: String? = null,
    big: Boolean = false,
    /**
     * Glowfin D1 (Ben 2026-11-18): no tab line. The story and buttons sit over the faded picture and every
     * tab becomes a row underneath, one after another, so Down walks through the whole page.
     */
    rows: Boolean = false,
    /** Rows pages: the story under the info line (3 lines on TV) */
    story: String? = null,
    /** Rows pages: "IMDb 7.8   Rotten Tomatoes 91%" after the info line */
    scores: List<StripPart> = emptyList(),
    /** The title's own logo art, shown in place of the typed name when it fits (Ben 2026-11-21) */
    logoUrl: String? = null,
    /** The one-line tagline under the name ("In space no one can hear you scream") */
    tagline: String? = null,
    /** Small picture and sound tags after the info line: "4K", "Dolby Vision", "Atmos", "CC" */
    chips: List<String> = emptyList(),
    /** Details pages: asks Tower for a logo when there's none or it won't load (Ben 2026-11-24) */
    findLogo: (suspend () -> String?)? = null,
    /** Movies, shows and episodes on a TV: the words at the top stand where Home's do, with their picture ([TitleTop]) */
    top: TitleTop? = null,
) {
    val extras =
        remember(logoUrl, tagline, chips, findLogo) { TitleExtras(logoUrl, tagline, chips, findLogo) }
    CompositionLocalProvider(LocalTitleExtras provides extras) {
        TitlePageBody(
            title,
            accent,
            picture,
            info,
            buttons,
            tabs,
            modifier,
            originalTitle,
            rating,
            infoExtra,
            statusLine,
            openTab,
            big,
            rows,
            story,
            scores,
            top,
        )
    }
}

/** What a title's own page says at the top on a TV, in the same words and places as Home (Ben 2026-12-28) */
class TitleTop(
    /** The big thin sentence. Null = there is none (the name is the big one then), empty = still on its way. */
    val line: String?,
    val facts: String,
    /** The big name, where it isn't the page's own title (an episode's page: the show, as on Home) */
    val name: String? = null,
    /** Something on the page the remote is on right now (an episode): the words are about that then */
    val lit: @Composable () -> TitleLit? = { null },
)

class TitleLit(
    val line: String?,
    val facts: String,
    val story: String?,
)

/** The logo art, tagline and picture/sound tags of the title page being shown */
internal data class TitleExtras(
    val logoUrl: String? = null,
    val tagline: String? = null,
    val chips: List<String> = emptyList(),
    val findLogo: (suspend () -> String?)? = null,
)

internal val LocalTitleExtras = compositionLocalOf { TitleExtras() }

@Composable
private fun TitlePageBody(
    title: String,
    accent: Color,
    picture: TitlePicture,
    info: String,
    buttons: List<TitleButton>,
    tabs: List<TitleTab>,
    modifier: Modifier,
    originalTitle: String?,
    rating: String?,
    infoExtra: (@Composable () -> Unit)?,
    statusLine: String?,
    openTab: String?,
    big: Boolean,
    rows: Boolean,
    story: String?,
    scores: List<StripPart>,
    top: TitleTop?,
) {
    if (rows) {
        // Buttons that only open a tab (Episodes) aren't needed: the rows are right under the buttons
        val rowButtons = buttons.filter { it.opensTab == null }.take(MAX_BUTTONS)
        if (rememberTitleWide()) {
            WideRowsTitlePage(
                title = title,
                accent = accent,
                picture = picture,
                info = info,
                rating = rating,
                scores = scores,
                story = story,
                infoExtra = infoExtra,
                originalTitle = originalTitle,
                buttons = rowButtons,
                sections = tabs,
                statusLine = statusLine,
                big = big,
                modifier = modifier,
                top = top,
            )
        } else {
            PhoneRowsTitlePage(
                title = title,
                accent = accent,
                picture = picture,
                info = info,
                rating = rating,
                scores = scores,
                story = story,
                infoExtra = infoExtra,
                originalTitle = originalTitle,
                buttons = rowButtons,
                sections = tabs,
                statusLine = statusLine,
                big = big,
                modifier = modifier,
            )
        }
        return
    }
    val shownTabs = tabs
    // The tab you're on is kept by name, so a tab that turns up later doesn't move you
    var picked by rememberSaveable { mutableStateOf<String?>(null) }
    val tab =
        shownTabs.indexOfFirst { it.name == picked }.takeIf { it >= 0 }
            ?: shownTabs.indexOfFirst { it.name == openTab }.coerceAtLeast(0)
    // A button that opens a tab (Episodes) switches to it and moves to the tab line
    var jump by remember { mutableIntStateOf(0) }
    val shownButtons =
        buttons.take(MAX_BUTTONS).map { b ->
            val to = b.opensTab
            if (to == null) {
                b
            } else {
                TitleButton(b.label, b.icon, {
                    picked = to
                    jump++
                }, b.off, b.note, progress = b.progress, noteUnder = b.noteUnder)
            }
        }
    if (rememberTitleWide()) {
        WideTitlePage(
            title = title,
            accent = accent,
            picture = picture,
            info = info,
            rating = rating,
            infoExtra = infoExtra,
            originalTitle = originalTitle,
            buttons = shownButtons,
            tabs = shownTabs,
            tab = tab,
            onTab = { picked = shownTabs.getOrNull(it)?.name },
            statusLine = statusLine,
            big = big,
            jump = jump,
            modifier = modifier,
        )
    } else {
        PhoneTitlePage(
            title = title,
            accent = accent,
            picture = picture,
            info = info,
            rating = rating,
            infoExtra = infoExtra,
            originalTitle = originalTitle,
            buttons = shownButtons,
            tabs = shownTabs,
            tab = tab,
            onTab = { picked = shownTabs.getOrNull(it)?.name },
            statusLine = statusLine,
            big = big,
            jump = jump,
            modifier = modifier,
        )
    }
}

internal const val MAX_BUTTONS = 5

@Composable
private fun WideTitlePage(
    title: String,
    accent: Color,
    picture: TitlePicture,
    info: String,
    rating: String?,
    infoExtra: (@Composable () -> Unit)?,
    originalTitle: String?,
    buttons: List<TitleButton>,
    tabs: List<TitleTab>,
    tab: Int,
    onTab: (Int) -> Unit,
    statusLine: String?,
    big: Boolean,
    jump: Int,
    modifier: Modifier,
) {
    val isTv = rememberIsTv()
    val side = if (isTv) TitleTvSide else BenflixSpace.tvEdge
    val firstButton = remember { FocusRequester() }
    val firstTab = remember { FocusRequester() }
    val tabFocus = remember { FocusRequester() }
    var focusedButton by remember { mutableStateOf<Int?>(null) }
    LaunchedEffect(Unit) {
        if (isTv) {
            delay(60)
            // Back from a title opened from this page: the remote goes back to that card, not to Play
            if (!ReturnSpot.settle()) firstButton.tryRequestFocus()
        }
    }
    LaunchedEffect(jump) {
        if (jump > 0) {
            delay(60)
            tabFocus.tryRequestFocus()
        }
    }
    BoxWithConstraints(modifier = modifier.fillMaxSize().background(BenflixColors.Tray)) {
        val h = maxHeight
        TitlePictureView(picture, wide = true, calm = GlowfinTheme.calm)
        // Title + door colour line: 9% down
        Column(
            modifier =
                Modifier
                    .padding(start = side, top = h * .09f)
                    .widthIn(max = maxWidth * .55f)
                    .height(h * .19f),
            verticalArrangement = Arrangement.Bottom,
        ) {
            TitleWords(title = title, originalTitle = originalTitle, accent = accent, wide = true)
        }
        // Info line: 28% down
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(14.dp),
            modifier =
                Modifier
                    .padding(start = side, end = side, top = h * .28f)
                    .widthIn(max = maxWidth * .7f),
        ) {
            InfoLine(info, rating)
            QualityChips()
            infoExtra?.invoke()
        }
        // Buttons: always 36% down
        Column(Modifier.padding(start = side, end = side, top = h * .36f)) {
            Row(
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                modifier = Modifier.focusRestorer(firstButton),
            ) {
                buttons.forEachIndexed { index, b ->
                    TitleButtonView(
                        button = b,
                        primary = index == 0,
                        big = big,
                        lit = focusedButton == null || focusedButton == 0,
                        onFocus = {
                            if (it) {
                                focusedButton = index
                            } else if (focusedButton == index) {
                                focusedButton = null
                            }
                        },
                        modifier = if (index == 0) Modifier.focusRequester(firstButton) else Modifier,
                    )
                }
            }
            val focused = focusedButton?.let { buttons.getOrNull(it) }
            val line = focused?.off ?: focused?.note ?: statusLine
            Box(Modifier.height(26.dp).padding(top = 8.dp)) {
                if (!line.isNullOrBlank()) {
                    Text(
                        text = line,
                        color = if (focused?.off != null) BenflixColors.Soft else BenflixColors.Muted,
                        fontSize = BenflixType.small,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
        }
        // Tabs: 50% down
        if (tabs.isNotEmpty()) {
            val tabBody = remember { FocusRequester() }
            val words = androidx.compose.runtime.key(tab) { rememberRemoteScroll() }
            val wordsScroll = isTv && tabs.getOrNull(tab)?.scrolls == true
            TabLine(
                tabs = tabs,
                tab = tab,
                onTab = onTab,
                wide = true,
                firstTab = firstTab,
                selected = tabFocus,
                modifier =
                    Modifier
                        .padding(start = side, end = side, top = h * .5f)
                        .onPreviewKeyEvent {
                            wordsScroll && it.type == KeyEventType.KeyDown && it.key == Key.DirectionDown && words.enter()
                        },
                down = tabBody,
            )
            // The tab's content: from 60% down to the bottom
            Box(
                Modifier
                    .padding(top = h * .6f)
                    .fillMaxWidth()
                    .height(h * .37f)
                    .focusRequester(tabBody),
            ) {
                androidx.compose.runtime.key(tab) {
                    val section = tabs.getOrNull(tab)
                    if (section != null && !section.scrolls) {
                        Box(Modifier.fillMaxSize()) { section.content(TitleTabScope(side = side, wide = true)) }
                    } else if (isTv) {
                        // Ben 2026-12-27 (Overview in Requests): Down and Up scroll through all of it, the words too.
                        // Ben 2026-12-09: leaving the tab's content puts it back at its top.
                        RemoteScrollColumn(
                            state = words,
                            modifier = Modifier.fillMaxSize().onFocusChanged { if (!it.hasFocus) words.toTop() },
                            up = tabFocus,
                        ) {
                            section?.content?.invoke(TitleTabScope(side = side, wide = true))
                        }
                    } else {
                        Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState())) {
                            section?.content?.invoke(TitleTabScope(side = side, wide = true))
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun PhoneTitlePage(
    title: String,
    accent: Color,
    picture: TitlePicture,
    info: String,
    rating: String?,
    infoExtra: (@Composable () -> Unit)?,
    originalTitle: String?,
    buttons: List<TitleButton>,
    tabs: List<TitleTab>,
    tab: Int,
    onTab: (Int) -> Unit,
    statusLine: String?,
    big: Boolean,
    jump: Int,
    modifier: Modifier,
) {
    val side = BenflixSpace.phoneEdge
    val listState = rememberLazyListState()
    var playGone by remember { mutableStateOf(false) }
    var why by remember { mutableStateOf<String?>(null) }
    val firstTab = remember { FocusRequester() }
    val tabFocus = remember { FocusRequester() }
    LaunchedEffect(jump) {
        if (jump > 0) listState.animateScrollToItem(1)
    }
    BoxWithConstraints(modifier = modifier.fillMaxSize().background(BenflixColors.Tray)) {
        val h = maxHeight
        LazyColumn(
            state = listState,
            contentPadding = PaddingValues(bottom = 96.dp),
            modifier = Modifier.fillMaxSize(),
        ) {
            item(key = "head") {
                Column(Modifier.fillMaxWidth()) {
                    Box(
                        Modifier
                            .fillMaxWidth()
                            .height(h * .30f),
                    ) { TitlePictureView(picture, wide = false) }
                    Column(
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                        modifier = Modifier.padding(start = side, end = side),
                    ) {
                        TitleWords(title = title, originalTitle = originalTitle, accent = accent, wide = false)
                        InfoLine(info, rating)
                        QualityChips()
                        infoExtra?.invoke()
                        buttons.firstOrNull()?.let { b ->
                            TitleButtonView(
                                button = b,
                                primary = true,
                                big = big,
                                fill = true,
                                onFocus = {},
                                onOffTap = { why = it },
                                modifier =
                                    Modifier
                                        .fillMaxWidth()
                                        .onGloballyPositioned { playGone = it.positionInRoot().y + it.size.height < 0f },
                            )
                        }
                        if (buttons.size > 1) {
                            Row(
                                horizontalArrangement = Arrangement.SpaceBetween,
                                modifier = Modifier.fillMaxWidth(),
                            ) {
                                buttons.drop(1).forEach { b ->
                                    PhoneIconButton(b, onOffTap = { why = it })
                                }
                            }
                        }
                        val line = why ?: statusLine
                        if (!line.isNullOrBlank()) {
                            Text(text = line, color = BenflixColors.Muted, fontSize = BenflixType.small)
                        }
                    }
                }
            }
            if (tabs.isNotEmpty()) {
                item(key = "tabs") {
                    TabLine(
                        tabs = tabs,
                        tab = tab,
                        onTab = onTab,
                        wide = false,
                        firstTab = firstTab,
                        selected = tabFocus,
                        modifier = Modifier.padding(top = 18.dp, bottom = 12.dp),
                    )
                }
                item(key = "tab-${tabs.getOrNull(tab)?.name}") {
                    Column(Modifier.fillMaxWidth()) {
                        tabs.getOrNull(tab)?.content?.invoke(TitleTabScope(side = side, wide = false))
                    }
                }
            }
        }
        // The slim Play bar once Play has scrolled away
        val play = buttons.firstOrNull()
        if (play != null && playGone) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                modifier =
                    Modifier
                        .align(Alignment.BottomCenter)
                        .fillMaxWidth()
                        .background(BenflixColors.Panel)
                        .navigationBarsPadding()
                        .padding(horizontal = side, vertical = 10.dp),
            ) {
                Column(Modifier.weight(1f)) {
                    Text(
                        text = title,
                        color = BenflixColors.Text,
                        fontSize = BenflixType.body,
                        fontWeight = FontWeight.Medium,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    (play.note ?: statusLine)?.let {
                        Text(
                            text = it,
                            color = BenflixColors.Muted,
                            fontSize = BenflixType.tag,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
                TitleButtonView(button = play, primary = true, big = false, onFocus = {}, onOffTap = { why = it })
            }
        }
    }
}

/** The picture (or cover) behind the words, with the shade that keeps the words readable */
@Composable
internal fun BoxScope.TitlePictureView(
    picture: TitlePicture,
    wide: Boolean,
    /** Details pages ("fresh" pick): only a soft shadow at the bottom left, the rest of the art stays bright */
    soft: Boolean = false,
    /** Details pages: told when the picture is very bright (it is then turned down a little) */
    onBright: (Boolean) -> Unit = {},
    /** Calm title pages (T1): the picture fades to black on the left and at the bottom, like Home */
    calm: Boolean = false,
) {
    val imageUrlService = LocalImageUrlService.current
    val width = LocalConfiguration.current.screenWidthDp
    var lightUrl: String? = null
    when (picture) {
        is TitlePicture.Backdrop -> {
            val item = picture.item
            // Lite: loaded at the screen's own size, never bigger than 1920 wide
            val url =
                remember(item.id) {
                    imageUrlService.getItemImageUrl(item, ImageType.BACKDROP, fillWidth = (width * 2).coerceAtMost(1920))
                }
            lightUrl = url
            if (url != null) {
                AsyncImage(
                    model = url,
                    contentDescription = null,
                    contentScale = ContentScale.Crop,
                    alignment = Alignment.TopCenter,
                    modifier = Modifier.fillMaxSize(),
                )
            }
        }

        is TitlePicture.Wide -> {
            lightUrl = picture.url
            if (picture.url != null) {
                AsyncImage(
                    model = picture.url,
                    contentDescription = null,
                    contentScale = ContentScale.Crop,
                    alignment = Alignment.TopCenter,
                    modifier = Modifier.fillMaxSize(),
                )
            }
        }

        is TitlePicture.Cover -> {
            // Glowfin (Ben 2026-11-18): the cover itself, tiny and stretched (so it looks blurred on every TV, even
            // ones too old for real blur and with almost no work), behind the whole top. Darker on the left for the
            // words, and it fades into the page at the bottom with no edge. No more tinted box.
            val context = LocalContext.current
            val small =
                remember(picture.url, picture.model) {
                    val base = picture.model as? coil3.request.ImageRequest
                    (
                        base?.newBuilder() ?: picture.url?.let {
                            coil3.request.ImageRequest
                                .Builder(context)
                                .data(it)
                        }
                    )?.size(24, 36)
                        ?.build()
                }
            if (small != null) {
                AsyncImage(
                    model = small,
                    contentDescription = null,
                    contentScale = ContentScale.Crop,
                    filterQuality = androidx.compose.ui.graphics.FilterQuality.Low,
                    alpha = .55f,
                    modifier = Modifier.fillMaxSize(),
                )
            }
            Box(Modifier.fillMaxSize().background(BenflixShade.heroSide))
            Box(
                Modifier.fillMaxSize().background(
                    androidx.compose.ui.graphics.Brush.verticalGradient(
                        0f to Color.Transparent,
                        (if (wide) .45f else .3f) to Color.Transparent,
                        (if (wide) .9f else .8f) to BenflixColors.Tray,
                    ),
                ),
            )
            if (picture.url != null || picture.model != null) {
                AsyncImage(
                    model = picture.model ?: picture.url,
                    contentDescription = null,
                    contentScale = ContentScale.Fit,
                    modifier =
                        if (wide && soft) {
                            // Big covers for music and books, on the right, with their colours behind
                            Modifier
                                .align(Alignment.TopEnd)
                                .padding(top = 92.dp, end = 72.dp)
                                .fillMaxHeight(if (picture.ratio >= 1f) .56f else .66f)
                                .aspectRatio(picture.ratio)
                                .clip(BenflixShapes.Card)
                        } else if (wide) {
                            Modifier
                                .align(Alignment.TopEnd)
                                .padding(top = 48.dp, end = 64.dp)
                                .fillMaxHeight(if (picture.ratio >= 1f) .52f else .64f)
                                .aspectRatio(picture.ratio)
                        } else {
                            Modifier
                                .align(Alignment.BottomCenter)
                                .padding(top = 16.dp, bottom = 8.dp)
                                .fillMaxHeight()
                                .aspectRatio(picture.ratio)
                        },
                )
            }
        }
    }
    if (picture !is TitlePicture.Cover && soft) {
        // Very bright pictures (snow, beaches, a white sky) are turned down a little so the white words stay clear
        val light = rememberImageLight(lightUrl)
        val bright = light != null && light > BRIGHT_ART
        LaunchedEffect(bright) { onBright(bright) }
        if (bright) Box(Modifier.fillMaxSize().background(BenflixColors.Tray.copy(alpha = .2f)))
        if (calm) {
            val ink = BenflixColors.Tray
            // Glass theme (Ben 2026-12-12): the colour behind the page follows this picture, and the picture's edges
            // are rubbed out (the page under it draws in its own layer) so it melts into that colour, not into black
            val erase = rememberGlassWashOn()
            if (GlowfinTheme.glass && wide) GlassWashFrom(lightUrl)
            if (wide) {
                Box(
                    Modifier.fillMaxSize().shadeOrErase(
                        androidx.compose.ui.graphics.Brush.horizontalGradient(
                            0f to ink,
                            .3f to ink.copy(alpha = .88f),
                            .56f to ink.copy(alpha = .44f),
                            .78f to Color.Transparent,
                        ),
                        erase,
                    ),
                )
            }
            Box(
                Modifier.fillMaxSize().shadeOrErase(
                    androidx.compose.ui.graphics.Brush.verticalGradient(
                        0f to Color.Transparent,
                        (if (wide) .26f else .45f) to ink.copy(alpha = .25f),
                        (if (wide) .48f else .8f) to ink.copy(alpha = .88f),
                        (if (wide) .56f else 1f) to ink,
                    ),
                    erase,
                ),
            )
            // Finish F2: the same dark band along the top as the browsing pages, so the clock reads on any art
            if (wide) Box(Modifier.fillMaxSize().background(BenflixShade.topBand()))
            return
        }
        Box(
            Modifier.fillMaxSize().background(
                androidx.compose.ui.graphics.Brush.horizontalGradient(
                    // Ben 2026-11-23: deeper, from the screen's edge under the side menu
                    0f to BenflixColors.Tray.copy(alpha = .92f),
                    .15f to BenflixColors.Tray.copy(alpha = .78f),
                    .4f to BenflixColors.Tray.copy(alpha = .42f),
                    .68f to Color.Transparent,
                ),
            ),
        )
        Box(Modifier.fillMaxSize().background(BenflixShade.bottom(if (wide) .5f else .55f)))
    } else if (picture !is TitlePicture.Cover) {
        Box(Modifier.fillMaxSize().background(BenflixShade.heroSide))
        Box(Modifier.fillMaxSize().background(BenflixShade.bottom(if (wide) .35f else .55f)))
    }
}

/** The title (shrinks a little when long, never cut off), the original name and the door colour line */
@Composable
internal fun TitleWords(
    title: String,
    originalTitle: String?,
    accent: Color,
    wide: Boolean,
) {
    val original = originalTitle?.takeIf { it.isNotBlank() && !it.equals(title, ignoreCase = true) }
    val size: TextUnit =
        when {
            !wide && title.length > 40 -> 22.sp
            !wide && title.length > 24 -> 26.sp
            !wide -> 30.sp
            title.length > 52 -> 26.sp
            title.length > 30 || original != null -> 32.sp
            else -> 40.sp
        }
    val extras = LocalTitleExtras.current
    // The title's own logo art in place of the typed name. Long or odd-shaped logos (anime has plenty)
    // would shrink until they can't be read, so those keep the typed name (Ben 2026-11-21).
    var logoBad by remember(extras.logoUrl) { mutableStateOf(false) }
    var logoReady by remember(extras.logoUrl) { mutableStateOf(false) }
    val logoUrl = extras.logoUrl?.takeIf { !logoBad }
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        if (logoUrl != null) {
            AsyncImage(
                model = logoUrl,
                contentDescription = title,
                contentScale = ContentScale.Fit,
                alignment = Alignment.BottomStart,
                onSuccess = {
                    val w = it.result.image.width
                    val h = it.result.image.height
                    if (h <= 0 || w <= 0 || !logoFits(w.toFloat() / h)) logoBad = true else logoReady = true
                },
                onError = { logoBad = true },
                modifier =
                    Modifier
                        .height(if (wide) 86.dp else 64.dp)
                        .widthIn(max = if (wide) 360.dp else 260.dp),
            )
        }
        if (logoUrl == null || !logoReady) {
            Text(
                text = title,
                color = BenflixColors.Text,
                fontSize = size,
                lineHeight = size * 1.1f,
                fontFamily = com.github.damontecres.wholphin.ui.theme.GlowfinDisplayFont,
                fontWeight = com.github.damontecres.wholphin.ui.theme.BenflixWeight.BigName,
                maxLines = if (wide) 2 else 3,
                overflow = TextOverflow.Ellipsis,
            )
        }
        if (original == null && !extras.tagline.isNullOrBlank()) {
            Text(
                text = extras.tagline.orEmpty(),
                color = BenflixColors.Soft,
                fontSize = BenflixType.small,
                fontStyle = androidx.compose.ui.text.font.FontStyle.Italic,
                fontWeight = FontWeight.Medium,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        if (original != null) {
            Text(
                text = original,
                color = BenflixColors.Muted,
                fontSize = BenflixType.small,
                fontWeight = FontWeight.Medium,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        Box(
            Modifier
                .padding(top = 4.dp)
                .size(width = 44.dp, height = 4.dp)
                .background(accent, BenflixShapes.Small),
        )
    }
}

/**
 * Does a logo this shape (width / height) read well in the title's spot? Very wide ones (long anime
 * names) shrink to a thin strip, and tall or square ones turn into a small busy stamp.
 */
internal fun logoFits(ratio: Float): Boolean = ratio in 2f..5f

/**
 * Glowfin details pages (Ben's "fresh" pick): the title box. Always the same size and spot, so the page never
 * moves. The logo shows only when it's about 2 to 5 times wider than tall; otherwise (stacked, square, very
 * thin, or no logo) the name shows as text, getting smaller for long names: up to 3 lines on TV, 4 on phones.
 * No original name and no colour line under it.
 */
@Composable
internal fun TitleBox(
    title: String,
    wide: Boolean,
    modifier: Modifier = Modifier,
    height: Dp = if (wide) 72.dp else 64.dp,
    width: Dp = if (wide) 320.dp else 260.dp,
    /**
     * Ben 2026-11-23 (logo plan): details pages show the full logo in any shape (stacked, square, very wide), shrunk
     * to fit this fixed box. The name shows only when there's no logo or it won't load.
     */
    anyShape: Boolean = false,
) {
    val extras = LocalTitleExtras.current
    // The logo being shown: the title's own, or (details pages) one Tower found when it had none or it broke
    var logoUrl by remember(extras.logoUrl) { mutableStateOf(extras.logoUrl) }
    var asked by remember(extras.logoUrl) { mutableStateOf(false) }
    var logoReady by remember(logoUrl) { mutableStateOf(false) }
    val findLogo = extras.findLogo
    LaunchedEffect(logoUrl, asked) {
        if (logoUrl == null && !asked && anyShape && findLogo != null) {
            asked = true
            val found = findLogo()
            if (found != null && found != extras.logoUrl) logoUrl = found
        }
    }
    // A logo drawn in a dark colour is drawn in white, like the rest of the words (Ben 2026-11-22)
    val logoLight = rememberImageLight(logoUrl)
    val whiteLogo = logoLight != null && logoLight < DARK_LOGO
    Box(contentAlignment = Alignment.BottomStart, modifier = modifier.height(height).widthIn(max = width)) {
        val shown = logoUrl
        if (shown != null) {
            AsyncImage(
                model = shown,
                contentDescription = title,
                contentScale = ContentScale.Fit,
                alignment = Alignment.BottomStart,
                onSuccess = {
                    val w = it.result.image.width
                    val h = it.result.image.height
                    if (h <= 0 || w <= 0 || (!anyShape && !logoFits(w.toFloat() / h))) logoUrl = null else logoReady = true
                },
                onError = { logoUrl = null },
                colorFilter =
                    if (whiteLogo) {
                        androidx.compose.ui.graphics.ColorFilter
                            .tint(BenflixColors.Text)
                    } else {
                        null
                    },
                modifier = Modifier.height(height).widthIn(max = width).alpha(if (logoReady) 1f else 0f),
            )
        }
        // (any-shape logos: nothing shows while the logo loads, so the name never flashes up first)
        if (logoUrl == null || (!logoReady && !anyShape)) {
            val lines = if (wide) 3 else 4
            val start =
                when {
                    title.length <= 16 -> if (wide) 36.sp else 30.sp
                    title.length <= 30 -> if (wide) 28.sp else 24.sp
                    else -> if (wide) 22.sp else 20.sp
                }
            // Long names shrink until they fit the box (never cut off unless they are very, very long)
            var size by remember(title, wide) { mutableStateOf(start) }
            Text(
                text = title,
                color = BenflixColors.Text,
                fontSize = size,
                lineHeight = size * 1.08f,
                fontFamily = com.github.damontecres.wholphin.ui.theme.GlowfinDisplayFont,
                fontWeight = com.github.damontecres.wholphin.ui.theme.BenflixWeight.BigName,
                maxLines = lines,
                overflow = TextOverflow.Ellipsis,
                onTextLayout = { if (it.hasVisualOverflow && size.value > 15f) size = (size.value - 2f).sp },
            )
        }
    }
}

/**
 * The story you can open (Ben's "fresh" pick): the full story plus the details (studio, first aired,
 * country, genres, and the file and size for the admin) in one tall panel from the right. Back closes it.
 */
@Composable
internal fun TitleDetailsPanel(
    title: String,
    story: String?,
    details: List<TitleTab>,
    onDismiss: () -> Unit,
) {
    BenflixPanelDialog(onDismissRequest = onDismiss) {
        val close = remember { FocusRequester() }
        val words = rememberRemoteScroll(closedTop = true)
        StartAtFirstLine(words, close)
        RemoteScrollColumn(state = words, spacing = 14.dp, modifier = Modifier.fillMaxWidth()) {
            Text("Story and details", color = BenflixColors.Text, fontSize = BenflixType.rowName, fontWeight = FontWeight.SemiBold)
            Text(title, color = BenflixColors.Muted, fontSize = BenflixType.small, fontWeight = FontWeight.Medium)
            if (!story.isNullOrBlank()) {
                Text(story, color = BenflixColors.Soft, fontSize = BenflixType.body, lineHeight = BenflixType.body * 1.5f)
            }
            val scope = remember { TitleTabScope(side = 0.dp, wide = false) }
            details.forEach { it.content(scope) }
            CalmPanelRow("Close", onClick = onDismiss, modifier = Modifier.focusRequester(close))
        }
    }
}

/** "4K" "Dolby Vision" "Atmos" "CC": small quiet tags saying what you're about to get */
@Composable
internal fun QualityChips() {
    val chips = LocalTitleExtras.current.chips
    if (chips.isEmpty()) return
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        chips.forEach { chip ->
            Text(
                text = chip,
                color = BenflixColors.Soft,
                fontSize = BenflixType.tag,
                fontWeight = FontWeight.Medium,
                maxLines = 1,
                modifier =
                    Modifier
                        .border(1.dp, BenflixColors.Muted.copy(alpha = .45f), BenflixShapes.Small)
                        .padding(horizontal = 6.dp, vertical = 1.dp),
            )
        }
    }
}

/**
 * Jellyfin feel T2 (Ben 2026-12-16): "Ends 9:42 PM", the time this would finish if you pressed Play right now, like
 * Jellyfin's own title page. Counts from where you are when it is part watched. TV only (a phone's line has no
 * room for it). Null when the length isn't known.
 */
@Composable
fun endsAtWords(item: com.github.damontecres.wholphin.data.model.BaseItem?): String? {
    val isTv = rememberIsTv()
    val context = androidx.compose.ui.platform.LocalContext.current
    val clock = com.github.damontecres.wholphin.ui.util.LocalClock.current
    val length = (item?.data?.runTimeTicks ?: 0L).coerceAtLeast(0L)
    val at = item?.data?.userData?.playbackPositionTicks ?: 0L
    val leftSeconds = (length - at.coerceIn(0L, length)) / TICKS_A_SECOND
    // The clock ticks every couple of seconds; the words only change once a minute, and only then is the page told
    val words by remember(isTv, leftSeconds, clock) {
        androidx.compose.runtime.derivedStateOf<String?> {
            if (!isTv || leftSeconds < 60) {
                null
            } else {
                "Ends " +
                    com.github.damontecres.wholphin.ui
                        .formatTime(context, clock.now.value.plusSeconds(leftSeconds))
            }
        }
    }
    return words
}

private const val TICKS_A_SECOND = 10_000_000L

/** "2024 · [PG-13] · 2h 46m · Sci-fi · Adventure" */
@Composable
internal fun InfoLine(
    info: String,
    rating: String?,
) {
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        if (!rating.isNullOrBlank()) {
            Text(
                text = rating,
                color = BenflixColors.Soft,
                fontSize = BenflixType.tag,
                fontWeight = FontWeight.Medium,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier =
                    Modifier
                        .background(BenflixColors.Raised.copy(alpha = .8f), BenflixShapes.Small)
                        .padding(horizontal = 6.dp, vertical = 1.dp),
            )
        }
        if (info.isNotBlank()) {
            Text(
                text = info,
                color = BenflixColors.Soft,
                fontSize = BenflixType.body,
                fontWeight = FontWeight.Medium,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

/**
 * A title page button: the first is the main one with its full words, the rest have an icon and a word.
 * A greyed-out one ([TitleButton.off]) is faded but still reachable; pressing it does nothing (phones
 * show why).
 */
@Composable
internal fun TitleButtonView(
    button: TitleButton,
    primary: Boolean,
    big: Boolean,
    onFocus: (Boolean) -> Unit,
    modifier: Modifier = Modifier,
    fill: Boolean = false,
    onOffTap: (String) -> Unit = {},
    /** Calm A1: the main button is full white only while nothing else in its row has the remote */
    lit: Boolean = true,
) {
    // Calm (batches 7-8, Ben 2026-12-02): every page built on this frame (albums, books, channels) gets the approved
    // title page buttons: the main one with its words, round ones whose word shows when the remote is on them
    if (GlowfinTheme.calm) {
        CalmTitleButton(
            button = button,
            primary = primary,
            big = big,
            lit = primary && lit,
            onFocus = onFocus,
            modifier = modifier,
            fill = fill,
            onOffTap = onOffTap,
            showProgress = true,
        )
        return
    }
    // Glowfin "fresh" pick: round buttons, see-through so the art shows through them (a plain
    // see-through fill, no blur, so it stays smooth on weak TVs).
    val shape = BenflixShapes.Pill
    val clear = Color.White.copy(alpha = .14f)
    val rest = if (primary) mainAtRest(shape, clear) else plainAtRest(clear)
    var hasFocus by remember { mutableStateOf(false) }
    val content = if (hasFocus) BenflixColors.OnFocusFill else rest.words
    val off = button.off
    Surface(
        onClick = { if (off != null) onOffTap(off) else button.onClick() },
        shape = ClickableSurfaceDefaults.shape(shape),
        colors = rest.surfaceColors(),
        border = rest.surfaceBorder(shape),
        scale = ClickableSurfaceDefaults.scale(focusedScale = 1f),
        modifier =
            modifier
                .then(if (primary) Modifier else Modifier.border(1.dp, Color.White.copy(alpha = .22f), shape))
                .alpha(if (off != null) .45f else 1f)
                .onFocusChanged {
                    hasFocus = it.isFocused
                    onFocus(it.isFocused)
                },
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp, if (fill) Alignment.CenterHorizontally else Alignment.Start),
            modifier =
                Modifier
                    .then(if (fill) Modifier.fillMaxWidth() else Modifier)
                    .padding(horizontal = if (big) 22.dp else 16.dp, vertical = if (big) 13.dp else 10.dp),
        ) {
            BenflixIconImage(button.icon, color = content, size = if (big) 22.dp else 18.dp)
            Text(
                text = button.label,
                color = content,
                fontSize = if (big) BenflixType.lead else BenflixType.body,
                fontWeight = FontWeight.Medium,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            // Phones (Ben's pick): the full-width Resume also says the time left inside it. TVs keep it on the line
            // under the buttons, so the other buttons never move.
            val inside = button.note
            if (fill && button.progress != null && inside != null) {
                Text(
                    text = inside,
                    color = content.copy(alpha = .7f),
                    fontSize = if (big) BenflixType.lead else BenflixType.body,
                    fontWeight = FontWeight.Medium,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
        // Resume: how far you are, drawn over the bottom edge inside the button (no extra height or width)
        val progress = button.progress
        if (progress != null) {
            Box(
                Modifier
                    .matchParentSize()
                    .padding(start = 18.dp, end = 18.dp, bottom = 5.dp),
            ) {
                Box(
                    Modifier
                        .align(Alignment.BottomStart)
                        .fillMaxWidth()
                        .height(3.dp)
                        .clip(BenflixShapes.Small)
                        .background(content.copy(alpha = .18f)),
                ) {
                    Box(
                        Modifier
                            .fillMaxWidth(progress.coerceIn(.02f, 1f))
                            .fillMaxHeight()
                            .background(content),
                    )
                }
            }
        }
    }
}

/** Phones: the other buttons as an icon with a small word under it */
@Composable
internal fun PhoneIconButton(
    button: TitleButton,
    onOffTap: (String) -> Unit,
) {
    if (GlowfinTheme.calm) {
        CalmPhoneIconButton(button, onOffTap)
        return
    }
    val shape = BenflixShapes.Card
    val off = button.off
    Surface(
        border =
            com.github.damontecres.wholphin.ui.theme
                .benflixFocusBorder(shape),
        onClick = { if (off != null) onOffTap(off) else button.onClick() },
        shape = ClickableSurfaceDefaults.shape(shape),
        colors =
            ClickableSurfaceDefaults.colors(
                containerColor = Color.Transparent,
                contentColor = BenflixColors.Text,
                focusedContainerColor = BenflixColors.FocusRow,
                focusedContentColor = BenflixColors.Text,
                pressedContainerColor = BenflixColors.FocusRow,
                pressedContentColor = BenflixColors.Text,
            ),
        scale = ClickableSurfaceDefaults.scale(focusedScale = 1f),
        modifier = Modifier.alpha(if (off != null) .45f else 1f),
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(4.dp),
            modifier = Modifier.widthIn(min = 64.dp).padding(horizontal = 6.dp, vertical = 6.dp),
        ) {
            BenflixIconImage(button.icon, color = BenflixColors.Text, size = 22.dp)
            Text(
                text = button.label,
                color = BenflixColors.Soft,
                fontSize = BenflixType.tag,
                fontWeight = FontWeight.Medium,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.widthIn(max = 84.dp),
            )
        }
    }
}

/** The line of tabs: underlined white for the one you're on. On TV a tab opens as soon as you land on it. */
@Composable
private fun TabLine(
    tabs: List<TitleTab>,
    tab: Int,
    onTab: (Int) -> Unit,
    wide: Boolean,
    firstTab: FocusRequester,
    selected: FocusRequester,
    modifier: Modifier = Modifier,
    /** Where Down goes: the open tab's content (the tab bar rule, see [tabLineDown]) */
    down: FocusRequester? = null,
) {
    if (GlowfinTheme.calm) {
        CalmTabLine(tabs = tabs, tab = tab, onTab = onTab, wide = wide, selected = selected, modifier = modifier, down = down)
        return
    }
    LazyRow(
        horizontalArrangement = Arrangement.spacedBy(if (wide) 30.dp else 22.dp),
        contentPadding = if (wide) PaddingValues(0.dp) else PaddingValues(horizontal = BenflixSpace.phoneEdge),
        modifier = modifier.fillMaxWidth().tabLineDown(down).focusRestorer(selected),
    ) {
        itemsIndexed(tabs, key = { _, it -> it.name }) { index, t ->
            val on = index == tab
            val shape = BenflixShapes.Small
            Surface(
                onClick = { onTab(index) },
                shape = ClickableSurfaceDefaults.shape(shape),
                colors =
                    ClickableSurfaceDefaults.colors(
                        containerColor = Color.Transparent,
                        contentColor = BenflixColors.Text,
                        focusedContainerColor = Color.Transparent,
                        focusedContentColor = BenflixColors.Text,
                        pressedContainerColor = Color.Transparent,
                        pressedContentColor = BenflixColors.Text,
                    ),
                border = doorFocusBorder(shape),
                scale = ClickableSurfaceDefaults.scale(focusedScale = 1f),
                modifier =
                    Modifier
                        .then(if (on) Modifier.focusRequester(selected) else Modifier)
                        .then(if (index == 0) Modifier.focusRequester(firstTab) else Modifier)
                        .onFocusChanged { if (it.isFocused && index != tab) onTab(index) },
            ) {
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 4.dp),
                ) {
                    Text(
                        text = t.name,
                        color = if (on) BenflixColors.Text else BenflixColors.Muted,
                        fontSize = if (wide) BenflixType.lead else BenflixType.body,
                        fontWeight = if (on) FontWeight.ExtraBold else FontWeight.SemiBold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Box(
                        Modifier
                            .padding(top = 5.dp)
                            .height(3.dp)
                            .width(28.dp)
                            .background(if (on) BenflixColors.Text else Color.Transparent, BenflixShapes.Small),
                    )
                }
            }
        }
    }
}

// ---------- Pieces tabs are made of ----------

/**
 * The Overview tab: the whole story, the slim strip of scores, language and who made it, then the
 * Details list (studio, released, genres, country, and the file for the admin). On TV the story sits on
 * the left and Details on the right; a very long story is cut at 6 lines and More opens the rest.
 * Phones show everything one under the other.
 */
@Composable
fun TitleOverview(
    scope: TitleTabScope,
    title: String,
    story: String?,
    strip: List<StripPart>,
    modifier: Modifier = Modifier,
    extra: (@Composable () -> Unit)? = null,
    details: List<Pair<String, String>> = emptyList(),
    /** Easier to use 24: the lines of Details whose words can be pressed, by the line's name */
    links: Map<String, List<TitleLink>> = emptyMap(),
) {
    var showStory by remember { mutableStateOf(false) }
    // (a part already in Details, like "Network CBS", isn't said twice)
    val shownStrip =
        remember(strip, details, links) { strip.filter { p -> p.label !in links && details.none { it.first == p.label } } }
    val hasLeft = !story.isNullOrBlank() || shownStrip.isNotEmpty() || extra != null
    val left: @Composable (Modifier) -> Unit = { m ->
        var cut by remember(story) { mutableStateOf(false) }
        Column(verticalArrangement = Arrangement.spacedBy(10.dp), modifier = m) {
            if (!story.isNullOrBlank()) {
                Text(
                    text = story,
                    color = BenflixColors.Soft,
                    fontSize = BenflixType.body,
                    lineHeight = BenflixType.body * 1.4f,
                    maxLines = if (scope.wide) 6 else Int.MAX_VALUE,
                    overflow = TextOverflow.Ellipsis,
                    onTextLayout = { cut = it.hasVisualOverflow },
                )
                // DT6: the word lines up with the story's left edge (its focus pad sits outside it)
                if (cut) TitleTextLink("More", onClick = { showStory = true }, modifier = Modifier.offset(x = (-6).dp))
            }
            if (shownStrip.isNotEmpty()) {
                val text =
                    remember(shownStrip) {
                        buildAnnotatedString {
                            shownStrip.forEachIndexed { i, p ->
                                if (i > 0) append("     ")
                                withStyle(SpanStyle(color = BenflixColors.Muted, fontWeight = FontWeight.SemiBold)) { append(p.label) }
                                if (p.value != null) {
                                    append(" ")
                                    withStyle(SpanStyle(color = BenflixColors.Text, fontWeight = FontWeight.SemiBold)) { append(p.value) }
                                }
                            }
                        }
                    }
                Text(text = text, fontSize = BenflixType.small, maxLines = 2, overflow = TextOverflow.Ellipsis)
            }
            extra?.invoke()
        }
    }
    if (scope.wide && details.isNotEmpty()) {
        // TV: side by side in one short block, so all of it fits on the screen at once
        // DT10: the Details side keeps clear of the screen's edge even when the open side menu slides the page
        // right, and long values wrap onto a second line instead of being cut off
        Row(
            horizontalArrangement = Arrangement.spacedBy(40.dp),
            modifier =
                modifier
                    .padding(
                        start = scope.side,
                        end =
                            scope.side +
                                com.github.damontecres.wholphin.ui.nav
                                    .railPush(false),
                    ).fillMaxWidth(),
        ) {
            if (hasLeft) left(Modifier.weight(1.2f).widthIn(max = 760.dp))
            if (details.isNotEmpty()) {
                TitleDetailsList(details, wide = true, modifier = Modifier.weight(1f).widthIn(max = 560.dp), links = links)
            }
        }
    } else {
        Column(
            verticalArrangement = Arrangement.spacedBy(16.dp),
            modifier =
                modifier
                    .padding(start = scope.side, end = scope.side)
                    .then(if (scope.wide) Modifier.widthIn(max = 760.dp) else Modifier.fillMaxWidth()),
        ) {
            if (hasLeft) left(Modifier.fillMaxWidth())
            if (details.isNotEmpty()) TitleDetailsList(details, wide = false, links = links)
        }
    }
    if (showStory && !story.isNullOrBlank()) {
        TitleStoryPanel(title = title, story = story, onDismiss = { showStory = false })
    }
}

/** The Details list beside (TV) or under (phones) the story: a quiet label, then the words */
@Composable
fun TitleDetailsList(
    details: List<Pair<String, String>>,
    wide: Boolean,
    modifier: Modifier = Modifier,
    links: Map<String, List<TitleLink>> = emptyMap(),
) {
    // (a line only the links know, like Director, goes first)
    val lines = remember(details, links) { links.keys.filter { k -> details.none { it.first == k } }.map { it to "" } + details }
    Column(verticalArrangement = Arrangement.spacedBy(if (wide) 4.dp else 6.dp), modifier = modifier) {
        Text("Details", color = BenflixColors.Text, fontSize = BenflixType.body, fontWeight = FontWeight.Medium)
        lines.forEach { (label, value) ->
            Row(verticalAlignment = if (label in links) Alignment.CenterVertically else Alignment.Top) {
                Text(
                    text = label,
                    color = BenflixColors.Muted,
                    fontSize = BenflixType.small,
                    fontWeight = FontWeight.Medium,
                    modifier = Modifier.width(if (wide) 96.dp else 84.dp),
                )
                val pressed = links[label]
                if (pressed != null) {
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.offset(x = (-6).dp)) {
                        pressed.forEach { DetailLink(it, wide) }
                    }
                    return@Row
                }
                Text(
                    text = value,
                    color = BenflixColors.Soft,
                    fontSize = BenflixType.small,
                    maxLines = 3,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }
}

/** Easier to use 24: a genre, studio or name in Details. White words with a thin line under them, white fill when lit */
@Composable
private fun DetailLink(
    link: TitleLink,
    wide: Boolean,
) {
    Surface(
        onClick = link.onClick,
        shape = ClickableSurfaceDefaults.shape(BenflixShapes.Small),
        colors =
            ClickableSurfaceDefaults.colors(
                containerColor = Color.Transparent,
                contentColor = BenflixColors.Text,
                focusedContainerColor = BenflixColors.FocusFill,
                focusedContentColor = BenflixColors.OnFocusFill,
                pressedContainerColor = BenflixColors.FocusFill,
                pressedContentColor = BenflixColors.OnFocusFill,
            ),
        scale = ClickableSurfaceDefaults.scale(focusedScale = 1f),
    ) {
        Text(
            text = link.words,
            fontSize = BenflixType.small,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            textDecoration = TextDecoration.Underline,
            // (a finger needs more room than the remote)
            modifier = Modifier.padding(horizontal = 6.dp, vertical = if (wide) 1.dp else 7.dp),
        )
    }
}

/** A small focusable word link like "More" */
@Composable
fun TitleTextLink(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val shape = BenflixShapes.Small
    Surface(
        onClick = onClick,
        shape = ClickableSurfaceDefaults.shape(shape),
        colors =
            ClickableSurfaceDefaults.colors(
                containerColor = Color.Transparent,
                contentColor = BenflixColors.Text,
                focusedContainerColor = BenflixColors.FocusRow,
                focusedContentColor = BenflixColors.Text,
                pressedContainerColor = BenflixColors.FocusRow,
                pressedContentColor = BenflixColors.Text,
            ),
        border = doorFocusBorder(shape),
        scale = ClickableSurfaceDefaults.scale(focusedScale = 1f),
        modifier = modifier,
    ) {
        Text(
            text = text,
            color = BenflixColors.Text,
            fontSize = BenflixType.small,
            fontWeight = FontWeight.Medium,
            modifier = Modifier.padding(horizontal = 6.dp, vertical = 3.dp),
        )
    }
}

/** Words longer than their panel start at the first line, and Down reads on to [close]. Short ones start on it. */
@Composable
private fun StartAtFirstLine(
    words: RemoteScroll,
    close: FocusRequester,
) {
    val isTv = rememberIsTv()
    LaunchedEffect(Unit) {
        snapshotFlow { words.scroll.viewportSize }.first { it > 0 }
        if (!isTv || !words.enterTop()) close.tryRequestFocus()
    }
}

/** The whole story, in the one Benflix panel (side panel on TV, sheet on phones). Long ones scroll. */
@Composable
fun TitleStoryPanel(
    title: String,
    story: String,
    onDismiss: () -> Unit,
) {
    BenflixPanelDialog(onDismissRequest = onDismiss) {
        val close = remember { FocusRequester() }
        val words = rememberRemoteScroll(closedTop = true)
        StartAtFirstLine(words, close)
        RemoteScrollColumn(state = words, spacing = 14.dp, modifier = Modifier.fillMaxWidth()) {
            Text("The story", color = BenflixColors.Text, fontSize = BenflixType.rowName, fontWeight = FontWeight.SemiBold)
            Text(title, color = BenflixColors.Muted, fontSize = BenflixType.small, fontWeight = FontWeight.Medium)
            Text(story, color = BenflixColors.Soft, fontSize = BenflixType.body, lineHeight = BenflixType.body * 1.5f)
            CalmPanelRow("Close", onClick = onDismiss, modifier = Modifier.focusRequester(close))
        }
    }
}

/**
 * The More panel (calm T6): one plain dark panel over a black dim, rows of words only, the remote a white bar with
 * black words, "You only" as quiet grey words on the right. Back closes it.
 */
@Composable
fun TitleMorePanel(
    title: String,
    items: List<TitleMoreItem>,
    onDismiss: () -> Unit,
) {
    BenflixPanelDialog(onDismissRequest = onDismiss) {
        val first = remember { FocusRequester() }
        LaunchedEffect(Unit) { first.tryRequestFocus() }
        Column(
            verticalArrangement = Arrangement.spacedBy(2.dp),
            modifier = Modifier.fillMaxWidth().verticalScroll(rememberScrollState()),
        ) {
            Text("More", color = BenflixColors.Text, fontSize = BenflixType.rowName, fontWeight = FontWeight.SemiBold)
            Text(
                title,
                color = BenflixColors.Soft,
                fontSize = BenflixType.small,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.padding(bottom = 12.dp),
            )
            items.forEachIndexed { index, item ->
                CalmPanelRow(
                    label = item.label,
                    note = if (item.youOnly) "You only" else null,
                    onClick = {
                        onDismiss()
                        item.onClick()
                    },
                    modifier = if (index == 0) Modifier.focusRequester(first) else Modifier,
                )
            }
        }
    }
}

/** One line in a calm panel: words only; the remote is a white bar with black words */
@Composable
fun CalmPanelRow(
    label: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    note: String? = null,
) {
    Surface(
        onClick = onClick,
        shape = ClickableSurfaceDefaults.shape(BenflixShapes.Card),
        colors =
            ClickableSurfaceDefaults.colors(
                containerColor = Color.Transparent,
                contentColor = BenflixColors.Text,
                focusedContainerColor = BenflixColors.FocusFill,
                focusedContentColor = BenflixColors.OnFocusFill,
                pressedContainerColor = BenflixColors.FocusFill,
                pressedContentColor = BenflixColors.OnFocusFill,
            ),
        scale = ClickableSurfaceDefaults.scale(focusedScale = 1f),
        modifier = modifier.fillMaxWidth().padding(horizontal = 0.dp),
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.fillMaxWidth().height(44.dp).padding(horizontal = 14.dp),
        ) {
            Text(
                text = label,
                fontSize = BenflixType.body,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f),
            )
            if (note != null) {
                Text(text = note, color = BenflixColors.Muted, fontSize = BenflixType.tag, maxLines = 1)
            }
        }
    }
}

/**
 * A row of posters inside a tab: one row on TV (press Down to reach it), 3 across on phones.
 * [name] shows above it when a tab holds more than one row. [current] gets a "You are here" tag.
 */
@Composable
fun TitlePosterRow(
    scope: TitleTabScope,
    items: List<BaseItem>,
    onClick: (BaseItem) -> Unit,
    name: String? = null,
    current: BaseItem? = null,
) {
    val list = remember(items) { items.distinctBy { it.id } }
    if (list.isEmpty()) return
    val others = remember(list, current) { list.filter { it.id != current?.id } }
    TitleNamedRow(name, scope, Modifier.padding(bottom = if (scope.wide) 16.dp else 20.dp)) {
        if (scope.wide) {
            CoverRowMotion(scope.side) {
                LazyRow(
                    contentPadding = PaddingValues(horizontal = scope.side),
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    itemsIndexed(list, key = { _, it -> it.id.toString() }) { _, item ->
                        val here = current != null && item.id == current.id
                        Box {
                            // Finish F4: the same 120 wide as every other row of covers on TV (these were 96)
                            DoorPoster(
                                item = item,
                                width =
                                    if (name !=
                                        null
                                    ) {
                                        scope.namedCover
                                    } else {
                                        scope.cover
                                    },
                                showName = false,
                                onClick = {
                                    if (!here) {
                                        TitleTrail.from(others, item)
                                        onClick(item)
                                    }
                                },
                            )
                            if (here) {
                                Text(
                                    "You are here",
                                    color = BenflixColors.Text,
                                    fontSize = BenflixType.badge,
                                    fontWeight = FontWeight.Medium,
                                    // (on its cover: under it there is no room above the bottom of the screen)
                                    modifier =
                                        Modifier
                                            .align(Alignment.BottomStart)
                                            .padding(5.dp)
                                            .background(BenflixColors.Tray, BenflixShapes.Small)
                                            .padding(horizontal = 5.dp, vertical = 1.dp),
                                )
                            }
                        }
                    }
                }
            }
        } else {
            TitleGrid(scope, list.size) { index, width ->
                val item = list[index]
                DoorPoster(item = item, width = width, showName = true, onClick = { if (current?.id != item.id) onClick(item) })
            }
        }
    }
}

/**
 * A row inside a tab with its small [name] over it (null = no name). The two always move as one, so going to the row
 * never leaves its name half under the tab line (Ben 2026-12-28). There is no way to draw the name on its own on purpose.
 */
@Composable
fun TitleNamedRow(
    name: String?,
    scope: TitleTabScope,
    modifier: Modifier = Modifier,
    /** A little space above, when it follows other words in the same tab */
    top: Boolean = false,
    row: @Composable () -> Unit,
) {
    Column(modifier.fillMaxWidth().padding(top = if (top) 16.dp else 0.dp).scrollAsOneBlock()) {
        if (name != null) {
            Text(
                text = name,
                color = BenflixColors.Text,
                fontSize = BenflixType.body,
                fontWeight = FontWeight.Medium,
                modifier = Modifier.padding(start = scope.side, end = scope.side, bottom = 8.dp),
            )
        }
        row()
    }
}

/** Phones: [count] things 3 across, each [width] wide */
@Composable
fun TitleGrid(
    scope: TitleTabScope,
    count: Int,
    across: Int = 3,
    cell: @Composable (index: Int, width: Dp) -> Unit,
) {
    BoxWithConstraints(Modifier.fillMaxWidth().padding(horizontal = scope.side)) {
        val gap = 10.dp
        val w = (maxWidth - gap * (across - 1)) / across
        Column(verticalArrangement = Arrangement.spacedBy(gap)) {
            (0 until count).chunked(across).forEach { row ->
                Row(horizontalArrangement = Arrangement.spacedBy(gap)) {
                    row.forEach { cell(it, w) }
                    repeat(across - row.size) { Spacer(Modifier.width(w)) }
                }
            }
        }
    }
}

/** A plain message when a tab has nothing yet */
@Composable
fun TitleEmpty(
    text: String,
    scope: TitleTabScope,
) {
    Text(text, color = BenflixColors.Muted, fontSize = BenflixType.body, modifier = Modifier.padding(horizontal = scope.side))
}

/**
 * A shade over the title picture, or on the Glass theme the same shape rubbed out of the picture so the colour behind
 * the page shows through. Rubbing out needs the page under it in its own layer ([TitleRowsPage] does that).
 */
private fun Modifier.shadeOrErase(
    brush: androidx.compose.ui.graphics.Brush,
    erase: Boolean,
): Modifier =
    if (erase) {
        drawBehind { drawRect(brush, blendMode = androidx.compose.ui.graphics.BlendMode.DstOut) }
    } else {
        background(brush)
    }
