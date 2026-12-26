package com.github.damontecres.wholphin.ui.main

import android.content.Context
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.DialogProperties
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import androidx.tv.material3.ButtonDefaults
import androidx.tv.material3.Text
import com.github.damontecres.wholphin.R
import com.github.damontecres.wholphin.data.ServerRepository
import com.github.damontecres.wholphin.services.BenflixBedtime
import com.github.damontecres.wholphin.services.BenflixParentPin
import com.github.damontecres.wholphin.services.BenflixScreenTime
import com.github.damontecres.wholphin.services.KidsMode
import com.github.damontecres.wholphin.ui.components.BasicDialog
import com.github.damontecres.wholphin.ui.components.BenflixPopups
import com.github.damontecres.wholphin.ui.components.popupTurn
import com.github.damontecres.wholphin.ui.nav.Destination
import com.github.damontecres.wholphin.ui.setup.PinEntryCreate
import com.github.damontecres.wholphin.ui.theme.BenflixMotion
import com.github.damontecres.wholphin.ui.theme.BenflixShapes
import com.github.damontecres.wholphin.ui.theme.BenflixType
import com.github.damontecres.wholphin.ui.theme.Button
import com.github.damontecres.wholphin.ui.theme.KidsLook
import com.github.damontecres.wholphin.ui.touch.Dialog
import com.github.damontecres.wholphin.util.WholphinDispatchers
import com.github.damontecres.wholphin.util.launch
import com.github.damontecres.wholphin.util.rememberCoroutineScope
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.withContext
import org.jellyfin.sdk.api.client.ApiClient
import org.jellyfin.sdk.api.client.extensions.imageApi
import org.jellyfin.sdk.model.api.ImageType
import timber.log.Timber
import java.util.UUID
import javax.inject.Inject

@HiltViewModel
class BedtimeViewModel
    @Inject
    constructor(
        @param:ApplicationContext private val context: Context,
        private val serverRepository: ServerRepository,
        private val parentPin: BenflixParentPin,
        private val api: ApiClient,
    ) : ViewModel() {
        /** Poster picture for a show or movie in "What Kids watched" */
        fun posterUrl(itemId: String): String? =
            runCatching {
                api.imageApi.getItemImageUrl(
                    itemId = UUID.fromString(itemId),
                    imageType = ImageType.PRIMARY,
                    maxHeight = 300,
                )
            }.getOrNull()

        /** True when it's bedtime in Kids (and a parent PIN is set) */
        private val _locked = MutableStateFlow(false)
        val locked: StateFlow<Boolean> = _locked

        private val _hasPin = MutableStateFlow(false)
        val hasPin: StateFlow<Boolean> = _hasPin

        /** True when Kids has used up today's screen time (and a parent PIN is set) */
        private val _timeUp = MutableStateFlow(false)
        val timeUp: StateFlow<Boolean> = _timeUp

        private val _dailyMinutes = MutableStateFlow(0)
        val dailyMinutes: StateFlow<Int> = _dailyMinutes

        /** True while the "15 minutes until bedtime" note is showing */
        private val _windDown = MutableStateFlow(false)
        val windDown: StateFlow<Boolean> = _windDown

        init {
            BenflixScreenTime.load(context)
            BenflixBedtime.load(context)
            viewModelScope.launch {
                var lastUser: java.util.UUID? = null
                while (isActive) {
                    // Kids screen time: count the minutes Kids spends watching
                    BenflixScreenTime.tick(context, CHECK_EVERY_MS * 2)
                    _timeUp.value = BenflixScreenTime.lockedNow()
                    val userId = serverRepository.currentUser?.id
                    if (userId != null && userId != lastUser) {
                        lastUser = userId
                        refreshPin()
                    }
                    _locked.value = BenflixBedtime.lockedNow()
                    if (BenflixBedtime.windDownNow()) {
                        BenflixBedtime.windDownShownOn = java.time.LocalDate.now()
                        launch {
                            _windDown.value = true
                            delay(WIND_DOWN_SHOW_MS)
                            _windDown.value = false
                        }
                    }
                    delay(CHECK_EVERY_MS)
                }
            }
        }

        fun refreshPin() {
            val userId = serverRepository.currentUser?.id ?: return
            viewModelScope.launch(WholphinDispatchers.IO) {
                val state = parentPin.pinState(userId)
                val has = state == true
                BenflixBedtime.pinSet = has
                // Couldn't read it: keep what we knew, so Parental controls doesn't think there's no PIN
                if (state != null) _hasPin.value = has
                _locked.value = BenflixBedtime.lockedNow()
                val minutes = parentPin.kidsDailyMinutes(userId)
                BenflixScreenTime.limitMinutes = minutes
                _dailyMinutes.value = minutes
                _timeUp.value = BenflixScreenTime.lockedNow()
            }
        }

        /** Read the parent PIN now: true/false if one is set, null if it couldn't be checked */
        suspend fun loadPin(): Boolean? {
            val userId = serverRepository.currentUser?.id ?: return null
            val state = withContext(WholphinDispatchers.IO) { parentPin.pinState(userId) } ?: return null
            BenflixBedtime.pinSet = state
            _hasPin.value = state
            _locked.value = BenflixBedtime.lockedNow()
            return state
        }

        suspend fun checkPin(pin: String): Boolean {
            val userId = serverRepository.currentUser?.id ?: return false
            return withContext(WholphinDispatchers.IO) { parentPin.check(userId, pin) }
        }

        suspend fun setPin(pin: String?): Boolean {
            val userId = serverRepository.currentUser?.id ?: return false
            return try {
                withContext(WholphinDispatchers.IO) { parentPin.set(userId, pin) }
                _hasPin.value = !pin.isNullOrBlank()
                true
            } catch (ex: CancellationException) {
                throw ex
            } catch (ex: Exception) {
                Timber.w(ex, "Couldn't save the parent PIN")
                false
            }
        }

        fun moreTime() {
            BenflixBedtime.giveMoreTime()
            _locked.value = false
        }

        fun moreScreenTime() {
            BenflixScreenTime.giveMoreTime(context)
            _timeUp.value = false
        }

        suspend fun setDailyMinutes(minutes: Int): Boolean {
            val userId = serverRepository.currentUser?.id ?: return false
            return try {
                withContext(WholphinDispatchers.IO) { parentPin.setKidsDailyMinutes(userId, minutes) }
                _dailyMinutes.value = minutes
                _timeUp.value = BenflixScreenTime.lockedNow()
                true
            } catch (ex: CancellationException) {
                throw ex
            } catch (ex: Exception) {
                Timber.w(ex, "Couldn't save Kids screen time")
                false
            }
        }

        companion object {
            private const val CHECK_EVERY_MS = 20_000L
            private const val WIND_DOWN_SHOW_MS = 15_000L
        }
    }

/**
 * Sits on top of every page. At Kids bedtime (with a parent PIN set) it shows "Good night!".
 * If something is playing, it waits for it to finish first.
 */
@Composable
fun BedtimeLayer(
    currentDestination: Destination?,
    viewModel: BedtimeViewModel = hiltViewModel(),
) {
    val locked by viewModel.locked.collectAsState()
    val kids by KidsMode.active.collectAsState()
    LaunchedEffect(kids) { if (kids) viewModel.refreshPin() }
    val playing = currentDestination is Destination.Playback || currentDestination is Destination.PlaybackList
    LaunchedEffect(playing, kids) { BenflixScreenTime.watching = playing && kids }
    val timeUp by viewModel.timeUp.collectAsState()
    val windDown by viewModel.windDown.collectAsState()
    // "15 minutes until bedtime": a small note in the corner, even while watching
    Box(contentAlignment = Alignment.TopEnd, modifier = Modifier.fillMaxSize()) {
        val windDownTurn = popupTurn("winddown", BenflixPopups.WIND_DOWN, kids && windDown)
        AnimatedVisibility(visible = windDownTurn, enter = fadeIn(BenflixMotion.enter()), exit = fadeOut(BenflixMotion.exit())) {
            val calm = KidsLook.calmKids
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(14.dp),
                modifier =
                    Modifier
                        .padding(24.dp)
                        .widthIn(max = 400.dp)
                        .background(if (calm) Color(0xF210132A) else Color(0xF01A1F48), BenflixShapes.Panel)
                        .padding(horizontal = 22.dp, vertical = 16.dp),
            ) {
                // Calm C4: one dark card with a small moon
                if (calm) SmallMoon()
                Column {
                    // Ben's pick (kd-p-bedtime, restyled K1): gentle. What's on now finishes, then Glowfin says good night.
                    val bedtime =
                        BenflixBedtime.BEDTIME.format(
                            java.time.format.DateTimeFormatter
                                .ofPattern("h:mm"),
                        )
                    Text("Last episode for tonight", fontSize = BenflixType.lead, fontWeight = FontWeight.SemiBold, color = Color.White)
                    Text(
                        "Bedtime is at $bedtime. What's on now is the last one.",
                        fontSize = BenflixType.body,
                        color = if (calm) CALM_NIGHT_SOFT else Color(0xFFB9C2FF),
                    )
                }
            }
        }
    }
    if (!kids || playing) return
    if (!locked) {
        if (timeUp) ScreenTimeUp(viewModel)
        return
    }
    if (!popupTurn("bedtime", BenflixPopups.BEDTIME, true)) return

    var askPin by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()
    val context = LocalContext.current
    val focusRequester = remember { FocusRequester() }
    Dialog(
        onDismissRequest = {},
        properties = DialogProperties(dismissOnBackPress = false, dismissOnClickOutside = false, usePlatformDefaultWidth = false),
    ) {
        Box(
            contentAlignment = Alignment.Center,
            modifier =
                Modifier
                    .fillMaxSize()
                    .background(
                        if (KidsLook.calmKids) {
                            SolidColor(CALM_NIGHT)
                        } else {
                            Brush.verticalGradient(listOf(Color(0xFF0B1030), Color(0xFF1B1446), Color(0xFF050510)))
                        },
                    ),
        ) {
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(16.dp),
                modifier = Modifier.widthIn(max = 640.dp).padding(24.dp),
            ) {
                if (KidsLook.calmKids) CalmMoon()
                Text(text = "Good night!", fontWeight = FontWeight.SemiBold, fontSize = BenflixType.hero, color = Color.White)
                Text(
                    text = "Glowfin is sleeping too. See you in the morning!",
                    fontSize = BenflixType.rowName,
                    color = if (KidsLook.calmKids) CALM_NIGHT_SOFT else Color(0xFFD8D8F0),
                    textAlign = TextAlign.Center,
                )
                if (KidsLook.calmKids) CalmGrownUpLine()
                Row(horizontalArrangement = Arrangement.spacedBy(12.dp), modifier = Modifier.padding(top = 16.dp)) {
                    Button(
                        onClick = { askPin = true },
                        modifier = Modifier.focusRequester(focusRequester),
                        scale = ButtonDefaults.scale(focusedScale = 1f),
                    ) {
                        Text("Grown-up: 30 more minutes", fontWeight = FontWeight.Medium)
                    }
                }
            }
        }
        LaunchedEffect(Unit) {
            delay(200)
            try {
                focusRequester.requestFocus()
            } catch (_: IllegalStateException) {
            }
        }
        if (askPin) {
            BasicDialog(onDismissRequest = { askPin = false }) {
                PinEntryCreate(
                    title = R.string.enter_pin,
                    onTextChange = {},
                    onConfirm = { pin ->
                        scope.launch {
                            if (viewModel.checkPin(pin)) {
                                askPin = false
                                viewModel.moreTime()
                            } else {
                                com.github.damontecres.wholphin.ui.components.BenflixNotices
                                    .pill(context.getString(R.string.incorrect))
                            }
                        }
                    },
                    modifier = Modifier.padding(16.dp),
                )
            }
        }
    }
}

/** Calm C5: the almost-black Kids night page */
private val CALM_NIGHT = Color(0xFF07091A)
private val CALM_NIGHT_SOFT = Color(0xFFC9CDE0)
private val CALM_NIGHT_GREY = Color(0xFF8A8F98)

/** Calm C5: a big soft moon (a pale circle with a night-coloured bite) */
@Composable
private fun CalmMoon() {
    Canvas(modifier = Modifier.size(120.dp).padding(bottom = 8.dp)) {
        val r = size.minDimension / 2.6f
        val c = Offset(size.width / 2f, size.height / 2f)
        drawCircle(Color(0x22F3E9C6), radius = r * 1.5f, center = c)
        drawCircle(Color(0xFFF3E9C6), radius = r, center = c)
        drawCircle(CALM_NIGHT, radius = r * 0.86f, center = Offset(c.x + r * 0.55f, c.y - r * 0.35f))
    }
}

/** Calm C4: the small moon on the "Last episode for tonight" card */
@Composable
private fun SmallMoon() {
    Canvas(modifier = Modifier.size(36.dp)) {
        val r = size.minDimension / 2.2f
        val c = Offset(size.width / 2f, size.height / 2f)
        drawCircle(Color(0xFFF3E9C6), radius = r, center = c)
        drawCircle(Color(0xFF10132A), radius = r * 0.86f, center = Offset(c.x + r * 0.55f, c.y - r * 0.35f))
    }
}

/** Calm C5: a soft clock for "That's all for today" */
@Composable
private fun CalmClock() {
    Canvas(modifier = Modifier.size(120.dp).padding(bottom = 8.dp)) {
        val r = size.minDimension / 2.6f
        val c = Offset(size.width / 2f, size.height / 2f)
        val pale = Color(0xFFC9CDE0)
        drawCircle(pale, radius = r, center = c, style = Stroke(width = r * 0.12f))
        drawLine(pale, c, Offset(c.x, c.y - r * 0.6f), strokeWidth = r * 0.12f, cap = StrokeCap.Round)
        drawLine(pale, c, Offset(c.x + r * 0.45f, c.y), strokeWidth = r * 0.12f, cap = StrokeCap.Round)
    }
}

/** Calm C5: the small grey line for grown-ups, above their button */
@Composable
private fun CalmGrownUpLine() {
    Text(
        text = "Grown-ups can add more time with the PIN.",
        fontSize = BenflixType.small,
        color = CALM_NIGHT_GREY,
        textAlign = TextAlign.Center,
        modifier = Modifier.padding(top = 8.dp),
    )
}

/** Kids used up today's screen time: a friendly "That's all for today" with a grown-up button */
@Composable
private fun ScreenTimeUp(viewModel: BedtimeViewModel) {
    var askPin by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()
    val context = LocalContext.current
    val focusRequester = remember { FocusRequester() }
    Dialog(
        onDismissRequest = {},
        properties = DialogProperties(dismissOnBackPress = false, dismissOnClickOutside = false, usePlatformDefaultWidth = false),
    ) {
        Box(
            contentAlignment = Alignment.Center,
            modifier =
                Modifier
                    .fillMaxSize()
                    .background(
                        if (KidsLook.calmKids) {
                            SolidColor(CALM_NIGHT)
                        } else {
                            Brush.verticalGradient(listOf(Color(0xFF0E2A24), Color(0xFF123B2F), Color(0xFF05100C)))
                        },
                    ),
        ) {
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(16.dp),
                modifier = Modifier.widthIn(max = 640.dp).padding(24.dp),
            ) {
                if (KidsLook.calmKids) CalmClock()
                Text(
                    text = "That's all for today!",
                    fontWeight = FontWeight.SemiBold,
                    fontSize = BenflixType.hero,
                    color = Color.White,
                    textAlign = TextAlign.Center,
                )
                Text(
                    text = "You've watched your Glowfin time for today. Time to go play! See you tomorrow.",
                    fontSize = BenflixType.rowName,
                    color = if (KidsLook.calmKids) CALM_NIGHT_SOFT else Color(0xFFD6F0E6),
                    textAlign = TextAlign.Center,
                )
                if (KidsLook.calmKids) CalmGrownUpLine()
                Button(
                    onClick = { askPin = true },
                    modifier = Modifier.padding(top = 16.dp).focusRequester(focusRequester),
                    scale = ButtonDefaults.scale(focusedScale = 1f),
                ) {
                    Text("Grown-up: 30 more minutes", fontWeight = FontWeight.Medium)
                }
            }
        }
        LaunchedEffect(Unit) {
            delay(200)
            try {
                focusRequester.requestFocus()
            } catch (_: IllegalStateException) {
            }
        }
        if (askPin) {
            BasicDialog(onDismissRequest = { askPin = false }) {
                PinEntryCreate(
                    title = R.string.enter_pin,
                    onTextChange = {},
                    onConfirm = { pin ->
                        scope.launch {
                            if (viewModel.checkPin(pin)) {
                                askPin = false
                                viewModel.moreScreenTime()
                            } else {
                                com.github.damontecres.wholphin.ui.components.BenflixNotices
                                    .pill(context.getString(R.string.incorrect))
                            }
                        }
                    },
                    modifier = Modifier.padding(16.dp),
                )
            }
        }
    }
}

/**
 * Set, change or turn off the parent PIN. If there already is one, it has to be entered first.
 * [onDone] gets true when a PIN is now set.
 */
@Composable
fun ParentPinDialog(
    hasPin: Boolean,
    checkPin: suspend (String) -> Boolean,
    setPin: suspend (String?) -> Boolean,
    onDone: (Boolean) -> Unit,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var step by remember { mutableStateOf(if (hasPin) ParentPinStep.CHECK else ParentPinStep.NEW) }
    var pending by remember { mutableStateOf("") }

    fun toast(text: String) =
        com.github.damontecres.wholphin.ui.components.BenflixNotices
            .pill(text)
    BasicDialog(onDismissRequest = { onDone(hasPin) }) {
        when (step) {
            ParentPinStep.CHECK -> {
                PinEntryCreate(
                    title = R.string.enter_pin,
                    onTextChange = {},
                    onConfirm = { pin ->
                        scope.launch { if (checkPin(pin)) step = ParentPinStep.CHOOSE else toast(context.getString(R.string.incorrect)) }
                    },
                    modifier = Modifier.padding(16.dp),
                )
            }

            ParentPinStep.CHOOSE -> {
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                    modifier = Modifier.padding(24.dp),
                ) {
                    Text("Parent PIN", fontSize = BenflixType.rowName, fontWeight = FontWeight.SemiBold)
                    Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        Button(
                            onClick = { step = ParentPinStep.NEW },
                            scale = ButtonDefaults.scale(focusedScale = 1f),
                        ) { Text("Change PIN") }
                        Button(onClick = {
                            scope.launch {
                                if (setPin(null)) {
                                    toast("Parent PIN is off. Kids stays unlocked at bedtime.")
                                    onDone(false)
                                }
                            }
                        }, scale = ButtonDefaults.scale(focusedScale = 1f)) { Text("Turn off") }
                    }
                }
            }

            ParentPinStep.NEW -> {
                PinEntryCreate(
                    title = R.string.enter_pin,
                    onTextChange = {},
                    onConfirm = { pin ->
                        if (pin.length >= MIN_PIN) {
                            pending = pin
                            step = ParentPinStep.CONFIRM
                        } else {
                            toast(context.getString(R.string.pin_too_short))
                        }
                    },
                    modifier = Modifier.padding(16.dp),
                )
            }

            ParentPinStep.CONFIRM -> {
                PinEntryCreate(
                    title = R.string.confirm_pin,
                    onTextChange = {},
                    onConfirm = { pin ->
                        if (pin == pending) {
                            scope.launch {
                                if (setPin(pin)) {
                                    toast("Parent PIN saved. Kids goes to bed at ${BenflixBedtime.label()}.")
                                    onDone(true)
                                } else {
                                    toast("Couldn't save the PIN. Try again.")
                                }
                            }
                        } else {
                            toast(context.getString(R.string.incorrect))
                            step = ParentPinStep.NEW
                        }
                    },
                    modifier = Modifier.padding(16.dp),
                )
            }
        }
    }
}

private enum class ParentPinStep { CHECK, CHOOSE, NEW, CONFIRM }

private const val MIN_PIN = 4
