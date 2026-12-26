package com.github.damontecres.wholphin.util

import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import kotlinx.coroutines.CoroutineExceptionHandler
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.job
import kotlin.coroutines.CoroutineContext
import kotlin.coroutines.EmptyCoroutineContext
import kotlinx.coroutines.launch as plainLaunch

/*
 * Glowfin (stability, Ben 2026-12-26): one unexpected answer from Tower in a background job closed the whole app,
 * unless that job happened to carry an [ExceptionHandler]. More than a hundred didn't. These stand in for Kotlin's
 * own launch and Compose's own rememberCoroutineScope: the job that failed stops, and the app stays open.
 *
 * Use these everywhere instead of kotlinx.coroutines.launch (SafeLaunchTest checks it). What went wrong is still
 * known: [ExceptionHandler] writes it down and tells Tower.
 */

/** Starts a job that can fail without closing the app. A handler that was already chosen is kept. */
fun CoroutineScope.launch(
    context: CoroutineContext = EmptyCoroutineContext,
    start: CoroutineStart = CoroutineStart.DEFAULT,
    block: suspend CoroutineScope.() -> Unit,
): Job {
    val handled = context[CoroutineExceptionHandler] != null || coroutineContext[CoroutineExceptionHandler] != null
    return plainLaunch(if (handled) context else context + ExceptionHandler(), start, block)
}

/**
 * A page's scope for button presses. In Compose's own one, a single failed press ends the scope and the screen's own
 * drawing with it, handler or not. Here each press stands alone.
 */
@Composable
fun rememberCoroutineScope(): CoroutineScope {
    val page = androidx.compose.runtime.rememberCoroutineScope()
    return remember(page) { standAlone(page) }
}

/** The same scope, ending together with [scope], but where one failed job leaves the others and [scope] alone */
internal fun standAlone(scope: CoroutineScope): CoroutineScope =
    CoroutineScope(scope.coroutineContext + SupervisorJob(scope.coroutineContext.job))
