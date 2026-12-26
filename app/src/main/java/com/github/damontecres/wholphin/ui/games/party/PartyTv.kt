package com.github.damontecres.wholphin.ui.games.party

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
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
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.tv.material3.Border
import androidx.tv.material3.ButtonDefaults
import androidx.tv.material3.LocalContentColor
import androidx.tv.material3.Text
import coil3.compose.AsyncImage
import com.github.damontecres.wholphin.ui.theme.BenflixColors
import com.github.damontecres.wholphin.ui.theme.BenflixShapes
import com.github.damontecres.wholphin.ui.theme.Button
import com.github.damontecres.wholphin.ui.theme.FocusRingWidth
import com.github.damontecres.wholphin.ui.theme.glowfinButtonBorder
import com.github.damontecres.wholphin.ui.theme.glowfinButtonColors
import com.github.damontecres.wholphin.ui.tryRequestFocus

/** The page every party game is drawn on: 960 x 540, made as big as the TV is */
@Composable
internal fun PartyTv(
    ui: PartyUi,
    viewModel: PartyViewModel,
) {
    BoxWithConstraints(contentAlignment = Alignment.Center, modifier = Modifier.fillMaxSize()) {
        val grow = minOf(maxWidth / PAGE_WIDE, maxHeight / PAGE_TALL)
        val density = LocalDensity.current.density
        CompositionLocalProvider(LocalDensity provides Density(density * grow, 1f)) {
            Box(Modifier.size(PAGE_WIDE, PAGE_TALL)) {
                when (ui.phase) {
                    PartyPhase.LOBBY -> TvLobby(ui, viewModel)
                    PartyPhase.OVER -> TvOver(ui, viewModel)
                    else -> TvRound(ui)
                }
            }
        }
    }
}

// ---------- waiting for players ----------

@Composable
private fun TvLobby(
    ui: PartyUi,
    viewModel: PartyViewModel,
) {
    val focus = rememberFirstLit()
    val spots = remember { List(MOST_PLAYERS) { i -> Offset(742f - (i - 2.6f) * (i - 2.6f) * 3.4f, 52f + i * 59f) } }
    val seats = ui.players.map { it.seat }
    Fan(
        from = Offset(396f, 512f),
        ends = spots.mapIndexed { i, at -> FanEnd(at, 15f, seats.getOrNull(i)) },
        moves = false,
    )
    spots.forEachIndexed { i, at ->
        val p = ui.players.getOrNull(i)
        if (p != null) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                modifier = Modifier.offset((at.x - 3).dp, (at.y - 23).dp).width(PAGE_WIDE - at.x.dp - 20.dp),
            ) {
                PartyFace(p.picture, p.seat, 46.dp)
                Words(p.name, 18.sp, weight = FontWeight.Medium, lines = 1)
            }
        } else {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                modifier = Modifier.offset((at.x - 1).dp, (at.y - 17).dp),
            ) {
                Box(Modifier.size(34.dp).background(BenflixColors.PlainPage, CircleShape).border(1.5.dp, BenflixColors.Line, CircleShape))
                Words("Open spot", 15.sp, color = BenflixColors.Muted, lines = 1)
            }
        }
    }
    Column(Modifier.offset(SIDE, 52.dp).width(350.dp)) {
        Words(ui.kind.title, 40.sp, weight = FontWeight.SemiBold, lines = 1)
        Words(ui.kind.about, 18.sp, color = BenflixColors.Soft, lines = 5, modifier = Modifier.padding(top = 12.dp))
        Words("Join on your phone", 18.sp, weight = FontWeight.SemiBold, modifier = Modifier.padding(top = 24.dp))
        Words(
            "Open Glowfin, go to Games and press Join party. Your phone needs the same Wi-Fi as this TV.",
            18.sp,
            color = BenflixColors.Soft,
            modifier = Modifier.padding(top = 6.dp),
        )
    }
    Column(verticalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.offset(SIDE, 396.dp).width(350.dp)) {
        PartyButton(startWords(ui), Modifier.focusRequester(focus)) { viewModel.startGame() }
        Words(
            ui.error ?: "${ui.kind.minPlayers} to $MOST_PLAYERS players",
            15.sp,
            color = if (ui.error != null) BenflixColors.Text else BenflixColors.Muted,
            lines = 3,
        )
    }
}

internal fun startWords(ui: PartyUi): String {
    val need = ui.kind.minPlayers - ui.players.size
    return if (need > 0) "Needs $need more ${if (need == 1) "player" else "players"}" else "Start with ${ui.players.size}"
}

// ---------- a round ----------

@Composable
private fun TvRound(ui: PartyUi) {
    val answer = ui.phase == PartyPhase.REVEAL
    Words(ui.kind.title, 18.sp, weight = FontWeight.SemiBold, lines = 1, modifier = Modifier.offset(SIDE, 24.dp))
    Box(contentAlignment = Alignment.TopCenter, modifier = Modifier.offset(SIDE, 27.dp).width(WIDE)) {
        Words("Round ${ui.round} of ${ui.rounds}", 15.sp, color = BenflixColors.Muted, lines = 1)
    }
    if (!answer) {
        val time = rememberTimeLeft(ui.endsAt, ui.lasts)
        TimeSeconds(time, Modifier.offset(SIDE, 17.dp).width(WIDE))
        TimeLine(time, Modifier.offset(SIDE, 54.dp).size(WIDE, 24.dp))
    }
    if (ui.kind == PartyKind.CLOSEST) {
        TvNumber(ui, answer)
    } else {
        // A quiz question can bring a plot along, on the lines under it
        val asked = ui.prompt.substringBefore('\n')
        TvHeading(if (answer) ui.reveal.substringBefore('\n') else asked, SIDE, 88.dp, WIDE)
        when {
            ui.kind == PartyKind.DRAW -> TvDrawing(ui, answer)
            ui.plots.isNotEmpty() -> TvPlots(ui, answer)
            ui.phase == PartyPhase.WRITE || ui.choices.isEmpty() -> TvWrite(ui)
            ui.kind == PartyKind.NAME_INTRO -> TvSong(ui, answer)
            else -> TvQuestion(ui, answer)
        }
    }
    TvPlayers(ui, answer)
}

@Composable
private fun TimeSeconds(
    time: TimeLeft,
    modifier: Modifier,
) = Words("${time.seconds.value}", 28.sp, weight = FontWeight.SemiBold, align = TextAlign.End, lines = 1, modifier = modifier)

/** The question or the answer: one big line, or two smaller ones when it is long */
@Composable
private fun TvHeading(
    text: String,
    x: Dp,
    y: Dp,
    width: Dp,
) {
    val long = text.length > (width.value / 16.5f)
    Box(contentAlignment = Alignment.CenterStart, modifier = Modifier.offset(x, y - 6.dp).size(width, 60.dp)) {
        Words(text, if (long) 20.sp else 28.sp, weight = FontWeight.SemiBold, lines = if (long) 2 else 1)
    }
}

@Composable
private fun TvQuestion(
    ui: PartyUi,
    answer: Boolean,
) {
    val plot = ui.prompt.substringAfter('\n', "")
    val left =
        when {
            ui.image != null && !ui.wide -> 192.dp
            ui.image != null || plot.isNotBlank() -> 512.dp
            else -> 0.dp
        }
    if (ui.image != null) {
        PartyPicture(ui.image, Modifier.offset(SIDE, TOP).size(left, TALL))
    } else if (plot.isNotBlank()) {
        Box(contentAlignment = Alignment.CenterStart, modifier = Modifier.offset(SIDE, TOP).size(left, TALL)) {
            Words(
                plot.trim('"'),
                if (plot.length > 260) 18.sp else 22.sp,
                color = BenflixColors.Soft,
                lines = 9,
                modifier = Modifier.padding(end = 20.dp),
            )
        }
    }
    val from = if (left > 0.dp) left + 20.dp else 0.dp
    Choices(ui, answer, SIDE + from, TOP, WIDE - from, tall = 66.dp, gap = 8.dp)
}

@Composable
private fun TvSong(
    ui: PartyUi,
    answer: Boolean,
) {
    SongLines(playing = ui.sound != null && !answer, modifier = Modifier.offset(SIDE, 150.dp).size(WIDE, 160.dp))
    Choices(ui, answer, SIDE, 332.dp, WIDE, tall = 54.dp, gap = 8.dp, columns = 2)
}

@Composable
private fun TvDrawing(
    ui: PartyUi,
    answer: Boolean,
) {
    val artist = ui.players.firstOrNull { it.id == ui.drawer }
    DrawingBoard(ui.lines, artist?.seat ?: 0, Modifier.offset(SIDE, 138.dp).width(420.dp))
    Choices(ui, answer, 486.dp, 138.dp, 426.dp, tall = 46.dp, gap = 7.8.dp)
}

/** Everyone is writing on their phones: the title or the scene, as big as it goes */
@Composable
private fun TvWrite(ui: PartyUi) {
    val wide = if (ui.wide) 544.dp else 204.dp
    ui.image?.let { PartyPicture(it, Modifier.offset(SIDE, TOP).size(wide, 306.dp)) }
    Column(
        verticalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterVertically),
        modifier = Modifier.offset(SIDE + wide + 28.dp, TOP).size(WIDE - wide - 28.dp, 306.dp),
    ) {
        if (ui.phase == PartyPhase.REVEAL) return@Column
        Words("Write on your phone", 22.sp, weight = FontWeight.SemiBold)
        Words(
            if (ui.kind == PartyKind.CAPTION) {
                "Then everyone votes for the funniest."
            } else {
                "Make it sound real. Then everyone votes for the one they believe."
            },
            18.sp,
            color = BenflixColors.Soft,
        )
    }
}

/** The plots or captions to vote for. Phones show them in full, so a very long one may end early here. */
@Composable
private fun TvPlots(
    ui: PartyUi,
    answer: Boolean,
) {
    val captions = ui.kind == PartyKind.CAPTION
    val many = ui.plots.size
    val scene =
        if (!captions) {
            0.dp
        } else if (many > 5) {
            288.dp
        } else {
            476.dp
        }
    if (captions) ui.image?.let { PartyPicture(it, Modifier.offset(SIDE, TOP).size(scene, scene * 9 / 16)) }
    val from = if (captions) scene + 18.dp else 0.dp
    val columns =
        when {
            captions -> if (many > 5) 2 else 1
            many > 6 -> 3
            else -> 2
        }
    val rows = (many + columns - 1) / columns
    val gap = 8.dp
    val tall = ((PLOTS_TALL - gap * (rows - 1)) / rows).coerceAtMost(if (captions) 88.dp else 120.dp)
    val wide = (WIDE - from - gap * (columns - 1)) / columns
    ui.plots.forEachIndexed { i, plot ->
        val right = answer && i == ui.right
        val voters = if (answer) ui.players.filter { ui.picks[it.id] == i } else emptyList()
        val writer = if (answer) ui.players.firstOrNull { it.id == plot.by }?.name else null
        val size = if (plot.text.length > 90 || (columns > 1 && captions) || columns == 3) 14.sp else 16.sp
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier =
                Modifier
                    .offset(SIDE + from + (wide + gap) * (i % columns), TOP + (tall + gap) * (i / columns))
                    .size(wide, tall)
                    .background(tileColor(answer, right), BenflixShapes.Card)
                    .padding(end = 14.dp),
        ) {
            Words(
                "${i + 1}",
                22.sp,
                weight = FontWeight.SemiBold,
                align = TextAlign.Center,
                color = tileWords(answer, right),
                modifier = Modifier.width(48.dp),
            )
            Column(Modifier.weight(1f)) {
                val room = tall.value - 10 - if (writer != null) 18 else 0
                Words(
                    plot.text,
                    size,
                    color = tileWords(answer, right),
                    lines = (room / (size.value * LINE)).toInt().coerceAtLeast(1),
                )
                if (writer != null) {
                    Words(writer, 14.sp, weight = FontWeight.SemiBold, color = tileWords(answer, right), lines = 1)
                }
            }
            Voters(voters, 28.dp, 74.dp)
        }
    }
}

@Composable
private fun TvNumber(
    ui: PartyUi,
    answer: Boolean,
) {
    val from = 280.dp
    ui.image?.let { PartyPicture(it, Modifier.offset(SIDE, 92.dp).size(208.dp, 312.dp)) }
    TvHeading(if (answer) ui.reveal.substringBefore('\n') else ui.prompt, from, 88.dp, PAGE_WIDE - SIDE - from)
    if (!answer) {
        Words(
            "Type your number on your phone. The closest one wins the round.",
            18.sp,
            color = BenflixColors.Soft,
            modifier = Modifier.offset(from, 152.dp).width(460.dp),
        )
        return
    }
    val truth = ui.truth ?: return
    val people = ui.players.filter { it.id in ui.guesses }
    val line = remember(ui.guesses, truth) { NumberLine(people.map { ui.guesses.getValue(it.id) }, truth) }
    val x0 = 312f
    val wide = 580f
    val y = 330f
    val best = people.minOfOrNull { kotlin.math.abs(ui.guesses.getValue(it.id) - truth) }
    val own = people.map { line.place(ui.guesses.getValue(it.id)) * wide }
    val faces = NumberLine.spread(own, 48f, wide)
    val grey = BenflixColors.Line
    val white = BenflixColors.Text
    val truthX = line.place(truth) * wide
    Canvas(Modifier.fillMaxSize()) {
        fun at(
            x: Float,
            down: Float,
        ) = Offset((x0 + x).dp.toPx(), down.dp.toPx())
        drawLine(grey, at(-18f, y), at(wide + 18f, y), 3.dp.toPx(), StrokeCap.Round)
        line.marks.forEach { drawLine(grey, at(line.place(it) * wide, y - 5), at(line.place(it) * wide, y + 5), 2.dp.toPx()) }
        people.forEachIndexed { i, p ->
            val light = seatLight(p.seat)
            if (kotlin.math.abs(ui.guesses.getValue(p.id) - truth) == best) {
                drawLine(light, at(own[i], y), at(truthX, y), 6.dp.toPx())
            }
            drawLine(light, at(faces[i], y - 60), at(own[i], y), 3.dp.toPx())
        }
        drawLine(white, at(truthX, y - 8), at(truthX, y + 32), 4.dp.toPx(), StrokeCap.Round)
    }
    line.marks.forEach { mark ->
        val x = line.place(mark) * wide
        // Not under the answer itself, which is written there much bigger
        if (kotlin.math.abs(x - truthX) > 56f) {
            Words(
                NumberLine.words(mark),
                14.sp,
                color = BenflixColors.Muted,
                align = TextAlign.Center,
                lines = 1,
                modifier = Modifier.offset((x0 + x - 35).dp, (y + 12).dp).width(70.dp),
            )
        }
    }
    people.forEachIndexed { i, p ->
        val guess = ui.guesses.getValue(p.id)
        val won = kotlin.math.abs(guess - truth) == best
        PartyFace(p.picture, p.seat, 42.dp, Modifier.offset((x0 + faces[i] - 21).dp, (y - 100).dp))
        Words(
            NumberLine.words(guess),
            15.sp,
            weight = if (won) FontWeight.SemiBold else FontWeight.Medium,
            color = if (won) BenflixColors.Text else BenflixColors.Muted,
            align = TextAlign.Center,
            lines = 1,
            modifier = Modifier.offset((x0 + faces[i] - 24).dp, (y - 124).dp).width(48.dp),
        )
    }
    // Right under its mark, but never over the poster or off the screen
    val half = ui.truthWords.length * 8.2f
    val middle = (x0 + truthX).coerceIn(266f + half, 940f - half)
    Words(
        ui.truthWords,
        28.sp,
        weight = FontWeight.SemiBold,
        align = TextAlign.Center,
        lines = 1,
        modifier = Modifier.offset((middle - 120).dp, (y + 36).dp).width(240.dp),
    )
}

// ---------- pieces of a round ----------

/** The answers to pick from. When the answer shows, the right one turns white and everyone stands on what they picked. */
@Composable
private fun Choices(
    ui: PartyUi,
    answer: Boolean,
    x: Dp,
    y: Dp,
    width: Dp,
    tall: Dp,
    gap: Dp,
    columns: Int = 1,
) {
    val wide = (width - 12.dp * (columns - 1)) / columns
    ui.choices.forEachIndexed { i, choice ->
        val right = answer && i == ui.right
        ChoiceTile(
            letter = 'A' + i,
            words = choice,
            answer = answer,
            right = right,
            voters = if (answer) ui.players.filter { ui.picks[it.id] == i } else emptyList(),
            modifier = Modifier.offset(x + (wide + 12.dp) * (i % columns), y + (tall + gap) * (i / columns)).size(wide, tall),
        )
    }
}

@Composable
internal fun ChoiceTile(
    letter: Char,
    words: String,
    answer: Boolean,
    right: Boolean,
    voters: List<PartyPlayer>,
    modifier: Modifier = Modifier,
    whole: Boolean = false,
) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier =
            modifier
                .background(tileColor(answer, right), BenflixShapes.Card)
                .padding(horizontal = 16.dp, vertical = if (whole) 12.dp else 0.dp),
    ) {
        Words(
            "$letter",
            18.sp,
            weight = FontWeight.SemiBold,
            color = if (right) tileWords(answer, true) else BenflixColors.Muted,
            modifier = Modifier.width(30.dp),
        )
        Words(
            words,
            if (words.length > 26) 16.sp else 18.sp,
            weight = FontWeight.Medium,
            color = tileWords(answer, right),
            lines = if (whole) Int.MAX_VALUE else 2,
            modifier = Modifier.weight(1f),
        )
        Voters(voters, 30.dp, 110.dp)
    }
}

/** The people who picked something, standing over each other a little; closer together when there are many */
@Composable
private fun RowScope.Voters(
    voters: List<PartyPlayer>,
    size: Dp,
    room: Dp,
) {
    if (voters.isEmpty()) return
    val step = if (voters.size == 1) 0.dp else ((room - size) / (voters.size - 1)).coerceAtMost(size - 7.dp)
    Box(Modifier.padding(start = 10.dp).size(size + step * (voters.size - 1), size)) {
        voters.forEachIndexed { i, p -> PartyFace(p.picture, p.seat, size, Modifier.offset(x = step * i), ring = 2.dp) }
    }
}

private fun tileColor(
    answer: Boolean,
    right: Boolean,
): Color =
    when {
        right -> BenflixColors.Text
        answer -> BenflixColors.Raised.copy(alpha = .5f)
        else -> BenflixColors.Raised
    }

private fun tileWords(
    answer: Boolean,
    right: Boolean,
): Color =
    when {
        right -> BenflixColors.PlainPage
        answer -> BenflixColors.Muted
        else -> BenflixColors.Text
    }

/** Everyone along the bottom, in the same place in every game. Lit = answered; after a round, the points they got. */
@Composable
private fun TvPlayers(
    ui: PartyUi,
    answer: Boolean,
) {
    val people = ui.players.filter { !it.away || answer }
    if (people.isEmpty()) return
    val each = WIDE / maxOf(people.size, 5)
    val crowded = people.size > 6
    people.forEachIndexed { i, p ->
        val lit = answer || p.id in ui.answered || p.id == ui.drawer
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(if (crowded) 8.dp else 11.dp),
            modifier = Modifier.offset(SIDE + each * i, 470.dp).size(each - 6.dp, 46.dp),
        ) {
            PartyFace(p.picture, p.seat, if (crowded) 38.dp else 44.dp, lit = lit && !p.away)
            Column(Modifier.weight(1f)) {
                Words(
                    p.name,
                    if (crowded) 14.sp else 16.sp,
                    weight = FontWeight.Medium,
                    color = if (lit) BenflixColors.Text else BenflixColors.Muted,
                    lines = 1,
                )
                val got = ui.gained[p.id] ?: 0
                val note = playerNote(ui, p, answer, got)
                if (note.isNotEmpty() && (!crowded || (got > 0 && answer))) {
                    Words(
                        note,
                        14.sp,
                        weight = if (answer && got > 0) FontWeight.SemiBold else FontWeight.Normal,
                        color = if (answer && got > 0) BenflixColors.Text else BenflixColors.Muted,
                        lines = 1,
                    )
                }
            }
        }
    }
}

internal fun playerNote(
    ui: PartyUi,
    p: PartyPlayer,
    answer: Boolean,
    got: Int,
): String =
    when {
        p.away -> "Left"
        answer -> if (got > 0) "+%,d".format(got) else "No points"
        p.id == ui.drawer && ui.phase == PartyPhase.DRAWING -> "Drawing"
        p.id in ui.answered -> if (ui.phase == PartyPhase.VOTE) "Voted" else "Answered"
        ui.phase == PartyPhase.WRITE -> "Writing"
        ui.phase == PartyPhase.VOTE -> "Voting"
        ui.phase == PartyPhase.DRAWING -> "Guessing"
        ui.kind == PartyKind.NAME_INTRO -> "Listening"
        else -> "Thinking"
    }

@Composable
internal fun PartyPicture(
    url: String,
    modifier: Modifier,
) = AsyncImage(
    model = url,
    contentDescription = null,
    contentScale = ContentScale.Crop,
    modifier = modifier.clip(BenflixShapes.Card).background(BenflixColors.Raised),
)

// ---------- the end ----------

@Composable
private fun TvOver(
    ui: PartyUi,
    viewModel: PartyViewModel,
) {
    val focus = rememberFirstLit()
    val people = ui.players.sortedByDescending { it.score }.take(MOST_PLAYERS)
    val spots = remember(people.map { it.score }) { FanShape.finish(people.map { it.score }) }
    Fan(
        from = FanShape.start,
        ends = spots.mapIndexed { i, spot -> FanEnd(spot.at, spot.width, people[i].seat) },
        moves = true,
    )
    people.forEachIndexed { i, p ->
        val at = spots[i].at
        val size = spots[i].size
        // Many people can win together, and then their pictures are too small for big words
        val won = spots[i].won && size > 66f
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(14.dp),
            modifier =
                Modifier
                    .offset((at.x - 4).dp, (at.y - size / 2).dp)
                    .size(PAGE_WIDE - at.x.dp - 16.dp, size.dp),
        ) {
            PartyFace(p.picture, p.seat, size.dp, ring = if (won) 4.dp else 3.dp)
            Column {
                Words(p.name + if (p.away) " (left)" else "", if (won) 28.sp else 18.sp, weight = FontWeight.SemiBold, lines = 1)
                Words(
                    "%,d".format(p.score),
                    if (won) 18.sp else 15.sp,
                    color = if (won) BenflixColors.Soft else BenflixColors.Muted,
                    lines = 1,
                )
            }
        }
    }
    Column(Modifier.offset(SIDE, 46.dp).width(330.dp)) {
        val words = winnerWords(ui)
        Words(words, if (words.length > 14) 28.sp else 40.sp, weight = FontWeight.SemiBold, lines = 3)
        Words(
            "${ui.kind.title}, ${ui.rounds} rounds",
            18.sp,
            color = BenflixColors.Soft,
            lines = 1,
            modifier = Modifier.padding(top = 8.dp, bottom = 26.dp),
        )
        PartyButton("Play again", Modifier.focusRequester(focus)) { viewModel.startGame() }
        PartyButton("Change players", Modifier.padding(top = 12.dp)) { viewModel.backToLobby() }
    }
}

internal fun winnerWords(ui: PartyUi): String {
    val top = ui.players.maxOfOrNull { it.score } ?: 0
    val winners = ui.players.filter { it.score == top }
    return when {
        top == 0 -> "Nobody scored"
        winners.size > 1 -> "It's a tie: " + winners.joinToString(" and ") { it.name }
        else -> "${winners[0].name} wins!"
    }
}

/** Where a line of light ends. All in dp of the page; [seat] null = an open spot, a thin grey line */
private data class FanEnd(
    val at: Offset,
    val width: Float,
    val seat: Int?,
)

/** Everyone's line of light, from one point. With [moves] the lines run out once, from the start to the pictures. */
@Composable
private fun Fan(
    from: Offset,
    ends: List<FanEnd>,
    moves: Boolean,
) {
    val out = remember { Animatable(if (moves) 0f else 1f) }
    LaunchedEffect(Unit) { out.animateTo(1f, tween(RUN_MS, easing = FastOutSlowInEasing)) }
    val grey = BenflixColors.Line
    Box(
        Modifier.fillMaxSize().drawWithCache {
            val dp = density
            val lines =
                ends.mapIndexed { i, e ->
                    val (c0, c1) = FanShape.bends(from, e.at, i)
                    Ribbon(from * dp, c0 * dp, c1 * dp, e.at * dp, e.width * dp, e.seat ?: 0) to
                        if (e.seat != null) {
                            null
                        } else {
                            Path().apply {
                                moveTo(from.x * dp, from.y * dp)
                                cubicTo(c0.x * dp, c0.y * dp, c1.x * dp, c1.y * dp, e.at.x * dp, e.at.y * dp)
                            }
                        }
                }
            val thin =
                androidx.compose.ui.graphics.drawscope
                    .Stroke(1.5f * dp)
            onDrawBehind {
                clipRect(right = size.width * out.value) {
                    lines.forEach { (light, open) -> if (open != null) drawPath(open, grey, style = thin) else light.draw(this) }
                }
            }
        },
    )
}

// ---------- words and buttons ----------

@Composable
internal fun Words(
    text: String,
    size: TextUnit,
    modifier: Modifier = Modifier,
    color: Color = BenflixColors.Text,
    weight: FontWeight = FontWeight.Normal,
    align: TextAlign = TextAlign.Start,
    lines: Int = Int.MAX_VALUE,
) = Text(
    text = text,
    fontSize = size,
    lineHeight = size * LINE,
    fontWeight = weight,
    color = color,
    textAlign = align,
    maxLines = lines,
    overflow = TextOverflow.Ellipsis,
    modifier = modifier,
)

/** Puts the remote on the page's main button when the page opens */
@Composable
private fun rememberFirstLit(): FocusRequester {
    val focus = remember { FocusRequester() }
    LaunchedEffect(Unit) { focus.tryRequestFocus() }
    return focus
}

/**
 * A button for the remote. It watches by itself whether the remote is on it: when a page changes, the TV library's button can
 * get the focus before it listens for it, and then it works but never lights up.
 */
@Composable
internal fun PartyButton(
    label: String,
    modifier: Modifier = Modifier,
    onClick: () -> Unit,
) {
    var lit by remember { mutableStateOf(false) }
    val ring = Border(BorderStroke(FocusRingWidth, BenflixColors.Focus), shape = BenflixShapes.Card)
    Button(
        onClick = onClick,
        shape = ButtonDefaults.shape(BenflixShapes.Card),
        colors =
            if (lit) {
                ButtonDefaults.colors(
                    containerColor = BenflixColors.FocusFill,
                    contentColor = BenflixColors.OnFocusFill,
                    focusedContainerColor = BenflixColors.FocusFill,
                    focusedContentColor = BenflixColors.OnFocusFill,
                    pressedContainerColor = BenflixColors.FocusFill,
                    pressedContentColor = BenflixColors.OnFocusFill,
                )
            } else {
                glowfinButtonColors()
            },
        border =
            if (lit) {
                ButtonDefaults.border(border = ring, focusedBorder = ring, pressedBorder = ring)
            } else {
                glowfinButtonBorder(BenflixShapes.Card)
            },
        modifier = modifier.onFocusChanged { lit = it.isFocused },
    ) {
        Words(
            label,
            18.sp,
            weight = FontWeight.SemiBold,
            color = if (lit) BenflixColors.OnFocusFill else LocalContentColor.current,
            lines = 1,
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 3.dp),
        )
    }
}

private val PAGE_WIDE = 960.dp
private val PAGE_TALL = 540.dp
private val SIDE = 48.dp
private val WIDE = 864.dp

/** Where the picture and the answers start, and how tall they are */
private val TOP = 142.dp
private val TALL = 288.dp
private val PLOTS_TALL = 314.dp
internal const val LINE = 1.32f
internal const val MOST_PLAYERS = 8
private const val RUN_MS = 700
