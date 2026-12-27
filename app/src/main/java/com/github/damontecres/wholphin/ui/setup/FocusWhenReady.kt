package com.github.damontecres.wholphin.ui.setup

import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.focus.FocusRequester
import com.github.damontecres.wholphin.ui.tryRequestFocus
import kotlinx.coroutines.delay

/**
 * Focus a button that may not be on screen yet (for example inside a pop-up that is still opening).
 * Tries for about half a second, so the first OK press on the remote presses the button instead of only selecting it.
 * A button only hears that it has the remote once it has been drawn: asked for earlier, it gets it but never lights up.
 */
suspend fun FocusRequester.requestFocusWhenReady() {
    withFrameNanos { }
    repeat(10) {
        if (tryRequestFocus()) return
        delay(50)
    }
}
