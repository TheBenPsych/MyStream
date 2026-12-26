package com.github.damontecres.wholphin.ui.games.party

import android.os.Handler
import android.os.Looper
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.tv.material3.ButtonDefaults
import androidx.tv.material3.Text
import com.github.damontecres.wholphin.ui.games.KeepGameAwake
import com.github.damontecres.wholphin.ui.games.ember.EmberLinkClient
import com.github.damontecres.wholphin.ui.games.ember.FoundEmberTv
import com.github.damontecres.wholphin.ui.games.ember.PhoneView
import com.github.damontecres.wholphin.ui.games.puzzles.PuzzleBg
import com.github.damontecres.wholphin.ui.games.puzzles.PuzzleGold
import com.github.damontecres.wholphin.ui.games.table.PlayingCard
import com.github.damontecres.wholphin.ui.games.table.cardFromCode
import com.github.damontecres.wholphin.ui.games.table.onTap
import com.github.damontecres.wholphin.ui.theme.BenflixColors
import com.github.damontecres.wholphin.ui.theme.BenflixFont
import com.github.damontecres.wholphin.ui.theme.BenflixShapes
import com.github.damontecres.wholphin.ui.theme.BenflixType
import com.github.damontecres.wholphin.ui.theme.Button
import com.github.damontecres.wholphin.ui.theme.Glowfin
import com.github.damontecres.wholphin.ui.touch.rememberIsTv

/** The TV (or phone) hosting a party game: lobby, questions, scores */
@Composable
fun PartyHostScreen(
    kind: PartyKind,
    modifier: Modifier = Modifier,
    viewModel: PartyViewModel = hiltViewModel(),
) {
    LaunchedEffect(kind) { viewModel.setup(kind) }
    val ui by viewModel.ui.collectAsState()
    val isTv = rememberIsTv()
    // Calm W9 Quick Join: phones hear this party waits for players
    com.github.damontecres.wholphin.ui.games.QuickJoinHost(
        waiting = ui.phase == PartyPhase.LOBBY,
        kind = "party",
        game = ui.kind.title,
        kidsOk = true,
    )
    // Everyone answers on their phones, so nobody touches the remote: keep the screensaver away
    KeepGameAwake(ui.phase != PartyPhase.LOBBY && ui.phase != PartyPhase.OVER, ui.round to ui.answered.size)
    Box(modifier.fillMaxSize().background(PuzzleBg)) {
        if (isTv) PartyTv(ui, viewModel) else PartyOnPhone(ui, viewModel)
    }
}

/** A phone joining a party game or a card table on a TV */
@Composable
fun PartyJoinScreen(
    phoneName: String,
    onLeave: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    var tvs by remember { mutableStateOf<List<FoundEmberTv>>(emptyList()) }
    var view by remember { mutableStateOf<PhoneView?>(null) }
    val main = remember { Handler(Looper.getMainLooper()) }
    val client =
        remember {
            EmberLinkClient(
                context = context.applicationContext,
                phoneName = phoneName,
                onFound = { list -> main.post { tvs = list } },
                onView = { v -> main.post { view = v } },
                serviceType = PartyViewModel.SERVICE_TYPE,
                label = PartyViewModel.LABEL,
            )
        }
    DisposableEffect(client) {
        client.start()
        onDispose { client.stop() }
    }
    // Quick Join: the phone tapped Join on the bar, so it joins that TV as soon as it shows up
    LaunchedEffect(tvs) {
        if (view == null) {
            com.github.damontecres.wholphin.services.QuickJoin
                .pickTv(tvs) { it.name }
                ?.let { client.join(it) }
        }
    }
    Column(
        verticalArrangement = Arrangement.spacedBy(14.dp),
        modifier =
            modifier
                .fillMaxSize()
                .background(PuzzleBg)
                .verticalScroll(rememberScrollState())
                .padding(16.dp),
    ) {
        val v = view
        if (v == null || v.seat < 0) {
            Text(
                "Glowfin Party",
                fontFamily = BenflixFont,
                fontWeight = FontWeight.Bold,
                fontSize = BenflixType.pageTitle,
                color = Color.White,
            )
        }
        if (v == null) {
            Text(
                if (tvs.isEmpty()) {
                    "Looking for a party game… Start one on the TV first (Games › Party), and make sure this phone is on the same Wi-Fi."
                } else {
                    "Pick the TV to join:"
                },
                fontSize = 18.sp,
                lineHeight = 25.sp,
                color = Color.White,
            )
            tvs.forEach { t ->
                Button(
                    onClick = { client.join(t) },
                    modifier = Modifier.fillMaxWidth(),
                    scale = ButtonDefaults.scale(focusedScale = 1f),
                ) { Text(t.name) }
            }
            Button(onClick = onLeave, scale = ButtonDefaults.scale(focusedScale = 1f)) { Text("Back") }
            return@Column
        }
        // The phone doesn't lock while its person waits for the others
        KeepGameAwake(true, v.title to v.round)
        val leave = {
            client.leave()
            onLeave()
        }
        if (v.seat >= 0) {
            PartyPhone(v, onPress = { client.press(it) }, onType = { client.type(it) }, onDraw = { client.draw(it) }, onLeave = leave)
            return@Column
        }
        if (v.status.isNotBlank()) Text(v.status, fontSize = 14.sp, color = Color.White.copy(alpha = .6f))
        if (v.title.isNotBlank()) Text(v.title, fontSize = 24.sp, fontWeight = FontWeight.Bold, color = PuzzleGold)
        if (v.secret.isNotBlank()) {
            Text(
                v.secret,
                fontSize = 26.sp,
                lineHeight = 32.sp,
                fontWeight = FontWeight.Black,
                color = Color.Black,
                textAlign = TextAlign.Center,
                modifier = Modifier.fillMaxWidth().background(PuzzleGold, BenflixShapes.Card).padding(12.dp),
            )
        }
        if (v.text.isNotBlank()) Text(v.text, fontSize = 18.sp, lineHeight = 26.sp, color = Color.White)
        when (v.input) {
            "number" -> SendBox(v.round, number = true, hint = "Your number", light = PuzzleGold) { client.type(it) }
            "text" -> SendBox(v.round, number = false, hint = v.hint.ifBlank { "Your words" }, light = PuzzleGold) { client.type(it) }
            "draw" -> DrawPad(v.round, seat = 0, onLine = { client.draw(it) })
        }
        if (v.hand.isNotEmpty()) PhoneHand(v) { client.press("card:$it") }
        v.actions.forEach { a ->
            Button(
                onClick = { client.press(a.id) },
                colors = ButtonDefaults.colors(containerColor = Color(0xFF2A2A2E), contentColor = Color.White),
                modifier = Modifier.fillMaxWidth(),
                scale = ButtonDefaults.scale(focusedScale = 1f),
            ) { Text(a.label, fontSize = 17.sp, modifier = Modifier.padding(vertical = 4.dp)) }
            if (v.hand.isNotEmpty() && a.hint.isNotBlank() && v.picked.isEmpty()) {
                Text(a.hint, fontSize = 13.sp, color = Color.White.copy(alpha = .55f))
            }
        }
        Button(onClick = leave, scale = ButtonDefaults.scale(focusedScale = 1f)) { Text("Leave the game") }
    }
}

@Composable
internal fun SendBox(
    round: Int,
    number: Boolean,
    hint: String,
    light: Color,
    onSend: (String) -> Unit,
) {
    var text by remember(round) { mutableStateOf("") }
    val send = {
        if (text.isNotBlank()) onSend(text.trim())
    }
    BasicTextField(
        value = text,
        onValueChange = {
            text =
                if (number) it.filter { c -> c.isDigit() || c == '.' || c == ',' }.take(8) else it.replace("\n", " ").take(300)
        },
        singleLine = number,
        minLines = if (number) 1 else 5,
        textStyle = TextStyle(fontFamily = BenflixFont, color = BenflixColors.Text, fontSize = 20.sp, lineHeight = 28.sp),
        cursorBrush = SolidColor(BenflixColors.Text),
        keyboardOptions =
            KeyboardOptions(
                keyboardType = if (number) KeyboardType.Decimal else KeyboardType.Text,
                imeAction = ImeAction.Send,
            ),
        keyboardActions = KeyboardActions(onSend = { send() }),
        decorationBox = { inner ->
            Box {
                if (text.isEmpty()) Text(hint, color = BenflixColors.Muted, fontSize = 20.sp)
                inner()
            }
        },
        modifier =
            Modifier
                .fillMaxWidth()
                .background(BenflixColors.Raised, BenflixShapes.Card)
                .border(2.dp, light, BenflixShapes.Card)
                .padding(16.dp),
    )
    PhoneButton("Send", bright = true, onClick = send)
}

/** The phone's drawing pad: each finger stroke is sent to the TV as it's drawn */
@Composable
internal fun DrawPad(
    round: Int,
    seat: Int,
    onLine: (String) -> Unit,
) {
    // One entry per time the finger went down, in the pieces it was sent in, so Undo takes back a whole stroke
    val strokes = remember(round) { mutableStateListOf<List<String>>() }
    var pieces by remember(round) { mutableStateOf<List<String>>(emptyList()) }
    var current by remember(round) { mutableStateOf<List<Offset>>(emptyList()) }
    Box(
        Modifier
            .fillMaxWidth()
            .aspectRatio(4f / 3f),
    ) {
        DrawingBoard(
            strokes.flatten() + pieces + listOfNotNull(current.takeIf { it.isNotEmpty() }?.let { encode(it) }),
            seat,
            Modifier.fillMaxSize(),
        )
        Box(
            Modifier
                .fillMaxSize()
                // A tap is a dot (an eye, a star), not only strokes
                .pointerInput(round) {
                    detectTapGestures {
                        val dot = encode(listOf(Offset(it.x / size.width * 1000f, it.y / size.height * 1000f)))
                        strokes.add(listOf(dot))
                        onLine(dot)
                    }
                }.pointerInput(round) {
                    val finish = {
                        if (current.isNotEmpty()) {
                            val piece = encode(current)
                            pieces = pieces + piece
                            onLine(piece)
                        }
                        if (pieces.isNotEmpty()) strokes.add(pieces)
                        pieces = emptyList()
                        current = emptyList()
                    }
                    detectDragGestures(
                        onDragStart = { current = listOf(Offset(it.x / size.width * 1000f, it.y / size.height * 1000f)) },
                        onDrag = { change, _ ->
                            change.consume()
                            current = current + Offset(change.position.x / size.width * 1000f, change.position.y / size.height * 1000f)
                            // Long strokes go to the TV in pieces so it draws along live
                            if (current.size >= 24) {
                                val piece = encode(current)
                                pieces = pieces + piece
                                onLine(piece)
                                current = listOf(current.last())
                            }
                        },
                        onDragEnd = finish,
                        onDragCancel = finish,
                    )
                },
        )
    }
    Row(horizontalArrangement = Arrangement.spacedBy(12.dp), modifier = Modifier.fillMaxWidth()) {
        PhoneButton("Undo", Modifier.weight(1f)) {
            strokes.removeLastOrNull()?.let { onLine("undo ${it.size}") }
        }
        PhoneButton("Clear", Modifier.weight(1f)) {
            strokes.clear()
            onLine("clear")
        }
    }
}

private fun encode(points: List<Offset>): String =
    points.joinToString(" ") { "${it.x.toInt().coerceIn(0, 1000)},${it.y.toInt().coerceIn(0, 1000)}" }

/** Table card games: this phone's cards. Tap one to pick it; cards that can't be played now are faded */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun PhoneHand(
    v: PhoneView,
    onTap: (Int) -> Unit,
) {
    FlowRow(
        horizontalArrangement = Arrangement.spacedBy(6.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
        modifier = Modifier.fillMaxWidth(),
    ) {
        v.hand.forEachIndexed { i, code ->
            val card = cardFromCode(code) ?: return@forEachIndexed
            val can = i in v.playable
            val up = i in v.picked
            PlayingCard(
                card,
                faceUp = true,
                width = 54.dp,
                picked = up,
                modifier =
                    Modifier
                        .offset(y = if (up) (-6).dp else 0.dp)
                        .alpha(if (can || v.playable.isEmpty()) 1f else .4f)
                        .onTap { onTap(i) },
            )
        }
    }
}
