package com.github.damontecres.wholphin.ui.setup

import androidx.compose.foundation.Image
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.addPathNodes
import androidx.compose.ui.graphics.vector.rememberVectorPainter
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.unit.dp
import java.util.concurrent.ConcurrentHashMap

/**
 * The 8 picture colours (two ends of a bright gradient), in the same order as the profile colours
 * (ProfileThemeChoices), so a colour someone already picked keeps its place.
 */
val SeaColours: List<Pair<Color, Color>> =
    listOf(
        Color(0xFFA55BE0) to Color(0xFF1FA8E6),
        Color(0xFF1FA8E6) to Color(0xFF3FE0E8),
        Color(0xFF3FE0E8) to Color(0xFF2BB88F),
        Color(0xFFF0A04B) to Color(0xFFE0605B),
        Color(0xFF6C6FE8) to Color(0xFFA55BE0),
        Color(0xFFE05BB5) to Color(0xFFA55BE0),
        Color(0xFF5FD08A) to Color(0xFF1FA8E6),
        // Calm redesign batch 3: the slate colour is a little brighter, like the rest
        Color(0xFF7B86B8) to Color(0xFF3A4270),
    )

/** Kids always get the rainbow */
const val SEA_KIDS = -1

private val Rainbow = listOf(Color(0xFFF0A04B), Color(0xFFE05BB5), Color(0xFFA55BE0), Color(0xFF3FE0E8))
private val EyeInk = Color(0xFF1A1D33)
private const val CIRCLE = "M0 50a50 50 0 1 0 100 0a50 50 0 1 0 -100 0z"
private const val SHADOW = "M20 86a30 5 0 1 0 60 0a30 5 0 1 0 -60 0z"

/** Mixes two colours the way the design page does (straight across red, green and blue) */
private fun mix(
    a: Color,
    b: Color,
    t: Float,
): Color =
    Color(
        red = a.red + (b.red - a.red) * t,
        green = a.green + (b.green - a.green) * t,
        blue = a.blue + (b.blue - a.blue) * t,
    )

/** A gradient that runs across one part's own box, like the drawings' gradients do */
private class BoxGradient(
    val x1: Float,
    val y1: Float,
    val x2: Float,
    val y2: Float,
    val stops: List<Pair<Float, Color>>,
)

/** The colours one picture uses: the animal's tints of the main colour, and the bright background */
private class SeaPalette(
    colour: Int,
) {
    private val kids = colour == SEA_KIDS
    private val pair = SeaColours.getOrElse(colour) { SeaColours[0] }
    private val main = if (kids) Color(0xFFA55BE0) else pair.first

    /** The background, from bottom left to top right */
    val back: List<Color> =
        if (kids) {
            Rainbow.map { mix(it, Color.Black, .28f) }
        } else {
            listOf(mix(pair.first, Color.Black, .28f), mix(pair.second, Color.Black, .06f))
        }

    val body =
        BoxGradient(
            .2f,
            0f,
            .6f,
            1f,
            listOf(0f to Color.White, .55f to mix(main, Color.White, .86f), 1f to mix(main, Color.White, .62f)),
        )
    val fin = BoxGradient(0f, 0f, 1f, 1f, listOf(0f to mix(main, Color.White, .7f), 1f to mix(main, Color.White, .42f)))

    fun gradient(c: Char): BoxGradient? =
        when (c) {
            'B' -> body
            'F' -> fin
            else -> null
        }

    fun solid(c: Char): Color? =
        when (c) {
            'd' -> mix(main, Color.Black, .15f)
            'l' -> mix(main, Color.White, .35f)
            'h' -> mix(main, Color.White, .5f)
            'w' -> Color.White
            'e' -> EyeInk
            'x' -> Color.Black
            else -> null
        }
}

/** Each part's box (left, top, right, bottom), worked out once */
private val boxes = ConcurrentHashMap<String, FloatArray>()

private fun boxOf(d: String): FloatArray =
    boxes.getOrPut(d) {
        val r = android.graphics.RectF()
        androidx.core.graphics.PathParser
            .createPathFromPathData(d)
            .computeBounds(r, true)
        floatArrayOf(r.left, r.top, r.right, r.bottom)
    }

private fun BoxGradient.ends(d: String): Pair<Offset, Offset> {
    val b = boxOf(d)
    val w = b[2] - b[0]
    val h = b[3] - b[1]
    return Offset(b[0] + x1 * w, b[1] + y1 * h) to Offset(b[0] + x2 * w, b[1] + y2 * h)
}

private fun BoxGradient.brush(d: String): Brush {
    val (start, end) = ends(d)
    return Brush.linearGradient(*stops.toTypedArray(), start = start, end = end)
}

private fun SeaPalette.brush(
    c: Char,
    d: String,
): Brush? = gradient(c)?.brush(d) ?: solid(c)?.let { SolidColor(it) }

private val drawn = ConcurrentHashMap<Pair<SeaFriend, Int>, ImageVector>()

/**
 * A detailed sea friend (calm redesign batch 3): the animal in white fading into soft tints of [colour] (a
 * [SeaColours] index, or [SEA_KIDS]) on a bright version of that colour, with a soft light from the top left and
 * a faint shadow under it. Built once per animal and colour and kept, and drawn from a cached picture, so a row
 * of them stays quick on older TVs.
 */
fun seaFriendVector(
    friend: SeaFriend,
    colour: Int,
): ImageVector =
    drawn.getOrPut(friend to colour) {
        val palette = SeaPalette(colour)
        val builder =
            ImageVector.Builder(
                name = "sea-${friend.name}-$colour",
                defaultWidth = 100.dp,
                defaultHeight = 100.dp,
                viewportWidth = 100f,
                viewportHeight = 100f,
            )
        builder.addGroup(clipPathData = addPathNodes(CIRCLE))
        builder.addPath(
            pathData = addPathNodes(CIRCLE),
            fill = Brush.linearGradient(palette.back, start = Offset(0f, 100f), end = Offset(100f, 0f)),
        )
        builder.addPath(
            pathData = addPathNodes(CIRCLE),
            fill =
                Brush.radialGradient(
                    listOf(Color.White.copy(alpha = .28f), Color.White.copy(alpha = 0f)),
                    center = Offset(35f, 20f),
                    radius = 75f,
                ),
        )
        builder.addPath(pathData = addPathNodes(SHADOW), fill = SolidColor(Color.Black), fillAlpha = .16f)
        friend.parts.forEach { part ->
            builder.addPath(
                pathData = addPathNodes(part.d),
                fill = palette.brush(part.fill, part.d),
                fillAlpha = part.alpha,
                stroke = palette.brush(part.stroke, part.d),
                strokeAlpha = part.alpha,
                strokeLineWidth = part.width,
                strokeLineCap = if (part.roundCap) StrokeCap.Round else StrokeCap.Butt,
                strokeLineJoin = if (part.roundJoin) StrokeJoin.Round else StrokeJoin.Miter,
            )
        }
        builder.clearGroup()
        builder.build()
    }

/** Draws a sea friend; clip [modifier] to a circle (the picture is already round) */
@Composable
fun SeaFriendImage(
    friend: SeaFriend,
    colour: Int,
    contentDescription: String?,
    modifier: Modifier = Modifier,
    alpha: Float = 1f,
) {
    Image(
        painter = rememberVectorPainter(seaFriendVector(friend, colour)),
        contentDescription = contentDescription,
        contentScale = ContentScale.Fit,
        alpha = alpha,
        modifier = modifier,
    )
}

/**
 * The same picture as a [size] x [size] bitmap, for saving to the person's Jellyfin account (so Jellyfin's own
 * apps show their sea friend too). Drawn with plain Android drawing, so it works outside the screen.
 */
fun seaFriendBitmap(
    friend: SeaFriend,
    colour: Int,
    size: Int,
): android.graphics.Bitmap {
    val palette = SeaPalette(colour)
    val bitmap = android.graphics.Bitmap.createBitmap(size, size, android.graphics.Bitmap.Config.ARGB_8888)
    val canvas = android.graphics.Canvas(bitmap)
    canvas.scale(size / 100f, size / 100f)

    fun path(d: String) =
        androidx.core.graphics.PathParser
            .createPathFromPathData(d)
    val circle = path(CIRCLE)
    canvas.save()
    canvas.clipPath(circle)
    val back = palette.back.map { it.toArgb() }.toIntArray()
    canvas.drawPath(
        circle,
        android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG).apply {
            shader = android.graphics.LinearGradient(0f, 100f, 100f, 0f, back, null, android.graphics.Shader.TileMode.CLAMP)
        },
    )
    canvas.drawPath(
        circle,
        android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG).apply {
            shader =
                android.graphics.RadialGradient(
                    35f,
                    20f,
                    75f,
                    Color.White.copy(alpha = .28f).toArgb(),
                    Color.White.copy(alpha = 0f).toArgb(),
                    android.graphics.Shader.TileMode.CLAMP,
                )
        },
    )

    fun paint(
        role: Char,
        d: String,
        a: Float,
    ): android.graphics.Paint? {
        val p = android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG)
        val g = palette.gradient(role)
        if (g != null) {
            val (start, end) = g.ends(d)
            p.shader =
                android.graphics.LinearGradient(
                    start.x,
                    start.y,
                    end.x,
                    end.y,
                    g.stops.map { it.second.toArgb() }.toIntArray(),
                    g.stops.map { it.first }.toFloatArray(),
                    android.graphics.Shader.TileMode.CLAMP,
                )
            p.alpha = (a * 255).toInt()
            return p
        }
        val c = palette.solid(role) ?: return null
        p.color = c.copy(alpha = c.alpha * a).toArgb()
        return p
    }
    paint('x', SHADOW, .16f)?.let { canvas.drawPath(path(SHADOW), it) }
    friend.parts.forEach { part ->
        val p = path(part.d)
        paint(part.fill, part.d, part.alpha)?.let {
            it.style = android.graphics.Paint.Style.FILL
            canvas.drawPath(p, it)
        }
        paint(part.stroke, part.d, part.alpha)?.let {
            it.style = android.graphics.Paint.Style.STROKE
            it.strokeWidth = part.width
            it.strokeCap = if (part.roundCap) android.graphics.Paint.Cap.ROUND else android.graphics.Paint.Cap.BUTT
            it.strokeJoin = if (part.roundJoin) android.graphics.Paint.Join.ROUND else android.graphics.Paint.Join.MITER
            canvas.drawPath(p, it)
        }
    }
    canvas.restore()
    return bitmap
}
