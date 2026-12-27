package com.github.damontecres.wholphin.ui.setup

import android.content.ActivityNotFoundException
import android.content.Intent
import android.speech.RecognizerIntent
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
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
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.tv.material3.ClickableSurfaceDefaults
import androidx.tv.material3.Text
import com.github.damontecres.wholphin.ui.theme.BenflixFont
import com.github.damontecres.wholphin.ui.theme.BenflixShapes
import com.github.damontecres.wholphin.ui.theme.BenflixType
import com.github.damontecres.wholphin.ui.theme.Glowfin
import com.github.damontecres.wholphin.ui.theme.QuietLook
import com.github.damontecres.wholphin.ui.tryRequestFocus
import com.github.damontecres.wholphin.ui.util.Surface
import kotlinx.coroutines.delay
import timber.log.Timber

/*
 * Typing on these pages (Ben 2026-12-27). A TV has the same block of letters as Search, six wide at the left, with the
 * typed word big at the right. A phone has its own keyboard and one box.
 */

/** What is typed: it decides the keys under the letters */
internal enum class TypeKind { ADDRESS, NAME, PASSWORD }

private const val ACROSS = 6
private const val NUMBERS = "1234567890"
private const val LETTERS = "abcdefghijklmnopqrstuvwxyz"

/** Everything a password can have that is not a letter or a number, on the same 36 keys */
internal const val PASSWORD_SIGNS = "!@#$%^&*()-_=+[]{}\\|;:'\",.<>/?`~€£§°"

private enum class KeySet { SMALL, BIG, SIGNS }

private fun keysOf(set: KeySet): List<String> =
    when (set) {
        KeySet.SMALL -> LETTERS + NUMBERS
        KeySet.BIG -> LETTERS.uppercase() + NUMBERS
        KeySet.SIGNS -> PASSWORD_SIGNS
    }.map { it.toString() }

/**
 * A TV page that asks for one thing: the letters at the left, and at the right the [question], a [line] about it, the
 * typed word and its [buttons]. A real keyboard, or the keyboard in a phone's remote app, types straight in.
 */
@Composable
internal fun TypePage(
    kind: TypeKind,
    question: String,
    line: String,
    value: String,
    onValue: (String) -> Unit,
    /** A password is dots until Show it is pressed */
    hidden: Boolean,
    buttons: @Composable RowScope.() -> Unit,
    modifier: Modifier = Modifier,
    under: @Composable () -> Unit = {},
) {
    // Keys pressed quickly (a real keyboard) arrive before the page is drawn again, so each one builds on the last thing
    // typed and not on the word as last drawn
    val latest = remember { arrayOf(value) }
    if (latest[0] != value) latest[0] = value
    val type = { text: String ->
        latest[0] = text
        onValue(text)
    }
    Row(
        horizontalArrangement = Arrangement.spacedBy(WORDS_GAP),
        modifier =
            modifier
                .fillMaxSize()
                .padding(start = KEYS_START, end = QUIET_SIDE, top = KEYS_TOP)
                .onPreviewKeyEvent { event ->
                    // (arrows, OK and Back still move around as usual)
                    if (event.type != KeyEventType.KeyDown) return@onPreviewKeyEvent false
                    val native = event.nativeKeyEvent
                    when {
                        native.keyCode == android.view.KeyEvent.KEYCODE_DEL -> {
                            type(latest[0].dropLast(1))
                            true
                        }

                        native.unicodeChar > ' '.code && !native.isCtrlPressed && !native.isAltPressed -> {
                            type(latest[0] + native.unicodeChar.toChar())
                            true
                        }

                        native.keyCode == android.view.KeyEvent.KEYCODE_SPACE && kind != TypeKind.ADDRESS -> {
                            type(latest[0] + " ")
                            true
                        }

                        else -> {
                            false
                        }
                    }
                },
    ) {
        TypeKeys(kind, onAdd = { type(latest[0] + it) }, onDelete = { type(latest[0].dropLast(1)) }, onReplace = type)
        Column {
            Text(
                text = question,
                color = QuietLook.Words,
                fontSize = BenflixType.title,
                fontWeight = FontWeight.Light,
                maxLines = 1,
            )
            QuietLine(line, Modifier.padding(top = 5.dp).height(LINE_ROOM))
            TypedWord(value, hidden)
            Box(
                Modifier
                    .padding(top = 10.dp)
                    .fillMaxWidth()
                    .height(1.5.dp)
                    .background(QuietLook.Rule),
            )
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp), modifier = Modifier.padding(top = 22.dp), content = buttons)
            under()
        }
    }
}

@Composable
private fun TypedWord(
    value: String,
    hidden: Boolean,
) {
    // Dots, with the last letter showing for a moment so you can check it
    var showLast by remember { mutableStateOf(false) }
    LaunchedEffect(value) {
        showLast = hidden && value.isNotEmpty()
        delay(LAST_LETTER_MS)
        showLast = false
    }
    val shown = if (hidden) dotsFor(value, showLast) else value
    val size =
        when {
            shown.length <= WORD_FITS -> QuietLook.typed
            shown.length <= LONG_WORD_FITS -> QuietLook.typedLong
            else -> BenflixType.rowName
        }
    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.height(56.dp)) {
        Text(
            text = shown,
            color = QuietLook.Words,
            fontSize = size,
            fontWeight = FontWeight.Light,
            maxLines = 1,
            softWrap = false,
            modifier = Modifier.weight(1f, fill = false),
        )
        // (the caret doesn't blink, so nothing is drawn again and again on a slow TV)
        Box(Modifier.padding(start = 4.dp).size(width = 2.5.dp, height = 44.dp).background(Glowfin.Aqua))
    }
}

/** A password as dots, the last letter still readable when [showLast] */
internal fun dotsFor(
    value: String,
    showLast: Boolean,
): String = if (showLast && value.isNotEmpty()) "•".repeat(value.length - 1) + value.last() else "•".repeat(value.length)

@Composable
private fun TypeKeys(
    kind: TypeKind,
    onAdd: (String) -> Unit,
    onDelete: () -> Unit,
    onReplace: (String) -> Unit,
) {
    var set by remember { mutableStateOf(KeySet.SMALL) }
    val first = remember { FocusRequester() }
    LaunchedEffect(Unit) { first.requestFocusWhenReady() }
    val talk = if (kind == TypeKind.NAME) rememberTalk(onReplace) else null
    Column(verticalArrangement = Arrangement.spacedBy(3.dp), modifier = Modifier.width(KEYS_WIDE)) {
        keysOf(set).chunked(ACROSS).forEachIndexed { row, keys ->
            Row(horizontalArrangement = Arrangement.spacedBy(3.dp), modifier = Modifier.fillMaxWidth().height(36.dp)) {
                keys.forEachIndexed { at, key ->
                    TypeKey(
                        // A name reads the same in big letters, like the letters in Search
                        label = if (kind == TypeKind.NAME) key.uppercase() else key,
                        onClick = { onAdd(key) },
                        modifier =
                            Modifier
                                .weight(1f)
                                .then(if (row == 0 && at == 0) Modifier.focusRequester(first) else Modifier),
                    )
                }
            }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.padding(top = 6.dp).height(36.dp)) {
            when (kind) {
                TypeKind.ADDRESS -> {
                    listOf(".", ":", "/", "-").forEach { TypeKey(it, { onAdd(it) }, raised = true) }
                }

                TypeKind.NAME -> {
                    TypeKey("Space", { onAdd(" ") }, raised = true)
                }

                TypeKind.PASSWORD -> {
                    TypeKey("abc", { set = KeySet.SMALL }, raised = true, side = CLOSE, picked = set == KeySet.SMALL)
                    TypeKey("ABC", { set = KeySet.BIG }, raised = true, side = CLOSE, picked = set == KeySet.BIG)
                    TypeKey("#@!", { set = KeySet.SIGNS }, raised = true, side = CLOSE, picked = set == KeySet.SIGNS)
                }
            }
            // (holding Delete clears all of it)
            TypeKey(
                "Delete",
                onDelete,
                raised = true,
                side =
                    if (kind ==
                        TypeKind.PASSWORD
                    ) {
                        CLOSE
                    } else {
                        ROOMY
                    },
                onLongClick = { onReplace("") },
            )
            if (talk != null) TypeKey("Talk", talk, raised = true)
        }
        if (kind == TypeKind.ADDRESS) {
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.padding(top = 3.dp).height(36.dp)) {
                listOf(".duckdns.org", ":8096").forEach { TypeKey(it, { onAdd(it) }, raised = true) }
            }
        }
    }
}

@Composable
private fun TypeKey(
    label: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    raised: Boolean = false,
    side: Dp = ROOMY,
    picked: Boolean = false,
    onLongClick: (() -> Unit)? = null,
) {
    Surface(
        onClick = onClick,
        onLongClick = onLongClick,
        shape = ClickableSurfaceDefaults.shape(BenflixShapes.Card),
        colors =
            ClickableSurfaceDefaults.colors(
                containerColor =
                    when {
                        picked -> QuietLook.Picked
                        raised -> QuietLook.Raised
                        else -> Color.Transparent
                    },
                contentColor = QuietLook.Words,
                focusedContainerColor = QuietLook.Words,
                focusedContentColor = QuietLook.Ink,
                pressedContainerColor = QuietLook.Words,
                pressedContentColor = QuietLook.Ink,
            ),
        scale = ClickableSurfaceDefaults.scale(focusedScale = 1f, pressedScale = 1f),
        modifier = modifier.fillMaxHeight(),
    ) {
        Box(
            contentAlignment = Alignment.Center,
            modifier = (if (raised) Modifier.padding(horizontal = side) else Modifier.fillMaxWidth()).fillMaxHeight(),
        ) {
            Text(
                text = label,
                fontSize = if (raised) BenflixType.menu else BenflixType.rowName,
                fontWeight = if (raised) FontWeight.Medium else FontWeight.Normal,
                maxLines = 1,
                softWrap = false,
            )
        }
    }
}

/** Saying it instead of typing it. Null when this TV can't turn speech into words. */
@Composable
private fun rememberTalk(onHeard: (String) -> Unit): (() -> Unit)? {
    val context = LocalContext.current
    val canTalk =
        remember { Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).resolveActivity(context.packageManager) != null }
    val launcher =
        rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) { result ->
            result.data
                ?.getStringArrayListExtra(RecognizerIntent.EXTRA_RESULTS)
                ?.firstOrNull()
                ?.trim()
                ?.takeIf { it.isNotEmpty() }
                ?.let(onHeard)
        }
    if (!canTalk) return null
    return {
        try {
            launcher.launch(
                Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH)
                    .putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM),
            )
        } catch (ex: ActivityNotFoundException) {
            Timber.w(ex, "No speech app")
        }
    }
}

/** A box on a phone, typed in with the phone's own keyboard. A password has Show at its end. */
@Composable
internal fun QuietField(
    label: String,
    value: String,
    onValue: (String) -> Unit,
    kind: TypeKind,
    focusFirst: Boolean,
    onDone: () -> Unit,
    tag: String,
    modifier: Modifier = Modifier,
) {
    val focus = remember { FocusRequester() }
    LaunchedEffect(focusFirst) { if (focusFirst) focus.tryRequestFocus() }
    var typing by remember { mutableStateOf(false) }
    var show by remember { mutableStateOf(false) }
    val password = kind == TypeKind.PASSWORD
    Column(modifier.fillMaxWidth()) {
        Text(
            text = label,
            color = QuietLook.Quiet,
            fontSize = BenflixType.body,
            modifier = Modifier.padding(start = 2.dp, bottom = 8.dp),
        )
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier =
                Modifier
                    .fillMaxWidth()
                    .height(58.dp)
                    .background(QuietLook.Raised, BenflixShapes.Card)
                    .then(if (typing) Modifier.border(2.dp, QuietLook.Words, BenflixShapes.Card) else Modifier)
                    .padding(start = 18.dp),
        ) {
            BasicTextField(
                value = value,
                onValueChange = onValue,
                singleLine = true,
                textStyle = TextStyle(fontFamily = BenflixFont, color = QuietLook.Words, fontSize = QuietLook.name),
                cursorBrush = SolidColor(Glowfin.Aqua),
                visualTransformation = if (password && !show) PasswordVisualTransformation() else VisualTransformation.None,
                keyboardOptions =
                    KeyboardOptions(
                        capitalization = KeyboardCapitalization.None,
                        autoCorrectEnabled = false,
                        keyboardType =
                            when (kind) {
                                TypeKind.ADDRESS -> KeyboardType.Uri
                                TypeKind.NAME -> KeyboardType.Text
                                TypeKind.PASSWORD -> KeyboardType.Password
                            },
                        imeAction = if (kind == TypeKind.NAME) ImeAction.Next else ImeAction.Go,
                    ),
                keyboardActions = KeyboardActions(onGo = { onDone() }, onNext = { onDone() }),
                modifier =
                    Modifier
                        .weight(1f)
                        .padding(end = 12.dp)
                        .focusRequester(focus)
                        .onFocusChanged { typing = it.isFocused }
                        .testTag(tag),
            )
            if (password) {
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier.fillMaxHeight().clickable { show = !show }.padding(horizontal = 18.dp),
                ) {
                    Text(if (show) "Hide" else "Show", color = QuietLook.Soft, fontSize = BenflixType.lead)
                }
            }
        }
    }
}

private val KEYS_START = 36.dp
private val KEYS_TOP = 84.dp
private val KEYS_WIDE = 246.dp

/** Beside the word on a raised key. A password has one key more in its row, so they sit closer. */
private val ROOMY = 13.dp
private val CLOSE = 9.dp
private val WORDS_GAP = 58.dp
private val LINE_ROOM = 58.dp

/** How many letters of each size stand beside the block */
private const val WORD_FITS = 21
private const val LONG_WORD_FITS = 34
private const val LAST_LETTER_MS = 1000L
