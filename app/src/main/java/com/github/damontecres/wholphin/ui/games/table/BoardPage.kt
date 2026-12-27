package com.github.damontecres.wholphin.ui.games.table

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.github.damontecres.wholphin.ui.games.look.EndPlace
import com.github.damontecres.wholphin.ui.games.look.GamePhone
import com.github.damontecres.wholphin.ui.games.look.GameStage
import com.github.damontecres.wholphin.ui.games.look.PhoneHead
import com.github.damontecres.wholphin.ui.games.look.SIDE
import com.github.damontecres.wholphin.ui.games.look.WinnerPage
import com.github.damontecres.wholphin.ui.games.look.WordButton
import com.github.damontecres.wholphin.ui.games.look.at
import com.github.damontecres.wholphin.ui.games.party.Ribbon
import com.github.damontecres.wholphin.ui.games.party.Words
import com.github.damontecres.wholphin.ui.games.turns.TurnFace
import com.github.damontecres.wholphin.ui.games.turns.TurnPlayer
import com.github.damontecres.wholphin.ui.games.turns.WhoIsPlaying
import com.github.damontecres.wholphin.ui.games.turns.turnColour
import com.github.damontecres.wholphin.ui.setup.ProfilePicture
import com.github.damontecres.wholphin.ui.theme.BenflixColors
import com.github.damontecres.wholphin.ui.touch.rememberIsTv
import com.github.damontecres.wholphin.ui.tryRequestFocus

/** What to do after a game: the same players again, other players, or out of it */
internal class GameWays(
    val again: () -> Unit,
    val change: () -> Unit,
    val leave: () -> Unit,
)

/** Who's at a board for two. One person plays against Glowfin. */
@Composable
internal fun BoardPlayers(
    game: TableGame,
    onStart: (TableSeats) -> Unit,
    onLeave: () -> Unit,
) {
    var level by rememberSaveable { mutableIntStateOf(2) }
    WhoIsPlaying(
        title = game.title,
        least = 1,
        most = 2,
        onStart = { onStart(TableSeats(people = it.size, glowfin = 2 - it.size, level = level, names = it)) },
        onLeave = onLeave,
    ) { people ->
        if (people < 2) {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                TableLine("You play against Glowfin. How good should it be?")
                LevelRow(level) { level = it }
            }
        }
    }
}

/** The people in the order they picked, then Glowfin's players */
internal fun TableSeats.everyone(): List<TurnPlayer> =
    names +
        List(glowfin) { i ->
            TurnPlayer("glowfin:$i", if (glowfin == 1) "Glowfin" else "Glowfin ${i + 1}", ProfilePicture.ROBOT.number)
        }

/** The two lights of a board for two, the same as its pieces: aqua goes first, and purple sits across from it */
private val BoardLights = listOf(0, 5)

/** What a page for a board for two shows beside the board */
internal class BoardView(
    val title: String,
    val players: List<TurnPlayer>,
    /** 0 or 1, or -1 when the game is over */
    val turn: Int,
    /** The first player is a person at this screen, the second may be Glowfin */
    val glowfin: Boolean,
    /** A line under each name */
    val notes: List<String>,
    /** What just happened, or what to do now */
    val message: String,
) {
    fun words(seat: Int): String {
        val name = players[seat].name
        return when {
            seat != turn -> name
            seat == 1 && glowfin -> "$name is thinking"
            else -> "$name, it's your turn"
        }
    }
}

/**
 * The page of a board for two. On a TV (or a phone on its side) the players are on the left, and a line of light runs
 * from whoever's turn it is to the board. On a phone the players are above and under the board.
 *
 * @param left where the board starts on the TV, and [top]
 */
@Composable
internal fun BoardPage(
    view: BoardView,
    active: Boolean,
    onMove: (dx: Int, dy: Int) -> Unit,
    onOk: () -> Unit,
    onBackMove: (() -> Unit)?,
    onMenu: () -> Unit,
    left: Int,
    top: Int,
    board: @Composable (wide: Dp) -> Unit,
) {
    val focus = remember { FocusRequester() }
    LaunchedEffect(active) { if (active) focus.tryRequestFocus() }
    BoxWithConstraints(Modifier.fillMaxSize().background(BenflixColors.PlainPage).tableKeys(focus, onMove, onOk)) {
        if (maxWidth > maxHeight) {
            GameStage {
                if (view.turn >= 0) TurnLight(view.turn, left)
                Words(view.title, 18.sp, weight = FontWeight.SemiBold, lines = 1, modifier = Modifier.at(SIDE, 28))
                BoardSeat(view, 1, 60.dp, Modifier.at(SIDE, 96).width((left - SIDE - 20).dp))
                Words(view.message, 16.sp, color = BenflixColors.Soft, lines = 3, modifier = Modifier.at(SIDE, 236).width(300.dp))
                BoardSeat(view, 0, 60.dp, Modifier.at(SIDE, 404).width((left - SIDE - 20).dp))
                Box(Modifier.at(left, top)) { board((STAGE_RIGHT - left).dp) }
            }
        } else {
            GamePhone {
                PhoneHead(view.title, null)
                BoardSeat(view, 1, 52.dp, Modifier.fillMaxWidth())
                Words(view.message, 16.sp, color = BenflixColors.Soft, lines = 2, modifier = Modifier.height(46.dp))
                BoxWithConstraints(Modifier.fillMaxWidth()) { board(maxWidth) }
                BoardSeat(view, 0, 52.dp, Modifier.fillMaxWidth())
                Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    WordButton("Take back", { onBackMove?.invoke() }, Modifier.weight(1f).height(52.dp), enabled = onBackMove != null)
                    WordButton("Menu", onMenu, Modifier.weight(1f).height(52.dp))
                }
            }
        }
    }
}

/** Boards end here on the TV, as far from the edge as the words are on the left */
private const val STAGE_RIGHT = 912

@Composable
private fun TurnLight(
    turn: Int,
    left: Int,
) {
    val light = turnColour(BoardLights[turn])
    // Under the name of whoever's turn it is, and up into the board
    val y = if (turn == 0) 0f else -308f
    Box(
        Modifier.fillMaxSize().drawWithCache {
            fun at(
                x: Float,
                down: Float,
            ) = Offset(x, down + y) * density
            val end = left + 2f
            val ribbon = Ribbon(at(104f, 452f), at(190f, 506f), at(end - 102f, 500f), at(end, 402f), 26f * density, 0, light)
            onDrawBehind { ribbon.draw(this) }
        },
    )
}

@Composable
private fun BoardSeat(
    view: BoardView,
    seat: Int,
    size: Dp,
    modifier: Modifier,
) {
    Row(
        horizontalArrangement = Arrangement.spacedBy(14.dp),
        verticalAlignment = Alignment.CenterVertically,
        modifier = modifier,
    ) {
        TurnFace(view.players[seat], BoardLights[seat], size, lit = view.turn == seat, dim = false)
        Column {
            Words(view.words(seat), 20.sp, weight = FontWeight.SemiBold, lines = 1)
            Words(view.notes[seat], 15.sp, color = BenflixColors.Muted, lines = 1)
        }
    }
}

/** Who won at a board for two. [winner] is 0, 1 or, for a draw, -1. */
@Composable
internal fun BoardOver(
    title: String,
    players: List<TurnPlayer>,
    winner: Int,
    notes: List<String>,
    ways: GameWays,
) {
    WinnerPage(
        title = title,
        isTv = rememberIsTv(),
        places = players.mapIndexed { i, p -> EndPlace(p, BoardLights[i], if (winner < 0 || winner == i) 2 else 1, notes[i]) },
        buttons = listOf("Play again" to ways.again, "Change players" to ways.change, "Leave" to ways.leave),
        headline = if (winner < 0) "It's a draw" else "${players[winner].name} wins!",
    )
}

/** How long the last move stays on the board before the winner's page */
internal const val LAST_MOVE_MS = 2_400L
