package com.github.damontecres.wholphin.ui.main

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import com.github.damontecres.wholphin.preferences.UserPreferences
import com.github.damontecres.wholphin.services.KidsMode
import com.github.damontecres.wholphin.ui.BenflixIntroState
import com.github.damontecres.wholphin.ui.IntroPace
import com.github.damontecres.wholphin.ui.door.DoorViewModel
import com.github.damontecres.wholphin.ui.runIntroTimeline
import com.github.damontecres.wholphin.ui.theme.BenflixDoor
import com.github.damontecres.wholphin.ui.theme.BenflixMotion
import com.github.damontecres.wholphin.util.StartupTimer
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withTimeoutOrNull
import java.time.LocalTime

/** "Good morning", "Good afternoon" or "Good evening" */
fun greetingFor(
    name: String,
    now: LocalTime = LocalTime.now(),
): String {
    val part =
        when (now.hour) {
            in 5..11 -> "Good morning"
            in 12..16 -> "Good afternoon"
            else -> "Good evening"
        }
    return if (name.isBlank()) part else "$part, $name"
}

/**
 * Glowfin Home: the top area + rows ([GlowfinHome]). Kids has the same page with its own rows (Ben 2026-12-26).
 * The doors live in the rail on the left of every page.
 *
 * Right after someone is picked on Who's watching, the logo's five lines are uncovered from left to right and the
 * picture fades in with them (Light Trails, Ben 2026-12-23). The remote works from the first moment. Kids keeps its
 * own start: the rail's door icons light up one after another, then its Home blooms in.
 */
@Composable
fun DoorsHomePage(
    preferences: UserPreferences,
    modifier: Modifier = Modifier,
    viewModel: DoorViewModel = hiltViewModel(key = "glowfin-home"),
) {
    val context = LocalContext.current
    val kids by KidsMode.active.collectAsState()
    // Benflix: the admin's alert (new problem report, disk nearly full) only shows while Home is on screen
    androidx.compose.runtime.DisposableEffect(Unit) {
        onDispose {
            com.github.damontecres.wholphin.ui.components.ServerAlertNotice
                .clear()
        }
    }
    // Quiet first-run jobs: the device check, and a random picture for a profile with no picture
    FirstRunGate()
    LaunchedEffect(Unit) {
        StartupTimer.mark(StartupTimer.HOME_ROWS)
        StartupTimer.finish(context)
    }
    // The rail's doors that light up at start-up
    val doors = if (kids) KidsDoors else BenflixDoor.entries.filter { it != BenflixDoor.ANIME }

    // The start-up light-up (approved in-light), once, right after a profile is picked: the rail's door icons
    // light up in their colours top to bottom, one after another, and the
    // first pick blooms in after the last one
    val lightUp = remember { BenflixIntroState.doorsPending }
    val bloom = remember { mutableFloatStateOf(if (lightUp) 0f else 1f) }
    var animating by remember { mutableStateOf(lightUp && kids) }
    val light = remember { Animatable(if (lightUp && !kids) 0f else 1f) }
    LaunchedEffect(Unit) {
        if (lightUp && !kids) {
            BenflixIntroState.doorsPending = false
            light.animateTo(1f, tween(BenflixMotion.LIGHT_UP_MS, easing = BenflixMotion.Ease))
        } else if (lightUp) {
            com.github.damontecres.wholphin.ui.nav.RailIntro
                .prepare()
            BenflixIntroState.doorsPending = false
            try {
                // Everything ready before anything moves (no sound: Ben wants it clean and plain)
                withTimeoutOrNull(WAIT_FOR_ROWS_MS) { viewModel.state.first { it.loaded || it.rows.isNotEmpty() } }
                val pace = IntroPace.measure(context, frames = 6)
                val f = pace.stretch
                val stagger = DOOR_STAGGER_MS * f
                val light = LIGHT_MS * f
                val musicStart = MUSIC_DOOR_START_MS * f
                val booksStart = if (BenflixDoor.MUSIC in doors) musicStart + stagger else musicStart
                val starts =
                    doors.map {
                        when (it) {
                            BenflixDoor.MUSIC -> musicStart
                            BenflixDoor.BOOKS -> booksStart
                            else -> it.ordinal * stagger
                        }
                    }
                val lastStart = starts.max()
                val bloomMs = BLOOM_MS * f
                val total = maxOf(lastStart + light, lastStart + bloomMs)
                val intro = com.github.damontecres.wholphin.ui.nav.RailIntro
                runIntroTimeline(total, pace) { t ->
                    doors.forEachIndexed { i, door ->
                        val p = ((t - starts[i]) / light).coerceIn(0f, 1f)
                        intro.lit[door.ordinal].floatValue = FastOutSlowInEasing.transform(p)
                        intro.glow[door.ordinal].floatValue = kotlin.math.sin(p * Math.PI).toFloat()
                    }
                    bloom.floatValue = FastOutSlowInEasing.transform(((t - lastStart) / bloomMs).coerceIn(0f, 1f))
                }
                // Then the icons settle back to their usual look
                val settle = SETTLE_MS * f
                runIntroTimeline(settle, pace) { t -> intro.settle.floatValue = 1f - t / settle }
            } finally {
                com.github.damontecres.wholphin.ui.nav.RailIntro
                    .finish()
                bloom.floatValue = 1f
                animating = false
            }
        }
    }

    Box(
        modifier =
            modifier
                .fillMaxSize()
                // Presses wait until the light-up is over
                .onPreviewKeyEvent { animating }
                .pointerInput(animating) {
                    if (animating) {
                        awaitEachGesture {
                            awaitFirstDown(requireUnconsumed = false).consume()
                        }
                    }
                },
    ) {
        GlowfinHome(
            modifier = if (kids) Modifier.graphicsLayer { alpha = bloom.floatValue } else Modifier,
            viewModel = viewModel,
            intro = { light.value },
            kids = kids,
        )
    }
}

/** How long each rail icon takes to light up, and the first pick's bloom on the last note */
private const val LIGHT_MS = 320f
private const val BLOOM_MS = 520f
private const val SETTLE_MS = 600f

private const val DOOR_STAGGER_MS = 70f

/**
 * The Music door grows out of the middle of the logo right on the next beat after Games (same spacing as the
 * four, so its note keeps the rhythm; Ben heard a gap at 330 ms), and grows only a little slower than the others
 */
private const val MUSIC_DOOR_START_MS = 4 * DOOR_STAGGER_MS

/** The longest the Kids Home waits for their rows before the light-up (a slow server goes on anyway) */
private const val WAIT_FOR_ROWS_MS = 1500L
