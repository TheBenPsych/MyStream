package com.github.damontecres.wholphin.ui.main

import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.LifecycleStartEffect
import com.github.damontecres.wholphin.data.model.BaseItem
import com.github.damontecres.wholphin.ui.components.BenflixIcon
import com.github.damontecres.wholphin.ui.components.EmptyPage
import com.github.damontecres.wholphin.ui.components.SectionArt
import com.github.damontecres.wholphin.ui.door.DOOR_HOME
import com.github.damontecres.wholphin.ui.door.DoorFrame
import com.github.damontecres.wholphin.ui.door.DoorFrameState
import com.github.damontecres.wholphin.ui.door.DoorSection
import com.github.damontecres.wholphin.ui.door.DoorViewModel
import com.github.damontecres.wholphin.ui.door.EmptyDoor
import com.github.damontecres.wholphin.ui.door.PageRows
import com.github.damontecres.wholphin.ui.door.PhoneDoor
import com.github.damontecres.wholphin.ui.nav.LocalTopBarOverlap
import com.github.damontecres.wholphin.ui.theme.BenflixDoor
import com.github.damontecres.wholphin.ui.touch.rememberIsTv

/**
 * Glowfin Home. Light Trails (Ben approved 2026-12-23): three words along the top (Home, What fits tonight, Choose
 * your rows), then Keep watching, Arrived today, Coming up and the rows this person switched on. On a TV the words and
 * the picture of the cover you're on stand above them ([LightHome]). Phones and tablets land straight on the rows (a
 * tap opens the title), as Ben asked on 2026-11-22.
 */
@Composable
fun GlowfinHome(
    modifier: Modifier = Modifier,
    viewModel: DoorViewModel = hiltViewModel(key = "glowfin-home"),
    /** Right after someone was picked: how much of the light is there, 0 to 1 */
    intro: () -> Float = { 1f },
) {
    // Home isn't a door, but it keeps the same "at the top" and "back to the top" as one
    val frame = remember { DoorFrameState(BenflixDoor.MOVIES, DOOR_HOME, jumps = false) }
    val changes = PageRows.changes.intValue
    val onRows = frame.section == DOOR_HOME
    // (rows switched on or off are loaded once you come back to them, not at every press)
    LifecycleStartEffect(changes, onRows) {
        if (onRows) viewModel.startHome()
        viewModel.onScreen(onRows)
        onStopOrDispose { viewModel.onScreen(false) }
    }
    val state by viewModel.state.collectAsState()
    val isTv = rememberIsTv()
    val onClick: (BaseItem) -> Unit = { viewModel.navigationManager.navigateTo(it.destination()) }
    DoorFrame(frame, HOME_WORDS, modifier, tabs = true, tabsInHeader = true, places = false) { inner ->
        when {
            frame.section == FITS -> {
                HomeFits(frame, inner)
            }

            frame.section == ROWS -> {
                viewModel.userId?.let { HomeRows(it, frame, viewModel::freshRowChoices, inner) }
            }

            state.loaded && state.rows.isEmpty() && !state.offline && state.order.isEmpty() -> {
                EmptyPage(
                    icon = BenflixIcon.LIST,
                    title = "Every row is switched off",
                    line = "Choose your rows, at the top, brings them back.",
                    art = SectionArt.HOME,
                    modifier = inner.fillMaxSize().padding(top = LocalTopBarOverlap.current),
                )
            }

            state.loaded && state.rows.isEmpty() -> {
                EmptyDoor("Glowfin", state.offline, viewModel::retry, inner.padding(top = LocalTopBarOverlap.current))
            }

            isTv -> {
                LightHome(state, viewModel, frame, onClick, inner, intro, onSeeAll = { viewModel.seeAll(null, it) })
            }

            else -> {
                PhoneDoor(
                    state,
                    easy = false,
                    viewModel = viewModel,
                    frame = frame,
                    onClick = onClick,
                    onSeeAll = { viewModel.seeAll(null, it) },
                    onOpen = { viewModel.navigationManager.navigateTo(it) },
                    modifier = inner,
                )
            }
        }
    }
}

private const val FITS = "fits"
private const val ROWS = "rows"

private val HOME_WORDS =
    listOf(
        DoorSection(DOOR_HOME, "Home", BenflixIcon.HOME),
        DoorSection(FITS, "What fits tonight", BenflixIcon.MOON),
        DoorSection(ROWS, "Choose your rows", BenflixIcon.LIST),
    )
