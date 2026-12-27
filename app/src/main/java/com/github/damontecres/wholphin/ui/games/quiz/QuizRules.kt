package com.github.damontecres.wholphin.ui.games.quiz

import com.github.damontecres.wholphin.ui.games.puzzles.PuzzleTitle
import com.github.damontecres.wholphin.ui.games.puzzles.lookAlikes
import kotlin.math.abs
import kotlin.random.Random

/** A question with four answers */
internal data class QuizQuestion(
    val prompt: String,
    val choices: List<String>,
    /** Which of the [choices] is right */
    val answer: Int,
    val title: PuzzleTitle,
    /** A line from the story, under the question */
    val plot: String = "",
    val image: String? = null,
    /** The [image] is a scene and not a poster */
    val wide: Boolean = false,
)

/** What a quiz question is about */
internal enum class QuizKind { SCENE, ACTOR, FIRST, STORY }

/** A question with a number for an answer. IMDb scores count in tenths (7.4 = 74). */
internal data class NumberQuestion(
    val prompt: String,
    val value: Int,
    val tenths: Boolean,
    /** The number as it is written under the line */
    val shown: String,
    /** The answer as a sentence */
    val said: String,
    /** Where everyone's guess starts, the same for every question of this kind, so it gives nothing away */
    val start: Int,
    val range: IntRange,
    /** How far off Glowfin is at the least and at the most */
    val off: IntRange,
) {
    fun words(guess: Int): String = if (tenths) "${guess / 10}.${guess % 10}" else "$guess"

    /** For the number line, which knows real numbers */
    fun real(guess: Int): Double = if (tenths) guess / 10.0 else guess.toDouble()
}

/** The rules of Quiz night, Name that intro and Closest wins (the web's bquiz.js has the same) */
internal object QuizRules {
    const val QUESTION_MS = 20_000L
    const val GUESS_MS = 40_000L

    /** "Which came out first?": the first one is at least this many years older than the others */
    const val CLEAR_YEARS = 5
    private const val SHORTEST_STORY = 40

    /** A right answer is 100 points, and up to 50 more for a fast one */
    fun points(
        left: Long,
        of: Long,
    ): Int = 100 + (50 * left.coerceIn(0, of) / of).toInt()

    /** Everyone guesses every number, so more people get fewer questions */
    fun closestRounds(people: Int): Int =
        when {
            people <= 4 -> 8
            people <= 6 -> 6
            else -> 5
        }

    /** The closest guess is 100 points, and 50 more when it is exactly right. Two that are as close both get them. */
    fun closestPoints(
        guesses: List<Int>,
        truth: Int,
    ): List<Int> {
        val best = guesses.minOfOrNull { abs(it - truth) } ?: return emptyList()
        return guesses.map { guess ->
            when {
                guess == truth -> 150
                abs(guess - truth) == best -> 100
                else -> 0
            }
        }
    }

    /** One step at first, and bigger ones the longer the button is held */
    fun step(held: Int): Int =
        when {
            held < 12 -> 1
            held < 36 -> 2
            else -> 5
        }

    /** A question about [t], or null when Tower doesn't know enough about it for this kind */
    fun question(
        t: PuzzleTitle,
        all: List<PuzzleTitle>,
        kind: QuizKind,
    ): QuizQuestion? =
        when (kind) {
            QuizKind.SCENE -> {
                t.stills.randomOrNull()?.let { still ->
                    names("Which one is this scene from?", t, all)?.copy(image = still, wide = true)
                }
            }

            QuizKind.ACTOR -> {
                actor(t, all)
            }

            QuizKind.FIRST -> {
                first(t, all)
            }

            QuizKind.STORY -> {
                val story = hideName(firstSentence(t.overview), t.name)
                if (story.length < SHORTEST_STORY) null else names("Which one is this?", t, all)?.copy(plot = story)
            }
        }

    /** Four names to pick from, [t] and three like it */
    fun names(
        prompt: String,
        t: PuzzleTitle,
        all: List<PuzzleTitle>,
    ): QuizQuestion? {
        val others = lookAlikes(t, all, 3, { it.name }, { it.genres }, { it.year }, { it.isSeries }, { it.anime }).map { it.name }
        if (others.size < 3) return null
        val choices = (others + t.name).shuffled()
        return QuizQuestion(prompt, choices, choices.indexOf(t.name), t)
    }

    private fun actor(
        t: PuzzleTitle,
        all: List<PuzzleTitle>,
    ): QuizQuestion? {
        val name = t.actors.firstOrNull()?.name ?: return null
        val own = t.actors.map { it.name }.toSet()
        val others =
            all
                .shuffled()
                .mapNotNull { it.actors.firstOrNull()?.name }
                .filter { it !in own }
                .distinct()
                .take(3)
        if (others.size < 3) return null
        val choices = (others + name).shuffled()
        return QuizQuestion("Who is in ${t.label}?", choices, choices.indexOf(name), t, image = t.poster)
    }

    private fun first(
        t: PuzzleTitle,
        all: List<PuzzleTitle>,
    ): QuizQuestion? {
        val year = t.year ?: return null
        val later =
            all
                .filter { it.name != t.name && (it.year ?: 0) >= year + CLEAR_YEARS }
                .shuffled()
                .take(3)
                .map { it.name }
        if (later.size < 3) return null
        val choices = (later + t.name).shuffled()
        return QuizQuestion("Which of these came out first?", choices, choices.indexOf(t.name), t)
    }

    /** Everything about [t] that is a number */
    fun numbers(
        t: PuzzleTitle,
        thisYear: Int,
    ): List<NumberQuestion> =
        listOfNotNull(
            t.year?.takeIf { it in 1900..thisYear && !t.nameHasYear }?.let {
                NumberQuestion(
                    prompt = "What year did ${t.name} come out?",
                    value = it,
                    tenths = false,
                    shown = "$it",
                    said = "${t.name} came out in $it",
                    start = 2000,
                    range = 1900..thisYear,
                    off = 2..14,
                )
            },
            t.runtimeMin?.takeIf { !t.isSeries && it in 40..300 }?.let {
                NumberQuestion(
                    prompt = "How many minutes long is ${t.name}?",
                    value = it,
                    tenths = false,
                    shown = "$it minutes",
                    said = "${t.name} is $it minutes long",
                    start = 100,
                    range = 1..400,
                    off = 4..35,
                )
            },
            t.rating.takeIf { it in 1..100 }?.let {
                val score = "${it / 10}.${it % 10}"
                NumberQuestion(
                    prompt = "What score does ${t.name} have on IMDb?",
                    value = it,
                    tenths = true,
                    shown = score,
                    said = "${t.name} has $score on IMDb",
                    start = 50,
                    range = 10..100,
                    off = 3..20,
                )
            },
        )

    /** Glowfin plays along with somebody who is alone. It is never exactly right. */
    fun glowfinGuess(
        q: NumberQuestion,
        random: Random = Random.Default,
    ): Int {
        val off = q.off.random(random)
        val guess = if (random.nextBoolean()) q.value + off else q.value - off
        return if (guess in q.range) guess else 2 * q.value - guess
    }

    fun firstSentence(text: String): String = text.split(Regex("(?<=[.!?])\\s+")).first().trim()

    /** Hides the title's own name inside its story */
    fun hideName(
        text: String,
        name: String,
    ): String = text.replace(Regex(Regex.escape(name), RegexOption.IGNORE_CASE), "…")
}
