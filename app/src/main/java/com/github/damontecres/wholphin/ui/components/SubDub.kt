package com.github.damontecres.wholphin.ui.components

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.github.damontecres.wholphin.services.AnimeSubDub
import com.github.damontecres.wholphin.services.BenflixAnimeTracks
import com.github.damontecres.wholphin.services.BenflixDubChoice
import com.github.damontecres.wholphin.services.SubDubInfo
import com.github.damontecres.wholphin.ui.detail.title.TitleButton
import com.github.damontecres.wholphin.util.launch
import dagger.hilt.android.lifecycle.HiltViewModel
import org.jellyfin.sdk.model.api.BaseItemDto
import org.jellyfin.sdk.model.api.MediaStreamType
import java.util.UUID
import javax.inject.Inject

/** Benflix: whether an anime has the original Japanese with subtitles, an English dub, or both */
object SubDub {
    private val ENGLISH = setOf("eng", "en", "english")

    /** "SUB", "DUB" or "SUB | DUB" for an anime movie or episode (with its media streams), else null */
    fun label(item: BaseItemDto?): String? {
        val streams = item?.mediaStreams.orEmpty()
        val audio = streams.filter { it.type == MediaStreamType.AUDIO }
        if (audio.isEmpty()) return null
        val sub =
            audio.any { BenflixAnimeTracks.isJapanese(it.language) } &&
                streams.any { it.type == MediaStreamType.SUBTITLE }
        val dub = audio.any { it.language?.lowercase() in ENGLISH }
        return when {
            sub && dub -> "SUB | DUB"
            dub -> "DUB"
            sub -> "SUB"
            else -> null
        }
    }
}

/** Sub and dub (Ben 2026-12-18): asks Tower for its one sub and dub list when a title page opens */
@HiltViewModel
class SubDubViewModel
    @Inject
    constructor(
        private val subDub: AnimeSubDub,
    ) : ViewModel() {
        fun ensure() {
            viewModelScope.launch { subDub.ensure() }
        }
    }

/** The sub and dub facts for a title page's show or movie, from Tower's list (null when it isn't anime) */
@Composable
fun rememberSubDub(id: UUID): SubDubInfo? {
    val viewModel: SubDubViewModel = hiltViewModel()
    LaunchedEffect(Unit) { viewModel.ensure() }
    return AnimeSubDub.infoFor(id)
}

/**
 * D5 (Ben 2026-12-18): which voices Play starts with on a show or movie that has both, kept per show on the
 * person's profile (BenflixDubChoice, which already follows them to every TV and phone). Nothing picked yet = Sub,
 * which is how anime plays by default.
 */
@Composable
fun rememberVoicesMode(item: BaseItemDto): MutableState<BenflixDubChoice.Mode> =
    remember(item.id) { mutableStateOf(BenflixDubChoice.modeFor(item) ?: BenflixDubChoice.Mode.SUB) }

/** D5: the Sub / Dub button beside Play; pressing it switches and saves the choice */
fun voicesButton(
    id: UUID,
    mode: MutableState<BenflixDubChoice.Mode>,
): TitleButton {
    val dub = mode.value == BenflixDubChoice.Mode.DUB
    return TitleButton(
        label = if (dub) "Dub" else "Sub",
        icon = BenflixIcon.HEADPHONES,
        onClick = {
            val next = if (dub) BenflixDubChoice.Mode.SUB else BenflixDubChoice.Mode.DUB
            BenflixDubChoice.set(id, next)
            mode.value = next
        },
        note =
            if (dub) {
                "Plays English voices. Press to switch to Japanese with subtitles."
            } else {
                "Plays Japanese voices with English subtitles. Press to switch to English voices."
            },
    )
}

/** D5: " · Dub" or " · Sub" after the Play words, only when the title has both */
fun voicesPlayWords(
    info: SubDubInfo?,
    mode: BenflixDubChoice.Mode,
): String = if (info?.dub == true && info.sub) (if (mode == BenflixDubChoice.Mode.DUB) " · Dub" else " · Sub") else ""
