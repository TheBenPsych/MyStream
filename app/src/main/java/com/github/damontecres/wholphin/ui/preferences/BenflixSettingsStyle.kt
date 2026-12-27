package com.github.damontecres.wholphin.ui.preferences

import androidx.annotation.StringRes
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.tv.material3.Text
import com.github.damontecres.wholphin.R
import com.github.damontecres.wholphin.ui.components.BenflixIcon
import com.github.damontecres.wholphin.ui.components.BenflixPlayFilled
import com.github.damontecres.wholphin.ui.components.BoardFoot
import com.github.damontecres.wholphin.ui.components.GroupWord
import com.github.damontecres.wholphin.ui.components.ListBoard
import com.github.damontecres.wholphin.ui.components.toTheRight
import com.github.damontecres.wholphin.ui.theme.BenflixColors
import com.github.damontecres.wholphin.ui.theme.BenflixType
import com.github.damontecres.wholphin.ui.touch.rememberIsTv
import com.github.damontecres.wholphin.ui.tryRequestFocus

/*
 * Benflix: the shared look for every settings page, so the pages you open from Settings
 * (Advanced, player options, screensaver, profile settings...) match the main Settings page.
 */

/** Glowfin (S1): settings sit straight on the page (the row you're on lifts itself), so this is only spacing */
@Composable
fun benflixSettingCard(): Modifier = Modifier.padding(vertical = 1.dp)

/**
 * Benflix look A: a soft band of the profile colour across the top of the page, fading into
 * the dark background, like the details pages.
 */
@Composable
fun Modifier.benflixLookABackground(): Modifier = this.background(com.github.damontecres.wholphin.ui.theme.Glowfin.Ink)

/** Glowfin (S1): the page's name in big letters at the top of a settings page */
@Composable
fun BenflixSettingsTitle(
    text: String,
    modifier: Modifier = Modifier,
) {
    GlowfinPageHeading(text = text, modifier = modifier.padding(start = 8.dp, top = 14.dp))
}

/** A small grey heading between groups of settings */
@Composable
fun BenflixSettingsHeading(
    text: String,
    modifier: Modifier = Modifier,
) {
    Text(
        text = text.uppercase(),
        fontSize = BenflixType.small,
        fontWeight = FontWeight.Medium,
        letterSpacing = 1.2.sp,
        color = com.github.damontecres.wholphin.ui.theme.Glowfin.Dim,
        modifier =
            modifier
                .fillMaxWidth()
                .padding(start = 16.dp, top = 18.dp, bottom = 6.dp),
    )
}

/** What the left panel shows for one settings page */
data class BenflixSettingsPageInfo(
    @param:StringRes val title: Int,
    @param:StringRes val hint: Int,
    val icon: ImageVector,
)

fun PreferenceScreenOption.benflixPageInfo(): BenflixSettingsPageInfo =
    when (this) {
        PreferenceScreenOption.BASIC -> {
            BenflixSettingsPageInfo(R.string.settings, R.string.benflix_settings_hint_help, BenflixIcon.GEAR.vector)
        }

        PreferenceScreenOption.ADVANCED -> {
            BenflixSettingsPageInfo(
                R.string.benflix_settings_advanced,
                R.string.benflix_settings_hint_advanced,
                BenflixIcon.WRENCH.vector,
            )
        }

        PreferenceScreenOption.EXO_PLAYER -> {
            BenflixSettingsPageInfo(
                R.string.exoplayer_options,
                R.string.benflix_settings_hint_exoplayer,
                BenflixPlayFilled,
            )
        }

        PreferenceScreenOption.MPV -> {
            BenflixSettingsPageInfo(R.string.mpv_options, R.string.benflix_settings_hint_mpv, BenflixPlayFilled)
        }

        PreferenceScreenOption.SCREENSAVER -> {
            BenflixSettingsPageInfo(
                R.string.screensaver_settings,
                R.string.benflix_settings_hint_screensaver,
                BenflixIcon.STAR.vector,
            )
        }

        PreferenceScreenOption.SKIP_SEGMENTS -> {
            BenflixSettingsPageInfo(
                R.string.skip_behavior,
                R.string.benflix_settings_hint_skip,
                BenflixPlayFilled,
            )
        }

        PreferenceScreenOption.EXPERIMENTAL -> {
            BenflixSettingsPageInfo(
                R.string.experimental_settings,
                R.string.benflix_settings_hint_experimental,
                BenflixIcon.WARNING.vector,
            )
        }

        PreferenceScreenOption.HDR_FORMATS -> {
            BenflixSettingsPageInfo(R.string.hdr_formats, R.string.benflix_settings_hint_hdr, BenflixIcon.GEAR.vector)
        }
    }

val BenflixProfileSettingsInfo =
    BenflixSettingsPageInfo(
        R.string.profile_specific_settings,
        R.string.benflix_settings_hint_profile_server,
        BenflixIcon.PERSON.vector,
    )

/**
 * A full settings page in the Benflix look. TV: its name on the left (like the groups on
 * the main Settings page), the settings beside it, and what the lit one does at the bottom. Phone: the settings fill the screen.
 */
@Composable
fun BenflixSettingsFrame(
    info: BenflixSettingsPageInfo,
    modifier: Modifier = Modifier,
    content: @Composable (Modifier) -> Unit,
) {
    val isTv = rememberIsTv()
    if (isTv) {
        // Light Trails (Ben approved 2026-12-23): the same list as Settings, with this page's name where the groups are
        val foot = remember { BoardFoot() }
        val list = remember { FocusRequester() }
        ListBoard(
            foot = foot,
            modifier = modifier.fillMaxSize().benflixLookABackground(),
            groups = {
                GroupWord(
                    name = stringResource(info.title),
                    count = null,
                    hot = false,
                    here = true,
                    onClick = { list.tryRequestFocus() },
                    modifier = Modifier.toTheRight { list.tryRequestFocus() },
                )
                Text(
                    text = stringResource(info.hint),
                    fontSize = BenflixType.small,
                    color = BenflixColors.Muted,
                    modifier = Modifier.padding(start = 12.dp, top = 6.dp, end = 8.dp),
                )
            },
        ) {
            content(Modifier.fillMaxSize().focusRequester(list))
        }
    } else {
        Box(
            modifier =
                modifier
                    .fillMaxSize()
                    .benflixLookABackground(),
        ) {
            content(Modifier.fillMaxSize())
        }
    }
}
