package com.github.damontecres.wholphin.ui.games.oneremote

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.BiasAlignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.tv.material3.Text
import com.github.damontecres.wholphin.R
import com.github.damontecres.wholphin.ui.games.table.TableGame
import com.github.damontecres.wholphin.ui.games.table.TableSeats
import com.github.damontecres.wholphin.ui.games.turns.TurnHeader
import com.github.damontecres.wholphin.ui.theme.BenflixColors
import com.github.damontecres.wholphin.ui.theme.BenflixType
import com.github.damontecres.wholphin.ui.tryRequestFocus

private val BarColours = listOf(Color(0xFFFFB454), Color(0xFF45CDEE), Color(0xFF5EEAD4), Color(0xFFA78BFA))

/** Ten days on the island: everybody is on one team, and every day somebody else decides for all of them */
@Composable
internal fun TenDaysOnTheIslandGame(
    seats: TableSeats,
    story: IslandStory,
    seen: MutableSet<String>,
    again: () -> Unit,
    leave: () -> Unit,
) {
    val title = TableGame.ISLAND.title
    val names = seats.names
    val game = remember { IslandGame(story, names.map { it.name }, seen = seen) }
    var version by remember { mutableIntStateOf(0) }
    val first = remember { FocusRequester() }

    OneRemotePage(title, version, false, again, leave) { menu, wide ->
        val day = remember(version) { game.day }
        val outcome = remember(version) { game.outcome }
        val end = remember(version) { game.end }
        val moment = listOf(day, outcome == null, end)
        val settled = rememberSettled(moment)
        LaunchedEffect(menu, moment) { if (!menu) first.tryRequestFocus() }
        // The next day the picture is light again; the evening shows what came of it
        val night = outcome != null && end != "boat"
        val pictureHeight = if (wide) maxHeight * .5f else maxHeight * .32f
        Column(Modifier.fillMaxSize().background(BenflixColors.PlainPage)) {
            Box(Modifier.fillMaxWidth().height(pictureHeight)) {
                Image(
                    painterResource(if (night) R.drawable.game_art_island_night else R.drawable.game_art_island_day),
                    contentDescription = null,
                    contentScale = ContentScale.Crop,
                    alignment = BiasAlignment(0f, .55f),
                    modifier = Modifier.fillMaxSize(),
                )
                TopShade(Modifier.height(pictureHeight * .5f))
                TurnHeader(
                    title,
                    names[game.at].takeIf { end == null },
                    game.at,
                    note = "Day $day of ${IslandGame.DAYS}",
                    modifier = Modifier.padding(pagePadding(wide)),
                )
            }
            Column(
                verticalArrangement = Arrangement.spacedBy(12.dp),
                modifier =
                    Modifier
                        .weight(1f)
                        .fillMaxWidth()
                        .then(if (wide) Modifier else Modifier.verticalScroll(rememberScrollState()))
                        .padding(horizontal = if (wide) 40.dp else 18.dp, vertical = 14.dp),
            ) {
                val words = @Composable { text: String, big: Boolean ->
                    Text(
                        text,
                        fontSize = if (big) 26.sp else BenflixType.rowName,
                        lineHeight = if (big) 32.sp else BenflixType.rowName * 1.3f,
                        fontWeight = if (big) FontWeight.SemiBold else FontWeight.Normal,
                        color = BenflixColors.Text,
                    )
                }
                when {
                    end != null -> {
                        val lines = story.ends.getValue(end)
                        words(game.say(lines.first()), true)
                        words(game.say(lines.last()), false)
                        val said = remember(end) { game.remembered() }
                        // Up to eight people: two columns on the TV
                        said.chunked(if (wide && said.size > 2) 2 else 1).forEach { pair ->
                            Row(horizontalArrangement = Arrangement.spacedBy(20.dp)) {
                                pair.forEach {
                                    Text(
                                        "$it.",
                                        fontSize = BenflixType.small,
                                        color = BenflixColors.Soft,
                                        modifier = Modifier.weight(1f),
                                    )
                                }
                            }
                        }
                        if (wide) Spacer(Modifier.weight(1f))
                        Choices(
                            wide,
                            listOf("Play again", "Leave"),
                            onPick = { if (settled && !menu) (if (it == 0) again else leave)() },
                            first = Modifier.focusRequester(first),
                        )
                    }

                    else -> {
                        words(game.say(outcome?.t ?: game.event.t), true)
                        if (wide) Spacer(Modifier.weight(1f))
                        Choices(
                            wide,
                            if (outcome == null) {
                                game.event.c.map { game.say(it.b) }
                            } else {
                                listOf(
                                    when {
                                        game.bars[IslandGame.BOAT] >= IslandGame.FULL -> "The boat is ready!"
                                        day == IslandGame.DAYS -> "Wait for the morning"
                                        else -> "Go to sleep"
                                    },
                                )
                            },
                            onPick = {
                                if (settled && !menu) {
                                    if (game.outcome == null) game.choose(it) else game.next()
                                    version++
                                }
                            },
                            first = Modifier.focusRequester(first),
                        )
                        Bars(game.bars.toList(), outcome?.e, Modifier.padding(top = 4.dp))
                    }
                }
            }
        }
    }
}

/** Food, Water, Boat and Spirits, and what today did to them */
@Composable
private fun Bars(
    bars: List<Int>,
    change: List<Int>?,
    modifier: Modifier = Modifier,
) {
    Row(horizontalArrangement = Arrangement.spacedBy(20.dp), modifier = modifier.fillMaxWidth()) {
        bars.forEachIndexed { i, value ->
            val share by animateFloatAsState(value / IslandGame.FULL.toFloat(), label = "bar")
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Row {
                    Text(IslandGame.BARS[i], fontSize = BenflixType.small, color = BenflixColors.Text, maxLines = 1)
                    val by = change?.getOrNull(i) ?: 0
                    if (by != 0) {
                        Text(
                            if (by > 0) " ▲" else " ▼",
                            fontSize = BenflixType.small,
                            color = if (by > 0) BarColours[2] else BenflixColors.Soft,
                            maxLines = 1,
                        )
                    }
                }
                Box(Modifier.fillMaxWidth().height(9.dp).background(Color(0xFF262C38), CircleShape)) {
                    Box(Modifier.fillMaxWidth(share.coerceIn(0f, 1f)).fillMaxHeight().background(BarColours[i], CircleShape))
                }
            }
        }
    }
}
