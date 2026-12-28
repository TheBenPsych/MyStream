package com.github.damontecres.wholphin.ui.detail.title

import android.app.Application
import android.content.pm.PackageManager
import androidx.compose.foundation.focusable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.isFocused
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performKeyInput
import androidx.compose.ui.test.pressKey
import androidx.compose.ui.unit.dp
import androidx.test.core.app.ApplicationProvider
import androidx.tv.material3.Text
import com.github.damontecres.wholphin.ui.LocalImageUrlService
import com.github.damontecres.wholphin.ui.components.BenflixIcon
import com.github.damontecres.wholphin.ui.theme.BenflixColors
import com.github.damontecres.wholphin.ui.theme.CalmLook
import com.github.damontecres.wholphin.ui.theme.GlowfinTheme
import com.github.damontecres.wholphin.ui.theme.ThemeLook
import com.github.damontecres.wholphin.ui.util.scrollTowards
import io.mockk.mockk
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config

/**
 * Ben 2026-12-27: on a title's Overview in Requests you couldn't scroll to see everything. This draws the real title
 * page at the TCL's size and presses Down and Up like a remote: every line has to come into view, in order.
 */
@OptIn(ExperimentalTestApi::class)
@Config(application = Application::class, sdk = [34], qualifiers = "w960dp-h540dp-land-television-xhdpi")
@RunWith(RobolectricTestRunner::class)
class OverviewScrollTest {
    @get:Rule
    val rule = createComposeRule()

    private var lookBefore: ThemeLook? = null

    @Before
    fun pretendTv() {
        val app: Application = ApplicationProvider.getApplicationContext()
        shadowOf(app.packageManager).setSystemFeature(PackageManager.FEATURE_LEANBACK, true)
        // The TV answer is remembered once per run; start each test from a fresh answer
        runCatching {
            Class
                .forName("com.github.damontecres.wholphin.ui.touch.PhoneFitKt")
                .getDeclaredField("isTvCached")
                .apply { isAccessible = true }
                .set(null, null)
        }
        lookBefore = GlowfinTheme.look
        GlowfinTheme.look = CalmLook
    }

    @After
    fun putLookBack() {
        lookBefore?.let { GlowfinTheme.look = it }
    }

    @Test
    fun `an overview of only words scrolls to its end and back`() {
        page { Lines(0 until LINES) }
        walk(links = emptyList())
    }

    @Test
    fun `words between and after links are never jumped past`() {
        page {
            Lines(0 until 16)
            Link("link-1")
            Lines(16 until LINES)
            Link("link-2")
            Lines(LINES until LINES + 12)
        }
        walk(links = listOf("link-1", "link-2"), lines = LINES + 12)
    }

    /** The same words on a movie's or show's own page */
    @Test
    fun `About on a movie or show page scrolls to its end and back`() {
        page(rows = true) {
            Lines(0 until 16)
            Link("link-1")
            Lines(16 until LINES)
        }
        walk(links = listOf("link-1"), tab = "About")
    }

    @Test
    fun `an overview that fits stays put`() {
        page {
            Link("link-1")
            Lines(0 until 3)
        }
        press(Key.DirectionDown)
        press(Key.DirectionDown)
        assertEquals("link-1", focused())
        press(Key.DirectionDown)
        assertTrue(shows(0))
        press(Key.DirectionUp)
        assertEquals("Overview", focused())
    }

    @Test
    fun `a jump past unseen words becomes one step`() {
        // In view already
        assertEquals(0, scrollTowards(top = 10, bottom = 50, now = 0, view = 200, step = 150))
        // Just below: all the way to it
        assertEquals(60, scrollTowards(top = 220, bottom = 260, now = 0, view = 200, step = 150))
        // Far below and far above: one step
        assertEquals(150, scrollTowards(top = 900, bottom = 940, now = 0, view = 200, step = 150))
        assertEquals(750, scrollTowards(top = 10, bottom = 50, now = 900, view = 200, step = 150))
        // Not moved there by the arrows: straight to it
        assertEquals(740, scrollTowards(top = 900, bottom = 940, now = 0, view = 200, step = Int.MAX_VALUE))
    }

    private fun page(
        rows: Boolean = false,
        content: @Composable () -> Unit,
    ) {
        rule.setContent {
            CompositionLocalProvider(LocalImageUrlService provides mockk(relaxed = true)) {
                TitlePage(
                    title = "A title",
                    accent = BenflixColors.Movies,
                    picture = TitlePicture.Wide(null),
                    info = "2026",
                    buttons = listOf(TitleButton("Ask for it", BenflixIcon.REQUESTS, {})),
                    tabs =
                        listOf(
                            TitleTab(if (rows) "About" else "Overview", info = rows) { Column { content() } },
                            TitleTab("Cast") { Text("Cast") },
                        ),
                    rows = rows,
                )
            }
        }
        rule.waitForIdle()
        rule.mainClock.advanceTimeBy(1_000)
        rule.waitForIdle()
    }

    /** From the button to the tabs, down through everything, and back up to the tabs */
    private fun walk(
        links: List<String>,
        lines: Int = LINES,
        tab: String = "Overview",
    ) {
        press(Key.DirectionDown)
        assertEquals(tab, focused())
        val seen = mutableSetOf<Int>()
        val lit = mutableListOf<String>()

        fun look() {
            (0 until lines).filterTo(seen) { shows(it) }
            focused()?.takeIf { it in links && it !in lit }?.let { lit += it }
        }
        look()
        repeat(PRESSES) {
            press(Key.DirectionDown)
            look()
        }
        assertEquals("lines never seen going down", emptyList<Int>(), (0 until lines).filter { it !in seen })
        assertEquals("links in order", links, lit)
        assertTrue("the last line stays in view at the end", shows(lines - 1))
        seen.clear()
        look()
        var back = 0
        while (focused() != tab && back++ < PRESSES) {
            press(Key.DirectionUp)
            look()
        }
        assertEquals("Up comes back to the tab", tab, focused())
        assertEquals("lines never seen going up", emptyList<Int>(), (0 until lines).filter { it !in seen })
        assertTrue("the first line is back", shows(0))
    }

    private fun press(key: Key) {
        rule.onRoot().performKeyInput { pressKey(key) }
        rule.waitForIdle()
        rule.mainClock.advanceTimeBy(1_000)
        rule.waitForIdle()
    }

    /** The whole line is inside the part you can see */
    private fun shows(line: Int): Boolean {
        val node = rule.onNodeWithTag("line-$line").fetchSemanticsNode()
        return node.boundsInRoot.height >= node.size.height - 1 && node.size.height > 0
    }

    private fun focused(): String? {
        val node = rule.onAllNodes(isFocused(), useUnmergedTree = false).fetchSemanticsNodes().lastOrNull() ?: return null
        return node.config.getOrNull(SemanticsProperties.TestTag)
            ?: node.config.getOrNull(SemanticsProperties.Text)?.joinToString(" ") { it.text }
    }

    private companion object {
        const val LINES = 60
        const val PRESSES = 30
    }
}

@Composable
private fun Lines(range: IntRange) {
    range.forEach { Text("Line $it", Modifier.height(20.dp).testTag("line-$it")) }
}

@Composable
private fun Link(tag: String) {
    Spacer(Modifier.height(4.dp))
    Box(Modifier.size(120.dp, 24.dp).testTag(tag).focusable())
}
