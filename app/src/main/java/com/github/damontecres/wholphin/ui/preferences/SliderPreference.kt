package com.github.damontecres.wholphin.ui.preferences

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.interaction.FocusInteraction
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.tv.material3.Border
import androidx.tv.material3.ClickableSurfaceDefaults
import androidx.tv.material3.ProvideTextStyle
import androidx.tv.material3.Text
import com.github.damontecres.wholphin.preferences.AppSliderPreference
import com.github.damontecres.wholphin.ui.components.BoardAct
import com.github.damontecres.wholphin.ui.components.LocalBoardFoot
import com.github.damontecres.wholphin.ui.theme.BenflixColors
import com.github.damontecres.wholphin.ui.theme.BenflixShapes
import com.github.damontecres.wholphin.ui.theme.BenflixType
import com.github.damontecres.wholphin.ui.touch.rememberIsTv
import com.github.damontecres.wholphin.ui.util.Surface

@Composable
fun SliderPreference(
    preference: AppSliderPreference<*>,
    title: String,
    summary: String?,
    value: Long,
    onChange: (Long) -> Unit,
    modifier: Modifier = Modifier,
    interactionSource: MutableInteractionSource = remember { MutableInteractionSource() },
    summaryBelow: Boolean = false,
    explain: String? = null,
    additionalSummary: @Composable (ColumnScope.() -> Unit)? = null,
) {
    if (LocalBoardFoot.current != null) {
        // Light Trails: minus and plus stand at the bottom of the TV's lists
        val step = preference.interval.coerceAtLeast(1)
        GlowfinSettingRow(
            title = title,
            value = summary ?: value.toString(),
            explain = explain,
            onClick = {},
            modifier = modifier,
            interactionSource = interactionSource,
            acts =
                listOf(
                    BoardAct("Less", stays = true) { onChange((value - step).coerceAtLeast(preference.min)) },
                    BoardAct("More", stays = true) { onChange((value + step).coerceAtMost(preference.max)) },
                ),
            choose = true,
        )
        return
    }
    if (calmKit && rememberIsTv()) {
        CalmStepRow(preference, title, summary, value, onChange, modifier, interactionSource, explain)
        return
    }
    // Glowfin: each of − and + has its own focus, so only the one you're on lights up.
    // The row tells the page (scrolling, sounds) it has focus whenever either button does.
    val minusSource = remember { MutableInteractionSource() }
    val plusSource = remember { MutableInteractionSource() }
    var rowFocused by remember { mutableStateOf(false) }
    var focusInteraction by remember { mutableStateOf<FocusInteraction.Focus?>(null) }
    val isTv = rememberIsTv()
    // The row stays dark with a thin aqua outline; the button you're on is the bright thing
    val shape = BenflixShapes.Panel

    Column(
        verticalArrangement = Arrangement.SpaceEvenly,
        modifier =
            modifier
                .onFocusChanged { state ->
                    if (state.hasFocus != rowFocused) {
                        rowFocused = state.hasFocus
                        if (state.hasFocus) {
                            val f = FocusInteraction.Focus()
                            focusInteraction = f
                            interactionSource.tryEmit(f)
                        } else {
                            focusInteraction?.let { interactionSource.tryEmit(FocusInteraction.Unfocus(it)) }
                            focusInteraction = null
                        }
                    }
                }.defaultMinSize(minHeight = 72.dp)
                .fillMaxWidth()
                .background(
                    if (rowFocused) Color.White.copy(alpha = .10f) else Color.Transparent,
                    shape = shape,
                ).then(
                    if (rowFocused) {
                        Modifier.border(2.dp, BenflixColors.Focus.copy(alpha = .6f), shape)
                    } else {
                        Modifier
                    },
                ).padding(PaddingValues(horizontal = 16.dp, vertical = 12.dp)),
    ) {
        PreferenceTitle(title, color = BenflixColors.Text)
        if (explain != null && (rowFocused || !isTv)) {
            Text(
                text = explain,
                color = BenflixColors.Muted,
                fontSize = BenflixType.small,
                maxLines = 3,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.padding(top = 2.dp),
            )
        }
        Spacer(Modifier.height(8.dp))

        ProvideTextStyle(PreferenceSummaryStyle.copy(color = BenflixColors.Text)) {
            additionalSummary?.invoke(this)
        }

        Row(
            horizontalArrangement = Arrangement.spacedBy(16.dp),
            verticalAlignment = Alignment.CenterVertically,
            modifier =
                Modifier
                    .fillMaxSize(),
        ) {
            // Benflix redesign: numbers are − value +, saved as soon as they change
            val step = preference.interval.coerceAtLeast(1)
            StepButton("−", enabled = value > preference.min, interactionSource = minusSource) {
                onChange((value - step).coerceAtLeast(preference.min))
            }
            // The value sits between − and + (or the plain number when there's no summary)
            if (!summaryBelow) {
                PreferenceSummary(
                    summary ?: value.toString(),
                    color = if (rowFocused) BenflixColors.Focus else BenflixColors.Text,
                )
            }
            StepButton("+", enabled = value < preference.max, interactionSource = plusSource) {
                onChange((value + step).coerceAtMost(preference.max))
            }
            Spacer(Modifier.weight(1f))
        }
        if (summaryBelow) {
            PreferenceSummary(summary, color = BenflixColors.Text)
        }
    }
}

@Composable
private fun StepButton(
    label: String,
    enabled: Boolean,
    interactionSource: MutableInteractionSource,
    onClick: () -> Unit,
) {
    val shape = CircleShape
    // Glowfin: the button you're on is solid aqua with a white ring and grows a little;
    // the other is a plain outline; one that can't go further fades out
    Surface(
        onClick = onClick,
        enabled = enabled,
        interactionSource = interactionSource,
        shape = ClickableSurfaceDefaults.shape(shape),
        colors =
            ClickableSurfaceDefaults.colors(
                containerColor = Color.Transparent,
                contentColor = BenflixColors.Text,
                focusedContainerColor = BenflixColors.Focus,
                focusedContentColor = BenflixColors.OnFocusFill,
                pressedContainerColor = BenflixColors.Focus,
                pressedContentColor = BenflixColors.OnFocusFill,
                disabledContainerColor = Color.Transparent,
                disabledContentColor = BenflixColors.Text.copy(alpha = .3f),
            ),
        border =
            ClickableSurfaceDefaults.border(
                border = Border(BorderStroke(2.dp, BenflixColors.Text.copy(alpha = .35f)), shape = shape),
                focusedBorder = Border(BorderStroke(3.dp, Color.White), shape = shape),
                disabledBorder = Border(BorderStroke(2.dp, BenflixColors.Text.copy(alpha = .12f)), shape = shape),
            ),
        scale = ClickableSurfaceDefaults.scale(focusedScale = 1.15f),
        modifier = Modifier.size(44.dp),
    ) {
        Text(
            text = label,
            fontSize = BenflixType.rowName,
            fontWeight = FontWeight.SemiBold,
            modifier = Modifier.align(Alignment.Center),
        )
    }
}

/**
 * Calm K4 + A5 (Ben 2026-12-02): on a TV a number setting is one plain row, "‹ value ›" on the right; Left and Right
 * change it (saved straight away) and the row the remote is on is white. Back still leaves (and opens the menu), and
 * a grey "Left and right change it · Back for the menu" line shows the first few times.
 */
@Composable
private fun CalmStepRow(
    preference: AppSliderPreference<*>,
    title: String,
    summary: String?,
    value: Long,
    onChange: (Long) -> Unit,
    modifier: Modifier,
    interactionSource: MutableInteractionSource,
    explain: String?,
) {
    val context = androidx.compose.ui.platform.LocalContext.current
    val step = preference.interval.coerceAtLeast(1)
    val focused by interactionSource.collectIsFocusedAsState()
    val showHint = remember { CalmStepHint.wanted(context) }
    LaunchedEffect(focused) { if (focused) CalmStepHint.seen(context) }
    val lower = value > preference.min
    val higher = value < preference.max
    val ink = if (focused) Color(0xFF0B0C12) else BenflixColors.Text
    val dim = if (focused) Color(0xFF4A4F57) else BenflixColors.Soft
    Surface(
        onClick = {},
        interactionSource = interactionSource,
        shape = ClickableSurfaceDefaults.shape(BenflixShapes.Card),
        colors =
            ClickableSurfaceDefaults.colors(
                containerColor = Color.Transparent,
                contentColor = ink,
                focusedContainerColor = Color.White,
                focusedContentColor = ink,
                pressedContainerColor = Color.White,
                pressedContentColor = ink,
            ),
        scale = ClickableSurfaceDefaults.scale(focusedScale = 1f),
        modifier =
            modifier
                .fillMaxWidth()
                .padding(vertical = 3.dp)
                .onPreviewKeyEvent { e ->
                    val left = e.key == androidx.compose.ui.input.key.Key.DirectionLeft
                    val right = e.key == androidx.compose.ui.input.key.Key.DirectionRight
                    if (!left && !right) return@onPreviewKeyEvent false
                    if (e.type == androidx.compose.ui.input.key.KeyEventType.KeyDown) {
                        if (left && lower) onChange((value - step).coerceAtLeast(preference.min))
                        if (right && higher) onChange((value + step).coerceAtMost(preference.max))
                    }
                    true
                },
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 10.dp),
        ) {
            Column(Modifier.weight(1f)) {
                Text(
                    title,
                    color = ink,
                    fontSize = BenflixType.body,
                    fontWeight = FontWeight.Medium,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
                val line =
                    listOfNotNull(
                        explain,
                        if (showHint) "Left and right change it · Back for the menu" else null,
                    ).joinToString(" · ").ifBlank { null }
                if (focused && line != null) {
                    Text(
                        line,
                        color = dim,
                        fontSize = BenflixType.small,
                        maxLines = 3,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.padding(top = 2.dp),
                    )
                }
            }
            Text(
                text = "‹",
                color = if (lower) ink else dim.copy(alpha = .35f),
                fontSize = BenflixType.rowName,
                modifier = Modifier.padding(start = 16.dp, end = 8.dp),
            )
            Text(
                text = summary ?: value.toString(),
                color = ink,
                fontSize = BenflixType.body,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.widthIn(max = 220.dp),
            )
            Text(
                text = "›",
                color = if (higher) ink else dim.copy(alpha = .35f),
                fontSize = BenflixType.rowName,
                modifier = Modifier.padding(start = 8.dp),
            )
        }
    }
}

/** Calm A5: the "Back for the menu" line shows the first few times a ‹ value › row is used */
private object CalmStepHint {
    private const val PREFS = "glowfin_calm_hints"
    private const val KEY = "step_rows_seen"
    private const val SHOW_TIMES = 3

    fun wanted(context: android.content.Context): Boolean =
        context.getSharedPreferences(PREFS, android.content.Context.MODE_PRIVATE).getInt(KEY, 0) < SHOW_TIMES

    fun seen(context: android.content.Context) {
        val p = context.getSharedPreferences(PREFS, android.content.Context.MODE_PRIVATE)
        p.edit().putInt(KEY, p.getInt(KEY, 0) + 1).apply()
    }
}
