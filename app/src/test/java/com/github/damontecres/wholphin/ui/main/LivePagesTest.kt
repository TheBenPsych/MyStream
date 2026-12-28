package com.github.damontecres.wholphin.ui.main

import android.app.Application
import android.content.pm.PackageManager
import android.graphics.Bitmap
import androidx.activity.ComponentActivity
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.isFocused
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performKeyInput
import androidx.compose.ui.test.pressKey
import androidx.compose.ui.unit.dp
import androidx.test.core.app.ApplicationProvider
import com.github.damontecres.wholphin.data.model.BaseItem
import com.github.damontecres.wholphin.services.ChannelProgram
import com.github.damontecres.wholphin.services.ChannelSchedule
import com.github.damontecres.wholphin.services.LiveChannel
import com.github.damontecres.wholphin.services.LiveRows
import com.github.damontecres.wholphin.ui.LocalImageUrlService
import com.github.damontecres.wholphin.ui.door.DOOR_HOME
import com.github.damontecres.wholphin.ui.door.DoorFrameState
import com.github.damontecres.wholphin.ui.nav.LocalTopBarOverlap
import com.github.damontecres.wholphin.ui.theme.BenflixColors
import com.github.damontecres.wholphin.ui.theme.BenflixDoor
import com.github.damontecres.wholphin.ui.theme.CalmLook
import com.github.damontecres.wholphin.ui.theme.GlowfinTheme
import com.github.damontecres.wholphin.ui.theme.ThemeLook
import io.mockk.mockk
import org.jellyfin.sdk.model.api.BaseItemDto
import org.jellyfin.sdk.model.api.BaseItemKind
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
import org.robolectric.annotation.GraphicsMode
import java.io.File
import java.util.UUID

/**
 * Live TV's three pages at the TCL's size (Ben 2026-12-28), walked with the remote: it lands on the first card, Right in
 * the guide goes on to later shows while what's on now stays, and Back goes up, then to On now. With LIVE_PICTURES set to
 * a folder it also saves what each page looks like there.
 */
@OptIn(ExperimentalTestApi::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(application = Application::class, sdk = [34], qualifiers = "w960dp-h540dp-land-television-xhdpi")
@RunWith(RobolectricTestRunner::class)
class LivePagesTest {
    @get:Rule
    val rule = createAndroidComposeRule<ComponentActivity>()

    private var lookBefore: ThemeLook? = null
    private val frame = DoorFrameState(BenflixDoor.LIVE_TV, DOOR_HOME, jumps = false)
    private val popups = LivePopups()
    private val place = LivePlace()
    private var watched by mutableStateOf<String?>(null)
    private val now = System.currentTimeMillis()

    @Before
    fun pretendTv() {
        val app: Application = ApplicationProvider.getApplicationContext()
        shadowOf(app.packageManager).setSystemFeature(PackageManager.FEATURE_LEANBACK, true)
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
    fun `on now lands on a card, goes along and down, and OK watches`() {
        open(DOOR_HOME)
        assertTrue(focused(), focused().contains("Copper Country"))
        picture("on-now")
        press(Key.DirectionRight)
        assertTrue(focused(), focused().contains("The Quiet Coast"))
        press(Key.DirectionDown)
        assertTrue(focused(), focused().contains("City Desk"))
        picture("on-now-news")
        press(Key.DirectionCenter)
        assertEquals("City Desk", watched)
    }

    @Test
    fun `the guide moves every channel on to later shows and back`() {
        open(LIVE_GUIDE)
        assertTrue(focused(), focused().contains("Evening Report"))
        picture("guide")
        press(Key.DirectionRight)
        assertTrue(focused(), focused().contains("Late Headlines"))
        press(Key.DirectionRight)
        assertTrue(focused(), focused().contains("Night Desk"))
        press(Key.DirectionRight)
        assertTrue(focused(), focused().contains("Early Words"))
        picture("guide-later")
        // The last one the guide has: Right stays, and Down keeps the column
        press(Key.DirectionRight)
        assertTrue(focused(), focused().contains("Early Words"))
        press(Key.DirectionDown)
        assertTrue(focused(), focused().contains("Not in the guide yet"))
        press(Key.DirectionUp)
        repeat(3) { press(Key.DirectionLeft) }
        assertTrue(focused(), focused().contains("Evening Report"))
        // Down past the fourth channel, and Back goes up again before it leaves the guide
        repeat(5) { press(Key.DirectionDown) }
        assertTrue(focused(), focused().contains("Station Nine"))
        picture("guide-down")
        back()
        assertEquals(LIVE_GUIDE, frame.section)
        assertTrue(focused(), focused().contains("Evening Report"))
        back()
        assertEquals(DOOR_HOME, frame.section)
        assertTrue(focused(), focused().contains("Copper Country"))
    }

    @Test
    fun `a type opens the guide there and Back returns`() {
        open(LIVE_ALL)
        assertTrue(focused(), focused().contains("News"))
        press(Key.DirectionRight)
        assertTrue(focused(), focused().contains("Movies"))
        picture("all-channels")
        press(Key.DirectionCenter)
        assertEquals(LIVE_GUIDE, frame.section)
        assertTrue(focused(), focused().contains("Copper Country"))
        back()
        assertEquals(LIVE_ALL, frame.section)
        assertTrue(focused(), focused().contains("Movies"))
    }

    private fun open(section: String) {
        frame.section = section
        val channels = channels()
        val lines = guideChannels(channels, channels, emptyList())
        rule.setContent {
            CompositionLocalProvider(LocalImageUrlService provides mockk(relaxed = true), LocalTopBarOverlap provides 62.dp) {
                Box(Modifier.fillMaxSize().background(BenflixColors.Tray).padding(start = 60.dp)) {
                    key(frame.section) {
                        when (frame.section) {
                            LIVE_GUIDE -> {
                                LiveGuide(lines, emptyMap(), {}, frame, now, popups, place) { watched = it.title }
                            }

                            LIVE_ALL -> {
                                LiveAllChannels(channels, frame, place, wide = true, onType = { type ->
                                    place.from = LIVE_ALL
                                    place.channel = lines.first { it.section == type }.key
                                    place.go(frame, LIVE_GUIDE)
                                }, onEdit = {})
                            }

                            else -> {
                                val rows = remember { LiveRows.build(channels, emptyMap(), emptyMap(), now) }
                                LiveOnNow(
                                    rows,
                                    now,
                                    frame,
                                    popups,
                                    place,
                                    wide = true,
                                    onWatch = { watched = it.schedule.title },
                                    onMore = {},
                                )
                            }
                        }
                    }
                }
            }
        }
        settle()
    }

    private fun settle() {
        rule.mainClock.advanceTimeBy(1_500)
        rule.waitForIdle()
        // (a page that first scrolls to its spot takes the remote a moment later)
        repeat(4) {
            if (focused() != "nothing") return
            rule.mainClock.advanceTimeBy(500)
            rule.waitForIdle()
        }
    }

    private fun press(key: Key) {
        rule.onRoot().performKeyInput { pressKey(key) }
        settle()
    }

    private fun back() {
        rule.runOnUiThread { rule.activity.onBackPressedDispatcher.onBackPressed() }
        settle()
    }

    /** The words on whatever the remote is on */
    private fun focused(): String =
        rule
            .onAllNodes(isFocused(), useUnmergedTree = false)
            .fetchSemanticsNodes()
            .lastOrNull()
            ?.config
            ?.getOrNull(SemanticsProperties.Text)
            ?.joinToString(" ")
            ?: "nothing"

    private fun picture(name: String) {
        val folder = System.getenv("LIVE_PICTURES") ?: return
        val shot = rule.onRoot().captureToImage().asAndroidBitmap()
        File(folder, "$name.png").outputStream().use { shot.compress(Bitmap.CompressFormat.PNG, 100, it) }
    }

    private fun channels() =
        listOf(
            channel(
                101,
                "World News",
                "News",
                show("Evening Report", -10, 50),
                show("Late Headlines", 50, 80),
                show("Night Desk", 80, 110),
                show("Early Words", 110, 140),
            ),
            channel(102, "City Desk", "News", show("Seven Thirty", -20, 6)),
            channel(301, "Western Trail", "Movies", show("Copper Country", -4, 108), show("Dry Creek", 108, 200)),
            channel(302, "Cinema Classics", "Movies", show("Salt Road", -60, 15), show("The Quiet Coast", 15, 130)),
            channel(501, "Night Ferry", "Drama & Crime", show("Night Ferry", -20, 25)),
            channel(1801, "Signal TV", "Sci-Fi & Anime", show("Station Nine: The Long Way Round to the Other Side", -20, 25)),
            channel(2801, "Fireplace", "Relax & Scenery"),
        )

    private fun show(
        name: String,
        from: Int,
        to: Int,
    ) = ChannelProgram(
        BaseItem(
            BaseItemDto(
                id = UUID.randomUUID(),
                type = BaseItemKind.LIVE_TV_PROGRAM,
                name = name,
                overview = "A guest checks in under a name that belongs to someone who left twenty years ago.",
                imageTags = emptyMap(),
            ),
        ),
        now + from * 60_000L,
        now + to * 60_000L,
    )

    private fun channel(
        number: Int,
        name: String,
        type: String,
        vararg shows: ChannelProgram,
    ): ChannelSchedule {
        val item = BaseItem(BaseItemDto(id = UUID.randomUUID(), type = BaseItemKind.TV_CHANNEL, name = name))
        val programs = shows.toList().ifEmpty { listOf(ChannelProgram(item, 0L, Long.MAX_VALUE, noGuide = true)) }
        return ChannelSchedule(number, programs, LiveChannel(item.id, name, item), type)
    }
}
