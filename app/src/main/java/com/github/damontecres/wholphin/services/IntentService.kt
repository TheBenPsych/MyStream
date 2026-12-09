package com.github.damontecres.wholphin.services

import android.app.SearchManager
import android.content.Intent
import androidx.annotation.VisibleForTesting
import com.github.damontecres.wholphin.BuildConfig
import com.github.damontecres.wholphin.data.RestoredSession
import com.github.damontecres.wholphin.data.ServerRepository
import com.github.damontecres.wholphin.data.model.BaseItem
import com.github.damontecres.wholphin.ui.detail.series.SeasonEpisodeIds
import com.github.damontecres.wholphin.ui.games.ember.RobotLink
import com.github.damontecres.wholphin.ui.nav.Destination
import kotlinx.coroutines.flow.first
import org.jellyfin.sdk.api.client.ApiClient
import org.jellyfin.sdk.api.client.extensions.userLibraryApi
import org.jellyfin.sdk.model.api.BaseItemKind
import org.jellyfin.sdk.model.serializer.toUUIDOrNull
import timber.log.Timber
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class IntentService
    @Inject
    constructor(
        private val api: ApiClient,
        private val serverRepository: ServerRepository,
        private val userPreferencesService: UserPreferencesService,
    ) {
        /** Benflix "Share a link to Benflix" (set by Hilt) */
        @Inject
        lateinit var shareLookup: ShareLookup

        /** Share to Glowfin (Ben's pick C1): songs shared from Shazam, Spotify, YouTube and the like (set by Hilt) */
        @Inject
        lateinit var benflixMusic: BenflixMusic

        /** Glowfin Books: EPUB and PDF files opened from the phone (set by Hilt) */
        @Inject
        lateinit var phoneBooks: PhoneBooks

        suspend fun parseIntent(intent: Intent): IntentResult {
            Timber.v("Parsing intent %s", intent)
            Timber.v("Intent extras: %s", intent.extras)
            Timber.v("Intent data: %s", intent.data)
            val action = intent.action ?: intent.data?.host
            if (action == Intent.ACTION_SEND) return parseShare(intent)
            if (action == Intent.ACTION_VIEW && isBookFile(intent)) return parseBook(intent)
            if (
                intent.getStringParam(INTENT_ITEM_TYPE) == null &&
                (action == Intent.ACTION_MAIN || action.isNullOrBlank())
            ) {
                // Normal app launch
                return IntentResult.NoOp
            }

            if (BuildConfig.DEBUG && action == "game") return robotGame(intent)

            val result = prepare(intent)
            if (result != null) {
                return result
            }

            // Existence of this key implies launching from Play Next channel
            if (intent.getStringParam(INTENT_ITEM_TYPE) != null) {
                return getDestinationFromChannel(intent)?.let {
                    IntentResult.Target(
                        destinations = listOf(it),
                        addHomeToBackStack = false,
                    )
                } ?: IntentResult.Error("Invalid parameters")
            }

            if (action == Intent.ACTION_SEARCH || action == "search") {
                val query = intent.getStringParam(SearchManager.QUERY)
                return IntentResult.Target(listOf(Destination.Search(query ?: "")))
            }

            val itemId = intent.getStringParam("itemId")?.toUUIDOrNull()
            val item =
                itemId?.let {
                    try {
                        api.userLibraryApi
                            .getItem(itemId)
                            .content
                            .let { BaseItem(it) }
                    } catch (ex: Exception) {
                        Timber.w(ex, "Error fetching item %s", itemId)
                        return IntentResult.Error("Could not fetch item $itemId")
                    }
                }
            val itemDestination = item?.destination()

            val destinations =
                when (action) {
                    Intent.ACTION_VIEW, "view" -> {
                        if (itemDestination != null) {
                            listOf(itemDestination)
                        } else {
                            // Will go to the home page
                            emptyList()
                        }
                    }

                    ACTION_PLAYBACK, "play" -> {
                        if (itemId == null || itemDestination == null) {
                            return IntentResult.Error("Cannot start playback with no itemId")
                        }
                        val position = intent.getLongParam("position")?.coerceAtLeast(0)
                        val shuffle = intent.getBooleanExtra("shuffle", false)

                        val playbackDestination =
                            Destination.Playback(
                                itemId = itemId,
                                positionMs = position ?: 0L,
                                shuffle = shuffle,
                            )

                        if (itemDestination is Destination.Playback) {
                            listOf(playbackDestination)
                        } else {
                            listOf(
                                itemDestination,
                                playbackDestination,
                            )
                        }
                    }

                    else -> {
                        return IntentResult.Error("Invalid action: ${intent.action}")
                    }
                }

            return IntentResult.Target(destinations, true)
        }

        /**
         * Test robot only (debug builds): opens one game straight away, so the games robot can visit
         * every game without walking the Games rows. id = "movie:NAME", "table:NAME", "ember", "join"
         * or "games"; tv = "host:port" makes the party phone page join that TV without searching.
         */
        private fun robotGame(intent: Intent): IntentResult {
            if (serverRepository.currentUser == null) return IntentResult.Error("Sign in first")
            intent.getStringParam("tv")?.let { RobotLink.use(it) }
            val id = intent.getStringParam("id").orEmpty()
            val destination =
                when {
                    id == "ember" -> Destination.EmberRoad
                    id == "join" -> Destination.PartyJoin
                    id == "games" -> Destination.Games
                    id.startsWith("movie:") || id.startsWith("table:") -> Destination.GameInfo(id)
                    else -> return IntentResult.Error("Unknown game $id")
                }
            return IntentResult.Target(listOf(destination), addHomeToBackStack = true)
        }

        private fun isBookFile(intent: Intent): Boolean {
            val uri = intent.data ?: return false
            if (uri.scheme != "content" && uri.scheme != "file") return false
            val type = intent.type.orEmpty()
            val path = uri.path.orEmpty().lowercase()
            return type == "application/epub+zip" || type == "application/pdf" || path.endsWith(".epub") || path.endsWith(".pdf")
        }

        /** An EPUB or PDF from Files, Downloads or an email: kept on the phone and opened in the reader */
        private suspend fun parseBook(intent: Intent): IntentResult {
            // The file is kept first (Android's permission to read it doesn't last), so even when signing in needs a
            // person, the book waits in Books > On this phone
            val uri = intent.data ?: return IntentResult.Error("Glowfin couldn't open that file.")
            val book =
                phoneBooks.import(uri) ?: return IntentResult.Error("Glowfin can open EPUB and PDF books. That file isn't one it can read.")
            if (serverRepository.currentUser == null) {
                prepare(intent)?.let { return IntentResult.Error("Your book is saved in Books > On this phone. Pick who's reading first.") }
            }
            val reader =
                if (book.isPdf) Destination.PageReader(book.id, book = true) else Destination.BookReader(book.id)
            return IntentResult.Target(listOf(Destination.BooksDoor, reader), addHomeToBackStack = true)
        }

        /** A link or name shared from another app: open the title, or Search for it */
        private suspend fun parseShare(intent: Intent): IntentResult {
            // Already signed in (the app was open): stay on this profile
            if (serverRepository.currentUser == null) {
                prepare(intent)?.let { return it }
            }
            val text = intent.getStringExtra(Intent.EXTRA_TEXT)
            val subject = intent.getStringExtra(Intent.EXTRA_SUBJECT)
            // Share to Glowfin (Ben's pick C1): a song link or a Shazam find opens that song, with Get it and Try it
            if (text != null && MUSIC_SHARE.containsMatchIn(text)) {
                val song =
                    try {
                        kotlinx.coroutines.withTimeoutOrNull(12_000) { benflixMusic.shared(text, subject.orEmpty()) }
                    } catch (ex: kotlinx.coroutines.CancellationException) {
                        throw ex
                    } catch (ex: Exception) {
                        Timber.w(ex, "Couldn't look up the shared song")
                        null
                    }
                if (song != null) {
                    return IntentResult.Target(listOf(Destination.MusicList("shared", text, song.title)))
                }
            }
            val destination =
                shareLookup.destinationFor(text, subject)
                    ?: return IntentResult.Target(listOf(Destination.Search("")))
            return IntentResult.Target(listOf(destination))
        }

        @VisibleForTesting
        internal suspend fun prepare(intent: Intent): IntentResult? {
            val appPrefs = userPreferencesService.flow.first().appPreferences

            val userId = intent.getStringParam(INTENT_USER_ID)?.toUUIDOrNull()
            val serverId = intent.getStringParam(INTENT_SERVER_ID)?.toUUIDOrNull()
            return if (userId != null && serverId != null) {
                Timber.v("Intent switches user")
                val user = serverRepository.tryChangeUser(serverId, userId)
                if (user != null) {
                    null
                } else {
                    IntentResult.Error("Error restoring user")
                }
            } else if (appPrefs.signInAutomatically) {
                Timber.v("No current user, so restoring last")
                val result = serverRepository.restoreLastSession()
                Timber.v("Restored result=%s", result)
                when (result) {
                    RestoredSession.None,
                    is RestoredSession.ServerOnly,
                    -> {
                        IntentResult.Error("Could not auto sign-in, specify a server & user")
                    }

                    is RestoredSession.Success -> {
                        if (result.currentUser.user.isProtected) {
                            IntentResult.Error("Could not auto sign-in, user is protected")
                        } else {
                            null
                        }
                    }
                }
            } else {
                IntentResult.Error("Auto sign-in not enabled")
            }
        }

        private fun Intent.getStringParam(key: String) = getStringExtra(key) ?: data?.getQueryParameter(key)

        private fun Intent.getLongParam(key: String) =
            getLongExtra(key, -1).takeIf { it >= 0 } ?: data?.getQueryParameter(key)?.toLongOrNull()

        private fun getDestinationFromChannel(intent: Intent): Destination? =
            intent.let {
                val itemId =
                    it.getStringExtra(INTENT_ITEM_ID)?.toUUIDOrNull()
                val type =
                    it.getStringExtra(INTENT_ITEM_TYPE)?.let(BaseItemKind::fromNameOrNull)
                if (itemId != null && type != null) {
                    val seriesId = it.getStringExtra(INTENT_SERIES_ID)?.toUUIDOrNull()
                    val seasonId = it.getStringExtra(INTENT_SEASON_ID)?.toUUIDOrNull()
                    val episodeNumber = it.getIntExtra(INTENT_EPISODE_NUMBER, -1)
                    val seasonNumber = it.getIntExtra(INTENT_SEASON_NUMBER, -1)
                    if (seriesId != null && seasonId != null && episodeNumber >= 0 && seasonNumber >= 0) {
                        Destination.SeriesOverview(
                            itemId = seriesId,
                            type = BaseItemKind.SERIES,
                            seasonEpisode =
                                SeasonEpisodeIds(
                                    seasonId = seasonId,
                                    seasonNumber = seasonNumber,
                                    episodeId = itemId,
                                    episodeNumber = episodeNumber,
                                ),
                        )
                    } else {
                        Destination.MediaItem(itemId, type)
                    }
                } else {
                    null
                }
            }

        companion object {
            /** Links and words that are songs, not movies or shows (Share to Glowfin, C1) */
            private val MUSIC_SHARE =
                Regex(
                    "open\\.spotify\\.com/(intl-\\w+/)?track/|music\\.apple\\.com/|deezer\\.(com|page\\.link)|shazam|music\\.youtube\\.com|soundcloud\\.com|♬|youtube\\.com/watch|youtu\\.be/",
                    RegexOption.IGNORE_CASE,
                )

            const val INTENT_ITEM_ID = "itemId"
            const val INTENT_ITEM_TYPE = "itemType"
            const val INTENT_SERIES_ID = "seriesId"
            const val INTENT_EPISODE_NUMBER = "epNum"
            const val INTENT_SEASON_NUMBER = "seaNum"
            const val INTENT_SEASON_ID = "seaId"
            const val INTENT_SERVER_ID = "serverId"
            const val INTENT_USER_ID = "userId"

            const val ACTION_PLAYBACK = "com.github.damontecres.wholphin.PLAYBACK"
        }
    }

sealed interface IntentResult {
    data class Error(
        val message: String,
    ) : IntentResult

    data object NoOp : IntentResult

    data class Target(
        val destinations: List<Destination>,
        val addHomeToBackStack: Boolean = true,
    ) : IntentResult
}
