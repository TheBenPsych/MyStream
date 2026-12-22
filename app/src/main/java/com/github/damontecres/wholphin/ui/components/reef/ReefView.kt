package com.github.damontecres.wholphin.ui.components.reef

import android.content.Context
import android.opengl.EGL14
import android.opengl.EGLConfig
import android.opengl.EGLContext
import android.opengl.EGLDisplay
import android.opengl.EGLSurface
import android.os.Handler
import android.os.HandlerThread
import android.os.Looper
import android.os.Process
import android.view.Choreographer
import android.view.Surface
import android.view.SurfaceHolder
import android.view.SurfaceView
import timber.log.Timber
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

/**
 * The fish tank on the screen. It has its own surface and its own thread, so the TV doesn't have to draw
 * the rest of the app again for every picture, and the app's buttons never wait for the fish.
 *
 * It starts at the [ReefStep] this TV managed last time and steps down when the TV can't keep up.
 */
class ReefView(
    context: Context,
    private val night: Boolean,
    lite: Boolean,
    /** Called on the main thread when the first picture is on the screen */
    private val onReady: () -> Unit,
    /** Called on the main thread when this TV can't draw the tank */
    private val onFailed: () -> Unit,
) : SurfaceView(context),
    SurfaceHolder.Callback {
    private val main = Handler(Looper.getMainLooper())
    private var step = ReefMemory.load(context, lite)
    private var artist: Artist? = null

    init {
        // Above the picture of a paused video, below the clock
        setZOrderMediaOverlay(true)
        holder.addCallback(this)
        isFocusable = false
    }

    override fun onSizeChanged(
        w: Int,
        h: Int,
        oldw: Int,
        oldh: Int,
    ) {
        super.onSizeChanged(w, h, oldw, oldh)
        fit(w, h)
    }

    /** Asks for a surface no bigger than the step allows. The TV's own screen chip does the stretching */
    private fun fit(
        w: Int,
        h: Int,
    ) {
        if (w <= 0 || h <= 0) return
        val by = min(1f, step.longestSide / max(w, h).toFloat())
        holder.setFixedSize((w * by).roundToInt(), (h * by).roundToInt())
    }

    override fun surfaceCreated(holder: SurfaceHolder) {
        artist = Artist(holder.surface).also { it.begin() }
    }

    override fun surfaceChanged(
        holder: SurfaceHolder,
        format: Int,
        width: Int,
        height: Int,
    ) = Unit

    override fun surfaceDestroyed(holder: SurfaceHolder) {
        // The surface may only go away once nothing draws on it any more
        artist?.finish()
        artist = null
    }

    private fun stepDown(from: ReefStep) {
        if (from != step) return
        step = from.lighter ?: return
        Timber.i("Fish tank: this TV can't keep up, stepping down to %s", step)
        ReefMemory.save(context, step)
        fit(width, height)
        artist?.lighten(step)
    }

    /** Owns the thread that draws */
    private inner class Artist(
        private val surface: Surface,
    ) : Choreographer.FrameCallback {
        private val thread = HandlerThread("reef", Process.THREAD_PRIORITY_DISPLAY)
        private lateinit var handler: Handler
        private val pace = ReefPace()
        private var current = step
        private var tank: ReefTank? = null
        private var painter: ReefPainter? = null
        private var last = 0L
        private var ready = false

        @Volatile private var stopped = false

        private var display: EGLDisplay = EGL14.EGL_NO_DISPLAY
        private var glContext: EGLContext = EGL14.EGL_NO_CONTEXT
        private var target: EGLSurface = EGL14.EGL_NO_SURFACE
        private val size = IntArray(2)

        fun begin() {
            thread.start()
            handler = Handler(thread.looper)
            handler.post {
                trying {
                    openGl()
                    val made = ReefTank(night).apply { fewerFish = current.fewerFish }
                    tank = made
                    // Fish that a slow TV doesn't get are never there, instead of fading away at the start
                    made.step(0f)
                    painter = ReefPainter(context.assets, made, layerWidth()).apply { load { stopped } }
                    if (!stopped) Choreographer.getInstance().postFrameCallback(this)
                }
            }
        }

        /** The reef's pictures as sharp as this step can show them */
        private fun layerWidth() = if (current == ReefStep.FULL) ReefPainter.FULL_LAYER else 1408

        fun lighten(to: ReefStep) {
            handler.post {
                current = to
                tank?.fewerFish = to.fewerFish
            }
        }

        fun finish() {
            stopped = true
            handler.post {
                Choreographer.getInstance().removeFrameCallback(this)
                closeGl()
                thread.quit()
            }
            try {
                thread.join()
            } catch (_: InterruptedException) {
                Thread.currentThread().interrupt()
            }
        }

        override fun doFrame(now: Long) {
            if (stopped) return
            // About 30 pictures a second: fish swim slowly, so it looks as smooth as 60 and costs half
            if (last != 0L && now - last < FRAME_NANOS) {
                Choreographer.getInstance().postFrameCallback(this)
                return
            }
            trying {
                val seconds = if (last == 0L) 0f else (now - last) / 1_000_000_000f
                last = now
                tank?.step(min(seconds, .1f))
                EGL14.eglQuerySurface(display, target, EGL14.EGL_WIDTH, size, 0)
                EGL14.eglQuerySurface(display, target, EGL14.EGL_HEIGHT, size, 1)
                painter?.draw(size[0], size[1])
                check(EGL14.eglSwapBuffers(display, target)) { "eglSwapBuffers: ${EGL14.eglGetError()}" }
                if (!ready) {
                    ready = true
                    Timber.i("Fish tank: drawing at %dx%d, %s", size[0], size[1], current)
                    main.post(onReady)
                }
                if (pace.struggling(seconds)) {
                    val from = current
                    main.post { stepDown(from) }
                }
                Choreographer.getInstance().postFrameCallback(this)
            }
        }

        private inline fun trying(work: () -> Unit) {
            try {
                work()
            } catch (e: Throwable) {
                // Also out of memory: the screensaver must never take the app down
                closeGl()
                if (stopped) return
                stopped = true
                Timber.w(e, "Fish tank: this TV can't draw it")
                main.post(onFailed)
            }
        }

        private fun openGl() {
            display = EGL14.eglGetDisplay(EGL14.EGL_DEFAULT_DISPLAY)
            val version = IntArray(2)
            check(EGL14.eglInitialize(display, version, 0, version, 1)) { "eglInitialize: ${EGL14.eglGetError()}" }
            val config = checkNotNull(config(8) ?: config(5)) { "No picture format for the reef" }
            glContext =
                EGL14.eglCreateContext(
                    display,
                    config,
                    EGL14.EGL_NO_CONTEXT,
                    intArrayOf(EGL14.EGL_CONTEXT_CLIENT_VERSION, 2, EGL14.EGL_NONE),
                    0,
                )
            check(glContext != EGL14.EGL_NO_CONTEXT) { "eglCreateContext: ${EGL14.eglGetError()}" }
            target = EGL14.eglCreateWindowSurface(display, config, surface, intArrayOf(EGL14.EGL_NONE), 0)
            check(target != EGL14.EGL_NO_SURFACE) { "eglCreateWindowSurface: ${EGL14.eglGetError()}" }
            check(EGL14.eglMakeCurrent(display, target, target, glContext)) { "eglMakeCurrent: ${EGL14.eglGetError()}" }
        }

        private fun config(bits: Int): EGLConfig? {
            val wanted =
                intArrayOf(
                    EGL14.EGL_RENDERABLE_TYPE,
                    EGL14.EGL_OPENGL_ES2_BIT,
                    EGL14.EGL_SURFACE_TYPE,
                    EGL14.EGL_WINDOW_BIT,
                    EGL14.EGL_RED_SIZE,
                    bits,
                    EGL14.EGL_GREEN_SIZE,
                    bits,
                    EGL14.EGL_BLUE_SIZE,
                    bits,
                    EGL14.EGL_NONE,
                )
            val found = arrayOfNulls<EGLConfig>(32)
            val count = IntArray(1)
            EGL14.eglChooseConfig(display, wanted, 0, found, 0, found.size, count, 0)
            // Newer TVs list deeper formats first, which only cost more
            val red = IntArray(1)
            return found.take(count[0]).firstOrNull {
                EGL14.eglGetConfigAttrib(display, it, EGL14.EGL_RED_SIZE, red, 0) && red[0] == bits
            } ?: found.firstOrNull()
        }

        /** Hands everything back to the TV. Closing the context also frees every picture in it */
        private fun closeGl() {
            painter = null
            if (display == EGL14.EGL_NO_DISPLAY) return
            EGL14.eglMakeCurrent(display, EGL14.EGL_NO_SURFACE, EGL14.EGL_NO_SURFACE, EGL14.EGL_NO_CONTEXT)
            if (target != EGL14.EGL_NO_SURFACE) EGL14.eglDestroySurface(display, target)
            if (glContext != EGL14.EGL_NO_CONTEXT) EGL14.eglDestroyContext(display, glContext)
            EGL14.eglReleaseThread()
            display = EGL14.EGL_NO_DISPLAY
            target = EGL14.EGL_NO_SURFACE
            glContext = EGL14.EGL_NO_CONTEXT
        }
    }

    private companion object {
        /** A little under two pictures of a 60 Hz TV, so a tiny wobble in the clock doesn't skip one */
        const val FRAME_NANOS = 30_000_000L
    }
}
