package com.github.damontecres.wholphin.ui.games.table

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.focusable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModel
import androidx.tv.material3.Text
import com.github.damontecres.wholphin.services.NavigationManager
import com.github.damontecres.wholphin.ui.games.oneremote.BackToTheTvGame
import com.github.damontecres.wholphin.ui.games.oneremote.DontWakeTheBearGame
import com.github.damontecres.wholphin.ui.games.oneremote.GoingDownGame
import com.github.damontecres.wholphin.ui.games.oneremote.OneMoreRollGame
import com.github.damontecres.wholphin.ui.games.oneremote.OneRemoteSetup
import com.github.damontecres.wholphin.ui.games.oneremote.TenDaysOnTheIslandGame
import com.github.damontecres.wholphin.ui.games.oneremote.rememberOneRemoteShelf
import com.github.damontecres.wholphin.ui.games.turns.TurnPlayer
import com.github.damontecres.wholphin.ui.games.turns.WhoIsPlaying
import com.github.damontecres.wholphin.ui.theme.BenflixColors
import com.github.damontecres.wholphin.ui.theme.BenflixFont
import com.github.damontecres.wholphin.ui.theme.BenflixShapes
import com.github.damontecres.wholphin.ui.theme.BenflixType
import com.github.damontecres.wholphin.ui.theme.Button
import com.github.damontecres.wholphin.ui.theme.buttonBorder
import com.github.damontecres.wholphin.ui.theme.buttonColors
import com.github.damontecres.wholphin.ui.theme.mainAtRest
import com.github.damontecres.wholphin.ui.theme.plainAtRest
import com.github.damontecres.wholphin.ui.tryRequestFocus
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject

/**
 * The Table tab's games (Ben 2026-11-27: "focus on tabletop and card games"). Classic games anyone may make, played
 * on the TV with one remote, or against Glowfin.
 */
enum class TableGame(
    val title: String,
    /** "Board game", "Card game" or "Dice game" */
    val kind: String,
    val players: String,
    val minutes: String,
    val about: String,
    val steps: List<String>,
    /** Can play against Glowfin */
    val versus: Boolean,
    val colors: List<Color>,
    /** Card games: how many players the table needs and has room for, with Glowfin's */
    val seatsMin: Int = 0,
    val seatsMax: Int = 0,
    val seatsStart: Int = seatsMax,
    /** Shows on Kids profiles */
    val kids: Boolean = true,
) {
    SOLITAIRE(
        "Solitaire",
        "Card game",
        "1 player",
        "About 10 min",
        "The classic one-player card game. Build four piles from ace to king, one suit each.",
        listOf(
            "Move cards onto the next card down in the other colour.",
            "OK picks a card up, OK again puts it down. OK twice sends it home.",
            "Only a king goes in an empty space.",
        ),
        false,
        listOf(Color(0xFF7C3AED), Color(0xFF2E1065)),
    ),
    CHECKERS(
        "Checkers",
        "Board game",
        "1 or 2 players",
        "About 15 min",
        "Jump your way across the board. Play someone next to you, or play Glowfin.",
        listOf(
            "Move one square forward on the diagonal.",
            "Jumping a piece takes it, and you must jump when you can.",
            "Reach the far side to become a king that moves both ways.",
        ),
        true,
        listOf(Color(0xFFDC2626), Color(0xFF450A0A)),
    ),
    CHESS(
        "Chess",
        "Board game",
        "1 or 2 players",
        "About 30 min",
        "The full game, with every rule. Play someone next to you, or Glowfin at three levels.",
        listOf(
            "Pick a piece with OK. Dots show where it can go.",
            "Trap the other king to win.",
            "Back opens the menu, where you can take a move back.",
        ),
        true,
        listOf(Color(0xFF4338CA), Color(0xFF1E1B4B)),
    ),
    FOUR_ROW(
        "Four in a Row",
        "Board game",
        "1 or 2 players",
        "About 5 min",
        "Drop discs into the frame. First to get four in a line wins.",
        listOf("Left and right pick a column.", "OK drops your disc.", "Four in a row in any direction wins."),
        true,
        listOf(Color(0xFFCA8A04), Color(0xFF422006)),
    ),
    FIVE_DICE(
        "Five Dice",
        "Dice game",
        "1 to 6 players",
        "About 15 min",
        "Roll five dice up to three times a turn, keep the ones you like, and fill your score sheet.",
        listOf(
            "Roll, then OK on a die to keep it for the next roll.",
            "After up to three rolls, pick a box on your sheet.",
            "13 turns each. The biggest total wins.",
        ),
        true,
        listOf(Color(0xFF9333EA), Color(0xFF3B0764)),
    ),
    CRAZY_EIGHTS(
        "Crazy Eights",
        "Card game",
        "1 to 6 players",
        "About 10 min",
        "Match the suit or the number. Eights change the suit. First out of cards wins.",
        listOf(
            "Play a card that matches the top card's suit or number.",
            "An 8 goes on anything, and you pick the new suit.",
            "Nothing fits? Draw one. First with no cards wins.",
        ),
        true,
        listOf(Color(0xFF16A34A), Color(0xFF052E16)),
        seatsMin = 2,
        seatsMax = 6,
        seatsStart = 4,
    ),
    GO_FISH(
        "Go Fish",
        "Card game",
        "1 to 5 players",
        "About 10 min",
        "Ask for the cards you need. An easy one for little ones.",
        listOf(
            "Pick a card you hold, then who to ask for that number.",
            "They hand them over, or say Go fish and you draw one.",
            "Four of a number makes a set. Most sets wins.",
        ),
        true,
        listOf(Color(0xFF2563EB), Color(0xFF172554)),
        seatsMin = 2,
        seatsMax = 5,
        seatsStart = 4,
    ),
    BLACKJACK(
        "Blackjack",
        "Card game",
        "1 to 6 players",
        "About 20 min",
        "Get closer to 21 than Glowfin without going over. Pretend chips only, no money.",
        listOf(
            "Everyone starts with 100 pretend chips and bets each hand. Glowfin deals.",
            "Take a card, or stay with what you have. Over 21 loses.",
            "After 10 hands, the most chips wins.",
        ),
        true,
        listOf(Color(0xFFB45309), Color(0xFF451A03)),
        seatsMin = 1,
        seatsMax = 6,
        seatsStart = 3,
        kids = false,
    ),
    ONE_MORE_ROLL(
        "One more roll",
        "Dice game",
        "2 to 8 players",
        "About 15 min",
        "Keep rolling to add points, or stop and keep them. Roll a one and you lose them all.",
        listOf(
            "Roll two dice and add them up.",
            "Stop to keep your points, or roll for more.",
            "A one wipes out your turn. First to 100 wins, or 50 with five or more players.",
        ),
        false,
        listOf(Color(0xFF0B7F86), Color(0xFF02252B)),
    ),
    BEAR(
        "Don't wake the bear",
        "Party game",
        "2 to 8 players",
        "About 5 min",
        "Take turns stealing honey. One jar wakes the bear, and nobody knows which one.",
        listOf(
            "On your turn, pick any jar.",
            "Safe? Then it's the next player's turn.",
            "Wake the bear and you lose a life. The last one in wins the honey.",
        ),
        false,
        listOf(Color(0xFF24407F), Color(0xFF080F26)),
    ),
    BACK_TO_TV(
        "Back to the TV",
        "Party game",
        "2 to 8 players",
        "About 10 min",
        "One person turns around. Everyone else sees the word and describes it without saying it.",
        listOf(
            "The guesser turns their back to the TV.",
            "Everyone else describes the word, without the three words on the screen.",
            "Guess as many as you can in a minute. Most words wins.",
        ),
        false,
        listOf(Color(0xFF5A2BB0), Color(0xFF170738)),
    ),
    ISLAND(
        "Ten days on the island",
        "Party game",
        "1 to 8 players, one team",
        "About 10 min",
        "You're all stuck on an island together. Each day, one person decides for everyone.",
        listOf(
            "See what happened today, and argue about it.",
            "Whoever's turn it is makes the choice.",
            "Keep food, water and spirits up for ten days, or finish the boat and sail home.",
        ),
        false,
        listOf(Color(0xFF12A4C8), Color(0xFF033348)),
    ),
    GOING_DOWN(
        "Going down",
        "Party game",
        "1 player",
        "About 5 min",
        "Ride the elevator to the lobby with 22 people. Shut the doors before something else gets in.",
        listOf(
            "Let people walk into the elevator.",
            "Shut the doors before a monster gets there. Most look like people until the last moment.",
            "One monster inside ends the ride. If only its arm is in the doors, press OK as fast as you can.",
            "Ride down five buildings, or take the ride that never ends.",
            "Some people help you once they're inside, and something big waits at the bottom.",
        ),
        false,
        listOf(Color(0xFF8A3B12), Color(0xFF0E0F0D)),
        kids = false,
    ),
    ;

    /** Card games where Glowfin plays the seats nobody took */
    val atTable: Boolean get() = seatsMax > 0

    /** A whole room plays these with one remote, and the screen says whose turn it is */
    val oneRemote: Boolean get() = this in oneRemoteGames

    val needsSetup: Boolean get() = this != SOLITAIRE && this != GOING_DOWN && !atTable

    companion object {
        fun of(name: String): TableGame? = entries.firstOrNull { it.name == name }

        /** The Table tab's rows */
        val cardGames: List<TableGame> get() = listOf(CRAZY_EIGHTS, GO_FISH, BLACKJACK, SOLITAIRE)
        val boardGames: List<TableGame> get() = listOf(CHECKERS, CHESS, FOUR_ROW, FIVE_DICE, ONE_MORE_ROLL)

        /** Party games that need no phones */
        val partyGames: List<TableGame> get() = listOf(GOING_DOWN, BEAR, BACK_TO_TV, ISLAND)
        private val oneRemoteGames: List<TableGame> get() = listOf(ONE_MORE_ROLL, BEAR, BACK_TO_TV, ISLAND)
    }
}

/** Who's playing: people at this screen and Glowfin's seats */
data class TableSeats(
    val people: Int = 1,
    /** 0 = no Glowfin; otherwise how many Glowfin players */
    val glowfin: Int = 0,
    /** 1 easy, 2 medium, 3 hard */
    val level: Int = 2,
    /** The people by name and picture, when the game asked for them */
    val names: List<TurnPlayer> = emptyList(),
)

@HiltViewModel
class TableViewModel
    @Inject
    constructor(
        val navigationManager: NavigationManager,
    ) : ViewModel() {
        fun leave() = navigationManager.goBack()
    }

/** Remote keys for a game board: arrows, OK and Play/Pause. Taps on phones are handled by the board itself. */
internal fun Modifier.tableKeys(
    focus: FocusRequester,
    onMove: (dx: Int, dy: Int) -> Unit,
    onOk: () -> Unit,
    onPlay: () -> Unit = onOk,
): Modifier =
    this
        .focusRequester(focus)
        .focusable()
        .onPreviewKeyEvent { e ->
            if (e.type != KeyEventType.KeyDown) return@onPreviewKeyEvent false
            when (e.key) {
                Key.DirectionLeft -> {
                    onMove(-1, 0)
                    true
                }

                Key.DirectionRight -> {
                    onMove(1, 0)
                    true
                }

                Key.DirectionUp -> {
                    onMove(0, -1)
                    true
                }

                Key.DirectionDown -> {
                    onMove(0, 1)
                    true
                }

                Key.DirectionCenter, Key.Enter, Key.NumPadEnter, Key.ButtonA -> {
                    onOk()
                    true
                }

                Key.MediaPlayPause, Key.MediaPlay, Key.Spacebar -> {
                    onPlay()
                    true
                }

                else -> {
                    false
                }
            }
        }

/** A tap (phones and tablets) that always runs the newest [action], so it never acts on an old board */
internal fun Modifier.onTap(action: () -> Unit): Modifier =
    composed {
        val latest by rememberUpdatedState(action)
        pointerInput(Unit) { detectTapGestures { latest() } }
    }

/** A menu button in the Table games' own style */
@Composable
internal fun TableButton(
    label: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    primary: Boolean = false,
    sub: String? = null,
    /** For a button that is wider than its words (a list of buttons under each other): keeps the words in the middle */
    wide: Boolean = false,
) {
    val dark = Color.White.copy(alpha = .1f)
    val rest = if (primary) mainAtRest(CircleShape, dark) else plainAtRest(dark, Color.White)
    Button(
        onClick = onClick,
        colors = rest.buttonColors(),
        border = rest.buttonBorder(CircleShape),
        modifier = modifier,
    ) {
        // Only a wide button fills: in a row it would take the whole row and push the others off the screen
        Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = if (wide) Modifier.fillMaxWidth() else Modifier) {
            Text(label, fontSize = BenflixType.lead, fontWeight = FontWeight.SemiBold, textAlign = TextAlign.Center)
            if (sub != null) Text(sub, fontSize = BenflixType.small, textAlign = TextAlign.Center)
        }
    }
}

/** Big words in a panel beside the board */
@Composable
internal fun TableTitle(
    text: String,
    color: Color = Color.White,
) {
    Text(text, fontFamily = BenflixFont, fontSize = BenflixType.pageTitle, fontWeight = FontWeight.Bold, color = color)
}

@Composable
internal fun TableLine(
    text: String,
    color: Color = BenflixColors.Soft,
    bold: Boolean = false,
) {
    Text(
        text,
        fontSize = BenflixType.body,
        lineHeight = BenflixType.body * 1.35f,
        fontWeight = if (bold) FontWeight.SemiBold else FontWeight.Normal,
        color = color,
    )
}

/** The menu Back opens in every Table game, and the end-of-game card */
@Composable
internal fun TableMenu(
    title: String,
    lines: List<String>,
    buttons: List<Pair<String, () -> Unit>>,
) {
    val first = remember { FocusRequester() }
    LaunchedEffect(Unit) { first.tryRequestFocus() }
    Box(
        Modifier
            .fillMaxSize()
            .background(Color.Black.copy(alpha = .72f)),
        contentAlignment = Alignment.Center,
    ) {
        Column(
            verticalArrangement = Arrangement.spacedBy(12.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            modifier =
                Modifier
                    .widthIn(max = 420.dp)
                    .background(BenflixColors.Panel, BenflixShapes.Panel)
                    .border(1.dp, BenflixColors.Line, BenflixShapes.Panel)
                    .padding(24.dp),
        ) {
            TableTitle(title)
            lines.forEach { TableLine(it) }
            buttons.forEachIndexed { i, (label, act) ->
                TableButton(
                    label,
                    act,
                    primary = i == 0,
                    modifier = Modifier.fillMaxWidth().then(if (i == 0) Modifier.focusRequester(first) else Modifier),
                    wide = true,
                )
            }
        }
    }
}

/**
 * One Table game's page: the "who's playing" step (when the game has one), then the game. Back opens the menu.
 */
@Composable
fun TablePlayPage(
    name: String,
    modifier: Modifier = Modifier,
    viewModel: TableViewModel =
        androidx.hilt.lifecycle.viewmodel.compose
            .hiltViewModel(),
) {
    val game = remember(name) { TableGame.of(name) } ?: return
    var seats by remember { mutableStateOf<TableSeats?>(if (game.needsSetup) null else TableSeats()) }
    // A new number starts a fresh game with the same players
    var round by remember { mutableIntStateOf(0) }
    val shelf = if (game.oneRemote) rememberOneRemoteShelf() else null
    Box(
        modifier
            .fillMaxSize()
            // DT15: the plain page like the rest of Games (charcoal on the calm look)
            .background(BenflixColors.PlainPage),
    ) {
        val s = seats
        if (s == null) {
            if (game == TableGame.FIVE_DICE) {
                FiveDiceSetup(onStart = { seats = it }, onLeave = viewModel::leave)
            } else if (game.oneRemote) {
                OneRemoteSetup(game, onStart = { seats = it }, onLeave = viewModel::leave)
            } else {
                BoardPlayers(game, onStart = { seats = it }, onLeave = viewModel::leave)
            }
        } else {
            val again: () -> Unit = { round += 1 }
            val leave = viewModel::leave
            val ways = GameWays(again, change = { seats = null }, leave = leave)
            androidx.compose.runtime.key(round) {
                when (game) {
                    TableGame.SOLITAIRE -> SolitaireGame(again, leave)
                    TableGame.CHECKERS -> CheckersGame(s, ways)
                    TableGame.CHESS -> ChessGame(s, ways)
                    TableGame.FOUR_ROW -> FourRowGame(s, ways)
                    TableGame.FIVE_DICE -> FiveDiceGame(s, ways)
                    TableGame.ONE_MORE_ROLL -> OneMoreRollGame(s, again, leave)
                    TableGame.BEAR -> DontWakeTheBearGame(s, again, leave)
                    TableGame.BACK_TO_TV -> shelf?.let { BackToTheTvGame(s, it.deck, again, leave) }
                    TableGame.ISLAND -> shelf?.let { TenDaysOnTheIslandGame(s, it.story, it.storiesSeen, again, leave) }
                    TableGame.GOING_DOWN -> GoingDownGame(leave)
                    else -> CardTablePage(game, leave)
                }
            }
        }
    }
}

/** Five Dice: who's playing, and how many players Glowfin adds */
@Composable
private fun FiveDiceSetup(
    onStart: (TableSeats) -> Unit,
    onLeave: () -> Unit,
) {
    var wanted by remember { mutableIntStateOf(1) }
    WhoIsPlaying(
        title = TableGame.FIVE_DICE.title,
        least = 1,
        most = FIVE_DICE_SEATS,
        onStart = { people ->
            onStart(TableSeats(people = people.size, glowfin = wanted.coerceAtMost(FIVE_DICE_SEATS - people.size), names = people))
        },
        onLeave = onLeave,
    ) { people ->
        val room = 0..(FIVE_DICE_SEATS - people)
        Stepper("Glowfin players", wanted.coerceIn(room), room) { wanted = it }
    }
}

private const val FIVE_DICE_SEATS = 6

@Composable
internal fun LevelRow(
    level: Int,
    onPick: (Int) -> Unit,
) {
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
        listOf("Easy", "Medium", "Hard").forEachIndexed { i, label ->
            val on = level == i + 1
            TableButton(
                (if (on) "● " else "") + label,
                { onPick(i + 1) },
                modifier = Modifier.weight(1f),
                wide = true,
            )
        }
    }
}

@Composable
internal fun Stepper(
    label: String,
    value: Int,
    range: IntRange,
    modifier: Modifier = Modifier,
    onChange: (Int) -> Unit,
) {
    Row(
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier.fillMaxWidth(),
    ) {
        Text(label, fontSize = BenflixType.lead, color = Color.White, modifier = Modifier.weight(1f))
        TableButton("−", { if (value > range.first) onChange(value - 1) }, modifier = modifier.widthIn(min = 56.dp))
        Text(
            "$value",
            fontSize = BenflixType.rowName,
            fontWeight = FontWeight.Bold,
            color = Color.White,
            textAlign = TextAlign.Center,
            modifier = Modifier.widthIn(min = 36.dp),
        )
        TableButton("+", { if (value < range.last) onChange(value + 1) }, modifier = Modifier.widthIn(min = 56.dp))
    }
}
