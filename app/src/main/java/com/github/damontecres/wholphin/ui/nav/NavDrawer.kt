package com.github.damontecres.wholphin.ui.nav

import android.content.Context
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.focusGroup
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Settings
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.focusRestorer
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.findViewTreeViewModelStoreOwner
import androidx.lifecycle.viewModelScope
import androidx.tv.material3.DrawerState
import androidx.tv.material3.DrawerValue
import com.github.damontecres.wholphin.R
import com.github.damontecres.wholphin.data.model.JellyfinServer
import com.github.damontecres.wholphin.data.model.JellyfinUser
import com.github.damontecres.wholphin.preferences.UserPreferences
import com.github.damontecres.wholphin.services.BackdropService
import com.github.damontecres.wholphin.services.ImageUrlService
import com.github.damontecres.wholphin.services.KidsMode
import com.github.damontecres.wholphin.services.MusicService
import com.github.damontecres.wholphin.services.NavDrawerService
import com.github.damontecres.wholphin.services.NavigationManager
import com.github.damontecres.wholphin.services.SetupDestination
import com.github.damontecres.wholphin.services.SetupNavigationManager
import com.github.damontecres.wholphin.ui.launchDefault
import com.github.damontecres.wholphin.ui.preferences.PreferenceScreenOption
import com.github.damontecres.wholphin.ui.theme.BenflixDoor
import com.github.damontecres.wholphin.ui.theme.GlowfinTheme
import com.github.damontecres.wholphin.ui.toServerString
import com.github.damontecres.wholphin.ui.touch.rememberIsTv
import com.github.damontecres.wholphin.util.WholphinDispatchers
import com.github.damontecres.wholphin.util.launch
import com.github.damontecres.wholphin.util.rememberCoroutineScope
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.update
import org.jellyfin.sdk.api.client.ApiClient
import org.jellyfin.sdk.api.client.extensions.imageApi
import org.jellyfin.sdk.api.client.extensions.itemsApi
import org.jellyfin.sdk.api.client.extensions.tvShowsApi
import org.jellyfin.sdk.model.api.BaseItemKind
import org.jellyfin.sdk.model.api.CollectionType
import org.jellyfin.sdk.model.api.ImageType
import org.jellyfin.sdk.model.api.ItemSortBy
import org.jellyfin.sdk.model.api.request.GetItemsRequest
import timber.log.Timber
import java.util.UUID
import javax.inject.Inject

@HiltViewModel
class NavDrawerViewModel
    @Inject
    constructor(
        private val api: ApiClient,
        private val navDrawerService: NavDrawerService,
        val navigationManager: NavigationManager,
        val setupNavigationManager: SetupNavigationManager,
        val backdropService: BackdropService,
        private val musicService: MusicService,
        private val imageUrlService: ImageUrlService,
        private val musicLibrary: com.github.damontecres.wholphin.services.MusicLibrary,
    ) : ViewModel() {
        /** A short Play/Pause on a door (no poster picked): plays or pauses the music that's waiting */
        fun musicTap() {
            if (musicService.state.value.queueSize == 0) return
            musicService.playPause()
        }

        /**
         * Music redesign 3: holding Play/Pause on a TV door. Paused music carries on; with no music waiting, the
         * top quick pick (Liked songs, shuffled) starts. Never on Kids, which has no music.
         */
        fun musicHold(kids: Boolean) {
            if (kids) return
            viewModelScope.launch(WholphinDispatchers.IO) {
                if (musicService.state.value.queueSize > 0) {
                    com.github.damontecres.wholphin.ui
                        .onMain { musicService.resume() }
                    com.github.damontecres.wholphin.ui.components.BenflixNotices
                        .pill("Music carries on")
                    return@launch
                }
                val liked =
                    try {
                        musicLibrary.likedSongs()
                    } catch (ex: Exception) {
                        Timber.w(ex, "Hold Play: Liked songs")
                        emptyList()
                    }
                if (liked.isEmpty()) {
                    com.github.damontecres.wholphin.ui.components.BenflixNotices
                        .pill("Like a few songs in Music first, then hold Play to start them")
                    return@launch
                }
                musicService.playList(liked, 0, true, null, "Liked songs")
                com.github.damontecres.wholphin.ui.components.BenflixNotices
                    .pill("Playing your Liked songs")
            }
        }

        val serviceState = navDrawerService.state

        /** Browse menu cards: a backdrop from one of each library's titles, and how many titles it has */
        private val _libraryArt = MutableStateFlow<Map<UUID, LibraryArt>>(emptyMap())
        val libraryArt: StateFlow<Map<UUID, LibraryArt>> = _libraryArt
        private var libraryArtJob: Job? = null

        /**
         * Benflix: the remote's Play button on a poster. Movies and episodes start where you left off; a show
         * starts its next episode (or the first one); anything else opens its page like OK does.
         */
        fun quickPlay(item: com.github.damontecres.wholphin.data.model.BaseItem) {
            if (item.type in com.github.damontecres.wholphin.util.supportedPlayableTypes) {
                navigationManager.navigateTo(Destination.Playback(item))
                return
            }
            if (item.type != BaseItemKind.SERIES) {
                navigationManager.navigateTo(item.destination())
                return
            }
            viewModelScope.launch(WholphinDispatchers.IO) {
                val next =
                    try {
                        com.github.damontecres.wholphin.services.NextEpisode
                            .find(api, item.id)
                            ?: api.tvShowsApi
                                .getNextUp(
                                    org.jellyfin.sdk.model.api.request.GetNextUpRequest(
                                        seriesId = item.id,
                                        limit = 1,
                                        enableResumable = true,
                                    ),
                                ).content.items
                                .firstOrNull()
                            ?: api.tvShowsApi
                                .getEpisodes(
                                    org.jellyfin.sdk.model.api.request.GetEpisodesRequest(
                                        seriesId = item.id,
                                        limit = 1,
                                        enableImages = false,
                                    ),
                                ).content.items
                                .firstOrNull()
                    } catch (e: Exception) {
                        Timber.w(e, "Play button: no episode for %s", item.id)
                        null
                    }
                kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.Main) {
                    if (next != null) {
                        val ticks = next.userData?.playbackPositionTicks ?: 0L
                        navigationManager.navigateTo(Destination.Playback(next.id, ticks / 10_000L))
                    } else {
                        navigationManager.navigateTo(item.destination())
                    }
                }
            }
        }

        /** Benflix: Surprise me (in the More menu): opens a random unwatched movie or show */
        fun surpriseMe(context: android.content.Context) {
            viewModelScope.launch(WholphinDispatchers.IO) {
                val item =
                    try {
                        api.itemsApi
                            .getItems(
                                GetItemsRequest(
                                    enableTotalRecordCount = false,
                                    includeItemTypes = listOf(BaseItemKind.MOVIE, BaseItemKind.SERIES),
                                    recursive = true,
                                    isPlayed = false,
                                    sortBy = listOf(ItemSortBy.RANDOM),
                                    limit = 1,
                                ),
                            ).content.items
                            .firstOrNull()
                    } catch (e: Exception) {
                        timber.log.Timber.w(e, "Surprise me failed")
                        null
                    }
                if (item != null) {
                    kotlinx.coroutines.withContext(WholphinDispatchers.Main) {
                        navigationManager.navigateTo(
                            com.github.damontecres.wholphin.data.model
                                .BaseItem(item)
                                .destination(),
                        )
                    }
                } else {
                    com.github.damontecres.wholphin.ui
                        .showToast(context, "Nothing unwatched to pick from")
                }
            }
        }

        fun loadLibraryArt(libraries: List<ServerNavDrawerItem>) {
            val missing = libraries.filter { it.itemId !in _libraryArt.value }
            if (missing.isEmpty() || libraryArtJob?.isActive == true) return
            val kids = KidsMode.isActive
            libraryArtJob =
                viewModelScope.launch(WholphinDispatchers.IO) {
                    missing.forEach { library ->
                        val art =
                            try {
                                val types =
                                    when (library.type) {
                                        CollectionType.MOVIES -> listOf(BaseItemKind.MOVIE)
                                        CollectionType.TVSHOWS -> listOf(BaseItemKind.SERIES)
                                        CollectionType.MUSIC -> listOf(BaseItemKind.MUSIC_ALBUM)
                                        else -> listOf(BaseItemKind.MOVIE, BaseItemKind.SERIES)
                                    }
                                val count =
                                    api.itemsApi
                                        .getItems(
                                            GetItemsRequest(
                                                parentId = library.itemId,
                                                recursive = true,
                                                includeItemTypes = types,
                                                limit = 0,
                                                enableTotalRecordCount = true,
                                            ),
                                        ).content.totalRecordCount
                                // Kids get the plain coloured card, so no grown-up artwork sneaks in
                                val pick =
                                    if (kids) {
                                        null
                                    } else {
                                        api.itemsApi
                                            .getItems(
                                                GetItemsRequest(
                                                    parentId = library.itemId,
                                                    recursive = true,
                                                    includeItemTypes = types,
                                                    imageTypes = listOf(ImageType.BACKDROP),
                                                    sortBy = listOf(ItemSortBy.RANDOM),
                                                    limit = 1,
                                                    enableTotalRecordCount = false,
                                                ),
                                            ).content.items
                                            .firstOrNull()
                                    }
                                val url =
                                    when {
                                        pick != null -> {
                                            imageUrlService.getItemImageUrl(
                                                itemId = pick.id,
                                                imageType = ImageType.BACKDROP,
                                                fillWidth = 400,
                                                fillHeight = 225,
                                            )
                                        }

                                        kids -> {
                                            null
                                        }

                                        else -> {
                                            imageUrlService.getItemImageUrl(
                                                itemId = library.itemId,
                                                imageType = ImageType.PRIMARY,
                                                fillWidth = 400,
                                                fillHeight = 225,
                                            )
                                        }
                                    }
                                LibraryArt(url, count)
                            } catch (ex: CancellationException) {
                                throw ex
                            } catch (ex: Exception) {
                                Timber.w(ex, "Browse art for %s", library.name)
                                LibraryArt(null, null)
                            }
                        _libraryArt.update { it + (library.itemId to art) }
                    }
                }
        }

        private val _state = MutableStateFlow(NavDrawerState())
        val state: StateFlow<NavDrawerState> = _state

        fun onClickDrawerItem(
            index: Int,
            item: NavDrawerItem,
        ) {
            when (item) {
                NavDrawerItem.Favorites -> {
                    setIndex(index)
                    navigationManager.navigateToFromDrawer(
                        Destination.Favorites,
                    )
                }

                NavDrawerItem.More -> {
                    setShowMore(!state.value.moreExpanded)
                }

                is ServerNavDrawerItem -> {
                    setIndex(index)
                    navigationManager.navigateToFromDrawer(item.destination)
                }
            }
        }

        fun setIndex(index: Int) {
            _state.update { it.copy(selectedIndex = index) }
        }

        fun setShowMore(value: Boolean) {
            _state.update { it.copy(moreExpanded = value) }
        }

        fun getUserImage(user: JellyfinUser): String = api.imageApi.getUserImageUrl(user.id)

        /**
         * Determine which nav drawer item should be highlighted as currently selected
         */
        fun updateSelectedIndex() {
            viewModelScope.launchDefault {
                val asDestinations =
                    buildList {
                        addAll(serviceState.value.items)
                        addAll(serviceState.value.moreItems)
                    }.map {
                        when (it) {
                            is ServerNavDrawerItem -> it.destination
                            is NavDrawerItem.Favorites -> Destination.Favorites
                            else -> null
                        }
                    }

                val backstack = navigationManager.backStack.toList().reversed()
                for (i in 0..<backstack.size) {
                    val key = backstack[i]
                    val index =
                        if (key is Destination.Home) {
                            HOME_INDEX
                        } else if (key is Destination.Search) {
                            SEARCH_INDEX
                        } else if (key is Destination.NowPlaying) {
                            NOW_PLAYING_INDEX
                        } else if (key is Destination.Games) {
                            GAMES_INDEX
                        } else if (key is Destination.MyBenflix) {
                            MY_BENFLIX_INDEX
                        } else if (key is Destination.Channels) {
                            CHANNELS_INDEX
                        } else if (key is Destination.Requests) {
                            REQUESTS_INDEX
                        } else {
                            val idx = asDestinations.indexOf(key)
                            if (idx >= 0) {
                                idx
                            } else {
                                null
                            }
                        }
                    Timber.v("Found $index => $key")
                    if (index != null) {
                        _state.update { it.copy(selectedIndex = index) }
                        break
                    }
                }
            }
        }

        fun navigateToSetup(userList: SetupDestination) {
            viewModelScope.launchDefault {
                musicService.stop()
                setupNavigationManager.navigateTo(userList)
            }
        }
    }

data class NavDrawerState(
    val selectedIndex: Int = -1,
    val moreExpanded: Boolean = false,
)

/**
 * An item that can be shown in the nav drawer
 *
 * Some are built-in such as Favorites. Others are created dynamically for libraries.
 */
sealed interface NavDrawerItem {
    val id: String

    fun name(context: Context): String

    object Favorites : NavDrawerItem {
        override val id: String
            get() = "a_favorites"

        override fun name(context: Context): String = context.getString(R.string.favorites)
    }

    object More : NavDrawerItem {
        override val id: String
            get() = "a_more"

        override fun name(context: Context): String = context.getString(R.string.more)
    }
}

/** A Browse card's picture and how many titles the library has */
data class LibraryArt(
    val imageUrl: String?,
    val count: Int?,
)

/**
 * A server provided nav drawer item, typically a library
 */
data class ServerNavDrawerItem(
    val itemId: UUID,
    val name: String,
    val destination: Destination,
    val type: CollectionType,
) : NavDrawerItem {
    override val id: String = getId(itemId)

    override fun name(context: Context): String = name

    companion object {
        fun getId(itemId: UUID) = "s_" + itemId.toServerString()
    }
}

private const val HOME_INDEX = -1
private const val SEARCH_INDEX = -2
private const val NOW_PLAYING_INDEX = -3
private const val GAMES_INDEX = -4
private const val MY_BENFLIX_INDEX = -5
private const val CHANNELS_INDEX = -6
private const val REQUESTS_INDEX = -7

/**
 * Display the top bar with [DestinationContent] below it.
 *
 * Benflix redesign: there are no tabs any more. Home has four doors (Movies, Shows, Live TV, Games),
 * and the bar only has the logo (plus the door's name inside a door), a big clock, search and your
 * picture, which opens the profile menu. Phones get the same header and no bottom menu.
 */
@Composable
fun NavDrawer(
    destination: Destination,
    preferences: UserPreferences,
    user: JellyfinUser,
    server: JellyfinServer,
    drawerState: DrawerState,
    navDrawerListState: LazyListState,
    onClearBackdrop: () -> Unit,
    modifier: Modifier = Modifier,
    viewModel: NavDrawerViewModel =
        hiltViewModel(
            LocalView.current.findViewTreeViewModelStoreOwner()!!,
            // Keyed to the server, user & Kids level to ensure its reset when switching any of them
            key = "${server.id}_${user.id}_${KidsMode.level}",
        ),
    menuViewModel: ProfileMenuViewModel = hiltViewModel(),
) {
    val focusRequester = remember { FocusRequester() }

    // Kids: Back on Home (TV) says "Press Back again to leave Benflix"; a second Back within 3 seconds leaves.
    // (It used to jump the focus up to your picture, which felt random.)
    var topBarFocused by remember { mutableStateOf(false) }
    // (TV only: phones leave on Back like any other phone app)
    val isTv = rememberIsTv()
    var leaveArmed by remember { mutableStateOf(false) }
    LaunchedEffect(leaveArmed) {
        if (leaveArmed) {
            delay(LEAVE_AGAIN_MS)
            leaveArmed = false
        }
    }
    BackHandler(enabled = (isTv && KidsMode.isActive && !leaveArmed && destination is Destination.Home)) {
        leaveArmed = true
        com.github.damontecres.wholphin.ui.components.BenflixNotices
            .pill("Press Back again to leave Glowfin")
    }
    val userImageUrl = remember(user) { viewModel.getUserImage(user) }
    // Benflix: requests waiting for the main profile to say yes or no
    hiltViewModel<RequestsBadgeViewModel>(key = "requests-badge-${user.id}")
    val requestsWaiting by RequestsWaiting.count.collectAsState()
    val kids by KidsMode.active.collectAsState()
    val easy = kids
    val updateAlert =
        com.github.damontecres.wholphin.ui.components
            .rememberUpdateAlert()
    val serverAlert =
        com.github.damontecres.wholphin.ui.components
            .rememberServerAlert()
    val readyCount =
        com.github.damontecres.wholphin.ui.components
            .rememberRequestReadyCount()

    var showMenu by remember { mutableStateOf(false) }
    var confirmSignOut by remember { mutableStateOf(false) }
    var showReport by remember { mutableStateOf(false) }
    var signInOther by remember { mutableStateOf(false) }
    val reportViewModel: com.github.damontecres.wholphin.services.ReportProblemViewModel = hiltViewModel()
    // Phones: Downloads (saved on this phone) covers the page until closed
    var downloadsOpen by remember { mutableStateOf(false) }
    LaunchedEffect(destination) { downloadsOpen = false }

    val onClickSearch = {
        viewModel.navigationManager.navigateTo(destination.search())
    }
    val onClickProfile = {
        if (easy) {
            // Kids: the picture goes straight to Who's watching
            viewModel.navigateToSetup(SetupDestination.UserList(server))
        } else {
            menuViewModel.load()
            showMenu = true
        }
    }
    val menuItems =
        buildList {
            fun go(d: Destination) {
                showMenu = false
                viewModel.navigationManager.navigateTo(d)
            }
            // Report this page (R1, Ben 2026-12-18): first in the menu, with the picture already taken
            add(
                ProfileMenuItem(
                    icon = com.github.damontecres.wholphin.ui.components.BenflixIcon.FLAG,
                    title = "Report this page",
                    line = "Picture already taken",
                    onClick = {
                        showMenu = false
                        showReport = true
                    },
                ),
            )
            // Requests has its own spot on the rail and in the phone's More sheet, so it's not repeated here
            add(
                ProfileMenuItem(
                    icon = com.github.damontecres.wholphin.ui.components.BenflixIcon.STATS,
                    title = "My watching",
                    line = "Your hours, top shows and history",
                    onClick = { go(Destination.MyBenflix) },
                ),
            )
            if (!isTv) {
                add(
                    ProfileMenuItem(
                        icon = com.github.damontecres.wholphin.ui.components.BenflixIcon.DOWNLOAD,
                        title = "Downloads",
                        line = "Shows and movies saved on this phone",
                        onClick = {
                            showMenu = false
                            downloadsOpen = true
                        },
                    ),
                )
            }
            // Easier to use e7 (Ben 2026-12-26): one line for it, right where the sign-in steps say it is
            add(
                ProfileMenuItem(
                    icon = com.github.damontecres.wholphin.ui.components.BenflixIcon.TV,
                    title = if (isTv) "Sign in a phone or TV" else "Sign in a TV",
                    line = "Type the code it shows",
                    onClick = {
                        showMenu = false
                        signInOther = true
                    },
                ),
            )
            add(
                ProfileMenuItem(
                    icon = com.github.damontecres.wholphin.ui.components.BenflixIcon.GEAR,
                    title = stringResource(R.string.settings),
                    line = "Picture, sound, subtitles, Home rows",
                    onClick = { go(Destination.Settings(PreferenceScreenOption.BASIC)) },
                ),
            )
            if (menuViewModel.isAdmin) {
                add(
                    ProfileMenuItem(
                        icon = com.github.damontecres.wholphin.ui.components.BenflixIcon.SERVER,
                        title = "Server",
                        line = "Who's watching and how Tower is doing",
                        onClick = { go(Destination.ServerStatus) },
                        note = if (serverAlert) "Check" else null,
                    ),
                )
            }
            add(
                ProfileMenuItem(
                    icon = com.github.damontecres.wholphin.ui.components.BenflixIcon.HELP,
                    title = "Help and updates",
                    line = "Guides and the latest version",
                    onClick = { go(Destination.UpdateApp) },
                    note = if (updateAlert) "Update ready" else null,
                ),
            )
            add(
                ProfileMenuItem(
                    icon = com.github.damontecres.wholphin.ui.components.BenflixIcon.SIGN_OUT,
                    title = "Sign out",
                    onClick = {
                        showMenu = false
                        confirmSignOut = true
                    },
                    apart = true,
                ),
            )
        }
    if (showMenu) {
        val minutes by menuViewModel.minutes.collectAsState()
        ProfileMenu(
            user = user,
            userImageUrl = userImageUrl,
            minutesWatched = minutes,
            items = menuItems,
            onSwitchProfile = {
                showMenu = false
                viewModel.navigateToSetup(SetupDestination.UserList(server))
            },
            onDismissRequest = { showMenu = false },
        )
    }
    if (showReport) {
        com.github.damontecres.wholphin.ui.components.DialogPopup(
            showDialog = true,
            title = "Report this page",
            dialogItems =
                APP_PROBLEMS.map { problem ->
                    com.github.damontecres.wholphin.ui.components.DialogItem(
                        headlineContent = { androidx.tv.material3.Text(problem) },
                        onClick = {
                            showReport = false
                            val held =
                                com.github.damontecres.wholphin.util.ScreenSnap
                                    .takeHeld()
                            val where = held?.where ?: reportWhere(destination)
                            reportViewModel.report(null, where, problem, where, held?.picture)
                        },
                    )
                },
            onDismissRequest = { showReport = false },
            waitToLoad = false,
        )
    }
    if (signInOther) {
        com.github.damontecres.wholphin.ui.preferences
            .BenflixQuickConnect(onDismiss = { signInOther = false })
    }
    if (confirmSignOut) {
        com.github.damontecres.wholphin.ui.components.ConfirmDialog(
            title = "Sign out of Glowfin?",
            body = "You'll need your password to sign in again on this ${if (isTv) "TV" else "phone"}.",
            onCancel = { confirmSignOut = false },
            onConfirm = {
                confirmSignOut = false
                menuViewModel.signOut()
            },
        )
    }

    // Navigation redesign (Nov 2026): the doors the rail and the phone's bar show for this profile
    val context = androidx.compose.ui.platform.LocalContext.current
    LaunchedEffect(Unit) {
        com.github.damontecres.wholphin.ui.door.DoorPlaces
            .load(context)
    }
    val railDoors =
        remember(kids) {
            when {
                // Glowfin K1 (ui-17): Kids gets Home, Movies and Shows only
                kids -> com.github.damontecres.wholphin.ui.main.KidsDoors

                // Anime isn't in this list: it has its own spot just under Shows (showAnime)
                else -> BenflixDoor.entries.filter { it != BenflixDoor.ANIME }
            }
        }
    val nav = viewModel.navigationManager
    // Speed check (Ben 2026-11-28): the pages under this one, looked up once. Watching the live list meant the page
    // you were leaving rebuilt its whole side menu and header at the very moment the next page was being drawn.
    val stack =
        remember(destination) {
            androidx.compose.runtime.snapshots.Snapshot.withoutReadObservation {
                val all = nav.backStack.toList()
                val at = all.lastIndexOf(destination)
                if (at >= 0) all.subList(0, at + 1) else all
            }
        }
    // The spot lit in the menu and the phone bar: this page's, or the page it was opened from (Ben 2026-12-18)
    val litAs = remember(stack) { litMenuFor(destination, stack) }
    val goPlace: (BenflixDoor, String) -> Unit = { door, key ->
        val frame =
            com.github.damontecres.wholphin.ui.door.DoorPlaces
                .frame(door)
        if (frame != null && destination.isDoorRoot() && destination.door() == door) {
            if (frame.section == key && key == com.github.damontecres.wholphin.ui.door.DOOR_HOME) frame.toTop() else frame.pick(key)
        } else {
            if (key != com.github.damontecres.wholphin.ui.door.DOOR_HOME) {
                com.github.damontecres.wholphin.ui.door.DoorPlaces
                    .openLater(door, key)
            }
            nav.navigateToFromDrawer(door.destination())
        }
    }
    val profileItems = if (easy) null else menuItems
    val minutes by menuViewModel.minutes.collectAsState()
    val onProfileTap = {
        if (easy) {
            viewModel.navigateToSetup(SetupDestination.UserList(server))
        } else {
            menuViewModel.load()
        }
    }
    val onSwitchProfile = { viewModel.navigateToSetup(SetupDestination.UserList(server)) }
    // Ben 2026-11-18 (approved profile-page-1): your picture opens the full Me page instead of a pop-up
    val meModel =
        profileItems?.let {
            MeModel(
                user = user,
                userImageUrl = userImageUrl,
                minutesWatched = minutes,
                items = it,
                onSwitchProfile = onSwitchProfile,
                isAdmin = menuViewModel.isAdmin,
                serverNeedsYou = serverAlert,
                updateReady = updateAlert,
                go = { nav.replaceTop(it) },
            )
        }
    val snapScope = rememberCoroutineScope()
    val openMe: () -> Unit = {
        menuViewModel.load()
        MeFocus.picks++
        // Light Trails: on a TV your picture opens My watching, with the words for Settings, Server, Help and Update above it
        if (isTv && destination.isMePage()) {
            if (destination !is Destination.MyBenflix) nav.replaceTop(Destination.MyBenflix)
        } else if (destination !is Destination.Me) {
            // Report this page (R1 R2, Ben 2026-12-18): the picture and the place are kept before the Me page opens,
            // so Report this page there is about the page you came from
            val from = reportWhere(destination)
            snapScope.launch {
                com.github.damontecres.wholphin.util.ScreenSnap
                    .hold(where = from)
                if (isTv) nav.navigateToFromDrawer(Destination.MyBenflix) else nav.navigateTo(Destination.Me)
            }
        }
    }
    val config = androidx.compose.ui.platform.LocalConfiguration.current
    // Phones turned sideways and tablets use the TV layout, with the rail always open (approved ix-sideways)
    val wide = isTv || config.screenWidthDp > config.screenHeightDp

    if (!wide) {
        var moreOpen by remember { mutableStateOf(false) }
        var placesFor by remember { mutableStateOf<BenflixDoor?>(null) }
        val phoneAnime = !kids && BenflixDoor.SHOWS in railDoors
        val tabs = remember(railDoors, phoneAnime, kids) { phoneTabs(railDoors, anime = phoneAnime, kids = kids) }
        val placesDoor = destination.door()?.takeIf { destination.isDoorRoot() }
        // Going to another page always closes More
        LaunchedEffect(destination) { moreOpen = false }
        val morePage: @Composable (Modifier) -> Unit = { pageModifier ->
            val tabDoors = tabs.mapNotNull { it.door }
            val saved =
                com.github.damontecres.wholphin.ui.downloads
                    .rememberSavedCount()
            PhoneMorePage(
                doors = railDoors.filter { it !in tabDoors },
                showSearch = !kids,
                showRequests = !kids,
                showMyList = !kids,
                requestsNote =
                    when {
                        requestsWaiting > 0 -> "$requestsWaiting waiting"
                        readyCount > 0 -> "$readyCount ready"
                        else -> null
                    },
                user = user,
                userImageUrl = if (kids) null else userImageUrl,
                userName =
                    when {
                        kids -> KidsMode.displayName
                        else -> user.name.orEmpty()
                    },
                onUpdate =
                    if (updateAlert && !kids) {
                        {
                            moreOpen = false
                            nav.navigateTo(Destination.UpdateApp)
                        }
                    } else {
                        null
                    },
                onMe =
                    meModel?.let {
                        {
                            moreOpen = false
                            openMe()
                        }
                    },
                onDoor = { door ->
                    moreOpen = false
                    goPlace(door, com.github.damontecres.wholphin.ui.door.DOOR_HOME)
                },
                onSearch = {
                    moreOpen = false
                    onClickSearch()
                },
                onRequests = {
                    moreOpen = false
                    nav.navigateTo(Destination.Requests)
                },
                onMyList = {
                    moreOpen = false
                    nav.navigateTo(Destination.Favorites)
                },
                onDownloads =
                    if (kids) {
                        null
                    } else {
                        {
                            moreOpen = false
                            downloadsOpen = true
                        }
                    },
                downloadsNote = if (saved > 0) "$saved saved" else null,
                onSwitchProfile = {
                    moreOpen = false
                    onSwitchProfile()
                },
                modifier = pageModifier,
            )
        }
        Column(modifier = modifier) {
            if (downloadsOpen) {
                com.github.damontecres.wholphin.ui.downloads.DownloadsPage(
                    onClose = { downloadsOpen = false },
                    modifier =
                        Modifier
                            .weight(1f)
                            .fillMaxWidth(),
                )
            } else {
                // Calm X1 (Ben 2026-12-02): More is a full calm page over the page you were on (which keeps its place),
                // with the bar still along the bottom
                androidx.compose.foundation.layout.Box(
                    Modifier
                        .weight(1f)
                        .fillMaxWidth(),
                ) {
                    // Calm X2 (Ben 2026-12-02): a phone title page's picture runs to the top edge, with a small round
                    // Back over it instead of the "‹ Movies" pill and the where-am-I line
                    val calmTitle =
                        GlowfinTheme.calm &&
                            destination.fullBleed() &&
                            (destination is Destination.MediaItem || destination is Destination.SeriesOverview) &&
                            stack.size >= 2
                    // Easier to use e5 (Ben 2026-12-26): Search is one tap away on the five pages along the bottom bar
                    // (the bar stays as Ben set it, and More keeps its Search too)
                    val openSearch: (() -> Unit)? =
                        if (!kids && destination.hasPhoneSearch()) {
                            { nav.navigateTo(Destination.Search()) }
                        } else {
                            null
                        }
                    Column(Modifier.fillMaxSize()) {
                        // (Server draws its own name, on its own colour)
                        if (!calmTitle && destination !is Destination.ServerStatus) {
                            BenflixPhonePageHeader(
                                onSearch = openSearch,
                                destination = destination,
                                stack = stack,
                                onBack = { nav.goBack() },
                                onPick = { nav.goBackTo(it) },
                                onPlaces =
                                    placesDoor
                                        ?.takeIf { door ->
                                            // Pages with tabs along their top have no places sheet (Ben 2026-11-18: all of them)
                                            !door.hasPageTabs() &&
                                                com.github.damontecres.wholphin.ui.door.DoorPlaces
                                                    .of(door)
                                                    .size > 1
                                        }?.let { door -> { placesFor = door } },
                            )
                        }
                        DestinationContent(
                            destination = destination,
                            preferences = preferences,
                            onClearBackdrop = onClearBackdrop,
                            me = meModel,
                            modifier =
                                Modifier
                                    .weight(1f)
                                    .fillMaxWidth()
                                    .padding(
                                        start = if (destination.ownPhoneEdges()) 0.dp else 16.dp,
                                        end = if (destination.ownPhoneEdges()) 0.dp else 8.dp,
                                    ),
                        )
                        // Benflix music: a slim bar along the bottom while music plays
                        if (destination !is Destination.NowPlaying) {
                            com.github.damontecres.wholphin.ui.music
                                .MusicMiniBar()
                        }
                        // Benflix Books: the same slim bar while an audiobook plays
                        if (destination !is Destination.AudiobookPlayer) {
                            com.github.damontecres.wholphin.ui.books
                                .AudiobookMiniBar()
                        }
                        // Calm W9 Quick Join, always the lowest bar (X6, music sits above it): a slim Join bar while
                        // a TV game waits for players (not on Games,
                        // which shows its own Join card, or inside a game)
                        if (destination !is Destination.Games &&
                            destination !is Destination.PartyJoin &&
                            destination !is Destination.EmberRoad
                        ) {
                            com.github.damontecres.wholphin.ui.games
                                .QuickJoinBar()
                        }
                    }
                    // Home has no name line, so there it sits beside Home's own words
                    if (destination is Destination.Home && !moreOpen && openSearch != null) {
                        PhoneSearchButton(openSearch, Modifier.align(Alignment.TopEnd).padding(top = 11.dp, end = 12.dp))
                    }
                    if (calmTitle && !moreOpen) RoundBack(onClick = { nav.goBack() }, modifier = Modifier.padding(12.dp))
                    if (moreOpen) {
                        BackHandler { moreOpen = false }
                        morePage(Modifier.fillMaxSize())
                    }
                }
            }
            if (!downloadsOpen) {
                // Navigation redesign: Home, Movies, Shows, Anime and More along the bottom (not over the players)
                if (destination !is Destination.NowPlaying && destination !is Destination.AudiobookPlayer) {
                    PhoneBottomBar(
                        tabs = tabs,
                        selected = if (moreOpen) TAB_MORE else phoneTabFor(litAs, tabs),
                        moreDot = updateAlert && !kids,
                        onTab = { tab ->
                            val sameHome = tab.key == TAB_HOME && destination is Destination.Home
                            val sameDoor = tab.door != null && destination.isDoorRoot() && destination.door() == tab.door
                            when {
                                // Easier to use 27 (Ben 2026-12-26): far down the page you're in, the first tap goes to its top
                                !moreOpen && (sameHome || sameDoor) && TapAgain.toTop() -> {
                                    Unit
                                }

                                tab.key == TAB_HOME -> {
                                    moreOpen = false
                                    nav.goToHome()
                                }

                                tab.key == TAB_MORE -> {
                                    menuViewModel.load()
                                    moreOpen = true
                                }

                                // Glowfin: every page has its tabs on the page itself, so tapping
                                // their bar spot again just goes back to the top of For you
                                tab.door != null && tab.door == placesDoor && !tab.door.hasPageTabs() -> {
                                    // Tapping the door's tab again slides up its places (approved rx-phonepanel)
                                    placesFor = tab.door
                                }

                                tab.door != null -> {
                                    moreOpen = false
                                    goPlace(tab.door, com.github.damontecres.wholphin.ui.door.DOOR_HOME)
                                }
                            }
                        },
                    )
                }
            }
        }
        placesFor?.let { door ->
            PhonePlacesSheet(
                door = door,
                places =
                    com.github.damontecres.wholphin.ui.door.DoorPlaces
                        .of(door),
                onPlace = { key ->
                    placesFor = null
                    goPlace(door, key)
                },
                onDismiss = { placesFor = null },
            )
        }
        return
    }
    // (Light Trails, TV: the pages behind your picture have words in the clock's row too)
    val lightMe = isTv && destination.isMePage()
    val underBar = destination.underTopBar() || lightMe
    // Benflix remote shortcuts (hold Back for Home, Play plays, Search, page jumps)
    val focusManager = androidx.compose.ui.platform.LocalFocusManager.current
    val shortcutScope = rememberCoroutineScope()
    LaunchedEffect(destination) { RemoteShortcuts.focused = null }
    // The header's own height: 18 above, 6 below, and the row itself
    val barHeight = 24.dp + TopNavBarHeight * (if (easy) 1.2f else 1f)
    val alwaysOpen = !isTv
    // Light Trails: everyone but Kids has the slim menu. Icons only on a TV (Ben 2026-12-24), names over the page's
    // edge while the remote is in it; names all the time on a wide touch screen, or when picked in Settings > Look
    val namesAlways = preferences.appPreferences.benflixPreferences.menuNamesAlways
    val railWidth =
        when {
            !kids -> if (alwaysOpen || namesAlways) lightMenuWidth else LightMenuIconsWidth
            alwaysOpen -> railOpenWidth(easy)
            else -> railTuckedWidth(easy)
        }
    val contentFocus = remember { FocusRequester() }
    // The tab bar rule: Down from the header (music pill, clock row) goes into a page drawn under it
    val pageEntry = remember(destination) { FocusRequester() }
    // One side menu for the whole app (speed + navigation check, finding 12): this page only says what it shows
    val shared = LocalSharedRail.current
    val railControl = shared?.control ?: remember { RailControl() }
    // ☰ Menu: a short press opens the rail, holding it opens your profile panel (approved ix-holdmenu)
    var menuHeld by remember { mutableStateOf(false) }
    // Light Trails: Back never goes in circles. A page inside another one goes back to it; a main page goes to its top
    // (the page does that itself), then into the menu, then Home, then it asks to close Glowfin.
    val mainPage = destination is Destination.Home || (stack.size <= 2 && destination.lightsMenu())
    var askToLeave by remember { mutableStateOf(false) }
    var leaving by remember { mutableStateOf(false) }
    BackHandler(enabled = isTv && !kids && mainPage && !railControl.menuOpen && !leaving) { railControl.open() }
    if (askToLeave) {
        LeaveGlowfin(
            onStay = { askToLeave = false },
            onClose = {
                askToLeave = false
                leaving = true
            },
        )
    }
    LeaveNow(leaving, onDone = { leaving = false })
    // From the menu, every page opens straight on top of Home, so Back never walks through the pages you had before
    val fromMenu: (Destination) -> Unit = { d -> if (kids || !isTv) nav.navigateTo(d) else nav.navigateToFromDrawer(d) }
    val railModel =
        RailModel(
            kids = kids,
            mainPage = mainPage,
            onLeave = { askToLeave = true },
            leaving = leaving,
            requestsNote =
                when {
                    requestsWaiting > 0 -> "$requestsWaiting waiting for a yes"
                    readyCount > 0 -> "$readyCount ready to watch"
                    else -> null
                },
            destination = destination,
            litAs = litAs,
            doors = railDoors,
            showSearch = !kids,
            showRequests = !kids,
            showSettings = !kids,
            requestsCount = if (requestsWaiting > 0) requestsWaiting else readyCount,
            user = user,
            userImageUrl = userImageUrl,
            big = easy,
            alwaysOpen = alwaysOpen,
            namesAlways = namesAlways,
            profileItems = profileItems,
            minutesWatched = minutes,
            onHome = { nav.goToHome() },
            onSearch = { fromMenu(destination.search()) },
            onRequests = { fromMenu(Destination.Requests) },
            onPlace = goPlace,
            onItem = { nav.navigateTo(it.destination()) },
            onProfile = onProfileTap,
            onSwitchProfile = onSwitchProfile,
            showAnime = !kids && BenflixDoor.SHOWS in railDoors,
            onAnime = { goPlace(BenflixDoor.ANIME, com.github.damontecres.wholphin.ui.door.DOOR_HOME) },
            onMe = openMe,
            updateReady = updateAlert && !kids,
            onUpdate = { fromMenu(Destination.UpdateApp) },
            isTop = { nav.backStack.lastOrNull() == destination },
        )
    val pushPx = with(androidx.compose.ui.platform.LocalDensity.current) { railPush(easy).toPx() }
    val railPushNow: () -> Float =
        remember(railControl, pushPx, alwaysOpen, kids) {
            { if (alwaysOpen || !kids) 0f else (railControl.fade?.value ?: 0f) * pushPx }
        }
    val header: @Composable () -> Unit = {
        BenflixPageHeader(
            destination = destination,
            stack = stack,
            onBack = { nav.goBack() },
            onPick = { nav.goBackTo(it) },
            showClock = preferences.appPreferences.interfacePreferences.showClock,
            big = easy,
            overPicture = underBar,
            downTarget = if (underBar) LocalTopBarDown.current else null,
            showBack = !isTv,
            pageDown = if (underBar) pageEntry else null,
            modifier = Modifier.onFocusChanged { topBarFocused = it.hasFocus },
        )
    }
    val onKey: (androidx.compose.ui.input.key.KeyEvent) -> Boolean = { event ->
        val native = event.nativeKeyEvent
        if (RemoteShortcuts.onKey(
                native = native,
                destination = destination,
                kids = kids,
                focusManager = focusManager,
                scope = shortcutScope,
                goHome = { nav.goToHome() },
                openSearch = onClickSearch,
                play = { viewModel.quickPlay(it) },
                musicHold = { viewModel.musicHold(kids) },
                musicTap = { viewModel.musicTap() },
            )
        ) {
            true
        } else if (native.keyCode == android.view.KeyEvent.KEYCODE_MENU) {
            if (native.action == android.view.KeyEvent.ACTION_DOWN) {
                if (native.repeatCount == 0) menuHeld = false
                if (native.repeatCount == MENU_HOLD_REPEATS) {
                    menuHeld = true
                    railControl.openProfile()
                }
            } else if (native.action == android.view.KeyEvent.ACTION_UP && !menuHeld) {
                railControl.open()
            }
            true
        } else {
            false
        }
    }
    val isTop = railModel.isTop
    if (shared != null) {
        // (after every redraw of this page, so the menu always has this page's newest buttons)
        androidx.compose.runtime.SideEffect {
            if (isTop()) {
                shared.model = railModel
                shared.contentFocus = contentFocus
                shared.onKey = onKey
                shared.keysFor = destination
            }
        }
    }
    Box(modifier = if (shared == null) modifier.onPreviewKeyEvent(onKey) else modifier) {
        Box(
            Modifier
                .fillMaxSize()
                .padding(start = railWidth)
                // Side menu A (Ben 2026-11-24, like Wholphin): the open menu pushes the page right. Only the layer
                // moves (read while drawing), so the page is never measured again during the slide.
                .graphicsLayer { translationX = railPushNow() }
                // (the page that is fading away never speaks for the page showing now)
                .onFocusChanged { if (it.hasFocus || isTop()) railControl.contentFocused = it.hasFocus }
                .focusRequester(contentFocus)
                .focusRestorer()
                // The tab bar rule (Ben 2026-12-04): the page is ONE focus group. Without it, "put the remote back
                // where it was" leaked onto every box of every page, so moving Down into a page's rows could bounce
                // the remote straight back to the tab or button it came from (Requests' Search line).
                .focusGroup(),
        ) {
            CompositionLocalProvider(
                LocalRailBleed provides if (alwaysOpen) 0.dp else railWidth,
                LocalRailPush provides railPushNow,
                LocalMeModel provides meModel,
            ) {
                if (downloadsOpen) {
                    com.github.damontecres.wholphin.ui.downloads.DownloadsPage(
                        onClose = { downloadsOpen = false },
                        modifier = Modifier.fillMaxSize(),
                    )
                } else if (underBar) {
                    // Door pages: the picture goes up behind the header, so the header sits on top of the page
                    val topBarDown = remember(destination) { TopBarDown() }
                    Box(Modifier.fillMaxSize()) {
                        CompositionLocalProvider(LocalTopBarOverlap provides barHeight, LocalTopBarDown provides topBarDown) {
                            Column(Modifier.fillMaxSize()) {
                                DestinationContent(
                                    destination = destination,
                                    preferences = preferences,
                                    onClearBackdrop = onClearBackdrop,
                                    me = meModel,
                                    modifier =
                                        Modifier
                                            .fillMaxWidth()
                                            .weight(1f)
                                            .focusRequester(pageEntry)
                                            .padding(
                                                start = pageStart(destination, isTv),
                                                end = if (destination.fullBleed() || lightMe) 0.dp else 16.dp,
                                            ),
                                )
                            }
                            header()
                        }
                    }
                } else {
                    Column(Modifier.fillMaxSize()) {
                        header()
                        DestinationContent(
                            destination = destination,
                            preferences = preferences,
                            onClearBackdrop = onClearBackdrop,
                            me = meModel,
                            modifier =
                                Modifier
                                    .fillMaxWidth()
                                    .weight(1f)
                                    .padding(
                                        start = pageStart(destination, isTv),
                                        end = if (destination.fullBleed()) 0.dp else 16.dp,
                                    ),
                        )
                    }
                }
            }
        }
        if (shared == null) {
            SideMenu(
                model = railModel,
                contentFocus = contentFocus,
                control = railControl,
            )
        }
    }
}

/** "Report this page" from the profile menu (Ben 2026-12-18, R2): reasons that fit any page */
internal val APP_PROBLEMS =
    listOf(
        "Looks wrong",
        "A button does nothing",
        "Wrong name, picture or info",
        "Slow to move",
        "Won't play",
        "The app closed by itself",
        "Something else",
    )

/** Search from the side menu: on Requests it looks for things to ask for (its own Search word is gone from the top) */
private fun Destination.search() = Destination.Search(requests = this is Destination.Requests)

/**
 * Report this page (R2): where the report was sent from, in words, with the title lit on screen.
 * "Movies (lit: Dune)", "Show page (lit: Overlord S4 E10 ...)", "Settings: Look".
 */
internal fun reportWhere(destination: Destination): String {
    val page =
        when (destination) {
            is Destination.Home -> {
                "Home"
            }

            is Destination.MoviesDoor -> {
                "Movies"
            }

            is Destination.ShowsDoor -> {
                "Shows"
            }

            is Destination.AnimeDoor -> {
                "Anime"
            }

            is Destination.MusicDoor -> {
                "Music"
            }

            is Destination.BooksDoor -> {
                "Books"
            }

            is Destination.Games -> {
                "Games"
            }

            is Destination.Channels -> {
                "Live TV"
            }

            is Destination.Requests -> {
                "Requests"
            }

            is Destination.Search -> {
                if (destination.requests) "Requests search" else "Search"
            }

            is Destination.SeriesOverview -> {
                "Show page"
            }

            is Destination.MediaItem -> {
                "Title page"
            }

            is Destination.Settings -> {
                "Settings: ${destination.screen.name.lowercase().replace('_', ' ')}"
            }

            is Destination.Me -> {
                "Me"
            }

            is Destination.MyBenflix -> {
                "My watching"
            }

            is Destination.ServerStatus -> {
                "Server"
            }

            is Destination.UpdateApp, is Destination.Help -> {
                "Help and updates"
            }

            else -> {
                destination::class
                    .simpleName
                    .orEmpty()
                    .replace(Regex("([a-z])([A-Z])"), "$1 $2")
                    .ifBlank { "Glowfin app" }
            }
        }
    val lit =
        com.github.damontecres.wholphin.util.ScreenSnap.litTitle
            ?.takeIf { it.isNotBlank() && destination !is Destination.Settings && destination !is Destination.ServerStatus }
    return if (lit != null) "$page (lit: $lit)" else page
}

/** Holding Menu: Android repeats the key while held; this many repeats is about half a second */
private const val MENU_HOLD_REPEATS = 10

val DrawerState.isOpen: Boolean get() = this.currentValue.isOpen

val DrawerValue.isOpen: Boolean get() = this == DrawerValue.Open

private const val LEAVE_AGAIN_MS = 3_000L

/** Pages that don't draw edge to edge start this far right of the rail */
private val PAGE_START = 24.dp

/**
 * Ben 2026-11-21: Requests has its own 16 side margin on every tab, so with [PAGE_START] on top it sat well
 * right of Movies and Shows. It starts right at the rail now and lines up with them.
 */
private fun pageStart(
    destination: Destination,
    isTv: Boolean,
) = when {
    destination.fullBleed() || destination is Destination.Requests || (isTv && destination.isMePage()) -> 0.dp

    // Seen on the robot's TV pictures (2026-12-15): Settings, Help and Me set their own left edge, and with
    // [PAGE_START] on top their words sat 24 to 40 dp right of the left line every other page keeps
    isTv && destination.setsOwnLeftLine() -> 0.dp

    else -> PAGE_START
}

/** Phones: the pages that keep their own room at the sides */
private fun Destination.ownPhoneEdges() = (fullBleed() && this !is Destination.Requests) || this is Destination.UpdateApp

internal fun Destination.setsOwnLeftLine() =
    this is Destination.Me ||
        this is Destination.UpdateApp ||
        (this is Destination.Settings && screen == PreferenceScreenOption.BASIC)
