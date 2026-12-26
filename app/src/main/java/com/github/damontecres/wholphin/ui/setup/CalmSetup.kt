package com.github.damontecres.wholphin.ui.setup

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.tv.material3.Border
import androidx.tv.material3.ClickableSurfaceDefaults
import androidx.tv.material3.Text
import com.github.damontecres.wholphin.ui.components.BenflixIcon
import com.github.damontecres.wholphin.ui.components.BenflixIconImage
import com.github.damontecres.wholphin.ui.theme.BenflixColors
import com.github.damontecres.wholphin.ui.theme.BenflixFont
import com.github.damontecres.wholphin.ui.theme.BenflixShapes
import com.github.damontecres.wholphin.ui.theme.BenflixType
import com.github.damontecres.wholphin.ui.theme.GlowfinTheme
import com.github.damontecres.wholphin.ui.touch.rememberIsTv
import com.github.damontecres.wholphin.ui.tryRequestFocus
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
    val KeyWords = Color(0xFFD8DADD)
    val OffWords = Color(0xFF4A4E55)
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
 * A calm key (S4): letters and numbers are plain grey letters with no box, the word keys (Delete, Shift, Space,
 * Done...) are dark grey, the key the remote is on is a white square. Quick keys (S9) are aqua words on a darker
 * panel with a faint aqua edge.
 */
@Composable
internal fun CalmKey(
    label: String,
    width: Dp,
    height: Dp,
    modifier: Modifier = Modifier,
    selected: Boolean = false,
    quick: Boolean = false,
    onLongClick: (() -> Unit)? = null,
    onClick: () -> Unit,
) {
    val shape = BenflixShapes.Card
    val word = label.length > 1
    val rest =
        when {
            quick -> BenflixColors.Panel
            selected -> BenflixColors.FocusRow
            word -> BenflixColors.Raised
            else -> Color.Transparent
        }
    val words =
        when {
            quick -> CalmSetup.Aqua
            word -> Color.White
            else -> CalmSetup.KeyWords
        }
    Surface(
        onClick = onClick,
        onLongClick = onLongClick,
        shape = ClickableSurfaceDefaults.shape(shape),
        colors =
            ClickableSurfaceDefaults.colors(
                containerColor = rest,
                contentColor = words,
                focusedContainerColor = Color.White,
                focusedContentColor = Color.Black,
                pressedContainerColor = BenflixColors.Soft,
                pressedContentColor = Color.Black,
            ),
        border =
            ClickableSurfaceDefaults.border(
                border =
                    if (quick) {
                        Border(border = BorderStroke(1.dp, CalmSetup.Aqua.copy(alpha = .25f)), shape = shape)
                    } else {
                        Border.None
                    },
                focusedBorder = Border.None,
            ),
        scale = ClickableSurfaceDefaults.scale(focusedScale = 1f),
        modifier = modifier.width(width).height(height),
    ) {
        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            Text(
                text = label,
                fontSize = if (word) BenflixType.small else BenflixType.lead,
                fontWeight = if (word) FontWeight.Medium else FontWeight.Normal,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

/** How wide a quick key is: wide enough for its words */
internal fun quickKeyWidth(label: String): Dp = (label.length * 9 + 28).dp

/** The calm address box (S4 on TV, S5 on a phone): a dark grey panel with an aqua cursor, no line under it */
@Composable
internal fun CalmAnswer(
    value: String,
    onValue: (String) -> Unit,
    password: Boolean,
    error: String?,
    isTv: Boolean,
    onDone: () -> Unit,
    fieldTag: String,
    quickKeys: List<String>,
    boxWidth: Dp,
) {
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = Modifier.widthIn(max = boxWidth).fillMaxWidth(),
    ) {
        if (isTv) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier =
                    Modifier
                        .fillMaxWidth()
                        .height(52.dp)
                        .background(BenflixColors.Panel, CalmSetup.Shape)
                        .padding(horizontal = 18.dp),
            ) {
                Text(
                    text = if (password) "•".repeat(value.length) else value,
                    color = Color.White,
                    fontSize = 20.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f, fill = false),
                )
                Box(
                    Modifier
                        .padding(start = 2.dp)
                        .width(2.dp)
                        .height(24.dp)
                        .background(CalmSetup.Aqua),
                )
            }
        } else {
            val focus = remember { FocusRequester() }
            LaunchedEffect(password) { focus.tryRequestFocus() }
            // DT17: a thin aqua edge while typing, so the box shows on the black page
            var typing by remember { mutableStateOf(false) }
            Box(
                contentAlignment = Alignment.CenterStart,
                modifier =
                    Modifier
                        .fillMaxWidth()
                        .height(48.dp)
                        .background(BenflixColors.Panel, CalmSetup.Shape)
                        .border(
                            width = if (typing) 1.5.dp else 1.dp,
                            color = if (typing) CalmSetup.Aqua else Color.White.copy(alpha = .14f),
                            shape = CalmSetup.Shape,
                        ).padding(horizontal = 14.dp),
            ) {
                BasicTextField(
                    value = value,
                    onValueChange = onValue,
                    singleLine = true,
                    textStyle = TextStyle(fontFamily = BenflixFont, color = Color.White, fontSize = BenflixType.body),
                    cursorBrush = SolidColor(CalmSetup.Aqua),
                    visualTransformation = if (password) PasswordVisualTransformation() else VisualTransformation.None,
                    keyboardOptions =
                        KeyboardOptions(
                            capitalization = KeyboardCapitalization.None,
                            autoCorrectEnabled = false,
                            keyboardType = if (password) KeyboardType.Password else KeyboardType.Uri,
                            imeAction = ImeAction.Go,
                        ),
                    keyboardActions = KeyboardActions(onGo = { onDone() }),
                    modifier =
                        Modifier
                            .fillMaxWidth()
                            .focusRequester(focus)
                            .onFocusChanged { typing = it.isFocused }
                            .testTag(fieldTag),
                )
            }
        }
        if (error != null) {
            Text(
                text = error,
                color = CALM_PROBLEM,
                fontSize = BenflixType.small,
                textAlign = TextAlign.Center,
                modifier = Modifier.padding(top = 8.dp),
            )
        }
    }
    if (isTv) {
        SignInKeyboard(
            value = value,
            onValue = onValue,
            onDone = onDone,
            voice = !password,
            quickKeys = quickKeys,
            key = 40.dp,
            gap = 6.dp,
            keyHeight = 34.dp,
            modifier = Modifier.padding(top = 14.dp),
        )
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

/** The countdown on the nap page as a thin aqua line that shrinks (S7). [left] runs from 1 (full) to 0. */
@Composable
internal fun CalmDrainLine(
    left: Float,
    modifier: Modifier = Modifier,
) {
    val shown by animateFloatAsState(left.coerceIn(0f, 1f), tween(DRAIN_STEP_MS, easing = LinearEasing), label = "drain")
    val aqua = CalmSetup.Aqua
    Box(
        modifier
            .width(220.dp)
            .height(3.dp)
            .drawBehind {
                val r = CornerRadius(size.height / 2)
                drawRoundRect(CalmSetup.Track, cornerRadius = r)
                drawRoundRect(aqua, size = Size(size.width * shown, size.height), cornerRadius = r)
            },
    )
}

private const val SCAN_MS = 1400
private const val DRAIN_STEP_MS = 1000
private val CALM_PROBLEM = Color(0xFFFF8A6B)

/** DT11: a button that can't be pressed yet still shows where it is */
private val DISABLED_EDGE = Color(0xFF55575E)
private val DISABLED_WORDS = Color(0xFF8C8E95)
