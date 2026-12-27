package com.github.damontecres.wholphin.ui.books

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.github.damontecres.wholphin.services.BenflixBooks
import com.github.damontecres.wholphin.services.BookFound
import com.github.damontecres.wholphin.services.BookGroup
import com.github.damontecres.wholphin.services.BookLibrary
import com.github.damontecres.wholphin.services.BookTile
import com.github.damontecres.wholphin.services.BooksHome
import com.github.damontecres.wholphin.services.KidsMode
import com.github.damontecres.wholphin.services.NavigationManager
import com.github.damontecres.wholphin.ui.launchIO
import com.github.damontecres.wholphin.util.launch
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.async
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.update
import timber.log.Timber
import javax.inject.Inject

/** The words along the top of Books, the same on TV, phones and the browser */
enum class BooksPlace(
    val label: String,
    /** Only a Kids profile still has a tab for each kind of book */
    val onPage: Boolean = true,
    val onKids: Boolean = true,
) {
    HOME("Your books"),
    FIND("Find a book", onKids = false),
    BOOKS("Books", onPage = false),
    AUDIOBOOKS("Audiobooks", onPage = false),
    SERIES("Series"),

    /** Never on Kids */
    MANGA("Manga", onKids = false),

    /** New UI 4: called My List like on every page (the books you marked Want to read) */
    WANT("My List"),
    ;

    /** The book kind a section page shows (null = not a one-kind page) */
    val kind: String?
        get() =
            when (this) {
                BOOKS -> "book"
                AUDIOBOOKS -> "audiobook"
                MANGA -> "manga"
                else -> null
            }
}

/** The chips at the top of a section page */
enum class BookFilter(
    val label: String,
    /** The same in a book's own words */
    val status: String = "",
) {
    ALL("All"),
    NOT("Not started", "not"),
    READING("In progress", "reading"),
    DONE("Finished", "done"),
}

enum class BookSort(
    val label: String,
) {
    ADDED("Recently added"),
    NAME("A to Z"),
    AUTHOR("Author"),
    READ("Last read"),
}

data class BooksState(
    val loaded: Boolean = false,
    val home: BooksHome? = null,
    val library: BookLibrary? = null,
    val series: List<BookGroup>? = null,
    val problem: String? = null,
    /** Tower didn't give the book list or the series, so their tabs offer Try again (they said Loading for good) */
    val missed: Boolean = false,
)

/** The Books page: For you's rows, every book (for the tabs) and the series. Loads once, refreshes on return. */
@HiltViewModel
class BooksViewModel
    @Inject
    constructor(
        val books: BenflixBooks,
        private val serverRepository: com.github.damontecres.wholphin.data.ServerRepository,
        val navigationManager: NavigationManager,
        private val diskCache: com.github.damontecres.wholphin.services.DiskCache,
        val phoneBooks: com.github.damontecres.wholphin.services.PhoneBooks,
        val opener: BookOpener,
    ) : ViewModel() {
        private val _state = MutableStateFlow(BooksState())
        val state: StateFlow<BooksState> = _state

        /** Kept here (not in the page) so Back from a book lands on the same section, chip and card */
        val place = MutableStateFlow(BooksPlace.HOME)
        val filter = MutableStateFlow(BookFilter.ALL)
        val sort = MutableStateFlow(BookSort.ADDED)

        /** The group (a series or an author) open on the Series / Authors page, if any */
        val group = MutableStateFlow<BookGroup?>(null)
        var lastKey: String? = null

        /** The series that was open a moment ago: the remote goes back to it */
        var leftSeries: String? = null

        /** A series was opened just now with the remote, so its page lands on the book you are at */
        var enteredSeries = false

        /** Find a book: the word it is on (null = everything) */
        val word = MutableStateFlow<String?>(null)

        /** What came of asking for a book, or why one didn't open */
        val note = MutableStateFlow<String?>(null)

        /** OK on a book you are in: the book itself, at your spot */
        fun openNow(tile: BookTile) = saying { opener.openNow(tile) }

        fun openOtherWay(tile: BookTile) = saying { opener.openOtherWay(tile) }

        /** Hold OK on a book that isn't on Glowfin: asks for it, to read and to listen to */
        fun ask(tile: BookTile) {
            if (tile.asked.isNotBlank()) return opener.openPage(tile)
            viewModelScope.launchIO {
                note.value =
                    try {
                        val found = BookFound(tile.id, tile.name, tile.author, tile.year, tile.cover, null, null, null, null)
                        "${tile.name}: " + books.ask(found, listOf("ebook", "audiobook"))
                    } catch (ex: CancellationException) {
                        throw ex
                    } catch (ex: Exception) {
                        ex.message ?: "Couldn't ask for it."
                    }
                loadAll()
            }
        }

        private fun saying(block: suspend () -> Unit) {
            viewModelScope.launchIO {
                try {
                    block()
                } catch (ex: CancellationException) {
                    throw ex
                } catch (ex: Exception) {
                    Timber.w(ex, "Opening a book")
                    note.value = "Couldn't open it. Tower may be busy."
                }
            }
        }

        private var loadedAt = 0L

        val isKids: Boolean get() = KidsMode.isActive

        private fun memoryKey() = serverRepository.currentUser?.id?.let { "$it-${KidsMode.level}" }

        fun start() {
            // Benflix speed: last time's Books page shows at once (this run of the app) while it refreshes
            if (!_state.value.loaded) {
                memoryKey()?.let { memory[it] }?.let { (at, saved) ->
                    _state.value = saved
                    if (System.currentTimeMillis() - at < RELOAD_MS) loadedAt = at
                }
            }
            if (_state.value.loaded && System.currentTimeMillis() - loadedAt < RELOAD_MS) {
                // Places change as soon as you read, so what says where you are is always looked at again
                viewModelScope.launchIO { if (isKids) loadHome() else loadAll() }
                return
            }
            viewModelScope.launchIO {
                if (!_state.value.loaded) showSaved()
                loadAll()
            }
        }

        private fun diskKey() = memoryKey()?.let { "books-open-$it" }

        /** Speed batch 7 (G4): after a restart, last time's Books Home from disk shows while Tower is asked again */
        private fun showSaved() {
            val key = diskKey() ?: return
            val saved = diskCache.read(key, kotlinx.serialization.serializer<String>(), SAVED_MAX_AGE_MS) ?: return
            val home =
                try {
                    books.homeOf(org.json.JSONObject(saved))
                } catch (ex: Exception) {
                    Timber.w(ex, "Books: saved Home was unreadable")
                    return
                }
            _state.update { if (it.loaded) it else it.copy(home = home, loaded = true) }
        }

        private suspend fun freshHome(): BooksHome {
            val j = books.homeJson()
            val home = books.homeOf(j)
            diskKey()?.let { diskCache.write(it, kotlinx.serialization.serializer<String>(), j.toString()) }
            return home
        }

        fun retry() {
            loadedAt = 0L
            _state.value = BooksState()
            start()
        }

        private suspend fun loadHome() {
            safe { freshHome() }?.let { h -> _state.update { it.copy(home = h) } }
            memoryKey()?.let { key -> memory[key]?.let { (at, _) -> memory[key] = at to _state.value } }
        }

        private suspend fun loadAll(): Unit =
            kotlinx.coroutines.coroutineScope {
                // Benflix speed: every book, series and author are asked for at the same time as Home's rows,
                // and the page opens as soon as Home's rows are in (it used to wait for the whole library too)
                val lib = async { safe { books.library() } }
                val series = async { safe { books.series() } }
                val home =
                    try {
                        freshHome()
                    } catch (ex: CancellationException) {
                        throw ex
                    } catch (ex: Exception) {
                        Timber.w(ex, "Books: couldn't load home")
                        lib.cancel()
                        series.cancel()
                        // Last time's page stays up if there is one
                        _state.update {
                            if (it.home != null) {
                                it.copy(loaded = true, missed = true)
                            } else {
                                it.copy(loaded = true, problem = ex.message ?: "Couldn't reach Tower")
                            }
                        }
                        return@coroutineScope
                    }
                _state.update { it.copy(home = home, problem = null, loaded = true) }
                loadedAt = System.currentTimeMillis()
                val l = lib.await()
                _state.update { it.copy(library = l ?: it.library) }
                val s = series.await()
                _state.update { it.copy(series = s ?: it.series, missed = l == null || s == null) }
                val key = memoryKey() ?: return@coroutineScope
                memory[key] = System.currentTimeMillis() to _state.value
            }

        /** The books a section page shows, with its chip and sort */
        fun sectionTiles(
            lib: BookLibrary,
            p: BooksPlace,
            f: BookFilter,
            s: BookSort,
        ): List<BookTile> {
            val base =
                when (p) {
                    BooksPlace.WANT -> lib.titles.filter { it.want } + lib.asked
                    else -> p.kind?.let { k -> lib.titles.filter { it.kind == k } } ?: lib.titles
                }
            return sorted(base.filter { f == BookFilter.ALL || it.status == f.status }, s)
        }

        fun sorted(
            chipped: List<BookTile>,
            s: BookSort,
        ): List<BookTile> =
            when (s) {
                BookSort.ADDED -> {
                    chipped.sortedByDescending { it.added }
                }

                BookSort.NAME -> {
                    chipped.sortedBy { sortName(it.name) }
                }

                BookSort.AUTHOR -> {
                    chipped.sortedWith(
                        compareBy({ sortName(it.author) }, { it.series.lowercase() }, { it.seriesIndex ?: 0.0 }),
                    )
                }

                BookSort.READ -> {
                    chipped.sortedByDescending { it.lastAt }
                }
            }

        /** Books on this phone: EPUBs in the reader, PDFs in the page reader */
        fun openPhoneBook(b: com.github.damontecres.wholphin.services.PhoneBook) {
            navigationManager.navigateTo(
                if (b.isPdf) {
                    com.github.damontecres.wholphin.ui.nav.Destination
                        .PageReader(b.id, book = true)
                } else {
                    com.github.damontecres.wholphin.ui.nav.Destination
                        .BookReader(b.id)
                },
            )
        }

        /** A file picked with "Open a book from this phone": kept on the phone, then opened */
        fun importAndOpen(uri: android.net.Uri) {
            viewModelScope.launch {
                val b = phoneBooks.import(uri)
                if (b == null) {
                    com.github.damontecres.wholphin.ui.components.BenflixNotices
                        .pill("Glowfin can open EPUB and PDF books. That file isn't one it can read.")
                } else {
                    openPhoneBook(b)
                }
            }
        }

        fun open(tile: BookTile) {
            if (tile.ask) {
                opener.openPage(tile)
                return
            }
            // A book you asked for that isn't on Tower yet: Requests > Books, where its progress is
            if (tile.notHere) {
                com.github.damontecres.wholphin.ui.discover.RequestsJump.books = true
                navigationManager.navigateTo(com.github.damontecres.wholphin.ui.nav.Destination.Requests)
                return
            }
            lastKey = tile.id
            navigationManager.navigateTo(
                com.github.damontecres.wholphin.ui.nav.Destination
                    .BookTitle(tile.id),
            )
        }

        private suspend fun <T> safe(block: suspend () -> T): T? =
            try {
                block()
            } catch (ex: CancellationException) {
                throw ex
            } catch (ex: Exception) {
                Timber.w(ex, "Books")
                null
            }

        companion object {
            private const val RELOAD_MS = 5 * 60_000L
            private const val SAVED_MAX_AGE_MS = 7L * 24 * 60 * 60 * 1000

            /** Each profile's Books page in memory for this run of the app, with when it was loaded */
            private val memory = java.util.concurrent.ConcurrentHashMap<String, Pair<Long, BooksState>>()
        }
    }

/** "The Hobbit" sorts under H */
fun sortName(name: String): String =
    name
        .lowercase()
        .removePrefix("the ")
        .removePrefix("a ")
        .removePrefix("an ")
