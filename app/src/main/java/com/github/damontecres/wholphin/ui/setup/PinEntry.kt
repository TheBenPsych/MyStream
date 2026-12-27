package com.github.damontecres.wholphin.ui.setup

import androidx.annotation.StringRes
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.focusable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.DialogProperties
import androidx.tv.material3.MaterialTheme
import androidx.tv.material3.Text
import com.github.damontecres.wholphin.R
import com.github.damontecres.wholphin.services.KidsMode
import com.github.damontecres.wholphin.ui.FontAwesome
import com.github.damontecres.wholphin.ui.playback.isEnterKey
import com.github.damontecres.wholphin.ui.theme.BenflixColors
import com.github.damontecres.wholphin.ui.theme.BenflixShapes
import com.github.damontecres.wholphin.ui.theme.Glowfin
import com.github.damontecres.wholphin.ui.theme.GlowfinTheme
import com.github.damontecres.wholphin.ui.theme.QuietLook
import com.github.damontecres.wholphin.ui.touch.Dialog
import com.github.damontecres.wholphin.ui.touch.rememberIsTv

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
                    val press = pinPress(it.key)
                    if (press == null || it.type != KeyEventType.KeyUp) return@onKeyEvent false
                    enter(input + press)
                    true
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
            else -> QuietLook.Raised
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
                    else -> Color.White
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
                                    Modifier.border(2.dp, QuietLook.Rule, CircleShape)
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

/**
 * Someone's PIN (Ben 2026-12-27): their picture, and dots that fill as you press. Leaving Kids first asks for a grown-up,
 * with "Stay in Kids" right there.
 */
@Composable
internal fun PinEntryDialog(
    who: JellyfinUserAndImage,
    onDismissRequest: () -> Unit,
    onTextChange: (String) -> Unit,
    /** The button under the dots: getting in without the PIN, or going back */
    otherWay: String,
    onOtherWay: () -> Unit,
    otherWayNote: String? = null,
    leavingKids: Boolean = false,
    onStayInKids: () -> Unit = onDismissRequest,
    /** The PIN that opens it, so a wrong one can say so */
    pin: String? = null,
) {
    AvatarChoices.init(LocalContext.current)
    var asking by remember { mutableStateOf(leavingKids) }
    val name = who.user.name?.ifBlank { null } ?: "a grown-up"
    val backdrop = if (asking) ProfilePicture.KIDS.backdrop else ProfilePicture.shown(who.user.id, who.user.name).backdrop
    Dialog(
        onDismissRequest = onDismissRequest,
        properties = DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false),
    ) {
        QuietPage(QuietLook.page(backdrop)) {
            if (asking) {
                PictureAndWords(
                    picture = { ProfilePictureImage(ProfilePicture.KIDS, contentDescription = null, modifier = it.clip(CircleShape)) },
                ) {
                    LeavingKids(name, onPin = { asking = false }, onStay = onStayInKids)
                }
            } else {
                PictureAndWords(
                    picture = { UserIconCardImage(id = who.user.id, name = who.user.name, imageUrl = who.imageUrl, modifier = it) },
                ) {
                    PinEntry(name, pin, onTextChange, otherWay, otherWayNote, onOtherWay)
                }
            }
        }
    }
}

/** A big picture at the left and the words beside it; on a phone the words are under a smaller one */
@Composable
private fun BoxScope.PictureAndWords(
    picture: @Composable (Modifier) -> Unit,
    words: @Composable ColumnScope.() -> Unit,
) {
    if (rememberIsTv()) {
        Row(horizontalArrangement = Arrangement.spacedBy(50.dp), modifier = Modifier.padding(start = QUIET_SIDE, top = 132.dp)) {
            picture(Modifier.size(210.dp))
            Column(Modifier.padding(top = 10.dp), content = words)
        }
    } else {
        Column(Modifier.align(Alignment.TopCenter).quietPhoneColumn()) {
            picture(Modifier.padding(bottom = 18.dp).size(96.dp))
            words()
        }
    }
}

@Composable
private fun LeavingKids(
    name: String,
    onPin: () -> Unit,
    onStay: () -> Unit,
) {
    val first = remember { FocusRequester() }
    val isTv = rememberIsTv()
    LaunchedEffect(Unit) { if (isTv) first.requestFocusWhenReady() }
    QuietHeadline("Leaving ${KidsMode.displayName}\nfor $name")
    QuietLine("Ask a grown-up to enter their PIN.", Modifier.padding(top = 12.dp, bottom = 28.dp))
    val buttons: @Composable () -> Unit = {
        QuietButton("Enter PIN", Modifier.focusRequester(first), main = true, onClick = onPin)
        QuietButton("Stay in ${KidsMode.displayName}", onClick = onStay)
    }
    if (isTv) {
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) { buttons() }
    } else {
        Column(verticalArrangement = Arrangement.spacedBy(12.dp)) { buttons() }
    }
}

@Composable
private fun ColumnScope.PinEntry(
    name: String,
    pin: String?,
    onTextChange: (String) -> Unit,
    otherWay: String,
    otherWayNote: String?,
    onOtherWay: () -> Unit,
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
    val keys = remember { FocusRequester() }
    LaunchedEffect(Unit) { keys.requestFocusWhenReady() }
    QuietHeadline("$name's PIN")
    Row(horizontalArrangement = Arrangement.spacedBy(18.dp), modifier = Modifier.padding(start = 4.dp, top = 22.dp)) {
        repeat(maxOf(LEAST_DOTS, input.length)) { at ->
            Box(
                Modifier
                    .size(22.dp)
                    .then(
                        if (at < input.length) {
                            Modifier.background(Glowfin.Aqua, CircleShape)
                        } else {
                            Modifier.border(2.dp, QuietLook.Quiet, CircleShape)
                        },
                    ),
            )
        }
    }
    QuietLine(
        text =
            when {
                wrong -> "That PIN isn't right. Try again."
                input.isNotEmpty() && isTv -> "Pressed the wrong one? Press Back to take it off."
                isTv -> "Press the numbers or arrows on the remote."
                else -> " "
            },
        modifier = Modifier.padding(top = 22.dp),
        color = if (wrong) QuietLook.Words else QuietLook.Soft,
    )
    if (!isTv) {
        // Phones have no remote, so the PIN is typed on these buttons
        PhonePinPad(
            onKey = { key -> enter(if (key == null) input.dropLast(1) else input + key) },
            onConfirm = null,
            modifier = Modifier.align(Alignment.CenterHorizontally),
        )
    }
    // The remote's presses land on this button (it has the focus), which turns them into the PIN
    QuietButton(
        label = otherWay,
        modifier =
            Modifier
                .padding(top = 26.dp)
                .focusRequester(keys)
                .onKeyEvent { event ->
                    if (isPinDeleteKey(event)) {
                        // Benflix: Back takes off the last press (and closes when nothing is entered)
                        if (input.isEmpty()) return@onKeyEvent false
                        if (event.type == KeyEventType.KeyUp) enter(input.dropLast(1))
                        return@onKeyEvent true
                    }
                    val press = pinPress(event.key)
                    if (press == null || event.type != KeyEventType.KeyUp) return@onKeyEvent false
                    enter(input + press)
                    true
                },
        onClick = onOtherWay,
    )
    if (otherWayNote != null) QuietLine(otherWayNote, Modifier.padding(top = 10.dp), color = QuietLook.Quiet)
}

/** What a press on the remote adds to a PIN: a number, or an arrow's letter. Null for every other button. */
private fun pinPress(key: Key): String? =
    when (key) {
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
        else -> null
    }

private const val LEAST_DOTS = 4
