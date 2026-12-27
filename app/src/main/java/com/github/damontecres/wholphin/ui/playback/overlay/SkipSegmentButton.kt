package com.github.damontecres.wholphin.ui.playback.overlay

import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.tv.material3.ClickableSurfaceDefaults
import androidx.tv.material3.Text
import com.github.damontecres.wholphin.ui.skipStringRes
import com.github.damontecres.wholphin.ui.theme.BenflixShapes
import com.github.damontecres.wholphin.ui.theme.BenflixType
import com.github.damontecres.wholphin.ui.theme.mainAtRest
import com.github.damontecres.wholphin.ui.theme.surfaceBorder
import com.github.damontecres.wholphin.ui.theme.surfaceColors
import com.github.damontecres.wholphin.ui.util.Surface
import org.jellyfin.sdk.model.api.MediaSegmentType

/**
 * Benflix redesign (sk-words): one pill that says what it skips, "Skip recap", "Skip intro" or "Skip credits". No
 * blinking. It opens with the remote on it, so it is white.
 */
@Composable
fun SkipSegmentButton(
    type: MediaSegmentType,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    onLongClick: (() -> Unit)? = null,
    interactionSource: MutableInteractionSource? = null,
) {
    val shape = BenflixShapes.Pill
    val rest = mainAtRest(shape)
    Surface(
        onClick = onClick,
        onLongClick = onLongClick,
        interactionSource = interactionSource,
        shape = ClickableSurfaceDefaults.shape(shape),
        scale = ClickableSurfaceDefaults.scale(focusedScale = 1f),
        border = rest.surfaceBorder(shape),
        colors = rest.surfaceColors(),
        modifier = modifier,
    ) {
        Text(
            text = stringResource(type.skipStringRes),
            fontSize = BenflixType.Before.lead,
            fontWeight = FontWeight.Bold,
            modifier = Modifier.padding(horizontal = 22.dp, vertical = 10.dp),
        )
    }
}
