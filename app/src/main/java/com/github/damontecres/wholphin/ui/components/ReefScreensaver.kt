package com.github.damontecres.wholphin.ui.components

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
import androidx.compose.runtime.key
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
import androidx.tv.material3.LocalTextStyle
import androidx.tv.material3.Text
import com.github.damontecres.wholphin.R
import com.github.damontecres.wholphin.services.LiteMode
import com.github.damontecres.wholphin.ui.components.reef.ReefPainter
import com.github.damontecres.wholphin.ui.components.reef.ReefTank
import com.github.damontecres.wholphin.ui.components.reef.ReefView
import com.github.damontecres.wholphin.ui.theme.BenflixSpace
import com.github.damontecres.wholphin.ui.theme.BenflixType
import com.github.damontecres.wholphin.ui.util.LocalClock
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import timber.log.Timber
import java.time.LocalTime

/** The app fades the screensaver in over this time; the tank shows only after that */
private const val FADE_IN_MS = 1_100L

/** How long the tank takes to appear out of black, and to go back to it */
private const val COVER_MS = 1_200

/**
 * The living reef, the fish tank screensaver: a reef made in 3D, by day or (10 PM to 7 AM) by moonlight,
 * an optional small clock that moves to a new corner every few minutes, and an optional
 * quiet bubbling sound. The tank itself is drawn by [ReefView].
 */
@Composable
fun ReefScreensaver(
    showClock: Boolean,
    waterSound: Boolean,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val lite = remember { LiteMode.isOn(context) }
    var night by remember { mutableStateOf(ReefTank.isNightHour(LocalTime.now().hour)) }
    var ready by remember { mutableStateOf(false) }
    var failed by remember { mutableStateOf(false) }
    var covered by remember { mutableStateOf(true) }
    val cover by animateFloatAsState(if (covered) 1f else 0f, tween(COVER_MS), label = "reef cover")

    LaunchedEffect(Unit) {
        while (true) {
            delay(60_000)
            val now = ReefTank.isNightHour(LocalTime.now().hour)
            if (now != night) {
                // Fade to black, change the light, and fade back in
                covered = true
                delay(COVER_MS.toLong())
                ready = false
                night = now
            }
        }
    }
    LaunchedEffect(ready) {
        if (ready) {
            delay(FADE_IN_MS)
            covered = false
        }
    }
    if (waterSound) {
        DisposableEffect(Unit) {
            val player =
                try {
                    MediaPlayer.create(context, R.raw.aquarium_bubbles)?.apply {
                        isLooping = true
                        setVolume(0.35f, 0.35f)
                        start()
                    }
                } catch (e: Exception) {
                    Timber.w(e, "Could not play the water sound")
                    null
                }
            onDispose { player?.release() }
        }
    }

    Box(
        modifier
            .background(Color.Black),
    ) {
        key(night) {
            if (failed) {
                StillReef(night) { ready = true }
            } else {
                AndroidView(
                    factory = { ReefView(it, night, lite, onReady = { ready = true }, onFailed = { failed = true }) },
                    modifier = Modifier.fillMaxSize(),
                )
            }
        }
        if (cover > 0f) {
            Box(Modifier.fillMaxSize().background(Color.Black.copy(alpha = cover)))
        }
        if (showClock) {
            MovingClock(night)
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

/** The reef without fish or movement, for a TV whose graphics chip can't draw the tank */
@Composable
private fun StillReef(
    night: Boolean,
    onReady: () -> Unit,
) {
    val context = LocalContext.current
    val picture by produceState<ImageBitmap?>(null, night) {
        value =
            withContext(Dispatchers.Default) {
                try {
                    ReefPainter.still(context.assets, night, STILL_WIDTH).asImageBitmap()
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

/** A TV that can't draw the tank is an old one: 720p is enough and light on its memory */
private const val STILL_WIDTH = 1280

private val clockCorners = listOf(Alignment.TopEnd, Alignment.BottomEnd, Alignment.BottomStart, Alignment.TopCenter)

/** The small clock moves to a new corner every 5 minutes so it never burns into the screen */
@Composable
private fun androidx.compose.foundation.layout.BoxScope.MovingClock(night: Boolean) {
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
        // Approved design: no pill, just a soft shadow; dimmer and a little blue in the night tank
        color = if (night) Color(210, 225, 255).copy(alpha = .7f) else Color.White.copy(alpha = .9f),
        style = LocalTextStyle.current.copy(shadow = Shadow(Color.Black.copy(alpha = .6f), Offset(0f, 2f), 10f)),
        modifier =
            Modifier
                .align(clockCorners[corner])
                .padding(horizontal = BenflixSpace.tvOuterEdge, vertical = 28.dp),
    )
}
