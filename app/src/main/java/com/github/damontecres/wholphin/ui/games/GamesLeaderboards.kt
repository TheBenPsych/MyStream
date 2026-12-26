package com.github.damontecres.wholphin.ui.games

import android.os.StatFs
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.key.key
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.tv.material3.Border
import androidx.tv.material3.ClickableSurfaceDefaults
import androidx.tv.material3.Text
import coil3.compose.AsyncImage
import com.github.damontecres.wholphin.games.DevicePower
import com.github.damontecres.wholphin.games.DownloadedGame
import com.github.damontecres.wholphin.games.GameRef
import com.github.damontecres.wholphin.games.LocalConsole
import com.github.damontecres.wholphin.games.LocalGames
import com.github.damontecres.wholphin.services.GameConsole
import com.github.damontecres.wholphin.services.HighScore
import com.github.damontecres.wholphin.services.KidsMode
import com.github.damontecres.wholphin.services.ServerGame
import com.github.damontecres.wholphin.ui.theme.BenflixColors
import com.github.damontecres.wholphin.ui.theme.BenflixShapes
import com.github.damontecres.wholphin.ui.theme.BenflixType
import com.github.damontecres.wholphin.ui.theme.Glowfin
import com.github.damontecres.wholphin.ui.theme.GlowfinTheme
import com.github.damontecres.wholphin.ui.tryRequestFocus
import com.github.damontecres.wholphin.ui.util.Surface

/**
 * Leaderboards at the top of Games: "Your high scores" on one half and everyone's top scores on the other
 * (one under the other on phones). Both halves can take focus, so the TV remote can reach them.
 */
@Composable
internal fun Leaderboards(
    viewModel: GamesViewModel,
    board: Map<String, List<HighScore>>?,
    isTv: Boolean,
    firstFocus: FocusRequester,
) {
    val games =
        if (KidsMode.isActive) emptyList() else GamesViewModel.BOARD_EXTRA_GAMES.entries.map { it.key to it.value }
    val mine =
        remember(board) {
            GamesViewModel.BOARD_EXTRA_GAMES.keys.associateWith { viewModel.bestExtra(it) }
        }
    val yours: @Composable (Modifier) -> Unit = { mod ->
        BoardPanel(
            title = "Your high scores",
            subtitle = "Your best in every game",
            colour = Color(0xFF7C3AED),
            modifier = mod.focusRequester(firstFocus),
        ) {
            games.forEach { (id, title) ->
                val best = mine[id] ?: 0
                BoardLine(
                    game = title,
                    ranked = GamesViewModel.BOARD_RANKED[id],
                    right = listOf(if (best > 0) "%,d".format(best) else "—"),
                    highlight = best > 0,
                )
            }
        }
    }
    val everyone: @Composable (Modifier) -> Unit = { mod ->
        BoardPanel(
            title = "🏆 Leaderboard",
            subtitle = if (board == null) "Loading everyone's scores…" else "Top players on this server",
            colour = Color(0xFFCA8A04),
            modifier = mod,
        ) {
            games.forEach { (id, title) ->
                val top = board?.get(id).orEmpty().take(3)
                BoardLine(
                    game = title,
                    ranked = GamesViewModel.BOARD_RANKED[id],
                    right =
                        if (top.isEmpty()) {
                            listOf("No scores yet")
                        } else {
                            // Calm W7 (Ben 2026-12-02): no medals, plain numbers
                            top.mapIndexed { i, e ->
                                val mark = if (GlowfinTheme.calm) "${i + 1}." else listOf("🥇", "🥈", "🥉")[i]
                                "$mark ${e.name} ${shortScore(e.score)}"
                            }
                        },
                    highlight = top.isNotEmpty(),
                )
            }
        }
    }
    if (isTv) {
        Row(horizontalArrangement = Arrangement.spacedBy(16.dp), modifier = Modifier.height(IntrinsicSize.Min)) {
            yours(Modifier.weight(1f).fillMaxHeight())
            everyone(Modifier.weight(1f).fillMaxHeight())
        }
    } else {
        yours(Modifier.fillMaxWidth())
        everyone(Modifier.fillMaxWidth())
    }
}

@Composable
internal fun BoardPanel(
    title: String,
    subtitle: String,
    colour: Color,
    modifier: Modifier,
    content: @Composable () -> Unit,
) {
    val shape = BenflixShapes.Panel
    // Calm W7 (Ben 2026-12-02): two plain lists, no coloured boxes or glow; the remote's half gets the raised grey
    val calm = GlowfinTheme.calm
    Surface(
        onClick = {},
        shape = ClickableSurfaceDefaults.shape(shape),
        scale = ClickableSurfaceDefaults.scale(focusedScale = 1f),
        border =
            if (calm) {
                ClickableSurfaceDefaults.border()
            } else {
                ClickableSurfaceDefaults.border(focusedBorder = Border(BorderStroke(3.dp, BenflixColors.Focus), shape = shape))
            },
        colors =
            if (calm) {
                ClickableSurfaceDefaults.colors(containerColor = Color.Transparent, focusedContainerColor = Glowfin.Raise)
            } else {
                ClickableSurfaceDefaults.colors(containerColor = Color(0xFF16161A), focusedContainerColor = Color(0xFF1C1C22))
            },
        modifier = modifier,
    ) {
        Column(
            Modifier
                .fillMaxSize()
                .then(
                    if (calm) {
                        Modifier
                    } else {
                        Modifier.background(Brush.verticalGradient(listOf(colour.copy(alpha = .55f), Color(0xFF16161A), Color(0xFF16161A))))
                    },
                ).padding(horizontal = 16.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(5.dp),
        ) {
            Text(
                if (calm) title.replace(Regex("^[^A-Za-z]+"), "") else title,
                fontSize = BenflixType.rowName,
                fontWeight = if (calm) FontWeight.Medium else FontWeight.Black,
                color = Color.White,
            )
            Text(subtitle, fontSize = BenflixType.tag, color = BenflixColors.Soft, modifier = Modifier.padding(bottom = 4.dp))
            content()
        }
    }
}

/** 950, 12.3k, 1.2M: short enough that three scores fit on one line */
internal fun shortScore(score: Int): String =
    when {
        score >= 1_000_000 -> "%.1fM".format(score / 1_000_000f)
        score >= 10_000 -> "${score / 1000}k"
        score >= 1_000 -> "%.1fk".format(score / 1000f)
        else -> score.toString()
    }

/** One game on a leaderboard: name on the left (with what it ranks), scores on the right (they wrap, never cut off) */
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun BoardLine(
    game: String,
    ranked: String?,
    right: List<String>,
    highlight: Boolean,
) {
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        Column(Modifier.weight(0.42f)) {
            Text(
                game,
                fontSize = BenflixType.small,
                fontWeight = FontWeight.Medium,
                color = Color.White,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            if (ranked != null) {
                Text(ranked, fontSize = BenflixType.tag, color = BenflixColors.Muted, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
        }
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(12.dp, Alignment.End),
            modifier = Modifier.weight(0.58f),
        ) {
            right.forEachIndexed { i, text ->
                Text(
                    text,
                    fontSize = BenflixType.small,
                    fontWeight = if (GlowfinTheme.calm) FontWeight.Normal else FontWeight.Bold,
                    color =
                        when {
                            !highlight -> Color.White.copy(alpha = .5f)
                            i == 0 && GlowfinTheme.calm -> Color.White
                            i == 0 -> Color(0xFFFFD54F)
                            else -> Color.White.copy(alpha = .9f)
                        },
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }
}

/** What the Play / Resume choices for one game show */
data class GameChoice(
    val ref: GameRef,
    val resume: Boolean,
    val downloaded: Boolean,
    val pinned: Boolean,
)

/**
 * "This TV: MediaTek MT8696 · 4 cores…" and which consoles play well here. It can take focus, so the
 * remote can move onto it and the page scrolls to show it.
 */
@Composable
internal fun DeviceCard(
    power: DevicePower,
    isTv: Boolean,
) {
    // Easier to use 14 (Ben 2026-12-26): what plays well here comes first, in plain words; the part names go last and
    // small. OK (or a tap) shows every console's name.
    val good = remember(power) { knownFirst(LocalConsole.ALL.filter { power.fit(it.power) == DevicePower.Fit.GOOD }.map { it.title }) }
    var all by remember { mutableStateOf(false) }
    val device = if (isTv) "TV" else "phone"
    val slow = LocalConsole.ALL.filter { power.fit(it.power) == DevicePower.Fit.MAY_BE_SLOW }.map { it.title }
    val shape = BenflixShapes.Card
    Surface(
        onClick = { all = !all },
        shape = ClickableSurfaceDefaults.shape(shape),
        scale = ClickableSurfaceDefaults.scale(focusedScale = 1f),
        border = ClickableSurfaceDefaults.border(focusedBorder = Border(BorderStroke(3.dp, BenflixColors.Focus), shape = shape)),
        colors = ClickableSurfaceDefaults.colors(containerColor = BenflixColors.Raised, focusedContainerColor = BenflixColors.Raised),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(
            verticalArrangement = Arrangement.spacedBy(4.dp),
            modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp),
        ) {
            Text(
                text = playsWellWords(good.size, device),
                fontSize = BenflixType.body,
                fontWeight = FontWeight.Medium,
                color = BenflixColors.Text,
            )
            if (good.isNotEmpty()) {
                Text(
                    text = if (all) good.joinToString(", ") else shortList(good),
                    fontSize = BenflixType.small,
                    color = BenflixColors.Soft,
                )
            }
            if (slow.isNotEmpty()) Text("May be slow: ${slow.joinToString(", ")}", fontSize = BenflixType.small, color = BenflixColors.Soft)
            Text(power.summary, fontSize = BenflixType.tag, color = BenflixColors.Muted)
        }
    }
}

/** "14 consoles play well on this TV" */
internal fun playsWellWords(
    count: Int,
    device: String,
): String =
    when (count) {
        0 -> "Consoles may be slow on this $device"
        1 -> "1 console plays well on this $device"
        else -> "$count consoles play well on this $device"
    }

/** The consoles people know come first, the rest keep their order */
internal fun knownFirst(titles: List<String>): List<String> =
    KNOWN_CONSOLES.filter { it in titles } + titles.filter { it !in KNOWN_CONSOLES }

/** "NES, SNES, Game Boy and 7 more"; a list one longer than it would show is written out in full */
internal fun shortList(
    names: List<String>,
    most: Int = 7,
): String = if (names.size <= most + 1) names.joinToString(", ") else "${names.take(most).joinToString(", ")} and ${names.size - most} more"

private val KNOWN_CONSOLES =
    listOf("NES", "SNES", "Nintendo 64", "PlayStation", "Sega Genesis", "Game Boy", "Game Boy Advance", "Atari 2600", "Arcade")

/** How the games inside a console are grouped after the top rows */
enum class GameSort(
    val label: String,
) {
    AZ("A to Z"),
    RECENT("Recently played"),
    MOST("Most played"),
    GENRE("Genre"),
    YEAR("Year"),
    BEST("Best score"),
}

/** Short rows above one console's grid: what's saved on this device, and your favourites */
internal fun consoleRows(
    console: GameConsole,
    downloadedIds: List<Int>,
    favouriteIds: Set<Int>,
): List<Pair<String, List<ServerGame>>> {
    val byId = console.games.associateBy { it.id }
    val rows = mutableListOf<Pair<String, List<ServerGame>>>()
    bestOn(console).takeIf { it.isNotEmpty() }?.let { rows += "Best on ${console.name}" to it }
    downloadedIds.mapNotNull { byId[it] }.takeIf { it.isNotEmpty() }?.let { rows += "On this device" to it }
    console.games
        .filter { it.id in favouriteIds }
        .sortedBy { it.name.lowercase() }
        .takeIf { it.isNotEmpty() }
        ?.let { rows += "Favourites" to it }
    return rows
}

/**
 * Approved "Best on <console>" row: the 10 best-loved games on a console, from RomM's IGDB ratings, so
 * nobody has to scroll 800 SNES games. Left out when RomM has too few ratings for that console.
 */
internal fun bestOn(console: GameConsole): List<ServerGame> {
    val rated = console.games.filter { it.rating > 0.0 }
    if (rated.size < BEST_MIN_RATED) return emptyList()
    return rated.sortedWith(compareByDescending<ServerGame> { it.rating }.thenBy { it.name.lowercase() }).take(BEST_ROW_SIZE)
}

private const val BEST_MIN_RATED = 5
private const val BEST_ROW_SIZE = 10

/** Public domain console photos (by Evan Amos, Wikimedia Commons), by RomM console name */
internal fun consolePhoto(slug: String): String? =
    CONSOLE_PHOTOS[slug]?.let { "https://commons.wikimedia.org/wiki/Special:FilePath/$it?width=480" }

internal val CONSOLE_PHOTOS =
    mapOf(
        "nes" to "NES-Console-Set.jpg",
        "famicom" to "NES-Console-Set.jpg",
        "snes" to "SNES-Mod1-Console-Set.jpg",
        "sfam" to "SNES-Mod1-Console-Set.jpg",
        "genesis" to "Sega-Genesis-Mk2-6button.jpg",
        "genesis-slash-megadrive" to "Sega-Genesis-Mk2-6button.jpg",
        "megadrive" to "Sega-Genesis-Mk2-6button.jpg",
        "sms" to "Sega-Master-System-Set.jpg",
        "gamegear" to "Game-Gear-Handheld.jpg",
        "gb" to "Game-Boy-FL.jpg",
        "gbc" to "Nintendo-Game-Boy-Color-FL.jpg",
        "gba" to "Nintendo-Game-Boy-Advance-Purple-FL.jpg",
        "psx" to "PSX-Console-wController.jpg",
        "atari2600" to "Atari-2600-Wood-4Sw-Set.jpg",
        "atari7800" to "Atari-7800-Console-Set.jpg",
        "lynx" to "Atari-Lynx-II-Handheld-Angled.jpg",
        "tg16" to "TurboGrafx16-Console-Set.jpg",
        "turbografx16--1" to "TurboGrafx16-Console-Set.jpg",
        "ngpc" to "Neo-Geo-Pocket-Color-Blue-Left.jpg",
        "neo-geo-pocket-color" to "Neo-Geo-Pocket-Color-Blue-Left.jpg",
        "wonderswan-color" to "WonderSwan-Color-Blue-Left.jpg",
        "virtualboy" to "Virtual-Boy-Set.jpg",
        "colecovision" to "ColecoVision-wController-L.jpg",
        "n64" to "Nintendo-64-wController-L.jpg",
    )

@Composable
internal fun SortChip(
    text: String,
    selected: Boolean,
    onClick: () -> Unit,
) {
    if (com.github.damontecres.wholphin.ui.theme.GlowfinTheme.calm) {
        // Calm W2 (Ben 2026-12-02): the same quiet tool line as the Movies grid: plain words, the one picked white,
        // the remote's spot a white pill
        com.github.damontecres.wholphin.ui.door.DoorChip(
            label = text,
            door = com.github.damontecres.wholphin.ui.theme.BenflixDoor.GAMES,
            selected = selected,
            onClick = onClick,
        )
        return
    }
    val shape = BenflixShapes.Panel
    Surface(
        onClick = onClick,
        shape = ClickableSurfaceDefaults.shape(shape),
        scale = ClickableSurfaceDefaults.scale(focusedScale = 1f),
        border =
            ClickableSurfaceDefaults.border(
                border = Border(BorderStroke(1.dp, if (selected) Color.White else Color.Transparent), shape = shape),
                focusedBorder = Border(BorderStroke(3.dp, BenflixColors.Focus), shape = shape),
            ),
        colors =
            ClickableSurfaceDefaults.colors(
                containerColor = if (selected) Color.White.copy(alpha = .2f) else Color(0xFF242424),
                contentColor = Color.White,
                focusedContainerColor = com.github.damontecres.wholphin.ui.theme.BenflixColors.FocusFill,
                focusedContentColor = com.github.damontecres.wholphin.ui.theme.BenflixColors.OnFocusFill,
            ),
    ) {
        Text(
            text,
            fontSize = BenflixType.small,
            fontWeight = FontWeight.Medium,
            modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
        )
    }
}

/**
 * The Consoles row (approved redesign): dark tiles with a short colour line, the name and how many games.
 * The console's picture, count and last game show in the top area when a tile is focused.
 */
@Composable
internal fun ConsoleGrid(
    playable: List<Triple<GameConsole, LocalConsole, DevicePower.Fit>>,
    isTv: Boolean,
    onOpen: (String) -> Unit,
    lastPlayed: (GameConsole) -> String? = { null },
    onFocus: (GamePreview) -> Unit = {},
) {
    val tileWidth = if (isTv) 168.dp else 140.dp
    androidx.compose.foundation.lazy.LazyRow(
        horizontalArrangement = Arrangement.spacedBy(if (isTv) 16.dp else 12.dp),
        contentPadding = PaddingValues(horizontal = 4.dp, vertical = 8.dp),
    ) {
        items(playable.size, key = { "console-${playable[it].first.slug}" }) { i ->
            val (console, local, fit) = playable[i]
            val shape = BenflixShapes.Card
            val count = "${console.games.size} ${if (console.games.size == 1) "game" else "games"}"
            Surface(
                onClick = { onOpen(console.slug) },
                shape = ClickableSurfaceDefaults.shape(shape),
                scale = ClickableSurfaceDefaults.scale(focusedScale = 1f),
                border = ClickableSurfaceDefaults.border(focusedBorder = Border(BorderStroke(3.dp, BenflixColors.Focus), shape = shape)),
                colors =
                    ClickableSurfaceDefaults.colors(
                        containerColor = com.github.damontecres.wholphin.ui.theme.BenflixColors.Raised,
                        focusedContainerColor = com.github.damontecres.wholphin.ui.theme.BenflixColors.Raised,
                    ),
                modifier =
                    Modifier
                        .width(tileWidth)
                        // Room for a two-line console name, so long names aren't cut off
                        .height(
                            maxOf(
                                if (isTv) 116.dp else 104.dp,
                                gameTileHeight(isTv, padding = 12.dp, top = 4.dp) +
                                    with(LocalDensity.current) { (if (isTv) BenflixType.lead else BenflixType.body).toDp() * 1.4f },
                            ),
                        ).onFocusChanged {
                            if (it.isFocused) {
                                val last = lastPlayed(console)
                                onFocus(
                                    GamePreview(
                                        key = "console-${console.slug}",
                                        kicker = "Console",
                                        title = console.name,
                                        line =
                                            listOfNotNull(
                                                count,
                                                last?.let { "Last played: $it" },
                                                if (fit == DevicePower.Fit.MAY_BE_SLOW) "may be slow here" else null,
                                            ).joinToString(" · "),
                                        picture = consolePhoto(console.slug),
                                        fitPicture = true,
                                        colors = listOf(consoleColour(console.slug), Color.Black),
                                        playWith =
                                            listOfNotNull(
                                                if (local.remoteFriendly) PlayWith.REMOTE else null,
                                                PlayWith.CONTROLLER,
                                                PlayWith.PHONE,
                                            ),
                                    ),
                                )
                            }
                        },
            ) {
                Column(
                    verticalArrangement = Arrangement.spacedBy(2.dp),
                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
                ) {
                    Box(
                        Modifier
                            .size(width = 28.dp, height = 4.dp)
                            .background(consoleColour(console.slug), BenflixShapes.Small),
                    )
                    Box(Modifier.weight(1f))
                    Text(
                        console.name,
                        fontSize = if (isTv) BenflixType.lead else BenflixType.body,
                        fontWeight = FontWeight.Medium,
                        color = Color.White,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Text(count, fontSize = BenflixType.tag, color = BenflixColors.Muted, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
            }
        }
    }
}

/** How full this device is, with a bar, and a place to delete downloaded games (saves are kept) */
@Composable
internal fun StorageCard(
    games: List<DownloadedGame>,
    isTv: Boolean,
    /** Null when games can't be deleted here (Kids) */
    onRemove: ((DownloadedGame) -> Unit)?,
    onRemoveAll: () -> Unit = {},
    /** "Tidy up by itself": games not played for 60 days go when space runs low */
    tidyUp: Boolean = true,
    onTidyUp: (Boolean) -> Unit = {},
) {
    val context = LocalContext.current
    var tidy by remember { mutableStateOf(tidyUp) }
    val stats =
        remember(games) {
            try {
                val fs = StatFs(context.filesDir.path)
                fs.totalBytes to fs.availableBytes
            } catch (_: Exception) {
                0L to 0L
            }
        }
    val (total, free) = stats
    if (total <= 0) return
    val used = (total - free).toFloat() / total
    val gamesBytes = games.sumOf { it.bytes }
    val barColor =
        when {
            used > 0.9f -> BenflixColors.Problem
            used > 0.75f -> BenflixColors.Check
            else -> Color(0xFF46A758)
        }
    var managing by remember { mutableStateOf(false) }
    val shape = BenflixShapes.Card
    Surface(
        onClick = { if (games.isNotEmpty() && onRemove != null) managing = true },
        shape = ClickableSurfaceDefaults.shape(shape),
        scale = ClickableSurfaceDefaults.scale(focusedScale = 1f),
        border = ClickableSurfaceDefaults.border(focusedBorder = Border(BorderStroke(3.dp, BenflixColors.Focus), shape = shape)),
        colors = ClickableSurfaceDefaults.colors(containerColor = Color(0xFF1C1C1C), focusedContainerColor = Color(0xFF262626)),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(
            verticalArrangement = Arrangement.spacedBy(6.dp),
            modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp),
        ) {
            Text(
                text = (if (isTv) "TV storage: " else "Phone storage: ") + "${LocalGames.mb(free)} free of ${LocalGames.mb(total)}",
                fontSize = BenflixType.body,
                fontWeight = FontWeight.Medium,
                color = Color.White,
            )
            Box(
                Modifier
                    .fillMaxWidth()
                    .height(8.dp)
                    .background(Color.White.copy(alpha = .15f), BenflixShapes.Small),
            ) {
                Box(
                    Modifier
                        .fillMaxWidth(used.coerceIn(0.02f, 1f))
                        .height(8.dp)
                        .background(barColor, BenflixShapes.Small),
                )
            }
            Text(
                text =
                    if (games.isEmpty()) {
                        "No games downloaded on this device yet"
                    } else {
                        "Downloaded games: ${games.size}, ${LocalGames.mb(gamesBytes)}. " +
                            (if (used > 0.9f) "Getting full! " else "") +
                            if (onRemove != null) "Select to remove some." else ""
                    },
                fontSize = BenflixType.small,
                color = BenflixColors.Soft,
            )
        }
    }
    if (managing && onRemove != null) {
        val focus = remember { FocusRequester() }
        var sureAll by remember { mutableStateOf(false) }
        com.github.damontecres.wholphin.ui.touch.Dialog(onDismissRequest = { managing = false }) {
            LaunchedEffect(Unit) { focus.tryRequestFocus() }
            Column(
                verticalArrangement = Arrangement.spacedBy(10.dp),
                modifier =
                    Modifier
                        .widthIn(max = 460.dp)
                        .heightIn(max = 560.dp)
                        .background(Color(0xFF1C1C1C), BenflixShapes.Panel)
                        .verticalScroll(rememberScrollState())
                        .padding(24.dp),
            ) {
                Text("Downloaded games", fontSize = BenflixType.rowName, fontWeight = FontWeight.SemiBold, color = Color.White)
                Text(
                    "Removing a download only frees up space. Your saves are kept, and the game " +
                        "downloads again next time you play it. Download at home, play anywhere.",
                    fontSize = BenflixType.small,
                    color = BenflixColors.Soft,
                )
                ChoiceButton("Done", "Close this list", Modifier.focusRequester(focus)) { managing = false }
                games.forEach { g ->
                    ChoiceButton(
                        "Remove ${g.ref.name}",
                        listOfNotNull(
                            g.ref.consoleName,
                            LocalGames.mb(g.bytes),
                            g.lastPlayed.takeIf { it > 0 }?.let { "played ${playedAgo(it)}" },
                            if (g.pinned) "kept for trips" else null,
                        ).joinToString(" · "),
                    ) {
                        onRemove(g)
                        if (games.size <= 1) managing = false
                    }
                }
                ChoiceButton(
                    "Tidy up by itself: " + if (tidy) "On" else "Off",
                    "When space runs low, games not played for 60 days are removed. Their saves are kept.",
                ) {
                    tidy = !tidy
                    onTidyUp(tidy)
                }
                if (games.size > 1) {
                    // Asks once more: it sits right under the tidy-up button, and a big library takes long to get back
                    ChoiceButton(
                        if (sureAll) "Yes, remove all ${games.size} games" else "Remove all",
                        (if (sureAll) "Press again to remove them." else "Every downloaded game on this device.") + " Saves are kept.",
                    ) {
                        if (sureAll) {
                            onRemoveAll()
                            managing = false
                        } else {
                            sureAll = true
                        }
                    }
                }
            }
        }
    }
}

@Composable
internal fun ChoiceButton(
    title: String,
    subtitle: String,
    modifier: Modifier = Modifier,
    onClick: () -> Unit,
) {
    val shape = BenflixShapes.Card
    Surface(
        onClick = onClick,
        shape = ClickableSurfaceDefaults.shape(shape),
        scale = ClickableSurfaceDefaults.scale(focusedScale = 1f),
        border = ClickableSurfaceDefaults.border(focusedBorder = Border(BorderStroke(3.dp, BenflixColors.Focus), shape = shape)),
        colors = ClickableSurfaceDefaults.colors(containerColor = Color(0xFF2A2A2A), focusedContainerColor = Color(0xFF3A3A3A)),
        modifier = modifier.fillMaxWidth(),
    ) {
        Column(Modifier.padding(horizontal = 16.dp, vertical = 10.dp)) {
            Text(title, fontSize = BenflixType.lead, fontWeight = FontWeight.SemiBold, color = Color.White)
            Text(subtitle, fontSize = BenflixType.small, color = BenflixColors.Soft)
        }
    }
}
