package com.github.damontecres.wholphin.ui.door

import android.content.Context
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.github.damontecres.wholphin.data.ServerRepository
import com.github.damontecres.wholphin.data.model.BaseItem
import com.github.damontecres.wholphin.data.model.Trailer
import com.github.damontecres.wholphin.services.ClickedEpisode
import com.github.damontecres.wholphin.services.DetailsPrefetch
import com.github.damontecres.wholphin.services.FavoriteWatchManager
import com.github.damontecres.wholphin.services.LiveChanges
import com.github.damontecres.wholphin.services.NavigationManager
import com.github.damontecres.wholphin.services.NextEpisode
import com.github.damontecres.wholphin.services.PlaybackPrep
import com.github.damontecres.wholphin.services.ShowEpisodes
import com.github.damontecres.wholphin.services.TrailerService
import com.github.damontecres.wholphin.ui.components.RATING_NOT_SAVED
import com.github.damontecres.wholphin.ui.components.myListNotSaved
import com.github.damontecres.wholphin.ui.launchIO
import com.github.damontecres.wholphin.ui.nav.Destination
import com.github.damontecres.wholphin.ui.showToast
import com.github.damontecres.wholphin.util.SpecialsOrder
import com.github.damontecres.wholphin.util.launch
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.update
import org.jellyfin.sdk.api.client.ApiClient
import org.jellyfin.sdk.api.client.extensions.itemsApi
import org.jellyfin.sdk.api.client.extensions.tvShowsApi
import org.jellyfin.sdk.api.client.extensions.userLibraryApi
import org.jellyfin.sdk.model.api.BaseItemDto
import org.jellyfin.sdk.model.api.BaseItemKind
import org.jellyfin.sdk.model.api.ItemFields
import org.jellyfin.sdk.model.api.ItemSortBy
import org.jellyfin.sdk.model.api.SortOrder
import org.jellyfin.sdk.model.api.request.GetEpisodesRequest
import org.jellyfin.sdk.model.api.request.GetItemsRequest
import org.jellyfin.sdk.model.extensions.ticks
import timber.log.Timber
import java.util.UUID
import javax.inject.Inject

/** Movies, shows and episodes open in place (new UI 1). Everything else keeps opening its own page. */
internal fun BaseItem.opensInPlace(): Boolean =
    destinationOverride == null &&
        data.extraType == null &&
        when (type) {
            BaseItemKind.MOVIE, BaseItemKind.SERIES -> true
            BaseItemKind.EPISODE -> data.seriesId != null
            else -> false
        }

/** What the opened title shows. It starts from the card alone, so it is there at once, and fills in from Tower. */
data class OpenTitle(
    val card: BaseItem,
    /** The card stands for this one episode (the holiday row), so Play plays it and not the show's next one */
    val pinned: Boolean = false,
    /** What Play starts: the movie, or an episode of the show. Null until it is known. */
    val play: BaseItemDto? = null,
    val trailer: Trailer? = null,
    /** False while it is still being looked up, so Trailer isn't greyed out too early */
    val trailerKnown: Boolean = false,
    val favorite: Boolean = false,
    val likes: Boolean? = null,
    val seasons: List<BaseItem> = emptyList(),
    val seasonIndex: Int = 0,
    /** You picked the season yourself, so asking Tower again doesn't move you off it */
    val seasonPicked: Boolean = false,
    val episodes: List<BaseItem> = emptyList(),
    /** The episodes were asked for and answered (the row may still be empty) */
    val episodesKnown: Boolean = false,
) {
    val isShow: Boolean get() = card.type != BaseItemKind.MOVIE

    /** The movie, or the show (an episode's card opens its show) */
    val titleId: UUID get() = card.data.seriesId?.takeIf { card.type == BaseItemKind.EPISODE } ?: card.id

    /** Where Play starts, in milliseconds */
    val playFromMs: Long
        get() {
            val at = (play?.userData?.playbackPositionTicks ?: 0L) / TICKS_PER_MS
            // The same rule as the movie's own page: a few seconds in, or a finished movie, starts from the top
            return if (!isShow && (at <= MIN_RESUME_MS || play?.userData?.played == true)) 0L else at
        }

    /** "Resume", "Play", "Resume S2 · E5" */
    val playLabel: String
        get() =
            when {
                !isShow -> if (playFromMs > 0L) "Resume" else "Play"
                else -> play?.let(ClickedEpisode::playLabel) ?: "Play"
            }

    /** "25m left", only on something you are part way through */
    val left: String?
        get() {
            if (playFromMs <= 0L) return null
            val total = play?.runTimeTicks?.ticks ?: return null
            val rest = total.inWholeMilliseconds - playFromMs
            return if (rest >= MINUTE_MS) "${lengthText((rest * TICKS_PER_MS).ticks)} left" else null
        }

    /** How far you are, 0 to 1 */
    val progress: Float?
        get() = if (playFromMs > 0L) play?.userData?.playedPercentage?.let { (it / 100.0).toFloat() } else null

    companion object {
        private const val TICKS_PER_MS = 10_000L
        private const val MIN_RESUME_MS = 30_000L
        private const val MINUTE_MS = 60_000L

        /** All that the card itself already knows */
        fun of(
            card: BaseItem,
            pinned: Boolean,
        ) = OpenTitle(
            card = card,
            pinned = pinned,
            play = card.data.takeIf { card.type != BaseItemKind.SERIES },
            favorite = card.type != BaseItemKind.EPISODE && card.favorite,
            likes = if (card.type != BaseItemKind.EPISODE) card.data.userData?.likes else null,
        )
    }
}

/**
 * New UI 1 (Ben 2026-12-21, "Titles open in place"): the title opened on Home, Movies, Shows or Anime without
 * leaving the page. It asks Tower only for what the buttons and the one line of episodes need. Cast, watch order,
 * extras and the rest stay on the title's own page, one press away under Full page.
 */
@HiltViewModel
class TitleOpenViewModel
    @Inject
    constructor(
        @param:ApplicationContext private val context: Context,
        private val api: ApiClient,
        private val serverRepository: ServerRepository,
        private val navigationManager: NavigationManager,
        private val trailerService: TrailerService,
        private val favoriteWatchManager: FavoriteWatchManager,
        private val detailsPrefetch: DetailsPrefetch,
        private val playbackPrep: PlaybackPrep,
    ) : ViewModel() {
        private val _open = MutableStateFlow<OpenTitle?>(null)
        val open: StateFlow<OpenTitle?> = _open

        private var loadJob: Job? = null
        private var seasonJob: Job? = null

        /** True once the page was left with a title open, so coming back asks again where you are */
        private var left = false

        init {
            // Watched, played or added on any device: only when it is about the title that is open
            viewModelScope.launch {
                LiveChanges.changes.collect { change ->
                    val now = _open.value ?: return@collect
                    if (left || change.library) return@collect
                    val mine = ShowEpisodes.knownIds(now.titleId, serverRepository.currentUser?.id) + now.titleId + now.card.id
                    if (change.touches(mine)) again()
                }
            }
        }

        /** Opens [card] (or moves the opened title on to it). The same card again changes nothing. */
        fun show(
            card: BaseItem,
            pinned: Boolean = false,
        ) {
            val now = _open.value
            if (now != null && now.card.id == card.id && now.pinned == pinned) return
            _open.value = OpenTitle.of(card, pinned)
            load()
        }

        /** Closed: nothing is kept, so the next opening starts fresh */
        fun close() {
            loadJob?.cancel()
            seasonJob?.cancel()
            _open.value = null
        }

        /** The page went away (a video or another page is showing) */
        fun away() {
            left = true
        }

        /** The page is back: where you are in the title may have changed */
        fun back() {
            if (!left) return
            left = false
            again()
        }

        private fun again() {
            val now = _open.value ?: return
            if (now.isShow) ShowEpisodes.forget(now.titleId)
            load()
        }

        /** Changes what is on screen, unless another title was opened meanwhile */
        private fun put(
            card: BaseItem,
            change: (OpenTitle) -> OpenTitle,
        ) = _open.update { now -> if (now?.card?.id == card.id) change(now) else now }

        private fun load() {
            val now = _open.value ?: return
            loadJob?.cancel()
            seasonJob?.cancel()
            viewModelScope.launchIO { favoriteWatchManager.loadLoved() }
            loadJob = viewModelScope.launchIO { if (now.isShow) loadShow(now) else loadMovie(now) }
        }

        private suspend fun loadMovie(now: OpenTitle) {
            val movie = ask("movie") { details(now.titleId) } ?: return
            put(now.card) {
                it.copy(
                    play = movie,
                    favorite = movie.userData?.isFavorite == true,
                    likes = movie.userData?.likes,
                )
            }
            playbackPrep.hold(movie)
            loadTrailer(now, BaseItem(movie))
        }

        private suspend fun loadShow(now: OpenTitle) =
            coroutineScope {
                val showAsked = async { ask("show") { details(now.titleId) } }
                val nextAsked = async { if (now.pinned) now.card.data else ask("next episode") { nextEpisode(now.titleId) } }
                val seasonsAsked = async { ask("seasons") { seasons(now.titleId) }.orEmpty() }
                launch {
                    val show = showAsked.await() ?: return@launch
                    put(now.card) {
                        it.copy(favorite = show.userData?.isFavorite == true, likes = show.userData?.likes)
                    }
                    loadTrailer(now, BaseItem(show))
                }
                val next = nextAsked.await()
                if (next != null) {
                    put(now.card) { it.copy(play = next) }
                    playbackPrep.prepare(next.id)
                }
                val seasons = seasonsAsked.await()
                // The season of the episode Play starts, else the first one not finished
                val index =
                    seasons
                        .indexOfFirst { it.id == next?.seasonId }
                        .takeIf { it >= 0 }
                        ?: seasons.indexOfFirst { !it.played && it.indexNumber != 0 }.coerceAtLeast(0)
                // Asked again (back from a video, a new rating): the season you picked yourself stays
                val at = now.seasonIndex.takeIf { now.seasonPicked && it in seasons.indices } ?: index
                put(now.card) { it.copy(seasons = seasons, seasonIndex = at) }
                loadEpisodes(now, seasons.getOrNull(at))
            }

        private suspend fun loadTrailer(
            now: OpenTitle,
            title: BaseItem,
        ) {
            val trailer =
                ask("trailers") { trailerService.getLocalTrailers(title) }?.firstOrNull()
                    ?: trailerService.getRemoteTrailers(title).firstOrNull()
            put(now.card) { it.copy(trailer = trailer, trailerKnown = true) }
        }

        private suspend fun loadEpisodes(
            now: OpenTitle,
            season: BaseItem?,
        ) {
            val episodes = if (season == null) emptyList() else ask("episodes") { episodes(now.titleId, season) }.orEmpty()
            put(now.card) { it.copy(episodes = episodes, episodesKnown = true) }
        }

        private suspend fun details(id: UUID): BaseItemDto = detailsPrefetch.peek(id) ?: api.userLibraryApi.getItem(id).content

        /** The same answer as the show's own page: the one you're part way through, else the one after the last watched */
        private suspend fun nextEpisode(seriesId: UUID): BaseItemDto? =
            NextEpisode.find(api, seriesId, serverRepository.currentUser?.id, shared = true)
                ?: api.tvShowsApi
                    .getNextUp(seriesId = seriesId)
                    .content.items
                    .firstOrNull()
                ?: api.tvShowsApi
                    .getEpisodes(seriesId, limit = 1)
                    .content.items
                    .firstOrNull()

        private suspend fun seasons(seriesId: UUID): List<BaseItem> =
            api.itemsApi
                .getItems(
                    GetItemsRequest(
                        userId = serverRepository.currentUser?.id,
                        parentId = seriesId,
                        recursive = false,
                        includeItemTypes = listOf(BaseItemKind.SEASON),
                        sortBy = listOf(ItemSortBy.INDEX_NUMBER),
                        sortOrder = listOf(SortOrder.ASCENDING),
                        enableUserData = true,
                        enableTotalRecordCount = false,
                    ),
                ).content.items
                .map { BaseItem(it) }

        /** A season's episodes, with specials where they aired (the same list as on the show's own page) */
        private suspend fun episodes(
            seriesId: UUID,
            season: BaseItem,
        ): List<BaseItem> {
            val fields = listOf(ItemFields.PRIMARY_IMAGE_ASPECT_RATIO)
            val placed = season.indexNumber?.let { SpecialsOrder.seasonWithSpecials(api, seriesId, it, fields) }
            val list =
                placed ?: api.tvShowsApi
                    .getEpisodes(GetEpisodesRequest(seriesId = seriesId, seasonId = season.id, fields = fields))
                    .content.items
            return list.map { BaseItem(it) }.distinctBy { it.id }
        }

        /** One question to Tower. A failed one leaves its part of the title empty and the rest still works. */
        private suspend fun <T> ask(
            what: String,
            question: suspend () -> T,
        ): T? =
            try {
                question()
            } catch (ex: CancellationException) {
                throw ex
            } catch (ex: Exception) {
                Timber.w(ex, "Opened title: %s", what)
                null
            }

        fun pickSeason(index: Int) {
            val now = _open.value ?: return
            val season = now.seasons.getOrNull(index) ?: return
            if (index == now.seasonIndex) return
            put(now.card) { it.copy(seasonIndex = index, seasonPicked = true, episodes = emptyList(), episodesKnown = false) }
            seasonJob?.cancel()
            seasonJob = viewModelScope.launchIO { loadEpisodes(now, season) }
        }

        /** Plays what the button names. A show whose next episode isn't known yet waits for it. */
        fun play() {
            val now = _open.value ?: return
            if (now.play != null) {
                startPlaying(now)
                return
            }
            viewModelScope.launch {
                loadJob?.join()
                val then = _open.value?.takeIf { it.card.id == now.card.id } ?: return@launch
                if (then.play != null) startPlaying(then) else showToast(context, "Couldn't find an episode of this one to play.")
            }
        }

        private fun startPlaying(now: OpenTitle) {
            val item = now.play ?: return
            navigationManager.navigateTo(Destination.Playback(item.id, now.playFromMs))
        }

        fun playEpisode(episode: BaseItem) = navigationManager.navigateTo(Destination.Playback(episode.id, episode.resumeMs))

        fun navigateTo(destination: Destination) = navigationManager.navigateTo(destination)

        /** The title's own page, the same one a card used to open */
        fun fullPage() {
            val now = _open.value ?: return
            if (now.pinned) ClickedEpisode.pin(now.card.data)
            navigationManager.navigateTo(now.card.destination())
        }

        /** The button changes at once; Tower is told behind it, and it changes back if that fails */
        fun setMyList(on: Boolean) {
            val now = _open.value ?: return
            put(now.card) { it.copy(favorite = on) }
            save(now, myListNotSaved(on), undo = { it.copy(favorite = !on) }) { favoriteWatchManager.setFavorite(now.titleId, on) }
        }

        fun rate(
            likes: Boolean?,
            loved: Boolean,
        ) {
            val now = _open.value ?: return
            put(now.card) { it.copy(likes = likes) }
            save(now, RATING_NOT_SAVED, undo = { it.copy(likes = now.likes) }) { favoriteWatchManager.setLikes(now.titleId, likes, loved) }
        }

        private fun save(
            now: OpenTitle,
            failed: String,
            undo: (OpenTitle) -> OpenTitle,
            change: suspend () -> Unit,
        ) {
            viewModelScope.launchIO {
                try {
                    change()
                } catch (ex: CancellationException) {
                    throw ex
                } catch (ex: Exception) {
                    Timber.e(ex, "Opened title: could not save")
                    put(now.card, undo)
                    showToast(context, failed)
                }
            }
        }
    }
