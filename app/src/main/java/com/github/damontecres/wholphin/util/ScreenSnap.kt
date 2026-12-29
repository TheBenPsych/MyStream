package com.github.damontecres.wholphin.util

import android.app.Activity
import android.app.Application
import android.graphics.Bitmap
import android.graphics.Canvas
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.view.PixelCopy
import android.view.SurfaceView
import android.view.View
import android.view.ViewGroup
import android.view.Window
import androidx.annotation.RequiresApi
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Deferred
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import timber.log.Timber
import java.io.ByteArrayOutputStream
import java.lang.ref.WeakReference

/**
 * Batch list 2 (I1): a picture of the screen as it is, sent with Report a problem so Ben sees what they saw.
 * The playing video sits in its own layer (a SurfaceView), so it is copied in separately and the page drawn over it.
 */
object ScreenSnap {
    /** Report this page (R2): the name of the last title lit on screen (the one behind the page's picture) */
    @Volatile
    var litTitle: String? = null

    private const val MAX_WIDTH = 1280
    private const val QUALITY = 70

    @Volatile
    private var current: WeakReference<Activity>? = null

    fun install(app: Application) {
        app.registerActivityLifecycleCallbacks(
            object : Application.ActivityLifecycleCallbacks {
                override fun onActivityResumed(activity: Activity) {
                    current = WeakReference(activity)
                }

                override fun onActivityCreated(
                    activity: Activity,
                    savedInstanceState: Bundle?,
                ) = Unit

                override fun onActivityStarted(activity: Activity) = Unit

                override fun onActivityPaused(activity: Activity) = Unit

                override fun onActivityStopped(activity: Activity) = Unit

                override fun onActivitySaveInstanceState(
                    activity: Activity,
                    outState: Bundle,
                ) = Unit

                override fun onActivityDestroyed(activity: Activity) {
                    if (current?.get() === activity) current = null
                }
            },
        )
    }

    /**
     * Report this page (R1, Ben 2026-12-18): the picture taken the moment the profile menu was asked for, before the
     * menu covers the page. Report this page uses it when it's fresh; otherwise it takes a new one.
     */
    class Held(
        val at: Long,
        val where: String,
        val picture: ByteArray?,
    )

    @Volatile
    private var held: Held? = null

    /**
     * Takes the picture now, without waiting for it (Ben 2026-12-28: your page was slow to open). Android copies the
     * screen in the order it's asked, so a page opened right after this isn't in the picture. Call it on the main thread.
     */
    fun hold(where: String) {
        val at = System.currentTimeMillis()
        held = Held(at, where, null)
        val shot =
            try {
                ask() ?: return
            } catch (ex: Exception) {
                Timber.w(ex, "Couldn't take a picture of the screen")
                return
            } catch (ex: OutOfMemoryError) {
                Timber.w(ex, "No memory left for a picture of the screen")
                return
            }
        kotlinx.coroutines.CoroutineScope(WholphinDispatchers.IO).launch {
            try {
                val bitmap = withTimeoutOrNull(3_000L) { shot.finish() } ?: return@launch
                val pic = shrink(bitmap)
                if (held?.at == at) held = Held(at, where, pic)
            } catch (ex: kotlinx.coroutines.CancellationException) {
                throw ex
            } catch (ex: Exception) {
                Timber.w(ex, "Couldn't take a picture of the screen")
            } catch (ex: OutOfMemoryError) {
                Timber.w(ex, "No memory left for a picture of the screen")
            }
        }
    }

    /** The place and picture kept in the last [maxAgeMs], used once */
    fun takeHeld(maxAgeMs: Long = 10 * 60_000L): Held? {
        val h = held ?: return null
        held = null
        return h.takeIf { System.currentTimeMillis() - h.at <= maxAgeMs }
    }

    private fun shrink(bitmap: Bitmap): ByteArray {
        val scaled =
            if (bitmap.width > MAX_WIDTH) {
                Bitmap.createScaledBitmap(bitmap, MAX_WIDTH, bitmap.height * MAX_WIDTH / bitmap.width, true)
            } else {
                bitmap
            }
        return ByteArrayOutputStream().use { out ->
            scaled.compress(Bitmap.CompressFormat.JPEG, QUALITY, out)
            out.toByteArray()
        }
    }

    /** The screen as a JPEG, or null when it can't be taken */
    suspend fun jpeg(): ByteArray? =
        try {
            val bitmap = withTimeoutOrNull(3_000L) { withContext(WholphinDispatchers.Main) { take() } } ?: return null
            withContext(WholphinDispatchers.IO) {
                val scaled =
                    if (bitmap.width > MAX_WIDTH) {
                        Bitmap.createScaledBitmap(bitmap, MAX_WIDTH, bitmap.height * MAX_WIDTH / bitmap.width, true)
                    } else {
                        bitmap
                    }
                ByteArrayOutputStream().use { out ->
                    scaled.compress(Bitmap.CompressFormat.JPEG, QUALITY, out)
                    out.toByteArray()
                }
            }
        } catch (ex: kotlinx.coroutines.CancellationException) {
            throw ex
        } catch (ex: Exception) {
            Timber.w(ex, "Couldn't take a picture of the screen")
            null
        } catch (ex: OutOfMemoryError) {
            Timber.w(ex, "No memory left for a picture of the screen")
            null
        }

    /** A picture that was asked for: the video and the page over it, each still being copied */
    private class Shot(
        val out: Bitmap,
        val video: Deferred<Bitmap?>?,
        val videoAt: IntArray,
        /** Null = this Android can't copy the page, so it's drawn on [out] already */
        val page: Deferred<Bitmap?>?,
    ) {
        /** Puts the parts together, or null when the page couldn't be copied */
        suspend fun finish(): Bitmap? {
            if (page == null) return out
            val canvas = Canvas(out)
            canvas.drawColor(android.graphics.Color.BLACK)
            video?.await()?.let { canvas.drawBitmap(it, videoAt[0].toFloat(), videoAt[1].toFloat(), null) }
            canvas.drawBitmap(page.await() ?: return null, 0f, 0f, null)
            return out
        }
    }

    /** Asks for the picture of the screen as it is this moment */
    private fun ask(): Shot? {
        val activity = current?.get() ?: return null
        val window = activity.window ?: return null
        val root = window.decorView
        if (root.width <= 0 || root.height <= 0) return null
        val out = Bitmap.createBitmap(root.width, root.height, Bitmap.Config.ARGB_8888)
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) {
            val canvas = Canvas(out)
            canvas.drawColor(android.graphics.Color.BLACK)
            root.draw(canvas)
            return Shot(out, null, IntArray(2), null)
        }
        // The video first (its own layer), at its place on the screen
        val at = IntArray(2)
        val video =
            findSurface(root)?.takeIf { it.width > 0 && it.height > 0 && it.holder.surface?.isValid == true }?.let { sv ->
                sv.getLocationInWindow(at)
                ScreenCopy.of(sv)
            }
        // Then the page over it
        val page = ScreenCopy.of(window, root.width, root.height)
        return Shot(out, video, at, page)
    }

    private suspend fun take(): Bitmap? {
        val shot = ask() ?: return null
        shot.finish()?.let { return it }
        // The copy didn't work: draw the page by hand
        val root = current?.get()?.window?.decorView ?: return null
        Canvas(shot.out).let {
            it.drawColor(android.graphics.Color.BLACK)
            root.draw(it)
        }
        return shot.out
    }

    private fun findSurface(view: View): SurfaceView? {
        if (view is SurfaceView && view.isShown) return view
        if (view is ViewGroup) {
            for (i in 0 until view.childCount) findSurface(view.getChildAt(i))?.let { return it }
        }
        return null
    }
}

/** The copying itself, kept apart because Android 6 doesn't have PixelCopy and must never load it */
@RequiresApi(Build.VERSION_CODES.O)
private object ScreenCopy {
    private val handler = Handler(Looper.getMainLooper())

    fun of(video: SurfaceView): Deferred<Bitmap?> =
        copy(video.width, video.height) { part, done -> PixelCopy.request(video, part, done, handler) }

    fun of(
        window: Window,
        width: Int,
        height: Int,
    ): Deferred<Bitmap?> = copy(width, height) { part, done -> PixelCopy.request(window, part, done, handler) }

    private fun copy(
        width: Int,
        height: Int,
        request: (Bitmap, PixelCopy.OnPixelCopyFinishedListener) -> Unit,
    ): Deferred<Bitmap?> {
        val part = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
        val ready = CompletableDeferred<Bitmap?>()
        request(part) { result -> ready.complete(part.takeIf { result == PixelCopy.SUCCESS }) }
        return ready
    }
}
