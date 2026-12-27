package com.github.damontecres.wholphin.ui.search

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.Composable
import androidx.compose.runtime.State
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.tv.material3.ClickableSurfaceDefaults
import androidx.tv.material3.Text
import com.github.damontecres.wholphin.ui.components.BenflixIcon
import com.github.damontecres.wholphin.ui.components.BenflixIconImage
import com.github.damontecres.wholphin.ui.theme.BenflixColors
import com.github.damontecres.wholphin.ui.theme.BenflixShapes
import com.github.damontecres.wholphin.ui.theme.BenflixType
import com.github.damontecres.wholphin.ui.theme.Glowfin
import com.github.damontecres.wholphin.ui.tryRequestFocus
import com.github.damontecres.wholphin.ui.util.Surface

/*
 * The letters of the TV's Search (Ben 2026-12-26): one block, six wide, that is always there, never moves and is always
 * fully bright. No letter is ever faded, hidden or taken away. A press changes the typed word and nothing in here.
 */

private const val ACROSS = 6
private val LETTERS_AND_NUMBERS = (('A'..'Z') + ('1'..'9') + '0').chunked(ACROSS)

private const val SPACE = 36
private const val DELETE = 37
private const val TALK = 38

/** Which key you are on, so coming back from the covers lands on it again */
internal class LetterKeysState {
    val keys = List(TALK + 1) { FocusRequester() }

    /** The A until another key was used */
    var last = 0

    fun focusLast(): Boolean = keys[last].tryRequestFocus()
}

/** [talk] is null when this TV can't listen; Space and Delete are wider then */
@Composable
internal fun LetterKeys(
    /** Reads the typed word only when a key is pressed, so typing doesn't draw the keys again */
    query: State<String>,
    onType: (String) -> Unit,
    talk: (() -> Unit)?,
    state: LetterKeysState,
    /** Right from the last key of a line */
    onRight: () -> Unit,
    /** True when there is something under the block to go down to */
    under: () -> Boolean,
    modifier: Modifier = Modifier,
) {
    val lastKey = if (talk != null) TALK else DELETE
    Column(
        verticalArrangement = Arrangement.spacedBy(KEY_GAP),
        modifier =
            modifier.width(LETTERS_WIDE).onPreviewKeyEvent { event ->
                if (event.type != KeyEventType.KeyDown) return@onPreviewKeyEvent false
                val at = state.last
                when (event.key) {
                    Key.DirectionRight -> {
                        val end = if (at < SPACE) at % ACROSS == ACROSS - 1 else at == lastKey
                        // (holding Right stops at the last letter)
                        if (end && event.nativeKeyEvent.repeatCount == 0) onRight()
                        end
                    }

                    Key.DirectionDown -> {
                        at >= SPACE && !under()
                    }

                    else -> {
                        false
                    }
                }
            },
    ) {
        LETTERS_AND_NUMBERS.forEachIndexed { line, letters ->
            Row(horizontalArrangement = Arrangement.spacedBy(KEY_GAP), modifier = Modifier.fillMaxWidth().height(LETTER_KEY)) {
                letters.forEachIndexed { place, letter ->
                    LetterKeyCap(
                        at = line * ACROSS + place,
                        state = state,
                        onClick = { onType(query.value + letter.lowercaseChar()) },
                    ) {
                        Text(text = letter.toString(), fontSize = BenflixType.rowName, maxLines = 1)
                    }
                }
            }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(KEY_GAP), modifier = Modifier.fillMaxWidth().height(LETTER_KEY)) {
            LetterKeyCap(
                at = SPACE,
                state = state,
                raised = true,
                onClick = { if (query.value.isNotEmpty() && !query.value.endsWith(" ")) onType(query.value + " ") },
            ) { KeyWord("Space") }
            LetterKeyCap(
                at = DELETE,
                state = state,
                raised = true,
                onClick = { onType(query.value.dropLast(1)) },
                // Holding Delete clears the word
                onLongClick = { onType("") },
            ) { KeyWord("Delete") }
            if (talk != null) {
                LetterKeyCap(at = TALK, state = state, raised = true, onClick = talk) { lit ->
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                        BenflixIconImage(BenflixIcon.MIC, if (lit) Glowfin.Ink else Glowfin.Text, 16.dp)
                        KeyWord("Talk")
                    }
                }
            }
        }
    }
}

@Composable
private fun KeyWord(text: String) = Text(text = text, fontSize = BenflixType.small, maxLines = 1, softWrap = false)

@Composable
private fun RowScope.LetterKeyCap(
    at: Int,
    state: LetterKeysState,
    onClick: () -> Unit,
    raised: Boolean = false,
    onLongClick: (() -> Unit)? = null,
    content: @Composable (lit: Boolean) -> Unit,
) {
    var lit by remember { mutableStateOf(false) }
    Surface(
        onClick = onClick,
        onLongClick = onLongClick,
        shape = ClickableSurfaceDefaults.shape(BenflixShapes.Card),
        colors =
            ClickableSurfaceDefaults.colors(
                containerColor = if (raised) KEY_RAISED else Color.Transparent,
                contentColor = Glowfin.Text,
                focusedContainerColor = Color.White,
                focusedContentColor = Glowfin.Ink,
                pressedContainerColor = Color.White,
                pressedContentColor = Glowfin.Ink,
            ),
        scale = ClickableSurfaceDefaults.scale(focusedScale = 1f, pressedScale = 1f),
        modifier =
            Modifier
                .weight(1f)
                .fillMaxHeight()
                .focusRequester(state.keys[at])
                .onFocusChanged {
                    lit = it.isFocused
                    if (it.isFocused) state.last = at
                },
    ) {
        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { content(lit) }
    }
}

/**
 * Up to three whole names for the typed letters, under the letters: what you typed in white, the rest in gray. OK takes
 * the name.
 */
@Composable
internal fun FinishedNames(
    names: List<String>,
    query: State<String>,
    onPick: (String) -> Unit,
    onRight: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val typed = query.value
    Column(
        modifier.width(LETTERS_WIDE).onPreviewKeyEvent { event ->
            val right = event.type == KeyEventType.KeyDown && event.key == Key.DirectionRight
            if (right && event.nativeKeyEvent.repeatCount == 0) onRight()
            right
        },
    ) {
        names.forEachIndexed { index, name ->
            var lit by remember { mutableStateOf(false) }
            Surface(
                onClick = { onPick(name) },
                shape = ClickableSurfaceDefaults.shape(BenflixShapes.Card),
                colors =
                    ClickableSurfaceDefaults.colors(
                        containerColor = Color.Transparent,
                        contentColor = Glowfin.Text,
                        focusedContainerColor = Color.White,
                        focusedContentColor = Glowfin.Ink,
                        pressedContainerColor = Color.White,
                        pressedContentColor = Glowfin.Ink,
                    ),
                scale = ClickableSurfaceDefaults.scale(focusedScale = 1f, pressedScale = 1f),
                modifier =
                    Modifier
                        .fillMaxWidth()
                        .height(NAME_TALL)
                        // (Down from the last name has nowhere to go; it must not jump to the covers)
                        .onPreviewKeyEvent {
                            index == names.lastIndex && it.type == KeyEventType.KeyDown && it.key == Key.DirectionDown
                        }.onFocusChanged { lit = it.isFocused },
            ) {
                Box(Modifier.fillMaxSize(), contentAlignment = Alignment.CenterStart) {
                    val long = name.length > LONG_NAME
                    Text(
                        text = remember(name, typed, lit) { withTypedWhite(name, typed, lit) },
                        fontSize = if (long) BenflixType.small else BenflixType.body,
                        lineHeight = if (long) 16.sp else 20.sp,
                        fontWeight = FontWeight.Normal,
                        maxLines = 2,
                        modifier = Modifier.padding(horizontal = 8.dp),
                    )
                }
            }
        }
    }
}

internal val LETTERS_WIDE = 228.dp
private val LETTER_KEY = 36.dp
private val KEY_GAP = 3.dp
internal val NAME_TALL = 35.dp
private val KEY_RAISED: Color get() = BenflixColors.Text.copy(alpha = .09f)
private const val LONG_NAME = 24
