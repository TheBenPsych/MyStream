package com.github.damontecres.wholphin.ui.games.table

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import com.github.damontecres.wholphin.services.KidsMode
import com.github.damontecres.wholphin.ui.games.KeepGameAwake
import com.github.damontecres.wholphin.ui.games.look.EndPlace
import com.github.damontecres.wholphin.ui.games.look.WinnerPage
import com.github.damontecres.wholphin.ui.games.turns.TurnCard
import com.github.damontecres.wholphin.ui.games.turns.TurnPlayer
import com.github.damontecres.wholphin.ui.games.turns.WhoIsPlaying
import com.github.damontecres.wholphin.ui.theme.BenflixColors
import com.github.damontecres.wholphin.ui.touch.rememberIsTv

/** A card game (Crazy Eights, Go Fish, Blackjack): who's playing, then the table, then who won */
@Composable
fun CardTablePage(
    game: TableGame,
    leave: () -> Unit,
    viewModel: CardTableViewModel = hiltViewModel(),
) {
    if (!game.kids && KidsMode.isActive) {
        TableMenu(game.title, listOf("This one isn't on Kids profiles."), listOf("Back" to leave))
        return
    }
    val ui by viewModel.ui.collectAsState()
    // People can take a while over their cards: keep the screensaver away
    KeepGameAwake(ui.phase == TablePhase.PLAYING, ui.version)
    val g = viewModel.game
    when {
        ui.phase == TablePhase.WHO || g == null -> {
            CardPlayers(game, leave) { people, glowfin -> viewModel.start(game, people, glowfin) }
        }

        ui.phase == TablePhase.OVER -> {
            val nobody = (0 until g.seats).all { g.score(it) == 0 }
            WinnerPage(
                title = game.title,
                isTv = rememberIsTv(),
                places = ui.players.mapIndexed { i, p -> EndPlace(p, i, g.score(i), g.endLine(i)) },
                buttons =
                    listOf(
                        "Play again" to { viewModel.again(game) },
                        "Change players" to viewModel::changePlayers,
                        "Leave" to leave,
                    ),
                headline =
                    if (nobody) {
                        g.message.removeSuffix(".")
                    } else {
                        cardWinners(g.winners().map { ui.players[it].name })
                    },
            )
        }

        else -> {
            CardTable(game, ui, g, viewModel, leave)
        }
    }
}

private fun cardWinners(names: List<String>): String =
    if (names.size == 1) "${names[0]} wins!" else "It's a tie: " + names.joinToString(" and ")

/** Who's at the table, and how many players Glowfin adds */
@Composable
private fun CardPlayers(
    game: TableGame,
    leave: () -> Unit,
    onStart: (List<TurnPlayer>, Int) -> Unit,
) {
    // Until somebody picks a number: enough of Glowfin's players for a good table
    var wanted by rememberSaveable { mutableIntStateOf(-1) }

    fun room(people: Int) = (game.seatsMin - people).coerceAtLeast(0)..(game.seatsMax - people).coerceAtLeast(0)

    fun robots(people: Int) = (if (wanted >= 0) wanted else game.seatsStart - people).coerceIn(room(people))
    WhoIsPlaying(
        title = game.title,
        least = 1,
        most = game.seatsMax,
        onStart = { onStart(it, robots(it.size)) },
        onLeave = leave,
    ) { people ->
        Stepper("Glowfin players", robots(people), room(people)) { wanted = it }
    }
}

@Composable
private fun CardTable(
    kind: TableGame,
    ui: CardTableUi,
    g: CardGame,
    vm: CardTableViewModel,
    leave: () -> Unit,
) {
    val isTv = rememberIsTv()
    var menu by remember { mutableStateOf(false) }
    BackHandler(enabled = !menu) { menu = true }
    redrawOn(ui.version)
    Box(Modifier.fillMaxSize().background(BenflixColors.PlainPage)) {
        val seat = g.current
        if (ui.asksFirst(g)) {
            if (!menu) {
                TurnCard(
                    player = ui.players[seat],
                    seat = seat,
                    line = "Your cards stay hidden until you're ready. No peeking, everyone else!",
                    button = "Show my cards",
                    onGo = vm::showCards,
                    kicker = g.message.ifBlank { kind.title },
                )
            }
        } else {
            val table = TableView(kind.title, ui, g, ui.sees(g), active = !menu, press = vm::press)
            when (g) {
                is CrazyEights -> EightsTable(table, g, isTv)
                is GoFish -> FishTable(table, g, isTv)
                is Blackjack -> BlackjackTable(table, g, isTv)
            }
        }
        if (menu) {
            TableMenu(
                kind.title,
                kind.steps,
                listOf(
                    "Keep playing" to { menu = false },
                    "Change players" to {
                        menu = false
                        vm.changePlayers()
                    },
                    "Leave" to leave,
                ),
            )
        }
    }
}
