package com.github.damontecres.wholphin.ui.setup

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.unit.dp
import androidx.tv.material3.Border
import androidx.tv.material3.ClickableSurfaceDefaults
import coil3.compose.AsyncImage
import com.github.damontecres.wholphin.ui.PreviewTvSpec
import com.github.damontecres.wholphin.ui.isNotNullOrBlank
import com.github.damontecres.wholphin.ui.theme.BenflixColors
import com.github.damontecres.wholphin.ui.theme.WholphinTheme
import java.util.UUID

/**
 * Profile pictures picked in Benflix by profile id. This is this device's copy; ProfilePictureSync
 * also saves each pick to the person's Jellyfin account so it follows them to other devices.
 */
object AvatarChoices {
    private val choices = androidx.compose.runtime.mutableStateMapOf<UUID, Int>()
    private var prefs: android.content.SharedPreferences? = null

    @Synchronized
    fun init(context: android.content.Context) {
        if (prefs != null) return
        val p = context.applicationContext.getSharedPreferences("benflix_avatars", android.content.Context.MODE_PRIVATE)
        prefs = p
        p.all.forEach { (key, value) ->
            val id = runCatching { UUID.fromString(key) }.getOrNull()
            if (id != null && value is Int) choices[id] = value
        }
    }

    fun get(id: UUID): Int? = choices[id]

    fun set(
        id: UUID,
        index: Int?,
    ) {
        if (index == null) {
            choices.remove(id)
            prefs?.edit()?.remove(id.toString())?.apply()
        } else {
            choices[id] = index
            prefs?.edit()?.putInt(id.toString(), index)?.apply()
        }
    }
}

/**
 * Calm (L7): the ring in the picture chooser. The one the remote is on gets a white ring with a black gap; the one
 * you have now a thinner grey ring.
 */
@Composable
internal fun pickRing(chosen: Boolean): androidx.tv.material3.ClickableSurfaceBorder =
    ClickableSurfaceDefaults.border(
        border =
            if (chosen) {
                Border(
                    border = BorderStroke(2.dp, BenflixColors.Soft),
                    inset = (-5).dp,
                    shape = CircleShape,
                )
            } else {
                Border.None
            },
        focusedBorder = Border(border = BorderStroke(3.dp, Color.White), inset = (-6).dp, shape = CircleShape),
    )

@Composable
fun UserIconCardImage(
    id: UUID,
    name: String?,
    imageUrl: String?,
    modifier: Modifier = Modifier,
    alpha: Float = 1f,
) {
    var imageError by remember { mutableStateOf(false) }
    AvatarChoices.init(androidx.compose.ui.platform.LocalContext.current)
    // A picture picked in Benflix wins over the automatic one and the Jellyfin one
    val chosen = ProfilePicture.picked(id)
    val picture = chosen ?: ProfilePicture.automatic(id, name)
    val userColor = picture.backdrop.copy(alpha = alpha)
    Box(
        modifier =
            modifier
                // Always a round circle, even if the space it gets is narrower than it is tall
                .aspectRatio(1f)
                .background(
                    color = userColor,
                    shape = CircleShape,
                ),
        contentAlignment = Alignment.Center,
    ) {
        if (chosen == null && imageUrl.isNotNullOrBlank() && !imageError) {
            AsyncImage(
                model = imageUrl,
                contentDescription = name,
                contentScale = ContentScale.Crop,
                onError = { imageError = true },
                modifier =
                    Modifier
                        .fillMaxSize()
                        .clip(CircleShape),
            )
        } else {
            ProfilePictureImage(
                picture = picture,
                contentDescription = name,
                alpha = alpha,
                modifier =
                    Modifier
                        .fillMaxSize()
                        .clip(CircleShape),
            )
        }
    }
}

@PreviewTvSpec
@Composable
fun UserIconCardImagePreview() {
    WholphinTheme {
        UserIconCardImage(
            id = UUID.randomUUID(),
            name = "A smith",
            imageUrl = null,
            modifier = Modifier.size(24.dp),
        )
    }
}
