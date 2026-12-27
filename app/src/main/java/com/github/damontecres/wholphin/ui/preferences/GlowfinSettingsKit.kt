package com.github.damontecres.wholphin.ui.preferences

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.DialogProperties
import androidx.tv.material3.ClickableSurfaceDefaults
import androidx.tv.material3.Icon
import androidx.tv.material3.Text
import com.github.damontecres.wholphin.R
import com.github.damontecres.wholphin.ui.FontAwesome
import com.github.damontecres.wholphin.ui.components.BenflixIcon
import com.github.damontecres.wholphin.ui.components.BoardAct
import com.github.damontecres.wholphin.ui.components.BoardRow
import com.github.damontecres.wholphin.ui.components.LocalBoardFoot
import com.github.damontecres.wholphin.ui.theme.BenflixColors
import com.github.damontecres.wholphin.ui.theme.BenflixShapes
import com.github.damontecres.wholphin.ui.theme.BenflixSpace
import com.github.damontecres.wholphin.ui.theme.BenflixType
import com.github.damontecres.wholphin.ui.theme.GlassPieces
import com.github.damontecres.wholphin.ui.theme.Glowfin
import com.github.damontecres.wholphin.ui.theme.GlowfinDisplayFont
import com.github.damontecres.wholphin.ui.theme.GlowfinTheme
import com.github.damontecres.wholphin.ui.theme.ListStyle
import com.github.damontecres.wholphin.ui.theme.fadingSurfaceColors
import com.github.damontecres.wholphin.ui.theme.frostedSheet
import com.github.damontecres.wholphin.ui.theme.lightAmount
import com.github.damontecres.wholphin.ui.touch.Dialog
import com.github.damontecres.wholphin.ui.touch.rememberIsTv
import com.github.damontecres.wholphin.ui.tryRequestFocus
import com.github.damontecres.wholphin.ui.util.Surface
import com.github.damontecres.wholphin.ui.util.itemsIndexed

/*
 * Glowfin Settings (Ben's pick S1, Nov 2026, new look 2026-11-23): the same look everywhere in Settings,
 * Help and the Server page. A setting shows its current choice in aqua on the right, and the lit one adds one
 * line explaining it. Choices open in a small list on the right that saves straight away. Nothing grows,
 * so it stays smooth on the weak TCL TVs.
 */

/** Behind the scenes is Ben's only, so its name is yellow */
val GlowfinAdminYellow: Color get() = BenflixColors.Check

private val BarWidth = 3.dp

/*
 * Glowfin new look (Ben approved 2026-11-22, Settings part): groups are see-through pills on the left
 * (the open one solid white), and the settings sit in a tall right-hand panel over a dimmed picture.
 * The setting you're on is solid white with the aqua ring, like every other focus in the app.
 * Nothing grows and nothing blurs, so it stays smooth on the weak TCL TVs.
 */
private val PillShape get() = if (plainList) BenflixShapes.Small else BenflixShapes.Pill
private val CardShape get() = if (plainList) BenflixShapes.Small else BenflixShapes.Card

/** A theme's plain list (Classic): no cards, thin lines between rows, the lit row fills with the theme's lit colour */
internal val plainList get() = GlowfinTheme.pieces.lists == ListStyle.Plain

/** What the lit row fills with: white on Glowfin, the theme's lit colour on a plain list */
internal val LitFill get() = if (plainList) BenflixColors.FocusFill else Color.White

/** A plain list's thin line under each row (nothing on Glowfin). It draws inside the row, so no row changes size. */
internal fun Modifier.plainListLine(): Modifier =
    if (!plainList) {
        this
    } else {
        drawBehind { drawRect(Glowfin.Line, topLeft = Offset(0f, size.height - 1.dp.toPx()), size = Size(size.width, 1.dp.toPx())) }
    }

/**
 * Calm K1-K4 (Ben 2026-12-02): black page, plain-word groups and rows with no see-through cards or aqua ring, grey
 * values, and the spot the remote is on a plain white row with dark words
 */
internal val calmKit get() = GlowfinTheme.calm && !plainList

/** The see-through fill and edge of a pill or setting that isn't lit */
internal val GlowfinGlass get() =
    when {
        // Glass theme upgrade (Ben 2026-12-12, D1): Settings rows are clear glass too, not plain words
        GlowfinTheme.glass && !plainList -> GlassPieces.Fill

        plainList || calmKit -> Color.Transparent

        else -> Color.White.copy(alpha = .06f)
    }
private val GlassEdge get() =
    when {
        GlowfinTheme.glass && !plainList -> GlassPieces.Rim
        plainList || calmKit -> Color.Transparent
        else -> Color.White.copy(alpha = .08f)
    }

/** The soft aqua ring around whatever the remote is on */
internal val GlowfinRing get() = if (plainList || calmKit) Color.Transparent else Glowfin.Aqua.copy(alpha = .6f)

/** Calm: a setting's current choice is grey, not aqua */
private val ValueColor get() = if (calmKit) BenflixColors.Soft else Glowfin.Aqua

/** Words on a solid white pill or row */
internal val OnWhiteText get() = if (plainList) BenflixColors.OnFocusFill else Glowfin.Ink
private val OnWhiteValue get() =
    when {
        plainList -> BenflixColors.OnFocusFill
        calmKit -> Color(0xFF4A4F57)
        else -> Color(0xFF0B7D86)
    }
private val OnWhiteDim get() = if (plainList) BenflixColors.OnFocusFill.copy(alpha = .85f) else Color(0xFF4A4F72)
private val OnWhiteYellow = Color(0xFF8A5A00)

/** How see-through the page is over the last picture (Settings, Help, Server): the picture shows at about 28% */
private const val DIM_PAGE_ALPHA = .72f

/** The page behind Settings, Help and the Server page on TV: the last picture, dimmed (no blur) */
fun Modifier.glowfinDimmedPage(): Modifier =
    this.background(
        when {
            // Glass theme (Ben 2026-12-12): the glass colour shows behind Settings, Help and the Server page
            GlowfinTheme.glass -> Color.Black.copy(alpha = GLASS_PAGE_ALPHA)

            calmKit -> Glowfin.Ink

            else -> Glowfin.Ink.copy(alpha = DIM_PAGE_ALPHA)
        },
    )

/** Glass: a light veil over the glass colour (plain black when the colour is off, since nothing is behind it) */
private const val GLASS_PAGE_ALPHA = .2f

/** The tall right-hand panel the settings slide into (like the story panel) */
@Composable
fun GlowfinRightPanel(
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit,
) {
    Box(
        modifier
            .fillMaxHeight()
            .background(
                when {
                    GlowfinTheme.glass -> Color.Black.copy(alpha = .3f)
                    calmKit -> Glowfin.Ink
                    else -> Glowfin.Deep.copy(alpha = .94f)
                },
            ).drawBehind { if (!calmKit) drawRect(Glowfin.Line, size = Size(1.dp.toPx(), size.height)) }
            .padding(start = 20.dp, end = 20.dp, top = 8.dp),
    ) {
        content()
    }
}

/** Draws the aqua bar down the row's left edge */
private fun Modifier.aquaBar(on: Boolean): Modifier =
    if (!on) {
        this
    } else {
        drawBehind { drawRect(Glowfin.Aqua, size = Size(BarWidth.toPx(), size.height)) }
    }

/** Where the TV's left list starts, and how far in the words of its pills sit: together they make the left line */
val SIDE_LIST_START = BenflixSpace.tvEdge - 14.dp
val SIDE_LIST_WORDS = 14.dp

/** S1: how big the small picture before a list row's words is */
private val LIST_ICON = 18.dp

/** For the heading above the TV's left list: its own 8 dp plus this puts it on the left line too */
fun Modifier.sideListHeading(): Modifier = padding(start = SIDE_LIST_WORDS - 8.dp)

/** A big heading at the top of a list or a page ("Settings", "Watching", "Server") */
@Composable
fun GlowfinPageHeading(
    text: String,
    modifier: Modifier = Modifier,
    color: Color = Glowfin.Text,
) {
    Text(
        text = text,
        color = color,
        fontFamily = GlowfinDisplayFont,
        fontWeight = FontWeight.SemiBold,
        fontSize = BenflixType.pageTitle,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
        modifier = modifier.padding(start = 8.dp, top = 6.dp, bottom = 14.dp),
    )
}

/**
 * The left list (TV): the group pills float straight over the dimmed picture, no strip behind them.
 * Polish round 4 L6: it starts 2 dp past the side menu, so with the 14 dp inside each pill the words sit on the
 * same left line as every other page ([BenflixSpace.tvEdge], 82 dp from the screen's edge).
 */
@Composable
fun GlowfinSideListPanel(
    modifier: Modifier = Modifier,
    width: Dp = 280.dp,
    content: @Composable () -> Unit,
) {
    Box(
        modifier
            .width(width)
            .fillMaxHeight()
            .padding(start = SIDE_LIST_START, end = 4.dp, top = 20.dp, bottom = 12.dp),
    ) {
        content()
    }
}

/**
 * One row in a left list (a Settings group, a Help part, a Server part, a profile menu line).
 * [selected] is the page showing on the right.
 */
@Composable
fun GlowfinListRow(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    labelColor: Color = Glowfin.Text,
    note: String? = null,
    noteColor: Color = Glowfin.Aqua,
    supporting: String? = null,
    chevron: Boolean = false,
    onFocused: () -> Unit = {},
    /** Jellyfin feel S1: a small line picture before the words (the Settings groups) */
    icon: BenflixIcon? = null,
    /** New UI 5: a line that folds; its arrow points down while what it holds shows under it */
    open: Boolean = false,
) {
    var focused by remember { mutableStateOf(false) }
    val isTv = rememberIsTv()
    // The open group (and the one the remote is on) is a solid white pill with dark words.
    // Calm K1: only the remote's spot is white; the open group is white words with a short line under it, the rest
    // grey words; Behind the scenes gets a small lock instead of yellow words.
    val calm = calmKit
    val white = if (calm) focused else selected || focused
    val shape = if (supporting == null) PillShape else CardShape
    val adminLock = calm && labelColor == GlowfinAdminYellow
    val wordColor =
        when {
            calm && !white -> if (selected) Glowfin.Text else BenflixColors.Soft
            !white -> labelColor
            labelColor == GlowfinAdminYellow -> OnWhiteYellow
            else -> OnWhiteText
        }
    Surface(
        onClick = onClick,
        shape = ClickableSurfaceDefaults.shape(shape),
        // Jellyfin feel K1 (Ben 2026-12-15): the white fill fades on and off instead of snapping
        colors =
            fadingSurfaceColors(
                amount = lightAmount(focused),
                container = if (selected && !calm) LitFill.copy(alpha = .92f) else GlowfinGlass,
                content = wordColor,
                litContainer = LitFill,
                litContent = wordColor,
            ),
        border =
            ClickableSurfaceDefaults.border(
                border = androidx.tv.material3.Border(androidx.compose.foundation.BorderStroke(1.dp, GlassEdge), shape = shape),
                focusedBorder = androidx.tv.material3.Border(androidx.compose.foundation.BorderStroke(3.dp, GlowfinRing), shape = shape),
            ),
        scale = ClickableSurfaceDefaults.scale(focusedScale = 1f),
        modifier =
            modifier
                .fillMaxWidth()
                .padding(vertical = 2.dp)
                .plainListLine()
                .onFocusChanged {
                    focused = it.isFocused
                    if (it.isFocused) onFocused()
                },
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier =
                Modifier
                    .fillMaxWidth()
                    .padding(start = if (isTv) SIDE_LIST_WORDS else 18.dp, end = 14.dp, top = 9.dp, bottom = 9.dp),
        ) {
            if (icon != null) {
                Icon(
                    imageVector = icon.vector,
                    contentDescription = null,
                    tint = wordColor,
                    modifier = Modifier.padding(end = 12.dp).size(LIST_ICON),
                )
            }
            Column(Modifier.weight(1f)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        text = label,
                        color = wordColor,
                        fontSize = BenflixType.body,
                        fontWeight = if (calm) FontWeight.Medium else FontWeight.SemiBold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f, fill = false),
                    )
                    if (adminLock) {
                        Icon(
                            imageVector = BenflixIcon.LOCK.vector,
                            contentDescription = "Only you",
                            tint = wordColor,
                            modifier = Modifier.padding(start = 8.dp).size(14.dp),
                        )
                    }
                }
                if (calm && selected && !white) {
                    Box(
                        Modifier
                            .padding(top = 4.dp)
                            .size(width = 18.dp, height = 2.dp)
                            .background(Glowfin.Text, BenflixShapes.Small),
                    )
                }
                supporting?.let {
                    Text(
                        text = it,
                        color = if (white) OnWhiteDim else Glowfin.Dim,
                        fontSize = BenflixType.small,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
            note?.let {
                Text(
                    text = it,
                    color =
                        if (white) {
                            OnWhiteValue
                        } else if (calm && noteColor == Glowfin.Aqua) {
                            BenflixColors.Soft
                        } else {
                            noteColor
                        },
                    fontSize = BenflixType.small,
                    fontWeight = FontWeight.Medium,
                    maxLines = 1,
                    modifier = Modifier.padding(start = 8.dp),
                )
            }
            if (chevron) {
                Icon(
                    imageVector = BenflixIcon.CHEVRON.vector,
                    contentDescription = null,
                    tint = if (white) OnWhiteValue else ValueColor,
                    modifier = Modifier.padding(start = 6.dp).size(18.dp).rotate(if (open) 90f else 0f),
                )
            }
        }
    }
}

/** New UI 5 (Ben 2026-12-21): the white name above a part of the Settings or Server list ("Everything else") */
@Composable
internal fun SettingsBigHeading(text: String) {
    Text(
        text = text,
        color = Glowfin.Text,
        fontFamily = GlowfinDisplayFont,
        fontWeight = FontWeight.SemiBold,
        fontSize = BenflixType.rowName,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
        modifier = Modifier.padding(start = SIDE_LIST_WORDS, top = 14.dp, bottom = 6.dp),
    )
}

/**
 * Some settings only have one line of words under their name. A short one ("On", "4.12", "None hidden")
 * is the current choice, so it goes on the right in aqua; a longer one explains the setting.
 */
internal fun splitSummary(summary: String?): Pair<String?, String?> {
    val s = summary?.trim()?.takeIf { it.isNotEmpty() } ?: return null to null
    return if (s.length <= VALUE_MAX_CHARS && !s.contains(". ")) s to null else null to s
}

private const val VALUE_MAX_CHARS = 26

/**
 * One setting: its name on the left, the current choice in aqua on the right. The one you're on is lifted,
 * gets the aqua bar and one line explaining it (phones always show the line, they have no "lit" row).
 */
@Composable
fun GlowfinSettingRow(
    title: String,
    value: String?,
    explain: String?,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    onLongClick: (() -> Unit)? = null,
    interactionSource: MutableInteractionSource = remember { MutableInteractionSource() },
    valueColor: Color = ValueColor,
    titleColor: Color = Glowfin.Text,
    enabled: Boolean = true,
    checked: Boolean? = null,
    /** Its choices, for the TV's lists that show them at the bottom (null = one button that opens it) */
    acts: List<BoardAct>? = null,
    /** On those lists OK goes down to the choices instead of doing something itself */
    choose: Boolean = false,
) {
    // Light Trails: on the TV's lists a setting is one line, and the bottom of the page explains it
    if (LocalBoardFoot.current != null) {
        val hot = titleColor != Glowfin.Text || valueColor != ValueColor
        BoardRow(
            title = title,
            value = value,
            explain = explain,
            onClick = onClick,
            modifier = modifier,
            onLongClick = onLongClick,
            interactionSource = interactionSource,
            acts = acts ?: listOf(BoardAct("Open", onClick = onClick)),
            hot = hot,
            hotColor = if (titleColor != Glowfin.Text) titleColor else valueColor,
            choose = choose,
        )
        return
    }
    val calm = calmKit
    val isTv = rememberIsTv()
    val focused by interactionSource.collectIsFocusedAsState()
    // The setting you're on is solid white with the aqua ring; the rest are see-through cards
    // Phones are touch: nothing is lit there, a tap just opens it (Easier to use e6, Ben 2026-12-26)
    val white = focused && enabled && isTv
    val nameColor =
        when {
            !enabled -> Glowfin.Dim
            white -> OnWhiteText
            else -> titleColor
        }
    Surface(
        onClick = onClick,
        onLongClick = onLongClick,
        enabled = enabled,
        shape = ClickableSurfaceDefaults.shape(CardShape),
        // Jellyfin feel K1 (Ben 2026-12-15): the white fill fades on and off instead of snapping
        colors =
            fadingSurfaceColors(
                amount = lightAmount(white),
                container = if (plainList || calm) Color.Transparent else Color.White.copy(alpha = .05f),
                content = nameColor,
                litContainer = LitFill,
                litContent = nameColor,
                disabledContainer = if (plainList || calm) Color.Transparent else Color.White.copy(alpha = .03f),
                disabledContent = Glowfin.Dim,
            ),
        border =
            ClickableSurfaceDefaults.border(
                focusedBorder =
                    if (isTv) {
                        androidx.tv.material3.Border(
                            androidx.compose.foundation.BorderStroke(3.dp, GlowfinRing),
                            shape = CardShape,
                        )
                    } else {
                        androidx.tv.material3.Border.None
                    },
            ),
        scale = ClickableSurfaceDefaults.scale(focusedScale = 1f),
        interactionSource = interactionSource,
        modifier = modifier.fillMaxWidth().padding(vertical = 3.dp).plainListLine(),
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier =
                Modifier
                    .fillMaxWidth()
                    .padding(start = 14.dp, end = 14.dp, top = 10.dp, bottom = 10.dp),
        ) {
            Column(Modifier.weight(1f)) {
                Text(
                    text = title,
                    color = nameColor,
                    fontSize = BenflixType.body,
                    fontWeight = if (calm) FontWeight.Medium else FontWeight.SemiBold,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
                if (explain != null && (focused || !isTv)) {
                    Text(
                        text = explain,
                        color = if (white) OnWhiteDim else Glowfin.Dim,
                        fontSize = BenflixType.small,
                        maxLines = 3,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.padding(top = 2.dp),
                    )
                }
                // Phones: the choice goes under the name, so a long one never squeezes the words into a thin column
                if (!isTv && value != null && !(plainList && checked != null)) {
                    Text(
                        text = value,
                        color = if (enabled && valueColor == ValueColor) Glowfin.Aqua else valueColor,
                        fontSize = BenflixType.small,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.padding(top = 2.dp),
                    )
                }
            }
            if (plainList && checked != null) {
                TickBox(checked, lit = white, modifier = Modifier.padding(start = 16.dp))
            } else if (value != null && isTv) {
                Text(
                    text = value,
                    color = if (white && (valueColor == Glowfin.Aqua || valueColor == ValueColor)) OnWhiteValue else valueColor,
                    fontSize = BenflixType.body,
                    fontWeight = if (calm) FontWeight.Normal else FontWeight.SemiBold,
                    textAlign = TextAlign.End,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.padding(start = 16.dp).widthIn(max = 240.dp),
                )
            }
        }
    }
}

/** A plain list's On / Off: a small square that fills with a tick when the setting is on (Classic) */
@Composable
private fun TickBox(
    checked: Boolean,
    lit: Boolean,
    modifier: Modifier = Modifier,
) {
    val shape = BenflixShapes.Small
    val edge = if (lit) BenflixColors.OnFocusFill else Glowfin.Dim
    Box(
        contentAlignment = Alignment.Center,
        modifier =
            modifier
                .size(20.dp)
                .then(
                    if (checked) {
                        Modifier.background(if (lit) BenflixColors.OnFocusFill else GlowfinTheme.look.accent, shape)
                    } else {
                        Modifier.border(2.dp, edge, shape)
                    },
                ),
    ) {
        if (checked) {
            Text(
                text = stringResource(R.string.fa_check),
                fontFamily = FontAwesome,
                fontSize = 11.sp,
                color = if (lit) BenflixColors.FocusFill else GlowfinTheme.look.onAccent,
            )
        }
    }
}

/**
 * The small list that opens on the right when you change a setting (like the player's Settings list).
 * Picking one saves it straight away and closes the list; Back closes it without changing anything.
 */
@Composable
fun GlowfinChoiceSheet(
    title: String,
    options: List<String>,
    selectedIndex: Int,
    onPick: (Int) -> Unit,
    onDismiss: () -> Unit,
    subtitles: List<String?>? = null,
    footer: String = "Saves straight away.",
) {
    val isTv = rememberIsTv()
    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false),
    ) {
        // Calm K3: the page behind dims while the list is open
        Box(
            Modifier.fillMaxSize().then(if (calmKit) Modifier.background(Color.Black.copy(alpha = .55f)) else Modifier),
            contentAlignment = Alignment.CenterEnd,
        ) {
            val shape = BenflixShapes.Panel
            Column(
                modifier =
                    Modifier
                        .padding(if (isTv) 28.dp else 12.dp)
                        .fillMaxHeight()
                        .then(if (isTv) Modifier.width(380.dp) else Modifier.fillMaxWidth(.9f))
                        .frostedSheet(shape, Glowfin.Deep.copy(alpha = .97f))
                        .then(if (GlowfinTheme.glass) Modifier else Modifier.border(1.dp, Glowfin.Line, shape))
                        .padding(16.dp),
            ) {
                Text(
                    text = title,
                    color = Glowfin.Text,
                    fontFamily = GlowfinDisplayFont,
                    fontWeight = FontWeight.SemiBold,
                    fontSize = BenflixType.rowName,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.padding(start = 6.dp, top = 4.dp, bottom = 12.dp),
                )
                val start = selectedIndex.coerceIn(0, (options.size - 1).coerceAtLeast(0))
                val listState = rememberLazyListState(initialFirstVisibleItemIndex = start)
                val first = remember { FocusRequester() }
                LaunchedEffect(Unit) { first.tryRequestFocus() }
                LazyColumn(
                    state = listState,
                    verticalArrangement = Arrangement.spacedBy(2.dp),
                    modifier = Modifier.weight(1f).fillMaxWidth(),
                ) {
                    itemsIndexed(options) { index, option ->
                        ChoiceRow(
                            label = option,
                            subtitle = subtitles?.getOrNull(index),
                            picked = index == selectedIndex,
                            onClick = { onPick(index) },
                            modifier = if (index == start) Modifier.focusRequester(first) else Modifier,
                        )
                    }
                }
                Spacer(Modifier.size(8.dp))
                Text(
                    text = footer,
                    color = Glowfin.Dim,
                    fontSize = BenflixType.small,
                    modifier = Modifier.padding(start = 6.dp),
                )
            }
        }
    }
}

@Composable
private fun ChoiceRow(
    label: String,
    subtitle: String?,
    picked: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    var focused by remember { mutableStateOf(false) }
    val words = if (focused) OnWhiteText else Glowfin.Text
    Surface(
        onClick = onClick,
        shape = ClickableSurfaceDefaults.shape(CardShape),
        // Jellyfin feel K1 (Ben 2026-12-15): the white fill fades on and off instead of snapping
        colors =
            fadingSurfaceColors(
                amount = lightAmount(focused),
                container = if (picked) GlowfinGlass else Color.Transparent,
                content = words,
                litContainer = LitFill,
                litContent = words,
            ),
        border =
            ClickableSurfaceDefaults.border(
                focusedBorder =
                    androidx.tv.material3.Border(
                        androidx.compose.foundation.BorderStroke(3.dp, GlowfinRing),
                        shape = CardShape,
                    ),
            ),
        scale = ClickableSurfaceDefaults.scale(focusedScale = 1f),
        modifier =
            modifier
                .fillMaxWidth()
                .padding(vertical = 2.dp)
                .onFocusChanged { focused = it.isFocused },
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier =
                Modifier
                    .fillMaxWidth()
                    .aquaBar(picked && !focused && !calmKit)
                    .padding(start = 14.dp, end = 12.dp, top = 10.dp, bottom = 10.dp),
        ) {
            Column(Modifier.weight(1f)) {
                Text(
                    text = label,
                    color = words,
                    fontSize = BenflixType.body,
                    fontWeight = if (picked || focused) FontWeight.SemiBold else FontWeight.Normal,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
                subtitle?.takeIf { it.isNotBlank() }?.let {
                    Text(
                        text = it,
                        color = if (focused) OnWhiteDim else Glowfin.Dim,
                        fontSize = BenflixType.small,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
            if (calmKit) {
                // Calm K3: a round check on the left of the words' line end: filled white when picked
                RoundCheck(picked, focused, Modifier.padding(start = 8.dp))
            } else if (picked) {
                Icon(
                    imageVector = BenflixIcon.CHECK.vector,
                    contentDescription = "Picked",
                    tint = if (focused) OnWhiteValue else Glowfin.Aqua,
                    modifier = Modifier.padding(start = 8.dp).size(18.dp),
                )
            }
        }
    }
}

/** Calm K3: a round check, filled when picked (dark on the white row the remote is on) */
@Composable
private fun RoundCheck(
    picked: Boolean,
    lit: Boolean,
    modifier: Modifier = Modifier,
) {
    val ink = if (lit) OnWhiteText else Color.White
    Box(
        contentAlignment = Alignment.Center,
        modifier =
            modifier
                .size(20.dp)
                .then(
                    if (picked) {
                        Modifier.background(ink, androidx.compose.foundation.shape.CircleShape)
                    } else {
                        Modifier.border(1.5.dp, if (lit) OnWhiteDim else Glowfin.Dim, androidx.compose.foundation.shape.CircleShape)
                    },
                ),
    ) {
        if (picked) {
            Icon(
                imageVector = BenflixIcon.CHECK.vector,
                contentDescription = "Picked",
                tint = if (lit) Color.White else Glowfin.Ink,
                modifier = Modifier.size(13.dp),
            )
        }
    }
}

/** A word button in the Glowfin look: the main one white with dark words, the rest dark; the one you're on gets the aqua ring */
@Composable
fun GlowfinTextButton(
    label: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    primary: Boolean = false,
) {
    val shape = BenflixShapes.Card
    val container = if (primary) Glowfin.Text else Glowfin.Raise
    val content = if (primary) Glowfin.Ink else Glowfin.Text
    Surface(
        onClick = onClick,
        shape = ClickableSurfaceDefaults.shape(shape),
        colors =
            ClickableSurfaceDefaults.colors(
                containerColor = container,
                contentColor = content,
                focusedContainerColor = if (primary || calmKit) Glowfin.Text else Glowfin.FocusRow,
                focusedContentColor = if (calmKit) Glowfin.Ink else content,
                pressedContainerColor = container,
                pressedContentColor = content,
            ),
        border =
            ClickableSurfaceDefaults.border(
                focusedBorder =
                    androidx.tv.material3.Border(
                        androidx.compose.foundation.BorderStroke(2.5.dp, if (calmKit) Color.Transparent else Glowfin.Aqua),
                        shape = shape,
                    ),
            ),
        scale = ClickableSurfaceDefaults.scale(focusedScale = 1f),
        modifier = modifier,
    ) {
        Text(
            text = label,
            color = androidx.tv.material3.LocalContentColor.current,
            fontSize = BenflixType.body,
            fontWeight = FontWeight.Medium,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.padding(horizontal = 18.dp, vertical = 10.dp),
        )
    }
}
