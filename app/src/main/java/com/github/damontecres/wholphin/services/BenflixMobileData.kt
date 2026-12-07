package com.github.damontecres.wholphin.services

import android.content.Context
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import com.github.damontecres.wholphin.preferences.BenflixPreferences
import com.github.damontecres.wholphin.preferences.MobileDataQuality
import org.jellyfin.sdk.model.api.BaseItemDto
import org.jellyfin.sdk.model.api.BaseItemKind

/**
 * Benflix "Quality on mobile data": when a phone is on mobile data (not Wi-Fi or a cable),
 * cap the streaming quality so it uses less data and buffers less.
 */
object BenflixMobileData {
    private const val SAVE_DATA_BITRATE = 1_500_000L
    private const val BALANCED_BITRATE = 3_000_000L

    /** True when the device is using mobile data right now */
    fun onMobileData(context: Context): Boolean =
        try {
            val cm = context.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager
            val caps = cm?.getNetworkCapabilities(cm.activeNetwork)
            if (caps == null) {
                false
            } else {
                val wifiOrCable =
                    caps.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) ||
                        caps.hasTransport(NetworkCapabilities.TRANSPORT_ETHERNET)
                !wifiOrCable && caps.hasTransport(NetworkCapabilities.TRANSPORT_CELLULAR)
            }
        } catch (ex: Exception) {
            // Can't tell (for example no permission), so don't limit anything
            false
        }

    /** The highest bitrate to use right now, or null for no limit */
    fun bitrateCap(
        context: Context,
        prefs: BenflixPreferences,
    ): Long? {
        if (!onMobileData(context)) return null
        return when (prefs.mobileDataQuality) {
            MobileDataQuality.MOBILE_SAVE_DATA -> SAVE_DATA_BITRATE
            MobileDataQuality.MOBILE_BEST -> null
            else -> BALANCED_BITRATE
        }
    }
}

/**
 * Benflix: movies with a bonus scene during or after the credits. TMDB marks these with the
 * keywords "aftercreditsstinger" and "duringcreditsstinger", which Jellyfin keeps as tags.
 */
object BenflixAfterCredits {
    private val MARKS = listOf("aftercreditsstinger", "duringcreditsstinger", "after credits", "post-credits", "post credits")

    fun has(item: BaseItemDto): Boolean =
        item.type == BaseItemKind.MOVIE &&
            item.tags.orEmpty().any { tag -> MARKS.any { tag.replace(" ", "").contains(it.replace(" ", ""), ignoreCase = true) } }
}
