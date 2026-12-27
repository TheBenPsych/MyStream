package com.github.damontecres.wholphin.ui.main

import androidx.datastore.core.DataStore
import androidx.lifecycle.ViewModel
import com.github.damontecres.wholphin.data.ServerRepository
import com.github.damontecres.wholphin.data.model.BaseItem
import com.github.damontecres.wholphin.data.model.JellyfinUser
import com.github.damontecres.wholphin.preferences.AppPreferences
import com.github.damontecres.wholphin.preferences.SubtitlePreferences
import com.github.damontecres.wholphin.services.DisplayPreferencesService
import com.github.damontecres.wholphin.services.FavoriteWatchManager
import com.github.damontecres.wholphin.services.GameLibraryClient
import com.github.damontecres.wholphin.services.ImageUrlService
import com.github.damontecres.wholphin.services.ProfilePictureSync
import com.github.damontecres.wholphin.services.hilt.IoCoroutineScope
import com.github.damontecres.wholphin.ui.door.DoorDataService
import com.github.damontecres.wholphin.ui.door.PageRows
import com.github.damontecres.wholphin.ui.setup.ProfilePicture
import com.github.damontecres.wholphin.util.WholphinDispatchers
import com.github.damontecres.wholphin.util.launch
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withContext
import org.jellyfin.sdk.api.client.ApiClient
import org.jellyfin.sdk.api.client.extensions.itemsApi
import org.jellyfin.sdk.api.client.extensions.userApi
import org.jellyfin.sdk.model.UUID
import org.jellyfin.sdk.model.api.BaseItemKind
import org.jellyfin.sdk.model.api.ImageType
import org.jellyfin.sdk.model.api.ItemSortBy
import org.jellyfin.sdk.model.api.SubtitlePlaybackMode
import org.jellyfin.sdk.model.api.request.GetItemsRequest
import org.jellyfin.sdk.model.serializer.toUUIDOrNull
import org.json.JSONObject
import timber.log.Timber
import javax.inject.Inject

/** Someone who has never used Glowfin, so they get the welcome */
class Newcomer(
    val serverUrl: String,
    val user: JellyfinUser,
)

/** A movie or show on the welcome's pages */
class WelcomeCover(
    val id: UUID,
    val name: String?,
    val kind: BaseItemKind,
    val url: String?,
)

/** What the welcome's pages show and save. Saving runs on after the page is gone, so Next never waits. */
@HiltViewModel
class WelcomeViewModel
    @Inject
    constructor(
        private val api: ApiClient,
        private val serverRepository: ServerRepository,
        private val preferences: DataStore<AppPreferences>,
        private val displayPreferencesService: DisplayPreferencesService,
        private val profilePictureSync: ProfilePictureSync,
        private val favoriteWatchManager: FavoriteWatchManager,
        private val data: DoorDataService,
        private val tower: GameLibraryClient,
        private val images: ImageUrlService,
        @param:IoCoroutineScope private val scope: CoroutineScope,
    ) : ViewModel() {
        /** Null while they are being looked up */
        val covers = MutableStateFlow<List<WelcomeCover>?>(null)

        /** The last page's row */
        val waiting = MutableStateFlow<List<WelcomeCover>>(emptyList())

        val subtitles: Flow<SubtitlePreferences> =
            preferences.data.map { it.interfacePreferences.subtitlesPreferences }

        private var loving: Job? = null

        fun begin(newcomer: Newcomer) {
            if (covers.value != null) return
            save("that the welcome began") {
                displayPreferencesService.updateDisplayPreferences(newcomer.user.id) { put(KEY, OPEN) }
            }
            scope.launch { covers.value = wellKnown(newcomer.user.id) }
        }

        /** Well-known titles that are here. Without Tower's list, some of the best rated, or on a small server any. */
        private suspend fun wellKnown(userId: UUID): List<WelcomeCover> {
            val known =
                quietly("Tower's well-known titles") {
                    val titles = tower.getJson("/api/requests/foryou/start").optJSONArray("titles")
                    val ids = (0 until (titles?.length() ?: 0)).mapNotNull { titles?.optString(it)?.toUUIDOrNull() }
                    data.byIds(userId, ids).map { cover(it) }
                }.orEmpty()
            if (known.size >= FEWEST) return known
            return some(userId, GOOD_SCORE).takeIf { it.size >= FEWEST } ?: some(userId, null)
        }

        private suspend fun some(
            userId: UUID,
            score: Double?,
        ): List<WelcomeCover> =
            quietly("titles to pick from") {
                api.itemsApi
                    .getItems(
                        GetItemsRequest(
                            userId = userId,
                            recursive = true,
                            includeItemTypes = listOf(BaseItemKind.MOVIE, BaseItemKind.SERIES),
                            imageTypes = listOf(ImageType.PRIMARY),
                            minCommunityRating = score,
                            sortBy = listOf(ItemSortBy.RANDOM),
                            limit = COVERS,
                            enableTotalRecordCount = false,
                        ),
                    ).content.items
                    .map { cover(BaseItem(it)) }
            }.orEmpty()

        fun savePicture(
            newcomer: Newcomer,
            picture: ProfilePicture,
        ) = save("the picture") { profilePictureSync.pick(newcomer.serverUrl, newcomer.user, picture.number) }

        /** "Love it" on each of them, then Tower works out what Requests picks for this person */
        fun love(
            newcomer: Newcomer,
            loved: Set<UUID>,
        ) {
            if (loved.isEmpty() || serverRepository.currentUser?.id != newcomer.user.id) return
            loving =
                save("what they love") {
                    loved.forEach { favoriteWatchManager.setLikes(it, likes = true, loved = true) }
                    tower.postJson("/api/requests/foryou/fresh", JSONObject())
                }
        }

        fun words(mode: SubtitlePlaybackMode) =
            save("when subtitles show") {
                val me = api.userApi.getCurrentUser().content
                val settings = me.configuration ?: return@save
                api.userApi.updateUserConfiguration(me.id, settings.copy(subtitleMode = mode))
                serverRepository.updateUserDto()
            }

        /** The last page: more like the ones they picked, taking turns; without any, the well-known ones */
        fun finish(
            newcomer: Newcomer,
            loved: Set<UUID>,
        ) {
            val known = covers.value.orEmpty()
            scope.launch {
                val alike =
                    quietly("titles like the ones they love") {
                        coroutineScope {
                            known
                                .filter { it.id in loved }
                                .take(ALIKE)
                                .map { async { data.unfinishedLike(newcomer.user.id, it.id, it.kind, loved) } }
                                .awaitAll()
                        }
                    }.orEmpty()
                val turns = (0 until ROW).flatMap { turn -> alike.mapNotNull { it.getOrNull(turn) } }.map { cover(it) }
                waiting.value = (turns + known.filter { it.id !in loved }).distinctBy { it.id }.take(ROW)
            }
            save("that the welcome is done") {
                displayPreferencesService.updateDisplayPreferences(newcomer.user.id) { put(KEY, DONE) }
                // Home behind this page starts again with what they love
                loving?.join()
                withContext(WholphinDispatchers.Main) { PageRows.changes.intValue++ }
            }
        }

        private fun cover(item: BaseItem) =
            WelcomeCover(item.id, item.name, item.type, images.getItemImageUrl(item.id, ImageType.PRIMARY, fillHeight = COVER_PX))

        private fun save(
            what: String,
            block: suspend () -> Unit,
        ): Job = scope.launch { quietly(what, block) }

        private suspend fun <T> quietly(
            what: String,
            block: suspend () -> T,
        ): T? =
            try {
                block()
            } catch (ex: CancellationException) {
                throw ex
            } catch (ex: Exception) {
                Timber.w(ex, "Welcome: %s", what)
                null
            }

        companion object {
            /** Kept with the person's settings; the browser (web/js/welcome.js) reads and writes the same */
            const val KEY = "glowfin.welcome"
            const val OPEN = "open"
            private const val DONE = "done"

            private const val COVERS = 18
            private const val FEWEST = 6
            private const val GOOD_SCORE = 7.0
            private const val ALIKE = 4
            private const val ROW = 7
            private const val COVER_PX = 360
        }
    }
