package com.github.damontecres.wholphin.ui.games.oneremote

import android.content.Context
import android.graphics.BitmapFactory
import android.graphics.Paint
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.focusable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.tv.material3.Text
import com.github.damontecres.wholphin.ui.games.table.TableGame
import com.github.damontecres.wholphin.ui.games.table.TableMenu
import com.github.damontecres.wholphin.ui.theme.BenflixColors
import com.github.damontecres.wholphin.ui.theme.BenflixType
import com.github.damontecres.wholphin.ui.touch.rememberIsTv
import com.github.damontecres.wholphin.ui.tryRequestFocus
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import timber.log.Timber
import java.io.IOException
import java.util.Locale
import kotlin.math.abs
import kotlin.math.floor
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.sin

/*
 * Going down (Ben 2026-12-26): an elevator in a run-down apartment building. Let the people in, and shut the doors
 * before anything else gets there. OK is the only button. Everything moves by showing the next frame of a picture that
 * was drawn ahead of time, so an old TV only has a handful of pictures to put on the screen.
 *
 * The browser draws the same in server/web/js/bride.js.
 */

/** Everything is placed on a 960 by 540 picture. The hallway is the part between the elevator's sides. */
internal const val WIDE = 960f
internal const val HIGH = 540f
internal const val HALL_LEFT = 214f
internal const val HALL_WIDTH = 532f

/** A phone held upright shows the hallway and a sliver of the sides */
private const val TALL_LEFT = 200f
private const val TALL_WIDTH = 560f

/** From one floor to the next on the picture: the hallway, and what is between two floors */
private const val SLAB = 100f
private const val STOREY = HIGH + SLAB

private const val OPEN_MS = 450f
private const val LUNGE_MS = 260f

/** An answer stays at least this long, so a second press of OK doesn't skip it */
private const val ANSWER_MS = 900f

/** Seconds for each frame of the turning */
private const val TURN = .1f

/** Where the near edge of the hole in the ceiling and in the floor is on the picture */
private const val CEILING_EDGE = 57f
private const val FLOOR_EDGE = 445f

/** How far off the middle the windows in the doors are */
private const val WINDOW = .53f

/** Milliseconds for a ride past so many floors. A long way down goes faster. */
private fun rideTime(floors: Int): Float = min(3_400f, 1_100f + 330f * floors)

/** How much of the way is done: it starts slowly, picks up speed and slows down again */
private fun eased(part: Float): Float = part * part * (3 - 2 * part)

/** Standing and one foot up, then the other */
private val Steps = listOf(1, 0, 2, 0)

private val Lamp = Color(0xFFFF9A3C)
private val Alarm = Color(0xFFFF2A18)
private val Works = Color(0xFF4BE06A)
private val Fog = Color(0xFF7D8078)
private val Night = Color(0xFF020304)

/**
 * A picture is a strip of frames: standing, one foot up, the other foot up, and then the turning. Around the feet each
 * frame goes from [left] and [top], [width] wide and [height] high.
 */
internal enum class Strip(
    val left: Float,
    val top: Float,
    val width: Float,
    val height: Float,
    val turning: Int,
    val shadow: Float,
    /** How many frames there are before the turning */
    val still: Int = 3,
) {
    HUMAN(-110f, -505f, 220f, 525f, 0, 70f),
    FACE(-110f, -505f, 220f, 525f, 2, 70f),
    PART(-185f, -600f, 340f, 625f, 2, 70f),
    FULL(-230f, -610f, 460f, 665f, 4, 120f),
    CRAWLER(-230f, -300f, 460f, 390f, 0, 170f),
    PROP(-150f, -490f, 300f, 520f, 0, 120f, still = 2),

    /** The big one with its eyes open and shut, on the whole hallway */
    BIG(HALL_LEFT, 0f, HALL_WIDTH, HIGH, 0, 0f, still = 2),
    HAND(-150f, -130f, 320f, 560f, 0, 0f, still = 1),
    ;

    val frames: Int get() = still + turning
}

private val Look.strip: Strip
    get() =
        when (this) {
            Look.HUMAN -> Strip.HUMAN
            Look.FACE -> Strip.FACE
            Look.PART -> Strip.PART
            Look.FULL -> Strip.FULL
        }

private val Tenant.called: String
    get() =
        when (this) {
            Tenant.SUPER -> "the super"
            Tenant.NURSE -> "the night nurse"
            Tenant.HOOD -> "the kid in 4B"
            Tenant.OLD -> "Mrs. Petrak"
            Tenant.WELDER -> "the welder"
            Tenant.SINGER -> "the singer"
            Tenant.SURGEON -> "the surgeon"
            Tenant.PATIENT -> "the patient"
            Tenant.ORDERLY -> "the orderly"
            Tenant.BELLHOP -> "the bellhop"
            Tenant.WIDOW -> "the widow"
            Tenant.PIANIST -> "the piano player"
            Tenant.COOK -> "the lunch lady"
            Tenant.JANITOR -> "the janitor"
            Tenant.COACH -> "the coach"
            Tenant.DIVER -> "the diver"
            Tenant.CAPTAIN -> "the captain"
            Tenant.STOKER -> "the stoker"
        }

/** The pictures are the browser's own, by name (server/web/img/ride, copied into the app when it is built) */
internal fun picture(
    who: Tenant,
    look: Look,
): String = "${who.name}_${look.name}".lowercase()

/** What shows somebody who looks like this */
private fun Walker.picture(look: Look): String =
    when {
        trick == Trick.LOW -> "crawler"
        disguised -> "${who.name}_odd".lowercase()
        else -> picture(who, look)
    }

private fun Walker.strip(look: Look): Strip = if (trick == Trick.LOW) Strip.CRAWLER else look.strip

private val Hall.building: Building get() = Building.entries.first { this in it.halls }

/** What stands in a hallway of this building, big enough to hide in */
private val Building.prop: String get() = "prop_$name".lowercase()

private val Building.big: String get() = "big_$name".lowercase()
private val Building.hand: String get() = "hand_$name".lowercase()

internal val Hall.picture: String get() = "hall_$name".lowercase()

private val Elevator = listOf("door", "slab", "side", "panel", "arm")

/** What one stop needs, and nothing else, so an old TV never holds the whole building in memory */
private fun picturesFor(stop: Stop): Set<String> =
    buildSet {
        addAll(Elevator)
        add(stop.hall.picture)
        if (stop.prop != 0) add(stop.hall.building.prop)
        if (stop.big) add(stop.hall.building.big)
        if (stop.big || stop.stuck != 0) add(stop.hall.building.hand)
        stop.watcher?.let { add(picture(it.who, Look.FULL)) }
        stop.walkers.forEach { walker ->
            walker.looks.forEach { add(walker.picture(it.second)) }
            // It shows in full when it gets in
            if (walker.monster) add(walker.picture(Look.FULL))
        }
    }

/** A floor somebody is about to leave: the hallway, and whoever still looks in through the windows */
private class Behind(
    val stop: Stop,
    val time: Float,
    val shutAt: Float?,
) {
    val pictures: Set<String> =
        buildSet {
            add(stop.hall.picture)
            if (stop.prop != 0) add(stop.hall.building.prop)
            stop.watcher?.let { add(picture(it.who, Look.FULL)) }
            stop.walkers.filter { shutAt != null && it.arrives > shutAt }.forEach { walker ->
                add(walker.picture(walker.look(time)))
                add(walker.picture(walker.looks.last().second))
            }
        }
}

internal suspend fun loadRidePicture(
    context: Context,
    name: String,
    /** Two is half the size, for a small picture */
    from: Int = 1,
): ImageBitmap? =
    withContext(Dispatchers.Default) {
        // A device short of memory gets the picture at half the size
        listOf(1, 2, 4).filter { it >= from }.firstNotNullOfOrNull { smaller ->
            try {
                context.assets
                    .open("ride/$name.webp")
                    .use { BitmapFactory.decodeStream(it, null, BitmapFactory.Options().apply { inSampleSize = smaller }) }
                    ?.asImageBitmap()
            } catch (ex: OutOfMemoryError) {
                Timber.w(ex, "No memory for an elevator picture at 1/%d", smaller)
                null
            } catch (ex: IOException) {
                Timber.w(ex, "Couldn't read the elevator picture %s", name)
                null
            }
        }
    }

/** What the painter needs besides the game itself */
private class Scene {
    var doors = 1f
    var shake = 0f
    var lunge = 0f

    /** The floor above, and how many floors are behind us. Only while the elevator moves. */
    var behind: Behind? = null
    var gone = 0f

    /** Milliseconds since the last thing happened */
    var age = 0f
}

private enum class Phase { RIDING, HALL, SHUT, OVER }

/** Which ride: down one of the buildings, or one of the two that go through more of them */
private data class RidePick(
    val kind: RideKind,
    val building: Building = Building.APARTMENTS,
    /** The floors of today's ride */
    val given: List<Stop>? = null,
) {
    val title: String
        get() =
            when (kind) {
                RideKind.WHOLE -> building.title
                RideKind.ENDLESS -> ENDLESS
                RideKind.TODAY -> TODAY
            }
}

/** Which ride first, and then one after another until somebody picks another one or leaves */
@Composable
internal fun GoingDownGame(leave: () -> Unit) {
    val context = LocalContext.current
    val scores = remember { RideScores(context.getSharedPreferences("benflix_games", Context.MODE_PRIVATE)) }
    var pick by remember { mutableStateOf<RidePick?>(null) }
    var wall by remember { mutableStateOf(false) }
    var ride by remember { mutableIntStateOf(0) }
    val today by produceState<List<Stop>?>(null) { value = RideDays.today(context) }
    val now = pick
    when {
        wall -> {
            LobbyWall(scores.wall, onLeave = { wall = false })
        }

        now == null -> {
            PickRide(
                scores = scores,
                today = today != null,
                onPick = {
                    scores.last = it
                    pick = RidePick(RideKind.WHOLE, it)
                },
                onEndless = { pick = RidePick(RideKind.ENDLESS) },
                onToday = { pick = RidePick(RideKind.TODAY, given = today) },
                onWall = { wall = true },
                onLeave = leave,
            )
        }

        else -> {
            key(ride) { Ride(now, scores, again = { ride += 1 }, change = { pick = null }, leave = leave) }
        }
    }
}

@Composable
private fun Ride(
    pick: RidePick,
    scores: RideScores,
    again: () -> Unit,
    change: () -> Unit,
    leave: () -> Unit,
) {
    val context = LocalContext.current
    val isTv = rememberIsTv()
    val game = remember { RideGame(building = pick.building, kind = pick.kind, given = pick.given) }
    val scene = remember { Scene() }
    val before = remember { scores.best(pick.kind, pick.building) }
    var phase by remember { mutableStateOf(Phase.RIDING) }
    var pictures by remember { mutableStateOf(emptyMap<String, ImageBitmap>()) }
    // The stop whose pictures are here, or could not be loaded at all
    var loaded by remember { mutableStateOf<Stop?>(null) }
    // Counts every time somebody gets in or the doors are shut
    var version by remember { mutableIntStateOf(0) }
    // Read only while drawing, so a new frame draws the picture again and nothing else
    var frame by remember { mutableIntStateOf(0) }
    var floor by remember { mutableIntStateOf(game.stop.floor + 3) }
    val focus = remember { FocusRequester() }

    // The floor they ride away from
    var behind by remember { mutableStateOf(Behind(Stop(game.stop.floor + 3, game.stop.hall, emptyList()), 0f, null)) }

    // The floor above lets go of its pictures as soon as the doors are open
    LaunchedEffect(game.stop, phase == Phase.RIDING) {
        val wanted = if (phase == Phase.RIDING) picturesFor(game.stop) + behind.pictures else picturesFor(game.stop)
        val kept = pictures.filterKeys { it in wanted }
        pictures = kept
        pictures = kept + (wanted - kept.keys).mapNotNull { name -> loadRidePicture(context, name)?.let { name to it } }
        loaded = game.stop
    }

    OneRemotePage(TableGame.GOING_DOWN.title, version, phase == Phase.OVER, again, leave, listOf(ANOTHER to change)) { menu, wide ->
        val paused by rememberUpdatedState(menu)
        LaunchedEffect(menu, phase) { if (!menu && phase != Phase.OVER) focus.tryRequestFocus() }
        LaunchedEffect(Unit) {
            var was = withFrameNanos { it }
            while (phase != Phase.OVER) {
                withFrameNanos { now ->
                    // A slow frame, the menu or another app in between doesn't move anybody
                    val passed = min(50f, (now - was) / 1_000_000f)
                    was = now
                    if (!paused) {
                        scene.age += passed
                        when (phase) {
                            Phase.RIDING -> {
                                // The doors stay shut until everybody behind them can be drawn
                                val floors = behind.stop.floor - game.stop.floor
                                val ride = rideTime(floors)
                                if (loaded !== game.stop) scene.age = min(scene.age, ride - 1f)
                                val part = min(1f, scene.age / ride)
                                scene.behind = behind
                                // Stuck between two floors is half a floor short
                                val first = if (behind.stop.stuck != 0) -.5f else 0f
                                val end = if (game.stop.stuck != 0) floors - .5f else floors.toFloat()
                                scene.gone = first + (end - first) * eased(part)
                                floor = min(behind.stop.floor, (behind.stop.floor - scene.gone).roundToInt())
                                scene.shake = if (part < 1f) sin(scene.age / 38f) * 1.4f else 0f
                                // The big one holds them before they are all the way open
                                val wide = if (game.stop.big) .8f else 1f
                                scene.doors = if (part < 1f) 1f else 1f - wide * min(1f, (scene.age - ride) / OPEN_MS)
                                scene.lunge = 0f
                                if (scene.age > ride + OPEN_MS) {
                                    game.open()
                                    scene.age = 0f
                                    scene.behind = null
                                    phase = Phase.HALL
                                }
                            }

                            Phase.HALL -> {
                                // Really close: everything slows down
                                val happened = game.tick(passed / 1_000f * if (game.slow) .3f else 1f)
                                scene.doors = game.doors
                                if (happened) version++
                                if (game.step == RideGame.Step.SHUT) {
                                    scores.hang(game.wall)
                                    scene.age = 0f
                                    phase = Phase.SHUT
                                }
                            }

                            Phase.SHUT -> {
                                val hit = min(1f, scene.age / LUNGE_MS)
                                val inside = game.monster != null || game.caught
                                scene.doors =
                                    if (game.caught) {
                                        0f
                                    } else if (inside) {
                                        .18f
                                    } else {
                                        1f
                                    }
                                scene.lunge = if (inside) hit else 0f
                                scene.shake = sin(scene.age / 14f) * 5f * (1f - hit)
                            }

                            Phase.OVER -> {}
                        }
                        frame++
                    }
                }
            }
        }
        val act: () -> Unit = {
            when (phase) {
                Phase.HALL -> {
                    game.press()
                }

                Phase.SHUT -> {
                    if (scene.age > ANSWER_MS) {
                        val left = Behind(game.stop, game.time + scene.age / 1_000f, game.shutAt)
                        game.next()
                        scene.age = 0f
                        if (game.step == RideGame.Step.OVER) {
                            scores.keep(pick.kind, pick.building, game.saved)
                            phase = Phase.OVER
                        } else {
                            behind = left
                            phase = Phase.RIDING
                        }
                        version++
                    }
                }

                else -> {}
            }
        }
        val latest by rememberUpdatedState(act)
        val saved = remember(version) { game.saved }
        val with =
            remember(version) {
                game.helpers.values.joinToString { it.called }
            }
        val unit = if (wide) min(maxWidth.value / WIDE, maxHeight.value / HIGH) else maxWidth.value / TALL_WIDTH
        val score = @Composable { modifier: Modifier ->
            Column(modifier, horizontalAlignment = Alignment.End) {
                Text(
                    if (pick.kind ==
                        RideKind.ENDLESS
                    ) {
                        "$saved saved"
                    } else {
                        "$saved of ${RideGame.PEOPLE} saved"
                    },
                    fontSize = 22.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = BenflixColors.Text,
                )
                Text("Floor $floor", fontSize = BenflixType.small, color = BenflixColors.Text)
            }
        }
        val title = @Composable { modifier: Modifier ->
            Column(modifier) {
                Text(pick.title, fontSize = 22.sp, fontWeight = FontWeight.SemiBold, color = BenflixColors.Text)
                if (before > 0) Text("Your best: $before", fontSize = BenflixType.small, color = BenflixColors.Text)
                if (with.isNotEmpty()) Text("With you: $with", fontSize = BenflixType.small, color = BenflixColors.Text)
            }
        }
        val hint = if (isTv) "Press OK to shut the doors, but let people in first" else "Tap to shut the doors, but let people in first"
        Box(
            contentAlignment = Alignment.Center,
            modifier =
                Modifier
                    .fillMaxSize()
                    .background(Color(0xFF050505))
                    .focusRequester(focus)
                    .onPreviewKeyEvent { e ->
                        val ok = e.key == Key.DirectionCenter || e.key == Key.Enter || e.key == Key.NumPadEnter || e.key == Key.ButtonA
                        // At the moment it goes down, because the timing is the game
                        if (ok && e.type == KeyEventType.KeyDown && e.nativeKeyEvent.repeatCount == 0 && !menu) latest()
                        ok
                    }.focusable()
                    .semantics(mergeDescendants = false) {
                        role = Role.Button
                        contentDescription = "Shut the doors"
                        onClick {
                            latest()
                            true
                        }
                    }.pointerInput(Unit) {
                        awaitEachGesture {
                            awaitFirstDown()
                            latest()
                        }
                    },
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
                if (!wide) {
                    Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp)) {
                        title(Modifier.weight(1f))
                        score(Modifier)
                    }
                }
                Box(Modifier.size((if (wide) WIDE * unit else TALL_WIDTH * unit).dp, (HIGH * unit).dp).clipToBounds()) {
                    Canvas(Modifier.fillMaxSize()) {
                        if (frame < 0) return@Canvas
                        val s = size.height / HIGH
                        withTransform({
                            scale(s, s, Offset.Zero)
                            translate(if (wide) 0f else -TALL_LEFT, scene.shake)
                        }) { elevator(game, scene, pictures) }
                    }
                    if (wide) {
                        title(
                            Modifier.align(Alignment.TopStart).padding(start = (22 * unit).dp, top = (18 * unit).dp).width((170 * unit).dp),
                        )
                        score(Modifier.align(Alignment.TopEnd).padding(end = (22 * unit).dp, top = (18 * unit).dp))
                        Text(
                            if (phase == Phase.HALL && game.stop.stuck != 0) "--" else "$floor",
                            fontSize = (32 * unit).sp,
                            lineHeight = (46 * unit).sp,
                            fontWeight = FontWeight.SemiBold,
                            color = Lamp,
                            textAlign = TextAlign.Center,
                            modifier = Modifier.offset((818 * unit).dp, (164 * unit).dp).width((72 * unit).dp),
                        )
                    }
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        modifier =
                            Modifier
                                .align(Alignment.BottomCenter)
                                .fillMaxWidth(if (wide) .52f else .92f)
                                .padding(bottom = (34 * unit).dp),
                    ) {
                        when (phase) {
                            Phase.SHUT -> {
                                val (big, small) = remember(version) { verdict(game) }
                                Said(big, small)
                                Spacer(Modifier.height(12.dp))
                                Text(
                                    if (game.monster != null || game.caught || game.last) "See how it ended" else "Keep going down",
                                    fontSize = BenflixType.rowName,
                                    fontWeight = FontWeight.SemiBold,
                                    color = Color.Black,
                                    modifier =
                                        Modifier
                                            .background(
                                                Color.White,
                                                RoundedCornerShape(14.dp),
                                            ).padding(horizontal = 26.dp, vertical = 13.dp),
                                )
                            }

                            Phase.HALL -> {
                                val hits = remember(version) { game.big?.hits }
                                val press = if (isTv) "Press OK" else "Tap"
                                if (remember(version) { game.step == RideGame.Step.ARM }) {
                                    Said("Its arm is in the doors!", "$press as fast as you can")
                                } else if (hits == 3) {
                                    Said(null, "$press as fast as you can!")
                                } else if (hits != null) {
                                    val so = if (hits > 0) "$hits of 3 hits" else "It never stops pulling"
                                    Said(null, "$press when all its eyes are shut. $so")
                                } else if (game.stop.stuck != 0) {
                                    val works = remember(version) { game.time >= game.stop.works }
                                    Said(null, if (works) "$press now!" else "The doors don't work yet. Wait for the green lamp")
                                } else if (game.number == 0) {
                                    Said(null, hint)
                                }
                            }

                            Phase.RIDING -> {
                                val warning = game.stop.warning
                                if (warning != null) Said(null, warning)
                            }

                            else -> {}
                        }
                    }
                }
            }
        }
        if (phase == Phase.OVER) {
            // The last press of OK must not start the next ride
            var shown by remember { mutableStateOf(false) }
            LaunchedEffect(Unit) {
                delay(350)
                shown = true
            }
            if (shown) {
                val (big, lines) = remember { ending(game, before, game.closest?.let { scores.close(it.first) } == true) }
                TableMenu(big, lines, listOf("Ride again" to again, ANOTHER to change, "Leave" to leave))
            }
        }
    }
}

@Composable
private fun Said(
    big: String?,
    small: String,
) {
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = Modifier.background(Color(0xD1050505), RoundedCornerShape(14.dp)).padding(horizontal = 20.dp, vertical = 11.dp),
    ) {
        if (big != null) {
            Text(
                big,
                fontSize = 26.sp,
                lineHeight = 32.sp,
                fontWeight = FontWeight.SemiBold,
                color = Color.White,
                textAlign = TextAlign.Center,
            )
        }
        Text(small, fontSize = 18.sp, lineHeight = 24.sp, color = Color.White, textAlign = TextAlign.Center)
    }
}

private val Trouble.warning: String
    get() =
        when (this) {
            Trouble.POWER -> "The power is out on this floor"
            Trouble.SMOKE -> "This floor is full of smoke"
            Trouble.SPRINKLERS -> "The sprinklers are on, so everybody runs"
            Trouble.STICKY -> "The doors stick here. They shut slowly, so press early"
            Trouble.LAMPS -> "The lamps go out one by one down here"
        }

/** What to know before the doors open */
private val Stop.warning: String?
    get() =
        when {
            big -> "Something big is waiting down there"
            stuck != 0 -> "The elevator is stuck between two floors"
            walkers.any { it.trick == Trick.WAITS } -> "It got here first. Be quick with the doors"
            else -> trouble?.warning
        }

private val Watcher.seen: String
    get() =
        when (stage) {
            1 -> "Something at the far end is watching you."
            2 -> "The same one again. It follows you down."
            else -> "It's at the glass now."
        }

private fun seconds(time: Float) = String.format(Locale.US, "%.2f seconds", max(.01f, time))

private val Building.hiding: String
    get() =
        when (this) {
            Building.APARTMENTS -> "in the trash bin"
            Building.HOSPITAL -> "under the sheet"
            Building.HOTEL -> "in the trunk"
            Building.SCHOOL -> "in the locker"
            Building.SHIP -> "in the barrel"
        }

private val Disguise.clue: String
    get() =
        when (this) {
            Disguise.MASK -> "It was only a paper mask."
            Disguise.HELMET -> "It was only a welding mask."
            Disguise.BOXES -> "Somebody human was behind those boxes."
        }

/** What a monster with a trick did */
private fun Walker.told(
    trick: Trick,
    inside: Boolean,
    stop: Stop,
): String {
    val building = stop.hall.building
    val name = who.called.replaceFirstChar { it.uppercase() }
    return when (trick) {
        Trick.CEILING -> {
            if (inside) "It was on the ceiling the whole time." else "$name was on the ceiling."
        }

        Trick.TWIN -> {
            if (inside) "There were two of them. That wasn't ${who.called}." else "Only one of them was ${who.called}."
        }

        Trick.DARK -> {
            "It only moves when the lights are out."
        }

        Trick.INSIDE -> {
            "It was hiding ${building.hiding}."
        }

        Trick.LOW -> {
            if (inside) "It crawled in over the floor." else "Something was crawling over the floor."
        }

        Trick.BACK -> {
            "$name came back changed."
        }

        Trick.CHASE -> {
            if (inside) "It was right behind them." else "$name was right behind them."
        }

        Trick.WAITS -> {
            if (inside) "It was waiting for you." else "It followed you all the way down."
        }

        Trick.GAP -> {
            val where = if (stop.stuck < 0) "from the floor above" else "from the floor below"
            if (inside) "It came in $where." else "Something looked in $where."
        }
    }
}

/** What somebody new does for the rest of the ride */
private fun joins(who: Tenant): String? {
    val name = who.called.replaceFirstChar { it.uppercase() }
    return when (who.helps) {
        Helper.DOORS -> "$name oils the doors. They shut faster now."
        Helper.LIGHT -> "$name has a light for the dark floors."
        Helper.BACK -> "$name will run back for somebody, once."
        null -> null
    }
}

private const val ALONE = "Nobody else was there."

/** What just happened, and who is good for something from now on */
private fun verdict(game: RideGame): Pair<String, String> {
    var (big, small) = happened(game)
    val more = if (game.monster == null) game.joined?.let { joins(it) } ?: game.stop.watcher?.seen else null
    if (game.monster == null && game.left == 0 && game.fetched == null && game.big == null) {
        val hair = game.hair
        if (hair != null) {
            big = "By a hair!"
            small = "${seconds(hair)}. $small"
        } else if (game.squeezed && game.reaches == null) {
            big = "Squeezed in!"
        }
    }
    return big to
        when {
            more == null -> small
            small == ALONE -> more
            else -> "$small $more"
        }
}

/** In two short lines */
private fun happened(game: RideGame): Pair<String, String> {
    if (game.caught) {
        return "It pulled the doors off!" to
            if (game.big?.arm != null) "Press faster when the last arm reaches in." else "Wait until all of its eyes are shut."
    }
    if (game.big != null) return "It let go!" to "Three hits were enough."
    game.fetched?.let { (who, lost) ->
        return "Saved!" to "${who.called.replaceFirstChar { it.uppercase() }} ran back for ${lost.called}."
    }
    game.reaches?.let {
        return if (game.monster != null) {
            "It got in!" to "Its arm was in the doors. Press faster next time."
        } else {
            "Pushed it out!" to "${it.who.called.replaceFirstChar { c -> c.uppercase() }} had an arm in the doors."
        }
    }
    val monster = game.stop.walkers.firstOrNull { it.monster }
    val name = monster?.who?.called.orEmpty()
    val late =
        game.stop.walkers
            .filter { !it.monster }
            .takeLast(game.left)
            .joinToString(" and ") { it.who.called }
    val through =
        when (monster?.way) {
            Way.CEILING -> "came through the ceiling"
            Way.DOOR -> "broke through the door"
            Way.FLOOR -> "came up through the floor"
            else -> null
        }?.let { "${name.replaceFirstChar { c -> c.uppercase() }} $it." }
    val tricky = monster?.trick?.let { monster.told(it, game.monster != null, game.stop) }
    val odd =
        game.stop.walkers
            .lastOrNull { !it.monster }
            ?.takeIf { it.disguised && game.left == 1 }
            ?.who
            ?.disguise
    return when {
        game.monster != null && tricky != null -> "It got in!" to tricky
        game.monster != null -> "It got in!" to "That wasn't $name anymore."
        odd != null -> "Too soon!" to "You left $late behind. ${odd.clue}"
        game.left > 0 -> "Too soon!" to "You left $late behind."
        tricky != null -> (if (game.aboard > 0) "Just in time!" else "Good call!") to tricky
        game.aboard > 0 && monster != null -> "Just in time!" to (through ?: "${name.replaceFirstChar { it.uppercase() }} didn't get in.")
        game.aboard > 0 -> (if (game.aboard > 1) "Both are safe" else "Safe!") to ALONE
        through != null -> "Good call!" to through
        monster?.who == Tenant.OLD -> "Good call!" to "Mrs. Petrak is not herself anymore."
        else -> "Good call!" to "${name.replaceFirstChar { it.uppercase() }} is not a person anymore."
    }
}

private fun ending(
    game: RideGame,
    before: Int,
    /** Whether the closest call of this ride is the closest there ever was */
    record: Boolean,
): Pair<String, List<String>> {
    val left = RideGame.PEOPLE - game.saved
    val endless = game.kind == RideKind.ENDLESS
    val title =
        when {
            game.caught -> "The big one got in"
            game.monster != null -> "You let it in"
            left == 0 -> "Everybody got out!"
            else -> "You made it down!"
        }
    return title to
        listOfNotNull(
            if (endless) {
                "${game.saved} people saved, ${game.stops.first().floor - game.stop.floor} floors down"
            } else {
                "${game.saved} of ${RideGame.PEOPLE} people saved"
            },
            when {
                endless -> null
                game.caught || game.monster != null -> "The ride ended on floor ${game.stop.floor}."
                left == 0 -> null
                left == 1 -> "One person is still up there."
                else -> "$left people are still up there."
            },
            calls(game, record),
            if (game.saved > before) "That's your best ride!" else "Your best is $before.",
        )
}

private fun calls(
    game: RideGame,
    record: Boolean,
): String? {
    if (game.calls == 0) return null
    val all = if (game.calls == 1) "One close call" else "${game.calls} close calls"
    val (time, floor) = game.closest ?: return all
    return "$all. The closest: ${seconds(time)}, on floor $floor" + if (record) ". Your closest ever!" else ""
}

private const val ANOTHER = "Another ride"

internal fun DrawScope.put(
    image: ImageBitmap?,
    x: Float,
    y: Float,
    width: Float,
    height: Float,
) {
    if (image == null) return
    translate(x, y) { drawImage(image, dstSize = IntSize(width.roundToInt(), height.roundToInt())) }
}

/** One frame of somebody's strip, with the feet at 0, 0 */
internal fun DrawScope.body(
    image: ImageBitmap?,
    strip: Strip,
    frame: Int,
    alpha: Float = 1f,
) {
    if (image == null) return
    val one = image.width / strip.frames
    drawImage(
        image,
        srcOffset = IntOffset(one * frame, 0),
        srcSize = IntSize(one, image.height),
        dstOffset = IntOffset(strip.left.toInt(), strip.top.toInt()),
        dstSize = IntSize(strip.width.toInt(), strip.height.toInt()),
        alpha = alpha,
    )
}

private inline fun DrawScope.mirrored(crossinline block: DrawScope.() -> Unit) =
    withTransform({
        translate(WIDE, 0f)
        scale(-1f, 1f, Offset.Zero)
    }) { block() }

/** The hallway, whoever is in it, the doors and the elevator's sides, on a 960 by 540 picture */
private fun DrawScope.elevator(
    game: RideGame,
    scene: Scene,
    pictures: Map<String, ImageBitmap>,
) {
    val doors = scene.doors
    val behind = scene.behind
    if (behind != null) {
        val floors = behind.stop.floor - game.stop.floor
        val first = floor(scene.gone).toInt()
        for (k in first..min(floors, first + 1)) {
            val y = (k - scene.gone) * STOREY
            if (y >= HIGH) continue
            translate(0f, y) {
                when {
                    k == 0 && behind.stop.stuck == 0 -> storey(behind.stop, behind.time + scene.age / 1_000f, behind.shutAt, pictures)
                    k <= 0 -> hall(behind.stop, pictures)
                    k == floors || k % 2 == 1 || (game.stop.stuck != 0 && k == floors - 1) -> hall(game.stop, pictures)
                    else -> hall(behind.stop, pictures)
                }
                // Nobody changed the bulbs here
                if (k in 1 until floors && (behind.stop.floor + k * 7) % 3 == 0) {
                    drawRect(Color.Black, Offset(HALL_LEFT, 0f), Size(HALL_WIDTH, HIGH), alpha = .72f)
                }
                put(pictures["slab"], HALL_LEFT, HIGH, HALL_WIDTH, SLAB)
            }
        }
    } else {
        val after = if (game.step != RideGame.Step.HALL && game.monster == null) scene.age / 1_000f else 0f
        storey(
            game.stop,
            game.time + after,
            game.shutAt,
            pictures,
            game.big,
            Helper.LIGHT in game.helpers,
            if (game.step == RideGame.Step.ARM) game.reaches else null,
        )
    }
    if (doors > 0f) {
        val x = HALL_LEFT - HALL_WIDTH / 2 * (1f - doors)
        val door = pictures["door"]
        put(door, x, 0f, HALL_WIDTH / 2, HIGH)
        mirrored { put(door, x, 0f, HALL_WIDTH / 2, HIGH) }
    }
    val big = game.big
    val arm = game.arm ?: big?.arm
    if (behind == null && arm != null && !arm.out && !arm.inside) caught(arm, if (big != null) 1.45f else 1f, pictures)
    if (big != null && !big.won && big.arm == null) hands(game.building, big, doors, pictures)
    val monster = game.monster
    if (game.caught && scene.lunge > 0f) {
        drawRect(Color(0xFF460404), Offset(HALL_LEFT, 0f), Size(HALL_WIDTH, HIGH), alpha = .55f * scene.lunge)
        clipRect(HALL_LEFT, 0f, HALL_LEFT + HALL_WIDTH, HIGH) {
            val z = 1f + .9f * scene.lunge
            withTransform({
                translate(WIDE / 2 + sin(scene.age / 45f) * 6f, 420f)
                scale(z, z, Offset.Zero)
                translate(-WIDE / 2, -420f)
            }) { body(pictures[game.building.big], Strip.BIG, 0) }
        }
    }
    if (monster != null && scene.lunge > 0f) {
        drawRect(Color(0xFF460404), Offset(HALL_LEFT, 0f), Size(HALL_WIDTH, HIGH), alpha = .55f * scene.lunge)
        clipRect(HALL_LEFT, 0f, HALL_LEFT + HALL_WIDTH, HIGH) {
            val z = .9f + .75f * scene.lunge
            withTransform({
                translate(WIDE / 2, HIGH + 190f * scene.lunge)
                scale(z, z, Offset.Zero)
                translate(sin(scene.age / 45f) * 4f, 0f)
            }) {
                body(pictures[monster.picture(Look.FULL)], monster.strip(Look.FULL), Steps[(scene.age / 130f).toInt() % Steps.size])
            }
        }
    }
    val side = pictures["side"]
    put(side, 0f, 0f, HALL_LEFT, HIGH)
    mirrored { put(side, 0f, 0f, HALL_LEFT, HIGH) }
    put(pictures["panel"], 798f, 142f, 112f, 248f)
    // The doors work again
    if (game.step == RideGame.Step.HALL && game.stop.stuck != 0 && game.shutAt == null) {
        val works = game.time >= game.stop.works
        if (works || (game.time * 4).toInt() % 2 == 1) {
            val color = if (works) Works else Alarm
            drawCircle(color, 24f, Offset(871f, 272f), alpha = .3f)
            drawCircle(color, 12f, Offset(871f, 272f))
        }
    }
    // Something is wrong on the next floor
    if (behind != null && game.stop.warning != null && (scene.age / 350f).toInt() % 2 == 1) {
        drawCircle(Alarm, 24f, Offset(871f, 272f), alpha = .3f)
        drawCircle(Alarm, 12f, Offset(871f, 272f))
    }
}

private fun DrawScope.hall(
    stop: Stop,
    pictures: Map<String, ImageBitmap>,
) = put(pictures[stop.hall.picture], HALL_LEFT, 0f, HALL_WIDTH, HIGH)

/**
 * Whoever looks out of the elevator never stands quite still, so what is far away moves behind what is near. How far the
 * end of the hallway is off its place: at the doors nothing moves.
 */
private fun sway(time: Float) = Offset(14f * sin(time * .62f), 4f * sin(time * .93f))

private const val MESH_WIDE = 10
private const val MESH_HIGH = 15
private val mesh = FloatArray((MESH_WIDE + 1) * (MESH_HIGH + 1) * 2)

/** The same picture pulled out of its place the more the further down the hallway it shows, in one go */
private fun DrawScope.hall(
    stop: Stop,
    pictures: Map<String, ImageBitmap>,
    sway: Offset,
) {
    val image = pictures[stop.hall.picture] ?: return
    var i = 0
    for (row in 0..MESH_HIGH) {
        for (column in 0..MESH_WIDE) {
            val x = HALL_LEFT + HALL_WIDTH * column / MESH_WIDE
            val y = HIGH * row / MESH_HIGH
            val high = if (y > 220f) (y - 220f) / 320f else (220f - y) / 220f
            val near = max(abs(x - WIDE / 2) / (HALL_WIDTH / 2), high)
            mesh[i++] = x + sway.x * (1f - near)
            mesh[i++] = y + sway.y * (1f - near)
        }
    }
    drawIntoCanvas { it.nativeCanvas.drawBitmapMesh(image.asAndroidBitmap(), MESH_WIDE, MESH_HIGH, mesh, 0, null, 0, Smooth) }
}

private val Smooth = Paint(Paint.FILTER_BITMAP_FLAG)

/** One floor: the hallway and whoever is in it. Whoever came too late stands at the doors and looks in. */
private fun DrawScope.storey(
    stop: Stop,
    time: Float,
    shutAt: Float?,
    pictures: Map<String, ImageBitmap>,
    big: BigOne? = null,
    /** Somebody in the elevator has a good light */
    light: Boolean = false,
    /** Whoever has an arm in the doors stands between them */
    reaches: Walker? = null,
) {
    if (stop.stuck != 0) {
        stuck(stop, time, pictures)
        return
    }
    val sway = sway(time)
    hall(stop, pictures, sway)
    if (stop.big) {
        waiting(stop.hall.building, big, time, pictures)
        return
    }
    translate(sway.x * .43f, sway.y * .43f) {
        stop.walkers.forEach { if (it.side != 0 && time > it.appears - .15f) sideDoor(it.side) }
    }
    val all = stop.walkers + listOfNotNull(stop.watcher?.ghost(shutAt))
    val late = all.filter { shutAt != null && it.arrives > shutAt }
    // In front of a window, each at their own
    val first =
        if ((
                late
                    .firstOrNull()
                    ?.path
                    ?.last()
                    ?.lane ?: 0f
            ) < 0f
        ) {
            -WINDOW
        } else {
            WINDOW
        }
    val tall = stop.hall.building == Building.SCHOOL
    val smoky = stop.trouble == Trouble.SMOKE
    var hidden = stop.prop == 0
    var clear = !smoky
    val lamps = stop.trouble == Trouble.LAMPS
    var dimmed = !lamps
    val edge = edge(time)
    all
        .sortedByDescending { it.spot(time).depth }
        .forEach { walker ->
            val depth = walker.spot(time).depth
            // Whatever is inside comes up behind it, or steps out in front of a locker
            if (!hidden && (depth < RidePlan.PROP || (tall && walker.trick == Trick.INSIDE))) {
                hidden = true
                if (!dimmed && edge > RidePlan.PROP) {
                    dimmed = true
                    dim(time)
                }
                prop(stop, time, pictures)
            }
            if (!dimmed && depth < edge) {
                dimmed = true
                dim(time)
            }
            if (!clear && depth < 1.7f) {
                clear = true
                smoke(FarSmoke, time)
            }
            val place = late.indexOf(walker)
            if (walker.way != Way.WALK) debris(walker, time)
            walker(
                walker,
                time,
                if (walker === reaches) {
                    0f
                } else if (place < 0) {
                    null
                } else if (place % 2 == 0) {
                    first
                } else {
                    -first
                },
                tall,
                pictures,
            )
        }
    if (!hidden) prop(stop, time, pictures)
    if (!dimmed) dim(time)
    if (lamps) stop.walkers.filter { it.glows(time) && it.spot(time).depth > edge }.forEach { eyes(it, time) }
    if (!clear) smoke(FarSmoke, time)
    if (smoky) smoke(NearSmoke, time)
    if (stop.trouble == Trouble.SPRINKLERS) rain(time)
    val blink = stop.dark(time)
    if (blink || stop.trouble == Trouble.POWER) dark(stop, time, blink, light)
}

/** It fills the hallway, breathes, and comes closer when it pulls */
private fun DrawScope.waiting(
    building: Building,
    big: BigOne?,
    time: Float,
    pictures: Map<String, ImageBitmap>,
) {
    val hits = big?.hits ?: 0
    val all = Size(HALL_WIDTH, HIGH)
    val corner = Offset(HALL_LEFT, 0f)
    // With every hit it gets darker and it comes closer
    drawRect(Night, corner, all, alpha = .5f + .13f * hits)
    val near =
        if (big == null) 1f else 1f + .07f * hits + .12f * (1f - big.held) + .12f * max(0f, 1f - (big.time - big.pulledAt) / .4f)
    clipRect(HALL_LEFT, 0f, HALL_LEFT + HALL_WIDTH, HIGH) {
        withTransform({
            translate(WIDE / 2 + sway(time).x * .3f, HIGH + sin(time * (2 + hits)) * 4f)
            scale(near, near, Offset.Zero)
            translate(-WIDE / 2, -HIGH)
        }) {
            val image = pictures[building.big]
            body(image, Strip.BIG, if (big != null && big.asleep && !big.won && !big.lost) 1 else 0)
            // Only half of its eyes: a trick
            if (big?.winks == true) {
                val left = if (big.tricks % 2 == 1) HALL_LEFT else WIDE / 2
                clipRect(left, 0f, left + HALL_WIDTH / 2, HIGH) { body(image, Strip.BIG, 1) }
            }
        }
    }
    // First there is nothing, and then two eyes
    val gloom = ((2.1f - time) / .5f).coerceIn(0f, 1f)
    if (gloom > 0f || hits > 0) drawRect(Night, corner, all, alpha = max(.97f * gloom, .15f * hits))
    if (gloom > 0f && time > .7f) {
        val (left, right, y) = building.eyes
        listOf(left, right).forEach { glow(Offset(HALL_LEFT + it, y), 11f) }
    }
    val flash = if (big == null) 0f else 1f - (big.time - big.hitAt) / .18f
    if (flash > 0f) drawRect(Color(0xFFFFF0D2), corner, all, alpha = .4f * flash)
}

/** Where two eyes of the big one are, before there is any light: left, right and how far down */
private val Building.eyes: Triple<Float, Float, Float>
    get() =
        when (this) {
            Building.APARTMENTS -> Triple(190f, 346f, 238f)
            Building.HOSPITAL -> Triple(183f, 362f, 243f)
            Building.HOTEL -> Triple(225f, 306f, 222f)
            Building.SCHOOL -> Triple(127f, 405f, 254f)
            Building.SHIP -> Triple(187f, 344f, 227f)
        }

/** They hold on to the edges of the doors */
private fun DrawScope.hands(
    building: Building,
    big: BigOne,
    doors: Float,
    pictures: Map<String, ImageBitmap>,
) {
    val hand = pictures[building.hand]
    val x = HALL_LEFT + 11f + HALL_WIDTH / 2 * doors + if (big.time - big.hitAt < .3f) sin(big.time * 70f) * 6f else 0f
    clipRect(HALL_LEFT, 0f, HALL_LEFT + HALL_WIDTH, HIGH) {
        listOf(false, true).forEach { right ->
            withTransform({
                translate(if (right) WIDE - x else x, if (right) 262f else 236f)
                scale(if (right) -1.1f else 1.1f, 1.1f, Offset.Zero)
            }) { body(hand, Strip.HAND, 0) }
        }
    }
}

/** Something big enough to hide in. It shakes just before something comes out. */
private fun DrawScope.prop(
    stop: Stop,
    time: Float,
    pictures: Map<String, ImageBitmap>,
) {
    val wait = stop.walkers.firstOrNull { it.trick == Trick.INSIDE }?.let { it.appears - time } ?: 9f
    val z = 1f / RidePlan.PROP
    val shakes = if (wait > 0f && wait < 1.1f) sin(time * 60f) * 3f else 0f
    val sway = sway(time) * (1f - z)
    withTransform({
        translate(WIDE / 2 + stop.prop * RidePlan.PROP_LANE * 250f * z + shakes + sway.x, 220f + 320f * z + sway.y)
        scale(z, z, Offset.Zero)
    }) {
        drawOval(Color.Black, Offset(-Strip.PROP.shadow, -14f), Size(Strip.PROP.shadow * 2, 28f), alpha = .5f)
        body(pictures[stop.hall.building.prop], Strip.PROP, if (wait <= 0f) 1 else 0)
    }
}

/** Where a cloud of smoke is, how big it is and how much of it you can't see through */
private class Cloud(
    val x: Float,
    val y: Float,
    val radius: Float,
    val alpha: Float,
)

private val FarSmoke =
    listOf(Cloud(330f, 330f, 190f, .8f), Cloud(620f, 300f, 200f, .8f), Cloud(470f, 230f, 170f, .75f), Cloud(480f, 440f, 220f, .7f))
private val NearSmoke = listOf(Cloud(340f, 520f, 170f, .45f), Cloud(640f, 500f, 160f, .4f))

private fun DrawScope.smoke(
    clouds: List<Cloud>,
    time: Float,
) = clouds.forEachIndexed { i, cloud ->
    val at = Offset(cloud.x + sin(time * .5f + i * 2f) * 40f, cloud.y)
    drawCircle(
        Brush.radialGradient(
            0f to Fog.copy(alpha = cloud.alpha),
            .5f to Fog.copy(alpha = cloud.alpha * .7f),
            1f to Fog.copy(alpha = 0f),
            center = at,
            radius = cloud.radius,
        ),
        cloud.radius,
        at,
    )
}

private fun DrawScope.rain(time: Float) {
    for (i in 0 until 60) {
        val x = 218f + i * 97 % 524
        val y = (i * 61 + time * 900f) % 560f - 20f
        drawLine(Color(0xFFCFE6EA), Offset(x, y), Offset(x - 3f, y + 22f + i % 4 * 8), 1.8f, alpha = .4f)
    }
}

/** Lights out: for a moment, or with a flashlight that swings from side to side. Their eyes always show. */
private fun DrawScope.dark(
    stop: Stop,
    time: Float,
    blink: Boolean,
    light: Boolean,
) {
    val far = if (light) 420f else HIGH / 2
    val all = Offset(HALL_LEFT, 0f)
    if (blink) {
        drawRect(Night, all, Size(HALL_WIDTH, HIGH), alpha = .93f)
    } else {
        drawRect(
            Brush.radialGradient(
                .33f to Night.copy(alpha = if (light) 0f else .1f),
                1f to Night.copy(alpha = if (light) .75f else .95f),
                center = Offset(WIDE / 2 + sin(time * 1.5f) * 150f, HIGH / 2),
                radius = far,
            ),
            all,
            Size(HALL_WIDTH, HIGH),
        )
    }
    stop.walkers.filter { it.glows(time) }.forEach { eyes(it, time) }
}

/** Whether its eyes would show in the dark */
private fun Walker.glows(time: Float) = monster && time >= shows && time <= arrives && out(time) == 1f

private fun DrawScope.eyes(
    walker: Walker,
    time: Float,
) {
    val spot = walker.spot(time)
    val z = 1f / spot.depth
    val y =
        when (walker.trick) {
            Trick.CEILING -> 220f + 190f * z
            Trick.LOW -> 220f + 226f * z
            else -> 220f - 120f * z
        }
    listOf(-14f, 14f).forEach { beside ->
        glow(Offset(WIDE / 2 + (spot.lane * 250f + beside) * z, y) + sway(time) * (1f - z), 5f * z)
    }
}

private fun DrawScope.glow(
    eye: Offset,
    size: Float,
) {
    drawCircle(Color(0xFFFFD45E), size * 4, eye, alpha = .12f)
    drawCircle(Color(0xFFFFD45E), size * 2, eye, alpha = .3f)
    drawCircle(Color(0xFFFFF0B0), size, eye)
}

/** How far away the dark begins, where the lamps go out one by one */
private fun edge(time: Float): Float = RidePlan.LAMPS.lastOrNull { time >= it.first }?.second ?: 9f

/** Everything further away than that is in the dark. Lamps flicker before they go out. */
private fun DrawScope.dim(time: Float) {
    val next = RidePlan.LAMPS.firstOrNull { time < it.first && time > it.first - .3f }
    val far = if (next != null && (time * 22).toInt() % 2 == 1) next.second else edge(time)
    if (far > 4f) return
    val sway = sway(time)
    Dusk.forEach { (more, alpha) ->
        val z = 1f / (far * more)
        val at = Offset(WIDE / 2 - HALL_WIDTH / 2 * z, 220f - 220f * z) + sway * (1f - z)
        drawRect(Night, at, Size(HALL_WIDTH * z, HIGH * z), alpha = alpha)
    }
}

private val Dusk = listOf(1f to .35f, 1.08f to .4f, 1.18f to .5f, 1.4f to .6f)

/** The one that follows the elevator down, as somebody in the hallway. It never gets in here. */
private fun Watcher.ghost(shutAt: Float?): Walker {
    val path =
        when {
            stage == 1 -> {
                listOf(Spot(-1f, 3.5f, .3f), Spot(98f, 3.5f, .3f))
            }

            stage == 2 -> {
                listOf(
                    3.3f to -1f,
                    3.3f to 1.4f,
                    2.9f to 1.6f,
                    2.9f to 2.8f,
                    2.5f to 3f,
                    2.5f to 98f,
                ).map { Spot(it.second, it.first, -.3f) }
            }

            shutAt == null -> {
                listOf(Spot(-1f, 3f, .2f), Spot(98f, 3f, .2f))
            }

            else -> {
                listOf(Spot(-1f, 3f, .2f), Spot(shutAt, 3f, .2f), Spot(shutAt + .5f, 1f, .2f))
            }
        }
    return Walker(who, true, path, listOf(0f to Look.FULL))
}

/** Stuck between two floors: the end of one hallway, what is between them, and the top of the next */
private fun DrawScope.stuck(
    stop: Stop,
    time: Float,
    pictures: Map<String, ImageBitmap>,
) {
    listOf(-STOREY / 2, STOREY / 2).forEach {
        translate(0f, it) {
            hall(stop, pictures)
            put(pictures["slab"], HALL_LEFT, HIGH, HALL_WIDTH, SLAB)
        }
    }
    drawRect(Night, Offset(HALL_LEFT, 0f), Size(HALL_WIDTH, HIGH), alpha = if ((time * 9).toInt() % 7 == 0) .8f else .5f)
    val walker = stop.walkers.first()
    if (time < walker.appears) return
    val spot = walker.spot(time)
    // 0 = far away, 1 = it comes in
    val near = (3f - spot.depth) / 2
    val above = stop.stuck < 0
    val x = WIDE / 2 + spot.lane * 300f
    listOf(
        -1f,
        1f,
    ).forEach { glow(Offset(x + it * (14f + 14f * near), if (above) 70f + 70f * near else 380f + 40f * near), 4f + 6f * near) }
    val reach = (near * 2 - .6f).coerceIn(0f, 1f)
    clipRect(HALL_LEFT, 0f, HALL_LEFT + HALL_WIDTH, HIGH) {
        withTransform({
            translate(x + if (spot.lane < 0f) 130f else -90f, if (above) -110f + 300f * reach else 690f - 350f * reach)
            scale(.85f, if (above) -.85f else .85f, Offset.Zero)
        }) { body(pictures[stop.hall.building.hand], Strip.HAND, 0) }
    }
}

/** It pushes, and it slips out bit by bit */
private fun DrawScope.caught(
    arm: Arm,
    size: Float,
    pictures: Map<String, ImageBitmap>,
) = clipRect(HALL_LEFT, 0f, HALL_LEFT + HALL_WIDTH, HIGH) {
    withTransform({
        translate(WIDE / 2 + 34f * max(0f, arm.power) + sin(arm.time * 31f) * 4f, 370f + sin(arm.time * 23f) * 5f)
        rotate(sin(arm.time * 9f) * 4f, Offset.Zero)
        scale(size, size, Offset.Zero)
    }) { put(pictures["arm"], -236f, -138f, 270f, 180f) }
}

/** The side door somebody comes out of stands open */
private fun DrawScope.sideDoor(side: Int) {
    val x = { part: Float -> if (side < 0) HALL_LEFT + 200f * part else HALL_LEFT + HALL_WIDTH - 200f * part }
    val y = { part: Float, up: Float -> HIGH - 240f * part + (412f * part - HIGH) * up }
    drawPath(
        Path().apply {
            moveTo(x(.5f), y(.5f, 0f))
            lineTo(x(.5f), y(.5f, .74f))
            lineTo(x(.63f), y(.63f, .74f))
            lineTo(x(.63f), y(.63f, 0f))
            close()
        },
        Color(0xFF050505),
    )
}

/** Always the same number between 0 and 1 for the same piece, so nothing has to be remembered between two frames */
private fun odd(number: Float): Float = (sin(number * 12.9898f) * 437.585f).let { it - floor(it) }

/** Plaster falls before something drops out of the ceiling, and boards fly when it comes through a door or the floor */
private fun DrawScope.debris(
    walker: Walker,
    time: Float,
) {
    val from = walker.path.first()
    val center = WIDE / 2 + from.lane * 250f / from.depth
    val lead =
        when (walker.way) {
            Way.CEILING -> .6f
            Way.FLOOR -> .2f
            else -> .05f
        }
    for (i in 0 until 12) {
        val age = time - walker.appears + lead - i * .035f
        if (age < 0f || age > .75f) continue
        val a = odd(i + 1f)
        val b = odd(i + 20f)
        val x =
            when (walker.way) {
                Way.CEILING -> center + (a - .5f) * 170f
                Way.FLOOR -> center + (a - .5f) * (120f + 160f * age)
                else -> center - (if (from.lane < 0f) -1f else 1f) * (60f + 260f * a) * age
            }
        val y =
            when (walker.way) {
                Way.CEILING -> 95f + b * 20f
                Way.FLOOR -> 400f - (170f + 230f * b) * age
                else -> 190f + 170f * b - 90f * age
            }
        val big = 4f + 7f * odd(i + 40f)
        drawRect(
            if (i % 2 == 0) Color(0xFF6B5D45) else Color(0xFF3E3A30),
            Offset(x, min(430f, y + 900f * age * age)),
            Size(big, big * .7f),
        )
    }
}

private fun DrawScope.walker(
    walker: Walker,
    time: Float,
    /** Where it stands in front of the shut doors, if it came too late */
    window: Float?,
    /** What it hides in here is as tall as it is */
    tall: Boolean,
    pictures: Map<String, ImageBitmap>,
) {
    val gone = time - walker.arrives
    val waits = window != null && gone >= 0f
    if (time < walker.appears || (!waits && (gone > .3f || (gone >= 0f && walker.monster)))) return
    val spot = walker.spot(time)
    val now = walker.looks.indexOfLast { it.first <= time }.coerceAtLeast(0)
    val look = walker.looks[now].second
    val strip = walker.strip(look)
    // Seconds since it began to look like this. Whoever starts out as a monster doesn't turn.
    val turned = if (now > 0) time - walker.looks[now].first else null
    val ahead = spot.depth - walker.spot(time + .1f).depth
    val step =
        when {
            walker.down(time) -> 0

            turned != null && turned < strip.turning * TURN -> 3 + floor(turned / TURN).toInt()

            ahead == 0f && walker.out(time) == 1f -> 0

            // Whoever runs takes quicker steps
            else -> Steps[((time - walker.appears) * if (ahead > .12f || walker.way != Way.WALK) 9 else 6).toInt() % Steps.size]
        }
    val leaves = gone > 0f && !waits
    val z = 1f / (if (leaves) spot.depth - gone * .6f else spot.depth)
    val appearing = if (walker.way == Way.CEILING || walker.way == Way.FLOOR) 1f else (time - walker.appears) * 4f
    val alpha = minOf(1f, appearing, 1.35f - spot.depth * .16f, if (leaves) 1f - gone / .3f else 1f)
    val lane = if (waits) spot.lane + (window - spot.lane) * min(1f, gone / .3f) else spot.lane
    // Turning shakes it, and what stands outside bangs on the glass
    val shakes =
        when {
            turned != null && turned < .45f -> sin(time * 70f) * 5f
            waits && walker.monster -> sin(time * 26f) * 6f * max(0f, sin(time * 5f))
            else -> 0f
        }
    // Out of the ceiling it falls and lands on its knees, out of the floor it squeezes itself up
    val out = walker.out(time)
    val landed = time - walker.appears - RidePlan.OUT
    val low = if (walker.way == Way.CEILING && landed >= 0f && landed < .25f) 1f - .22f * sin(landed / .25f * 3.1416f) else 1f
    val inside = walker.trick == Trick.INSIDE && out < 1f
    val over = walker.trick == Trick.CEILING
    val lift =
        when {
            inside -> if (tall) 0f else 420f * (1f - out)
            walker.way == Way.CEILING -> -600f * (1f - out * out)
            walker.way == Way.FLOOR -> 620f * (1f - out) * (1f - out)
            else -> 0f
        }
    val narrow = if (walker.way == Way.FLOOR || inside) .6f + .4f * out else 1f
    // The near edge of the hole hides the rest of it
    val top = if (walker.way == Way.CEILING && out < 1f) CEILING_EDGE else -HIGH
    val bottom =
        when {
            inside && !tall -> 220f + 260f * z
            walker.way == Way.FLOOR && out < 1f -> FLOOR_EDGE
            else -> HIGH * 2
        }
    val sway = sway(time) * (1f - z)
    clipRect(0f, top + sway.y, WIDE, bottom + sway.y) {
        withTransform({
            translate(WIDE / 2 + lane * 250f * z + sway.x, (if (over) 220f - 250f * z else 220f + 320f * z) + sway.y)
            scale(z, if (over) -z else z, Offset.Zero)
        }) {
            if (out == 1f && !over && !walker.down(time)) {
                drawOval(Color.Black, Offset(-strip.shadow, -12f), Size(strip.shadow * 2, 24f), alpha = .5f * max(0f, alpha))
                // The lamps behind them throw a longer one towards the doors
                val long = strip.shadow * 1.25f
                drawOval(Color.Black, Offset(-long, -14f), Size(long * 2, 68f), alpha = .25f * max(0f, alpha))
            }
            // A step lifts the body a little
            withTransform({
                translate(shakes, lift + if (step == 1 || step == 2) -7f else 0f)
                scale(narrow, low, Offset.Zero)
                if (walker.falls) {
                    // Down on the floor, and up again
                    val down = min((time - walker.path[1].time) / .16f, (walker.path[2].time - time) / .22f).coerceIn(0f, 1f)
                    translate(-60f * down, -34f * down)
                    rotate(80f * down, Offset.Zero)
                }
            }) {
                body(pictures[walker.picture(look)], strip, step, max(0f, alpha))
            }
        }
    }
}
