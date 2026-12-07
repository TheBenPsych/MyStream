package com.github.damontecres.wholphin.ui.theme

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Outline
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.drawOutline
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.github.damontecres.wholphin.services.LiteMode

/**
 * Glowfin's base look (Ben's "Still Water" pick, Nov 2026): one deep night-blue background, the logo's
 * violet > blue > aqua glow, and glow only on the thing the remote is on. Every screen picks from these.
 */
object Glowfin {
    /** The background everything sits on */
    val Ink: Color get() = GlowfinTheme.look.ink

    /** Menus, panels and the open side menu */
    val Deep: Color get() = GlowfinTheme.look.deep

    /** Raised things: chips, cards without a picture, sheets */
    val Raise: Color get() = GlowfinTheme.look.raise

    /** Thin lines and panel edges */
    val Line: Color get() = GlowfinTheme.look.line

    /** The row the remote is on in a list */
    val FocusRow: Color get() = GlowfinTheme.look.focusRow

    /** Main words */
    val Text: Color get() = GlowfinTheme.look.text

    /** Quiet words */
    val Dim: Color get() = GlowfinTheme.look.dim

    /** The glow's three colours (the logo's, on the Blue-purple theme) */
    val Violet: Color get() = GlowfinTheme.look.glowA
    val Blue: Color get() = GlowfinTheme.look.glowB
    val Aqua: Color get() = GlowfinTheme.look.glowC

    /** A single colour for places that can't take the glow (filled buttons): the glow's violet-blue middle */
    val FillMid: Color get() = GlowfinTheme.look.fillMid

    /** The glow itself, corner to corner, for buttons, the menu pill and the picked menu circle */
    val Glow: Brush
        get() = Brush.linearGradient(0f to Violet, 0.6f to Blue, 1f to Aqua)

    /** The glow left to right (the open menu's pill, progress lines) */
    val GlowAcross: Brush
        get() = Brush.horizontalGradient(0f to Violet, 0.6f to Blue, 1f to Aqua)
}

/**
 * Glowfin new look "One focus look everywhere" (Ben 2026-11-22): a lit card gets a white outline with a soft
 * aqua ring just outside it (the Kids colour on Kids), and nothing grows. Drawn as a few plain outlines made
 * once per size, so it costs almost nothing on older TVs (no blur, nothing that keeps running). Put it on the
 * card's modifier, before its size. [spread] is how far the soft ring may reach (it never goes past 6dp).
 */
fun Modifier.glowFocus(
    shape: Shape = BenflixShapes.Card,
    spread: Dp = 12.dp,
): Modifier =
    composed {
        var focused by remember { mutableStateOf(false) }
        val context = LocalContext.current
        // A theme may grow the one lit card a little (Classic). One cheap resize, and never in lite mode.
        val grow = if (remember { LiteMode.isOn(context) }) 1f else GlowfinTheme.pieces.grow
        this
            .onFocusChanged { focused = it.hasFocus }
            .then(
                if (grow != 1f) {
                    Modifier.graphicsLayer {
                        val scale = if (focused) grow else 1f
                        scaleX = scale
                        scaleY = scale
                    }
                } else {
                    Modifier
                },
            ).drawWithCache {
                val ringPx = FocusRingWidth.toPx()
                val haloPx = minOf(spread.toPx(), HALO_MAX.toPx())
                val steps = GLOW_STEPS
                val stroke = haloPx / steps + 1f
                // Calm C2: the ring sits past the black gap
                val gapPx = if (GlowfinTheme.calm && !KidsLook.on) CalmRingGap.toPx() * 2f else 0f
                val ring = shape.createOutline(Size(size.width + ringPx + gapPx, size.height + ringPx + gapPx), layoutDirection, this)
                val framePx = FRAME_WIDTH.toPx()
                val frame = shape.createOutline(Size(size.width - framePx, size.height - framePx), layoutDirection, this)
                // Glass (Ben 2026-12-07): the shine across the lit card's top corner, painted inside its own shape
                val inside = shape.createOutline(size, layoutDirection, this)
                val shine =
                    Brush.linearGradient(
                        0f to GlassPieces.Shine,
                        GlassPieces.SHINE_END to Color.Transparent,
                        start = Offset.Zero,
                        end = Offset(size.width, size.height),
                    )
                val outlines: List<Pair<Float, Outline>> =
                    (1..steps).map { i ->
                        val out = ringPx + haloPx * i / steps
                        out to shape.createOutline(Size(size.width + out * 2, size.height + out * 2), layoutDirection, this)
                    }
                onDrawWithContent {
                    val kids = KidsLook.on
                    val look = GlowfinTheme.look
                    if (focused && !kids && look.calm) calmShadow(this, shape, layoutDirection)
                    drawContent()
                    val frameColor = if (kids) null else look.frame
                    if (!focused && frameColor != null) {
                        // A theme's resting frame (Slate), drawn just inside the card's edge
                        translate(framePx / 2f, framePx / 2f) {
                            drawOutline(frame, frameColor, style = Stroke(width = framePx))
                        }
                    }
                    if (focused && !kids && look.glass) drawOutline(inside, shine)
                    if (focused) {
                        // Calm C1: calm Kids gets just the white ring, no glow
                        if ((kids && !KidsLook.calmKids) || look.halo) {
                            val halo = BenflixColors.Focus
                            outlines.forEachIndexed { index, (out, outline) ->
                                val a = GLOW_ALPHA * (1f - index.toFloat() / steps)
                                translate(-out, -out) {
                                    drawOutline(outline, halo.copy(alpha = a), style = Stroke(width = stroke))
                                }
                            }
                        }
                        val edge = if (kids) null else look.edge
                        if (edge != null) {
                            // A theme's hard edge (Neon): two plain bars just outside the ring, right and bottom
                            val far = EDGE_WIDTH.toPx()
                            drawRect(edge, topLeft = Offset(size.width + ringPx, far), size = Size(far, size.height + ringPx))
                            drawRect(edge, topLeft = Offset(far, size.height + ringPx), size = Size(size.width + ringPx, far))
                        }
                        translate(-(ringPx + gapPx) / 2f, -(ringPx + gapPx) / 2f) {
                            drawOutline(ring, BenflixColors.Outline, style = Stroke(width = ringPx))
                        }
                    }
                }
            }
    }

private const val GLOW_STEPS = 4
private const val GLOW_ALPHA = .45f
private val HALO_MAX = 6.dp
private val FRAME_WIDTH = 1.5.dp
private val EDGE_WIDTH = 4.dp

/** Where the glow's gradient runs for a box of [size] (bottom-left to top-right, like the logo) */
fun glowBrushFor(size: Size): Brush =
    Brush.linearGradient(
        0f to Glowfin.Violet,
        0.6f to Glowfin.Blue,
        1f to Glowfin.Aqua,
        start = Offset(0f, size.height),
        end = Offset(size.width, 0f),
    )

/**
 * Calm look (Ben 2026-12-02, H2): a plain dark shadow under the lit card, painted as a few soft outlines below it.
 * No blur and nothing that keeps running, so it costs the TCL almost nothing. Call it before drawing the card.
 */
fun calmShadow(
    scope: androidx.compose.ui.graphics.drawscope.DrawScope,
    shape: Shape,
    layoutDirection: androidx.compose.ui.unit.LayoutDirection,
) = with(scope) {
    val drop = CALM_SHADOW_DROP.toPx()
    CALM_SHADOW_STEPS.forEach { (grow, alpha) ->
        val g = grow.dp.toPx()
        val o = shape.createOutline(Size(size.width + g * 2, size.height + g * 2), layoutDirection, this)
        translate(-g, -g + drop) { drawOutline(o, Color.Black.copy(alpha = alpha)) }
    }
    // Calm C2 (Ben 2026-12-03): the thin black gap between the card and its white ring, so the ring reads on any poster
    val gap = CalmRingGap.toPx()
    val band = shape.createOutline(Size(size.width + gap * 2, size.height + gap * 2), layoutDirection, this)
    translate(-gap, -gap) { drawOutline(band, Color.Black) }
}

/** Each soft step of the shadow: how far past the card (dp) and how dark */
private val CALM_SHADOW_STEPS = listOf(10f to .18f, 6f to .26f, 3f to .34f)
private val CALM_SHADOW_DROP = 8.dp

/** The plain shadow under a lit card on the calm look, read only while drawing ([lit] is looked at then) */
fun Modifier.calmShadow(
    shape: Shape,
    lit: () -> Boolean,
): Modifier =
    drawWithCache {
        onDrawBehind {
            if (lit() && GlowfinTheme.calm) calmShadow(this, shape, layoutDirection)
        }
    }
