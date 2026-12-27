package com.github.damontecres.wholphin.ui.games

import androidx.compose.ui.graphics.Color
import com.github.damontecres.wholphin.R
import com.github.damontecres.wholphin.ui.games.party.PartyKind
import com.github.damontecres.wholphin.ui.games.puzzles.BlitzViewModel
import com.github.damontecres.wholphin.ui.games.puzzles.TimelineViewModel

enum class MovieGameGroup { PUZZLE, PARTY }

/**
 * Benflix movie games made from what's on Tower: the puzzles (alone, or taking turns on one remote) and the party games
 * (phones join). Each has its own page with a preview, how to play, scores and settings.
 */
enum class MovieGame(
    val title: String,
    /** Two short lines for the tile */
    val short: String,
    /** One sentence for the game's page */
    val about: String,
    val steps: List<String>,
    val players: String,
    val minutes: String,
    val boardKey: String?,
    val ranked: String,
    val colors: List<Color>,
    val icon: Int,
    /** Kids can play it (with Kids titles only) */
    val forKids: Boolean,
    val group: MovieGameGroup,
    val party: PartyKind? = null,
) {
    TIMELINE(
        "Timeline",
        "Put each poster in the right spot by release year.",
        "Posters arrive one at a time. Slot each one into the right place on a growing line of years.",
        listOf(
            "Look at the new poster.",
            "Move along the line and press + where it goes.",
            "A miss shows where it goes. Three lives alone, two each when you take turns.",
        ),
        "1 to 8 players",
        "About 3 min",
        TimelineViewModel.BOARD_KEY,
        "most placed right",
        listOf(Color(0xFF0F766E), Color(0xFF042F2E)),
        R.string.fa_arrow_left_arrow_right,
        true,
        MovieGameGroup.PUZZLE,
    ),
    BLITZ(
        "60-second blitz",
        "True or false, as many as you can in 60 seconds.",
        "True or false lines about what's on Tower. Answer as many as you can in 60 seconds.",
        listOf("Read the line.", "True or false?", "A wrong answer costs nothing."),
        "1 to 8 players",
        "1 min",
        BlitzViewModel.BOARD_KEY,
        "most right in a blitz",
        listOf(Color(0xFFEAB308), Color(0xFF713F12)),
        R.string.fa_bolt,
        false,
        MovieGameGroup.PUZZLE,
    ),
    GUESS(
        "Guess the movie",
        "A different clue every round. Guess it fast!",
        "Ten rounds, each a different kind: a blurry picture that sharpens, clues that get easier, " +
            "a poster under flipping tiles, and a real scene from the movie. Guess fast for more points.",
        listOf(
            "Watch the clue: a picture, a poster, a scene or words.",
            "Pick the movie from 4, or take two away.",
            "Three in a row counts double.",
        ),
        "1 to 8 players",
        "About 3 min",
        "GUESS_THE_MOVIE",
        "most points",
        listOf(Color(0xFF0E7490), Color(0xFF1E3A8A)),
        R.string.fa_eye,
        true,
        MovieGameGroup.PUZZLE,
    ),
    HIGHER_LOWER(
        "Higher or Lower",
        "Is the next one rated higher or lower on IMDb?",
        "Two posters. Is the second one rated higher or lower on IMDb? It starts easy, then gets closer.",
        listOf("Look at the first rating.", "Higher or lower?", "Three lives alone, two each when you take turns."),
        "1 to 8 players",
        "About 2 min",
        HigherLowerViewModel.BOARD_KEY,
        "most right",
        listOf(Color(0xFF15803D), Color(0xFF7F1D1D)),
        R.string.fa_arrow_up_long,
        false,
        MovieGameGroup.PUZZLE,
    ),
    QUIZ(
        "Quiz night",
        "10 quick rounds. Everyone answers on their Android phone.",
        PartyKind.QUIZ.about,
        PartyKind.QUIZ.steps,
        "1 to 8 players",
        "About 8 min",
        null,
        "",
        listOf(Color(0xFFE50914), Color(0xFF450A0A)),
        R.string.fa_microphone,
        false,
        MovieGameGroup.PARTY,
        PartyKind.QUIZ,
    ),
    DRAW(
        "Draw the movie",
        "Draw a secret movie on your Android phone. Others guess.",
        PartyKind.DRAW.about,
        PartyKind.DRAW.steps,
        "3 to 8 players",
        "About 10 min",
        null,
        "",
        listOf(Color(0xFF0284C7), Color(0xFF082F49)),
        R.string.fa_face_smile,
        false,
        MovieGameGroup.PARTY,
        PartyKind.DRAW,
    ),
    CLOSEST(
        "Closest wins",
        "Guess the year, length or score. Closest wins.",
        PartyKind.CLOSEST.about,
        PartyKind.CLOSEST.steps,
        "1 to 8 players",
        "About 6 min",
        null,
        "",
        listOf(Color(0xFF65A30D), Color(0xFF1A2E05)),
        R.string.fa_scale_balanced,
        true,
        MovieGameGroup.PARTY,
        PartyKind.CLOSEST,
    ),
    NAME_INTRO(
        "Name that intro",
        "Hear a show's opening song. Name the show first.",
        PartyKind.NAME_INTRO.about,
        PartyKind.NAME_INTRO.steps,
        "1 to 8 players",
        "About 6 min",
        null,
        "",
        listOf(Color(0xFF0D9488), Color(0xFF042F2E)),
        R.string.fa_music,
        true,
        MovieGameGroup.PARTY,
        PartyKind.NAME_INTRO,
    ),
    ;

    /** Shown on a Kids profile? The others show posters from the whole library. */
    fun visibleNow(kids: Boolean): Boolean = !kids || forKids
}
