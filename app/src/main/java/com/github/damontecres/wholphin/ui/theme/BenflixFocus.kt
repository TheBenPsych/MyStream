package com.github.damontecres.wholphin.ui.theme

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.drawOutline
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.tv.material3.Border
import androidx.tv.material3.CardDefaults
import androidx.tv.material3.ClickableSurfaceDefaults

/**
 * Benflix's one "you are here" look for the remote (Nov 2026, Ben: "the highlight is barely visible so you
 * don't know where you are"): a bold 3dp ring in the focus colour (white, or sunny yellow on Kids).
 * Buttons and chips also fill white when the remote is on them; pictures and cards get the ring.
 */
val FocusRingWidth = 3.dp

/**
 * Jellyfin feel J3 (Ben 2026-12-15): the small lift the theme gives the one lit cover, for covers that are a TV
 * Surface with [benflixFocusBorder] or the door's border (the frame grows with it). None in Lite mode. Phones and
 * tablets have no highlight, so nothing ever lifts there.
 */
@Composable
fun coverScale(): androidx.tv.material3.ClickableSurfaceScale {
    val context = androidx.compose.ui.platform.LocalContext.current
    val lite =
        androidx.compose.runtime.remember {
            com.github.damontecres.wholphin.services.LiteMode
                .isOn(context)
        }
    // Jellyfin feel M3: a frameless cover is lifted by [coverLift] while it draws, so the Surface itself stays put
    val still = lite || !GlowfinTheme.pieces.coverFrame
    return ClickableSurfaceDefaults.scale(focusedScale = if (still) 1f else GlowfinTheme.pieces.coverLiftBy)
}

/**
 * Jellyfin feel M3 (Ben 2026-12-16): true when a lit picture cover shows no white frame, only its lift and shadow,
 * like Jellyfin's own TV app. Never in Lite mode (nothing lifts there, so the frame stays) and never on Kids.
 */
@Composable
fun bareCovers(): Boolean {
    val context = androidx.compose.ui.platform.LocalContext.current
    val lite =
        androidx.compose.runtime.remember {
            com.github.damontecres.wholphin.services.LiteMode
                .isOn(context)
        }
    return !lite && !GlowfinTheme.pieces.coverFrame
}

/** The same for a picture cover that is a TV Card: [framed] is the frame it has on every other look */
@Composable
fun coverCardBorder(framed: androidx.tv.material3.CardBorder): androidx.tv.material3.CardBorder =
    if (bareCovers()) {
        CardDefaults.border(border = Border.None, focusedBorder = Border.None, pressedBorder = Border.None)
    } else {
        framed
    }

/** The frame for a picture cover that is a TV Surface: none while [bareCovers], else the white ring. Goes with [coverLift]. */
@Composable
fun coverBorder(shape: Shape) =
    if (bareCovers()) {
        ClickableSurfaceDefaults.border()
    } else {
        ClickableSurfaceDefaults.border(
            focusedBorder = Border(border = BorderStroke(FocusRingWidth, BenflixColors.Outline), inset = calmRingInset(), shape = shape),
        )
    }

// New look (Ben 2026-11-22): lit posters and cards get a white outline; lit buttons are white with the aqua ring
private fun ring(shape: Shape) = Border(border = BorderStroke(FocusRingWidth, BenflixColors.Outline), inset = 0.dp, shape = shape)

/**
 * Calm C2 (Ben 2026-12-03, the same ring as Who's watching): on the calm look the white ring sits just outside the
 * poster, with a thin black gap between, so it never melts into a pale poster. [calmShadow] paints the black gap.
 */
val CalmRingGap = 2.5.dp

/** How far in a lit card's white ring sits: just outside past the black gap on the calm look, else on the edge */
fun calmRingInset(): Dp = if (GlowfinTheme.calm && !KidsLook.on) -CalmRingGap else 0.dp

/**
 * Jellyfin feel K1 (Ben 2026-12-15): how lit a button, tab or list line is, from 0 (resting) to 1 (the remote is on
 * it). The highlight fades on and off over [BenflixMotion.LIGHT_MS] instead of snapping. Lite mode and a held
 * arrow skip the fade, so fast moves stay instant. Menus must stay smooth on the TCL: if this ever costs frames
 * there, return the plain 0 or 1 here and every fade is gone.
 */
@Composable
fun lightAmount(focused: Boolean): Float {
    val context = androidx.compose.ui.platform.LocalContext.current
    val lite =
        remember {
            com.github.damontecres.wholphin.services.LiteMode
                .isOn(context)
        }
    val quick =
        lite ||
            com.github.damontecres.wholphin.ui.util.FastScroll.held.value
    val amount by animateFloatAsState(
        targetValue = if (focused) 1f else 0f,
        animationSpec = if (quick) snap() else tween(BenflixMotion.LIGHT_MS, easing = LinearEasing),
        label = "light",
    )
    return amount
}

/** K1: one colour part way from resting to lit (a see-through resting colour fades the lit one in cleanly) */
fun fadeTo(
    rest: Color,
    lit: Color,
    amount: Float,
): Color =
    when {
        amount <= 0f -> rest
        amount >= 1f -> lit
        rest.alpha == 0f -> lit.copy(alpha = lit.alpha * amount)
        else -> lerp(rest, lit, amount)
    }

/**
 * K1: a TV Surface's colours part way between resting and lit. Pass [amount] from [lightAmount]. The Surface is
 * given the same colour for both states, so the library has nothing to switch at once.
 */
@Composable
fun fadingSurfaceColors(
    amount: Float,
    container: Color,
    content: Color,
    litContainer: Color,
    litContent: Color,
    disabledContainer: Color = container,
    disabledContent: Color = content,
): androidx.tv.material3.ClickableSurfaceColors {
    val fill = fadeTo(container, litContainer, amount)
    val words = fadeTo(content, litContent, amount)
    return ClickableSurfaceDefaults.colors(
        containerColor = fill,
        contentColor = words,
        focusedContainerColor = fill,
        focusedContentColor = words,
        pressedContainerColor = litContainer,
        pressedContentColor = litContent,
        disabledContainerColor = disabledContainer,
        disabledContentColor = disabledContent,
    )
}

/** The ring for a clickable Surface (posters, cards, rows) */
@Composable
fun benflixFocusBorder(shape: Shape) = ClickableSurfaceDefaults.border(focusedBorder = ring(shape))

/** The ring for a tv Card */
@Composable
fun benflixCardFocusBorder(shape: Shape) = CardDefaults.border(focusedBorder = ring(shape))

/**
 * A ring drawn a little outside, with a dark band between, for things that are already white before the remote
 * is on them (picked chips, white buttons) or pictures shown over a bright background (the "all caught up"
 * screen over a paused show). The dark band keeps the white ring readable whatever is behind it.
 */
fun Modifier.benflixOuterFocusRing(
    shape: Shape,
    gap: Dp = 3.dp,
    width: Dp = FocusRingWidth,
): Modifier =
    composed {
        var focused by remember { mutableStateOf(false) }
        val color = BenflixColors.Outline
        this
            .onFocusChanged { focused = it.hasFocus }
            .drawWithContent {
                drawContent()
                if (focused) {
                    val g = gap.toPx()
                    val w = width.toPx()

                    fun ring(
                        out: Float,
                        stroke: Float,
                        c: Color,
                    ) {
                        val outline =
                            shape.createOutline(Size(size.width + out * 2, size.height + out * 2), layoutDirection, this)
                        translate(-out, -out) { drawOutline(outline, c, style = Stroke(width = stroke)) }
                    }
                    ring(g / 2f, g + 1f, FocusHalo)
                    ring(g + w / 2f, w, color)
                }
            }
    }

/** Room kept clear under a poster for [focusStripes] */
val FocusStripesRoom = 14.dp

/**
 * Three short stripes under the thing the remote is on (Ben 2026-11-20): the water under the fin in the first
 * Glowfin logo. They are drawn just below the thing, in room the row keeps clear ([FocusStripesRoom]), so nothing
 * moves and nothing is covered. Plain lines, no blur, so they cost a slow TV next to nothing.
 */
fun Modifier.focusStripes(on: Boolean): Modifier = if (!on) this else focusStripes { true }

/**
 * Speed check (Ben 2026-11-28): the same stripes, but whether they show is only looked at while drawing. A poster
 * gaining or losing the remote is then just painted again, instead of being rebuilt.
 */
fun Modifier.focusStripes(on: () -> Boolean): Modifier =
    drawWithContent {
        drawContent()
        // Calm look (Ben 2026-12-02): just the white outline and a plain shadow, no stripes
        if (!on() || GlowfinTheme.calm) return@drawWithContent
        val brush = if (KidsLook.on) SolidColor(BenflixColors.Focus) else Glowfin.GlowAcross
        var y = size.height + 3.5.dp.toPx()
        STRIPES.forEach { (wide, tall, alpha) ->
            val w = size.width * wide
            val h = tall.dp.toPx()
            drawRoundRect(
                brush = brush,
                topLeft = Offset((size.width - w) / 2f, y),
                size = Size(w, h),
                cornerRadius = CornerRadius(h / 2f),
                alpha = alpha,
            )
            y += h + 2.dp.toPx()
        }
    }

/** Each stripe: its share of the width, how thick it is (dp) and how see-through */
private val STRIPES = listOf(Triple(0.86f, 2.5f, 1f), Triple(0.62f, 2f, 0.6f), Triple(0.38f, 1.5f, 0.3f))

/** The dark band between a thing and its outer focus ring */
private val FocusHalo = Color(0xE6000000)

/** The shape of a tv Card's corners, for [benflixCardFocusBorder] */
val CardRing = RoundedCornerShape(8.dp)
