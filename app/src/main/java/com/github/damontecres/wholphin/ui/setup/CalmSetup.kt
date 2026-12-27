package com.github.damontecres.wholphin.ui.setup

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.tv.material3.Border
import androidx.tv.material3.ClickableSurfaceDefaults
import androidx.tv.material3.Text
import com.github.damontecres.wholphin.ui.components.BenflixIcon
import com.github.damontecres.wholphin.ui.components.BenflixIconImage
import com.github.damontecres.wholphin.ui.theme.BenflixColors
import com.github.damontecres.wholphin.ui.theme.BenflixShapes
import com.github.damontecres.wholphin.ui.theme.BenflixType
import com.github.damontecres.wholphin.ui.theme.GlowfinTheme
import com.github.damontecres.wholphin.ui.touch.rememberIsTv
import com.github.damontecres.wholphin.ui.util.Surface

/*
 * Calm redesign batch 2, Server setup (Ben approved S1-S9, 2026-12-02). The pieces the first-run screens share on
 * the calm look: plain black, dark grey buttons and keys, the thing the remote is on turns white, aqua only for the
 * thin line that shows something is happening and for the cursor. Nothing grows.
 */

/** Calm colours for the setup screens (the same values as the calm Home) */
internal object CalmSetup {
    val Aqua: Color get() = GlowfinTheme.look.accent
    val Track = Color(0x1FFFFFFF)
    val Shape = BenflixShapes.Card
}

/**
 * A calm button: dark grey, white when the remote is on it. [white] buttons (Next, Try now) stay white and get a
 * thin white ring a little outside them when the remote is on them. Switched off it is a darker grey with dim words.
 *
 * [hug] keeps it as wide as its words (always on a TV, and for buttons side by side). Otherwise it fills the width it
 * gets, which is right for the stacked buttons on a phone. Full check 1B (Ben 2026-12-21): they all used to fill it,
 * so on Who's watching "Add someone" pushed "Change server" off the screen.
 */
@Composable
internal fun CalmButton(
    label: String,
    modifier: Modifier = Modifier,
    white: Boolean = false,
    big: Boolean = false,
    enabled: Boolean = true,
    icon: BenflixIcon? = null,
    hug: Boolean = rememberIsTv(),
    onClick: () -> Unit,
) {
    val shape = CalmSetup.Shape
    val height = if (big) 50.dp else 46.dp
    Surface(
        onClick = onClick,
        enabled = enabled,
        shape = ClickableSurfaceDefaults.shape(shape),
        colors =
            ClickableSurfaceDefaults.colors(
                containerColor = if (white) Color.White else BenflixColors.Raised,
                contentColor = if (white) Color.Black else Color.White,
                focusedContainerColor = Color.White,
                focusedContentColor = Color.Black,
                pressedContainerColor = BenflixColors.Soft,
                pressedContentColor = Color.Black,
                // DT11: switched off but easy to see: black inside, a grey edge and grey words
                disabledContainerColor = Color.Black,
                disabledContentColor = DISABLED_WORDS,
            ),
        border =
            ClickableSurfaceDefaults.border(
                disabledBorder = Border(border = BorderStroke(1.dp, DISABLED_EDGE), shape = shape),
                focusedBorder =
                    if (white) {
                        Border(border = BorderStroke(2.dp, Color.White), inset = (-4).dp, shape = shape)
                    } else {
                        Border.None
                    },
            ),
        scale = ClickableSurfaceDefaults.scale(focusedScale = 1f),
        modifier =
            modifier
                .widthIn(min = if (big) 260.dp else 160.dp)
                .then(if (hug) Modifier.width(IntrinsicSize.Max) else Modifier)
                .height(height),
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp, Alignment.CenterHorizontally),
            modifier = Modifier.fillMaxSize().padding(horizontal = 22.dp),
        ) {
            if (icon != null) {
                BenflixIconImage(icon, color = if (white) Color.Black else Color.White, size = 22.dp)
            }
            Text(
                text = label,
                fontSize = if (big) BenflixType.lead else BenflixType.body,
                fontWeight = FontWeight.Medium,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

/**
 * The thin aqua line that moves while Glowfin looks or connects (S2, S6). Only the line is redrawn each frame,
 * nothing around it, so it costs a slow TV almost nothing.
 */
@Composable
internal fun CalmScanLine(modifier: Modifier = Modifier) {
    val move = rememberInfiniteTransition(label = "scan")
    val at by move.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(tween(SCAN_MS, easing = LinearEasing), RepeatMode.Reverse),
        label = "scanAt",
    )
    val aqua = CalmSetup.Aqua
    Box(
        modifier
            .width(180.dp)
            .height(3.dp)
            .drawBehind {
                val r = CornerRadius(size.height / 2)
                drawRoundRect(CalmSetup.Track, cornerRadius = r)
                val w = size.width * .4f
                drawRoundRect(aqua, topLeft = Offset((size.width - w) * at, 0f), size = Size(w, size.height), cornerRadius = r)
            },
    )
}

private const val SCAN_MS = 1400

/** DT11: a button that can't be pressed yet still shows where it is */
private val DISABLED_EDGE = Color(0xFF55575E)
private val DISABLED_WORDS = Color(0xFF8C8E95)
