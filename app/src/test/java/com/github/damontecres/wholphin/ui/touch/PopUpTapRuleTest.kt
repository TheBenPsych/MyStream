package com.github.damontecres.wholphin.ui.touch

import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * Ben 2026-12-13: Ask for it / More info / Hide this did nothing when tapped on a phone. Glowfin's buttons are TV
 * buttons that only hear the remote; the app's own pop-up (ui.touch.Dialog) adds finger taps, Compose's plain
 * Dialog doesn't. Any pop-up drawn with the plain one fails the build, with this message.
 */
class PopUpTapRuleTest {
    @Test
    fun everyPopUpTakesFingerTaps() {
        val root = listOf(File("src/main/java"), File("app/src/main/java")).first { it.isDirectory }
        val plain =
            root
                .walkTopDown()
                .filter { it.isFile && it.extension == "kt" && it.name != "TouchTaps.kt" }
                .filter { file -> PLAIN_DIALOG.containsMatchIn(file.readText()) }
                .map { it.path }
                .toList()
        assertTrue(
            "These files open a pop-up with Compose's plain Dialog, so its buttons can't be tapped on a phone. " +
                "Use com.github.damontecres.wholphin.ui.touch.Dialog instead:\n" + plain.joinToString("\n"),
            plain.isEmpty(),
        )
    }

    private companion object {
        val PLAIN_DIALOG =
            Regex(
                """androidx\.compose\.ui\.window\.Dialog\s*\(|import androidx\.compose\.ui\.window\.Dialog\s*$""",
                RegexOption.MULTILINE,
            )
    }
}
