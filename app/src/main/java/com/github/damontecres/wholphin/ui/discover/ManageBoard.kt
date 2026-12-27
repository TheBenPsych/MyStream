package com.github.damontecres.wholphin.ui.discover

import android.content.Context
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.github.damontecres.wholphin.data.model.RequestStatus
import com.github.damontecres.wholphin.data.model.SeerrAvailability
import com.github.damontecres.wholphin.data.model.SeerrItemType
import com.github.damontecres.wholphin.services.BenflixCantFind
import com.github.damontecres.wholphin.services.GameLibraryClient
import com.github.damontecres.wholphin.ui.showToast
import com.github.damontecres.wholphin.ui.util.items
import com.github.damontecres.wholphin.util.launch
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.update
import org.json.JSONObject
import timber.log.Timber
import javax.inject.Inject

/**
 * Manage (Ben 2026-11-21, Ben only): the Your requests tab as a board for whoever approves. Five boxes
 * across the top count everything and pick the list below, with filters by person and by kind, several
 * answers at once, Stop on anything that already had a yes and Changed my mind on anything Ben said no to.
 */
internal enum class ManageLane(
    val title: String,
    val sub: String,
) {
    NEEDS("Waiting for you", ""),
    STUCK("Stuck", "These need a different copy"),
    WAY("On its way", "Tower is getting these"),
    READY("Ready", "These arrived"),
    NO("Said no", "You turned these down"),

    // Ben 2026-12-17: every request Tower said yes to by itself (Auto-yes), newest first, so he can check them
    AUTO("Tower said yes for you", "For the people you trust"),
}

/** One request Tower said yes to by itself, from Tower's own log (kept a year) */
data class AutoYes(
    val id: Int,
    /** When Tower said yes, in milliseconds */
    val at: Long,
    val title: String,
    val who: String,
    val kind: String,
    val what: String,
)

/** "Today", "Yesterday" or "Dec 14" */
internal fun autoYesDay(at: Long): String {
    val day =
        java.time.Instant
            .ofEpochMilli(at)
            .atZone(java.time.ZoneId.systemDefault())
            .toLocalDate()
    val today = java.time.LocalDate.now()
    return when (day) {
        today -> {
            "Today"
        }

        today.minusDays(1) -> {
            "Yesterday"
        }

        else -> {
            day.format(
                java.time.format.DateTimeFormatter
                    .ofPattern(if (day.year == today.year) "MMM d" else "MMM d, yyyy"),
            )
        }
    }
}

/** "9:02 AM" */
internal fun autoYesTime(at: Long): String =
    java.time.Instant
        .ofEpochMilli(at)
        .atZone(java.time.ZoneId.systemDefault())
        .toLocalTime()
        .format(
            java.time.format.DateTimeFormatter
                .ofPattern("h:mm a"),
        )

/** Days of looking before a request counts as stuck */
internal const val MANAGE_STUCK_DAYS = 5L

internal fun RequestEntry.manageLane(notFound: Boolean): ManageLane {
    val days = manageStuckDays()
    return when {
        available -> ManageLane.READY

        status == RequestStatus.PENDING -> ManageLane.NEEDS

        status == RequestStatus.DECLINED -> ManageLane.NO

        notFound || status == RequestStatus.FAILURE -> ManageLane.STUCK

        // some of it is here: a show still airing sits like this for months, so it is never called stuck
        downloading || request.media?.status == SeerrAvailability.PARTIALLY_AVAILABLE.status -> ManageLane.WAY

        // Ben 2026-11-26: not out yet (or only just out) isn't stuck, Radarr / Sonarr can't look for it yet
        days != null && days >= MANAGE_STUCK_DAYS -> ManageLane.STUCK

        else -> ManageLane.WAY
    }
}

/**
 * Days a request has really been looking: counted from its release (plus a few weeks of grace, the same
 * search clock the Couldn't find it list uses), so a title that isn't out yet gives null and is never stuck.
 * Falls back to days since the yes when there is no release clock.
 */
internal fun RequestEntry.manageStuckDays(): Long? =
    if (clock != null) {
        clock.daysLooking
    } else {
        BenflixCantFind.daysSince(request.updatedAt ?: request.createdAt) ?: 0L
    }

/** Not out yet: "Not out yet · out Dec 5" for the On its way lane, or null */
internal fun RequestEntry.manageNotOut(): String? {
    val c = clock?.takeIf { it.notOut && !downloading && !available } ?: return null
    return listOfNotNull("Not out yet", c.outOn?.let { BenflixCantFind.niceDate(it.toString()) }?.let { "out $it" })
        .joinToString(" · ")
}

internal fun AskLine.manageLane(): ManageLane =
    when {
        onYes != null -> ManageLane.NEEDS
        pill.state == AskState.READY -> ManageLane.READY
        pill.state == AskState.CANT -> ManageLane.STUCK
        else -> ManageLane.WAY
    }

internal fun RequestEntry.manageKind(): String =
    when {
        item?.isAnime == true -> "Anime"
        item?.type == SeerrItemType.MOVIE -> "Movies"
        else -> "Shows"
    }

internal fun AskLine.manageKind(): String = if (key.startsWith("music-")) "Music" else "Books"

internal val MANAGE_KINDS = listOf("Movies", "Shows", "Anime", "Music", "Books")

/** What a stuck row says under it, and the Tower calls behind Stop, Look again and Changed my mind */
@HiltViewModel
class ManageViewModel
    @Inject
    constructor(
        private val helper: GameLibraryClient,
        @param:ApplicationContext private val context: Context,
    ) : ViewModel() {
        private val _auto = MutableStateFlow<List<AutoYes>>(emptyList())

        /** What Tower said yes to by itself, newest first */
        val auto: StateFlow<List<AutoYes>> = _auto

        fun loadAuto() {
            viewModelScope.launch {
                try {
                    val items = helper.getJson("/api/asks/auto").optJSONArray("items") ?: return@launch
                    _auto.value =
                        (0 until items.length())
                            .mapNotNull { i ->
                                val o = items.optJSONObject(i) ?: return@mapNotNull null
                                val id = o.optInt("id", 0).takeIf { it > 0 } ?: return@mapNotNull null
                                val at = (o.optDouble("at", 0.0) * 1000).toLong().takeIf { it > 0 } ?: return@mapNotNull null
                                val movie = o.optString("type") == "movie"
                                val seasons = o.optJSONArray("seasons")
                                val n = seasons?.length() ?: 0
                                AutoYes(
                                    id = id,
                                    at = at,
                                    title = o.optString("title").ifBlank { "Name not found" },
                                    who = o.optString("who").ifBlank { "Someone" },
                                    kind =
                                        if (o.optBoolean("anime")) {
                                            "Anime"
                                        } else if (movie) {
                                            "Movies"
                                        } else {
                                            "Shows"
                                        },
                                    what =
                                        when {
                                            movie -> "Movie"
                                            n == 1 -> "Season ${seasons?.optInt(0)}"
                                            n > 1 -> "$n seasons"
                                            else -> "Show"
                                        },
                                )
                            }.sortedByDescending { it.at }
                } catch (ex: CancellationException) {
                    throw ex
                } catch (ex: Exception) {
                    // An older Tower without the list: the box just stays empty
                    Timber.d(ex, "Manage: no Auto-yes list")
                }
            }
        }

        private val _holds = MutableStateFlow<Map<String, String>>(emptyMap())

        /** "movie:123" -> "14 copies found, all filmed in a cinema." (only answers at home) */
        val holds: StateFlow<Map<String, String>> = _holds

        fun loadHold(
            kind: String,
            tmdb: Int,
        ) {
            val key = "$kind:$tmdb"
            if (key in _holds.value) return
            _holds.update { it + (key to "") }
            viewModelScope.launch {
                try {
                    val line = helper.getJson("/api/admin/holdup?kind=$kind&tmdb=$tmdb").optString("line")
                    if (line.isNotBlank()) _holds.update { it + (key to line) }
                } catch (ex: CancellationException) {
                    throw ex
                } catch (ex: Exception) {
                    // Away from home, or Tower not updated yet: the row just has no reason line
                    Timber.d(ex, "Manage: no hold-up line for %s", key)
                }
            }
        }

        /** Stop a request that already had a yes. [delete] also removes what already arrived. */
        fun stop(
            requestId: Int,
            delete: Boolean,
            onDone: () -> Unit,
        ) {
            viewModelScope.launch {
                try {
                    val answer = helper.postJson("/api/asks/stop", JSONObject().put("id", requestId).put("delete", delete))
                    showToast(context, answer.optString("message").ifBlank { "Stopped." })
                    onDone()
                    DeclineWhy.ask(requestId)
                } catch (ex: CancellationException) {
                    throw ex
                } catch (ex: Exception) {
                    Timber.w(ex, "Manage: couldn't stop request %s", requestId)
                    showToast(context, "Tower didn't stop that one. It may still be updating itself, so try again in an hour.")
                }
            }
        }

        /** Changed my mind: a request Ben said no to goes back to a yes */
        fun undo(
            requestId: Int,
            onDone: () -> Unit,
        ) {
            viewModelScope.launch {
                try {
                    val answer = helper.postJson("/api/asks/undo", JSONObject().put("id", requestId))
                    showToast(context, answer.optString("message").ifBlank { "Back to a yes. Tower starts looking now." })
                    onDone()
                } catch (ex: CancellationException) {
                    throw ex
                } catch (ex: Exception) {
                    Timber.w(ex, "Manage: couldn't bring back request %s", requestId)
                    showToast(context, "Tower didn't take that. It may still be updating itself, so try again in an hour.")
                }
            }
        }

        /** Look again now (Radarr / Sonarr search this minute). Only works at home. */
        fun again(
            kind: String,
            tmdb: Int,
        ) {
            viewModelScope.launch {
                try {
                    val answer = helper.postJson("/api/admin/holdup/search?kind=$kind&tmdb=$tmdb")
                    showToast(context, answer.optString("message").ifBlank { "Looking again." })
                } catch (ex: CancellationException) {
                    throw ex
                } catch (ex: Exception) {
                    Timber.w(ex, "Manage: couldn't search again for %s %s", kind, tmdb)
                    showToast(context, "Couldn't start a new search. This one only works on your home Wi-Fi.")
                }
            }
        }
    }
