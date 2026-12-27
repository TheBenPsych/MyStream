package com.github.damontecres.wholphin.ui.games.quiz

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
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
import com.github.damontecres.wholphin.ui.games.KeepGameAwake
import com.github.damontecres.wholphin.ui.games.look.GameButton
import com.github.damontecres.wholphin.ui.games.look.GamePhone
import com.github.damontecres.wholphin.ui.games.look.GameStage
import com.github.damontecres.wholphin.ui.games.look.PhoneHead
import com.github.damontecres.wholphin.ui.games.look.SIDE
import com.github.damontecres.wholphin.ui.games.look.StageHead
import com.github.damontecres.wholphin.ui.games.look.WIDE
import com.github.damontecres.wholphin.ui.games.look.WinnerPage
import com.github.damontecres.wholphin.ui.games.look.YourTurn
import com.github.damontecres.wholphin.ui.games.look.answerFill
import com.github.damontecres.wholphin.ui.games.look.answerWords
import com.github.damontecres.wholphin.ui.games.look.at
import com.github.damontecres.wholphin.ui.games.party.PartyPicture
import com.github.damontecres.wholphin.ui.games.party.SongLines
import com.github.damontecres.wholphin.ui.games.party.TimeLine
import com.github.damontecres.wholphin.ui.games.party.Words
import com.github.damontecres.wholphin.ui.games.party.rememberTimeLeft
import com.github.damontecres.wholphin.ui.games.puzzles.PuzzleActions
import com.github.damontecres.wholphin.ui.games.puzzles.PuzzleMessage
import com.github.damontecres.wholphin.ui.games.puzzles.PuzzleNotEnough
import com.github.damontecres.wholphin.ui.games.puzzles.PuzzleOver
import com.github.damontecres.wholphin.ui.games.puzzles.PuzzlePage
import com.github.damontecres.wholphin.ui.games.puzzles.PuzzlePool
import com.github.damontecres.wholphin.ui.games.puzzles.PuzzleTable
import com.github.damontecres.wholphin.ui.games.puzzles.PuzzleTitle
import com.github.damontecres.wholphin.ui.games.puzzles.RunPick
import com.github.damontecres.wholphin.ui.games.puzzles.guessRounds
import com.github.damontecres.wholphin.ui.games.puzzles.notEnough
import com.github.damontecres.wholphin.ui.games.puzzles.places
import com.github.damontecres.wholphin.ui.games.turns.TurnFace
import com.github.damontecres.wholphin.ui.games.turns.TurnPlayer
import com.github.damontecres.wholphin.ui.theme.BenflixColors
import com.github.damontecres.wholphin.ui.touch.rememberIsTv
import com.github.damontecres.wholphin.ui.tryRequestFocus
import com.github.damontecres.wholphin.util.launch
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.withTimeoutOrNull
import timber.log.Timber
import java.io.File
import javax.inject.Inject

/** The two games that ask one person at a time and give four answers */
enum class QuizGame(
    val title: String,
    val boardKey: String,
) {
    QUIZ("Quiz night", "QUIZ_NIGHT"),
    INTRO("Name that intro", "NAME_THAT_INTRO"),
}

internal sealed interface QuizState {
    data object Loading : QuizState

    data class NotEnough(
        val message: String,
    ) : QuizState

    data class Playing(
        val question: QuizQuestion,
        val number: Int,
        val rounds: Int,
        val table: PuzzleTable,
        val best: Int,
        val endsAt: Long,
        /** null until they pick; [QuizNightViewModel.NOTHING] when the time ran out */
        val picked: Int? = null,
        val gained: Int = 0,
        /** An opening song is what the question is about */
        val song: Boolean = false,
        val sounding: Boolean = false,
    ) : QuizState

    data class Over(
        val table: PuzzleTable,
        val rounds: Int,
        val best: Int,
        val newBest: Boolean,
        val run: List<RunPick>,
    ) : QuizState
}

/**
 * Quiz night and Name that intro with one remote (Ben 2026-12-26: "I want to have more games we can play with one
 * remote"): one question each in turn, and everyone gets the same number of them. They used to need a phone for everyone.
 */
@HiltViewModel
class QuizNightViewModel
    @Inject
    constructor(
        private val pool: PuzzlePool,
        private val songs: IntroSongs,
        val actions: PuzzleActions,
    ) : ViewModel() {
        private val stateNow = MutableStateFlow<QuizState>(QuizState.Loading)
        internal val state: StateFlow<QuizState> = stateNow
        private val _people = MutableStateFlow<List<TurnPlayer>>(emptyList())
        val people: StateFlow<List<TurnPlayer>> = _people
        private var game = QuizGame.QUIZ
        private var job: Job? = null
        private var waiting: CompletableDeferred<Int>? = null
        private var table = PuzzleTable(emptyList())
        private val run = mutableListOf<RunPick>()

        fun begin(
            game: QuizGame,
            players: List<TurnPlayer>,
        ) {
            this.game = game
            _people.value = players
            start()
        }

        /** Back to "Who's playing?" */
        fun changePlayers() {
            job?.cancel()
            songs.stop()
            _people.value = emptyList()
        }

        fun pick(choice: Int) {
            waiting?.complete(choice)
        }

        fun start() {
            job?.cancel()
            songs.stop()
            songs.again()
            table = PuzzleTable(_people.value)
            run.clear()
            stateNow.value = QuizState.Loading
            job =
                viewModelScope.launch {
                    try {
                        val titles = pool.titles()
                        if (game == QuizGame.QUIZ) quiz(titles) else intros(titles)
                    } catch (ex: CancellationException) {
                        throw ex
                    } catch (ex: Exception) {
                        Timber.w(ex, "%s couldn't load", game.title)
                        stateNow.value = QuizState.NotEnough("Couldn't load movies from Tower. Try again in a moment.")
                    }
                }
        }

        private suspend fun quiz(titles: List<PuzzleTitle>) {
            val rounds = guessRounds(table.players.size)
            if (titles.size < LEAST) {
                stateNow.value = QuizState.NotEnough(notEnough("Quiz night needs at least $LEAST titles.", pool.mode()))
                return
            }
            val deck = ArrayDeque(pool.freshFirst(game.boardKey, titles, { it.watched }) { it.id })
            repeat(rounds) { r ->
                // Each question is of another kind than the one before, as long as Tower knows enough
                val kinds = QuizKind.entries.let { all -> List(all.size) { all[(r + it) % all.size] } }
                val q =
                    generateSequence { deck.removeFirstOrNull() }.firstNotNullOfOrNull { t ->
                        kinds.firstNotNullOfOrNull { QuizRules.question(t, titles, it) }
                    } ?: return over(r)
                pool.saw(game.boardKey, q.title.id)
                ask(q, r + 1, rounds, null)
            }
            over(rounds)
        }

        private suspend fun intros(titles: List<PuzzleTitle>) {
            val shows = titles.filter { it.isSeries }
            val people = table.players.size
            val rounds = guessRounds(people)
            var asked = 0
            while (asked < rounds) {
                // A song for everyone at a time, so nobody gets fewer than the others
                val some = if (shows.size < 4) null else songs.take(viewModelScope, shows, people)
                if (some == null) {
                    if (asked > 0) return over(asked)
                    stateNow.value =
                        QuizState.NotEnough(
                            "Tower doesn't have enough opening songs yet. They come from Skip intro's times, so try again later.",
                        )
                    return
                }
                some.forEach { (t, file) ->
                    val q = QuizRules.names("Which show's opening song is this?", t, shows) ?: return over(asked)
                    ask(q, ++asked, rounds, file)
                }
            }
            over(rounds)
        }

        private suspend fun ask(
            q: QuizQuestion,
            number: Int,
            rounds: Int,
            song: File?,
        ) {
            val answer = CompletableDeferred<Int>()
            waiting = answer
            val endsAt = System.currentTimeMillis() + QuizRules.QUESTION_MS
            stateNow.value =
                QuizState.Playing(
                    question = q,
                    number = number,
                    rounds = rounds,
                    table = table,
                    best = pool.best(game.boardKey),
                    endsAt = endsAt,
                    song = song != null,
                    sounding = song != null,
                )
            if (song != null) songs.play(song) { stateNow.update { (it as? QuizState.Playing)?.copy(sounding = false) ?: it } }
            val picked = withTimeoutOrNull(QuizRules.QUESTION_MS) { answer.await() } ?: NOTHING
            songs.stop()
            val gained =
                if (picked == q.answer) QuizRules.points(endsAt - System.currentTimeMillis(), QuizRules.QUESTION_MS) else 0
            table = if (gained > 0) table.right(gained) else table.wrong()
            if (gained > 0) run += RunPick(q.title, "+$gained")
            stateNow.update { (it as? QuizState.Playing)?.copy(picked = picked, gained = gained, table = table, sounding = false) ?: it }
            delay(REVEAL_MS)
            table = table.next()
        }

        private fun over(rounds: Int) {
            // Only somebody alone plays for their own best
            val score = if (table.alone) table.score else 0
            val newBest = pool.submit(game.boardKey, score)
            stateNow.value = QuizState.Over(table, rounds, pool.best(game.boardKey), newBest, run.toList())
        }

        override fun onCleared() {
            job?.cancel()
            songs.stop()
            super.onCleared()
        }

        companion object {
            const val NOTHING = -1
            private const val LEAST = 12
            private const val REVEAL_MS = 2_800L
        }
    }

@Composable
fun QuizNightScreen(
    game: QuizGame,
    modifier: Modifier = Modifier,
    viewModel: QuizNightViewModel = hiltViewModel(),
) {
    val state by viewModel.state.collectAsState()
    val people by viewModel.people.collectAsState()
    val isTv = rememberIsTv()
    PuzzlePage(game.title, people, { viewModel.begin(game, it) }, viewModel.actions::leave, modifier) {
        when (val s = state) {
            QuizState.Loading -> {
                PuzzleMessage(if (game == QuizGame.INTRO) "Finding opening songs…" else "Picking questions from your library…")
            }

            is QuizState.NotEnough -> {
                PuzzleNotEnough(game.title, s.message, isTv, viewModel::start)
            }

            is QuizState.Playing -> {
                KeepGameAwake(true, s.number)
                if (isTv) QuizOnTv(game, s, viewModel::pick) else QuizOnPhone(game, s, viewModel::pick)
            }

            is QuizState.Over -> {
                val buttons = listOf("Play again" to viewModel::start, "Change players" to viewModel::changePlayers)
                if (s.table.alone) {
                    PuzzleOver(
                        title = pointWords(s.table.score),
                        body = "You got ${s.run.size} of ${s.rounds} right. Your best is ${pointWords(s.best)}.",
                        answer = null,
                        actions = viewModel.actions,
                        isTv = isTv,
                        buttons = buttons,
                        run = s.run,
                        newBest = s.newBest,
                    )
                } else {
                    WinnerPage(game.title, isTv, s.table.places(::pointWords), buttons)
                }
            }
        }
    }
}

internal fun pointWords(score: Int): String = if (score == 1) "1 point" else "%,d points".format(score)

/** Whose turn it is, and once they picked, how it went */
@Composable
private fun QuizTurn(
    s: QuizState.Playing,
    modifier: Modifier = Modifier,
) {
    val right = s.question.choices[s.question.answer]
    val words =
        when {
            s.picked == null && s.table.alone -> "Pick the right one"
            s.picked == null -> "${s.table.player.name}, it's your turn"
            s.gained > 0 -> "Right! ${s.gained} points"
            s.picked == QuizNightViewModel.NOTHING -> "Time's up. It was $right"
            else -> "It was $right"
        }
    val points = pointWords(s.table.score)
    val note =
        when {
            s.picked != null -> "$points so far"
            s.table.alone && s.best > 0 -> "$points, your best is ${s.best}"
            else -> points
        }
    YourTurn(s.table.player, s.table.at, note, modifier, words)
}

@Composable
private fun QuizOnTv(
    game: QuizGame,
    s: QuizState.Playing,
    onPick: (Int) -> Unit,
) {
    val q = s.question
    GameStage {
        StageHead(game.title, "Question ${s.number} of ${s.rounds}")
        if (s.picked == null) TvTime(s.endsAt, QuizRules.QUESTION_MS)
        QuizTurn(s, Modifier.at(SIDE, 92).width(WIDE.dp))
        when {
            s.song -> {
                TvQuestion(q.prompt, SIDE, 148, WIDE)
                SongLines(playing = s.sounding, modifier = Modifier.at(SIDE, 192).size(WIDE.dp, 82.dp))
                QuizChoices(s, onPick, 62, Modifier.at(SIDE, 284).width(WIDE.dp))
            }

            q.image != null && q.wide -> {
                PartyPicture(q.image, Modifier.at(SIDE, 164).size(400.dp, 225.dp))
                TvQuestion(q.prompt, 476, 160, 436, big = false)
                QuizChoices(s, onPick, 46, Modifier.at(476, 206).width(436.dp), columns = 1, gap = 8)
            }

            q.image != null -> {
                PartyPicture(q.image, Modifier.at(SIDE, 160).size(166.dp, 249.dp))
                TvQuestion(q.prompt, 238, 164, 674)
                QuizChoices(s, onPick, 78, Modifier.at(238, 236).width(674.dp))
            }

            q.plot.isNotBlank() -> {
                TvQuestion(q.prompt, SIDE, 148, WIDE)
                Words(q.plot, 18.sp, color = BenflixColors.Soft, lines = 3, modifier = Modifier.at(SIDE, 194).width(WIDE.dp))
                QuizChoices(s, onPick, 62, Modifier.at(SIDE, 284).width(WIDE.dp))
            }

            else -> {
                TvQuestion(q.prompt, SIDE, 164, WIDE)
                QuizChoices(s, onPick, 72, Modifier.at(SIDE, 226).width(WIDE.dp))
            }
        }
        if (!s.table.alone) {
            val next = if (s.number < s.rounds) (s.table.at + 1) % s.table.players.size else -1
            TvPeople(s.table.players, { it == s.table.at }) { i, short ->
                when {
                    short -> "${s.table.scores[i]}"
                    i == s.table.at && s.picked == null -> "Playing now"
                    i == next -> "Next, ${pointWords(s.table.scores[i])}"
                    else -> pointWords(s.table.scores[i])
                }
            }
        }
    }
}

/** The question: one big line, or two smaller ones when it is long */
@Composable
internal fun TvQuestion(
    text: String,
    x: Int,
    y: Int,
    wide: Int,
    big: Boolean = true,
) {
    val fits = big && text.length * 17 < wide
    Words(
        text,
        if (fits) 28.sp else 20.sp,
        weight = FontWeight.SemiBold,
        lines = 2,
        modifier = Modifier.at(x, y).width(wide.dp),
    )
}

/** The seconds that are left, and the logo's lines under them */
@Composable
internal fun TvTime(
    endsAt: Long,
    lasts: Long,
) {
    val time = rememberTimeLeft(endsAt, lasts)
    Words(
        "${time.seconds.value}",
        28.sp,
        weight = FontWeight.SemiBold,
        align = TextAlign.End,
        lines = 1,
        modifier = Modifier.at(SIDE, 17).width(WIDE.dp),
    )
    TimeLine(time, Modifier.at(SIDE, 54).size(WIDE.dp, 24.dp))
}

/** The same on a phone, on one line */
@Composable
internal fun PhoneTime(
    endsAt: Long,
    lasts: Long,
) {
    val time = rememberTimeLeft(endsAt, lasts)
    Row(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically) {
        TimeLine(time, Modifier.size(90.dp, 24.dp))
        Words("${time.seconds.value}", 22.sp, weight = FontWeight.SemiBold, lines = 1)
    }
}

/** Everyone along the bottom of the page. [note] gets the seat, and whether there is only room for a few letters. */
@Composable
internal fun TvPeople(
    players: List<TurnPlayer>,
    lit: (Int) -> Boolean,
    note: (Int, Boolean) -> String,
) {
    val each = minOf(220, WIDE / players.size)
    val short = players.size > 5
    players.forEachIndexed { i, p ->
        Row(
            horizontalArrangement = Arrangement.spacedBy(if (short) 8.dp else 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.at(SIDE + i * each, 440).width((each - 8).dp),
        ) {
            TurnFace(p, i, if (short) 38.dp else 46.dp, lit = lit(i), dim = false)
            Column {
                Words(p.name, if (short) 15.sp else 18.sp, weight = FontWeight.SemiBold, lines = 1)
                Words(note(i, short), if (short) 14.sp else 15.sp, color = BenflixColors.Muted, lines = 1)
            }
        }
    }
}

@Composable
private fun QuizOnPhone(
    game: QuizGame,
    s: QuizState.Playing,
    onPick: (Int) -> Unit,
) {
    val q = s.question
    GamePhone {
        PhoneHead(game.title, "Question ${s.number} of ${s.rounds}") {
            if (s.picked == null) PhoneTime(s.endsAt, QuizRules.QUESTION_MS)
        }
        QuizTurn(s)
        Words(q.prompt, 22.sp, weight = FontWeight.SemiBold)
        if (q.plot.isNotBlank()) Words(q.plot, 17.sp, color = BenflixColors.Soft)
        if (s.song) SongLines(playing = s.sounding, modifier = Modifier.fillMaxWidth().height(110.dp))
        if (q.image != null) {
            PartyPicture(
                q.image,
                if (q.wide) Modifier.fillMaxWidth().aspectRatio(16f / 9f) else Modifier.width(130.dp).aspectRatio(2f / 3f),
            )
        }
        QuizChoices(s, onPick, 56, Modifier.fillMaxWidth(), columns = 1, gap = 10)
    }
}

/** The four answers. Once one is picked the right one turns white and the others step back. */
@Composable
private fun QuizChoices(
    s: QuizState.Playing,
    onPick: (Int) -> Unit,
    tall: Int,
    modifier: Modifier = Modifier,
    columns: Int = 2,
    gap: Int = 12,
) {
    val isTv = rememberIsTv()
    val first = remember(s.number) { FocusRequester() }
    LaunchedEffect(s.number) { if (isTv) first.tryRequestFocus() }
    Column(verticalArrangement = Arrangement.spacedBy(gap.dp), modifier = modifier) {
        s.question.choices.withIndex().chunked(columns).forEach { row ->
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                row.forEach { (i, choice) ->
                    val right = i == s.question.answer
                    val mine = i == s.picked && !right
                    GameButton(
                        onClick = { onPick(i) },
                        fill =
                            when {
                                s.picked == null -> null
                                mine -> BenflixColors.Line
                                else -> answerFill(right)
                            },
                        onFill = if (mine) BenflixColors.Text else answerWords(right),
                        modifier =
                            Modifier
                                .weight(1f)
                                .height(tall.dp)
                                .then(if (i == 0) Modifier.focusRequester(first) else Modifier),
                    ) { color ->
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(16.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.fillMaxWidth().padding(horizontal = 20.dp),
                        ) {
                            Words("${'A' + i}", 16.sp, color = color.copy(alpha = .65f), lines = 1)
                            Words(
                                choice,
                                if (choice.length > 28 || tall < 50) 16.sp else 20.sp,
                                weight = FontWeight.SemiBold,
                                color = color,
                                lines = if (tall < 50) 1 else 2,
                                modifier = Modifier.weight(1f),
                            )
                        }
                    }
                }
            }
        }
    }
}
