package com.github.damontecres.wholphin.services

import android.annotation.SuppressLint
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.edit
import com.github.damontecres.wholphin.MainActivity
import com.github.damontecres.wholphin.R
import timber.log.Timber

/**
 * Glowfin (Ben 2026-12-08, "obvious to a non techy user, as simple as possible"): Glowfin has to close while
 * Android puts an update in, and with the prepared update Android shows nothing while it works. So just before
 * Glowfin hands the update over it leaves an "Updating Glowfin" notice (it stays while Glowfin is closed), and
 * when the new version is in, the notice turns into "Glowfin is updated, tap to open". Where Android still lets
 * an app open itself (Android 9 and older, like Fire Sticks and older TVs), Glowfin just opens instead.
 *
 * Not an update pop-up (those stay gone, PR #771): this only appears after Install now was pressed.
 */
object UpdateProgressNotice {
    private const val CHANNEL = "glowfin_updates"
    private const val ID = 4290

    /** How long the "Updating" notice may stay if the update never finishes (it goes away by itself) */
    private const val INSTALLING_TIMEOUT_MS = 15 * 60_000L

    private fun allowed(context: Context): Boolean = NotificationManagerCompat.from(context).areNotificationsEnabled()

    private fun channel(context: Context) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return
        val manager = context.getSystemService(NotificationManager::class.java) ?: return
        manager.createNotificationChannel(
            NotificationChannel(CHANNEL, "Updates", NotificationManager.IMPORTANCE_LOW).apply {
                description = "Shows while Glowfin updates, and when it's ready again"
            },
        )
    }

    private fun openGlowfin(context: Context): PendingIntent =
        PendingIntent.getActivity(
            context,
            ID,
            Intent(context, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )

    /** "Updating Glowfin": shown just before Glowfin closes for the update */
    @SuppressLint("MissingPermission")
    fun showInstalling(context: Context) {
        try {
            if (!allowed(context)) return
            channel(context)
            val notice =
                NotificationCompat
                    .Builder(context, CHANNEL)
                    .setSmallIcon(R.drawable.ic_launcher_monochrome)
                    .setContentTitle("Updating Glowfin")
                    .setContentText("This takes a few minutes. Glowfin will be back when it's done.")
                    .setStyle(
                        NotificationCompat
                            .BigTextStyle()
                            .bigText("This takes a few minutes. Glowfin will be back when it's done."),
                    ).setProgress(0, 0, true)
                    .setOngoing(true)
                    .setOnlyAlertOnce(true)
                    .setTimeoutAfter(INSTALLING_TIMEOUT_MS)
                    .build()
            NotificationManagerCompat.from(context).notify(ID, notice)
        } catch (ex: Exception) {
            Timber.w(ex, "Couldn't show the updating notice")
        }
    }

    /** The update is in: open Glowfin where Android allows it, otherwise "Glowfin is updated, tap to open" */
    @SuppressLint("MissingPermission")
    fun showDone(context: Context) {
        // Only after an update started from Glowfin's own Update page
        if (!pending(context)) return
        setPending(context, false)
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.Q) {
            try {
                context.startActivity(
                    Intent(context, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
                )
                clear(context)
                return
            } catch (ex: Exception) {
                Timber.w(ex, "Couldn't open Glowfin after the update")
            }
        }
        try {
            if (!allowed(context)) return
            channel(context)
            val notice =
                NotificationCompat
                    .Builder(context, CHANNEL)
                    .setSmallIcon(R.drawable.ic_launcher_monochrome)
                    .setContentTitle("Glowfin is updated")
                    .setContentText("Tap to open")
                    .setContentIntent(openGlowfin(context))
                    .setAutoCancel(true)
                    .build()
            NotificationManagerCompat.from(context).notify(ID, notice)
        } catch (ex: Exception) {
            Timber.w(ex, "Couldn't show the updated notice")
        }
    }

    /** Takes the notice away (update cancelled or failed, or Glowfin opened) */
    fun clear(context: Context) {
        runCatching { NotificationManagerCompat.from(context).cancel(ID) }
    }

    private const val PREFS = "glowfin_update_notice"
    private const val KEY_PENDING = "pending"

    /** Remembered across the update itself (the app is closed in between) */
    fun setPending(
        context: Context,
        on: Boolean,
    ) {
        // Written straight away: Glowfin is closed moments later
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit(commit = true) { putBoolean(KEY_PENDING, on) }
    }

    private fun pending(context: Context): Boolean =
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getBoolean(KEY_PENDING, false)
}
