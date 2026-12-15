package com.github.damontecres.wholphin.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.MutableTransitionState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideInVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.gestures.draggable
import androidx.compose.foundation.gestures.rememberDraggableState
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.boundsInWindow
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.DialogProperties
import com.github.damontecres.wholphin.ui.theme.BenflixColors
import com.github.damontecres.wholphin.ui.theme.BenflixMotion
import com.github.damontecres.wholphin.ui.theme.BenflixShapes
import com.github.damontecres.wholphin.ui.theme.GlowfinTheme
import com.github.damontecres.wholphin.ui.theme.frostedSheet
import com.github.damontecres.wholphin.ui.touch.Dialog
import com.github.damontecres.wholphin.ui.touch.rememberIsTv

/** Where a Benflix panel sits: a side panel on the right on TV, a sheet from the bottom on phones */
private val TvPanelShape = RoundedCornerShape(topStart = 16.dp, bottomStart = 16.dp)
private val PhoneSheetShape = RoundedCornerShape(topStart = 16.dp, topEnd = 16.dp)

/**
 * Every Benflix pop-up uses this (polish round, Nov 2026). On TV it slides in from the right as a full
 * height panel with the page dimmed behind it (no blur, so it stays quick on older TVs). On phones it
 * slides up from the bottom with a grab handle; swipe it down or tap outside to close.
 *
 * The caller's [properties] are kept (Back to close and so on); only the size rules change so the
 * panel can sit at the edge of the screen.
 */
@Composable
fun BenflixPanelDialog(
    onDismissRequest: () -> Unit,
    properties: DialogProperties = DialogProperties(),
    modifier: Modifier = Modifier,
    /** Calm hold menu (D6): the poster it belongs to, so the menu sits right beside it on TV */
    anchor: HoldAnchor? = null,
    content: @Composable () -> Unit,
) {
    val isTv = rememberIsTv()
    Dialog(
        onDismissRequest = onDismissRequest,
        properties =
            DialogProperties(
                dismissOnBackPress = properties.dismissOnBackPress,
                dismissOnClickOutside = properties.dismissOnClickOutside,
                securePolicy = properties.securePolicy,
                usePlatformDefaultWidth = false,
                decorFitsSystemWindows = properties.decorFitsSystemWindows,
            ),
    ) {
        val shown = remember { MutableTransitionState(false).apply { targetState = true } }
        BoxWithConstraints(Modifier.fillMaxSize()) {
            // Tapping the dimmed page closes the panel (phones). It must never take the remote's
            // focus: a menu opened by holding OK has its rows switched off for a moment, so focus
            // could land here and letting go of OK would close the menu straight away.
            Box(
                Modifier
                    .fillMaxSize()
                    .then(
                        if (properties.dismissOnClickOutside) {
                            Modifier
                                .focusProperties { canFocus = false }
                                .clickable(
                                    interactionSource = remember { MutableInteractionSource() },
                                    indication = null,
                                    onClick = onDismissRequest,
                                )
                        } else {
                            Modifier
                        },
                    ),
            )
            val beside = if (isTv && anchor != null && GlowfinTheme.calm) remember { anchor.bounds() } else null
            if (beside != null) {
                CalmHoldPanel(beside, Modifier.align(Alignment.TopStart), content)
            } else if (isTv) {
                AnimatedVisibility(
                    visibleState = shown,
                    enter = slideInHorizontally(tween(BenflixMotion.IN_MS, easing = BenflixMotion.Ease)) { it / 3 },
                    modifier = Modifier.align(Alignment.CenterEnd),
                ) {
                    Box(
                        modifier =
                            modifier
                                .fillMaxHeight()
                                .widthIn(min = 420.dp, max = maxWidth * .5f)
                                .frostedSheet(TvPanelShape, BenflixColors.Panel)
                                .padding(horizontal = 32.dp, vertical = 36.dp),
                    ) {
                        content()
                    }
                }
            } else {
                var dragged by remember { mutableFloatStateOf(0f) }
                AnimatedVisibility(
                    visibleState = shown,
                    enter = slideInVertically(tween(BenflixMotion.IN_MS, easing = BenflixMotion.Ease)) { it / 2 },
                    modifier = Modifier.align(Alignment.BottomCenter),
                ) {
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        modifier =
                            modifier
                                .fillMaxWidth()
                                .heightIn(max = maxHeight * .9f)
                                .background(BenflixColors.Panel, PhoneSheetShape)
                                .draggable(
                                    orientation = Orientation.Vertical,
                                    state = rememberDraggableState { delta -> dragged = (dragged + delta).coerceAtLeast(0f) },
                                    onDragStopped = {
                                        if (dragged > 160f) onDismissRequest()
                                        dragged = 0f
                                    },
                                ).navigationBarsPadding()
                                .padding(start = 20.dp, end = 20.dp, top = 10.dp, bottom = 20.dp),
                    ) {
                        // Grab handle
                        Box(
                            Modifier
                                .padding(bottom = 14.dp)
                                .size(width = 36.dp, height = 4.dp)
                                .background(BenflixColors.Line, BenflixShapes.Small),
                        )
                        Box(Modifier.fillMaxWidth()) { content() }
                    }
                }
            }
        }
    }
}

/** Where a held poster sits on the screen, asked for only when its menu opens */
fun interface HoldAnchor {
    fun bounds(): Rect?
}

/** The held poster's [HoldAnchor] for the menu it opens (set by the poster, read by its hold menu) */
val LocalHoldAnchor = staticCompositionLocalOf<HoldAnchor?> { null }

/** A poster's place on the screen: kept from its last placement (no extra work while rows move) */
class PosterPlace : HoldAnchor {
    var coordinates: LayoutCoordinates? = null

    override fun bounds(): Rect? = coordinates?.takeIf { it.isAttached }?.boundsInWindow()
}

/**
 * Calm hold-OK menu (Ben 2026-12-02, D6): a plain near-black list right beside the poster you held (on its left when
 * there's no room on the right), with the line you're on in white. The same choices as before, just quieter. It
 * simply appears (one short fade), nothing slides.
 */
@Composable
private fun CalmHoldPanel(
    poster: Rect,
    modifier: Modifier,
    content: @Composable () -> Unit,
) {
    val density = LocalDensity.current
    val shown = remember { MutableTransitionState(false).apply { targetState = true } }
    AnimatedVisibility(visibleState = shown, enter = fadeIn(tween(BenflixMotion.IN_MS)), modifier = modifier) {
        Layout(
            content = {
                Box(
                    Modifier
                        .width(CALM_MENU_WIDTH)
                        .frostedSheet(CalmMenuShape, CALM_MENU)
                        .padding(horizontal = 10.dp, vertical = 12.dp),
                ) { content() }
            },
        ) { measurables, constraints ->
            val gap = with(density) { CALM_MENU_GAP.roundToPx() }
            val edge = with(density) { CALM_MENU_EDGE.roundToPx() }
            val placeable =
                measurables.first().measure(
                    Constraints(maxWidth = constraints.maxWidth, maxHeight = (constraints.maxHeight - edge * 2).coerceAtLeast(0)),
                )
            val right = poster.right.toInt() + gap
            val x =
                if (right + placeable.width <= constraints.maxWidth - edge) {
                    right
                } else {
                    (poster.left.toInt() - gap - placeable.width).coerceAtLeast(edge)
                }
            val y = poster.top.toInt().coerceIn(edge, (constraints.maxHeight - edge - placeable.height).coerceAtLeast(edge))
            layout(constraints.maxWidth, constraints.maxHeight) { placeable.place(x, y) }
        }
    }
}

private val CALM_MENU = Color(0xFF0B0B0C)
private val CalmMenuShape get() = BenflixShapes.Panel
private val CALM_MENU_WIDTH = 300.dp
private val CALM_MENU_GAP = 16.dp
private val CALM_MENU_EDGE = 16.dp
