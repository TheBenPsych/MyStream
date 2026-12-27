package com.github.damontecres.wholphin.ui.games

import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.ViewModel
import com.github.damontecres.wholphin.data.ServerRepository
import com.github.damontecres.wholphin.services.NavigationManager
import com.github.damontecres.wholphin.ui.games.party.PartyJoinScreen
import com.github.damontecres.wholphin.ui.games.puzzles.BlitzScreen
import com.github.damontecres.wholphin.ui.games.puzzles.TimelineScreen
import com.github.damontecres.wholphin.ui.games.quiz.ClosestWinsScreen
import com.github.damontecres.wholphin.ui.games.quiz.QuizGame
import com.github.damontecres.wholphin.ui.games.quiz.QuizNightScreen
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject

/** Opens one of the puzzle games by its MovieGame name */
@Composable
fun MovieGamePlayPage(
    name: String,
    modifier: Modifier = Modifier,
) {
    when (MovieGame.entries.firstOrNull { it.name == name }) {
        MovieGame.TIMELINE -> {
            TimelineScreen(modifier)
        }

        MovieGame.BLITZ -> {
            BlitzScreen(modifier)
        }

        MovieGame.QUIZ -> {
            QuizNightScreen(QuizGame.QUIZ, modifier)
        }

        MovieGame.NAME_INTRO -> {
            QuizNightScreen(QuizGame.INTRO, modifier)
        }

        MovieGame.CLOSEST -> {
            ClosestWinsScreen(modifier)
        }

        else -> {}
    }
}

@HiltViewModel
class PartyJoinViewModel
    @Inject
    constructor(
        private val serverRepository: ServerRepository,
        val navigationManager: NavigationManager,
    ) : ViewModel() {
        val phoneName: String get() =
            serverRepository.currentUser?.name?.take(20) ?: android.os.Build.MODEL
                .take(20)
    }

/** A phone joining a party game on a TV */
@Composable
fun PartyJoinPage(
    modifier: Modifier = Modifier,
    viewModel: PartyJoinViewModel = hiltViewModel(),
) {
    PartyJoinScreen(
        phoneName = viewModel.phoneName,
        onLeave = { viewModel.navigationManager.goBack() },
        modifier = modifier,
    )
}
