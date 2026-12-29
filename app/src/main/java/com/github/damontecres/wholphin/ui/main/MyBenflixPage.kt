package com.github.damontecres.wholphin.ui.main

import androidx.compose.foundation.focusGroup
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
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
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import androidx.tv.material3.ButtonDefaults
import androidx.tv.material3.MaterialTheme
import androidx.tv.material3.Text
import com.github.damontecres.wholphin.data.ServerRepository
import com.github.damontecres.wholphin.data.model.BaseItem
import com.github.damontecres.wholphin.services.DiskCache
import com.github.damontecres.wholphin.services.KidsMode
import com.github.damontecres.wholphin.services.NavigationManager
import com.github.damontecres.wholphin.ui.HomeItemFields
import com.github.damontecres.wholphin.ui.components.LoadingPage
import com.github.damontecres.wholphin.ui.nav.Destination
import com.github.damontecres.wholphin.ui.nav.MeFrame
import com.github.damontecres.wholphin.ui.nav.MeSpot
import com.github.damontecres.wholphin.ui.nav.startOn
import com.github.damontecres.wholphin.ui.setup.UserIconCardImage
import com.github.damontecres.wholphin.ui.theme.BenflixSpace
import com.github.damontecres.wholphin.ui.theme.BenflixType
import com.github.damontecres.wholphin.ui.theme.Button
import com.github.damontecres.wholphin.util.WholphinDispatchers
import com.github.damontecres.wholphin.util.launch
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.sync.withLock
import kotlinx.serialization.builtins.ListSerializer
import org.jellyfin.sdk.api.client.ApiClient
import org.jellyfin.sdk.api.client.extensions.imageApi
import org.jellyfin.sdk.api.client.extensions.itemsApi
import org.jellyfin.sdk.model.api.BaseItemKind
import org.jellyfin.sdk.model.api.ItemFilter
import org.jellyfin.sdk.model.api.ItemSortBy
import org.jellyfin.sdk.model.api.SortOrder
import org.jellyfin.sdk.model.api.request.GetItemsRequest
import timber.log.Timber
import javax.inject.Inject

@HiltViewModel
class MyBenflixViewModel
    @Inject
    constructor(
        private val api: ApiClient,
        val serverRepository: ServerRepository,
        val navigationManager: NavigationManager,
        private val requestReady: RequestReadyService,
        private val diskCache: DiskCache,
    ) : ViewModel() {
        /** The profile picture, the same one the top bar shows */
        fun userImageUrl(userId: java.util.UUID): String = api.imageApi.getUserImageUrl(userId)

        private val _rows = MutableStateFlow<List<HubRow>?>(null)

        companion object {
            /** Last time's rows per person and profile, so the page shows at once when opened again */
            private val lastRows = java.util.concurrent.ConcurrentHashMap<String, List<HubRow>>()

            // Continue watching lives on Home, so it isn't repeated here
            private val ROW_TITLES = listOf("My List", REQUESTS_ROW, "You liked", "Watched lately")

            private const val SAVED = "my-watching-"
            private const val SAVED_MAX_AGE_MS = 14L * 24 * 60 * 60 * 1000
            private val SAVED_ROWS = ListSerializer(HubRow.serializer())

            /** Benflix: things you asked for in Requests that are now on Benflix, newest first */
            const val REQUESTS_ROW = "Your requests are here"
        }

        val rows: StateFlow<List<HubRow>?> = _rows

        fun load() {
            val userId = serverRepository.currentUser?.id ?: return
            // Kids each keep their own saved rows, so no grown-up lists flash up
            val rowsKey = "$userId-${KidsMode.level}-false"
            // Last time's rows are there from the very first picture of the page
            lastRows[rowsKey]?.let { _rows.value = it }
            viewModelScope.launch(WholphinDispatchers.IO) {
                // The first time after the app started they come from the TV's own storage (Ben 2026-12-28: slow to load)
                if (lastRows[rowsKey] == null) {
                    diskCache.read(SAVED + rowsKey, SAVED_ROWS, SAVED_MAX_AGE_MS)?.takeIf { it.isNotEmpty() }?.let {
                        lastRows[rowsKey] = it
                        _rows.value = it
                    }
                }

                // Null = the server didn't answer, so last time's row stays
                suspend fun safe(block: suspend () -> List<BaseItem>): List<BaseItem>? =
                    try {
                        block()
                    } catch (ex: CancellationException) {
                        throw ex
                    } catch (ex: Exception) {
                        Timber.w(ex, "My Benflix row failed")
                        null
                    }

                fun request(
                    filters: List<ItemFilter>? = null,
                    sortBy: ItemSortBy,
                    isPlayed: Boolean? = null,
                    types: List<BaseItemKind> = listOf(BaseItemKind.MOVIE, BaseItemKind.SERIES),
                ) = GetItemsRequest(
                    userId = userId,
                    includeItemTypes = types,
                    recursive = true,
                    filters = filters,
                    isPlayed = isPlayed,
                    sortBy = listOf(sortBy),
                    sortOrder = listOf(SortOrder.DESCENDING),
                    limit = ROW_MAX,
                    fields = HomeItemFields,
                    // Counting everything makes Jellyfin much slower and the page doesn't need it
                    enableTotalRecordCount = false,
                )
                // Each row as soon as it's ready
                val loaders: List<suspend () -> List<BaseItem>?> =
                    listOf(
                        suspend {
                            safe {
                                api.itemsApi
                                    .getItems(request(filters = listOf(ItemFilter.IS_FAVORITE), sortBy = ItemSortBy.DATE_CREATED))
                                    .content.items
                                    .map { BaseItem(it) }
                            }
                        },
                        suspend {
                            safe {
                                if (KidsMode.isActive) return@safe emptyList()
                                // Look again (at most once a minute), then the red number goes since you're here
                                requestReady.refresh()
                                requestReady.markAllSeen()
                                val order = requestReady.ready.value.mapNotNull { it.jellyfinId }
                                if (order.isEmpty()) return@safe emptyList()
                                val found =
                                    api.itemsApi
                                        .getItems(
                                            GetItemsRequest(
                                                userId = userId,
                                                ids = order,
                                                fields = HomeItemFields,
                                                enableTotalRecordCount = false,
                                            ),
                                        ).content.items
                                        .associateBy { it.id }
                                order.mapNotNull { id -> found[id]?.let { BaseItem(it) } }
                            }
                        },
                        suspend {
                            safe {
                                api.itemsApi
                                    .getItems(request(filters = listOf(ItemFilter.LIKES), sortBy = ItemSortBy.DATE_PLAYED))
                                    .content.items
                                    .map { BaseItem(it) }
                            }
                        },
                        suspend {
                            safe {
                                api.itemsApi
                                    .getItems(
                                        request(
                                            sortBy = ItemSortBy.DATE_PLAYED,
                                            isPlayed = true,
                                            types = listOf(BaseItemKind.MOVIE, BaseItemKind.EPISODE),
                                        ),
                                    ).content.items
                                    .map { BaseItem(it, true) }
                            }
                        },
                    )
                val slots = arrayOfNulls<HubRow>(loaders.size)
                val lock = kotlinx.coroutines.sync.Mutex()
                coroutineScope {
                    loaders.forEachIndexed { index, loader ->
                        launch {
                            val items = loader()
                            lock.withLock {
                                // Keep last time's row in its place until the new one arrives
                                val previous = lastRows[rowsKey].orEmpty()
                                slots[index] =
                                    if (items != null) {
                                        HubRow(ROW_TITLES[index], items)
                                    } else {
                                        previous.firstOrNull { it.title == ROW_TITLES[index] }
                                    }
                                val shown =
                                    slots.mapIndexed { i, r -> r ?: previous.firstOrNull { it.title == ROW_TITLES[i] } }
                                val visible = shown.filterNotNull().filter { it.items.isNotEmpty() }
                                if (visible.isNotEmpty()) _rows.value = visible
                            }
                        }
                    }
                }
                val done = slots.filterNotNull().filter { it.items.isNotEmpty() }
                lastRows[rowsKey] = done
                _rows.value = done
                diskCache.write(SAVED + rowsKey, SAVED_ROWS, done)
            }
        }
    }

/**
 * Your own corner of Benflix on the TV: who's watching, what you're in the middle of,
 * your list, what you liked and what you watched lately
 */
@OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)
@Composable
fun MyBenflixPage(
    modifier: Modifier = Modifier,
    viewModel: MyBenflixViewModel = hiltViewModel(),
    bedtimeViewModel: BedtimeViewModel = hiltViewModel(),
) {
    LaunchedEffect(Unit) { viewModel.load() }
    val rows by viewModel.rows.collectAsState()
    val user by viewModel.serverRepository.currentUserFlow.collectAsState(null)
    val kids by KidsMode.active.collectAsState()
    var showParentPin by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) { bedtimeViewModel.refreshPin() }
    // Benflix phones: My Benflix is a page of its own (libraries and extras on it), and it all scrolls together
    val phoneMenu = LocalPhoneMenu.current
    if (phoneMenu != null &&
        !com.github.damontecres.wholphin.ui.touch
            .rememberIsTv()
    ) {
        val name =
            if (kids) {
                KidsMode.displayName
            } else {
                user?.name.orEmpty()
            }
        if (showParentPin) {
            ParentalControlsDialog(onDismiss = { showParentPin = false }, viewModel = bedtimeViewModel)
        }
        HubRows(
            rows = rows.orEmpty(),
            onClickItem = { viewModel.navigationManager.navigateTo(it.destination()) },
            modifier = modifier,
            autoFocus = false,
            header = {
                Column(verticalArrangement = Arrangement.spacedBy(18.dp)) {
                    PhoneMyBenflixHeader(
                        menu = phoneMenu,
                        userId = user?.id,
                        name = name.orEmpty(),
                        userImageUrl = if (kids) null else user?.let { remember(it.id) { viewModel.userImageUrl(it.id) } },
                        kids = kids,
                        onClickParents = { showParentPin = true },
                    )
                    Button(
                        onClick = { viewModel.navigationManager.navigateTo(WatchHistoryPage) },
                        scale = ButtonDefaults.scale(focusedScale = 1f),
                    ) {
                        Text("Watch history")
                    }
                    if (!KidsMode.isActive) {
                        WeekWatchingCard()
                        MonthStatsCard()
                        com.github.damontecres.wholphin.ui.music
                            .MusicStatsCard()
                    }
                    when {
                        rows == null -> {
                            LoadingPage(Modifier.fillMaxWidth().height(120.dp), focusEnabled = false)
                        }

                        rows?.isEmpty() == true -> {
                            Text(
                                text = "Nothing here yet. Add things to My List or give them a thumbs up.",
                                fontSize = BenflixType.body,
                            )
                        }
                    }
                }
            },
        )
        return
    }
    // TV: the name, week card and buttons scroll up with the rows, so the rows get the whole screen
    // (before, the rows were squeezed into the bit left at the bottom and their names were cut off)
    val top: @Composable () -> Unit = {
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(16.dp),
                modifier = Modifier.padding(top = 12.dp, start = 8.dp),
            ) {
                user?.let {
                    UserIconCardImage(
                        id = it.id,
                        name =
                            if (kids) {
                                KidsMode.displayName
                            } else {
                                it.name
                            },
                        imageUrl = if (kids) null else remember(it.id) { viewModel.userImageUrl(it.id) },
                        modifier = Modifier.size(56.dp),
                    )
                }
                Column {
                    // (the lit word at the top already says My watching)
                    Text(
                        text =
                            if (kids) {
                                KidsMode.displayName
                            } else {
                                user?.name.orEmpty()
                            },
                        fontWeight = FontWeight.SemiBold,
                        fontSize = BenflixType.hero,
                        letterSpacing = 1.sp,
                    )
                }
            }
            val userDto by viewModel.serverRepository.currentUserDtoFlow.collectAsState(null)
            // Benflix: get the Server page ready in the background for the admin
            PreloadServerPage(isAdmin = (userDto?.policy?.isAdministrator == true) && !kids)
            // Approved redesign: My watching is only your own watching. Server lives in the profile menu,
            // and Parental controls, AniList and MyAnimeList live in Settings. Wrapped = December pop-up + this button.
            // Watch history (Ben 2026-11-21): everything watched, newest first. Hold a poster to mark it not watched.
            // Side by side (full check 9D, 2026-12-21): one line instead of two, so the first row starts higher.
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp), modifier = Modifier.padding(start = 8.dp)) {
                Button(
                    onClick = { viewModel.navigationManager.navigateTo(WatchHistoryPage) },
                    scale = ButtonDefaults.scale(focusedScale = 1f),
                ) {
                    Text("Watch history")
                }
                if (!kids) {
                    Button(
                        onClick = { BenflixWrappedButton.press() },
                        scale = ButtonDefaults.scale(focusedScale = 1f),
                    ) {
                        Text("Your year so far")
                    }
                }
            }
            // Benflix: this month so far
            if (!KidsMode.isActive) {
                // Benflix redesign (My watching): this week's big number and door bar, then this month
                Row(horizontalArrangement = Arrangement.spacedBy(16.dp), modifier = Modifier.padding(start = 8.dp)) {
                    WeekWatchingCard(Modifier.weight(1f, fill = false))
                    MonthStatsCard(Modifier.weight(1f, fill = false))
                }
                // Benflix music: minutes per week, top artists and top songs
                com.github.damontecres.wholphin.ui.music
                    .MusicStatsCard(Modifier.padding(start = 8.dp))
            }
            if (showParentPin) {
                ParentalControlsDialog(onDismiss = { showParentPin = false }, viewModel = bedtimeViewModel)
            }
        }
    }
    if (kids) {
        // (Kids have no Settings, Help or Server to go to, so no words along the top)
        // They have no words along the top to share a start with, so the page puts the remote on Watch history itself
        val page = remember { FocusRequester() }
        var inPage by remember { mutableStateOf(false) }
        LaunchedEffect(Unit) { startOn(page) { inPage } }
        val start = Modifier.onFocusChanged { inPage = it.hasFocus }.focusRequester(page).focusGroup()
        TvRows(rows, top, modifier.then(start)) { viewModel.navigationManager.navigateTo(it.destination()) }
        return
    }
    // Light Trails (Ben approved 2026-12-23): the pages behind your picture have their words along the top
    MeFrame(here = MeSpot.WATCHING, modifier = modifier) { down ->
        TvRows(rows, top, Modifier.padding(top = down, start = BenflixSpace.tvEdge - 8.dp)) {
            viewModel.navigationManager.navigateTo(it.destination())
        }
    }
}

/** TV: the rows with [top] over them, or a few words when there are none yet */
@Composable
private fun TvRows(
    list: List<HubRow>?,
    top: @Composable () -> Unit,
    modifier: Modifier,
    onClick: (BaseItem) -> Unit,
) {
    // One list from the start (Ben 2026-12-28): the page used to be built again when the rows arrived, so the button
    // the remote was on went away and you were thrown to another spot
    HubRows(
        rows = list.orEmpty(),
        onClickItem = onClick,
        header = top,
        modifier = modifier.fillMaxSize(),
        whenEmpty = {
            if (list == null) {
                LoadingPage(Modifier.fillMaxWidth().height(240.dp), focusEnabled = false)
            } else {
                Text(
                    text = "Nothing here yet. Add things to My List or give them a thumbs up.",
                    fontSize = BenflixType.lead,
                    modifier = Modifier.padding(top = 32.dp, start = 8.dp),
                )
            }
        },
    )
}

/** Watch history opens in the shared title grid, newest first */
private val WatchHistoryPage =
    Destination.DoorRowGrid(
        com.github.damontecres.wholphin.ui.theme.BenflixDoor.MOVIES.name,
        com.github.damontecres.wholphin.ui.door.DoorViewModel.HISTORY,
        "Watch history",
    )

private const val ROW_MAX = 20
