package com.github.damontecres.wholphin.services

import androidx.navigation3.runtime.NavBackStack
import com.github.damontecres.wholphin.ui.nav.Destination
import com.github.damontecres.wholphin.ui.nav.ReturnSpot
import com.github.damontecres.wholphin.ui.nav.TitleTrail
import org.acra.ACRA
import timber.log.Timber
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Manages navigating between pages and manages the app's back stack
 */
@Singleton
class NavigationManager
    @Inject
    constructor() {
        var backStack: MutableList<Destination> = NavBackStack(Destination.Home())

        /**
         * Go to the specified [com.github.damontecres.wholphin.ui.nav.Destination]
         */
        fun navigateTo(destination: Destination) {
            // Back to this page later puts the remote on the card that was opened
            ReturnSpot.leaving(backStack.lastOrNull(), backStack.lastIndex, destination)
            backStack.add(destination)
            TitleTrail.opening(this, backStack.lastIndex)
            log()
        }

        /**
         * Easier to use 25 (Ben 2026-12-26): Next on a title page swaps it for the next title in the row. Back then puts
         * the remote on [card], the title you stopped at.
         */
        fun swapTop(
            destination: Destination,
            card: String,
        ) {
            synchronized(this) {
                val top = backStack.lastIndex
                if (top < 1) return
                ReturnSpot.moved(backStack[top - 1], top - 1, card)
                backStack[top] = destination
            }
            log()
        }

        /** Light Trails: a word at the top swaps the page for the one it names, so Back never walks through them */
        fun replaceTop(destination: Destination) {
            synchronized(this) {
                if (backStack.size > 1) backStack[backStack.lastIndex] = destination else backStack.add(destination)
            }
            log()
        }

        /**
         * Go to the specified [Destination], but reset the back stack to Home first
         */
        fun navigateToFromDrawer(destination: Destination) {
            goToHome()
            backStack.add(destination)
            log()
        }

        /**
         * Go to the previous page
         */
        fun goBack() {
            synchronized(this) {
                if (backStack.size > 1) {
                    backStack.removeLastOrNull()
                    ReturnSpot.backTo(backStack.lastOrNull(), backStack.lastIndex)
                }
            }
            log()
        }

        /** Benflix "where am I" line: back to the page at [index] in the back stack */
        fun goBackTo(index: Int) {
            synchronized(this) {
                while (backStack.size > index + 1 && backStack.size > 1) {
                    backStack.removeLastOrNull()
                }
            }
            log()
        }

        /**
         * Go all the way back to the home page
         */
        fun goToHome() {
            ReturnSpot.forget()
            TitleTrail.forget()
            while (backStack.size > 1) {
                backStack.removeLastOrNull()
            }
            if (backStack[0] !is Destination.Home) {
                backStack[0] = Destination.Home()
            }
            log()
        }

        /**
         * Go all the way back to the home page, and reload it from scratch
         */
        fun reloadHome() {
            goToHome()
            val id = (backStack[0] as Destination.Home).id + 1
            backStack[0] = Destination.Home(id)
            log()
        }

        /**
         * Resets the backstack to the specified destination
         */
        fun replace(destination: Destination) {
            ReturnSpot.forget()
            while (backStack.size > 1) {
                backStack.removeLastOrNull()
            }
            if (backStack.isEmpty()) {
                backStack.add(0, destination)
            } else {
                backStack[0] = destination
            }
            log()
        }

        /**
         * Benflix: swap the page right under [top] (when it's still on the back stack) for what
         * [change] returns, e.g. so the show page under the player shows the episode on now.
         * Nothing happens when [change] returns null or the same page.
         */
        fun replaceBelow(
            top: Destination,
            change: (Destination) -> Destination?,
        ) {
            synchronized(this) {
                val topIndex = backStack.lastIndexOf(top)
                if (topIndex < 1) return
                val below = backStack[topIndex - 1]
                val replacement = change(below) ?: return
                if (replacement == below) return
                Timber.i("Page under the player now: %s", replacement)
                backStack[topIndex - 1] = replacement
            }
        }

        private fun log() {
            val dest = backStack.lastOrNull().toString()
            Timber.i("Current Destination: %s", dest)
            ACRA.errorReporter.putCustomData("destination", dest)
        }
    }
