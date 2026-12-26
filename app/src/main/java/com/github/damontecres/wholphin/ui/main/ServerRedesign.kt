package com.github.damontecres.wholphin.ui.main

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.tv.material3.ClickableSurfaceDefaults
import androidx.tv.material3.LocalContentColor
import androidx.tv.material3.Text
import coil3.compose.AsyncImage
import com.github.damontecres.wholphin.ui.components.BenflixIcon
import com.github.damontecres.wholphin.ui.components.BenflixIconImage
import com.github.damontecres.wholphin.ui.theme.BenflixColors
import com.github.damontecres.wholphin.ui.theme.BenflixShapes
import com.github.damontecres.wholphin.ui.theme.BenflixType
import com.github.damontecres.wholphin.ui.theme.Glowfin
import com.github.damontecres.wholphin.ui.theme.GlowfinDisplayFont
import com.github.damontecres.wholphin.ui.theme.GlowfinTheme
import com.github.damontecres.wholphin.ui.theme.glowFocus
import com.github.damontecres.wholphin.ui.touch.rememberIsTv
import com.github.damontecres.wholphin.ui.util.Surface
import com.github.damontecres.wholphin.ui.util.items

/*
 * Server page redesign (Ben 2026-11-28, "drastically improve, it's overly dense"): the front page answers "is
 * everything OK?" in big words with five glance tiles, and each tool opens on its own page. Since 2026-12-16 the way
 * to them is one list of headings like Jellyfin's dashboard (ServerDash.kt) instead of tabs, tile rows and Health's
 * grid. Every tool from before is still here; only where it lives changed. Plain colours and outlines only (no blur),
 * so it stays smooth on weak TVs.
 */

/**
 * One tool on the Server page. [group] is its row on Tools (null for Health's cards, which open from the Health
 * tab's grid). [card] is the Tower card it shows, when it is one.
 */
enum class ServerTool(
    val section: ServerSection,
    val group: ServerToolGroup?,
    val title: String,
    val line: String,
    val icon: BenflixIcon,
    val card: String? = null,
) {
    SCAN(ServerSection.TOOLS, ServerToolGroup.LIBRARY, "Scan for new stuff", "Look for new movies and shows now", BenflixIcon.REFRESH),

    // Ben 2026-12-15: Sonarr's missing list split in two, real episodes first and specials apart
    MISSING(
        ServerSection.TOOLS,
        ServerToolGroup.LIBRARY,
        "Missing episodes",
        "Real episodes you still need, specials kept apart",
        BenflixIcon.LIST,
        card = "missing",
    ),
    CHECKUP(
        ServerSection.TOOLS,
        ServerToolGroup.LIBRARY,
        "Library checkup",
        "Missing episodes, weak copies and other gaps",
        BenflixIcon.CHECK,
    ),
    POSTERS(ServerSection.TOOLS, ServerToolGroup.LIBRARY, "Fix posters", "Missing, blurry or wrong-shaped posters", BenflixIcon.IMAGE),
    SPACE(ServerSection.TOOLS, ServerToolGroup.LIBRARY, "What takes space", "The biggest movies and shows", BenflixIcon.STATS),
    TIDY(ServerSection.TOOLS, ServerToolGroup.LIBRARY, "Tidy-up and play test", "Night-time play test and tidy-up list", BenflixIcon.MOON),
    ONE_PACE(
        ServerSection.TOOLS,
        ServerToolGroup.LIBRARY,
        "One Pace",
        "Sort One Pace into its seasons",
        BenflixIcon.FLAG,
        card = "onepace",
    ),
    SPECIALS(
        ServerSection.TOOLS,
        ServerToolGroup.LIBRARY,
        "Specials & bonus",
        "Specials and bonus videos for shows",
        BenflixIcon.STAR,
        card = "specialsbonus",
    ),
    ANIME_MOVIES(
        ServerSection.TOOLS,
        ServerToolGroup.LIBRARY,
        "Anime movies",
        "Anime movies into their shows",
        BenflixIcon.FILM,
        card = "animemovies",
    ),
    SKIPPED_GROUPS(
        ServerSection.TOOLS,
        ServerToolGroup.LIBRARY,
        "Skipped groups",
        "Uploaders skipped after two bad copies",
        BenflixIcon.WARNING,
        card = "groups",
    ),
    DOWNLOADS(ServerSection.TOOLS, ServerToolGroup.DOWNLOADS, "Downloads", "What's downloading, and stuck ones", BenflixIcon.DOWNLOAD),
    TRACKS(
        ServerSection.TOOLS,
        ServerToolGroup.FIXES,
        "Tidy track names",
        "Sound and subtitle names that read well",
        BenflixIcon.CHAPTERS,
    ),
    CONVERT(
        ServerSection.TOOLS,
        ServerToolGroup.FIXES,
        "Converting",
        "How Tower converts for your TVs",
        BenflixIcon.SWITCH,
        card = "convert",
    ),
    TV_READY(
        ServerSection.TOOLS,
        ServerToolGroup.FIXES,
        "TV sound and word subtitles",
        "Files every TV plays, fixed at night",
        BenflixIcon.WRENCH,
        card = "tvready",
    ),

    // Ben 2026-12-09: one button that checks this TV (or phone, tablet) and makes a report for Claude (DeviceCheck.kt)
    DEVICE_CHECK(
        ServerSection.TOOLS,
        ServerToolGroup.FIXES,
        "Check this device",
        "Find problems here, then a report for Claude",
        BenflixIcon.CHECK,
    ),
    SPEED(ServerSection.TOOLS, ServerToolGroup.FIXES, "Speed check-up", "How fast Tower can send video", BenflixIcon.SPEED),
    STARTUP(ServerSection.TOOLS, ServerToolGroup.FIXES, "Startup speed", "How long this device takes to open", BenflixIcon.HOME),
    GAMES(ServerSection.TOOLS, ServerToolGroup.FIXES, "Games that didn't start", "Games that failed to open", BenflixIcon.PAD),

    // Games "Download or Stream", piece 3: what is being streamed, how busy Tower is and the rules (benflix_gamestream.py)
    GAME_STREAM(
        ServerSection.TOOLS,
        ServerToolGroup.FIXES,
        "Game streaming",
        "Games Tower plays and sends to your TV",
        BenflixIcon.PAD,
        card = "gamestream",
    ),
    VERSIONS(ServerSection.TOOLS, ServerToolGroup.PEOPLE, "Glowfin versions", "Who needs to update", BenflixIcon.PHONE),
    MESSAGES(ServerSection.TOOLS, ServerToolGroup.PEOPLE, "Pop-up messages", "Send a note to someone's screen", BenflixIcon.BELL),
    KIDS_RATINGS(ServerSection.TOOLS, ServerToolGroup.PEOPLE, "Kids ratings", "Kids titles with no rating", BenflixIcon.LOCK),
    KIDS_GAMES(ServerSection.TOOLS, ServerToolGroup.PEOPLE, "Kids games", "Which games Kids can play", BenflixIcon.PAD),
    SETUP(ServerSection.TOOLS, ServerToolGroup.TOWER, "Setup command", "Tower's setup and updates", BenflixIcon.SERVER),
    APPS(ServerSection.TOOLS, ServerToolGroup.TOWER, "Your apps", "Sonarr, Radarr and the rest", BenflixIcon.LIST),
    CHORES(
        ServerSection.TOOLS,
        ServerToolGroup.TOWER,
        "Chores and restart",
        "Jellyfin's chores, and restarting it",
        BenflixIcon.REFRESH,
    ),
    JOBS(ServerSection.TOOLS, ServerToolGroup.TOWER, "Tower's own jobs", "Glowfin's jobs on Tower", BenflixIcon.CALENDAR, card = "jobs"),
    DRIVES(ServerSection.TOOLS, ServerToolGroup.TOWER, "Drive health", "Warning signs on Tower's drives", BenflixIcon.SERVER),
    DRIVE_MAP(
        ServerSection.TOOLS,
        ServerToolGroup.TOWER,
        "What's on each drive",
        "If a drive dies, what was on it",
        BenflixIcon.LIST,
        card = "drivemap",
    ),
    UPDATES(
        ServerSection.TOOLS,
        ServerToolGroup.TOWER,
        "Night updates",
        "Tower's apps update one at a time",
        BenflixIcon.REFRESH,
        card = "updates",
    ),
    UNSTICK(
        ServerSection.TOOLS,
        ServerToolGroup.TOWER,
        "Stuck apps",
        "An app that stops answering gets a restart",
        BenflixIcon.REFRESH,
        card = "unstick",
    ),
    DOCKER_SPACE(
        ServerSection.TOOLS,
        ServerToolGroup.TOWER,
        "App space",
        "Old app versions and big logs, cleared at night",
        BenflixIcon.WRENCH,
        card = "dockerspace",
    ),
    BACKUP(ServerSection.TOOLS, ServerToolGroup.TOWER, "Safety copy", "A copy of Glowfin's settings", BenflixIcon.LOCK, card = "backup"),
    AWAY(ServerSection.TOOLS, ServerToolGroup.TOWER, "Away check", "Can people reach Tower from outside", BenflixIcon.PHONE, card = "away"),
    ADDONS(ServerSection.TOOLS, ServerToolGroup.TOWER, "Jellyfin add-ons", "Add-ons and their updates", BenflixIcon.PLUS, card = "addons"),
    BOOKS(ServerSection.TOOLS, ServerToolGroup.TOWER, "Book lists", "Lists for the Books page", BenflixIcon.BOOK),
    JELLYFIN(
        ServerSection.TOOLS,
        ServerToolGroup.TOWER,
        "Rarely needed",
        "These stay in Jellyfin",
        BenflixIcon.GEAR,
        card = "jellyfin",
    ),

    // Health's cards
    HEALTH_NOW(ServerSection.HEALTH, null, "Right now", "How Tower is doing", BenflixIcon.HEART, card = "health"),
    HEALTH_PARTS(ServerSection.HEALTH, null, "Parts", "Processor, cards, drives and fans", BenflixIcon.SERVER, card = "healthparts"),
    HEALTH_DAY(ServerSection.HEALTH, null, "Last 24 hours", "Heat and busyness through the day", BenflixIcon.STATS, card = "health24"),
    HEALTH_FIX(ServerSection.HEALTH, null, "Warn me and fix it", "What Tower fixed by itself", BenflixIcon.WRENCH, card = "healthfix"),
    HEALTH_CRASHES(ServerSection.HEALTH, null, "Crash notebook", "The black box before a crash", BenflixIcon.WARNING, card = "crashes"),
    HEALTH_DIARY(ServerSection.HEALTH, null, "Changes diary", "What changed on Tower", BenflixIcon.NOTE, card = "diary"),

    // Speed batch 6 (F6): how fast each screen opens and starts videos (benflix_keeper.py)
    HEALTH_SPEED(ServerSection.HEALTH, null, "Speed", "How fast each screen opens and plays", BenflixIcon.STATS, card = "speed"),

    // Glowfin (W1 + W2): crashes and playback problems every screen sends by itself (benflix_keeper.py)
    HEALTH_APP(
        ServerSection.HEALTH,
        null,
        "Glowfin problems",
        "Crashes and failed plays on each screen",
        BenflixIcon.WARNING,
        card = "apphealth",
    ),

    // Ben 2026-12-09: the newest Check this TV / phone / browser report from each device (benflix_devicecheck.py)
    HEALTH_DEVICES(
        ServerSection.HEALTH,
        null,
        "Device checks",
        "Each TV, phone and browser's last check",
        BenflixIcon.CHECK,
        card = "devicechecks",
    ),

    // Games "Download or Stream", piece 2: how well each device could play a streamed game (benflix_devicecheck.py)
    HEALTH_GAMES(
        ServerSection.HEALTH,
        null,
        "Game checks",
        "Which devices could stream a big game",
        BenflixIcon.PAD,
        card = "gamechecks",
    ),

    // Batch list 4 (M1): small problems that keep coming back (benflix_quiet.py)
    HEALTH_SMALL(
        ServerSection.HEALTH,
        null,
        "Small problems this week",
        "Small things that keep going wrong",
        BenflixIcon.WARNING,
        card = "smallproblems",
    ),

    // Backups (Ben 2026-12-08, F11): the outside sites and which backup each area is using (benflix_sources.py)
    HEALTH_SOURCES(
        ServerSection.HEALTH,
        null,
        "Outside sites",
        "Which sites answer, and which backups are in use",
        BenflixIcon.SERVER,
        card = "sources",
    ),
    ;

    companion object {
        fun inGroup(group: ServerToolGroup): List<ServerTool> = entries.filter { it.group == group }

        val health: List<ServerTool> get() = entries.filter { it.section == ServerSection.HEALTH }

        /** The order of the rows on Tools (Playback before People, like the design) */
        val rows: List<ServerToolGroup> =
            listOf(ServerToolGroup.LIBRARY, ServerToolGroup.DOWNLOADS, ServerToolGroup.FIXES, ServerToolGroup.PEOPLE, ServerToolGroup.TOWER)
    }
}

/** A tile's short status: the words, and the dot's colour (null = no dot, just the tool's own line) */
internal data class ToolStatus(
    val words: String,
    val light: Light?,
)

/** The short status for a Tower card tool, from Tower's answer when it has come in */
internal fun TowerCard?.toolStatus(fallback: String): ToolStatus {
    val card = this
    return if (card == null || card.headline.isBlank()) {
        ToolStatus(fallback, null)
    } else {
        ToolStatus(card.headline, towerLight(card.level).takeIf { it != Light.UNKNOWN })
    }
}

/** Overview's top: the dot and the big line, why (when something's wrong), how fresh, and Refresh */
@Composable
internal fun ServerStatusLine(
    light: Light,
    reason: String?,
    status: String?,
    onRefresh: () -> Unit,
    /** New UI 5: how many things need you, said in the same line */
    needs: Int = 0,
) {
    val isTv = rememberIsTv()
    val things = if (needs == 1) "One thing needs you" else "$needs things need you"
    val headline =
        when (light) {
            Light.GOOD -> if (needs == 0) "Tower is fine. Nothing needs you" else "Tower is fine. $things"
            Light.WARN -> if (needs == 0) "Something needs a look" else things
            Light.BAD -> "Something isn't working"
            Light.UNKNOWN -> "Checking everything…"
        }
    // Calm K6 (Ben 2026-12-02): dots only for problems
    val calm = GlowfinTheme.calm
    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
        if (!calm || light == Light.WARN || light == Light.BAD) {
            Box(
                Modifier
                    .size(if (isTv) 16.dp else 13.dp)
                    .clip(CircleShape)
                    .background(lightColor(light)),
            )
            Spacer(Modifier.width(14.dp))
        }
        Column(Modifier.weight(1f)) {
            Text(
                text = headline,
                fontSize = if (isTv) BenflixType.pageTitle else 22.sp,
                fontFamily = GlowfinDisplayFont,
                fontWeight = FontWeight.SemiBold,
                color = BenflixColors.Text,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            val sub = listOfNotNull(reason?.takeIf { light != Light.GOOD }, status).joinToString(" · ")
            if (sub.isNotBlank()) {
                Text(
                    text = sub,
                    fontSize = BenflixType.small,
                    color = BenflixColors.Muted,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
        Spacer(Modifier.width(12.dp))
        SmallButton("Refresh", onClick = onRefresh)
    }
}

/** The other tabs' top: what the tab is for, how fresh, and Refresh (the tab already says its name) */
@Composable
internal fun ServerTabLine(
    text: String,
    status: String?,
    onRefresh: () -> Unit,
) {
    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
        Text(
            text = listOfNotNull(text, status).joinToString(" · "),
            fontSize = BenflixType.small,
            color = BenflixColors.Muted,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f),
        )
        Spacer(Modifier.width(12.dp))
        SmallButton("Refresh", onClick = onRefresh)
    }
}

/** One glance tile on Overview */
internal data class GlanceTile(
    val label: String,
    val icon: BenflixIcon,
    val value: String,
    val line: String,
    val valueLight: Light? = null,
    val lineLight: Light? = null,
    val onClick: () -> Unit,
)

/** Overview's five tiles: five across on TV and wide screens, two across on phones */
@Composable
internal fun ServerGlanceTiles(
    tiles: List<GlanceTile>,
    /** The TV's Dashboard sits beside the list, so each tile is its number and name only (the lines would be cut) */
    short: Boolean = false,
) {
    val isTv = rememberIsTv()
    val wide = isTv || LocalConfiguration.current.screenWidthDp >= WIDE_DP
    if (wide) {
        Row(horizontalArrangement = Arrangement.spacedBy(if (short) 6.dp else 14.dp), modifier = Modifier.fillMaxWidth()) {
            tiles.forEach { GlanceTileCard(if (short) it.copy(line = "") else it, Modifier.weight(1f)) }
        }
    } else {
        Column(verticalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
            tiles.chunked(2).forEach { pair ->
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
                    pair.forEach { GlanceTileCard(it, Modifier.weight(1f)) }
                }
            }
        }
    }
}

@Composable
private fun GlanceTileCard(
    tile: GlanceTile,
    modifier: Modifier,
) {
    val isTv = rememberIsTv()
    if (GlowfinTheme.calm) {
        CalmNumber(tile, modifier)
        return
    }
    val shape = BenflixShapes.Panel
    Surface(
        onClick = tile.onClick,
        shape = ClickableSurfaceDefaults.shape(shape),
        colors =
            ClickableSurfaceDefaults.colors(
                containerColor = Glowfin.Raise,
                contentColor = Glowfin.Text,
                focusedContainerColor = BenflixColors.FocusFill,
                focusedContentColor = BenflixColors.OnFocusFill,
            ),
        scale = ClickableSurfaceDefaults.scale(focusedScale = 1f),
        modifier =
            modifier.glowFocus(shape, spread = 8.dp).heightIn(
                min =
                    when {
                        tile.line.isEmpty() -> 84.dp
                        isTv -> 116.dp
                        else -> 96.dp
                    },
            ),
    ) {
        val ink = LocalContentColor.current
        val onWhite = ink != Glowfin.Text
        Column(Modifier.padding(horizontal = if (isTv) 16.dp else 14.dp, vertical = if (isTv) 14.dp else 12.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                BenflixIconImage(tile.icon, color = ink.copy(alpha = .7f), size = 18.dp)
                Spacer(Modifier.width(8.dp))
                Text(
                    text = tile.label,
                    fontSize = BenflixType.tag,
                    color = ink.copy(alpha = .7f),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            Text(
                text = tile.value,
                fontSize = if (isTv) BenflixType.pageTitle else 24.sp,
                fontFamily = GlowfinDisplayFont,
                fontWeight = FontWeight.SemiBold,
                color = tile.valueLight?.let { lightOn(it, onWhite) } ?: ink,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.padding(top = 4.dp),
            )
            if (tile.line.isNotEmpty()) {
                Spacer(Modifier.height(if (isTv) 8.dp else 4.dp))
                Text(
                    text = tile.line,
                    fontSize = BenflixType.tag,
                    color = tile.lineLight?.let { lightOn(it, onWhite) } ?: ink.copy(alpha = .85f),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }
}

/**
 * Calm K6 (Ben 2026-12-02): Overview's five tiles become five numbers with their words: the number big, the name and
 * its line grey under it, a coloured dot only when something is wrong, a white card only for the remote's spot
 */
@Composable
private fun CalmNumber(
    tile: GlanceTile,
    modifier: Modifier,
) {
    val isTv = rememberIsTv()
    val shape = BenflixShapes.Panel
    Surface(
        onClick = tile.onClick,
        shape = ClickableSurfaceDefaults.shape(shape),
        colors =
            ClickableSurfaceDefaults.colors(
                containerColor = Color.Transparent,
                contentColor = Glowfin.Text,
                focusedContainerColor = Color.White,
                focusedContentColor = Glowfin.Ink,
            ),
        scale = ClickableSurfaceDefaults.scale(focusedScale = 1f),
        modifier =
            modifier.heightIn(
                min =
                    when {
                        tile.line.isEmpty() -> 72.dp
                        isTv -> 96.dp
                        else -> 84.dp
                    },
            ),
    ) {
        val ink = LocalContentColor.current
        val onWhite = ink != Glowfin.Text
        val problem = calmProblem(tile.valueLight) ?: calmProblem(tile.lineLight)
        Column(Modifier.padding(horizontal = 14.dp, vertical = 12.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    text = tile.value,
                    fontSize = if (isTv) BenflixType.pageTitle else 24.sp,
                    fontWeight = FontWeight.Normal,
                    color = ink,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f, fill = false),
                )
                problem?.let {
                    Spacer(Modifier.width(8.dp))
                    Box(
                        Modifier
                            .size(9.dp)
                            .clip(CircleShape)
                            .background(lightOn(it, onWhite)),
                    )
                }
            }
            Text(
                text = tile.label,
                fontSize = BenflixType.small,
                fontWeight = FontWeight.Medium,
                color = ink,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            if (tile.line.isNotEmpty()) {
                Text(
                    text = tile.line,
                    fontSize = BenflixType.tag,
                    color = if (onWhite) ink.copy(alpha = .7f) else BenflixColors.Soft,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }
}

/** Calm: only a problem gets a colour (Check or Problem); everything fine stays plain */
private fun calmProblem(light: Light?): Light? = light?.takeIf { it == Light.WARN || it == Light.BAD }

/** The traffic-light colours read badly on a white (lit) tile, so they get darker there */
internal fun lightOn(
    light: Light,
    onWhite: Boolean,
) = if (!onWhite) {
    lightColor(light)
} else {
    when (light) {
        Light.GOOD -> BenflixColors.OkOnLight
        Light.WARN -> BenflixColors.CheckOnLight
        Light.BAD -> BenflixColors.ProblemOnLight
        Light.UNKNOWN -> BenflixColors.OnFocusFill
    }
}

/** A row heading on the redesigned page ("Needs you", "Library"): bigger and calmer than the old grey caps */
@Composable
internal fun ServerRowName(
    text: String,
    count: String? = null,
) {
    val isTv = rememberIsTv()
    Row(verticalAlignment = Alignment.Bottom, modifier = Modifier.padding(top = if (isTv) 14.dp else 10.dp, bottom = 2.dp)) {
        Text(
            text = text,
            fontSize = if (isTv) BenflixType.rowName else 19.sp,
            fontFamily = GlowfinDisplayFont,
            fontWeight = FontWeight.SemiBold,
            color = BenflixColors.Text,
        )
        count?.let {
            Spacer(Modifier.width(12.dp))
            Text(text = it, fontSize = BenflixType.small, color = BenflixColors.Muted, modifier = Modifier.padding(bottom = 2.dp))
        }
    }
}

/** "Needs you": every to-do on its own roomy line, with its buttons on the right */
internal fun LazyListScope.needsYouItems(needs: List<NeedLine>) {
    // (nothing at all when nothing does: the big line already says so)
    if (needs.isEmpty()) return
    item(key = "needs-title") { ServerRowName("Needs you") }
    items(needs, key = { "need-" + it.key }) { NeedRow(it) }
}

@Composable
private fun NeedRow(need: NeedLine) {
    val isTv = rememberIsTv()
    val compact = !isTv && LocalConfiguration.current.screenWidthDp < WIDE_DP
    val calm = GlowfinTheme.calm
    Column(
        modifier =
            Modifier
                .fillMaxWidth()
                .clip(BenflixShapes.Card)
                .background(if (calm) Glowfin.Deep else com.github.damontecres.wholphin.ui.preferences.GlowfinGlass)
                .padding(horizontal = 16.dp, vertical = 12.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            if (need.poster != null) {
                AsyncImage(
                    model = need.poster,
                    contentDescription = null,
                    contentScale = ContentScale.Crop,
                    modifier =
                        Modifier
                            .width(34.dp)
                            .height(50.dp)
                            .clip(BenflixShapes.Small)
                            .background(BenflixColors.PanelHigh),
                )
            } else if (!calm || calmProblem(need.light) != null) {
                // Calm K6: a quiet Needs you, dots only for problems
                Box(
                    Modifier
                        .size(10.dp)
                        .clip(CircleShape)
                        .background(lightColor(need.light)),
                )
            }
            Spacer(Modifier.width(if (calm && need.poster == null && calmProblem(need.light) == null) 0.dp else 14.dp))
            Column(Modifier.weight(1f)) {
                Text(
                    text = need.text,
                    fontSize = BenflixType.body,
                    fontWeight = FontWeight.Medium,
                    color = BenflixColors.Text,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
                need.supporting?.let {
                    Text(
                        text = it,
                        fontSize = BenflixType.small,
                        color = BenflixColors.Muted,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
            if (!compact) {
                need.actions.forEach { (label, action) ->
                    Spacer(Modifier.width(8.dp))
                    SmallButton(label, onClick = action)
                }
            }
        }
        // Phones: the buttons go under the words, so long names never get squeezed
        if (compact && need.actions.isNotEmpty()) {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.padding(top = 10.dp)) {
                need.actions.forEach { (label, action) -> SmallButton(label, onClick = action) }
            }
        }
    }
}

/** The top of one open tool: where it lives, its name big, what it does, and the way back */
@Composable
internal fun ToolPageHeader(
    tool: ServerTool,
    onBack: () -> Unit,
) {
    val where = if (tool.group == null) "Server · Health" else ServerGroup.of(tool).title
    ServerPageHeader(where, tool.shownTitle(), tool.line, onBack)
}

/** The top of one open page (a tool, or a part like Right now): its heading, its name big, its line, the way back */
@Composable
internal fun ServerPageHeader(
    where: String,
    title: String,
    line: String?,
    onBack: () -> Unit,
) {
    val isTv = rememberIsTv()
    Row(verticalAlignment = Alignment.Top, modifier = Modifier.fillMaxWidth().padding(bottom = 8.dp)) {
        Column(Modifier.weight(1f)) {
            Text(text = where, fontSize = BenflixType.small, color = BenflixColors.Muted, maxLines = 1)
            Text(
                text = title,
                fontSize = if (isTv) BenflixType.pageTitle else 24.sp,
                fontFamily = GlowfinDisplayFont,
                fontWeight = FontWeight.SemiBold,
                color = BenflixColors.Text,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            if (line != null) {
                Text(
                    text = line,
                    fontSize = BenflixType.small,
                    color = BenflixColors.Muted,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
        Spacer(Modifier.width(12.dp))
        SmallButton("Back", onClick = onBack)
    }
}

internal const val WIDE_DP = 720

/** A tool's name on its tile and page: Check this device says which kind of device it is ("Check this TV") */
@Composable
internal fun ServerTool.shownTitle(): String =
    if (this == ServerTool.DEVICE_CHECK) {
        "Check this " + deviceWord(androidx.compose.ui.platform.LocalContext.current)
    } else {
        title
    }
