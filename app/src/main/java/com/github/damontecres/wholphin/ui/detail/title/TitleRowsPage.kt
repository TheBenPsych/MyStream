package com.github.damontecres.wholphin.ui.detail.title

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.LocalBringIntoViewSpec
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
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.focusRestorer
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.tv.material3.ClickableSurfaceDefaults
import androidx.tv.material3.LocalTextStyle
import androidx.tv.material3.Text
import coil3.request.ImageRequest
import com.github.damontecres.wholphin.ui.LocalImageUrlService
import com.github.damontecres.wholphin.ui.components.BenflixIconImage
import com.github.damontecres.wholphin.ui.main.BigWords
import com.github.damontecres.wholphin.ui.main.HOME_SIZE
import com.github.damontecres.wholphin.ui.main.LightPicture
import com.github.damontecres.wholphin.ui.main.LightSize
import com.github.damontecres.wholphin.ui.main.PICTURE_END
import com.github.damontecres.wholphin.ui.main.coverForColors
import com.github.damontecres.wholphin.ui.main.homeGrow
import com.github.damontecres.wholphin.ui.main.homePictureTall
import com.github.damontecres.wholphin.ui.main.homeTopTall
import com.github.damontecres.wholphin.ui.main.homeWordsWide
import com.github.damontecres.wholphin.ui.nav.LocalTopBarOverlap
import com.github.damontecres.wholphin.ui.nav.ReturnSpot
import com.github.damontecres.wholphin.ui.nav.TitleTrail
import com.github.damontecres.wholphin.ui.nav.tabLineDown
import com.github.damontecres.wholphin.ui.nav.underRail
import com.github.damontecres.wholphin.ui.theme.BenflixColors
import com.github.damontecres.wholphin.ui.theme.BenflixShapes
import com.github.damontecres.wholphin.ui.theme.BenflixSpace
import com.github.damontecres.wholphin.ui.theme.BenflixType
import com.github.damontecres.wholphin.ui.theme.Glowfin
import com.github.damontecres.wholphin.ui.theme.HomeLight
import com.github.damontecres.wholphin.ui.theme.KidsLook
import com.github.damontecres.wholphin.ui.theme.fadingSurfaceColors
import com.github.damontecres.wholphin.ui.theme.lightAmount
import com.github.damontecres.wholphin.ui.theme.mainAtRest
import com.github.damontecres.wholphin.ui.theme.plainAtRest
import com.github.damontecres.wholphin.ui.theme.rememberGlassWashOn
import com.github.damontecres.wholphin.ui.theme.surfaceBorder
import com.github.damontecres.wholphin.ui.touch.isTvKnown
import com.github.damontecres.wholphin.ui.touch.rememberIsTv
import com.github.damontecres.wholphin.ui.tryRequestFocus
import com.github.damontecres.wholphin.ui.util.FirstRowPinBringIntoViewSpec
import com.github.damontecres.wholphin.ui.util.LazyColumn
import com.github.damontecres.wholphin.ui.util.RemoteScrollColumn
import com.github.damontecres.wholphin.ui.util.Surface
import com.github.damontecres.wholphin.ui.util.TabRowsBringIntoViewSpec
import com.github.damontecres.wholphin.ui.util.itemsIndexed
import com.github.damontecres.wholphin.ui.util.rememberRemoteScroll
import kotlinx.coroutines.delay
import org.jellyfin.sdk.model.api.ImageType

/*
 * Calm title pages (calm redesign batch 5, Ben 2026-12-02): movies, shows and episodes.
 *
 * TV (and phones or tablets on their side), drawn at the TCL's 960 x 540 with everything in fixed places, so
 * nothing on the page ever moves or jumps (T1):
 *   - the picture stands at the top right on the logo's five lines, whole and with rounded corners, and the page
 *     takes its colours, like Home (Light Trails part 2, Ben 2026-12-26). A cover (music, books,
 *     games, actors) stands there in its own shape. Kids keep a picture that fills the screen and fades away on the
 *     left and at the bottom
 *   - the full logo (or the name) top left, under it the facts in soft grey, then the scores as icons with the
 *     quiet quality tags
 *   - the buttons (T2): the main one white with its words (A1: it goes dark grey once the remote is anywhere
 *     else, so only one thing is ever bright white); the rest are solid dark circles with a line icon,
 *     their word shows only while the remote is on them
 *   - under the buttons one quiet line with an aqua bar for how far you are ("1,071 episodes left · 378 h")
 *   - plain-word tabs (T3): Episodes, Watch order, Bonus, More like this, About. A tab opens as soon as the
 *     remote lands on it; the tab's content fills the rest of the screen
 * Phones and upright tablets (T8): the picture across the top fading to black, the logo, facts, a full-width
 * white button, dark round icon buttons with a word under, tabs you swipe, then the tab's content. Tapping
 * opens at once; a slim Play bar shows once the white button has scrolled away.
 */

/**
 * Kept for the episode rows that used to send Down from the buttons straight to their season. The calm page has
 * its tab line right under the buttons, so this is only set and never needed now.
 */
class TitleDownTarget {
    var enter: (() -> Boolean)? = null
}

val LocalTitleDownTarget = staticCompositionLocalOf<TitleDownTarget?> { null }

/** TV: where things sit, in dp from the top of the 540-high screen (the pick page's places) */
private val CALM_LOGO_TOP = 36.dp
private val CALM_LOGO_H = 78.dp
private val CALM_INFO_TOP = 124.dp
private val CALM_SCORE_TOP = 150.dp
private val CALM_BUTTONS_TOP = 184.dp
private val CALM_LINE_TOP = 232.dp

/** Jellyfin feel T1: where the quiet line sits when the small buttons carry a word under them */
private val CALM_LINE_UNDER_TOP = 245.dp
private val CALM_TABS_TOP = 266.dp
private val CALM_BODY_TOP = 312.dp

/** Standing like Home: from the bottom of the header to the buttons and to the quiet line, and the height of the tab line */
private val HOME_BUTTONS = 154.dp
private val HOME_LINE = 211.dp
private val HOME_TABS_TALL = 45.dp

/** The words along the top, level with the clock */
private val HOME_TRAIL = 27.dp

/** Covers under the tabs of such a page: the lit one's lift still fits on the screen */
private val HOME_TITLE_COVER = 104.dp

/** The same where every row has its name over it: name and covers fit whole */
private val HOME_NAMED_COVER = 92.dp
private val HOME_FACE = 72.dp

/** Under About's last row, so it can stand at the top with its name */
private val ABOUT_TAIL = 72.dp

/** The quiet line stands a little lower when the buttons have their words under them */
private val LINE_LOWER = 6.dp
private val BAR_LEAST = 48.dp

/** The shortest a button gets ([TitleButton.words]) */
private const val SHORTEST = 3

/** From here on the main button leaves the season out, so the quiet line says which episode it plays */
private const val SAYS_WHICH = 2

/** Buttons with their words inside: the gap between two, the room beside a word, and beside the main one's (its icon too) */
private val WORD_GAP = 6.dp

/** Icons with their words under them: the gap between two, and how narrow and wide one gets */
private val ICON_GAP = 10.dp
private val UNDER_LEAST = 48.dp
private val UNDER_MOST = 104.dp
private val WORD_PAD = 8.dp
private val MAIN_START = 12.dp
private val MAIN_END = 14.dp
private val MAIN_AROUND = 52.dp

/**
 * Light Trails: the picture's size and where it ends (the lines swing a little below that, and the tabs start under
 * them), the least room the words and buttons beside it keep, and how small it may get on a narrow page
 */
private const val LIGHT_WIDE = 350f
private const val LIGHT_TALL = 197f
private const val LIGHT_BOTTOM = 254f
private const val LIGHT_LEAST = .5f
private val LIGHT_WORDS = 490.dp
private val LIGHT_GAP = 16.dp

/** The widest cover: a wide game box. Most covers are square or taller and leave the words more room. */
private const val LIGHT_COVER_WIDE = 270f

/** Stands for the picture of a title that has none */
private const val NO_PICTURE = "none"

/**
 * Jellyfin feel E1: how far a tab that pins its first row may slide up into the gap under the tab line, where the
 * top of that tab's content counts as its opening line of words (the season line) and where its first row of
 * pictures can still be, and how far under the tab line the lit row then rests (room for its lift).
 */
private val CALM_BODY_LIFT = 14.dp

/** The room above any other tab's content, so the white frame and the lift of a lit cover are not cut off at the top */
private val CALM_BODY_ROOM = 10.dp
private val PIN_TOP_LINE = 40.dp
private val PIN_FIRST_ROW = 120.dp
private val PIN_SPACE = 10.dp

@OptIn(ExperimentalFoundationApi::class)
@Composable
internal fun WideRowsTitlePage(
    title: String,
    accent: Color,
    picture: TitlePicture,
    info: String,
    rating: String?,
    scores: List<StripPart>,
    story: String?,
    infoExtra: (@Composable () -> Unit)?,
    originalTitle: String?,
    buttons: List<TitleButton>,
    sections: List<TitleTab>,
    statusLine: String?,
    big: Boolean,
    modifier: Modifier,
    top: TitleTop? = null,
) {
    val isTv = rememberIsTv()
    val side = if (isTv) TitleTvSide else BenflixSpace.tvEdge
    val firstButton = remember { FocusRequester() }
    val selectedTab = remember { FocusRequester() }
    val tabBody = remember { FocusRequester() }
    var focusedButton by remember { mutableStateOf<Int?>(null) }
    // Full check 2B and 2C (Ben 2026-12-21): the page knows when the remote is on the tabs or in the tab's content, so
    // the main button goes grey then, and the tab's content slides back to its top once you go up again
    var tabsHaveFocus by remember { mutableStateOf(false) }
    var bodyHasFocus by remember { mutableStateOf(false) }
    // Easier to use 25 (Ben 2026-12-26): the row this title was opened from, for Previous and Next along the top
    val depth = remember { TitleTrail.depth() }
    val trail = remember { if (isTv && !big) TitleTrail.at(depth) else null }
    val trailSpots = remember { listOf(FocusRequester(), FocusRequester()) }
    val trailUp = trail?.let { if (it.after != null) trailSpots[1] else trailSpots[0] }
    var trailHasFocus by remember { mutableStateOf(false) }
    val onTop = focusedButton != null || tabsHaveFocus || trailHasFocus
    // The tab you're on is kept by name, so a tab that turns up later (Watch order fills in) doesn't move you
    var picked by rememberSaveable { mutableStateOf<String?>(null) }
    val tab = sections.indexOfFirst { it.name == picked }.takeIf { it >= 0 } ?: 0
    var brightArt by remember { mutableStateOf(false) }
    val baseText = LocalTextStyle.current
    val headText = remember(brightArt, baseText) { if (brightArt) baseText.copy(shadow = WORD_EDGE) else baseText }
    LaunchedEffect(Unit) {
        if (isTv) {
            delay(60)
            // Back from a title opened from this page: the remote goes back to that card, not to Play
            val landed = TitleTrail.takeLanding()
            if (landed != 0 && trail != null) {
                // Next was pressed: this page lands on Next too, so OK keeps going along the row
                (if (landed < 0 && trail.before != null) trailSpots[0] else trailUp)?.tryRequestFocus()
            } else if (!ReturnSpot.settle()) {
                firstButton.tryRequestFocus()
            }
        }
    }
    // Glass theme (Ben 2026-12-12): no solid background, so the glass colour behind the page shows; the picture draws in
    // its own layer so its edges can be rubbed out into that colour
    val glassWash = rememberGlassWashOn()
    val light = !KidsLook.on
    val cover = picture as? TitlePicture.Cover
    // The page stands exactly like Home, so OK on a title leaves its picture and words where they are (Ben 2026-12-28)
    val home = top?.takeIf { light && isTv && !big && cover == null }
    val bar = LocalTopBarOverlap.current.coerceAtLeast(BAR_LEAST)
    BoxWithConstraints(modifier = modifier.fillMaxSize().then(if (glassWash) Modifier else Modifier.background(BenflixColors.Tray))) {
        val w = maxWidth
        // The picture (or cover) is as tall as the space above the tabs. On a page too narrow for it and the words it gets smaller.
        val wide = if (cover == null) LIGHT_WIDE else (LIGHT_TALL * cover.ratio).coerceIn(LIGHT_TALL, LIGHT_COVER_WIDE)
        val grow =
            if (home !=
                null
            ) {
                homeGrow(w)
            } else {
                ((w - side - LIGHT_WORDS - LIGHT_GAP) / (wide + PICTURE_END).dp).coerceIn(LIGHT_LEAST, 1f)
            }
        val place =
            remember(grow, wide, home != null) {
                if (home != null) {
                    HOME_SIZE
                } else {
                    LightSize(wide = wide, tall = LIGHT_TALL, top = LIGHT_BOTTOM / grow - LIGHT_TALL, ownShape = cover != null)
                }
            }
        val words =
            when {
                home != null -> homeWordsWide(w)
                light -> w - side - LIGHT_GAP - (wide + PICTURE_END).dp * grow
                else -> w * .66f
            }
        val tabsTop = if (home != null) homeTopTall(w) else CALM_TABS_TOP
        val bodyTop = if (home != null) tabsTop + HOME_TABS_TALL else CALM_BODY_TOP
        // (under the side menu too, Ben 2026-11-23: no hard line where the menu ends)
        Box(
            Modifier
                .fillMaxSize()
                .underRail()
                .then(
                    if (glassWash) {
                        Modifier.graphicsLayer(compositingStrategy = androidx.compose.ui.graphics.CompositingStrategy.Offscreen)
                    } else {
                        Modifier.drawBehind { drawRect(HomeLight.over(BenflixColors.Tray)) }
                    },
                ),
        ) {
            if (!light) TitlePictureView(picture, wide = true, soft = true, calm = true, onBright = { brightArt = it })
        }
        if (light) {
            val images = LocalImageUrlService.current
            val tall = with(LocalDensity.current) { homePictureTall(w) }
            val address =
                when (picture) {
                    is TitlePicture.Backdrop -> images.getItemImageUrl(picture.item, ImageType.BACKDROP, fillHeight = tall)
                    is TitlePicture.Wide -> picture.url
                    is TitlePicture.Cover -> picture.url
                }
            LightPicture(
                // (by its address: the title itself changes when you like it or finish it, its picture doesn't)
                title = address ?: NO_PICTURE,
                url = { address },
                place = place,
                grow = grow,
                ask = cover?.model as? ImageRequest,
                seen = address.takeIf { cover == null },
                plain = (picture as? TitlePicture.Backdrop)?.let { images.coverForColors(it.item) },
            )
        }
        if (home != null) {
            TopOfTitle(home, title, story, infoExtra, Modifier.padding(start = side, top = bar).width(words))
        } else {
            CompositionLocalProvider(LocalTextStyle provides headText) {
                // The full logo (any shape) in a fixed box, or the name when there's no logo
                TitleBox(
                    title = title,
                    wide = true,
                    height = CALM_LOGO_H,
                    width = 330.dp,
                    anyShape = true,
                    modifier = Modifier.padding(start = side, top = CALM_LOGO_TOP),
                )
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                    modifier =
                        Modifier
                            .padding(start = side, end = side, top = CALM_INFO_TOP)
                            .widthIn(max = words)
                            .height(22.dp),
                ) {
                    InfoLine(info, null)
                    infoExtra?.let { Box { it() } }
                }
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(14.dp),
                    modifier = Modifier.padding(start = side, top = CALM_SCORE_TOP).height(22.dp),
                ) {
                    ScoreIcons(rating = rating, scores = scores)
                    QualityChips()
                }
            }
        }
        if (trail != null) {
            TrailWords(
                trail = trail,
                spots = trailSpots,
                down = firstButton,
                onStep = { TitleTrail.step(depth, it) },
                modifier =
                    Modifier
                        .padding(start = side - 10.dp, top = if (home != null) HOME_TRAIL else 8.dp)
                        .onFocusChanged { trailHasFocus = it.hasFocus },
            )
        }
        // The buttons. Jellyfin feel T1 (Ben 2026-12-16): every small button has its word under it, like Jellyfin's
        // own TV app, so you can read what each one does without moving to it. A small button no longer widens when
        // the remote lands on it, so the row never shifts. (The bigger buttons already show their words inside.)
        // On a page that stands like Home every button has its word inside, as long as they all fit beside the picture
        val step = if (home != null) rememberFits(buttons, words) else 0
        val inWords = home != null && step != null
        // (too many buttons even so: icons with their words under them, and the main one as long as the room left allows)
        val shorter = step ?: rememberMainFits(buttons, words)
        val wordsUnder = !big && !inWords
        val buttonsTop = if (home != null) bar + HOME_BUTTONS else CALM_BUTTONS_TOP
        Row(
            verticalAlignment = if (wordsUnder) Alignment.Top else Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(if (inWords) WORD_GAP else ICON_GAP),
            modifier =
                Modifier
                    .padding(start = side, top = buttonsTop)
                    // (never onto the big picture: the main button gives way when there are too many)
                    .widthIn(max = words)
                    .then(if (wordsUnder) Modifier.padding(top = 1.dp) else Modifier.height(42.dp))
                    .focusRestorer(firstButton),
        ) {
            buttons.forEachIndexed { index, b ->
                val under = wordsUnder && index > 0
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    modifier =
                        when {
                            under -> Modifier.widthIn(min = UNDER_LEAST)
                            index == 0 -> Modifier.weight(1f, fill = false)
                            else -> Modifier
                        },
                ) {
                    CalmTitleButton(
                        button = b,
                        words = b.words(shorter),
                        snug = home != null,
                        primary = index == 0,
                        big = big,
                        // A1: the main button is bright white only while nothing else on the page has the remote
                        lit = index == 0 && (focusedButton == 0 || (!onTop && !bodyHasFocus)),
                        // Finish F5 (Ben 2026-12-15): Resume says the time left and shows how far you are inside the
                        // button, the same as on phones (it sat on a line of its own under the buttons)
                        // (standing like Home, the big line says the time left)
                        noteInside = index == 0 && !b.noteUnder && home == null,
                        showProgress = index == 0,
                        wordUnder = under,
                        wordOnly = inWords && index > 0,
                        onFocus = {
                            if (it) {
                                focusedButton = index
                            } else if (focusedButton == index) {
                                focusedButton = null
                            }
                        },
                        modifier =
                            Modifier
                                .then(if (index == 0) Modifier.focusRequester(firstButton) else Modifier)
                                .then(if (trailUp != null) Modifier.focusProperties { up = trailUp } else Modifier),
                    )
                    if (under) {
                        Text(
                            text = b.label,
                            color = if (focusedButton == index) BenflixColors.Text else BenflixColors.Soft,
                            fontSize = BenflixType.tag,
                            lineHeight = BenflixType.tag * 1.2f,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier =
                                Modifier
                                    .padding(top = 2.dp)
                                    .widthIn(max = UNDER_MOST)
                                    .alpha(if (b.off != null) .42f else 1f),
                        )
                    }
                }
            }
        }
        // One quiet line: how far you are (aqua), or why the button the remote is on is greyed out
        val focused = focusedButton?.let { buttons.getOrNull(it) }
        val main = buttons.firstOrNull()
        // (Finish F5: Resume carries its own time left and progress now, so the line only repeats neither)
        val inside = main != null && main.progress != null && main.off == null
        val line =
            when {
                focused != null && focused !== main -> focused.off ?: focused.note

                // The button is too short to say all of which episode it plays
                shorter >= SAYS_WHICH && main?.which != null -> main.which

                // Sub and dub D4: the voices line shows here when Resume carries its own time left
                inside -> listOfNotNull(main?.note?.takeIf { main.noteUnder }, statusLine).joinToString(" · ")

                // (the big line at the top says the time left)
                home != null -> main?.note?.takeIf { main.noteUnder } ?: statusLine

                else -> main?.note ?: statusLine
            } ?: LocalTitleExtras.current.chips
                .joinToString(" · ")
                .takeIf { home != null }
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            modifier =
                Modifier
                    .padding(
                        start = side,
                        end = side,
                        top =
                            when {
                                home != null -> bar + HOME_LINE + if (wordsUnder) LINE_LOWER else 0.dp
                                wordsUnder -> CALM_LINE_UNDER_TOP
                                else -> CALM_LINE_TOP
                            },
                    ).widthIn(max = words)
                    .height(if (wordsUnder) 18.dp else 20.dp),
        ) {
            val progress = main?.progress
            if (progress != null && !inside && home == null && (focused == null || focused === main)) CalmProgressBar(progress, 110.dp)
            if (!line.isNullOrBlank()) {
                Text(
                    text = line,
                    color = BenflixColors.Soft,
                    fontSize = BenflixType.small,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
        // The tabs, and the tab's content under them
        if (sections.isNotEmpty()) {
            val words = androidx.compose.runtime.key(sections.getOrNull(tab)?.name) { rememberRemoteScroll() }
            val wordsTab = isTv && sections.getOrNull(tab)?.let { it.info && it.scrolls } == true
            CalmTabLine(
                tabs = sections,
                tab = tab,
                onTab = { picked = sections.getOrNull(it)?.name },
                wide = true,
                selected = selectedTab,
                modifier =
                    Modifier
                        .padding(start = side - 14.dp, end = side, top = tabsTop)
                        .onFocusChanged { tabsHaveFocus = it.hasFocus }
                        .onPreviewKeyEvent {
                            wordsTab && it.type == KeyEventType.KeyDown && it.key == Key.DirectionDown && words.enter()
                        },
                down = tabBody,
            )
            // E1: a tab that pins its first row may slide it up into the gap under the tab line
            val pins = sections.getOrNull(tab)?.let { it.scrolls && it.pinFirstRow && home == null } == true
            val lift = if (pins) CALM_BODY_LIFT else CALM_BODY_ROOM
            Box(
                Modifier
                    .padding(top = bodyTop - lift)
                    .fillMaxSize()
                    .onFocusChanged { bodyHasFocus = it.hasFocus }
                    .focusRequester(tabBody),
            ) {
                androidx.compose.runtime.key(sections.getOrNull(tab)?.name) {
                    val section = sections.getOrNull(tab)
                    if (section != null) {
                        val scope =
                            if (home !=
                                null
                            ) {
                                TitleTabScope(side, wide = true, cover = HOME_TITLE_COVER, namedCover = HOME_NAMED_COVER, face = HOME_FACE)
                            } else {
                                TitleTabScope(side = side, wide = true)
                            }
                        if (wordsTab) {
                            // About is mostly words (Ben 2026-12-27): Down and Up scroll through all of them
                            LaunchedEffect(onTop) { if (onTop) words.toTop() }
                            RemoteScrollColumn(state = words, modifier = Modifier.fillMaxSize(), up = selectedTab, tail = ABOUT_TAIL) {
                                Column(Modifier.padding(top = lift, bottom = 24.dp)) { section.content(scope) }
                            }
                        } else if (section.scrolls) {
                            val scroll = rememberScrollState()
                            LaunchedEffect(onTop) { if (isTv && onTop) scroll.animateScrollTo(0) }
                            val usual = LocalBringIntoViewSpec.current
                            val density = LocalDensity.current
                            val spec =
                                if (pins) {
                                    remember(scroll, usual, density) {
                                        with(density) {
                                            FirstRowPinBringIntoViewSpec(
                                                scrolled = { scroll.value },
                                                usual = usual,
                                                topPx = PIN_TOP_LINE.toPx(),
                                                rowPx = PIN_FIRST_ROW.toPx(),
                                                spacePx = PIN_SPACE.toPx(),
                                            )
                                        }
                                    }
                                } else if (isTv) {
                                    remember(scroll, usual, density) {
                                        TabRowsBringIntoViewSpec(
                                            scrolled = { scroll.value },
                                            usual = usual,
                                            spacePx = with(density) { lift.toPx() },
                                        )
                                    }
                                } else {
                                    usual
                                }
                            CompositionLocalProvider(LocalBringIntoViewSpec provides spec) {
                                Column(
                                    Modifier
                                        .fillMaxSize()
                                        .verticalScroll(scroll)
                                        .padding(top = lift, bottom = if (pins) 64.dp else 24.dp),
                                ) {
                                    // The rows inside slide sideways the way they always did
                                    CompositionLocalProvider(LocalBringIntoViewSpec provides usual) { section.content(scope) }
                                }
                            }
                        } else {
                            Box(Modifier.fillMaxSize().padding(top = lift)) { section.content(scope) }
                        }
                    }
                }
            }
        }
    }
}

/** Home's words on a title's page: about the title, or about the episode the remote is on (only this is drawn again then) */
@Composable
private fun TopOfTitle(
    top: TitleTop,
    title: String,
    story: String?,
    extra: (@Composable () -> Unit)?,
    modifier: Modifier,
) {
    val lit = top.lit()
    Column(modifier) {
        BigWords(
            line = if (lit != null) lit.line else top.line,
            name = top.name ?: title,
            facts = lit?.facts ?: top.facts,
            story = if (lit != null) lit.story else story,
            lines = 1,
            storyLines = if (extra != null) 1 else 2,
        )
        if (extra != null) Box(Modifier.padding(top = 4.dp)) { extra() }
    }
}

/** How many times shorter the buttons' words have to be to fit in [room] with their words inside; null when they never do */
@Composable
private fun rememberFits(
    buttons: List<TitleButton>,
    room: Dp,
): Int? {
    val measurer = rememberTextMeasurer()
    val density = LocalDensity.current
    val style = LocalTextStyle.current
    val labels = (0..SHORTEST).map { step -> buttons.map { it.words(step) } }
    return remember(labels, room, density, style) {
        labels
            .indexOfFirst { words ->
                with(density) {
                    val wide =
                        words.mapIndexed { index, label ->
                            val size = if (index == 0) BenflixType.body else BenflixType.small
                            val word = measurer.measure(label, style.copy(fontSize = size, fontWeight = FontWeight.Medium), maxLines = 1)
                            word.size.width.toDp() + if (index == 0) MAIN_AROUND else WORD_PAD * 2
                        }
                    wide.fold(WORD_GAP * (words.size - 1)) { sum, one -> sum + one } <= room
                }
            }.takeIf { it >= 0 }
    }
}

/** The same for the main button alone, in the room that icons with their words under them leave it */
@Composable
private fun rememberMainFits(
    buttons: List<TitleButton>,
    room: Dp,
): Int {
    val measurer = rememberTextMeasurer()
    val density = LocalDensity.current
    val style = LocalTextStyle.current
    val main = (0..SHORTEST).map { buttons.firstOrNull()?.words(it).orEmpty() }
    val others = buttons.drop(1).map { it.label }
    return remember(main, others, room, density, style) {
        fun wide(
            words: String,
            size: TextUnit,
        ) = with(density) {
            measurer
                .measure(words, style.copy(fontSize = size, fontWeight = FontWeight.Medium), maxLines = 1)
                .size.width
                .toDp()
        }
        val taken =
            others.fold(0.dp) { sum, label -> sum + ICON_GAP + wide(label, BenflixType.tag).coerceIn(UNDER_LEAST, UNDER_MOST) }
        main.indexOfFirst { wide(it, BenflixType.body) + MAIN_AROUND <= room - taken }.takeIf { it >= 0 } ?: SHORTEST
    }
}

/**
 * Easier to use 25: "‹ Dracula" and "Next: Sahara ›" along the top of a TV's title page, like the words along the top of
 * the other pages. Up from the buttons goes there, on Next.
 */
@Composable
private fun TrailWords(
    trail: TitleTrail.Trail,
    spots: List<FocusRequester>,
    down: FocusRequester,
    onStep: (Int) -> Unit,
    modifier: Modifier = Modifier,
) {
    Row(horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = modifier) {
        listOf(trail.before to -1, trail.after to 1).forEachIndexed { index, (item, by) ->
            if (item == null) return@forEachIndexed
            val name = item.data.seriesName ?: item.name.orEmpty()
            Surface(
                onClick = { onStep(by) },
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
                modifier = Modifier.focusRequester(spots[index]).focusProperties { this.down = down },
            ) {
                Text(
                    text = if (by < 0) "\u2039  $name" else "Next: $name  \u203A",
                    fontSize = BenflixType.small,
                    fontWeight = FontWeight.Medium,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.widthIn(max = 300.dp).padding(horizontal = 10.dp, vertical = 4.dp),
                )
            }
        }
    }
}

/** The thin aqua line for how far you are (a grey track under it) */
@Composable
internal fun CalmProgressBar(
    progress: Float,
    width: Dp,
    modifier: Modifier = Modifier,
    track: Color = Color.White.copy(alpha = .18f),
) {
    Box(
        modifier
            .width(width)
            .height(3.dp)
            .clip(BenflixShapes.Small)
            .background(track),
    ) {
        Box(
            Modifier
                .fillMaxWidth(progress.coerceIn(.03f, 1f))
                .fillMaxHeight()
                .background(Glowfin.Aqua),
        )
    }
}

/**
 * A calm title page button (T2). The main one shows its words and has a thin edge, the others are solid dark circles
 * with a line icon. The remote on one turns it white and its word shows. Kids (big) keeps the words on every button.
 * Greyed-out buttons fade but can still be reached.
 */
@Composable
internal fun CalmTitleButton(
    button: TitleButton,
    primary: Boolean,
    big: Boolean,
    lit: Boolean,
    onFocus: (Boolean) -> Unit,
    modifier: Modifier = Modifier,
    fill: Boolean = false,
    onOffTap: (String) -> Unit = {},
    /** Draw how far you are as a thin aqua line inside the button (books, U8) */
    showProgress: Boolean = false,
    /** Finish F5: a button with progress also says its note ("25m left") inside, after its name */
    noteInside: Boolean = false,
    /** Jellyfin feel T1: the page writes this button's word under it, so it stays an icon when the remote is on it */
    wordUnder: Boolean = false,
    /** Its word stands in place of its icon, a little smaller than the main button's */
    wordOnly: Boolean = false,
    words: String = button.label,
    /** Less room at the sides of the main button */
    snug: Boolean = false,
) {
    var hasFocus by remember { mutableStateOf(false) }
    val shape = BenflixShapes.Pill
    val off = button.off
    // On a TV white means the remote is on it; a phone's main button is always white
    val rest = if (primary && (lit || isTvKnown)) mainAtRest(shape) else plainAtRest()
    val content = rest.words
    val showWords = primary || big || fill || wordOnly || (hasFocus && !wordUnder)
    Surface(
        onClick = { if (off != null) onOffTap(off) else button.onClick() },
        shape = ClickableSurfaceDefaults.shape(shape),
        // Jellyfin feel K1 (Ben 2026-12-15): the white fill fades on and off instead of snapping
        colors =
            fadingSurfaceColors(
                amount = lightAmount(hasFocus),
                container = rest.fill,
                content = content,
                litContainer = BenflixColors.FocusFill,
                litContent = BenflixColors.OnFocusFill,
            ),
        border = rest.surfaceBorder(shape),
        scale = ClickableSurfaceDefaults.scale(focusedScale = 1f),
        modifier =
            modifier
                .alpha(if (off != null) .42f else 1f)
                .onFocusChanged {
                    hasFocus = it.isFocused
                    onFocus(it.isFocused)
                },
    ) {
        val tint = if (hasFocus) BenflixColors.OnFocusFill else content
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp, if (fill) Alignment.CenterHorizontally else Alignment.Start),
            modifier =
                Modifier
                    .then(if (fill) Modifier.fillMaxWidth() else Modifier)
                    .height(
                        if (big) {
                            48.dp
                        } else if (fill) {
                            46.dp
                        } else {
                            40.dp
                        },
                    ).padding(
                        start =
                            if (wordOnly) {
                                WORD_PAD
                            } else if (showWords) {
                                (
                                    if (big) {
                                        20.dp
                                    } else if (snug) {
                                        MAIN_START
                                    } else {
                                        14.dp
                                    }
                                )
                            } else {
                                11.dp
                            },
                        end =
                            if (wordOnly) {
                                WORD_PAD
                            } else if (showWords) {
                                (
                                    if (big) {
                                        22.dp
                                    } else if (snug) {
                                        MAIN_END
                                    } else {
                                        18.dp
                                    }
                                )
                            } else {
                                11.dp
                            },
                    ),
        ) {
            if (!wordOnly) BenflixIconImage(button.icon, color = tint, size = if (big) 22.dp else 18.dp)
            if (showWords) {
                Text(
                    text = words,
                    color = tint,
                    fontSize =
                        if (wordOnly) {
                            BenflixType.small
                        } else if (big) {
                            BenflixType.lead
                        } else {
                            BenflixType.body
                        },
                    fontWeight = FontWeight.Medium,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                val inside = button.note
                if (noteInside && button.progress != null && inside != null && off == null) {
                    Text(
                        text = inside,
                        color = tint.copy(alpha = .7f),
                        fontSize = if (big) BenflixType.lead else BenflixType.body,
                        fontWeight = FontWeight.Normal,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
        }
        // Calm U8 (Ben 2026-12-02): Keep reading / Resume carry a thin aqua line inside for how far you are
        val progress = button.progress
        if (showProgress && progress != null && showWords) {
            Box(
                Modifier
                    .matchParentSize()
                    .padding(start = 16.dp, end = 16.dp, bottom = 5.dp),
            ) {
                Box(
                    Modifier
                        .align(Alignment.BottomStart)
                        .fillMaxWidth()
                        .height(2.dp)
                        .clip(BenflixShapes.Small)
                        .background(tint.copy(alpha = .18f)),
                ) {
                    Box(
                        Modifier
                            .fillMaxWidth(progress.coerceIn(.02f, 1f))
                            .fillMaxHeight()
                            // (Finish F5: on the white Resume button the line is dark, like the words, so it reads)
                            .background(if (noteInside || hasFocus) tint else Glowfin.Aqua),
                    )
                }
            }
        }
    }
}

/** Phones (T8): a dark round icon button with a small grey word under it */
@Composable
internal fun CalmPhoneIconButton(
    button: TitleButton,
    onOffTap: (String) -> Unit,
) {
    val off = button.off
    Surface(
        onClick = { if (off != null) onOffTap(off) else button.onClick() },
        shape = ClickableSurfaceDefaults.shape(BenflixShapes.Card),
        colors =
            ClickableSurfaceDefaults.colors(
                containerColor = Color.Transparent,
                contentColor = BenflixColors.Text,
                focusedContainerColor = Color.Transparent,
                focusedContentColor = BenflixColors.Text,
                pressedContainerColor = Color.Transparent,
                pressedContentColor = BenflixColors.Text,
            ),
        scale = ClickableSurfaceDefaults.scale(focusedScale = 1f),
        modifier = Modifier.alpha(if (off != null) .42f else 1f),
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(5.dp),
            modifier = Modifier.widthIn(min = 64.dp).padding(4.dp),
        ) {
            Box(
                contentAlignment = Alignment.Center,
                modifier =
                    Modifier
                        .size(44.dp)
                        .clip(CircleShape)
                        .background(BenflixColors.Raised),
            ) { BenflixIconImage(button.icon, color = BenflixColors.Text, size = 20.dp) }
            Text(
                text = button.label,
                color = BenflixColors.Soft,
                fontSize = BenflixType.tag,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.widthIn(max = 84.dp),
            )
        }
    }
}

/**
 * The plain-word tab line (T3, same as Movies and Shows M1): grey words, the open tab white with a short white
 * line under it, a white pill where the remote is. On TV a tab opens as soon as the remote lands on it.
 */
@Composable
internal fun CalmTabLine(
    tabs: List<TitleTab>,
    tab: Int,
    onTab: (Int) -> Unit,
    wide: Boolean,
    selected: FocusRequester,
    modifier: Modifier = Modifier,
    /** Where Down goes: the open tab's content (the tab bar rule, see [tabLineDown]) */
    down: FocusRequester? = null,
) {
    LazyRow(
        horizontalArrangement = Arrangement.spacedBy(2.dp),
        contentPadding = if (wide) PaddingValues(0.dp) else PaddingValues(horizontal = BenflixSpace.phoneEdge - 14.dp),
        modifier = modifier.fillMaxWidth().tabLineDown(down).focusRestorer(selected),
    ) {
        itemsIndexed(tabs, key = { _, it -> it.name }) { index, t ->
            CalmWordTab(
                text = t.name,
                selected = index == tab,
                wide = wide,
                onClick = { onTab(index) },
                onFocus = { if (wide && index != tab) onTab(index) },
                modifier = if (index == tab) Modifier.focusRequester(selected) else Modifier,
            )
        }
    }
}

/**
 * One plain word you can pick (tabs, seasons, episode groups). [seen] draws a thin line under the word for how
 * much of it you've watched (aqua part way, grey when finished).
 */
@Composable
internal fun CalmWordTab(
    text: String,
    selected: Boolean,
    wide: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    onFocus: () -> Unit = {},
    seen: Float? = null,
    small: Boolean = false,
    underline: Boolean = true,
) {
    var focused by remember { mutableStateOf(false) }
    Surface(
        onClick = onClick,
        shape = ClickableSurfaceDefaults.shape(BenflixShapes.Pill),
        colors =
            ClickableSurfaceDefaults.colors(
                containerColor = Color.Transparent,
                contentColor = if (selected) BenflixColors.Text else BenflixColors.Soft,
                focusedContainerColor = BenflixColors.FocusFill,
                focusedContentColor = BenflixColors.OnFocusFill,
                pressedContainerColor = BenflixColors.FocusFill,
                pressedContentColor = BenflixColors.OnFocusFill,
            ),
        scale = ClickableSurfaceDefaults.scale(focusedScale = 1f),
        modifier =
            modifier
                .onFocusChanged {
                    focused = it.isFocused
                    if (it.isFocused) onFocus()
                }.drawBehind {
                    val pad = 14.dp.toPx()
                    val thick = 2.dp.toPx()
                    if (selected && underline && !focused) {
                        drawRoundRect(
                            Color.White,
                            topLeft = Offset(pad, size.height - thick),
                            size = Size((size.width - pad * 2).coerceAtLeast(thick), thick),
                            cornerRadius = CornerRadius(thick / 2f),
                        )
                    } else if (seen != null && !focused) {
                        val done = seen >= .999f
                        drawRoundRect(
                            if (done) Color.White.copy(alpha = .34f) else Glowfin.Aqua,
                            topLeft = Offset(pad, size.height - thick - 1.dp.toPx()),
                            size = Size(((size.width - pad * 2) * seen).coerceAtLeast(thick), thick),
                            cornerRadius = CornerRadius(thick / 2f),
                        )
                    }
                },
    ) {
        Text(
            text = text,
            fontSize =
                if (small) {
                    BenflixType.small
                } else if (wide) {
                    BenflixType.body
                } else {
                    BenflixType.small
                },
            fontWeight = if (selected) FontWeight.Medium else FontWeight.Normal,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.padding(horizontal = 14.dp, vertical = if (wide) 6.dp else 5.dp).padding(bottom = 2.dp),
        )
    }
}

/** The faint edge on the words over a very bright picture (a plain text shadow, cheap on weak TVs) */
private val WORD_EDGE = Shadow(color = Color.Black.copy(alpha = .45f), offset = Offset(0f, 1.5f), blurRadius = 3f)

@Composable
internal fun PhoneRowsTitlePage(
    title: String,
    accent: Color,
    picture: TitlePicture,
    info: String,
    rating: String?,
    scores: List<StripPart>,
    story: String?,
    infoExtra: (@Composable () -> Unit)?,
    originalTitle: String?,
    buttons: List<TitleButton>,
    sections: List<TitleTab>,
    statusLine: String?,
    big: Boolean,
    modifier: Modifier,
) {
    val side = BenflixSpace.phoneEdge
    val listState = rememberLazyListState()
    var playGone by remember { mutableStateOf(false) }
    var why by remember { mutableStateOf<String?>(null) }
    var picked by rememberSaveable { mutableStateOf<String?>(null) }
    val tab = sections.indexOfFirst { it.name == picked }.takeIf { it >= 0 } ?: 0
    val selectedTab = remember { FocusRequester() }
    BoxWithConstraints(modifier = modifier.fillMaxSize().background(BenflixColors.Tray)) {
        val h = maxHeight
        LazyColumn(
            state = listState,
            contentPadding = PaddingValues(bottom = 96.dp),
            modifier = Modifier.fillMaxSize(),
        ) {
            item(key = "head", contentType = "head") {
                Column(Modifier.fillMaxWidth()) {
                    Box(
                        Modifier
                            .fillMaxWidth()
                            .height((h * .3f).coerceAtMost(240.dp)),
                    ) { TitlePictureView(picture, wide = false, soft = true, calm = true) }
                    Column(
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier.padding(start = side, end = side),
                    ) {
                        TitleBox(title = title, wide = false, height = 56.dp, width = 220.dp, anyShape = true)
                        InfoLine(info, null)
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                            ScoreIcons(rating = rating, scores = scores)
                            QualityChips()
                        }
                        infoExtra?.invoke()
                        buttons.firstOrNull()?.let { b ->
                            CalmTitleButton(
                                button = b,
                                primary = true,
                                big = big,
                                lit = true,
                                fill = true,
                                onFocus = {},
                                onOffTap = { why = it },
                                modifier =
                                    Modifier
                                        .padding(top = 6.dp)
                                        .fillMaxWidth()
                                        .onGloballyPositioned { playGone = it.positionInRoot().y + it.size.height < 0f },
                            )
                        }
                        val main = buttons.firstOrNull()
                        val line = why ?: main?.note ?: statusLine
                        if (!line.isNullOrBlank() || main?.progress != null) {
                            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                main?.progress?.takeIf { why == null }?.let { CalmProgressBar(it, 90.dp) }
                                if (!line.isNullOrBlank()) Text(text = line, color = BenflixColors.Soft, fontSize = BenflixType.small)
                            }
                        }
                        if (buttons.size > 1) {
                            Row(
                                horizontalArrangement = Arrangement.SpaceEvenly,
                                modifier = Modifier.fillMaxWidth().padding(top = 4.dp),
                            ) {
                                buttons.drop(1).forEach { b -> CalmPhoneIconButton(b, onOffTap = { why = it }) }
                            }
                        }
                    }
                }
            }
            if (sections.isNotEmpty()) {
                item(key = "tabs", contentType = "tabs") {
                    CalmTabLine(
                        tabs = sections,
                        tab = tab,
                        onTab = { picked = sections.getOrNull(it)?.name },
                        wide = false,
                        selected = selectedTab,
                        modifier = Modifier.padding(top = 14.dp, bottom = 10.dp),
                    )
                }
                item(key = "tab-${sections.getOrNull(tab)?.name}", contentType = "tab") {
                    Column(Modifier.fillMaxWidth()) {
                        sections.getOrNull(tab)?.content?.invoke(TitleTabScope(side = side, wide = false))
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
                Text(
                    text = title,
                    color = BenflixColors.Text,
                    fontSize = BenflixType.body,
                    fontWeight = FontWeight.Medium,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f),
                )
                CalmTitleButton(button = play, primary = true, big = false, lit = true, onFocus = {}, onOffTap = { why = it })
            }
        }
    }
}
