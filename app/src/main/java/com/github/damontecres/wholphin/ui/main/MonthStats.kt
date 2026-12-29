package com.github.damontecres.wholphin.ui.main

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import androidx.tv.material3.Text
import com.github.damontecres.wholphin.data.ServerRepository
import com.github.damontecres.wholphin.services.BenflixWatchTime
import com.github.damontecres.wholphin.services.DiskCache
import com.github.damontecres.wholphin.services.KidsMode
import com.github.damontecres.wholphin.ui.theme.BenflixColors
import com.github.damontecres.wholphin.ui.theme.BenflixShapes
import com.github.damontecres.wholphin.ui.theme.BenflixType
import com.github.damontecres.wholphin.util.WholphinDispatchers
import com.github.damontecres.wholphin.util.launch
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.serialization.Serializable
import org.jellyfin.sdk.api.client.ApiClient
import org.jellyfin.sdk.api.client.extensions.itemsApi
import org.jellyfin.sdk.api.client.extensions.userLibraryApi
import org.jellyfin.sdk.model.api.BaseItemKind
import org.jellyfin.sdk.model.api.ItemFields
import org.jellyfin.sdk.model.api.ItemSortBy
import org.jellyfin.sdk.model.api.SortOrder
import org.jellyfin.sdk.model.api.request.GetItemsRequest
import timber.log.Timber
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.YearMonth
import java.time.format.TextStyle
import java.util.Locale
import java.util.UUID
import javax.inject.Inject

/** Benflix: this month so far, on My Benflix */
@Serializable
data class MonthStats(
    val month: String,
    val hours: Int,
    val minutes: Int,
    val titles: Int,
    val topGenre: String?,
    val topShow: String?,
)

@HiltViewModel
class MonthStatsViewModel
    @Inject
    constructor(
        private val api: ApiClient,
        private val serverRepository: ServerRepository,
        private val watchTime: BenflixWatchTime,
        private val diskCache: DiskCache,
    ) : ViewModel() {
        private val _stats = MutableStateFlow<MonthStats?>(null)
        val stats: StateFlow<MonthStats?> = _stats

        init {
            viewModelScope.launch(WholphinDispatchers.IO) {
                val userId = serverRepository.currentUser?.id ?: return@launch
                // Last time's numbers first (Ben 2026-12-28), so the card doesn't come late and push the rows down
                val saved = "my-month-$userId-${YearMonth.now()}"
                diskCache.read(saved, MonthStats.serializer(), SAVED_MAX_AGE_MS)?.let { _stats.value = it }
                try {
                    val fresh = build(userId)
                    _stats.value = fresh
                    fresh?.let { diskCache.write(saved, MonthStats.serializer(), it) }
                } catch (ex: CancellationException) {
                    throw ex
                } catch (ex: Exception) {
                    Timber.w(ex, "Month stats")
                }
            }
        }

        /**
         * Jellyfin remembers when each thing was last watched, so this lists everything last watched this
         * month. The time is Benflix's own count of real watching (paused time and skipped bits don't
         * count, rewatching does). Anything watched before Benflix started counting, or before the
         * 1st, falls back to how far into it the person got.
         */
        private suspend fun build(userId: UUID): MonthStats? {
            val start = LocalDate.now().withDayOfMonth(1).atStartOfDay()
            val watched =
                api.itemsApi
                    .getItems(
                        GetItemsRequest(
                            enableTotalRecordCount = false,
                            userId = userId,
                            includeItemTypes = listOf(BaseItemKind.MOVIE, BaseItemKind.EPISODE),
                            recursive = true,
                            sortBy = listOf(ItemSortBy.DATE_PLAYED),
                            sortOrder = listOf(SortOrder.DESCENDING),
                            fields = listOf(ItemFields.GENRES),
                            enableImages = false,
                            limit = 600,
                        ),
                    ).content.items
                    .filter { it.userData?.lastPlayedDate?.isAfter(start) == true }
            if (watched.isEmpty()) return null
            val real = watchTime.read(userId)
            val sinceMs = real.sinceMs
            val ticks =
                watched
                    .filter { item ->
                        sinceMs == null || (item.userData?.lastPlayedDate?.let { toMs(it) } ?: 0L) < sinceMs
                    }.sumOf { item ->
                        val runtime = item.runTimeTicks ?: 0L
                        if (item.userData?.played == true) runtime else (item.userData?.playbackPositionTicks ?: 0L).coerceAtMost(runtime)
                    }
            val totalMinutes = (ticks / 600_000_000L).toInt() + (real.seconds(YearMonth.now()) / 60L).toInt()
            val topShowEntry =
                watched
                    .filter { it.type == BaseItemKind.EPISODE && !it.seriesName.isNullOrBlank() }
                    .groupBy { it.seriesId }
                    .maxByOrNull { it.value.size }
            // Episodes often have no genres of their own, so they count as their show's genres
            val showGenres =
                watched
                    .mapNotNull { it.seriesId }
                    .distinct()
                    .take(10)
                    .associateWith { id ->
                        try {
                            api.userLibraryApi
                                .getItem(id)
                                .content.genres
                                .orEmpty()
                        } catch (ex: CancellationException) {
                            throw ex
                        } catch (ex: Exception) {
                            emptyList()
                        }
                    }
            val topGenre =
                watched
                    .flatMap { item -> item.genres?.takeIf { it.isNotEmpty() } ?: showGenres[item.seriesId].orEmpty() }
                    .groupingBy { it }
                    .eachCount()
                    .maxByOrNull { it.value }
                    ?.key
            return MonthStats(
                month = LocalDate.now().month.getDisplayName(TextStyle.FULL, Locale.getDefault()),
                hours = totalMinutes / 60,
                minutes = totalMinutes % 60,
                titles = watched.size,
                topGenre = topGenre,
                topShow = topShowEntry?.value?.firstOrNull()?.seriesName,
            )
        }

        // Jellyfin dates arrive already moved into this time zone
        private fun toMs(date: LocalDateTime) =
            date
                .atZone(java.time.ZoneId.systemDefault())
                .toInstant()
                .toEpochMilli()
    }

private const val SAVED_MAX_AGE_MS = 31L * 24 * 60 * 60 * 1000

/** "Your November": hours watched, top genre and most-watched show */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun MonthStatsCard(
    modifier: Modifier = Modifier,
    viewModel: MonthStatsViewModel = hiltViewModel(),
) {
    val stats by viewModel.stats.collectAsState()
    // Not shown on Kids
    val kids by KidsMode.active.collectAsState()
    if (kids) return
    val s = stats ?: return
    Column(
        verticalArrangement = Arrangement.spacedBy(8.dp),
        modifier =
            modifier
                .widthIn(max = 720.dp)
                .background(com.github.damontecres.wholphin.ui.theme.BenflixColors.Panel, BenflixShapes.Panel)
                .padding(horizontal = 18.dp, vertical = 14.dp),
    ) {
        Text(
            text = "YOUR ${s.month.uppercase()} SO FAR",
            fontSize = BenflixType.tag,
            fontWeight = FontWeight.Medium,
            letterSpacing = 1.3.sp,
            color = Color(0xFF9A9AA3),
        )
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(28.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Stat(
                value = if (s.hours > 0) "${s.hours} h ${s.minutes} m" else "${s.minutes} m",
                label = "watched",
            )
            Stat(value = s.titles.toString(), label = if (s.titles == 1) "thing watched" else "things watched")
            s.topGenre?.let { Stat(value = it, label = "top genre") }
            s.topShow?.let { Stat(value = it, label = "most watched show") }
        }
    }
}

@Composable
private fun Stat(
    value: String,
    label: String,
) {
    Column(modifier = Modifier.widthIn(max = 240.dp)) {
        Text(text = value, fontSize = BenflixType.rowName, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
        Text(text = label, fontSize = BenflixType.small, color = BenflixColors.Muted)
    }
}
