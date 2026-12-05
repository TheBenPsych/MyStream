package com.github.damontecres.wholphin.ui.nav

import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusDirection
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type

/**
 * THE tab bar rule (Ben 2026-12-04: "we need a permanent fix" for getting stuck on tabs and small sub-tab buttons
 * like Requests' Search line).
 *
 * Why the remote got stuck: on TV most pages draw their art and rows from the very top of the screen, up behind
 * the tabs, and lay the tabs over them. Android's own "what is below me?" guess only looks at things that start
 * below the button you're on. A page whose box starts at the top of the screen (behind the tabs) is never "below"
 * the tabs, so the guess skipped the whole page and Down did nothing. Every page that put its tabs over its art
 * could hit this, which is why it kept coming back in new places.
 *
 * The rule: every line of a tab bar (the tabs, and a smaller line under them like Search / Filters) names where
 * Down goes, with [tabLineDown]. The last line points at the page under it (its first row, or the row you were
 * on). Lines above it point at the line below. If that place can't take the remote (still loading, empty),
 * Android's own guess runs as before, so this can only ever add a way down, never take one away.
 * Up from the page needs nothing: the tabs sit above the page's rows, so Android's guess always finds them.
 *
 * The tab bar robot (TabBarDownRobotTest) presses Down and Up on every tab and sub-tab of every tab bar at the TV's
 * size and fails the build if one gets stuck, and TabBarRuleTest fails the build if a new tab bar forgets this rule.
 */
fun Modifier.tabLineDown(down: FocusRequester?): Modifier =
    if (down == null) {
        this
    } else {
        onPreviewKeyEvent { event ->
            event.type == KeyEventType.KeyDown && event.key == Key.DirectionDown && down.takeFocus()
        }
    }

/** The same rule when the place can change while the page is open (like the header's Down, which a page can name) */
fun Modifier.tabLineDown(down: () -> FocusRequester?): Modifier =
    onPreviewKeyEvent { event ->
        event.type == KeyEventType.KeyDown && event.key == Key.DirectionDown && down()?.takeFocus() == true
    }

/** Moves the remote onto [this]; false (never a crash) when it isn't on screen or can't take it */
fun FocusRequester.takeFocus(): Boolean =
    try {
        requestFocus(FocusDirection.Enter)
    } catch (_: IllegalStateException) {
        false
    }
