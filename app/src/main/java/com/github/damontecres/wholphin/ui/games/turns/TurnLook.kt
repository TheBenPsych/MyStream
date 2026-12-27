package com.github.damontecres.wholphin.ui.games.turns

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.tv.material3.Text
import com.github.damontecres.wholphin.ui.games.table.TableButton
import com.github.damontecres.wholphin.ui.setup.ProfilePicture
import com.github.damontecres.wholphin.ui.setup.ProfilePictureImage
import com.github.damontecres.wholphin.ui.theme.BenflixColors
import com.github.damontecres.wholphin.ui.theme.BenflixType
import com.github.damontecres.wholphin.ui.tryRequestFocus

/** Every player has a light of their own, along the logo's lines */
private val SeatColours =
    listOf(
        Color(0xFF5EEAD4),
        Color(0xFF45CDEE),
        Color(0xFF4DAAF9),
        Color(0xFF6B8CFF),
        Color(0xFF8B7CF8),
        Color(0xFFA56BF5),
        Color(0xFFC264F2),
        Color(0xFFE077D8),
    )

fun turnColour(seat: Int): Color = SeatColours[seat.coerceAtLeast(0) % SeatColours.size]

/**
 * A player's round picture in their light. [lit] = false: without it, and [dim] too (not playing, or out of the game).
 * A player who only waits for their turn has no light and isn't dim.
 */
@Composable
fun TurnFace(
    player: TurnPlayer,
    seat: Int,
    size: Dp,
    modifier: Modifier = Modifier,
    lit: Boolean = true,
    dim: Boolean = !lit,
) {
    val picture =
        remember(player.picture) {
            ProfilePicture.entries.firstOrNull { it.number == player.picture } ?: ProfilePicture.entries.first()
        }
    val ring = if (size < 60.dp) 2.dp else 4.dp
    Box(
        modifier
            .size(size)
            .border(ring, if (lit) turnColour(seat) else BenflixColors.Line, CircleShape)
            .padding(ring + 1.dp),
    ) {
        ProfilePictureImage(picture, contentDescription = null, modifier = Modifier.fillMaxSize(), alpha = if (dim) .45f else 1f)
    }
}

/** "Theo's turn" with their picture, for a corner of a game */
@Composable
fun TurnBadge(
    player: TurnPlayer,
    seat: Int,
    modifier: Modifier = Modifier,
    words: String = "${player.name}'s turn",
    size: Dp = 40.dp,
) {
    Row(
        horizontalArrangement = Arrangement.spacedBy(10.dp),
        verticalAlignment = Alignment.CenterVertically,
        modifier = modifier,
    ) {
        Text(
            words,
            fontSize = BenflixType.rowName,
            fontWeight = FontWeight.SemiBold,
            color = BenflixColors.Text,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f, fill = false),
        )
        TurnFace(player, seat, size)
    }
}

/** The line over a game that is played in turns: its name, how far it is, and whose turn it is */
@Composable
fun TurnHeader(
    title: String,
    player: TurnPlayer?,
    seat: Int,
    modifier: Modifier = Modifier,
    note: String? = null,
) {
    Row(
        horizontalArrangement = Arrangement.spacedBy(16.dp),
        verticalAlignment = Alignment.CenterVertically,
        modifier = modifier.fillMaxWidth(),
    ) {
        Column(Modifier.weight(1f)) {
            Text(
                title,
                fontSize = BenflixType.rowName,
                fontWeight = FontWeight.SemiBold,
                color = BenflixColors.Text,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
            if (note != null) Text(note, fontSize = BenflixType.small, color = BenflixColors.Soft)
        }
        if (player != null) TurnBadge(player, seat, Modifier.weight(1f, fill = false))
    }
}

/**
 * A whole screen that says whose turn it is, for when a turn starts with something to know first. It never asks to
 * hand the remote over (Ben 2026-12-26: "just state it's their turn"): anyone may press [button].
 */
@Composable
fun TurnCard(
    player: TurnPlayer,
    seat: Int,
    line: String,
    button: String,
    onGo: () -> Unit,
    modifier: Modifier = Modifier,
    kicker: String? = null,
) {
    val first = remember { FocusRequester() }
    LaunchedEffect(player.key, kicker) { first.tryRequestFocus() }
    val light = turnColour(seat)
    BoxWithConstraints(modifier.fillMaxSize()) {
        val wide = maxWidth > maxHeight
        val face = if (wide) minOf(maxHeight * .44f, maxWidth * .27f) else minOf(maxWidth * .46f, maxHeight * .26f)
        Canvas(Modifier.fillMaxSize()) {
            // The player's line of light comes in from the bottom edge and ends behind their picture
            val end =
                if (wide) {
                    Offset(size.width - 72.dp.toPx() - face.toPx() / 2, size.height / 2)
                } else {
                    Offset(
                        size.width / 2,
                        40.dp.toPx() + face.toPx() / 2,
                    )
                }
            // On a phone the line stays above the words, which start 32 dp under the picture
            val start = if (wide) Offset(size.width * .54f, size.height) else Offset(0f, end.y + face.toPx() / 2 + 14.dp.toPx())
            val half = face.toPx() * .09f
            val path =
                Path().apply {
                    moveTo(start.x, start.y)
                    cubicTo(
                        start.x + (end.x - start.x) * .55f,
                        start.y,
                        start.x + (end.x - start.x) * .4f,
                        end.y - half,
                        end.x,
                        end.y - half,
                    )
                    lineTo(end.x, end.y + half)
                    cubicTo(
                        start.x + (end.x - start.x) * .5f,
                        end.y + half,
                        start.x + (end.x - start.x) * .62f,
                        start.y,
                        start.x + 8.dp.toPx(),
                        start.y,
                    )
                    close()
                }
            drawPath(path, Brush.linearGradient(listOf(light.copy(alpha = .3f), light), start, end))
        }
        val words = @Composable {
            Column(
                verticalArrangement = Arrangement.spacedBy(14.dp),
                horizontalAlignment = if (wide) Alignment.Start else Alignment.CenterHorizontally,
            ) {
                if (kicker != null) Text(kicker, fontSize = BenflixType.rowName, color = BenflixColors.Soft)
                Text(
                    "${player.name}'s turn",
                    fontSize = BenflixType.hero,
                    lineHeight = BenflixType.hero * 1.15f,
                    fontWeight = FontWeight.SemiBold,
                    color = BenflixColors.Text,
                )
                Text(line, fontSize = BenflixType.rowName, lineHeight = BenflixType.rowName * 1.35f, color = BenflixColors.Text)
                TableButton(button, onGo, primary = true, modifier = Modifier.padding(top = 10.dp).focusRequester(first))
            }
        }
        if (wide) {
            Row(
                horizontalArrangement = Arrangement.spacedBy(48.dp),
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.fillMaxSize().padding(start = 56.dp, end = 72.dp),
            ) {
                Box(Modifier.weight(1f)) { words() }
                TurnFace(player, seat, face)
            }
        } else {
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(32.dp),
                modifier = Modifier.fillMaxSize().padding(horizontal = 24.dp, vertical = 40.dp),
            ) {
                TurnFace(player, seat, face)
                words()
            }
        }
    }
}
