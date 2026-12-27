package com.github.damontecres.wholphin.ui.games.oneremote

import com.github.damontecres.wholphin.ui.games.turns.nextSeat
import kotlin.random.Random

/*
 * The rules of the games a whole room plays with one remote (Ben 2026-12-26: "more games we can play with one remote",
 * "rotate between players"). Plain Kotlin, so the tests can play them. The browser has the same rules in
 * server/web/js/bremote.js: change both.
 */

/** One more roll: add up two dice for as long as you dare. A one wipes out the turn. */
internal class RollGame(
    val players: Int,
    private val random: Random = Random.Default,
) {
    /** Bigger groups play to 50, so nobody waits too long */
    val goal: Int = if (players > 4) 50 else 100
    val totals = IntArray(players)
    var at = 0
        private set
    var dice = listOf(6, 5)
        private set

    /** What this turn is worth so far */
    var turn = 0
        private set

    /** What the one just cost, while the "Oh no" screen shows */
    var lost: Int? = null
        private set
    var winner: Int? = null
        private set

    val canKeep: Boolean get() = turn > 0 && lost == null && winner == null

    fun roll() {
        if (lost != null || winner != null) return
        dice = List(2) { random.nextInt(1, 7) }
        if (1 in dice) {
            lost = turn
            turn = 0
        } else {
            turn += dice.sum()
        }
    }

    fun keep() {
        if (!canKeep) return
        totals[at] += turn
        turn = 0
        if (totals[at] >= goal) winner = at else at = nextSeat(at, players)
    }

    /** After a one: the next player */
    fun next() {
        if (lost == null) return
        lost = null
        at = nextSeat(at, players)
    }
}

/** Don't wake the bear: one jar in the row wakes it, and nobody knows which. The last player left wins. */
internal class BearGame(
    val players: Int,
    private val random: Random = Random.Default,
) {
    /** A small group gets a few tries each, so the game isn't over after one jar */
    val livesEach: Int =
        when {
            players <= 3 -> 3
            players <= 5 -> 2
            else -> 1
        }
    val lives = IntArray(players) { livesEach }
    val taken = mutableSetOf<Int>()
    var at = 0
        private set
    var awake = false
        private set
    private var trap = random.nextInt(JARS)

    val winner: Int? get() = lives.indices.singleOrNull { lives[it] > 0 }
    val left: Int get() = lives.count { it > 0 }

    /** Takes the jar. False when it can't be taken (again). */
    fun pick(jar: Int): Boolean {
        if (awake || winner != null || jar !in 0 until JARS || jar in taken) return false
        if (jar == trap) {
            awake = true
            lives[at]--
        } else {
            taken += jar
            at = nextSeat(at, players) { lives[it] == 0 }
        }
        return true
    }

    /** The bear nods off again: a new row of jars for the next player */
    fun sleep() {
        if (!awake || winner != null) return
        awake = false
        taken.clear()
        trap = random.nextInt(JARS)
        at = nextSeat(at, players) { lives[it] == 0 }
    }

    companion object {
        const val JARS = 8
    }
}

/** Back to the TV: everybody but the guesser sees the word and describes it, for a minute */
internal class BackGame(
    val players: Int,
    private val nextWord: () -> SecretWord,
) {
    enum class Step { READY, PLAY, DONE, OVER }

    /** With two or three players everybody guesses twice */
    val rounds: Int = if (players <= 3) 2 else 1
    val scores = IntArray(players)
    var step = Step.READY
        private set
    var at = 0
        private set
    var round = 1
        private set
    var left = SECONDS
        private set
    var word = nextWord()
        private set

    /** This turn's words, and whether they were guessed */
    val seen = mutableListOf<Pair<String, Boolean>>()
    val right: Int get() = seen.count { it.second }

    val last: Boolean get() = round == rounds && at == players - 1
    val winners: List<Int> get() = scores.indices.filter { scores[it] == scores.max() }

    fun start() {
        if (step != Step.READY) return
        seen.clear()
        left = SECONDS
        word = nextWord()
        step = Step.PLAY
    }

    fun answer(got: Boolean) {
        if (step != Step.PLAY) return
        seen += word.word to got
        word = nextWord()
    }

    /** One second went by */
    fun tick() {
        if (step != Step.PLAY) return
        left--
        if (left <= 0) {
            scores[at] += right
            step = Step.DONE
        }
    }

    fun next() {
        if (step != Step.DONE) return
        if (last) {
            step = Step.OVER
            return
        }
        if (at == players - 1) round++
        at = nextSeat(at, players)
        step = Step.READY
    }

    companion object {
        const val SECONDS = 60
    }
}

/** Ten days on the island: one team. Every day somebody else decides for everyone. */
internal class IslandGame(
    private val story: IslandStory,
    val names: List<String>,
    private val random: Random = Random.Default,
    /** What happened in earlier games on this device comes back last */
    private val seen: MutableSet<String> = mutableSetOf(),
) {
    /** Food, Water, Boat and Spirits, 0 to 100 */
    val bars = START.copyOf()
    var day = 1
        private set
    var at = 0
        private set
    lateinit var event: IslandEvent
        private set

    /** What came of today's choice, until the next day starts */
    var outcome: IslandOutcome? = null
        private set

    /** Why the game ended: "boat", "rescue", "food", "water" or "spirits" */
    var end: String? = null
        private set
    private var pal = ""
    private val used = mutableSetOf<IslandEvent>()
    private val flags = mutableSetOf<String>()
    private val did = List(names.size) { IntArray(4) }

    init {
        wake()
    }

    private fun wake() {
        val can = story.events.filter { it !in used && (it.needs == null || it.needs in flags) }
        val next = can.filter { it.needs != null }
        val fresh = can.filter { it.t !in seen }
        event = (if (next.isNotEmpty() && random.nextBoolean()) next else fresh.ifEmpty { can }).random(random)
        used += event
        seen += event.t
        if (seen.size >= story.events.size - DAYS) seen.clear()
        pal = names.filterIndexed { i, _ -> i != at }.randomOrNull(random) ?: story.solo
    }

    fun choose(choice: Int) {
        if (outcome != null || end != null) return
        val what =
            event.c
                .getOrNull(choice)
                ?.o
                ?.random(random) ?: return
        outcome = what
        what.flag?.let { flags += it }
        what.e.forEachIndexed { i, by ->
            bars[i] = (bars[i] + by).coerceIn(0, FULL)
            did[at][i] += by
        }
    }

    /** The night takes its share, then a new day starts or the story ends */
    fun next() {
        if (outcome == null || end != null) return
        if (bars[BOAT] >= FULL) {
            end = "boat"
            return
        }
        NIGHT.forEachIndexed { i, by -> bars[i] = (bars[i] - by).coerceAtLeast(0) }
        end =
            when {
                bars[FOOD] == 0 -> "food"
                bars[WATER] == 0 -> "water"
                bars[SPIRITS] == 0 -> "spirits"
                day == DAYS -> "rescue"
                else -> null
            }
        if (end != null) return
        day++
        at = nextSeat(at, names.size)
        outcome = null
        wake()
    }

    val good: Boolean get() = end == "boat" || end == "rescue"

    fun say(text: String): String = text.replace("{who}", names[at]).replace("{pal}", pal)

    /** What everybody will be remembered for */
    fun remembered(): List<String> =
        names.mapIndexed { i, name ->
            val mine = did[i]
            val best = mine.indices.maxBy { mine[it] }
            name + " " + if (mine[best] <= 0) "caused most of the trouble" else FAME[best]
        }

    companion object {
        const val DAYS = 10
        const val FULL = 100
        const val FOOD = 0
        const val WATER = 1
        const val BOAT = 2
        const val SPIRITS = 3
        val BARS = listOf("Food", "Water", "Boat", "Spirits")
        private val START = intArrayOf(60, 60, 0, 60)
        private val NIGHT = intArrayOf(6, 6, 0, 3)
        private val FAME =
            listOf("kept everybody fed", "always found something to drink", "built most of the boat", "kept everybody smiling")
    }
}
