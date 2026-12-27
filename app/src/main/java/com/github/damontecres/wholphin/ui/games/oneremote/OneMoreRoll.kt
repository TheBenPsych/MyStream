package com.github.damontecres.wholphin.ui.games.oneremote

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.tv.material3.Text
import com.github.damontecres.wholphin.ui.games.table.TableGame
import com.github.damontecres.wholphin.ui.games.table.TableMenu
import com.github.damontecres.wholphin.ui.games.table.TableSeats
import com.github.damontecres.wholphin.ui.games.turns.TurnHeader
import com.github.damontecres.wholphin.ui.theme.BenflixColors
import com.github.damontecres.wholphin.ui.theme.BenflixType
import com.github.damontecres.wholphin.ui.tryRequestFocus
import kotlinx.coroutines.delay
import kotlin.random.Random

private val DieWhite = Color(0xFFF3F5F9)
private val DieInk = Color(0xFF0B0D12)
private val DieRed = Color(0xFFFF5A4D)
private val DieDim = Color(0xFF2A303D)
private val DieDimInk = Color(0xFF8D96A8)

/** Pips from the middle, in steps of a quarter die */
private val Pips =
    listOf(
        listOf(0 to 0),
        listOf(-1 to -1, 1 to 1),
        listOf(-1 to -1, 0 to 0, 1 to 1),
        listOf(-1 to -1, 1 to -1, -1 to 1, 1 to 1),
        listOf(-1 to -1, 1 to -1, 0 to 0, -1 to 1, 1 to 1),
        listOf(-1 to -1, 1 to -1, -1 to 0, 1 to 0, -1 to 1, 1 to 1),
    )

@Composable
private fun RollDie(
    value: Int,
    size: Dp,
    paper: Color,
    ink: Color,
) {
    Canvas(Modifier.size(size)) {
        val side = this.size.width
        drawRoundRect(paper, cornerRadius = CornerRadius(side * .2f))
        Pips[(value - 1).coerceIn(0, 5)].forEach { (x, y) ->
            drawCircle(ink, side * .092f, Offset(side * (.5f + x * .27f), side * (.5f + y * .27f)))
        }
    }
}

/** One more roll (Ben 2026-12-26: "Might be good on table top"): keep rolling for more, or stop and keep it */
@Composable
internal fun OneMoreRollGame(
    seats: TableSeats,
    again: () -> Unit,
    leave: () -> Unit,
) {
    val names = seats.names
    val game = remember { RollGame(names.size) }
    var version by remember { mutableIntStateOf(0) }
    // Faces that tumble by before the real ones show
    var tumbling by remember { mutableStateOf<List<Int>?>(null) }
    var rolls by remember { mutableIntStateOf(0) }
    val first = remember { FocusRequester() }

    LaunchedEffect(rolls) {
        if (rolls == 0) return@LaunchedEffect
        repeat(5) {
            tumbling = List(2) { Random.nextInt(1, 7) }
            delay(75)
        }
        game.roll()
        tumbling = null
        version++
    }

    OneRemotePage(TableGame.ONE_MORE_ROLL.title, version, game.winner != null, again, leave) { menu, wide ->
        val turnNow = remember(version) { listOf(game.at, game.lost, game.winner) }
        val lost = remember(version) { game.lost }
        val turn = remember(version) { game.turn }
        val settled = rememberSettled(turnNow)
        LaunchedEffect(menu, turnNow) { if (!menu && game.winner == null) first.tryRequestFocus() }
        val player = names[game.at]
        val nextPlayer = names[(game.at + 1) % names.size]
        val die = if (wide) minOf(maxHeight * .27f, 150.dp) else minOf(maxWidth * .3f, 130.dp)
        val dice = @Composable {
            Row(horizontalArrangement = Arrangement.spacedBy(die * .16f)) {
                (tumbling ?: game.dice).forEach { face ->
                    when {
                        lost == null || tumbling != null -> RollDie(face, die, DieWhite, DieInk)
                        face == 1 -> RollDie(face, die, DieRed, Color.White)
                        else -> RollDie(face, die, DieDim, DieDimInk)
                    }
                }
            }
        }
        val score = @Composable {
            Column {
                if (lost != null) {
                    Text("Oh no!", fontSize = 48.sp, lineHeight = 56.sp, fontWeight = FontWeight.SemiBold, color = BenflixColors.Text)
                    Text(
                        if (lost ==
                            0
                        ) {
                            "${player.name} rolled a one straight away."
                        } else {
                            "${player.name} rolled a one and lost $lost points."
                        },
                        fontSize = BenflixType.rowName,
                        lineHeight = BenflixType.rowName * 1.35f,
                        color = BenflixColors.Text,
                    )
                } else {
                    Text("This turn", fontSize = BenflixType.rowName, color = BenflixColors.Soft)
                    Text("$turn", fontSize = 88.sp, lineHeight = 96.sp, fontWeight = FontWeight.SemiBold, color = BenflixColors.Text)
                }
            }
        }
        Column(
            verticalArrangement = Arrangement.spacedBy(if (wide) 18.dp else 24.dp),
            modifier = Modifier.fillMaxSize().padding(pagePadding(wide)),
        ) {
            TurnHeader(
                TableGame.ONE_MORE_ROLL.title,
                player,
                game.at,
                note = "First to ${game.goal} points wins",
            )
            Spacer(Modifier.weight(.6f))
            if (wide) {
                Row(
                    horizontalArrangement = Arrangement.spacedBy(48.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    dice()
                    score()
                }
            } else {
                dice()
                score()
            }
            Spacer(Modifier.weight(1f))
            Choices(
                wide,
                when {
                    lost != null -> listOf("${nextPlayer.name} is next")
                    turn == 0 -> listOf("Roll")
                    else -> listOf("Roll again", "Stop and keep $turn")
                },
                onPick = { choice ->
                    if (tumbling == null && !menu && settled) {
                        when {
                            game.lost != null -> game.next()
                            choice == 0 -> rolls++
                            else -> game.keep()
                        }
                        version++
                    }
                },
                first = Modifier.focusRequester(first),
            )
            Everybody(names, game.at, { "${game.totals[it]} points" })
        }
        game.winner?.let { winner ->
            TableMenu(
                "${names[winner].name} wins!",
                names.indices.sortedByDescending { game.totals[it] }.map { "${names[it].name}: ${game.totals[it]}" },
                listOf("Play again" to again, "Leave" to leave),
            )
        }
    }
}
