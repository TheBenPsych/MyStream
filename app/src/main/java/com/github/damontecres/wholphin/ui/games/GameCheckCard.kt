package com.github.damontecres.wholphin.ui.games

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.tv.material3.Border
import androidx.tv.material3.ClickableSurfaceDefaults
import androidx.tv.material3.Text
import com.github.damontecres.wholphin.games.DevicePower
import com.github.damontecres.wholphin.games.GameCheckResult
import com.github.damontecres.wholphin.games.GameWords
import com.github.damontecres.wholphin.games.PowerNeed
import com.github.damontecres.wholphin.games.StreamFit
import com.github.damontecres.wholphin.services.GameCheckState
import com.github.damontecres.wholphin.ui.theme.BenflixColors
import com.github.damontecres.wholphin.ui.theme.BenflixShapes
import com.github.damontecres.wholphin.ui.theme.BenflixType
import com.github.damontecres.wholphin.ui.tryRequestFocus
import com.github.damontecres.wholphin.ui.util.RemoteScrollColumn
import com.github.damontecres.wholphin.ui.util.Surface
import com.github.damontecres.wholphin.ui.util.rememberRemoteScroll

/*
 * The game check (Games: Download or Stream, piece 2; design batch 1 part 3, approved 2026-12-15): one card on
 * Games > Consoles with the answer in a word, and a small page with what it looked at. Plain words, no numbers to
 * understand; the numbers go to the Server page. The measuring is in services/GameCheck.kt.
 */

private fun StreamFit.color(): Color =
    when (this) {
        StreamFit.GOOD -> BenflixColors.Ok
        StreamFit.OK -> BenflixColors.Check
        StreamFit.BAD -> BenflixColors.Problem
    }

@Composable
internal fun GameCheckCard(
    state: GameCheckState,
    power: DevicePower,
    onCheck: () -> Unit,
) {
    var open by remember { mutableStateOf(false) }
    val result = state.result
    val shape = BenflixShapes.Card
    Surface(
        onClick = {
            open = true
            if (result == null) onCheck()
        },
        shape = ClickableSurfaceDefaults.shape(shape),
        scale = ClickableSurfaceDefaults.scale(focusedScale = 1f),
        border = ClickableSurfaceDefaults.border(focusedBorder = Border(BorderStroke(3.dp, BenflixColors.Focus), shape = shape)),
        colors =
            ClickableSurfaceDefaults.colors(
                containerColor = BenflixColors.Panel,
                focusedContainerColor = BenflixColors.PanelHigh,
            ),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(
            verticalArrangement = Arrangement.spacedBy(4.dp),
            modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                if (result != null && !state.running) Dot(result.fit.color())
                Text(
                    text =
                        when {
                            state.running -> "Game check: checking..."
                            result == null -> "Game check"
                            else -> "Game check: ${GameWords.fitWord(result)}"
                        },
                    fontSize = BenflixType.body,
                    fontWeight = FontWeight.Medium,
                    color = BenflixColors.Text,
                )
            }
            Text(
                text =
                    when {
                        state.running -> state.now
                        result == null -> state.problem ?: "See how well big games will stream here. Takes about ten seconds."
                        else -> "Streaming big games: ${GameWords.checkLine(result)}"
                    },
                fontSize = BenflixType.small,
                color = BenflixColors.Soft,
            )
        }
    }
    if (open) {
        GameCheckPage(state, power, onCheck) { open = false }
    }
}

@Composable
private fun Dot(color: Color) {
    Box(Modifier.size(10.dp).background(color, BenflixShapes.Round))
}

@Composable
private fun GameCheckPage(
    state: GameCheckState,
    power: DevicePower,
    onCheck: () -> Unit,
    onDismiss: () -> Unit,
) {
    val focus = remember { FocusRequester() }
    com.github.damontecres.wholphin.ui.touch.Dialog(onDismissRequest = onDismiss) {
        LaunchedEffect(Unit) { focus.tryRequestFocus() }
        RemoteScrollColumn(
            state = rememberRemoteScroll(closedTop = true),
            spacing = 12.dp,
            modifier =
                Modifier
                    .widthIn(max = 460.dp)
                    .heightIn(max = 500.dp)
                    .background(BenflixColors.Panel, BenflixShapes.Panel)
                    .padding(24.dp),
        ) {
            Text("Game check", fontSize = BenflixType.rowName, fontWeight = FontWeight.SemiBold, color = BenflixColors.Text)
            val result = state.result
            when {
                state.running -> {
                    Part("Checking", state.now, "This takes about ten seconds.", null)
                }

                state.problem != null -> {
                    Part("Couldn't check", state.problem, null, StreamFit.BAD)
                }

                result != null -> {
                    Results(result)
                }
            }
            Part(
                "Playing downloaded games",
                powerWords(power),
                if (power.fit(PowerNeed.HEAVY) == DevicePower.Fit.GOOD) null else "Bigger games will stream instead.",
                null,
            )
            ChoiceButton("Done", "Close this", Modifier.focusRequester(focus), onDismiss)
            ChoiceButton("Check again", "After moving closer to the Wi-Fi box, or plugging in a cable") { onCheck() }
        }
    }
}

@Composable
private fun Results(result: GameCheckResult) {
    if (!result.away) {
        Part(
            "Connection",
            when (maxOf(result.speedFit, result.steadyFit)) {
                StreamFit.GOOD -> "Strong and steady"
                StreamFit.OK -> if (result.speedFit == StreamFit.GOOD) "Fast, with a stutter now and then" else "Fine for a lighter picture"
                StreamFit.BAD -> if (result.speedFit == StreamFit.BAD) "Too slow" else "Keeps stopping"
            },
            null,
            maxOf(result.speedFit, result.steadyFit),
        )
        if (result.decodeMs >= 0) {
            Part(
                "Button delay",
                when (result.delayFit) {
                    StreamFit.GOOD -> "Low"
                    StreamFit.OK -> "A little"
                    StreamFit.BAD -> "Too much"
                },
                when (result.delayFit) {
                    StreamFit.GOOD -> null
                    StreamFit.OK -> "Fine for adventure, racing and role-playing games. Fighting, music and shooting games may feel late."
                    StreamFit.BAD -> "Streamed games would feel slow to answer the buttons."
                },
                result.delayFit,
            )
        } else if (result.speedFit != StreamFit.BAD) {
            Part("Button delay", "Not measured yet", "Your Glowfin server is still getting its test ready. Check again later.", null)
        }
    }
    Part("Streaming big games", GameWords.fitWord(result), GameWords.checkLine(result) + " Streaming is coming soon.", result.fit)
}

private fun powerWords(power: DevicePower): String =
    when {
        power.fit(PowerNeed.HEAVY) == DevicePower.Fit.GOOD -> "Everything Glowfin can download"
        power.fit(PowerNeed.HEAVY) == DevicePower.Fit.MAY_BE_SLOW -> "Up to PlayStation 1. Nintendo 64 and DS may be slow."
        power.fit(PowerNeed.MEDIUM) == DevicePower.Fit.TOO_MUCH -> "Small games only"
        else -> "Up to PlayStation 1"
    }

@Composable
private fun Part(
    label: String,
    answer: String,
    more: String?,
    fit: StreamFit?,
) {
    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
        Text(label, fontSize = BenflixType.small, color = BenflixColors.Muted)
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            if (fit != null) Dot(fit.color())
            Text(answer, fontSize = BenflixType.body, fontWeight = FontWeight.Medium, color = BenflixColors.Text)
        }
        if (more != null) Text(more, fontSize = BenflixType.small, color = BenflixColors.Soft)
    }
}
