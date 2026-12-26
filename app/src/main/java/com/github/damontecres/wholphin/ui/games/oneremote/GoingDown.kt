package com.github.damontecres.wholphin.ui.games.oneremote

import android.content.Context
import android.graphics.BitmapFactory
import androidx.annotation.DrawableRes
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
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.drawscope.withTransform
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
import androidx.core.content.edit
import androidx.tv.material3.Text
import com.github.damontecres.wholphin.R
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
private const val WIDE = 960f
private const val HIGH = 540f
private const val HALL_LEFT = 214f
private const val HALL_WIDTH = 532f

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

/**
 * A picture is a strip of frames: standing, one foot up, the other foot up, and then the turning. Around the feet each
 * frame goes from [left] and [top], [width] wide and [height] high.
 */
private enum class Strip(
    val left: Float,
    val top: Float,
    val width: Float,
    val height: Float,
    val turning: Int,
    val shadow: Float,
) {
    HUMAN(-110f, -505f, 220f, 525f, 0, 70f),
    FACE(-110f, -505f, 220f, 525f, 2, 70f),
    PART(-185f, -600f, 340f, 625f, 2, 70f),
    FULL(-230f, -610f, 460f, 665f, 4, 120f),
    ;

    val frames: Int get() = 3 + turning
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
        }

@DrawableRes
private fun picture(
    who: Tenant,
    look: Look,
): Int =
    when (who) {
        Tenant.SUPER -> {
            listOf(
                R.drawable.game_art_lift_super_human,
                R.drawable.game_art_lift_super_face,
                R.drawable.game_art_lift_super_part,
                R.drawable.game_art_lift_super_full,
            )
        }

        Tenant.NURSE -> {
            listOf(
                R.drawable.game_art_lift_nurse_human,
                R.drawable.game_art_lift_nurse_face,
                R.drawable.game_art_lift_nurse_part,
                R.drawable.game_art_lift_nurse_full,
            )
        }

        Tenant.HOOD -> {
            listOf(
                R.drawable.game_art_lift_hood_human,
                R.drawable.game_art_lift_hood_face,
                R.drawable.game_art_lift_hood_part,
                R.drawable.game_art_lift_hood_full,
            )
        }

        Tenant.OLD -> {
            listOf(
                R.drawable.game_art_lift_old_human,
                R.drawable.game_art_lift_old_face,
                R.drawable.game_art_lift_old_part,
                R.drawable.game_art_lift_old_full,
            )
        }

        Tenant.WELDER -> {
            listOf(
                R.drawable.game_art_lift_welder_human,
                R.drawable.game_art_lift_welder_face,
                R.drawable.game_art_lift_welder_part,
                R.drawable.game_art_lift_welder_full,
            )
        }

        Tenant.SINGER -> {
            listOf(
                R.drawable.game_art_lift_singer_human,
                R.drawable.game_art_lift_singer_face,
                R.drawable.game_art_lift_singer_part,
                R.drawable.game_art_lift_singer_full,
            )
        }
    }[look.ordinal]

@get:DrawableRes
private val Hall.picture: Int
    get() =
        when (this) {
            Hall.AMBER -> R.drawable.game_art_lift_hall_amber
            Hall.RED -> R.drawable.game_art_lift_hall_red
            Hall.GREEN -> R.drawable.game_art_lift_hall_green
            Hall.BLUE -> R.drawable.game_art_lift_hall_blue
            Hall.FLOODED -> R.drawable.game_art_lift_hall_flooded
            Hall.BURNT -> R.drawable.game_art_lift_hall_burnt
            Hall.CEILING_AMBER -> R.drawable.game_art_lift_hall_ceiling_amber
            Hall.CEILING_BLUE -> R.drawable.game_art_lift_hall_ceiling_blue
            Hall.DOOR_RED -> R.drawable.game_art_lift_hall_door_red
            Hall.DOOR_GREEN -> R.drawable.game_art_lift_hall_door_green
            Hall.FLOOR_AMBER -> R.drawable.game_art_lift_hall_floor_amber
            Hall.FLOOR_GREEN -> R.drawable.game_art_lift_hall_floor_green
        }

private val Elevator =
    listOf(R.drawable.game_art_lift_door, R.drawable.game_art_lift_slab, R.drawable.game_art_lift_side, R.drawable.game_art_lift_panel)

/** What one stop needs, and nothing else, so an old TV never holds the whole building in memory */
private fun picturesFor(stop: Stop): Set<Int> =
    buildSet {
        addAll(Elevator)
        add(stop.hall.picture)
        stop.walkers.forEach { walker ->
            walker.looks.forEach { add(picture(walker.who, it.second)) }
            // It shows in full when it gets in
            if (walker.monster) add(picture(walker.who, Look.FULL))
        }
    }

/** A floor somebody is about to leave: the hallway, and whoever still looks in through the windows */
private class Behind(
    val stop: Stop,
    val time: Float,
    val shutAt: Float?,
) {
    val pictures: Set<Int> =
        buildSet {
            add(stop.hall.picture)
            stop.walkers.filter { shutAt != null && it.arrives > shutAt }.forEach { walker ->
                add(picture(walker.who, walker.look(time)))
                add(picture(walker.who, walker.looks.last().second))
            }
        }
}

private suspend fun load(
    context: Context,
    @DrawableRes id: Int,
): ImageBitmap? =
    withContext(Dispatchers.Default) {
        // A device short of memory gets the picture at half the size
        listOf(1, 2, 4).firstNotNullOfOrNull { smaller ->
            try {
                BitmapFactory
                    .decodeResource(
                        context.resources,
                        id,
                        BitmapFactory.Options().apply {
                            inScaled = false
                            inSampleSize = smaller
                        },
                    )?.asImageBitmap()
            } catch (ex: OutOfMemoryError) {
                Timber.w(ex, "No memory for an elevator picture at 1/%d", smaller)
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

@Composable
internal fun GoingDownGame(
    again: () -> Unit,
    leave: () -> Unit,
) {
    val context = LocalContext.current
    val isTv = rememberIsTv()
    val game = remember { RideGame() }
    val scene = remember { Scene() }
    val prefs = remember { context.getSharedPreferences("benflix_games", Context.MODE_PRIVATE) }
    val before = remember { prefs.getInt(BEST, 0) }
    var phase by remember { mutableStateOf(Phase.RIDING) }
    var pictures by remember { mutableStateOf(emptyMap<Int, ImageBitmap>()) }
    // The stop whose pictures are here, or could not be loaded at all
    var loaded by remember { mutableStateOf<Stop?>(null) }
    // Counts every time somebody gets in or the doors are shut
    var version by remember { mutableIntStateOf(0) }
    // Read only while drawing, so a new frame draws the picture again and nothing else
    var frame by remember { mutableIntStateOf(0) }
    var floor by remember { mutableIntStateOf(RidePlan.TOP + 3) }
    val focus = remember { FocusRequester() }

    // The floor they ride away from
    var behind by remember { mutableStateOf(Behind(Stop(RidePlan.TOP + 3, game.stop.hall, emptyList()), 0f, null)) }

    // The floor above lets go of its pictures as soon as the doors are open
    LaunchedEffect(game.stop, phase == Phase.RIDING) {
        val wanted = if (phase == Phase.RIDING) picturesFor(game.stop) + behind.pictures else picturesFor(game.stop)
        val kept = pictures.filterKeys { it in wanted }
        pictures = kept
        pictures = kept + (wanted - kept.keys).mapNotNull { id -> load(context, id)?.let { id to it } }
        loaded = game.stop
    }

    OneRemotePage(TableGame.GOING_DOWN.title, version, phase == Phase.OVER, again, leave) { menu, wide ->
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
                                scene.gone = floors * eased(part)
                                floor = (behind.stop.floor - scene.gone).roundToInt()
                                scene.shake = if (part < 1f) sin(scene.age / 38f) * 1.4f else 0f
                                scene.doors = if (part < 1f) 1f else 1f - min(1f, (scene.age - ride) / OPEN_MS)
                                scene.lunge = 0f
                                if (scene.age > ride + OPEN_MS) {
                                    game.open()
                                    scene.age = 0f
                                    scene.behind = null
                                    phase = Phase.HALL
                                }
                            }

                            Phase.HALL -> {
                                val happened = game.tick(passed / 1_000f)
                                scene.doors = game.doors
                                if (happened) version++
                                if (game.step == RideGame.Step.SHUT) {
                                    scene.age = 0f
                                    phase = Phase.SHUT
                                }
                            }

                            Phase.SHUT -> {
                                val hit = min(1f, scene.age / LUNGE_MS)
                                val inside = game.monster != null
                                scene.doors = if (inside) .18f else 1f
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
                            if (game.saved > before) prefs.edit { putInt(BEST, game.saved) }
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
        val unit = if (wide) min(maxWidth.value / WIDE, maxHeight.value / HIGH) else maxWidth.value / TALL_WIDTH
        val score = @Composable { modifier: Modifier ->
            Column(modifier, horizontalAlignment = Alignment.End) {
                Text("$saved of ${RideGame.PEOPLE} saved", fontSize = 22.sp, fontWeight = FontWeight.SemiBold, color = BenflixColors.Text)
                Text("Floor $floor", fontSize = BenflixType.small, color = BenflixColors.Text)
            }
        }
        val title = @Composable { modifier: Modifier ->
            Column(modifier) {
                Text(TableGame.GOING_DOWN.title, fontSize = 22.sp, fontWeight = FontWeight.SemiBold, color = BenflixColors.Text)
                if (before > 0) Text("Your best: $before", fontSize = BenflixType.small, color = BenflixColors.Text)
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
                            "$floor",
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
                                    if (game.monster != null || game.last) "See how it ended" else "Keep going down",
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
                                if (game.number == 0) Said(null, hint)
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
                val (big, lines) = remember { ending(game, before) }
                TableMenu(big, lines, listOf("Ride again" to again, "Leave" to leave))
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

/** What just happened, in two short lines */
private fun verdict(game: RideGame): Pair<String, String> {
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
    return when {
        game.monster != null -> "It got in!" to "That wasn't $name anymore."
        game.left > 0 -> "Too soon!" to "You left $late behind."
        game.aboard > 0 && monster != null -> "Just in time!" to (through ?: "${name.replaceFirstChar { it.uppercase() }} didn't get in.")
        game.aboard > 0 -> (if (game.aboard > 1) "Both are safe" else "Safe!") to "Nobody else was there."
        through != null -> "Good call!" to through
        monster?.who == Tenant.OLD -> "Good call!" to "Mrs. Petrak is not herself anymore."
        else -> "Good call!" to "${name.replaceFirstChar { it.uppercase() }} is not a person anymore."
    }
}

private fun ending(
    game: RideGame,
    before: Int,
): Pair<String, List<String>> {
    val left = RideGame.PEOPLE - game.saved
    val title =
        when {
            game.monster != null -> "You let it in"
            left == 0 -> "Everybody got out!"
            else -> "You made it down!"
        }
    return title to
        listOfNotNull(
            "${game.saved} of ${RideGame.PEOPLE} people saved",
            when {
                game.monster != null -> "The ride ended on floor ${game.stop.floor}."
                left == 0 -> null
                left == 1 -> "One person is still up there."
                else -> "$left people are still up there."
            },
            if (game.saved > before) "That's your best ride!" else "Your best is $before.",
        )
}

private const val BEST = "going_down_best"

private fun DrawScope.put(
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
private fun DrawScope.body(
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
    pictures: Map<Int, ImageBitmap>,
) {
    val doors = scene.doors
    val behind = scene.behind
    if (behind != null) {
        val floors = behind.stop.floor - game.stop.floor
        val first = scene.gone.toInt()
        for (k in first..min(floors, first + 1)) {
            val y = (k - scene.gone) * STOREY
            if (y >= HIGH) continue
            translate(0f, y) {
                when {
                    k == 0 -> storey(behind.stop, behind.time + scene.age / 1_000f, behind.shutAt, pictures)
                    k == floors || k % 2 == 1 -> hall(game.stop, pictures)
                    else -> hall(behind.stop, pictures)
                }
                // Nobody changed the bulbs here
                if (k in 1 until floors && (behind.stop.floor + k * 7) % 3 == 0) {
                    drawRect(Color.Black, Offset(HALL_LEFT, 0f), Size(HALL_WIDTH, HIGH), alpha = .72f)
                }
                put(pictures[R.drawable.game_art_lift_slab], HALL_LEFT, HIGH, HALL_WIDTH, SLAB)
            }
        }
    } else {
        val after = if (game.step != RideGame.Step.HALL && game.monster == null) scene.age / 1_000f else 0f
        storey(game.stop, game.time + after, game.shutAt, pictures)
    }
    if (doors > 0f) {
        val x = HALL_LEFT - HALL_WIDTH / 2 * (1f - doors)
        val door = pictures[R.drawable.game_art_lift_door]
        put(door, x, 0f, HALL_WIDTH / 2, HIGH)
        mirrored { put(door, x, 0f, HALL_WIDTH / 2, HIGH) }
    }
    val monster = game.monster
    if (monster != null && scene.lunge > 0f) {
        drawRect(Color(0xFF460404), Offset(HALL_LEFT, 0f), Size(HALL_WIDTH, HIGH), alpha = .55f * scene.lunge)
        clipRect(HALL_LEFT, 0f, HALL_LEFT + HALL_WIDTH, HIGH) {
            val z = .9f + .75f * scene.lunge
            withTransform({
                translate(WIDE / 2, HIGH + 190f * scene.lunge)
                scale(z, z, Offset.Zero)
                translate(sin(scene.age / 45f) * 4f, 0f)
            }) {
                body(pictures[picture(monster.who, Look.FULL)], Strip.FULL, Steps[(scene.age / 130f).toInt() % Steps.size])
            }
        }
    }
    val side = pictures[R.drawable.game_art_lift_side]
    put(side, 0f, 0f, HALL_LEFT, HIGH)
    mirrored { put(side, 0f, 0f, HALL_LEFT, HIGH) }
    put(pictures[R.drawable.game_art_lift_panel], 798f, 142f, 112f, 248f)
}

private fun DrawScope.hall(
    stop: Stop,
    pictures: Map<Int, ImageBitmap>,
) = put(pictures[stop.hall.picture], HALL_LEFT, 0f, HALL_WIDTH, HIGH)

/** One floor: the hallway and whoever is in it. Whoever came too late stands at the doors and looks in. */
private fun DrawScope.storey(
    stop: Stop,
    time: Float,
    shutAt: Float?,
    pictures: Map<Int, ImageBitmap>,
) {
    hall(stop, pictures)
    stop.walkers.forEach { if (it.side != 0 && time > it.appears - .15f) sideDoor(it.side) }
    val late = stop.walkers.filter { shutAt != null && it.arrives > shutAt }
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
    stop.walkers
        .sortedByDescending { it.spot(time).depth }
        .forEach { walker ->
            val place = late.indexOf(walker)
            if (walker.way != Way.WALK) debris(walker, time)
            walker(
                walker,
                time,
                if (place < 0) {
                    null
                } else if (place % 2 == 0) {
                    first
                } else {
                    -first
                },
                pictures,
            )
        }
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
    pictures: Map<Int, ImageBitmap>,
) {
    val gone = time - walker.arrives
    val waits = window != null && gone >= 0f
    if (time < walker.appears || (!waits && (gone > .3f || (gone >= 0f && walker.monster)))) return
    val spot = walker.spot(time)
    val now = walker.looks.indexOfLast { it.first <= time }.coerceAtLeast(0)
    val look = walker.looks[now].second
    val strip = look.strip
    // Seconds since it began to look like this. Whoever starts out as a monster doesn't turn.
    val turned = if (now > 0) time - walker.looks[now].first else null
    val ahead = spot.depth - walker.spot(time + .1f).depth
    val step =
        when {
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
    val lift =
        when (walker.way) {
            Way.CEILING -> -600f * (1f - out * out)
            Way.FLOOR -> 620f * (1f - out) * (1f - out)
            else -> 0f
        }
    val narrow = if (walker.way == Way.FLOOR) .6f + .4f * out else 1f
    // The near edge of the hole hides the rest of it
    val top = if (walker.way == Way.CEILING && out < 1f) CEILING_EDGE else -HIGH
    val bottom = if (walker.way == Way.FLOOR && out < 1f) FLOOR_EDGE else HIGH * 2
    clipRect(0f, top, WIDE, bottom) {
        withTransform({
            translate(WIDE / 2 + lane * 250f * z, 220f + 320f * z)
            scale(z, z, Offset.Zero)
        }) {
            if (out == 1f) {
                drawOval(Color.Black, Offset(-strip.shadow, -12f), Size(strip.shadow * 2, 24f), alpha = .5f * max(0f, alpha))
            }
            // A step lifts the body a little
            withTransform({
                translate(shakes, lift + if (step == 1 || step == 2) -7f else 0f)
                scale(narrow, low, Offset.Zero)
            }) {
                body(pictures[picture(walker.who, look)], strip, step, max(0f, alpha))
            }
        }
    }
}
