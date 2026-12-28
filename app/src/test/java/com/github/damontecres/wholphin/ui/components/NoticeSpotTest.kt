package com.github.damontecres.wholphin.ui.components

import android.app.Application
import android.view.View
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.unit.dp
import com.github.damontecres.wholphin.ui.components.NoticeSpot.Button
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** Notes never sit on a button (Ben 2026-12-28) */
@Config(application = Application::class, sdk = [34], qualifiers = "w960dp-h540dp-land-television-xhdpi")
@RunWith(RobolectricTestRunner::class)
class NoticeSpotTest {
    @get:Rule
    val rule = createComposeRule()

    private val pill = Rect(300f, 460f, 660f, 500f)

    private fun up(vararg buttons: Button) = NoticeSpot.shift(pill, buttons.toList(), 540f, 10f, up = true)

    @Test
    fun staysPutWhenNothingIsThere() {
        assertEquals(0f, up(), 0f)
        assertEquals("a button to the side", 0f, up(Button(Rect(0f, 460f, 200f, 500f))), 0f)
    }

    @Test
    fun goesAboveARowOfButtons() {
        assertEquals(-60f, up(Button(Rect(320f, 450f, 370f, 500f)), Button(Rect(400f, 450f, 450f, 500f))), 0f)
    }

    @Test
    fun onAPageFullOfButtonsItLeavesTheOneUnderTheRemote() {
        val rows = (0..9).map { Button(Rect(0f, it * 54f, 960f, it * 54f + 50f), if (it == 8) 100 else 1) }
        val moved = pill.translate(0f, up(*rows.toTypedArray()))
        assertFalse(moved.overlaps(rows[8].area))
    }

    @Test
    fun aCardGoesDown() {
        val card = Rect(560f, 76f, 930f, 146f)
        val pills = listOf(Button(Rect(700f, 52f, 930f, 90f)), Button(Rect(700f, 100f, 930f, 138f)))
        assertEquals(148f - 76f, NoticeSpot.shift(card, pills, 540f, 10f, up = false), 0f)
    }

    @Test
    fun theRealPillStaysOffThePlayersButtons() {
        lateinit var view: View
        rule.setContent {
            view = LocalView.current
            Box(Modifier.fillMaxSize().clickable {}) {
                Row(Modifier.align(Alignment.BottomCenter).padding(bottom = 24.dp).testTag("bar")) {
                    repeat(6) { Box(Modifier.size(56.dp).clickable {}) }
                }
                BenflixNoticeLayer(null)
            }
        }
        rule.runOnIdle { assertEquals(6, NoticeSpot.buttonsOn(view, 400f).size) }
        BenflixNotices.pill("Skipped a song")
        rule.waitForIdle()
        rule.mainClock.advanceTimeBy(1_000)
        val words = rule.onNodeWithText("Skipped a song", useUnmergedTree = true).getUnclippedBoundsInRoot()
        val bar = rule.onNodeWithTag("bar", useUnmergedTree = true).getUnclippedBoundsInRoot()
        assertTrue("pill $words, buttons $bar", words.bottom < bar.top)
    }

    @Test
    fun okIsThePagesAgainOnceTheRemoteMoves() {
        BenflixNotices.showing = BenflixNotices.Card("a", "A", "", onOpen = {})
        assertFalse("just came up", BenflixNotices.wantsOk())
        android.os.SystemClock.sleep(1_000)
        assertTrue(BenflixNotices.wantsOk())
        BenflixNotices.remoteMoved()
        assertFalse(BenflixNotices.wantsOk())
        BenflixNotices.showing = null
    }
}
