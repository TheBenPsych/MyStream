package com.github.damontecres.wholphin.ui.discover

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.github.damontecres.wholphin.data.model.DiscoverItem
import com.github.damontecres.wholphin.data.model.SeerrAvailability
import com.github.damontecres.wholphin.data.model.SeerrItemType
import com.github.damontecres.wholphin.services.GameLibraryClient
import com.github.damontecres.wholphin.services.SeerrService
import com.github.damontecres.wholphin.ui.launchIO
import com.github.damontecres.wholphin.ui.toLocalDate
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.update
import org.jellyfin.sdk.model.api.ImageType
import org.jellyfin.sdk.model.serializer.toUUIDOrNull
import org.json.JSONArray
import org.json.JSONObject
import timber.log.Timber
import javax.inject.Inject

/** A movie or show picked for this person, and the sentence that says why */
internal class ForYouPick(
    val item: DiscoverItem,
    val reason: String,
)

/** One film or season of a set */
internal class SetPart(
    val item: DiscoverItem,
    val year: String,
    val have: Boolean,
    val asked: Boolean,
    /** Its number, when the set is the seasons of a show */
    val season: Int?,
)

/** A set this person has some of: a film series, a show's seasons, or a Famous list */
internal class SetToFinish(
    val key: String,
    val title: String,
    val have: Int,
    val total: Int,
    val reason: String,
    val parts: List<SetPart>,
)

internal class ForYou(
    /** Hardly anything watched yet, so the picks are what everyone likes */
    val newHere: Boolean,
    /** Tower is working this person's page out for the first time */
    val building: Boolean,
    val picks: List<ForYouPick>,
    val sets: List<SetToFinish>,
)

/** Requests > For you: what Tower worked out for whoever is signed in (server/benflix_foryou.py) */
@HiltViewModel
class ForYouViewModel
    @Inject
    constructor(
        private val helper: GameLibraryClient,
        private val seerrService: SeerrService,
    ) : ViewModel() {
        internal val page = MutableStateFlow<ForYou?>(null)

        /** Tower didn't answer, and there is nothing from last time either */
        val failed = MutableStateFlow(false)

        /** Titles and sets with a "Not for me", gone at once while Tower is told */
        private val _gone = MutableStateFlow<Set<String>>(emptySet())
        val gone: StateFlow<Set<String>> = _gone

        /** Sets everything was just asked for from */
        private val _asked = MutableStateFlow<Set<String>>(emptySet())
        val asked: StateFlow<Set<String>> = _asked

        private var job: Job? = null

        fun load() {
            if (job?.isActive == true) return
            job =
                viewModelScope.launchIO {
                    try {
                        failed.value = false
                        var tries = 0
                        do {
                            if (tries > 0) delay(ASK_AGAIN_MS)
                            val now = read(helper.getJsonKept(PATH))
                            // (a page that is already up isn't swapped for an empty one)
                            if (!now.building || page.value == null) page.value = now
                        } while (now.building && ++tries < MOST_TRIES)
                        if (page.value?.building == true) failed.value = true
                    } catch (ex: CancellationException) {
                        throw ex
                    } catch (ex: Exception) {
                        Timber.w(ex, "For you")
                        if (page.value?.building != false) failed.value = true
                    }
                }
        }

        /** "Not for me" on a title or a set */
        fun no(
            key: String,
            title: String,
        ) {
            _gone.update { it + key }
            tell(JSONObject().put("key", key).put("title", title))
        }

        /** Everything missing from this set was asked for */
        internal fun askedFor(set: SetToFinish) {
            _asked.update { it + set.key }
            tell(JSONObject().put("key", set.key).put("asked", true))
        }

        /** Everything with a "Not for me", newest first; null while Tower is asked */
        internal val hiddenTitles = MutableStateFlow<List<HiddenTitle>?>(null)

        internal fun loadHidden() {
            hiddenTitles.value = null
            viewModelScope.launchIO {
                hiddenTitles.value =
                    try {
                        val items = helper.getJson("$PATH/no").optJSONArray("items") ?: JSONArray()
                        (0 until items.length()).mapNotNull { i ->
                            val o = items.optJSONObject(i) ?: return@mapNotNull null
                            HiddenTitle(o.optString("key"), o.optString("title").ifBlank { "Name not found" })
                        }
                    } catch (ex: CancellationException) {
                        throw ex
                    } catch (ex: Exception) {
                        // (an older Tower without the list: what this device hid still shows)
                        Timber.w(ex, "Hidden titles")
                        emptyList()
                    }
            }
        }

        /** Undo a "Not for me" */
        internal fun bringBack(hidden: HiddenTitle) {
            _gone.update { it - hidden.key }
            tell(JSONObject().put("key", hidden.key).put("undo", true))
        }

        private fun tell(what: JSONObject) {
            viewModelScope.launchIO {
                try {
                    helper.postJson("$PATH/no", what)
                } catch (ex: CancellationException) {
                    throw ex
                } catch (ex: Exception) {
                    Timber.w(ex, "Telling Tower about a pick")
                }
            }
        }

        private suspend fun read(answer: JSONObject) =
            ForYou(
                newHere = answer.optBoolean("new"),
                building = answer.optBoolean("building"),
                picks =
                    answer.optJSONArray("picks").objects().mapNotNull { p ->
                        item(p)?.let { ForYouPick(it, p.optString("reason")) }
                    },
                sets =
                    answer.optJSONArray("sets").objects().map { s ->
                        SetToFinish(
                            key = s.optString("key"),
                            title = s.optString("title"),
                            have = s.optInt("have"),
                            total = s.optInt("total"),
                            reason = s.optString("reason"),
                            parts =
                                s.optJSONArray("parts").objects().mapNotNull { p ->
                                    SetPart(
                                        item = item(p) ?: return@mapNotNull null,
                                        year = p.words("year").orEmpty(),
                                        have = p.optBoolean("have"),
                                        asked = p.optBoolean("asked"),
                                        season = p.optInt("season").takeIf { it > 0 },
                                    )
                                },
                        )
                    },
            )

        private suspend fun item(p: JSONObject): DiscoverItem? {
            val id = p.optInt("id").takeIf { it > 0 } ?: return null
            return DiscoverItem(
                id = id,
                type = if (p.optString("mediaType") == "movie") SeerrItemType.MOVIE else SeerrItemType.TV,
                title = p.words("title") ?: p.words("name"),
                subtitle = null,
                overview = p.words("overview"),
                availability =
                    when {
                        p.optBoolean("have") -> SeerrAvailability.AVAILABLE
                        p.optBoolean("asked") -> SeerrAvailability.PENDING
                        else -> SeerrAvailability.UNKNOWN
                    },
                releaseDate = toLocalDate(p.words("releaseDate") ?: p.words("firstAirDate")),
                posterUrl = seerrService.createImageUrl(ImageType.PRIMARY, p.words("posterPath"), null),
                backDropUrl = seerrService.createImageUrl(ImageType.BACKDROP, p.words("backdropPath"), null),
                logoUrl = null,
                jellyfinItemId = p.words("jellyfinId")?.toUUIDOrNull(),
                score = p.optDouble("voteAverage").takeIf { it > 0 },
            )
        }

        private companion object {
            const val PATH = "/api/requests/foryou"
            const val ASK_AGAIN_MS = 4_000L
            const val MOST_TRIES = 45
        }
    }

/** How Tower names a title: "movie:603" */
internal fun DiscoverItem.towerKey(): String = if (type == SeerrItemType.MOVIE) "movie:$id" else "tv:$id"

private fun JSONArray?.objects(): List<JSONObject> = if (this == null) emptyList() else (0 until length()).mapNotNull { optJSONObject(it) }

/** (an empty answer and a JSON null are both "nothing") */
private fun JSONObject.words(name: String): String? = if (isNull(name)) null else optString(name).ifBlank { null }
