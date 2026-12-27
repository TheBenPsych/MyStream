package com.github.damontecres.wholphin.ui.nav

import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * Keeps the tab bar rule from being forgotten (Ben 2026-12-04: "we need a permanent fix"). Any page file that draws
 * a line of tabs or small sub-tab buttons with Glowfin's tab pieces has to say where Down goes, with
 * [tabLineDown] or a `down =` it hands to the bar. A new tab bar without it fails the build, with this message.
 */
class TabBarRuleTest {
    @Test
    fun everyTabBarSaysWhereDownGoes() {
        val root = listOf(File("src/main/java"), File("app/src/main/java")).first { it.isDirectory }
        val missing =
            root
                .walkTopDown()
                .filter { it.isFile && it.extension == "kt" }
                .filter { file -> TAB_PIECE.containsMatchIn(file.readText()) }
                .filter { file -> file.name !in NOT_A_TAB_BAR }
                .filterNot { file -> file.readText().let { "tabLineDown(" in it || DOWN_ARG.containsMatchIn(it) } }
                .map { it.path }
                .toList()
        assertTrue(
            "These files draw tabs or sub-tab buttons but don't say where Down goes, so the remote can get stuck on " +
                "them. Add Modifier.tabLineDown(<the page under the tabs>) to each line of tabs (see TabBarFocus.kt):\n" +
                missing.joinToString("\n"),
            missing.isEmpty(),
        )
    }

    private companion object {
        /** Glowfin's tab pieces */
        val TAB_PIECE =
            Regex("""\b(DoorTab|DoorTabs|CalmWordTab|CalmTabLine|TabLine|QuietWord|LiveChip|RequestsPillBar|TabRow|KeyedTabRow)\(""")
        val DOWN_ARG = Regex("""\bdown = """)

        /** Files that only define a piece, or use one where nothing sits over the page (why, for each) */
        val NOT_A_TAB_BAR =
            setOf(
                // The old tab row itself; TabbedPage tells it where Down goes
                "TabRow.kt",
                // Defines LiveChip (one chip); the lines of chips are in ChannelsPage and ChannelSideGuide
                "ChannelHub.kt",
                // The side guide's types sit in a plain column right above its channel list
                "ChannelSideGuide.kt",
                // "Back to your picks", the one word at the top of a set's page on a phone (a TV uses Back)
                "RequestsForYou.kt",
            )
    }
}
