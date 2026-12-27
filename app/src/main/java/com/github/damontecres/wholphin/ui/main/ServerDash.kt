package com.github.damontecres.wholphin.ui.main

import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.unit.dp
import com.github.damontecres.wholphin.ui.components.BoardAct
import com.github.damontecres.wholphin.ui.components.BoardHead
import com.github.damontecres.wholphin.ui.components.LocalBoardFoot
import com.github.damontecres.wholphin.ui.preferences.GlowfinListRow
import com.github.damontecres.wholphin.ui.preferences.GlowfinSettingRow
import com.github.damontecres.wholphin.ui.theme.BenflixColors
import com.github.damontecres.wholphin.ui.touch.rememberIsTv

/*
 * Server like Jellyfin's dashboard (Ben 2026-12-16, picks D1 to D5). The tabs along the top and the rows of tool
 * tiles became one list of headings, with every page under its heading by name:
 * New UI 5 (Ben 2026-12-21): the TV has the phone's one list now. What needs you is on top, then the things you do
 * most, then the headings, folded, each saying how many pages it holds. OK opens a page; Back goes to its line.
 * A dot or a few words beside a line say it needs you (D2), and "Find a tool" narrows the list (D4).
 * Every tool and its own page are the same as before; only the way to them changed.
 */

/** A page on the Server page that isn't one of the tools: a part of what used to be a whole tab */
internal enum class ServerPart(
    val title: String,
    val line: String,
) {
    WEEK("This week", "Tower's week, and your Sunday report card"),
    PROBLEMS("Problems", "Reported by the family, and from the server"),
    NOW("Right now", "Who's watching, and how hard the server works for it"),
    ACTIVITY("Activity", "Who watches what, and when"),
    PEOPLE("People", "Accounts for family and friends"),
    LIBRARY("Library", "Movie and show numbers, disk space and Tower's apps"),
}

/** One line in the list: a part or a tool, under its heading */
internal data class ServerLine(
    val key: String,
    val title: String,
    val line: String,
    val group: ServerGroup,
    val part: ServerPart? = null,
    val tool: ServerTool? = null,
)

internal fun ServerPart.asLine(): ServerLine = ServerLine("part-$name", title, line, ServerGroup.of(this), part = this)

internal fun ServerTool.asLine(): ServerLine =
    ServerLine(
        key = name,
        // Health's "Right now" card sits under Server, where Watching's Right now is two headings away
        title = if (this == ServerTool.HEALTH_NOW) "Health right now" else title,
        line = line,
        group = ServerGroup.of(this),
        tool = this,
    )

/** The headings of the list (D1). The Dashboard is one page; every other heading holds its pages. */
internal enum class ServerGroup(
    val title: String,
) {
    DASHBOARD("Dashboard"),
    SERVER("Server"),
    WATCHING("Watching"),
    PEOPLE("People"),
    LIBRARY("Library"),
    PLAYBACK("Playback"),
    TOWER("Tower"),
    ;

    /** The pages under this heading, in order (none for the Dashboard) */
    val lines: List<ServerLine> by lazy {
        when (this) {
            DASHBOARD -> {
                emptyList()
            }

            SERVER -> {
                listOf(ServerPart.WEEK, ServerPart.PROBLEMS).map { it.asLine() } + ServerTool.health.map { it.asLine() }
            }

            WATCHING -> {
                listOf(ServerPart.NOW, ServerPart.ACTIVITY).map { it.asLine() }
            }

            PEOPLE -> {
                listOf(ServerPart.PEOPLE.asLine()) + ServerTool.inGroup(ServerToolGroup.PEOPLE).map { it.asLine() }
            }

            LIBRARY -> {
                listOf(ServerPart.LIBRARY.asLine()) +
                    (ServerTool.inGroup(ServerToolGroup.DOWNLOADS) + ServerTool.inGroup(ServerToolGroup.LIBRARY)).map { it.asLine() }
            }

            PLAYBACK -> {
                ServerTool.inGroup(ServerToolGroup.FIXES).map { it.asLine() }
            }

            TOWER -> {
                ServerTool.inGroup(ServerToolGroup.TOWER).map { it.asLine() }
            }
        }
    }

    companion object {
        fun of(group: ServerToolGroup): ServerGroup =
            when (group) {
                ServerToolGroup.LIBRARY, ServerToolGroup.DOWNLOADS -> LIBRARY
                ServerToolGroup.PEOPLE -> PEOPLE
                ServerToolGroup.FIXES -> PLAYBACK
                ServerToolGroup.TOWER -> TOWER
            }

        fun of(tool: ServerTool): ServerGroup = tool.group?.let { of(it) } ?: SERVER

        fun of(part: ServerPart): ServerGroup =
            when (part) {
                ServerPart.WEEK, ServerPart.PROBLEMS -> SERVER
                ServerPart.NOW, ServerPart.ACTIVITY -> WATCHING
                ServerPart.PEOPLE -> PEOPLE
                ServerPart.LIBRARY -> LIBRARY
            }

        fun line(key: String): ServerLine? = entries.firstNotNullOfOrNull { g -> g.lines.firstOrNull { it.key == key } }

        /** D4 "Find a tool", and Settings' "Find a setting": every line whose name, short line, heading or extra words have it */
        fun find(query: String): List<ServerLine> {
            val q = query.trim().lowercase()
            if (q.isEmpty()) return emptyList()
            return entries
                .flatMap {
                    it.lines
                }.filter { "${it.title} ${it.line} ${it.group.title} ${FIND_WORDS[it.key].orEmpty()}".lowercase().contains(q) }
        }
    }
}

/** Other words people look for a page by, on top of its name and short line */
private val FIND_WORDS =
    mapOf(
        ServerPart.NOW.asLine().key to "streams stop pause",
        ServerPart.PEOPLE.asLine().key to "users add person password account limits screens",
        ServerPart.LIBRARY.asLine().key to "disks full storage folders",
        ServerTool.HEALTH_NOW.name to "crash freeze watchdog temperature battery memory",
        ServerTool.SCAN.name to "refresh new files",
        ServerTool.CHECKUP.name to "low quality",
        ServerTool.POSTERS.name to "pictures art",
        ServerTool.DOWNLOADS.name to "sonarr radarr harbor",
        ServerTool.MESSAGES.name to "note",
        ServerTool.VERSIONS.name to "out of date",
        ServerTool.KIDS_RATINGS.name to "age allowed",
        ServerTool.TRACKS.name to "audio labels languages",
        ServerTool.SPEED.name to "internet stutter",
        ServerTool.SETUP.name to "helper terminal",
        ServerTool.CHORES.name to "reboot tasks scheduled",
        ServerTool.BACKUP.name to "backup save",
        ServerTool.AWAY.name to "internet remote",
        ServerTool.BOOKS.name to "nyt bestsellers",
    )

/**
 * One page in a heading's list: its name, what it holds on the right (yellow or red when it needs you), and on a TV
 * its short line while the remote is on it
 */
@Composable
internal fun ServerLineRow(
    line: ServerLine,
    status: ToolStatus?,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    where: String? = null,
) {
    val isTv = rememberIsTv()
    val source = remember { MutableInteractionSource() }
    val lit by source.collectIsFocusedAsState()
    val problem = status?.light?.takeIf { it == Light.WARN || it == Light.BAD }
    val words = listOfNotNull(where, status?.words).joinToString(" · ").ifBlank { null }
    // (Check this device says which kind of device it is; every other line has its own name)
    val title = if (line.tool == ServerTool.DEVICE_CHECK) ServerTool.DEVICE_CHECK.shownTitle() else line.title
    val explain = if (isTv) line.line else null
    if (problem != null) {
        GlowfinSettingRow(
            title = title,
            value = words,
            explain = explain,
            onClick = onClick,
            modifier = modifier,
            interactionSource = source,
            valueColor = lightOn(problem, lit),
        )
    } else {
        GlowfinSettingRow(
            title = title,
            value = words,
            explain = explain,
            onClick = onClick,
            modifier = modifier,
            interactionSource = source,
        )
    }
}

/**
 * A heading in the list of pages. Press it to open or fold its pages; its arrow says which. Folded, it says how many
 * need you (or just how many there are).
 */
@Composable
internal fun ServerFoldRow(
    title: String,
    pages: Int,
    waiting: List<ToolStatus>,
    open: Boolean,
    onClick: () -> Unit,
) {
    val bad = waiting.any { it.light == Light.BAD }
    GlowfinListRow(
        label = title,
        selected = open,
        note =
            when {
                open || waiting.isEmpty() -> pages.toString()
                waiting.size == 1 -> waiting[0].words
                else -> "${waiting.size} need a look"
            },
        noteColor = if (open || waiting.isEmpty()) BenflixColors.Muted else lightColor(if (bad) Light.BAD else Light.WARN),
        chevron = true,
        open = open,
        onClick = onClick,
    )
}

/**
 * New UI 5: the things you do most, one line each with what it does on the right. Scan and Restart work right here
 * (Restart asks first); the other two open their page, and Back comes back to them.
 */
@Composable
internal fun ServerMostRows(
    watching: List<String>?,
    streams: Int,
    onScan: () -> Unit,
    onOpen: (ServerLine) -> Unit,
    onRestart: () -> Unit,
    firstFocus: FocusRequester,
    focusOf: (String) -> FocusRequester,
) {
    val now = remember { ServerPart.NOW.asLine() }
    val message = remember { ServerTool.MESSAGES.asLine() }
    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
        if (LocalBoardFoot.current != null) BoardHead("You do these most") else ServerRowName("You do these most")
        GlowfinSettingRow(
            title = "Scan the library",
            value = "Start",
            explain = "Looks for new files and tidies names",
            onClick = onScan,
            acts = listOf(BoardAct("Start", onClick = onScan)),
            modifier = Modifier.focusRequester(firstFocus),
        )
        GlowfinSettingRow(
            title = "Right now",
            value =
                if (watching == null) {
                    null
                } else if (streams > 0) {
                    "$streams watching"
                } else {
                    "Nobody watching"
                },
            explain = watching?.takeIf { it.isNotEmpty() }?.joinToString(", ") ?: now.line,
            onClick = { onOpen(now) },
            modifier = Modifier.focusRequester(focusOf(MOST + now.key)),
        )
        GlowfinSettingRow(
            title = "Message everyone",
            value = "Write",
            explain = "A short note on every screen",
            onClick = { onOpen(message) },
            acts = listOf(BoardAct("Write") { onOpen(message) }),
            modifier = Modifier.focusRequester(focusOf(MOST + message.key)),
        )
        GlowfinSettingRow(
            title = "Restart Jellyfin",
            value = "Restart",
            explain = "Asks you once more first. Takes about a minute",
            onClick = onRestart,
            acts = listOf(BoardAct("Restart", onClick = onRestart)),
        )
    }
}

/** In front of a page's key: its line among the things you do most, not the one under its heading */
internal const val MOST = "most-"
