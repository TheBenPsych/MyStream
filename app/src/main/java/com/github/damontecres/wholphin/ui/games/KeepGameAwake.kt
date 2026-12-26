package com.github.damontecres.wholphin.ui.games

import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.ViewModel
import com.github.damontecres.wholphin.services.ScreensaverService
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.delay
import javax.inject.Inject

@HiltViewModel
class KeepGameAwakeViewModel
    @Inject
    constructor(
        val screensaver: ScreensaverService,
    ) : ViewModel()

/** A game nobody has touched for this long may let the screen rest again */
private const val QUIET_MS = 10 * 60_000L

/**
 * Games played from phones: the screensaver counts remote presses only, so it used to come up over a party or a card
 * table everyone was still playing. While [playing] is true and [step] keeps changing, the screen stays on.
 */
@Composable
fun KeepGameAwake(
    playing: Boolean,
    step: Any?,
    viewModel: KeepGameAwakeViewModel = hiltViewModel(),
) {
    LaunchedEffect(playing, step) {
        if (!playing) return@LaunchedEffect
        viewModel.screensaver.keepScreenOn(true)
        delay(QUIET_MS)
        viewModel.screensaver.keepScreenOn(false)
    }
    DisposableEffect(playing) {
        onDispose { if (playing) viewModel.screensaver.keepScreenOn(false) }
    }
}
