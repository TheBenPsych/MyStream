package com.github.damontecres.wholphin.ui.games.puzzles

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.wrapContentWidth
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.github.damontecres.wholphin.ui.games.look.GameButton
import com.github.damontecres.wholphin.ui.games.look.GamePhone
import com.github.damontecres.wholphin.ui.games.look.GameStage
import com.github.damontecres.wholphin.ui.games.look.LightLines
import com.github.damontecres.wholphin.ui.games.look.LivesDots
import com.github.damontecres.wholphin.ui.games.look.PhoneHead
import com.github.damontecres.wholphin.ui.games.look.SIDE
import com.github.damontecres.wholphin.ui.games.look.StageHead
import com.github.damontecres.wholphin.ui.games.look.StageWide
import com.github.damontecres.wholphin.ui.games.look.WIDE
import com.github.damontecres.wholphin.ui.games.look.WinnerPage
import com.github.damontecres.wholphin.ui.games.look.YourTurn
import com.github.damontecres.wholphin.ui.games.look.at
import com.github.damontecres.wholphin.ui.games.party.Words
import com.github.damontecres.wholphin.ui.games.turns.TurnPlayer
import com.github.damontecres.wholphin.ui.theme.BenflixColors
import com.github.damontecres.wholphin.ui.touch.rememberIsTv
import com.github.damontecres.wholphin.ui.tryRequestFocus
import com.github.damontecres.wholphin.util.launch
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import timber.log.Timber
import javax.inject.Inject
import kotlin.math.abs

sealed interface TimelineState {
    data object Loading : TimelineState

    data class NotEnough(
        val message: String,
    ) : TimelineState

    data class Playing(
        /** Placed so far, oldest first */
        val line: List<PuzzleTitle>,
        val card: PuzzleTitle,
        val best: Int,
        val table: PuzzleTable,
        /** Where the card went, right after a right placement (shown for a moment) */
        val rightAt: Int? = null,
        /** Where the card really goes, right after a miss (it is already on the line there) */
        val missedAt: Int? = null,
    ) : TimelineState

    data class Over(
        val table: PuzzleTable,
        val best: Int,
        val newBest: Boolean,
        val card: PuzzleTitle,
        val between: String,
        /** The line they built, oldest first */
        val line: List<PuzzleTitle> = emptyList(),
    ) : TimelineState
}

/**
 * "Timeline": posters arrive one at a time, slot each one into the right place on a growing line of
 * release years. A miss shows where it goes, leaves it there and costs one of three lives. The first ones are
 * years apart, then they get closer. Board = the most placed right in one run alone. More people build one line
 * together, a poster each in turn, and whoever placed the most right wins.
 */
@HiltViewModel
class TimelineViewModel
    @Inject
    constructor(
        private val pool: PuzzlePool,
        val actions: PuzzleActions,
    ) : ViewModel() {
        private val _state = MutableStateFlow<TimelineState>(TimelineState.Loading)
        val state: StateFlow<TimelineState> = _state
        private var deck = ArrayDeque<PuzzleTitle>()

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

        fun start() {
            _state.value = TimelineState.Loading
            viewModelScope.launch {
                try {
                    // Names with a year in them ("Halloween 2018", "Doctor Who (2005)") would give the answer away
                    val titles = pool.titles().filter { it.year != null && it.poster != null && !it.nameHasYear }
                    if (titles.size < 8) {
                        _state.value =
                            TimelineState.NotEnough(notEnough("Not enough movies with release years to play.", pool.mode()))
                        return@launch
                    }
                    deck = ArrayDeque(pool.freshFirst(BOARD_KEY, titles, { it.watched }) { it.id })
                    val first = deck.removeFirst()
                    val table = PuzzleTable.withLives(_people.value)
                    _state.value = TimelineState.Playing(listOf(first), deal(listOf(first), 0), pool.best(BOARD_KEY), table)
                } catch (ex: CancellationException) {
                    throw ex
                } catch (ex: Exception) {
                    Timber.w(ex, "Timeline couldn't load")
                    _state.value = TimelineState.NotEnough("Couldn't load movies from Tower. Try again in a moment.")
                }
            }
        }

        /** The next card: far from every year on the line at first, closer the more are placed */
        private fun deal(
            line: List<PuzzleTitle>,
            score: Int,
        ): PuzzleTitle {
            val at =
                pickFar(deck, easing(FAR_YEARS, 1, score)) { t ->
                    line.minOf { abs((it.year ?: 0) - (t.year ?: 0)) }
                }
            return deck.removeAt(at).also { pool.saw(BOARD_KEY, it.id) }
        }

        /** Put the card in slot [slot] (0 = before everything, line.size = after everything) */
        fun place(slot: Int) {
            val p = _state.value as? TimelineState.Playing ?: return
            if (p.rightAt != null || p.missedAt != null) return
            val year = p.card.year ?: return
            val before = p.line.getOrNull(slot - 1)?.year ?: Int.MIN_VALUE
            val after = p.line.getOrNull(slot)?.year ?: Int.MAX_VALUE
            // Same year as a neighbour counts as right on either side
            if (year in before..after) {
                val line = p.line.toMutableList().apply { add(slot, p.card) }
                if (deck.isEmpty()) {
                    // Everything placed: a perfect run
                    finish(p.copy(line = line, table = p.table.right()), "You placed every title!")
                    return
                }
                val now = p.copy(line = line, rightAt = slot, table = p.table.right())
                _state.value = now
                goOn(now, RIGHT_MS)
            } else {
                val right = p.line.indexOfFirst { (it.year ?: 0) > year }.let { if (it < 0) p.line.size else it }
                val a = p.line.getOrNull(right - 1)
                val b = p.line.getOrNull(right)
                val between =
                    when {
                        a == null -> "before ${b?.label}"
                        b == null -> "after ${a.label}"
                        else -> "between ${a.label} and ${b.label}"
                    }
                val line = p.line.toMutableList().apply { add(right, p.card) }
                val now = p.copy(line = line, missedAt = right, table = p.table.wrong())
                if (now.table.over) {
                    finish(now, "It goes $between.")
                } else {
                    _state.value = now
                    goOn(now, MISS_MS)
                }
            }
        }

        /** The next card, once the answer has been up for [wait] */
        private fun goOn(
            p: TimelineState.Playing,
            wait: Long,
        ) {
            viewModelScope.launch {
                delay(wait)
                if (deck.isEmpty()) {
                    finish(p, "That was the last title.")
                } else {
                    val table = p.table.next()
                    _state.value = TimelineState.Playing(p.line, deal(p.line, table.done), p.best, table)
                }
            }
        }

        private fun finish(
            p: TimelineState.Playing,
            between: String,
        ) {
            val score = p.table.score
            // Only somebody alone plays for their own best
            val newBest = p.table.alone && pool.submit(BOARD_KEY, score)
            _state.value = TimelineState.Over(p.table, maxOf(p.best, score), newBest, p.card, between, p.line)
        }

        companion object {
            const val BOARD_KEY = "TIMELINE"
            private const val FAR_YEARS = 10
            private const val RIGHT_MS = 900L
            private const val MISS_MS = 2_800L
        }
    }

@Composable
fun TimelineScreen(
    modifier: Modifier = Modifier,
    viewModel: TimelineViewModel = hiltViewModel(),
) {
    val state by viewModel.state.collectAsState()
    val people by viewModel.people.collectAsState()
    val isTv = rememberIsTv()
    PuzzlePage("Timeline", people, viewModel::begin, viewModel.actions::leave, modifier) {
        when (val s = state) {
            TimelineState.Loading -> {
                PuzzleMessage("Picking movies from your library…")
            }

            is TimelineState.NotEnough -> {
                PuzzleNotEnough("Timeline", s.message, isTv, viewModel::start)
            }

            is TimelineState.Over -> {
                val buttons = listOf("Play again" to viewModel::start, "Change players" to viewModel::changePlayers)
                if (s.table.alone) {
                    PuzzleOver(
                        title = "${s.table.score} placed right",
                        body = "${s.card.label}. ${s.between} Your best is ${s.best}.",
                        answer = s.card,
                        actions = viewModel.actions,
                        isTv = isTv,
                        buttons = buttons,
                        run = s.line.map { RunPick(it, "${it.year}") },
                        newBest = s.newBest,
                    )
                } else {
                    WinnerPage("Timeline", isTv, s.table.places { "$it placed right" }, buttons)
                }
            }

            is TimelineState.Playing -> {
                TimelinePlay(s, isTv, viewModel::place)
            }
        }
    }
}

@Composable
private fun TimelinePlay(
    s: TimelineState.Playing,
    isTv: Boolean,
    onPlace: (Int) -> Unit,
) {
    val lives = livesFor(s.table.players.size)
    val answered = s.rightAt != null || s.missedAt != null
    val headline =
        when {
            s.missedAt != null -> "Just missed! It goes right here"
            s.rightAt != null -> "Right! It came out in ${s.card.year}"
            else -> s.card.name
        }
    val line =
        when {
            s.missedAt != null && s.table.livesLeft <= 0 -> "${s.card.label} stays on the line. You are out of lives."
            s.missedAt != null -> "${s.card.name} came out in ${s.card.year}. It stays on your line, and you keep going."
            s.rightAt != null -> s.card.name
            else -> "Where does it go? Older is on the left, newer is on the right."
        }
    val note = "${s.table.score} right" + if (s.table.alone && s.best > 0) ", your best is ${s.best}" else ""
    if (isTv) {
        GameStage {
            StageHead("Timeline", if (s.table.alone) note else null)
            LivesDots(s.table.livesLeft, lives, Modifier.at(SIDE, 26).width(WIDE.dp).wrapContentWidth(Alignment.End))
            // The poster to place, until it is on the line
            val from = if (answered) SIDE else 188
            if (!answered) PuzzlePoster(s.card.poster, s.card.name, Modifier.at(SIDE, 66).width(118.dp))
            Column(verticalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.at(from, 76).width((912 - from).dp)) {
                Words(headline, if (headline.length > 40) 24.sp else 32.sp, weight = FontWeight.SemiBold, lines = 2)
                Words(line, 18.sp, color = BenflixColors.Soft, lines = 2)
                if (!s.table.alone) YourTurn(s.table.player, s.table.at, note, Modifier.padding(top = 10.dp))
            }
            LightLines(Modifier.at(0, 303).size(StageWide, 30.dp))
            YearLine(s, true, onPlace, Modifier.at(0, 250).width(StageWide))
        }
    } else {
        GamePhone {
            PhoneHead("Timeline", if (s.table.alone) note else null) { LivesDots(s.table.livesLeft, lives) }
            if (!s.table.alone) YourTurn(s.table.player, s.table.at, note)
            Row(
                horizontalArrangement = Arrangement.spacedBy(16.dp),
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.height(168.dp),
            ) {
                if (!answered) PuzzlePoster(s.card.poster, s.card.name, Modifier.width(110.dp))
                Column(verticalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.weight(1f)) {
                    Words(headline, 22.sp, weight = FontWeight.SemiBold, lines = 3)
                    Words(line, 16.sp, color = BenflixColors.Soft, lines = 4)
                }
            }
            Box {
                LightLines(Modifier.offset(y = 53.dp).fillMaxWidth().height(30.dp))
                YearLine(s, false, onPlace, Modifier.fillMaxWidth())
            }
        }
    }
}

/**
 * Every placed poster under its year on the line of light, and a round spot before, between and after them. The line
 * itself is drawn behind this, 68 from the top.
 */
@Composable
private fun YearLine(
    s: TimelineState.Playing,
    isTv: Boolean,
    onPlace: (Int) -> Unit,
    modifier: Modifier,
) {
    val listState = rememberLazyListState()
    val middle = s.line.size / 2
    val answered = s.rightAt != null || s.missedAt != null
    val focus = remember(s.card.id) { FocusRequester() }
    LaunchedEffect(s.card.id) {
        listState.scrollToItem((middle * 2 - 2).coerceAtLeast(0))
        if (isTv) focus.tryRequestFocus()
    }
    // A miss slides the line to where the poster really goes
    LaunchedEffect(s.missedAt) {
        s.missedAt?.let { listState.animateScrollToItem((it * 2 - 2).coerceAtLeast(0)) }
    }
    LazyRow(
        state = listState,
        contentPadding = PaddingValues(horizontal = if (isTv) SIDE.dp else 0.dp),
        modifier = modifier.height(262.dp),
    ) {
        items(s.line.size * 2 + 1) { i ->
            if (i % 2 == 0) {
                Box(contentAlignment = Alignment.TopCenter, modifier = Modifier.width(60.dp).height(262.dp)) {
                    // Kept (unseen) while the answer shows, so the remote stays on the line
                    GameButton(
                        onClick = { onPlace(i / 2) },
                        shape = CircleShape,
                        modifier =
                            Modifier
                                .offset(y = 48.dp)
                                .size(40.dp)
                                .graphicsLayer { alpha = if (answered) 0f else 1f }
                                .then(if (i / 2 == middle) Modifier.focusRequester(focus) else Modifier),
                    ) { color ->
                        Words("+", 22.sp, weight = FontWeight.SemiBold, color = color, lines = 1)
                    }
                }
            } else {
                PlacedPoster(s.line[i / 2], here = i / 2 == (s.missedAt ?: s.rightAt))
            }
        }
    }
}

/** A poster on the line. [here] = the one that was just placed. */
@Composable
private fun PlacedPoster(
    title: PuzzleTitle,
    here: Boolean,
) {
    val dot = if (here) 20.dp else 12.dp
    Box(contentAlignment = Alignment.TopCenter, modifier = Modifier.width(108.dp).height(262.dp)) {
        Words(
            "${title.year}",
            if (here) 24.sp else 20.sp,
            weight = FontWeight.SemiBold,
            lines = 1,
            modifier = Modifier.offset(y = if (here) 14.dp else 18.dp),
        )
        Box(
            Modifier
                .offset(y = 68.dp - dot / 2)
                .size(dot)
                .background(if (here) PuzzleAqua else BenflixColors.Text, CircleShape),
        )
        PuzzlePoster(
            title.poster,
            title.name,
            Modifier
                .offset(y = 96.dp)
                .width(if (here) 106.dp else 92.dp)
                .then(if (here) Modifier.border(3.dp, PuzzleAqua, RoundedCornerShape(12.dp)).padding(5.dp) else Modifier),
        )
    }
}
