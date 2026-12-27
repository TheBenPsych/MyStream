package com.github.damontecres.wholphin.ui.games

import android.content.Context
import android.net.Uri
import androidx.compose.animation.Crossfade
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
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
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import coil3.compose.AsyncImage
import com.github.damontecres.wholphin.data.ServerRepository
import com.github.damontecres.wholphin.services.GameLibraryClient
import com.github.damontecres.wholphin.services.ImageUrlService
import com.github.damontecres.wholphin.services.KidsMode
import com.github.damontecres.wholphin.ui.games.look.GameButton
import com.github.damontecres.wholphin.ui.games.look.GamePhone
import com.github.damontecres.wholphin.ui.games.look.GameStage
import com.github.damontecres.wholphin.ui.games.look.PhoneHead
import com.github.damontecres.wholphin.ui.games.look.SIDE
import com.github.damontecres.wholphin.ui.games.look.StageHead
import com.github.damontecres.wholphin.ui.games.look.WIDE
import com.github.damontecres.wholphin.ui.games.look.WinnerPage
import com.github.damontecres.wholphin.ui.games.look.WordButton
import com.github.damontecres.wholphin.ui.games.look.YourTurn
import com.github.damontecres.wholphin.ui.games.look.answerFill
import com.github.damontecres.wholphin.ui.games.look.answerWords
import com.github.damontecres.wholphin.ui.games.look.at
import com.github.damontecres.wholphin.ui.games.party.Words
import com.github.damontecres.wholphin.ui.games.puzzles.PuzzleActions
import com.github.damontecres.wholphin.ui.games.puzzles.PuzzleMessage
import com.github.damontecres.wholphin.ui.games.puzzles.PuzzleNotEnough
import com.github.damontecres.wholphin.ui.games.puzzles.PuzzleOver
import com.github.damontecres.wholphin.ui.games.puzzles.PuzzlePage
import com.github.damontecres.wholphin.ui.games.puzzles.PuzzleTable
import com.github.damontecres.wholphin.ui.games.puzzles.guessRounds
import com.github.damontecres.wholphin.ui.games.puzzles.lookAlikes
import com.github.damontecres.wholphin.ui.games.puzzles.places
import com.github.damontecres.wholphin.ui.games.puzzles.rowPoints
import com.github.damontecres.wholphin.ui.games.puzzles.twoToTake
import com.github.damontecres.wholphin.ui.games.turns.TurnPlayer
import com.github.damontecres.wholphin.ui.theme.BenflixColors
import com.github.damontecres.wholphin.ui.theme.BenflixShapes
import com.github.damontecres.wholphin.ui.touch.rememberIsTv
import com.github.damontecres.wholphin.ui.tryRequestFocus
import com.github.damontecres.wholphin.util.WholphinDispatchers
import com.github.damontecres.wholphin.util.launch
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import org.jellyfin.sdk.api.client.ApiClient
import org.jellyfin.sdk.api.client.extensions.itemsApi
import org.jellyfin.sdk.model.api.BaseItemDto
import org.jellyfin.sdk.model.api.ImageType
import org.jellyfin.sdk.model.api.ItemFields
import org.jellyfin.sdk.model.api.ItemSortBy
import org.jellyfin.sdk.model.api.PersonKind
import org.jellyfin.sdk.model.api.request.GetItemsRequest
import timber.log.Timber
import javax.inject.Inject

/** How a round gives its clue: each round is a different one in turn */
enum class ClueKind { PICTURE, CLUES, POSTER, SCENE }

data class GuessRound(
    val number: Int,
    val kind: ClueKind,
    /** Pictures from very blurry to sharp (PICTURE rounds) */
    val pictures: List<String> = emptyList(),
    /** Clues, hardest first (CLUES rounds): one more shows every few seconds */
    val clues: List<String> = emptyList(),
    /** The poster (POSTER rounds) or the scene (SCENE rounds) */
    val picture: String? = null,
    /** Shown if Tower can't take a frame from the file (SCENE rounds) */
    val fallback: String? = null,
    val choices: List<String>,
    val answer: String,
)

sealed interface GuessState {
    data object Loading : GuessState

    data class NotEnough(
        val message: String,
    ) : GuessState

    data class Playing(
        val round: GuessRound,
        /** How many movies this game has */
        val rounds: Int,
        val table: PuzzleTable,
        val best: Int,
        /** The choice picked this round, once the person picked */
        val picked: String? = null,
        val pointsThisRound: Int = 0,
        /** The two names "Take two away" took (empty until it's pressed) */
        val gone: Set<String> = emptySet(),
    ) : GuessState

    data class Finished(
        val table: PuzzleTable,
        val rounds: Int,
        val best: Int,
        val newBest: Boolean,
        val correct: Int,
    ) : GuessState
}

/**
 * Glowfin "Guess the movie" (Ben 2026-12-07: Guess the movie, Movie riddle, Poster puzzle and Scene by scene
 * folded into one): 10 rounds, each a different kind in turn: a blurry picture that gets sharper, clues that
 * get easier, a poster under tiles that flip away, and a real scene from the movie. Pick from four; faster
 * answers score more, a third right answer in a row counts double, and "Take two away" leaves two names for
 * half the points. More people take turns, a movie each, and everyone gets the same number. Kids only gets Kids
 * titles (the Kids filter already covers every list from Tower).
 */
@HiltViewModel
class GuessTheMovieViewModel
    @Inject
    constructor(
        @param:ApplicationContext context: Context,
        private val api: ApiClient,
        private val serverRepository: ServerRepository,
        private val imageUrlService: ImageUrlService,
        private val puzzlePool: com.github.damontecres.wholphin.ui.games.puzzles.PuzzlePool,
        private val helper: GameLibraryClient,
        val actions: PuzzleActions,
    ) : ViewModel() {
        private val prefs = context.getSharedPreferences("benflix_games", Context.MODE_PRIVATE)

        private val _state = MutableStateFlow<GuessState>(GuessState.Loading)
        val state: StateFlow<GuessState> = _state

        private var pool: List<BaseItemDto> = emptyList()
        private var rounds: List<GuessRound> = emptyList()
        private var index = 0
        private var correct = 0
        private var table = PuzzleTable(emptyList())
        private val _people = MutableStateFlow<List<TurnPlayer>>(emptyList())
        val people: StateFlow<List<TurnPlayer>> = _people
        private var roundStarted = 0L

        /** Tower can take real frames from the movie files */
        private var realScenes = false

        fun begin(players: List<TurnPlayer>) {
            _people.value = players
            start()
        }

        /** Back to "Who's playing?" */
        fun changePlayers() {
            _people.value = emptyList()
        }

        fun start() {
            _state.value = GuessState.Loading
            viewModelScope.launch {
                try {
                    pool = withContext(WholphinDispatchers.IO) { loadMovies() }
                    realScenes =
                        withTimeoutOrNull(4_000) {
                            try {
                                helper.getJson("/api/scenes/ok").optBoolean("ok")
                            } catch (ex: CancellationException) {
                                throw ex
                            } catch (_: Exception) {
                                false
                            }
                        } == true
                    val people = _people.value
                    val built = buildRounds(pool, guessRounds(people.size))
                    // Everyone gets the same number of movies
                    rounds = built.take(built.size - built.size % people.size.coerceAtLeast(1))
                    if (rounds.size < MIN_ROUNDS) {
                        _state.value =
                            GuessState.NotEnough(
                                "You need at least ${maxOf(MIN_ROUNDS, people.size)} movies with pictures to play.",
                            )
                        return@launch
                    }
                    index = 0
                    correct = 0
                    table = PuzzleTable(people)
                    showRound()
                } catch (ex: CancellationException) {
                    throw ex
                } catch (ex: Exception) {
                    Timber.w(ex, "Guess the movie couldn't load")
                    _state.value = GuessState.NotEnough("Couldn't load movies from Tower. Try again in a moment.")
                }
            }
        }

        private fun showRound() {
            roundStarted = System.currentTimeMillis()
            _state.value = GuessState.Playing(rounds[index], rounds.size, table, best())
        }

        fun takeTwo() {
            val playing = _state.value as? GuessState.Playing ?: return
            if (playing.picked != null || playing.gone.isNotEmpty()) return
            _state.value = playing.copy(gone = twoToTake(playing.round.choices, playing.round.answer))
        }

        fun pick(choice: String) {
            val playing = _state.value as? GuessState.Playing ?: return
            if (playing.picked != null || choice in playing.gone) return
            val elapsed = System.currentTimeMillis() - roundStarted
            val points =
                if (choice == playing.round.answer) {
                    correct++
                    val fast = (MAX_POINTS - elapsed / POINTS_DROP_MS).toInt().coerceAtLeast(MIN_POINTS)
                    rowPoints(if (playing.gone.isEmpty()) fast else fast / 2, table.row)
                } else {
                    0
                }
            table = if (points > 0) table.right(points) else table.wrong()
            _state.value = playing.copy(picked = choice, table = table, pointsThisRound = points)
            viewModelScope.launch {
                delay(REVEAL_MS)
                next()
            }
        }

        private fun next() {
            index++
            if (index < rounds.size) {
                table = table.next()
                showRound()
            } else {
                // Only somebody alone plays for their own best
                val score = if (table.alone) table.score else 0
                val best = prefs.getInt(bestKey(), 0)
                val newBest = score > best
                if (newBest) prefs.edit().putInt(bestKey(), score).apply()
                _state.value = GuessState.Finished(table, rounds.size, maxOf(best, score), newBest, correct)
            }
        }

        fun best(): Int = prefs.getInt(bestKey(), 0)

        private fun bestKey(): String {
            val profile =
                when {
                    KidsMode.isActive -> "kids"
                    else -> serverRepository.currentUser?.id?.toString() ?: "guest"
                }
            return "${profile}_GUESS_THE_MOVIE"
        }

        private suspend fun loadMovies(): List<BaseItemDto> =
            // "Anime only" loads straight from the anime libraries, so there's always enough to play
            // Watched ones first, then anything
            (puzzlePool.animeParents() ?: listOf(null))
                .flatMap { parent -> listOf(parent to true, parent to null) }
                .flatMap { (parent, watched) ->
                    api.itemsApi
                        .getItems(
                            GetItemsRequest(
                                enableTotalRecordCount = false,
                                userId = serverRepository.currentUser?.id,
                                parentId = parent,
                                isPlayed = watched,
                                includeItemTypes = puzzlePool.animeTypes(),
                                recursive = true,
                                imageTypes = listOf(ImageType.BACKDROP),
                                sortBy = listOf(ItemSortBy.RANDOM),
                                fields = listOf(ItemFields.OVERVIEW, ItemFields.PEOPLE, ItemFields.GENRES, ItemFields.TAGLINES),
                                limit = POOL_SIZE,
                            ),
                        ).content.items
                }.let { items ->
                    val keep = puzzlePool.animeKeeper()
                    items.filter { keep(it.id) }
                }.filter { !it.name.isNullOrBlank() }
                .distinctBy { it.name }

        private fun buildRounds(
            movies: List<BaseItemDto>,
            count: Int,
        ): List<GuessRound> {
            if (movies.size < CHOICES) return emptyList()
            val dealt = puzzlePool.freshFirst(GAME_KEY, movies, { it.userData?.played == true }) { it.id }.take(count)
            return dealt.mapIndexedNotNull { i, movie ->
                val answer = movie.name ?: return@mapIndexedNotNull null
                puzzlePool.saw(GAME_KEY, movie.id)
                // Wrong answers like the right one (same genres, around the same year), so it's not a guess by elimination
                val others =
                    lookAlikes(movie, movies, CHOICES - 1, { it.name.orEmpty() }, { it.genres.orEmpty() }, { it.productionYear })
                        .mapNotNull { it.name }
                val choices = (others + answer).shuffled()
                val clues = clues(movie)
                val poster =
                    movie.imageTags?.get(ImageType.PRIMARY)?.let { tag ->
                        imageUrlService.getItemImageUrl(
                            itemId = movie.id,
                            imageType = ImageType.PRIMARY,
                            maxWidth = POSTER_WIDTH,
                            tag = tag,
                        )
                    }
                val scene = scene(movie)
                // Each round a different kind in turn; one this movie can't do falls back to the blurry picture
                val kind =
                    when {
                        i % 4 == 1 && clues.size >= 2 -> ClueKind.CLUES
                        i % 4 == 2 && poster != null -> ClueKind.POSTER
                        i % 4 == 3 && scene != null -> ClueKind.SCENE
                        else -> ClueKind.PICTURE
                    }
                val sharp =
                    imageUrlService.getItemImageUrl(
                        itemId = movie.id,
                        imageType = ImageType.BACKDROP,
                        maxWidth = PICTURE_WIDTH,
                        tag = movie.backdropImageTags?.firstOrNull(),
                        imageIndex = 0,
                    )
                GuessRound(
                    number = i + 1,
                    kind = kind,
                    pictures =
                        if (kind == ClueKind.PICTURE) {
                            BLUR_STEPS.mapNotNull { blur ->
                                imageUrlService.getItemImageUrl(
                                    itemId = movie.id,
                                    imageType = ImageType.BACKDROP,
                                    maxWidth = PICTURE_WIDTH,
                                    blur = blur.takeIf { it > 0 },
                                    tag = movie.backdropImageTags?.firstOrNull(),
                                    imageIndex = 0,
                                )
                            }
                        } else {
                            emptyList()
                        },
                    clues = if (kind == ClueKind.CLUES) clues else emptyList(),
                    picture =
                        when (kind) {
                            ClueKind.POSTER -> poster
                            ClueKind.SCENE -> scene
                            else -> null
                        },
                    fallback = sharp,
                    choices = choices,
                    answer = answer,
                )
            }
        }

        /** A real frame Tower takes from the movie file, or a second background picture; null if neither */
        private fun scene(movie: BaseItemDto): String? {
            if (realScenes) {
                val id = movie.id.toString().replace("-", "")
                return "${helper.address}/api/scenes/$id/${(0 until SCENE_FRAMES).random()}.jpg?api_key=${Uri.encode(helper.token)}"
            }
            val tags = movie.backdropImageTags.orEmpty()
            if (tags.size < 2) return null
            return imageUrlService.getItemImageUrl(
                itemId = movie.id,
                imageType = ImageType.BACKDROP,
                maxWidth = PICTURE_WIDTH,
                tag = tags[1],
                imageIndex = 1,
            )
        }

        /** Three clues, hardest first: the year and kind of movie, then the story, then who's in it */
        private fun clues(movie: BaseItemDto): List<String> {
            val name = movie.name.orEmpty()
            // Hide the title, and its series name too ("Harry Potter"), so a clue doesn't give it away
            val series = name.substringBefore(":").trim()

            fun hide(text: String): String {
                var out = if (name.length > 2) text.replace(name, "▇▇▇▇", ignoreCase = true) else text
                if (series.length > 3 && series != name) out = out.replace(series, "▇▇▇▇", ignoreCase = true)
                return out
            }
            val genres = movie.genres.orEmpty().take(2)
            val first =
                buildString {
                    append("A ")
                    movie.productionYear?.let { append("$it ") }
                    append(if (genres.isEmpty()) "movie" else genres.joinToString(" and ").lowercase() + " movie")
                    movie.taglines
                        ?.firstOrNull()
                        ?.takeIf { it.isNotBlank() }
                        ?.let { append(":\n“${hide(it)}”") }
                }
            val plot =
                movie.overview
                    ?.split(Regex("(?<=[.!?])\\s+"))
                    ?.firstOrNull()
                    ?.takeIf { it.length > 20 }
                    ?.let { "“${hide(it)}”" }
            val cast =
                movie.people
                    .orEmpty()
                    .filter { it.type == PersonKind.ACTOR }
                    .mapNotNull { it.name }
                    .take(CAST_SHOWN)
                    .takeIf { it.isNotEmpty() }
                    ?.let { "Starring " + it.joinToString(", ") }
            return listOfNotNull(first, plot, cast)
        }

        companion object {
            private const val GAME_KEY = "GUESS_THE_MOVIE"
            private const val POOL_SIZE = 60
            private const val MIN_ROUNDS = 4
            private const val CHOICES = 4
            private const val CAST_SHOWN = 3
            private const val MAX_POINTS = 1_000L
            private const val MIN_POINTS = 300
            private const val POINTS_DROP_MS = 25L
            private const val REVEAL_MS = 1_800L
            private const val PICTURE_WIDTH = 960
            private const val POSTER_WIDTH = 500
            private const val SCENE_FRAMES = 6

            /** A new clue every 5 seconds (CLUES rounds) */
            const val CLUE_MS = 5_000L

            /** A tile flips off the poster this often, and at most this many of the 16 (POSTER rounds) */
            const val TILE_MS = 900L
            const val TILES_OPEN = 10

            /** How blurry the picture is at each step (0 = sharp) */
            val BLUR_STEPS = listOf(60, 35, 20, 10, 4, 0)

            /** How long each blur step stays on screen */
            const val STEP_MS = 2_000L
        }
    }

private const val TITLE = "Guess the movie"

@Composable
fun GuessTheMoviePage(
    modifier: Modifier = Modifier,
    viewModel: GuessTheMovieViewModel = hiltViewModel(),
) {
    val state by viewModel.state.collectAsState()
    val people by viewModel.people.collectAsState()
    val isTv = rememberIsTv()
    PuzzlePage(TITLE, people, viewModel::begin, viewModel.actions::leave, modifier) {
        when (val s = state) {
            GuessState.Loading -> {
                PuzzleMessage("Picking movies from your library…")
            }

            is GuessState.NotEnough -> {
                PuzzleNotEnough(TITLE, s.message, isTv, viewModel::start)
            }

            is GuessState.Playing -> {
                GuessPlay(s, isTv, viewModel::pick, viewModel::takeTwo)
            }

            is GuessState.Finished -> {
                val buttons = listOf("Play again" to viewModel::start, "Change players" to viewModel::changePlayers)
                if (s.table.alone) {
                    PuzzleOver(
                        title = points(s.table.score),
                        body = "You got ${s.correct} of ${s.rounds} right. Your best is ${points(s.best)}.",
                        answer = null,
                        actions = viewModel.actions,
                        isTv = isTv,
                        buttons = buttons,
                        newBest = s.newBest,
                    )
                } else {
                    WinnerPage(TITLE, isTv, s.table.places(::points), buttons)
                }
            }
        }
    }
}

private fun points(score: Int): String = "%,d points".format(score)

/** The line next to "Take two away": what waiting does, and then how it went */
private fun guessLine(s: GuessState.Playing): String =
    when {
        s.picked == s.round.answer -> "Right! +%,d points".format(s.pointsThisRound)
        s.picked != null -> "It was ${s.round.answer}"
        s.gone.isNotEmpty() -> "This one is worth half the points now."
        s.table.row >= 2 -> "${s.table.row} in a row! This one counts double."
        s.round.kind == ClueKind.PICTURE -> "The picture gets sharper as you wait."
        s.round.kind == ClueKind.CLUES -> "Another clue comes as you wait."
        s.round.kind == ClueKind.POSTER -> "More of the poster opens as you wait."
        else -> "This is a scene from the movie."
    }

@Composable
private fun GuessPlay(
    s: GuessState.Playing,
    isTv: Boolean,
    onPick: (String) -> Unit,
    onTakeTwo: () -> Unit,
) {
    val round = s.round
    val first = remember(round.number) { FocusRequester() }
    LaunchedEffect(round.number, s.gone) { if (isTv) first.tryRequestFocus() }
    val note = "Movie ${round.number} of ${s.rounds}"
    val lineColor = if (s.picked == null) BenflixColors.Muted else BenflixColors.Text
    val who: @Composable (Modifier) -> Unit = { modifier ->
        if (s.table.alone) {
            Column(modifier) {
                Words("Which movie is this?", 18.sp, weight = FontWeight.SemiBold, lines = 1)
                Words(
                    if (s.best > 0) "Your best is ${points(s.best)}" else "Faster answers get more points",
                    15.sp,
                    color = BenflixColors.Muted,
                    lines = 1,
                )
            }
        } else {
            YourTurn(s.table.player, s.table.at, points(s.table.score), modifier)
        }
    }
    if (isTv) {
        // A poster is narrow; a scene and the clues need more room
        val wide = if (round.kind == ClueKind.POSTER) 264 else 440
        val x = SIDE + wide + 40
        val room = SIDE + WIDE - x
        GameStage {
            StageHead(TITLE, note)
            if (s.table.alone) {
                Words(
                    "%,d".format(s.table.score),
                    28.sp,
                    weight = FontWeight.SemiBold,
                    align = TextAlign.End,
                    lines = 1,
                    modifier = Modifier.at(SIDE, 17).width(WIDE.dp),
                )
            }
            Clue(s, true, Modifier.at(SIDE, if (round.kind == ClueKind.POSTER) 96 else 162).width(wide.dp))
            who(Modifier.at(x, 92).width(room.dp))
            Column(verticalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.at(x, 162).width(room.dp)) {
                GuessChoices(s, first, 58, onPick)
            }
            WordButton(
                if (s.gone.isEmpty()) "Take two away" else "Two are gone",
                onTakeTwo,
                Modifier.at(x, 446).size(180.dp, 46.dp),
                size = 16,
                enabled = s.picked == null && s.gone.isEmpty(),
            )
            Box(contentAlignment = Alignment.CenterStart, modifier = Modifier.at(x + 196, 440).size((room - 196).dp, 58.dp)) {
                Words(guessLine(s), 16.sp, color = lineColor, lines = 2)
            }
        }
    } else {
        GamePhone {
            PhoneHead(TITLE, note) {
                if (s.table.alone) Words("%,d".format(s.table.score), 24.sp, weight = FontWeight.SemiBold, lines = 1)
            }
            who(Modifier)
            Clue(s, false, if (round.kind == ClueKind.POSTER) Modifier.width(190.dp) else Modifier.fillMaxWidth())
            Words(guessLine(s), 16.sp, color = lineColor, lines = 2)
            GuessChoices(s, first, 54, onPick)
            WordButton(
                if (s.gone.isEmpty()) "Take two away" else "Two are gone",
                onTakeTwo,
                Modifier.fillMaxWidth().height(48.dp),
                size = 16,
                enabled = s.picked == null && s.gone.isEmpty(),
            )
            Words("Taking two away leaves half the points.", 14.sp, color = BenflixColors.Muted)
        }
    }
}

/** The four names, one under the other. A name that was taken away leaves its place empty, so nothing jumps. */
@Composable
private fun GuessChoices(
    s: GuessState.Playing,
    first: FocusRequester,
    tall: Int,
    onPick: (String) -> Unit,
) {
    val firstLeft = s.round.choices.firstOrNull { it !in s.gone }
    s.round.choices.forEachIndexed { i, choice ->
        val right = choice == s.round.answer
        val mine = choice == s.picked
        GameButton(
            onClick = { onPick(choice) },
            enabled = choice !in s.gone,
            fill =
                when {
                    s.picked == null || choice in s.gone -> null
                    mine && !right -> BenflixColors.Line
                    else -> answerFill(right)
                },
            onFill = if (mine && !right) BenflixColors.Text else answerWords(right),
            modifier =
                Modifier
                    .fillMaxWidth()
                    .height(tall.dp)
                    .then(if (choice == firstLeft) Modifier.focusRequester(first) else Modifier),
        ) { color ->
            if (choice !in s.gone) {
                Row(
                    horizontalArrangement = Arrangement.spacedBy(16.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 20.dp),
                ) {
                    Words("${i + 1}", 16.sp, color = color.copy(alpha = .65f), lines = 1)
                    Words(
                        choice,
                        if (choice.length > 34) 16.sp else 20.sp,
                        weight = FontWeight.SemiBold,
                        color = color,
                        lines = 2,
                        modifier = Modifier.weight(1f),
                    )
                }
            }
        }
    }
}

/** What there is to guess from */
@Composable
private fun Clue(
    s: GuessState.Playing,
    isTv: Boolean,
    modifier: Modifier,
) {
    val round = s.round
    val frame = modifier.clip(BenflixShapes.Card).background(BenflixColors.Raised)
    when (round.kind) {
        ClueKind.PICTURE -> {
            // The picture gets sharper every couple of seconds, and sharp right away once you pick
            var step by remember(round.number) { mutableIntStateOf(0) }
            LaunchedEffect(round.number) {
                while (step < round.pictures.lastIndex) {
                    delay(GuessTheMovieViewModel.STEP_MS)
                    step++
                }
            }
            val shown = if (s.picked != null) round.pictures.lastIndex else step
            Crossfade(
                targetState = round.pictures.getOrNull(shown),
                label = "guess-picture",
                modifier = frame.aspectRatio(16f / 9f),
            ) { url ->
                AsyncImage(model = url, contentDescription = null, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize())
            }
        }

        ClueKind.SCENE -> {
            var url by remember(round.number) { mutableStateOf(round.picture) }
            AsyncImage(
                model = url,
                onError = { if (url != round.fallback) url = round.fallback },
                contentDescription = "A scene",
                contentScale = ContentScale.Crop,
                modifier = frame.aspectRatio(16f / 9f),
            )
        }

        ClueKind.POSTER -> {
            PosterTiles(round, open = s.picked != null, frame.aspectRatio(2f / 3f))
        }

        ClueKind.CLUES -> {
            var shown by remember(round.number) { mutableIntStateOf(1) }
            LaunchedEffect(round.number) {
                while (shown < round.clues.size) {
                    delay(GuessTheMovieViewModel.CLUE_MS)
                    shown++
                }
            }
            Column(
                verticalArrangement = Arrangement.spacedBy(12.dp),
                modifier = frame.then(if (isTv) Modifier.height(330.dp) else Modifier).padding(20.dp),
            ) {
                round.clues.take(if (s.picked != null) round.clues.size else shown).forEach { clue ->
                    Words(clue, if (isTv) 18.sp else 16.sp, lines = 6)
                }
            }
        }
    }
}

/** The poster under 16 tiles. They open one by one, but the whole poster never shows until you pick. */
@Composable
private fun PosterTiles(
    round: GuessRound,
    open: Boolean,
    modifier: Modifier,
) {
    var opened by remember(round.number) { mutableIntStateOf(0) }
    val order = remember(round.number) { (0 until 16).shuffled() }
    LaunchedEffect(round.number) {
        while (opened < GuessTheMovieViewModel.TILES_OPEN) {
            delay(GuessTheMovieViewModel.TILE_MS)
            opened++
        }
    }
    val gone = if (open) order.toSet() else order.take(opened).toSet()
    Box(modifier) {
        AsyncImage(
            model = round.picture,
            contentDescription = null,
            contentScale = ContentScale.Crop,
            modifier = Modifier.fillMaxSize(),
        )
        Column(Modifier.fillMaxSize()) {
            repeat(4) { r ->
                Row(Modifier.weight(1f).fillMaxWidth()) {
                    repeat(4) { c ->
                        Box(
                            Modifier
                                .weight(1f)
                                .fillMaxHeight()
                                .background(if (r * 4 + c in gone) Color.Transparent else BenflixColors.PlainPage)
                                .padding(1.dp)
                                .background(if (r * 4 + c in gone) Color.Transparent else TileColor),
                        )
                    }
                }
            }
        }
    }
}

/** The tiles over a poster: the logo's darkest blue */
private val TileColor = Color(0xFF1B1E40)
