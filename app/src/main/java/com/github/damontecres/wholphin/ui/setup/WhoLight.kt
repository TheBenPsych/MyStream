package com.github.damontecres.wholphin.ui.setup

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import coil3.compose.AsyncImage
import com.github.damontecres.wholphin.R
import com.github.damontecres.wholphin.ui.components.rememberBigPicture
import com.github.damontecres.wholphin.ui.theme.BenflixMotion

/**
 * Light Trails, the start-up (Ben approved 2026-12-23): on Who's watching the logo's five lines are uncovered from
 * left to right, and the people come up with them. One finished picture that ships with the app, so nothing is loaded
 * from the Tower. It never holds anything up: the remote works from the first moment.
 */
@Composable
fun rememberWhoLight(waiting: Boolean): () -> Float {
    val light = remember { Animatable(0f) }
    LaunchedEffect(waiting) {
        if (waiting) {
            light.snapTo(0f)
        } else {
            light.animateTo(1f, tween(BenflixMotion.LIGHT_UP_WHO_MS, easing = BenflixMotion.Ease))
        }
    }
    return remember(light) { { light.value } }
}

/** The five lines behind the people. On a phone they lie along the bottom of the screen. */
@Composable
fun BoxScope.WhoLight(
    light: () -> Float,
    wide: Boolean,
) {
    AsyncImage(
        model = rememberBigPicture(R.drawable.light_who, SMALL_WIDTH, SMALL_HEIGHT),
        contentDescription = null,
        contentScale = ContentScale.FillBounds,
        modifier =
            (if (wide) Modifier.fillMaxSize() else Modifier.align(Alignment.BottomCenter).fillMaxWidth().aspectRatio(16f / 9f))
                .graphicsLayer { alpha = QUIET }
                .drawWithContent {
                    val shown = light()
                    if (shown >= 1f) {
                        drawContent()
                    } else {
                        clipRect(right = size.width * shown) { this@drawWithContent.drawContent() }
                    }
                },
    )
}

/** The people come up while the last part of the light is uncovered */
fun Modifier.withTheLight(light: () -> Float): Modifier =
    graphicsLayer { alpha = ((light() - PEOPLE_FROM) / (1f - PEOPLE_FROM)).coerceIn(0f, 1f) }

/** The lines stay behind the people */
private const val QUIET = .8f
private const val PEOPLE_FROM = .35f

/** How big the lines are read on a TV short of memory */
private const val SMALL_WIDTH = 960
private const val SMALL_HEIGHT = 540
