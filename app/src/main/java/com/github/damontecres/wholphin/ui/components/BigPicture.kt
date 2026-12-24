package com.github.damontecres.wholphin.ui.components

import androidx.annotation.DrawableRes
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalContext
import coil3.request.CachePolicy
import coil3.request.ImageRequest
import coil3.size.Precision
import com.github.damontecres.wholphin.services.LiteMode

/**
 * One of Glowfin's own big pictures (a section picture, the light on Who's watching). Each takes 4 to 8 MB once it is
 * read, as much as thirty covers, and is only looked at for a moment. So it is let go when it leaves the screen
 * instead of staying in the pictures kept ready, and a device short of memory reads it at [small] wide by [smallTall]
 * tall (these are soft pictures, so it hardly shows).
 */
@Composable
fun rememberBigPicture(
    @DrawableRes picture: Int,
    small: Int,
    smallTall: Int,
): ImageRequest {
    val context = LocalContext.current
    return remember(picture, small, smallTall) {
        ImageRequest
            .Builder(context)
            .data(picture)
            .memoryCachePolicy(CachePolicy.DISABLED)
            .apply {
                if (LiteMode.isShortOfMemory(context)) {
                    size(small, smallTall)
                    precision(Precision.EXACT)
                }
            }.build()
    }
}
