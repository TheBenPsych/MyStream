package com.github.damontecres.wholphin.ui.nav

import android.app.Application
import android.content.pm.PackageManager
import android.view.KeyEvent
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.focusGroup
import androidx.compose.foundation.focusable
import androidx.compose.foundation.gestures.LocalBringIntoViewSpec
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.layout.LazyLayoutCacheWindow
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.focusRestorer
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performKeyInput
import androidx.compose.ui.unit.dp
import androidx.test.core.app.ApplicationProvider
import androidx.tv.material3.Text
import com.github.damontecres.wholphin.ui.util.LastRemoteKey
import com.github.damontecres.wholphin.ui.util.LazyColumn
import com.github.damontecres.wholphin.ui.util.ScrollToTopBringIntoViewSpec
import com.github.damontecres.wholphin.ui.util.scrollAsOneBlock
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config

/** Ben 2026-12-28: holding Up from far down has to pass every row, never skip to the tabs at the top. */
@OptIn(ExperimentalTestApi::class, ExperimentalFoundationApi::class)
@Config(application = Application::class, sdk = [34], qualifiers = "w960dp-h540dp-land-television-xhdpi")
@RunWith(RobolectricTestRunner::class)
class HoldUpRobotTest {
    @get:Rule
    val rule = createComposeRule()

    private val walked = mutableListOf<Int>()
    private val start = FocusRequester()

    @Before
    fun pretendTv() {
        val app: Application = ApplicationProvider.getApplicationContext()
        shadowOf(app.packageManager).setSystemFeature(PackageManager.FEATURE_LEANBACK, true)
    }

    @Test fun fast16() = hold(16, 260, 0)

    @Test fun pace90() = hold(96, 260, 0)

    @Test fun shortRows() = hold(96, 150, 0)

    @Test fun busyFrames() = hold(16, 260, 3)

    @Test fun gapRows() = hold(96, 260, 0, gaps = true)

    @Test fun noCache() = hold(16, 260, 0, cache = false)

    private fun hold(
        everyMs: Long,
        rowHeight: Int,
        presses: Int,
        gaps: Boolean = false,
        cache: Boolean = true,
    ) {
        rule.setContent { Page(rowHeight, gaps, cache) }
        rule.waitForIdle()
        rule.runOnIdle { start.requestFocus() }
        rule.waitForIdle()
        walked.clear()
        rule.mainClock.autoAdvance = false
        var n = 0
        while (n++ < 60 && walked.lastOrNull() != -1) {
            repeat(1 + presses) {
                LastRemoteKey.onKey(KeyEvent(KeyEvent.ACTION_DOWN, KeyEvent.KEYCODE_DPAD_UP))
                rule.onRoot().performKeyInput {
                    keyDown(Key.DirectionUp)
                    keyUp(Key.DirectionUp)
                }
            }
            rule.mainClock.advanceTimeBy(everyMs)
        }
        val all = (0 until ROWS - 1).filter { !gaps || it % 4 != 2 }.reversed() + -1
        assertEquals(all, walked.distinct())
    }

    @Composable
    private fun Page(
        rowHeight: Int,
        gaps: Boolean,
        cache: Boolean,
    ) {
        Box(Modifier.fillMaxSize().focusRestorer().focusGroup()) {
            Column(Modifier.fillMaxSize()) {
                Box(Modifier.fillMaxWidth().height(280.dp))
                val state =
                    if (cache) {
                        rememberLazyListState(LazyLayoutCacheWindow(2f, 1f), ROWS - 1)
                    } else {
                        rememberLazyListState(ROWS - 1)
                    }
                val usual = LocalBringIntoViewSpec.current
                CompositionLocalProvider(LocalBringIntoViewSpec provides remember { ScrollToTopBringIntoViewSpec(0f) }) {
                    LazyColumn(
                        state = state,
                        contentPadding = PaddingValues(bottom = 48.dp),
                        verticalArrangement = Arrangement.spacedBy(20.dp),
                        modifier = Modifier.fillMaxWidth().weight(1f),
                    ) {
                        items(ROWS, key = { it }) { r ->
                            CompositionLocalProvider(LocalBringIntoViewSpec provides usual) {
                                if (gaps && r % 4 == 2) Box(Modifier.height(rowHeight.dp)) else OneRow(r, rowHeight)
                            }
                        }
                    }
                }
            }
            Row(Modifier.padding(start = 16.dp, top = 18.dp).focusGroup()) {
                repeat(5) { Box(Modifier.size(90.dp, 40.dp).note(-1).focusable()) }
            }
        }
    }

    @Composable
    private fun OneRow(
        r: Int,
        height: Int,
    ) {
        val spot = rememberRowSpot(0)
        Column(
            Modifier.fillMaxWidth().scrollAsOneBlock().focusProperties {
                onEnter = { if (LastRemoteKey.upDownJustNow()) spot.land() }
            },
        ) {
            Text("Row $r")
            LazyRow(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                items(20) { i ->
                    Box(
                        Modifier
                            .rowSpot(spot, i)
                            .then(if (r == ROWS - 1 && i == 0) Modifier.focusRequester(start) else Modifier)
                            .size(128.dp, (height - 30).dp)
                            .testTag("poster-$r-$i")
                            .note(r)
                            .focusable(),
                    )
                }
            }
        }
    }

    private fun Modifier.note(row: Int) = onFocusChanged { if (it.isFocused) walked += row }

    private companion object {
        const val ROWS = 16
    }
}
