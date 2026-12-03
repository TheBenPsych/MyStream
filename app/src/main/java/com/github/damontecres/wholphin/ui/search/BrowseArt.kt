package com.github.damontecres.wholphin.ui.search

import android.content.Context
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.tv.material3.Text
import coil3.compose.AsyncImage
import com.github.damontecres.wholphin.services.ImageUrlService
import com.github.damontecres.wholphin.ui.theme.BenflixColors
import com.github.damontecres.wholphin.ui.theme.BenflixType
import com.github.damontecres.wholphin.util.GetItemsRequestHandler
import com.github.damontecres.wholphin.util.WholphinDispatchers
import dagger.hilt.EntryPoint
import dagger.hilt.InstallIn
import dagger.hilt.android.EntryPointAccessors
import dagger.hilt.components.SingletonComponent
import kotlinx.coroutines.withContext
import org.jellyfin.sdk.api.client.ApiClient
import org.jellyfin.sdk.model.api.BaseItemKind
import org.jellyfin.sdk.model.api.ImageType
import org.jellyfin.sdk.model.api.ItemSortBy
import org.jellyfin.sdk.model.api.request.GetItemsRequest
import timber.log.Timber
import java.util.concurrent.ConcurrentHashMap

/**
 * Calm Q8 (Ben 2026-12-02): Browse genres and moods tiles are a real picture with a dark fade and the white name, no
 * coloured tint (the same as Genres on Movies, M4). The picture is the backdrop of one title from your own library
 * in that genre or mood, picked once per app start and kept, so the page doesn't reshuffle every visit.
 */
@EntryPoint
@InstallIn(SingletonComponent::class)
interface BrowseArtEntryPoint {
    fun api(): ApiClient

    fun imageUrls(): ImageUrlService
}

private val artCache = ConcurrentHashMap<String, String>()
private val artNone = ConcurrentHashMap.newKeySet<String>()

private suspend fun findArt(
    context: Context,
    key: String,
    genres: List<String>,
    types: List<BaseItemKind>,
): String? {
    artCache[key]?.let { return it }
    if (key in artNone) return null
    return withContext(WholphinDispatchers.IO) {
        try {
            val entry = EntryPointAccessors.fromApplication(context.applicationContext, BrowseArtEntryPoint::class.java)
            val item =
                GetItemsRequestHandler
                    .execute(
                        entry.api(),
                        GetItemsRequest(
                            recursive = true,
                            limit = 1,
                            sortBy = listOf(ItemSortBy.RANDOM),
                            imageTypes = listOf(ImageType.BACKDROP),
                            imageTypeLimit = 1,
                            includeItemTypes = types,
                            genres = genres.ifEmpty { null },
                            enableTotalRecordCount = false,
                        ),
                    ).content.items
                    .firstOrNull()
            val url =
                item?.let {
                    entry.imageUrls().getItemImageUrl(
                        itemId = it.id,
                        itemType = it.type,
                        seriesId = null,
                        useSeriesForPrimary = false,
                        imageType = ImageType.BACKDROP,
                        imageTags = it.imageTags.orEmpty(),
                        fillWidth = ART_WIDTH_PX,
                        backdropTags = it.backdropImageTags.orEmpty(),
                    )
                }
            if (url != null) artCache[key] = url else artNone.add(key)
            url
        } catch (e: Exception) {
            Timber.w(e, "No browse picture for %s", key)
            null
        }
    }
}

/** The picture for one Browse tile (null while it loads, or when the library has nothing for it) */
@Composable
internal fun rememberBrowseArt(
    key: String,
    genres: List<String>,
    types: List<BaseItemKind>,
): String? {
    val context = LocalContext.current
    var url by remember(key) { mutableStateOf(artCache[key]) }
    LaunchedEffect(key) {
        if (url == null) url = findArt(context, key, genres, types)
    }
    return url
}

/** The inside of a calm picture tile: picture, one soft dark fade at the bottom, the name in white */
@Composable
fun BrowseArtTile(
    name: String,
    url: String?,
    modifier: Modifier = Modifier,
) {
    Box(modifier = modifier.fillMaxSize().background(BenflixColors.Raised), contentAlignment = Alignment.BottomStart) {
        if (url != null) {
            AsyncImage(
                model = url,
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize(),
            )
        }
        Box(Modifier.fillMaxSize().background(TILE_FADE))
        Text(
            text = name,
            color = Color.White,
            fontSize = BenflixType.body,
            fontWeight = FontWeight.Medium,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 9.dp),
        )
    }
}

private val TILE_FADE = Brush.verticalGradient(0.3f to Color.Transparent, 1f to Color.Black.copy(alpha = .82f))
private const val ART_WIDTH_PX = 400
