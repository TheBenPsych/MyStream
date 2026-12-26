package com.github.damontecres.wholphin.util

import android.content.Context
import com.github.damontecres.wholphin.services.AnimeSubDub
import com.github.damontecres.wholphin.ui.BenflixIntroState
import com.github.damontecres.wholphin.ui.components.BenflixNotices
import com.github.damontecres.wholphin.ui.components.BenflixPopups
import com.github.damontecres.wholphin.ui.components.LogoChoice
import com.github.damontecres.wholphin.ui.components.YouTubeTrailer
import com.github.damontecres.wholphin.ui.detail.series.SpecialLabels
import com.github.damontecres.wholphin.ui.door.DoorPlaces
import com.github.damontecres.wholphin.ui.door.PageRows
import com.github.damontecres.wholphin.ui.downloads.OfflineScreenState
import com.github.damontecres.wholphin.ui.games.BoxArt
import com.github.damontecres.wholphin.ui.music.MusicAskNav
import com.github.damontecres.wholphin.ui.music.MusicPlaceNav
import com.github.damontecres.wholphin.ui.music.PlaylistCovers
import com.github.damontecres.wholphin.ui.nav.MeFocus
import com.github.damontecres.wholphin.ui.nav.RailIntro
import com.github.damontecres.wholphin.ui.nav.TopBarInset
import com.github.damontecres.wholphin.ui.playback.PhonePip
import com.github.damontecres.wholphin.ui.setup.AvatarChoices
import com.github.damontecres.wholphin.ui.theme.GlassWash
import com.github.damontecres.wholphin.ui.theme.GlowfinTheme
import com.github.damontecres.wholphin.ui.theme.HomeLight
import com.github.damontecres.wholphin.ui.theme.KidsLook
import com.github.damontecres.wholphin.ui.theme.ProfileColours

/**
 * Glowfin: every value the whole app shares with its screens, made on the main thread before any screen draws. If one
 * was first made on a background thread while a screen was mid-draw, Compose closed the app with "Reading a state that
 * was created after the snapshot was taken" (the list of sub and dub titles is filled in from the background, for one).
 *
 * A new `object` holding a mutableStateOf belongs in here too: TestSharedState fails when one is missing.
 */
object SharedState {
    fun prepare(context: Context) {
        AvatarChoices.init(context)
        ProfileColours.init(context)
        // Naming an object is what makes it, together with everything it holds
        listOf(
            AnimeSubDub.items,
            BenflixIntroState,
            BenflixNotices,
            BenflixPopups,
            BoxArt,
            DoorPlaces,
            GlassWash,
            GlowfinTheme,
            HomeLight,
            KidsLook,
            LogoChoice,
            MeFocus,
            MusicAskNav,
            MusicPlaceNav,
            OfflineScreenState,
            PageRows,
            PhonePip,
            PlaylistCovers,
            RailIntro,
            SpecialLabels,
            TopBarInset,
            YouTubeTrailer,
        )
    }
}
