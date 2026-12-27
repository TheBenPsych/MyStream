package com.github.damontecres.wholphin.ui.games

import android.content.Context
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.wrapContentWidth
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.edit
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.github.damontecres.wholphin.data.ServerRepository
import com.github.damontecres.wholphin.services.ImageUrlService
import com.github.damontecres.wholphin.services.KidsMode
import com.github.damontecres.wholphin.ui.games.look.GameButton
import com.github.damontecres.wholphin.ui.games.look.GamePhone
import com.github.damontecres.wholphin.ui.games.look.GameStage
import com.github.damontecres.wholphin.ui.games.look.LivesDots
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
import com.github.damontecres.wholphin.ui.games.party.Ribbon
import com.github.damontecres.wholphin.ui.games.party.Words
import com.github.damontecres.wholphin.ui.games.puzzles.PuzzleActions
import com.github.damontecres.wholphin.ui.games.puzzles.PuzzleAqua
import com.github.damontecres.wholphin.ui.games.puzzles.PuzzleMessage
import com.github.damontecres.wholphin.ui.games.puzzles.PuzzleNotEnough
import com.github.damontecres.wholphin.ui.games.puzzles.PuzzleOver
import com.github.damontecres.wholphin.ui.games.puzzles.PuzzlePage
import com.github.damontecres.wholphin.ui.games.puzzles.PuzzlePoster
import com.github.damontecres.wholphin.ui.games.puzzles.PuzzleTable
import com.github.damontecres.wholphin.ui.games.puzzles.easing
import com.github.damontecres.wholphin.ui.games.puzzles.livesFor
import com.github.damontecres.wholphin.ui.games.puzzles.pickFar
import com.github.damontecres.wholphin.ui.games.puzzles.places
import com.github.damontecres.wholphin.ui.games.puzzles.rightNote
import com.github.damontecres.wholphin.ui.games.turns.TurnPlayer
import com.github.damontecres.wholphin.ui.theme.BenflixColors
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
import org.jellyfin.sdk.api.client.ApiClient
import org.jellyfin.sdk.api.client.extensions.itemsApi
import org.jellyfin.sdk.model.api.ImageType
import org.jellyfin.sdk.model.api.ItemSortBy
import org.jellyfin.sdk.model.api.request.GetItemsRequest
import timber.log.Timber
import javax.inject.Inject
import kotlin.math.abs

/**
 * What a round compares (Ben's pick: Higher or Lower modes). Each mode keeps its own best.
 * IMDb was the only one before, so it keeps the old best and is the one on the "Highest scores" board.
 */
enum class HigherLowerMode(
    val title: String,
    val question: String,
    val short: String,
) {
    IMDB("IMDb rating", "Is the second one rated higher or lower on IMDb?", "IMDb"),
    YEAR("Release year", "Did the second one come out later or earlier?", "Year"),
    LENGTH("Running time", "Is the second one longer or shorter?", "Length"),
    CRITICS("Rotten Tomatoes", "Did critics score the second one higher or lower?", "Critics"),
    MIX("Mix", "A different question every round.", "Mix"),
    ;

    /** How far apart the first two are, in this mode's own numbers (tenths of a point, years, minutes, percent) */
    val farApart: Int get() =
        when (this) {
            YEAR -> 15
            LENGTH -> 40
            CRITICS -> 35
            else -> 15
        }

    /** How close they can get later on */
    val close: Int get() =
        when (this) {
            LENGTH, CRITICS -> 5
            else -> 2
        }

    /** The words on the two buttons */
    val up: String get() =
        when (this) {
            YEAR -> "Later"
            LENGTH -> "Longer"
            else -> "Higher"
        }
    val down: String get() =
        when (this) {
            YEAR -> "Earlier"
            LENGTH -> "Shorter"
            else -> "Lower"
        }

    /** The question about one movie */
    fun ask(name: String): String =
        when (this) {
            YEAR -> "Did $name come out later or earlier?"
            LENGTH -> "Is $name longer or shorter?"
            CRITICS -> "Did critics score $name higher or lower?"
            else -> "Is $name rated higher or lower on IMDb?"
        }
}

/**
 * A movie in the game. The IMDb rating ("community rating" in Jellyfin, from IMDb via the OMDb plugin)
 * is kept in tenths (7.4 = 74) so comparing is exact. [critics] is the Rotten Tomatoes score (0 to 100).
 */
data class ScoredMovie(
    val name: String,
    val year: Int?,
    val score: Int?,
    val poster: String?,
    val minutes: Int? = null,
    val critics: Int? = null,
    val watched: Boolean = false,
) {
    /** The rating as IMDb shows it, like "7.4" */
    val rating: String get() = score?.let { "${it / 10}.${it % 10}" } ?: "?"

    fun value(mode: HigherLowerMode): Int? =
        when (mode) {
            HigherLowerMode.IMDB -> score
            HigherLowerMode.YEAR -> year
            HigherLowerMode.LENGTH -> minutes
            HigherLowerMode.CRITICS -> critics
            HigherLowerMode.MIX -> null
        }

    /** The number by itself, like "7.4", "1999", "2h 16m" or "93%" */
    fun number(mode: HigherLowerMode): String =
        when (mode) {
            HigherLowerMode.IMDB -> rating
            HigherLowerMode.YEAR -> "${year ?: "?"}"
            HigherLowerMode.LENGTH -> minutes?.let { if (it >= 60) "${it / 60}h ${it % 60}m" else "${it}m" } ?: "?"
            HigherLowerMode.CRITICS -> critics?.let { "$it%" } ?: "?"
            HigherLowerMode.MIX -> ""
        }

    /** The number with what it is, for the end of a game */
    fun show(mode: HigherLowerMode): String =
        when (mode) {
            HigherLowerMode.IMDB -> "${number(mode)} on IMDb"
            HigherLowerMode.CRITICS -> "${number(mode)} from critics"
            else -> number(mode)
        }
}

sealed interface HigherLowerState {
    data object Loading : HigherLowerState

    data class NotEnough(
        val message: String,
    ) : HigherLowerState

    /** Picking a mode; [bests] is each mode's best, [counts] how many movies can play it */
    data class Choosing(
        val bests: Map<HigherLowerMode, Int>,
        val counts: Map<HigherLowerMode, Int>,
    ) : HigherLowerState

    data class Playing(
        val known: ScoredMovie,
        val guess: ScoredMovie,
        val table: PuzzleTable,
        /** This profile's best in this mode before this game */
        val best: Int,
        /** null until they answer; then whether they were right */
        val right: Boolean? = null,
        /** What they said, once they answered */
        val saidHigher: Boolean = true,
        val mode: HigherLowerMode = HigherLowerMode.IMDB,
        /** What this round compares (in Mix it changes every round) */
        val stat: HigherLowerMode = HigherLowerMode.IMDB,
    ) : HigherLowerState {
        /** Is this answer right? A tie is right either way, so then it is the one they picked. */
        fun isRight(higher: Boolean): Boolean {
            val diff = (guess.value(stat) ?: 0) - (known.value(stat) ?: 0)
            return if (diff == 0) higher == saidHigher else (diff > 0) == higher
        }
    }

    data class Over(
        val table: PuzzleTable,
        val best: Int,
        val newBest: Boolean,
        val last: Pair<ScoredMovie, ScoredMovie>,
        val mode: HigherLowerMode = HigherLowerMode.IMDB,
        val stat: HigherLowerMode = HigherLowerMode.IMDB,
    ) : HigherLowerState
}

/**
 * Benflix "Higher or Lower": two movies face off. You see the first one's number (IMDb rating,
 * release year, running time or Rotten Tomatoes score); guess whether the second one's is higher or
 * lower. The first pairs are far apart, then they get closer. A miss costs one of three lives, and each mode
 * keeps its own best. More people take turns, a pair each, and everyone has their own lives.
 */
@HiltViewModel
class HigherLowerViewModel
    @Inject
    constructor(
        @param:ApplicationContext context: Context,
        private val api: ApiClient,
        private val serverRepository: ServerRepository,
        private val imageUrlService: ImageUrlService,
        private val puzzlePool: com.github.damontecres.wholphin.ui.games.puzzles.PuzzlePool,
        val actions: PuzzleActions,
    ) : ViewModel() {
        private val prefs = context.getSharedPreferences("benflix_games", Context.MODE_PRIVATE)
        private val _state = MutableStateFlow<HigherLowerState>(HigherLowerState.Loading)
        val state: StateFlow<HigherLowerState> = _state

        private var deck: ArrayDeque<ScoredMovie> = ArrayDeque()
        private var pool: List<ScoredMovie> = emptyList()
        private var mode = HigherLowerMode.IMDB

        private val _people = MutableStateFlow<List<TurnPlayer>>(emptyList())
        val people: StateFlow<List<TurnPlayer>> = _people

        fun begin(players: List<TurnPlayer>) {
            _people.value = players
            start()
        }

        /** Back to "Who's playing?" */
        fun changePlayers() {
            _people.value = emptyList()
        }

        /** Back to the mode picker (loads the movies the first time) */
        fun start() {
            _state.value = HigherLowerState.Loading
            viewModelScope.launch {
                try {
                    // Reuse the movies already loaded; "Play again" just deals a new shuffle
                    val movies = pool.ifEmpty { withContext(WholphinDispatchers.IO) { loadMovies() } }
                    pool = movies
                    val counts = HigherLowerMode.entries.associateWith { m -> playable(m).size }
                    if (counts.values.none { it >= MIN_MOVIES }) {
                        _state.value =
                            HigherLowerState.NotEnough("You need at least $MIN_MOVIES movies with IMDb ratings to play.")
                        return@launch
                    }
                    _state.value = HigherLowerState.Choosing(HigherLowerMode.entries.associateWith { best(it) }, counts)
                } catch (ex: CancellationException) {
                    throw ex
                } catch (ex: Exception) {
                    Timber.w(ex, "Higher or Lower couldn't load")
                    _state.value = HigherLowerState.NotEnough("Couldn't load movies from Tower. Try again in a moment.")
                }
            }
        }

        private fun playable(m: HigherLowerMode): List<ScoredMovie> =
            if (m == HigherLowerMode.MIX) {
                pool.filter { mv -> MIXED.count { mv.value(it) != null } >= 2 }
            } else {
                pool.filter { it.value(m) != null }
            }

        fun play(m: HigherLowerMode) {
            mode = m
            val movies = playable(m)
            if (movies.size < MIN_MOVIES) return
            deck = ArrayDeque(puzzlePool.freshFirst(deckKey(), movies, { it.watched }) { it.name })
            val known = deck.removeFirst().also { puzzlePool.saw(deckKey(), it.name) }
            val (guess, stat) = nextFor(known, 0)
            _state.value =
                HigherLowerState.Playing(known, guess, PuzzleTable.withLives(_people.value), best(m), mode = m, stat = stat)
        }

        /** Same mode again */
        fun again() = play(mode)

        /** What to compare: the mode itself, or in Mix a random one both movies have */
        private fun statFor(
            a: ScoredMovie,
            b: ScoredMovie,
        ): HigherLowerMode =
            if (mode != HigherLowerMode.MIX) {
                mode
            } else {
                MIXED.filter { a.value(it) != null && b.value(it) != null }.randomOrNull() ?: HigherLowerMode.YEAR
            }

        /** The next movie and what to compare: far apart at first, closer with every right answer */
        private fun nextFor(
            known: ScoredMovie,
            score: Int,
        ): Pair<ScoredMovie, HigherLowerMode> {
            val stat =
                if (mode != HigherLowerMode.MIX) {
                    mode
                } else {
                    MIXED.filter { known.value(it) != null }.randomOrNull() ?: HigherLowerMode.YEAR
                }
            val here = known.value(stat) ?: 0
            val at =
                pickFar(deck, easing(stat.farApart, stat.close, score)) { m ->
                    m.value(stat)?.let { abs(it - here) } ?: -1
                }
            val next = deck.removeAt(at).also { puzzlePool.saw(deckKey(), it.name) }
            // Nobody left has this number (only in Mix): compare something they share
            return next to if (next.value(stat) == null) statFor(known, next) else stat
        }

        fun answer(higher: Boolean) {
            val playing = _state.value as? HigherLowerState.Playing ?: return
            if (playing.right != null) return
            val now = playing.copy(saidHigher = higher)
            val right = now.isRight(higher)
            val table = if (right) now.table.right() else now.table.wrong()
            _state.value = now.copy(right = right, table = table)
            viewModelScope.launch {
                delay(REVEAL_MS)
                if (table.over) {
                    val best = best(mode)
                    // Only somebody alone plays for their own best
                    val newBest = table.alone && table.score > best
                    if (newBest) prefs.edit { putInt(bestKey(mode), table.score) }
                    _state.value =
                        HigherLowerState.Over(
                            table,
                            if (newBest) table.score else best,
                            newBest,
                            playing.known to playing.guess,
                            mode,
                            playing.stat,
                        )
                } else {
                    // Endless: when every movie has been shown, shuffle them all back in
                    if (deck.isEmpty()) {
                        val back = playable(mode).filter { it != playing.guess }
                        deck = ArrayDeque(puzzlePool.freshFirst(deckKey(), back, { it.watched }) { it.name })
                    }
                    val (next, stat) = nextFor(playing.guess, table.done)
                    _state.value =
                        HigherLowerState.Playing(playing.guess, next, table.next(), playing.best, mode = mode, stat = stat)
                }
            }
        }

        private fun deckKey() = if (mode == HigherLowerMode.IMDB) BOARD_KEY else "${BOARD_KEY}_${mode.name}"

        fun best(m: HigherLowerMode = HigherLowerMode.IMDB): Int = prefs.getInt(bestKey(m), 0)

        private fun bestKey(m: HigherLowerMode): String {
            val profile =
                when {
                    KidsMode.isActive -> "kids"
                    else -> serverRepository.currentUser?.id?.toString() ?: "guest"
                }
            // Most right answers in one game (a streak before 2026-12-26). IMDb keeps the key it always had, so old bests stay.
            return if (m == HigherLowerMode.IMDB) "${profile}_$BOARD_KEY" else "${profile}_${BOARD_KEY}_${m.name}"
        }

        private suspend fun loadMovies(): List<ScoredMovie> =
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
                                imageTypes = listOf(ImageType.PRIMARY),
                                sortBy = listOf(ItemSortBy.RANDOM),
                                limit = POOL_SIZE,
                            ),
                        ).content
                        .items
                }.let { items ->
                    val keep = puzzlePool.animeKeeper()
                    items.filter { keep(it.id) }
                }.mapNotNull { dto ->
                    val score = dto.communityRating?.let { Math.round(it * 10) }?.takeIf { it > 0 }
                    val minutes = dto.runTimeTicks?.let { (it / 600_000_000L).toInt() }?.takeIf { it >= 20 }
                    val critics = dto.criticRating?.let { Math.round(it) }?.takeIf { it in 1..100 }
                    if (score == null && minutes == null && critics == null && dto.productionYear == null) return@mapNotNull null
                    ScoredMovie(
                        name = dto.name ?: return@mapNotNull null,
                        year = dto.productionYear,
                        score = score,
                        minutes = minutes,
                        critics = critics,
                        watched = dto.userData?.played == true,
                        poster =
                            imageUrlService.getItemImageUrl(
                                itemId = dto.id,
                                imageType = ImageType.PRIMARY,
                                maxWidth = POSTER_WIDTH,
                                tag = dto.imageTags?.get(ImageType.PRIMARY),
                            ),
                    )
                }.distinctBy { it.name }

        companion object {
            private const val POOL_SIZE = 200
            const val MIN_MOVIES = 6

            /** The "Highest scores" board's key: most right in the IMDb mode */
            const val BOARD_KEY = "HIGHER_LOWER_STREAK"
            private const val REVEAL_MS = 1_600L
            private const val POSTER_WIDTH = 420
            private val MIXED = listOf(HigherLowerMode.IMDB, HigherLowerMode.YEAR, HigherLowerMode.LENGTH, HigherLowerMode.CRITICS)
        }
    }

private const val TITLE = "Higher or Lower"

/** How long the new movie to guess takes to fade in (Ben asked for slower) */
private const val GUESS_FADE_MS = 1_200

@Composable
fun HigherLowerPage(
    modifier: Modifier = Modifier,
    viewModel: HigherLowerViewModel = hiltViewModel(),
) {
    val state by viewModel.state.collectAsState()
    val people by viewModel.people.collectAsState()
    val isTv = rememberIsTv()
    PuzzlePage(TITLE, people, viewModel::begin, viewModel.actions::leave, modifier) {
        when (val s = state) {
            HigherLowerState.Loading -> {
                PuzzleMessage("Picking movies from your library…")
            }

            is HigherLowerState.NotEnough -> {
                PuzzleNotEnough(TITLE, s.message, isTv, viewModel::start)
            }

            is HigherLowerState.Choosing -> {
                ModePicker(s, isTv, alone = people.size <= 1, viewModel::play)
            }

            is HigherLowerState.Playing -> {
                HigherLowerRound(s, isTv, viewModel::answer)
            }

            is HigherLowerState.Over -> {
                val buttons =
                    listOf(
                        "Play again" to viewModel::again,
                        "Change question" to viewModel::start,
                        "Change players" to viewModel::changePlayers,
                    )
                if (s.table.alone) {
                    val (a, b) = s.last
                    PuzzleOver(
                        title = rightNote(s.table.score),
                        body =
                            "${b.name}: ${b.show(s.stat)}. ${a.name}: ${a.show(s.stat)}. " +
                                "Your best in ${s.mode.title} is ${s.best}.",
                        answer = null,
                        actions = viewModel.actions,
                        isTv = isTv,
                        buttons = buttons,
                        newBest = s.newBest,
                    )
                } else {
                    WinnerPage(TITLE, isTv, s.table.places(::rightNote), buttons)
                }
            }
        }
    }
}

/** What to compare: one wide button for each, with your best in it */
@Composable
private fun ModePicker(
    s: HigherLowerState.Choosing,
    isTv: Boolean,
    alone: Boolean,
    onPick: (HigherLowerMode) -> Unit,
) {
    val first = remember { FocusRequester() }
    LaunchedEffect(Unit) { if (isTv) first.tryRequestFocus() }
    val firstOpen = HigherLowerMode.entries.firstOrNull { (s.counts[it] ?: 0) >= HigherLowerViewModel.MIN_MOVIES }
    val modes: @Composable () -> Unit = {
        HigherLowerMode.entries.forEach { m ->
            val enough = (s.counts[m] ?: 0) >= HigherLowerViewModel.MIN_MOVIES
            val best = s.bests[m] ?: 0
            GameButton(
                onClick = { onPick(m) },
                enabled = enough,
                modifier =
                    Modifier
                        .fillMaxWidth()
                        .height(66.dp)
                        .then(if (m == firstOpen) Modifier.focusRequester(first) else Modifier),
            ) { color ->
                Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth().padding(horizontal = 20.dp)) {
                    Column(Modifier.weight(1f)) {
                        Words(m.title, 18.sp, weight = FontWeight.SemiBold, color = color, lines = 1)
                        Words(
                            if (enough) m.question else "Not enough movies with this on Tower yet",
                            15.sp,
                            color = color.copy(alpha = .75f),
                            lines = 1,
                        )
                    }
                    if (alone && best > 0) Words("Best $best", 16.sp, color = color, lines = 1)
                }
            }
        }
    }
    if (isTv) {
        GameStage {
            StageHead(TITLE, null)
            Words("What do you want to compare?", 28.sp, weight = FontWeight.SemiBold, modifier = Modifier.at(SIDE, 66))
            Column(verticalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.at(SIDE, 124).width(WIDE.dp)) { modes() }
        }
    } else {
        GamePhone {
            PhoneHead(TITLE, "What do you want to compare?")
            modes()
        }
    }
}

@Composable
private fun HigherLowerRound(
    s: HigherLowerState.Playing,
    isTv: Boolean,
    onAnswer: (Boolean) -> Unit,
) {
    val first = remember(s.guess.name) { FocusRequester() }
    LaunchedEffect(s.guess.name) { if (isTv) first.tryRequestFocus() }
    val fade = remember(s.guess.name) { Animatable(0f) }
    LaunchedEffect(s.guess.name) { fade.animateTo(1f, tween(GUESS_FADE_MS)) }
    // The line of light runs to the answer the remote is on, and then to the right one
    var onHigher by remember(s.guess.name) { mutableStateOf(true) }
    val toHigher = if (s.right == null) onHigher else s.isRight(true)
    val lives = livesFor(s.table.players.size)
    val line =
        when {
            s.table.score == 0 -> "The first ones are far apart, then they get closer."
            s.best > 0 -> "${rightNote(s.table.score)}, your best is ${s.best}"
            else -> rightNote(s.table.score)
        }
    val middle: @Composable () -> Unit = {
        if (s.right == null) {
            Words(s.stat.ask(s.guess.name), if (s.guess.name.length > 28) 16.sp else 18.sp, align = TextAlign.Center, lines = 5)
        } else {
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                val number = s.guess.number(s.stat)
                Words(number, numberSize(number), weight = FontWeight.SemiBold, lines = 1)
                Words(if (s.right) "Right!" else "Not this time", 18.sp, color = BenflixColors.Soft, lines = 1)
            }
        }
    }
    if (isTv) {
        GameStage {
            StageHead(TITLE, null)
            LivesDots(s.table.livesLeft, lives, Modifier.at(SIDE, 26).width(WIDE.dp).wrapContentWidth(Alignment.End))
            TwoWays(toHigher)
            PuzzlePoster(s.known.poster, s.known.name, Modifier.at(SIDE, 88).width(250.dp))
            PuzzlePoster(s.guess.poster, s.guess.name, Modifier.at(662, 88).width(250.dp).graphicsLayer { alpha = fade.value })
            Words(s.known.name, 16.sp, color = BenflixColors.Soft, lines = 2, modifier = Modifier.at(312, 92).width(156.dp))
            val number = s.known.number(s.stat)
            Words(number, numberSize(number), weight = FontWeight.SemiBold, lines = 1, modifier = Modifier.at(312, 196).width(130.dp))
            AnswerButton(s, true, Modifier.at(478, 116).size(166.dp, 68.dp).focusRequester(first), { onHigher = true }, onAnswer)
            AnswerButton(s, false, Modifier.at(478, 360).size(166.dp, 68.dp), { onHigher = false }, onAnswer)
            Box(contentAlignment = Alignment.Center, modifier = Modifier.at(478, 192).size(166.dp, 160.dp)) { middle() }
            Box(contentAlignment = Alignment.Center, modifier = Modifier.at(SIDE, 474).size(WIDE.dp, 50.dp)) {
                if (s.table.alone) {
                    Words(line, 18.sp, weight = FontWeight.SemiBold, align = TextAlign.Center, lines = 1)
                } else {
                    YourTurn(s.table.player, s.table.at, rightNote(s.table.score))
                }
            }
        }
    } else {
        GamePhone {
            PhoneHead(TITLE, if (s.table.alone) line else null) { LivesDots(s.table.livesLeft, lives) }
            if (!s.table.alone) YourTurn(s.table.player, s.table.at, rightNote(s.table.score))
            Row(horizontalArrangement = Arrangement.spacedBy(14.dp), modifier = Modifier.fillMaxWidth()) {
                PhoneSide(s.known, s.known.number(s.stat), Modifier.weight(1f))
                PhoneSide(
                    s.guess,
                    if (s.right == null) "?" else s.guess.number(s.stat),
                    Modifier.weight(1f).graphicsLayer { alpha = fade.value },
                )
            }
            Box(contentAlignment = Alignment.Center, modifier = Modifier.fillMaxWidth().height(76.dp)) {
                Words(
                    when (s.right) {
                        null -> s.stat.ask(s.guess.name)
                        true -> "Right!"
                        false -> "Not this time"
                    },
                    18.sp,
                    weight = FontWeight.SemiBold,
                    align = TextAlign.Center,
                    lines = 3,
                )
            }
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp), modifier = Modifier.fillMaxWidth()) {
                AnswerButton(s, true, Modifier.weight(1f).height(64.dp), {}, onAnswer)
                AnswerButton(s, false, Modifier.weight(1f).height(64.dp), {}, onAnswer)
            }
        }
    }
}

/** "2h 16m" is a lot wider than "8.6" */
private fun numberSize(number: String) = if (number.length > 4) 30.sp else 40.sp

@Composable
private fun AnswerButton(
    s: HigherLowerState.Playing,
    higher: Boolean,
    modifier: Modifier,
    onLit: () -> Unit,
    onAnswer: (Boolean) -> Unit,
) {
    val right = s.right != null && s.isRight(higher)
    WordButton(
        if (higher) s.stat.up else s.stat.down,
        { onAnswer(higher) },
        modifier,
        size = 24,
        fill = if (s.right == null) null else answerFill(right),
        onFill = answerWords(right),
        onLit = { if (it) onLit() },
    )
}

@Composable
private fun PhoneSide(
    movie: ScoredMovie,
    number: String,
    modifier: Modifier,
) {
    Column(verticalArrangement = Arrangement.spacedBy(6.dp), modifier = modifier) {
        PuzzlePoster(movie.poster, movie.name, Modifier.fillMaxWidth())
        Words(number, 28.sp, weight = FontWeight.SemiBold, lines = 1)
        Words(movie.name, 15.sp, color = BenflixColors.Soft, lines = 2)
    }
}

/** Two lines of light from the number you know, one to each answer. The one you are on is lit. */
@Composable
private fun TwoWays(higher: Boolean) {
    val lit = PuzzleAqua
    val rest = BenflixColors.Muted
    Box(
        Modifier.fillMaxSize().drawWithCache {
            val dp = density
            val start = Offset(308f, 272f) * dp

            fun way(
                up: Boolean,
                on: Boolean,
            ): Ribbon {
                val y = if (up) 1 else -1
                return Ribbon(
                    start = start,
                    out = Offset(400f, 272f) * dp,
                    into = Offset(420f, 272f - 96f * y) * dp,
                    end = Offset(476f, 272f - 121f * y) * dp,
                    width = (if (on) 26f else 18f) * dp,
                    seat = 0,
                    light = if (on) lit else rest,
                )
            }
            val lines = listOf(way(!higher, false), way(higher, true))
            onDrawBehind { lines.forEach { it.draw(this) } }
        },
    )
}
