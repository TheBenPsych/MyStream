package com.github.damontecres.wholphin.ui.games.oneremote

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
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
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.tv.material3.Text
import com.github.damontecres.wholphin.R
import com.github.damontecres.wholphin.ui.games.table.TableGame
import com.github.damontecres.wholphin.ui.games.table.TableMenu
import com.github.damontecres.wholphin.ui.games.table.TableSeats
import com.github.damontecres.wholphin.ui.games.table.onTap
import com.github.damontecres.wholphin.ui.games.table.tableKeys
import com.github.damontecres.wholphin.ui.games.turns.TurnHeader
import com.github.damontecres.wholphin.ui.games.turns.nextSeat
import com.github.damontecres.wholphin.ui.theme.BenflixColors
import com.github.damontecres.wholphin.ui.theme.BenflixType
import com.github.damontecres.wholphin.ui.touch.rememberIsTv
import com.github.damontecres.wholphin.ui.tryRequestFocus
import kotlinx.coroutines.delay

private val Safe =
    listOf(
        "Safe! The bear rolls over.",
        "Safe! The bear mumbles about fish.",
        "Safe! One ear moved. Just one.",
        "Safe! The bear is smiling in its sleep.",
        "Safe! It scratched its nose and kept on snoring.",
        "Safe! It said a name. It was yours.",
        "Safe! Nobody breathe.",
    )

private fun lives(count: Int): String =
    when (count) {
        0 -> "Out"
        1 -> "1 life"
        else -> "$count lives"
    }

/** Don't wake the bear: take turns stealing honey. One jar wakes it up. */
@Composable
internal fun DontWakeTheBearGame(
    seats: TableSeats,
    again: () -> Unit,
    leave: () -> Unit,
) {
    val isTv = rememberIsTv()
    val names = seats.names
    val game = remember { BearGame(names.size) }
    var version by remember { mutableIntStateOf(0) }
    var cursor by remember { mutableIntStateOf(0) }
    // The jar a hand is reaching for: a moment of silence before everybody finds out
    var reaching by remember { mutableStateOf<Int?>(null) }
    var said by remember { mutableStateOf<String?>(null) }
    val jars = remember { FocusRequester() }
    val onward = remember { FocusRequester() }
    val bounce = remember { Animatable(1f) }

    LaunchedEffect(reaching) {
        val jar = reaching ?: return@LaunchedEffect
        delay(750)
        if (game.pick(jar)) said = if (game.awake) null else Safe.random()
        reaching = null
        version++
    }

    fun act(jar: Int) {
        if (game.awake || game.winner != null || reaching != null || jar in game.taken) return
        cursor = jar
        reaching = jar
    }

    OneRemotePage(TableGame.BEAR.title, version, game.winner != null, again, leave) { menu, wide ->
        val awake = remember(version) { game.awake }
        val settled = rememberSettled(awake, 1000)
        val columns = if (wide) BearGame.JARS else BearGame.JARS / 2
        LaunchedEffect(menu, awake) {
            if (!menu && game.winner == null) (if (awake) onward else jars).tryRequestFocus()
        }

        fun move(
            dx: Int,
            dy: Int,
        ) {
            if (reaching != null) return
            // Left and right skip the empty places, so every press lands on a jar
            var to = cursor + dx + dy * columns
            while (dx != 0 && to in 0 until BearGame.JARS && to in game.taken) to += dx
            if (to in 0 until BearGame.JARS && to !in game.taken) cursor = to
        }

        Image(
            painterResource(R.drawable.game_art_cave),
            contentDescription = null,
            contentScale = ContentScale.Crop,
            modifier = Modifier.fillMaxSize(),
        )
        TopShade(Modifier.height(maxHeight * .3f))
        // Keeps the names readable over the pale stones
        Box(
            Modifier
                .fillMaxSize()
                .background(Brush.horizontalGradient(0f to Color.Black.copy(alpha = if (wide) .7f else .35f), .48f to Color.Transparent)),
        )
        val bearHeight = if (wide) maxHeight * .56f else minOf(maxWidth * .72f, maxHeight * .34f)
        Column(Modifier.fillMaxSize().padding(pagePadding(wide))) {
            // The player who woke it still shows while the bear is up
            TurnHeader(TableGame.BEAR.title, names[game.at], game.at, note = "Last one in wins the honey")
            if (!wide) Everybody(names, game.at, { lives(game.lives[it]) }, Modifier.padding(top = 14.dp)) { game.lives[it] > 0 }
            Box(Modifier.weight(1f).fillMaxWidth()) {
                if (wide) {
                    Everybody(
                        names,
                        game.at,
                        { lives(game.lives[it]) },
                        Modifier.align(Alignment.BottomStart).widthIn(max = 250.dp).padding(bottom = 26.dp),
                    ) { game.lives[it] > 0 }
                }
                Image(
                    painterResource(if (awake) R.drawable.game_art_bear_awake else R.drawable.game_art_bear_asleep),
                    contentDescription = if (awake) "The bear is awake" else "The bear is asleep",
                    modifier =
                        Modifier
                            .align(Alignment.BottomCenter)
                            .height(bearHeight)
                            .graphicsLayer {
                                transformOrigin = TransformOrigin(.5f, 1f)
                                scaleX = bounce.value
                                scaleY = bounce.value
                            },
                )
                Column(
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                    modifier = Modifier.align(Alignment.TopStart).padding(top = 12.dp).widthIn(max = if (wide) 270.dp else 400.dp),
                ) {
                    Text(
                        when {
                            awake -> "It's awake!"
                            reaching != null -> "Shhh…"
                            else -> "Pick a jar"
                        },
                        fontSize = if (awake) 40.sp else 30.sp,
                        lineHeight = 46.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = BenflixColors.Text,
                    )
                    val line =
                        when {
                            awake && game.lives[game.at] == 0 -> "${names[game.at].name} is out."
                            awake -> "${names[game.at].name} has ${lives(game.lives[game.at])} left."
                            reaching != null -> null
                            else -> said
                        }
                    if (line != null) {
                        Text(line, fontSize = BenflixType.rowName, lineHeight = BenflixType.rowName * 1.3f, color = BenflixColors.Text)
                    }
                }
            }
            if (awake && game.winner == null) {
                val next = names[nextSeat(game.at, names.size) { game.lives[it] == 0 }]
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier.fillMaxWidth().height(if (wide) 100.dp else 180.dp),
                ) {
                    BigChoice(
                        "It fell asleep again. ${next.name} is next",
                        {
                            if (settled && !menu) {
                                game.sleep()
                                said = null
                                cursor = 0
                                version++
                            }
                        },
                        Modifier.widthIn(max = 560.dp).focusRequester(onward),
                    )
                }
            } else {
                Column(
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.fillMaxWidth().tableKeys(jars, onMove = ::move, onOk = { act(cursor) }),
                ) {
                    for (row in 0 until BearGame.JARS / columns) {
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally),
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            for (jar in row * columns until (row + 1) * columns) {
                                val gone = remember(version, jar) { jar in game.taken }
                                val on = reaching == jar || (isTv && cursor == jar && !menu)
                                Box(
                                    contentAlignment = Alignment.Center,
                                    modifier =
                                        Modifier
                                            .weight(1f, fill = false)
                                            .height(if (wide) 100.dp else 86.dp)
                                            .aspectRatio(1f)
                                            .then(
                                                if (on && !gone) {
                                                    Modifier.border(3.dp, Color.White, RoundedCornerShape(16.dp))
                                                } else {
                                                    Modifier
                                                },
                                            ).onTap { act(jar) }
                                            .padding(10.dp),
                                ) {
                                    if (gone) {
                                        Spacer(Modifier.fillMaxSize())
                                    } else {
                                        Image(
                                            painterResource(R.drawable.game_art_jar),
                                            contentDescription = "Jar ${jar + 1}",
                                            modifier =
                                                Modifier.fillMaxSize().graphicsLayer {
                                                    val lift = if (reaching == jar) 1.12f else 1f
                                                    scaleX = lift
                                                    scaleY = lift
                                                },
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
        LaunchedEffect(awake) {
            if (awake) {
                bounce.snapTo(.72f)
                bounce.animateTo(1.12f, spring(Spring.DampingRatioMediumBouncy, Spring.StiffnessMedium))
            } else {
                bounce.snapTo(1f)
            }
        }
        // The cursor never rests on an empty place
        LaunchedEffect(version) {
            if (cursor in game.taken) {
                cursor = (0 until BearGame.JARS).filter { it !in game.taken }.minByOrNull { kotlin.math.abs(it - cursor) } ?: 0
            }
        }
        val winner = remember(version) { game.winner }
        if (winner != null && settled) {
            TableMenu(
                "${names[winner].name} wins the honey!",
                listOf("${names[game.at].name} woke the bear last."),
                listOf("Play again" to again, "Leave" to leave),
            )
        }
    }
}
