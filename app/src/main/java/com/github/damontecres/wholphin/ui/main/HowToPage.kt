package com.github.damontecres.wholphin.ui.main

import androidx.compose.foundation.focusable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.tv.material3.ListItem
import androidx.tv.material3.ListItemDefaults
import androidx.tv.material3.MaterialTheme
import androidx.tv.material3.Text
import com.github.damontecres.wholphin.ui.components.BenflixTips
import com.github.damontecres.wholphin.ui.theme.BenflixType
import com.github.damontecres.wholphin.ui.touch.rememberIsTv
import com.github.damontecres.wholphin.ui.tryRequestFocus
import com.github.damontecres.wholphin.ui.util.LazyColumn
import com.github.damontecres.wholphin.ui.util.itemsIndexed

private data class HowToTip(
    val title: String,
    val body: String,
)

// Easier to use e8 (Ben 2026-12-26): the old lists told people about things that left Glowfin long ago (Trailer Shuffle,
// Easy-read mode, an older bottom bar). When a menu changes, change its line here too.
private val watchingTips =
    listOf(
        HowToTip("While you watch", "OK shows the controls, Left and Right skip back and forward, and Back stops and saves your spot."),
        HowToTip("Live TV", "Up and Down change the channel, like a normal TV."),
        HowToTip("Missed a line?", "While watching, press Left twice quickly. It jumps back and shows subtitles for a few seconds."),
        HowToTip("The menu", "Press Left at the start of a row. The names show when you go into it."),
        HowToTip("Typing is slow?", "On Search, pick Type on your phone."),
    )

private val phoneTips =
    listOf(
        HowToTip("Tap", "Opens a movie or show. Tap the video while watching to show the controls."),
        HowToTip("Hold your finger on a cover", "Shows the story and a short menu: My List, Mark as watched and more."),
        HowToTip(
            "The bar at the bottom",
            "Home, Movies, Shows, Anime and Music. More has everything else, and your own page behind your name.",
        ),
        HowToTip("Search", "The looking glass in the top corner, or More."),
        HowToTip("No internet later?", "Open a movie or episode and press Download. It waits under More, your name, Downloads."),
        HowToTip("Sign in a TV", "Tap More, your name, Sign in a TV, then type the code the TV shows."),
    )

private val generalTips =
    listOf(
        HowToTip("Pick up where you left off", "Anything you stopped part way through is in Keep watching on Home."),
        HowToTip("My List", "Press My List on a movie or show to save it for later. Movies, Shows and Anime each have a My List page."),
        HowToTip("Skip intros", "A Skip intro button pops up on most episodes. Settings, Watching can do it by itself."),
        HowToTip("Can't find something?", "Search for it. If it isn't on Glowfin yet, you can ask for it right there."),
        HowToTip("Short on time?", "What fits tonight, at the top of Home, shows what you can finish by the time you pick."),
        HowToTip("Kids", "Pick the Kids profile on the Who's watching screen. It only shows titles rated PG or lower."),
        HowToTip(
            "Kids bedtime",
            "Set a Parent PIN in Settings, Family. Kids then goes to bed at 9 PM, and your PIN gives 30 more minutes.",
        ),
        HowToTip("Random episodes", "On a show's page, press More, then Shuffle episodes."),
        HowToTip("Getting a new version", "Update shows in the side menu (TV) or under More (phone) when there is one."),
    )

/**
 * Benflix: a simple help page for family and friends. What the remote does and a few handy tips.
 */
@Composable
fun HowToPage(modifier: Modifier = Modifier) {
    val isTv = rememberIsTv()
    val firstFocus = remember { FocusRequester() }
    LaunchedEffect(Unit) { firstFocus.tryRequestFocus() }
    LazyColumn(
        verticalArrangement = Arrangement.spacedBy(4.dp),
        contentPadding = PaddingValues(top = 12.dp, bottom = 48.dp, start = 8.dp, end = 8.dp),
        modifier = modifier.fillMaxSize(),
    ) {
        item {
            Text(
                text = "How to use Glowfin",
                fontWeight = FontWeight.SemiBold,
                fontSize = BenflixType.pageTitle,
                letterSpacing = 1.sp,
                modifier = Modifier.padding(bottom = 4.dp),
            )
        }
        if (isTv) {
            item {
                // The first thing the remote is on, so the page opens on the picture and Down goes to the tips
                RemotePicture(Modifier.focusRequester(firstFocus).focusable())
            }
        }
        val sections =
            listOf(
                (if (isTv) "Watching on the TV" else "Using your phone") to (if (isTv) watchingTips else phoneTips),
                "Handy tips" to generalTips,
            )
        sections.forEachIndexed { sectionIndex, (title, tips) ->
            item {
                Text(
                    text = title,
                    fontSize = BenflixType.rowName,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onSurface,
                    modifier = Modifier.padding(top = 16.dp, bottom = 4.dp),
                )
            }
            itemsIndexed(tips) { index, tip ->
                ListItem(
                    selected = false,
                    onClick = {},
                    headlineContent = {
                        Text(
                            text = tip.title,
                            fontSize = BenflixType.lead,
                            fontWeight = FontWeight.Medium,
                        )
                    },
                    supportingContent = {
                        Text(
                            text = tip.body,
                            fontSize = BenflixType.body,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    },
                    modifier =
                        Modifier
                            .fillMaxWidth()
                            .then(
                                if (!isTv && sectionIndex == 0 && index == 0) Modifier.focusRequester(firstFocus) else Modifier,
                            ),
                    scale = ListItemDefaults.scale(focusedScale = 1f),
                )
            }
        }
        item {
            val context = LocalContext.current
            ListItem(
                selected = false,
                onClick = {
                    BenflixTips.reset(context)
                    com.github.damontecres.wholphin.ui.components.BenflixNotices
                        .pill("Tips will show again")
                },
                headlineContent = { Text("Show tips again", fontSize = BenflixType.lead, fontWeight = FontWeight.Medium) },
                supportingContent = {
                    Text(
                        "The small first-time tips on Home, Search and in episodes",
                        fontSize = BenflixType.body,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                },
                modifier = Modifier.padding(top = 16.dp).fillMaxWidth(),
                scale = ListItemDefaults.scale(focusedScale = 1f),
            )
        }
    }
}
