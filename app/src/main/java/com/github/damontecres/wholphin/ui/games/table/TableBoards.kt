package com.github.damontecres.wholphin.ui.games.table

import androidx.activity.compose.BackHandler
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import com.github.damontecres.wholphin.ui.games.KeepGameAwake
import com.github.damontecres.wholphin.ui.touch.rememberIsTv
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext

/**
 * The games keep their pieces in plain objects, not Compose state, and bump a version number after every move.
 * Reading that number here makes this part of the screen redraw after each move.
 */
@Suppress("UNUSED_PARAMETER")
internal fun redrawOn(version: Int) = Unit

/** Runs Glowfin's move off the main thread after a short pause, so there is time to see your own move */
private suspend fun <T> glowfinThinks(work: () -> T): T {
    delay(900)
    return withContext(Dispatchers.Default) { work() }
}

/** Moves the remote's square on an 8 x 8 board */
private fun step(
    sq: Int,
    dx: Int,
    dy: Int,
): Int {
    val r = (sq / 8 + dy).coerceIn(0, 7)
    val c = (sq % 8 + dx).coerceIn(0, 7)
    return r * 8 + c
}

/** A line for both players on the winner's page */
private fun endNotes(
    winner: Int,
    draw: String,
    won: String,
): List<String> =
    List(2) { seat ->
        when (winner) {
            -1 -> draw
            seat -> won
            else -> "Good game"
        }
    }

/** The menu Back opens at a board */
@Composable
private fun BoardMenu(
    game: TableGame,
    ways: GameWays,
    onClose: () -> Unit,
    onBackMove: (() -> Unit)?,
) {
    TableMenu(
        game.title,
        emptyList(),
        listOfNotNull(
            "Keep playing" to onClose,
            onBackMove?.let { back ->
                "Take back a move" to {
                    back()
                    onClose()
                }
            },
            "New game" to ways.again,
            "Change players" to ways.change,
            "Leave" to ways.leave,
        ),
    )
}

// ---------------------------------------------------------------- Checkers

private fun pieces(n: Int): String = if (n == 1) "1 piece left" else "$n pieces left"

@Composable
internal fun CheckersGame(
    seats: TableSeats,
    ways: GameWays,
) {
    val isTv = rememberIsTv()
    val game = remember { Checkers() }
    val history = remember { ArrayList<Checkers>() }
    val players = remember { seats.everyone() }
    var version by remember { mutableIntStateOf(0) }
    var cursor by remember { mutableIntStateOf(5 * 8) }
    var picked by remember { mutableIntStateOf(-1) }
    var last by remember { mutableStateOf<Checkers.Move?>(null) }
    var said by remember { mutableStateOf("${players[0].name} goes first.") }
    var menu by remember { mutableStateOf(false) }
    var ended by remember { mutableStateOf(false) }
    val vs = seats.glowfin > 0
    val moves = remember(version) { game.moves() }
    val result = remember(version) { game.result() }
    val glowfinTurn = vs && game.turn == 2 && result == 0
    KeepGameAwake(!ended, version)

    fun play(m: Checkers.Move) {
        val name = players[game.turn - 1].name
        val before = game.copy()
        history.add(before)
        game.play(m)
        said =
            when {
                game.isKing(m.to) && !before.isKing(m.from) -> "$name has a king. It moves both ways."
                m.jumped.size == 1 -> "$name jumped a piece."
                m.jumped.size > 1 -> "$name jumped ${m.jumped.size} pieces!"
                else -> "$name moved."
            }
        last = m
        picked = -1
        version++
    }

    fun takeBack() {
        // Against Glowfin, back to your own last move
        repeat(if (vs && !glowfinTurn && history.size >= 2) 2 else 1) {
            history.removeLastOrNull()?.let { from ->
                from.board.copyInto(game.board)
                game.turn = from.turn
                game.quiet = from.quiet
            }
        }
        last = null
        picked = -1
        said = "Took a move back."
        version++
    }

    LaunchedEffect(version) {
        if (glowfinTurn) {
            val m = glowfinThinks { game.copy().bestMove(seats.level) }
            if (m != null) play(m)
        } else if (result != 0) {
            delay(LAST_MOVE_MS)
            menu = false
            ended = true
        }
    }

    fun act(sq: Int) {
        if (glowfinTurn || result != 0) return
        cursor = sq
        if (moves.any { it.from == sq }) {
            picked = if (picked == sq) -1 else sq
        } else if (picked >= 0) {
            val m = moves.firstOrNull { it.from == picked && it.to == sq }
            if (m != null) play(m) else picked = -1
        }
    }

    if (ended) {
        BoardOver(
            "Checkers",
            players,
            winner = if (result == 3) -1 else result - 1,
            notes = if (result == 3) List(2) { "No jumps for a long time" } else List(2) { pieces(game.count(it + 1)) },
            ways = ways,
        )
        return
    }
    BackHandler(enabled = !menu) { menu = true }
    redrawOn(version)
    val mustJump = !glowfinTurn && result == 0 && moves.any { it.jumped.isNotEmpty() }
    BoardPage(
        BoardView(
            "Checkers",
            players,
            turn = if (result == 0) game.turn - 1 else -1,
            glowfin = vs,
            notes = List(2) { pieces(game.count(it + 1)) },
            message =
                when {
                    result == 0 && picked >= 0 -> "Pick where it goes. The dots show you."
                    mustJump -> "$said ${players[game.turn - 1].name} can jump, so that's the move."
                    else -> said
                },
        ),
        active = !menu,
        onMove = { dx, dy -> cursor = step(cursor, dx, dy) },
        onOk = { act(cursor) },
        onBackMove = if (history.isEmpty() || glowfinTurn) null else ::takeBack,
        onMenu = { menu = true },
        left = 432,
        top = 30,
    ) { wide ->
        SquareBoard(
            wide / 8,
            version,
            BoardMarks(
                last = last?.path?.toSet().orEmpty(),
                goes = moves.filter { it.from == picked }.map { it.to }.toSet(),
                picked = picked,
                cursor = if (isTv && result == 0) cursor else -1,
            ),
            words = "Checkers board",
            onTap = ::act,
        ) { sq, side ->
            if (game.board[sq] != 0) checkersPiece(aqua = game.board[sq] > 0, king = game.isKing(sq), side = side)
        }
    }
    if (menu) BoardMenu(TableGame.CHECKERS, ways, { menu = false }, if (history.isEmpty() || glowfinTurn) null else ::takeBack)
}

// ---------------------------------------------------------------- Chess

private val CHESS_NAMES = listOf("", "pawn", "knight", "bishop", "rook", "queen", "king")

@Composable
internal fun ChessGame(
    seats: TableSeats,
    ways: GameWays,
) {
    val isTv = rememberIsTv()
    val game = remember { Chess() }
    val players = remember { seats.everyone() }
    var version by remember { mutableIntStateOf(0) }
    var cursor by remember { mutableIntStateOf(6 * 8 + 4) }
    var picked by remember { mutableIntStateOf(-1) }
    var said by remember { mutableStateOf("${players[0].name} plays white and goes first.") }
    var menu by remember { mutableStateOf(false) }
    var ended by remember { mutableStateOf(false) }
    val vs = seats.glowfin > 0
    val moves = remember(version) { game.legalMoves() }
    val state = remember(version) { game.state() }
    val check = remember(version) { game.inCheck() }
    val playing = state == Chess.State.PLAYING
    val turn = if (game.side == 1) 0 else 1
    val glowfinTurn = vs && turn == 1 && playing
    KeepGameAwake(!ended, version)

    fun play(m: Int) {
        val name = players[turn].name
        val from = Chess.fromSq(m)
        val to = Chess.toSq(m)
        val piece = kotlin.math.abs(game.board[from])
        val taken = kotlin.math.abs(game.board[to])
        said =
            when {
                piece == 6 && kotlin.math.abs(from - to) == 2 -> "$name castled."
                Chess.promotion(m) != 0 -> "$name turned a pawn into a queen."
                taken != 0 -> "$name took a ${CHESS_NAMES[taken]} with a ${CHESS_NAMES[piece]}."
                piece == 6 || piece == 5 -> "$name moved the ${CHESS_NAMES[piece]} to ${Chess.name(to)}."
                else -> "$name moved a ${CHESS_NAMES[piece]} to ${Chess.name(to)}."
            }
        game.play(m)
        picked = -1
        version++
    }

    fun takeBack() {
        game.takeBack()
        if (vs && game.side == -1) game.takeBack()
        picked = -1
        said = "Took a move back."
        version++
    }

    LaunchedEffect(version) {
        if (glowfinTurn) {
            val m = glowfinThinks { game.copy().bestMove(seats.level) }
            if (m != null) play(m)
        } else if (!playing) {
            delay(LAST_MOVE_MS)
            menu = false
            ended = true
        }
    }

    fun act(sq: Int) {
        if (glowfinTurn || !playing) return
        cursor = sq
        if (moves.any { Chess.fromSq(it) == sq }) {
            picked = if (picked == sq) -1 else sq
        } else if (picked >= 0) {
            // A pawn reaching the end always becomes a queen
            val m = moves.filter { Chess.fromSq(it) == picked && Chess.toSq(it) == sq }.maxByOrNull { Chess.promotion(it) }
            if (m != null) play(m) else picked = -1
        }
    }

    if (ended) {
        val winner = if (state == Chess.State.CHECKMATE) 1 - turn else -1
        val why =
            when (state) {
                Chess.State.STALEMATE -> "No move left to make"
                Chess.State.FIFTY -> "50 moves with nothing taken"
                Chess.State.REPEAT -> "The same board three times"
                else -> "Too few pieces left to win"
            }
        BoardOver(
            "Chess",
            players,
            winner,
            notes = endNotes(winner, draw = why, won = "Checkmate"),
            ways = ways,
        )
        return
    }
    BackHandler(enabled = !menu) { menu = true }
    redrawOn(version)
    val lastMove = game.played.lastOrNull()
    BoardPage(
        BoardView(
            "Chess",
            players,
            turn = if (playing) turn else -1,
            glowfin = vs,
            notes = listOf("Playing white", "Playing black"),
            message =
                when {
                    state == Chess.State.CHECKMATE -> "Checkmate!"
                    playing && picked >= 0 -> "Pick where the ${CHESS_NAMES[kotlin.math.abs(game.board[picked])]} goes. The dots show you."
                    check -> "$said ${players[turn].name}, your king is in check!"
                    else -> said
                },
        ),
        active = !menu,
        onMove = { dx, dy -> cursor = step(cursor, dx, dy) },
        onOk = { act(cursor) },
        onBackMove = if (game.played.isEmpty() || glowfinTurn) null else ::takeBack,
        onMenu = { menu = true },
        left = 432,
        top = 30,
    ) { wide ->
        SquareBoard(
            wide / 8,
            version,
            BoardMarks(
                last = lastMove?.let { setOf(Chess.fromSq(it), Chess.toSq(it)) }.orEmpty(),
                goes = moves.filter { Chess.fromSq(it) == picked }.map { Chess.toSq(it) }.toSet(),
                picked = picked,
                cursor = if (isTv && playing) cursor else -1,
                check = if (check) game.kingOf(game.side) else -1,
            ),
            words = "Chess board",
            onTap = ::act,
        ) { sq, side ->
            if (game.board[sq] != 0) chessPiece(game.board[sq], side)
        }
    }
    if (menu) BoardMenu(TableGame.CHESS, ways, { menu = false }, if (game.played.isEmpty() || glowfinTurn) null else ::takeBack)
}

// ---------------------------------------------------------------- Four in a Row

@Composable
internal fun FourRowGame(
    seats: TableSeats,
    ways: GameWays,
) {
    val game = remember { FourRow() }
    val history = remember { ArrayList<FourRow>() }
    val players = remember { seats.everyone() }
    var version by remember { mutableIntStateOf(0) }
    var column by remember { mutableIntStateOf(3) }
    var menu by remember { mutableStateOf(false) }
    var ended by remember { mutableStateOf(false) }
    val vs = seats.glowfin > 0
    val result = remember(version) { game.result() }
    val line = remember(version) { game.winLine()?.toSet().orEmpty() }
    val glowfinTurn = vs && game.turn == 2 && result == 0
    KeepGameAwake(!ended, version)

    fun drop(c: Int) {
        if (!game.canDrop(c)) return
        history.add(game.copy())
        game.drop(c)
        version++
    }

    fun takeBack() {
        repeat(if (vs && !glowfinTurn && history.size >= 2) 2 else 1) {
            history.removeLastOrNull()?.let { from ->
                from.cells.copyInto(game.cells)
                game.turn = from.turn
            }
        }
        version++
    }

    LaunchedEffect(version) {
        if (glowfinTurn) {
            val c = glowfinThinks { game.copy().bestColumn(seats.level) }
            if (c >= 0) drop(c)
        } else if (result != 0) {
            delay(LAST_MOVE_MS)
            menu = false
            ended = true
        }
    }

    fun act(c: Int) {
        if (glowfinTurn || result != 0) return
        column = c
        drop(c)
    }

    if (ended) {
        val winner = if (result == 3) -1 else result - 1
        BoardOver(
            "Four in a Row",
            players,
            winner,
            notes = endNotes(winner, draw = "The board is full", won = "Four in a row"),
            ways = ways,
        )
        return
    }
    BackHandler(enabled = !menu) { menu = true }
    redrawOn(version)
    val isTv = rememberIsTv()
    BoardPage(
        BoardView(
            "Four in a Row",
            players,
            turn = if (result == 0) game.turn - 1 else -1,
            glowfin = vs,
            notes = listOf("Aqua", "Purple"),
            message =
                when {
                    result == 3 -> "The board is full."
                    result != 0 -> "Four in a row!"
                    glowfinTurn -> ""
                    !game.canDrop(column) && isTv -> "That column is full. Pick another one."
                    history.size > 1 -> ""
                    isTv -> "Left and right pick a column. OK drops the disc."
                    else -> "Tap a column to drop a disc."
                },
        ),
        active = !menu,
        onMove = { dx, _ -> column = (column + dx).coerceIn(0, FourRow.COLS - 1) },
        onOk = { act(column) },
        onBackMove = if (history.isEmpty() || glowfinTurn) null else ::takeBack,
        onMenu = { menu = true },
        left = 416,
        top = 15,
    ) { wide ->
        FourBoard(
            wide / FOUR_WIDE,
            version,
            game,
            column = if (isTv && result == 0 && !glowfinTurn) column else -1,
            line = line,
            words = "Four in a Row board",
            onTap = ::act,
        )
    }
    if (menu) BoardMenu(TableGame.FOUR_ROW, ways, { menu = false }, if (history.isEmpty() || glowfinTurn) null else ::takeBack)
}
