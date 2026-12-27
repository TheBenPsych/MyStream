package com.github.damontecres.wholphin.ui.games.table

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.PathFillType
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.PathParser
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.github.damontecres.wholphin.ui.theme.BenflixColors
import com.github.damontecres.wholphin.ui.theme.Glowfin

/*
 * How the boards look (Ben 2026-12-26): blue squares, and pieces in the logo's own light. Everything is drawn, so it is
 * sharp on any screen, and a whole board is one drawing, so it is quick on a slow TV.
 */

private val SquareLight = Color(0xFF7684C4)
private val SquareDark = Color(0xFF3A4585)
private val SquareLast = Color(0xFF2F93B8)
private val SquareCheck = Color(0xFFDC2F5B)

/** What an 8 x 8 board shows around its pieces. Squares are 0..63, row by row from the top. */
internal data class BoardMarks(
    /** The squares of the last move */
    val last: Set<Int> = emptySet(),
    /** Where the picked piece can go */
    val goes: Set<Int> = emptySet(),
    val picked: Int = -1,
    /** Where the remote is, or -1 */
    val cursor: Int = -1,
    /** The king that is in check, or -1 */
    val check: Int = -1,
)

/** An 8 x 8 board. [piece] draws what stands on a square, in a square of its own that starts at 0, 0. */
@Composable
internal fun SquareBoard(
    cell: Dp,
    version: Int,
    marks: BoardMarks,
    words: String,
    onTap: (Int) -> Unit,
    modifier: Modifier = Modifier,
    piece: DrawScope.(square: Int, side: Float) -> Unit,
) {
    val tap by rememberUpdatedState(onTap)
    Box(
        modifier
            .size(cell * 8)
            .semantics { contentDescription = words }
            .pointerInput(Unit) {
                detectTapGestures { at ->
                    val c = (at.x * 8 / size.width).toInt().coerceIn(0, 7)
                    val r = (at.y * 8 / size.height).toInt().coerceIn(0, 7)
                    tap(r * 8 + c)
                }
            },
    ) {
        // The remote's ring is a layer of its own, so moving it doesn't draw the pieces again
        Canvas(Modifier.fillMaxSize().graphicsLayer()) {
            redrawOn(version)
            val q = size.width / 8
            val edge = Path().apply { addRoundRect(RoundRect(Rect(Offset.Zero, size), CornerRadius(10.dp.toPx()))) }
            clipPath(edge) {
                for (sq in 0 until 64) {
                    val color =
                        when {
                            sq == marks.check -> SquareCheck
                            sq in marks.last -> SquareLast
                            (sq / 8 + sq % 8) % 2 == 1 -> SquareDark
                            else -> SquareLight
                        }
                    drawRect(color, Offset(sq % 8 * q, sq / 8 * q), Size(q + 1, q + 1))
                }
            }
            for (sq in 0 until 64) {
                withTransform({ translate(sq % 8 * q, sq / 8 * q) }) { piece(sq, q) }
            }
        }
        Canvas(Modifier.fillMaxSize().graphicsLayer()) {
            val q = size.width / 8

            fun ring(
                sq: Int,
                color: Color,
            ) {
                val line = q * .067f
                drawRoundRect(
                    color,
                    Offset(sq % 8 * q + line / 2, sq / 8 * q + line / 2),
                    Size(q - line, q - line),
                    CornerRadius(q * .1f),
                    style = Stroke(line),
                )
            }
            marks.goes.forEach { sq ->
                drawCircle(BenflixColors.Text.copy(alpha = .88f), q * .15f, Offset((sq % 8 + .5f) * q, (sq / 8 + .5f) * q))
            }
            if (marks.picked >= 0) ring(marks.picked, BenflixColors.Text)
            if (marks.cursor >= 0) ring(marks.cursor, Glowfin.Aqua)
        }
    }
}

// ---------------------------------------------------------------- Chess pieces

private fun shape(line: String): Path = PathParser().parsePathString(line).toPath()

private fun round(
    x: Float,
    y: Float,
    r: Float,
): Path = Path().apply { addOval(Rect(Offset(x, y), r)) }

private fun foot(
    x: Float,
    wide: Float,
): Path = Path().apply { addRoundRect(RoundRect(Rect(x, 78f, x + wide, 89f), CornerRadius(4f))) }

/** The parts of every piece on a square of 100 x 100, in the order of the rules' numbers: pawn 1 to king 6 */
private val ChessShapes: List<List<Path>> by lazy {
    listOf(
        listOf(
            round(50f, 30f, 12.5f),
            shape("M38 44H62L58 50C59 62 64 68 70 76H30C36 68 41 62 42 50Z"),
            foot(25f, 50f),
        ),
        listOf(
            shape(
                "M37 12L45 20C62 20 74 34 74 56C74 65 72 71 71 76H33C33 62 47 57 48 46C42 50 37 50 33 55L25 58L19 50" +
                    "C24 42 27 34 33 27Z",
            ),
            foot(24f, 52f),
        ),
        listOf(
            round(50f, 12.5f, 5f),
            shape("M50 18C64 28 67 40 60 50H40C33 40 36 28 50 18Z"),
            shape("M37 53H63L59 59C60 67 65 71 70 76H30C35 71 40 67 41 59Z"),
            foot(24f, 52f),
        ),
        listOf(
            shape("M28 16H38V24H45V16H55V24H62V16H72V36L64 43V66L71 76H29L36 66V43L28 36Z"),
            foot(24f, 52f),
        ),
        listOf(
            round(24f, 25f, 5f),
            round(41f, 17f, 5f),
            round(59f, 17f, 5f),
            round(76f, 25f, 5f),
            shape("M25 30L36 42L41 23L50 41L59 23L64 42L75 30L66 57H34Z"),
            shape("M35 60H65L62 66C63 70 67 73 71 76H29C33 73 37 70 38 66Z"),
            foot(23f, 54f),
        ),
        listOf(
            shape("M46.5 6H53.5V12H60V19H53.5V27H46.5V19H40V12H46.5Z"),
            shape("M50 31C56 24 76 25 75 40C74 49 67 53 66 58H34C33 53 26 49 25 40C24 25 44 24 50 31Z"),
            shape("M34 61H66L63 67C64 71 67 73 71 76H29C33 73 36 71 37 67Z"),
            foot(23f, 54f),
        ),
    )
}

private val WhitePiece =
    Brush.horizontalGradient(0f to Color(0xFFD9C4FF), .45f to Color(0xFFEEF0FF), 1f to Color(0xFFB9F3F3), startX = 20f, endX = 80f)
private val BlackPiece = Brush.horizontalGradient(listOf(Color(0xFF1A1138), Color(0xFF0C1230)), startX = 20f, endX = 80f)

/** A chess piece on a square: more than 0 is white, less than 0 is black */
internal fun DrawScope.chessPiece(
    piece: Int,
    side: Float,
) {
    val white = piece > 0
    val kind = kotlin.math.abs(piece)
    val edge = if (white) Color(0xFF565FAE) else Color(0xFFC39BFF)
    val line = Stroke(if (white) 2.4f else 5f, join = StrokeJoin.Round)
    withTransform({
        translate(side * .05f, side * .03f)
        scale(side * .009f, side * .009f, Offset.Zero)
    }) {
        ChessShapes[kind - 1].forEach { part ->
            drawPath(part, edge, style = line)
            drawPath(part, if (white) WhitePiece else BlackPiece)
        }
        // The knight looks somewhere
        if (kind == 2) drawCircle(if (white) Color(0xFF3A3F7D) else Color(0xFFDFE3FF), 3f, Offset(42f, 32f))
    }
}

// ---------------------------------------------------------------- Round pieces

private val AquaPiece = Color(0xFF58E6E0)
private val AquaLine = Color(0xFF249AA6)
private val AquaSide = Color(0xFF1B6F86)
private val PurplePiece = Color(0xFFA964F5)
private val PurpleLine = Color(0xFF6C2CC0)
private val PurpleSide = Color(0xFF4A1D86)

private val Crown: Path by lazy { shape("M-9 6L-11 -7L-4.5 -1L0 -10L4.5 -1L11 -7L9 6Z") }

/** A checkers piece in the middle of its square */
internal fun DrawScope.checkersPiece(
    aqua: Boolean,
    king: Boolean,
    side: Float,
) {
    val r = side * .383f
    val at = Offset(side / 2, side / 2 - r * .06f)
    drawCircle(if (aqua) AquaSide else PurpleSide, r, Offset(side / 2, side / 2 + r * .16f))
    drawCircle(if (aqua) AquaPiece else PurplePiece, r, at)
    drawCircle(if (aqua) AquaLine else PurpleLine, r * .68f, at, style = Stroke(r * .12f))
    if (king) {
        withTransform({
            translate(at.x, at.y + r * .06f)
            scale(r / 23f, r / 23f, Offset.Zero)
        }) { drawPath(Crown, Color.White) }
    }
}

private fun DrawScope.disc(
    aqua: Boolean,
    at: Offset,
    q: Float,
) {
    drawCircle(if (aqua) AquaPiece else PurplePiece, q * .41f, at)
    drawCircle(if (aqua) AquaLine else PurpleLine, q * .25f, at, style = Stroke(q * .059f))
}

/** The Four in a Row frame, seen from its front, with the disc that is about to drop above it */
@Composable
internal fun FourBoard(
    /** How wide one column is. The board is [FOUR_WIDE] by [FOUR_TALL] of these. */
    q: Dp,
    version: Int,
    game: FourRow,
    /** Where the next disc would go, or -1 */
    column: Int,
    line: Set<Int>,
    words: String,
    onTap: (Int) -> Unit,
    modifier: Modifier = Modifier,
) {
    val tap by rememberUpdatedState(onTap)
    Box(
        modifier
            .size(q * FOUR_WIDE, q * FOUR_TALL)
            .semantics { contentDescription = words }
            .pointerInput(Unit) {
                detectTapGestures { at ->
                    val one = size.width / FOUR_WIDE
                    tap(((at.x - one * FOUR_EDGE) / one).toInt().coerceIn(0, FourRow.COLS - 1))
                }
            },
    ) {
        Canvas(Modifier.fillMaxSize().graphicsLayer()) {
            redrawOn(version)
            val one = size.width / FOUR_WIDE
            val top = one * FOUR_DROP

            fun spot(
                r: Int,
                c: Int,
            ) = Offset(one * (FOUR_EDGE + c + .5f), top + one * (.09f + r + .5f))
            val frame =
                Path().apply {
                    fillType = PathFillType.EvenOdd
                    addRoundRect(RoundRect(Rect(Offset(0f, top), Size(size.width, size.height - top)), CornerRadius(one * .26f)))
                    for (r in 0 until FourRow.ROWS) for (c in 0 until FourRow.COLS) addOval(Rect(spot(r, c), one * .4f))
                }
            for (i in game.cells.indices) {
                val who = game.cells[i]
                if (who != 0) disc(who == 1, spot(i / FourRow.COLS, i % FourRow.COLS), one)
            }
            drawPath(frame, Brush.horizontalGradient(listOf(Color(0xFF3D2F9C), Color(0xFF27549F))))
            line.forEach { i ->
                drawCircle(BenflixColors.Text, one * .41f, spot(i / FourRow.COLS, i % FourRow.COLS), style = Stroke(one * .07f))
            }
        }
        Canvas(Modifier.fillMaxSize().graphicsLayer()) {
            redrawOn(version)
            if (column < 0) return@Canvas
            val one = size.width / FOUR_WIDE
            val x = one * (FOUR_EDGE + column + .5f)
            val aqua = game.turn == 1
            drawCircle(if (aqua) AquaPiece else PurplePiece, one * .38f, Offset(x, one * .39f))
            drawCircle(if (aqua) AquaLine else PurpleLine, one * .235f, Offset(x, one * .39f), style = Stroke(one * .059f))
            val lands = game.landing(column)
            if (lands >= 0) {
                val dash = one * .088f
                drawCircle(
                    if (aqua) AquaPiece else PurplePiece,
                    one * .38f,
                    Offset(x, one * (FOUR_DROP + .09f + lands + .5f)),
                    style = Stroke(one * .044f, pathEffect = PathEffect.dashPathEffect(floatArrayOf(dash, dash))),
                )
            }
        }
    }
}

/** The frame's edge, and the room over it for the next disc, counted in columns */
private const val FOUR_EDGE = .118f
private const val FOUR_DROP = .84f
internal const val FOUR_WIDE = 7.236f
internal const val FOUR_TALL = 7.02f
