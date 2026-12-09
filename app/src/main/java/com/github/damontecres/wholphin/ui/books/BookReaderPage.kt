package com.github.damontecres.wholphin.ui.books

import android.annotation.SuppressLint
import android.graphics.Color
import android.os.Handler
import android.os.Looper
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import android.view.View
import android.webkit.JavascriptInterface
import android.webkit.WebResourceRequest
import android.webkit.WebResourceResponse
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.ViewModel
import com.github.damontecres.wholphin.services.BenflixBooks
import com.github.damontecres.wholphin.services.BooksOffline
import com.github.damontecres.wholphin.services.NavigationManager
import com.github.damontecres.wholphin.services.PhoneBooks
import com.github.damontecres.wholphin.services.ScreensaverService
import com.github.damontecres.wholphin.ui.findActivity
import com.github.damontecres.wholphin.ui.nav.Destination
import com.github.damontecres.wholphin.ui.theme.BenflixColors
import com.github.damontecres.wholphin.ui.touch.rememberIsTv
import dagger.hilt.android.lifecycle.HiltViewModel
import timber.log.Timber
import javax.inject.Inject

@HiltViewModel
class BookReaderViewModel
    @Inject
    constructor(
        val books: BenflixBooks,
        val navigationManager: NavigationManager,
        val screensaver: ScreensaverService,
        val offline: BooksOffline,
        val phoneBooks: PhoneBooks,
    ) : ViewModel()

/**
 * The ebook reader (approved design): the same reader page the browser version uses, from Tower's helper,
 * in a web view. Paged, two columns on TV, Dark by default, Aa settings, Contents, a "What next?" card at
 * the end. The TV screensaver comes on after 15 minutes without a page turn.
 */
@SuppressLint("SetJavaScriptEnabled")
@Composable
fun BookReaderPage(
    id: String,
    chapter: Int?,
    modifier: Modifier = Modifier,
    viewModel: BookReaderViewModel = hiltViewModel(),
    /** Shown over another page (Downloads): closing comes back there */
    onClose: (() -> Unit)? = null,
) {
    val closeReader = { if (onClose != null) onClose() else viewModel.navigationManager.goBack() }
    val isTv = rememberIsTv()
    // A book on this phone opens from the app itself (no Tower); Tower books as before
    val onPhone = PhoneBooks.isPhoneBook(id)
    val url =
        remember(id, chapter) { if (onPhone) viewModel.phoneBooks.readerUrl(id, isTv) else viewModel.books.readerUrl(id, isTv, chapter) }
    val holder = remember { arrayOfNulls<WebView>(1) }
    val main = remember { Handler(Looper.getMainLooper()) }
    // Read aloud (Ben 2026-11-21): the device's own voice. The reader only shows the button when there is one.
    val context = LocalContext.current
    val voiceReady = remember { booleanArrayOf(false) }
    val voice =
        remember {
            try {
                TextToSpeech(context.applicationContext) { status -> voiceReady[0] = status == TextToSpeech.SUCCESS }
            } catch (ex: Exception) {
                Timber.w(ex, "No voice on this device")
                null
            }
        }
    DisposableEffect(voice) {
        voice?.setOnUtteranceProgressListener(
            object : UtteranceProgressListener() {
                override fun onStart(utteranceId: String?) = Unit

                override fun onDone(utteranceId: String?) {
                    main.post { holder[0]?.evaluateJavascript("window.readerSpoke && readerSpoke()", null) }
                }

                @Deprecated("Deprecated in Java")
                override fun onError(utteranceId: String?) {
                    main.post { holder[0]?.evaluateJavascript("window.readerStopAloud && readerStopAloud()", null) }
                }
            },
        )
        onDispose {
            try {
                voice?.stop()
                voice?.shutdown()
            } catch (ex: Exception) {
                Timber.w(ex, "Voice shutdown")
            }
        }
    }
    // Reading is not "doing nothing": the normal screensaver waits, the reader asks for it after 15 minutes
    DisposableEffect(Unit) {
        viewModel.screensaver.keepScreenOn(true)
        onDispose {
            holder[0]?.evaluateJavascript("window.readerSave && readerSave()", null)
            viewModel.screensaver.keepScreenOn(false)
        }
    }
    // Full screen (Aa > "Hide the phone's top bar", on by default): the clock and battery bar hide while reading
    val activity = remember(context) { context.findActivity() }
    val showBars = {
        activity?.window?.let { w -> WindowCompat.getInsetsController(w, w.decorView).show(WindowInsetsCompat.Type.systemBars()) }
        Unit
    }
    DisposableEffect(activity) { onDispose { showBars() } }
    BackHandler {
        val web = holder[0]
        if (web == null) {
            closeReader()
        } else {
            // The reader closes its own panel or bar first; with nothing open it saves your place and closes
            web.evaluateJavascript("window.readerBack ? readerBack() : false") { answer ->
                if (answer != "true") {
                    web.evaluateJavascript("window.readerClose ? readerClose() : BenflixApp.close()", null)
                }
            }
        }
    }
    // Aa > "Volume buttons turn pages" (phones, on to start with): the reader says when it wants them
    val volumePages = remember { booleanArrayOf(false) }
    AndroidView(
        factory = { ctx ->
            object : WebView(ctx) {
                override fun dispatchKeyEvent(event: android.view.KeyEvent): Boolean {
                    val code = event.keyCode
                    val vol = code == android.view.KeyEvent.KEYCODE_VOLUME_DOWN || code == android.view.KeyEvent.KEYCODE_VOLUME_UP
                    if (vol && volumePages[0] && !isTv) {
                        if (event.action == android.view.KeyEvent.ACTION_DOWN) {
                            val js = if (code == android.view.KeyEvent.KEYCODE_VOLUME_DOWN) "readerNext" else "readerPrev"
                            evaluateJavascript("window.$js && $js()", null)
                        }
                        return true
                    }
                    return super.dispatchKeyEvent(event)
                }
            }.apply {
                setBackgroundColor(Color.parseColor("#121318"))
                settings.javaScriptEnabled = true
                settings.domStorageEnabled = true
                settings.mediaPlaybackRequiresUserGesture = true
                isFocusable = true
                isFocusableInTouchMode = true
                // Batch list 3 J1: a book saved on the phone opens from the phone's copy (works with no internet)
                webViewClient =
                    object : WebViewClient() {
                        override fun shouldInterceptRequest(
                            view: WebView?,
                            request: WebResourceRequest?,
                        ): WebResourceResponse? {
                            val r = request ?: return null
                            if (onPhone) return viewModel.phoneBooks.answer(r.url.toString())
                            return viewModel.offline.answer(id, r.url.toString(), r.method, r.requestHeaders.orEmpty())
                        }
                    }
                addJavascriptInterface(
                    object {
                        @JavascriptInterface
                        fun close() {
                            main.post { closeReader() }
                        }

                        @JavascriptInterface
                        fun idle() {
                            main.post { viewModel.screensaver.start() }
                        }

                        @JavascriptInterface
                        fun awake() {
                            main.post { viewModel.screensaver.keepScreenOn(true) }
                        }

                        @JavascriptInterface
                        fun canSpeak(): Boolean = voice != null && voiceReady[0]

                        @JavascriptInterface
                        fun speak(text: String) {
                            val result =
                                try {
                                    voice?.speak(text, TextToSpeech.QUEUE_FLUSH, null, "glowfin-reader") ?: TextToSpeech.ERROR
                                } catch (ex: Exception) {
                                    TextToSpeech.ERROR
                                }
                            if (result != TextToSpeech.SUCCESS) {
                                main.post { holder[0]?.evaluateJavascript("window.readerStopAloud && readerStopAloud()", null) }
                            }
                        }

                        @JavascriptInterface
                        fun stopSpeaking() {
                            try {
                                voice?.stop()
                            } catch (ex: Exception) {
                                Timber.w(ex, "Voice stop")
                            }
                        }

                        /** Your place: on Tower when it answers, otherwise kept on the phone and sent later */
                        @JavascriptInterface
                        fun savePlace(
                            bookId: String,
                            json: String,
                        ) {
                            if (PhoneBooks.isPhoneBook(
                                    bookId,
                                )
                            ) {
                                viewModel.phoneBooks.savePlace(bookId, json)
                            } else {
                                viewModel.offline.savePlaceSoon(bookId, json)
                            }
                        }

                        /** A book on this phone: the reader's questions, answered here (highlights, place, chapters) */
                        @JavascriptInterface
                        fun localApi(
                            method: String,
                            path: String,
                            body: String,
                        ): String = if (onPhone) viewModel.phoneBooks.localApi(method, path, body) else """{"error":"That needs Tower."}"""

                        /** Aa > full screen: hides or shows the phone's top and bottom bars */
                        @JavascriptInterface
                        fun immersive(on: Boolean) {
                            main.post {
                                val w = activity?.window ?: return@post
                                val c = WindowCompat.getInsetsController(w, w.decorView)
                                if (on) {
                                    c.systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
                                    c.hide(WindowInsetsCompat.Type.systemBars())
                                } else {
                                    c.show(WindowInsetsCompat.Type.systemBars())
                                }
                            }
                        }

                        /** Aa > "Volume buttons turn pages" */
                        @JavascriptInterface
                        fun volumeKeys(on: Boolean) {
                            volumePages[0] = on
                        }

                        /** No page turn for a while: the phone's own screen timeout may turn the screen off */
                        @JavascriptInterface
                        fun letSleep() {
                            main.post { viewModel.screensaver.keepScreenOn(false) }
                        }

                        /** The look picked in Aa, so PDFs in the page reader follow it */
                        @JavascriptInterface
                        fun setLook(look: String) {
                            ReaderLook.set(context, look)
                        }

                        @JavascriptInterface
                        fun openTitle(id: String) {
                            main.post { viewModel.navigationManager.navigateTo(Destination.BookTitle(id)) }
                        }
                    },
                    "BenflixApp",
                )
                setLayerType(View.LAYER_TYPE_HARDWARE, null)
                loadUrl(url)
                post { requestFocus() }
                holder[0] = this
                Timber.d("Book reader open")
            }
        },
        onRelease = {
            holder[0] = null
            it.destroy()
        },
        modifier = modifier.fillMaxSize().background(BenflixColors.Tray),
    )
}
