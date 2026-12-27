package com.github.damontecres.wholphin.ui.games.quiz

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.nativeKeyEvent
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.github.damontecres.wholphin.ui.games.KeepGameAwake
import com.github.damontecres.wholphin.ui.games.look.EndPlace
import com.github.damontecres.wholphin.ui.games.look.GamePhone
import com.github.damontecres.wholphin.ui.games.look.GameStage
import com.github.damontecres.wholphin.ui.games.look.PhoneHead
import com.github.damontecres.wholphin.ui.games.look.SIDE
import com.github.damontecres.wholphin.ui.games.look.StageHead
import com.github.damontecres.wholphin.ui.games.look.WIDE
import com.github.damontecres.wholphin.ui.games.look.WinnerPage
import com.github.damontecres.wholphin.ui.games.look.WordButton
import com.github.damontecres.wholphin.ui.games.look.YourTurn
import com.github.damontecres.wholphin.ui.games.look.at
import com.github.damontecres.wholphin.ui.games.party.NumberLine
import com.github.damontecres.wholphin.ui.games.party.Words
import com.github.damontecres.wholphin.ui.games.puzzles.PuzzleActions
import com.github.damontecres.wholphin.ui.games.puzzles.PuzzleMessage
import com.github.damontecres.wholphin.ui.games.puzzles.PuzzleNotEnough
import com.github.damontecres.wholphin.ui.games.puzzles.PuzzlePage
import com.github.damontecres.wholphin.ui.games.puzzles.PuzzlePool
import com.github.damontecres.wholphin.ui.games.puzzles.PuzzlePoster
import com.github.damontecres.wholphin.ui.games.puzzles.PuzzleTitle
import com.github.damontecres.wholphin.ui.games.puzzles.notEnough
import com.github.damontecres.wholphin.ui.games.turns.TurnFace
import com.github.damontecres.wholphin.ui.games.turns.TurnPlayer
import com.github.damontecres.wholphin.ui.games.turns.turnColour
import com.github.damontecres.wholphin.ui.setup.ProfilePicture
import com.github.damontecres.wholphin.ui.theme.BenflixColors
import com.github.damontecres.wholphin.ui.theme.BenflixShapes
import com.github.damontecres.wholphin.ui.touch.rememberIsTv
import com.github.damontecres.wholphin.ui.tryRequestFocus
import com.github.damontecres.wholphin.util.launch
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Job
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.withTimeoutOrNull
import timber.log.Timber
import java.time.Year
import javax.inject.Inject
import kotlin.math.abs

private const val TITLE = "Closest wins"

/** What stays the same while everyone guesses one number */
internal data class ClosestRound(
    val question: NumberQuestion,
    val title: PuzzleTitle,
    val number: Int,
    val rounds: Int,
    val players: List<TurnPlayer>,
    val scores: List<Int>,
)

internal sealed interface ClosestState {
    data object Loading : ClosestState

    data class NotEnough(
        val message: String,
    ) : ClosestState

    data class Guessing(
        val round: ClosestRound,
        /** Who is at the remote */
        val at: Int,
        /** Who guesses after them, if anybody */
        val next: Int?,
        val guess: Int,
        /** Seats with a guess in */
        val done: Set<Int>,
        val endsAt: Long,
    ) : ClosestState

    data class Answer(
        val round: ClosestRound,
        val guesses: List<Int>,
        val gained: List<Int>,
    ) : ClosestState

    data class Over(
        val players: List<TurnPlayer>,
        val scores: List<Int>,
    ) : ClosestState
}

/**
 * Closest wins with one remote (Ben 2026-12-26): everyone sets their own number in turn, nobody sees the others', and the
 * closest one wins the round. Somebody alone plays against Glowfin. It used to need a phone for everyone.
 */
@HiltViewModel
class ClosestWinsViewModel
    @Inject
    constructor(
        private val pool: PuzzlePool,
        val actions: PuzzleActions,
    ) : ViewModel() {
        private val _state = MutableStateFlow<ClosestState>(ClosestState.Loading)
        internal val state: StateFlow<ClosestState> = _state
        private val _people = MutableStateFlow<List<TurnPlayer>>(emptyList())
        val people: StateFlow<List<TurnPlayer>> = _people
        private var job: Job? = null
        private var waiting: CompletableDeferred<Unit>? = null
        private var turnBegan = 0L

        fun begin(players: List<TurnPlayer>) {
            _people.value = players
            start()
        }

        /** Back to "Who's playing?" */
        fun changePlayers() {
            job?.cancel()
            _people.value = emptyList()
        }

        /** Changes the number: [way] is -1 or 1, and [held] how many times the held button came again */
        fun nudge(
            way: Int,
            held: Int,
        ) {
            val s = _state.value as? ClosestState.Guessing ?: return
            val range = s.round.question.range
            _state.value = s.copy(guess = (s.guess + way * QuizRules.step(held)).coerceIn(range.first, range.last))
        }

        /** "That's my guess", and "Next question" when the answer shows */
        fun done() {
            // A second press by accident must not send in the next person's number
            if (System.currentTimeMillis() - turnBegan < TOO_SOON_MS) return
            waiting?.complete(Unit)
        }

        fun start() {
            job?.cancel()
            _state.value = ClosestState.Loading
            job =
                viewModelScope.launch {
                    try {
                        play(pool.titles())
                    } catch (ex: CancellationException) {
                        throw ex
                    } catch (ex: Exception) {
                        Timber.w(ex, "Closest wins couldn't load")
                        _state.value = ClosestState.NotEnough("Couldn't load movies from Tower. Try again in a moment.")
                    }
                }
        }

        private suspend fun play(titles: List<PuzzleTitle>) {
            val humans = _people.value
            val alone = humans.size == 1
            val players = if (alone) humans + GLOWFIN else humans
            val rounds = QuizRules.closestRounds(humans.size)
            val thisYear = Year.now().value
            val questions =
                pool
                    .freshFirst(KEY, titles, { it.watched }) { it.id }
                    .asSequence()
                    .mapNotNull { t -> QuizRules.numbers(t, thisYear).randomOrNull()?.let { t to it } }
                    .take(rounds)
                    .toList()
            if (questions.size < rounds) {
                _state.value = ClosestState.NotEnough(notEnough("Closest wins needs at least $rounds titles.", pool.mode()))
                return
            }
            var scores = players.map { 0 }
            questions.forEachIndexed { r, (t, q) ->
                pool.saw(KEY, t.id)
                val round = ClosestRound(q, t, r + 1, rounds, players, scores)
                val guesses = IntArray(players.size)
                val done = mutableSetOf<Int>()
                if (alone) {
                    guesses[1] = QuizRules.glowfinGuess(q)
                    done += 1
                }
                // Somebody else goes first every time
                val order = humans.indices.map { (it + r) % humans.size }
                order.forEachIndexed { i, seat ->
                    guesses[seat] = ask(round, seat, order.getOrNull(i + 1), done.toSet())
                    done += seat
                }
                val gained = QuizRules.closestPoints(guesses.toList(), q.value)
                scores = scores.mapIndexed { i, s -> s + gained[i] }
                val seen = CompletableDeferred<Unit>()
                waiting = seen
                turnBegan = System.currentTimeMillis()
                _state.value = ClosestState.Answer(round.copy(scores = scores), guesses.toList(), gained)
                seen.await()
            }
            _state.value = ClosestState.Over(players, scores)
        }

        private suspend fun ask(
            round: ClosestRound,
            seat: Int,
            next: Int?,
            done: Set<Int>,
        ): Int {
            val answer = CompletableDeferred<Unit>()
            waiting = answer
            turnBegan = System.currentTimeMillis()
            _state.value = ClosestState.Guessing(round, seat, next, round.question.start, done, turnBegan + QuizRules.GUESS_MS)
            // When the time runs out, the number that is there counts
            withTimeoutOrNull(QuizRules.GUESS_MS) { answer.await() }
            return (_state.value as? ClosestState.Guessing)?.guess ?: round.question.start
        }

        override fun onCleared() {
            job?.cancel()
            super.onCleared()
        }

        private companion object {
            const val KEY = "CLOSEST"
            const val TOO_SOON_MS = 500L
            val GLOWFIN = TurnPlayer("glowfin:0", "Glowfin", ProfilePicture.ROBOT.number)
        }
    }

@Composable
fun ClosestWinsScreen(
    modifier: Modifier = Modifier,
    viewModel: ClosestWinsViewModel = hiltViewModel(),
) {
    val state by viewModel.state.collectAsState()
    val people by viewModel.people.collectAsState()
    val isTv = rememberIsTv()
    PuzzlePage(TITLE, people, viewModel::begin, viewModel.actions::leave, modifier) {
        when (val s = state) {
            ClosestState.Loading -> {
                PuzzleMessage("Picking questions from your library…")
            }

            is ClosestState.NotEnough -> {
                PuzzleNotEnough(TITLE, s.message, isTv, viewModel::start)
            }

            is ClosestState.Guessing -> {
                KeepGameAwake(true, s.round.number to s.at)
                if (isTv) GuessOnTv(s, viewModel::nudge, viewModel::done) else GuessOnPhone(s, viewModel::nudge, viewModel::done)
            }

            is ClosestState.Answer -> {
                if (isTv) AnswerOnTv(s, viewModel::done) else AnswerOnPhone(s, viewModel::done)
            }

            is ClosestState.Over -> {
                WinnerPage(
                    TITLE,
                    isTv,
                    s.players.mapIndexed { i, p -> EndPlace(p, i, s.scores[i], pointWords(s.scores[i])) },
                    listOf("Play again" to viewModel::start, "Change players" to viewModel::changePlayers),
                )
            }
        }
    }
}

/** What the person at the remote should know about the others */
private fun guessNote(s: ClosestState.Guessing): String =
    when {
        s.next != null -> "The next player won't see your guess"
        s.round.players.size - s.done.size == 1 && s.round.players.any { it.key.startsWith("glowfin") } -> "Glowfin has a guess in already"
        else -> "Everyone else has a guess in"
    }

private fun nextWords(s: ClosestRound): String = if (s.number < s.rounds) "Next question" else "See who won"

@Composable
private fun GuessOnTv(
    s: ClosestState.Guessing,
    onNudge: (Int, Int) -> Unit,
    onDone: () -> Unit,
) {
    val q = s.round.question
    val focus = remember { FocusRequester() }
    LaunchedEffect(s.round.number, s.at) { focus.tryRequestFocus() }
    GameStage {
        StageHead(TITLE, "Question ${s.round.number} of ${s.round.rounds}")
        TvTime(s.endsAt, QuizRules.GUESS_MS)
        TvQuestion(q.prompt, SIDE, 92, WIDE)
        PuzzlePoster(s.round.title.poster, s.round.title.name, Modifier.at(SIDE, 152).width(166.dp))
        YourTurn(s.round.players[s.at], s.at, guessNote(s), Modifier.at(250, 154).width(660.dp))
        Row(
            horizontalArrangement = Arrangement.spacedBy(18.dp),
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.at(250, 226),
        ) {
            StepButton("−", 76.dp, 84.dp) { held -> onNudge(-1, held) }
            Words(
                q.words(s.guess),
                64.sp,
                weight = FontWeight.SemiBold,
                align = TextAlign.Center,
                lines = 1,
                modifier = Modifier.width(200.dp),
            )
            StepButton("+", 76.dp, 84.dp) { held -> onNudge(1, held) }
            // The remote stays here: left and right change the number, OK sends it in
            WordButton(
                "That's my guess",
                onDone,
                Modifier
                    .size(186.dp, 84.dp)
                    .focusRequester(focus)
                    .onPreviewKeyEvent { e ->
                        val way =
                            when (e.key) {
                                Key.DirectionLeft -> -1
                                Key.DirectionRight -> 1
                                else -> 0
                            }
                        if (way != 0 && e.type == KeyEventType.KeyDown) onNudge(way, e.nativeKeyEvent.repeatCount)
                        way != 0
                    },
            )
        }
        Words(
            "Left and right change the number. Hold to go faster.",
            16.sp,
            color = BenflixColors.Muted,
            lines = 1,
            modifier = Modifier.at(250, 336).width(660.dp),
        )
        TvPeople(s.round.players, { it == s.at || it in s.done }) { i, short ->
            when {
                i == s.at -> if (short) "Now" else "Guessing now"
                i in s.done -> if (short) "In" else "Guess is in"
                i == s.next -> "Next"
                else -> if (short) "" else "Waiting"
            }
        }
    }
}

@Composable
private fun GuessOnPhone(
    s: ClosestState.Guessing,
    onNudge: (Int, Int) -> Unit,
    onDone: () -> Unit,
) {
    val q = s.round.question
    GamePhone {
        PhoneHead(TITLE, "Question ${s.round.number} of ${s.round.rounds}") { PhoneTime(s.endsAt, QuizRules.GUESS_MS) }
        YourTurn(s.round.players[s.at], s.at, guessNote(s))
        Row(horizontalArrangement = Arrangement.spacedBy(14.dp), verticalAlignment = Alignment.CenterVertically) {
            PuzzlePoster(s.round.title.poster, s.round.title.name, Modifier.width(96.dp))
            Words(q.prompt, 22.sp, weight = FontWeight.SemiBold, modifier = Modifier.weight(1f))
        }
        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
            StepButton("−", 72.dp, 72.dp) { held -> onNudge(-1, held) }
            Words(
                q.words(s.guess),
                56.sp,
                weight = FontWeight.SemiBold,
                align = TextAlign.Center,
                lines = 1,
                modifier = Modifier.weight(1f),
            )
            StepButton("+", 72.dp, 72.dp) { held -> onNudge(1, held) }
        }
        Words("Hold a button to go faster.", 15.sp, color = BenflixColors.Muted)
        WordButton(
            "That's my guess",
            onDone,
            Modifier.fillMaxWidth().height(56.dp),
            fill = BenflixColors.Text,
            onFill = BenflixColors.PlainPage,
        )
    }
}

/** A button for a finger that goes on while it is held. The remote uses left and right instead. */
@Composable
private fun StepButton(
    label: String,
    wide: Dp,
    tall: Dp,
    onStep: (Int) -> Unit,
) {
    Box(
        contentAlignment = Alignment.Center,
        modifier =
            Modifier
                .size(wide, tall)
                .clip(BenflixShapes.Card)
                .background(BenflixColors.Raised)
                .pointerInput(Unit) {
                    detectTapGestures(
                        onPress = {
                            coroutineScope {
                                val steps =
                                    launch {
                                        onStep(0)
                                        delay(FIRST_WAIT_MS)
                                        var held = 0
                                        while (true) {
                                            onStep(++held)
                                            delay(STEP_WAIT_MS)
                                        }
                                    }
                                tryAwaitRelease()
                                steps.cancel()
                            }
                        },
                    )
                }.semantics(mergeDescendants = true) {
                    role = Role.Button
                    onClick {
                        onStep(0)
                        true
                    }
                },
    ) {
        Words(label, 32.sp, weight = FontWeight.SemiBold, lines = 1)
    }
}

@Composable
private fun AnswerOnTv(
    s: ClosestState.Answer,
    onDone: () -> Unit,
) {
    val focus = remember { FocusRequester() }
    LaunchedEffect(Unit) { focus.tryRequestFocus() }
    GameStage {
        StageHead(TITLE, "Question ${s.round.number} of ${s.round.rounds}")
        TvQuestion(s.round.question.said, SIDE, 92, WIDE)
        PuzzlePoster(s.round.title.poster, s.round.title.name, Modifier.at(SIDE, 152).width(166.dp))
        GuessLine(s, x0 = 276f, wide = 610f, y = 290f)
        WordButton(nextWords(s.round), onDone, Modifier.at(722, 378).size(190.dp, 48.dp).focusRequester(focus))
        TvPeople(s.round.players, { s.gained[it] > 0 }) { i, short ->
            when {
                s.gained[i] == 0 -> if (short) "${s.round.scores[i]}" else pointWords(s.round.scores[i])
                short -> "+${s.gained[i]}"
                else -> "+${s.gained[i]}, now ${s.round.scores[i]}"
            }
        }
    }
}

/** Everyone's guess on a line with the real number, and the winner's light running to it */
@Composable
private fun GuessLine(
    s: ClosestState.Answer,
    x0: Float,
    wide: Float,
    y: Float,
) {
    val q = s.round.question
    val truth = q.real(q.value)
    val line = remember(s) { NumberLine(s.guesses.map(q::real), truth) }
    val own = s.guesses.map { line.place(q.real(it)) * wide }
    val faces = NumberLine.spread(own, 50f, wide)
    val grey = BenflixColors.Line
    val white = BenflixColors.Text
    val truthX = line.place(truth) * wide
    Canvas(Modifier.fillMaxSize()) {
        fun at(
            x: Float,
            down: Float,
        ) = Offset((x0 + x).dp.toPx(), down.dp.toPx())
        drawLine(grey, at(-18f, y), at(wide + 18f, y), 3.dp.toPx(), StrokeCap.Round)
        line.marks.forEach { drawLine(grey, at(line.place(it) * wide, y - 5), at(line.place(it) * wide, y + 5), 2.dp.toPx()) }
        s.guesses.indices.forEach { i ->
            val light = turnColour(i)
            if (s.gained[i] > 0) drawLine(light, at(own[i], y), at(truthX, y), 6.dp.toPx())
            drawLine(light, at(faces[i], y - 60), at(own[i], y), 3.dp.toPx())
        }
        drawLine(white, at(truthX, y - 8), at(truthX, y + 32), 4.dp.toPx(), StrokeCap.Round)
    }
    line.marks.forEach { mark ->
        val x = line.place(mark) * wide
        // Not under the answer itself, which is written there much bigger
        if (abs(x - truthX) > 56f) {
            Words(
                NumberLine.words(mark),
                14.sp,
                color = BenflixColors.Muted,
                align = TextAlign.Center,
                lines = 1,
                modifier = Modifier.offset((x0 + x - 35).dp, (y + 12).dp).width(70.dp),
            )
        }
    }
    s.round.players.forEachIndexed { i, p ->
        val won = s.gained[i] > 0
        TurnFace(p, i, 42.dp, Modifier.offset((x0 + faces[i] - 21).dp, (y - 100).dp))
        Words(
            q.words(s.guesses[i]),
            15.sp,
            weight = if (won) FontWeight.SemiBold else FontWeight.Medium,
            color = if (won) BenflixColors.Text else BenflixColors.Muted,
            align = TextAlign.Center,
            lines = 1,
            modifier = Modifier.offset((x0 + faces[i] - 24).dp, (y - 124).dp).width(48.dp),
        )
    }
    // Right under its mark, but never over the poster or off the page
    val half = q.shown.length * 8.2f
    val middle = (x0 + truthX).coerceIn(226f + half, 930f - half)
    Words(
        q.shown,
        28.sp,
        weight = FontWeight.SemiBold,
        align = TextAlign.Center,
        lines = 1,
        modifier = Modifier.offset((middle - 120).dp, (y + 36).dp).width(240.dp),
    )
}

@Composable
private fun AnswerOnPhone(
    s: ClosestState.Answer,
    onDone: () -> Unit,
) {
    val q = s.round.question
    GamePhone {
        PhoneHead(TITLE, "Question ${s.round.number} of ${s.round.rounds}")
        Row(horizontalArrangement = Arrangement.spacedBy(14.dp), verticalAlignment = Alignment.CenterVertically) {
            PuzzlePoster(s.round.title.poster, s.round.title.name, Modifier.width(96.dp))
            Words(q.said, 24.sp, weight = FontWeight.SemiBold, modifier = Modifier.weight(1f))
        }
        // The closest one first
        s.guesses.indices.sortedBy { abs(s.guesses[it] - q.value) }.forEach { i ->
            val won = s.gained[i] > 0
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
                TurnFace(s.round.players[i], i, 46.dp, lit = won, dim = false)
                Column(Modifier.weight(1f)) {
                    Words(s.round.players[i].name, 18.sp, weight = FontWeight.SemiBold, lines = 1)
                    Words(
                        if (won) "+${s.gained[i]}, now ${s.round.scores[i]}" else pointWords(s.round.scores[i]),
                        15.sp,
                        color = BenflixColors.Muted,
                        lines = 1,
                    )
                }
                Words(
                    q.words(s.guesses[i]),
                    24.sp,
                    weight = FontWeight.SemiBold,
                    color = if (won) BenflixColors.Text else BenflixColors.Muted,
                )
            }
        }
        WordButton(
            nextWords(s.round),
            onDone,
            Modifier.fillMaxWidth().height(56.dp),
            fill = BenflixColors.Text,
            onFill = BenflixColors.PlainPage,
        )
    }
}

private const val FIRST_WAIT_MS = 380L
private const val STEP_WAIT_MS = 60L
