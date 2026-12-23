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
 * It starts at the [ReefStep] this TV managed last time. A quick hidden test behind the black start screen
 * checks that, and it still steps down later when the TV can't keep up.
 */
class ReefView(
    context: Context,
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

    /** The hidden test found a lighter step that this TV can draw */
    private fun settle(to: ReefStep) {
        if (to.ordinal <= step.ordinal) return
        step = to
        ReefMemory.save(context, step)
        fit(width, height)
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
                    val frames = ReefFrame.load(context.assets.open("${ReefPictures.FOLDER}/people.bin"))
                    val moves = ReefMove.load(context.assets.open("${ReefPictures.FOLDER}/moves.bin"))
                    val made = ReefTank(frames, moves)
                    tank = made
                    painter =
                        ReefPainter(context.assets, made, current).apply {
                            use(current)
                            load { stopped }
                        }
                    if (!stopped) test()
                    if (!stopped) Choreographer.getInstance().postFrameCallback(this)
                }
            }
        }

        /** Draws a few hidden pictures at each step until this TV is quick enough */
        private fun test() {
            measure()
            val shape = size[1].toFloat() / max(1, size[0])
            val longest = max(size[0], size[1])
            while (!stopped) {
                val long = min(longest, current.longestSide)
                val w = if (shape <= 1f) long else (long / shape).roundToInt()
                val h = if (shape <= 1f) (long * shape).roundToInt() else long
                val took = painter?.trial(w, h) ?: return
                Timber.i("Fish tank: %s takes %.1f ms a picture", current, took)
                val lighter = current.lighter
                if (took <= FAST_ENOUGH_MS || lighter == null) break
                // Far too slow: don't lose time on the step in between
                current = (if (took > FAR_TOO_SLOW_MS) lighter.lighter else null) ?: lighter
                painter?.use(current)
            }
            val found = current
            main.post { settle(found) }
        }

        private fun measure() {
            EGL14.eglQuerySurface(display, target, EGL14.EGL_WIDTH, size, 0)
            EGL14.eglQuerySurface(display, target, EGL14.EGL_HEIGHT, size, 1)
        }

        fun lighten(to: ReefStep) {
            handler.post {
                current = to
                painter?.use(to)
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
                measure()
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
            val config =
                checkNotNull((if (current.smoothEdges) config(8, 4) else null) ?: config(8, 0) ?: config(5, 0)) {
                    "No picture format for the reef"
                }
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

        /** [smooth] = how many samples per dot for soft edges, 0 for none */
        private fun config(
            bits: Int,
            smooth: Int,
        ): EGLConfig? {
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
                    EGL14.EGL_DEPTH_SIZE,
                    16,
                    EGL14.EGL_SAMPLE_BUFFERS,
                    if (smooth > 0) 1 else 0,
                    EGL14.EGL_SAMPLES,
                    smooth,
                    EGL14.EGL_NONE,
                )
            val found = arrayOfNulls<EGLConfig>(32)
            val count = IntArray(1)
            EGL14.eglChooseConfig(display, wanted, 0, found, 0, found.size, count, 0)
            // Newer TVs list richer formats first, which only cost more
            val value = IntArray(1)

            fun EGLConfig?.has(
                what: Int,
                amount: Int,
            ) = EGL14.eglGetConfigAttrib(display, this, what, value, 0) && value[0] == amount
            return found.take(count[0]).firstOrNull { it.has(EGL14.EGL_RED_SIZE, bits) && it.has(EGL14.EGL_SAMPLES, smooth) }
                ?: if (smooth > 0) null else found.firstOrNull()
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

        /** A picture has to be done in 33 ms. The chip also works while we get the next one ready, so a little more is fine */
        const val FAST_ENOUGH_MS = 34f
        const val FAR_TOO_SLOW_MS = 75f
    }
}
