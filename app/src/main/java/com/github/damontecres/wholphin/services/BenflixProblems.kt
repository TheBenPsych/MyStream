package com.github.damontecres.wholphin.services

import android.content.Context
import android.os.Build
import android.widget.Toast
import androidx.lifecycle.ViewModel
import com.github.damontecres.wholphin.data.ServerRepository
import com.github.damontecres.wholphin.services.hilt.IoCoroutineScope
import com.github.damontecres.wholphin.ui.detail.DebugViewModel.Companion.getLogCatLines
import com.github.damontecres.wholphin.ui.playback.PicturePath
import com.github.damontecres.wholphin.ui.playback.PictureWatchdog
import com.github.damontecres.wholphin.ui.playback.SoundPath
import com.github.damontecres.wholphin.ui.playback.SoundWatchdog
import com.github.damontecres.wholphin.ui.showToast
import com.github.damontecres.wholphin.util.ScreenSnap
import com.github.damontecres.wholphin.util.WholphinDispatchers
import com.github.damontecres.wholphin.util.launch
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.withContext
import org.jellyfin.sdk.api.client.ApiClient
import org.jellyfin.sdk.api.client.extensions.clientLogApi
import org.jellyfin.sdk.api.client.extensions.userApi
import org.jellyfin.sdk.model.UUID
import org.jellyfin.sdk.model.serializer.toUUIDOrNull
import timber.log.Timber
import javax.inject.Inject
import javax.inject.Singleton

/** One "Something's wrong" report, shown on the Server page */
data class ProblemReport(
    val at: Long,
    val userId: UUID,
    val userName: String,
    val itemId: UUID?,
    val title: String,
    val problem: String,
    val device: String,
)

/**
 * Benflix "Report a problem": family pick what's wrong (no sound, wrong subtitles...) and it's
 * saved on their own Jellyfin account (so Ben's Server page can list it) and the app's recent log
 * is sent to the server's log folder.
 */
@Singleton
class BenflixProblems
    @Inject
    constructor(
        private val api: ApiClient,
        private val serverRepository: ServerRepository,
        private val displayPreferencesService: DisplayPreferencesService,
        private val serverReportService: ServerReportService,
        private val helper: GameLibraryClient,
    ) {
        suspend fun report(
            itemId: UUID?,
            title: String,
            problem: String,
            where: String = "",
            heldPicture: ByteArray? = null,
        ) = withContext(WholphinDispatchers.IO) {
            val user = serverRepository.currentUser ?: return@withContext
            val device = "${Build.MANUFACTURER} ${Build.MODEL}".trim()
            val at = System.currentTimeMillis()
            // Batch list 2 (I1): the screen as it is now, before anything else changes it.
            // Report this page (R1): the picture taken as the menu opened, when there is one.
            val picture = heldPicture ?: ScreenSnap.jpeg()
            val line =
                listOf(
                    at.toString(),
                    itemId?.toString().orEmpty(),
                    clean(title),
                    clean(problem),
                    clean(device),
                    // Report this page (R2): where it was sent from
                    clean(where),
                ).joinToString(FIELD)
            displayPreferencesService.updateDisplayPreferences(user.id) {
                val old = get(KEY).orEmpty().split(LINE).filter { it.isNotBlank() }
                put(KEY, (old + line).takeLast(MAX_PER_PERSON).joinToString(LINE))
            }
            val lines = getLogCatLines()
            try {
                // Batch list 2 (I1): the picture and the last minute of the log go to Tower with the report
                picture?.let { helper.postBytes("/api/report/picture?at=$at", it, "image/jpeg") }
                helper.postJson(
                    "/api/report/log",
                    org.json
                        .JSONObject()
                        .put("at", at)
                        .put("log", lastMinute(lines.map { it.text }, at).joinToString("\n")),
                )
            } catch (ex: CancellationException) {
                throw ex
            } catch (ex: Exception) {
                Timber.w(ex, "Could not send the picture and log to Tower")
            }
            try {
                val log = lines.takeLast(LOG_LINES).joinToString("\n") { it.text }
                val header = serverReportService.buildLogHeader("Glowfin problem report: $problem - $title")
                api.clientLogApi.logFile(
                    "$header\nuser=${user.name}\nitem=$itemId\nsoundCheck=${SoundWatchdog.lastReport}\nsoundPath=${SoundPath.report()}\npicturePath=${PicturePath.report()}\npictureCheck=${PictureWatchdog.lastReport}\n\n$log",
                )
            } catch (ex: CancellationException) {
                throw ex
            } catch (ex: Exception) {
                Timber.w(ex, "Could not send the log with the problem report")
            }
        }

        /** Everyone's reports, newest first (admins) */
        suspend fun all(): List<ProblemReport> =
            withContext(WholphinDispatchers.IO) {
                // Benflix: ask about everyone at the same time instead of one person after another
                val users = api.userApi.getUsers().content
                coroutineScope {
                    users
                        .map { user ->
                            async {
                                try {
                                    displayPreferencesService
                                        .getDisplayPreferences(user.id)
                                        .customPrefs[KEY]
                                        .orEmpty()
                                        .split(LINE)
                                        .mapNotNull { decode(it, user.id, user.name.orEmpty()) }
                                } catch (ex: CancellationException) {
                                    throw ex
                                } catch (ex: Exception) {
                                    emptyList()
                                }
                            }
                        }.awaitAll()
                        .flatten()
                        .sortedByDescending { it.at }
                }
            }

        /** Ben fixed it (or it's not a problem): take it off the list */
        suspend fun clear(report: ProblemReport) =
            withContext(WholphinDispatchers.IO) {
                displayPreferencesService.updateDisplayPreferences(report.userId) {
                    val left =
                        get(KEY)
                            .orEmpty()
                            .split(LINE)
                            .filter { it.isNotBlank() && !it.startsWith(report.at.toString() + FIELD) }
                    if (left.isEmpty()) remove(KEY) else put(KEY, left.joinToString(LINE))
                    // Old apps showed "Ben fixed it" on Home from this; Home has no news any more
                    remove(FIXED_KEY)
                }
            }

        private fun clean(text: String) = text.replace(FIELD, " ").replace(LINE, " ").trim()

        /** The log lines from the minute before [now] (logcat starts each line with "12-05 01:02:03.456") */
        private fun lastMinute(
            lines: List<String>,
            now: Long,
        ): List<String> {
            val cal = java.util.Calendar.getInstance()
            val year = cal.get(java.util.Calendar.YEAR)
            val format = java.text.SimpleDateFormat("yyyy-MM-dd HH:mm:ss.SSS", java.util.Locale.US)
            val kept =
                lines.filter { line ->
                    val stamp = line.take(18)
                    val time = runCatching { format.parse("$year-$stamp")?.time }.getOrNull() ?: return@filter false
                    now - time in 0..60_000L
                }
            return kept.ifEmpty { lines.takeLast(LOG_LINES) }
        }

        private fun decode(
            line: String,
            userId: UUID,
            userName: String,
        ): ProblemReport? {
            val parts = line.split(FIELD)
            if (parts.size < 5) return null
            return ProblemReport(
                at = parts[0].toLongOrNull() ?: return null,
                userId = userId,
                userName = userName,
                itemId = parts[1].toUUIDOrNull(),
                title = parts[2],
                problem = parts[3],
                device = parts[4],
            )
        }

        companion object {
            private const val KEY = "benflix.problems"
            private const val FIXED_KEY = "benflix.fixed"
            private const val FIELD = "|"
            private const val LINE = "\n"
            private const val MAX_PER_PERSON = 100 // Report this page (R5): the list keeps 100
            private const val LOG_LINES = 400

            /** The choices on the "What's wrong?" list */
            val PROBLEMS =
                listOf(
                    "Won't play",
                    "No sound",
                    "Sound and picture out of sync",
                    "Wrong or missing subtitles",
                    "Bad picture quality",
                    "Keeps stopping to load",
                    "Wrong language",
                    "Wrong movie or episode",
                    "Something else",
                )
        }
    }

/** Benflix: sends a "Report a problem" pick from any page's menu */
@HiltViewModel
class ReportProblemViewModel
    @Inject
    constructor(
        @param:ApplicationContext private val context: Context,
        @param:IoCoroutineScope private val ioScope: CoroutineScope,
        private val problems: BenflixProblems,
    ) : ViewModel() {
        /** Runs on the app-wide scope, so closing the menu doesn't stop it */
        fun report(
            itemId: UUID?,
            title: String,
            problem: String,
            where: String = "",
            heldPicture: ByteArray? = null,
        ) {
            ioScope.launch {
                try {
                    problems.report(itemId, title, problem, where, heldPicture)
                    if (where.isNotBlank()) {
                        // Report this page (R4): back on the page, ready for the next one
                        val n = ReportsToday.add()
                        showToast(context, "Sent. $n on today's list. Open the menu on the next page that's off.", Toast.LENGTH_LONG)
                    } else {
                        showToast(context, "Thanks! Ben got a fix request for $title", Toast.LENGTH_LONG)
                    }
                } catch (ex: CancellationException) {
                    throw ex
                } catch (ex: Exception) {
                    Timber.w(ex, "Could not send the problem report")
                    showToast(context, "Couldn't send that. Try again in a moment.")
                }
            }
        }
    }

/** Report this page (R4): how many reports this device sent today */
object ReportsToday {
    private var day = ""
    private var count = 0

    @Synchronized
    fun add(): Int {
        val today =
            java.time.LocalDate
                .now()
                .toString()
        if (today != day) {
            day = today
            count = 0
        }
        count++
        return count
    }
}
