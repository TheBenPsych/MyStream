package com.github.damontecres.wholphin.ui.preferences

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.disabled
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.tv.material3.Text
import com.github.damontecres.wholphin.preferences.AppPreference
import com.github.damontecres.wholphin.preferences.AppPreferences
import com.github.damontecres.wholphin.preferences.ScreensaverPreference
import com.github.damontecres.wholphin.ui.theme.BenflixType
import com.github.damontecres.wholphin.ui.theme.Glowfin

/**
 * Batch list 3 (L1, from the look check): a setting that does nothing right now (like the screensaver's "Start
 * after" while the screensaver is off) is greyed with one line saying why, and the remote passes over it.
 */
object GreyedSettings {
    private val screensaverOff = "Turn on the screensaver above first"

    /** Why [pref] does nothing with these settings, or null when it works */
    fun why(
        pref: AppPreference<*, *>,
        prefs: AppPreferences,
    ): String? {
        val saver = prefs.interfacePreferences.screensaverPreference
        return when (pref) {
            ScreensaverPreference.Picture,
            ScreensaverPreference.WaterSound,
            ScreensaverPreference.StartDelay,
            ScreensaverPreference.ShowClock,
            ScreensaverPreference.Duration,
            ScreensaverPreference.Animate,
            ScreensaverPreference.MaxAge,
            ScreensaverPreference.ItemTypes,
            -> if (!saver.enabled) screensaverOff else null

            ScreensaverPreference.DimPercentage -> if (!saver.dimEnabled) "Turn on Dim the screen above first" else null

            else -> null
        }
    }
}

/** A greyed setting: its name and why, never focused (the remote skips it) */
@Composable
fun GreyedSetting(
    title: String,
    why: String,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier =
            modifier
                .fillMaxWidth()
                .semantics { disabled() }
                .padding(horizontal = 16.dp, vertical = 10.dp),
    ) {
        Text(text = title, color = Glowfin.Dim, fontSize = BenflixType.body)
        Text(text = why, color = Glowfin.Dim, fontSize = BenflixType.small)
    }
}
