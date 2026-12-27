package com.github.damontecres.wholphin.ui.door

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.focusGroup
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.focusRestorer
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.tv.material3.Border
import androidx.tv.material3.ClickableSurfaceDefaults
import androidx.tv.material3.Text
import com.github.damontecres.wholphin.ui.nav.tabLineDown
import com.github.damontecres.wholphin.ui.theme.BenflixColors
import com.github.damontecres.wholphin.ui.theme.BenflixShapes
import com.github.damontecres.wholphin.ui.theme.BenflixSpace
import com.github.damontecres.wholphin.ui.theme.BenflixType
import com.github.damontecres.wholphin.ui.theme.GlassPieces
import com.github.damontecres.wholphin.ui.theme.Glowfin
import com.github.damontecres.wholphin.ui.theme.GlowfinDisplayFont
import com.github.damontecres.wholphin.ui.theme.GlowfinTheme
import com.github.damontecres.wholphin.ui.theme.KidsLook
import com.github.damontecres.wholphin.ui.theme.TabStyle
import com.github.damontecres.wholphin.ui.theme.fadingSurfaceColors
import com.github.damontecres.wholphin.ui.theme.lightAmount
import com.github.damontecres.wholphin.ui.util.Surface
import com.github.damontecres.wholphin.ui.util.itemsIndexed

/**
 * Calm M1 (Ben 2026-12-02): on the calm look these are plain words (see [UnderlineTab]).
 * Glowfin (ui-7, Wholphin-like): a page's places as tabs along its top (For you, All movies,
 * Collections, Genres, My List). Glowfin new look (Ben 2026-11-22): see-through pills over the art, the tab
 * you're on solid white; the one the remote is on turns white with the aqua ring (nothing grows). OK (or a tap) opens it; moving along the tabs only moves, so nothing loads as you pass.
 * Phones (Z1): shorter names (For you, All, Genres, My List) that scroll sideways when they don't fit.
 */
@Composable
fun DoorTabs(
    /** The key of the tab that is open */
    open: String,
    sections: List<DoorSection>,
    wide: Boolean,
    onPick: (String) -> Unit,
    modifier: Modifier = Modifier,
    /** Where Down goes: the page under the tabs (the tab bar rule, see [tabLineDown]) */
    down: FocusRequester? = null,
    /** DT2: room kept free on the right for the clock, so tabs never run under it (they slide instead) */
    endRoom: Dp = 0.dp,
    /** One more thing after the last word (Music: the song that plays) */
    last: (@Composable () -> Unit)? = null,
    /** The open place is [last]: coming up into the words lands on it */
    lastFocus: FocusRequester? = null,
) {
    val picked = remember(sections) { sections.associate { it.key to FocusRequester() } }
    val on = lastFocus ?: (sections.firstOrNull { it.key == open } ?: sections.firstOrNull())?.let { picked[it.key] }
    LazyRow(
        // DT2: calm tabs sit a little closer together, so more of them fit before the clock
        horizontalArrangement =
            Arrangement.spacedBy(
                if (GlowfinTheme.calm) {
                    2.dp
                } else if (wide) {
                    8.dp
                } else {
                    6.dp
                },
            ),
        // Finish F3: the calm tabs are plain words, so the first word starts on the page's left line (its
        // highlight hangs to the left of it). Pill tabs keep the pill itself on the line.
        contentPadding =
            PaddingValues(
                start =
                    when {
                        wide && GlowfinTheme.calm -> (BenflixSpace.tvEdge - TAB_PAD).coerceAtLeast(0.dp)
                        wide -> BenflixSpace.tvEdge
                        else -> BenflixSpace.phoneEdge
                    },
                end = if (wide) BenflixSpace.tvEdge else BenflixSpace.phoneEdge,
            ),
        verticalAlignment = Alignment.CenterVertically,
        modifier =
            modifier
                .fillMaxWidth()
                .padding(end = endRoom)
                .tabLineDown(down)
                .then(on?.let { Modifier.focusRestorer(it) } ?: Modifier),
    ) {
        itemsIndexed(sections, key = { _, it -> it.key }) { _, section ->
            DoorTab(
                label = if (wide) section.label else shortTabName(section.label),
                selected = section.key == open,
                wide = wide,
                onClick = { onPick(section.key) },
                modifier = picked[section.key]?.let { Modifier.focusRequester(it) } ?: Modifier,
            )
        }
        if (last != null) item(key = "last-word") { last() }
    }
}

/**
 * New UI 4 (Ben 2026-12-21): the filters inside the All tab (All movies, Collections, Genres, Famous lists), one line
 * of small gray buttons under the tabs, the same on every page. The one you're on is lighter with a thin ring.
 */
@Composable
internal fun DoorFilters(
    state: DoorFrameState,
    filters: List<DoorSection>,
    wide: Boolean,
    modifier: Modifier = Modifier,
    /** Buttons after the filters: at the right end of a wide line, right after the last filter on a phone */
    end: (@Composable RowScope.() -> Unit)? = null,
) {
    val picked = remember(filters) { filters.associate { it.key to FocusRequester() } }
    val on = picked[state.section] ?: picked.getValue(filters.first().key)
    val side = if (wide) BenflixSpace.tvEdge else BenflixSpace.phoneEdge
    // The line itself, with the tab bar rule: Down goes into the page
    val rule =
        modifier
            .fillMaxWidth()
            .height(FILTER_LINE)
            .focusRequester(state.filterLine)
            .tabLineDown(state.content)
            .focusRestorer(on)
    if (wide && end != null) {
        Row(verticalAlignment = Alignment.CenterVertically, modifier = rule.focusGroup()) {
            FilterButtons(state, filters, picked, side, Modifier.weight(1f))
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.padding(end = BenflixSpace.tvOuterEdge),
                content = end,
            )
        }
    } else {
        FilterButtons(state, filters, picked, side, rule, end)
    }
}

@Composable
private fun FilterButtons(
    state: DoorFrameState,
    filters: List<DoorSection>,
    picked: Map<String, FocusRequester>,
    side: Dp,
    modifier: Modifier,
    end: (@Composable RowScope.() -> Unit)? = null,
) {
    LazyRow(
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        contentPadding = PaddingValues(horizontal = side),
        verticalAlignment = Alignment.CenterVertically,
        modifier = modifier,
    ) {
        itemsIndexed(filters, key = { _, it -> it.key }) { _, section ->
            DoorFilterButton(
                label = section.label,
                selected = section.key == state.section,
                onClick = { if (section.key != state.section) state.pick(section.key) },
                modifier = Modifier.focusRequester(picked.getValue(section.key)),
            )
        }
        if (end != null) {
            item(key = "end") {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), content = end)
            }
        }
    }
}

/** One small gray button on the line of filters */
@Composable
internal fun DoorFilterButton(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val shape = BenflixShapes.Pill
    Surface(
        onClick = onClick,
        shape = ClickableSurfaceDefaults.shape(shape),
        colors =
            ClickableSurfaceDefaults.colors(
                containerColor = if (selected) BenflixColors.Raised else BenflixColors.Panel,
                contentColor = if (selected) BenflixColors.Text else BenflixColors.Soft,
                focusedContainerColor = BenflixColors.FocusFill,
                focusedContentColor = BenflixColors.OnFocusFill,
                pressedContainerColor = BenflixColors.FocusFill,
                pressedContentColor = BenflixColors.OnFocusFill,
            ),
        border =
            ClickableSurfaceDefaults.border(
                border =
                    if (selected) {
                        Border(BorderStroke(1.dp, BenflixColors.Muted), shape = shape)
                    } else {
                        Border.None
                    },
                focusedBorder = Border.None,
            ),
        scale = ClickableSurfaceDefaults.scale(focusedScale = 1f),
        modifier = modifier,
    ) {
        Text(
            text = label,
            fontSize = BenflixType.small,
            fontWeight = FontWeight.Medium,
            maxLines = 1,
            modifier = Modifier.padding(horizontal = TAB_PAD, vertical = 6.dp),
        )
    }
}

/** How tall the line of filters is */
internal val FILTER_LINE = 44.dp

@Composable
internal fun DoorTab(
    label: String,
    selected: Boolean,
    wide: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    if (GlowfinTheme.pieces.tabs == TabStyle.Underline) {
        UnderlineTab(label, selected, wide, onClick, modifier)
        return
    }
    val shape = BenflixShapes.Pill
    // Glass (Ben 2026-12-07): clear glass pills with a light rim; the open tab is a brighter glass lens with white words
    val glass = GlowfinTheme.pieces.tabs == TabStyle.Glass
    Surface(
        onClick = onClick,
        shape = ClickableSurfaceDefaults.shape(shape),
        colors =
            ClickableSurfaceDefaults.colors(
                // Glowfin new look: see-through pills over the art, the open one solid white
                containerColor =
                    when {
                        glass -> if (selected) GlassPieces.Lens else GlassPieces.Fill
                        selected -> Color.White.copy(alpha = .92f)
                        else -> Glowfin.Ink.copy(alpha = .35f)
                    },
                contentColor =
                    when {
                        glass -> if (selected) Color.White else Glowfin.Text.copy(alpha = .8f)
                        selected -> Glowfin.Ink
                        else -> Glowfin.Text.copy(alpha = .88f)
                    },
                focusedContainerColor = Color.White,
                focusedContentColor = Glowfin.Ink,
                pressedContainerColor = Color.White,
                pressedContentColor = Glowfin.Ink,
            ),
        border =
            ClickableSurfaceDefaults.border(
                border =
                    Border(
                        BorderStroke(
                            1.dp,
                            when {
                                // Glass upgrade (G2): the rim is bright along the top, like light catching thick glass
                                glass -> if (selected) GlassPieces.LensRimBrush else GlassPieces.RimBrush

                                else -> SolidColor(Color.White.copy(alpha = if (selected) 0f else .14f))
                            },
                        ),
                        shape = shape,
                    ),
                focusedBorder = Border(BorderStroke(2.5.dp, BenflixColors.Focus), shape = shape),
            ),
        scale = ClickableSurfaceDefaults.scale(focusedScale = 1f),
        modifier = modifier,
    ) {
        Text(
            text = label,
            fontFamily = GlowfinDisplayFont,
            fontSize = if (wide) BenflixType.body else BenflixType.small,
            fontWeight = FontWeight.Medium,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.padding(horizontal = TAB_PAD, vertical = if (wide) 6.dp else 5.dp),
        )
    }
}

/**
 * A theme's plain-word tab (Classic): no pill, a line in the theme's colour under the open one, and the one
 * the remote is on fills with the theme's lit colour. The same size as the pill, so the page doesn't move.
 */
@Composable
private fun UnderlineTab(
    label: String,
    selected: Boolean,
    wide: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    // Calm M1 (Ben 2026-12-02): plain grey words, the tab you're on white with a short white line under it,
    // and the one the remote is on a white pill with black words (the same as buttons everywhere)
    val calm = GlowfinTheme.calm
    val shape = if (calm) BenflixShapes.Pill else BenflixShapes.Small
    val line = if (calm) Color.White else GlowfinTheme.look.accent
    // Jellyfin feel K1 (Ben 2026-12-15): the white pill fades on and off instead of snapping
    var lit by remember { mutableStateOf(false) }
    Surface(
        onClick = onClick,
        shape = ClickableSurfaceDefaults.shape(shape),
        colors =
            fadingSurfaceColors(
                amount = lightAmount(lit),
                container = Color.Transparent,
                content =
                    if (selected && calm && !KidsLook.on) {
                        // Light Trails (Ben 2026-12-23): the word you're on is aqua, like the place you're on in the menu
                        Glowfin.Aqua
                    } else if (selected) {
                        Glowfin.Text
                    } else if (calm) {
                        BenflixColors.Soft
                    } else {
                        Glowfin.Dim
                    },
                litContainer = BenflixColors.FocusFill,
                litContent = BenflixColors.OnFocusFill,
            ),
        scale = ClickableSurfaceDefaults.scale(focusedScale = 1f),
        modifier =
            modifier.onFocusChanged { lit = it.isFocused }.drawBehind {
                if (selected && calm && KidsLook.on) {
                    // A short line under the word only
                    val thick = 2.5.dp.toPx()
                    val pad = TAB_PAD.toPx()
                    drawRoundRect(
                        line,
                        topLeft = Offset(pad, size.height - thick),
                        size = Size((size.width - pad * 2).coerceAtLeast(thick), thick),
                        cornerRadius =
                            androidx.compose.ui.geometry
                                .CornerRadius(thick / 2f),
                    )
                } else if (selected && !calm) {
                    val thick = 3.dp.toPx()
                    drawRect(line, topLeft = Offset(0f, size.height - thick), size = Size(size.width, thick))
                }
            },
    ) {
        Text(
            text = label,
            fontFamily = GlowfinDisplayFont,
            fontSize = if (wide) BenflixType.body else BenflixType.small,
            fontWeight =
                if (selected) {
                    (if (calm) FontWeight.SemiBold else FontWeight.Bold)
                } else if (calm) {
                    FontWeight.Normal
                } else {
                    FontWeight.Medium
                },
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.padding(horizontal = TAB_PAD, vertical = if (wide) 6.dp else 5.dp),
        )
    }
}

/** Phones (Z1): "All movies" and "All shows" become "All", "Genres and tags" becomes "Genres" */
fun shortTabName(label: String): String =
    when {
        label.startsWith("All ") -> "All"
        label.startsWith("Genres") -> "Genres"
        else -> label
    }

/** How tall the tab line is, so the page below starts under it */
fun doorTabsHeight(wide: Boolean): Dp = if (wide) 52.dp else 46.dp

internal val TAB_PAD = 14.dp
