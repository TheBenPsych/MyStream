package com.github.damontecres.wholphin.ui.main

import android.view.KeyEvent
import android.view.SurfaceView
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.focusable
import androidx.compose.foundation.gestures.animateScrollBy
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.media3.common.Player
import androidx.tv.material3.MaterialTheme
import androidx.tv.material3.Text
import com.github.damontecres.wholphin.ui.components.QrCode
import com.github.damontecres.wholphin.ui.theme.BenflixShapes
import com.github.damontecres.wholphin.ui.theme.BenflixType
import com.github.damontecres.wholphin.ui.theme.GlassPieces
import com.github.damontecres.wholphin.ui.theme.glassSurface
import com.github.damontecres.wholphin.ui.tryRequestFocus
import kotlinx.coroutines.delay
import java.text.DateFormat
import java.util.Date

/*
 * The page for Server > Tools > Check this TV (or phone, tablet). Start, the checks ticking down with the test clip in a
 * small window, the remote or touch check, then problems first and the report (Copy on phones, a scan code on TVs).
 * The checks themselves are in DeviceCheck.kt.
 */

private fun Verdict.light(): Light =
    when (this) {
        Verdict.GOOD -> Light.GOOD
        Verdict.WARN -> Light.WARN
        Verdict.BAD -> Light.BAD
        Verdict.SKIP -> Light.UNKNOWN
    }

private fun Verdict.word(): String =
    when (this) {
        Verdict.GOOD -> "Good"
        Verdict.WARN -> "Look at this"
        Verdict.BAD -> "Problem"
        Verdict.SKIP -> "Skipped"
    }

private val WarnText = Color(0xFFE8B64A)
private val BadText = Color(0xFFEF6A6A)
private val GoodText = Color(0xFF5BD18B)

private fun Verdict.color(dim: Color): Color =
    when (this) {
        Verdict.GOOD -> GoodText
        Verdict.WARN -> WarnText
        Verdict.BAD -> BadText
        Verdict.SKIP -> dim
    }

@Composable
internal fun DeviceCheckPanel(viewModel: DeviceCheckViewModel = hiltViewModel()) {
    val state by viewModel.state.collectAsState()
    val running = state.phase == CheckPhase.RUNNING || state.phase == CheckPhase.REMOTE || state.phase == CheckPhase.TOUCH
    // Back stops the check (keeping what's done); the tool's own Back closes the page after that
    BackHandler(enabled = running) { viewModel.stop() }
    // Leaving the page stops it too, so no test clip keeps playing out of sight
    DisposableEffect(Unit) { onDispose { viewModel.stop() } }
    Column(verticalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
        when (state.phase) {
            CheckPhase.IDLE -> StartPart(viewModel, state)
            CheckPhase.RUNNING -> RunningPart(viewModel, state)
            CheckPhase.REMOTE -> RemotePart(viewModel, state)
            CheckPhase.TOUCH -> TouchPart(viewModel, state)
            CheckPhase.DONE -> ResultPart(viewModel, state)
        }
    }
}

@Composable
private fun Heading(
    small: String,
    big: String,
    lead: String? = null,
) {
    Column(modifier = Modifier.padding(start = 4.dp, top = 4.dp, bottom = 6.dp)) {
        Text(small, fontSize = BenflixType.small, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Text(big, fontSize = BenflixType.pageTitle, fontWeight = FontWeight.SemiBold, modifier = Modifier.padding(vertical = 2.dp))
        if (lead != null) {
            Text(
                lead,
                fontSize = BenflixType.body,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(top = 2.dp).fillMaxWidth(0.85f),
            )
        }
    }
}

@Composable
private fun StartPart(
    viewModel: DeviceCheckViewModel,
    state: DeviceCheckState,
) {
    Text(
        "Plays short test clips with the sound off, tests the line to Tower and looks over this ${viewModel.word}. " +
            "Keep it on this page until it's done. It only looks, and never changes a setting.",
        fontSize = BenflixType.body,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier.padding(start = 4.dp, bottom = 6.dp).fillMaxWidth(0.85f),
    )
    ServerActionRow(
        headline = "Quick check · about 2 minutes",
        supporting =
            "Every check, with short test clips. " +
                if (viewModel.isTv) "At the end you press a few remote buttons." else "At the end you tap 3 dots.",
        leading = { Dot(Light.UNKNOWN) },
        onClick = { viewModel.start(long = false) },
        actions = listOf("Start" to { viewModel.start(long = false) }),
    )
    ServerActionRow(
        headline = "Long check · about 9 minutes",
        supporting = "Adds a 6-minute play of Tower's converted copy and a minute of a real movie, for videos that stop partway through.",
        leading = { Dot(Light.UNKNOWN) },
        onClick = { viewModel.start(long = true) },
        actions = listOf("Start" to { viewModel.start(long = true) }),
    )
    if (state.lastWhen > 0) {
        val whenText = DateFormat.getDateTimeInstance(DateFormat.MEDIUM, DateFormat.SHORT).format(Date(state.lastWhen))
        ServerActionRow(
            headline = "Last check: ${state.lastHeadline}",
            supporting = "$whenText on this ${viewModel.word}",
            leading = { Dot(state.lastLevel.light()) },
            onClick = { viewModel.showLast(!state.showLast) },
            actions = listOf((if (state.showLast) "Hide report" else "Last report") to { viewModel.showLast(!state.showLast) }),
        )
        if (state.showLast) state.lastReport?.let { ReportText(it, viewModel.isTv) }
    }
}

@Composable
private fun ClipWindow(
    player: Player?,
    label: String,
    modifier: Modifier,
) {
    Column(modifier = modifier) {
        Box(
            modifier =
                Modifier
                    .fillMaxWidth()
                    .aspectRatio(16f / 9f)
                    .clip(BenflixShapes.Card)
                    .background(Color(0xFF0B1A22)),
        ) {
            if (player != null) {
                AndroidView(
                    factory = { SurfaceView(it) },
                    update = { view -> player.setVideoSurfaceView(view) },
                    modifier = Modifier.fillMaxWidth().aspectRatio(16f / 9f),
                )
            }
        }
        Text(
            if (player != null) label else "The test clip plays here",
            fontSize = BenflixType.small,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(top = 6.dp),
        )
    }
}

@Composable
private fun RunningPart(
    viewModel: DeviceCheckViewModel,
    state: DeviceCheckState,
) {
    // Menu smoothness check (P6): the moving test scene fills the panel while frames are counted
    val lookTest = state.lookTest
    if (lookTest != null) {
        Heading("Menu smoothness", state.now)
        LookScrollTest(glass = lookTest == "glass", modifier = Modifier.fillMaxWidth().aspectRatio(16f / 9f))
        return
    }
    val list: @Composable (Modifier) -> Unit = { m ->
        Column(modifier = m, verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Heading(
                "${if (state.long) "Long" else "Quick"} check · ${(state.step + 1).coerceAtMost(state.total)} of ${state.total}",
                state.now,
            )
            Box(
                modifier =
                    Modifier
                        .fillMaxWidth()
                        .height(6.dp)
                        .clip(CircleShape)
                        .background(Color(0xFF1B232A)),
            ) {
                Box(
                    modifier =
                        Modifier
                            .fillMaxWidth(if (state.total > 0) state.step.toFloat() / state.total else 0f)
                            .height(6.dp)
                            .background(MaterialTheme.colorScheme.primary),
                )
            }
            val dim = MaterialTheme.colorScheme.onSurfaceVariant
            state.lines.takeLast(6).forEach { line ->
                Row(modifier = Modifier.fillMaxWidth().padding(vertical = 3.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text(line.title, fontSize = BenflixType.body, modifier = Modifier.weight(1f))
                    Text("${line.verdict.word()} · ${line.short}", fontSize = BenflixType.small, color = line.verdict.color(dim))
                }
            }
            state.upcoming.take(3).forEachIndexed { i, name ->
                Row(modifier = Modifier.fillMaxWidth().padding(vertical = 3.dp)) {
                    Text(name, fontSize = BenflixType.body, color = dim, modifier = Modifier.weight(1f))
                    Text(
                        if (i ==
                            0
                        ) {
                            "Checking…"
                        } else {
                            "Next"
                        },
                        fontSize = BenflixType.small,
                        color =
                            if (i ==
                                0
                            ) {
                                MaterialTheme.colorScheme.primary
                            } else {
                                dim
                            },
                    )
                }
            }
        }
    }
    if (viewModel.isTv) {
        Row(horizontalArrangement = Arrangement.spacedBy(28.dp)) {
            list(Modifier.weight(1f))
            Column(modifier = Modifier.width(300.dp).padding(top = 40.dp)) {
                ClipWindow(state.player, state.clipLabel, Modifier.fillMaxWidth())
                Text(
                    "Press Back to stop. What's done so far is kept.",
                    fontSize = BenflixType.small,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(top = 12.dp),
                )
            }
        }
    } else {
        ClipWindow(state.player, state.clipLabel, Modifier.fillMaxWidth())
        list(Modifier.fillMaxWidth())
        ServerActionRow(
            headline = "Stop",
            supporting = "What's done so far is kept.",
            onClick = viewModel::stop,
            actions = listOf("Stop" to viewModel::stop),
        )
    }
}

@Composable
private fun RemotePart(
    viewModel: DeviceCheckViewModel,
    state: DeviceCheckState,
) {
    val focus = remember { FocusRequester() }
    LaunchedEffect(Unit) {
        delay(150)
        focus.tryRequestFocus()
    }
    Box(
        modifier =
            Modifier
                .fillMaxWidth()
                .height(260.dp)
                .clip(BenflixShapes.Card)
                .background(ServerCardColor)
                .focusRequester(focus)
                .onPreviewKeyEvent { e ->
                    val code = e.nativeKeyEvent.keyCode
                    val name =
                        when (code) {
                            KeyEvent.KEYCODE_DPAD_UP -> "Up"
                            KeyEvent.KEYCODE_DPAD_DOWN -> "Down"
                            KeyEvent.KEYCODE_DPAD_LEFT -> "Left"
                            KeyEvent.KEYCODE_DPAD_RIGHT -> "Right"
                            KeyEvent.KEYCODE_DPAD_CENTER, KeyEvent.KEYCODE_ENTER, KeyEvent.KEYCODE_NUMPAD_ENTER -> "OK"
                            KeyEvent.KEYCODE_BACK, KeyEvent.KEYCODE_ESCAPE -> "Back"
                            else -> null
                        }
                    if (e.type == KeyEventType.KeyDown && e.nativeKeyEvent.repeatCount == 0) {
                        val late = android.os.SystemClock.uptimeMillis() - e.nativeKeyEvent.eventTime
                        when {
                            name == state.prompt -> viewModel.key(name, late)

                            // Back before it's asked for: skip the rest of the remote check
                            name == "Back" -> viewModel.skipInteractive()
                        }
                    }
                    // Every button belongs to the check while it runs
                    true
                }.focusable(),
        contentAlignment = Alignment.Center,
    ) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Text("Remote check", fontSize = BenflixType.small, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Text(
                "Press ${state.prompt} on the remote",
                fontSize = BenflixType.hero,
                fontWeight = FontWeight.SemiBold,
                modifier = Modifier.padding(vertical = 10.dp),
            )
            Text(
                "Up, Down, Left, Right, OK, then Back. Press Back early to skip.",
                fontSize = BenflixType.body,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

@Composable
private fun TouchPart(
    viewModel: DeviceCheckViewModel,
    state: DeviceCheckState,
) {
    Heading("Touch check", "Tap the dot", "Three dots, one at a time.")
    BoxWithConstraints(
        modifier =
            Modifier
                .fillMaxWidth()
                .height(280.dp)
                .clip(BenflixShapes.Card)
                .background(ServerCardColor),
    ) {
        val spots = listOf(0.15f to 0.2f, 0.75f to 0.45f, 0.35f to 0.75f)
        val (fx, fy) = spots[state.dot.coerceIn(0, 2)]
        Box(
            modifier =
                Modifier
                    .offset(x = maxWidth * fx, y = maxHeight * fy - 28.dp)
                    .size(56.dp)
                    .clip(CircleShape)
                    .background(MaterialTheme.colorScheme.primary)
                    .clickable { viewModel.tapped() },
        )
    }
    ServerActionRow(
        headline = "Skip the touch check",
        onClick = viewModel::skipInteractive,
        actions = listOf("Skip" to viewModel::skipInteractive),
    )
}

@Composable
private fun ResultPart(
    viewModel: DeviceCheckViewModel,
    state: DeviceCheckState,
) {
    val context = LocalContext.current
    var showFine by remember { mutableStateOf(false) }
    var showReport by remember { mutableStateOf(false) }
    val needs = state.lines.filter { it.verdict == Verdict.BAD } + state.lines.filter { it.verdict == Verdict.WARN }
    val fine = state.lines.filter { it.verdict == Verdict.GOOD || it.verdict == Verdict.SKIP }
    val copy: () -> Unit = {
        val text = state.report.orEmpty()
        val clip = context.getSystemService(android.content.ClipboardManager::class.java)
        clip?.setPrimaryClip(android.content.ClipData.newPlainText("Glowfin device check", text))
        Toast.makeText(context, "Copied. Paste it to Claude.", Toast.LENGTH_SHORT).show()
    }
    val saved =
        when {
            state.savedOnTower -> "Saved on Tower: Server > Health > Device checks."
            state.towerProblem != null -> "Couldn't save it on Tower (${state.towerProblem})."
            else -> "Saving it on Tower…"
        }
    Row(horizontalArrangement = Arrangement.spacedBy(24.dp), modifier = Modifier.fillMaxWidth()) {
        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Heading("Checked just now · ${android.os.Build.MODEL}", state.headline, saved)
            ServerActionRow(
                headline = if (needs.isEmpty()) "Nothing to fix" else "What to do next",
                supporting =
                    if (viewModel.isTv) {
                        "Scan the code with your phone to copy the report for Claude."
                    } else {
                        "Copy the report and paste it to Claude."
                    },
                leading = { Dot(state.level.light()) },
                actions =
                    buildList {
                        if (!viewModel.isTv) add("Copy report for Claude" to copy)
                        add("Check again" to { viewModel.start(long = state.long) })
                        add((if (showReport) "Hide report" else "Show report") to { showReport = !showReport })
                        add("Done" to viewModel::backToStart)
                    },
            )
        }
        if (viewModel.isTv && state.savedOnTower) {
            Column(modifier = Modifier.width(150.dp).padding(top = 8.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                QrCode(viewModel.reportPageUrl, Modifier.size(120.dp))
                Text(
                    "Scan to open Device checks on your phone",
                    fontSize = BenflixType.tag,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(top = 8.dp),
                )
            }
        }
    }
    needs.forEach { line ->
        ServerActionRow(
            headline = "${line.title} · ${line.verdict.word()}",
            supporting = listOfNotNull(line.why, line.short).joinToString(" · "),
            leading = { Dot(line.verdict.light()) },
        )
    }
    ServerActionRow(
        headline =
            "${fine.count { it.verdict == Verdict.GOOD }} things are fine" +
                fine.count { it.verdict == Verdict.SKIP }.let { if (it > 0) ", $it skipped" else "" },
        leading = { Dot(Light.GOOD) },
        onClick = { showFine = !showFine },
        actions = listOf((if (showFine) "Hide" else "Show") to { showFine = !showFine }),
    )
    if (showFine) {
        fine.forEach { line ->
            ServerActionRow(
                headline = line.title,
                supporting = "${line.verdict.word()} · ${line.short}",
                leading = { Dot(line.verdict.light()) },
            )
        }
    }
    if (showReport) state.report?.let { ReportText(it, viewModel.isTv) }
}

@Composable
private fun ReportText(
    text: String,
    isTv: Boolean,
) {
    val context = LocalContext.current
    Column(
        modifier =
            Modifier
                .fillMaxWidth()
                .clip(BenflixShapes.Card)
                .background(ServerCardColor)
                .padding(16.dp),
    ) {
        if (!isTv) {
            ServerActionRow(
                headline = "This device's last report",
                actions =
                    listOf(
                        "Copy report for Claude" to {
                            val clip = context.getSystemService(android.content.ClipboardManager::class.java)
                            clip?.setPrimaryClip(android.content.ClipData.newPlainText("Glowfin device check", text))
                            Toast.makeText(context, "Copied. Paste it to Claude.", Toast.LENGTH_SHORT).show()
                        },
                    ),
            )
        }
        // On a TV each piece can take focus, so the remote scrolls through a long report
        text.lines().chunked(10).forEach { piece ->
            Text(
                piece.joinToString("\n"),
                fontSize = BenflixType.tag,
                fontFamily = FontFamily.Monospace,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = if (isTv) Modifier.focusable() else Modifier,
            )
        }
    }
}

/**
 * Menu smoothness check (Ben 2026-12-12, P6): a row of posters sliding past like a Home row, with the side menu and
 * tabs, drawn in the Calm look (plain black) or the Glass look (the deep-sea colour, glass menu, tabs and the lit
 * poster's shine). The tester counts late frames while it moves. Plain colour tiles, so no pictures need loading.
 */
@Composable
private fun LookScrollTest(
    glass: Boolean,
    modifier: Modifier = Modifier,
) {
    LookFrameReport()
    val rowState = rememberLazyListState()
    LaunchedEffect(glass) {
        rowState.scrollToItem(0)
        while (true) {
            rowState.animateScrollBy(420f, tween(700, easing = LinearEasing))
            if (!rowState.canScrollForward) rowState.scrollToItem(0)
        }
    }
    val tile = RoundedCornerShape(10.dp)
    Box(modifier = modifier.clip(RoundedCornerShape(12.dp)).background(Color.Black)) {
        if (glass) {
            Image(
                painter = painterResource(com.github.damontecres.wholphin.R.drawable.glass_deep_sea),
                contentDescription = null,
                contentScale = ContentScale.FillBounds,
                alpha = .9f,
                modifier = Modifier.fillMaxSize(),
            )
            Box(
                Modifier.fillMaxSize().background(
                    Brush.verticalGradient(
                        0f to Color.Transparent,
                        .3f to Color.Transparent,
                        .62f to Color.Black.copy(alpha = .5f),
                        1f to Color.Black.copy(alpha = .84f),
                    ),
                ),
            )
        }
        Row(Modifier.fillMaxSize().padding(8.dp)) {
            Box(
                Modifier
                    .width(36.dp)
                    .fillMaxHeight()
                    .then(
                        if (glass) {
                            Modifier.glassSurface(RoundedCornerShape(18.dp), shadow = true)
                        } else {
                            Modifier.background(Color(0xFF121314), RoundedCornerShape(18.dp))
                        },
                    ),
            )
            Spacer(Modifier.width(14.dp))
            Column(verticalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.padding(top = 10.dp)) {
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    repeat(4) { i ->
                        Box(
                            Modifier
                                .width(64.dp)
                                .height(22.dp)
                                .then(
                                    if (glass) {
                                        Modifier.glassSurface(CircleShape, lens = i == 0)
                                    } else {
                                        Modifier.background(if (i == 0) Color.White else Color(0xFF1C1D1F), CircleShape)
                                    },
                                ),
                        )
                    }
                }
                LazyRow(state = rowState, horizontalArrangement = Arrangement.spacedBy(8.dp), userScrollEnabled = false) {
                    items(TEST_TILES) { i ->
                        val lit = i % 7 == 3
                        Box(
                            Modifier
                                .width(60.dp)
                                .height(90.dp)
                                .background(TEST_COLOURS[i % TEST_COLOURS.size], tile)
                                .then(
                                    if (glass && lit) {
                                        Modifier.drawWithCache {
                                            val shine =
                                                Brush.linearGradient(
                                                    0f to GlassPieces.Shine,
                                                    GlassPieces.SHINE_END to Color.Transparent,
                                                    start = Offset.Zero,
                                                    end = Offset(size.width, size.height),
                                                )
                                            onDrawBehind { drawRect(shine) }
                                        }
                                    } else {
                                        Modifier
                                    },
                                ),
                        )
                    }
                }
            }
        }
    }
}

private const val TEST_TILES = 60
private val TEST_COLOURS =
    listOf(Color(0xFF2B4A6F), Color(0xFF6F3B2B), Color(0xFF2F5D3A), Color(0xFF5B2F6B), Color(0xFF7A6326), Color(0xFF29595E))

/**
 * Bug batch 1 (N6): hands Android's own time for each whole frame (the graphics chip's work included) to
 * [LookFrames] while the test scene is on screen. Android 7 and newer; older TVs keep the simple count.
 */
@Composable
private fun LookFrameReport() {
    if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.N) LookFrameReport24()
}

@androidx.annotation.RequiresApi(android.os.Build.VERSION_CODES.N)
@Composable
private fun LookFrameReport24() {
    val view = androidx.compose.ui.platform.LocalView.current
    val activity = androidx.activity.compose.LocalActivity.current
    DisposableEffect(view, activity) {
        // A pop-up draws in its own window
        val window =
            (view.parent as? androidx.compose.ui.window.DialogWindowProvider)?.window ?: activity?.window
        val listener =
            android.view.Window.OnFrameMetricsAvailableListener { _, metrics, _ ->
                LookFrames.frame(metrics.getMetric(android.view.FrameMetrics.TOTAL_DURATION) / 1_000_000)
            }
        val added =
            window != null &&
                runCatching {
                    window.addOnFrameMetricsAvailableListener(listener, android.os.Handler(android.os.Looper.getMainLooper()))
                }.isSuccess
        onDispose {
            if (added) runCatching { window?.removeOnFrameMetricsAvailableListener(listener) }
        }
    }
}
