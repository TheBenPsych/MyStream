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
import kotlinx.coroutines.launch
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import timber.log.Timber
import java.io.ByteArrayOutputStream
import java.lang.ref.WeakReference
import kotlin.coroutines.resume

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

    /** Takes the picture now (waiting [waitMs] at most for the screen), then shrinks it in the background */
    suspend fun hold(
        where: String,
        waitMs: Long = 600L,
    ) {
        val at = System.currentTimeMillis()
        held = Held(at, where, null)
        val bitmap =
            try {
                withTimeoutOrNull(waitMs) { withContext(WholphinDispatchers.Main) { take() } }
            } catch (ex: kotlinx.coroutines.CancellationException) {
                throw ex
            } catch (ex: Exception) {
                Timber.w(ex, "Couldn't take a picture of the screen")
                null
            } catch (ex: OutOfMemoryError) {
                Timber.w(ex, "No memory left for a picture of the screen")
                null
            } ?: return
        kotlinx.coroutines.CoroutineScope(WholphinDispatchers.IO).launch {
            runCatching { shrink(bitmap) }.getOrNull()?.let { pic ->
                if (held?.at == at) held = Held(at, where, pic)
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

    private suspend fun take(): Bitmap? {
        val activity = current?.get() ?: return null
        val window = activity.window ?: return null
        val root = window.decorView
        if (root.width <= 0 || root.height <= 0) return null
        val out = Bitmap.createBitmap(root.width, root.height, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(out)
        canvas.drawColor(android.graphics.Color.BLACK)
        // The video first (its own layer), at its place on the screen
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.N) {
            findSurface(root)?.takeIf { it.width > 0 && it.height > 0 && it.holder.surface?.isValid == true }?.let { sv ->
                val part = Bitmap.createBitmap(sv.width, sv.height, Bitmap.Config.ARGB_8888)
                val ok =
                    suspendCancellableCoroutine { cont ->
                        PixelCopy.request(sv, part, { cont.resume(it == PixelCopy.SUCCESS) }, Handler(Looper.getMainLooper()))
                    }
                if (ok) {
                    val at = IntArray(2)
                    sv.getLocationInWindow(at)
                    canvas.drawBitmap(part, at[0].toFloat(), at[1].toFloat(), null)
                }
            }
        }
        // Then the page over it
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val page = Bitmap.createBitmap(root.width, root.height, Bitmap.Config.ARGB_8888)
            val ok =
                suspendCancellableCoroutine { cont ->
                    PixelCopy.request(window, page, { cont.resume(it == PixelCopy.SUCCESS) }, Handler(Looper.getMainLooper()))
                }
            if (ok) {
                canvas.drawBitmap(page, 0f, 0f, null)
                return out
            }
        }
        root.draw(canvas)
        return out
    }

    private fun findSurface(view: View): SurfaceView? {
        if (view is SurfaceView && view.isShown) return view
        if (view is ViewGroup) {
            for (i in 0 until view.childCount) findSurface(view.getChildAt(i))?.let { return it }
        }
        return null
    }
}
