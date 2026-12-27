package com.github.damontecres.wholphin.ui.theme

import androidx.compose.foundation.BorderStroke
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.unit.dp
import androidx.tv.material3.Border
import androidx.tv.material3.ButtonBorder
import androidx.tv.material3.ButtonColors
import androidx.tv.material3.ButtonDefaults
import androidx.tv.material3.ClickableSurfaceBorder
import androidx.tv.material3.ClickableSurfaceColors
import androidx.tv.material3.ClickableSurfaceDefaults
import com.github.damontecres.wholphin.ui.touch.isTvKnown

/**
 * White means the remote is here (Ben 2026-12-27: "We never created a way to tell when you hover on a button already
 * highlighted white"). On a TV the button the remote is on is solid white and no other button is. This is how a button
 * looks while the remote is somewhere else: the main one is dark with a thin gray edge, a picked choice has aqua words
 * and a thin aqua edge. Nothing grows or moves. Phones and tablets have no highlight, so there both stay white.
 *
 * Every button that used to be white must take its look from here, never a white fill of its own.
 */
@Immutable
data class ButtonRest(
    val fill: Color,
    val words: Color,
    val edge: Border = Border.None,
)

/** The main button of a page or panel (Play, Ask for it, Yes) */
fun mainAtRest(
    shape: Shape,
    fill: Color = BenflixColors.Raised,
): ButtonRest = if (isTvKnown) ButtonRest(fill, BenflixColors.Text, edge(MainEdge, shape)) else WhiteOnTouch

/** The choice that is picked (a style, a season, how fast a book is read) */
fun pickedAtRest(
    shape: Shape,
    fill: Color = BenflixColors.Raised,
): ButtonRest {
    if (!isTvKnown) return WhiteOnTouch
    val color = if (KidsLook.on) BenflixColors.Focus else Glowfin.Aqua
    return ButtonRest(fill, color, edge(color, shape))
}

/** Every other button */
fun plainAtRest(
    fill: Color = BenflixColors.Raised,
    words: Color = BenflixColors.Text,
): ButtonRest = ButtonRest(fill, words)

private val WhiteOnTouch get() = ButtonRest(BenflixColors.Text, BenflixColors.Tray)

private val MainEdge = Color.White.copy(alpha = .45f)

private fun edge(
    color: Color,
    shape: Shape,
) = Border(border = BorderStroke(1.5.dp, color), shape = shape)

/** Looks with a ring round every lit button keep it. The default look has the white fill alone. */
private fun litEdge(shape: Shape) =
    if (GlowfinTheme.calm && !KidsLook.on) {
        Border.None
    } else {
        Border(border = BorderStroke(FocusRingWidth, BenflixColors.Focus), shape = shape)
    }

@Composable
fun ButtonRest.surfaceColors(): ClickableSurfaceColors =
    ClickableSurfaceDefaults.colors(
        containerColor = fill,
        contentColor = words,
        focusedContainerColor = BenflixColors.FocusFill,
        focusedContentColor = BenflixColors.OnFocusFill,
        pressedContainerColor = BenflixColors.FocusFill,
        pressedContentColor = BenflixColors.OnFocusFill,
    )

@Composable
fun ButtonRest.surfaceBorder(shape: Shape): ClickableSurfaceBorder =
    ClickableSurfaceDefaults.border(border = edge, focusedBorder = litEdge(shape), pressedBorder = litEdge(shape))

/** The same for the TV library's Button */
@Composable
fun ButtonRest.buttonColors(): ButtonColors =
    ButtonDefaults.colors(
        containerColor = fill,
        contentColor = words,
        focusedContainerColor = BenflixColors.FocusFill,
        focusedContentColor = BenflixColors.OnFocusFill,
        pressedContainerColor = BenflixColors.FocusFill,
        pressedContentColor = BenflixColors.OnFocusFill,
    )

@Composable
fun ButtonRest.buttonBorder(shape: Shape): ButtonBorder =
    ButtonDefaults.border(border = edge, focusedBorder = litEdge(shape), pressedBorder = litEdge(shape))
