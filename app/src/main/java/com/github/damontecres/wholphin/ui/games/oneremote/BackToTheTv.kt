package com.github.damontecres.wholphin.ui.games.oneremote

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.tv.material3.Text
import com.github.damontecres.wholphin.ui.games.table.TableGame
import com.github.damontecres.wholphin.ui.games.table.TableMenu
import com.github.damontecres.wholphin.ui.games.table.TableSeats
import com.github.damontecres.wholphin.ui.games.turns.TurnCard
import com.github.damontecres.wholphin.ui.games.turns.TurnFace
import com.github.damontecres.wholphin.ui.theme.BenflixColors
import com.github.damontecres.wholphin.ui.theme.BenflixType
import com.github.damontecres.wholphin.ui.tryRequestFocus
import kotlinx.coroutines.delay

/** The last seconds are in this colour */
private val Hurry = Color(0xFFFFB454)
private const val HURRY_FROM = 10

/** Back to the TV: one player turns around, everybody else sees the word and describes it */
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun BackToTheTvGame(
    seats: TableSeats,
    deck: WordDeck,
    again: () -> Unit,
    leave: () -> Unit,
) {
    val names = seats.names
    val title = TableGame.BACK_TO_TV.title
    val game = remember { BackGame(names.size, deck::next) }
    var version by remember { mutableIntStateOf(0) }
    val first = remember { FocusRequester() }

    OneRemotePage(title, version, game.step == BackGame.Step.OVER, again, leave) { menu, wide ->
        val step = remember(version) { game.step }
        val turn = remember(version) { game.round to game.at }
        val player = names[game.at]
        // Long enough that the last "Got it" doesn't press the next button too
        val settled = rememberSettled(step to turn, 1200)
        LaunchedEffect(menu, step, turn) { if (!menu && step != BackGame.Step.READY) first.tryRequestFocus() }
        // The clock waits while the menu is open
        LaunchedEffect(menu, step, turn) {
            while (!menu && game.step == BackGame.Step.PLAY) {
                delay(1000)
                game.tick()
                version++
            }
        }
        when (step) {
            BackGame.Step.READY -> {
                if (!menu) {
                    TurnCard(
                        player,
                        game.at,
                        line =
                            "Turn your back to the TV, ${player.name}. Everybody else describes the words without saying them. " +
                                "You have a minute.",
                        button = "Start",
                        kicker = if (game.rounds > 1) "$title · Round ${game.round} of ${game.rounds}" else title,
                        onGo = {
                            if (settled) {
                                game.start()
                                version++
                            }
                        },
                    )
                }
            }

            BackGame.Step.PLAY -> {
                Column(
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                    modifier = Modifier.fillMaxSize().padding(pagePadding(wide)),
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
                        TurnFace(player, game.at, 40.dp)
                        Text(
                            "${player.name} is guessing",
                            fontSize = BenflixType.rowName,
                            fontWeight = FontWeight.SemiBold,
                            color = BenflixColors.Text,
                            modifier = Modifier.weight(1f).padding(start = 12.dp),
                        )
                        Text(
                            "${game.left}",
                            fontSize = 44.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = if (game.left <= HURRY_FROM) Hurry else BenflixColors.Text,
                        )
                    }
                    Spacer(Modifier.weight(.6f))
                    Text("Get ${player.name} to say", fontSize = 26.sp, color = BenflixColors.Soft)
                    Text(
                        game.word.word,
                        fontSize = if (wide) 84.sp else 46.sp,
                        lineHeight = if (wide) 92.sp else 52.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = BenflixColors.Text,
                    )
                    Text(
                        "Don't say: ${game.word.no.take(2).joinToString(", ")} or ${game.word.no.last()}",
                        fontSize = 24.sp,
                        lineHeight = 32.sp,
                        color = BenflixColors.Soft,
                    )
                    Spacer(Modifier.weight(1f))
                    Text(
                        "${game.right} right so far",
                        fontSize = BenflixType.rowName,
                        fontWeight = FontWeight.SemiBold,
                        color = BenflixColors.Text,
                    )
                    Choices(
                        // Side by side on a phone too: "Got it" and "Skip" are short
                        true,
                        listOf("Got it", "Skip"),
                        onPick = {
                            if (!menu) {
                                game.answer(it == 0)
                                version++
                            }
                        },
                        first = Modifier.focusRequester(first),
                    )
                }
            }

            BackGame.Step.DONE, BackGame.Step.OVER -> {
                Column(
                    verticalArrangement = Arrangement.spacedBy(16.dp),
                    modifier = Modifier.fillMaxSize().padding(pagePadding(wide)),
                ) {
                    Row(horizontalArrangement = Arrangement.spacedBy(16.dp), verticalAlignment = Alignment.CenterVertically) {
                        TurnFace(player, game.at, 60.dp)
                        Text(
                            "${player.name} got ${game.right}",
                            fontSize = if (wide) 48.sp else 34.sp,
                            lineHeight = if (wide) 56.sp else 42.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = BenflixColors.Text,
                        )
                    }
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(28.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                        modifier = Modifier.weight(1f).fillMaxWidth().verticalScroll(rememberScrollState()),
                    ) {
                        if (game.seen.isEmpty()) {
                            Text("No words this time. It happens.", fontSize = 24.sp, color = BenflixColors.Soft)
                        }
                        game.seen.forEach { (word, got) ->
                            Text(
                                word,
                                fontSize = 26.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = if (got) BenflixColors.Text else BenflixColors.Muted,
                                textDecoration = if (got) null else TextDecoration.LineThrough,
                            )
                        }
                    }
                    Everybody(names, game.at, { "${game.scores[it]} words" })
                    Choices(
                        wide,
                        listOf(if (game.last) "See who won" else "${names[(game.at + 1) % names.size].name} is next"),
                        onPick = {
                            if (settled && !menu) {
                                game.next()
                                version++
                            }
                        },
                        first = Modifier.focusRequester(first),
                    )
                }
            }
        }
        if (step == BackGame.Step.OVER) {
            val win = game.winners
            TableMenu(
                if (win.size > 1) "It's a tie!" else "${names[win.first()].name} wins!",
                names.indices.sortedByDescending { game.scores[it] }.map { "${names[it].name}: ${game.scores[it]} words" },
                listOf("Play again" to again, "Leave" to leave),
            )
        }
    }
}
