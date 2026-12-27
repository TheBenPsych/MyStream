@file:OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)

package com.github.damontecres.wholphin.ui.games.ember

import android.content.ActivityNotFoundException
import android.content.Intent
import android.os.Handler
import android.os.Looper
import android.speech.RecognizerIntent
import android.view.TextureView
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.tv.material3.Text
import com.github.damontecres.wholphin.games.ShowPicker
import com.github.damontecres.wholphin.games.SideShow
import com.github.damontecres.wholphin.games.SideShowItem
import com.github.damontecres.wholphin.ui.games.look.GameButton
import com.github.damontecres.wholphin.ui.games.look.GamePhone
import com.github.damontecres.wholphin.ui.games.look.GameStage
import com.github.damontecres.wholphin.ui.games.look.SIDE
import com.github.damontecres.wholphin.ui.games.look.WIDE
import com.github.damontecres.wholphin.ui.games.look.WordButton
import com.github.damontecres.wholphin.ui.games.look.at
import com.github.damontecres.wholphin.ui.games.party.FiveLines
import com.github.damontecres.wholphin.ui.games.party.Words
import com.github.damontecres.wholphin.ui.theme.BenflixColors
import com.github.damontecres.wholphin.ui.theme.BenflixFont
import com.github.damontecres.wholphin.ui.theme.BenflixShapes
import com.github.damontecres.wholphin.ui.tryRequestFocus
import kotlinx.coroutines.delay
import kotlin.math.PI
import kotlin.math.roundToInt
import kotlin.math.sin

/** Everything a trip shows is in the engine, which Compose can't watch: reading the version redraws whoever asks */
@Composable
private fun EmberViewModel.trip(): EmberEngine? {
    version
    return engine
}

/** What is lying over the trip */
private enum class Over { NOTHING, PARTY, JOURNAL, SAY, SHOW }

/** The trip itself: the picture on top, the road under it, and whoever decides now with their choices */
@Composable
fun EmberPlay(
    vm: EmberViewModel,
    isTv: Boolean,
) {
    val e = vm.trip() ?: return
    var over by remember { mutableStateOf(Over.NOTHING) }
    var pickerBack by remember { mutableStateOf<(() -> Unit)?>(null) }

    // Watching a show on the side (TV only)
    val context = LocalContext.current
    val show =
        remember {
            if (isTv) {
                vm.sideShowAuth()?.let { (srv, user, token) ->
                    SideShow(context, srv, user, token).takeIf { it.available }
                }
            } else {
                null
            }
        }
    val texture = remember { TextureView(context) }
    var showOn by remember { mutableStateOf(false) }
    var shape by remember { mutableFloatStateOf(16f / 9f) }
    val main = remember { Handler(Looper.getMainLooper()) }
    DisposableEffect(Unit) {
        onDispose {
            show?.stop()
            vm.musicPaused = false
        }
    }

    fun stopShow() {
        show?.stop()
        showOn = false
        vm.musicPaused = false
    }

    fun startShow(item: SideShowItem) {
        val s = show ?: return
        showOn = true
        vm.musicPaused = true
        s.play(
            item = item,
            view = texture,
            onShape = { v -> main.post { shape = v.coerceIn(1f, 2.6f) } },
            onEnded = {
                Thread {
                    val next = runCatching { s.nextEpisode(item) }.getOrNull()
                    main.post { if (next != null) startShow(next) else stopShow() }
                }.start()
            },
        )
    }

    BackHandler {
        when (over) {
            Over.NOTHING -> over = if (e.state.phase == Phase.OVER) Over.JOURNAL else Over.PARTY
            Over.SHOW -> pickerBack?.invoke() ?: run { over = Over.NOTHING }
            else -> over = Over.NOTHING
        }
    }

    Box(Modifier.fillMaxSize()) {
        when (over) {
            Over.PARTY -> {
                PartyPage(
                    vm = vm,
                    isTv = isTv,
                    showWords =
                        if (show == null) {
                            null
                        } else if (showOn) {
                            "Stop the show"
                        } else {
                            "Watch a show too"
                        },
                    onShow = {
                        if (showOn) {
                            stopShow()
                            over = Over.NOTHING
                        } else {
                            over = Over.SHOW
                        }
                    },
                    onJournal = { over = Over.JOURNAL },
                    onSay = { over = Over.SAY },
                    onClose = { over = Over.NOTHING },
                )
            }

            Over.JOURNAL -> {
                JournalPage(vm, isTv) { over = Over.NOTHING }
            }

            Over.SAY -> {
                SayPage(vm, isTv) { over = Over.NOTHING }
            }

            else -> {
                TripPage(vm, isTv, active = over == Over.NOTHING, onParty = { over = Over.PARTY }, onJournal = { over = Over.JOURNAL })
            }
        }
        if (showOn) {
            Box(
                Modifier
                    .align(Alignment.TopEnd)
                    .padding(top = 88.dp, end = SIDE.dp)
                    .width(330.dp)
                    .aspectRatio(shape)
                    .border(2.dp, BenflixColors.Line, BenflixShapes.Small)
                    .background(Color.Black),
            ) {
                AndroidView(factory = { texture }, modifier = Modifier.fillMaxSize())
            }
        }
        if (over == Over.SHOW) {
            val pickFocus = remember { FocusRequester() }
            ShowPicker(
                show = show,
                isTv = isTv,
                tint = BenflixColors.Raised,
                firstFocus = pickFocus,
                registerBack = { pickerBack = it },
                onPick = { item ->
                    over = Over.NOTHING
                    startShow(item)
                },
                onCancel = { over = Over.NOTHING },
            )
            LaunchedEffect(Unit) { pickFocus.tryRequestFocus() }
        }
    }
}

@Composable
private fun TripPage(
    vm: EmberViewModel,
    isTv: Boolean,
    active: Boolean,
    onParty: () -> Unit,
    onJournal: () -> Unit,
) {
    val e = vm.trip() ?: return
    if (isTv) {
        GameStage {
            val now = vm.trip() ?: return@GameStage
            when (now.state.phase) {
                Phase.FORK -> {
                    ForkPage(vm, isTv = true, active = active)
                }

                else -> {
                    Column(Modifier.fillMaxSize()) {
                        ScenePicture(vm, isTv = true, modifier = Modifier.fillMaxWidth().weight(1f))
                        RoadOfLight(roadDone(now), now.state.legs, SIDE.dp, Modifier.fillMaxWidth().height(26.dp))
                        Column(
                            Modifier
                                .fillMaxWidth()
                                .heightIn(min = 214.dp)
                                .padding(start = SIDE.dp, end = SIDE.dp, top = 8.dp, bottom = 26.dp),
                        ) {
                            Below(vm, isTv = true, active = active, onParty = onParty, onJournal = onJournal)
                        }
                    }
                }
            }
        }
    } else if (e.state.phase == Phase.FORK) {
        GamePhone { ForkPage(vm, isTv = false, active = active) }
    } else {
        Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState())) {
            ScenePicture(vm, isTv = false, modifier = Modifier.fillMaxWidth().height(300.dp))
            RoadOfLight(roadDone(e), e.state.legs, 18.dp, Modifier.fillMaxWidth().height(26.dp))
            Column(Modifier.fillMaxWidth().padding(start = 18.dp, end = 18.dp, top = 10.dp, bottom = 24.dp)) {
                Below(vm, isTv = false, active = active, onParty = onParty, onJournal = onJournal)
            }
        }
    }
}

// -----------------------------------------------------------------------------------------------
// The picture and the road

/** Places with a road through them, so the cart is there too when something happens */
private val RoadScenes =
    setOf(
        "fields",
        "castle",
        "elfwood",
        "darkwood",
        "snow",
        "hills",
        "mountain",
        "mushroom",
        "ashen",
        "turtle",
        "road",
        "forest",
        "rain",
        "fog",
        "village",
        "meadow",
        "bandits",
    )

private fun sceneFor(e: EmberEngine): Pair<String, SceneOpts> {
    val st = e.state
    val base =
        SceneOpts(
            weather = st.weather,
            party = e.active.size,
            pet = e.hasPet,
            cartLook = st.setup.cart,
            egg = e.eggHere,
            hatched = e.hatched,
            season = e.season,
        )
    val ev = e.currentEvent
    return when (st.phase) {
        Phase.EVENT, Phase.RESULT -> {
            if (ev != null) {
                val scene = ev.scene ?: e.land.scene
                scene to base.copy(creature = ev.creature?.let { e.story.creature(it)?.art }, cart = scene in RoadScenes)
            } else {
                (e.currentStop?.scene ?: e.land.scene) to base.copy(cart = e.currentStop == null)
            }
        }

        Phase.STOP, Phase.MARKET -> {
            (e.currentStop?.scene ?: e.land.scene) to base
        }

        Phase.CAMP -> {
            "camp" to base
        }

        Phase.OVER -> {
            (e.endingDef?.scene ?: "peak") to base.copy(weather = "clear")
        }

        else -> {
            e.land.scene to base.copy(cart = true)
        }
    }
}

/** How far along the whole road the party is, from 0 to 1 */
private fun roadDone(e: EmberEngine): Float {
    val st = e.state
    if (st.phase == Phase.OVER && e.endingDef?.arrived == true) return 1f
    val leg = if (st.legMiles == 0) 0f else st.miles.toFloat() / st.legMiles
    return ((e.legIndex + leg) / st.legs.coerceAtLeast(1)).coerceIn(0f, 1f)
}

@Composable
private fun ScenePicture(
    vm: EmberViewModel,
    isTv: Boolean,
    modifier: Modifier = Modifier,
) {
    val e = vm.trip() ?: return
    val st = e.state
    val (key, opts) = sceneFor(e)
    val done = st.phase == Phase.OVER
    Box(modifier.clipToBounds()) {
        WideScene(key, opts.copy(crt = vm.crt), Modifier.fillMaxSize())
        Box(Modifier.fillMaxWidth().height(120.dp).background(TopShade))
        Row(
            Modifier.fillMaxWidth().padding(
                start = if (isTv) SIDE.dp else 18.dp,
                end = if (isTv) SIDE.dp else 18.dp,
                top = if (isTv) 24.dp else 16.dp,
            ),
        ) {
            Column(Modifier.weight(1f)) {
                Words(
                    when (st.phase) {
                        Phase.STOP, Phase.MARKET -> e.currentStop?.name
                        Phase.EVENT -> e.currentEvent?.title
                        Phase.RESULT -> e.currentEvent?.title ?: e.currentStop?.name
                        Phase.CAMP -> "Camp for the night"
                        Phase.OVER -> e.endingDef?.title
                        else -> null
                    } ?: e.land.name,
                    if (isTv) 26.sp else 20.sp,
                    weight = FontWeight.SemiBold,
                    lines = if (isTv) 1 else 2,
                )
                val left = st.legMiles - st.miles
                Words(
                    if (done) {
                        "${e.land.name}, day ${st.day}"
                    } else {
                        "Day ${st.day}, ${e.season}" + if (st.phase == Phase.TRAVEL && left > 0) ". $left miles to go here." else ""
                    },
                    15.sp,
                    color = BenflixColors.Soft,
                    lines = 1,
                )
            }
            Row(horizontalArrangement = Arrangement.spacedBy(if (isTv) 26.dp else 14.dp), modifier = Modifier.padding(start = 12.dp)) {
                if (done) {
                    TopNumber("%,d".format(st.score), if (vm.newBest) "Points, a new best" else "Points", isTv)
                } else {
                    TopNumber("${st.food}", "Food", isTv, low = st.food < e.active.size * 4)
                    TopNumber("${st.gold}", "Gold", isTv)
                    when {
                        e.hatched -> TopNumber("Ember", "Hatched", isTv)
                        !e.eggHere -> TopNumber("Gone", "Egg", isTv, low = true)
                        else -> TopNumber("${st.warmth}", if (isTv) "Egg warmth" else "Egg", isTv, low = st.warmth <= 3)
                    }
                }
            }
        }
    }
}

private val TopShade = Brush.verticalGradient(listOf(Color(0xE60C0D12), Color(0x990C0D12), Color.Transparent))

@Composable
private fun TopNumber(
    value: String,
    label: String,
    isTv: Boolean,
    low: Boolean = false,
) {
    Column(horizontalAlignment = Alignment.End) {
        Words(
            value,
            if (isTv) 24.sp else 19.sp,
            weight = FontWeight.SemiBold,
            color = if (low) EmberBad else BenflixColors.Text,
            lines = 1,
        )
        Words(label, if (isTv) 15.sp else 13.sp, color = BenflixColors.Soft, lines = 1)
    }
}

/** The road: five lines of light, lit as far as the party has come, with a dot for every stop */
@Composable
private fun RoadOfLight(
    done: Float,
    legs: Int,
    side: Dp,
    modifier: Modifier = Modifier,
) {
    val far by animateFloatAsState(done, tween(900), label = "road")
    val ground = BenflixColors.PlainPage
    val off = BenflixColors.Line
    val quiet = BenflixColors.Muted
    val lit = BenflixColors.Text
    val path = remember { Path() }
    Canvas(modifier) {
        drawRect(ground)
        val y = size.height / 2
        val from = side.toPx()
        val wide = size.width - from * 2
        val here = from + wide * far

        fun line(i: Int): Path {
            path.rewind()
            for (n in 0..ROAD_STEPS) {
                val part = n / ROAD_STEPS.toFloat()
                val open = sin(part * PI).toFloat()
                val at = y + ((i - 2) * (1.2f + 2.6f * open) + sin(part * 8f) * 2f * open).dp.toPx()
                if (n == 0) path.moveTo(0f, at) else path.lineTo(size.width * part, at)
            }
            return path
        }
        FiveLines.indices.forEach { drawPath(line(it), off, style = Stroke(1.6.dp.toPx())) }
        clipRect(right = here) {
            FiveLines.forEachIndexed { i, light -> drawPath(line(i), light, style = Stroke(2.4.dp.toPx())) }
        }
        for (n in 0..legs) {
            val at = Offset(from + wide * n / legs, y)
            val passed = n / legs.toFloat() <= far + .001f
            drawCircle(ground, 8.dp.toPx(), at)
            if (passed) drawCircle(lit, 5.5.dp.toPx(), at) else drawCircle(quiet, 5.5.dp.toPx(), at, style = Stroke(2.dp.toPx()))
        }
        drawCircle(ground, 11.dp.toPx(), Offset(here, y))
        drawCircle(lit, 8.5.dp.toPx(), Offset(here, y))
    }
}

private const val ROAD_STEPS = 48

// -----------------------------------------------------------------------------------------------
// The words and the choices

/** Somebody's pixel face in a circle, with the aqua ring when it is their turn */
@Composable
internal fun RoundFace(
    member: Member,
    size: Dp,
    ring: Boolean = false,
) {
    PixelPortrait(
        member,
        size = size,
        modifier =
            Modifier
                .border(if (ring) 3.dp else 2.dp, if (ring) FiveLines.first() else BenflixColors.Line, CircleShape)
                .clip(CircleShape),
    )
}

/** Who decides, and what is going on. It says whose turn it is and never asks to hand the remote over. */
@Composable
private fun Say(
    who: Member?,
    head: String,
    text: String,
    isTv: Boolean,
) {
    Row(horizontalArrangement = Arrangement.spacedBy(if (isTv) 16.dp else 13.dp), modifier = Modifier.fillMaxWidth()) {
        if (who != null) RoundFace(who, if (isTv) 54.dp else 46.dp, ring = true)
        Column(Modifier.weight(1f)) {
            Words(head, 18.sp, weight = FontWeight.SemiBold, lines = 2)
            if (text.isNotBlank()) {
                val long = text.length > LONG_TEXT
                Words(
                    text,
                    if (!isTv || long) 16.sp else 19.sp,
                    color = BenflixColors.Soft,
                    lines = if (isTv) 7 else Int.MAX_VALUE,
                )
            }
        }
    }
}

private const val LONG_TEXT = 260

/** The choices, two or three beside each other on a TV and under each other on a phone */
@Composable
private fun Picks(
    acts: List<Act>,
    isTv: Boolean,
    active: Boolean,
    /** Another page of choices: the remote goes to the first one again */
    page: Any?,
    columns: Int = if (acts.size > 6) 3 else 2,
    onLit: (Act) -> Unit = {},
    onPick: (Act) -> Unit,
) {
    val first = remember { FocusRequester() }
    LaunchedEffect(page, active) {
        // A phone has no remote, so nothing is lit there
        if (active && isTv) {
            delay(60)
            first.tryRequestFocus()
        }
    }
    val cols = if (isTv) columns else 1
    Column(
        verticalArrangement = Arrangement.spacedBy(if (isTv) 6.dp else 8.dp),
        modifier = if (isTv) Modifier.heightIn(max = 194.dp).verticalScroll(rememberScrollState()) else Modifier,
    ) {
        acts.chunked(cols).forEachIndexed { r, row ->
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
                row.forEachIndexed { c, act ->
                    PickButton(
                        act,
                        onClick = { onPick(act) },
                        onLit = { if (it) onLit(act) },
                        modifier =
                            Modifier
                                .weight(1f)
                                .height(if (isTv) 44.dp else 54.dp)
                                .then(if (r == 0 && c == 0) Modifier.focusRequester(first) else Modifier),
                    )
                }
                repeat(cols - row.size) { Spacer(Modifier.weight(1f)) }
            }
        }
    }
}

@Composable
internal fun PickButton(
    act: Act,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    onLit: (Boolean) -> Unit = {},
) {
    GameButton(onClick, modifier, onLit = onLit) { color ->
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp),
        ) {
            Words(
                act.label,
                if (act.label.length + act.hint.length > 34) 15.sp else 18.sp,
                weight = FontWeight.SemiBold,
                color = color,
                lines = 2,
                modifier = Modifier.weight(1f),
            )
            if (act.hint.isNotEmpty()) Words(act.hint, 14.sp, color = color.copy(alpha = .72f), lines = 1)
        }
    }
}

/** "Spirits up", "+5 food": what changed, aqua when it is good */
@Composable
private fun Changes(
    changes: List<String>,
    modifier: Modifier = Modifier,
) {
    FlowRow(horizontalArrangement = Arrangement.spacedBy(24.dp), modifier = modifier) {
        changes.take(6).forEach { c ->
            val bad = c.startsWith("-") || BadWords.any { it in c.lowercase() }
            Words(
                c.replaceFirstChar { it.uppercase() },
                17.sp,
                weight = if (bad) FontWeight.Normal else FontWeight.SemiBold,
                color = if (bad) BenflixColors.Soft else FiveLines.first(),
                lines = 1,
            )
        }
    }
}

private val BadWords = listOf("lost", "damaged", "stolen", "down", "cools", "wilder", "disliked", "hurt", "fever")

private val PartyAct = Act("party", "Party and bag")

@Composable
private fun Below(
    vm: EmberViewModel,
    isTv: Boolean,
    active: Boolean,
    onParty: () -> Unit,
    onJournal: () -> Unit,
) {
    val e = vm.trip() ?: return
    val st = e.state
    val who = e.decider
    val gap = if (isTv) 12.dp else 16.dp
    val pick: (Act) -> Unit = { if (it.id == PartyAct.id) onParty() else vm.doAction(it.id) }
    when (st.phase) {
        Phase.TRAVEL -> {
            val text = vm.log?.text?.takeIf { it.isNotBlank() } ?: e.land.blurb
            Say(who, "${who.name}, what now?", text, isTv)
            Spacer(Modifier.height(gap))
            Picks(vm.actions() + PartyAct, isTv, active, page = "${st.day}/${st.turn}", onPick = pick)
        }

        Phase.EVENT -> {
            val ev = e.currentEvent ?: return
            val news = vm.log?.text.orEmpty()
            Say(who, "${who.name}, you decide", "$news\n${e.eventText(ev)}".trim(), isTv)
            Spacer(Modifier.height(gap))
            Picks(vm.actions(), isTv, active, page = "${st.event}/${st.day}/${st.turn}", onPick = pick)
        }

        Phase.RESULT, Phase.CAMP -> {
            val camp = st.phase == Phase.CAMP
            val head =
                when {
                    camp -> "By the fire"
                    vm.picked.isNotBlank() -> "${who.name} picked: ${vm.picked}"
                    st.event == null && st.stop == null -> "Look, the egg!"
                    else -> "${who.name} finds out"
                }
            Say(if (camp) null else who, head, st.shown?.text.orEmpty(), isTv)
            Spacer(Modifier.height(gap))
            val changes = st.shown?.changes.orEmpty()
            val go = vm.actions()
            if (isTv) {
                Row(horizontalArrangement = Arrangement.spacedBy(20.dp), verticalAlignment = Alignment.CenterVertically) {
                    Changes(changes, Modifier.weight(1f))
                    Box(Modifier.width(250.dp)) { Picks(go, isTv, active, page = st.phase, columns = 1, onPick = pick) }
                }
            } else {
                Changes(changes, Modifier.fillMaxWidth().padding(bottom = 14.dp))
                Picks(go, isTv, active, page = st.phase, onPick = pick)
            }
        }

        Phase.STOP -> {
            StopPicks(vm, isTv, active, gap, onParty)
        }

        Phase.MARKET -> {
            MarketPicks(vm, isTv, active, gap)
        }

        Phase.MINIGAME -> {
            key(st.minigame, st.day) { EmberMiniGame(st.minigame ?: "fish", isTv) { vm.minigameDone(it) } }
        }

        Phase.OVER -> {
            TheEnd(vm, isTv, active, onJournal)
        }

        Phase.FORK -> {}
    }
}

// -----------------------------------------------------------------------------------------------
// Stops: pick something to look at, then what to do with it

private enum class Step { THINGS, THING, USE, CAST }

@Composable
private fun StopPicks(
    vm: EmberViewModel,
    isTv: Boolean,
    active: Boolean,
    gap: Dp,
    onParty: () -> Unit,
) {
    val e = vm.trip() ?: return
    val s = e.currentStop ?: return
    var open by remember(s.id) { mutableStateOf<String?>(null) }
    var step by remember(s.id) { mutableStateOf(Step.THINGS) }
    val who = e.decider
    // It can be gone once somebody took it
    val thing = e.visibleThings(s).firstOrNull { it.id == open }
    val now = if (thing == null) Step.THINGS else step
    val log = vm.log
    val text = log?.text?.takeIf { it.isNotBlank() } ?: e.stopIntro(s)
    val head =
        when (now) {
            Step.THINGS -> "${who.name}, where to?"
            Step.THING -> "${who.name}, what about ${thing?.name}?"
            Step.USE -> "${who.name}, use what on ${thing?.name}?"
            Step.CAST -> "${who.name}, which spell on ${thing?.name}?"
        }
    val acts =
        when (now) {
            Step.THINGS -> {
                vm.actions() + PartyAct
            }

            Step.THING -> {
                val t = thing ?: return
                listOfNotNull(
                    if (t.person || e.hasVerb(t, Verb.TALK)) Act("talk", "Talk") else null,
                    if (e.hasVerb(t, Verb.TAKE)) Act("take", "Take it") else null,
                    if (e.hasVerb(t, Verb.USE)) Act("use", "Use something") else null,
                    if (e.state.spells.isNotEmpty()) Act("cast", "Cast a spell") else null,
                    Act("back", "Look at something else"),
                )
            }

            Step.USE -> {
                listOf(Act("with:", "Just try it")) +
                    e.state.items
                        .distinct()
                        .map { Act("with:$it", (e.story.item(it)?.name ?: it).replaceFirstChar { c -> c.uppercase() }) } +
                    Act("back", "Never mind")
            }

            Step.CAST -> {
                e.state.spells.map { Act("with:$it", e.story.spell(it)?.name ?: it) } + Act("back", "Never mind")
            }
        }
    Say(who, head, text, isTv)
    log?.changes?.takeIf { it.isNotEmpty() }?.let { Changes(it, Modifier.padding(top = 6.dp)) }
    Spacer(Modifier.height(gap))
    Picks(acts, isTv, active, page = "$now/$open", columns = if (acts.size > 4) 3 else 2) { act ->
        when {
            act.id == PartyAct.id -> {
                onParty()
            }

            now == Step.THINGS && act.id.startsWith("thing:") -> {
                open = act.id.removePrefix("thing:")
                step = Step.THING
                vm.act(Verb.LOOK, act.id.removePrefix("thing:"))
            }

            now == Step.THINGS -> {
                vm.doAction(act.id)
            }

            act.id == "back" -> {
                if (now == Step.THING) {
                    open = null
                    vm.lookAround()
                }
                step = if (now == Step.THING) Step.THINGS else Step.THING
            }

            act.id == "talk" -> {
                vm.act(Verb.TALK, thing!!.id)
            }

            act.id == "take" -> {
                vm.act(Verb.TAKE, thing!!.id)
            }

            act.id == "use" -> {
                step = Step.USE
            }

            act.id == "cast" -> {
                step = Step.CAST
            }

            else -> {
                step = Step.THING
                vm.act(if (now == Step.USE) Verb.USE else Verb.CAST, thing!!.id, act.id.removePrefix("with:").ifEmpty { null })
            }
        }
    }
}

@Composable
private fun MarketPicks(
    vm: EmberViewModel,
    isTv: Boolean,
    active: Boolean,
    gap: Dp,
) {
    val e = vm.trip() ?: return
    var about by remember { mutableStateOf("") }
    val who = e.decider
    val sell =
        e.state.items
            .distinct()
            .filter { e.sellValue(it) > 0 }
            .map { Act("sell:$it", "Sell the ${e.story.item(it)?.name ?: it}", "+${e.sellValue(it)} gold") }
    val text = about.ifBlank { vm.log?.text ?: "Pick what to buy. The gold is everyone's." }
    Say(who, "${who.name}, you have ${e.state.gold} gold", text, isTv)
    Spacer(Modifier.height(gap))
    Picks(
        vm.actions() + sell,
        isTv,
        active,
        page = "market",
        columns = 3,
        onLit = { act ->
            about =
                e.story
                    .item(act.id.removePrefix("buy:"))
                    ?.desc
                    .orEmpty()
        },
    ) { act ->
        about = ""
        if (act.id.startsWith("sell:")) vm.sell(act.id.removePrefix("sell:")) else vm.doAction(act.id)
    }
}

// -----------------------------------------------------------------------------------------------
// The road splits

@Composable
private fun ForkPage(
    vm: EmberViewModel,
    isTv: Boolean,
    active: Boolean,
) {
    val e = vm.trip() ?: return
    val st = e.state
    val who = e.decider
    val roads = st.forkOptions.map { e.story.land(it) }
    val first = remember { FocusRequester() }
    var lit by remember { mutableIntStateOf(0) }
    LaunchedEffect(active, st.route.size) {
        // A phone has no remote, so nothing is lit there
        if (active && isTv) {
            delay(60)
            first.tryRequestFocus()
        }
    }
    val note = if (roads.size == 1) "The last climb. Ember Peak is close now." else "Every road leads to Ember Peak in the end."
    val card: @Composable (Int, Modifier) -> Unit = { i, mod ->
        val land = roads[i]
        val miles = (land.miles * EmberEngine.milesFactor(st.setup.length)).roundToInt()
        GameButton(
            onClick = { vm.pickFork(land.id) },
            onLit = { if (it) lit = i },
            modifier = mod.then(if (i == 0) Modifier.focusRequester(first) else Modifier),
        ) { color ->
            Column(Modifier.fillMaxSize()) {
                WideScene(land.scene, SceneOpts(season = e.season), Modifier.fillMaxWidth().weight(1f), animate = false)
                Column(Modifier.fillMaxWidth().padding(horizontal = 18.dp, vertical = 12.dp)) {
                    Words(
                        land.name,
                        if (isTv && land.name.length < 18) 21.sp else 18.sp,
                        weight = FontWeight.SemiBold,
                        color = color,
                        lines = 1,
                    )
                    Words("${e.forkLabel(land.id)}, $miles miles", 15.sp, color = color.copy(alpha = .72f), lines = 1)
                }
            }
        }
    }
    if (isTv) {
        Box(Modifier.fillMaxSize()) {
            Row(
                horizontalArrangement = Arrangement.spacedBy(16.dp),
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.at(SIDE, 28).width(WIDE.dp),
            ) {
                RoundFace(who, 54.dp, ring = true)
                Column {
                    Words("${who.name}, which way?", 28.sp, weight = FontWeight.SemiBold, lines = 1)
                    Words(note, 16.sp, color = BenflixColors.Soft, lines = 1)
                }
            }
            val wide = 276
            val step = wide + 18
            val from = (960 - (roads.size * step - 18)) / 2
            ForkLines(roads.indices.map { from + it * step + wide / 2 }, lit, Modifier.fillMaxSize())
            roads.indices.forEach { i -> card(i, Modifier.at(from + i * step, 112).width(wide.dp).height(276.dp)) }
        }
    } else {
        Row(horizontalArrangement = Arrangement.spacedBy(13.dp), verticalAlignment = Alignment.CenterVertically) {
            RoundFace(who, 46.dp, ring = true)
            Column {
                Words("${who.name}, which way?", 22.sp, weight = FontWeight.SemiBold, lines = 2)
                Words(note, 15.sp, color = BenflixColors.Soft)
            }
        }
        roads.indices.forEach { i -> card(i, Modifier.fillMaxWidth().height(200.dp)) }
    }
}

/** The road coming up from the bottom and splitting to every card. The one the remote is on is bright. */
@Composable
private fun ForkLines(
    to: List<Int>,
    lit: Int,
    modifier: Modifier = Modifier,
) {
    val path = remember { Path() }
    Canvas(modifier) {
        to.forEachIndexed { k, x ->
            FiveLines.forEachIndexed { i, light ->
                val start = (472 + i * 4).dp.toPx()
                val end = (x + (i - 2) * 9).dp.toPx()
                path.rewind()
                path.moveTo(start, 540.dp.toPx())
                path.cubicTo(start, 470.dp.toPx(), end, 500.dp.toPx(), end, 402.dp.toPx())
                drawPath(path, light, alpha = if (k == lit) 1f else .35f, style = Stroke((if (k == lit) 3f else 1.6f).dp.toPx()))
            }
        }
    }
}

// -----------------------------------------------------------------------------------------------
// The end

@Composable
private fun TheEnd(
    vm: EmberViewModel,
    isTv: Boolean,
    active: Boolean,
    onJournal: () -> Unit,
) {
    val e = vm.trip() ?: return
    val ending = e.endingDef ?: return
    var marking by remember { mutableStateOf(false) }
    val text = e.endingText(ending)
    if (marking && !vm.markLeft) {
        Words("Leave a few words here. The family finds them on their own trips.", 17.sp, color = BenflixColors.Soft)
        Spacer(Modifier.height(12.dp))
        val lines = remember { vm.markerChoices() }
        Picks(lines.mapIndexed { i, l -> Act("$i", l) } + Act("back", "Never mind"), isTv, active, page = "mark") { act ->
            act.id.toIntOrNull()?.let { vm.leaveMark(lines[it]) }
            marking = false
        }
        return
    }
    val acts =
        listOfNotNull(
            Act("again", "Go again"),
            Act("journal", "Read the journal"),
            if (vm.markLeft) null else Act("mark", "Leave a marker"),
            Act("done", "Done"),
        )
    val onPick: (Act) -> Unit = {
        when (it.id) {
            "again" -> vm.goAgain()
            "journal" -> onJournal()
            "mark" -> marking = true
            else -> vm.backToTitle()
        }
    }
    val people: @Composable (Member, Modifier) -> Unit = { m, mod ->
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically, modifier = mod) {
            RoundFace(m, 42.dp)
            Column {
                Words(m.name, 16.sp, weight = FontWeight.SemiBold, lines = 1)
                Words(e.state.deeds[m.name] ?: "Our ${skillName(m).lowercase()}", 13.sp, color = BenflixColors.Soft, lines = 1)
            }
        }
    }
    if (isTv) {
        Row(horizontalArrangement = Arrangement.spacedBy(28.dp)) {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp), modifier = Modifier.weight(1f)) {
                e.active.take(6).chunked(3).forEach { row ->
                    Row(horizontalArrangement = Arrangement.spacedBy(12.dp), modifier = Modifier.fillMaxWidth()) {
                        row.forEach { people(it, Modifier.weight(1f)) }
                        repeat(3 - row.size) { Spacer(Modifier.weight(1f)) }
                    }
                }
                Words(text, if (text.length > LONG_TEXT) 15.sp else 17.sp, color = BenflixColors.Soft, lines = 7)
            }
            Box(Modifier.width(210.dp)) { Picks(acts, isTv, active, page = "end", columns = 1, onPick = onPick) }
        }
    } else {
        Words(text, 16.sp, color = BenflixColors.Soft)
        Spacer(Modifier.height(16.dp))
        e.active.forEach { people(it, Modifier.fillMaxWidth().padding(bottom = 10.dp)) }
        Picks(acts, isTv, active, page = "end", onPick = onPick)
    }
}

internal fun skillName(m: Member): String = EmberSkills[m.role]?.first ?: "Friend"

// -----------------------------------------------------------------------------------------------
// Party and bag, the journal, and saying something

/** A page over the trip: its name, and what is on it */
@Composable
private fun OverPage(
    title: String,
    isTv: Boolean,
    content: @Composable () -> Unit,
) {
    Box(Modifier.fillMaxSize().background(BenflixColors.PlainPage)) {
        if (isTv) {
            GameStage {
                Column(
                    verticalArrangement = Arrangement.spacedBy(16.dp),
                    modifier = Modifier.fillMaxSize().padding(start = SIDE.dp, end = SIDE.dp, top = 28.dp, bottom = 26.dp),
                ) {
                    Words(title, 26.sp, weight = FontWeight.SemiBold, lines = 1)
                    content()
                }
            }
        } else {
            GamePhone {
                Words(title, 22.sp, weight = FontWeight.SemiBold, lines = 1)
                content()
            }
        }
    }
}

@Composable
private fun PartyPage(
    vm: EmberViewModel,
    isTv: Boolean,
    showWords: String?,
    onShow: () -> Unit,
    onJournal: () -> Unit,
    onSay: () -> Unit,
    onClose: () -> Unit,
) {
    OverPage("Party and bag", isTv) {
        val e = vm.trip() ?: return@OverPage
        val st = e.state
        val first = remember { FocusRequester() }
        LaunchedEffect(Unit) { if (isTv) first.tryRequestFocus() }
        val acts =
            listOfNotNull(
                Act("close", "Back to the road"),
                if (st.herbs > 0 && e.active.any { it.sick || it.health < 3 }) Act("herbs", "Use herbs", "${st.herbs} left") else null,
                Act("pace", "Speed", if (st.pace == "slow") "easy" else st.pace),
                Act("rations", "Meals", st.rations),
                if (st.phase == Phase.STOP) Act("say", "Say something") else null,
                Act("journal", "Read the journal"),
                showWords?.let { Act("show", it) },
                Act("music", "Music", if (vm.music) "on" else "off"),
                Act("crt", "Old TV look", if (vm.crt) "on" else "off"),
                Act("stop", "Save and stop"),
            )
        val buttons: @Composable (Modifier) -> Unit = { mod ->
            Column(verticalArrangement = Arrangement.spacedBy(6.dp), modifier = mod) {
                acts.forEachIndexed { i, act ->
                    PickButton(
                        act,
                        onClick = {
                            when (act.id) {
                                "close" -> onClose()
                                "herbs" -> vm.useHerbs()
                                "pace" -> vm.cyclePace()
                                "rations" -> vm.cycleRations()
                                "say" -> onSay()
                                "journal" -> onJournal()
                                "show" -> onShow()
                                "music" -> vm.toggleMusic()
                                "crt" -> vm.toggleCrt()
                                else -> vm.quit()
                            }
                        },
                        modifier =
                            Modifier
                                .fillMaxWidth()
                                .height(if (isTv) 38.dp else 50.dp)
                                .then(if (i == 0) Modifier.focusRequester(first) else Modifier),
                    )
                }
            }
        }
        if (isTv) {
            Row(horizontalArrangement = Arrangement.spacedBy(28.dp), modifier = Modifier.fillMaxSize()) {
                PartyList(vm, Modifier.weight(1f))
                BagList(vm, Modifier.weight(1.1f))
                buttons(Modifier.width(250.dp).verticalScroll(rememberScrollState()))
            }
        } else {
            PartyList(vm, Modifier.fillMaxWidth())
            BagList(vm, Modifier.fillMaxWidth())
            buttons(Modifier.fillMaxWidth())
        }
    }
}

@Composable
private fun PartyList(
    vm: EmberViewModel,
    modifier: Modifier,
) {
    val e = vm.trip() ?: return
    Column(verticalArrangement = Arrangement.spacedBy(12.dp), modifier = modifier) {
        e.active.take(6).forEach { m ->
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
                RoundFace(m, 46.dp, ring = m === e.decider)
                Column {
                    Words(m.name, 17.sp, weight = FontWeight.SemiBold, lines = 1)
                    val trait = m.traits.firstOrNull()?.let { e.story.trait(it)?.name }
                    Words(listOfNotNull(skillName(m), trait).joinToString(", "), 14.sp, color = BenflixColors.Muted, lines = 1)
                    Words(
                        when {
                            m.sick -> "Has a fever"
                            m.health >= 3 -> "Feels fine"
                            m.health == 2 -> "A bit tired"
                            else -> "Needs a rest"
                        },
                        14.sp,
                        color = if (m.sick || m.health <= 1) EmberBad else BenflixColors.Soft,
                        lines = 1,
                    )
                }
            }
        }
        e.pet?.takeIf { e.hasPet }?.let { p ->
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
                PixelPortrait(null, petId = p.id, size = 34.dp, modifier = Modifier.clip(CircleShape))
                Words(p.name, 16.sp, weight = FontWeight.SemiBold, lines = 1)
            }
        }
    }
}

@Composable
private fun BagList(
    vm: EmberViewModel,
    modifier: Modifier,
) {
    val e = vm.trip() ?: return
    val st = e.state
    Column(verticalArrangement = Arrangement.spacedBy(10.dp), modifier = modifier) {
        val spirits =
            when {
                st.spirit >= 8 -> "Everyone is in high spirits."
                st.spirit >= 4 -> "Everyone is in good spirits."
                else -> "Spirits are low. A night in camp helps."
            }
        val cart =
            when {
                st.cart >= 8 -> "The cart is in good shape."
                st.cart >= 4 -> "The cart creaks a little."
                else -> "The cart is falling apart, so it goes slowly."
            }
        val egg =
            when {
                e.hatched && e.emberReady -> "Ember can help once in this land."
                e.hatched -> "Ember helped here already. She'll be ready in the next land."
                !e.eggHere -> "The egg is gone."
                else -> "The egg hatches after about ${st.hatchIn.coerceAtLeast(1)} more warm days."
            }
        listOf(spirits, cart, egg).forEach { Words(it, 16.sp, color = BenflixColors.Soft) }
        Words("In the bag", 17.sp, weight = FontWeight.SemiBold)
        val things =
            st.items
                .groupingBy { it }
                .eachCount()
                .map { (id, n) -> (e.story.item(id)?.name ?: id) + if (n > 1) " x$n" else "" }
        val herbs = if (st.herbs > 0) listOf("${st.herbs} herbs") else emptyList()
        Words((herbs + things).joinToString().ifEmpty { "Nothing but crumbs." }, 16.sp, color = BenflixColors.Soft, lines = 6)
        if (st.spells.isNotEmpty()) {
            Words("Spells", 17.sp, weight = FontWeight.SemiBold)
            Words(st.spells.joinToString { e.story.spell(it)?.name ?: it }, 16.sp, color = BenflixColors.Soft, lines = 3)
            if (st.wild > 0) Words("Magic is getting wild. A night in camp calms it.", 14.sp, color = BenflixColors.Muted)
        }
    }
}

@Composable
private fun JournalPage(
    vm: EmberViewModel,
    isTv: Boolean,
    onClose: () -> Unit,
) {
    OverPage("The journal", isTv) {
        val e = vm.trip() ?: return@OverPage
        val first = remember { FocusRequester() }
        LaunchedEffect(Unit) { if (isTv) first.tryRequestFocus() }
        val lines = e.state.journal.takeLast(if (isTv) 24 else 200)
        if (isTv) {
            Row(horizontalArrangement = Arrangement.spacedBy(28.dp), modifier = Modifier.fillMaxWidth().height(370.dp)) {
                lines.chunked(12).forEach { half ->
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.weight(1f)) {
                        half.forEach { Words(it, 16.sp, color = BenflixColors.Soft, lines = 1) }
                    }
                }
            }
        } else {
            lines.forEach { Words(it, 16.sp, color = BenflixColors.Soft) }
        }
        WordButton(
            "Back",
            onClose,
            Modifier.width(210.dp).height(48.dp).focusRequester(first),
        )
    }
}

/** For whoever likes to try things: say or type anything at a stop ("look under the bridge") */
@Composable
private fun SayPage(
    vm: EmberViewModel,
    isTv: Boolean,
    onClose: () -> Unit,
) {
    var answer by remember { mutableStateOf("") }
    OverPage("Say something", isTv) {
        Words("Try anything, like \"look under the bridge\". Some secrets only open this way.", 17.sp, color = BenflixColors.Soft)
        TypeBox(isTv, autoFocus = true) { words -> answer = vm.type(words)?.text.orEmpty() }
        if (answer.isNotBlank()) Words(answer, 18.sp)
        WordButton("Back to the road", onClose, Modifier.width(250.dp).height(48.dp))
    }
}

/** Type a command: "look under the bridge", "use rope on well", "say the secret word" */
@Composable
fun TypeBox(
    isTv: Boolean,
    autoFocus: Boolean,
    onSend: (String) -> Unit,
) {
    var text by remember { mutableStateOf("") }
    val focus = remember { FocusRequester() }
    if (autoFocus) LaunchedEffect(Unit) { focus.tryRequestFocus() }
    val send = {
        if (text.isNotBlank()) {
            onSend(text)
            text = ""
        }
    }
    val voice =
        rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) { result ->
            result.data
                ?.getStringArrayListExtra(RecognizerIntent.EXTRA_RESULTS)
                ?.firstOrNull()
                ?.let { onSend(it) }
        }
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        modifier = Modifier.fillMaxWidth(),
    ) {
        BasicTextField(
            value = text,
            onValueChange = { text = it.replace("\n", "").take(120) },
            singleLine = true,
            textStyle = TextStyle(fontFamily = BenflixFont, color = EmberText, fontSize = 17.sp),
            cursorBrush = SolidColor(EmberGold),
            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Send),
            keyboardActions = KeyboardActions(onSend = { send() }),
            modifier =
                Modifier
                    .weight(1f)
                    .focusRequester(focus)
                    .background(Color(0xFF15101A), BenflixShapes.Small)
                    .border(1.dp, Color(0xFF4A3A40), BenflixShapes.Small)
                    .padding(horizontal = 12.dp, vertical = 10.dp),
            decorationBox = { inner ->
                Box {
                    if (text.isEmpty()) Text("> type what to do… (look at well)", color = EmberDim.copy(alpha = 0.6f), fontSize = 17.sp)
                    inner()
                }
            },
        )
        EmberButton("Do it", onClick = send)
        if (isTv) {
            var noMic by remember { mutableStateOf(false) }
            EmberButton(if (noMic) "No mic" else "Say it", onClick = {
                try {
                    voice.launch(
                        Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH)
                            .putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
                            .putExtra(RecognizerIntent.EXTRA_PROMPT, "What do you want to do?"),
                    )
                } catch (_: ActivityNotFoundException) {
                    noMic = true
                }
            })
        }
    }
}
