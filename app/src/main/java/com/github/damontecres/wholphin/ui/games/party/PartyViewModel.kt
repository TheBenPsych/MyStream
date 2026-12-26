package com.github.damontecres.wholphin.ui.games.party

import android.content.Context
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.github.damontecres.wholphin.ui.games.ember.EmberLinkHost
import com.github.damontecres.wholphin.ui.games.ember.Joined
import com.github.damontecres.wholphin.ui.games.ember.PhoneAction
import com.github.damontecres.wholphin.ui.games.ember.PhonePerson
import com.github.damontecres.wholphin.ui.games.ember.PhoneView
import com.github.damontecres.wholphin.ui.games.puzzles.PuzzlePool
import com.github.damontecres.wholphin.ui.games.puzzles.PuzzleTitle
import com.github.damontecres.wholphin.ui.setup.PictureGroup
import com.github.damontecres.wholphin.ui.setup.ProfilePicture
import com.github.damontecres.wholphin.util.launch
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.update
import timber.log.Timber
import java.util.UUID
import javax.inject.Inject
import kotlin.math.abs

/** The party games (Ben's picks from Idea Box 21, plus Name that intro from Batch list 5) */
enum class PartyKind(
    val title: String,
    val about: String,
    val minPlayers: Int,
    val steps: List<String>,
) {
    QUIZ(
        "Quiz night",
        "10 quick rounds about the movies and shows on Tower. Everyone answers on their own Android phone.",
        1,
        listOf("A question shows on the TV.", "Answer on your phone.", "Fast right answers score more."),
    ),
    FAKE_PLOT(
        "Fake plot",
        "Everyone writes a made-up plot for a real title. Then vote for the one you think is real.",
        3,
        listOf("Write a fake plot on your phone.", "Vote for the real plot.", "Score for finding it and for fooling others."),
    ),
    DRAW(
        "Draw the movie",
        "One phone gets a secret movie and draws it. The drawing shows on the TV and everyone else guesses.",
        3,
        listOf(
            "Your phone shows a secret title: draw it.",
            "Others pick the answer on their phones.",
            "Fast guesses score more, and so does the artist.",
        ),
    ),
    CLOSEST(
        "Closest wins",
        "Guess a number: the year, the length, the IMDb score. Closest guess wins the round.",
        1,
        listOf("A question shows on the TV.", "Type a number on your phone.", "Closest gets 1,000. Exactly right gets a bonus."),
    ),
    CAPTION(
        "Caption this",
        "A real scene from a movie shows on the TV. Everyone writes a funny caption on their phone, then votes for the best one.",
        3,
        listOf(
            "Look at the scene on the TV.",
            "Write a funny caption on your phone.",
            "Vote for the best. 500 points for every vote you get.",
        ),
    ),
    NAME_INTRO(
        "Name that intro",
        "The TV plays a few seconds of a show's opening song. Everyone picks the show on their own Android phone.",
        1,
        listOf("Listen to the opening on the TV.", "Pick the show on your phone.", "Fast right answers score more."),
    ),
}

enum class PartyPhase { LOBBY, QUESTION, WRITE, VOTE, DRAWING, REVEAL, OVER }

data class PartyPlayer(
    val id: String,
    val name: String,
    val score: Int = 0,
    /** Their phone left part way through a game: nobody waits for them, and they keep their points */
    val away: Boolean = false,
    /** Which of the eight colours of light is theirs, the same from joining to the end */
    val seat: Int = 0,
    /** Their picture ([com.github.damontecres.wholphin.ui.setup.ProfilePicture.number]), different for everyone */
    val picture: Int = 0,
)

/** One fake (or the real) plot in "Fake plot" */
data class PartyPlot(
    val text: String,
    /** Who wrote it; null = the real plot */
    val by: String?,
)

data class PartyUi(
    val kind: PartyKind = PartyKind.QUIZ,
    val phase: PartyPhase = PartyPhase.LOBBY,
    val players: List<PartyPlayer> = emptyList(),
    val round: Int = 0,
    val rounds: Int = 0,
    val prompt: String = "",
    val image: String? = null,
    /** Wide picture (a scene) rather than a poster */
    val wide: Boolean = false,
    val choices: List<String> = emptyList(),
    /** When the current question ends (System.currentTimeMillis()) */
    val endsAt: Long = 0,
    /** How long the current question lasts in all, for the line that shows the time left */
    val lasts: Long = 0,
    /** Players who answered this question */
    val answered: Set<String> = emptySet(),
    val reveal: String = "",
    /** The answer: what everyone got this round (player id to points) */
    val gained: Map<String, Int> = emptyMap(),
    /** The answer: what everyone picked (player id to the number of the choice or plot) */
    val picks: Map<String, Int> = emptyMap(),
    /** The answer: the choice or plot that was right (or voted funniest); -1 = none */
    val right: Int = -1,
    /** Closest wins: everyone's number, the real one, and how the real one is written */
    val guesses: Map<String, Double> = emptyMap(),
    val truth: Double? = null,
    val truthWords: String = "",
    val plots: List<PartyPlot> = emptyList(),
    /** Draw the movie: who is drawing, and the lines so far (each "x,y x,y …" out of 1000) */
    val drawer: String? = null,
    val lines: List<String> = emptyList(),
    val title: PuzzleTitle? = null,
    /** Name that intro: the opening song playing on the TV (a file on this device) */
    val sound: String? = null,
    val loading: Boolean = false,
    val error: String? = null,
)

/**
 * Benflix party games on a TV: phones join over the home Wi-Fi (the same link as Ember Road, with
 * its own name so the two don't mix), answer on their screens, and the TV shows the questions and
 * the scores.
 */
@HiltViewModel
class PartyViewModel
    @Inject
    constructor(
        @param:ApplicationContext private val context: Context,
        private val pool: PuzzlePool,
        private val helper: com.github.damontecres.wholphin.services.GameLibraryClient,
    ) : ViewModel() {
        private val _ui = MutableStateFlow(PartyUi())
        val ui: StateFlow<PartyUi> = _ui
        private var host: EmberLinkHost? = null
        private var job: Job? = null
        private var titles: List<PuzzleTitle> = emptyList()

        /** Per-question answers: player id to what they sent */
        private val answers = mutableMapOf<String, String>()
        private val answerTimes = mutableMapOf<String, Long>()
        private var answerIndex = -1
        private var answerNumber = 0.0
        private var startedAt = 0L

        /** Fake plot: who voted for which plot (player id to plot index) */
        private val votes = mutableMapOf<String, Int>()
        private var drawOrder: List<String> = emptyList()

        /** Name that intro: opening songs already fetched from Tower, ready to play, and the player for them */
        private val introsReady = ArrayDeque<Pair<PuzzleTitle, java.io.File>>()
        private val introsTried = mutableSetOf<UUID>()
        private var introWarm: Job? = null
        private var clipPlayer: android.media.MediaPlayer? = null

        fun setup(kind: PartyKind) {
            if (host != null && _ui.value.kind == kind) return
            _ui.value = PartyUi(kind = kind)
            host?.stop()
            host =
                EmberLinkHost(
                    context = context.applicationContext,
                    onJoin = { j ->
                        _ui.update { u ->
                            if (u.players.any { it.id == j.id }) {
                                u.copy(players = u.players.map { if (it.id == j.id) it.copy(away = false) else it })
                            } else {
                                val name = freeName(j.name, u.players.map { it.name })
                                u.copy(
                                    players =
                                        u.players +
                                            PartyPlayer(
                                                id = j.id,
                                                name = name,
                                                seat = freeSeat(u.players.map { it.seat }),
                                                picture = freePicture(name, u.players.map { it.picture }),
                                            ),
                                )
                            }
                        }
                        push()
                    },
                    onLeave = { j ->
                        _ui.update { u ->
                            if (u.phase == PartyPhase.LOBBY) {
                                u.copy(players = u.players.filter { it.id != j.id })
                            } else {
                                // Mid-game: keep their points on the board, but stop waiting for them
                                u.copy(players = u.players.map { if (it.id == j.id) it.copy(away = true) else it })
                            }
                        }
                        push()
                    },
                    onDo = { j, a -> viewModelScope.launch { onDo(j, a) } },
                    onType = { j, t -> viewModelScope.launch { onType(j, t) } },
                    serviceType = SERVICE_TYPE,
                    label = LABEL,
                    onDraw = { j, line -> viewModelScope.launch { onDraw(j, line) } },
                    maxArg = 1500,
                ).also {
                    it.viewFor = ::viewFor
                    it.start()
                }
            viewModelScope.launch {
                try {
                    titles = pool.titles()
                    if (kind == PartyKind.NAME_INTRO) warmIntros()
                } catch (ex: CancellationException) {
                    throw ex
                } catch (ex: Exception) {
                    Timber.w(ex, "Party couldn't load titles")
                    _ui.update { it.copy(error = "Couldn't load movies from Tower.") }
                }
            }
        }

        fun canStart(): Boolean =
            _ui.value.players.size >= _ui.value.kind.minPlayers &&
                titles.size >= 12 &&
                (_ui.value.kind != PartyKind.NAME_INTRO || titles.count { it.isSeries } >= 4)

        fun startGame() {
            if (!canStart()) return
            _ui.update { u -> u.copy(players = u.players.filter { !it.away }.map { it.copy(score = 0) }, round = 0, error = null) }
            job?.cancel()
            job =
                viewModelScope.launch {
                    when (_ui.value.kind) {
                        PartyKind.QUIZ -> runQuiz()
                        PartyKind.CLOSEST -> runClosest()
                        PartyKind.FAKE_PLOT -> runFakePlot()
                        PartyKind.DRAW -> runDraw()
                        PartyKind.CAPTION -> runCaption()
                        PartyKind.NAME_INTRO -> runNameIntro()
                    }
                    stopClip()
                    _ui.update { it.copy(phase = PartyPhase.OVER, sound = null) }
                    push()
                }
        }

        fun backToLobby() {
            job?.cancel()
            stopClip()
            _ui.update { u -> u.copy(phase = PartyPhase.LOBBY, players = u.players.filter { !it.away }) }
            push()
        }

        private fun push() = host?.push()

        // ---------- Quiz night ----------

        private data class Question(
            val prompt: String,
            val image: String?,
            val wide: Boolean,
            val choices: List<String>,
            val answer: Int,
            val title: PuzzleTitle,
        )

        private fun quizQuestion(): Question? {
            repeat(30) {
                val t = titles.random()
                val others = titles.filter { it.name != t.name }.shuffled()
                when ((0..3).random()) {
                    0 -> {
                        if (t.stills.isEmpty()) return@repeat
                        val choices = (others.take(3).map { it.name } + t.name).shuffled()
                        return Question("Which one is this scene from?", t.stills.random(), true, choices, choices.indexOf(t.name), t)
                    }

                    1 -> {
                        val actor = t.actors.firstOrNull() ?: return@repeat
                        val wrong =
                            others
                                .flatMap { it.actors }
                                .map { it.name }
                                .filter { n ->
                                    t.actors.none { it.name == n }
                                }.distinct()
                                .shuffled()
                                .take(3)
                        if (wrong.size < 3) return@repeat
                        val choices = (wrong + actor.name).shuffled()
                        return Question("Who is in ${t.label}?", t.poster, false, choices, choices.indexOf(actor.name), t)
                    }

                    2 -> {
                        val four = (others.filter { it.year != null && it.year != t.year }.take(3) + t).filter { it.year != null }
                        if (four.size < 4 || four.map { it.year }.distinct().size < 4) return@repeat
                        val oldest = four.minBy { it.year!! }
                        val choices = four.shuffled().map { it.name }
                        return Question("Which came out FIRST?", null, false, choices, choices.indexOf(oldest.name), oldest)
                    }

                    else -> {
                        val plot = hideName(firstSentences(t.overview, 1), t.name)
                        if (plot.length < 40) return@repeat
                        val choices = (others.take(3).map { it.name } + t.name).shuffled()
                        return Question("Which one is this?\n\"$plot\"", null, false, choices, choices.indexOf(t.name), t)
                    }
                }
            }
            return null
        }

        private suspend fun runQuiz() {
            val rounds = 10
            repeat(rounds) { r ->
                val q = quizQuestion() ?: return
                answers.clear()
                answerTimes.clear()
                answerIndex = q.answer
                startedAt = System.currentTimeMillis()
                _ui.update {
                    it.copy(
                        phase = PartyPhase.QUESTION,
                        round = r + 1,
                        rounds = rounds,
                        prompt = q.prompt,
                        image = q.image,
                        wide = q.wide,
                        choices = q.choices,
                        endsAt = startedAt + QUESTION_MS,
                        lasts = QUESTION_MS,
                        answered = emptySet(),
                        title = q.title,
                    )
                }
                push()
                waitForAnswers(QUESTION_MS)
                // Right answers: 500, plus up to 500 more for speed
                val gained =
                    answers
                        .mapNotNull { (id, a) ->
                            if (a == "c${q.answer}") {
                                val took = (answerTimes[id] ?: startedAt) - startedAt
                                id to (500 + (500 * (1f - took.toFloat() / QUESTION_MS)).toInt().coerceIn(0, 500))
                            } else {
                                null
                            }
                        }.toMap()
                award(gained)
                showReveal("It's ${q.choices[q.answer]}", gained, right = q.answer, picks = choicePicks())
            }
        }

        // ---------- Closest wins ----------

        private data class NumberQuestion(
            val prompt: String,
            val value: Double,
            /** The number as it is written under the line */
            val shown: String,
            /** The answer as a sentence */
            val said: String,
        )

        private suspend fun runClosest() {
            val rounds = 8
            repeat(rounds) { r ->
                val t = titles.shuffled().firstOrNull { it.year != null } ?: return
                val options =
                    listOfNotNull(
                        t.year?.let {
                            NumberQuestion("What year did ${t.name} come out?", it.toDouble(), "$it", "${t.name} came out in $it")
                        },
                        t.runtimeMin?.takeIf { !t.isSeries }?.let {
                            NumberQuestion(
                                "How long is ${t.name}, in minutes?",
                                it.toDouble(),
                                "$it minutes",
                                "${t.name} is $it minutes long",
                            )
                        },
                        t.rating.takeIf { it > 0 }?.let {
                            val score = "${it / 10}.${it % 10}"
                            NumberQuestion(
                                "What's the IMDb score of ${t.name}? (like 7.4)",
                                it / 10.0,
                                score,
                                "${t.name} has $score on IMDb",
                            )
                        },
                        t.episodes?.let {
                            NumberQuestion(
                                "How many episodes of ${t.name} are on Tower?",
                                it.toDouble(),
                                "$it episodes",
                                "${t.name} has $it episodes on Tower",
                            )
                        },
                    )
                val (prompt, value, shown, said) = options.random()
                answers.clear()
                answerTimes.clear()
                answerNumber = value
                startedAt = System.currentTimeMillis()
                _ui.update {
                    it.copy(
                        phase = PartyPhase.QUESTION,
                        round = r + 1,
                        rounds = rounds,
                        prompt = prompt,
                        image = t.poster,
                        wide = false,
                        choices = emptyList(),
                        endsAt = startedAt + CLOSEST_MS,
                        lasts = CLOSEST_MS,
                        answered = emptySet(),
                        title = t,
                    )
                }
                push()
                waitForAnswers(CLOSEST_MS)
                val guesses =
                    answers
                        .mapNotNull { (id, a) -> typedNumber(a)?.let { id to it } }
                        .sortedBy { abs(it.second - value) }
                val gained = mutableMapOf<String, Int>()
                guesses.firstOrNull()?.let { (_, best) ->
                    val bestDiff = abs(best - value)
                    guesses.filter { abs(it.second - value) == bestDiff }.forEach { (id, g) ->
                        gained[id] =
                            1000 + if (g == value) 500 else 0
                    }
                    guesses.firstOrNull { abs(it.second - value) > bestDiff }?.let { (_, g2) ->
                        guesses.filter { abs(it.second - value) == abs(g2 - value) }.forEach { (id, _) -> gained[id] = 500 }
                    }
                }
                award(gained)
                _ui.update { it.copy(guesses = guesses.toMap(), truth = value, truthWords = shown) }
                showReveal(said, gained)
            }
        }

        // ---------- Fake plot ----------

        private suspend fun runFakePlot() {
            val rounds = 3
            val candidates = titles.filter { firstSentences(it.overview, 2).length >= 60 }.shuffled()
            repeat(rounds) { r ->
                val t = candidates.getOrNull(r) ?: return
                answers.clear()
                answerTimes.clear()
                _ui.update {
                    it.copy(
                        phase = PartyPhase.WRITE,
                        round = r + 1,
                        rounds = rounds,
                        prompt = "Write a made-up plot for ${t.label}",
                        image = t.poster,
                        wide = false,
                        choices = emptyList(),
                        endsAt = System.currentTimeMillis() + WRITE_MS,
                        lasts = WRITE_MS,
                        answered = emptySet(),
                        plots = emptyList(),
                        title = t,
                    )
                }
                push()
                waitForAnswers(WRITE_MS)
                val real = hideName(firstSentences(t.overview, 2), t.name)
                val plots = (answers.map { (id, text) -> PartyPlot(text.trim().take(300), id) } + PartyPlot(real, null)).shuffled()
                votes.clear()
                answers.clear()
                _ui.update {
                    it.copy(
                        phase = PartyPhase.VOTE,
                        prompt = "Which is the REAL plot of ${t.label}?",
                        plots = plots,
                        endsAt = System.currentTimeMillis() + VOTE_MS,
                        lasts = VOTE_MS,
                        answered = emptySet(),
                    )
                }
                push()
                waitForAnswers(VOTE_MS)
                val realIndex = plots.indexOfFirst { it.by == null }
                val gained = mutableMapOf<String, Int>()
                votes.forEach { (voter, i) ->
                    if (i == realIndex) {
                        gained[voter] = (gained[voter] ?: 0) + 1000
                    } else {
                        plots[i].by?.let { writer -> gained[writer] = (gained[writer] ?: 0) + 500 }
                    }
                }
                award(gained)
                val fooled =
                    plots.withIndex().filter { it.value.by != null }.mapNotNull { (i, p) ->
                        val n = votes.values.count { it == i }
                        if (n > 0) "${name(p.by!!)} fooled $n" else null
                    }
                showReveal(
                    "Number ${realIndex + 1} is the real plot" + if (fooled.isNotEmpty()) "\n" + fooled.joinToString(" · ") else "",
                    gained,
                    right = realIndex,
                    picks = votes.toMap(),
                )
            }
        }

        // ---------- Caption this ----------

        /** A real frame from the movie (Tower takes it from the file), else one of its own pictures */
        private suspend fun captionScene(t: PuzzleTitle): String? {
            val real =
                kotlinx.coroutines.withTimeoutOrNull(4_000) {
                    try {
                        helper.getJson("/api/scenes/ok").optBoolean("ok")
                    } catch (ex: CancellationException) {
                        throw ex
                    } catch (_: Exception) {
                        false
                    }
                } == true
            if (!real) return t.stills.randomOrNull()
            val id = t.id.toString().replace("-", "")
            return "${helper.address}/api/scenes/$id/${(0 until 6).random()}.jpg?api_key=${android.net.Uri.encode(helper.token)}"
        }

        private suspend fun runCaption() {
            val rounds = 4
            val candidates = titles.filter { !it.isSeries || it.stills.isNotEmpty() }.shuffled()
            repeat(rounds) { r ->
                val t = candidates.getOrNull(r) ?: return
                val scene = captionScene(t) ?: return@repeat
                answers.clear()
                answerTimes.clear()
                _ui.update {
                    it.copy(
                        phase = PartyPhase.WRITE,
                        round = r + 1,
                        rounds = rounds,
                        prompt = "Write a funny caption for this scene from ${t.label}",
                        image = scene,
                        wide = true,
                        choices = emptyList(),
                        endsAt = System.currentTimeMillis() + CAPTION_MS,
                        lasts = CAPTION_MS,
                        answered = emptySet(),
                        plots = emptyList(),
                        title = t,
                    )
                }
                push()
                waitForAnswers(CAPTION_MS)
                val captions = answers.map { (id, text) -> PartyPlot(text.trim().take(160), id) }.shuffled()
                if (captions.size < 2) {
                    showReveal(
                        if (captions.isEmpty()) "No captions this time" else "Only one caption: “${captions[0].text}”",
                        emptyMap(),
                    )
                    return@repeat
                }
                votes.clear()
                answers.clear()
                _ui.update {
                    it.copy(
                        phase = PartyPhase.VOTE,
                        prompt = "Which caption is the funniest?",
                        plots = captions,
                        endsAt = System.currentTimeMillis() + VOTE_MS,
                        lasts = VOTE_MS,
                        answered = emptySet(),
                    )
                }
                push()
                waitForAnswers(VOTE_MS)
                val gained = mutableMapOf<String, Int>()
                votes.values.forEach { i -> captions[i].by?.let { gained[it] = (gained[it] ?: 0) + 500 } }
                award(gained)
                val top =
                    votes.values
                        .groupingBy { it }
                        .eachCount()
                        .maxByOrNull { it.value }
                showReveal(
                    top?.let { (i, n) ->
                        "${name(captions[i].by ?: "")} is the funniest, with $n ${if (n == 1) "vote" else "votes"}"
                    } ?: "Nobody voted",
                    gained,
                    right = top?.key ?: -1,
                    picks = votes.toMap(),
                )
            }
        }

        // ---------- Draw the movie ----------

        private suspend fun runDraw() {
            drawOrder =
                _ui.value.players
                    .map { it.id }
                    .shuffled()
                    .take(6)
            val easy = titles.filter { it.rating >= 70 && !it.isSeries }.ifEmpty { titles }.shuffled()
            drawOrder.forEachIndexed { r, drawer ->
                if (_ui.value.players.none { it.id == drawer && !it.away }) return@forEachIndexed
                val t = easy.getOrNull(r) ?: return
                val choices =
                    (
                        titles
                            .filter { it.name != t.name }
                            .shuffled()
                            .take(5)
                            .map { it.name } + t.name
                    ).shuffled()
                answers.clear()
                answerTimes.clear()
                answerIndex = choices.indexOf(t.name)
                startedAt = System.currentTimeMillis()
                _ui.update {
                    it.copy(
                        phase = PartyPhase.DRAWING,
                        round = r + 1,
                        rounds = drawOrder.size,
                        prompt = "${name(drawer)} is drawing…",
                        image = null,
                        choices = choices,
                        endsAt = startedAt + DRAW_MS,
                        lasts = DRAW_MS,
                        answered = emptySet(),
                        drawer = drawer,
                        lines = emptyList(),
                        title = t,
                    )
                }
                push()
                waitForAnswers(DRAW_MS)
                val right =
                    answers
                        .filter { it.value == "c$answerIndex" }
                        .keys
                        .sortedBy { answerTimes[it] ?: Long.MAX_VALUE }
                val gained = mutableMapOf<String, Int>()
                right.forEachIndexed { i, id -> gained[id] = (1000 - i * 150).coerceAtLeast(300) }
                if (right.isNotEmpty()) gained[drawer] = right.size * 300
                award(gained)
                showReveal("It was ${t.label}", gained, right = answerIndex, picks = choicePicks())
            }
        }

        // ---------- Name that intro (Batch list 5, P1) ----------

        private fun introDir() = java.io.File(context.cacheDir, "party-intros").also { it.mkdirs() }

        /**
         * Fetches opening songs from Tower in the background while everyone joins. Tower cuts each one from where
         * Skip intro says the intro is, the first time a show is asked for (a few seconds), then keeps it.
         */
        private fun warmIntros() {
            if (introWarm?.isActive == true) return
            introWarm =
                viewModelScope.launch {
                    val shows = titles.filter { it.isSeries && it.id !in introsTried }.shuffled()
                    // Bug batch 2 (P4): three shows at a time. One at a time, a run of shows with no opening song
                    // saved could use up the whole wait before the first song arrived, and the game gave up.
                    for (few in shows.chunked(INTRO_AT_ONCE)) {
                        if (introsReady.size >= INTRO_ROUNDS + 2) break
                        few
                            .map { t ->
                                introsTried += t.id
                                async {
                                    val file = java.io.File(introDir(), "${t.id}.m4a")
                                    val ok =
                                        try {
                                            (file.isFile && file.length() > 8000) ||
                                                helper.download("/api/scenes/${t.id.toString().replace("-", "")}/intro.m4a", file)
                                        } catch (ex: CancellationException) {
                                            throw ex
                                        } catch (ex: Exception) {
                                            Timber.w(ex, "No opening song for %s", t.name)
                                            false
                                        }
                                    if (ok) t to file else null
                                }
                            }.awaitAll()
                            .filterNotNull()
                            .forEach { introsReady.addLast(it) }
                    }
                }
        }

        private suspend fun nextIntro(): Pair<PuzzleTitle, java.io.File>? {
            warmIntros()
            // Waits while Tower is still working through shows (the loop below stops as soon as it runs out)
            val end = System.currentTimeMillis() + INTRO_WAIT_MS
            while (introsReady.isEmpty() && System.currentTimeMillis() < end) {
                if (introWarm?.isActive != true) warmIntros()
                if (introWarm?.isActive != true && introsReady.isEmpty()) return null
                delay(300)
            }
            return introsReady.removeFirstOrNull()
        }

        private fun playClip(file: java.io.File) {
            stopClip()
            try {
                clipPlayer =
                    android.media.MediaPlayer().apply {
                        setAudioAttributes(
                            android.media.AudioAttributes
                                .Builder()
                                .setUsage(android.media.AudioAttributes.USAGE_GAME)
                                .setContentType(android.media.AudioAttributes.CONTENT_TYPE_MUSIC)
                                .build(),
                        )
                        setDataSource(file.path)
                        setOnCompletionListener { _ui.update { u -> u.copy(sound = null) } }
                        prepare()
                        start()
                    }
            } catch (ex: Exception) {
                Timber.w(ex, "Couldn't play the opening song")
                stopClip()
            }
        }

        private fun stopClip() {
            clipPlayer?.let {
                try {
                    it.stop()
                } catch (_: Exception) {
                }
                it.release()
            }
            clipPlayer = null
        }

        private suspend fun runNameIntro() {
            val rounds = INTRO_ROUNDS
            val shows = titles.filter { it.isSeries }
            repeat(rounds) { r ->
                val (t, file) =
                    nextIntro() ?: run {
                        if (r == 0) {
                            _ui.update {
                                it.copy(
                                    error =
                                        "Tower couldn't find any opening songs yet. " +
                                            "They come from Skip intro's times, so try again later.",
                                )
                            }
                        }
                        return
                    }
                val others =
                    shows
                        .filter { it.name != t.name }
                        .shuffled()
                        .take(3)
                        .map { it.name }
                val choices = (others + t.name).shuffled()
                answers.clear()
                answerTimes.clear()
                answerIndex = choices.indexOf(t.name)
                startedAt = System.currentTimeMillis()
                _ui.update {
                    it.copy(
                        phase = PartyPhase.QUESTION,
                        round = r + 1,
                        rounds = rounds,
                        prompt = "Which show's opening song is this?",
                        image = null,
                        wide = false,
                        choices = choices,
                        endsAt = startedAt + QUESTION_MS,
                        lasts = QUESTION_MS,
                        answered = emptySet(),
                        title = t,
                        sound = file.path,
                    )
                }
                push()
                playClip(file)
                waitForAnswers(QUESTION_MS)
                stopClip()
                _ui.update { it.copy(sound = null) }
                val gained =
                    answers
                        .mapNotNull { (id, a) ->
                            if (a == "c$answerIndex") {
                                val took = (answerTimes[id] ?: startedAt) - startedAt
                                id to (500 + (500 * (1f - took.toFloat() / QUESTION_MS)).toInt().coerceIn(0, 500))
                            } else {
                                null
                            }
                        }.toMap()
                award(gained)
                showReveal("It's ${t.name}", gained, right = answerIndex, picks = choicePicks())
            }
        }

        // ---------- Shared ----------

        /** Waits until everyone who can answer has, or the time runs out */
        private suspend fun waitForAnswers(ms: Long) {
            val end = System.currentTimeMillis() + ms
            while (System.currentTimeMillis() < end) {
                delay(250)
                val u = _ui.value
                // The artist's phone left: nobody can guess a drawing that isn't coming
                if (u.phase == PartyPhase.DRAWING && u.players.any { it.id == u.drawer && it.away }) break
                val need =
                    u.players
                        .filter { !it.away }
                        .map { it.id }
                        .filter { u.phase != PartyPhase.DRAWING || it != u.drawer }
                if (need.isNotEmpty() && need.all { it in u.answered }) break
            }
        }

        private suspend fun showReveal(
            text: String,
            gained: Map<String, Int>,
            right: Int = -1,
            picks: Map<String, Int> = emptyMap(),
        ) {
            _ui.update { it.copy(phase = PartyPhase.REVEAL, reveal = text, gained = gained, right = right, picks = picks) }
            push()
            delay(REVEAL_MS)
        }

        /** Who picked which choice ("c2" is the third one) */
        private fun choicePicks(): Map<String, Int> =
            answers.mapNotNull { (id, a) -> a.removePrefix("c").toIntOrNull()?.let { id to it } }.toMap()

        private fun award(gained: Map<String, Int>) {
            _ui.update { u -> u.copy(players = u.players.map { p -> p.copy(score = p.score + (gained[p.id] ?: 0)) }) }
        }

        private fun name(id: String): String =
            _ui.value.players
                .firstOrNull { it.id == id }
                ?.name ?: "Someone"

        private fun markAnswered(id: String) {
            answerTimes.putIfAbsent(id, System.currentTimeMillis())
            _ui.update { it.copy(answered = it.answered + id) }
            push()
        }

        private fun onDo(
            j: Joined,
            action: String,
        ) {
            val u = _ui.value
            when (u.phase) {
                PartyPhase.QUESTION, PartyPhase.DRAWING -> {
                    if (u.phase == PartyPhase.DRAWING && j.id == u.drawer) return
                    if (j.id in u.answered || !action.startsWith("c")) return
                    answers[j.id] = action
                    markAnswered(j.id)
                }

                PartyPhase.VOTE -> {
                    if (j.id in u.answered) return
                    val i = action.removePrefix("p").toIntOrNull() ?: return
                    if (u.plots.getOrNull(i)?.by == j.id) return
                    votes[j.id] = i
                    markAnswered(j.id)
                }

                else -> {}
            }
        }

        private fun onType(
            j: Joined,
            text: String,
        ) {
            val u = _ui.value
            if (text.isBlank() || j.id in u.answered) return
            when (u.phase) {
                PartyPhase.QUESTION -> {
                    if (u.kind == PartyKind.CLOSEST) {
                        answers[j.id] = text.trim()
                        markAnswered(j.id)
                    }
                }

                PartyPhase.WRITE -> {
                    answers[j.id] = text.trim()
                    markAnswered(j.id)
                }

                else -> {}
            }
        }

        private fun onDraw(
            j: Joined,
            line: String,
        ) {
            val u = _ui.value
            if (u.phase != PartyPhase.DRAWING || j.id != u.drawer) return
            _ui.update { it.copy(lines = drawnLines(it.lines, line)) }
        }

        /** What each phone shows: the words and buttons for now, and who is playing */
        private fun viewFor(j: Joined): PhoneView {
            val u = _ui.value
            val me = u.players.firstOrNull { it.id == j.id } ?: return wordsFor(j)
            val asked = u.players.filter { !it.away && !(u.phase == PartyPhase.DRAWING && it.id == u.drawer) }
            val scored = u.phase == PartyPhase.REVEAL || u.phase == PartyPhase.OVER
            return wordsFor(j).copy(
                name = me.name,
                seat = me.seat,
                picture = me.picture,
                score = me.score,
                game = u.kind.title,
                asked = asked.size,
                answered = asked.count { it.id in u.answered },
                gained = if (u.phase == PartyPhase.REVEAL) u.gained[me.id] ?: 0 else -1,
                place = if (scored) placeOf(me, u.players) else 0,
                behind = if (scored) behindWords(me, u.players) else "",
                people =
                    if (u.phase == PartyPhase.LOBBY || u.phase == PartyPhase.OVER) {
                        u.players.sortedByDescending { it.score }.map { PhonePerson(it.name, it.seat, it.picture, it.score) }
                    } else {
                        emptyList()
                    },
            )
        }

        private fun wordsFor(j: Joined): PhoneView {
            val u = _ui.value
            val me = u.players.firstOrNull { it.id == j.id }
            val status = "${u.kind.title} · ${me?.name ?: j.name} · ${me?.score ?: 0} points"
            val done = j.id in u.answered
            return when (u.phase) {
                PartyPhase.LOBBY -> {
                    PhoneView(
                        title = "You're in!",
                        text =
                            "Waiting for the TV to start ${u.kind.title}. ${u.players.size} joined: " +
                                u.players.joinToString(", ") { it.name },
                        status = status,
                    )
                }

                PartyPhase.QUESTION -> {
                    if (u.kind == PartyKind.CLOSEST) {
                        PhoneView(
                            title = "Round ${u.round} of ${u.rounds}",
                            text = if (done) "Locked in: ${answers[j.id]}" else u.prompt,
                            input = if (done) "" else "number",
                            status = status,
                            round = u.round,
                        )
                    } else {
                        PhoneView(
                            title = "Question ${u.round} of ${u.rounds}",
                            text = if (done) "Locked in!" else u.prompt,
                            actions = if (done) emptyList() else u.choices.mapIndexed { i, c -> PhoneAction("c$i", c) },
                            status = status,
                            round = u.round,
                        )
                    }
                }

                PartyPhase.WRITE -> {
                    PhoneView(
                        title = "Round ${u.round} of ${u.rounds}",
                        text =
                            if (done) {
                                "Sent! Waiting for the others…"
                            } else {
                                u.prompt +
                                    if (u.kind == PartyKind.CAPTION) ". The scene is on the TV. Make it funny!" else ". Make it sound real!"
                            },
                        input = if (done) "" else "text",
                        hint = if (u.kind == PartyKind.CAPTION) "Your funny caption" else "Your made-up plot",
                        status = status,
                        round = u.round,
                    )
                }

                PartyPhase.VOTE -> {
                    PhoneView(
                        title = "Vote",
                        text = if (done) "Vote in! Waiting for the others…" else u.prompt + " (yours isn't shown)",
                        actions =
                            if (done) {
                                emptyList()
                            } else {
                                u.plots.withIndex().filter { it.value.by != j.id }.map { (i, p) ->
                                    PhoneAction("p$i", "${i + 1}. ${p.text}")
                                }
                            },
                        status = status,
                        round = u.round * 100 + 1,
                    )
                }

                PartyPhase.DRAWING -> {
                    if (j.id == u.drawer) {
                        PhoneView(
                            title = "You're drawing!",
                            text = "Draw this so the others can guess it. No letters or numbers!",
                            secret = u.title?.name.orEmpty(),
                            input = "draw",
                            status = status,
                            round = u.round,
                        )
                    } else {
                        PhoneView(
                            title = "Round ${u.round} of ${u.rounds}",
                            text = if (done) "Locked in!" else "What is ${name(u.drawer ?: "")} drawing? Watch the TV.",
                            actions = if (done) emptyList() else u.choices.mapIndexed { i, c -> PhoneAction("c$i", c) },
                            status = status,
                            round = u.round,
                        )
                    }
                }

                PartyPhase.REVEAL -> {
                    PhoneView(title = "Answer", text = u.reveal, status = status, round = u.round)
                }

                PartyPhase.OVER -> {
                    val top = u.players.maxOfOrNull { it.score } ?: 0
                    val won = top > 0 && me?.score == top
                    PhoneView(
                        title =
                            when {
                                won && u.players.count { it.score == top } > 1 -> "You tied for the win!"
                                won -> "You win!"
                                else -> "Game over"
                            },
                        text = u.players.sortedByDescending { it.score }.joinToString("\n") { "${it.name}: ${it.score}" },
                        status = status,
                    )
                }
            }
        }

        override fun onCleared() {
            job?.cancel()
            introWarm?.cancel()
            stopClip()
            host?.stop()
            host = null
            super.onCleared()
        }

        companion object {
            const val SERVICE_TYPE = "_benflixparty._udp"
            const val LABEL = "Glowfin party"
            private const val QUESTION_MS = 20_000L
            private const val CLOSEST_MS = 25_000L
            private const val WRITE_MS = 90_000L
            private const val VOTE_MS = 40_000L
            private const val DRAW_MS = 70_000L
            private const val CAPTION_MS = 75_000L
            private const val REVEAL_MS = 5_000L
            private const val INTRO_ROUNDS = 10
            private const val INTRO_AT_ONCE = 3
            private const val INTRO_WAIT_MS = 90_000L

            /** The lowest colour nobody has yet */
            fun freeSeat(taken: List<Int>): Int = generateSequence(0) { it + 1 }.first { it !in taken }

            /** A character picked from the name, so it stays the same each time, but never one somebody else has */
            fun freePicture(
                name: String,
                taken: List<Int>,
            ): Int {
                val all = ProfilePicture.entries.filter { it.group == PictureGroup.CHARACTERS }.map { it.number }
                val start = (name.lowercase().hashCode() and Int.MAX_VALUE) % all.size
                return all.indices.map { all[(start + it) % all.size] }.firstOrNull { it !in taken } ?: all[start]
            }

            /** The drawing after a phone sent something: one more line, "clear", or "undo 3" (the last three lines) */
            fun drawnLines(
                lines: List<String>,
                sent: String,
            ): List<String> =
                when {
                    sent == "clear" -> {
                        emptyList()
                    }

                    sent.startsWith("undo ") -> {
                        lines.dropLast(
                            sent
                                .removePrefix("undo ")
                                .trim()
                                .toIntOrNull()
                                ?.coerceAtLeast(0) ?: 0,
                        )
                    }

                    else -> {
                        lines + sent
                    }
                }

            /** 1 for the most points; people with the same points share a place */
            fun placeOf(
                me: PartyPlayer,
                players: List<PartyPlayer>,
            ): Int = 1 + players.count { it.score > me.score }

            /** "170 points behind Theo", or nothing for whoever is ahead */
            fun behindWords(
                me: PartyPlayer,
                players: List<PartyPlayer>,
            ): String {
                val next = players.filter { it.score > me.score }.minByOrNull { it.score } ?: return ""
                return "%,d points behind %s".format(next.score - me.score, next.name)
            }

            /** Two phones signed in as Ben are "Ben" and "Ben 2", so the scores say who is who */
            fun freeName(
                name: String,
                taken: List<String>,
            ): String =
                if (name !in taken) {
                    name
                } else {
                    generateSequence(2) { it + 1 }.map { "$name $it" }.first { it !in taken }
                }

            /** A number typed on a phone: "1994", "1,994" and "7,4" (a comma for the point) all work */
            fun typedNumber(text: String): Double? =
                text
                    .trim()
                    .let { if (Regex("\\d{1,3}(,\\d{3})+").matches(it)) it.replace(",", "") else it.replace(',', '.') }
                    .toDoubleOrNull()

            /** The first few sentences of a plot */
            fun firstSentences(
                text: String,
                n: Int,
            ): String =
                text
                    .split(Regex("(?<=[.!?])\\s+"))
                    .take(n)
                    .joinToString(" ")
                    .trim()

            /** Hides the title's own name inside a plot */
            fun hideName(
                text: String,
                name: String,
            ): String = text.replace(Regex(Regex.escape(name), RegexOption.IGNORE_CASE), "…")
        }
    }
