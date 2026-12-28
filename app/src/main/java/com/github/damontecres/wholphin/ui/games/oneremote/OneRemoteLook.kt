package com.github.damontecres.wholphin.ui.games.oneremote

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.BoxWithConstraintsScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.tv.material3.ButtonDefaults
import androidx.tv.material3.Text
import com.github.damontecres.wholphin.ui.games.KeepGameAwake
import com.github.damontecres.wholphin.ui.games.table.TableGame
import com.github.damontecres.wholphin.ui.games.table.TableMenu
import com.github.damontecres.wholphin.ui.games.table.TableSeats
import com.github.damontecres.wholphin.ui.games.turns.TurnFace
import com.github.damontecres.wholphin.ui.games.turns.TurnPlayer
import com.github.damontecres.wholphin.ui.games.turns.WhoIsPlaying
import com.github.damontecres.wholphin.ui.theme.BenflixColors
import com.github.damontecres.wholphin.ui.theme.BenflixType
import com.github.damontecres.wholphin.ui.theme.Button
import kotlinx.coroutines.delay

private const val PLAYERS_MOST = 8

/** Who's playing, before any of the one-remote games */
@Composable
internal fun OneRemoteSetup(
    game: TableGame,
    onStart: (TableSeats) -> Unit,
    onLeave: () -> Unit,
) {
    WhoIsPlaying(
        title = game.title,
        // The island is one team, so somebody alone can play it too
        least = if (game == TableGame.ISLAND) 1 else 2,
        most = PLAYERS_MOST,
        onStart = { onStart(TableSeats(people = it.size, names = it)) },
        onLeave = onLeave,
    )
}

/** What stays the same from one round to the next: words and stories that came up don't come right back */
internal class OneRemoteShelf(
    words: OneRemoteWords,
) {
    val deck = WordDeck(words.words)
    val story = words.island
    val storiesSeen = mutableSetOf<String>()
}

@Composable
internal fun rememberOneRemoteShelf(): OneRemoteShelf {
    val context = LocalContext.current
    return remember { OneRemoteShelf(OneRemoteWords.load(context)) }
}

/** What every one-remote game shares: Back opens the menu, and the screen stays on while everybody talks */
@Composable
internal fun OneRemotePage(
    title: String,
    /** Changes whenever something happens */
    step: Any?,
    over: Boolean,
    again: () -> Unit,
    leave: () -> Unit,
    /** What this game has in its menu besides the usual */
    more: List<Pair<String, () -> Unit>> = emptyList(),
    content: @Composable BoxWithConstraintsScope.(menu: Boolean, wide: Boolean) -> Unit,
) {
    var menu by remember { mutableStateOf(false) }
    KeepGameAwake(!over, step)
    BackHandler(enabled = !menu && !over) { menu = true }
    BoxWithConstraints(Modifier.fillMaxSize()) {
        content(menu, maxWidth > maxHeight)
        if (menu && !over) {
            TableMenu(
                title,
                emptyList(),
                listOf("Keep playing" to { menu = false }, "New game" to again) + more + ("Leave" to leave),
            )
        }
    }
}

/**
 * False for a moment after [key] changes. The answer to what just happened sits where the last button was, so without
 * this a second press of OK would skip it before anybody has read it.
 */
@Composable
internal fun rememberSettled(
    key: Any?,
    millis: Long = 800,
): Boolean {
    var settled by remember(key) { mutableStateOf(false) }
    LaunchedEffect(key) {
        delay(millis)
        settled = true
    }
    return settled
}

/** A choice big enough to read from the sofa. The one the remote is on turns white. */
@Composable
internal fun BigChoice(
    label: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Button(
        onClick = onClick,
        shape =
            ButtonDefaults.shape(
                shape =
                    androidx.compose.foundation.shape
                        .RoundedCornerShape(14.dp),
            ),
        colors =
            ButtonDefaults.colors(
                containerColor = Color(0xFF1F2430),
                contentColor = Color.White,
                focusedContainerColor = Color.White,
                focusedContentColor = Color.Black,
            ),
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 10.dp),
        modifier = modifier.heightIn(min = 60.dp),
    ) {
        Text(
            label,
            fontSize = BenflixType.rowName,
            lineHeight = BenflixType.rowName * 1.2f,
            fontWeight = FontWeight.SemiBold,
            textAlign = TextAlign.Center,
            modifier = Modifier.fillMaxWidth().align(Alignment.CenterVertically),
        )
    }
}

/** Two or three choices: next to each other when there is room, otherwise under each other */
@Composable
internal fun Choices(
    wide: Boolean,
    labels: List<String>,
    onPick: (Int) -> Unit,
    modifier: Modifier = Modifier,
    /** For the first one, which the remote starts on */
    first: Modifier = Modifier,
) {
    if (wide) {
        Row(horizontalArrangement = Arrangement.spacedBy(14.dp), modifier = modifier.fillMaxWidth()) {
            labels.forEachIndexed { i, label ->
                BigChoice(label, { onPick(i) }, (if (i == 0) first else Modifier).weight(1f))
            }
        }
    } else {
        Column(verticalArrangement = Arrangement.spacedBy(10.dp), modifier = modifier.fillMaxWidth()) {
            labels.forEachIndexed { i, label ->
                BigChoice(label, { onPick(i) }, (if (i == 0) first else Modifier).fillMaxWidth())
            }
        }
    }
}

/** Everybody with a line under their name. [lit] = false: out of the game. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun Everybody(
    names: List<TurnPlayer>,
    at: Int,
    line: (Int) -> String,
    modifier: Modifier = Modifier,
    lit: (Int) -> Boolean = { true },
) {
    FlowRow(
        horizontalArrangement = Arrangement.spacedBy(22.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
        modifier = modifier,
    ) {
        names.forEachIndexed { i, player ->
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                TurnFace(player, i, 36.dp, lit = lit(i))
                Column(Modifier.widthIn(max = 120.dp)) {
                    Text(
                        player.name,
                        fontSize = BenflixType.small,
                        fontWeight = if (i == at) FontWeight.Bold else FontWeight.Normal,
                        color = if (i == at) BenflixColors.Text else BenflixColors.Soft,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Text(line(i), fontSize = BenflixType.small, color = BenflixColors.Soft, maxLines = 1)
                }
            }
        }
    }
}

/** Darkens the top of a picture, so the line of words over it can be read */
@Composable
internal fun TopShade(modifier: Modifier = Modifier) {
    Box(modifier.fillMaxWidth().background(Brush.verticalGradient(listOf(Color.Black.copy(alpha = .7f), Color.Transparent))))
}

internal val PagePadding = PaddingValues(horizontal = 40.dp, vertical = 24.dp)
internal val PhonePadding = PaddingValues(horizontal = 18.dp, vertical = 16.dp)

internal fun pagePadding(wide: Boolean): PaddingValues = if (wide) PagePadding else PhonePadding
