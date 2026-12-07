package com.github.damontecres.wholphin

import android.app.Application
import android.os.Build
import android.os.StrictMode
import android.util.Log
import androidx.compose.runtime.Composer
import androidx.compose.runtime.ExperimentalComposeRuntimeApi
import androidx.hilt.work.HiltWorkerFactory
import androidx.work.Configuration
import dagger.hilt.android.HiltAndroidApp
import org.acra.ACRA
import org.acra.ReportField
import org.acra.config.dialog
import org.acra.data.StringFormat
import org.acra.ktx.initAcra
import org.jellyfin.sdk.Jellyfin
import org.jellyfin.sdk.model.ServerVersion
import timber.log.Timber
import javax.inject.Inject

@OptIn(ExperimentalComposeRuntimeApi::class)
@HiltAndroidApp
class WholphinApplication :
    Application(),
    Configuration.Provider {
    init {
        instance = this

        if (BuildConfig.DEBUG) {
            Timber.plant(Timber.DebugTree())
        } else {
            Timber.plant(
                object : Timber.Tree() {
                    override fun isLoggable(
                        tag: String?,
                        priority: Int,
                    ): Boolean = priority >= Log.INFO

                    override fun log(
                        priority: Int,
                        tag: String?,
                        message: String,
                        t: Throwable?,
                    ) {
                        Log.println(priority, tag ?: "Benflix", message)
                    }
                },
            )
        }

        Composer.setDiagnosticStackTraceEnabled(BuildConfig.DEBUG)
    }

    /**
     * Glowfin (crash report check, 2026-11-21): the TV says it is short of memory. Let go of the posters
     * kept ready in memory, so the TV is less likely to close Glowfin. They load again when needed.
     */
    @Suppress("DEPRECATION")
    override fun onTrimMemory(level: Int) {
        super.onTrimMemory(level)
        // Speed batch 8 (H2): simply going out of sight (screensaver, the TV's Home button, another input) used to
        // throw every poster away, so Home reloaded poster by poster afterwards. Now posters are only let go when
        // Android says memory is actually short: half of them when running low, all of them when it's critical
        // or Glowfin is in the background and likely to be closed.
        val cache =
            runCatching {
                coil3.SingletonImageLoader
                    .get(this)
                    .memoryCache
            }.getOrNull() ?: return
        when {
            level >= TRIM_MEMORY_BACKGROUND || level == TRIM_MEMORY_RUNNING_CRITICAL -> {
                runCatching { cache.clear() }
                Timber.i("Glowfin: memory warning %s, let go of posters in memory", level)
            }

            level == TRIM_MEMORY_RUNNING_LOW -> {
                runCatching { cache.trimToSize(cache.size / 2) }
                Timber.i("Glowfin: memory running low, let go of half the posters in memory")
            }
        }
    }

    override fun onCreate() {
        // Benflix: crashing on every open fixes itself (clears saved screen copies, keeps sign-ins)
        com.github.damontecres.wholphin.util.CrashLoopGuard
            .onStart(this)
        super.onCreate()
        com.github.damontecres.wholphin.util.StartupTimer
            .mark(com.github.damontecres.wholphin.util.StartupTimer.APP)
        if (BuildConfig.DEBUG) {
            StrictMode.setThreadPolicy(
                StrictMode.ThreadPolicy
                    .Builder()
                    .detectNetwork()
                    .penaltyLog()
                    .penaltyDeathOnNetwork()
                    .build(),
            )
//            StrictMode.setVmPolicy(
//                StrictMode.VmPolicy
//                    .Builder()
//                    .detectAll()
//                    .penaltyLog()
//                    .build(),
//            )
        }
        initAcra {
            buildConfigClass = BuildConfig::class.java
            reportFormat = StringFormat.JSON
            excludeMatchingSharedPreferencesKeys = listOf()
            reportContent =
                listOf(
                    ReportField.ANDROID_VERSION,
                    ReportField.APP_VERSION_CODE,
                    ReportField.APP_VERSION_NAME,
                    ReportField.BRAND,
                    // ReportField.BUILD_CONFIG,
                    // ReportField.BUILD,
                    ReportField.CUSTOM_DATA,
                    ReportField.LOGCAT,
                    ReportField.PHONE_MODEL,
                    ReportField.PRODUCT,
                    ReportField.REPORT_ID,
                    ReportField.SHARED_PREFERENCES,
                    ReportField.STACK_TRACE,
                    ReportField.USER_COMMENT,
                    ReportField.USER_CRASH_DATE,
                )
            dialog {
                text =
                    "Glowfin has crashed! Would you like to " +
                    "send a crash report to Tower?"
                title = "Glowfin crash report"
                positiveButtonText = "Send"
                negativeButtonText = "Do not send"
            }
            reportSendFailureToast = "Crash report failed to send"
            reportSendSuccessToast = "Sent crash report!"
        }
        ACRA.errorReporter.putCustomData("SDK_INT", Build.VERSION.SDK_INT.toString())
        // Benflix: an old copy left running after an update starts fresh instead of crashing
        com.github.damontecres.wholphin.util.StaleProcessGuard
            .install(this)
        // Batch list 2 (I1): Report a problem can send a picture of the screen
        com.github.damontecres.wholphin.util.ScreenSnap
            .install(this)
        // Benflix: create the app-wide screen values here, on the main thread, before any screen
        // draws. If one was first created on a background thread while a screen was mid-draw,
        // Compose crashed with "Reading a state that was created after the snapshot was taken".
        com.github.damontecres.wholphin.ui.setup.AvatarChoices
            .init(this)
        com.github.damontecres.wholphin.ui.theme.ProfileColours
            .init(this)
        com.github.damontecres.wholphin.ui.components.BenflixPopups.waiting.size
        com.github.damontecres.wholphin.ui.downloads.OfflineScreenState.showing.value
        com.github.damontecres.wholphin.ui.nav.TopBarInset.heightPx
        com.github.damontecres.wholphin.ui.playback.PhonePip.active
        com.github.damontecres.wholphin.ui.playback.WatchTogether.code
    }

    @Inject
    lateinit var workerFactory: HiltWorkerFactory

    override val workManagerConfiguration: Configuration
        get() =
            Configuration
                .Builder()
                .setWorkerFactory(workerFactory)
                .build()

    companion object {
        lateinit var instance: WholphinApplication
            private set

        val minimumServerVersion: ServerVersion = Jellyfin.minimumVersion

        val newMinimumServerVersion: ServerVersion = ServerVersion(12, 0, 0)
    }
}
