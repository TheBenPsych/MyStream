package com.github.damontecres.wholphin.ui.games

import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.dp
import com.github.damontecres.wholphin.services.HighScore
import com.github.damontecres.wholphin.ui.components.BoardAct
import com.github.damontecres.wholphin.ui.components.BoardFoot
import com.github.damontecres.wholphin.ui.components.BoardRow
import com.github.damontecres.wholphin.ui.components.ListBoard
import com.github.damontecres.wholphin.ui.components.SectionArt
import com.github.damontecres.wholphin.ui.theme.BenflixShapes
import com.github.damontecres.wholphin.ui.util.LazyColumn
import com.github.damontecres.wholphin.ui.util.itemsIndexed

/**
 * Light Trails (Ben approved 2026-12-23), TV: Scores is one list, each game with who leads it, and at the bottom the
 * best three and your own place.
 */
@Composable
internal fun ScoresBoard(
    games: List<BoardGame>,
    board: Map<String, List<HighScore>>?,
    myName: String?,
    first: FocusRequester,
    modifier: Modifier = Modifier,
) {
    val foot = remember { BoardFoot() }
    ListBoard(foot = foot, modifier = modifier, picture = SectionArt.PARTY) {
        LazyColumn(Modifier.fillMaxSize()) {
            itemsIndexed(games, key = { _, g -> "board-${g.id}" }) { i, g ->
                val top = board?.get(g.id).orEmpty()
                BoardRow(
                    title = g.title,
                    value =
                        when {
                            board == null -> "Loading…"
                            top.isEmpty() -> "No scores yet"
                            else -> "${top[0].name} ${"%,d".format(top[0].score)}"
                        },
                    explain = scoreWords(top, g.mine, myName),
                    onClick = g.open,
                    acts = listOf(BoardAct("Open the game", onClick = g.open)),
                    lead =
                        gameCover(g.cover)?.let { cover ->
                            {
                                Image(
                                    painter = painterResource(cover),
                                    contentDescription = null,
                                    contentScale = ContentScale.Crop,
                                    modifier = Modifier.width(COVER_WIDE).height(COVER_TALL).clip(BenflixShapes.Small),
                                )
                            }
                        },
                    modifier = if (i == 0) Modifier.focusRequester(first) else Modifier,
                )
            }
        }
    }
}

/** "1. Maya 2,140, 2. Ben 1,980. You are second." */
private fun scoreWords(
    top: List<HighScore>,
    mine: Int,
    myName: String?,
): String {
    val best = top.take(3).mapIndexed { i, s -> "${i + 1}. ${s.name} ${"%,d".format(s.score)}" }.joinToString("   ")
    val place = if (myName == null) -1 else top.indexOfFirst { it.name.equals(myName, ignoreCase = true) }
    val you =
        when {
            place == 0 -> "You lead this one."
            place > 0 && mine > 0 -> "You are number ${place + 1} with ${"%,d".format(mine)}."
            mine > 0 -> "Your best is ${"%,d".format(mine)}."
            else -> "You haven't played it yet."
        }
    return if (best.isEmpty()) you else "$best\n$you"
}

private val COVER_WIDE = 22.dp
private val COVER_TALL = 32.dp
