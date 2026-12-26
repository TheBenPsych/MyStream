package com.github.damontecres.wholphin.ui.setup

import androidx.annotation.StringRes
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.focusable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.tv.material3.MaterialTheme
import androidx.tv.material3.Text
import com.github.damontecres.wholphin.R
import com.github.damontecres.wholphin.services.KidsMode
import com.github.damontecres.wholphin.ui.FontAwesome
import com.github.damontecres.wholphin.ui.PreviewTvSpec
import com.github.damontecres.wholphin.ui.components.BasicDialog
import com.github.damontecres.wholphin.ui.components.TextButton
import com.github.damontecres.wholphin.ui.playback.isEnterKey
import com.github.damontecres.wholphin.ui.theme.BenflixColors
import com.github.damontecres.wholphin.ui.theme.BenflixShapes
import com.github.damontecres.wholphin.ui.theme.BenflixType
import com.github.damontecres.wholphin.ui.theme.GlowfinTheme
import com.github.damontecres.wholphin.ui.theme.WholphinTheme
import com.github.damontecres.wholphin.ui.touch.rememberIsTv
import com.github.damontecres.wholphin.ui.tryRequestFocus

@Composable
fun PinEntry(
    onTextChange: (String) -> Unit,
    onClickServerAuth: () -> Unit,
    modifier: Modifier = Modifier,
    heading: String? = null,
    /** The PIN that opens it, so a wrong one can say so */
    pin: String? = null,
) {
    var input by remember { mutableStateOf("") }
    var wrong by remember { mutableStateOf(false) }
    // Easier to use 15 (Ben 2026-12-26): a wrong PIN used to do nothing at all, and the dots just piled up
    val enter: (String) -> Unit = { typed ->
        onTextChange.invoke(typed)
        wrong = isWrongPin(typed, pin)
        input = if (wrong) "" else typed
    }
    val isTv = rememberIsTv()
    val calm = GlowfinTheme.calm
    val keys =
        remember {
            androidx.compose.ui.focus
                .FocusRequester()
        }
    if (calm) androidx.compose.runtime.LaunchedEffect(Unit) { keys.tryRequestFocus() }
    Column(
        verticalArrangement = Arrangement.spacedBy(if (calm) 14.dp else 8.dp),
        modifier = modifier,
    ) {
        if (heading != null) {
            // Leaving Kids for a grown-up with a PIN: say what's happening (kd-p-leave)
            Text(
                text = heading,
                fontSize = BenflixType.tag,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.align(Alignment.CenterHorizontally),
            )
        }
        Text(
            text = stringResource(R.string.enter_pin),
            style = if (calm) MaterialTheme.typography.headlineMedium else MaterialTheme.typography.headlineLarge,
            fontWeight = if (calm) FontWeight.SemiBold else null,
            color = MaterialTheme.colorScheme.onSurface,
            modifier = Modifier.align(Alignment.CenterHorizontally),
        )
        if (isTv) PinArrowRow(Modifier.align(Alignment.CenterHorizontally))
        PinEntryDots(input.length, Modifier.align(Alignment.CenterHorizontally))
        PinNote(typed = input.isNotEmpty(), wrong = wrong, isTv = isTv, modifier = Modifier.align(Alignment.CenterHorizontally))
        if (!isTv) {
            // Phones have no remote, so the PIN is typed on these buttons
            PhonePinPad(
                onKey = { key ->
                    enter(if (key == null) input.dropLast(1) else input + key)
                },
                onConfirm = null,
                modifier = Modifier.align(Alignment.CenterHorizontally),
            )
        }

        // The remote's presses land on this button (it has the focus), which turns them into the PIN
        val pinKeys =
            Modifier
                .align(Alignment.CenterHorizontally)
                .focusRequester(keys)
                .onKeyEvent {
                    if (isPinDeleteKey(it)) {
                        // Benflix: Back takes off the last press (and closes when nothing is entered)
                        if (input.isEmpty()) return@onKeyEvent false
                        if (it.type == KeyEventType.KeyUp) {
                            enter(input.dropLast(1))
                        }
                        return@onKeyEvent true
                    }
                    if (it.type == KeyEventType.KeyUp) {
                        var str = input
                        str +=
                            when (it.key) {
                                Key.DirectionUp -> "U"
                                Key.DirectionRight -> "R"
                                Key.DirectionDown -> "D"
                                Key.DirectionLeft -> "L"
                                Key.Zero, Key.NumPad0 -> "0"
                                Key.One, Key.NumPad1 -> "1"
                                Key.Two, Key.NumPad2 -> "2"
                                Key.Three, Key.NumPad3 -> "3"
                                Key.Four, Key.NumPad4 -> "4"
                                Key.Five, Key.NumPad5 -> "5"
                                Key.Six, Key.NumPad6 -> "6"
                                Key.Seven, Key.NumPad7 -> "7"
                                Key.Eight, Key.NumPad8 -> "8"
                                Key.Nine, Key.NumPad9 -> "9"
                                else -> return@onKeyEvent false
                            }
                        enter(str)
                        return@onKeyEvent true
                    } else {
                        return@onKeyEvent false
                    }
                }
        if (calm) {
            // Calm (L5): a dark grey button, white when the remote is on it, with the note under it in grey
            CalmButton(label = stringResource(R.string.use_server_credentials), onClick = onClickServerAuth, modifier = pinKeys)
            Text(
                text = stringResource(R.string.will_remove_pin),
                fontSize = BenflixType.tag,
                color = BenflixColors.Muted,
                modifier = Modifier.align(Alignment.CenterHorizontally),
            )
        } else {
            TextButton(
                onClick = onClickServerAuth,
                modifier = pinKeys,
            ) {
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    Text(
                        text = stringResource(R.string.use_server_credentials),
                    )
                    Text(
                        text = stringResource(R.string.will_remove_pin),
                        fontSize = BenflixType.tag,
                    )
                }
            }
        }
    }
}

@Composable
fun PinEntryCreate(
    @StringRes title: Int,
    onTextChange: (String) -> Unit,
    onConfirm: ((String) -> Unit)?,
    modifier: Modifier = Modifier,
    /** Without [onConfirm]: the PIN being asked for, so a wrong one can say so */
    pin: String? = null,
) {
    var input by remember { mutableStateOf("") }
    var wrong by remember { mutableStateOf(false) }
    val enter: (String) -> Unit = { typed ->
        onTextChange.invoke(typed)
        wrong = isWrongPin(typed, pin)
        input = if (wrong) "" else typed
    }
    val isTv = rememberIsTv()

    // Benflix: the entered numbers are cleared after each try, so after "Incorrect" they can start again
    fun confirm() {
        val entered = input
        input = ""
        onTextChange.invoke(input)
        onConfirm?.invoke(entered)
    }
    Column(
        verticalArrangement = Arrangement.spacedBy(8.dp),
        modifier =
            modifier
                .onKeyEvent {
                    if (isEnterKey(it)) {
                        // Only once per press (not again when the button comes back up)
                        if (it.type == KeyEventType.KeyDown && it.nativeKeyEvent.repeatCount == 0) confirm()
                        return@onKeyEvent true
                    }
                    if (isPinDeleteKey(it)) {
                        // Benflix: Back takes off the last press (and closes when nothing is entered)
                        if (input.isEmpty()) return@onKeyEvent false
                        if (it.type == KeyEventType.KeyUp) {
                            enter(input.dropLast(1))
                        }
                        return@onKeyEvent true
                    }
                    if (it.type == KeyEventType.KeyUp) {
                        var str = input
                        str +=
                            when (it.key) {
                                Key.DirectionUp -> "U"
                                Key.DirectionRight -> "R"
                                Key.DirectionDown -> "D"
                                Key.DirectionLeft -> "L"
                                Key.Zero, Key.NumPad0 -> "0"
                                Key.One, Key.NumPad1 -> "1"
                                Key.Two, Key.NumPad2 -> "2"
                                Key.Three, Key.NumPad3 -> "3"
                                Key.Four, Key.NumPad4 -> "4"
                                Key.Five, Key.NumPad5 -> "5"
                                Key.Six, Key.NumPad6 -> "6"
                                Key.Seven, Key.NumPad7 -> "7"
                                Key.Eight, Key.NumPad8 -> "8"
                                Key.Nine, Key.NumPad9 -> "9"
                                else -> return@onKeyEvent false
                            }
                        enter(str)
                        return@onKeyEvent true
                    } else {
                        return@onKeyEvent false
                    }
                }.focusable(),
    ) {
        Text(
            text = stringResource(title),
            style = MaterialTheme.typography.headlineLarge,
            color = MaterialTheme.colorScheme.onSurface,
            modifier = Modifier.align(Alignment.CenterHorizontally),
        )
        if (isTv) PinArrowRow(Modifier.align(Alignment.CenterHorizontally))
        PinEntryDots(input.length, Modifier.align(Alignment.CenterHorizontally))
        PinNote(typed = input.isNotEmpty(), wrong = wrong, isTv = isTv, modifier = Modifier.align(Alignment.CenterHorizontally))
        if (!isTv) {
            // Phones have no remote, so the PIN is typed on these buttons
            PhonePinPad(
                onKey = { key ->
                    enter(if (key == null) input.dropLast(1) else input + key)
                },
                onConfirm = onConfirm?.let { { confirm() } },
                modifier = Modifier.align(Alignment.CenterHorizontally),
            )
        } else if (onConfirm != null) {
            Text(
                text = stringResource(R.string.press_enter_to_confirm),
                style = MaterialTheme.typography.headlineSmall,
                color = MaterialTheme.colorScheme.onSurface,
                modifier = Modifier.align(Alignment.CenterHorizontally),
            )
        }
    }
}

/**
 * Benflix on phones: number buttons for the PIN, plus the four arrows so a PIN made with
 * the TV remote's arrows still works. [onKey] gets null for Delete.
 */
@Composable
private fun PhonePinPad(
    onKey: (String?) -> Unit,
    onConfirm: (() -> Unit)?,
    modifier: Modifier = Modifier,
) {
    val rows =
        listOf(
            listOf("1", "2", "3"),
            listOf("4", "5", "6"),
            listOf("7", "8", "9"),
            listOf("DEL", "0", if (onConfirm != null) "OK" else ""),
        )
    Column(
        verticalArrangement = Arrangement.spacedBy(8.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = modifier.padding(top = 8.dp),
    ) {
        rows.forEach { row ->
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                row.forEach { key ->
                    when (key) {
                        "" -> Box(Modifier.size(PAD_KEY))
                        "DEL" -> PadKey(label = "Delete", small = true) { onKey(null) }
                        "OK" -> PadKey(label = "OK", small = true, highlight = true) { onConfirm?.invoke() }
                        else -> PadKey(label = key) { onKey(key) }
                    }
                }
            }
        }
        // The TV remote's arrows, for a PIN that was made on the TV
        Row(
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            modifier = Modifier.padding(top = 4.dp),
        ) {
            listOf(
                R.string.fa_arrow_left_long to "L",
                R.string.fa_arrow_up_long to "U",
                R.string.fa_arrow_right_long to "R",
                R.string.fa_arrow_down_long to "D",
            ).forEach { (icon, key) ->
                PadKey(label = stringResource(icon), small = true, icon = true, size = PAD_ARROW) { onKey(key) }
            }
        }
    }
}

@Composable
private fun PadKey(
    label: String,
    small: Boolean = false,
    highlight: Boolean = false,
    icon: Boolean = false,
    size: androidx.compose.ui.unit.Dp = PAD_KEY,
    onClick: () -> Unit,
) {
    // Calm (L5): numbers are plain grey on a very dark circle, Delete and the arrows dark grey, OK white
    val calm = GlowfinTheme.calm
    val back =
        when {
            !calm -> if (highlight) MaterialTheme.colorScheme.primary else Color.White.copy(alpha = 0.12f)
            highlight -> Color.White
            small -> BenflixColors.Raised
            else -> BenflixColors.Panel
        }
    Box(
        contentAlignment = Alignment.Center,
        modifier =
            Modifier
                .size(size)
                .clip(BenflixShapes.Pill)
                .background(back)
                .clickable(onClick = onClick),
    ) {
        Text(
            text = label,
            fontSize = if (small) 16.sp else 26.sp,
            fontWeight = if (calm) FontWeight.Medium else FontWeight.SemiBold,
            fontFamily = if (icon) FontAwesome else null,
            color =
                when {
                    !calm -> if (highlight) MaterialTheme.colorScheme.onPrimary else Color.White
                    highlight -> Color.Black
                    small -> Color.White
                    else -> CalmSetup.KeyWords
                },
        )
    }
}

/** Back on the remote (or Backspace / Delete on a keyboard) takes off the last press */
private fun isPinDeleteKey(event: androidx.compose.ui.input.key.KeyEvent): Boolean =
    event.key == Key.Back || event.key == Key.Backspace || event.key == Key.Delete

/** As many presses as the PIN has, and not the PIN. [pin] null = not known here, so nothing is said. */
internal fun isWrongPin(
    typed: String,
    pin: String?,
): Boolean = !pin.isNullOrEmpty() && typed.length >= pin.length && typed != pin

/** Under the dots: that the PIN was wrong, or on TV that Back takes off the last press (its room is kept, so nothing jumps) */
@Composable
private fun PinNote(
    typed: Boolean,
    wrong: Boolean,
    isTv: Boolean,
    modifier: Modifier = Modifier,
) {
    Text(
        text =
            when {
                wrong -> "That PIN isn't right. Try again."
                typed && isTv -> "Pressed the wrong one? Press Back to take it off"
                else -> " "
            },
        style = MaterialTheme.typography.bodyMedium,
        color = if (wrong) BenflixColors.Problem else MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = modifier,
    )
}

private val PAD_KEY = 64.dp
private val PAD_ARROW = 48.dp

@Composable
fun PinArrowRow(modifier: Modifier = Modifier) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        modifier = modifier,
    ) {
        val arrows =
            listOf(R.string.fa_arrow_left_long, R.string.fa_arrow_up_long, R.string.fa_arrow_right_long, R.string.fa_arrow_down_long)
        val calm = GlowfinTheme.calm
        arrows.forEach {
            Text(
                text = stringResource(it),
                color = if (calm) BenflixColors.Soft else MaterialTheme.colorScheme.onSurface,
                style = MaterialTheme.typography.headlineSmall,
                fontFamily = FontAwesome,
            )
        }
        Text(
            text = stringResource(R.string.pin_digits_hint),
            color = if (calm) BenflixColors.Soft else MaterialTheme.colorScheme.onSurface,
            style = if (calm) MaterialTheme.typography.titleMedium else MaterialTheme.typography.headlineSmall,
            fontWeight = if (calm) FontWeight.Normal else FontWeight.SemiBold,
        )
    }
}

@Composable
fun PinEntryDots(
    count: Int,
    modifier: Modifier = Modifier,
) {
    if (GlowfinTheme.calm) {
        // Calm (L5): at least four dots that fill aqua as you type, so you can count the presses
        Row(
            horizontalArrangement = Arrangement.spacedBy(16.dp),
            verticalAlignment = Alignment.CenterVertically,
            modifier = modifier.defaultMinSize(minHeight = 40.dp),
        ) {
            repeat(maxOf(4, count)) { i ->
                Box(
                    modifier =
                        Modifier
                            .size(14.dp)
                            .clip(CircleShape)
                            .then(
                                if (i < count) {
                                    Modifier.background(CalmSetup.Aqua)
                                } else {
                                    Modifier.border(2.dp, CalmSetup.OffWords, CircleShape)
                                },
                            ),
                )
            }
        }
        return
    }
    Row(
        horizontalArrangement = Arrangement.spacedBy(2.dp),
        modifier =
            modifier
                .defaultMinSize(minWidth = 180.dp, minHeight = 40.dp)
                .background(
                    MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.8f),
                    shape = CircleShape,
                ).padding(vertical = 16.dp),
    ) {
        repeat(count) {
            Box(
                modifier =
                    Modifier
                        .padding(horizontal = 8.dp)
                        .clip(CircleShape)
                        .background(MaterialTheme.colorScheme.onSurface.copy(alpha = 1f))
                        .size(8.dp),
            )
        }
    }
}

@Composable
fun PinEntryDialog(
    onDismissRequest: () -> Unit,
    onTextChange: (String) -> Unit,
    onClickServerAuth: () -> Unit,
    heading: String? = null,
    /** Whose PIN it is (their picture shows above it on the calm look) */
    who: JellyfinUserAndImage? = null,
    /** Kids is on: the calm look first shows the Leaving Kids page */
    leavingKids: Boolean = false,
    onStayInKids: () -> Unit = onDismissRequest,
    /** The PIN that opens it, so a wrong one can say so */
    pin: String? = null,
) {
    if (GlowfinTheme.calm) {
        CalmPinScreen(onDismissRequest, onTextChange, onClickServerAuth, who, leavingKids, onStayInKids, pin)
        return
    }
    // Benflix: the shared side panel on TV, a sheet on phones
    BasicDialog(
        onDismissRequest = onDismissRequest,
    ) {
        PinEntry(
            onTextChange = onTextChange,
            onClickServerAuth = onClickServerAuth,
            modifier = Modifier.padding(16.dp),
            heading = heading,
            pin = pin,
        )
    }
}

@PreviewTvSpec
@Composable
private fun PinEntryPreview() {
    WholphinTheme {
        PinEntry(
            onTextChange = {},
            onClickServerAuth = {},
            modifier = Modifier,
        )
    }
}

/**
 * Calm redesign batch 3 (L5, L8): the PIN on a plain black page with your picture above it so you know whose PIN
 * it is. Leaving Kids first gets its own calm page with "Stay in Kids" right there.
 */
@Composable
private fun CalmPinScreen(
    onDismissRequest: () -> Unit,
    onTextChange: (String) -> Unit,
    onClickServerAuth: () -> Unit,
    who: JellyfinUserAndImage?,
    leavingKids: Boolean,
    onStayInKids: () -> Unit,
    pin: String?,
) {
    var asking by remember { mutableStateOf(leavingKids) }
    com.github.damontecres.wholphin.ui.touch.Dialog(
        onDismissRequest = onDismissRequest,
        properties =
            androidx.compose.ui.window.DialogProperties(
                usePlatformDefaultWidth = false,
                decorFitsSystemWindows = false,
            ),
    ) {
        Box(
            contentAlignment = Alignment.Center,
            modifier =
                Modifier
                    .fillMaxSize()
                    .background(BenflixColors.PlainPage),
        ) {
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(10.dp),
                modifier = Modifier.padding(24.dp),
            ) {
                if (asking) {
                    val enter =
                        remember {
                            androidx.compose.ui.focus
                                .FocusRequester()
                        }
                    androidx.compose.runtime.LaunchedEffect(Unit) { enter.tryRequestFocus() }
                    ProfilePictureImage(
                        picture = ProfilePicture.KIDS,
                        contentDescription = null,
                        modifier = Modifier.size(96.dp).clip(CircleShape),
                    )
                    Text(
                        text = "Leaving ${KidsMode.displayName} for ${who?.user?.name ?: "a grown-up"}",
                        style = MaterialTheme.typography.headlineMedium,
                        fontWeight = FontWeight.SemiBold,
                        color = Color.White,
                        textAlign = TextAlign.Center,
                        modifier = Modifier.padding(top = 12.dp),
                    )
                    Text(
                        text = "Ask a grown-up to enter their PIN",
                        fontSize = BenflixType.body,
                        color = BenflixColors.Soft,
                        textAlign = TextAlign.Center,
                    )
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                        modifier = Modifier.padding(top = 16.dp),
                    ) {
                        CalmButton(
                            label = "Enter PIN",
                            white = true,
                            hug = true,
                            modifier = Modifier.focusRequester(enter),
                        ) { asking = false }
                        CalmButton(label = "Stay in ${KidsMode.displayName}", hug = true, onClick = onStayInKids)
                    }
                } else {
                    if (who != null) {
                        UserIconCardImage(
                            id = who.user.id,
                            name = who.user.name,
                            imageUrl = who.imageUrl,
                            modifier = Modifier.size(72.dp),
                        )
                        Text(
                            text = who.user.name.orEmpty(),
                            fontSize = BenflixType.body,
                            color = BenflixColors.Soft,
                        )
                    }
                    PinEntry(
                        onTextChange = onTextChange,
                        onClickServerAuth = onClickServerAuth,
                        modifier = Modifier.padding(top = 8.dp),
                        pin = pin,
                    )
                }
            }
        }
    }
}
