package com.github.damontecres.wholphin.ui.theme

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animate
import androidx.compose.animation.core.tween
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.focus.FocusEventModifierNode
import androidx.compose.ui.focus.FocusState
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Outline
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.drawOutline
import androidx.compose.ui.graphics.drawscope.ContentDrawScope
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.node.CompositionLocalConsumerModifierNode
import androidx.compose.ui.node.DrawModifierNode
import androidx.compose.ui.node.ModifierNodeElement
import androidx.compose.ui.node.currentValueOf
import androidx.compose.ui.node.invalidateDraw
import androidx.compose.ui.platform.InspectorInfo
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.github.damontecres.wholphin.services.LiteMode
import com.github.damontecres.wholphin.ui.util.FastScroll
import com.github.damontecres.wholphin.util.launch
import kotlinx.coroutines.Job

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

    /** Where the logo's light trails start, in every theme */
    val TrailPurple = Color(0xFFA855F7)
    val Blue: Color get() = GlowfinTheme.look.glowB
    val Aqua: Color get() = GlowfinTheme.look.glowC

    /**
     * New UI 3 "color has a job" (Ben 2026-12-21): aqua only says where you are, how far something got and what is
     * playing. A small mark that says something else (new, a favourite, a picked option) is white on the default look.
     */
    val Mark: Color get() = if (GlowfinTheme.calm) Text else Aqua

    /** The same for words that used to be aqua */
    val MarkWords: Color get() = if (GlowfinTheme.calm) GlowfinTheme.look.soft else Aqua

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
 * [cover] marks a picture cover (a poster, a wide card, an episode picture): on a look with no cover frame
 * ([ThemeLook.coverFrame], Jellyfin feel M3) it lifts by [ThemeLook.coverGrow] and shows no ring.
 */
fun Modifier.glowFocus(
    shape: Shape = BenflixShapes.Card,
    spread: Dp = 12.dp,
    cover: Boolean = false,
): Modifier = this then GlowFocusElement(shape, spread, cover, quiet = false)

/**
 * Jellyfin feel M3 (Ben 2026-12-16): the lift and shadow of a lit picture cover, for a cover that draws its own
 * frame on every other look. It paints nothing unless [bareCovers] is true. Use it with [coverBorder] and
 * [coverScale], before the cover's size.
 */
fun Modifier.coverLift(shape: Shape = BenflixShapes.Card): Modifier = this then GlowFocusElement(shape, 12.dp, cover = true, quiet = true)

/*
 * Speed (Ben 2026-12-12, P3 + P4, every theme): this used to be an older-style "composed" modifier that built a little
 * piece of the page for every card, and every card that appeared worked out all its highlight shapes (four glow rings,
 * the white ring, a frame and the shine) although only one card is ever lit. Now it is one light node per card, the
 * highlight shapes are made only for the lit card, and the small lift some themes give the lit card is a plain
 * resize while drawing instead of a separate layer per card. It looks exactly the same.
 */
private data class GlowFocusElement(
    val shape: Shape,
    val spread: Dp,
    val cover: Boolean,
    val quiet: Boolean,
) : ModifierNodeElement<GlowFocusNode>() {
    override fun create() = GlowFocusNode(shape, spread, cover, quiet)

    override fun update(node: GlowFocusNode) = node.update(shape, spread, cover, quiet)

    override fun InspectorInfo.inspectableProperties() {
        name = "glowFocus"
        properties["shape"] = shape
        properties["spread"] = spread
        properties["cover"] = cover
        properties["quiet"] = quiet
    }
}

/** The lit card's highlight shapes, kept until its size, gap or shape changes */
private class LitShapes(
    val size: Size,
    val gapPx: Float,
    val ringPx: Float,
    val ring: Outline,
    val inside: Outline,
    val shine: Brush,
    val stroke: Float,
    val halo: List<Pair<Float, Outline>>,
)

private class GlowFocusNode(
    private var shape: Shape,
    private var spread: Dp,
    /** A picture cover: no ring and a bigger lift on a look without a cover frame (M3) */
    private var cover: Boolean,
    /** Paints nothing of its own unless the cover is bare: the cover draws its own frame on every other look */
    private var quiet: Boolean,
) : Modifier.Node(),
    FocusEventModifierNode,
    DrawModifierNode,
    CompositionLocalConsumerModifierNode {
    private var focused by mutableStateOf(false)

    /**
     * Jellyfin feel J3 (Ben 2026-12-15): how lit this card is, 0 to 1. The frame, the shadow and the small lift fade
     * on and off over [BenflixMotion.LIGHT_MS] instead of snapping. Only read while drawing, so the fade redraws
     * this one card and nothing else. Lite mode and a held arrow skip the fade.
     */
    private var light by mutableFloatStateOf(0f)
    private var fade: Job? = null
    private var lite = false
    private var lit: LitShapes? = null
    private var frame: Pair<Size, Outline>? = null

    override fun onAttach() {
        lite = LiteMode.isOn(currentValueOf(LocalContext))
    }

    fun update(
        shape: Shape,
        spread: Dp,
        cover: Boolean,
        quiet: Boolean,
    ) {
        if (shape == this.shape && spread == this.spread && cover == this.cover && quiet == this.quiet) return
        this.shape = shape
        this.spread = spread
        this.cover = cover
        this.quiet = quiet
        lit = null
        frame = null
        invalidateDraw()
    }

    override fun onDetach() {
        fade?.cancel()
        fade = null
        focused = false
        light = 0f
    }

    override fun onFocusEvent(focusState: FocusState) {
        val now = focusState.hasFocus
        if (focused == now) return
        focused = now
        val to = if (now) 1f else 0f
        fade?.cancel()
        if (lite || FastScroll.held.value || !isAttached) {
            light = to
            return
        }
        fade =
            coroutineScope.launch {
                animate(light, to, animationSpec = tween(BenflixMotion.LIGHT_MS, easing = LinearEasing)) { v, _ -> light = v }
            }
    }

    override fun ContentDrawScope.draw() {
        val amount = light
        val pieces = GlowfinTheme.pieces
        // Jellyfin feel M3: a lit picture cover with no frame, only its lift and shadow (never in lite mode or Kids)
        val bare = cover && !lite && !pieces.coverFrame
        if (quiet && !bare) {
            drawContent()
            return
        }
        // A theme may grow the one lit card a little (Glowfin, Classic, Glass). Never in lite mode.
        // A big card (a banner, a wide tile) only lifts as far as a cover does, so it never pushes into its neighbours
        val grow =
            when {
                lite -> {
                    1f
                }

                bare -> {
                    minOf(
                        pieces.coverLiftBy,
                        1f + BARE_WIDER_MAX.toPx() / size.width.coerceAtLeast(1f),
                        1f + BARE_TALLER_MAX.toPx() / size.height.coerceAtLeast(1f),
                    )
                }

                else -> {
                    minOf(if (cover) pieces.coverLiftBy else pieces.grow, 1f + GROW_MAX.toPx() / size.maxDimension.coerceAtLeast(1f))
                }
            }
        if (amount > 0f && grow != 1f) {
            val content = this
            // A bare cover grows a little more downwards than upwards, so it stays clear of the row name above it
            val pivot = if (bare) Offset(size.width / 2f, size.height * BARE_PIVOT) else center
            scale(1f + (grow - 1f) * amount, pivot) { paint(content, amount, bare) }
        } else {
            paint(this, amount, bare)
        }
    }

    private fun DrawScope.paint(
        content: ContentDrawScope,
        amount: Float,
        bare: Boolean,
    ) {
        val on = amount > 0f
        val kids = KidsLook.on
        val look = GlowfinTheme.look
        if (bare) {
            if (on) bareShadow(this, shape, layoutDirection, amount)
            content.drawContent()
            return
        }
        if (on && !kids && look.calm) calmShadow(this, shape, layoutDirection, amount)
        content.drawContent()
        val frameColor = if (kids) null else look.frame
        if (!on && frameColor != null) {
            // A theme's resting frame (Slate), drawn just inside the card's edge
            val framePx = FRAME_WIDTH.toPx()
            val outline =
                frame?.takeIf { it.first == size }?.second
                    ?: shape
                        .createOutline(Size(size.width - framePx, size.height - framePx), layoutDirection, this)
                        .also { frame = size to it }
            translate(framePx / 2f, framePx / 2f) {
                drawOutline(outline, frameColor, style = Stroke(width = framePx))
            }
        }
        if (!on) return
        // Calm C2: the ring sits past the black gap
        val gapPx = if (look.calm && !kids) CalmRingGap.toPx() * 2f else 0f
        val shapes = lit?.takeIf { it.size == size && it.gapPx == gapPx } ?: litShapes(gapPx).also { lit = it }
        // Glass (Ben 2026-12-07): the shine across the lit card's top corner, painted inside its own shape
        if (!kids && look.glass) drawOutline(shapes.inside, shapes.shine, alpha = amount)
        // Calm C1: calm Kids gets just the white ring, no glow
        if ((kids && !KidsLook.calmKids) || look.halo) {
            val halo = BenflixColors.Focus
            val steps = shapes.halo.size
            shapes.halo.forEachIndexed { index, (out, outline) ->
                val a = GLOW_ALPHA * (1f - index.toFloat() / steps) * amount
                translate(-out, -out) {
                    drawOutline(outline, halo.copy(alpha = a), style = Stroke(width = shapes.stroke))
                }
            }
        }
        val edge = if (kids) null else look.edge
        if (edge != null) {
            // A theme's hard edge (Neon): two plain bars just outside the ring, right and bottom
            val far = EDGE_WIDTH.toPx()
            val ringPx = shapes.ringPx
            drawRect(edge, topLeft = Offset(size.width + ringPx, far), size = Size(far, size.height + ringPx), alpha = amount)
            drawRect(edge, topLeft = Offset(far, size.height + ringPx), size = Size(size.width + ringPx, far), alpha = amount)
        }
        translate(-(shapes.ringPx + gapPx) / 2f, -(shapes.ringPx + gapPx) / 2f) {
            drawOutline(shapes.ring, BenflixColors.Outline, alpha = amount, style = Stroke(width = shapes.ringPx))
        }
    }

    private fun DrawScope.litShapes(gapPx: Float): LitShapes {
        val ringPx = FocusRingWidth.toPx()
        val haloPx = minOf(spread.toPx(), HALO_MAX.toPx())
        val steps = GLOW_STEPS
        return LitShapes(
            size = size,
            gapPx = gapPx,
            ringPx = ringPx,
            ring = shape.createOutline(Size(size.width + ringPx + gapPx, size.height + ringPx + gapPx), layoutDirection, this),
            inside = shape.createOutline(size, layoutDirection, this),
            shine =
                Brush.linearGradient(
                    0f to GlassPieces.Shine,
                    GlassPieces.SHINE_END to Color.Transparent,
                    start = Offset.Zero,
                    end = Offset(size.width, size.height),
                ),
            stroke = haloPx / steps + 1f,
            halo =
                (1..steps).map { i ->
                    val out = ringPx + haloPx * i / steps
                    out to shape.createOutline(Size(size.width + out * 2, size.height + out * 2), layoutDirection, this)
                },
        )
    }
}

private const val GLOW_STEPS = 4
private const val GLOW_ALPHA = .45f
private val HALO_MAX = 6.dp
private val FRAME_WIDTH = 1.5.dp
private val EDGE_WIDTH = 4.dp

/** The most a lit card may grow along its longer side (both ends together) */
private val GROW_MAX = 12.dp

/**
 * Jellyfin feel M2 + M3: the most a frameless lit cover may grow, wider and taller (both sides together). Covers sit
 * 12dp apart, so 20dp wider still leaves a gap to each neighbour: a poster gets its full 15% (18dp), a wide card
 * about 9%. About the same room the white frame and its gap used to take.
 */
private val BARE_WIDER_MAX = 20.dp
private val BARE_TALLER_MAX = 27.dp

/** Where a frameless cover grows from, top (0) to bottom (1): a little above the middle */
private const val BARE_PIVOT = .42f

/**
 * Jellyfin feel M3: the shadow under a frameless lit cover. Tighter at the sides than [calmShadow] so it never
 * falls on the cover beside it, and it drops below the cover, which is what makes the cover look raised.
 */
private fun bareShadow(
    scope: DrawScope,
    shape: Shape,
    layoutDirection: androidx.compose.ui.unit.LayoutDirection,
    strength: Float,
) = with(scope) {
    val drop = BARE_SHADOW_DROP.toPx()
    BARE_SHADOW_STEPS.forEach { (grow, alpha) ->
        val g = grow.dp.toPx()
        val o = shape.createOutline(Size(size.width + g * 2, size.height + g * 2), layoutDirection, this)
        translate(-g, -g + drop) { drawOutline(o, Color.Black.copy(alpha = alpha * strength)) }
    }
}

private val BARE_SHADOW_STEPS = listOf(3f to .22f, 2f to .3f, 1f to .38f)
private val BARE_SHADOW_DROP = 7.dp

/**
 * Calm look (Ben 2026-12-02, H2): a plain dark shadow under the lit card, painted as a few soft outlines below it.
 * No blur and nothing that keeps running, so it costs the TCL almost nothing. Call it before drawing the card.
 */
fun calmShadow(
    scope: androidx.compose.ui.graphics.drawscope.DrawScope,
    shape: Shape,
    layoutDirection: androidx.compose.ui.unit.LayoutDirection,
    /** Jellyfin feel J3: 0 to 1 while the shadow fades on or off */
    strength: Float = 1f,
) = with(scope) {
    val drop = CALM_SHADOW_DROP.toPx()
    CALM_SHADOW_STEPS.forEach { (grow, alpha) ->
        val g = grow.dp.toPx()
        val o = shape.createOutline(Size(size.width + g * 2, size.height + g * 2), layoutDirection, this)
        translate(-g, -g + drop) { drawOutline(o, Color.Black.copy(alpha = alpha * strength)) }
    }
    // Calm C2 (Ben 2026-12-03): the thin black gap between the card and its white ring, so the ring reads on any poster
    val gap = CalmRingGap.toPx()
    val band = shape.createOutline(Size(size.width + gap * 2, size.height + gap * 2), layoutDirection, this)
    translate(-gap, -gap) { drawOutline(band, Color.Black, alpha = strength) }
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
