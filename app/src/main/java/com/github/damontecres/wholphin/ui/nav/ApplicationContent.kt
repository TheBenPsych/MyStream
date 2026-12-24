package com.github.damontecres.wholphin.ui.nav

import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.navigation3.rememberViewModelStoreNavEntryDecorator
import androidx.navigation3.runtime.NavEntry
import androidx.navigation3.runtime.rememberSaveableStateHolderNavEntryDecorator
import androidx.navigation3.ui.NavDisplay
import androidx.tv.material3.DrawerValue
import androidx.tv.material3.rememberDrawerState
import com.github.damontecres.wholphin.data.model.JellyfinServer
import com.github.damontecres.wholphin.data.model.JellyfinUser
import com.github.damontecres.wholphin.preferences.BackdropStyle
import com.github.damontecres.wholphin.preferences.UserPreferences
import com.github.damontecres.wholphin.services.BackdropService
import com.github.damontecres.wholphin.services.NavigationManager
import com.github.damontecres.wholphin.ui.components.ErrorMessage
import com.github.damontecres.wholphin.ui.launchIO
import com.github.damontecres.wholphin.ui.theme.BenflixMotion
import com.github.damontecres.wholphin.ui.theme.HomeLight
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject

// Top scrim configuration for text readability (clock, season tabs)
const val TOP_SCRIM_ALPHA = 0.55f
const val TOP_SCRIM_END_FRACTION = 0.25f // Fraction of backdrop image height

@HiltViewModel
class ApplicationContentViewModel
    @Inject
    constructor(
        val backdropService: BackdropService,
    ) : ViewModel() {
        fun clearBackdrop() {
            viewModelScope.launchIO { backdropService.clearBackdrop() }
        }
    }

/**
 * This is generally the root composable of the of the app
 *
 * Here the navigation backstack is used and pages are rendered in the nav drawer or full screen
 */
@Composable
fun ApplicationContent(
    server: JellyfinServer,
    user: JellyfinUser,
    navigationManager: NavigationManager,
    preferences: UserPreferences,
    modifier: Modifier = Modifier,
    // Ben 2026-11-18: no dark fade across the top of pictures (the clock has its own shadow)
    enableTopScrim: Boolean = false,
    viewModel: ApplicationContentViewModel = hiltViewModel(),
) {
    val drawerState = rememberDrawerState(DrawerValue.Closed)
    Box(
        modifier = modifier,
    ) {
        // Glass theme (Ben 2026-12-12): the soft colour behind every page (TV only, never in Lite mode)
        com.github.damontecres.wholphin.ui.theme
            .GlassBackdrop()
        HomeGround()
        // Benflix redesign: no coloured glow anywhere (the calm dark tray); pictures only.
        // Only "none" turns the pictures off.
        val backdropStyle =
            preferences.appPreferences.interfacePreferences.backdropStyle.let {
                if (it == BackdropStyle.BACKDROP_NONE) it else BackdropStyle.BACKDROP_IMAGE_ONLY
            }
        // Benflix on phones: Home already shows its banner as a card, so the screen behind stays plain black.
        // A big picture behind it doubled the banner and made the logo and labels hard to read.
        val isTv =
            com.github.damontecres.wholphin.ui.touch
                .rememberIsTv()
        val top = navigationManager.backStack.lastOrNull()
        val onPhoneHome = !isTv && top is Destination.Home
        // Movie and show pages draw their own picture; a second one here doubled it behind the top bar
        // The video player covers the whole screen, so the page picture behind it was drawn for nothing with every
        // move of the player's bar (Ben 2026-12-24, stutter on the 55S450G)
        val underVideo = top is Destination.Playback || top is Destination.PlaybackList
        if (!onPhoneHome && !underVideo && top?.drawsOwnPicture() != true) {
            Backdrop(
                drawerIsOpen = drawerState.isOpen,
                backdropStyle = backdropStyle,
                enableTopScrim = enableTopScrim,
                viewModel = viewModel,
            )
        }
        val navDrawerListState = rememberLazyListState()
        // One side menu for the whole app: the pages change beside it instead of each building their own
        val sharedRail = remember { SharedRail() }
        Box(
            Modifier.fillMaxSize().onPreviewKeyEvent { event ->
                // The remote's shortcut buttons, wherever the focus is (page or menu)
                val onKey = sharedRail.onKey
                onKey != null && sharedRail.keysFor == navigationManager.backStack.lastOrNull() && onKey(event)
            },
        ) {
            CompositionLocalProvider(LocalSharedRail provides sharedRail) {
                NavDisplay(
                    backStack = navigationManager.backStack,
                    onBack = { navigationManager.goBack() },
                    // Opening a door from Home: the door's colour already covers the screen, so swap the page in
                    // at once underneath it. A cross-fade here let Home's doors show through as the colour faded (Ben).
                    // Everything else keeps the usual fade.
                    transitionSpec = {
                        if (com.github.damontecres.wholphin.ui.main.DoorWipe.covering) {
                            EnterTransition.None togetherWith ExitTransition.None
                        } else {
                            fadeIn(tween(NAV_FADE_MS)) togetherWith fadeOut(tween(NAV_FADE_MS))
                        }
                    },
                    entryDecorators =
                        listOf(
                            rememberSaveableStateHolderNavEntryDecorator(),
                            rememberViewModelStoreNavEntryDecorator(),
                        ),
                    entryProvider = { key ->
                        key as Destination
                        val contentKey = "${key}_${server?.id}_${user?.id}"
                        NavEntry(key, contentKey = contentKey) {
                            if (key.fullScreen) {
                                DestinationContent(
                                    destination = key,
                                    preferences = preferences,
                                    onClearBackdrop = viewModel::clearBackdrop,
                                    modifier = Modifier.fillMaxSize(),
                                )
                            } else if (user != null && server != null) {
                                NavDrawer(
                                    destination = key,
                                    preferences = preferences,
                                    user = user,
                                    server = server,
                                    drawerState = drawerState,
                                    navDrawerListState = navDrawerListState,
                                    onClearBackdrop = viewModel::clearBackdrop,
                                    modifier = Modifier.fillMaxSize(),
                                )
                            } else {
                                ErrorMessage("Trying to go to $key without a user logged in", null)
                            }
                        }
                    },
                )
            }
            SharedRailHost(shared = sharedRail, show = top?.fullScreen == false)
        }
        // Picking a door on Home: its colour fills the screen and fades into the door's page
        com.github.damontecres.wholphin.ui.main
            .DoorWipeOverlay()
        // Live TV "Remind me" notes, anywhere in the app
        com.github.damontecres.wholphin.ui.main.ChannelReminderNote(
            navigationManager = navigationManager,
            modifier = Modifier.align(androidx.compose.ui.Alignment.BottomEnd),
        )
        // Benflix "Type on your phone for the TV": the keyboard pop-up on phones
        com.github.damontecres.wholphin.ui.search
            .PhoneKeysPrompt()
    }
}

/**
 * The usual page-to-page fade. Speed check (Ben 2026-11-18): it was the navigation library's own 0.7 s, and for all
 * of that time the TV draws both whole pages see-through on top of each other while the new one is still being
 * built, which is where opening a page stuttered. A quick fade looks the same and is over before it can stutter.
 */
private const val NAV_FADE_MS = 250

/** Every title brings its colours (Ben 2026-12-24): the dark colour behind Home, faded in together with its picture */
@Composable
private fun HomeGround() {
    val ground = HomeLight.ground
    LaunchedEffect(ground) { HomeLight.shown.animateTo(ground ?: Color.Transparent, BenflixMotion.slow()) }
    Box(
        Modifier.fillMaxSize().drawBehind {
            val color = HomeLight.shown.value
            if (color.alpha > 0f) drawRect(color)
        },
    )
}
