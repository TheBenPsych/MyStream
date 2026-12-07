package com.github.damontecres.wholphin.services

import android.content.Context
import androidx.annotation.OptIn
import androidx.media3.common.util.UnstableApi
import androidx.media3.session.DefaultMediaNotificationProvider

/**
 * Each lock screen player (music, audiobooks, the TV remote after Play on TV) gets its own notification number.
 * Before, all three used Media3's default number, so one could replace or clear another's lock screen buttons
 * (bug hunt 2026-12-07, B3). Music keeps the default number.
 */
@OptIn(UnstableApi::class)
object LockScreenControls {
    const val AUDIOBOOK_ID = 1002
    const val TV_REMOTE_ID = 1003

    fun provider(
        context: Context,
        id: Int,
    ): DefaultMediaNotificationProvider =
        DefaultMediaNotificationProvider
            .Builder(context)
            .setNotificationId(id)
            .build()
}
