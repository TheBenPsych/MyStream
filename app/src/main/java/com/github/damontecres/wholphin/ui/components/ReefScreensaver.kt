package com.github.damontecres.wholphin.ui.components

import android.media.AudioManager
import android.media.MediaPlayer
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.getSystemService
import androidx.tv.material3.LocalTextStyle
import androidx.tv.material3.Text
import com.github.damontecres.wholphin.R
import com.github.damontecres.wholphin.services.LiteMode
import com.github.damontecres.wholphin.ui.components.reef.ReefPainter
import com.github.damontecres.wholphin.ui.components.reef.ReefView
import com.github.damontecres.wholphin.ui.theme.BenflixSpace
import com.github.damontecres.wholphin.ui.theme.BenflixType
import com.github.damontecres.wholphin.ui.util.LocalClock
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import timber.log.Timber

/** The app fades the screensaver in over this time; the tank shows only after that */
private const val FADE_IN_MS = 1_100L

/** How long the tank takes to appear out of black, and to go back to it */
private const val COVER_MS = 1_200

/**
 * The big aquarium, the fish tank screensaver: a giant window into deep water with whale sharks, schools
 * of fish, a coral reef and visitors who come to look. With an optional small clock that moves to a new
 * corner every few minutes, and optional calm music. The aquarium itself is drawn by [ReefView].
 */
@Composable
fun ReefScreensaver(
    showClock: Boolean,
    music: Boolean,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val lite = remember { LiteMode.isOn(context) }
    var ready by remember { mutableStateOf(false) }
    var failed by remember { mutableStateOf(false) }
    var covered by remember { mutableStateOf(true) }
    val cover by animateFloatAsState(if (covered) 1f else 0f, tween(COVER_MS), label = "reef cover")

    LaunchedEffect(ready) {
        if (ready) {
            delay(FADE_IN_MS)
            covered = false
        }
    }
    if (music) AquariumMusic()

    Box(
        modifier
            .background(Color.Black),
    ) {
        if (failed) {
            StillReef { ready = true }
        } else {
            AndroidView(
                factory = { ReefView(it, lite, onReady = { ready = true }, onFailed = { failed = true }) },
                modifier = Modifier.fillMaxSize(),
            )
        }
        if (cover > 0f) {
            Box(Modifier.fillMaxSize().background(Color.Black.copy(alpha = cover)))
        }
        if (showClock) {
            MovingClock()
        }
        // The small logo squares in the corner, same as the movie-art screensaver
        BenflixMark(
            size = 26.dp,
            modifier =
                Modifier
                    .align(Alignment.TopStart)
                    .padding(start = BenflixSpace.tvOuterEdge, top = 32.dp),
        )
    }
}

/** Calm music, fading in. Stays silent when something else is already playing */
@Composable
private fun AquariumMusic() {
    val context = LocalContext.current
    val player =
        remember {
            try {
                val playing = context.getSystemService<AudioManager>()?.isMusicActive == true
                if (playing) null else MediaPlayer.create(context, R.raw.aquarium_music)
            } catch (e: Exception) {
                Timber.w(e, "Could not open the aquarium music")
                null
            }
        } ?: return
    DisposableEffect(player) {
        onDispose { player.release() }
    }
    LaunchedEffect(player) {
        try {
            player.isLooping = true
            player.setVolume(0f, 0f)
            player.start()
            for (i in 1..MUSIC_STEPS) {
                delay(MUSIC_FADE_MS / MUSIC_STEPS)
                val volume = MUSIC_VOLUME * i / MUSIC_STEPS
                player.setVolume(volume, volume)
            }
        } catch (e: IllegalStateException) {
            Timber.w(e, "Could not play the aquarium music")
        }
    }
}

private const val MUSIC_VOLUME = .6f
private const val MUSIC_FADE_MS = 5_000L
private const val MUSIC_STEPS = 50

/** The aquarium as a picture, for a TV whose graphics chip can't draw it */
@Composable
private fun StillReef(onReady: () -> Unit) {
    val context = LocalContext.current
    val picture by produceState<ImageBitmap?>(null) {
        value =
            withContext(Dispatchers.Default) {
                try {
                    ReefPainter.still(context.assets).asImageBitmap()
                } catch (e: Throwable) {
                    Timber.w(e, "Could not load the still reef")
                    null
                }
            }
        onReady()
    }
    picture?.let {
        Image(it, contentDescription = null, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize())
    }
}

private val clockCorners = listOf(Alignment.TopEnd, Alignment.BottomEnd, Alignment.BottomStart, Alignment.TopCenter)

/** The small clock moves to a new corner every 5 minutes so it never burns into the screen */
@Composable
private fun androidx.compose.foundation.layout.BoxScope.MovingClock() {
    val timeString by LocalClock.current.timeString
    var corner by remember { mutableIntStateOf(0) }
    LaunchedEffect(Unit) {
        while (true) {
            delay(5 * 60_000L)
            corner = (corner + 1) % clockCorners.size
        }
    }
    Text(
        text = timeString,
        fontSize = BenflixType.rowName,
        // Approved design: no pill, just a soft shadow
        color = Color.White.copy(alpha = .9f),
        style = LocalTextStyle.current.copy(shadow = Shadow(Color.Black.copy(alpha = .6f), Offset(0f, 2f), 10f)),
        modifier =
            Modifier
                .align(clockCorners[corner])
                .padding(horizontal = BenflixSpace.tvOuterEdge, vertical = 28.dp),
    )
}
