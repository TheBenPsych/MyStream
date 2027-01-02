package com.github.damontecres.wholphin.ui.fit

import android.app.Application
import android.content.pm.PackageManager
import android.graphics.Bitmap
import androidx.activity.ComponentActivity
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.LocalBringIntoViewSpec
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performKeyInput
import androidx.compose.ui.test.pressKey
import androidx.compose.ui.unit.dp
import androidx.lifecycle.HasDefaultViewModelProviderFactory
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.ViewModelStore
import androidx.lifecycle.ViewModelStoreOwner
import androidx.lifecycle.viewmodel.CreationExtras
import androidx.lifecycle.viewmodel.compose.LocalViewModelStoreOwner
import androidx.test.core.app.ApplicationProvider
import com.github.damontecres.wholphin.WholphinApplication
import com.github.damontecres.wholphin.data.model.BaseItem
import com.github.damontecres.wholphin.data.model.DiscoverItem
import com.github.damontecres.wholphin.data.model.Person
import com.github.damontecres.wholphin.data.model.SeerrAvailability
import com.github.damontecres.wholphin.data.model.SeerrItemType
import com.github.damontecres.wholphin.services.MovieCollection
import com.github.damontecres.wholphin.ui.LocalImageUrlService
import com.github.damontecres.wholphin.ui.detail.movie.MovieHeroContent
import com.github.damontecres.wholphin.ui.detail.movie.MovieState
import com.github.damontecres.wholphin.ui.detail.series.NextSeasonAskViewModel
import com.github.damontecres.wholphin.ui.detail.series.SeriesHeroContent
import com.github.damontecres.wholphin.ui.detail.series.SeriesState
import com.github.damontecres.wholphin.ui.detail.series.WatchOrderViewModel
import com.github.damontecres.wholphin.ui.detail.title.TitleReview
import com.github.damontecres.wholphin.ui.detail.title.TitleReviewsViewModel
import com.github.damontecres.wholphin.ui.nav.LocalTopBarOverlap
import com.github.damontecres.wholphin.ui.theme.BenflixColors
import com.github.damontecres.wholphin.ui.theme.CalmLook
import com.github.damontecres.wholphin.ui.theme.GlowfinTheme
import com.github.damontecres.wholphin.ui.theme.ThemeLook
import com.github.damontecres.wholphin.ui.theme.WholphinTheme
import com.github.damontecres.wholphin.ui.util.SnappyBringIntoViewSpec
import dagger.hilt.EntryPoints
import io.mockk.every
import io.mockk.mockk
import io.mockk.mockkClass
import io.mockk.mockkObject
import io.mockk.mockkStatic
import io.mockk.unmockkObject
import io.mockk.unmockkStatic
import kotlinx.coroutines.flow.MutableStateFlow
import org.jellyfin.sdk.model.api.BaseItemDto
import org.jellyfin.sdk.model.api.BaseItemKind
import org.jellyfin.sdk.model.api.PersonKind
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
import java.time.LocalDate
import java.util.UUID

/**
 * The real details pages of a movie and a show at the size of Ben's TV, with long names, every row a page can have, and
 * the remote walked through all of it. After every press no words may be cut off ([CutWords]). With WORDS_PICTURES set
 * to a folder it also saves what the page looks like there.
 */
@OptIn(ExperimentalTestApi::class, ExperimentalFoundationApi::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(application = Application::class, sdk = [34], qualifiers = "w960dp-h540dp-land-television-xhdpi")
@RunWith(RobolectricTestRunner::class)
class TitlePageWordsTest {
    @get:Rule
    val rule = createAndroidComposeRule<ComponentActivity>()

    private var lookBefore: ThemeLook? = null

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
        mockkObject(WholphinApplication.Companion)
        every { WholphinApplication.instance } returns mockk(relaxed = true)
        // (the page asks the app for its helpers: here each one is a stand-in that knows nothing)
        mockkStatic(EntryPoints::class)
        every { EntryPoints.get(any(), any<Class<Any>>()) } answers { mockkClass(secondArg<Class<Any>>().kotlin, relaxed = true) }
    }

    @After
    fun putBack() {
        unmockkStatic(EntryPoints::class)
        unmockkObject(WholphinApplication.Companion)
        lookBefore?.let { GlowfinTheme.look = it }
    }

    @Test
    fun `a movie's page never cuts words off`() {
        val movie = title(NAMES.first(), BaseItemKind.MOVIE)
        val state =
            MovieState(
                similar = covers("Alike"),
                discovered = asks(),
                directorName = "Alejandra Fernandez-Montgomery",
                fromDirector = covers("Director"),
                people = people(),
                collection =
                    MovieCollection(
                        UUID.randomUUID(),
                        "The Hunger Games Collection",
                        listOf(BaseItem(movie.data.copy(name = "Part 0"))) + covers("Part"),
                    ),
            )
        page { MovieHeroContent(movie, state, easy = false, isAdmin = false, actions = mockk(relaxed = true)) }
        walk("movie", rows = listOf("More like this", "The Hunger Games Collection", "More from Alejandra", "Ask for similar movies"))
    }

    @Test
    fun `a show's page never cuts words off`() {
        val show = title(NAMES[1], BaseItemKind.SERIES)
        val state =
            SeriesState(
                seasons = List(3) { title("Season ${it + 1}", BaseItemKind.SEASON) },
                inlineSeasonIndex = 0,
                inlineEpisodes = List(6) { title(EPISODE, BaseItemKind.EPISODE, number = it + 1) },
                similar = covers("Alike"),
                discovered = asks(),
                people = people(),
            )
        page { SeriesHeroContent(show, state, easy = false, actions = mockk(relaxed = true)) }
        walk("show", rows = listOf("More like this", "Ask for similar shows"))
    }

    @Test
    fun `long names show whole above the buttons`() {
        var movie by mutableStateOf(title(NAMES.first(), BaseItemKind.MOVIE))
        page { key(movie.id) { MovieHeroContent(movie, MovieState(), easy = false, isAdmin = false, actions = mockk(relaxed = true)) } }
        NAMES.forEachIndexed { index, name ->
            movie = title(name, BaseItemKind.MOVIE, watched = if (index % 2 == 0) 40 else 0)
            settle()
            picture("name-$index")
            assertEquals(name, emptyList<String>(), cut())
            assertTrue(name, rule.onAllNodes(hasText(name), useUnmergedTree = true).fetchSemanticsNodes().isNotEmpty())
        }
    }

    @Test
    fun `the button says which episode it plays`() {
        val show = title("Night Ferry", BaseItemKind.SERIES)
        val episodes = List(6) { title(EPISODE, BaseItemKind.EPISODE, number = it + 1) }
        val state =
            SeriesState(
                seasons = listOf(title("Season 1", BaseItemKind.SEASON)),
                inlineSeasonIndex = 0,
                inlineEpisodes = episodes,
                nextUp = episodes[4].data,
                nextUpLabel = "Resume S1 \u00B7 E5",
            )
        page { SeriesHeroContent(show, state, easy = false, actions = mockk(relaxed = true)) }
        picture("resume")
        assertTrue(rule.onAllNodes(hasText("Resume", substring = true), useUnmergedTree = true).fetchSemanticsNodes().isNotEmpty())
        assertEquals(0, rule.onAllNodes(hasText("Resume"), useUnmergedTree = true).fetchSemanticsNodes().size)
        assertEquals(emptyList<String>(), cut())
    }

    /** Through every tab with Right, and down every row of each and back up. [rows]: names that must be seen whole. */
    private fun walk(
        page: String,
        rows: List<String>,
    ) {
        val problems = linkedSetOf<String>()
        val whole = mutableSetOf<String>()

        fun look(where: String) {
            picture("$page-$where")
            cut(reading = "up" in where).forEach { problems += "$where: $it" }
            // (reading on through About leaves the lit thing behind)
            if (!inAbout()) CutWords.litThing(rule.onRoot(useUnmergedTree = true).fetchSemanticsNode())?.let { problems += "$where: $it" }
            rows.filterTo(
                whole,
            ) { rule.onAllNodes(hasText(it, substring = true), useUnmergedTree = true).fetchSemanticsNodes().isNotEmpty() }
        }
        look("top")
        press(Key.DirectionDown)
        repeat(TABS) { tab ->
            look("tab$tab")
            repeat(DOWN) {
                press(Key.DirectionDown)
                look("tab$tab-down${it + 1}")
            }
            repeat(DOWN) {
                press(Key.DirectionUp)
                look("tab$tab-up${it + 1}")
            }
            // (Up may have gone on to the buttons: back to the tab line, on the same tab)
            press(Key.DirectionUp)
            press(Key.DirectionUp)
            press(Key.DirectionDown)
            press(Key.DirectionRight)
        }
        // (all of them, so one run says everything there is to mend)
        assertEquals("rows that never came up", emptyList<String>(), rows.filter { it !in whole })
        assertEquals("words cut off on the $page page", "", problems.joinToString("\n"))
    }

    /** [reading]: back up through About, a step at a time, where a line of the story may be half past the edge */
    private fun cut(reading: Boolean = true) =
        CutWords.on(
            root = rule.onRoot(useUnmergedTree = true).fetchSemanticsNode(),
            // (the story in About has More under it, a review opens in full, and the top says an episode's whole name)
            mayShorten = { it == STORY || it == REVIEW || it.endsWith(EPISODE) },
            mayScroll = { words -> words !in ABOUT_NAMES && (reading || words == REVIEW || words == STORY) && inAbout() },
        )

    private fun inAbout() = ABOUT_NAMES.any { rule.onAllNodes(hasText(it), useUnmergedTree = true).fetchSemanticsNodes().isNotEmpty() }

    private fun page(content: @Composable () -> Unit) {
        val models = Models()
        rule.setContent {
            val usual = LocalBringIntoViewSpec.current
            CompositionLocalProvider(
                LocalImageUrlService provides mockk(relaxed = true),
                LocalTopBarOverlap provides 62.dp,
                LocalViewModelStoreOwner provides models,
                // (the app's own way of scrolling, see MainActivity)
                LocalBringIntoViewSpec provides remember(usual) { SnappyBringIntoViewSpec(usual, true, 1920 * .7f) },
            ) {
                WholphinTheme {
                    Box(Modifier.fillMaxSize().background(BenflixColors.Tray).padding(start = 60.dp)) { content() }
                }
            }
        }
        settle()
    }

    private fun settle() {
        rule.mainClock.advanceTimeBy(1_500)
        rule.waitForIdle()
    }

    private fun press(key: Key) {
        rule.onRoot().performKeyInput { pressKey(key) }
        settle()
    }

    private fun picture(name: String) {
        val folder = System.getenv("WORDS_PICTURES") ?: return
        val shot = rule.onRoot().captureToImage().asAndroidBitmap()
        File(folder, "$name.png").outputStream().use { shot.compress(Bitmap.CompressFormat.PNG, 100, it) }
    }

    private fun title(
        name: String,
        type: BaseItemKind,
        number: Int? = null,
        watched: Long = 0,
    ) = BaseItem(
        BaseItemDto(
            id = UUID.randomUUID(),
            type = type,
            name = name,
            overview = STORY,
            indexNumber = number,
            parentIndexNumber = number?.let { 1 },
            productionYear = 2026,
            officialRating = "PG-13",
            providerIds = mapOf("Tmdb" to "1"),
            runTimeTicks = 146 * 600_000_000L,
            imageTags = emptyMap(),
            userData =
                org.jellyfin.sdk.model.api.UserItemDataDto(
                    playbackPositionTicks = watched * 600_000_000L,
                    playCount = 0,
                    isFavorite = false,
                    played = false,
                    key = "",
                    itemId = UUID.randomUUID(),
                ),
        ),
    )

    private fun covers(name: String) = List(9) { title("$name ${it + 1}", BaseItemKind.MOVIE) }

    private fun people() = List(9) { Person(UUID.randomUUID(), "Actor ${it + 1}", "Part ${it + 1}", PersonKind.ACTOR, null, false) }

    private fun asks() =
        List(9) {
            DiscoverItem(
                id = it + 1,
                type = SeerrItemType.MOVIE,
                title = "Ask ${it + 1}",
                subtitle = null,
                overview = null,
                availability = SeerrAvailability.UNKNOWN,
                releaseDate = LocalDate.of(2025, 5, 1),
                posterUrl = null,
                backDropUrl = null,
                logoUrl = null,
                jellyfinItemId = null,
            )
        }

    /** The page's helpers: they know the reviews, and nothing else is asked of a server */
    private class Models :
        ViewModelStoreOwner,
        HasDefaultViewModelProviderFactory {
        override val viewModelStore = ViewModelStore()
        override val defaultViewModelProviderFactory =
            object : ViewModelProvider.Factory {
                @Suppress("UNCHECKED_CAST")
                override fun <T : ViewModel> create(
                    modelClass: Class<T>,
                    extras: CreationExtras,
                ): T =
                    when (modelClass) {
                        TitleReviewsViewModel::class.java -> {
                            mockk<TitleReviewsViewModel>(relaxed = true) {
                                val two = List(2) { TitleReview("Writer ${it + 1}", 8.0, REVIEW) }
                                every { reviews } returns MutableStateFlow(mapOf("movie:1" to two, "show:1" to two, "tv:1" to two))
                            }
                        }

                        NextSeasonAskViewModel::class.java -> {
                            mockk<NextSeasonAskViewModel>(relaxed = true) {
                                every { next } returns MutableStateFlow(null)
                                every { nextAir } returns MutableStateFlow(null)
                            }
                        }

                        WatchOrderViewModel::class.java -> {
                            mockk<WatchOrderViewModel>(relaxed = true) { every { info } returns MutableStateFlow(null) }
                        }

                        else -> {
                            mockkClass(modelClass.kotlin, relaxed = true)
                        }
                    } as T
            }
    }

    private companion object {
        const val TABS = 3
        const val DOWN = 5
        const val EPISODE = "The Long Crossing Over the Quiet Water"
        val ABOUT_NAMES = setOf("Cast and crew", "What people said")

        /** Real ones, the longest kind there is */
        val NAMES =
            listOf(
                "The Hunger Games: Sunrise on the Reaping",
                "Demon Slayer -Kimetsu no Yaiba- The Movie: Infinity Castle",
                "Dune",
                "The Assassination of Jesse James by the Coward Robert Ford",
                "Borat: Cultural Learnings of America for Make Benefit Glorious Nation of Kazakhstan",
                "Dr. Strangelove or: How I Learned to Stop Worrying and Love the Bomb",
                "That Time I Got Reincarnated as a Slime the Movie: Scarlet Bond",
                "Harry Potter and the Deathly Hallows",
            )
        const val STORY =
            "Twenty four years before a girl from the same district changes everything, a boy wakes on the morning of the " +
                "fiftieth games knowing that twice as many names will be drawn. When his own is read he is taken from his " +
                "family and his girlfriend, and has to work out who around him is a friend and what he is willing to break."
        const val REVIEW =
            "A long and careful film that takes its time. The first hour is mostly people talking in kitchens, and it is " +
                "better for it. By the time the games begin you know everyone, and that is why it hurts as much as it does. " +
                "The music is quiet, the pictures are beautiful, and the ending stays with you for days after you have seen it."
    }
}
