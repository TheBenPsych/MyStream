package com.github.damontecres.wholphin.ui.setup

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.Spacer
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.unit.dp
import com.github.damontecres.wholphin.ui.theme.BenflixMotion
import com.github.damontecres.wholphin.ui.theme.QuietLook

/*
 * The logo's five lines on Who's watching (Ben 2026-12-27 "Add the lines", he saw a film of it first). They sweep in once
 * from the left when the page opens, spread out like the fin, and stay still after that. They lie under the faces and
 * never cross a face, a name or a button, and take the color of the person you're on. Nothing loops, so an old TV only
 * draws them while they arrive or change color.
 */

/** How far the lines are, 0 to 1. It waits while the start-up logo is still on screen. */
@Composable
internal fun rememberSweep(waiting: Boolean): () -> Float {
    val sweep = remember { Animatable(0f) }
    LaunchedEffect(waiting) {
        if (!waiting) sweep.animateTo(1f, tween(BenflixMotion.SWEEP_MS, easing = LinearEasing))
    }
    return remember(sweep) { { sweep.value } }
}

/** The faces and the words come up while the lines run */
internal fun Modifier.withTheSweep(sweep: () -> Float): Modifier =
    graphicsLayer { alpha = ((sweep() - FACES_FROM) / FACES_TAKE).coerceIn(0f, 1f) }

/** [picture] = the color behind the picture of the person you're on; null for the logo's own colors */
@Composable
internal fun SweepLines(
    sweep: () -> Float,
    picture: Color?,
    modifier: Modifier = Modifier,
) {
    val ends = remember(picture) { QuietLook.lines(picture) }
    val from = animateColorAsState(ends.first, BenflixMotion.slow(), label = "sweepFrom")
    val to = animateColorAsState(ends.second, BenflixMotion.slow(), label = "sweepTo")
    Spacer(
        modifier
            .graphicsLayer {}
            .drawWithCache {
                val curves = List(LINES) { curveOf(it, size) }
                val paths = curves.map { it.path() }
                val thin = Stroke(1.8.dp.toPx(), cap = StrokeCap.Round)
                val soft = Stroke(8.dp.toPx(), cap = StrokeCap.Round)
                val spark = 13.dp.toPx()
                onDrawBehind {
                    val at = sweep()
                    if (at <= 0f) return@onDrawBehind
                    curves.forEachIndexed { i, curve ->
                        val gone = lineAt(at, i)
                        if (gone <= 0f) return@forEachIndexed
                        val color = lerp(from.value, to.value, i / (LINES - 1f))
                        val head = curve.at(gone)
                        val light =
                            Brush.horizontalGradient(
                                0f to color.copy(alpha = 0f),
                                .35f to color.copy(alpha = .45f),
                                1f to color,
                            )
                        // (every line only ever goes to the right, so cutting it off at its head is enough)
                        clipRect(left = 0f, top = -spark, right = if (gone >= 1f) size.width else head.x, bottom = size.height + spark) {
                            drawPath(paths[i], light, alpha = .1f, style = soft)
                            drawPath(paths[i], light, alpha = .9f, style = thin)
                        }
                        if (gone < 1f) {
                            drawCircle(
                                Brush.radialGradient(
                                    0f to Color.White,
                                    .25f to color.copy(alpha = .55f),
                                    1f to color.copy(alpha = 0f),
                                    center = head,
                                    radius = spark,
                                ),
                                spark,
                                head,
                            )
                        }
                    }
                }
            },
    )
}

/** How far line [i] is when the whole sweep is at [sweep]: each starts a little after the one above it and slows down */
internal fun lineAt(
    sweep: Float,
    i: Int,
): Float {
    val own = ((sweep - i * LINE_LATER) / (1f - (LINES - 1) * LINE_LATER)).coerceIn(0f, 1f)
    val left = 1f - own
    return 1f - left * left * left
}

private class Curve(
    val a: Offset,
    val b: Offset,
    val c: Offset,
    val d: Offset,
) {
    fun path() =
        Path().apply {
            moveTo(a.x, a.y)
            cubicTo(b.x, b.y, c.x, c.y, d.x, d.y)
        }

    fun at(u: Float): Offset {
        val v = 1f - u
        return a * (v * v * v) + b * (3f * v * v * u) + c * (3f * v * u * u) + d * (u * u * u)
    }
}

/** Together at the bottom left, spread out at the right edge. The places are shares of the room the lines get. */
private fun curveOf(
    i: Int,
    size: Size,
): Curve {
    fun spot(
        x: Float,
        y: Float,
    ) = Offset(x * size.width, y * size.height)
    return Curve(
        a = spot(-.01f, .90f + i * .018f),
        b = spot(.40f, .86f + i * .010f),
        c = spot(.69f, .47f + i * .076f),
        d = spot(1.02f, i * .160f),
    )
}

private const val LINES = 5
private const val LINE_LATER = .045f
private const val FACES_FROM = .3f
private const val FACES_TAKE = .3f
