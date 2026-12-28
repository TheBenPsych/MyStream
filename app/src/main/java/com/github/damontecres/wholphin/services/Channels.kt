package com.github.damontecres.wholphin.services

import android.os.Handler
import android.os.Looper
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEvent
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.type
import com.github.damontecres.wholphin.data.model.BaseItem
import com.github.damontecres.wholphin.ui.nav.Destination
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import org.jellyfin.sdk.api.client.ApiClient
import java.util.UUID

/**
 * One thing on a channel, with when it starts and ends (epoch millis).
 * [noGuide]: a live channel with no TV guide, shown as one long "Live" block.
 */
data class ChannelProgram(
    val item: BaseItem,
    val startMs: Long,
    val endMs: Long,
    val noGuide: Boolean = false,
)

/** A free live TV channel from the server's Live TV (see server/benflix_livetv.py) */
data class LiveChannel(
    val id: UUID,
    val name: String,
    val item: BaseItem,
)

/**
 * The live channel types, with the first channel number of each: the server numbers live channels in blocks by type
 * (keep in step with CATEGORIES in server/benflix_livetv.py and TYPES in server/web/js/livetv.js).
 */
private val LiveTvGroups =
    listOf(
        100 to "News",
        200 to "Local News",
        300 to "Movies",
        500 to "Drama & Crime",
        700 to "True Crime",
        900 to "Comedy",
        1100 to "Reality",
        1300 to "Game Shows",
        1400 to "Kids & Family",
        1600 to "Sports",
        1800 to "Sci-Fi & Anime",
        1900 to "Classic TV",
        2000 to "Westerns",
        2100 to "Documentaries & Nature",
        2300 to "Food & Home",
        2500 to "Cars & Outdoors",
        2600 to "Music",
        2800 to "Relax & Scenery",
        2900 to "Holiday",
        3000 to "Shopping & Faith",
        3100 to NO_TYPE,
    )

/** The numbers from before 2026-12-28, for a Tower that hasn't got the longer list yet: no channel above 1399 */
private val OldLiveTvGroups =
    listOf(
        100 to "News",
        200 to "Movies",
        300 to "Comedy",
        400 to "Drama & Crime",
        500 to "Reality",
        600 to "Kids & Family",
        700 to "Sports",
        800 to "Sci-Fi & Anime",
        900 to "Classic TV",
        1100 to "Documentaries & Nature",
        1200 to "Food & Home",
        1300 to "Holiday",
    )

/** What a channel whose number fits no type is under */
const val NO_TYPE = "Live TV"

/** Which type each channel number belongs to, in a list with [numbers] in it */
internal fun liveTypes(numbers: Collection<Int>): (Int) -> String {
    val blocks = if (numbers.any { it in 1400..3099 }) LiveTvGroups else OldLiveTvGroups
    return { number -> blocks.lastOrNull { number >= it.first }?.second ?: NO_TYPE }
}

/** The group heading a channel goes under in the guide */
fun ChannelSchedule.group(): String = type

/** The starred channels' group at the top of the guide */
const val FAVOURITES_GROUP = "Favourites"

/** A free live channel in the guide (Glowfin, Nov 2026: real live channels only, no home-made ones) */
data class ChannelSchedule(
    val number: Int,
    val programs: List<ChannelProgram>,
    val live: LiveChannel,
    /** Its type (News, Movies...), from its number */
    val type: String,
) {
    val title: String get() = live.name

    /** What favourites and Recently watched save the channel as (live numbers can change, names don't) */
    val key: String get() = "live:" + live.name.lowercase()

    fun programAt(timeMs: Long): ChannelProgram? = programs.firstOrNull { timeMs >= it.startMs && timeMs < it.endMs }

    fun between(
        fromMs: Long,
        toMs: Long,
    ): List<ChannelProgram> = programs.filter { it.endMs > fromMs && it.startMs < toMs }
}

/** What the watching banner shows: the channel, what's on with time left, what's next */
data class ChannelBannerInfo(
    val number: Int,
    val name: String,
    val now: String?,
    val startMs: Long,
    val endMs: Long,
    val next: String?,
    val nextStartMs: Long,
    val key: String,
    /** The live channel's id, for its logo */
    val channelId: UUID,
)

private fun bannerFor(
    schedule: ChannelSchedule,
    now: Long,
): ChannelBannerInfo {
    val on = schedule.programAt(now)?.takeIf { !it.noGuide }
    val next = on?.let { current -> schedule.programs.firstOrNull { it.startMs >= current.endMs && !it.noGuide } }
    return ChannelBannerInfo(
        number = schedule.number,
        name = schedule.title,
        now = on?.item?.title,
        startMs = on?.startMs ?: 0L,
        endMs = on?.endMs ?: 0L,
        next = next?.item?.title,
        nextStartMs = next?.startMs ?: 0L,
        key = schedule.key,
        channelId = schedule.live.id,
    )
}

/** The sleep timer on a fireplace, rain or music channel */
data class SleepTimer(
    val minutes: Int,
    /** When it closes the channel (epoch millis) */
    val at: Long,
)

/**
 * Today's live channels, and which one you're watching, so Up/Down in the player can flip channels
 */
object ChannelSession {
    private var schedules: List<ChannelSchedule> = emptyList()

    /** The channel being watched while watching from the guide */
    private var currentNumber: Int? = null
    private var currentItemId: UUID? = null

    private val _banner = MutableStateFlow<ChannelBannerInfo?>(null)

    /** The watching banner, shown for a moment after you change channel */
    val banner: StateFlow<ChannelBannerInfo?> = _banner

    fun clearBanner() {
        _banner.value = null
    }

    /** Counts the channel for Your channels once it has been on for a while, so flipping past one doesn't */
    private val counter by lazy { Handler(Looper.getMainLooper()) }
    private var counting: Runnable? = null

    /** Leave channel mode, e.g. when the guide opens again */
    fun stopWatching() {
        counting?.let { counter.removeCallbacks(it) }
        counting = null
        _sleep.value = null
        currentNumber = null
        currentItemId = null
        _banner.value = null
    }

    val lastNumber: Int? get() = currentNumber

    /**
     * What's on the live channel [itemId] right now (for the player's Live TV bar), or null when it
     * isn't one of today's live channels. Its times are 0 when the channel has no TV guide.
     */
    fun liveNow(itemId: UUID?): ChannelBannerInfo? {
        if (itemId == null) return null
        val schedule = schedules.firstOrNull { it.live.id == itemId } ?: return null
        return bannerFor(schedule, System.currentTimeMillis())
    }

    /** Today's line-up, for the guide in the player */
    val lineup: List<ChannelSchedule> get() = schedules

    /** True while [playingItemId] is a channel picked from the guide (so the side guide can open) */
    fun isWatching(playingItemId: UUID?): Boolean = currentNumber != null && playingItemId != null && playingItemId == currentItemId

    /**
     * Today's live channels. [onProgress] gets the channels as they come in (in channel order).
     * Kids get none: live channels have no age ratings.
     */
    suspend fun load(
        api: ApiClient,
        userId: UUID?,
        kids: Boolean,
        onProgress: (List<ChannelSchedule>) -> Unit = {},
        diskCache: DiskCache? = null,
    ): List<ChannelSchedule> {
        if (kids) {
            schedules = emptyList()
            return emptyList()
        }
        val all = LiveChannels.load(api, userId, onProgress, diskCache)
        schedules = all
        // "Remind me every time" looks further ahead than the page needs to
        val every = ChannelPrefs.everyTime.value
        val asked = all.filter { s -> every.any { it.startsWith("${s.key}|") } }
        if (asked.isNotEmpty()) {
            val later = LiveChannels.later(api, userId, asked.map { it.live.id })
            ChannelPrefs.addEveryTime(asked.map { it.copy(programs = later[it.live.id] ?: it.programs) })
        }
        return all
    }

    /** Start watching [schedule], like turning on the TV */
    fun tune(
        navigationManager: NavigationManager,
        schedule: ChannelSchedule,
        replacePlayer: Boolean = false,
    ) {
        val live = schedule.live
        ChannelPrefs.addRecent(schedule.key)
        counting?.let { counter.removeCallbacks(it) }
        counting = Runnable { ChannelPrefs.addWatched(schedule.key) }.also { counter.postDelayed(it, COUNTS_AFTER_MS) }
        currentNumber = schedule.number
        currentItemId = live.id
        _banner.value = bannerFor(schedule, System.currentTimeMillis())
        if (replacePlayer) navigationManager.goBack()
        navigationManager.navigateTo(Destination.Playback(live.id, 0L))
    }

    /** The channel you were on before this one, or null when there was none */
    fun previous(): ChannelSchedule? {
        val on = schedules.firstOrNull { it.number == currentNumber }?.key ?: return null
        val before = ChannelPrefs.recent.value.firstOrNull { it != on } ?: return null
        return schedules.firstOrNull { it.key == before }
    }

    private val _sleep = MutableStateFlow<SleepTimer?>(null)

    /** The sleep timer, or null when it's off. It stays on while you change channel. */
    val sleep: StateFlow<SleepTimer?> = _sleep

    /** 30, 60, 90 minutes, then off again */
    fun nextSleep() {
        val minutes = (_sleep.value?.minutes ?: 0) + SLEEP_STEP
        _sleep.value =
            if (minutes > SLEEP_MOST) null else SleepTimer(minutes, System.currentTimeMillis() + minutes * 60_000L)
    }

    fun stopSleep() {
        _sleep.value = null
    }

    /** Is [itemId] a fireplace, rain or music channel, one to fall asleep to? */
    fun isBackground(itemId: UUID?): Boolean = schedules.firstOrNull { it.live.id == itemId }?.type in BACKGROUND_TYPES

    /**
     * In the player while watching a channel: Right goes back to the last channel, Up = next channel, Down = the one before
     * (also the remote's CH+/CH- buttons). Returns true when the press was used.
     */
    fun handlePlayerKey(
        event: KeyEvent,
        controlsVisible: Boolean,
        playingItemId: UUID?,
        navigationManager: NavigationManager,
    ): Boolean {
        val number = currentNumber ?: return false
        if (playingItemId == null || playingItemId != currentItemId || schedules.isEmpty()) return false
        if (event.key == Key.DirectionRight || event.key == Key.LastChannel) {
            if (controlsVisible && event.key == Key.DirectionRight) return false
            val before = previous() ?: return false
            if (event.type == KeyEventType.KeyUp) tune(navigationManager, before, replacePlayer = true)
            return true
        }
        val step =
            when (event.key) {
                Key.ChannelUp -> 1
                Key.ChannelDown -> -1
                Key.DirectionUp -> if (controlsVisible) return false else 1
                Key.DirectionDown -> if (controlsVisible) return false else -1
                else -> return false
            }
        // Act when the button is let go, but keep the press from the player either way
        if (event.type == KeyEventType.KeyUp) {
            // The types switched off in Edit guide are skipped
            val hidden = ChannelPrefs.hidden.value
            val list = schedules.filter { it.type !in hidden || it.number == number }
            val index = list.indexOfFirst { it.number == number }
            val next = list[Math.floorMod(index + step, list.size)]
            tune(navigationManager, next, replacePlayer = true)
        }
        return true
    }

    private const val COUNTS_AFTER_MS = 2 * 60_000L
    private const val SLEEP_STEP = 30
    private const val SLEEP_MOST = 90
}
