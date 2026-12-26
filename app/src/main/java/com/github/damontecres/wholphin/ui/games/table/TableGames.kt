package com.github.damontecres.wholphin.ui.games.table

import androidx.activity.compose.BackHandler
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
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
import androidx.tv.material3.ButtonDefaults
import androidx.tv.material3.Text
import com.github.damontecres.wholphin.data.ServerRepository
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
import com.github.damontecres.wholphin.ui.touch.rememberIsTv
import com.github.damontecres.wholphin.ui.tryRequestFocus
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject

/**
 * The Table tab's games (Ben 2026-11-27: "focus on tabletop and card games"). Classic games anyone may make, played
 * on the TV with the remote (pass it around) or against Glowfin. The card games with phones come in the next update.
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
    /** Card games played with phones: how many seats the table can have */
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
        "2 players",
        "About 15 min",
        "Jump your way across the board. Pass the remote, or play Glowfin.",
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
        "2 players",
        "About 30 min",
        "The full game, with every rule. Pass the remote, or play Glowfin at three levels.",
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
        "2 players",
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
    HEARTS(
        "Hearts",
        "Card game",
        "4 players",
        "About 20 min",
        "Dodge the hearts and the queen of spades. Lowest score wins. Phones hold your cards; Glowfin fills empty seats.",
        listOf(
            "Pass 3 cards, then follow the suit that was led if you can.",
            "Each heart is 1 point and the queen of spades is 13.",
            "Take every one of them and everyone else gets 26. First to 50 ends it.",
        ),
        true,
        listOf(Color(0xFFE11D48), Color(0xFF4C0519)),
        seatsMin = 4,
        seatsMax = 4,
    ),
    SPADES(
        "Spades",
        "Card game",
        "4 players in teams",
        "About 30 min",
        "Two teams of two. Say how many tricks you'll win, then try to hit it. Spades beat every other suit.",
        listOf(
            "Partners sit across from each other.",
            "Bid your tricks, or Nil for none at all.",
            "Make your team's bid for points. First team to 300 wins.",
        ),
        true,
        listOf(Color(0xFF334155), Color(0xFF0F172A)),
        seatsMin = 4,
        seatsMax = 4,
    ),
    CRAZY_EIGHTS(
        "Crazy Eights",
        "Card game",
        "2 to 6 players",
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
    RUMMY(
        "Rummy",
        "Card game",
        "2 to 4 players",
        "About 15 min",
        "Collect sets and runs, lay them down, and be first to empty your hand.",
        listOf(
            "Take a card from the deck or the discard pile.",
            "Lay down 3 or 4 of a number, or 3 in a row in one suit.",
            "Discard one. First with no cards wins the points left in other hands.",
        ),
        true,
        listOf(Color(0xFF0891B2), Color(0xFF083344)),
        seatsMin = 2,
        seatsMax = 4,
        seatsStart = 3,
    ),
    GO_FISH(
        "Go Fish",
        "Card game",
        "2 to 5 players",
        "About 10 min",
        "Ask for the cards you need. An easy one for little ones.",
        listOf(
            "Pick a card you hold, then who to ask for that number.",
            "They hand them over, or say Go fish and you draw one.",
            "Four of a number is a book. Most books wins.",
        ),
        true,
        listOf(Color(0xFF2563EB), Color(0xFF172554)),
        seatsMin = 2,
        seatsMax = 5,
        seatsStart = 4,
    ),
    HOLDEM(
        "Hold'em night",
        "Card game",
        "2 to 8 players",
        "About 30 min",
        "Texas Hold'em with pretend chips only. No money anywhere.",
        listOf(
            "Everyone starts with 1,000 pretend chips.",
            "Two cards each, then five shared cards come out with betting in between.",
            "Best five-card hand wins the pot. Last player with chips wins the night.",
        ),
        true,
        listOf(Color(0xFF15803D), Color(0xFF14532D)),
        seatsMin = 2,
        seatsMax = 8,
        seatsStart = 6,
        kids = false,
    ),
    BLACKJACK(
        "Blackjack",
        "Card game",
        "1 to 6 players",
        "About 20 min",
        "Get closer to 21 than the dealer without going over. Pretend chips only. No money anywhere.",
        listOf(
            "Everyone starts with 1,000 pretend chips and bets each hand. Glowfin deals.",
            "Hit takes a card, Stand stops. Double or Split on your first two cards.",
            "Blackjack pays 3 to 2. After 15 hands, most chips wins.",
        ),
        true,
        listOf(Color(0xFFB45309), Color(0xFF451A03)),
        seatsMin = 1,
        seatsMax = 6,
        seatsStart = 4,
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
        "About 3 min",
        "Ride the elevator to the lobby with 15 people. Shut the doors before something else gets in.",
        listOf(
            "Let people walk into the elevator.",
            "Shut the doors before a monster gets there. Some look like people at first.",
            "One monster inside ends the ride.",
        ),
        false,
        listOf(Color(0xFF8A3B12), Color(0xFF0E0F0D)),
        kids = false,
    ),
    ;

    /** Card games where phones hold the hands (they have their own lobby with seats) */
    val atTable: Boolean get() = seatsMax > 0

    /** A whole room plays these with one remote, and the screen says whose turn it is */
    val oneRemote: Boolean get() = this in oneRemoteGames

    val needsSetup: Boolean get() = this != SOLITAIRE && this != GOING_DOWN && !atTable

    companion object {
        fun of(name: String): TableGame? = entries.firstOrNull { it.name == name }

        /** The Table tab's rows */
        val cardGames: List<TableGame> get() = listOf(HEARTS, SPADES, CRAZY_EIGHTS, RUMMY, GO_FISH, HOLDEM, BLACKJACK, SOLITAIRE)
        val boardGames: List<TableGame> get() = listOf(CHECKERS, CHESS, FOUR_ROW, FIVE_DICE, ONE_MORE_ROLL)

        /** Party games that need no phones */
        val partyGames: List<TableGame> get() = listOf(GOING_DOWN, BEAR, BACK_TO_TV, ISLAND)
        private val oneRemoteGames: List<TableGame> get() = listOf(ONE_MORE_ROLL, BEAR, BACK_TO_TV, ISLAND)
    }
}

/** Who's playing: people passing the remote and Glowfin seats */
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
        private val serverRepository: ServerRepository,
        val navigationManager: NavigationManager,
    ) : ViewModel() {
        /** The signed-in person's first name, for "Ben's move" */
        val me: String
            get() =
                serverRepository.currentUser
                    ?.name
                    ?.trim()
                    ?.substringBefore(' ')
                    ?.takeIf { it.isNotBlank() } ?: "Player 1"

        fun leave() = navigationManager.goBack()
    }

/** The colours the Table games share */
internal object TableColors {
    // Calm W6 (Ben 2026-12-02): a very dark green table instead of bright felt, so the white cards stand out
    val Felt: Color get() = if (com.github.damontecres.wholphin.ui.theme.GlowfinTheme.calm) Color(0xFF0D2A1F) else Color(0xFF0F4A56)
    val FeltEdge: Color get() = if (com.github.damontecres.wholphin.ui.theme.GlowfinTheme.calm) Color(0xFF0A1F17) else Color(0xFF0B3640)
    val P1 = Color(0xFF3FE0E8)
    val P2 = Color(0xFFE2607A)
    val Gold = Color(0xFFFFC94D)
    val Light = Color(0xFFC9D3EC)
    val Dark = Color(0xFF3B5A8C)
    val Ink = Color(0xFF14172B)
    val Hint = Color(0xFFFFFFFF)
    val Pick = Color(0xFFFFD84A)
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
    Button(
        onClick = onClick,
        colors =
            if (primary) {
                ButtonDefaults.colors(
                    containerColor = Color.White,
                    contentColor = Color.Black,
                    focusedContainerColor = Color.White,
                    focusedContentColor = Color.Black,
                )
            } else {
                ButtonDefaults.colors(
                    containerColor = Color.White.copy(alpha = .1f),
                    contentColor = Color.White,
                    focusedContainerColor = Color.White,
                    focusedContentColor = Color.Black,
                )
            },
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
                TableSetup(game, viewModel.me, onStart = { seats = it }, onLeave = viewModel::leave)
            }
        } else {
            val again: () -> Unit = { round += 1 }
            val leave = viewModel::leave
            androidx.compose.runtime.key(round) {
                when (game) {
                    TableGame.SOLITAIRE -> SolitaireGame(again, leave)
                    TableGame.CHECKERS -> CheckersGame(s, viewModel.me, again, leave)
                    TableGame.CHESS -> ChessGame(s, viewModel.me, again, leave)
                    TableGame.FOUR_ROW -> FourRowGame(s, viewModel.me, again, leave)
                    TableGame.FIVE_DICE -> FiveDiceGame(s, again, leave)
                    TableGame.ONE_MORE_ROLL -> OneMoreRollGame(s, again, leave)
                    TableGame.BEAR -> DontWakeTheBearGame(s, again, leave)
                    TableGame.BACK_TO_TV -> shelf?.let { BackToTheTvGame(s, it.deck, again, leave) }
                    TableGame.ISLAND -> shelf?.let { TenDaysOnTheIslandGame(s, it.story, it.storiesSeen, again, leave) }
                    TableGame.GOING_DOWN -> GoingDownGame(again, leave)
                    else -> CardTablePage(game, viewModel.me, leave)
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

/** Glowfin or a friend, before a game for two starts */
@Composable
private fun TableSetup(
    game: TableGame,
    me: String,
    onStart: (TableSeats) -> Unit,
    onLeave: () -> Unit,
) {
    BackHandler { onLeave() }
    val first = remember { FocusRequester() }
    LaunchedEffect(Unit) { first.tryRequestFocus() }
    val isTv = rememberIsTv()
    var level by remember { mutableIntStateOf(2) }
    Column(
        verticalArrangement = Arrangement.spacedBy(14.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier =
            Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 24.dp, vertical = 36.dp),
    ) {
        Text(
            game.kind.uppercase(),
            fontSize = BenflixType.tag,
            fontWeight = FontWeight.Bold,
            color = BenflixColors.Games,
        )
        TableTitle(game.title)
        TableLine("Who's playing?")
        Column(
            verticalArrangement = Arrangement.spacedBy(10.dp),
            modifier = Modifier.widthIn(max = 440.dp).fillMaxWidth(),
        ) {
            TableButton(
                "Play Glowfin",
                { onStart(TableSeats(people = 1, glowfin = 1, level = level)) },
                primary = true,
                sub = "$me against Glowfin",
                modifier = Modifier.fillMaxWidth().focusRequester(first),
                wide = true,
            )
            LevelRow(level) { level = it }
            TableButton(
                "Two people",
                { onStart(TableSeats(people = 2, glowfin = 0)) },
                sub = if (isTv) "Pass the remote after each move" else "Take turns on this screen",
                modifier = Modifier.fillMaxWidth(),
                wide = true,
            )
            TableButton("Back", onLeave, modifier = Modifier.fillMaxWidth(), wide = true)
        }
    }
}

@Composable
private fun LevelRow(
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
private fun Stepper(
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
