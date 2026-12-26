package com.github.damontecres.wholphin.ui.main

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.LifecycleStartEffect
import androidx.lifecycle.viewModelScope
import com.github.damontecres.wholphin.data.ServerRepository
import com.github.damontecres.wholphin.data.model.BaseItem
import com.github.damontecres.wholphin.preferences.UserPreferences
import com.github.damontecres.wholphin.services.KidsMode
import com.github.damontecres.wholphin.services.LibraryKind
import com.github.damontecres.wholphin.services.NavigationManager
import com.github.damontecres.wholphin.ui.BenflixIntroState
import com.github.damontecres.wholphin.ui.IntroPace
import com.github.damontecres.wholphin.ui.door.DoorRowData
import com.github.damontecres.wholphin.ui.door.DoorViewModel
import com.github.damontecres.wholphin.ui.door.KidsRows
import com.github.damontecres.wholphin.ui.launchIO
import com.github.damontecres.wholphin.ui.nav.Destination
import com.github.damontecres.wholphin.ui.nav.destination
import com.github.damontecres.wholphin.ui.runIntroTimeline
import com.github.damontecres.wholphin.ui.theme.BenflixDoor
import com.github.damontecres.wholphin.ui.theme.BenflixMotion
import com.github.damontecres.wholphin.ui.touch.rememberIsTv
import com.github.damontecres.wholphin.util.StartupTimer
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withTimeoutOrNull
import org.jellyfin.sdk.api.client.ApiClient
import org.jellyfin.sdk.api.client.extensions.imageApi
import org.jellyfin.sdk.api.client.extensions.itemsApi
import org.jellyfin.sdk.model.api.BaseItemKind
import org.jellyfin.sdk.model.api.ImageType
import timber.log.Timber
import java.time.LocalTime
import javax.inject.Inject

/**
 * Home's data. Grown-ups get the Glowfin Home (its rows come from DoorViewModel). Kids gets its own
 * smaller Home, and this looks up what goes on it. Home has no news list any more (Ben 2026-11-18).
 */
@HiltViewModel
class HomeDoorsViewModel
    @Inject
    constructor(
        private val api: ApiClient,
        private val serverRepository: ServerRepository,
        private val helper: com.github.damontecres.wholphin.services.GameLibraryClient,
        private val doorData: com.github.damontecres.wholphin.ui.door.DoorDataService,
        private val localGames: com.github.damontecres.wholphin.games.LocalGames,
        private val navDrawer: com.github.damontecres.wholphin.services.NavDrawerService,
        val navigationManager: NavigationManager,
    ) : ViewModel() {
        private fun familyKey(kind: FamilyKind) = "${serverRepository.currentUser?.id}-${KidsMode.level}-${kind.name}"

        private val _family = MutableStateFlow(FamilyHomeData())

        /** What Kids shows under its doors. Each profile has its own (never another's rows). */
        val family: StateFlow<FamilyHomeData> = _family

        /** Kids' smaller Home: Keep watching, picks and the Kids door lines */
        fun loadFamily(kind: FamilyKind) {
            val key = familyKey(kind)
            // Last time's rows for this same profile show at once; anyone else's are never shown
            _family.value = familyMemory[key] ?: FamilyHomeData(key = key)
            val userId = serverRepository.currentUser?.id ?: return
            viewModelScope.launchIO {
                try {
                    val cards = keepWatchingCards(userId)
                    val lines = kidsDoorLines(userId)
                    val picks = doorData.kidsPicks(userId).map { card(it) }
                    // Only if this profile is still the one on screen
                    if (familyKey(kind) != key) return@launchIO
                    // (last time's rows stay until the fresh ones are in, a moment later)
                    val data =
                        FamilyHomeData(
                            key = key,
                            cards = cards,
                            picks = picks,
                            lines = lines,
                            rows = _family.value.rows,
                            loaded = true,
                        )
                    _family.value = data
                    val rows = kidsRows(userId).ifEmpty { data.rows }
                    if (familyKey(kind) != key) return@launchIO
                    familyMemory[key] = data.copy(rows = rows)
                    _family.value = data.copy(rows = rows)
                } catch (ex: CancellationException) {
                    throw ex
                } catch (ex: Exception) {
                    Timber.w(ex, "Home: family rows")
                    if (familyKey(kind) == key) _family.value = _family.value.copy(loaded = true)
                }
            }
        }

        /** Watch it again, the Top rows, Movie sets, Learn something and one row for each age (Ben 2026-12-26) */
        private suspend fun kidsRows(userId: java.util.UUID): List<FamilyRowData> =
            coroutineScope {
                val libs =
                    navDrawer.state.value.allLibraries.ifEmpty {
                        try {
                            navDrawer.getAllUserLibraries(userId, tvAccess = false)
                        } catch (ex: CancellationException) {
                            throw ex
                        } catch (ex: Exception) {
                            Timber.w(ex, "Kids rows: libraries")
                            emptyList()
                        }
                    }

                fun ofKind(kind: LibraryKind) = libs.filter { LibraryKind.from(it.name, it.collectionType) == kind }.map { it.itemId }
                val anime =
                    doorData.idsIn(userId, ofKind(LibraryKind.ANIME_SHOWS), BaseItemKind.SERIES) +
                        doorData.idsIn(userId, ofKind(LibraryKind.ANIME_MOVIES), BaseItemKind.MOVIE)
                val dislikes = doorData.disliked(userId)
                val again =
                    async {
                        val items = doorData.kidsWatchAgain(userId, null, anime, dislikes)
                        DoorRowData(DoorViewModel.WATCH_AGAIN, "Watch it again", items).cut()
                    }
                val rows = async { doorData.kidsRows(userId, null, anime, dislikes) }
                (listOf(again.await()) + rows.await())
                    .filter { it.items.isNotEmpty() }
                    .map { row ->
                        FamilyRowData(
                            title = row.title,
                            cards = row.items.map { card(it) }.distinctBy { it.id },
                            ratings = KidsRows.SHOWN_RATINGS[row.key].orEmpty(),
                            all = if (row.seeAll) Destination.DoorRowGrid(DoorViewModel.HOME, row.key, row.title) else null,
                        )
                    }
            }

        private fun card(item: BaseItem): FamilyCard {
            val showId = if (item.type == org.jellyfin.sdk.model.api.BaseItemKind.EPISODE) item.data.seriesId else null
            return FamilyCard(
                id = (showId ?: item.id).toString(),
                title = item.title ?: item.name.orEmpty(),
                image = poster(showId ?: item.id),
                destination = item.destination(),
                item = item,
            )
        }

        /** Movies and shows started but not finished, newest first (Kids only ever gets kids titles back) */
        private suspend fun keepWatchingCards(userId: java.util.UUID): List<FamilyCard> =
            coroutineScope {
                val movies = async { doorData.resumeMovies(userId) }
                val episodes = async { doorData.keepWatchingEpisodes(userId) }
                (movies.await() + episodes.await())
                    .sortedByDescending { it.data.userData?.lastPlayedDate }
                    .map { card(it) }
                    .distinctBy { it.id }
                    .take(FAMILY_ROW)
            }

        /** Kids doors name a couple of titles from this profile: "Bluey, Frozen and more" */
        private suspend fun kidsDoorLines(userId: java.util.UUID): Map<BenflixDoor, String> =
            coroutineScope {
                fun words(names: List<String>): String? =
                    names
                        .filter { it.isNotBlank() }
                        .distinct()
                        .take(
                            2,
                        ).takeIf { it.isNotEmpty() }
                        ?.joinToString(", ")
                        ?.let { "$it and more" }

                suspend fun newest(type: org.jellyfin.sdk.model.api.BaseItemKind): List<String> =
                    try {
                        api.itemsApi
                            .getItems(
                                org.jellyfin.sdk.model.api.request.GetItemsRequest(
                                    userId = userId,
                                    includeItemTypes = listOf(type),
                                    recursive = true,
                                    sortBy =
                                        listOf(
                                            org.jellyfin.sdk.model.api.ItemSortBy.DATE_PLAYED,
                                            org.jellyfin.sdk.model.api.ItemSortBy.DATE_CREATED,
                                        ),
                                    sortOrder = listOf(org.jellyfin.sdk.model.api.SortOrder.DESCENDING),
                                    enableImages = false,
                                    enableTotalRecordCount = false,
                                    limit = 4,
                                ),
                            ).content.items
                            .mapNotNull { it.name }
                    } catch (ex: CancellationException) {
                        throw ex
                    } catch (ex: Exception) {
                        Timber.d(ex, "Kids door line")
                        emptyList()
                    }
                val movies = async { newest(org.jellyfin.sdk.model.api.BaseItemKind.MOVIE) }
                val shows = async { newest(org.jellyfin.sdk.model.api.BaseItemKind.SERIES) }
                val games =
                    try {
                        localGames.downloaded().filter { it.ref.kids }.map { it.ref.name }
                    } catch (ex: Exception) {
                        emptyList()
                    }
                listOfNotNull(
                    words(movies.await())?.let { BenflixDoor.MOVIES to it },
                    words(shows.await())?.let { BenflixDoor.SHOWS to it },
                    (words(games) ?: "Games to play on the TV").let { BenflixDoor.GAMES to it },
                ).toMap()
            }

        /** This profile's id (Easy mode's door order is kept per profile) */
        val userId: java.util.UUID? get() = serverRepository.currentUser?.id

        private fun poster(id: java.util.UUID?): String? =
            id?.let {
                runCatching {
                    api.imageApi.getItemImageUrl(itemId = it, imageType = ImageType.PRIMARY, maxHeight = POSTER_HEIGHT)
                }.getOrNull()
            }

        companion object {
            /** The smaller Homes' rows, kept per profile while Benflix is open */
            private val familyMemory = java.util.concurrent.ConcurrentHashMap<String, FamilyHomeData>()
            private const val FAMILY_ROW = 12
            private const val POSTER_HEIGHT = 240
        }
    }

/** "Good morning", "Good afternoon" or "Good evening" */
fun greetingFor(
    name: String,
    now: LocalTime = LocalTime.now(),
): String {
    val part =
        when (now.hour) {
            in 5..11 -> "Good morning"
            in 12..16 -> "Good afternoon"
            else -> "Good evening"
        }
    return if (name.isBlank()) part else "$part, $name"
}

/**
 * Glowfin Home: grown-ups get the top area + rows Home ([GlowfinHome]); Kids gets its own smaller Home.
 * The doors live in the rail on the left of every page.
 *
 * Right after someone is picked on Who's watching, the logo's five lines are uncovered from left to right and the
 * picture fades in with them (Light Trails, Ben 2026-12-23). The remote works from the first moment. Kids keeps its
 * own start: the rail's door icons light up one after another, then its Home blooms in.
 */
@Composable
fun DoorsHomePage(
    preferences: UserPreferences,
    modifier: Modifier = Modifier,
    viewModel: HomeDoorsViewModel = hiltViewModel(),
) {
    val context = LocalContext.current
    val kids by KidsMode.active.collectAsState()
    // Kids gets its own Home (Glowfin K1). Easy mode, Big kids and Guest are gone (calm D3, E2).
    val familyKind = remember(kids) { familyKindNow() }
    val familyData by viewModel.family.collectAsState()
    val smallHome = familyKind == FamilyKind.KIDS
    LifecycleStartEffect(familyKind) {
        if (smallHome) familyKind?.let { viewModel.loadFamily(it) }
        onStopOrDispose { }
    }
    // Benflix: the admin's alert (new problem report, disk nearly full) only shows while Home is on screen
    androidx.compose.runtime.DisposableEffect(Unit) {
        onDispose {
            com.github.damontecres.wholphin.ui.components.ServerAlertNotice
                .clear()
        }
    }
    // Quiet first-run jobs: the device check, and a random picture for a profile with no picture
    FirstRunGate()
    LaunchedEffect(Unit) {
        StartupTimer.mark(StartupTimer.HOME_ROWS)
        StartupTimer.finish(context)
    }
    // The rail's doors that light up at start-up
    val doors =
        when (familyKind) {
            FamilyKind.KIDS -> KidsDoors
            else -> BenflixDoor.entries.filter { it != BenflixDoor.ANIME }
        }
    val isTv = rememberIsTv()
    val config = LocalConfiguration.current
    // Phones turned sideways and tablets use the TV layout
    val wide = isTv || config.screenWidthDp > config.screenHeightDp

    // The start-up light-up (approved in-light), once, right after a profile is picked: the rail's door icons
    // light up in their colours top to bottom, one after another, and the
    // first pick blooms in after the last one
    val lightUp = remember { BenflixIntroState.doorsPending }
    val bloom = remember { mutableFloatStateOf(if (lightUp) 0f else 1f) }
    var animating by remember { mutableStateOf(lightUp && smallHome) }
    val light = remember { Animatable(if (lightUp && !smallHome) 0f else 1f) }
    val playFocus = remember { FocusRequester() }
    var focusedOnce by rememberSaveable { mutableStateOf(false) }
    LaunchedEffect(Unit) {
        if (lightUp && !smallHome) {
            BenflixIntroState.doorsPending = false
            light.animateTo(1f, tween(BenflixMotion.LIGHT_UP_MS, easing = BenflixMotion.Ease))
        } else if (lightUp) {
            com.github.damontecres.wholphin.ui.nav.RailIntro
                .prepare()
            BenflixIntroState.doorsPending = false
            try {
                // Everything ready before anything moves (no sound: Ben wants it clean and plain)
                if (smallHome) withTimeoutOrNull(WAIT_FOR_ROWS_MS) { viewModel.family.first { it.loaded } }
                val pace = IntroPace.measure(context, frames = 6)
                val f = pace.stretch
                val stagger = DOOR_STAGGER_MS * f
                val light = LIGHT_MS * f
                val musicStart = MUSIC_DOOR_START_MS * f
                val booksStart = if (BenflixDoor.MUSIC in doors) musicStart + stagger else musicStart
                val starts =
                    doors.map {
                        when (it) {
                            BenflixDoor.MUSIC -> musicStart
                            BenflixDoor.BOOKS -> booksStart
                            else -> it.ordinal * stagger
                        }
                    }
                val lastStart = starts.max()
                val bloomMs = BLOOM_MS * f
                val total = maxOf(lastStart + light, lastStart + bloomMs)
                val intro = com.github.damontecres.wholphin.ui.nav.RailIntro
                runIntroTimeline(total, pace) { t ->
                    doors.forEachIndexed { i, door ->
                        val p = ((t - starts[i]) / light).coerceIn(0f, 1f)
                        intro.lit[door.ordinal].floatValue = FastOutSlowInEasing.transform(p)
                        intro.glow[door.ordinal].floatValue = kotlin.math.sin(p * Math.PI).toFloat()
                    }
                    bloom.floatValue = FastOutSlowInEasing.transform(((t - lastStart) / bloomMs).coerceIn(0f, 1f))
                }
                // Then the icons settle back to their usual look
                val settle = SETTLE_MS * f
                runIntroTimeline(settle, pace) { t -> intro.settle.floatValue = 1f - t / settle }
            } finally {
                com.github.damontecres.wholphin.ui.nav.RailIntro
                    .finish()
                bloom.floatValue = 1f
                animating = false
            }
        }
        if (!focusedOnce || lightUp) {
            focusedOnce = true
            focusPlay(playFocus)
        }
    }

    val family = familyKind == FamilyKind.KIDS
    Box(
        modifier =
            modifier
                .fillMaxSize()
                // Presses wait until the light-up is over
                .onPreviewKeyEvent { animating }
                .pointerInput(animating) {
                    if (animating) {
                        awaitEachGesture {
                            awaitFirstDown(requireUnconsumed = false).consume()
                        }
                    }
                },
    ) {
        if (!family) {
            // Glowfin (ui-6): the top area + rows Home
            GlowfinHome(intro = { light.value })
            return@Box
        }
        // Glowfin K1 (ui-17): the Kids Home
        val data = if (familyData.key.endsWith("-" + familyKind?.name)) familyData else FamilyHomeData()
        val openCard: (FamilyCard) -> Unit = { viewModel.navigationManager.navigateTo(it.destination) }
        KidsHome(
            data = data,
            wide = wide,
            firstFocus = playFocus,
            onDoor = { door ->
                viewModel.navigationManager.navigateTo(door.destination())
            },
            onCard = openCard,
            onSeeAll = { viewModel.navigationManager.navigateTo(it) },
            modifier = Modifier.graphicsLayer { alpha = bloom.floatValue },
        )
    }
}

/** How long each rail icon takes to light up, and the first pick's bloom on the last note */
private const val LIGHT_MS = 320f
private const val BLOOM_MS = 520f
private const val SETTLE_MS = 600f

private const val DOOR_STAGGER_MS = 70f

/**
 * The Music door grows out of the middle of the logo right on the next beat after Games (same spacing as the
 * four, so its note keeps the rhythm; Ben heard a gap at 330 ms), and grows only a little slower than the others
 */
private const val MUSIC_DOOR_START_MS = 4 * DOOR_STAGGER_MS

/** The longest the Kids Home waits for their rows before the light-up (a slow server goes on anyway) */
private const val WAIT_FOR_ROWS_MS = 1500L
