package com.github.damontecres.wholphin.ui.main

import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.focusRestorer
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.unit.dp
import com.github.damontecres.wholphin.ui.nav.LocalTopBarOverlap
import com.github.damontecres.wholphin.ui.preferences.FindBox
import com.github.damontecres.wholphin.ui.preferences.GlowfinListRow
import com.github.damontecres.wholphin.ui.preferences.GlowfinPageHeading
import com.github.damontecres.wholphin.ui.preferences.GlowfinRightPanel
import com.github.damontecres.wholphin.ui.preferences.GlowfinSettingRow
import com.github.damontecres.wholphin.ui.preferences.GlowfinSideListPanel
import com.github.damontecres.wholphin.ui.preferences.glowfinDimmedPage
import com.github.damontecres.wholphin.ui.preferences.sideListHeading
import com.github.damontecres.wholphin.ui.theme.BenflixColors
import com.github.damontecres.wholphin.ui.touch.rememberIsTv

/*
 * Server like Jellyfin's dashboard (Ben 2026-12-16, picks D1 to D5). The tabs along the top and the rows of tool
 * tiles became one list of headings, with every page under its heading by name:
 *   - TV: the headings down the left (like Settings), the lit heading's pages as a plain list on the right, and the
 *     Dashboard first. OK on a page opens it on the right; Back goes to its line, then to the list.
 *   - Phone: one list you scroll, with what needs you on top.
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

/** What sits beside a heading in the TV's list: a number, or a dot in the colour of what's wrong (D2) */
internal data class GroupNote(
    val words: String,
    val light: Light?,
)

/**
 * The TV's Server page (D5): "Server", Find a tool and the headings down the left exactly like Settings, and the
 * lit heading's page in the tall panel on the right. [group] is the heading showing; while "Find a tool" shows what
 * it found, no heading is marked ([showSelected]).
 */
@Composable
internal fun ServerDashFrame(
    group: ServerGroup,
    showSelected: Boolean,
    query: String,
    note: (ServerGroup) -> GroupNote?,
    listFocus: FocusRequester,
    contentFocus: FocusRequester,
    onFind: () -> Unit,
    onFocused: (ServerGroup) -> Unit,
    onPick: (ServerGroup) -> Unit,
    onPageFocus: (Boolean) -> Unit,
    modifier: Modifier = Modifier,
    content: @Composable (Modifier) -> Unit,
) {
    val overlap = LocalTopBarOverlap.current
    Row(
        horizontalArrangement = Arrangement.spacedBy(24.dp),
        modifier = modifier.fillMaxSize().glowfinDimmedPage(),
    ) {
        GlowfinSideListPanel {
            Column(
                verticalArrangement = Arrangement.spacedBy(2.dp),
                modifier =
                    Modifier
                        .fillMaxSize()
                        .focusRestorer(listFocus)
                        .verticalScroll(rememberScrollState())
                        .padding(top = overlap),
            ) {
                GlowfinPageHeading("Server", Modifier.sideListHeading())
                FindBox(query = query, onClick = onFind, hint = "Find a tool")
                Spacer(Modifier.height(10.dp))
                ServerGroup.entries.forEach { g ->
                    val n = note(g)
                    GlowfinListRow(
                        label = g.title,
                        selected = showSelected && g == group,
                        note = n?.words,
                        noteColor = n?.light?.let { lightColor(it) } ?: BenflixColors.Muted,
                        onClick = { onPick(g) },
                        onFocused = { onFocused(g) },
                        // The remote comes back to the heading that is showing
                        modifier = if (g == group) Modifier.focusRequester(listFocus) else Modifier,
                    )
                }
            }
        }
        GlowfinRightPanel(Modifier.weight(1f)) {
            content(
                Modifier
                    .fillMaxSize()
                    .onFocusChanged { onPageFocus(it.hasFocus) }
                    .focusRequester(contentFocus)
                    .focusRestorer(),
            )
        }
    }
}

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
 * Phone: a heading in the list of pages. Press it to open or fold its pages; folded, it says how many need you (or
 * just how many there are).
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
    val words =
        when {
            open -> "Close"
            waiting.size == 1 -> waiting[0].words
            waiting.isNotEmpty() -> "${waiting.size} need a look"
            pages == 1 -> "1 page"
            else -> "$pages pages"
        }
    if (!open && waiting.isNotEmpty()) {
        GlowfinSettingRow(
            title = title,
            value = words,
            explain = null,
            onClick = onClick,
            valueColor = lightColor(if (bad) Light.BAD else Light.WARN),
        )
    } else {
        GlowfinSettingRow(title = title, value = words, explain = null, onClick = onClick)
    }
}

/** D3: the two things pressed most on a TV, right under the big status line (they used to be a few pages deep) */
@Composable
internal fun ServerQuickButtons(
    onScan: () -> Unit,
    onRestart: () -> Unit,
) {
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        SmallButton("Scan the library", onClick = onScan)
        SmallButton("Restart Jellyfin", onClick = onRestart)
    }
}
