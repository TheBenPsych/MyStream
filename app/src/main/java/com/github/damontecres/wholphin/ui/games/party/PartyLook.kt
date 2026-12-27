package com.github.damontecres.wholphin.ui.games.party

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.github.damontecres.wholphin.ui.setup.ProfilePicture
import com.github.damontecres.wholphin.ui.setup.ProfilePictureImage
import com.github.damontecres.wholphin.ui.theme.BenflixColors
import com.github.damontecres.wholphin.ui.theme.BenflixShapes
import kotlinx.coroutines.delay
import kotlin.math.PI
import kotlin.math.sin

/**
 * Party games in Light Trails (Ben 2026-12-26): every player is a line of light, in one of eight colours taken along the
 * logo's own five lines. The line reaches their picture when they join, the ring round the picture lights up once they
 * have answered, and at the end the lines show who got furthest. Nothing is blurred, and only the time left, the drawing
 * and the song's lines ever move.
 */
private val SeatLight =
    listOf(
        Color(0xFF5CF4EA),
        Color(0xFF49D2F3),
        Color(0xFF4FB0FA),
        Color(0xFF5F90FB),
        Color(0xFF7A79F8),
        Color(0xFF9468F6),
        Color(0xFFAC5CF4),
        Color(0xFFC264F2),
    )

/** The five lines of the logo */
internal val FiveLines = listOf(0, 2, 3, 5, 7).map { SeatLight[it] }

/** The board people draw on: light on dark */
internal val BoardDark = Color(0xFF14172A)

internal fun seatLight(seat: Int): Color = SeatLight[seat.coerceAtLeast(0) % SeatLight.size]

/** A player's picture with their ring of light; without [lit] it is dim and the ring is off */
@Composable
internal fun PartyFace(
    picture: Int,
    seat: Int,
    size: Dp,
    modifier: Modifier = Modifier,
    lit: Boolean = true,
    ring: Dp = 3.dp,
) {
    val shown = remember(picture) { ProfilePicture.entries.firstOrNull { it.number == picture } ?: ProfilePicture.entries.first() }
    Box(
        modifier
            .size(size)
            .clip(CircleShape)
            .background(BenflixColors.PlainPage)
            .border(ring, if (lit) seatLight(seat) else BenflixColors.Line, CircleShape)
            .padding(ring),
    ) {
        ProfilePictureImage(shown, contentDescription = null, modifier = Modifier.size(size - ring * 2), alpha = if (lit) 1f else .4f)
    }
}

/** A line of light: it starts as a point and is [width] wide where it ends. All in pixels. */
internal class Ribbon(
    val start: Offset,
    private val out: Offset,
    private val into: Offset,
    val end: Offset,
    width: Float,
    seat: Int,
    private val light: Color = seatLight(seat),
) {
    private val path = ribbonPath(width)
    private val brush =
        Brush.linearGradient(0f to light.copy(alpha = .35f), .55f to light.copy(alpha = .8f), 1f to light, start = start, end = end)

    fun draw(scope: DrawScope) = scope.drawPath(path, brush)

    private fun ribbonPath(width: Float): Path {
        val left = ArrayList<Offset>(STEPS + 1)
        val right = ArrayList<Offset>(STEPS + 1)
        for (k in 0..STEPS) {
            val t = k / STEPS.toFloat()
            val u = 1 - t
            val at = start * (u * u * u) + out * (3 * u * u * t) + into * (3 * u * t * t) + end * (t * t * t)
            val way = (out - start) * (3 * u * u) + (into - out) * (6 * u * t) + (end - into) * (3 * t * t)
            val far = way.getDistance().takeIf { it > 0f } ?: 1f
            val half = (1f + (width - 1f) * Math.pow(t.toDouble(), 1.25).toFloat()) / 2
            val side = Offset(-way.y, way.x) * (half / far)
            left += at + side
            right += at - side
        }
        return Path().apply {
            moveTo(left[0].x, left[0].y)
            left.drop(1).forEach { lineTo(it.x, it.y) }
            right.asReversed().forEach { lineTo(it.x, it.y) }
            close()
        }
    }

    private companion object {
        const val STEPS = 40
    }
}

/** Seconds left, and the share of the time that is left (only read while drawing, so the page isn't built again) */
internal class TimeLeft(
    val seconds: State<Long>,
    val share: State<Float>,
)

@Composable
internal fun rememberTimeLeft(
    endsAt: Long,
    lasts: Long,
): TimeLeft {
    val seconds = remember { mutableLongStateOf(0L) }
    val share = remember { mutableFloatStateOf(0f) }
    LaunchedEffect(endsAt, lasts) {
        while (true) {
            val left = (endsAt - System.currentTimeMillis()).coerceAtLeast(0)
            seconds.longValue = (left + 999) / 1000
            share.floatValue = if (lasts > 0) (left / lasts.toFloat()).coerceIn(0f, 1f) else 0f
            if (left == 0L) break
            delay(TIME_STEP_MS)
        }
    }
    return remember { TimeLeft(seconds, share) }
}

/** The time left: the logo's five lines run together at the moment you are at, which moves to the left */
@Composable
internal fun TimeLine(
    time: TimeLeft,
    modifier: Modifier = Modifier,
) {
    val rest = BenflixColors.Line
    val dot = BenflixColors.Text
    val path = remember { Path() }
    Canvas(modifier) {
        val y = size.height / 2
        val x = size.width * time.share.value
        val thin = 2.dp.toPx()
        drawLine(rest, Offset(x, y), Offset(size.width, y), thin)
        FiveLines.forEachIndexed { i, light ->
            val from = y + (i - 2) * 4.6f.dp.toPx()
            path.rewind()
            path.moveTo(0f, from)
            path.cubicTo(x * .55f, from, x * .8f, y, x, y)
            drawPath(path, light, style = Stroke(thin))
        }
        drawCircle(dot, 4.5f.dp.toPx(), Offset(x, y))
    }
}

/** Name that intro: the five lines move while the opening song plays and lie nearly still when it's over */
@Composable
internal fun SongLines(
    playing: Boolean,
    modifier: Modifier = Modifier,
) {
    val at = remember { mutableFloatStateOf(0f) }
    LaunchedEffect(playing) {
        while (playing) {
            delay(SONG_STEP_MS)
            at.floatValue += SONG_STEP_MS / 1000f
        }
    }
    val path = remember { Path() }
    Canvas(modifier) {
        val t = at.floatValue
        val middle = size.height / 2
        val much = if (playing) 1f else .15f
        val style = Stroke(5.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round)
        val edge = style.width / 2
        FiveLines.forEachIndexed { i, light ->
            path.rewind()
            for (k in 0..SONG_POINTS) {
                val part = k / SONG_POINTS.toFloat()
                val swell = sin(PI.toFloat() * part) * much * (1 - .06f * i)
                val wave = .62f * sin(part * 10.8f + i * .42f + t * 2.6f) + .32f * sin(part * 26.8f - i * .6f - t * 3.7f)
                val x = edge + part * (size.width - edge * 2)
                val y = middle + swell * wave * (middle - edge)
                if (k == 0) path.moveTo(x, y) else path.lineTo(x, y)
            }
            drawPath(path, light, style = style)
        }
    }
}

/** Draws the lines a phone sent ("x,y x,y …", each out of 1000) in the artist's colour on a dark board */
@Composable
internal fun DrawingBoard(
    lines: List<String>,
    seat: Int,
    modifier: Modifier = Modifier,
) {
    // Every line is read once, however often the board is drawn while the artist goes on
    val read = remember { HashMap<String, List<Offset>>() }
    if (lines.isEmpty()) read.clear()
    val light = seatLight(seat)
    val path = remember { Path() }
    Canvas(modifier.aspectRatio(4f / 3f).clip(BenflixShapes.Card).background(BoardDark)) {
        val style = Stroke(5.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round)
        path.rewind()
        lines.forEach { line ->
            val points = read.getOrPut(line) { linePoints(line) }
            if (points.size == 1) {
                drawCircle(light, 4.dp.toPx(), Offset(points[0].x * size.width, points[0].y * size.height))
            } else if (points.size > 1) {
                points.forEachIndexed { i, p ->
                    if (i == 0) path.moveTo(p.x * size.width, p.y * size.height) else path.lineTo(p.x * size.width, p.y * size.height)
                }
            }
        }
        drawPath(path, light, style = style)
    }
}

/** "100,250 900,1000" as places on the board, from 0 to 1 */
internal fun linePoints(line: String): List<Offset> =
    line.split(' ').mapNotNull { p ->
        val xy = p.split(',')
        val x = xy.getOrNull(0)?.toFloatOrNull() ?: return@mapNotNull null
        val y = xy.getOrNull(1)?.toFloatOrNull() ?: return@mapNotNull null
        Offset(x / 1000f, y / 1000f)
    }

/** The time line moves 15 times a second: smooth enough for how slow it goes, and little work for an old TV */
private const val TIME_STEP_MS = 66L
private const val SONG_STEP_MS = 33L
private const val SONG_POINTS = 72
