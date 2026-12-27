package com.github.damontecres.wholphin.ui.games

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.tv.material3.Border
import androidx.tv.material3.ClickableSurfaceDefaults
import androidx.tv.material3.Text
import com.github.damontecres.wholphin.R
import com.github.damontecres.wholphin.services.HighScore
import com.github.damontecres.wholphin.ui.FontAwesome
import com.github.damontecres.wholphin.ui.door.CoverDoorTop
import com.github.damontecres.wholphin.ui.door.CoverTopWords
import com.github.damontecres.wholphin.ui.door.ScoreLine
import com.github.damontecres.wholphin.ui.door.coverLight
import com.github.damontecres.wholphin.ui.music.CoverGlowColors
import com.github.damontecres.wholphin.ui.music.rememberCoverGlow
import com.github.damontecres.wholphin.ui.theme.BenflixColors
import com.github.damontecres.wholphin.ui.theme.BenflixShapes
import com.github.damontecres.wholphin.ui.theme.BenflixSpace
import com.github.damontecres.wholphin.ui.theme.BenflixType
import com.github.damontecres.wholphin.ui.theme.Glowfin
import com.github.damontecres.wholphin.ui.theme.GlowfinTheme
import com.github.damontecres.wholphin.ui.theme.glowFocus
import com.github.damontecres.wholphin.ui.util.Surface
import com.github.damontecres.wholphin.ui.util.items
import com.github.damontecres.wholphin.ui.util.scrollAsOneBlock

/**
 * What the Games top area describes (approved redesign, part 1): the game, console or puzzle
 * you're on, like the Movies door's top area.
 */
internal data class GamePreview(
    val key: String,
    /** Small line above the name, like "SNES" or "Arcade · Play alone" */
    val kicker: String,
    val title: String,
    /** Grey line under the name: "Played yesterday", "Your best 3,880", "109 games" */
    val line: String? = null,
    val about: String? = null,
    /** The board of a Glowfin game */
    val best: List<HighScore> = emptyList(),
    val picture: String? = null,
    /** Box art from Tower needs the games token */
    val pictureToken: String? = null,
    /** Console photos are shown whole, box art and screenshots fill the space */
    val fitPicture: Boolean = false,
    val colors: List<Color> = emptyList(),
    val icon: Int? = null,
    val playWith: List<PlayWith> = emptyList(),
)

/**
 * The top of Games on TVs: the words on the left say what the game you're on is, like Home and Movies. Light Trails part 3
 * (Ben 2026-12-26): the page takes the game's colours, and a line on the right shows the best three scores.
 */
@Composable
internal fun GamesTopArea(
    preview: GamePreview?,
    height: Dp,
    overlap: Dp,
    modifier: Modifier = Modifier,
    edge: Dp = BenflixSpace.tvEdge,
) {
    val calm = GlowfinTheme.calm
    // Glowfin games have their own two colours; box art gives its colours like the Music and Books tops
    val art = preview?.picture?.takeIf { preview.colors.isEmpty() }
    val fromArt = rememberCoverGlow(art.takeIf { !calm }, BenflixColors.Games, preview?.pictureToken)
    val light = coverLight(art, preview?.pictureToken, preview?.colors.orEmpty())
    val p =
        preview ?: run {
            // Nothing to describe yet (no game played): the space stays, so the rows don't slide up under the tabs
            Box(modifier.fillMaxWidth().height(height))
            return
        }
    val glow =
        p.colors
            .takeIf { it.isNotEmpty() }
            ?.let { CoverGlowColors(it.first().copy(alpha = .55f), it.last().copy(alpha = .40f)) }
            ?: fromArt
    CoverDoorTop(
        words = remember(p) { gameTopWords(p) },
        glow = glow,
        height = height,
        overlap = overlap,
        modifier = modifier,
        edge = edge,
        side = if (p.best.isEmpty()) null else ({ ScoreLine(p.best, light) }),
    )
}

/** "SNES · Plays with controller or phone", "Played yesterday" in the tag, the game's line */
private fun gameTopWords(p: GamePreview): CoverTopWords {
    val with =
        p.playWith
            .takeIf { it.isNotEmpty() }
            ?.joinToString(" or ") { playWithWord(it).lowercase() }
            ?.let { "Plays with $it" }
    return CoverTopWords(
        title = p.title,
        facts = listOfNotNull(p.kicker.takeIf { it.isNotBlank() }, with).joinToString(" · "),
        tag = p.line,
        story = p.about,
    )
}

/** One game on the Leaderboards row */
internal data class BoardGame(
    val id: String,
    val title: String,
    val open: () -> Unit,
    val mine: Int,
    /** Its name in the list of our games, for its cover */
    val cover: String,
)

/**
 * The Leaderboards row (approved, last on the Games page): every game, its top 3 and your place, all time.
 */
@Composable
internal fun LeaderboardRow(
    games: List<BoardGame>,
    board: Map<String, List<HighScore>>?,
    myName: String?,
    isTv: Boolean,
    onFocus: (GamePreview) -> Unit,
) {
    if (games.isEmpty()) return
    Column(verticalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.scrollAsOneBlock()) {
        RowName("Leaderboards · all time", isTv)
        LazyRow(
            horizontalArrangement = Arrangement.spacedBy(if (isTv) 16.dp else 12.dp),
            contentPadding = PaddingValues(vertical = 8.dp, horizontal = 4.dp),
        ) {
            items(games, key = { "board-${it.id}" }) { g ->
                val top = board?.get(g.id).orEmpty()
                val shape = BenflixShapes.Card
                Surface(
                    onClick = g.open,
                    shape = ClickableSurfaceDefaults.shape(shape),
                    scale = ClickableSurfaceDefaults.scale(focusedScale = 1f),
                    border =
                        ClickableSurfaceDefaults.border(
                            focusedBorder = Border(BorderStroke(3.dp, BenflixColors.Focus), shape = shape),
                        ),
                    colors =
                        ClickableSurfaceDefaults.colors(
                            containerColor = BenflixColors.Raised,
                            focusedContainerColor = BenflixColors.Raised,
                        ),
                    modifier =
                        Modifier
                            .glowFocus(shape)
                            .width(if (isTv) 220.dp else 180.dp)
                            .onFocusChanged {
                                if (it.isFocused) {
                                    onFocus(
                                        GamePreview(
                                            key = "board-${g.id}",
                                            kicker = "Leaderboard · all time",
                                            title = g.title,
                                            line = if (g.mine > 0) "Your best ${"%,d".format(g.mine)}" else "You haven't played yet",
                                            best = top,
                                        ),
                                    )
                                }
                            },
                ) {
                    Column(
                        verticalArrangement = Arrangement.spacedBy(4.dp),
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Text(stringResource(R.string.fa_trophy), fontFamily = FontAwesome, fontSize = 13.sp, color = BenflixColors.Soft)
                            Text(
                                g.title,
                                fontSize = BenflixType.body,
                                fontWeight = FontWeight.Medium,
                                color = BenflixColors.Text,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                        if (board == null) {
                            Text("Loading…", fontSize = BenflixType.small, color = BenflixColors.Muted)
                        } else if (top.isEmpty()) {
                            Text("No scores yet", fontSize = BenflixType.small, color = BenflixColors.Muted)
                        }
                        top.take(3).forEachIndexed { i, e ->
                            BoardScoreLine("${i + 1}. ${e.name.uppercase()}", e.score)
                        }
                        // Your place, when you're not already in the top 3
                        val place = myName?.let { n -> top.indexOfFirst { it.name.equals(n, ignoreCase = true) } } ?: -1
                        if (g.mine > 0 && place !in 0..2) {
                            BoardScoreLine(if (place >= 0) "${place + 1}. YOU" else "YOU", g.mine, muted = true)
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun BoardScoreLine(
    left: String,
    score: Int,
    muted: Boolean = false,
) {
    Row(Modifier.fillMaxWidth()) {
        Text(
            left,
            fontSize = BenflixType.small,
            fontWeight = FontWeight.Medium,
            color = if (muted) BenflixColors.Muted else BenflixColors.Text,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f),
        )
        Text(
            "%,d".format(score),
            fontSize = BenflixType.small,
            fontWeight = FontWeight.Medium,
            color = if (muted) BenflixColors.Muted else BenflixColors.Text,
        )
    }
}

/** A small square in the game's colour with its icon, used on the redesigned tiles */
@Composable
internal fun GameIconSquare(
    colors: List<Color>,
    icon: Int?,
    size: Dp = 28.dp,
) {
    Box(
        contentAlignment = Alignment.Center,
        modifier =
            Modifier
                .size(size)
                .background(colors.firstOrNull() ?: BenflixColors.Line, BenflixShapes.Small),
    ) {
        Text(
            text = stringResource(icon ?: R.string.fa_bolt),
            fontFamily = FontAwesome,
            fontSize = (size.value * 0.5f).sp,
            color = Color.Black.copy(alpha = .75f),
        )
    }
}

/** A game picked somewhere else (like Search) that the Games page should open once its list is ready */
object PendingGameOpen {
    @Volatile
    var id: Int? = null
}

/** The word on a "works with" chip */
internal fun playWithWord(kind: PlayWith): String =
    when (kind) {
        PlayWith.REMOTE -> "Remote"
        PlayWith.CONTROLLER -> "Controller"
        PlayWith.PHONE -> "Phone"
    }
