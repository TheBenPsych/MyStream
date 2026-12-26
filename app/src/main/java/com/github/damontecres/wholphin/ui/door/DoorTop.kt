package com.github.damontecres.wholphin.ui.door

import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.wrapContentHeight
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.tv.material3.LocalTextStyle
import androidx.tv.material3.Text
import coil3.compose.AsyncImage
import com.github.damontecres.wholphin.data.model.BaseItem
import com.github.damontecres.wholphin.services.ImageUrlService
import com.github.damontecres.wholphin.ui.LocalImageUrlService
import com.github.damontecres.wholphin.ui.detail.title.BRIGHT_ART
import com.github.damontecres.wholphin.ui.detail.title.LocalTitleExtras
import com.github.damontecres.wholphin.ui.detail.title.ScoreIcons
import com.github.damontecres.wholphin.ui.detail.title.TitleBox
import com.github.damontecres.wholphin.ui.detail.title.TitleExtras
import com.github.damontecres.wholphin.ui.detail.title.rememberImageLight
import com.github.damontecres.wholphin.ui.detail.title.rememberScoreParts
import com.github.damontecres.wholphin.ui.music.CoverGlow
import com.github.damontecres.wholphin.ui.music.CoverGlowColors
import com.github.damontecres.wholphin.ui.nav.LocalRailPush
import com.github.damontecres.wholphin.ui.nav.stayPut
import com.github.damontecres.wholphin.ui.nav.underRail
import com.github.damontecres.wholphin.ui.theme.BenflixColors
import com.github.damontecres.wholphin.ui.theme.BenflixMotion
import com.github.damontecres.wholphin.ui.theme.BenflixShade
import com.github.damontecres.wholphin.ui.theme.BenflixShapes
import com.github.damontecres.wholphin.ui.theme.BenflixSpace
import com.github.damontecres.wholphin.ui.theme.BenflixType
import com.github.damontecres.wholphin.ui.theme.BluePurpleLook
import com.github.damontecres.wholphin.ui.theme.CalmWash
import com.github.damontecres.wholphin.ui.theme.GlassWashFrom
import com.github.damontecres.wholphin.ui.theme.Glowfin
import com.github.damontecres.wholphin.ui.theme.GlowfinTheme
import com.github.damontecres.wholphin.ui.theme.KidsLook
import com.github.damontecres.wholphin.ui.theme.rememberCalmWashOn
import com.github.damontecres.wholphin.ui.theme.rememberGlassWashOn
import com.github.damontecres.wholphin.ui.touch.rememberIsTv
import com.github.damontecres.wholphin.util.WholphinDispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import org.jellyfin.sdk.model.api.BaseItemKind
import org.jellyfin.sdk.model.api.ImageType
import org.jellyfin.sdk.model.extensions.ticks
import java.time.LocalDateTime

/*
 * Glowfin new look, part 2 (Ben approved 2026-11-22): Home, Movies, Shows and Anime land straight on a row.
 * The top only describes the card you're on, in the same look as the details pages (part 1): the art fills
 * the whole screen behind everything, a fixed title box (logo or name), a short facts line, a small tag,
 * a 2-line story, and the score pill at the top right. No buttons and nothing rotating.
 * Made for the TCL TVs: one picture loaded at the screen's size, plain painted shades, no blur.
 */

/**
 * The art of the card you're on, filling the whole page. Only a soft shade on the left for the words and a
 * fade at the bottom for the rows; the rest stays bright. Very bright art is turned down a little.
 */
@Composable
internal fun DoorArt(
    item: BaseItem?,
    pageHeight: Dp,
    onBright: (Boolean) -> Unit = {},
    shadeFrom: Float = BOTTOM_SHADE_FROM,
    /** New UI 1: the bigger picture of Home, Movies, Shows and Anime */
    big: Boolean = false,
    /** New UI 1: how far a title is opened on this page, 0 to 1 (only read while drawing) */
    open: () -> Float = CLOSED,
) {
    val imageUrlService = LocalImageUrlService.current
    val density = LocalDensity.current
    // Loaded at the screen's own height (TV size), never bigger. While a new picture is being picked the old one stays.
    var url by remember { mutableStateOf<String?>(null) }
    LaunchedEffect(item?.id, pageHeight, big) {
        val title = item
        if (title == null) {
            url = null
            return@LaunchedEffect
        }
        // Speed batch 1 (Ben 2026-12-06, A1): the picture only fills its box in the top right corner (ART_BOX_SHARE of
        // the page's height), so it is loaded at that size instead of the whole page (about a third of the pixels)
        val share = if (big) BIG_BOX_SHARE else ART_BOX_SHARE
        val fill = with(density) { (if (KidsLook.on) pageHeight else pageHeight * share).roundToPx() }
        url = titleArtUrl(imageUrlService, title, fill)
    }
    DoorArtUrl(url = url, onBright = onBright, shadeFrom = shadeFrom, big = big, open = open)
}

/**
 * The big picture of a title, [fill] pixels tall. Calm Home D2 (Ben 2026-12-02): on an episode the wallpaper is that
 * episode's own picture, so you know exactly where you'll land. Blurry episode fix (Ben 2026-12-03): only when that
 * picture is big enough to fill the screen sharply; small guide pictures (often 400 or 720 wide) use the show's big
 * picture instead.
 */
internal suspend fun titleArtUrl(
    imageUrlService: ImageUrlService,
    title: BaseItem,
    fill: Int,
): String? {
    val backdrop = imageUrlService.getItemImageUrl(title, ImageType.BACKDROP, fillHeight = fill)
    val tag = title.data.imageTags?.get(ImageType.PRIMARY)
    if (title.type != BaseItemKind.EPISODE || tag == null) return backdrop
    val sharp = imageUrlService.primaryImageWidth(title.id, tag) >= MIN_EPISODE_ART_WIDTH
    if (!sharp && backdrop != null) return backdrop
    return imageUrlService.getItemImageUrl(title, ImageType.PRIMARY, fillHeight = fill, useSeriesForPrimary = false) ?: backdrop
}

/** [DoorArt] for a picture that isn't a library title (Search's Ask for it titles) */
@Composable
internal fun DoorArtUrl(
    url: String?,
    onBright: (Boolean) -> Unit = {},
    shadeFrom: Float = BOTTOM_SHADE_FROM,
    tall: Boolean = false,
    big: Boolean = false,
    open: () -> Float = CLOSED,
) {
    // Another episode of the same show has the same picture, so it just stays. A new picture fades straight over the
    // old one. Calm H14 (Ben 2026-12-02): the page already waits until you stop, then one short 0.2 s fade.
    var shownUrl by remember { mutableStateOf<String?>(null) }
    LaunchedEffect(url) {
        if (url == shownUrl) return@LaunchedEffect
        if (shownUrl != null && !GlowfinTheme.calm) {
            shownUrl = null
            delay(ART_GAP_MS)
        }
        shownUrl = url
    }
    val light = rememberImageLight(shownUrl)
    val bright = light != null && light > BRIGHT_ART
    // Glass theme (Ben 2026-12-12): the colour behind the page follows this picture, and the picture melts into that
    // colour (its edges are rubbed out) instead of into black
    val calmWash = rememberCalmWashOn() && !KidsLook.on
    val washOn = rememberGlassWashOn() || calmWash
    if (GlowfinTheme.glass) GlassWashFrom(shownUrl)
    val fadeBlend = if (washOn) BlendMode.DstOut else BlendMode.SrcOver
    LaunchedEffect(bright) { onBright(bright) }
    // Calm H6 (Ben 2026-12-02): the picture is a little dimmer so the words read, and very bright art a little more.
    // The dimming is part of the picture itself, not one more see-through layer.
    val calm = GlowfinTheme.calm
    val dim =
        when {
            calm && bright -> CALM_DIM_BRIGHT
            calm -> CALM_DIM
            bright -> .2f
            else -> 0f
        }
    val filter =
        remember(dim) {
            if (dim > 0f) ColorFilter.tint(Color.Black.copy(alpha = dim), BlendMode.SrcAtop) else null
        }
    val crossfade: @Composable (Modifier) -> Unit = { mod ->
        Crossfade(targetState = shownUrl, animationSpec = tween(if (calm) CALM_FADE_MS else ART_FADE_MS), label = "doorArt") { picture ->
            if (picture != null) {
                AsyncImage(
                    model = picture,
                    contentDescription = null,
                    contentScale = ContentScale.Crop,
                    alignment = Alignment.TopCenter,
                    colorFilter = filter,
                    modifier = mod,
                )
            }
        }
    }
    // Calm D1 (Ben 2026-12-03): every layout goes to every theme, so the picture sits up and right on all of them
    // (Kids keeps its own look until its own batch). The fades use the theme's own background colour.
    if (!KidsLook.on) {
        val ink = Glowfin.Ink
        val boxLeft =
            remember(ink, tall, big) {
                when {
                    tall -> tallLeft(ink)
                    big -> bigLeft(ink)
                    else -> boxLeft(ink)
                }
            }
        val boxBottom =
            remember(ink, tall, big) {
                when {
                    tall -> tallBottom(ink)
                    big -> bigBottom(ink)
                    else -> boxBottom(ink)
                }
            }
        val topBand = remember { BenflixShade.topBand(BOX_TOP_BAND) }
        // Picture up and right (Ben 2026-12-02): the whole picture sits in the top right corner, sized to the space
        // above the rows, instead of filling the screen with its bottom half hidden under the rows. It fades into
        // black on the left (behind the words) and at the bottom (into the rows). Same on every browsing tab.
        BoxWithConstraints(
            Modifier
                .fillMaxSize()
                .stayPut()
                .then(if (big) Modifier.clearOfMenu() else Modifier),
        ) {
            val boxHeight = maxHeight * (if (big) BIG_BOX_SHARE else ART_BOX_SHARE)
            // Manga covers (Ben 2026-12-14): a tall cover in the wide box lost its top and bottom, so a tall cover gets a
            // cover-shaped box and shows whole
            val boxWidth =
                (boxHeight * (if (tall) TALL_BOX_RATIO else ART_BOX_RATIO)).coerceAtMost(
                    maxWidth * (if (big) BIG_BOX_MAX_WIDTH else ART_BOX_MAX_WIDTH),
                )
            // Finish W2 (Ben 2026-12-15): a soft colour from this picture behind the words on the default look. The
            // picture's faded edges are rubbed out (not painted black), so it melts into that colour.
            if (calmWash) {
                CalmWash(
                    url = shownUrl,
                    bright = bright,
                    modifier = Modifier.align(Alignment.TopStart).fillMaxWidth().height(boxHeight),
                    open = open,
                )
            }
            Box(
                Modifier
                    .align(Alignment.TopEnd)
                    .width(boxWidth)
                    .height(boxHeight)
                    .graphicsLayer {
                        compositingStrategy = CompositingStrategy.Offscreen
                        // New UI 1: opening a title makes its picture a little bigger, out of its own corner. The
                        // finished picture is only stretched, never drawn again, so it is light work for an old TV.
                        val grow = 1f + BIG_BOX_GROW * open()
                        scaleX = grow
                        scaleY = grow
                        transformOrigin = TransformOrigin(1f, 0f)
                    }.drawWithContent {
                        drawContent()
                        // Finish F2: the same dark band along the top as every other top picture, so the last tabs
                        // and the clock stay easy to read on any art. Drawn BEFORE the edge fades (Ben 2026-12-16):
                        // it is black, and painted last it left a hard dark edge down the picture's left side once
                        // the page behind was charcoal. Now it melts away with the picture.
                        drawRect(topBand)
                        drawRect(boxLeft, blendMode = fadeBlend)
                        drawRect(boxBottom, blendMode = fadeBlend)
                    },
            ) {
                crossfade(Modifier.fillMaxSize())
            }
        }
        return
    }
    val left = LEFT_SHADE
    val bottom = BenflixShade.bottom(shadeFrom)
    val topBand = remember { BenflixShade.topBand() }
    // Side menu A (Ben 2026-11-24): the art stays put while the open menu pushes the words and rows right
    // Speed check (Ben 2026-11-28): the art and its shades are flattened into one saved picture that is only painted
    // again when the art itself changes.
    Box(
        Modifier
            .fillMaxSize()
            .underRail()
            .stayPut()
            .graphicsLayer(compositingStrategy = CompositingStrategy.Offscreen)
            .drawWithContent {
                drawContent()
                drawRect(left)
                drawRect(bottom)
                // V4 (Ben 2026-12-14): a soft shade along the very top, so the tabs and the clock stay readable on
                // bright art (they turned white on white). It fades out well above the words.
                drawRect(topBand)
            },
    ) {
        crossfade(Modifier.fillMaxSize())
    }
}

/**
 * New UI 1 (Ben 2026-12-21: the picture must not run into the left menu). The tucked menu already has plain charcoal
 * behind it, because the page starts to its right. When the menu opens over the page's left side, the same charcoal
 * goes with it and melts away past its edge, so the names are never on top of a picture. The Glass theme's menu has
 * its own glass pill and keeps it.
 */
private fun Modifier.clearOfMenu(): Modifier =
    composed {
        val push = LocalRailPush.current
        val ink = Glowfin.Ink
        if (GlowfinTheme.glass) {
            this
        } else {
            drawWithContent {
                drawContent()
                val menu = push()
                if (menu > 0f) {
                    val end = menu + MENU_MELT.toPx()
                    drawRect(
                        brush =
                            Brush.horizontalGradient(
                                0f to ink,
                                menu / end to ink,
                                1f to Color.Transparent,
                                startX = 0f,
                                endX = end,
                            ),
                        size = Size(end, size.height),
                    )
                }
            }
        }
    }

/** Finish F2: the picture box is the top 58% of the page, so the top band (a fifth of the page) is this share of it */
private const val BOX_TOP_BAND = .38f

/**
 * The words about the card you're on. Calm Home (Ben 2026-12-02, H5 H7 H8): the name in semi-bold (2 lines at most,
 * a little smaller past 24 letters), the facts in plain soft grey on one line, the score icons, time left as plain
 * words with a thin aqua bar, and the story in light letters, 2 lines at most. Every piece has a fixed size, so a
 * long name or story never pushes the rows down. [name] changes the moment you move; the rest waits until you stop.
 */
@Composable
internal fun DoorInfo(
    item: BaseItem,
    easy: Boolean,
    brightArt: Boolean,
    modifier: Modifier = Modifier,
    name: String = item.title.orEmpty(),
    /** The space between the lines (For you on Movies, Shows and Anime is a little tighter: its tabs take room) */
    gap: Dp = 6.dp,
    storyLines: Int = 2,
    storyWidth: Dp = 500.dp,
    /** An opened title on a phone writes its own name, in the phone's size */
    showName: Boolean = true,
) {
    val edge = if (brightArt) WORD_EDGE else SOFT_EDGE
    Column(verticalArrangement = Arrangement.spacedBy(gap), modifier = modifier) {
        if (showName) DoorName(name, easy = easy, edge = edge)
        val facts = remember(item, com.github.damontecres.wholphin.services.AnimeSubDub.items) { doorFacts(item) }
        if (facts.isNotEmpty()) {
            Text(
                text = facts,
                // Finish: facts are a step smaller and quieter than the story, so the name leads
                color = if (GlowfinTheme.calm) BenflixColors.Muted else BenflixColors.Soft,
                fontSize = BenflixType.small,
                fontWeight = FontWeight.Normal,
                style = LocalTextStyle.current.copy(shadow = edge),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        // Ben 2026-11-24: the age rating and scores sit as bare icons right under the year and time.
        // The "for you" percent was removed (Ben 2026-11-26).
        if (!easy) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(14.dp),
            ) {
                DoorScoreIcons(item = item)
            }
        }
        DoorLeft(item, edge)
        if (!easy && storyLines > 0) DoorStory(item, storyLines, storyWidth, edge)
    }
}

/** What it's about, a few lines (nothing when there is no story) */
@Composable
internal fun DoorStory(
    item: BaseItem,
    lines: Int,
    width: Dp = 500.dp,
    edge: Shadow = SOFT_EDGE,
) {
    val story = item.data.overview
    if (story.isNullOrBlank()) return
    Text(
        text = story,
        color = STORY,
        fontSize = BenflixType.body,
        // Calm C1 (Ben 2026-12-03): Lexend Light only from 18 up; the story is normal weight
        fontWeight = if (BenflixType.body.value >= 18f) FontWeight.Light else FontWeight.Normal,
        lineHeight = BenflixType.body * 1.4f,
        style = LocalTextStyle.current.copy(shadow = edge),
        maxLines = lines,
        overflow = TextOverflow.Ellipsis,
        modifier = Modifier.padding(top = 2.dp).widthIn(max = width),
    )
}

/**
 * The name on the describing top: 2 lines at most, smaller when it's long (Ben's H8 rule). Set light since
 * Jellyfin feel T3 (Ben 2026-12-16).
 */
@Composable
internal fun DoorName(
    name: String,
    easy: Boolean,
    edge: Shadow = SOFT_EDGE,
) {
    val size =
        when {
            name.length > LONGER_NAME -> NAME_LONGER_SIZE
            name.length > LONG_NAME -> NAME_LONG_SIZE
            else -> NAME_SIZE
        }
    // Full check 2L (Ben 2026-12-21): a smaller name still takes the full-size line, so the year, scores and story
    // under it stay where they are when you move from a short name to a long one
    val line = with(LocalDensity.current) { (NAME_SIZE * 1.1f).toDp() }
    Text(
        text = name,
        color = BenflixColors.Text,
        fontSize = if (easy) size * 1.1f else size,
        fontWeight = com.github.damontecres.wholphin.ui.theme.BenflixWeight.BigName,
        lineHeight = size * 1.1f,
        style = LocalTextStyle.current.copy(shadow = edge),
        maxLines = 2,
        overflow = TextOverflow.Ellipsis,
        modifier =
            Modifier
                .heightIn(min = line)
                .wrapContentHeight(Alignment.CenterVertically)
                .widthIn(max = 540.dp),
    )
}

/**
 * Calm H4 + D2 (Ben 2026-12-02): how far you are as a thin aqua bar and plain words ("S11 · E4 "Name" · 14 min
 * left"), or a small aqua dot and "New on Glowfin" for something added this week. Nothing else gets a line here.
 */
@Composable
internal fun DoorLeft(
    item: BaseItem,
    edge: Shadow = SOFT_EDGE,
) {
    val progress = remember(item) { item.progress() }
    val words = remember(item) { doorLeftWords(item, progress) } ?: return
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        if (progress != null) {
            Box(
                Modifier
                    .width(LEFT_BAR)
                    .height(3.dp)
                    .background(Color.White.copy(alpha = .18f), BenflixShapes.Round),
            ) {
                Box(
                    Modifier
                        .fillMaxWidth(progress)
                        .height(3.dp)
                        .background(Glowfin.Aqua, BenflixShapes.Round),
                )
            }
        } else {
            Box(Modifier.size(8.dp).background(Glowfin.Mark, CircleShape))
        }
        Text(
            text = words,
            color = LEFT_WORDS,
            fontSize = BenflixType.small,
            style = LocalTextStyle.current.copy(shadow = edge),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

/** The words beside the bar: where you are and how long is left, or that it's new this week */
internal fun doorLeftWords(
    item: BaseItem,
    progress: Float?,
): String? {
    val where =
        if (item.type == BaseItemKind.EPISODE) {
            val d = item.data
            val se = listOfNotNull(d.parentIndexNumber?.let { "S$it" }, d.indexNumber?.let { "E$it" }).joinToString(" · ")
            val episode = d.name?.takeIf { it.isNotBlank() }?.let { "\u201C$it\u201D" }
            listOfNotNull(se.takeIf { it.isNotEmpty() }, episode).joinToString(" ")
        } else {
            null
        }
    if (progress != null) {
        val left = doorTimeLeft(item)
        return listOfNotNull(where?.takeIf { it.isNotEmpty() }, left).joinToString(" · ").takeIf { it.isNotEmpty() }
    }
    if (item.type == BaseItemKind.EPISODE && !where.isNullOrEmpty()) {
        // Up next: the episode you'd land on, with a dot instead of a bar until you start it
        return if (item.played) null else where
    }
    return doorTag(item)
}

/** The same scores as bare icons in a row, for under the facts line (episodes use their show's scores) */
@Composable
internal fun DoorScoreIcons(
    item: BaseItem,
    modifier: Modifier = Modifier,
) {
    if (item.type == BaseItemKind.EPISODE) {
        val series = rememberSeriesOf(item)
        val rating = item.data.officialRating ?: series?.data?.officialRating
        if (series == null) {
            ScoreIcons(rating = rating, scores = emptyList(), modifier = modifier)
        } else {
            ScoreIcons(rating = rating, scores = rememberScoreParts(series), modifier = modifier)
        }
    } else {
        ScoreIcons(rating = item.data.officialRating, scores = rememberScoreParts(item), modifier = modifier)
    }
}

/** The small tag under the facts line: a dot and a few words */
@Composable
internal fun DoorTag(
    text: String,
    /** Search: yellow for "Not on Glowfin yet" (things to ask for) */
    yellow: Boolean = false,
) {
    val shape = BenflixShapes.Pill
    val calm = GlowfinTheme.calm
    val dot = if (yellow && !calm) TAG_YELLOW else Glowfin.Mark
    val words =
        if (calm) {
            BenflixColors.Text
        } else if (yellow) {
            TAG_YELLOW_TEXT
        } else {
            TAG_TEXT
        }
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp),
        modifier =
            Modifier
                .background(BenflixColors.Tray.copy(alpha = .55f), shape)
                .background(dot.copy(alpha = .16f), shape)
                .border(1.dp, dot.copy(alpha = .5f), shape)
                .padding(horizontal = 9.dp, vertical = 2.dp),
    ) {
        Box(Modifier.size(6.dp).background(dot, CircleShape))
        Text(
            text = text,
            color = words,
            fontSize = BenflixType.tag,
            fontWeight = FontWeight.Medium,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

/** "2024 · 2h 46m · Science fiction" (shows: "2019 · 3 seasons · Drama"; episodes: "S2 E5 · Episode name") */
internal fun doorFacts(item: BaseItem): String {
    val d = item.data
    val parts =
        if (item.type == BaseItemKind.EPISODE) {
            // Calm D2: the episode is named on the time-left line, so the facts say how long it is
            listOfNotNull(
                d.premiereDate?.year?.toString(),
                d.runTimeTicks?.ticks?.let(::lengthText),
            )
        } else {
            listOfNotNull(
                d.productionYear?.toString(),
                d.runTimeTicks
                    ?.ticks
                    ?.takeIf { item.type == BaseItemKind.MOVIE }
                    ?.let(::lengthText),
                d.childCount?.takeIf { item.type == BaseItemKind.SERIES && it > 0 }?.let { if (it == 1) "1 season" else "$it seasons" },
                d.genres?.firstOrNull(),
                // Sub and dub D2 (Ben 2026-12-18): "SUB | DUB" for the anime cover the remote is on
                com.github.damontecres.wholphin.services.AnimeSubDub
                    .infoFor(item.id)
                    ?.label,
            )
        }
    return parts.filter { it.isNotBlank() }.joinToString(" · ")
}

/** The tag: how long is left on something you started, else "New on Glowfin" for things added this week */
internal fun doorTag(item: BaseItem): String? {
    if (item.progress() != null) {
        doorTimeLeft(item)?.let { return it }
    }
    val added = item.data.dateLastMediaAdded ?: item.data.dateCreated
    if (!item.played && added != null && added.isAfter(LocalDateTime.now().minusDays(NEW_DAYS))) {
        return if (item.type == BaseItemKind.SERIES) "New episodes on Glowfin" else "New on Glowfin"
    }
    return null
}

/** "1 h 12 min left" or "40 min left" */
internal fun doorTimeLeft(item: BaseItem): String? {
    val total = item.data.runTimeTicks?.ticks ?: return null
    val minutes = (total - item.playbackPosition).inWholeMinutes
    return when {
        minutes <= 0 -> null
        minutes >= 60 -> "${minutes / 60} h ${minutes % 60} min left"
        else -> "$minutes min left"
    }
}

/**
 * The shade on the left, only as wide as the words (the right side of the art stays bright). It starts under the side
 * menu at the screen's edge, so the menu needs no dark bar of its own. Glowfin Tint (Ben 2026-11-23, option C):
 * Glowfin's deep violet melting into navy instead of plain black, deep behind the menu and the words.
 */
private val LEFT_SHADE
    get() =
        when {
            GlowfinTheme.calm -> CALM_LEFT
            GlowfinTheme.pieces.flatBackdrop -> SolidColor(GlowfinTheme.look.ink.copy(alpha = .58f))
            GlowfinTheme.look === BluePurpleLook -> GLOWFIN_TINT
            else -> themeShade(GlowfinTheme.look.ink)
        }

private val GLOWFIN_TINT =
    Brush.horizontalGradient(
        0f to Color(22, 10, 58).copy(alpha = .96f),
        .18f to Color(20, 14, 66).copy(alpha = .88f),
        .38f to Color(14, 30, 78).copy(alpha = .62f),
        .56f to Color(10, 34, 80).copy(alpha = .28f),
        .72f to Color.Transparent,
    )

/**
 * Calm H6 (Ben 2026-12-02): the plain page colour behind the words, clear on the right. No colour of its own and no dark band
 * along the very top.
 */
private val CALM_LEFT: Brush
    get() {
        // Jellyfin feel C1: the page colour (charcoal), so the shade melts into the page under the picture
        val page = Glowfin.Ink
        return Brush.horizontalGradient(
            0f to page.copy(alpha = .88f),
            .3f to page.copy(alpha = .66f),
            .62f to Color.Transparent,
        )
    }

/** Picture up and right: how tall the picture box is (share of the page), its shape, and the widest it may get */
private const val ART_BOX_SHARE = .58f
private const val ART_BOX_RATIO = 16f / 9f
private const val ART_BOX_MAX_WIDTH = .62f

/**
 * New UI 1 (Ben 2026-12-21: "the background image is being hidden too much"): on Home, Movies, Shows and Anime the
 * picture is bigger and stays clear further left and further down. It grows a little more while its title is open.
 */
private const val BIG_BOX_SHARE = .685f
private const val BIG_BOX_MAX_WIDTH = .74f
private const val BIG_BOX_GROW = .15f

/** How far past the open menu the charcoal melts away */
private val MENU_MELT = 180.dp

private val CLOSED: () -> Float = { 0f }

/** The big box stays faint until the story's words end (about a third in), then clears quickly */
private fun bigLeft(ink: Color) =
    Brush.horizontalGradient(
        0f to ink,
        .32f to ink.copy(alpha = .7f),
        .56f to Color.Transparent,
    )

/** ...and only melts under the first row's covers, so most of its height is clear */
private fun bigBottom(ink: Color) =
    Brush.verticalGradient(
        .6f to Color.Transparent,
        .8f to ink.copy(alpha = .85f),
        .9f to ink,
    )

/** A tall cover (manga) keeps its own shape: 2 wide by 3 tall */
private const val TALL_BOX_RATIO = 2f / 3f

/** A tall cover's box is narrow, so it only melts on its very left edge... */
private fun tallLeft(ink: Color) =
    Brush.horizontalGradient(
        0f to ink,
        .1f to ink.copy(alpha = .5f),
        .26f to Color.Transparent,
    )

/** ...and only the last bit of its bottom, so the whole cover shows */
private fun tallBottom(ink: Color) =
    Brush.verticalGradient(
        .78f to Color.Transparent,
        .94f to ink.copy(alpha = .8f),
        1f to ink,
    )

/** The picture box melts into black on its left side, behind the words */
private fun boxLeft(ink: Color) =
    Brush.horizontalGradient(
        0f to ink,
        .18f to ink.copy(alpha = .55f),
        .42f to Color.Transparent,
    )

/** ...and at its bottom, into the rows */
private fun boxBottom(ink: Color) =
    Brush.verticalGradient(
        .62f to Color.Transparent,
        .9f to ink.copy(alpha = .85f),
        1f to ink,
    )

/** The same shade for the other themes, in the theme's own background colour (Ben 2026-11-28: no purple on Slate or Classic) */
private fun themeShade(ink: Color) =
    Brush.horizontalGradient(
        0f to ink.copy(alpha = .96f),
        .18f to ink.copy(alpha = .88f),
        .38f to ink.copy(alpha = .62f),
        .56f to ink.copy(alpha = .28f),
        .72f to Color.Transparent,
    )

/** A faint edge under the words so they stay clear on any art (stronger on very bright art) */
private val SOFT_EDGE = Shadow(color = Color.Black.copy(alpha = .5f), offset = Offset(0f, 1.5f), blurRadius = 4f)
private val WORD_EDGE = Shadow(color = Color.Black.copy(alpha = .7f), offset = Offset(0f, 1.5f), blurRadius = 4f)

private val TAG_TEXT = Color(0xFFC9FBFF)
private val TAG_YELLOW = Color(0xFFF2B33D)
private val TAG_YELLOW_TEXT = Color(0xFFFFE7B5)
private const val NEW_DAYS = 7L
private const val ART_FADE_MS = 400
private const val ART_GAP_MS = 150L
private const val CALM_FADE_MS = BenflixMotion.SLOW_MS
private const val CALM_DIM = .12f

/** Episode pictures narrower than this look blurry stretched over a TV, so the show's big picture is used */
private const val MIN_EPISODE_ART_WIDTH = 1280
private const val CALM_DIM_BRIGHT = .28f

/** The name's size, and the smaller sizes for names longer than [LONG_NAME] and [LONGER_NAME] letters (Ben's H8 rule) */
private val NAME_SIZE = 34.sp
private val NAME_LONG_SIZE = 29.sp
private val NAME_LONGER_SIZE = 25.sp
private const val LONG_NAME = 24
private const val LONGER_NAME = 34

/** The story's soft white and the time-left words' near-white */
private val STORY = Color(0xFFD8DADD)
internal val LEFT_WORDS = Color(0xFFE3E5E8)
private val LEFT_BAR = 120.dp

/*
 * Glowfin new look, part 3 (Ben approved 2026-11-22): Music, Books and Games land straight on a row too. Their
 * covers are square or tall, so instead of art filling the screen the cover of the card you're on stands sharp at
 * the top right, with its own colours glowing softly behind the page. The words on the left are the same as Home and
 * Movies (part 2): a fixed title box, a "by" line, a short facts line, the aqua tag and a 2-line story.
 * Made for the TCL TVs: one small cover, two painted colour fades, no blur.
 */

/** What the cover top says about the card you're on */
internal data class CoverTopWords(
    val title: String,
    /** The artist or author, under the name */
    val by: String? = null,
    val facts: String = "",
    val tag: String? = null,
    val story: String? = null,
    /** One more small line (a game's top 3 scores) */
    val extra: String? = null,
    /** Calm U7: how far you are (0..1); shown as a thin aqua line with the tag's words beside it */
    val progress: Float? = null,
)

/** How tall the cover top is (counting the header it sits under): about half the screen, like Home and Movies */
internal fun coverTopHeight(
    screenHeight: Dp,
    overlap: Dp,
): Dp = (screenHeight * TOP_SHARE).coerceIn(overlap + 180.dp, overlap + 230.dp)

/**
 * The top of the Music, Books and Games For you tabs on TV and wide screens. [shown] is the card you're on (it should
 * already wait until you stop moving); [cover] draws its cover, [coverRatio] is the cover's width for its height.
 */
@Composable
internal fun <T> CoverDoorTop(
    shown: T,
    words: CoverTopWords,
    glow: CoverGlowColors,
    height: Dp,
    overlap: Dp,
    coverRatio: Float,
    modifier: Modifier = Modifier,
    edge: Dp = BenflixSpace.tvEdge,
    /** Ben 2026-11-23: Books shows no cover at the top right (the same book is right there in the row) */
    showCover: Boolean = true,
    /** How many lines the story may take; by default calm strips with no cover keep it to one */
    storyLines: Int? = null,
    cover: @Composable (T, Modifier) -> Unit,
) {
    // Calm U1/U7 (Ben 2026-12-02): black page, no coloured glow behind the top, the cover sharp with no shadow
    val calm = GlowfinTheme.calm
    BoxWithConstraints(modifier.fillMaxWidth().height(height)) {
        // The glow reaches up under the header and tabs, and a little way down behind the first row
        if (!calm) {
            CoverGlow(
                glow,
                Modifier
                    .fillMaxWidth()
                    .underRail()
                    .wrapContentHeight(Alignment.Top, unbounded = true)
                    .height(height * GLOW_REACH),
            )
        }
        val coverHeight = (height - overlap - COVER_TOP - COVER_BOTTOM).coerceAtLeast(60.dp)
        val coverWidth = if (showCover) coverHeight * coverRatio else 0.dp
        // Seen on the robot's TV pictures (2026-12-15): on a TV the cover ran 32 dp past the clock, into the edge
        // older TVs cut off. It ends on the same right line as the clock now.
        val coverEnd = if (rememberIsTv()) BenflixSpace.tvOuterEdge else edge
        // The cover on the right, whole and sharp, like an album standing on a shelf
        if (showCover) {
            Box(
                Modifier
                    .align(Alignment.TopEnd)
                    .padding(top = overlap + COVER_TOP, end = coverEnd)
                    .height(coverHeight)
                    .aspectRatio(coverRatio)
                    .then(if (calm) Modifier.clip(BenflixShapes.Card) else Modifier.shadow(18.dp, BenflixShapes.Card)),
            ) {
                Crossfade(targetState = shown, animationSpec = tween(COVER_FADE_MS), label = "coverTop") { t ->
                    cover(t, Modifier.fillMaxSize())
                }
            }
        }
        val room = (maxWidth - coverWidth - edge - coverEnd - 32.dp).coerceAtLeast(200.dp)
        CoverWords(
            words,
            // Calm W1/U7: the short strips with no corner cover keep the story to one line
            storyLines = storyLines ?: if (calm && !showCover) 1 else 2,
            modifier =
                Modifier
                    .align(Alignment.TopStart)
                    .padding(start = edge, top = overlap + 2.dp)
                    .width(room.coerceAtMost(560.dp)),
        )
    }
}

@Composable
private fun CoverWords(
    words: CoverTopWords,
    modifier: Modifier,
    storyLines: Int = 2,
) {
    // Calm: the Home top's words: white name, grey facts in normal weight, light story
    val calm = GlowfinTheme.calm
    val factWeight = if (calm) FontWeight.Normal else FontWeight.SemiBold
    Column(verticalArrangement = Arrangement.spacedBy(6.dp), modifier = modifier) {
        CompositionLocalProvider(LocalTitleExtras provides NO_LOGO) {
            TitleBox(title = words.title, wide = true, height = 60.dp, width = 320.dp)
        }
        words.by?.takeIf { it.isNotBlank() }?.let {
            Text(
                text = it,
                color = BenflixColors.Soft,
                fontSize = BenflixType.body,
                fontWeight = if (calm) FontWeight.Medium else FontWeight.SemiBold,
                style = LocalTextStyle.current.copy(shadow = SOFT_EDGE),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        if (words.facts.isNotBlank()) {
            Text(
                text = words.facts,
                color = if (calm) BenflixColors.Muted else BenflixColors.Text,
                fontSize = if (calm) BenflixType.small else BenflixType.body,
                fontWeight = factWeight,
                style = LocalTextStyle.current.copy(shadow = SOFT_EDGE),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        val progress = words.progress
        if (calm && progress != null) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                com.github.damontecres.wholphin.ui.detail.title
                    .CalmProgressBar(progress = progress, width = LEFT_BAR)
                words.tag?.takeIf { it.isNotBlank() }?.let {
                    Text(it, color = LEFT_WORDS, fontSize = BenflixType.small, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
            }
        } else {
            words.tag?.takeIf { it.isNotBlank() }?.let { DoorTag(it) }
        }
        words.story?.takeIf { it.isNotBlank() }?.let {
            Text(
                text = it,
                color = BenflixColors.Text.copy(alpha = .92f),
                fontSize = BenflixType.small,
                lineHeight = BenflixType.small * 1.35f,
                style = LocalTextStyle.current.copy(shadow = SOFT_EDGE),
                maxLines = storyLines,
                overflow = TextOverflow.Ellipsis,
            )
        }
        words.extra?.takeIf { it.isNotBlank() }?.let {
            Text(
                text = it,
                color = BenflixColors.Soft,
                fontSize = BenflixType.small,
                fontWeight = if (calm) FontWeight.Normal else FontWeight.Bold,
                style = LocalTextStyle.current.copy(shadow = SOFT_EDGE),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

/** Music, Books and Games covers are never logos, so the title box always shows the name */
private val NO_LOGO = TitleExtras()
private const val TOP_SHARE = 0.52f
private const val GLOW_REACH = 1.7f
private val COVER_TOP = 4.dp
private val COVER_BOTTOM = 16.dp

/** Where the dark fade at the bottom of the art starts (share of the screen from the top) */
internal const val BOTTOM_SHADE_FROM = .42f

/** Home on TV (Ben 2026-11-24, idea A): the rows sit low, so the bottom fade starts lower and more art shows */
internal const val LOW_ROWS_SHADE_FROM = .54f
private const val COVER_FADE_MS = 250

/**
 * Speed batch 1 (Ben 2026-12-06, A2): before an episode's own picture is used at the top, [DoorArt] checks how wide it
 * is (small guide pictures look blurry). That check used to happen when you stopped on the episode, so the picture
 * waited for it. Here every episode in the rows is checked once, quietly, when the rows arrive, so stopping on one
 * shows its picture straight away. The answers are kept by [com.github.damontecres.wholphin.services.ImageUrlService].
 */
@Composable
internal fun PrefetchEpisodeArtWidths(items: List<BaseItem>) {
    val imageUrlService = LocalImageUrlService.current
    val episodes =
        remember(items) {
            items
                .asSequence()
                .filter { it.type == BaseItemKind.EPISODE }
                .mapNotNull { e ->
                    e.data.imageTags
                        ?.get(ImageType.PRIMARY)
                        ?.let { e.id to it }
                }.distinct()
                .take(EPISODE_WIDTH_PREFETCH)
                .toList()
        }
    LaunchedEffect(episodes) {
        if (episodes.isEmpty()) return@LaunchedEffect
        withContext(WholphinDispatchers.IO) {
            // a few at a time, so the rows' own pictures still come first
            episodes.chunked(EPISODE_WIDTH_AT_ONCE).forEach { group ->
                group.map { (id, tag) -> async { imageUrlService.primaryImageWidth(id, tag) } }.awaitAll()
            }
        }
    }
}

private const val EPISODE_WIDTH_PREFETCH = 40
private const val EPISODE_WIDTH_AT_ONCE = 4
