package com.github.damontecres.wholphin.services

import android.annotation.SuppressLint
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.pm.PackageInstaller
import android.net.Uri
import android.os.Build
import androidx.core.content.edit
import androidx.preference.PreferenceManager
import com.github.damontecres.wholphin.util.WholphinDispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.withContext
import timber.log.Timber
import java.io.ByteArrayOutputStream
import java.io.File
import java.util.zip.ZipEntry
import java.util.zip.ZipFile
import java.util.zip.ZipInputStream
import java.util.zip.ZipOutputStream

/**
 * Updates that arrive already prepared (Ben 2026-12-06, speed batch 9 I5: "If it's truly worth it, do it").
 * Only the quiet part of the old #516 comes back: there is NO Get ready screen and NO Speed up now button
 * (both stay removed, never re-add them). Pressing Update is the only way in.
 *
 * After a normal update Android runs Glowfin slowly until it has prepared it, which it only does while the TV
 * sleeps, so the app felt slower than stock Wholphin for most of a day after every update. This installs the update
 * together with its speed-up list (the profile that's already inside the update file), and Android prepares the app
 * during the install instead. The install screen takes a little longer; the app is fast from the first launch.
 *
 * Anything going wrong falls back to the usual install screen, and after one failed try it isn't used again.
 */
object SpeedUpInstall {
    private const val KEY_OFF = "benflix.speedUpInstall.off"
    private const val PROFILE = "assets/dexopt/baseline.prof"
    private const val PROFILE_META = "assets/dexopt/baseline.profm"

    /**
     * What Android said about the last hand-over: null while it hasn't answered. Some TVs open something else
     * instead of the install screen and never answer; the install page then turns this way off (see [cameBack]).
     */
    @Volatile
    internal var lastAnswer: String? = null

    /**
     * Glowfin (Ben 2026-12-08): an update handed over from here is still going in. Android keeps working on it in
     * the background for a few minutes, and Glowfin closes by itself when it finishes.
     */
    fun stillInstalling(context: Context): Boolean {
        val answer = lastAnswer
        if (lastSession < 0 || answer == "installed" || answer == "cancelled" || answer == "failed") return false
        return runCatching {
            context.packageManager.packageInstaller
                .getSessionInfo(lastSession) != null
        }.getOrDefault(false)
    }

    /** On, or switched off on this device after it didn't work once (shown on the hidden speed meter) */
    fun isOn(context: Context): Boolean = canUse(context)

    /**
     * Back on the install page after a hand-over and Glowfin wasn't replaced: if Android never gave a final answer
     * (the TV showed something other than its install screen), don't use this way again here. A cancel isn't a
     * failure. Call it a moment after coming back, so a cancel has time to arrive.
     */
    fun cameBack(context: Context) {
        val answer = lastAnswer
        // Android is still putting the update in (past the copy, which is the first 80%): Glowfin is about to
        // close, so this isn't a failure and the "Updating Glowfin" notice stays
        val stillInstalling =
            runCatching {
                lastSession >= 0 &&
                    (
                        context.packageManager.packageInstaller
                            .getSessionInfo(lastSession)
                            ?.progress ?: 0f
                    ) > 0.81f
            }.getOrDefault(false)
        if (stillInstalling) {
            Timber.i("Prepared update: back on the page while Android is still installing")
            return
        }
        // Still on the Update page, so the update didn't go in: the "Updating Glowfin" notice goes away
        if (answer != "installed") {
            UpdateProgressNotice.setPending(context, false)
            UpdateProgressNotice.clear(context)
        }
        // "shown" with no final answer = the TV opened something that never installed (seen on a TCL in November)
        if (answer == null || answer == "shown" || answer == "failed") {
            Timber.w("Prepared update: no answer from Android (%s), using the usual install from now on", answer)
            turnOff(context)
        }
    }

    /**
     * How far Glowfin is in handing the update to Android (0 to 1), shown as a bar under Install now; null when
     * it isn't handing one over
     */
    val handOver = MutableStateFlow<Float?>(null)

    /** The last update handed to Android, to ask how far it is */
    @Volatile
    private var lastSession: Int = -1

    /** The update file being installed, for the usual install screen if this way fails */
    @Volatile
    internal var fallbackUri: Uri? = null

    /** Android 9 and newer can take the speed-up list with an update; older TVs use the usual install screen */
    fun canUse(context: Context): Boolean =
        Build.VERSION.SDK_INT >= Build.VERSION_CODES.P &&
            !PreferenceManager.getDefaultSharedPreferences(context).getBoolean(KEY_OFF, false)

    internal fun turnOff(context: Context) {
        PreferenceManager.getDefaultSharedPreferences(context).edit { putBoolean(KEY_OFF, true) }
    }

    /**
     * Hands the update and its speed-up list to Android. True once Android has it (its install screen shows
     * next); false if it couldn't, and the usual install screen should open instead.
     */
    @SuppressLint("RequestInstallPackagesPolicy")
    suspend fun start(
        context: Context,
        apk: Uri,
    ): Boolean =
        withContext(WholphinDispatchers.IO) {
            if (!canUse(context)) return@withContext false
            val installer = context.packageManager.packageInstaller
            var sessionId = -1
            try {
                val dm = speedUpFile(context, apk)
                if (dm == null) {
                    Timber.i("Speed-up install: no speed-up list in this update, using the usual install")
                    return@withContext false
                }
                // Only one at a time: an earlier try that never finished is dropped
                installer.mySessions.forEach { runCatching { installer.abandonSession(it.sessionId) } }
                val params =
                    PackageInstaller.SessionParams(PackageInstaller.SessionParams.MODE_FULL_INSTALL).apply {
                        setAppPackageName(context.packageName)
                    }
                sessionId = installer.createSession(params)
                lastSession = sessionId
                handOver.value = 0f
                lastAnswer = null
                installer.openSession(sessionId).use { session ->
                    val size = fileSize(context, apk)
                    val input = context.contentResolver.openInputStream(apk) ?: return@withContext false
                    input.use { inp ->
                        // Telling Android the size up front lets it set the room aside once, and the copy's
                        // progress fills the ring Android draws on the app icon while it installs
                        session.openWrite("base.apk", 0, size).use { out ->
                            val buffer = ByteArray(256 * 1024)
                            var copied = 0L
                            var lastShown = 0f
                            while (true) {
                                val read = inp.read(buffer)
                                if (read < 0) break
                                out.write(buffer, 0, read)
                                copied += read
                                if (size > 0) {
                                    val part = (copied.toFloat() / size).coerceAtMost(1f)
                                    if (part - lastShown >= 0.02f) {
                                        // Android counts staging as the first 80% of the ring
                                        session.setStagingProgress(part * 0.8f)
                                        handOver.value = part
                                        lastShown = part
                                    }
                                }
                            }
                            session.fsync(out)
                        }
                    }
                    session.setStagingProgress(0.8f)
                    // Same name as the update file, so Android knows the list belongs to it
                    session.openWrite("base.dm", 0, dm.size.toLong()).use { out ->
                        out.write(dm)
                        session.fsync(out)
                    }
                    fallbackUri = apk.takeIf { it.scheme != "file" }
                    val flags =
                        PendingIntent.FLAG_UPDATE_CURRENT or
                            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) PendingIntent.FLAG_MUTABLE else 0
                    val done =
                        PendingIntent.getBroadcast(
                            context,
                            sessionId,
                            Intent(context, SpeedUpInstallReceiver::class.java).setPackage(context.packageName),
                            flags,
                        )
                    // Glowfin closes once Android installs it: leave a notice that says what's happening
                    UpdateProgressNotice.setPending(context, true)
                    UpdateProgressNotice.showInstalling(context)
                    handOver.value = null
                    session.commit(done.intentSender)
                }
                Timber.i("Speed-up install: handed to Android")
                true
            } catch (ex: Exception) {
                Timber.w(ex, "Speed-up install didn't work, using the usual install")
                handOver.value = null
                UpdateProgressNotice.setPending(context, false)
                UpdateProgressNotice.clear(context)
                if (sessionId >= 0) runCatching { installer.abandonSession(sessionId) }
                false
            }
        }

    /** The update file's size in bytes, or -1 when Android can't say */
    private fun fileSize(
        context: Context,
        apk: Uri,
    ): Long =
        runCatching {
            context.contentResolver.openFileDescriptor(apk, "r")?.use { it.statSize } ?: -1L
        }.getOrDefault(-1L)

    /** The speed-up list taken out of the update file, packed the way Android reads it, or null if it has none */
    private fun speedUpFile(
        context: Context,
        apk: Uri,
    ): ByteArray? {
        var profile: ByteArray? = null
        var meta: ByteArray? = null
        // Jump straight to the two small files through the update file's table of contents. Reading the file
        // front to back (the old way) unpacked all ~50 MB of code and libraries first, which took several
        // seconds on a TV before Android's install screen could even show.
        val jumped =
            runCatching {
                context.contentResolver.openFileDescriptor(apk, "r")?.use { fd ->
                    ZipFile(File("/proc/self/fd/${fd.fd}")).use { zip ->
                        profile = zip.getEntry(PROFILE)?.let { e -> zip.getInputStream(e).use { it.readBytes() } }
                        meta = zip.getEntry(PROFILE_META)?.let { e -> zip.getInputStream(e).use { it.readBytes() } }
                    }
                    true
                } ?: false
            }.getOrElse {
                Timber.w(it, "Speed-up install: couldn't jump to the speed-up list, reading the whole file")
                false
            }
        if (!jumped) {
            context.contentResolver.openInputStream(apk)?.use { input ->
                ZipInputStream(input.buffered()).use { zip ->
                    while (true) {
                        val entry = zip.nextEntry ?: break
                        when (entry.name) {
                            PROFILE -> profile = zip.readBytes()
                            PROFILE_META -> meta = zip.readBytes()
                        }
                        if (profile != null && meta != null) break
                    }
                }
            }
        }
        val prof = profile ?: return null
        val bytes = ByteArrayOutputStream()
        ZipOutputStream(bytes).use { zip ->
            zip.putNextEntry(ZipEntry("primary.prof"))
            zip.write(prof)
            zip.closeEntry()
            meta?.let {
                zip.putNextEntry(ZipEntry("primary.profm"))
                zip.write(it)
                zip.closeEntry()
            }
        }
        return bytes.toByteArray()
    }
}

/** Hears back from Android about a [SpeedUpInstall]: shows its install screen, or falls back to the usual one */
class SpeedUpInstallReceiver : BroadcastReceiver() {
    @SuppressLint("UnsafeIntentLaunch")
    override fun onReceive(
        context: Context,
        intent: Intent,
    ) {
        val status = intent.getIntExtra(PackageInstaller.EXTRA_STATUS, PackageInstaller.STATUS_FAILURE)
        when (status) {
            PackageInstaller.STATUS_PENDING_USER_ACTION -> {
                @Suppress("DEPRECATION")
                val confirm =
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                        intent.getParcelableExtra(Intent.EXTRA_INTENT, Intent::class.java)
                    } else {
                        intent.getParcelableExtra(Intent.EXTRA_INTENT)
                    }
                SpeedUpInstall.lastAnswer = "shown"
                try {
                    // Coming back from the installer isn't "away" (no Who's watching)
                    ResumeTimer.expectedTrip = true
                    context.startActivity(confirm!!.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
                } catch (ex: Exception) {
                    Timber.w(ex, "Speed-up install: couldn't show Android's install screen")
                    SpeedUpInstall.lastAnswer = "failed"
                    SpeedUpInstall.turnOff(context)
                    UpdateProgressNotice.setPending(context, false)
                    UpdateProgressNotice.clear(context)
                    fallBack(context)
                }
            }

            PackageInstaller.STATUS_SUCCESS -> {
                SpeedUpInstall.lastAnswer = "installed"
                Timber.i("Speed-up install: installed")
            }

            PackageInstaller.STATUS_FAILURE_ABORTED -> {
                // Cancelled on the install screen: same as cancelling the usual one
                SpeedUpInstall.lastAnswer = "cancelled"
                UpdateProgressNotice.setPending(context, false)
                UpdateProgressNotice.clear(context)
                Timber.i("Speed-up install: cancelled")
            }

            else -> {
                Timber.w(
                    "Speed-up install failed (%s): %s",
                    status,
                    intent.getStringExtra(PackageInstaller.EXTRA_STATUS_MESSAGE),
                )
                SpeedUpInstall.lastAnswer = "failed"
                SpeedUpInstall.turnOff(context)
                UpdateProgressNotice.setPending(context, false)
                UpdateProgressNotice.clear(context)
                fallBack(context)
            }
        }
    }

    /** The usual install screen for the same update file */
    private fun fallBack(context: Context) {
        val uri = SpeedUpInstall.fallbackUri ?: return
        try {
            ResumeTimer.expectedTrip = true
            context.startActivity(
                Intent(Intent.ACTION_VIEW)
                    .setDataAndType(uri, "application/vnd.android.package-archive")
                    .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK),
            )
        } catch (ex: Exception) {
            Timber.w(ex, "Speed-up install: couldn't open the usual install screen either")
        }
    }
}
