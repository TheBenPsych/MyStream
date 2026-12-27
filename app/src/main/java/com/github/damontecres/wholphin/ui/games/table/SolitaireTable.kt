package com.github.damontecres.wholphin.ui.games.table

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.github.damontecres.wholphin.ui.games.KeepGameAwake
import com.github.damontecres.wholphin.ui.games.look.GamePhone
import com.github.damontecres.wholphin.ui.games.look.GameStage
import com.github.damontecres.wholphin.ui.games.look.PhoneHead
import com.github.damontecres.wholphin.ui.games.look.SIDE
import com.github.damontecres.wholphin.ui.games.look.WIDE
import com.github.damontecres.wholphin.ui.games.look.WordButton
import com.github.damontecres.wholphin.ui.games.look.at
import com.github.damontecres.wholphin.ui.games.party.Words
import com.github.damontecres.wholphin.ui.theme.BenflixColors
import com.github.damontecres.wholphin.ui.theme.Glowfin
import com.github.damontecres.wholphin.ui.touch.rememberIsTv
import com.github.damontecres.wholphin.ui.tryRequestFocus
import kotlinx.coroutines.delay

/** Where the remote's cursor is in Solitaire: the top row (0 stock, 1 turned cards, 3-6 homes) or a column card */
private data class SolCursor(
    val top: Boolean,
    val slot: Int,
    val index: Int = -1,
)

@Composable
internal fun SolitaireGame(
    again: () -> Unit,
    leave: () -> Unit,
) {
    val isTv = rememberIsTv()
    val game = remember { Solitaire() }
    var version by remember { mutableIntStateOf(0) }
    var cursor by remember { mutableStateOf(SolCursor(false, 0, 0)) }
    // What's picked up: the pile and the card's index in it
    var picked by remember { mutableStateOf<Pair<Solitaire.Pile, Int>?>(null) }
    var menu by remember { mutableStateOf(false) }
    val focus = remember { FocusRequester() }
    val won = remember(version) { game.won() }
    val finishing = remember(version) { game.canFinish() }
    KeepGameAwake(!won, version)

    fun changed() {
        version++
    }

    BackHandler(enabled = !menu && !won) {
        if (picked != null) picked = null else menu = true
    }
    LaunchedEffect(menu, won) { if (!menu && !won) focus.tryRequestFocus() }
    LaunchedEffect(finishing) {
        if (finishing) {
            picked = null
            while (game.finishStep()) {
                changed()
                delay(110)
            }
            changed()
        }
    }

    fun pileAt(c: SolCursor): Pair<Solitaire.Pile, Int>? =
        when {
            c.top && c.slot == 1 -> Solitaire.Pile.Waste to -1
            c.top && c.slot >= 3 -> Solitaire.Pile.Home(c.slot - 3) to -1
            !c.top -> Solitaire.Pile.Column(c.slot) to c.index
            else -> null
        }

    fun act(c: SolCursor) {
        if (won || finishing) return
        cursor = c
        if (c.top && c.slot == 0) {
            picked = null
            game.draw()
            changed()
            return
        }
        val here = pileAt(c) ?: return
        val held = picked
        if (held == null) {
            if (game.pickUp(here.first, here.second).isNotEmpty()) picked = here
            return
        }
        // OK on the picked card again: send it home if it fits, or to the first column that takes it
        val samePile = held.first == here.first
        val done =
            if (samePile) {
                game.sendHome(held.first, held.second) ||
                    game.targets(game.pickUp(held.first, held.second)).firstOrNull { it is Solitaire.Pile.Column }?.let {
                        game.move(held.first, held.second, it)
                    } == true
            } else {
                game.move(held.first, held.second, here.first)
            }
        picked = null
        if (!done && !samePile && game.pickUp(here.first, here.second).isNotEmpty()) picked = here
        changed()
    }

    fun move(
        dx: Int,
        dy: Int,
    ) {
        val c = cursor
        cursor =
            if (c.top) {
                when {
                    dx != 0 -> {
                        var s = (c.slot + dx).coerceIn(0, 6)
                        if (s == 2) s = if (dx > 0) 3 else 1
                        c.copy(slot = s)
                    }

                    dy > 0 -> {
                        SolCursor(false, c.slot, (game.columns[c.slot].size - 1).coerceAtLeast(0))
                    }

                    else -> {
                        c
                    }
                }
            } else {
                val col = game.columns[c.slot]
                when {
                    dx != 0 -> {
                        val s = (c.slot + dx).coerceIn(0, 6)
                        SolCursor(false, s, (game.columns[s].size - 1).coerceAtLeast(0))
                    }

                    dy < 0 -> {
                        if (c.index - 1 >= game.hidden[c.slot] && c.index - 1 >= 0) {
                            c.copy(index = c.index - 1)
                        } else {
                            SolCursor(true, if (c.slot == 2) 1 else c.slot)
                        }
                    }

                    dy > 0 -> {
                        c.copy(index = (c.index + 1).coerceAtMost((col.size - 1).coerceAtLeast(0)))
                    }

                    else -> {
                        c
                    }
                }
            }
    }

    val wanted = picked?.let { (pile, i) -> game.pickUp(pile, i).firstOrNull() }
    val hint =
        when {
            finishing -> "The rest goes up by itself"
            wanted != null -> "Pick where the ${wanted.spoken} goes"
            game.moves == 0 && isTv -> "Press OK on a card to pick it up, and on the pile for a new card"
            game.moves == 0 -> "Tap a card, then where it goes. Tap the pile for a new card."
            else -> ""
        }
    val undo: () -> Unit = {
        game.undo()
        picked = null
        changed()
    }
    val cards = @Composable { width: Dp, gap: Dp, tall: Dp ->
        redrawOn(version)
        SolitaireCards(game, version, width, gap, tall, picked, if (isTv && !menu && !won) cursor else null, ::act)
    }
    BoxWithConstraints(
        Modifier
            .fillMaxSize()
            .background(BenflixColors.PlainPage)
            .tableKeys(focus, onMove = ::move, onOk = { act(cursor) }, onPlay = { act(SolCursor(true, 0)) }),
    ) {
        redrawOn(version)
        if (maxWidth > maxHeight) {
            GameStage {
                Words("Solitaire", 18.sp, weight = FontWeight.SemiBold, lines = 1, modifier = Modifier.at(SIDE, 24))
                Words(
                    movesLine(game.moves),
                    15.sp,
                    color = BenflixColors.Muted,
                    align = TextAlign.End,
                    lines = 1,
                    modifier = Modifier.at(SIDE, 26).width(WIDE.dp),
                )
                Box(Modifier.at(126, 64)) { cards(84.dp, 20.dp, 426.dp) }
                Words(
                    hint,
                    16.sp,
                    color = BenflixColors.Soft,
                    align = TextAlign.Center,
                    lines = 1,
                    modifier = Modifier.at(SIDE, 500).width(WIDE.dp),
                )
            }
        } else {
            GamePhone {
                PhoneHead("Solitaire", movesLine(game.moves))
                BoxWithConstraints(Modifier.fillMaxWidth()) {
                    val gap = 6.dp
                    val width = (maxWidth - gap * 6) / 7
                    cards(width, gap, width * 7.4f)
                }
                Words(hint, 16.sp, color = BenflixColors.Soft, lines = 2, modifier = Modifier.height(46.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    WordButton("Take back", undo, Modifier.weight(1f).height(52.dp), enabled = game.canUndo() && !finishing)
                    WordButton("Menu", { menu = true }, Modifier.weight(1f).height(52.dp))
                }
            }
        }
    }
    if (won) {
        TableMenu(
            "You won!",
            listOf("Every card is home in ${game.moves} moves."),
            listOf("Play again" to again, "Leave" to leave),
        )
    } else if (menu) {
        TableMenu(
            "Solitaire",
            emptyList(),
            listOfNotNull(
                "Keep playing" to { menu = false },
                if (game.canUndo()) {
                    "Take back a move" to {
                        undo()
                        menu = false
                    }
                } else {
                    null
                },
                "New game" to again,
                "Leave" to leave,
            ),
        )
    }
}

private fun movesLine(moves: Int): String = if (moves == 1) "1 move" else "$moves moves"

/** All the cards: the pile, the turned card and the four homes on top, the seven columns under them */
@Composable
private fun SolitaireCards(
    game: Solitaire,
    version: Int,
    width: Dp,
    gap: Dp,
    /** How far down the longest column may go */
    tall: Dp,
    picked: Pair<Solitaire.Pile, Int>?,
    cursor: SolCursor?,
    act: (SolCursor) -> Unit,
) {
    redrawOn(version)
    val cardTall = width * 1.4f
    val from = cardTall + gap * .9f + 1.dp
    Box(Modifier.size(width * 7 + gap * 6, tall)) {
        for (slot in 0..6) {
            if (slot == 2) continue
            val held =
                when (slot) {
                    0 -> false
                    1 -> picked?.first == Solitaire.Pile.Waste
                    else -> picked?.first == Solitaire.Pile.Home(slot - 3)
                }
            val card =
                when (slot) {
                    0 -> game.stock.lastOrNull()
                    1 -> game.waste.lastOrNull()
                    else -> game.homes[slot - 3].lastOrNull()
                }
            PlayingCard(
                card,
                faceUp = slot != 0,
                width = width,
                picked = held,
                cursor = cursor?.top == true && cursor.slot == slot,
                modifier = Modifier.offset(x = (width + gap) * slot).onTap { act(SolCursor(true, slot)) },
            )
        }
        for (c in 0..6) {
            val col = game.columns[c]
            val hidden = game.hidden[c]
            val x = (width + gap) * c
            // The columns, squeezed together when one gets long
            val want = cardTall * .11f * hidden + cardTall * .29f * (col.size - hidden - 1).coerceAtLeast(0)
            val room = tall - from - cardTall
            val squeeze = if (want > room) room / want else 1f

            fun y(i: Int): Dp = from + (cardTall * .11f * minOf(i, hidden) + cardTall * .29f * (i - hidden).coerceAtLeast(0)) * squeeze
            Box(
                Modifier
                    .offset(x = x, y = from)
                    .size(width, tall - from)
                    .onTap { act(SolCursor(false, c, (col.size - 1).coerceAtLeast(0))) },
            )
            if (col.isEmpty()) {
                PlayingCard(
                    null,
                    faceUp = true,
                    width = width,
                    modifier = Modifier.offset(x = x, y = from).onTap { act(SolCursor(false, c, 0)) },
                )
            }
            col.forEachIndexed { i, card ->
                PlayingCard(
                    card,
                    faceUp = i >= hidden,
                    width = width,
                    modifier = Modifier.offset(x = x, y = y(i)).onTap { act(SolCursor(false, c, i)) },
                )
            }
            // One ring goes round every card that moves together
            val bottom = y((col.size - 1).coerceAtLeast(0)) + cardTall
            if (picked?.first == Solitaire.Pile.Column(c)) ColumnRing(x, y(picked.second), width, bottom, BenflixColors.Text)
            if (cursor != null && !cursor.top && cursor.slot == c) {
                ColumnRing(x, y(cursor.index.coerceIn(0, (col.size - 1).coerceAtLeast(0))), width, bottom, Glowfin.Aqua)
            }
        }
    }
}

@Composable
private fun ColumnRing(
    x: Dp,
    y: Dp,
    width: Dp,
    bottom: Dp,
    color: Color,
) {
    val out = 5.dp
    Box(
        Modifier
            .offset(x = x - out, y = y - out)
            .size(width + out * 2, bottom - y + out * 2)
            .border(3.dp, color, RoundedCornerShape(width * .11f + out)),
    )
}
