package com.github.damontecres.wholphin.ui.main

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.tv.material3.Text
import com.github.damontecres.wholphin.ui.theme.BenflixColors
import com.github.damontecres.wholphin.ui.theme.BenflixType

private data class RemoteLabel(
    val y: Int,
    val left: Boolean,
    val button: String,
    val does: String,
)

/** What each button does everywhere but in a video ([com.github.damontecres.wholphin.ui.nav.RemoteShortcuts]) */
private val LABELS =
    listOf(
        RemoteLabel(40, false, "Search", "Press it again there to talk"),
        RemoteLabel(98, true, "OK", "Opens what's lit"),
        RemoteLabel(98, false, "Hold OK on a cover", "Its short menu"),
        RemoteLabel(162, true, "Back", "One page back"),
        RemoteLabel(162, false, "Hold Back", "Goes Home from anywhere"),
        RemoteLabel(208, true, "Play on a cover", "Starts it right away"),
        RemoteLabel(208, false, "Forward and Rewind", "Jump 7 covers along"),
        RemoteLabel(264, false, "Channel up and down", "Jump a screen of rows"),
    )

/**
 * Easier to use e8 (Ben 2026-12-26): a drawing of the remote with what each button does, at the top of How to use
 * Glowfin on TVs. The shortcuts all worked already, but nothing in Glowfin said so.
 */
@Composable
fun RemotePicture(modifier: Modifier = Modifier) {
    val body = BenflixColors.Panel
    val key = BenflixColors.Raised
    val ink = BenflixColors.Text
    val line = BenflixColors.Muted
    Box(modifier.size(WIDTH.dp, HEIGHT.dp)) {
        Canvas(Modifier.size(WIDTH.dp, HEIGHT.dp)) {
            val at = { x: Float, y: Float -> Offset(x.dp.toPx(), y.dp.toPx()) }
            LABELS.forEach { label ->
                val y = label.y.toFloat()
                val from = if (label.left) MID - 42f else MID + 42f
                val to = if (label.left) MID - REACH else MID + REACH
                drawLine(line, at(from, y), at(to, y), 1.dp.toPx())
            }
            drawRoundRect(
                body,
                topLeft = at(MID - 42f, 8f),
                size = Size(84.dp.toPx(), (HEIGHT - 16).dp.toPx()),
                cornerRadius = CornerRadius(30.dp.toPx()),
            )
            // Search
            drawCircle(key, 14.dp.toPx(), at(MID, 40f))
            drawCircle(ink, 4.5.dp.toPx(), at(MID - 1f, 39f), style = Stroke(1.5.dp.toPx()))
            stroke(ink, at(MID + 2.5f, 42.5f), at(MID + 6f, 46f))
            // The ring with OK in the middle
            drawCircle(key, 34.dp.toPx(), at(MID, 98f))
            drawCircle(ink, 14.dp.toPx(), at(MID, 98f))
            // Back
            drawCircle(key, 14.dp.toPx(), at(MID, 162f))
            stroke(ink, at(MID - 5f, 162f), at(MID + 6f, 162f))
            stroke(ink, at(MID - 5f, 162f), at(MID - 1f, 158f))
            stroke(ink, at(MID - 5f, 162f), at(MID - 1f, 166f))
            // Rewind, Play, Forward
            listOf(-25f, 0f, 25f).forEach { x -> drawCircle(key, 11.dp.toPx(), at(MID + x, 208f)) }
            stroke(ink, at(MID - 23f, 204f), at(MID - 27f, 208f))
            stroke(ink, at(MID - 27f, 208f), at(MID - 23f, 212f))
            stroke(ink, at(MID - 2.5f, 204f), at(MID - 2.5f, 212f))
            stroke(ink, at(MID + 2.5f, 204f), at(MID + 2.5f, 212f))
            stroke(ink, at(MID + 23f, 204f), at(MID + 27f, 208f))
            stroke(ink, at(MID + 27f, 208f), at(MID + 23f, 212f))
            // Channel up and down
            drawRoundRect(
                key,
                topLeft = at(MID - 12f, 236f),
                size = Size(24.dp.toPx(), 56.dp.toPx()),
                cornerRadius = CornerRadius(12.dp.toPx()),
            )
            stroke(ink, at(MID - 4f, 252f), at(MID, 248f))
            stroke(ink, at(MID, 248f), at(MID + 4f, 252f))
            stroke(ink, at(MID - 4f, 276f), at(MID, 280f))
            stroke(ink, at(MID, 280f), at(MID + 4f, 276f))
        }
        LABELS.forEach { label ->
            Column(
                Modifier
                    .offset(x = (if (label.left) 0f else MID + REACH + 8f).dp, y = (label.y - 21).dp)
                    .width((MID - REACH - 8f).dp),
            ) {
                val side = if (label.left) TextAlign.End else TextAlign.Start
                Text(
                    text = label.button,
                    color = BenflixColors.Text,
                    fontSize = BenflixType.body,
                    fontWeight = FontWeight.Medium,
                    textAlign = side,
                    maxLines = 1,
                    modifier = Modifier.width((MID - REACH - 8f).dp),
                )
                Text(
                    text = label.does,
                    color = BenflixColors.Soft,
                    fontSize = BenflixType.small,
                    textAlign = side,
                    maxLines = 1,
                    modifier = Modifier.width((MID - REACH - 8f).dp),
                )
            }
        }
    }
}

private fun DrawScope.stroke(
    color: Color,
    from: Offset,
    to: Offset,
) = drawLine(color, from, to, strokeWidth = 1.7.dp.toPx(), cap = StrokeCap.Round)

private const val WIDTH = 720
private const val HEIGHT = 312

/** The middle of the remote, and how far the lines to the words reach from it (dp) */
private const val MID = 330f
private const val REACH = 76f
