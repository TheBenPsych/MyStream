package com.github.damontecres.wholphin.ui.setup

import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import coil3.compose.AsyncImage
import com.github.damontecres.wholphin.R
import com.github.damontecres.wholphin.ui.components.rememberBigPicture

/** The logo's five lines behind a page about the server. One finished picture that ships with the app. On a phone they lie along the bottom of the screen. */
@Composable
fun BoxScope.WhoLight(wide: Boolean) {
    AsyncImage(
        model = rememberBigPicture(R.drawable.light_who, SMALL_WIDTH, SMALL_HEIGHT),
        contentDescription = null,
        contentScale = ContentScale.FillBounds,
        modifier =
            (if (wide) Modifier.fillMaxSize() else Modifier.align(Alignment.BottomCenter).fillMaxWidth().aspectRatio(16f / 9f))
                .graphicsLayer { alpha = QUIET },
    )
}

/** The lines stay behind the words */
private const val QUIET = .8f

/** How big the lines are read on a TV short of memory */
private const val SMALL_WIDTH = 960
private const val SMALL_HEIGHT = 540
