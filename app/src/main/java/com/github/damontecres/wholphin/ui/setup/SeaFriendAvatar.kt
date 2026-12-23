package com.github.damontecres.wholphin.ui.setup

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import androidx.compose.foundation.background
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import coil3.compose.AsyncImage
import java.io.ByteArrayOutputStream

/**
 * The 8 picture colours (two ends of a bright gradient), in the same order as the profile colours
 * (ProfileThemeChoices), so a colour someone already picked keeps its place.
 */
val SeaColours: List<Pair<Color, Color>> =
    listOf(
        Color(0xFFA55BE0) to Color(0xFF1FA8E6),
        Color(0xFF1FA8E6) to Color(0xFF3FE0E8),
        Color(0xFF3FE0E8) to Color(0xFF2BB88F),
        Color(0xFFF0A04B) to Color(0xFFE0605B),
        Color(0xFF6C6FE8) to Color(0xFFA55BE0),
        Color(0xFFE05BB5) to Color(0xFFA55BE0),
        Color(0xFF5FD08A) to Color(0xFF1FA8E6),
        // Calm redesign batch 3: the slate colour is a little brighter, like the rest
        Color(0xFF7B86B8) to Color(0xFF3A4270),
    )

/** Kids always get the rainbow */
const val SEA_KIDS = -1

private val KidsWater = Color(0xFF7CC4F5)

/**
 * A sea friend in [colour] (a [SeaColours] index, or [SEA_KIDS]), always round. The picture is read in the background
 * at about the size it is shown and then kept, so a row of them stays quick on older TVs; until it is there (a blink)
 * the circle has the picture's colour.
 */
@Composable
fun SeaFriendImage(
    friend: SeaFriend,
    colour: Int,
    contentDescription: String?,
    modifier: Modifier = Modifier,
    alpha: Float = 1f,
) {
    val water = if (colour == SEA_KIDS) KidsWater else SeaColours.getOrElse(colour) { SeaColours[0] }.first
    AsyncImage(
        model = friend.picture(colour),
        contentDescription = contentDescription,
        contentScale = ContentScale.Crop,
        alpha = alpha,
        modifier = modifier.clip(CircleShape).background(water.copy(alpha = alpha)),
    )
}

/**
 * The same picture as a [size] x [size] JPEG, for saving to the person's Jellyfin account (so Jellyfin's own apps show
 * their sea friend too).
 */
fun seaFriendJpeg(
    context: Context,
    friend: SeaFriend,
    colour: Int,
    size: Int,
): ByteArray {
    val options = BitmapFactory.Options().apply { inScaled = false }
    val picture = BitmapFactory.decodeResource(context.resources, friend.picture(colour), options)
    val small = Bitmap.createScaledBitmap(picture, size, size, true)
    return ByteArrayOutputStream().use { out ->
        small.compress(Bitmap.CompressFormat.JPEG, 90, out)
        out.toByteArray()
    }
}
