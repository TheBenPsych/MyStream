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
import androidx.compose.foundation.layout.widthIn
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
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import androidx.tv.material3.ButtonDefaults
import androidx.tv.material3.MaterialTheme
import androidx.tv.material3.Text
import coil3.compose.AsyncImage
import com.github.damontecres.wholphin.data.ServerRepository
import com.github.damontecres.wholphin.services.GameLibraryClient
import com.github.damontecres.wholphin.services.ImageUrlService
import com.github.damontecres.wholphin.services.KidsMode
import com.github.damontecres.wholphin.ui.games.puzzles.lookAlikes
import com.github.damontecres.wholphin.ui.games.puzzles.rowPoints
import com.github.damontecres.wholphin.ui.games.puzzles.twoToTake
import com.github.damontecres.wholphin.ui.theme.BenflixColors
import com.github.damontecres.wholphin.ui.theme.BenflixFont
import com.github.damontecres.wholphin.ui.theme.BenflixRed
import com.github.damontecres.wholphin.ui.theme.BenflixShapes
import com.github.damontecres.wholphin.ui.theme.BenflixType
import com.github.damontecres.wholphin.ui.theme.Button
import com.github.damontecres.wholphin.ui.theme.glowfinButtonColors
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
import org.jellyfin.sdk.model.api.BaseItemKind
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
        val score: Int,
        /** The choice picked this round, once the person picked */
        val picked: String? = null,
        val pointsThisRound: Int = 0,
        /** The two names "Take two away" took (empty until it's pressed) */
        val gone: Set<String> = emptySet(),
        /** Right answers in a row before this round */
        val row: Int = 0,
    ) : GuessState

    data class Finished(
        val score: Int,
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
 * half the points. Kids only gets Kids titles (the Kids filter already covers every list from Tower).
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
    ) : ViewModel() {
        private val prefs = context.getSharedPreferences("benflix_games", Context.MODE_PRIVATE)

        private val _state = MutableStateFlow<GuessState>(GuessState.Loading)
        val state: StateFlow<GuessState> = _state

        private var pool: List<BaseItemDto> = emptyList()
        private var rounds: List<GuessRound> = emptyList()
        private var index = 0
        private var score = 0
        private var correct = 0
        private var row = 0
        private var roundStarted = 0L

        /** Tower can take real frames from the movie files */
        private var realScenes = false

        init {
            start()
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
                    rounds = buildRounds(pool)
                    if (rounds.size < MIN_ROUNDS) {
                        _state.value = GuessState.NotEnough("You need at least 4 movies with pictures to play.")
                        return@launch
                    }
                    index = 0
                    score = 0
                    correct = 0
                    row = 0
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
            _state.value = GuessState.Playing(rounds[index], score, row = row)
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
                    rowPoints(if (playing.gone.isEmpty()) fast else fast / 2, row++)
                } else {
                    row = 0
                    0
                }
            score += points
            _state.value = playing.copy(picked = choice, score = score, pointsThisRound = points)
            viewModelScope.launch {
                delay(REVEAL_MS)
                next()
            }
        }

        private fun next() {
            index++
            if (index < rounds.size) {
                showRound()
            } else {
                val best = prefs.getInt(bestKey(), 0)
                val newBest = score > best
                if (newBest) prefs.edit().putInt(bestKey(), score).apply()
                _state.value = GuessState.Finished(score, maxOf(best, score), newBest, correct)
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

        private fun buildRounds(movies: List<BaseItemDto>): List<GuessRound> {
            if (movies.size < CHOICES) return emptyList()
            val dealt = puzzlePool.freshFirst(GAME_KEY, movies, { it.userData?.played == true }) { it.id }.take(ROUNDS)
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
            private const val ROUNDS = 10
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

@Composable
fun GuessTheMoviePage(
    modifier: Modifier = Modifier,
    viewModel: GuessTheMovieViewModel = hiltViewModel(),
) {
    val state by viewModel.state.collectAsState()
    val isTv = rememberIsTv()
    Box(
        contentAlignment = Alignment.TopCenter,
        modifier =
            modifier
                .fillMaxSize()
                .background(BenflixColors.PlainPage)
                .padding(horizontal = if (isTv) 48.dp else 16.dp, vertical = if (isTv) 24.dp else 12.dp),
    ) {
        FitScreen(isTv) { GuessContent(state, isTv, viewModel) }
    }
}

@Composable
private fun GuessContent(
    state: GuessState,
    isTv: Boolean,
    viewModel: GuessTheMovieViewModel,
) {
    run {
        when (val s = state) {
            GuessState.Loading -> {
                Text("Picking movies from your library…", fontSize = 20.sp, color = Color.White)
            }

            is GuessState.NotEnough -> {
                EndCard(title = "Guess the movie", body = s.message, button = "Try again", onClick = viewModel::start)
            }

            is GuessState.Playing -> {
                RoundContent(s, isTv, viewModel::pick, viewModel::takeTwo)
            }

            is GuessState.Finished -> {
                EndCard(
                    title = if (s.newBest) "New best score!" else "Nice game!",
                    body = "You got ${s.correct} of 10 right and scored %,d points.\nYour best: %,d".format(s.score, s.best),
                    button = "Play again",
                    onClick = viewModel::start,
                )
            }
        }
    }
}

@Composable
private fun RoundContent(
    state: GuessState.Playing,
    isTv: Boolean,
    onPick: (String) -> Unit,
    onTakeTwo: () -> Unit,
) {
    val round = state.round
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(if (isTv) 16.dp else 12.dp),
        modifier = Modifier.widthIn(max = 1000.dp).fillMaxWidth(),
    ) {
        Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Text(
                text = "Guess the movie",
                fontFamily = BenflixFont,
                fontWeight = FontWeight.Bold,
                fontSize = BenflixType.pageTitle,
                color = Color.White,
                modifier = Modifier.weight(1f),
            )
            Text(
                text = "Round ${round.number}/10  ·  ★ %,d".format(state.score),
                fontSize = 18.sp,
                color = BenflixColors.Soft,
            )
        }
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
                val shown = if (state.picked != null) round.pictures.lastIndex else step
                Crossfade(
                    targetState = round.pictures.getOrNull(shown),
                    label = "guess-picture",
                    modifier =
                        (if (isTv) Modifier.height(tvPictureHeight(0.4f)) else Modifier.fillMaxWidth())
                            .aspectRatio(16f / 9f)
                            .clip(BenflixShapes.Card)
                            .background(Color(0xFF1C1C1F)),
                ) { url ->
                    AsyncImage(
                        model = url,
                        contentDescription = null,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxSize(),
                    )
                }
            }

            ClueKind.SCENE -> {
                var url by remember(round.number) { mutableStateOf(round.picture) }
                AsyncImage(
                    model = url,
                    onError = { if (url != round.fallback) url = round.fallback },
                    contentDescription = "A scene",
                    contentScale = ContentScale.Crop,
                    modifier =
                        (if (isTv) Modifier.height(tvPictureHeight(0.4f)) else Modifier.fillMaxWidth())
                            .aspectRatio(16f / 9f)
                            .clip(BenflixShapes.Card)
                            .background(Color(0xFF1C1C1F)),
                )
            }

            ClueKind.POSTER -> {
                // Tiles flip off one by one, but the whole poster never shows until you pick
                var open by remember(round.number) { mutableIntStateOf(0) }
                val order = remember(round.number) { (0 until 16).shuffled() }
                LaunchedEffect(round.number) {
                    while (open < GuessTheMovieViewModel.TILES_OPEN) {
                        delay(GuessTheMovieViewModel.TILE_MS)
                        open++
                    }
                }
                val gone = if (state.picked != null) order.toSet() else order.take(open).toSet()
                Box(
                    modifier =
                        (if (isTv) Modifier.height(tvPictureHeight(0.4f)) else Modifier.fillMaxWidth(0.55f))
                            .aspectRatio(2f / 3f)
                            .clip(BenflixShapes.Card)
                            .background(Color(0xFF1C1C1F)),
                ) {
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
                                            .padding(1.dp)
                                            .background(if (r * 4 + c in gone) Color.Transparent else Color(0xFF2A2A2E)),
                                    )
                                }
                            }
                        }
                    }
                }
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
                    verticalArrangement = Arrangement.spacedBy(10.dp, Alignment.CenterVertically),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    modifier =
                        (if (isTv) Modifier.height(tvPictureHeight(0.4f)) else Modifier.fillMaxWidth())
                            .aspectRatio(16f / 7f)
                            .clip(BenflixShapes.Card)
                            .background(Color(0xFF1C1C1F))
                            .padding(20.dp),
                ) {
                    round.clues.take(if (state.picked != null) round.clues.size else shown).forEach { clue ->
                        Text(
                            text = clue,
                            fontSize = if (isTv) 20.sp else 16.sp,
                            lineHeight = if (isTv) 27.sp else 22.sp,
                            color = Color.White,
                            textAlign = TextAlign.Center,
                        )
                    }
                }
            }
        }
        // The answer shows above the choices (the space is kept so nothing jumps)
        Text(
            text =
                when (state.picked) {
                    null -> if (state.row >= 2) "${state.row} in a row! This one counts double." else " "
                    round.answer -> "Right! +${state.pointsThisRound}"
                    else -> "It was ${round.answer}"
                },
            fontSize = 20.sp,
            fontWeight = FontWeight.SemiBold,
            color = if (state.picked == round.answer) Color(0xFF46D37A) else Color.White,
            textAlign = TextAlign.Center,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
        )
        val firstFocus = remember(round.number) { FocusRequester() }
        LaunchedEffect(round.number, state.gone) { firstFocus.tryRequestFocus() }
        val firstLeft = round.choices.firstOrNull { it !in state.gone }
        // Two by two on TV, one per line on phones
        round.choices.chunked(if (isTv) 2 else 1).forEach { row ->
            Row(
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                modifier = Modifier.fillMaxWidth(if (isTv) 0.62f else 1f),
            ) {
                row.forEach { choice ->
                    val picked = state.picked
                    val color =
                        when {
                            picked == null -> Color(0xFF2A2A2E)
                            choice == round.answer -> Color(0xFF2E8B57)
                            choice == picked -> BenflixRed
                            else -> Color(0xFF2A2A2E)
                        }
                    Button(
                        onClick = { onPick(choice) },
                        enabled = choice !in state.gone,
                        colors =
                            ButtonDefaults.colors(
                                containerColor = color,
                                contentColor = Color.White,
                                focusedContainerColor = if (picked == null) Color.White else color,
                                focusedContentColor = if (picked == null) Color.Black else Color.White,
                            ),
                        modifier =
                            Modifier
                                .weight(1f)
                                .then(if (choice == firstLeft) Modifier.focusRequester(firstFocus) else Modifier),
                        scale = ButtonDefaults.scale(focusedScale = 1f),
                    ) {
                        Text(
                            text = if (choice in state.gone) " " else choice,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                            textAlign = TextAlign.Center,
                            modifier = Modifier.fillMaxWidth(),
                        )
                    }
                }
            }
        }
        // Stays in its place once used, so nothing on the screen jumps
        Button(
            onClick = onTakeTwo,
            enabled = state.picked == null && state.gone.isEmpty(),
            scale = ButtonDefaults.scale(focusedScale = 1f),
        ) {
            Text(if (state.gone.isEmpty()) "Take two away (half the points)" else "Two are gone")
        }
    }
}

@Composable
private fun EndCard(
    title: String,
    body: String,
    button: String,
    onClick: () -> Unit,
) {
    val focus = remember { FocusRequester() }
    // Kept here because the button can be picked before it starts watching for that, and then it stays dark
    var lit by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) { focus.tryRequestFocus() }
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(16.dp),
        modifier = Modifier.padding(top = 24.dp),
    ) {
        Text(title, fontFamily = BenflixFont, fontWeight = FontWeight.Bold, fontSize = BenflixType.pageTitle, color = Color.White)
        Text(body, fontSize = 20.sp, lineHeight = 28.sp, color = BenflixColors.Soft, textAlign = TextAlign.Center)
        Button(
            onClick = onClick,
            colors =
                if (lit) {
                    ButtonDefaults.colors(containerColor = BenflixColors.FocusFill, contentColor = BenflixColors.OnFocusFill)
                } else {
                    glowfinButtonColors()
                },
            modifier = Modifier.onFocusChanged { lit = it.hasFocus }.focusRequester(focus),
            scale = ButtonDefaults.scale(focusedScale = 1f),
        ) {
            Text(button)
        }
        Text(
            "Press Back to leave",
            style = MaterialTheme.typography.bodySmall,
            color = BenflixColors.Muted,
        )
    }
}
