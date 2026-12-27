package com.github.damontecres.wholphin.ui.games.puzzles

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil3.compose.AsyncImage
import com.github.damontecres.wholphin.services.NavigationManager
import com.github.damontecres.wholphin.ui.games.look.EndPlace
import com.github.damontecres.wholphin.ui.games.look.GamePhone
import com.github.damontecres.wholphin.ui.games.look.GameStage
import com.github.damontecres.wholphin.ui.games.look.SIDE
import com.github.damontecres.wholphin.ui.games.look.WordButton
import com.github.damontecres.wholphin.ui.games.look.at
import com.github.damontecres.wholphin.ui.games.party.Words
import com.github.damontecres.wholphin.ui.games.turns.TurnPlayer
import com.github.damontecres.wholphin.ui.games.turns.WhoIsPlaying
import com.github.damontecres.wholphin.ui.nav.Destination
import com.github.damontecres.wholphin.ui.theme.BenflixColors
import com.github.damontecres.wholphin.ui.theme.BenflixShapes
import com.github.damontecres.wholphin.ui.theme.Glowfin
import com.github.damontecres.wholphin.ui.tryRequestFocus
import com.github.damontecres.wholphin.util.launch
import com.github.damontecres.wholphin.util.rememberCoroutineScope
import kotlinx.coroutines.CancellationException
import org.jellyfin.sdk.api.client.ApiClient
import org.jellyfin.sdk.api.client.extensions.userLibraryApi
import timber.log.Timber
import javax.inject.Inject
import javax.inject.Singleton

val PuzzleGold = Color(0xFFFFC94D)
val PuzzleBg get() = BenflixColors.PlainPage
val PuzzleAqua get() = Glowfin.Aqua

/** One right answer in a run, for the end screen's "Your run" posters */
data class RunPick(
    val title: PuzzleTitle,
    /** What shows on its corner, like "+300" or its year */
    val badge: String,
)

/** "Watch it after": open the answer's page, or add it to My List (Ben's pick) */
@Singleton
class PuzzleActions
    @Inject
    constructor(
        private val navigationManager: NavigationManager,
        private val api: ApiClient,
    ) {
        fun leave() = navigationManager.goBack()

        fun open(title: PuzzleTitle) = navigationManager.navigateTo(Destination.MediaItem(title.id, title.kind))

        suspend fun addToMyList(title: PuzzleTitle): Boolean =
            try {
                api.userLibraryApi.markFavoriteItem(title.id)
                true
            } catch (ex: CancellationException) {
                throw ex
            } catch (ex: Exception) {
                Timber.w(ex, "Couldn't add %s to My List", title.name)
                false
            }
    }

/** A puzzle's plain page: who is playing first, and then the game */
@Composable
internal fun PuzzlePage(
    title: String,
    people: List<TurnPlayer>,
    onStart: (List<TurnPlayer>) -> Unit,
    onLeave: () -> Unit,
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit,
) {
    Box(modifier.fillMaxSize().background(BenflixColors.PlainPage)) {
        if (people.isEmpty()) {
            WhoIsPlaying(title = title, least = 1, most = PUZZLE_PEOPLE, onStart = onStart, onLeave = onLeave)
        } else {
            content()
        }
    }
}

@Composable
internal fun PuzzleMessage(text: String) {
    Box(contentAlignment = Alignment.Center, modifier = Modifier.fillMaxSize().padding(24.dp)) {
        Words(text, 18.sp, color = BenflixColors.Soft, align = TextAlign.Center)
    }
}

/** A poster with rounded corners (2:3) */
@Composable
fun PuzzlePoster(
    url: String?,
    name: String,
    modifier: Modifier = Modifier,
) {
    Box(
        modifier
            .aspectRatio(2f / 3f)
            .clip(BenflixShapes.Card)
            .background(BenflixColors.Raised),
    ) {
        AsyncImage(model = url, contentDescription = name, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize())
    }
}

/**
 * The end of a run for one person (Ben's pick: the better end screen): how it went, the posters of every title you
 * got right with what each earned, and "The one that got you" with Open and My List.
 */
@Composable
internal fun PuzzleOver(
    title: String,
    body: String,
    answer: PuzzleTitle?,
    actions: PuzzleActions,
    isTv: Boolean,
    buttons: List<Pair<String, () -> Unit>>,
    run: List<RunPick> = emptyList(),
    newBest: Boolean = false,
) {
    val focus = remember { FocusRequester() }
    LaunchedEffect(Unit) { if (isTv) focus.tryRequestFocus() }
    val words: @Composable () -> Unit = {
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            if (newBest) Words("New best", 16.sp, weight = FontWeight.SemiBold, color = PuzzleAqua, lines = 1)
            Words(title, if (title.length > 16) 30.sp else 40.sp, weight = FontWeight.SemiBold, lines = 2)
            Words(body, 18.sp, color = BenflixColors.Soft, lines = 4)
            Column(verticalArrangement = Arrangement.spacedBy(12.dp), modifier = Modifier.padding(top = 14.dp)) {
                buttons.chunked(2).forEachIndexed { r, row ->
                    Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        row.forEachIndexed { i, (label, act) ->
                            WordButton(
                                label,
                                act,
                                Modifier
                                    .weight(1f)
                                    .height(48.dp)
                                    .then(if (r == 0 && i == 0) Modifier.focusRequester(focus) else Modifier),
                            )
                        }
                        if (row.size == 1) Box(Modifier.weight(1f))
                    }
                }
            }
            if (answer != null) GotYou(answer, actions)
        }
    }
    if (isTv) {
        GameStage {
            Box(Modifier.at(SIDE, 40).width(384.dp)) { words() }
            if (run.isNotEmpty()) Box(Modifier.at(476, 52).width(436.dp)) { RunPosters(run.takeLast(8), 4) }
        }
    } else {
        GamePhone {
            words()
            if (run.isNotEmpty()) RunPosters(run.takeLast(6), 3)
        }
    }
}

@Composable
private fun GotYou(
    answer: PuzzleTitle,
    actions: PuzzleActions,
) {
    val scope = rememberCoroutineScope()
    var added by remember(answer.id) { mutableStateOf(false) }
    Row(
        horizontalArrangement = Arrangement.spacedBy(14.dp),
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier.padding(top = 18.dp),
    ) {
        PuzzlePoster(answer.poster, answer.name, Modifier.width(74.dp))
        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Words("The one that got you", 15.sp, color = BenflixColors.Muted, lines = 1)
            Words(answer.label, 16.sp, weight = FontWeight.SemiBold, lines = 2)
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                WordButton(
                    if (answer.isSeries) "Open show" else "Open movie",
                    { actions.open(answer) },
                    Modifier.size(126.dp, 40.dp),
                    size = 15,
                )
                WordButton(
                    if (added) "On My List" else "Add to My List",
                    { if (!added) scope.launch { added = actions.addToMyList(answer) } },
                    Modifier.size(146.dp, 40.dp),
                    size = 15,
                )
            }
        }
    }
}

@Composable
private fun RunPosters(
    run: List<RunPick>,
    perRow: Int,
) {
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Words("Your run", 15.sp, color = BenflixColors.Muted, lines = 1)
        run.chunked(perRow).forEach { row ->
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                row.forEach { pick ->
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(4.dp),
                        modifier = Modifier.weight(1f),
                    ) {
                        PuzzlePoster(pick.title.poster, pick.title.name, Modifier.fillMaxWidth())
                        if (pick.badge.isNotBlank()) Words(pick.badge, 15.sp, color = BenflixColors.Soft, lines = 1)
                    }
                }
                repeat(perRow - row.size) { Box(Modifier.weight(1f)) }
            }
        }
    }
}

/** "Not enough to play yet": a calm message in the middle of the screen with "Try again" */
@Composable
internal fun PuzzleNotEnough(
    title: String,
    message: String,
    isTv: Boolean,
    onAgain: () -> Unit,
) {
    val focus = remember { FocusRequester() }
    LaunchedEffect(Unit) { if (isTv) focus.tryRequestFocus() }
    Box(contentAlignment = Alignment.Center, modifier = Modifier.fillMaxSize().padding(24.dp)) {
        Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(14.dp)) {
            Words(title, 18.sp, color = BenflixColors.Soft, align = TextAlign.Center)
            Words("Not enough to play yet", 28.sp, weight = FontWeight.SemiBold, align = TextAlign.Center)
            Words(message, 18.sp, color = BenflixColors.Soft, align = TextAlign.Center, modifier = Modifier.widthIn(max = 520.dp))
            WordButton("Try again", onAgain, Modifier.size(190.dp, 48.dp).focusRequester(focus))
        }
    }
}

/** Where everyone ended, for the winner page */
internal fun PuzzleTable.places(note: (Int) -> String): List<EndPlace> =
    players.mapIndexed { i, p -> EndPlace(p, i, scores[i], note(scores[i])) }

/** "1 right", "12 right": the note most puzzles use */
internal fun rightNote(score: Int): String = "$score right"

/**
 * The "not enough to play" line. It only points at the anime switch when the switch is narrowing
 * the titles (on "Anime: mixed in" the switch can't help, so it isn't mentioned).
 */
fun notEnough(
    what: String,
    mode: AnimeMode,
): String =
    when (mode) {
        AnimeMode.MIXED -> "$what Add more to Tower, then try again."
        AnimeMode.ONLY -> "$what There isn't enough anime yet. Set the game's page to \"Anime: mixed in\"."
        AnimeMode.NONE -> "$what Set the game's page to \"Anime: mixed in\"."
    }
