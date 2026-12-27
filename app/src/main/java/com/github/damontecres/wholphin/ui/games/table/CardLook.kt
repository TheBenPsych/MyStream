package com.github.damontecres.wholphin.ui.games.table

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.graphics.vector.PathParser
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.text
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.tv.material3.Text
import com.github.damontecres.wholphin.ui.games.party.FiveLines
import com.github.damontecres.wholphin.ui.theme.BenflixColors
import com.github.damontecres.wholphin.ui.theme.Glowfin

/*
 * How playing cards look in every card game (Ben 2026-12-26): off-white with the suits drawn as shapes, and the logo's
 * five lines on the back.
 */

private val CardWhite = Color(0xFFF4F5F9)
private val CardGrey = Color(0xFF6D7080)
private val CardRed = Color(0xFFDC2F5B)
private val CardInk = Color(0xFF14172B)
private val BackEdge = Color(0xFF20265E)
private val BackInside = Color(0xFF161A44)

/** The dark oval the cards in the middle lie on */
internal val TableTop = Color(0xFF121629)
internal val TableRim = Color(0xFF262C4D)

/** Clubs, diamonds, hearts and spades, each drawn around the middle and about 1 tall both ways */
private val SuitShapes: List<Path> by lazy {
    listOf(
        "M-.34 .95C-.18 .82 -.09 .62 -.07 .34C-.22 .62 -.98 .62 -.94 .02C-.9 -.4 -.55 -.42 -.36 -.32" +
            "C-.62 -.95 .62 -.95 .36 -.32C.55 -.42 .9 -.4 .94 .02C.98 .62 .22 .62 .07 .34C.09 .62 .18 .82 .34 .95Z",
        "M0 -1L.72 0L0 1L-.72 0Z",
        "M0 .9C-1.25 .05 -1 -.95 -.45 -.95C-.15 -.95 0 -.7 0 -.5C0 -.7 .15 -.95 .45 -.95C1 -.95 1.25 .05 0 .9Z",
        "M0 -1C1.2 -.1 1.05 .62 .52 .62C.28 .62 .12 .5 .07 .36C.09 .66 .2 .86 .36 .95L-.36 .95" +
            "C-.2 .86 -.09 .66 -.07 .36C-.12 .5 -.28 .62 -.52 .62C-1.05 .62 -1.2 -.1 0 -1Z",
    ).map { PathParser().parsePathString(it).toPath() }
}

private fun DrawScope.suit(
    suit: Int,
    x: Float,
    y: Float,
    size: Float,
    color: Color,
) = withTransform({
    translate(x, y)
    scale(size, size, Offset.Zero)
}) { drawPath(SuitShapes[suit], color) }

/** A suit by itself. Clubs and spades are light here, because it lies on the dark page. */
@Composable
internal fun SuitMark(
    suit: Int,
    size: Dp,
    modifier: Modifier = Modifier,
    color: Color = if (suit == 1 || suit == 2) CardRed else CardWhite,
) {
    Canvas(modifier.size(size)) { suit(suit, this.size.width / 2, this.size.height / 2, this.size.width * .46f, color) }
}

/** The five lines of the logo, opening up from the bottom left corner */
private fun DrawScope.cardBack(corner: Float) {
    val w = size.width
    val h = size.height
    drawRoundRect(BackEdge, cornerRadius = CornerRadius(corner))
    drawRoundRect(BackInside, Offset(w * .07f, w * .07f), Size(w * .86f, h - w * .14f), CornerRadius(corner * .7f))
    val path = Path()
    FiveLines.forEachIndexed { i, light ->
        val end = Offset(w * .8f, h * (.17f + .115f * i))
        val out = Offset(w * .34f, h * (.72f - .02f * i))
        val into = Offset(w * .42f, h * (.3f + .09f * i))
        val half = w * .04f
        path.rewind()
        path.moveTo(w * .2f, h * .82f)
        path.cubicTo(out.x, out.y, into.x, into.y - half * .5f, end.x, end.y - half)
        path.lineTo(end.x, end.y + half)
        path.cubicTo(into.x + half * .5f, into.y + half * .5f, out.x + half * .3f, out.y + half * .3f, w * .2f, h * .82f)
        path.close()
        drawPath(path, light)
    }
}

/**
 * One playing card, face up or down (null [card] draws an empty spot).
 *
 * @param picked it is in your hand now, or it goes with the ones you picked: a white line around it
 * @param cursor the remote is on it: a line in aqua around it
 * @param dim it can't be played now. It turns grey and not see-through, so cards in a fan don't shine through each other
 * @param tight the suit goes under the number, so it still shows when the next card covers most of this one
 */
@Composable
internal fun PlayingCard(
    card: Card?,
    faceUp: Boolean,
    width: Dp,
    modifier: Modifier = Modifier,
    picked: Boolean = false,
    cursor: Boolean = false,
    dim: Boolean = false,
    tight: Boolean = false,
) {
    val corner = width * .11f
    val ring =
        when {
            cursor -> Glowfin.Aqua
            picked -> CardWhite
            else -> null
        }
    val words = if (card != null && faceUp) card.label else null
    Box(
        modifier
            .size(width, width * 1.4f)
            .clearAndSetSemantics {
                if (words != null) {
                    contentDescription = card?.spoken.orEmpty()
                    text = AnnotatedString(words)
                }
            },
    ) {
        Canvas(Modifier.fillMaxSize()) {
            val w = size.width
            val h = size.height
            val r = corner.toPx()
            when {
                card == null -> {
                    drawRoundRect(
                        BenflixColors.Line,
                        Offset(1.dp.toPx(), 1.dp.toPx()),
                        Size(w - 2.dp.toPx(), h - 2.dp.toPx()),
                        CornerRadius(r),
                        Stroke(2.dp.toPx()),
                    )
                }

                !faceUp -> {
                    cardBack(r)
                    drawRoundRect(Color.Black.copy(alpha = .4f), cornerRadius = CornerRadius(r), style = Stroke(1.dp.toPx()))
                }

                else -> {
                    val ink = inkOf(card, dim)
                    drawRoundRect(if (dim) CardGrey else CardWhite, cornerRadius = CornerRadius(r))
                    drawRoundRect(Color.Black.copy(alpha = .45f), cornerRadius = CornerRadius(r), style = Stroke(1.dp.toPx()))
                    if (tight) {
                        suit(card.suit, w * .21f, w * .54f, w * .1f, ink)
                    } else {
                        suit(card.suit, w * (if (card.rank == 10) .64f else .49f), w * .25f, w * .095f, ink)
                    }
                    suit(card.suit, w * .5f, h * .65f, w * .27f, ink)
                }
            }
            if (ring != null) {
                val out = 3.5f.dp.toPx()
                drawRoundRect(
                    ring,
                    Offset(-out, -out),
                    Size(w + out * 2, h + out * 2),
                    CornerRadius(r + out),
                    Stroke(3.dp.toPx()),
                )
            }
        }
        if (card != null && faceUp) {
            val size = with(LocalDensity.current) { (width * .34f).toSp() }
            Text(
                card.rankName,
                fontSize = size,
                lineHeight = size,
                letterSpacing = if (card.rank == 10) (-.05f).em else (-.02f).em,
                fontWeight = FontWeight.SemiBold,
                color = inkOf(card, dim),
                maxLines = 1,
                softWrap = false,
                modifier = Modifier.offset(x = width * .09f, y = width * .07f),
            )
        }
    }
}

private fun inkOf(
    card: Card,
    dim: Boolean,
): Color =
    when {
        dim && card.red -> Color(0xFF5D1029)
        dim -> Color(0xFF1C1F33)
        card.red -> CardRed
        else -> CardInk
    }

/** Where every card of a hand goes when they lie next to each other, or over each other when there are many */
internal data class HandSpots(
    val card: Dp,
    val step: Dp,
    val start: Dp,
) {
    /** So little shows of each card that the suit has to go under the number */
    val tight: Boolean get() = step < card * .62f

    fun x(i: Int): Dp = start + step * i

    companion object {
        fun of(
            cards: Int,
            wide: Dp,
            card: Dp,
            gap: Dp = 12.dp,
        ): HandSpots {
            val between = (cards - 1).coerceAtLeast(1)
            val step = minOf(card + gap, (wide - card) / between)
            val all = step * (cards - 1).coerceAtLeast(0) + card
            return HandSpots(card, step, (wide - all) / 2)
        }
    }
}

/** Remembers [HandSpots] while the hand is as big as it was */
@Composable
internal fun rememberHandSpots(
    cards: Int,
    wide: Dp,
    card: Dp,
): HandSpots = remember(cards, wide, card) { HandSpots.of(cards, wide, card) }
