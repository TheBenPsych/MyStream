package com.github.damontecres.wholphin.ui.main

import android.app.Application
import android.content.pm.PackageManager
import android.view.KeyEvent
import androidx.compose.foundation.focusable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.assertIsFocused
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.unit.dp
import androidx.test.core.app.ApplicationProvider
import com.github.damontecres.wholphin.data.model.BaseItem
import com.github.damontecres.wholphin.services.ImageUrlService
import com.github.damontecres.wholphin.ui.LocalImageUrlService
import com.github.damontecres.wholphin.ui.util.LastRemoteKey
import io.mockk.mockk
import org.jellyfin.sdk.model.api.BaseItemDto
import org.jellyfin.sdk.model.api.BaseItemKind
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import java.util.UUID

/**
 * Ben 2026-12-28: "you have to wait to move because it will load late and throw you back to a spot". Once you have
 * opened the page behind your picture, rows that arrive leave the remote where it is.
 */
@Config(application = Application::class, sdk = [34], qualifiers = "w960dp-h540dp-land-television-xhdpi")
@RunWith(RobolectricTestRunner::class)
class RowsArriveLateTest {
    @get:Rule
    val rule = createComposeRule()

    private var rows by mutableStateOf<List<HubRow>>(emptyList())
    private val second = FocusRequester()

    @Before
    fun pretendTv() {
        val app: Application = ApplicationProvider.getApplicationContext()
        shadowOf(app.packageManager).setSystemFeature(PackageManager.FEATURE_LEANBACK, true)
    }

    private fun row(name: String) =
        HubRow(name, List(3) { BaseItem(BaseItemDto(id = UUID.randomUUID(), type = BaseItemKind.MOVIE, name = "$name $it")) })

    private fun open() {
        rule.setContent {
            CompositionLocalProvider(LocalImageUrlService provides mockk<ImageUrlService>(relaxed = true)) {
                HubRows(
                    rows = rows,
                    onClickItem = {},
                    modifier = Modifier.fillMaxSize(),
                    header = {
                        Row {
                            Box(Modifier.size(90.dp, 40.dp).testTag("history").focusable())
                            Box(
                                Modifier
                                    .size(90.dp, 40.dp)
                                    .focusRequester(second)
                                    .testTag("year")
                                    .focusable(),
                            )
                        }
                    },
                    whenEmpty = { Box(Modifier.size(100.dp)) },
                )
            }
        }
        rule.waitForIdle()
        rule.runOnIdle { second.requestFocus() }
    }

    private fun arrive(vararg names: String) {
        rule.runOnIdle { rows = names.map(::row) }
        rule.waitForIdle()
        rule.mainClock.advanceTimeBy(500)
        rule.waitForIdle()
    }

    @Test
    fun `rows that arrive after you moved leave the remote alone`() {
        open()
        rule.runOnIdle {
            android.os.SystemClock.sleep(50)
            LastRemoteKey.onKey(KeyEvent(KeyEvent.ACTION_DOWN, KeyEvent.KEYCODE_DPAD_RIGHT))
        }
        arrive("My List")
        rule.onNodeWithTag("year").assertIsFocused()
        arrive("My List", "You liked")
        rule.onNodeWithTag("year").assertIsFocused()
    }

    /** Ben 2026-12-28: "starts in Watch History and then after a few seconds jumps to the first card in My List" */
    @Test
    fun `before you press anything the remote stays on the buttons too`() {
        open()
        arrive("My List")
        rule.onNodeWithTag("year").assertIsFocused()
        arrive("My List", "You liked")
        rule.onNodeWithTag("year").assertIsFocused()
    }
}
