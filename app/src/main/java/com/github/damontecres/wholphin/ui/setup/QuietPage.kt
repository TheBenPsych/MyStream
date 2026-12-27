package com.github.damontecres.wholphin.ui.setup

import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.tv.material3.ClickableSurfaceDefaults
import androidx.tv.material3.Text
import com.github.damontecres.wholphin.ui.components.BenflixWordLogo
import com.github.damontecres.wholphin.ui.theme.BenflixMotion
import com.github.damontecres.wholphin.ui.theme.BenflixShapes
import com.github.damontecres.wholphin.ui.theme.BenflixType
import com.github.damontecres.wholphin.ui.theme.QuietLook
import com.github.damontecres.wholphin.ui.touch.rememberIsTv
import com.github.damontecres.wholphin.ui.util.LocalClock
import com.github.damontecres.wholphin.ui.util.Surface

/*
 * The shared look of every page before Home (Ben 2026-12-27, "elegant"): one flat color, the logo at the top left, the
 * clock at the top right, one big thin sentence and its answer right under it. One thing is lit at a time.
 */

/** Where words start on these pages */
internal val QUIET_SIDE = 40.dp
internal val QUIET_PHONE_SIDE = 24.dp

/** The page itself. [lines] = the logo's lines of light behind it (the pages about the server). */
@Composable
internal fun QuietPage(
    color: Color,
    modifier: Modifier = Modifier,
    lines: Boolean = false,
    logoModifier: Modifier = Modifier,
    markModifier: Modifier = Modifier,
    /** Words at the top right instead of the clock, such as "1 of 3" */
    corner: String? = null,
    content: @Composable BoxScope.() -> Unit,
) {
    val isTv = rememberIsTv()
    // (read while drawing, so a new color draws the page and doesn't build it again)
    val shown = animateColorAsState(color, BenflixMotion.slow(), label = "quietPage")
    Box(modifier.fillMaxSize().drawBehind { drawRect(shown.value) }) {
        if (lines) WhoLight(wide = isTv || LocalConfiguration.current.let { it.screenWidthDp > it.screenHeightDp })
        Box(if (isTv) Modifier.fillMaxSize() else Modifier.fillMaxSize().statusBarsPadding()) {
            BenflixWordLogo(
                height = 18.dp,
                wordColor = QuietLook.Words,
                markModifier = markModifier,
                modifier =
                    Modifier
                        .align(Alignment.TopStart)
                        .padding(start = if (isTv) QUIET_SIDE else QUIET_PHONE_SIDE, top = if (isTv) 24.dp else 17.dp)
                        .then(logoModifier),
            )
            // (the lines run where the clock would stand; phones show the time themselves)
            val topRight =
                Modifier
                    .align(Alignment.TopEnd)
                    .padding(end = if (isTv) QUIET_SIDE else QUIET_PHONE_SIDE, top = if (isTv) 26.dp else 17.dp)
            if (corner != null) {
                QuietLine(corner, topRight)
            } else if (isTv && !lines) {
                QuietClock(topRight)
            }
            content()
        }
    }
}

@Composable
private fun QuietClock(modifier: Modifier) {
    Text(
        text = LocalClock.current.timeString.value,
        color = QuietLook.Soft,
        fontSize = QuietLook.line,
        fontWeight = FontWeight.Medium,
        maxLines = 1,
        modifier = modifier,
    )
}

/** The one big sentence of a page */
@Composable
internal fun QuietHeadline(
    text: String,
    modifier: Modifier = Modifier,
) {
    Text(
        text = text,
        color = QuietLook.Words,
        fontSize = BenflixType.hero,
        lineHeight = BenflixType.hero * 1.17f,
        fontWeight = FontWeight.Light,
        modifier = modifier,
    )
}

/** The quiet line under it */
@Composable
internal fun QuietLine(
    text: String,
    modifier: Modifier = Modifier,
    color: Color = QuietLook.Soft,
) {
    Text(
        text = text,
        color = color,
        fontSize = QuietLook.line,
        lineHeight = QuietLook.line * 1.5f,
        modifier = modifier,
    )
}

/**
 * A button of these pages: white when the remote is on it. A phone has no remote, so there [main] is the white one, and
 * they fill the width they get.
 */
@Composable
internal fun QuietButton(
    label: String,
    modifier: Modifier = Modifier,
    main: Boolean = false,
    enabled: Boolean = true,
    onClick: () -> Unit,
) {
    val isTv = rememberIsTv()
    // Asked here, not left to the Surface: a page with one button gets the remote the moment the last page is gone,
    // before the Surface listens, and the button then stayed dark with the remote on it
    var lit by remember { mutableStateOf(false) }
    val white = (main && !isTv) || (lit && isTv)
    Surface(
        onClick = onClick,
        enabled = enabled,
        shape = ClickableSurfaceDefaults.shape(BenflixShapes.Card),
        colors =
            ClickableSurfaceDefaults.colors(
                containerColor = if (white) QuietLook.Words else QuietLook.Raised,
                contentColor = if (white) QuietLook.Ink else QuietLook.Words,
                focusedContainerColor = QuietLook.Words,
                focusedContentColor = QuietLook.Ink,
                pressedContainerColor = QuietLook.Soft,
                pressedContentColor = QuietLook.Ink,
                disabledContainerColor = QuietLook.Raised,
                disabledContentColor = QuietLook.Quiet,
            ),
        scale = ClickableSurfaceDefaults.scale(focusedScale = 1f, pressedScale = 1f),
        modifier =
            (if (isTv) modifier else modifier.fillMaxWidth())
                .onFocusChanged { lit = it.hasFocus }
                .height(if (isTv) 44.dp else 56.dp),
    ) {
        Box(
            contentAlignment = Alignment.Center,
            modifier = (if (isTv) Modifier else Modifier.fillMaxWidth()).fillMaxHeight().padding(horizontal = 21.dp),
        ) {
            Text(
                text = label,
                fontSize = QuietLook.button,
                fontWeight = FontWeight.Medium,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

/** The column of a phone's page: it scrolls under the logo, and is never wider than a phone on a tablet */
@Composable
internal fun Modifier.quietPhoneColumn(): Modifier =
    this
        .widthIn(max = 460.dp)
        .fillMaxWidth()
        .padding(top = 60.dp)
        .verticalScroll(rememberScrollState())
        .padding(start = QUIET_PHONE_SIDE, end = QUIET_PHONE_SIDE, top = 16.dp, bottom = 24.dp)
        .navigationBarsPadding()
