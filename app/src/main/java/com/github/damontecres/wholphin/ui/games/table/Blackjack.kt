package com.github.damontecres.wholphin.ui.games.table

import kotlin.random.Random

/**
 * Blackjack with pretend chips only (Ben 2026-12-03). Glowfin is always the dealer. Everyone starts with 100 chips
 * and a game is [handsPerNight] hands; most chips at the end wins.
 *
 * Each hand: everyone bets, then two cards each and two for the dealer (one face down). Seats take turns: take a card,
 * stay, double the bet (first two cards) or split (a pair, once). Blackjack pays 3 to 2, the dealer stands on 17,
 * no insurance.
 */
class Blackjack(
    override val names: List<String>,
    private val random: Random = Random.Default,
    start: Int = 100,
    val handsPerNight: Int = 10,
) : CardGame {
    override val seats = names.size
    override val secret = false
    val chips = IntArray(seats) { start }

    /** What each seat bet on this hand */
    private val bets = IntArray(seats)
    private val betIn = BooleanArray(seats)
    private val playing = BooleanArray(seats)

    /** Each seat's hands (two after a split) and what's riding on each */
    private val hands = List(seats) { mutableListOf<MutableList<Card>>() }
    private val stakes = List(seats) { mutableListOf<Int>() }
    private val cur = IntArray(seats)
    private val won = IntArray(seats)
    private val dealer = mutableListOf<Card>()
    private var shoe = mutableListOf<Card>()
    private var toAct = -1
    var handNo = 0
        private set

    private enum class Phase { BET, PLAY, RESULT, OVER }

    private var phase = Phase.BET
    override var message = ""
        private set

    init {
        newShoe()
        startBetting()
    }

    private fun newShoe() {
        shoe = MutableList(DECKS) { Card.deck() }.flatten().shuffled(random).toMutableList()
    }

    private fun draw(): Card {
        if (shoe.isEmpty()) newShoe()
        return shoe.removeAt(shoe.size - 1)
    }

    private fun startBetting() {
        if (handNo >= handsPerNight || chips.all { it <= 0 }) {
            phase = Phase.OVER
            message = if (handNo >= handsPerNight) "That was the last hand." else "Everyone is out of chips."
            return
        }
        if (shoe.size < 52) newShoe()
        for (s in 0 until seats) {
            betIn[s] = false
            playing[s] = false
            hands[s].clear()
            stakes[s].clear()
            cur[s] = 0
            won[s] = 0
            bets[s] = 0
        }
        dealer.clear()
        toAct = -1
        phase = Phase.BET
        message = ""
    }

    private fun deal() {
        handNo++
        for (s in 0 until seats) {
            playing[s] = betIn[s]
            if (!playing[s]) continue
            chips[s] -= bets[s]
            stakes[s].add(bets[s])
            hands[s].add(mutableListOf())
        }
        repeat(2) {
            for (s in 0 until seats) if (playing[s]) hands[s][0].add(draw())
            dealer.add(draw())
        }
        if (isBlackjack(dealer)) {
            message = "Glowfin has blackjack."
            return settle()
        }
        toAct = -1
        nextSeat()
    }

    /** Moves to the next seat that still has a move, or lets the dealer play */
    private fun nextSeat() {
        var s = toAct + 1
        while (s < seats) {
            if (playing[s] && !(hands[s].size == 1 && isBlackjack(hands[s][0]))) {
                toAct = s
                cur[s] = 0
                autoStand(s)
                return
            }
            s++
        }
        toAct = -1
        dealerPlays()
    }

    /** A hand on 21 (after a split) needs no more cards */
    private fun autoStand(s: Int) {
        while (cur[s] < hands[s].size && total(hands[s][cur[s]]).first >= 21) cur[s]++
        if (cur[s] >= hands[s].size) nextSeat()
    }

    private fun nextHand(s: Int) {
        cur[s]++
        autoStand(s)
    }

    private fun dealerPlays() {
        val anyAlive =
            (0 until seats).any { s ->
                playing[s] &&
                    hands[s].any { total(it).first <= 21 && !(hands[s].size == 1 && isBlackjack(it)) }
            }
        if (anyAlive) {
            while (total(dealer).first < 17) dealer.add(draw())
        }
        val d = total(dealer).first
        message = if (d > 21) "Glowfin went over 21 with $d." else "Glowfin has $d."
        settle()
    }

    private fun settle() {
        val d = total(dealer).first
        val dealerBj = isBlackjack(dealer)
        for (s in 0 until seats) {
            if (!playing[s]) continue
            var back = 0
            hands[s].forEachIndexed { i, h ->
                val stake = stakes[s][i]
                val t = total(h).first
                val natural = hands[s].size == 1 && isBlackjack(h)
                back +=
                    when {
                        natural && dealerBj -> stake
                        natural -> stake + stake * 3 / 2
                        dealerBj -> 0
                        t > 21 -> 0
                        d > 21 || t > d -> stake * 2
                        t == d -> stake
                        else -> 0
                    }
            }
            chips[s] += back
            won[s] = back - stakes[s].sum()
        }
        toAct = -1
        phase = Phase.RESULT
    }

    override fun hand(seat: Int): List<Card> =
        when {
            hands[seat].isEmpty() -> emptyList()
            phase == Phase.PLAY && seat == toAct -> hands[seat][cur[seat].coerceAtMost(hands[seat].size - 1)].toList()
            else -> hands[seat].flatten()
        }

    private val up: Card? get() = dealer.firstOrNull()

    override fun turn(seat: Int): SeatTurn? {
        if (seat !in 0 until seats) return null
        return when (phase) {
            Phase.BET -> {
                if (betIn[seat] || chips[seat] <= 0) return null
                val all = chips[seat]
                val buttons = BETS.filter { it < all }.map { SeatButton("bet$it", "Bet $it") } + SeatButton("bet$all", "Bet all $all")
                SeatTurn("How much do you bet?", buttons = buttons)
            }

            Phase.PLAY -> {
                if (seat != toAct || cur[seat] >= hands[seat].size) return null
                val h = hands[seat][cur[seat]]
                val stake = stakes[seat][cur[seat]]
                val buttons = mutableListOf(SeatButton("hit", "Take a card"), SeatButton("stand", "Stay"))
                if (h.size == 2 && chips[seat] >= stake) buttons.add(SeatButton("double", "Double the bet"))
                if (canSplit(seat)) buttons.add(SeatButton("split", "Split the pair"))
                SeatTurn("Closest to 21 wins", buttons = buttons)
            }

            else -> {
                null
            }
        }
    }

    private fun canSplit(seat: Int): Boolean {
        val h = hands[seat].getOrNull(cur[seat]) ?: return false
        return hands[seat].size == 1 && h.size == 2 && value(h[0]) == value(h[1]) && chips[seat] >= stakes[seat][0]
    }

    override fun press(
        seat: Int,
        button: String,
        picked: List<Int>,
    ): Boolean {
        val t = turn(seat) ?: return false
        if (t.buttons.none { it.id == button }) return false
        if (phase == Phase.BET) {
            bets[seat] = button.removePrefix("bet").toInt()
            betIn[seat] = true
            message = "${names[seat]} bet ${bets[seat]}."
            if ((0 until seats).all { betIn[it] || chips[it] <= 0 }) {
                phase = Phase.PLAY
                deal()
            }
            return true
        }
        val i = cur[seat]
        val h = hands[seat][i]
        when (button) {
            "hit" -> {
                h.add(draw())
                val n = total(h).first
                message = if (n > 21) "${names[seat]} went over 21 with $n." else "${names[seat]} took a card and has $n."
                if (n >= 21) nextHand(seat)
            }

            "stand" -> {
                message = "${names[seat]} stays on ${total(h).first}."
                nextHand(seat)
            }

            "double" -> {
                chips[seat] -= stakes[seat][i]
                stakes[seat][i] *= 2
                h.add(draw())
                message = "${names[seat]} doubled the bet and has ${total(h).first}."
                nextHand(seat)
            }

            "split" -> {
                chips[seat] -= stakes[seat][0]
                val second = mutableListOf(h.removeAt(1))
                hands[seat].add(second)
                stakes[seat].add(stakes[seat][0])
                h.add(draw())
                second.add(draw())
                message = "${names[seat]} split the pair."
                if (h[0].rank == 1) {
                    // Split aces get one card each
                    cur[seat] = hands[seat].size
                    nextSeat()
                } else {
                    autoStand(seat)
                }
            }
        }
        return true
    }

    override val waiting: Boolean get() = phase == Phase.RESULT

    override fun advance() {
        if (waiting) startBetting()
    }

    override val over: Boolean get() = phase == Phase.OVER

    // ---------- what the table shows ----------

    /** A seat's hands: none before the cards are dealt, two after a split. Copies, so the screen draws a new card. */
    fun handsOf(seat: Int): List<List<Card>> = hands[seat].map { it.toList() }

    /** Which of its hands [seat] is playing, or -1 */
    fun playingHand(seat: Int): Int = if (phase == Phase.PLAY && seat == toAct) cur[seat] else -1

    val betting: Boolean get() = phase == Phase.BET

    /** The dealer's cards that lie face up */
    val dealerShows: List<Card> get() = if (phase == Phase.PLAY) listOfNotNull(up) else dealer.toList()

    val dealerHides: Boolean get() = phase == Phase.PLAY

    /** "18", or "14 and 20" after a split */
    fun totals(seat: Int): String = hands[seat].joinToString(" and ") { total(it).first.toString() }

    /** Next to a seat's cards: what it bet, or how the hand ended */
    fun handLine(seat: Int): String =
        when {
            phase == Phase.RESULT && playing[seat] -> {
                when {
                    won[seat] > 0 && hands[seat].size == 1 && isBlackjack(hands[seat][0]) -> "Blackjack! Won ${won[seat]}"
                    won[seat] > 0 -> "Won ${won[seat]}"
                    won[seat] < 0 -> "Lost ${-won[seat]}"
                    else -> "A tie"
                }
            }

            stakes[seat].isNotEmpty() -> {
                "Bet ${stakes[seat].sum()}"
            }

            betIn[seat] -> {
                "Bet ${bets[seat]}"
            }

            else -> {
                ""
            }
        }

    override fun seatLine(seat: Int): String = if (chips[seat] <= 0 && bets[seat] == 0) "Out of chips" else chipsLine(seat) + " left"

    private fun chipsLine(seat: Int): String = if (chips[seat] == 1) "1 chip" else "${commas(chips[seat])} chips"

    override fun score(seat: Int): Int = chips[seat]

    override fun endLine(seat: Int): String = chipsLine(seat)

    // ---------- Glowfin: the textbook way ----------

    override fun glowfin(seat: Int): Pair<String, List<Int>>? {
        val t = turn(seat) ?: return null
        val ids = t.buttons.map { it.id }
        if (phase == Phase.BET) return (if (chips[seat] > 60) "bet20" else ids.first()) to emptyList()
        val h = hands[seat][cur[seat]]
        val (n, soft) = total(h)
        val d = up?.let { value(it) } ?: 10
        val pair = canSplit(seat)
        val choice =
            when {
                pair && (h[0].rank == 1 || value(h[0]) == 8) -> "split"
                pair && value(h[0]) == 9 && d !in listOf(7, 10, 11) -> "split"
                soft && n <= 17 -> if (n >= 15 && d in 4..6 && "double" in ids) "double" else "hit"
                soft && n == 18 -> if (d >= 9) "hit" else "stand"
                soft -> "stand"
                n <= 8 -> "hit"
                n == 9 -> if (d in 3..6 && "double" in ids) "double" else "hit"
                n == 10 -> if (d in 2..9 && "double" in ids) "double" else "hit"
                n == 11 -> if (d != 11 && "double" in ids) "double" else "hit"
                n == 12 -> if (d in 4..6) "stand" else "hit"
                n <= 16 -> if (d in 2..6) "stand" else "hit"
                else -> "stand"
            }
        return choice to emptyList()
    }

    companion object {
        const val DECKS = 4
        val BETS = listOf(10, 20, 50)

        /** A card's count: aces 11 (or 1), faces 10 */
        fun value(c: Card): Int =
            when {
                c.rank == 1 -> 11
                c.rank >= 10 -> 10
                else -> c.rank
            }

        /** The best total and whether an ace still counts as 11 ("soft") */
        fun total(cards: List<Card>): Pair<Int, Boolean> {
            var sum = cards.sumOf { value(it) }
            var aces = cards.count { it.rank == 1 }
            while (sum > 21 && aces > 0) {
                sum -= 10
                aces--
            }
            return sum to (aces > 0)
        }

        fun commas(n: Int): String =
            if (n < 0) {
                "-" + commas(-n)
            } else {
                n
                    .toString()
                    .reversed()
                    .chunked(3)
                    .joinToString(",")
                    .reversed()
            }

        fun isBlackjack(cards: List<Card>): Boolean = cards.size == 2 && total(cards).first == 21
    }
}
