package com.github.damontecres.wholphin.ui.fit

import android.app.Application
import android.graphics.Bitmap
import androidx.activity.ComponentActivity
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.unit.dp
import com.github.damontecres.wholphin.ui.cards.NoPictureCard
import com.github.damontecres.wholphin.ui.detail.title.shorterPlayWords
import com.github.damontecres.wholphin.ui.main.BigWords
import com.github.damontecres.wholphin.ui.main.homeTopTall
import com.github.damontecres.wholphin.ui.main.homeWordsWide
import com.github.damontecres.wholphin.ui.theme.BenflixColors
import com.github.damontecres.wholphin.ui.theme.WholphinTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File

/** The words of Home, Movies, Shows and Anime at the size of Ben's TV (Ben 2027-01-02) */
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(application = Application::class, sdk = [34], qualifiers = "w960dp-h540dp-land-television-xhdpi")
@RunWith(RobolectricTestRunner::class)
class HomeWordsTest {
    @get:Rule
    val rule = createAndroidComposeRule<ComponentActivity>()

    @Test
    fun `the story takes the room there is and stays off the lines`() {
        var words by mutableStateOf(WORDS.first())
        show {
            BigWords(
                line = words.line,
                name = words.name,
                facts = "Movie · 2026 · 2h 26m · PG-13",
                story = STORY,
                modifier = Modifier.padding(start = 28.dp, top = 62.dp).width(homeWordsWide(PAGE)),
            )
        }
        // (the lines under the picture are the last 32 steps of the top half, and low at their left end)
        val lowest = with(rule.density) { (homeTopTall(PAGE) - 10.dp).toPx() }
        WORDS.forEachIndexed { index, now ->
            words = now
            rule.waitForIdle()
            picture("home-$index")
            val story = rule.onNode(hasText(STORY.take(20), substring = true), useUnmergedTree = true).fetchSemanticsNode()
            assertEquals(now.name, now.lines, layout(story).lineCount)
            assertTrue("${now.name}: ends at ${story.boundsInRoot.bottom} of $lowest", story.boundsInRoot.bottom <= lowest)
            val cut = CutWords.on(rule.onRoot(useUnmergedTree = true).fetchSemanticsNode())
            assertEquals(now.name, emptyList<String>(), cut)
        }
    }

    @Test
    fun `a long word on a cover with no picture stays whole`() {
        show {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.padding(20.dp)) {
                NAMES.forEach { Box(Modifier.size(95.dp, 142.dp)) { NoPictureCard(it, BenflixColors.Movies) } }
            }
        }
        picture("no-picture")
        NAMES.forEach { name ->
            val layout = layout(rule.onNode(hasText(name), useUnmergedTree = true).fetchSemanticsNode())
            val split =
                (0 until layout.lineCount - 1).filter {
                    name[layout.getLineEnd(it) - 1].isLetter() &&
                        name[layout.getLineEnd(it)].isLetter()
                }
            assertEquals("$name is split", emptyList<Int>(), split)
        }
    }

    @Test
    fun `a play button says the episode as long as it can`() {
        assertEquals(listOf("Resume S1 E5", "Resume E5", "Resume"), shorterPlayWords("Resume S1 · E5"))
        assertEquals(listOf("Play E12", "Play E12", "Play"), shorterPlayWords("Play E12"))
        assertEquals(listOf("Play The Lost Tape", "Play"), shorterPlayWords("Play The Lost Tape"))
    }

    private fun show(content: @Composable () -> Unit) {
        rule.setContent { WholphinTheme { Box(Modifier.fillMaxSize().background(BenflixColors.Tray)) { content() } } }
        rule.waitForIdle()
    }

    private fun layout(node: androidx.compose.ui.semantics.SemanticsNode): TextLayoutResult {
        val found = mutableListOf<TextLayoutResult>()
        node.config[SemanticsActions.GetTextLayoutResult].action?.invoke(found)
        return found.first()
    }

    private fun picture(name: String) {
        val folder = System.getenv("WORDS_PICTURES") ?: return
        val shot = rule.onRoot().captureToImage().asAndroidBitmap()
        File(folder, "$name.png").outputStream().use { shot.compress(Bitmap.CompressFormat.PNG, 100, it) }
    }

    private class Words(
        val line: String?,
        val name: String,
        val lines: Int,
    )

    private companion object {
        /** A 960 TV next to the menu */
        val PAGE = 828.dp
        val WORDS =
            listOf(
                Words("22 minutes left.", "Night Ferry", 4),
                Words(null, "Night Ferry", 4),
                Words("Because you watched The Quiet Coast of Winter", "Salt Road", 3),
                Words("Because you watched The Quiet Coast of Winter", "The Assassination of Jesse James by the Coward Robert Ford", 2),
            )
        val NAMES = listOf("The Adventure Collection", "Thraximundar", "Transformations", "Dracula", "Salt Road")
        const val STORY =
            "When the last boat of the season does not come back, a small harbor town has one night to decide who to tell, and " +
                "what the water has been keeping from them for thirty years. Nobody sleeps, and in the morning the tide is wrong. " +
                "By then it is far too late to take anything back, and everybody knows it."
    }
}
