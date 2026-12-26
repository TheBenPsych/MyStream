package com.github.damontecres.wholphin.ui.games.party

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.github.damontecres.wholphin.ui.games.ember.PhoneAction
import com.github.damontecres.wholphin.ui.games.ember.PhonePerson
import com.github.damontecres.wholphin.ui.games.ember.PhoneView
import com.github.damontecres.wholphin.ui.games.table.onTap
import com.github.damontecres.wholphin.ui.theme.BenflixColors
import com.github.damontecres.wholphin.ui.theme.BenflixShapes

/** A phone in a party game: your own line of light at the top, and what to do now under it */
@Composable
internal fun PartyPhone(
    v: PhoneView,
    onPress: (String) -> Unit,
    onType: (String) -> Unit,
    onDraw: (String) -> Unit,
    onLeave: () -> Unit,
) {
    // What was tapped here, and the buttons it was tapped on: they stay up, with yours in white, until everyone is done
    var sent by remember(v.title, v.round) { mutableStateOf<String?>(null) }
    var shown by remember(v.title, v.round) { mutableStateOf(v.actions) }
    if (v.actions.isNotEmpty() && v.actions != shown) shown = v.actions

    if (v.gained < 0) PhoneTop(v) else Words(v.name, 18.sp, weight = FontWeight.SemiBold, lines = 1)
    when {
        v.place > 0 && v.gained >= 0 -> {
            AfterRound(v)
        }

        v.people.isNotEmpty() -> {
            Words(if (v.place > 0) v.title else "Look at the TV", 28.sp, weight = FontWeight.SemiBold)
            Words(
                if (v.place > 0) "The TV can start another game." else "${v.game} starts when someone presses Start.",
                18.sp,
                color = BenflixColors.Soft,
            )
            People(v.people, v.name, scores = v.place > 0)
        }

        v.input == "draw" -> {
            Words("Draw this. Only you can see it, and no letters or numbers.", 18.sp, color = BenflixColors.Soft)
            Words(v.secret, 28.sp, weight = FontWeight.SemiBold)
            DrawPad(v.round, v.seat, onLine = onDraw)
            Words("${v.answered} of ${v.asked} have guessed it.", 18.sp, color = BenflixColors.Soft)
        }

        v.input == "number" || v.input == "text" -> {
            Words(v.text, 24.sp, weight = FontWeight.SemiBold)
            SendBox(
                round = v.round,
                number = v.input == "number",
                hint = v.hint.ifBlank { if (v.input == "number") "Your number" else "Your words" },
                light = seatLight(v.seat),
                onSend = onType,
            )
        }

        shown.isNotEmpty() -> {
            // Once you have answered, the TV sends no more buttons and a thank-you instead of the question
            if (v.actions.isNotEmpty()) Words(v.text, 24.sp, weight = FontWeight.SemiBold)
            shown.forEachIndexed { i, a ->
                PhoneChoice(a, 'A' + i, picked = a.id == sent, over = v.actions.isEmpty()) {
                    if (v.actions.isNotEmpty()) {
                        sent = a.id
                        onPress(a.id)
                    }
                }
            }
            if (v.actions.isEmpty()) Waiting(v, "Sent. ")
        }

        else -> {
            Words(v.text, 24.sp, weight = FontWeight.SemiBold)
            Waiting(v, "")
        }
    }
    PhoneButton("Leave the game", onClick = onLeave)
}

/** Your name, your points and your line of light running to your picture */
@Composable
private fun PhoneTop(v: PhoneView) {
    val score = if (v.people.isNotEmpty() && v.place == 0) "You're in" else "%,d points".format(v.score)
    Box(Modifier.fillMaxWidth().height(104.dp)) {
        Box(
            Modifier.fillMaxSize().drawWithCache {
                val end = Offset(size.width - 48.dp.toPx(), 29.dp.toPx())
                val low = size.height - 6.dp.toPx()
                val ribbon =
                    Ribbon(
                        start = Offset(-16.dp.toPx(), low),
                        out = Offset(size.width * .3f, low - 6.dp.toPx()),
                        into = Offset(size.width * .52f, end.y + 16.dp.toPx()),
                        end = end,
                        width = 15.dp.toPx(),
                        seat = v.seat,
                    )
                onDrawBehind { ribbon.draw(this) }
            },
        )
        Column(Modifier.widthIn(max = 190.dp)) {
            Words(v.name, 18.sp, weight = FontWeight.SemiBold, lines = 1)
            Words(score, 15.sp, color = BenflixColors.Muted, lines = 1)
        }
        PartyFace(v.picture, v.seat, 58.dp, Modifier.align(Alignment.TopEnd))
    }
}

/** What the round brought you: your line of light has come up to your picture */
@Composable
private fun AfterRound(v: PhoneView) {
    Box(
        Modifier.fillMaxWidth().heightIn(min = 500.dp).drawWithCache {
            val middle = 86.dp.toPx()
            val ribbon =
                Ribbon(
                    start = Offset(-16.dp.toPx(), size.height - 10.dp.toPx()),
                    out = Offset(middle * 1.3f, size.height - 20.dp.toPx()),
                    into = Offset(middle, size.height * .6f),
                    end = Offset(middle, 130.dp.toPx()),
                    width = 40.dp.toPx(),
                    seat = v.seat,
                )
            onDrawBehind { ribbon.draw(this) }
        },
    ) {
        PartyFace(v.picture, v.seat, 140.dp, Modifier.padding(start = 16.dp), ring = 6.dp)
        Column(
            verticalArrangement = Arrangement.spacedBy(4.dp),
            modifier = Modifier.fillMaxWidth().padding(start = 174.dp, top = 38.dp),
        ) {
            if (v.gained > 0) {
                Words("+%,d".format(v.gained), 44.sp, weight = FontWeight.SemiBold, lines = 1)
            } else {
                Words("No points", 28.sp, weight = FontWeight.SemiBold, lines = 1)
            }
            Words(v.text, 18.sp, color = BenflixColors.Soft, modifier = Modifier.padding(top = 60.dp, bottom = 26.dp))
            Words("You are", 15.sp, color = BenflixColors.Muted)
            Words(placeWords(v.place), 28.sp, weight = FontWeight.SemiBold)
            if (v.behind.isNotBlank()) Words(v.behind, 16.sp, color = BenflixColors.Muted)
        }
    }
}

/** 1st, 2nd, 3rd, 4th … (a party has 8 people at most) */
internal fun placeWords(place: Int): String =
    when (place) {
        1 -> "1st"
        2 -> "2nd"
        3 -> "3rd"
        else -> "${place}th"
    }

@Composable
private fun Waiting(
    v: PhoneView,
    before: String,
) {
    val more = (v.asked - v.answered).coerceAtLeast(0)
    if (more == 0) return
    Words(
        "$before$more more to go.",
        16.sp,
        color = BenflixColors.Muted,
        align = TextAlign.Center,
        modifier = Modifier.fillMaxWidth(),
    )
}

@Composable
private fun PhoneChoice(
    action: PhoneAction,
    letter: Char,
    picked: Boolean,
    over: Boolean,
    onPick: () -> Unit,
) {
    // A plot to vote for brings its own number ("2. …"), the same as on the TV
    val number = action.label.substringBefore(". ", "").takeIf { action.id.startsWith("p") && it.toIntOrNull() != null }
    val words = if (number != null) action.label.substringAfter(". ") else action.label
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier =
            Modifier
                .fillMaxWidth()
                .heightIn(min = if (number != null) 72.dp else 80.dp)
                .clip(BenflixShapes.Card)
                .background(if (picked) BenflixColors.Text else BenflixColors.Raised)
                .press(onPick)
                .padding(horizontal = 20.dp, vertical = 12.dp),
    ) {
        val ink =
            if (picked) {
                BenflixColors.PlainPage
            } else if (over) {
                BenflixColors.Muted
            } else {
                BenflixColors.Text
            }
        Words(
            number ?: "$letter",
            22.sp,
            weight = FontWeight.SemiBold,
            color = if (picked) ink else BenflixColors.Muted,
            modifier = Modifier.width(40.dp),
        )
        Words(words, if (number != null) 17.sp else 20.sp, weight = FontWeight.Medium, color = ink, modifier = Modifier.weight(1f))
    }
}

@Composable
private fun People(
    people: List<PhonePerson>,
    me: String,
    scores: Boolean,
) {
    Column(verticalArrangement = Arrangement.spacedBy(12.dp), modifier = Modifier.fillMaxWidth().padding(vertical = 14.dp)) {
        if (!scores) {
            Words("${people.size} ${if (people.size == 1) "player is" else "players are"} in", 15.sp, color = BenflixColors.Muted)
        }
        people.forEach { p ->
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                PartyFace(p.picture, p.seat, 46.dp)
                Words(
                    if (p.name == me) "${p.name} (you)" else p.name,
                    18.sp,
                    weight = FontWeight.Medium,
                    lines = 1,
                    modifier = Modifier.weight(1f),
                )
                if (scores) Words("%,d".format(p.score), 18.sp, weight = FontWeight.SemiBold, lines = 1)
            }
        }
    }
}

/** A tap that also tells a screen reader this is a button */
private fun Modifier.press(action: () -> Unit): Modifier =
    onTap(action).semantics(mergeDescendants = true) {
        role = Role.Button
        onClick {
            action()
            true
        }
    }

/** A full, finger-sized button. [bright] is the one thing to press on the page. */
@Composable
internal fun PhoneButton(
    label: String,
    modifier: Modifier = Modifier,
    bright: Boolean = false,
    onClick: () -> Unit,
) = Box(
    contentAlignment = Alignment.Center,
    modifier =
        modifier
            .fillMaxWidth()
            .height(56.dp)
            .clip(BenflixShapes.Card)
            .background(if (bright) BenflixColors.Text else BenflixColors.Raised)
            .press(onClick),
) {
    Words(
        label,
        18.sp,
        weight = if (bright) FontWeight.SemiBold else FontWeight.Medium,
        color = if (bright) BenflixColors.PlainPage else BenflixColors.Text,
        lines = 1,
    )
}

// ---------- a phone or tablet in the TV's place ----------

/** The game is being shown on a phone or tablet instead of a TV: the same pieces, under each other */
@Composable
internal fun PartyOnPhone(
    ui: PartyUi,
    viewModel: PartyViewModel,
) {
    Box(contentAlignment = Alignment.TopCenter, modifier = Modifier.fillMaxSize().verticalScroll(rememberScrollState())) {
        Column(
            verticalArrangement = Arrangement.spacedBy(14.dp),
            modifier = Modifier.widthIn(max = 640.dp).fillMaxWidth().padding(16.dp),
        ) {
            when (ui.phase) {
                PartyPhase.LOBBY -> {
                    Words(ui.kind.title, 30.sp, weight = FontWeight.SemiBold)
                    Words(ui.kind.about, 17.sp, color = BenflixColors.Soft)
                    ui.error?.let { Words(it, 16.sp) }
                    PhoneButton(startWords(ui), bright = ui.players.size >= ui.kind.minPlayers) { viewModel.startGame() }
                    Words("Join on your phone", 18.sp, weight = FontWeight.SemiBold)
                    Words(
                        "Open Glowfin, go to Games and press Join party. Everyone needs the same Wi-Fi as this phone.",
                        17.sp,
                        color = BenflixColors.Soft,
                    )
                    if (ui.players.isEmpty()) {
                        Words("Nobody has joined yet", 15.sp, color = BenflixColors.Muted)
                    } else {
                        People(ui.players.map { PhonePerson(it.name, it.seat, it.picture) }, me = "", scores = false)
                    }
                }

                PartyPhase.OVER -> {
                    Words(winnerWords(ui), 30.sp, weight = FontWeight.SemiBold)
                    People(
                        ui.players.sortedByDescending { it.score }.map { PhonePerson(it.name, it.seat, it.picture, it.score) },
                        me = "",
                        scores = true,
                    )
                    PhoneButton("Play again", bright = true) { viewModel.startGame() }
                    PhoneButton("Change players") { viewModel.backToLobby() }
                }

                else -> {
                    RoundOnPhone(ui)
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun RoundOnPhone(ui: PartyUi) {
    val answer = ui.phase == PartyPhase.REVEAL
    Row(
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier.fillMaxWidth(),
    ) {
        Words("${ui.kind.title} · Round ${ui.round} of ${ui.rounds}", 15.sp, color = BenflixColors.Muted)
        if (!answer) SecondsOnPhone(ui)
    }
    Words(if (answer) ui.reveal else ui.prompt, 22.sp, weight = FontWeight.SemiBold)
    if (ui.kind == PartyKind.DRAW) {
        DrawingBoard(ui.lines, ui.players.firstOrNull { it.id == ui.drawer }?.seat ?: 0, Modifier.fillMaxWidth())
    } else if (ui.kind == PartyKind.NAME_INTRO) {
        SongLines(playing = ui.sound != null && !answer, modifier = Modifier.fillMaxWidth().height(110.dp))
    }
    ui.image?.let {
        if (ui.wide) {
            PartyPicture(it, Modifier.fillMaxWidth().aspectRatio(16f / 9f))
        } else {
            PartyPicture(it, Modifier.width(150.dp).aspectRatio(2f / 3f))
        }
    }
    val words = if (ui.plots.isNotEmpty()) ui.plots.map { it.text } else ui.choices
    words.forEachIndexed { i, text ->
        ChoiceTile(
            letter = if (ui.plots.isNotEmpty()) '1' + i else 'A' + i,
            words = text,
            answer = answer,
            right = answer && i == ui.right,
            voters = if (answer) ui.players.filter { ui.picks[it.id] == i } else emptyList(),
            modifier = Modifier.fillMaxWidth().heightIn(min = 56.dp),
            whole = true,
        )
    }
    if (answer && ui.guesses.isNotEmpty()) {
        Words(
            ui.guesses.entries.joinToString("\n") { (id, g) ->
                "${ui.players.firstOrNull { it.id == id }?.name ?: "Someone"}: ${NumberLine.words(g)}"
            },
            17.sp,
            color = BenflixColors.Soft,
        )
    }
    FlowRow(horizontalArrangement = Arrangement.spacedBy(18.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        ui.players.filter { !it.away || answer }.forEach { p ->
            val lit = answer || p.id in ui.answered || p.id == ui.drawer
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                PartyFace(p.picture, p.seat, 40.dp, lit = lit && !p.away)
                Column {
                    Words(p.name, 15.sp, weight = FontWeight.Medium, lines = 1)
                    Words(playerNote(ui, p, answer, ui.gained[p.id] ?: 0), 13.sp, color = BenflixColors.Muted, lines = 1)
                }
            }
        }
    }
}

@Composable
private fun SecondsOnPhone(ui: PartyUi) {
    val time = rememberTimeLeft(ui.endsAt, ui.lasts)
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        TimeLine(time, Modifier.width(90.dp).height(24.dp))
        Words("${time.seconds.value}", 22.sp, weight = FontWeight.SemiBold)
    }
}
