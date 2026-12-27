package com.github.damontecres.wholphin.ui.games.puzzles

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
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
import com.github.damontecres.wholphin.ui.games.party.TimeLeft
import com.github.damontecres.wholphin.ui.games.party.TimeLine
import com.github.damontecres.wholphin.ui.games.party.Words
import com.github.damontecres.wholphin.ui.games.party.rememberTimeLeft
import com.github.damontecres.wholphin.ui.games.turns.TurnCard
import com.github.damontecres.wholphin.ui.games.turns.TurnPlayer
import com.github.damontecres.wholphin.ui.theme.BenflixColors
import com.github.damontecres.wholphin.ui.touch.rememberIsTv
import com.github.damontecres.wholphin.ui.tryRequestFocus
import com.github.damontecres.wholphin.util.launch
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import timber.log.Timber
import javax.inject.Inject
import kotlin.math.abs

/** One true-or-false line about a title */
data class BlitzFact(
    val title: PuzzleTitle,
    val text: String,
    val isTrue: Boolean,
)

sealed interface BlitzState {
    data object Loading : BlitzState

    data class NotEnough(
        val message: String,
    ) : BlitzState

    /** People take turns: whose 60 seconds are next */
    data class Ready(
        val table: PuzzleTable,
    ) : BlitzState

    data class Playing(
        val fact: BlitzFact,
        val right: Int,
        val wrong: Int,
        val endsAt: Long,
        val best: Int,
        val table: PuzzleTable,
        /** null until answered; then whether they were right (shown for a moment) */
        val was: Boolean? = null,
        /** What they said, once they answered */
        val said: Boolean = true,
    ) : BlitzState

    data class Over(
        val table: PuzzleTable,
        val right: Int,
        val wrong: Int,
        val best: Int,
        val newBest: Boolean,
        val run: List<RunPick>,
    ) : BlitzState
}

/**
 * "60-second blitz" (Ben's pick 2026-11-22): true or false lines about what's on Tower, as many as you
 * can in 60 seconds. A wrong answer costs nothing, and the lines stay clear of close calls. Board = most right in one
 * blitz alone. With more people everyone gets their own 60 seconds.
 */
@HiltViewModel
class BlitzViewModel
    @Inject
    constructor(
        private val pool: PuzzlePool,
        val actions: PuzzleActions,
    ) : ViewModel() {
        private val _state = MutableStateFlow<BlitzState>(BlitzState.Loading)
        val state: StateFlow<BlitzState> = _state
        private var titles: List<PuzzleTitle> = emptyList()
        private var deck = ArrayDeque<PuzzleTitle>()
        private var clock: Job? = null
        private val picks = mutableListOf<RunPick>()
        private var table = PuzzleTable(emptyList())
        private val _people = MutableStateFlow<List<TurnPlayer>>(emptyList())
        val people: StateFlow<List<TurnPlayer>> = _people

        fun begin(players: List<TurnPlayer>) {
            _people.value = players
            start()
        }

        /** Back to "Who's playing?" */
        fun changePlayers() {
            clock?.cancel()
            _people.value = emptyList()
        }

        fun start() {
            clock?.cancel()
            table = PuzzleTable(_people.value)
            _state.value = BlitzState.Loading
            viewModelScope.launch {
                try {
                    titles = pool.titles().filter { it.year != null }
                    if (titles.size < 12) {
                        _state.value = BlitzState.NotEnough(notEnough("Not enough movies to play.", pool.mode()))
                        return@launch
                    }
                    deck = ArrayDeque(pool.freshFirst(BOARD_KEY, titles, { it.watched }) { it.id })
                    if (table.alone) run() else _state.value = BlitzState.Ready(table)
                } catch (ex: CancellationException) {
                    throw ex
                } catch (ex: Exception) {
                    Timber.w(ex, "Blitz couldn't load")
                    _state.value = BlitzState.NotEnough("Couldn't load movies from Tower. Try again in a moment.")
                }
            }
        }

        /** This person's 60 seconds start now */
        fun run() {
            clock?.cancel()
            picks.clear()
            val endsAt = System.currentTimeMillis() + TOTAL_MS
            _state.value = BlitzState.Playing(fact(), 0, 0, endsAt, pool.best(BOARD_KEY), table)
            clock =
                viewModelScope.launch {
                    delay(TOTAL_MS)
                    (_state.value as? BlitzState.Playing)?.let { finish(it) }
                }
        }

        private fun nextTitle(): PuzzleTitle {
            if (deck.isEmpty()) deck = ArrayDeque(pool.freshFirst(BOARD_KEY, titles, { it.watched }) { it.id })
            return deck.removeFirst().also { pool.saw(BOARD_KEY, it.id) }
        }

        /** A line that's true half the time; never about a close call (a year or two, a tenth of a point) */
        private fun fact(): BlitzFact {
            repeat(6) {
                val t = nextTitle()
                val yes = Math.random() < .5
                val mins = t.runtimeMin ?: 0
                val lines = listOf(60, 70, 80).filter { abs(t.rating - it) >= CLEAR_RATING }
                val other = titles.filter { abs((it.year ?: 0) - (t.year ?: 0)) >= CLEAR_YEARS && it.name != t.name }.randomOrNull()
                val kinds = mutableListOf("decade")
                if (other != null) kinds += "before"
                if (t.actors.isNotEmpty()) kinds += "actor"
                if (t.rating > 0 && lines.isNotEmpty()) kinds += "rating"
                if (!t.isSeries && mins > 0 && abs(mins - 120) >= CLEAR_MINUTES) kinds += "length"
                if (t.genres.isNotEmpty()) kinds += "genre"
                val made =
                    when (kinds.random()) {
                        "actor" -> {
                            val stranger =
                                titles
                                    .filter { it.id != t.id && it.genres.any { g -> g in t.genres } }
                                    .flatMap { it.actors.take(5) }
                                    .map { it.name }
                                    .filter { n -> t.actors.none { it.name == n } }
                                    .randomOrNull()
                            val name =
                                if (yes || stranger == null) {
                                    t.actors
                                        .take(3)
                                        .random()
                                        .name
                                } else {
                                    stranger
                                }
                            BlitzFact(t, "$name is in ${t.name}", yes || stranger == null)
                        }

                        "rating" -> {
                            val line = lines.random()
                            BlitzFact(t, "${t.name} is rated ${line / 10}.${line % 10} or more on IMDb", t.rating >= line)
                        }

                        "length" -> {
                            BlitzFact(t, "${t.name} is longer than 2 hours", mins > 120)
                        }

                        "genre" -> {
                            val g =
                                if (yes) {
                                    t.genres.random()
                                } else {
                                    titles
                                        .flatMap { it.genres }
                                        .distinct()
                                        .filter { it !in t.genres }
                                        .randomOrNull() ?: t.genres.random()
                                }
                            BlitzFact(
                                t,
                                "${t.name} is ${article(g)} ${g.lowercase()} ${if (t.isSeries) "show" else "movie"}",
                                g in t.genres,
                            )
                        }

                        "before" -> {
                            val o = other ?: t
                            BlitzFact(t, "${t.name} came out before ${o.name}", (t.year ?: 0) < (o.year ?: 0))
                        }

                        else -> {
                            val real = (t.year ?: 2000) / 10 * 10
                            val now = (titles.maxOfOrNull { it.year ?: 0 } ?: real) / 10 * 10
                            // At least two decades off, and never one that hasn't come yet
                            val shown = if (yes) real else (1950..now step 10).filter { abs(it - real) >= 20 }.randomOrNull() ?: real
                            BlitzFact(t, "${t.name} came out in the ${shown}s", shown == real)
                        }
                    }
                return made
            }
            val t = nextTitle()
            return BlitzFact(t, "${t.name} came out in ${t.year}", true)
        }

        private fun article(word: String) = if (word.firstOrNull()?.lowercaseChar() in setOf('a', 'e', 'i', 'o', 'u')) "an" else "a"

        fun answer(saysTrue: Boolean) {
            val p = _state.value as? BlitzState.Playing ?: return
            if (p.was != null) return
            val right = saysTrue == p.fact.isTrue
            if (right) picks += RunPick(p.fact.title, "")
            _state.value =
                p.copy(right = p.right + if (right) 1 else 0, wrong = p.wrong + if (right) 0 else 1, was = right, said = saysTrue)
            viewModelScope.launch {
                delay(if (right) 350 else 900)
                val q = _state.value as? BlitzState.Playing ?: return@launch
                _state.value = q.copy(fact = fact(), was = null)
            }
        }

        private fun finish(p: BlitzState.Playing) {
            table = table.right(p.right)
            if (table.at < table.players.lastIndex) {
                table = table.next()
                _state.value = BlitzState.Ready(table)
                return
            }
            // Only somebody alone plays for their own best
            val newBest = table.alone && pool.submit(BOARD_KEY, p.right)
            _state.value = BlitzState.Over(table, p.right, p.wrong, maxOf(p.best, p.right), newBest, picks.toList())
        }

        override fun onCleared() {
            clock?.cancel()
            super.onCleared()
        }

        companion object {
            const val BOARD_KEY = "BLITZ"
            const val TOTAL_MS = 60_000L
            private const val CLEAR_YEARS = 8
            private const val CLEAR_MINUTES = 15
            private const val CLEAR_RATING = 5
        }
    }

@Composable
fun BlitzScreen(
    modifier: Modifier = Modifier,
    viewModel: BlitzViewModel = hiltViewModel(),
) {
    val state by viewModel.state.collectAsState()
    val people by viewModel.people.collectAsState()
    val isTv = rememberIsTv()
    PuzzlePage(TITLE, people, viewModel::begin, viewModel.actions::leave, modifier) {
        when (val s = state) {
            BlitzState.Loading -> {
                PuzzleMessage("Picking movies from your library…")
            }

            is BlitzState.NotEnough -> {
                PuzzleNotEnough(TITLE, s.message, isTv, viewModel::start)
            }

            is BlitzState.Ready -> {
                TurnCard(
                    player = s.table.player,
                    seat = s.table.at,
                    line = "You get 60 seconds of true or false. A wrong answer costs nothing.",
                    button = "Start my 60 seconds",
                    onGo = viewModel::run,
                    kicker = beforeYou(s.table) ?: TITLE,
                )
            }

            is BlitzState.Over -> {
                val buttons = listOf("Play again" to viewModel::start, "Change players" to viewModel::changePlayers)
                if (s.table.alone) {
                    PuzzleOver(
                        title = "${s.right} right",
                        body = "${s.wrong} wrong in 60 seconds. Your best is ${s.best}.",
                        answer = null,
                        actions = viewModel.actions,
                        isTv = isTv,
                        buttons = buttons,
                        run = s.run,
                        newBest = s.newBest,
                    )
                } else {
                    WinnerPage(TITLE, isTv, s.table.places(::rightNote), buttons)
                }
            }

            is BlitzState.Playing -> {
                BlitzPlay(s, isTv, viewModel::answer)
            }
        }
    }
}

private const val TITLE = "60-second blitz"

/** "Theo got 11", for the person after Theo */
private fun beforeYou(table: PuzzleTable): String? =
    table.players.getOrNull(table.at - 1)?.let { "${it.name} got ${table.scores[table.at - 1]}" }

@Composable
private fun BlitzPlay(
    s: BlitzState.Playing,
    isTv: Boolean,
    onAnswer: (Boolean) -> Unit,
) {
    val time = rememberTimeLeft(s.endsAt, BlitzViewModel.TOTAL_MS)
    val first = remember(s.fact) { FocusRequester() }
    LaunchedEffect(s.fact) { if (isTv) first.tryRequestFocus() }
    val said =
        when (s.was) {
            true -> "Right!"
            false -> if (s.fact.isTrue) "It was true. Keep going!" else "It was false. Keep going!"
            null -> "A wrong answer costs nothing. Just keep going."
        }
    val saidColor = if (s.was == null) BenflixColors.Muted else BenflixColors.Text
    val who: @Composable (Modifier) -> Unit = { modifier ->
        if (s.table.alone) {
            Words(if (s.best > 0) "Your best is ${s.best}" else "True or false?", 18.sp, modifier, BenflixColors.Soft, lines = 1)
        } else {
            YourTurn(s.table.player, s.table.at, beforeYou(s.table) ?: "You go first", modifier)
        }
    }
    if (isTv) {
        GameStage {
            StageHead(TITLE, "${s.right} right")
            Seconds(time, Modifier.at(SIDE, 17).width(WIDE.dp))
            TimeLine(time, Modifier.at(SIDE, 54).size(WIDE.dp, 24.dp))
            PuzzlePoster(s.fact.title.poster, s.fact.title.name, Modifier.at(SIDE, 104).width(226.dp))
            who(Modifier.at(318, if (s.table.alone) 112 else 100).width(594.dp))
            Box(contentAlignment = Alignment.CenterStart, modifier = Modifier.at(318, 164).size(594.dp, 144.dp)) {
                Words(s.fact.text, if (s.fact.text.length > 62) 28.sp else 36.sp, weight = FontWeight.SemiBold, lines = 4)
            }
            BlitzButtons(s, first, 84, 28, onAnswer, Modifier.at(318, 322).width(594.dp))
            Words(said, 16.sp, color = saidColor, lines = 1, modifier = Modifier.at(318, 424).width(594.dp))
        }
    } else {
        GamePhone {
            PhoneHead(TITLE, "${s.right} right") { Seconds(time) }
            TimeLine(time, Modifier.fillMaxWidth().height(24.dp))
            who(Modifier)
            Row(horizontalArrangement = Arrangement.spacedBy(16.dp), verticalAlignment = Alignment.CenterVertically) {
                PuzzlePoster(s.fact.title.poster, s.fact.title.name, Modifier.width(120.dp))
                Words(s.fact.text, 22.sp, weight = FontWeight.SemiBold, lines = 7, modifier = Modifier.weight(1f))
            }
            BlitzButtons(s, first, 68, 22, onAnswer, Modifier.fillMaxWidth())
            Words(said, 16.sp, color = saidColor, lines = 2)
        }
    }
}

/** The seconds left. By itself, so the rest of the page isn't built again every second. */
@Composable
private fun Seconds(
    time: TimeLeft,
    modifier: Modifier = Modifier,
) {
    Words("${time.seconds.value}", 28.sp, modifier, weight = FontWeight.SemiBold, align = TextAlign.End, lines = 1)
}

@Composable
private fun BlitzButtons(
    s: BlitzState.Playing,
    first: FocusRequester,
    tall: Int,
    size: Int,
    onAnswer: (Boolean) -> Unit,
    modifier: Modifier,
) {
    Row(horizontalArrangement = Arrangement.spacedBy(14.dp), modifier = modifier) {
        listOf(true to "True", false to "False").forEach { (yes, label) ->
            WordButton(
                label,
                { onAnswer(yes) },
                Modifier
                    .weight(1f)
                    .height(tall.dp)
                    .then(if (yes) Modifier.focusRequester(first) else Modifier),
                size = size,
                fill = if (s.was == null) null else answerFill(yes == s.fact.isTrue),
                onFill = answerWords(yes == s.fact.isTrue),
            )
        }
    }
}
