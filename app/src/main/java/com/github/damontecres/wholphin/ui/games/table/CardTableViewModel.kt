package com.github.damontecres.wholphin.ui.games.table

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.github.damontecres.wholphin.ui.games.turns.TurnPlayer
import com.github.damontecres.wholphin.ui.setup.ProfilePicture
import com.github.damontecres.wholphin.util.launch
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.withContext
import javax.inject.Inject
import kotlin.random.Random

enum class TablePhase { WHO, PLAYING, OVER }

data class CardTableUi(
    val phase: TablePhase = TablePhase.WHO,
    /** Everyone at the table: the [people] first, then Glowfin's players */
    val players: List<TurnPlayer> = emptyList(),
    val people: Int = 0,
    /** Whose cards may be on the screen because they asked to see them, or -1 */
    val shown: Int = -1,
    /** Whose turn just ended: their cards stay a moment, so they see what their move did. -1 when nobody's do. */
    val lastLook: Int = -1,
    /** Goes up whenever the cards change, so the table redraws */
    val version: Int = 0,
)

/**
 * A card game on one screen (Ben 2026-12-26: one remote, no phones, the screen says whose turn it is). With more than
 * one person at the table a hand stays hidden until its player asks for it. Glowfin plays the seats nobody took.
 */
@HiltViewModel
class CardTableViewModel
    @Inject
    constructor() : ViewModel() {
        private val _ui = MutableStateFlow(CardTableUi())
        val ui: StateFlow<CardTableUi> = _ui
        private var loop: Job? = null

        /** The game being played (plain object; [CardTableUi.version] says when it changed) */
        var game: CardGame? = null
            private set

        fun start(
            kind: TableGame,
            people: List<TurnPlayer>,
            glowfin: Int,
        ) {
            val robots =
                List(glowfin) { i ->
                    TurnPlayer("glowfin:$i", if (glowfin == 1) "Glowfin" else "Glowfin ${i + 1}", ProfilePicture.ROBOT.number)
                }
            deal(kind, people + robots, people.size)
        }

        fun again(kind: TableGame) = deal(kind, _ui.value.players, _ui.value.people)

        private fun deal(
            kind: TableGame,
            players: List<TurnPlayer>,
            people: Int,
        ) {
            val names = players.map { it.name }
            val r = Random(System.nanoTime())
            game =
                when (kind) {
                    TableGame.CRAZY_EIGHTS -> CrazyEights(names, r)
                    TableGame.GO_FISH -> GoFish(names, r)
                    else -> Blackjack(names, r)
                }
            _ui.update { CardTableUi(TablePhase.PLAYING, players, people, version = it.version + 1) }
            loop?.cancel()
            loop = viewModelScope.launch { runTable() }
        }

        fun changePlayers() {
            loop?.cancel()
            game = null
            _ui.update { CardTableUi(version = it.version + 1) }
        }

        /** Whoever's turn it is says they're ready to see their cards */
        fun showCards() = _ui.update { it.copy(shown = game?.current ?: -1) }

        /** Glowfin's seats, the moment after a turn, the pause after a hand, and the end of the game */
        private suspend fun runTable() {
            while (viewModelScope.isActive) {
                val g = game ?: return
                val u = _ui.value
                val seat = g.current
                when {
                    u.lastLook >= 0 -> {
                        delay(LAST_LOOK)
                        _ui.update { it.copy(lastLook = -1) }
                    }

                    g.over -> {
                        delay(LAST_LOOK)
                        _ui.update { it.copy(phase = TablePhase.OVER, version = it.version + 1) }
                        return
                    }

                    g.waiting -> {
                        delay(HAND_OVER)
                        g.advance()
                        changed()
                    }

                    seat >= u.people -> {
                        // Long enough to read what the player before it did
                        delay(GLOWFIN_THINKS)
                        val choice = withContext(Dispatchers.Default) { g.glowfin(seat) }
                        if (choice != null && game === g && g.press(seat, choice.first, choice.second)) changed()
                    }

                    else -> {
                        delay(200)
                    }
                }
            }
        }

        private fun changed() = _ui.update { it.copy(version = it.version + 1) }

        /** The person whose turn it is presses [button], with the hand card [card] when it needs one */
        fun press(
            button: String,
            card: Int? = null,
        ): Boolean {
            val g = game ?: return false
            val u = _ui.value
            val seat = g.current
            if (seat !in 0 until u.people || u.lastLook >= 0) return false
            if (!g.press(seat, button, listOfNotNull(card))) return false
            val ended = g.secret && u.people > 1 && g.current != seat
            _ui.update {
                it.copy(
                    version = it.version + 1,
                    shown = if (ended) -1 else it.shown,
                    lastLook = if (ended && !g.over) seat else -1,
                )
            }
            return true
        }

        override fun onCleared() {
            loop?.cancel()
            super.onCleared()
        }

        private companion object {
            const val LAST_LOOK = 1900L
            const val HAND_OVER = 4200L
            const val GLOWFIN_THINKS = 1300L
        }
    }

/** Whose cards are on the screen, or -1: the only person playing always sees theirs */
internal fun CardTableUi.sees(game: CardGame): Int =
    when {
        !game.secret -> game.current.takeIf { it < people } ?: -1
        people == 1 -> 0
        lastLook >= 0 -> lastLook
        else -> game.current.takeIf { it >= 0 && it == shown } ?: -1
    }

/** The page that says whose turn it is comes first, so nobody else sees the cards */
internal fun CardTableUi.asksFirst(game: CardGame): Boolean =
    game.secret && people > 1 && phase == TablePhase.PLAYING && lastLook < 0 && !game.over && !game.waiting &&
        game.current in 0 until people && shown != game.current
