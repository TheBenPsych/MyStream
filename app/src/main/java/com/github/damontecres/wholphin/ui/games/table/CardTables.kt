package com.github.damontecres.wholphin.ui.games.table

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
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
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.github.damontecres.wholphin.ui.games.look.GamePhone
import com.github.damontecres.wholphin.ui.games.look.GameStage
import com.github.damontecres.wholphin.ui.games.look.PhoneHead
import com.github.damontecres.wholphin.ui.games.look.SIDE
import com.github.damontecres.wholphin.ui.games.look.WIDE
import com.github.damontecres.wholphin.ui.games.look.WordButton
import com.github.damontecres.wholphin.ui.games.look.at
import com.github.damontecres.wholphin.ui.games.party.Words
import com.github.damontecres.wholphin.ui.games.turns.TurnFace
import com.github.damontecres.wholphin.ui.games.turns.TurnPlayer
import com.github.damontecres.wholphin.ui.theme.BenflixColors
import com.github.damontecres.wholphin.ui.theme.BenflixShapes
import com.github.damontecres.wholphin.ui.theme.Glowfin
import com.github.damontecres.wholphin.ui.tryRequestFocus

/** What the three card tables need to know */
internal class TableView(
    val title: String,
    val ui: CardTableUi,
    val game: CardGame,
    /** Whose cards are on the screen, or -1 */
    val seat: Int,
    /** The menu isn't open over it */
    val active: Boolean,
    val press: (button: String, card: Int?) -> Boolean,
) {
    val players: List<TurnPlayer> get() = ui.players

    /** Who the page talks about: whoever plays now, or whoever just did */
    val now: Int get() = if (ui.lastLook >= 0) ui.lastLook else game.current

    /** What the person at the screen can do, or null while they only watch */
    val turn: SeatTurn? = if (seat >= 0 && ui.lastLook < 0 && seat == game.current) game.turn(seat) else null

    /** Everybody else, in the order they come up */
    val others: List<Int>
        get() {
            val from = now.coerceAtLeast(0)
            return (1 until game.seats).map { (from + it) % game.seats }
        }

    fun isPerson(seat: Int): Boolean = seat in 0 until ui.people

    /** "Theo, it's your turn", or "Glowfin's turn" */
    fun turnWords(seat: Int): String {
        val name = players[seat].name
        return if (isPerson(seat) && ui.lastLook < 0) "$name, it's your turn" else "$name's turn"
    }
}

/** A card table on the TV: the remote's keys, and the game's name with a line on the right */
@Composable
private fun TvTable(
    table: TableView,
    note: String,
    onMove: (dx: Int, dy: Int) -> Unit,
    onOk: () -> Unit,
    content: @Composable BoxScope.() -> Unit,
) {
    val focus = remember { FocusRequester() }
    LaunchedEffect(table.active) { if (table.active) focus.tryRequestFocus() }
    GameStage {
        Box(Modifier.fillMaxSize().tableKeys(focus, onMove, onOk)) {
            Words(table.title, 18.sp, weight = FontWeight.SemiBold, lines = 1, modifier = Modifier.at(SIDE, 24))
            Words(
                note,
                15.sp,
                color = BenflixColors.Muted,
                align = TextAlign.End,
                lines = 1,
                modifier = Modifier.at(SIDE, 26).width(WIDE.dp),
            )
            content()
        }
    }
}

/** A player's picture, name and a line. Only the one whose turn it is has their light. */
@Composable
private fun SeatLine(
    player: TurnPlayer,
    seat: Int,
    note: String,
    lit: Boolean,
    modifier: Modifier = Modifier,
    words: String = player.name,
    size: Dp = 46.dp,
) {
    Row(
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalAlignment = Alignment.CenterVertically,
        modifier = modifier,
    ) {
        TurnFace(player, seat, size, lit = lit, dim = false)
        Column {
            Words(words, 18.sp, weight = FontWeight.SemiBold, lines = 1)
            if (note.isNotBlank()) Words(note, 15.sp, color = BenflixColors.Muted, lines = 1)
        }
    }
}

/** A button the table's own keys move to: white while the remote is on it */
@Composable
private fun TableKey(
    label: String,
    lit: Boolean,
    onTap: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Box(
        contentAlignment = Alignment.Center,
        modifier =
            modifier
                .background(if (lit) BenflixColors.FocusFill else BenflixColors.Raised, BenflixShapes.Card)
                .onTap(onTap),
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

/** A phone's hand: as many rows as it needs, five or six cards next to each other */
@Composable
private fun PhoneCards(
    cards: List<Card>,
    picked: (Int) -> Boolean,
    dim: (Int) -> Boolean,
    onTap: (Int) -> Unit,
) {
    BoxWithConstraints(Modifier.fillMaxWidth()) {
        val across = if (cards.size > 10) 6 else 5
        val width = minOf((maxWidth - 10.dp * (across - 1)) / across, 84.dp)
        Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
            cards.indices.chunked(across).forEach { row ->
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    row.forEach { i ->
                        PlayingCard(
                            cards[i],
                            faceUp = true,
                            width = width,
                            picked = picked(i),
                            dim = dim(i),
                            modifier = Modifier.onTap { onTap(i) },
                        )
                    }
                }
            }
        }
    }
}

/** The oval in the middle of a phone's table */
@Composable
private fun PhoneOval(content: @Composable () -> Unit) {
    Row(
        horizontalArrangement = Arrangement.spacedBy(16.dp, Alignment.CenterHorizontally),
        verticalAlignment = Alignment.CenterVertically,
        modifier =
            Modifier
                .fillMaxWidth()
                .background(TableTop, RoundedCornerShape(80.dp))
                .border(2.dp, TableRim, RoundedCornerShape(80.dp))
                .padding(vertical = 18.dp, horizontal = 32.dp),
    ) { content() }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun PhoneSeats(
    table: TableView,
    seats: List<Int>,
) {
    FlowRow(
        horizontalArrangement = Arrangement.spacedBy(20.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
        modifier = Modifier.fillMaxWidth(),
    ) {
        seats.forEach { SeatLine(table.players[it], it, table.game.seatLine(it), lit = false, size = 40.dp) }
    }
}

// ---------------------------------------------------------------- Crazy Eights

private val CARD = 86.dp

@Composable
internal fun EightsTable(
    table: TableView,
    g: CrazyEights,
    isTv: Boolean,
) {
    val version = table.ui.version
    val turn = table.turn
    val picking = turn != null && g.pickingSuit
    val hand = if (table.seat >= 0) g.hand(table.seat) else emptyList()
    val bright =
        turn
            ?.playable
            .orEmpty()
            .sorted()
    val side = turn?.buttons?.firstOrNull { it.id == "draw" || it.id == "pass" }

    // The remote is on a card, on the suit to pick, or (-1) on the button beside the table
    var spot by remember(version, table.seat) {
        mutableIntStateOf(if (picking) 0 else bright.getOrNull(bright.size / 2) ?: -1)
    }

    fun ok(i: Int) {
        when {
            turn == null -> Unit
            picking -> table.press("suit$i", null)
            i < 0 -> side?.let { table.press(it.id, null) }
            i in turn.playable -> table.press("play", i)
        }
    }

    fun move(
        dx: Int,
        dy: Int,
    ) {
        when {
            turn == null -> Unit
            picking -> spot = (spot + dx).coerceIn(0, 3)
            dy < 0 && side != null -> spot = -1
            spot < 0 && (dy > 0 || dx < 0) -> spot = bright.lastOrNull() ?: -1
            dx > 0 && spot >= 0 -> spot = bright.firstOrNull { it > spot } ?: if (side != null) -1 else spot
            dx < 0 && spot >= 0 -> spot = bright.lastOrNull { it < spot } ?: spot
        }
    }

    val hint =
        when {
            picking -> "Pick the new suit"
            turn != null -> turn.prompt
            else -> ""
        }
    if (!isTv) {
        GamePhone {
            PhoneHead(table.title, "Match the suit or the number. An 8 fits on anything.")
            PhoneSeats(table, table.others)
            PhoneOval {
                PlayingCard(if (g.deckLeft > 0) Card(1, 0) else null, faceUp = false, width = 76.dp)
                PlayingCard(g.top, faceUp = true, width = 76.dp)
                if (g.matching != g.top.suit) SuitMark(g.matching, 40.dp)
            }
            if (table.now >= 0) {
                SeatLine(table.players[table.now], table.now, g.seatLine(table.now), lit = true, words = table.turnWords(table.now))
            }
            if (g.message.isNotBlank()) Words(g.message, 16.sp, color = BenflixColors.Soft)
            if (hint.isNotBlank()) Words(hint, 16.sp, weight = FontWeight.SemiBold)
            if (picking) {
                (0..3).chunked(2).forEach { row ->
                    Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        row.forEach { s -> SuitTile(s, false, Modifier.weight(1f).height(96.dp)) { ok(s) } }
                    }
                }
            } else {
                PhoneCards(hand, picked = { false }, dim = { turn != null && it !in turn.playable }, onTap = ::ok)
                if (side != null) WordButton(side.label, { ok(-1) }, Modifier.fillMaxWidth().height(52.dp))
            }
        }
        return
    }
    TvTable(table, "Match the suit or the number. An 8 fits on anything.", ::move, { ok(spot) }) {
        val others = table.others
        val pitch = if (others.size <= 3) 76 else 212 / (others.size - 1)
        others.forEachIndexed { i, seat ->
            SeatLine(
                table.players[seat],
                seat,
                g.seatLine(seat),
                lit = false,
                size = if (others.size <= 4) 46.dp else 42.dp,
                modifier = Modifier.at(SIDE, 84 + i * pitch).width(236.dp),
            )
        }
        Box(
            Modifier
                .at(300, 84)
                .size(360.dp, 206.dp)
                .background(TableTop, RoundedCornerShape(103.dp))
                .border(2.dp, TableRim, RoundedCornerShape(103.dp)),
        )
        PlayingCard(if (g.deckLeft > 0) Card(1, 0) else null, false, 98.dp, Modifier.at(374, 118).rotate(-3f))
        PlayingCard(g.top, true, 98.dp, Modifier.at(488, 118).rotate(3f))
        if (g.matching != g.top.suit) SuitMark(g.matching, 40.dp, Modifier.at(600, 167))
        if (table.now >= 0) {
            SeatLine(
                table.players[table.now],
                table.now,
                g.seatLine(table.now),
                lit = true,
                words = table.turnWords(table.now),
                modifier = Modifier.at(680, 118).width(270.dp),
            )
        }
        Words(g.message, 16.sp, color = BenflixColors.Soft, lines = 3, modifier = Modifier.at(680, 184).width(232.dp))
        if (side != null) TableKey(side.label, spot < 0, { ok(-1) }, Modifier.at(680, 262).size(190.dp, 46.dp))
        Words(
            hint,
            16.sp,
            color = BenflixColors.Soft,
            align = TextAlign.Center,
            lines = 1,
            modifier = Modifier.at(SIDE, 318).width(WIDE.dp),
        )
        if (picking) {
            for (s in 0..3) SuitTile(s, spot == s, Modifier.at(162 + s * 162, 364).size(150.dp, 112.dp)) { ok(s) }
        } else if (table.seat >= 0) {
            val spots = rememberHandSpots(hand.size, WIDE.dp, CARD)
            hand.forEachIndexed { i, card ->
                val here = turn != null && spot == i
                PlayingCard(
                    card,
                    faceUp = true,
                    width = CARD,
                    cursor = here,
                    dim = turn != null && i !in turn.playable,
                    tight = spots.tight,
                    modifier = Modifier.offset(SIDE.dp + spots.x(i), if (here) 360.dp else 376.dp).onTap { ok(i) },
                )
            }
        } else if (table.now >= 0) {
            HiddenHand(g.hand(table.now).size)
        }
    }
}

/** Somebody else's cards, seen from the back */
@Composable
private fun HiddenHand(cards: Int) {
    val spots = rememberHandSpots(cards, WIDE.dp, CARD)
    repeat(cards) { PlayingCard(Card(1, 0), false, CARD, Modifier.offset(SIDE.dp + spots.x(it), 376.dp)) }
}

@Composable
private fun SuitTile(
    suit: Int,
    lit: Boolean,
    modifier: Modifier,
    onTap: () -> Unit,
) {
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterVertically),
        modifier =
            modifier
                .background(if (lit) BenflixColors.FocusFill else BenflixColors.Raised, BenflixShapes.Card)
                .onTap(onTap),
    ) {
        val red = suit == 1 || suit == 2
        if (lit && !red) SuitMark(suit, 40.dp, color = BenflixColors.OnFocusFill) else SuitMark(suit, 40.dp)
        Words(
            SUIT_NAMES[suit].replaceFirstChar { it.uppercase() },
            18.sp,
            weight = FontWeight.SemiBold,
            color = if (lit) BenflixColors.OnFocusFill else BenflixColors.Text,
            lines = 1,
        )
    }
}

// ---------------------------------------------------------------- Go Fish

@Composable
internal fun FishTable(
    table: TableView,
    g: GoFish,
    isTv: Boolean,
) {
    val version = table.ui.version
    val turn = table.turn
    val hand = if (table.seat >= 0) g.hand(table.seat) else emptyList()
    val ranks = remember(version, table.seat) { hand.map { it.rank }.distinct() }
    val others = remember(version, table.seat) { table.others }
    val askable =
        others.filter { seat ->
            turn
                ?.buttons
                .orEmpty()
                .any { it.id == "ask$seat" }
        }
    val pass = turn?.buttons?.any { it.id == "pass" } == true
    // On a phone nothing is picked until you tap it
    var rank by remember(version, table.seat) { mutableIntStateOf(if (isTv) ranks.getOrNull(ranks.size / 2) ?: 0 else 0) }
    var person by remember(version, table.seat) { mutableIntStateOf(askable.firstOrNull() ?: -1) }
    var atPeople by remember(version, table.seat) { mutableStateOf(false) }

    fun ask(seat: Int) {
        val card = hand.indexOfFirst { it.rank == rank }
        if (turn != null && card >= 0 && seat in askable) table.press("ask$seat", card)
    }

    fun move(
        dx: Int,
        dy: Int,
    ) {
        when {
            turn == null || pass -> {
                Unit
            }

            dy != 0 -> {
                atPeople = dy < 0
            }

            atPeople -> {
                person = askable.getOrNull(askable.indexOf(person) + dx) ?: person
            }

            else -> {
                rank = ranks.getOrNull(ranks.indexOf(rank) + dx) ?: rank
            }
        }
    }

    fun ok() {
        when {
            turn == null -> Unit
            pass -> table.press("pass", null)
            atPeople -> ask(person)
            else -> atPeople = true
        }
    }

    val name =
        table.now
            .takeIf { it >= 0 }
            ?.let { table.players[it].name }
            .orEmpty()
    val asking = turn != null && !pass
    val head =
        when {
            asking && rank > 0 -> "$name, who has ${g.aWord(rank)}?"
            turn != null -> table.turnWords(table.now)
            g.message.isNotBlank() -> g.message
            else -> "$name's turn"
        }
    val under =
        when {
            turn == null -> ""
            pass -> turn.prompt
            isTv || rank == 0 -> "Pick a card, then pick who to ask."
            else -> "Now tap who to ask."
        }
    if (!isTv) {
        GamePhone {
            PhoneHead(table.title, "Four of a kind makes a set. ${pondLine(g)}.")
            if (turn != null && g.message.isNotBlank()) Words(g.message, 16.sp, color = BenflixColors.Soft)
            Words(head, 22.sp, weight = FontWeight.SemiBold)
            if (under.isNotBlank()) Words(under, 16.sp, color = BenflixColors.Soft)
            others.chunked(2).forEach { row ->
                Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    row.forEach { seat ->
                        FishPerson(
                            table,
                            seat,
                            lit = false,
                            can = !asking || seat in askable,
                            modifier = Modifier.weight(1f).height(132.dp),
                        ) { ask(seat) }
                    }
                    if (row.size == 1 && others.size > 1) Box(Modifier.weight(1f))
                }
            }
            PhoneCards(hand, picked = { asking && hand[it].rank == rank }, dim = { false }) { if (asking) rank = hand[it].rank }
            if (pass) WordButton("Next player", ::ok, Modifier.fillMaxWidth().height(52.dp))
        }
        return
    }
    TvTable(table, "Four of a kind makes a set", ::move, ::ok) {
        Words(
            head,
            if (turn != null) 28.sp else 22.sp,
            weight = FontWeight.SemiBold,
            lines = if (turn != null) 1 else 2,
            modifier = Modifier.at(SIDE, 82).width(WIDE.dp),
        )
        if (under.isNotBlank()) Words(under, 16.sp, color = BenflixColors.Soft, lines = 1, modifier = Modifier.at(SIDE, 124))
        val pitch = if (others.size <= 3) 220 else 172
        others.forEachIndexed { i, seat ->
            FishPerson(
                table,
                seat,
                lit = asking && atPeople && person == seat,
                can = !asking || seat in askable,
                modifier = Modifier.at(SIDE + i * pitch, 176).size((pitch - 16).dp, 140.dp),
            ) { ask(seat) }
        }
        if (g.pond > 1) PlayingCard(Card(1, 0), false, CARD, Modifier.at(768, 176).rotate(-5f))
        PlayingCard(if (g.pond > 0) Card(1, 0) else null, false, CARD, Modifier.at(782, 176).rotate(4f))
        Words(
            pondLine(g),
            15.sp,
            color = BenflixColors.Muted,
            align = TextAlign.Center,
            lines = 1,
            modifier = Modifier.at(728, 310).width(184.dp),
        )
        if (pass) {
            TableKey("Next player", true, ::ok, Modifier.at(SIDE, 322).size(190.dp, 44.dp))
        } else if (turn != null) {
            Words(g.message, 16.sp, color = BenflixColors.Soft, lines = 1, modifier = Modifier.at(SIDE, 330).width(670.dp))
        }
        if (table.seat < 0) {
            if (table.now >= 0) HiddenHand(g.hand(table.now).size)
            return@TvTable
        }
        val spots = rememberHandSpots(hand.size, WIDE.dp, CARD)
        hand.forEachIndexed { i, card ->
            val up = asking && card.rank == rank
            PlayingCard(
                card,
                faceUp = true,
                width = CARD,
                tight = spots.tight,
                modifier =
                    Modifier.offset(SIDE.dp + spots.x(i), if (up) 372.dp else 388.dp).onTap {
                        rank = card.rank
                        atPeople = false
                    },
            )
        }
        val first = hand.indexOfFirst { it.rank == rank }
        if (asking && first >= 0) {
            val many = hand.count { it.rank == rank }
            Box(
                Modifier
                    .offset(SIDE.dp + spots.x(first) - 6.dp, 366.dp)
                    .size(spots.step * (many - 1) + CARD + 12.dp, CARD * 1.4f + 12.dp)
                    .border(3.dp, if (atPeople) BenflixColors.Text else Glowfin.Aqua, RoundedCornerShape(15.dp)),
            )
        }
    }
}

private fun pondLine(g: GoFish): String =
    when (g.pond) {
        0 -> "No cards left to fish"
        1 -> "1 card to fish"
        else -> "${g.pond} cards to fish"
    }

@Composable
private fun FishPerson(
    table: TableView,
    seat: Int,
    lit: Boolean,
    can: Boolean,
    modifier: Modifier,
    onTap: () -> Unit,
) {
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
        modifier =
            modifier
                .background(if (lit) BenflixColors.FocusFill else BenflixColors.Panel, BenflixShapes.Card)
                .onTap(onTap)
                .alpha(if (can) 1f else .5f),
    ) {
        TurnFace(table.players[seat], seat, 60.dp)
        Words(
            table.players[seat].name,
            18.sp,
            weight = FontWeight.SemiBold,
            color = if (lit) BenflixColors.OnFocusFill else BenflixColors.Text,
            lines = 1,
            modifier = Modifier.padding(top = 6.dp),
        )
        Words(
            table.game.seatLine(seat),
            15.sp,
            color = if (lit) BenflixColors.OnFocusFill else BenflixColors.Muted,
            lines = 1,
        )
    }
}

// ---------------------------------------------------------------- Blackjack

@Composable
internal fun BlackjackTable(
    table: TableView,
    g: Blackjack,
    isTv: Boolean,
) {
    val turn = table.turn
    val buttons = turn?.buttons.orEmpty()
    var spot by remember(table.ui.version) { mutableIntStateOf(0) }

    fun ok(i: Int) {
        buttons.getOrNull(i)?.let { table.press(it.id, null) }
    }

    val hand = "Hand ${g.handNo.coerceAtLeast(1) + if (g.betting && g.handNo > 0) 1 else 0} of ${g.handsPerNight}"
    val dealer =
        when {
            g.dealerShows.isEmpty() -> "Pretend chips only"
            g.dealerHides -> "Shows ${g.dealerShows[0].let { if (it.rank == 1) "an ace" else "a ${Blackjack.value(it)}" }}"
            else -> "Has ${Blackjack.total(g.dealerShows).first}"
        }
    val said =
        when {
            g.betting && turn != null -> "${table.players[table.now].name}, how much do you bet?"
            else -> g.message
        }
    val rest = g.dealerShows + if (g.dealerHides) listOf(null) else emptyList()
    if (!isTv) {
        GamePhone {
            PhoneHead(table.title, "$hand. Closest to 21 wins.")
            PhoneOval {
                Column {
                    Words("Glowfin deals", 18.sp, weight = FontWeight.SemiBold, lines = 1)
                    Words(dealer, 15.sp, color = BenflixColors.Muted, lines = 1)
                }
                CardFan(rest, 52.dp, 130.dp)
            }
            Words(said, 16.sp, color = BenflixColors.Soft)
            for (seat in 0 until g.seats) {
                Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
                    SeatLine(
                        table.players[seat],
                        seat,
                        g.handLine(seat).ifBlank { g.seatLine(seat) },
                        lit = seat == table.now,
                        modifier = Modifier.weight(1f),
                    )
                    g.handsOf(seat).forEachIndexed { h, cards ->
                        CardFan(cards, 40.dp, 84.dp, dim = g.playingHand(seat).let { it >= 0 && it != h }, Modifier.padding(start = 8.dp))
                    }
                    if (g.handsOf(seat).size == 1) {
                        Words(
                            g.totals(seat),
                            22.sp,
                            weight = FontWeight.SemiBold,
                            align = TextAlign.End,
                            lines = 1,
                            modifier = Modifier.width(40.dp),
                        )
                    }
                }
            }
            buttons.chunked(2).forEachIndexed { r, row ->
                Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    row.forEachIndexed { i, b -> WordButton(b.label, { ok(r * 2 + i) }, Modifier.weight(1f).height(52.dp), size = 16) }
                }
            }
        }
        return
    }
    TvTable(
        table,
        "$hand. Closest to 21 wins.",
        onMove = { dx, dy -> spot = (spot + dx + dy).coerceIn(0, (buttons.size - 1).coerceAtLeast(0)) },
        onOk = { ok(spot) },
    ) {
        Box(
            Modifier
                .at(300, 70)
                .size(360.dp, 164.dp)
                .background(TableTop, RoundedCornerShape(82.dp))
                .border(2.dp, TableRim, RoundedCornerShape(82.dp)),
        )
        if (rest.isEmpty()) {
            PlayingCard(Card(1, 0), false, 82.dp, Modifier.at(439, 94))
        } else {
            Box(Modifier.at(330, 94).width(300.dp), contentAlignment = Alignment.TopCenter) { CardFan(rest, 82.dp, 300.dp, step = 92.dp) }
        }
        Column(horizontalAlignment = Alignment.End, modifier = Modifier.at(SIDE, 126).width(232.dp)) {
            Words("Glowfin deals", 18.sp, weight = FontWeight.SemiBold, lines = 1)
            Words(dealer, 15.sp, color = BenflixColors.Muted, lines = 1)
        }
        Words(said, 16.sp, color = BenflixColors.Soft, align = TextAlign.Center, lines = 1, modifier = Modifier.at(270, 248).width(420.dp))
        buttons.forEachIndexed { i, b ->
            TableKey(b.label, spot == i, { ok(i) }, Modifier.at(700, 70 + i * 54).size(212.dp, 46.dp))
        }
        val pitch = minOf(WIDE / g.seats, 294)
        val from = SIDE + (WIDE - pitch * g.seats) / 2
        for (seat in 0 until g.seats) BlackjackSeat(table, g, seat, pitch, Modifier.at(from + seat * pitch, 296).size(pitch.dp, 200.dp))
    }
}

/** One player at the Blackjack table: the cards, what they add up to, the bet and who it is */
@Composable
private fun BlackjackSeat(
    table: TableView,
    g: Blackjack,
    seat: Int,
    pitch: Int,
    modifier: Modifier,
) {
    val hands = g.handsOf(seat)
    val now = seat == table.now
    val roomy = pitch >= 260
    val beside = roomy && hands.size < 2
    val card = if (roomy) 74.dp else minOf((pitch * .3f).dp, 62.dp)
    val bright = if (now || g.current < 0) BenflixColors.Text else BenflixColors.Soft
    Box(modifier) {
        val wide = if (beside) 138.dp else (pitch - 24).dp / hands.size.coerceAtLeast(1)
        hands.forEachIndexed { h, cards ->
            CardFan(
                cards,
                card,
                wide - 8.dp,
                dim = g.playingHand(seat).let { it >= 0 && it != h },
                modifier = Modifier.offset(12.dp + wide * h, if (now) 2.dp else 10.dp),
            )
        }
        if (beside && hands.isNotEmpty()) {
            Column(Modifier.offset(158.dp, 8.dp)) {
                Words(g.totals(seat), 40.sp, weight = FontWeight.SemiBold, color = bright, lines = 1)
                Words(g.handLine(seat), 15.sp, color = BenflixColors.Muted, lines = 2)
            }
        } else {
            Row(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.offset(12.dp, if (hands.isEmpty()) 104.dp else card * 1.4f + 12.dp).width((pitch - 16).dp),
            ) {
                if (hands.isNotEmpty()) Words(g.totals(seat), 18.sp, weight = FontWeight.SemiBold, color = bright, lines = 1)
                Words(g.handLine(seat), 15.sp, color = BenflixColors.Muted, lines = 1)
            }
        }
        val left = g.seatLine(seat)
        SeatLine(
            table.players[seat],
            seat,
            if (roomy) left else left.removeSuffix(" left"),
            lit = now,
            words = if (now && roomy) table.turnWords(seat) else table.players[seat].name,
            size = if (roomy) 46.dp else 38.dp,
            modifier = Modifier.offset(12.dp, 142.dp).width((pitch - 14).dp),
        )
    }
}

/** Cards next to each other, closer together when they need to fit in [wide]. A null one lies face down. */
@Composable
private fun CardFan(
    cards: List<Card?>,
    card: Dp,
    wide: Dp,
    dim: Boolean = false,
    modifier: Modifier = Modifier,
    step: Dp = card * .68f,
) {
    if (cards.isEmpty()) return
    val each = minOf(step, (wide - card) / (cards.size - 1).coerceAtLeast(1))
    Box(modifier.size(each * (cards.size - 1) + card, card * 1.4f)) {
        cards.forEachIndexed { i, c ->
            PlayingCard(
                c ?: Card(1, 0),
                faceUp = c != null,
                width = card,
                dim = dim,
                tight = each < card * .62f,
                modifier = Modifier.offset(x = each * i),
            )
        }
    }
}
