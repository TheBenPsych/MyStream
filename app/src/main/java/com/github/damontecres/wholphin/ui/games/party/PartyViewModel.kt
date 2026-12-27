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
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.update
import timber.log.Timber
import javax.inject.Inject

/** The party games (Ben's picks from Idea Box 21, plus Name that intro from Batch list 5) */
enum class PartyKind(
    val title: String,
    val about: String,
    val minPlayers: Int,
    val steps: List<String>,
) {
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
}

enum class PartyPhase { LOBBY, DRAWING, REVEAL, OVER }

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

data class PartyUi(
    val kind: PartyKind = PartyKind.DRAW,
    val phase: PartyPhase = PartyPhase.LOBBY,
    val players: List<PartyPlayer> = emptyList(),
    val round: Int = 0,
    val rounds: Int = 0,
    val prompt: String = "",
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
    /** The answer: what everyone picked (player id to the number of the choice) */
    val picks: Map<String, Int> = emptyMap(),
    /** The answer: the choice that was right; -1 = none */
    val right: Int = -1,
    /** Draw the movie: who is drawing, and the lines so far (each "x,y x,y …" out of 1000) */
    val drawer: String? = null,
    val lines: List<String> = emptyList(),
    val title: PuzzleTitle? = null,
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
        private var startedAt = 0L

        private var drawOrder: List<String> = emptyList()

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
                    onType = { _, _ -> },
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
                titles.size >= 12

        fun startGame() {
            if (!canStart()) return
            _ui.update { u -> u.copy(players = u.players.filter { !it.away }.map { it.copy(score = 0) }, round = 0, error = null) }
            job?.cancel()
            job =
                viewModelScope.launch {
                    when (_ui.value.kind) {
                        PartyKind.DRAW -> runDraw()
                    }
                    _ui.update { it.copy(phase = PartyPhase.OVER) }
                    push()
                }
        }

        fun backToLobby() {
            job?.cancel()
            _ui.update { u -> u.copy(phase = PartyPhase.LOBBY, players = u.players.filter { !it.away }) }
            push()
        }

        private fun push() = host?.push()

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
                PartyPhase.DRAWING -> {
                    if (j.id == u.drawer) return
                    if (j.id in u.answered || !action.startsWith("c")) return
                    answers[j.id] = action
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
            host?.stop()
            host = null
            super.onCleared()
        }

        companion object {
            const val SERVICE_TYPE = "_benflixparty._udp"
            const val LABEL = "Glowfin party"
            private const val DRAW_MS = 70_000L
            private const val REVEAL_MS = 5_000L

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

        }
    }
