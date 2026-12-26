package com.github.damontecres.wholphin.services

import android.content.Context
import android.util.Base64
import android.widget.Toast
import androidx.core.content.edit
import androidx.datastore.core.DataStore
import com.github.damontecres.wholphin.R
import com.github.damontecres.wholphin.data.ServerRepository
import com.github.damontecres.wholphin.preferences.AppPreference
import com.github.damontecres.wholphin.preferences.AppPreferences
import com.github.damontecres.wholphin.preferences.BenflixPreferences
import com.github.damontecres.wholphin.preferences.InterfacePreferences
import com.github.damontecres.wholphin.preferences.PlaybackPreferences
import com.github.damontecres.wholphin.preferences.updateBenflixPreferences
import com.github.damontecres.wholphin.ui.door.PageRows
import com.github.damontecres.wholphin.ui.door.RowOrder
import com.github.damontecres.wholphin.ui.playback.BenflixPlayerPrefs
import com.github.damontecres.wholphin.ui.showToast
import com.github.damontecres.wholphin.ui.theme.ProfileColours
import com.github.damontecres.wholphin.ui.theme.ThemeChoices
import com.github.damontecres.wholphin.ui.theme.toChoice
import com.github.damontecres.wholphin.util.WholphinDispatchers
import com.github.damontecres.wholphin.util.launch
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.debounce
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withContext
import org.jellyfin.sdk.model.UUID
import org.json.JSONObject
import timber.log.Timber
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Benflix "Settings follow you": a person's own settings (subtitle look, skipping, autoplay,
 * profile colour, late-night look and so on) are saved to their Jellyfin account. When they
 * sign in on another TV or phone, or pick their profile on a shared TV, their settings come back.
 *
 * Their profile picture, "Always skip filler", the Dubbed/Subbed pick for each anime and the rows they chose for Home,
 * Movies, Shows and Anime follow them too.
 *
 * Things that only make sense on one device are not synced: player choice, Lite mode, refresh rate and
 * other display options, the screensaver, download folders, which tiles the Who's
 * watching screen shows, the games server address, and these Benflix ones (see [withoutDeviceParts]):
 * the come-back timer ("Ask Who's watching again after"), mobile data quality, tap vibration on phones,
 * and "Styled subtitles in MPV" (it depends on whether this device can run MPV).
 * So the device check's picks (Lite mode and screensaver motion, see BenflixDeviceCheck) and the Kids
 * bedtime hour stay on the device they were made for.
 * Changes made while the Kids profile is open are never saved to the grown-up's account.
 */
@Singleton
class BenflixSettingsSync
    @Inject
    constructor(
        @param:ApplicationContext private val context: Context,
        private val displayPreferencesService: DisplayPreferencesService,
        private val preferencesDataStore: DataStore<AppPreferences>,
        private val serverRepository: ServerRepository,
        private val profilePictureSync: ProfilePictureSync,
    ) {
        /** The user whose saved settings have been loaded on this device (uploads wait until then) */
        @Volatile private var readyUserId: UUID? = null

        private val _ready = MutableStateFlow<UUID?>(null)

        /** The person whose saved settings have finished loading (the welcome setup waits for this) */
        val ready: StateFlow<UUID?> = _ready

        @Volatile private var lastSynced: String? = null

        /** Called when someone signs in or a profile is picked */
        suspend fun restoreFor(userId: UUID) {
            readyUserId = null
            _ready.value = null
            var nextUpMoved = true
            var loaded = false
            try {
                val customPrefs =
                    displayPreferencesService
                        .getDisplayPreferences(userId)
                        .customPrefs
                nextUpMoved = customPrefs[NEXT_UP_MOVED_KEY] != null
                serverRepository.current.value
                    ?.takeIf { it.user.id == userId }
                    ?.let { profilePictureSync.restore(it.server.url, it.user, customPrefs) }
                customPrefs[EXTRAS_KEY]?.let { restoreExtras(it) }
                takeRows(userId, customPrefs[ROWS_KEY])
                lastExtras = customPrefs[EXTRAS_KEY]
                val saved = customPrefs[KEY]
                if (saved != null) {
                    val parsed = AppPreferences.parseFrom(Base64.decode(saved, Base64.NO_WRAP))
                    var changed = false
                    preferencesDataStore.updateData { current ->
                        val merged = current.withPersonal(parsed)
                        changed = merged.personalPart() != current.personalPart()
                        merged
                    }
                    lastSynced = saved
                    val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
                    val shownKey = "restored_$userId"
                    if (changed && !prefs.getBoolean(shownKey, false)) {
                        prefs.edit { putBoolean(shownKey, true) }
                        showToast(context, context.getString(R.string.benflix_settings_restored), Toast.LENGTH_LONG)
                    }
                } else {
                    lastSynced = null
                }
                // The theme also travels as a plain name, so the browser version can share it
                ThemeChoices.firstOrNull { it.key == customPrefs[THEME_KEY] }?.let { theme ->
                    preferencesDataStore.updateData { current ->
                        if (current.benflixPreferences.look == theme.choice) {
                            current
                        } else {
                            current.updateBenflixPreferences { look = theme.choice }
                        }
                    }
                }
                loaded = true
            } catch (ex: CancellationException) {
                throw ex
            } catch (ex: Exception) {
                Timber.w(ex, "Could not load saved Benflix settings")
                lastSynced = null
            }
            // Couldn't read their saved settings: don't save this device's settings (maybe the last
            // person's) over theirs. Uploads stay off until their settings load next time.
            if (!loaded) {
                _ready.value = userId
                return
            }
            if (!nextUpMoved) moveNextUpCountdown(userId)
            readyUserId = userId
            _ready.value = userId
            // Save this device's settings as theirs if they have none saved yet
            upload(preferencesDataStore.data.first())
            uploadExtras()
            uploadRows()
        }

        /** Better rows (Ben 2026-12-26): the rows chosen for Home, Movies, Shows and Anime (open pages load again) */
        private suspend fun takeRows(
            userId: UUID,
            saved: String?,
        ) = withContext(WholphinDispatchers.Main) { PageRows.fromAccount(context, userId, saved) }

        /** Looks for rows chosen on another TV, phone or browser (Choose your rows asks when it opens) */
        suspend fun readRows() {
            val userId = serverRepository.currentUser?.id ?: return
            if (userId != readyUserId || KidsMode.isActive) return
            try {
                takeRows(userId, displayPreferencesService.getDisplayPreferences(userId).customPrefs[ROWS_KEY])
            } catch (ex: CancellationException) {
                throw ex
            } catch (ex: Exception) {
                Timber.w(ex, "Could not read the chosen rows")
            }
        }

        /** Saves rows chosen here to the account, each page by itself. If Tower is away they go the next time. */
        private suspend fun uploadRows() {
            val userId = serverRepository.currentUser?.id ?: return
            if (userId != readyUserId || KidsMode.isActive) return
            val pages = PageRows.unsent(context, userId)
            if (pages.isEmpty()) return
            try {
                displayPreferencesService.updateDisplayPreferences(userId) {
                    put(ROWS_KEY, RowOrder.merged(this[ROWS_KEY], pages))
                }
                PageRows.sent(context, userId, pages)
                Timber.i("Saved the chosen rows to the account")
            } catch (ex: CancellationException) {
                throw ex
            } catch (ex: Exception) {
                Timber.w(ex, "Could not save the chosen rows")
            }
        }

        @Volatile private var lastExtras: String? = null

        /** Benflix settings kept outside the main settings: Always skip filler, the anime Dubbed/Subbed picks and the Channels picks */
        private fun extrasNow(): String =
            JSONObject()
                .put(EXTRA_SKIP_FILLER, BenflixPlayerPrefs.alwaysSkipFiller(context))
                .put(EXTRA_DUB, JSONObject(BenflixDubChoice.all()))
                .put(EXTRA_CHANNELS, ChannelPrefs.toJson())
                .toString()

        private fun restoreExtras(saved: String) {
            try {
                val json = JSONObject(saved)
                if (json.has(EXTRA_SKIP_FILLER)) {
                    BenflixPlayerPrefs.setAlwaysSkipFiller(context, json.getBoolean(EXTRA_SKIP_FILLER))
                }
                json.optJSONObject(EXTRA_CHANNELS)?.let { ChannelPrefs.restore(it) }
                json.optJSONObject(EXTRA_DUB)?.let { dub ->
                    BenflixDubChoice.replaceAll(dub.keys().asSequence().associateWith { dub.getString(it) })
                }
            } catch (ex: Exception) {
                Timber.w(ex, "Could not read saved Benflix extras")
            }
        }

        private suspend fun uploadExtras() {
            val userId = serverRepository.currentUser?.id ?: return
            if (userId != readyUserId || KidsMode.isActive) return
            val encoded = extrasNow()
            if (encoded == lastExtras) return
            try {
                displayPreferencesService.updateDisplayPreferences(userId) { put(EXTRAS_KEY, encoded) }
                lastExtras = encoded
                Timber.i("Saved Benflix extras to the account")
            } catch (ex: CancellationException) {
                throw ex
            } catch (ex: Exception) {
                Timber.w(ex, "Could not save Benflix extras")
            }
        }

        /** Nudged whenever Always skip filler or a Dubbed/Subbed pick changes */
        private val extrasChanged = MutableStateFlow(0)

        // Kept here so Android doesn't forget the listener (it only holds on to it weakly)
        private val extrasListener =
            android.content.SharedPreferences.OnSharedPreferenceChangeListener { _, _ -> extrasChanged.value++ }

        /**
         * The next-episode countdown used to start at 15 seconds. Ben wanted 5, so anyone still on the
         * old 15 is moved to 5 once (someone who picks 15 again later keeps it).
         */
        private suspend fun moveNextUpCountdown(userId: UUID) {
            try {
                preferencesDataStore.updateData { current ->
                    if (current.playbackPreferences.autoPlayNextDelaySeconds == OLD_NEXT_UP_SECONDS) {
                        current
                            .toBuilder()
                            .setPlaybackPreferences(
                                current.playbackPreferences
                                    .toBuilder()
                                    .setAutoPlayNextDelaySeconds(AppPreference.AutoPlayNextDelay.defaultValue)
                                    .build(),
                            ).build()
                    } else {
                        current
                    }
                }
                displayPreferencesService.updateDisplayPreferences(userId) {
                    put(NEXT_UP_MOVED_KEY, "1")
                }
            } catch (ex: CancellationException) {
                throw ex
            } catch (ex: Exception) {
                Timber.w(ex, "Could not move the next episode countdown")
            }
        }

        /** Watches for setting changes and saves them to the person's account a few seconds later */
        @OptIn(FlowPreview::class)
        suspend fun watchForChanges() {
            coroutineScope {
                launch {
                    listOf(BenflixPlayerPrefs.FILE, BenflixDubChoice.PREFS, ChannelPrefs.PREFS, PageRows.PREFS).forEach {
                        context.getSharedPreferences(it, Context.MODE_PRIVATE).registerOnSharedPreferenceChangeListener(extrasListener)
                    }
                    extrasChanged
                        .debounce(3_000)
                        .collect {
                            uploadExtras()
                            uploadRows()
                        }
                }
                preferencesDataStore.data
                    .distinctUntilChanged { old, new -> old.personalPart() == new.personalPart() }
                    .debounce(3_000)
                    .collect { upload(it) }
            }
        }

        private suspend fun upload(prefs: AppPreferences) {
            val userId = serverRepository.currentUser?.id ?: return
            if (userId != readyUserId || KidsMode.isActive) return
            // Remember their colour on this device: it says which new picture an old sea friend became
            // (on the main thread: the Who's watching tiles read it while they draw)
            val accent = prefs.benflixPreferences.accent
            withContext(WholphinDispatchers.Main) {
                ProfileColours.set(context, userId, accent)
            }
            val encoded = Base64.encodeToString(prefs.personalPart().toByteArray(), Base64.NO_WRAP)
            if (encoded == lastSynced) return
            try {
                displayPreferencesService.updateDisplayPreferences(userId) {
                    put(KEY, encoded)
                    put(
                        THEME_KEY,
                        prefs.benflixPreferences.look
                            .toChoice()
                            .key,
                    )
                }
                lastSynced = encoded
                Timber.i("Saved Benflix settings to the account")
            } catch (ex: CancellationException) {
                throw ex
            } catch (ex: Exception) {
                Timber.w(ex, "Could not save Benflix settings")
            }
        }

        companion object {
            private const val KEY = "benflix.settings.v1"

            /** The picked theme as a plain name ("glowfin", "sunset"), shared with the browser version */
            private const val THEME_KEY = "glowfin.theme"
            private const val PREFS = "benflix_settings_sync"
            private const val NEXT_UP_MOVED_KEY = "benflix.nextup5"
            private const val OLD_NEXT_UP_SECONDS = 15L
            private const val EXTRAS_KEY = "benflix.extras.v1"

            /** The rows chosen for each page, shared with the browser version (see RowOrder) */
            private const val ROWS_KEY = "glowfin.rows.v1"
            private const val EXTRA_SKIP_FILLER = "skipFiller"
            private const val EXTRA_DUB = "dub"
            private const val EXTRA_CHANNELS = "channels"
        }
    }

/** Just the settings that belong to the person (not the device) */
fun AppPreferences.personalPart(): AppPreferences {
    val playback = playbackPreferences
    val ui = interfacePreferences
    return AppPreferences
        .newBuilder()
        .setBenflixPreferences(benflixPreferences.withoutDeviceParts())
        .setPlaybackPreferences(
            PlaybackPreferences
                .newBuilder()
                .setSkipForwardMs(playback.skipForwardMs)
                .setSkipBackMs(playback.skipBackMs)
                .setSkipBackOnResumeSeconds(playback.skipBackOnResumeSeconds)
                .setAutoPlayNext(playback.autoPlayNext)
                .setAutoPlayNextDelaySeconds(playback.autoPlayNextDelaySeconds)
                .setPassOutProtectionMs(playback.passOutProtectionMs)
                .setShowNextUpWhenValue(playback.showNextUpWhenValue)
                .setSkipIntrosValue(playback.skipIntrosValue)
                .setSkipOutrosValue(playback.skipOutrosValue)
                .setSkipCommercialsValue(playback.skipCommercialsValue)
                .setSkipRecapsValue(playback.skipRecapsValue)
                .setSkipPreviewsValue(playback.skipPreviewsValue)
                .build(),
        ).setInterfacePreferences(
            InterfacePreferences
                .newBuilder()
                .setSubtitlesPreferences(ui.subtitlesPreferences)
                .setPlayThemeSongsValue(ui.playThemeSongsValue)
                .setShowClock(ui.showClock)
                .setAppThemeColorsValue(ui.appThemeColorsValue)
                .build(),
        ).build()
}

/** These settings with the person's own settings from [saved] put on top */
fun AppPreferences.withPersonal(saved: AppPreferences): AppPreferences {
    val p = saved.playbackPreferences
    val ui = saved.interfacePreferences
    return toBuilder()
        // Their saved Benflix settings, but this device keeps its own device-only ones
        .setBenflixPreferences(saved.benflixPreferences.withDevicePartsFrom(benflixPreferences))
        .setPlaybackPreferences(
            playbackPreferences
                .toBuilder()
                .setSkipForwardMs(p.skipForwardMs)
                .setSkipBackMs(p.skipBackMs)
                .setSkipBackOnResumeSeconds(p.skipBackOnResumeSeconds)
                .setAutoPlayNext(p.autoPlayNext)
                .setAutoPlayNextDelaySeconds(p.autoPlayNextDelaySeconds)
                .setPassOutProtectionMs(p.passOutProtectionMs)
                .setShowNextUpWhenValue(p.showNextUpWhenValue)
                .setSkipIntrosValue(p.skipIntrosValue)
                .setSkipOutrosValue(p.skipOutrosValue)
                .setSkipCommercialsValue(p.skipCommercialsValue)
                .setSkipRecapsValue(p.skipRecapsValue)
                .setSkipPreviewsValue(p.skipPreviewsValue)
                .build(),
        ).setInterfacePreferences(
            interfacePreferences
                .toBuilder()
                .setSubtitlesPreferences(ui.subtitlesPreferences)
                .setPlayThemeSongsValue(ui.playThemeSongsValue)
                .setShowClock(ui.showClock)
                .setAppThemeColorsValue(ui.appThemeColorsValue)
                .build(),
        ).build()
}

/**
 * Benflix settings that belong to this device, not the person: never saved to the account, and never
 * taken from it (older saved copies may still hold them; they're ignored).
 * - resume_minutes: the come-back timer ("Ask Who's watching again after"), a shared TV vs. your own phone
 * - mobile_data_quality: only matters on a phone's mobile data
 * - haptics_off: tap vibration, phones only
 * - auto_mpv_styled_subs: needs MPV, which not every device can run
 */
private fun BenflixPreferences.withoutDeviceParts(): BenflixPreferences =
    toBuilder()
        .clearResumeMinutes()
        .clearMobileDataQuality()
        .clearHapticsOff()
        .clearAutoMpvStyledSubs()
        .build()

/** These settings with [device]'s own device-only settings kept */
private fun BenflixPreferences.withDevicePartsFrom(device: BenflixPreferences): BenflixPreferences =
    toBuilder()
        .setResumeMinutes(device.resumeMinutes)
        .setMobileDataQualityValue(device.mobileDataQualityValue)
        .setHapticsOff(device.hapticsOff)
        .setAutoMpvStyledSubs(device.autoMpvStyledSubs)
        .build()
