package com.github.damontecres.wholphin.ui.games.table

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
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
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.github.damontecres.wholphin.ui.games.KeepGameAwake
import com.github.damontecres.wholphin.ui.games.look.EndPlace
import com.github.damontecres.wholphin.ui.games.look.GamePhone
import com.github.damontecres.wholphin.ui.games.look.GameStage
import com.github.damontecres.wholphin.ui.games.look.PhoneHead
import com.github.damontecres.wholphin.ui.games.look.SIDE
import com.github.damontecres.wholphin.ui.games.look.WIDE
import com.github.damontecres.wholphin.ui.games.look.WinnerPage
import com.github.damontecres.wholphin.ui.games.look.WordButton
import com.github.damontecres.wholphin.ui.games.look.at
import com.github.damontecres.wholphin.ui.games.party.Words
import com.github.damontecres.wholphin.ui.games.turns.TurnFace
import com.github.damontecres.wholphin.ui.games.turns.turnColour
import com.github.damontecres.wholphin.ui.theme.BenflixColors
import com.github.damontecres.wholphin.ui.theme.BenflixShapes
import com.github.damontecres.wholphin.ui.theme.Glowfin
import com.github.damontecres.wholphin.ui.touch.rememberIsTv
import com.github.damontecres.wholphin.ui.tryRequestFocus
import kotlinx.coroutines.delay

/** Cursor zones in Five Dice: the dice, the Roll button and the score sheet */
private enum class DiceZone { DICE, ROLL, SHEET }

@Composable
internal fun FiveDiceGame(
    seats: TableSeats,
    ways: GameWays,
) {
    val isTv = rememberIsTv()
    val players = remember { seats.everyone() }
    val game = remember { FiveDice(players.mapIndexed { i, p -> DicePlayer(p.name, glowfin = i >= seats.names.size) }) }
    var version by remember { mutableIntStateOf(0) }
    var zone by remember { mutableStateOf(DiceZone.ROLL) }
    var spot by remember { mutableIntStateOf(0) }
    var menu by remember { mutableStateOf(false) }
    val focus = remember { FocusRequester() }
    val over = remember(version) { game.over }
    val glowfinTurn = !over && game.player.glowfin
    val boxes = DiceBox.entries
    KeepGameAwake(!over, version)

    BackHandler(enabled = !menu && !over) { menu = true }
    LaunchedEffect(menu, over) { if (!menu && !over) focus.tryRequestFocus() }
    // Counts filled boxes, so Glowfin's turn starts once per turn (not on every roll it makes)
    val turnNo = remember(version) { game.players.sumOf { it.sheet.size } }
    LaunchedEffect(turnNo, menu) {
        if (glowfinTurn && !menu) {
            delay(600)
            if (game.rolls == 0) {
                game.roll()
                version++
                delay(900)
            }
            while (game.canRoll()) {
                val keep = game.glowfinHolds()
                if (keep.all { it }) break
                keep.copyInto(game.held)
                version++
                delay(700)
                game.roll()
                version++
                delay(900)
            }
            game.score(game.glowfinBox())
            version++
        }
    }

    fun act() {
        if (over || glowfinTurn) return
        // Before the first roll there is only one thing to do, wherever the remote is
        if (isTv && game.rolls == 0) zone = DiceZone.ROLL
        when (zone) {
            DiceZone.DICE -> {
                game.toggle(spot)
            }

            DiceZone.ROLL -> {
                game.roll()
                if (!game.canRoll()) {
                    zone = DiceZone.SHEET
                    spot = boxes.indexOfFirst { game.canScore(it) }.coerceAtLeast(0)
                }
            }

            DiceZone.SHEET -> {
                if (game.score(boxes[spot])) zone = DiceZone.ROLL
            }
        }
        version++
    }

    fun move(
        dx: Int,
        dy: Int,
    ) {
        when (zone) {
            DiceZone.DICE -> {
                when {
                    dy > 0 -> {
                        zone = DiceZone.ROLL
                    }

                    dx > 0 && spot == 4 -> {
                        zone = DiceZone.SHEET
                        spot = 0
                    }

                    dx != 0 -> {
                        spot = (spot + dx).coerceIn(0, 4)
                    }
                }
            }

            DiceZone.ROLL -> {
                when {
                    dy < 0 -> {
                        zone = DiceZone.DICE
                        spot = 0
                    }

                    dx > 0 || dy > 0 -> {
                        zone = DiceZone.SHEET
                        spot = boxes.indexOfFirst { game.canScore(it) }.coerceAtLeast(0)
                    }
                }
            }

            DiceZone.SHEET -> {
                when {
                    dx < 0 && spot < LEFT_BOXES -> {
                        zone = DiceZone.ROLL
                    }

                    dx < 0 -> {
                        spot = (spot - LEFT_BOXES).coerceAtMost(LEFT_BOXES - 1)
                    }

                    dx > 0 && spot < LEFT_BOXES -> {
                        spot += LEFT_BOXES
                    }

                    dy != 0 -> {
                        val side = if (spot < LEFT_BOXES) 0 until LEFT_BOXES else LEFT_BOXES until boxes.size
                        spot = (spot + dy).coerceIn(side)
                    }
                }
            }
        }
    }

    if (over) {
        WinnerPage(
            title = "Five Dice",
            isTv = isTv,
            places = players.mapIndexed { i, p -> EndPlace(p, i, game.players[i].total, pointsLine(game.players[i].total)) },
            buttons = listOf("Play again" to ways.again, "Change players" to ways.change, "Leave" to ways.leave),
        )
        return
    }
    val now = game.current
    val name = players[now].name
    val title = if (glowfinTurn) "$name's turn" else "$name, it's your turn"
    val line =
        when {
            glowfinTurn -> "Watch which dice it keeps."
            game.rolls == 0 -> "Roll the dice."
            !game.canRoll() -> "Pick a box for these dice."
            isTv -> "Press OK on a die to keep it."
            else -> "Tap a die to keep it."
        }
    val kept = if (game.rolls > 0) game.held.count { it } else 0
    val roll =
        when {
            glowfinTurn -> ""
            game.rolls == 0 -> "Roll"
            !game.canRoll() -> ""
            kept == 0 -> "Roll again"
            kept == 5 -> "Keeping all five"
            else -> "Roll the other ${5 - kept}"
        }
    val left =
        when {
            glowfinTurn || game.rolls == 0 -> ""
            game.rolls == 1 -> "2 rolls left, or pick a box."
            game.rolls == 2 -> "1 roll left, or pick a box."
            else -> ""
        }

    fun press(
        where: DiceZone,
        i: Int,
    ) {
        zone = where
        spot = i
        act()
    }
    // Everyone's points fit for two. With more players the sheet shows whoever is rolling.
    val columns = if (players.size == 2) listOf(0, 1) else listOf(now)
    val sheet = @Composable { from: Int, until: Int, modifier: Modifier, tall: Dp, gap: Dp ->
        redrawOn(version)
        Column(verticalArrangement = Arrangement.spacedBy(gap), modifier = modifier) {
            for (i in from until until) {
                DiceRow(
                    boxes[i],
                    game,
                    version,
                    columns,
                    lit = isTv && !menu && zone == DiceZone.SHEET && spot == i,
                    showsWorth = !glowfinTurn,
                    modifier = Modifier.fillMaxWidth().height(tall).onTap { press(DiceZone.SHEET, i) },
                )
            }
            if (from == 0) BonusRow(if (isTv) "Bonus at 63" else "Bonus", game, version, columns, Modifier.fillMaxWidth().height(tall))
        }
    }
    val dice = @Composable { size: Dp, gap: Dp ->
        redrawOn(version)
        Row(horizontalArrangement = Arrangement.spacedBy(gap)) {
            for (i in 0..4) {
                Die(
                    if (game.rolls == 0) 0 else game.dice[i],
                    size,
                    kept = game.held[i] && game.rolls > 0,
                    lit = isTv && !menu && zone == DiceZone.DICE && spot == i,
                    modifier = Modifier.onTap { press(DiceZone.DICE, i) },
                )
            }
        }
    }
    BoxWithConstraints(
        Modifier.fillMaxSize().background(BenflixColors.PlainPage).tableKeys(
            focus,
            onMove = ::move,
            onOk = ::act,
            onPlay = { press(DiceZone.ROLL, 0) },
        ),
    ) {
        redrawOn(version)
        if (maxWidth > maxHeight) {
            GameStage {
                Words("Five Dice", 18.sp, weight = FontWeight.SemiBold, lines = 1, modifier = Modifier.at(SIDE, 28))
                Words(title, 28.sp, weight = FontWeight.SemiBold, lines = 1, modifier = Modifier.at(SIDE, 108).width(390.dp))
                Words(line, 16.sp, color = BenflixColors.Muted, lines = 1, modifier = Modifier.at(SIDE, 150).width(390.dp))
                Box(Modifier.at(SIDE, 204)) { dice(64.dp, 16.dp) }
                if (roll.isNotBlank()) {
                    val lit = !menu && zone == DiceZone.ROLL
                    RollKey(roll, lit, Modifier.at(SIDE, 304).size(200.dp, 50.dp).onTap { press(DiceZone.ROLL, 0) })
                }
                Words(left, 16.sp, color = BenflixColors.Muted, lines = 1, modifier = Modifier.at(SIDE, 368))
                if (columns.size > 1) {
                    listOf(456, 688).forEach { x ->
                        columns.forEach { i ->
                            TurnFace(players[i], i, 32.dp, Modifier.at(x + 141 + i * 44, 56), lit = i == now, dim = false)
                        }
                    }
                }
                sheet(0, LEFT_BOXES, Modifier.at(456, 96).width(224.dp), 43.dp, 5.dp)
                sheet(LEFT_BOXES, boxes.size, Modifier.at(688, 96).width(224.dp), 43.dp, 5.dp)
                val pitch = minOf(180, WIDE / players.size)
                players.forEachIndexed { i, p ->
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.at(SIDE + i * pitch, 452).width((pitch - 8).dp),
                    ) {
                        TurnFace(p, i, 46.dp, lit = i == now, dim = false)
                        Column {
                            Words(p.name, 16.sp, weight = FontWeight.SemiBold, lines = 1)
                            Words(pointsLine(game.players[i].total), 15.sp, color = BenflixColors.Muted, lines = 1)
                        }
                    }
                }
            }
        } else {
            GamePhone {
                PhoneHead("Five Dice", null)
                Row(horizontalArrangement = Arrangement.spacedBy(14.dp), verticalAlignment = Alignment.CenterVertically) {
                    TurnFace(players[now], now, 52.dp)
                    Column {
                        Words(title, 20.sp, weight = FontWeight.SemiBold, lines = 1)
                        Words(line, 15.sp, color = BenflixColors.Muted, lines = 1)
                    }
                }
                BoxWithConstraints(Modifier.fillMaxWidth()) {
                    val size = minOf((maxWidth - 14.dp * 4) / 5, 72.dp)
                    dice(size, 14.dp)
                }
                RollKey(
                    roll.ifBlank { if (glowfinTurn) "$name is rolling" else "Pick a box" },
                    lit = roll.isNotBlank(),
                    modifier = Modifier.fillMaxWidth().height(52.dp).onTap { press(DiceZone.ROLL, 0) },
                )
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    sheet(0, LEFT_BOXES, Modifier.weight(1f), 44.dp, 6.dp)
                    sheet(LEFT_BOXES, boxes.size, Modifier.weight(1f), 44.dp, 6.dp)
                }
                players.forEachIndexed { i, p ->
                    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
                        TurnFace(p, i, 36.dp, lit = i == now, dim = false)
                        Words(p.name, 16.sp, weight = FontWeight.SemiBold, lines = 1, modifier = Modifier.weight(1f).padding(start = 12.dp))
                        Words(pointsLine(game.players[i].total), 15.sp, color = BenflixColors.Muted, lines = 1)
                    }
                }
                WordButton("Menu", { menu = true }, Modifier.fillMaxWidth().height(52.dp))
            }
        }
    }
    if (menu) {
        TableMenu(
            "Five Dice",
            emptyList(),
            listOf(
                "Keep playing" to { menu = false },
                "New game" to ways.again,
                "Change players" to ways.change,
                "Leave" to ways.leave,
            ),
        )
    }
}

/** Ones to Sixes stand on the left of the sheet, the rest on the right */
private const val LEFT_BOXES = 6

private fun pointsLine(points: Int): String = if (points == 1) "1 point" else "$points points"

@Composable
private fun RollKey(
    label: String,
    lit: Boolean,
    modifier: Modifier,
) {
    Box(
        contentAlignment = Alignment.Center,
        modifier = modifier.background(if (lit) BenflixColors.FocusFill else BenflixColors.Raised, BenflixShapes.Card),
    ) {
        Words(
            label,
            18.sp,
            weight = FontWeight.SemiBold,
            color = if (lit) BenflixColors.OnFocusFill else BenflixColors.Text,
            lines = 1,
        )
    }
}

/** One box of the sheet. A free box shows what the dice are worth there. */
@Composable
private fun DiceRow(
    box: DiceBox,
    game: FiveDice,
    version: Int,
    columns: List<Int>,
    lit: Boolean,
    showsWorth: Boolean,
    modifier: Modifier,
) {
    redrawOn(version)
    val free = box !in game.player.sheet
    val back =
        when {
            lit -> BenflixColors.FocusFill
            free -> BenflixColors.Raised
            else -> BenflixColors.Raised.copy(alpha = .35f)
        }
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = modifier.background(back, RoundedCornerShape(9.dp)).padding(start = 14.dp),
    ) {
        Words(
            box.label,
            16.sp,
            color =
                when {
                    lit -> BenflixColors.OnFocusFill
                    free -> BenflixColors.Text
                    else -> BenflixColors.Muted
                },
            lines = 1,
            modifier = Modifier.weight(1f),
        )
        columns.forEach { i ->
            val points = game.players[i].sheet[box]
            val mine = i == game.current
            val worth = if (points == null && mine && showsWorth && game.rolls > 0) box.score(game.dice) else null
            Words(
                (points ?: worth)?.toString().orEmpty(),
                18.sp,
                weight = if (mine) FontWeight.SemiBold else FontWeight.Normal,
                color =
                    when {
                        lit -> BenflixColors.OnFocusFill
                        worth != null && worth > 0 -> turnColour(i)
                        mine && points != null -> BenflixColors.Text
                        else -> BenflixColors.Muted
                    },
                align = TextAlign.Center,
                lines = 1,
                modifier = Modifier.width(44.dp),
            )
        }
    }
}

/** How close everyone is to 63 on the left, which is worth 35 more */
@Composable
private fun BonusRow(
    label: String,
    game: FiveDice,
    version: Int,
    columns: List<Int>,
    modifier: Modifier,
) {
    redrawOn(version)
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = modifier.background(BenflixColors.Raised.copy(alpha = .35f), RoundedCornerShape(9.dp)).padding(start = 14.dp),
    ) {
        Words(label, 16.sp, color = BenflixColors.Muted, lines = 1, modifier = Modifier.weight(1f))
        columns.forEach { i ->
            val p = game.players[i]
            Words(
                if (p.bonus > 0) "+${p.bonus}" else "${p.upper}",
                18.sp,
                weight = if (i == game.current) FontWeight.SemiBold else FontWeight.Normal,
                color = if (i == game.current) BenflixColors.Text else BenflixColors.Muted,
                align = TextAlign.Center,
                lines = 1,
                modifier = Modifier.width(44.dp),
            )
        }
    }
}

private val DieFace = listOf(Color(0xFFD9C4FF), Color(0xFFEEF0FF), Color(0xFFB9F3F3))
private val DieSide = Color(0xFF5C54B8)
private val Pips = listOf(Color(0xFF7C3AED), Color(0xFF2F6FE0), Color(0xFF0F9FAE))

/** Where the spots of a die are, from its top left corner */
private val PipSpots: List<List<Offset>> =
    listOf(
        emptyList(),
        listOf(Offset(.5f, .5f)),
        listOf(Offset(.27f, .27f), Offset(.73f, .73f)),
        listOf(Offset(.25f, .25f), Offset(.5f, .5f), Offset(.75f, .75f)),
        listOf(Offset(.27f, .27f), Offset(.73f, .27f), Offset(.27f, .73f), Offset(.73f, .73f)),
        listOf(Offset(.26f, .26f), Offset(.74f, .26f), Offset(.5f, .5f), Offset(.26f, .74f), Offset(.74f, .74f)),
        listOf(Offset(.27f, .23f), Offset(.27f, .5f), Offset(.27f, .77f), Offset(.73f, .23f), Offset(.73f, .5f), Offset(.73f, .77f)),
    )

/** A die. 0 is one that hasn't been rolled yet. A white ring: you keep it. An aqua one: the remote is on it. */
@Composable
private fun Die(
    value: Int,
    size: Dp,
    kept: Boolean,
    lit: Boolean,
    modifier: Modifier = Modifier,
) {
    val words =
        when {
            value == 0 -> "Die"
            kept -> "$value, kept"
            else -> "$value"
        }
    Canvas(
        modifier
            .size(size, size + 5.dp)
            .alpha(if (value == 0) .35f else 1f)
            .semantics { contentDescription = words },
    ) {
        val s = this.size.width
        val corner = CornerRadius(s * .2f)
        drawRoundRect(DieSide, Offset(0f, 5.dp.toPx()), Size(s, s), corner)
        drawRoundRect(Brush.horizontalGradient(DieFace, endX = s), Offset.Zero, Size(s, s), corner)
        PipSpots[value].forEachIndexed { i, at -> drawCircle(Pips[i % Pips.size], s * .09f, at * s) }

        fun ring(
            color: Color,
            out: Float,
        ) = drawRoundRect(
            color,
            Offset(-out, -out),
            Size(s + out * 2, s + 5.dp.toPx() + out * 2),
            CornerRadius(s * .2f + out),
            style = Stroke(3.dp.toPx()),
        )
        if (kept) ring(BenflixColors.Text, 5.dp.toPx())
        if (lit) ring(Glowfin.Aqua, if (kept) 1.5.dp.toPx() else 5.dp.toPx())
    }
}
