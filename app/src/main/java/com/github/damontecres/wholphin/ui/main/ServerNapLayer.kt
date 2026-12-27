package com.github.damontecres.wholphin.ui.main

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.window.DialogProperties
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.github.damontecres.wholphin.data.ServerRepository
import com.github.damontecres.wholphin.services.ServerNap
import com.github.damontecres.wholphin.services.SetupDestination
import com.github.damontecres.wholphin.services.SetupNavigationManager
import com.github.damontecres.wholphin.ui.setup.MiddleWords
import com.github.damontecres.wholphin.ui.setup.QuietButton
import com.github.damontecres.wholphin.ui.setup.QuietPage
import com.github.damontecres.wholphin.ui.theme.QuietLook
import com.github.damontecres.wholphin.ui.touch.Dialog
import com.github.damontecres.wholphin.ui.touch.rememberIsTv
import com.github.damontecres.wholphin.util.WholphinDispatchers
import com.github.damontecres.wholphin.util.launch
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.isActive
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import org.jellyfin.sdk.api.client.ApiClient
import org.jellyfin.sdk.api.client.extensions.systemApi
import timber.log.Timber
import javax.inject.Inject

@HiltViewModel
class ServerNapViewModel
    @Inject
    constructor(
        private val api: ApiClient,
        private val serverRepository: ServerRepository,
        private val setupNavigationManager: SetupNavigationManager,
    ) : ViewModel() {
        /** Hidden for a while after "Watch my downloads" */
        private val _hiddenUntil = MutableStateFlow(0L)
        val hiddenUntil: StateFlow<Long> = _hiddenUntil

        private var job: Job? = null

        /** Benflix: "Watch my downloads" was picked during this nap, so stay where they are when it's back */
        @Volatile
        private var watchingDownloads = false

        /** The page to pick a server is open: it says itself which ones don't answer, so nothing goes over it */
        val pickingServer: Boolean get() = setupNavigationManager.backStack.lastOrNull() == SetupDestination.ServerList

        /** Keeps checking while the server is down; when it's back, goes to Who's watching */
        fun watch() {
            if (job?.isActive == true) return
            watchingDownloads = false
            job =
                viewModelScope.launch {
                    while (isActive && ServerNap.down.value) {
                        withTimeoutOrNull(CHECK_EVERY_MS) { ServerNap.down.first { !it } }
                        if (ServerNap.down.value) checkNow()
                    }
                    backToProfiles()
                }
        }

        suspend fun checkNow() {
            try {
                // Nobody signed in yet (the app opened on Who's watching): there is no address in use to ask, so look
                // for the saved server. Without this the nap never ended until the app was closed (full check 1A)
                if (serverRepository.currentServer == null) {
                    if (serverRepository.savedServerAwake() != null) ServerNap.awake()
                    return
                }
                // Benflix: first look for the server at every known address (home Wi-Fi, Tower's name, the
                // internet name), so a phone that just came home isn't stuck retrying the internet address
                serverRepository.reconnect()
                withContext(WholphinDispatchers.IO) { api.systemApi.getPublicSystemInfo() }
            } catch (ex: CancellationException) {
                throw ex
            } catch (ex: Exception) {
                Timber.v("Server still napping")
            }
        }

        fun tryNow() {
            viewModelScope.launch { checkNow() }
        }

        fun hideForAWhile() {
            _hiddenUntil.value = System.currentTimeMillis() + HIDE_MS
            watchingDownloads = true
        }

        /** Tower stays off for longer, or this device belongs to another server now: pick or type another one */
        fun useAnother() = setupNavigationManager.navigateTo(SetupDestination.ServerList)

        private fun backToProfiles() {
            if (pickingServer) return
            // Benflix: don't pull someone out of a downloaded video when the server wakes up
            if (watchingDownloads) {
                watchingDownloads = false
                return
            }
            val server = serverRepository.current.value?.server ?: return
            setupNavigationManager.navigateTo(SetupDestination.UserList(server))
        }

        companion object {
            private const val CHECK_EVERY_MS = 15_000L
            private const val HIDE_MS = 10 * 60_000L
        }
    }

/**
 * Tower can't be reached (Ben 2026-12-27): one calm page instead of errors. It keeps checking and goes away by itself,
 * to Who's watching.
 */
@Composable
fun ServerNapLayer(viewModel: ServerNapViewModel = hiltViewModel()) {
    val down by ServerNap.down.collectAsState()
    val hiddenUntil by viewModel.hiddenUntil.collectAsState()
    var tick by remember { mutableIntStateOf(0) }
    LaunchedEffect(down) { if (down) viewModel.watch() }
    LaunchedEffect(hiddenUntil) {
        if (hiddenUntil > System.currentTimeMillis()) {
            delay(hiddenUntil - System.currentTimeMillis())
            tick++
        }
    }
    // tick changes when the "Watch my downloads" break is over, so this is checked again
    if (!down || viewModel.pickingServer || (tick >= 0 && System.currentTimeMillis() < hiddenUntil)) return
    val isTv = rememberIsTv()
    Dialog(
        onDismissRequest = {},
        properties =
            DialogProperties(
                dismissOnBackPress = false,
                dismissOnClickOutside = false,
                usePlatformDefaultWidth = false,
                decorFitsSystemWindows = false,
            ),
    ) {
        QuietPage(QuietLook.Night) {
            MiddleWords(
                headline = "Tower isn't answering",
                line = "It may be restarting. This page goes away by itself when it's back.",
            ) { first ->
                QuietButton("Try now", first, main = true, onClick = viewModel::tryNow)
                if (!isTv) QuietButton("Watch my downloads", onClick = viewModel::hideForAWhile)
                QuietButton("Use a different one", onClick = viewModel::useAnother)
            }
        }
    }
}
