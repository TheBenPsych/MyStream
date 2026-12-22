package com.github.damontecres.wholphin.ui.nav

import android.app.Application
import android.content.pm.PackageManager
import androidx.compose.foundation.background
import androidx.compose.foundation.focusGroup
import androidx.compose.foundation.focusable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.focusRestorer
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsNode
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.isFocused
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performKeyInput
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.test.pressKey
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.test.core.app.ApplicationProvider
import androidx.tv.material3.Text
import com.github.damontecres.wholphin.ui.components.TabDetails
import com.github.damontecres.wholphin.ui.components.TabbedPage
import com.github.damontecres.wholphin.ui.detail.title.CalmTabLine
import com.github.damontecres.wholphin.ui.detail.title.TitleTab
import com.github.damontecres.wholphin.ui.discover.RequestsTvLayout
import com.github.damontecres.wholphin.ui.door.DOOR_HOME
import com.github.damontecres.wholphin.ui.door.DoorFrame
import com.github.damontecres.wholphin.ui.door.DoorFrameState
import com.github.damontecres.wholphin.ui.door.doorSections
import com.github.damontecres.wholphin.ui.theme.BenflixDoor
import com.github.damontecres.wholphin.ui.theme.CalmLook
import com.github.damontecres.wholphin.ui.theme.GlowfinTheme
import com.github.damontecres.wholphin.ui.theme.SlateLook
import com.github.damontecres.wholphin.ui.theme.ThemeLook
import com.github.damontecres.wholphin.ui.util.StringStringProvider
import org.junit.After
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config

/**
 * The tab bar robot (Ben 2026-12-04: "we need a permanent fix" for getting stuck on tabs and small sub-tab buttons).
 *
 * At the TCL's real size (960x540) it draws every kind of tab bar Glowfin has (the real tab bar pieces, over a
 * page shaped like the real ones: art and rows from the top of the screen, behind the tabs), puts the remote on
 * every tab and every small sub-tab button in turn, and presses Down. The remote has to land on a poster within two
 * presses (one for the small line under the tabs, one more for the page). Then Up has to bring it back to the tabs.
 * If any tab or sub-tab gets stuck, the build fails and names it.
 *
 * Each bar is tried over two page shapes: rows in their own box under the top area (Home, Movies, Requests), and the
 * whole page as one box that starts at the top of the screen (the shape that used to trap the remote).
 */
@OptIn(ExperimentalTestApi::class)
@Config(application = Application::class, sdk = [34], qualifiers = "w960dp-h540dp-land-television-xhdpi")
@RunWith(RobolectricTestRunner::class)
class TabBarDownRobotTest {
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
    }

    @After
    fun putLookBack() {
        lookBefore?.let { GlowfinTheme.look = it }
    }

    // ---------- the bars ----------

    @Test
    fun moviesShowsAnimeMusicBooksLiveTvTabs_calm() = doorTabs(CalmLook, wholePageOneBox = false)

    @Test
    fun moviesShowsAnimeMusicBooksLiveTvTabs_pageFromTop() = doorTabs(CalmLook, wholePageOneBox = true)

    @Test
    fun moviesShowsAnimeMusicBooksLiveTvTabs_otherTheme() = doorTabs(SlateLook, wholePageOneBox = true)

    @Test
    fun filtersInsideAll_calm() = allFilters(CalmLook)

    @Test
    fun requestsTabsAndSearchLine_calm() = requests(CalmLook, wholePageOneBox = false)

    @Test
    fun requestsTabsAndSearchLine_pageFromTop() = requests(CalmLook, wholePageOneBox = true)

    @Test
    fun requestsPills_otherTheme() = requests(SlateLook, wholePageOneBox = true)

    /** The app frame as it was before the tab bar rule (the page wasn't one focus group): Requests must hold up anyway */
    @Test
    fun requestsTabsAndSearchLine_oldFrame() = requests(CalmLook, wholePageOneBox = false, oldFrame = true)

    @Test
    fun titlePageTabs() {
        GlowfinTheme.look = CalmLook
        walk("Title page tabs") {
            val body = remember { FocusRequester() }
            val selected = remember { FocusRequester() }
            var tab by remember { mutableIntStateOf(0) }
            val tabs = listOf("Episodes", "More like this", "Cast", "Watch order").map { TitleTab(it) {} }
            Box(Modifier.fillMaxSize()) {
                Box(Modifier.fillMaxSize().background(Color.DarkGray))
                Row(Modifier.padding(start = 16.dp, top = 150.dp)) {
                    FakeButton("button-play", 120, 40)
                    FakeButton("button-list", 40, 40)
                }
                CalmTabLine(
                    tabs = tabs,
                    tab = tab,
                    onTab = { tab = it },
                    wide = true,
                    selected = selected,
                    modifier = Modifier.padding(start = 2.dp, end = 16.dp, top = 260.dp),
                    down = body,
                )
                Box(Modifier.padding(top = 300.dp).fillMaxSize().focusRequester(body)) {
                    FakeRows(rows = 1, tagPrefix = "poster-tab$tab")
                }
            }
        }
    }

    @Test
    fun olderTabbedPages() {
        GlowfinTheme.look = CalmLook
        walk("Library folder tabs") {
            var selected by remember { mutableIntStateOf(0) }
            val tabs = remember { List(4) { TabDetails(StringStringProvider("Tab $it")) } }
            TabbedPage(
                selectedTabIndex = selected,
                tabs = tabs,
                updateSelectedTabIndex = { selected = it },
                isShowClock = true,
                modifier = Modifier.fillMaxSize(),
            ) { _, details ->
                Box(Modifier.fillMaxSize().focusRequester(details.contentFocusRequester)) {
                    FakeRows(rows = 2, tagPrefix = "poster")
                }
            }
        }
    }

    private fun doorTabs(
        look: ThemeLook,
        wholePageOneBox: Boolean,
    ) {
        GlowfinTheme.look = look
        walk("Movies/Shows/Anime tabs (${if (wholePageOneBox) "page from the top" else "rows in a box"})") {
            val state = remember { DoorFrameState(BenflixDoor.MOVIES, DOOR_HOME, jumps = false) }
            val sections = remember { doorSections(BenflixDoor.MOVIES, easy = false) }
            DoorFrame(state, sections, tabs = true, tabsInHeader = true) { inner ->
                FakeRowsPage(inner, top = LocalTopBarOverlap.current, wholePageOneBox = wholePageOneBox)
            }
        }
    }

    /** New UI 4: inside All the line of filters sits between the tabs and the page, and Down and Up pass through it */
    private fun allFilters(look: ThemeLook) {
        GlowfinTheme.look = look
        walk("Movies filters inside All") {
            val state = remember { DoorFrameState(BenflixDoor.MOVIES, "all", jumps = false) }
            val sections = remember { doorSections(BenflixDoor.MOVIES, easy = false) }
            DoorFrame(state, sections, tabs = true, tabsInHeader = true) { inner ->
                FakeRowsPage(inner, top = LocalTopBarOverlap.current, wholePageOneBox = false)
            }
        }
    }

    private fun requests(
        look: ThemeLook,
        wholePageOneBox: Boolean,
        oldFrame: Boolean = false,
    ) {
        GlowfinTheme.look = look
        walk("Requests tabs (${if (wholePageOneBox) "page from the top" else "rows in a box"})", oldFrame) {
            var selected by remember { mutableIntStateOf(2) }
            val page = remember { FocusRequester() }
            RequestsTvLayout(
                tabs = listOf("Movies", "Shows", "Anime", "Music", "Books", "Manga", "Manage"),
                selected = selected,
                onTab = { selected = it },
                showSearch = true,
                showFilters = true,
                waitingCount = 2,
                onWaiting = {},
                page = page,
            ) { top -> FakeRowsPage(Modifier, top = top, wholePageOneBox = wholePageOneBox) }
        }
    }

    // ---------- the walk ----------

    /**
     * Draws [page] inside a stand-in for the app's frame (side menu on the left, the header over the page), then
     * tries Down and Up from every tab and sub-tab button.
     */
    private fun walk(
        name: String,
        oldFrame: Boolean = false,
        page: @Composable () -> Unit,
    ) {
        rule.setContent { AppFrame(oldFrame, page) }
        rule.waitForIdle()
        val buttons = barButtons()
        assertTrue("$name: found no tabs to try", buttons.isNotEmpty())
        val stuck = mutableListOf<String>()
        for (button in buttons) {
            val label = nameOf(button)
            rule
                .onAllNodes(SemanticsMatcher("node ${button.id}") { it.id == button.id }, useUnmergedTree = true)[0]
                .performSemanticsAction(SemanticsActions.RequestFocus)
            rule.waitForIdle()
            if (focused()?.id != button.id) continue // (a tab that opens on focus can move things; skip it)
            // Down: onto a poster within two presses
            var landed: SemanticsNode? = null
            repeat(2) {
                if (landed == null) {
                    press(Key.DirectionDown)
                    val now = focused()
                    if (now != null && isPoster(now)) landed = now
                    if (now == null || isRail(now)) return@repeat
                }
            }
            if (landed == null) {
                stuck += "Down from \"$label\" got stuck (remote on ${focused()?.let { nameOf(it) } ?: "nothing"})"
                continue
            }
            // Up: back to the tabs within two presses (never the side menu, never nothing)
            var back = false
            repeat(3) {
                if (!back) {
                    press(Key.DirectionUp)
                    val now = focused()
                    if (now != null && !isPoster(now) && !isRail(now)) back = true
                }
            }
            if (!back) stuck += "Up from the row under \"$label\" didn't come back to the tabs"
        }
        assertTrue("$name:\n" + stuck.joinToString("\n"), stuck.isEmpty())
    }

    private fun press(key: Key) {
        rule.onRoot().performKeyInput { pressKey(key) }
        rule.waitForIdle()
        rule.mainClock.advanceTimeBy(600)
        rule.waitForIdle()
    }

    private fun allNodes(): List<SemanticsNode> =
        rule
            .onAllNodes(SemanticsMatcher("anything") { true }, useUnmergedTree = true)
            .fetchSemanticsNodes()

    /** Everything the remote can land on that isn't a poster, the side menu or the stand-in buttons */
    private fun barButtons(): List<SemanticsNode> =
        allNodes()
            .filter { SemanticsActions.RequestFocus in it.config }
            .filter { !isPoster(it) && !isRail(it) && tagOf(it)?.startsWith("button-") != true }
            .filter { it.boundsInRoot.width > 0 && it.boundsInRoot.right <= RIGHT_EDGE_PX }

    private fun focused(): SemanticsNode? =
        rule
            .onAllNodes(isFocused(), useUnmergedTree = true)
            .fetchSemanticsNodes()
            .lastOrNull()

    private fun tagOf(node: SemanticsNode): String? = node.config.getOrNull(SemanticsProperties.TestTag)

    private fun isPoster(node: SemanticsNode) = tagOf(node)?.startsWith("poster") == true

    private fun isRail(node: SemanticsNode) = tagOf(node)?.startsWith("rail") == true

    private fun nameOf(node: SemanticsNode): String {
        tagOf(node)?.let { return it }
        val words = mutableListOf<String>()

        fun collect(n: SemanticsNode) {
            n.config.getOrNull(SemanticsProperties.Text)?.forEach { words += it.text }
            n.children.forEach(::collect)
        }
        collect(node)
        return words.joinToString(" ").ifBlank { "a button at ${node.boundsInRoot}" }
    }

    private companion object {
        /** 960dp at xhdpi */
        const val RIGHT_EDGE_PX = 960f * 2f
    }
}

// ---------- stand-ins for the app's frame and its pages ----------

/**
 * The app's frame on TV (like NavDrawer): the side menu, then the page with the header (clock row) laid over its top.
 * The page is one focus group that remembers where you were; [oldFrame] leaves the group out, as it was before.
 */
@Composable
private fun AppFrame(
    oldFrame: Boolean,
    page: @Composable () -> Unit,
) {
    Row(Modifier.fillMaxSize()) {
        Column(Modifier.width(56.dp).fillMaxHeight().focusGroup()) {
            repeat(4) { FakeButton("rail-$it", 40, 40) }
        }
        Box(
            Modifier
                .weight(1f)
                .fillMaxHeight()
                .focusRestorer()
                .then(if (oldFrame) Modifier else Modifier.focusGroup()),
        ) {
            CompositionLocalProvider(LocalTopBarOverlap provides 68.dp) {
                Box(Modifier.fillMaxSize()) {
                    page()
                    // The header's row (clock), a focus group laid over the top of every page like the real one
                    Row(
                        Modifier
                            .fillMaxWidth()
                            .padding(start = 16.dp, top = 18.dp, end = 48.dp, bottom = 6.dp)
                            .height(44.dp)
                            .focusGroup(),
                    ) {}
                }
            }
        }
    }
}

/**
 * A browsing page like Home, Movies or Requests: art over the whole screen, a top area describing the poster, then
 * rows. [wholePageOneBox] makes the whole page one box from the top of the screen.
 */
@Composable
private fun FakeRowsPage(
    modifier: Modifier,
    top: Dp,
    wholePageOneBox: Boolean,
) {
    BoxWithConstraints(modifier.fillMaxSize().then(if (wholePageOneBox) Modifier.focusGroup() else Modifier)) {
        Box(Modifier.fillMaxSize().background(Color.DarkGray))
        val topHeight = (maxHeight * .52f).coerceIn(top + 116.dp, (maxHeight - 236.dp).coerceAtLeast(top + 116.dp))
        Column(Modifier.fillMaxSize()) {
            Box(Modifier.fillMaxWidth().height(topHeight)) { Text("The poster you're on", Modifier.padding(start = 16.dp, top = top)) }
            Box(Modifier.fillMaxWidth().weight(1f)) { FakeRows(rows = 6, tagPrefix = "poster") }
        }
    }
}

@Composable
private fun FakeRows(
    rows: Int,
    tagPrefix: String,
) {
    LazyColumn(verticalArrangement = Arrangement.spacedBy(18.dp), modifier = Modifier.fillMaxSize()) {
        items(rows) { r ->
            val first = remember { FocusRequester() }
            Column {
                Text("Row $r", Modifier.padding(start = 16.dp, bottom = 8.dp))
                LazyRow(
                    contentPadding = PaddingValues(horizontal = 16.dp),
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                    modifier = Modifier.focusRestorer(first),
                ) {
                    items(10) { i ->
                        FakeButton(
                            "$tagPrefix-$r-$i",
                            120,
                            180,
                            if (i == 0) Modifier.focusRequester(first) else Modifier,
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun FakeButton(
    tag: String,
    width: Int,
    height: Int,
    modifier: Modifier = Modifier,
) {
    Box(
        modifier
            .padding(4.dp)
            .size(width.dp, height.dp)
            .testTag(tag)
            .focusable(),
    )
}
