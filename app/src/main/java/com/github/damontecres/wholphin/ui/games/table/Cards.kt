package com.github.damontecres.wholphin.ui.games.table

import kotlin.random.Random

/*
 * The card games played at the Table (Crazy Eights, Go Fish, Blackjack) all speak this shape, so the table on the
 * screen, the turns and Glowfin's players work the same way for every game.
 *
 * Each seat holds a hand. When it's a seat's turn the game says what it can do: which cards it may pick and which
 * buttons it may press. The seat presses a button, with a card when the button needs one.
 */

/** A button a seat can press now. [cards] is how many picked cards it needs: 0 or 1 */
data class SeatButton(
    val id: String,
    val label: String,
    val cards: Int = 0,
)

/** What a seat can do right now */
data class SeatTurn(
    /** Plain words for the seat, like "Nothing fits. Draw a card." */
    val prompt: String,
    /** The hand cards (by index) that can be picked */
    val playable: Set<Int> = emptySet(),
    val buttons: List<SeatButton> = emptyList(),
)

/** One card game being played at the table */
interface CardGame {
    val seats: Int
    val names: List<String>

    /** Nobody else may see a hand, so it stays hidden until its player is ready */
    val secret: Boolean

    fun hand(seat: Int): List<Card>

    /** What [seat] can do now, or null when it's not their move */
    fun turn(seat: Int): SeatTurn?

    /** [seat] presses [button] with these hand cards picked; false when that isn't allowed */
    fun press(
        seat: Int,
        button: String,
        picked: List<Int>,
    ): Boolean

    /** Glowfin playing [seat]: the button and cards it picks */
    fun glowfin(seat: Int): Pair<String, List<Int>>?

    /** The end of a hand is showing; the table calls [advance] after a pause */
    val waiting: Boolean

    fun advance()

    val over: Boolean

    /** Under a seat's name: "8 cards" */
    fun seatLine(seat: Int): String

    /** What just happened, in plain words */
    val message: String

    /** How well a seat did, once it's over: the most wins */
    fun score(seat: Int): Int

    /** The same in words: "12 cards left" */
    fun endLine(seat: Int): String

    fun winners(): Set<Int> {
        val top = (0 until seats).maxOf { score(it) }
        return (0 until seats).filter { score(it) == top }.toSet()
    }

    /** Whose move it is, or -1 while nobody can do anything */
    val current: Int get() = (0 until seats).firstOrNull { turn(it) != null } ?: -1
}

/** Aces count high in trick games and poker */
val Card.high: Int get() = if (rank == 1) 14 else rank

/** Short text for a card, like "Q♠" */
val Card.label: String get() = rankName + suitMark

/** A card in words, like "6 of diamonds" */
val Card.spoken: String
    get() {
        val name =
            when (rank) {
                1 -> "ace"
                11 -> "jack"
                12 -> "queen"
                13 -> "king"
                else -> rank.toString()
            }
        return "$name of ${SUIT_NAMES[suit]}"
    }

fun cardsLine(n: Int): String = if (n == 1) "1 card" else "$n cards"

/** How a card travels to a phone: "12-3" */
val Card.code: String get() = "$rank-$suit"

fun cardFromCode(code: String): Card? {
    val (r, s) = code.split('-').mapNotNull { it.toIntOrNull() }.takeIf { it.size == 2 } ?: return null
    return if (r in 1..13 && s in 0..3) Card(r, s) else null
}

fun shuffledDeck(random: Random): MutableList<Card> = Card.deck().shuffled(random).toMutableList()

/** Hands sorted by suit (clubs, diamonds, spades, hearts so colours take turns), then rank with aces high */
fun MutableList<Card>.sortHand() {
    val order = intArrayOf(0, 1, 3, 2)
    sortWith(compareBy({ order[it.suit] }, { it.high }))
}

val SUIT_NAMES = listOf("clubs", "diamonds", "hearts", "spades")
