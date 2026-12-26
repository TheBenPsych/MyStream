package com.github.damontecres.wholphin.services

import android.content.res.Resources
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import com.github.damontecres.wholphin.data.model.BaseItem
import com.github.damontecres.wholphin.util.launch
import org.jellyfin.sdk.api.client.ApiClient
import org.jellyfin.sdk.api.client.extensions.imageApi
import org.jellyfin.sdk.model.UUID
import org.jellyfin.sdk.model.api.BaseItemKind
import org.jellyfin.sdk.model.api.ImageFormat
import org.jellyfin.sdk.model.api.ImageType
import java.util.concurrent.ConcurrentHashMap
import javax.inject.Inject
import javax.inject.Singleton
import kotlin.coroutines.cancellation.CancellationException

/**
 * Provides image URLs for items with several convenience methods
 *
 * This is available in compose UI code via [com.github.damontecres.wholphin.ui.LocalImageUrlService]
 */
@Singleton
class ImageUrlService
    @Inject
    constructor(
        private val api: ApiClient,
        private val helper: dagger.Lazy<GameLibraryClient>,
    ) {
        fun getItemImageUrl(
            itemId: UUID,
            itemType: BaseItemKind,
            seriesId: UUID?,
            useSeriesForPrimary: Boolean,
            imageType: ImageType,
            imageTags: Map<ImageType, String?>,
            backdropTags: List<String>,
            parentThumbId: UUID? = null,
            parentBackdropId: UUID? = null,
            fillWidth: Int? = null,
            fillHeight: Int? = null,
            seriesPrimaryTag: String? = null,
            parentLogoId: UUID? = null,
            parentLogoTag: String? = null,
            parentThumbTag: String? = null,
            parentBackdropTags: List<String> = emptyList(),
        ): String? =
            when (imageType) {
                ImageType.LOGO -> {
                    if (seriesId != null && (itemType == BaseItemKind.EPISODE || itemType == BaseItemKind.SEASON)) {
                        getItemImageUrl(
                            itemId = seriesId,
                            imageType = imageType,
                            fillWidth = fillWidth,
                            fillHeight = fillHeight,
                            tag = parentLogoTag.takeIf { parentLogoId == seriesId },
                        )
                    } else {
                        getItemImageUrl(
                            itemId = itemId,
                            imageType = imageType,
                            fillWidth = fillWidth,
                            fillHeight = fillHeight,
                            tag = imageTags[imageType],
                        )
                    }
                }

                ImageType.BACKDROP,
                -> {
                    if (seriesId != null && (itemType == BaseItemKind.EPISODE || itemType == BaseItemKind.SEASON)) {
                        getItemImageUrl(
                            itemId = seriesId,
                            imageType = imageType,
                            fillWidth = fillWidth,
                            fillHeight = fillHeight,
                            tag = parentBackdropTags.firstOrNull().takeIf { parentBackdropId == seriesId },
                        )
                    } else if (backdropTags.isNotEmpty()) {
                        getItemImageUrl(
                            itemId = itemId,
                            imageType = imageType,
                            fillWidth = fillWidth,
                            fillHeight = fillHeight,
                            tag = backdropTags.first(),
                        )
                    } else {
                        null
                    }
                }

                ImageType.THUMB -> {
                    if (useSeriesForPrimary && parentThumbId != null &&
                        (itemType == BaseItemKind.EPISODE || itemType == BaseItemKind.SEASON)
                    ) {
                        // Use parent's thumb
                        getItemImageUrl(
                            itemId = parentThumbId,
                            imageType = imageType,
                            fillWidth = fillWidth,
                            fillHeight = fillHeight,
                            tag = parentThumbTag,
                        )
                    } else if (useSeriesForPrimary && parentBackdropId != null &&
                        (itemType == BaseItemKind.EPISODE || itemType == BaseItemKind.SEASON)
                    ) {
                        // No parent thumb, so use backdrop instead
                        getItemImageUrl(
                            itemId = parentBackdropId,
                            imageType = ImageType.BACKDROP,
                            fillWidth = fillWidth,
                            fillHeight = fillHeight,
                            tag = parentBackdropTags.firstOrNull(),
                        )
                    } else if (parentThumbId != null && itemType == BaseItemKind.SEASON && imageType !in imageTags) {
                        getItemImageUrl(
                            itemId = parentThumbId,
                            imageType = imageType,
                            fillWidth = fillWidth,
                            fillHeight = fillHeight,
                            tag = parentThumbTag,
                        )
                    } else if (useSeriesForPrimary &&
                        parentThumbId == null &&
                        itemType == BaseItemKind.EPISODE &&
                        imageType !in imageTags
                    ) {
                        // Workaround to fall back to episode image if no parent thumb
                        getItemImageUrl(
                            itemId = itemId,
                            imageType = ImageType.PRIMARY,
                            fillWidth = fillWidth,
                            fillHeight = fillHeight,
                            tag = imageTags[ImageType.PRIMARY],
                        )
                    } else if (imageType !in imageTags && backdropTags.isNotEmpty()) {
                        // If no thumb, use backdrop if available
                        getItemImageUrl(
                            itemId = itemId,
                            imageType = ImageType.BACKDROP,
                            fillWidth = fillWidth,
                            fillHeight = fillHeight,
                            tag = backdropTags.first(),
                        )
                    } else {
                        getItemImageUrl(
                            itemId = itemId,
                            imageType = imageType,
                            fillWidth = fillWidth,
                            fillHeight = fillHeight,
                            tag = imageTags[imageType],
                        )
                    }
                }

                ImageType.PRIMARY,
                ImageType.BANNER,
                -> {
                    if (useSeriesForPrimary && seriesId != null &&
                        (itemType == BaseItemKind.EPISODE || itemType == BaseItemKind.SEASON)
                    ) {
                        getItemImageUrl(
                            itemId = seriesId,
                            imageType = imageType,
                            fillWidth = fillWidth,
                            fillHeight = fillHeight,
                            tag = seriesPrimaryTag.takeIf { imageType == ImageType.PRIMARY },
                        )
                    } else if (seriesId != null && itemType == BaseItemKind.SEASON && imageType !in imageTags) {
                        getItemImageUrl(
                            itemId = seriesId,
                            imageType = imageType,
                            fillWidth = fillWidth,
                            fillHeight = fillHeight,
                            tag = seriesPrimaryTag.takeIf { imageType == ImageType.PRIMARY },
                        )
                    } else {
                        getItemImageUrl(
                            itemId = itemId,
                            imageType = imageType,
                            fillWidth = fillWidth,
                            fillHeight = fillHeight,
                            tag = imageTags[imageType],
                        )
                    }
                }

                else -> {
                    getItemImageUrl(
                        itemId = itemId,
                        imageType = imageType,
                        fillWidth = fillWidth,
                        fillHeight = fillHeight,
                        tag = imageTags[imageType],
                    )
                }
            }

        fun getItemImageUrl(
            item: BaseItem?,
            imageType: ImageType,
            fillWidth: Int? = null,
            fillHeight: Int? = null,
            useSeriesForPrimary: Boolean? = null,
        ): String? =
            if (item != null) {
                getItemImageUrl(
                    itemId = item.id,
                    itemType = item.type,
                    seriesId = item.data.seriesId,
                    useSeriesForPrimary = useSeriesForPrimary ?: item.useSeriesForPrimary,
                    imageTags = item.data.imageTags.orEmpty(),
                    imageType = imageType,
                    parentThumbId = item.data.parentThumbItemId,
                    parentBackdropId = item.data.parentBackdropItemId,
                    backdropTags = item.data.backdropImageTags.orEmpty(),
                    fillWidth = fillWidth,
                    fillHeight = fillHeight,
                    seriesPrimaryTag = item.data.seriesPrimaryImageTag,
                    parentLogoId = item.data.parentLogoItemId,
                    parentLogoTag = item.data.parentLogoImageTag,
                    parentThumbTag = item.data.parentThumbImageTag,
                    parentBackdropTags = item.data.parentBackdropImageTags.orEmpty(),
                )
            } else {
                null
            }

        fun getItemImageUrl(
            itemId: UUID,
            imageType: ImageType,
            maxWidth: Int? = null,
            maxHeight: Int? = null,
            width: Int? = null,
            height: Int? = null,
            quality: Int? = QUALITY,
            fillWidth: Int? = null,
            fillHeight: Int? = null,
            tag: String? = null,
            format: ImageFormat? = ImageFormat.WEBP,
            percentPlayed: Double? = null,
            unplayedCount: Int? = null,
            blur: Int? = null,
            backgroundColor: String? = null,
            foregroundLayer: String? = null,
            imageIndex: Int? = null,
        ): String? {
            if (api.baseUrl.isNullOrBlank()) return null
            // Benflix: a background picture with no size asked for used to come at full size (often 4K).
            // The screen never needs more than its own width, so ask the server for that instead.
            val noSize =
                maxWidth == null && maxHeight == null && width == null && height == null &&
                    fillWidth == null && fillHeight == null
            return api.imageApi
                .getItemImageUrl(
                    itemId = itemId,
                    imageType = imageType,
                    maxWidth =
                        maxWidth ?: if (noSize) {
                            when (imageType) {
                                ImageType.BACKDROP, ImageType.THUMB, ImageType.ART, ImageType.BANNER -> BackdropMaxWidth
                                ImageType.LOGO -> LOGO_MAX_WIDTH
                                else -> null
                            }
                        } else {
                            null
                        },
                    // Benflix: posters with no size asked for came at full size too (often 2000 x 3000).
                    // No screen shows a poster taller than this, so the picture looks the same and loads faster.
                    maxHeight = maxHeight ?: if (noSize && imageType == ImageType.PRIMARY) PosterMaxHeight else null,
                    width = width?.takeIf { it > 0 },
                    height = height?.takeIf { it > 0 },
                    quality = quality,
                    fillWidth = fillWidth?.takeIf { it > 0 },
                    fillHeight = fillHeight?.takeIf { it > 0 },
                    tag = tag,
                    format = format,
                    percentPlayed = percentPlayed,
                    unplayedCount = unplayedCount,
                    blur = blur,
                    backgroundColor = backgroundColor,
                    foregroundLayer = foregroundLayer,
                    imageIndex = imageIndex,
                ).also { noteSize(it) }
        }

        /**
         * Speed batch 2 (B3): the picture sizes this screen asks for (type and size, never which title), sent to Tower
         * now and then, so Tower can have Jellyfin make those sizes for new arrivals before anyone opens a page.
         */
        private val sizesSeen = ConcurrentHashMap<String, Int>()

        @Volatile private var sizesSentAt = 0L

        private val startedAt = System.currentTimeMillis()

        private fun noteSize(url: String) {
            try {
                val at = url.indexOf("/Images/")
                if (at < 0) return
                val type = url.substring(at + 8).substringBefore('?').substringBefore('/')
                val query =
                    url
                        .substringAfter('?', "")
                        .split('&')
                        .filter { it.isNotBlank() && !it.startsWith("tag=", true) && !it.startsWith("api_key=", true) }
                        .sorted()
                        .joinToString("&")
                val shape = "$type|$query"
                if (sizesSeen.size < MAX_SIZES || sizesSeen.containsKey(shape)) sizesSeen.merge(shape, 1, Int::plus)
                val now = System.currentTimeMillis()
                if (now - startedAt > SIZES_AFTER_MS && now - sizesSentAt > SIZES_EVERY_MS) {
                    sizesSentAt = now
                    sendSizes()
                }
            } catch (ex: Exception) {
                timber.log.Timber.v(ex, "Picture size note")
            }
        }

        private fun sendSizes() {
            val top =
                sizesSeen.entries
                    .sortedByDescending { it.value }
                    .take(SIZES_SENT)
                    .map { it.key }
            if (top.isEmpty()) return
            sizesScope.launch {
                try {
                    val q = top.joinToString("&") { "s=" + android.net.Uri.encode(it) }
                    helper.get().postJson("/api/posters/sizes?$q")
                } catch (ex: CancellationException) {
                    throw ex
                } catch (ex: Exception) {
                    timber.log.Timber.v(ex, "Couldn't send picture sizes")
                }
            }
        }

        private val sizesScope =
            kotlinx.coroutines.CoroutineScope(kotlinx.coroutines.SupervisorJob() + kotlinx.coroutines.Dispatchers.IO)

        private val primaryWidths = ConcurrentHashMap<String, Int>()

        /**
         * How many pixels wide the item's own main picture really is (0 when unknown). Many episode pictures from the
         * guides are small (400 or 720 wide), and stretched over a whole TV they look blurry. Remembered per picture.
         */
        suspend fun primaryImageWidth(
            itemId: UUID,
            tag: String?,
        ): Int {
            val key = "$itemId/$tag"
            primaryWidths[key]?.let { return it }
            val width =
                try {
                    api.imageApi
                        .getItemImageInfos(itemId)
                        .content
                        .firstOrNull { it.imageType == ImageType.PRIMARY }
                        ?.width ?: 0
                } catch (ex: CancellationException) {
                    throw ex
                } catch (ex: Exception) {
                    return 0
                }
            primaryWidths[key] = width
            return width
        }

        fun getUserImageUrl(userId: UUID) = api.imageApi.getUserImageUrl(userId)

        /**
         * Just a convenient way to get the image URL and remember it
         */
        @Composable
        fun rememberImageUrl(
            item: BaseItem?,
            imageType: ImageType = ImageType.PRIMARY,
        ) = remember(item, imageType) {
            if (item != null) {
                getItemImageUrl(item, imageType)
            } else {
                null
            }
        }

        companion object {
            private const val MAX_SIZES = 40
            private const val SIZES_SENT = 12
            private const val SIZES_AFTER_MS = 90_000L
            private const val SIZES_EVERY_MS = 6L * 60 * 60 * 1000

            /** Widest a background picture ever needs to be: the screen's long side, 1280 to 1920 pixels */
            val BackdropMaxWidth: Int by lazy {
                runCatching {
                    val metrics = Resources.getSystem().displayMetrics
                    maxOf(metrics.widthPixels, metrics.heightPixels).coerceIn(1280, 1920)
                }.getOrDefault(1920)
            }

            /** Tallest a poster ever needs to be: about the screen's long side, 1080 to 1600 pixels */
            val PosterMaxHeight: Int by lazy {
                runCatching {
                    val metrics = Resources.getSystem().displayMetrics
                    maxOf(metrics.widthPixels, metrics.heightPixels).coerceIn(1080, 1600)
                }.getOrDefault(1500)
            }

            /** Title logos are shown at most about half the screen wide */
            const val LOGO_MAX_WIDTH = 1000

            // Lighter pictures load faster. WebP at 85 looks the same on a TV but is much smaller.
            private const val QUALITY = 85
        }
    }
