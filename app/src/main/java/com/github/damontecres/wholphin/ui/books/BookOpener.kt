package com.github.damontecres.wholphin.ui.books

import android.util.LruCache
import com.github.damontecres.wholphin.services.AudiobookService
import com.github.damontecres.wholphin.services.BenflixBooks
import com.github.damontecres.wholphin.services.BookLeaf
import com.github.damontecres.wholphin.services.BookPage
import com.github.damontecres.wholphin.services.BookTile
import com.github.damontecres.wholphin.services.NavigationManager
import com.github.damontecres.wholphin.ui.nav.Destination
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.withTimeoutOrNull
import timber.log.Timber
import javax.inject.Inject
import javax.inject.Singleton

/** Opens a book at your spot, to read or to listen to, and knows the page it is open on */
@Singleton
class BookOpener
    @Inject
    constructor(
        private val books: BenflixBooks,
        private val audiobooks: AudiobookService,
        private val navigationManager: NavigationManager,
    ) {
        private val leaves = LruCache<String, BookLeaf>(LEAVES)

        /** The page [tile] is open on. Without one (or without Tower) the words on its back, or its name. */
        suspend fun leaf(tile: BookTile): BookLeaf {
            if (tile.ask || tile.notHere) return onTheBack(tile)
            val key = leafKey(tile)
            leaves.get(key)?.let { return it }
            val found =
                try {
                    withTimeoutOrNull(LEAF_WAIT_MS) { books.leaf(tile.id) }
                } catch (ex: CancellationException) {
                    throw ex
                } catch (ex: Exception) {
                    Timber.d(ex, "The page a book is open on")
                    null
                } ?: return onTheBack(tile)
            val leaf = if (found.kind == "about" && found.text.isBlank()) onTheBack(tile) else found
            leaves.put(key, leaf)
            return leaf
        }

        private fun onTheBack(tile: BookTile): BookLeaf =
            if (tile.about.isBlank()) {
                BookLeaf(kind = "about", head = "", title = tile.name, read = tile.author)
            } else {
                BookLeaf(kind = "about", head = "On the back", text = tile.about)
            }

        /** Reads (or keeps reading) or listens to [p] */
        suspend fun start(p: BookPage) {
            val t = p.tile
            when {
                t.isManga -> p.next?.let { navigationManager.navigateTo(Destination.PageReader(it)) }
                t.isAudio -> listen(p, null)
                p.file == ".pdf" -> navigationManager.navigateTo(Destination.PageReader(t.id, book = true))
                else -> navigationManager.navigateTo(Destination.BookReader(t.id))
            }
        }

        suspend fun listen(
            p: BookPage,
            chapter: Int?,
        ) {
            audiobooks.play(p, chapter)
            navigationManager.navigateTo(Destination.AudiobookPlayer)
        }

        /** The same book the other way: the audiobook of this ebook, or the other way round */
        suspend fun other(
            p: BookPage,
            fromHere: Boolean,
        ) {
            val other = p.otherId ?: return
            // Idea Box 29: Listen from here / Read from here carries this book's place over first
            if (fromHere) books.handoff(p.tile.id)
            start(books.title(other))
        }

        /** OK on a book you are in: straight to your spot. A file Glowfin can't open shows the book's page. */
        suspend fun openNow(tile: BookTile) {
            if (!tile.readable && !tile.isAudio) return openPage(tile)
            start(books.title(tile.id))
        }

        /** Hold OK on it: the other way of the book from the same spot, or its page when there is only one way */
        suspend fun openOtherWay(tile: BookTile) {
            if (tile.linked == null) return openPage(tile)
            val p = books.title(tile.id)
            if (p.otherId == null) openPage(tile) else other(p, fromHere = p.handoff != null)
        }

        fun openPage(tile: BookTile) {
            navigationManager.navigateTo(
                if (tile.ask) Destination.BookAbout(tile.id, tile.name, tile.author) else Destination.BookTitle(tile.id),
            )
        }

        private companion object {
            const val LEAVES = 60

            /** A slow Tower doesn't keep the page of the book before this one up for longer */
            const val LEAF_WAIT_MS = 4_000L
        }
    }

/** Another page once you have read on */
internal fun leafKey(tile: BookTile): String = "${tile.id} ${tile.progress} ${tile.lastAt} ${tile.where}"
