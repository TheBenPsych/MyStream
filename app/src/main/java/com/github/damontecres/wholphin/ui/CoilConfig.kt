package com.github.damontecres.wholphin.ui

import android.app.ActivityManager
import android.content.Context
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalInspectionMode
import coil3.ImageLoader
import coil3.PlatformContext
import coil3.SingletonImageLoader
import coil3.annotation.ExperimentalCoilApi
import coil3.bitmapFactoryMaxParallelism
import coil3.disk.DiskCache
import coil3.disk.directory
import coil3.memory.MemoryCache
import coil3.network.CacheStrategy
import coil3.network.ConnectivityChecker
import coil3.network.NetworkRequest
import coil3.network.NetworkResponse
import coil3.network.cachecontrol.CacheControlCacheStrategy
import coil3.network.okhttp.OkHttpNetworkFetcherFactory
import coil3.request.Options
import coil3.request.crossfade
import coil3.util.DebugLogger
import com.github.damontecres.wholphin.preferences.AppPreference
import com.github.damontecres.wholphin.preferences.AppPreferences
import com.github.damontecres.wholphin.services.LiteMode
import com.github.damontecres.wholphin.util.WholphinDispatchers
import okhttp3.OkHttpClient
import timber.log.Timber
import kotlin.time.ExperimentalTime

@Composable
fun CoilConfig(
    prefs: AppPreferences,
    okHttpClient: OkHttpClient,
    debugLogging: Boolean,
    enableCache: Boolean = true,
) = CoilConfig(
    diskCacheSizeBytes =
        prefs.advancedPreferences.imageDiskCacheSizeBytes.let {
            if (it < AppPreference.ImageDiskCacheSize.min * AppPreference.MEGA_BIT) {
                AppPreference.ImageDiskCacheSize.defaultValue * AppPreference.MEGA_BIT
            } else {
                it
            }
        },
    okHttpClient = okHttpClient,
    debugLogging = debugLogging,
    enableCache = enableCache,
)

/**
 * Configure Coil image loading
 */
@OptIn(ExperimentalTime::class, ExperimentalCoilApi::class)
@Composable
fun CoilConfig(
    diskCacheSizeBytes: Long,
    okHttpClient: OkHttpClient,
    debugLogging: Boolean,
    enableCache: Boolean = true,
) {
    val client =
        remember(okHttpClient, debugLogging) {
            if (debugLogging) {
                okHttpClient
                    .newBuilder()
                    .addInterceptor {
                        val start = System.currentTimeMillis()
                        val req = it.request()
                        val res = it.proceed(req)
                        val time = System.currentTimeMillis() - start
                        Timber.v("${time}ms - ${req.url}")
                        res
                    }.build()
            } else {
                okHttpClient
            }
        }
    ImageLoaderSetup { ctx ->
        Timber.i("Image diskCacheSizeBytes=$diskCacheSizeBytes")
        ImageLoader
            .Builder(ctx)
            .apply {
                if (enableCache) {
                    memoryCache(
                        MemoryCache
                            .Builder()
                            .maxSizeBytes { pictureMemoryBytes(ctx) }
                            .build(),
                    )
                    diskCache(
                        DiskCache
                            .Builder()
                            .directory(ctx.cacheDir.resolve("coil3_image_cache"))
                            .maxSizeBytes(diskCacheSizeBytes)
                            .build(),
                    )
                } else {
                    memoryCache(null)
                    diskCache(null)
                }
                // A weak TV has few and slow cores: a page of covers opened four at a time leaves none for the remote
                if (LiteMode.isShortOfMemory(ctx)) {
                    bitmapFactoryMaxParallelism(PICTURES_AT_ONCE_SHORT)
                    fetcherCoroutineContext(WholphinDispatchers.IO.limitedParallelism(FETCHES_AT_ONCE_SHORT))
                }
            }.crossfade(false)
            .logger(if (debugLogging) DebugLogger() else null)
            .components {
                add(
                    OkHttpNetworkFetcherFactory(
                        cacheStrategy = { WholphinCacheStrategy(CacheControlCacheStrategy()) },
                        callFactory = { client },
                        // Disable connectivity checker which may be unreliable for VPNs and/or some versions of Android
                        connectivityChecker = { ConnectivityChecker { true } },
                    ),
                )
            }.build()
    }
}

/**
 * How much memory the pictures kept ready may take. Coil's own answer is a fifth of what the app is allowed, and with
 * the large heap that is up to about 100 MB, far too much on a TV with 1.5 or 2 GB for everything (Ben's old TCL
 * closed Glowfin while it loaded, 2026-12-24). So it is also never more than a thirty-second of the whole device:
 * 48 MB on a 1.5 GB TV, which still holds well over a hundred covers.
 */
private fun pictureMemoryBytes(context: PlatformContext): Long {
    val activities = context.getSystemService(Context.ACTIVITY_SERVICE) as? ActivityManager
    val allowed = (activities?.largeMemoryClass ?: DEFAULT_ALLOWED_MB) * BYTES_IN_MB / COIL_SHARE
    val total = LiteMode.totalMemory(context)
    return if (total <= 0L) allowed else pictureMemoryBytes(allowed, total)
}

internal fun pictureMemoryBytes(
    allowed: Long,
    total: Long,
): Long = minOf(allowed, (total / DEVICE_SHARE).coerceAtLeast(LEAST_PICTURE_MB * BYTES_IN_MB))

private const val BYTES_IN_MB = 1024L * 1024
private const val DEFAULT_ALLOWED_MB = 256
private const val COIL_SHARE = 5
private const val DEVICE_SHARE = 32
private const val LEAST_PICTURE_MB = 40L
private const val PICTURES_AT_ONCE_SHORT = 2
private const val FETCHES_AT_ONCE_SHORT = 4

/**
 * This [CacheStrategy] always prefers the cached response for Trickplay images,
 * otherwise the decision is delegated to the provided [CacheStrategy]
 *
 * The expectation is that Trickplay images will be prefetched so the cache will always be warm
 */
@OptIn(ExperimentalCoilApi::class)
private class WholphinCacheStrategy(
    private val delegate: CacheStrategy,
) : CacheStrategy {
    override suspend fun read(
        cacheResponse: NetworkResponse,
        networkRequest: NetworkRequest,
        options: Options,
    ): CacheStrategy.ReadResult =
        if (networkRequest.url.contains("/Trickplay/")) {
            CacheStrategy.ReadResult(cacheResponse)
        } else {
            delegate.read(cacheResponse, networkRequest, options)
        }

    override suspend fun write(
        cacheResponse: NetworkResponse?,
        networkRequest: NetworkRequest,
        networkResponse: NetworkResponse,
        options: Options,
    ): CacheStrategy.WriteResult = delegate.write(cacheResponse, networkRequest, networkResponse, options)
}

/**
 * Glowfin (Ben's TCL crash, 2026-11-24): Coil's own setSingletonImageLoaderFactory crashes the app with "The singleton
 * image loader has already been created" when the image loader was made before this screen was drawn (the screen
 * being rebuilt after the TV woke it, the screensaver, or a memory warning asking for it first). Here the setup is
 * tried once per screen and, when a loader already exists, the new one simply replaces it instead of crashing.
 */
@Composable
private fun ImageLoaderSetup(factory: (PlatformContext) -> ImageLoader) {
    if (LocalInspectionMode.current) return
    remember {
        val f = SingletonImageLoader.Factory { ctx -> factory(ctx) }
        try {
            SingletonImageLoader.setSafe(f)
        } catch (ex: IllegalStateException) {
            Timber.w(ex, "Image loader already made, replacing it")
            SingletonImageLoader.setUnsafe(f)
        }
        true
    }
}
