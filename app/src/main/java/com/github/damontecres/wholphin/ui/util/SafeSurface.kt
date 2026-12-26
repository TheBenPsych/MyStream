package com.github.damontecres.wholphin.ui.util

import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.tv.material3.Border
import androidx.tv.material3.ClickableSurfaceBorder
import androidx.tv.material3.ClickableSurfaceColors
import androidx.tv.material3.ClickableSurfaceDefaults
import androidx.tv.material3.ClickableSurfaceGlow
import androidx.tv.material3.ClickableSurfaceScale
import androidx.tv.material3.ClickableSurfaceShape
import androidx.tv.material3.Glow
import androidx.tv.material3.SurfaceColors
import androidx.tv.material3.SurfaceDefaults
import androidx.tv.material3.Surface as TvSurface

/*
 * Glowfin (stability, Ben 2026-12-26): a button or card with a border closed the whole app when it was squeezed thinner
 * than that border ("Width and height must be greater than or equal to zero"). It happened in the Live TV guide with a
 * show that is only seconds long there, and any row that runs out of room can do it. These stand in for the TV
 * library's own Surface: too thin to see is simply not drawn.
 *
 * Use these everywhere instead of androidx.tv.material3.Surface (SafeSurfaceTest checks it).
 */

/** The thickest border in the app is 3, on both sides */
private val THINNEST = 6.dp

private fun Modifier.notTooThin(): Modifier =
    drawWithContent {
        val least = THINNEST.toPx()
        if (size.width >= least && size.height >= least) drawContent()
    }

@Composable
fun Surface(
    modifier: Modifier = Modifier,
    tonalElevation: Dp = 0.dp,
    shape: Shape = SurfaceDefaults.shape,
    colors: SurfaceColors = SurfaceDefaults.colors(),
    border: Border = SurfaceDefaults.border,
    glow: Glow = SurfaceDefaults.glow,
    content: @Composable BoxScope.() -> Unit,
) = TvSurface(
    modifier = modifier.notTooThin(),
    tonalElevation = tonalElevation,
    shape = shape,
    colors = colors,
    border = border,
    glow = glow,
    content = content,
)

@Composable
fun Surface(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    onLongClick: (() -> Unit)? = null,
    enabled: Boolean = true,
    tonalElevation: Dp = 0.dp,
    shape: ClickableSurfaceShape = ClickableSurfaceDefaults.shape(),
    colors: ClickableSurfaceColors = ClickableSurfaceDefaults.colors(),
    scale: ClickableSurfaceScale = ClickableSurfaceDefaults.scale(),
    border: ClickableSurfaceBorder = ClickableSurfaceDefaults.border(),
    glow: ClickableSurfaceGlow = ClickableSurfaceDefaults.glow(),
    interactionSource: MutableInteractionSource? = null,
    content: @Composable BoxScope.() -> Unit,
) = TvSurface(
    onClick = onClick,
    modifier = modifier.notTooThin(),
    onLongClick = onLongClick,
    enabled = enabled,
    tonalElevation = tonalElevation,
    shape = shape,
    colors = colors,
    scale = scale,
    border = border,
    glow = glow,
    interactionSource = interactionSource,
    content = content,
)
