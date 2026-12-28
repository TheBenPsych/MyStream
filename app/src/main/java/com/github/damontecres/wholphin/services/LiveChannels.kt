package com.github.damontecres.wholphin.services

import com.github.damontecres.wholphin.data.model.BaseItem
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.serialization.Serializable
import org.jellyfin.sdk.api.client.ApiClient
import org.jellyfin.sdk.api.client.extensions.liveTvApi
import org.jellyfin.sdk.model.api.BaseItemDto
import org.jellyfin.sdk.model.api.GetProgramsDto
import org.jellyfin.sdk.model.api.ItemFields
import org.jellyfin.sdk.model.api.ItemSortBy
import org.jellyfin.sdk.model.api.request.GetLiveTvChannelsRequest
import timber.log.Timber
import java.time.LocalDateTime
import java.time.ZoneId
import java.util.UUID

/**
 * The free live TV channels on the server (Jellyfin Live TV, filled by server/benflix_livetv.py),
 * as rows for the Channels guide. Servers without Live TV just give no rows.
 */
object LiveChannels {
    private var cached: List<ChannelSchedule> = emptyList()
    private var cachedAt = 0L
    private var cachedFor: UUID? = null

    /**
     * [onProgress] gets the channels as soon as the list is in, then again as each part of the guide arrives.
     *
     * Speed batch 15 (15A): the guide used to be asked for 100 channels at a time, one part after another, and was
     * kept in memory only, so every app start (and every 15 minutes) began again with every channel saying "Live".
     * Now the last guide is shown first (this run's, else the copy kept on the device via [diskCache]) with shows
     * that have ended left out, and the fresh guide is asked for three parts at a time.
     */
    suspend fun load(
        api: ApiClient,
        userId: UUID?,
        onProgress: (List<ChannelSchedule>) -> Unit = {},
        diskCache: DiskCache? = null,
    ): List<ChannelSchedule> {
        val now = System.currentTimeMillis()
        if (userId == cachedFor && now - cachedAt < FRESH_MS) return cached
        val kept: List<ChannelSchedule> =
            if (userId == cachedFor && cached.isNotEmpty()) {
                cached.map { stillOn(it, now) }
            } else {
                readKept(diskCache, userId, now)
            }
        if (kept.isNotEmpty()) onProgress(kept)
        val keptPrograms = kept.associate { it.live.id to it.programs }
        val dtos =
            try {
                api.liveTvApi
                    .getLiveTvChannels(
                        GetLiveTvChannelsRequest(
                            userId = userId,
                            enableImages = true,
                            addCurrentProgram = false,
                        ),
                    ).content.items
            } catch (ex: CancellationException) {
                throw ex
            } catch (ex: Exception) {
                // No Live TV on this server, or this person isn't allowed to watch it
                Timber.i(ex, "No live channels")
                emptyList()
            }
        if (dtos.isEmpty()) {
            // Not remembered: when Tower's Live TV comes back (e.g. after a router change), opening
            // Live TV again shows the channels straight away instead of an empty page for 15 minutes
            cached = emptyList()
            cachedAt = 0L
            return emptyList()
        }
        val typeOf = liveTypes(dtos.mapNotNull { it.channelNumber?.toIntOrNull() })
        val rows =
            dtos
                .mapIndexed { i, dto ->
                    val item = BaseItem(dto, useSeriesForPrimary = false)
                    val number = dto.channelNumber?.toIntOrNull() ?: (NO_NUMBER + i)
                    ChannelSchedule(
                        number = number,
                        type = typeOf(number),
                        // Until the fresh guide is in, the kept guide's shows for this channel (if any)
                        programs = keptPrograms[dto.id] ?: listOf(noGuide(item, now)),
                        live = LiveChannel(dto.id, dto.channelName ?: dto.name.orEmpty(), item),
                    )
                }.sortedBy { it.number }
                .toMutableList()
        onProgress(rows.toList())
        // The guide for the next few hours, a batch of channels at a time, three batches side by side
        val from = LocalDateTime.now()
        val allPrograms = mutableListOf<BaseItemDto>()
        rows.indices.chunked(GUIDE_BATCH).chunked(GUIDE_AT_ONCE).forEach { group ->
            val answers =
                coroutineScope {
                    group
                        .map { batch ->
                            async {
                                programs(api, userId, batch.map { rows[it].live.id }, from, GUIDE_HOURS)
                            }
                        }.awaitAll()
                }
            group.forEachIndexed { g, batch ->
                val items = answers[g] ?: return@forEachIndexed
                allPrograms += items
                val programs = items.groupBy { it.channelId }
                batch.forEach { i ->
                    val row = rows[i]
                    val list = programs[row.live.id].orEmpty().mapNotNull { it.toProgram() }
                    // A channel the fresh guide has nothing for goes back to "Live" (not the kept guide's shows)
                    rows[i] = row.copy(programs = list.ifEmpty { listOf(noGuide(row.live.item, now)) })
                }
            }
            onProgress(rows.toList())
        }
        remember(userId, rows)
        writeKept(diskCache, userId, dtos, allPrograms)
        return rows
    }

    private suspend fun programs(
        api: ApiClient,
        userId: UUID?,
        channels: List<UUID>,
        from: LocalDateTime,
        hours: Long,
    ): List<BaseItemDto>? =
        try {
            api.liveTvApi
                .getPrograms(
                    GetProgramsDto(
                        minEndDate = from,
                        maxStartDate = from.plusHours(hours),
                        channelIds = channels,
                        sortBy = listOf(ItemSortBy.START_DATE),
                        userId = userId,
                        fields = listOf(ItemFields.OVERVIEW),
                    ),
                ).content.items
                // (about 1,500 channels: long stories are cut, so the whole guide fits an old TV's memory)
                .map { p -> if ((p.overview?.length ?: 0) > KEPT_STORY) p.copy(overview = p.overview?.take(KEPT_STORY)) else p }
        } catch (ex: CancellationException) {
            throw ex
        } catch (ex: Exception) {
            Timber.w(ex, "Live TV guide failed for a batch")
            null
        }

    /** What's on the next half day, for the few channels you're looking at; the page itself asks for two hours of all of them */
    suspend fun later(
        api: ApiClient,
        userId: UUID?,
        channels: List<UUID>,
    ): Map<UUID, List<ChannelProgram>> =
        programs(api, userId, channels, LocalDateTime.now(), LATER_HOURS)
            .orEmpty()
            .groupBy { it.channelId }
            .mapNotNull { (id, items) -> id?.let { it to items.mapNotNull { p -> p.toProgram() } } }
            .toMap()

    /** [schedule] without the shows that have ended; a channel with none left says "Live" */
    private fun stillOn(
        schedule: ChannelSchedule,
        now: Long,
    ): ChannelSchedule {
        if (schedule.programs.all { it.noGuide || it.endMs > now }) return schedule
        val left = schedule.programs.filter { it.noGuide || it.endMs > now }
        return schedule.copy(programs = left.ifEmpty { listOf(noGuide(schedule.live.item, now)) })
    }

    private fun keptName(userId: UUID?) = "live-guide-$userId"

    private fun readKept(
        diskCache: DiskCache?,
        userId: UUID?,
        now: Long,
    ): List<ChannelSchedule> {
        if (diskCache == null || userId == null) return emptyList()
        return try {
            val saved = diskCache.read(keptName(userId), SavedGuide.serializer(), KEPT_MAX_AGE_MS) ?: return emptyList()
            val programs = saved.programs.groupBy { it.channelId }
            val typeOf = liveTypes(saved.channels.mapNotNull { it.channelNumber?.toIntOrNull() })
            saved.channels
                .mapIndexed { i, dto ->
                    val item = BaseItem(dto, useSeriesForPrimary = false)
                    val list =
                        programs[dto.id]
                            .orEmpty()
                            .mapNotNull { it.toProgram() }
                            .filter { it.endMs > now }
                    val number = dto.channelNumber?.toIntOrNull() ?: (NO_NUMBER + i)
                    ChannelSchedule(
                        number = number,
                        type = typeOf(number),
                        programs = list.ifEmpty { listOf(noGuide(item, now)) },
                        live = LiveChannel(dto.id, dto.channelName ?: dto.name.orEmpty(), item),
                    )
                }.sortedBy { it.number }
        } catch (ex: Exception) {
            Timber.w(ex, "Kept Live TV guide not used")
            emptyList()
        }
    }

    private fun writeKept(
        diskCache: DiskCache?,
        userId: UUID?,
        channels: List<BaseItemDto>,
        programs: List<BaseItemDto>,
    ) {
        if (diskCache == null || userId == null || programs.isEmpty()) return
        try {
            diskCache.write(keptName(userId), SavedGuide.serializer(), SavedGuide(channels, programs))
        } catch (ex: Exception) {
            Timber.w(ex, "Live TV guide not kept")
        }
    }

    private fun remember(
        userId: UUID?,
        rows: List<ChannelSchedule>,
    ) {
        cached = rows
        cachedAt = System.currentTimeMillis()
        cachedFor = userId
    }

    /** A channel with no guide: one long "Live" block around now */
    private fun noGuide(
        channel: BaseItem,
        now: Long,
    ) = ChannelProgram(channel, now - 6 * HOUR_MS, now + 24 * HOUR_MS, noGuide = true)

    private fun BaseItemDto.toProgram(): ChannelProgram? {
        val start = startDate ?: return null
        val end = endDate ?: return null
        val zone = ZoneId.systemDefault()
        return ChannelProgram(
            BaseItem(this, useSeriesForPrimary = false),
            start.atZone(zone).toInstant().toEpochMilli(),
            end.atZone(zone).toInstant().toEpochMilli(),
        )
    }

    private const val FRESH_MS = 15L * 60_000L
    private const val HOUR_MS = 3_600_000L
    private const val GUIDE_HOURS = 2L
    private const val LATER_HOURS = 12L
    private const val GUIDE_BATCH = 100
    private const val GUIDE_AT_ONCE = 3
    private const val KEPT_MAX_AGE_MS = 24L * HOUR_MS

    /** Enough for the two lines a story gets */
    private const val KEPT_STORY = 300
    private const val NO_NUMBER = 5000
}

/** The channels and the guide as Jellyfin sent them, kept on the device between app starts (15A) */
@Serializable
internal data class SavedGuide(
    val channels: List<BaseItemDto>,
    val programs: List<BaseItemDto>,
)
