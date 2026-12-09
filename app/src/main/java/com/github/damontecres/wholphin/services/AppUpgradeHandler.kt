package com.github.damontecres.wholphin.services

import android.content.Context
import android.content.pm.PackageInfo
import android.os.Build
import androidx.compose.ui.graphics.toArgb
import androidx.core.content.edit
import androidx.datastore.core.DataStore
import androidx.preference.PreferenceManager
import com.github.damontecres.wholphin.data.CurrentUser
import com.github.damontecres.wholphin.data.JellyfinServerDao
import com.github.damontecres.wholphin.data.MostRecentServerProvider
import com.github.damontecres.wholphin.data.PlaybackLanguageChoiceDao
import com.github.damontecres.wholphin.data.RememberedTabDao
import com.github.damontecres.wholphin.data.SeerrServerDao
import com.github.damontecres.wholphin.data.SeriesTrackChoiceDao
import com.github.damontecres.wholphin.data.model.JellyfinUser
import com.github.damontecres.wholphin.data.model.RememberedTab
import com.github.damontecres.wholphin.data.model.SeriesTrackChoice
import com.github.damontecres.wholphin.preferences.AppPreference
import com.github.damontecres.wholphin.preferences.AppPreferences
import com.github.damontecres.wholphin.preferences.BackdropStyle
import com.github.damontecres.wholphin.preferences.EdgeStyle
import com.github.damontecres.wholphin.preferences.ExperimentalPreference
import com.github.damontecres.wholphin.preferences.HdrOverrideMode
import com.github.damontecres.wholphin.preferences.PlayerBackend
import com.github.damontecres.wholphin.preferences.ScreensaverPreference
import com.github.damontecres.wholphin.preferences.SubtitlePreferences
import com.github.damontecres.wholphin.preferences.ThemeSongVolume
import com.github.damontecres.wholphin.preferences.update
import com.github.damontecres.wholphin.preferences.updateAdvancedPreferences
import com.github.damontecres.wholphin.preferences.updateExperimentalPreferences
import com.github.damontecres.wholphin.preferences.updateHomePagePreferences
import com.github.damontecres.wholphin.preferences.updateInterfacePreferences
import com.github.damontecres.wholphin.preferences.updateLiveTvPreferences
import com.github.damontecres.wholphin.preferences.updateMpvOptions
import com.github.damontecres.wholphin.preferences.updateMusicPreferences
import com.github.damontecres.wholphin.preferences.updatePhotoPreferences
import com.github.damontecres.wholphin.preferences.updatePlaybackOverrides
import com.github.damontecres.wholphin.preferences.updatePlaybackPreferences
import com.github.damontecres.wholphin.preferences.updateScreensaverPreferences
import com.github.damontecres.wholphin.preferences.updateSearchPreferences
import com.github.damontecres.wholphin.preferences.updateSubtitlePreferences
import com.github.damontecres.wholphin.ui.preferences.PreferencesViewModel
import com.github.damontecres.wholphin.ui.preferences.subtitle.SubtitleSettings
import com.github.damontecres.wholphin.ui.preferences.subtitle.shouldEnableSeparateHdrToggle
import com.github.damontecres.wholphin.ui.setup.seerr.migrateSeerrUrl
import com.github.damontecres.wholphin.util.Version
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.firstOrNull
import org.jellyfin.sdk.model.api.BaseItemKind
import org.jellyfin.sdk.model.serializer.toUUIDOrNull
import timber.log.Timber
import java.io.File
import java.util.UUID
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Handles any changes needed when the app in upgraded on the device such as setting new preferences
 */
@Singleton
class AppUpgradeHandler
    @Inject
    constructor(
        @param:ApplicationContext private val context: Context,
        private val appPreferences: DataStore<AppPreferences>,
        private val seerrServerDao: SeerrServerDao,
        private val serverDao: JellyfinServerDao,
        private val rememberedTabDao: RememberedTabDao,
        private val mostRecentServerProvider: MostRecentServerProvider,
        private val playbackLanguageChoiceDao: PlaybackLanguageChoiceDao,
        private val seriesTrackChoiceDao: SeriesTrackChoiceDao,
        private val deviceProfileService: DeviceProfileService,
    ) {
        val pkgInfo: PackageInfo get() = context.packageManager.getPackageInfo(context.packageName, 0)
        val currentVersion: Version get() = Version.fromString(pkgInfo.versionName!!)

        fun needUpgrade(): Boolean {
            val prefs = PreferenceManager.getDefaultSharedPreferences(context)
            val previousVersion = prefs.getString(VERSION_NAME_CURRENT_KEY, null)
            val previousVersionCode = prefs.getLong(VERSION_CODE_CURRENT_KEY, -1)

            val newVersion = pkgInfo.versionName!!
            val newVersionCode =
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                    pkgInfo.longVersionCode
                } else {
                    pkgInfo.versionCode.toLong()
                }
            Timber.i(
                "App versions: $previousVersion=>$newVersion, $previousVersionCode=>$newVersionCode",
            )
            return newVersion != previousVersion || newVersionCode != previousVersionCode
        }

        suspend fun run() {
            Timber.i("App upgrade started")
            val prefs = PreferenceManager.getDefaultSharedPreferences(context)
            val previousVersion = prefs.getString(VERSION_NAME_CURRENT_KEY, null)
            val previousVersionCode = prefs.getLong(VERSION_CODE_CURRENT_KEY, -1)

            val newVersion = pkgInfo.versionName!!
            val newVersionCode =
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                    pkgInfo.longVersionCode
                } else {
                    pkgInfo.versionCode.toLong()
                }
            // Store the previous and new version info
            prefs.edit(true) {
                putString(VERSION_NAME_PREVIOUS_KEY, previousVersion)
                putLong(VERSION_CODE_PREVIOUS_KEY, previousVersionCode)
                putString(VERSION_NAME_CURRENT_KEY, newVersion)
                putLong(VERSION_CODE_CURRENT_KEY, newVersionCode)
            }
            try {
                upgradeApp(
                    Version.fromString(previousVersion ?: "0.0.0"),
                    Version.fromString(newVersion),
                    appPreferences,
                )
            } catch (ex: Exception) {
                Timber.e(ex, "Exception during app upgrade")
            }
            Timber.i("App upgrade complete")
        }

        /**
         * Benflix: after every app update, look at this device again and re-apply the device check's
         * picks (Lite mode, screensaver motion), quietly. Settings the person changed themselves stay.
         */
        suspend fun rerunDeviceCheck() = BenflixDeviceCheck.rerun(context, appPreferences, deviceProfileService.mediaCodecCapabilitiesTest)

        /**
         * Gets the font MPV uses for subtitles ready in the app's files folder.
         *
         * Benflix: the full font (6 MB, with letters for every language) used to ship inside the app and was
         * copied again on every update. Now the app carries only a small Roboto font, which is put in place
         * right away so subtitles always show, and the full font is downloaded once in the background and
         * kept across updates.
         */
        @Synchronized
        fun copySubfont(
            @Suppress("UNUSED_PARAMETER") overwrite: Boolean,
        ) {
            val outputFile = File(context.filesDir, SUBFONT_FILE)
            val fullMarker = File(context.filesDir, "$SUBFONT_FILE.full")
            try {
                if (!outputFile.exists() || outputFile.length() == 0L) {
                    val tempFile = File(context.filesDir, "$SUBFONT_FILE.tmp")
                    context.assets.open(SUBFONT_FALLBACK).use { input ->
                        tempFile.outputStream().use { output -> input.copyTo(output) }
                    }
                    swapIn(tempFile, outputFile)
                    fullMarker.delete()
                    Timber.i("Put the small subtitle font in place")
                }
            } catch (ex: Exception) {
                Timber.e(ex, "Exception copying the small subtitle font")
            }
            if (fullMarker.exists()) return
            try {
                val tempFile = File(context.filesDir, "$SUBFONT_FILE.download")
                val request =
                    okhttp3.Request
                        .Builder()
                        .url(SUBFONT_URL)
                        .build()
                okhttp3
                    .OkHttpClient()
                    .newCall(request)
                    .execute()
                    .use { response ->
                        if (!response.isSuccessful) {
                            Timber.w("Full subtitle font download failed: %s", response.code)
                            return
                        }
                        tempFile.outputStream().use { output -> response.body.byteStream().copyTo(output) }
                    }
                if (tempFile.length() < SUBFONT_MIN_BYTES) {
                    Timber.w("Full subtitle font download was too small (%s bytes)", tempFile.length())
                    tempFile.delete()
                    return
                }
                swapIn(tempFile, outputFile)
                fullMarker.createNewFile()
                Timber.i("Downloaded the full subtitle font")
            } catch (ex: Exception) {
                Timber.w(ex, "Couldn't download the full subtitle font, will try again next start")
            }
        }

        private fun swapIn(
            tempFile: File,
            outputFile: File,
        ) {
            // A player starting mid-copy never sees half a font
            if (!tempFile.renameTo(outputFile)) {
                outputFile.delete()
                tempFile.renameTo(outputFile)
            }
        }

        companion object {
            const val VERSION_NAME_PREVIOUS_KEY = "version.previous.name"
            const val VERSION_CODE_PREVIOUS_KEY = "version.previous.code"
            const val VERSION_NAME_CURRENT_KEY = "version.current.name"
            const val VERSION_CODE_CURRENT_KEY = "version.current.code"

            /** Set once the old outlined subtitles were moved to the soft shadow (Redesign 2 players) */
            private const val SUBTITLE_SHADOW_KEY = "benflix.subtitles.softShadow"

            /** Set once everyone was moved to the standard Benflix subtitle look (Atkinson, white, black outline) */
            private const val SUBTITLE_STANDARD_KEY = "benflix.subtitles.standardLook"

            /** Set once TVs were moved to Refresh rate switching on */
            private const val REFRESH_RATE_ON_KEY = "benflix.playback.refreshRateOn"

            /** Set once everyone was moved to player controls hiding after 1 second */
            private const val CONTROLS_HIDE_1S_KEY = "benflix.playback.controlsHide1s"

            private const val SUBFONT_FILE = "subfont.ttf"
            private const val SUBFONT_FALLBACK = "font-roboto/Roboto-Regular.ttf"

            /** The full subtitle font, kept in the Benflix repo outside the app so it isn't in every update */
            private const val SUBFONT_URL =
                "https://raw.githubusercontent.com/TheBenPsych/MyStream/main/extras/subfont.ttf"
            private const val SUBFONT_MIN_BYTES = 1_000_000L
        }

        /**
         * Perform any needed upgrades
         */
        suspend fun upgradeApp(
            previous: Version,
            current: Version,
            appPreferences: DataStore<AppPreferences>,
        ) {
            if (previous.isEqualOrBefore(Version.fromString("0.1.0-2-g0"))) {
                appPreferences.updateData {
                    it.updatePlaybackOverrides {
                        ac3Supported = AppPreference.Ac3Supported.defaultValue
                        downmixStereo = AppPreference.DownMixStereo.defaultValue
//                        directPlayAss = AppPreference.DirectPlayAss.defaultValue
                        directPlayPgs = AppPreference.DirectPlayPgs.defaultValue
                    }
                }
            }
            if (previous.isEqualOrBefore(Version.fromString("0.2.3-6-g0"))) {
                appPreferences.updateData {
                    it.updateInterfacePreferences {
                        navDrawerSwitchOnFocus = AppPreference.NavDrawerSwitchOnFocus.defaultValue
                    }
                }
            }
            if (previous.isEqualOrBefore(Version.fromString("0.2.5-11-g0"))) {
                appPreferences.updateData {
                    it.updateInterfacePreferences {
                        showClock = AppPreference.ShowClock.defaultValue
                    }
                }
            }
            if (previous.isEqualOrBefore(Version.fromString("0.2.7-1-g0"))) {
                PreferencesViewModel.resetSubtitleSettings(appPreferences)
            }
            if (previous.isEqualOrBefore(Version.fromString("0.3.2-4-g0"))) {
                appPreferences.updateData {
                    it.updateSubtitlePreferences {
                        margin = SubtitleSettings.Margin.defaultValue.toInt()
                    }
                }
            }

            if (previous.isEqualOrBefore(Version.fromString("0.3.4"))) {
                appPreferences.updateData {
                    it.updateAdvancedPreferences {
                        if (imageDiskCacheSizeBytes < (AppPreference.ImageDiskCacheSize.min * AppPreference.MEGA_BIT)) {
                            imageDiskCacheSizeBytes =
                                AppPreference.ImageDiskCacheSize.defaultValue * AppPreference.MEGA_BIT
                        }
                    }
                }
            }

            if (previous.isEqualOrBefore(Version.fromString("0.3.4-2-g0"))) {
                appPreferences.updateData {
                    it.updateMpvOptions {
                        useGpuNext = AppPreference.MpvGpuNext.defaultValue
                    }
                }
            }

            if (previous.isEqualOrBefore(Version.fromString("0.3.4-4-g0"))) {
                appPreferences.updateData {
                    it.update {
                        signInAutomatically = AppPreference.SignInAuto.defaultValue
                    }
                }
            }

            if (previous.isEqualOrBefore(Version.fromString("0.3.5-0-g0"))) {
                appPreferences.updateData {
                    it.updateSubtitlePreferences {
                        if (edgeThickness < 1) {
                            edgeThickness = SubtitleSettings.EdgeThickness.defaultValue.toInt()
                        }
                    }
                }
            }
            if (previous.isEqualOrBefore(Version.fromString("0.3.5-56-g0"))) {
                appPreferences.updateData {
                    it.updateLiveTvPreferences {
                        showHeader = AppPreference.LiveTvShowHeader.defaultValue
                        favoriteChannelsAtBeginning =
                            AppPreference.LiveTvFavoriteChannelsBeginning.defaultValue
                        sortByRecentlyWatched =
                            AppPreference.LiveTvChannelSortByWatched.defaultValue
                        colorCodePrograms =
                            AppPreference.LiveTvColorCodePrograms.defaultValue
                    }
                }
            }

            if (previous.isEqualOrBefore(Version.fromString("0.3.6-52-g0"))) {
                if (Build.MODEL.equals("shield android tv", ignoreCase = true)) {
                    appPreferences.updateData {
                        it.updateMpvOptions {
                            useGpuNext = false
                        }
                    }
                }
            }

            // TODO temporarily disabled until some MPV bugs are fixed
//    if (previous.isEqualOrBefore(Version.fromString("0.4.0-1-g0"))) {
//        appPreferences.updateData {
//            it.updatePlaybackPreferences { playerBackend = PlayerBackend.PREFER_MPV }
//        }
//        showToast(context, context.getString(R.string.upgrade_mpv_toast), Toast.LENGTH_LONG)
//    }

            if (previous.isEqualOrBefore(Version.fromString("0.4.0-2-g0"))) {
                appPreferences.updateData {
                    it.updateMpvOptions {
                        useGpuNext = false
                    }
                }
            }

            if (previous.isEqualOrBefore(Version.fromString("0.4.1-6-g0"))) {
                appPreferences.updateData {
                    it.updateInterfacePreferences {
                        subtitlesPreferences =
                            subtitlesPreferences
                                .toBuilder()
                                .apply {
                                    imageSubtitleOpacity =
                                        SubtitleSettings.ImageOpacity.defaultValue.toInt()
                                }.build()
                        // Copy current subtitle prefs as HDR ones
                        hdrSubtitlesPreferences = subtitlesPreferences.toBuilder().build()
                    }
                }
            }

            if (previous.isEqualOrBefore(Version.fromString("0.4.1-7-g0"))) {
                appPreferences.updateData {
                    it.updatePhotoPreferences {
                        slideshowDuration = AppPreference.SlideshowDuration.defaultValue
                    }
                }
            }

            if (previous.isEqualOrBefore(Version.fromString("0.4.1-14-g0"))) {
                appPreferences.updateData {
                    it.updateHomePagePreferences {
                        maxDaysNextUp = AppPreference.MaxDaysNextUp.defaultValue.toInt()
                    }
                }
            }

            if (previous.isEqualOrBefore(Version.fromString("0.5.3-0-g0"))) {
                appPreferences.updateData {
                    it.updateScreensaverPreferences {
                        startDelay = ScreensaverPreference.DEFAULT_START_DELAY
                        duration = ScreensaverPreference.DEFAULT_DURATION
                        animate = ScreensaverPreference.Animate.defaultValue
                        maxAgeFilter = ScreensaverPreference.DEFAULT_MAX_AGE
                        clearItemTypes()
                        addItemTypes(BaseItemKind.MOVIE.serialName)
                        addItemTypes(BaseItemKind.SERIES.serialName)
                    }
                }
            }

            if (previous.isEqualOrBefore(Version.fromString("0.5.4-0-g0"))) {
                seerrServerDao.getServers().forEach {
                    val server = it.server
                    seerrServerDao.updateServer(
                        server.copy(url = migrateSeerrUrl(server.url)),
                    )
                }
            }

            if (previous.isEqualOrBefore(Version.fromString("0.5.4-6-g0"))) {
                appPreferences.updateData {
                    it.updateMusicPreferences {
                        showBackdrop = true
                        showLyrics = true
                        showAlbumArt = true
                    }
                }
            }

            if (previous.isEqualOrBefore(Version.fromString("0.5.4-15-g0"))) {
                appPreferences.updateData {
                    it.updateInterfacePreferences {
                        showLogos = AppPreference.ShowLogos.defaultValue
                    }
                }
            }

            if (previous.isEqualOrBefore(Version.fromString("0.6.2-1-g0"))) {
                appPreferences.updateData {
                    it.updatePlaybackOverrides {
                        assPlaybackMode = AppPreference.AssSubtitleMode.defaultValue
                    }
                }
            }

            if (previous.isEqualOrBefore(Version.fromString("0.6.2-18-g0"))) {
                appPreferences.updateData {
                    it.updatePlaybackPreferences { cinemaMode = AppPreference.CinemaMode.defaultValue }
                }
            }

            if (previous.isEqualOrBefore(Version.fromString("0.6.4-8-g0"))) {
                appPreferences.updateData {
                    it.updateSearchPreferences { showVoiceSearchButton = true }
                }
            }

            if (previous.isEqualOrBefore(Version.fromString("0.6.4-26-g0"))) {
                appPreferences.updateData {
                    it.updateInterfacePreferences {
                        clearDisplayToggles()
                        addAllDisplayToggles(AppPreference.DisplayTogglesPref.defaultValue)
                    }
                }
            }

            if (previous.isEqualOrBefore(Version.fromString("1.0.1-2-g0"))) {
                Timber.i("Starting tab migration")
                val users = mutableMapOf<UUID, JellyfinUser?>()
                val tabs =
                    appPreferences.data.first().interfacePreferences.rememberedTabsMap.mapNotNull { (key, tabIndex) ->
                        // "serverId_userId_itemId", itemId can have underscores
                        try {
                            val firstUnderScore = key.indexOf("_").takeIf { it >= 1 }
                            if (firstUnderScore != null) {
                                val secondUnderscore =
                                    key
                                        .indexOf("_", startIndex = firstUnderScore + 1)
                                        .takeIf { it >= 1 }
                                if (secondUnderscore != null) {
                                    val serverId = key.substring(0, firstUnderScore).toUUIDOrNull()
                                    val userId =
                                        key
                                            .substring(firstUnderScore + 1, secondUnderscore)
                                            .toUUIDOrNull()
                                    val itemId = key.substring(secondUnderscore + 1, key.length)
                                    if (userId != null && serverId != null) {
                                        return@mapNotNull users
                                            .getOrPut(userId) {
                                                serverDao.getUser(serverId, userId)
                                            }?.let {
                                                RememberedTab(it.rowId, itemId, tabIndex)
                                            }
                                    }
                                }
                            }
                        } catch (ex: Exception) {
                            Timber.w(ex, "Error parsing '%s'", key)
                        }
                        null
                    }
                Timber.v("Migrating %s tabs", tabs.size)
                try {
                    if (tabs.isNotEmpty()) {
                        rememberedTabDao.saveAll(tabs)
                    }
                    appPreferences.updateData {
                        it.updateInterfacePreferences {
                            clearRememberedTabs()
                        }
                    }
                } catch (ex: Exception) {
                    Timber.e(ex, "Error saving migrated tabs")
                }
            }

            if (previous.isEqualOrBefore(Version.fromString("1.0.2-8-g0"))) {
                appPreferences.updateData {
                    it.updateSubtitlePreferences {
                        useSeparateHdr = it.interfacePreferences.shouldEnableSeparateHdrToggle()
                    }
                }
            }

            if (previous.isEqualOrBefore(Version.fromString("1.0.6-0-g0"))) {
                appPreferences.updateData {
                    it.updateScreensaverPreferences {
                        dimPercent = ScreensaverPreference.DimPercentage.defaultValue.toInt()
                    }
                }
            }

            if (previous.isEqualOrBefore(Version.fromString("1.0.6-7-g0"))) {
                // preferAc3Surround was mistaken enabled by default, reset it only if the user hasn't enabled experimental settings
                appPreferences.updateData {
                    if (!it.experimentalPreferences.enabled) {
                        it.updateExperimentalPreferences {
                            preferAc3Surround =
                                ExperimentalPreference.PreferAc3ForSurround.defaultValue
                        }
                    } else {
                        it
                    }
                }
            }

            if (current.isEqualOrBefore(Version.fromString("1.0.8-0-g0"))) {
                try {
                    val prefs = appPreferences.data.firstOrNull()
                    val serverId = prefs?.currentServerId?.toUUIDOrNull()
                    val userId = prefs?.currentUserId?.toUUIDOrNull()
                    if (serverId != null && userId != null) {
                        val server = serverDao.getServer(serverId)
                        val user = server?.users?.firstOrNull { it.id == userId }
                        if (server != null && user != null) {
                            Timber.i("Migrating most recent server")
                            mostRecentServerProvider.save(CurrentUser(server.server, user))
                        }
                    }
                } catch (ex: Exception) {
                    Timber.e(ex, "Error during migration for most recent server")
                }
                appPreferences.updateData {
                    it.update {
                        currentServerId = ""
                        currentUserId = ""
                    }
                }
            }

            if (previous.isEqualOrBefore(Version.fromString("1.0.10"))) {
                // directPlayDolbyVisionEL was replaced by doviProfile7Override; carry the setting forward
                appPreferences.updateData {
                    if (it.playbackPreferences.overrides.directPlayDolbyVisionEL) {
                        it.updatePlaybackOverrides {
                            doviProfile7Override = HdrOverrideMode.HDR_OVERRIDE_ENABLE
                            directPlayDolbyVisionEL = false
                        }
                    } else {
                        it
                    }
                }
            }

            // Benflix: these Wholphin settings were removed from Settings because they clash with
            // Benflix. Put anyone who changed them back on the Benflix behaviour, on every update.
            appPreferences.updateData {
                it
                    .updatePlaybackPreferences {
                        // (passOutProtectionMs is the Benflix "Stop autoplay after" setting now, so it's kept)
                        cinemaMode = false
                        if (playerBackend == PlayerBackend.EXTERNAL_PLAYER) playerBackend = PlayerBackend.EXO_PLAYER
                    }.updateInterfacePreferences {
                        playThemeSongs = ThemeSongVolume.DISABLED
                        backdropStyle = BackdropStyle.BACKDROP_IMAGE_ONLY
                        showLogos = true
                    }.update {
                        updateUrl = AppPreference.UpdateUrl.defaultValue
                    }
            }

            // Benflix Redesign 2 players: subtitles are white with a soft shadow now. Anyone still on the old
            // look (white with a black outline, never changed) moves to it once; picked styles are kept.
            val shadowPrefs = PreferenceManager.getDefaultSharedPreferences(context)
            if (!shadowPrefs.getBoolean(SUBTITLE_SHADOW_KEY, false)) {
                appPreferences.updateData {
                    it.updateInterfacePreferences {
                        subtitlesPreferences = subtitlesPreferences.withSoftShadow()
                        hdrSubtitlesPreferences = hdrSubtitlesPreferences.withSoftShadow()
                    }
                }
                shadowPrefs.edit { putBoolean(SUBTITLE_SHADOW_KEY, true) }
            }

            // Benflix standard subtitle look (2026-11-17): Atkinson Hyperlegible Bold, white with a black outline.
            // Everyone moves to it once (size and position are kept); the style can still be changed after.
            if (!shadowPrefs.getBoolean(SUBTITLE_STANDARD_KEY, false)) {
                appPreferences.updateData {
                    it.updateInterfacePreferences {
                        subtitlesPreferences = subtitlesPreferences.withStandardLook()
                        hdrSubtitlesPreferences = hdrSubtitlesPreferences.withStandardLook()
                    }
                }
                shadowPrefs.edit { putBoolean(SUBTITLE_STANDARD_KEY, true) }
            }

            // Benflix (Ben, 2026-11-18): TVs switch to the video's own frame rate (24 for shows and movies), so
            // 24-frame video doesn't hitch on a 60 Hz screen. Every TV moves to it once; it can be turned off after.
            if (!shadowPrefs.getBoolean(REFRESH_RATE_ON_KEY, false)) {
                if (com.github.damontecres.wholphin.ui.touch
                        .isTvDevice(context)
                ) {
                    appPreferences.updateData {
                        it.updatePlaybackPreferences { refreshRateSwitching = true }
                    }
                }
                shadowPrefs.edit { putBoolean(REFRESH_RATE_ON_KEY, true) }
            }

            // Benflix (Ben, 2026-12-09): player controls hide after 1 second of no presses or moves. Everyone moves
            // to it once; a time picked in Settings after this is kept.
            if (!shadowPrefs.getBoolean(CONTROLS_HIDE_1S_KEY, false)) {
                appPreferences.updateData {
                    it.updatePlaybackPreferences { controllerTimeoutMs = AppPreference.ControllerTimeout.defaultValue }
                }
                shadowPrefs.edit { putBoolean(CONTROLS_HIDE_1S_KEY, true) }
            }

            if (previous.isLessThan(Version.fromString("1.0.10-0-g0"))) {
                val count = seriesTrackChoiceDao.count()
                if (count == 0) {
                    var offset = 0
                    while (true) {
                        val plcs = playbackLanguageChoiceDao.getAll(100, offset)
                        if (plcs.isEmpty()) break
                        offset += plcs.size

                        val stcs = plcs.flatMap(SeriesTrackChoice::from)
                        Timber.i("Migrating %s PLC to %s STC", plcs.size, stcs.size)
                        seriesTrackChoiceDao.save(stcs)
                    }
                }
            }
        }
    }

/** The old Benflix subtitle look (white words, black outline) becomes white with a soft shadow; anything else stays */
private fun SubtitlePreferences.withSoftShadow(): SubtitlePreferences {
    val oldLook =
        edgeStyle == EdgeStyle.EDGE_SOLID &&
            edgeColor.and(0x00FFFFFF) == 0 &&
            fontColor.and(0x00FFFFFF) == 0x00FFFFFF
    return if (oldLook) toBuilder().setEdgeStyle(EdgeStyle.EDGE_SHADOW).build() else this
}

/** The standard Benflix subtitle look: white Atkinson Hyperlegible Bold with a black outline, no box. Size and position stay. */
private fun SubtitlePreferences.withStandardLook(): SubtitlePreferences =
    toBuilder()
        .setFontColor(SubtitleSettings.FontColor.defaultValue.toArgb())
        .setFontOpacity(100)
        .setFontBold(true)
        .setFontItalic(false)
        .setEdgeStyle(EdgeStyle.EDGE_SOLID)
        .setEdgeColor(SubtitleSettings.EdgeColor.defaultValue.toArgb())
        .setEdgeThickness(SubtitleSettings.EdgeThickness.defaultValue.toInt())
        .setBackgroundStyle(SubtitleSettings.BackgroundStylePref.defaultValue)
        .build()
