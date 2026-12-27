package com.github.damontecres.wholphin.ui.games.puzzles

import com.github.damontecres.wholphin.ui.games.turns.TurnPlayer
import com.github.damontecres.wholphin.ui.games.turns.nextSeat

/** Most people who take turns in one puzzle */
internal const val PUZZLE_PEOPLE = 8

/** Lives for each person: three alone, two each when people take turns, so nobody waits long for the next game */
internal fun livesFor(people: Int): Int = if (people <= 1) PUZZLE_LIVES else 2

/** Movies in "Guess the movie": ten alone, and the same number for everyone when people take turns */
internal fun guessRounds(people: Int): Int = if (people <= 1) 10 else ((10 + people - 1) / people).coerceAtLeast(2) * people

/** Who plays a puzzle, whose turn it is and how everyone does. One person alone is a table for one. */
data class PuzzleTable(
    val players: List<TurnPlayer>,
    /** null in a game without lives */
    val lives: List<Int>? = null,
    val scores: List<Int> = List(players.size) { 0 },
    /** Right answers in a row, for each person */
    val rows: List<Int> = List(players.size) { 0 },
    val at: Int = 0,
) {
    val alone: Boolean get() = players.size <= 1
    val player: TurnPlayer get() = players[at]
    val score: Int get() = scores[at]
    val row: Int get() = rows[at]
    val livesLeft: Int get() = lives?.get(at) ?: 0

    /** Right answers a person has on average: how hard the next one may be */
    val done: Int get() = scores.sum() / players.size.coerceAtLeast(1)

    /** Nobody has a life left */
    val over: Boolean get() = lives != null && lives.all { it <= 0 }

    /** The person at the remote was right */
    fun right(points: Int = 1): PuzzleTable =
        copy(
            scores = scores.mapIndexed { i, s -> if (i == at) s + points else s },
            rows = rows.mapIndexed { i, r -> if (i == at) r + 1 else r },
        )

    /** They were wrong, which costs a life in a game that has them */
    fun wrong(): PuzzleTable =
        copy(
            lives = lives?.mapIndexed { i, l -> if (i == at) l - 1 else l },
            rows = rows.mapIndexed { i, r -> if (i == at) 0 else r },
        )

    /** The next person who still has a life */
    fun next(): PuzzleTable = copy(at = nextSeat(at, players.size) { seat -> lives != null && lives[seat] <= 0 })

    companion object {
        fun withLives(players: List<TurnPlayer>): PuzzleTable =
            PuzzleTable(players, lives = List(players.size) { livesFor(players.size) })
    }
}
