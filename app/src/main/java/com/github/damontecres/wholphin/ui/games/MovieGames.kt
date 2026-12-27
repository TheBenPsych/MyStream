package com.github.damontecres.wholphin.ui.games

import androidx.compose.ui.graphics.Color
import com.github.damontecres.wholphin.R
import com.github.damontecres.wholphin.ui.games.party.PartyKind
import com.github.damontecres.wholphin.ui.games.puzzles.BlitzViewModel
import com.github.damontecres.wholphin.ui.games.puzzles.TimelineViewModel
import com.github.damontecres.wholphin.ui.games.quiz.QuizGame

enum class MovieGameGroup { PUZZLE, PARTY }

/**
 * Benflix movie games made from what's on Tower: the puzzles and quizzes (alone, or taking turns on one remote) and
 * Draw the movie (phones join, see [party]). Each has its own page with a preview, how to play, scores and settings.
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
        "Quick questions about your movies and shows. Take turns.",
        "Quick questions about the movies and shows on Tower. Everyone takes turns on this screen, and fast answers score more.",
        listOf("The screen says whose turn it is.", "Pick the right answer out of four.", "Faster answers get more points."),
        "1 to 8 players",
        "About 5 min",
        QuizGame.QUIZ.boardKey,
        "most points",
        listOf(Color(0xFFE50914), Color(0xFF450A0A)),
        R.string.fa_microphone,
        false,
        MovieGameGroup.PARTY,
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
        "How long is that movie? What year did it come out? Everyone sets their own number, and the closest one wins the round.",
        listOf(
            "The screen says whose turn it is.",
            "Left and right change your number. OK sends it in.",
            "The closest guess gets 100 points, and 50 more if it's exactly right.",
        ),
        "1 to 8 players",
        "About 6 min",
        null,
        "",
        listOf(Color(0xFF65A30D), Color(0xFF1A2E05)),
        R.string.fa_scale_balanced,
        true,
        MovieGameGroup.PARTY,
    ),
    NAME_INTRO(
        "Name that intro",
        "Hear a show's opening song. Which show is it?",
        "You hear a few seconds of a show's opening song. Pick the show it's from. Everyone takes turns on this screen.",
        listOf("Listen to the opening song.", "Pick the show out of four.", "Faster answers get more points."),
        "1 to 8 players",
        "About 5 min",
        QuizGame.INTRO.boardKey,
        "most points",
        listOf(Color(0xFF0D9488), Color(0xFF042F2E)),
        R.string.fa_music,
        true,
        MovieGameGroup.PARTY,
    ),
    ;

    /** Shown on a Kids profile? The others show posters from the whole library. */
    fun visibleNow(kids: Boolean): Boolean = !kids || forKids
}
