package com.github.damontecres.wholphin.ui.setup

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.focusGroup
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import com.github.damontecres.wholphin.BuildConfig
import com.github.damontecres.wholphin.ui.components.BoardAct
import com.github.damontecres.wholphin.ui.components.BoardFoot
import com.github.damontecres.wholphin.ui.components.BoardRow
import com.github.damontecres.wholphin.ui.components.LicenseInfo
import com.github.damontecres.wholphin.ui.components.ListBoard
import com.github.damontecres.wholphin.ui.components.SectionArt
import com.github.damontecres.wholphin.ui.main.HowToPage
import com.github.damontecres.wholphin.ui.main.ServerPageJump
import com.github.damontecres.wholphin.ui.main.ServerTool
import com.github.damontecres.wholphin.ui.nav.Destination
import com.github.damontecres.wholphin.ui.nav.LocalMeModel
import com.github.damontecres.wholphin.ui.nav.MeFrame
import com.github.damontecres.wholphin.ui.nav.MeSpot
import com.github.damontecres.wholphin.ui.theme.BenflixSpace
import com.github.damontecres.wholphin.ui.theme.Glowfin
import com.github.damontecres.wholphin.ui.tryRequestFocus
import kotlinx.coroutines.delay

/** One line of Help */
private class HelpLine(
    val title: String,
    val value: String?,
    val words: String,
    val act: String,
    val go: () -> Unit,
)

/** The two that are read right here */
private enum class HelpRead { HOW_TO, ABOUT }

/**
 * Light Trails (Ben approved 2026-12-23), TV: Help is one short list, with what the lit line does at the bottom.
 * How to use Glowfin and About open under the same words at the top; Back returns to their line.
 */
@Composable
fun HelpBoardPage(modifier: Modifier = Modifier) {
    val me = LocalMeModel.current
    var open by rememberSaveable { mutableStateOf<HelpRead?>(null) }
    var last by rememberSaveable { mutableStateOf<HelpRead?>(null) }
    val foot = remember { BoardFoot() }
    val page = remember { FocusRequester() }
    val spots = remember { HelpRead.entries.associateWith { FocusRequester() } }
    val show: (HelpRead) -> Unit = {
        last = it
        open = it
    }
    LaunchedEffect(open) {
        val back = last ?: return@LaunchedEffect
        delay(DRAW_MS)
        (if (open == null) spots.getValue(back) else page).tryRequestFocus()
    }
    MeFrame(here = MeSpot.HELP, modifier = modifier.background(Glowfin.Ink), ownStart = open != null) { top ->
        when (open) {
            null -> {
                ListBoard(foot = foot, modifier = Modifier.padding(top = top), picture = SectionArt.HELP) {
                    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState())) {
                        me?.item("Report this page")?.let { report ->
                            HelpRow(
                                HelpLine(
                                    "Report a problem",
                                    null,
                                    "Say what's wrong. The owner gets it with a picture of the page you came from and the app's log.",
                                    "Report",
                                    report.onClick,
                                ),
                            )
                        }
                        HelpRow(
                            HelpLine(
                                "How to use Glowfin",
                                null,
                                "The remote, the menu, and the handy tricks.",
                                "Read",
                            ) { show(HelpRead.HOW_TO) },
                            Modifier.focusRequester(spots.getValue(HelpRead.HOW_TO)),
                        )
                        me?.item("Sign in a phone")?.let { signIn ->
                            HelpRow(
                                HelpLine(
                                    "Sign in a phone or TV",
                                    null,
                                    "Type the code it shows, and it's signed in as you.",
                                    "Start",
                                    signIn.onClick,
                                ),
                            )
                        }
                        if (me?.isAdmin == true) {
                            HelpRow(
                                HelpLine("Check this TV", null, "How fast it is, how much room it has, and what it can play.", "Check") {
                                    ServerPageJump.key = ServerTool.DEVICE_CHECK.name
                                    me.go(Destination.ServerStatus)
                                },
                            )
                        }
                        HelpRow(
                            HelpLine(
                                "About",
                                "Version ${BuildConfig.VERSION_NAME}",
                                "Credits and licences.",
                                "Read",
                            ) { show(HelpRead.ABOUT) },
                            Modifier.focusRequester(spots.getValue(HelpRead.ABOUT)),
                        )
                    }
                }
            }

            else -> {
                BackHandler { open = null }
                Box(
                    Modifier
                        .fillMaxSize()
                        .padding(start = BenflixSpace.tvEdge, end = BenflixSpace.tvEdge, top = top)
                        .focusRequester(page)
                        .focusGroup(),
                ) {
                    if (open == HelpRead.HOW_TO) HowToPage(Modifier.fillMaxSize()) else LicenseInfo(Modifier.fillMaxSize())
                }
            }
        }
    }
}

@Composable
private fun HelpRow(
    line: HelpLine,
    modifier: Modifier = Modifier,
) {
    BoardRow(
        title = line.title,
        value = line.value,
        explain = line.words,
        onClick = line.go,
        acts = listOf(BoardAct(line.act, onClick = line.go)),
        modifier = modifier,
    )
}

/** How long a page takes to be drawn before the remote goes to it */
private const val DRAW_MS = 120L
