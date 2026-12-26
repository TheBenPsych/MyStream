package com.github.damontecres.wholphin.services

import android.content.Context
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import android.net.NetworkRequest
import android.net.Uri
import android.webkit.WebResourceResponse
import com.github.damontecres.wholphin.data.ServerRepository
import com.github.damontecres.wholphin.util.WholphinDispatchers
import com.github.damontecres.wholphin.util.launch
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONArray
import org.json.JSONObject
import timber.log.Timber
import java.io.ByteArrayInputStream
import java.io.File
import java.util.concurrent.TimeUnit
import java.util.zip.ZipFile
import javax.inject.Inject
import javax.inject.Singleton

/** One audiobook or ebook saved on this phone (or still coming down) */
data class BookSaved(
    val id: String,
    /** "audiobook" or "book" (EPUB) */
    val kind: String,
    val name: String,
    val author: String,
    val userId: String,
    /** Audiobooks: how many files; ebooks: 1 */
    val files: Int,
    /** How many of them are on the phone so far */
    val got: Int,
    val failed: Boolean = false,
) {
    val done: Boolean get() = files > 0 && got >= files
    val isAudio: Boolean get() = kind == "audiobook"
}

/**
 * Batch list 3 J1 (Ben 2026-12-04): audiobooks and ebooks saved on the phone, so they work with no internet.
 * Audiobook files play from the phone; ebooks open in the same reader, which this class answers from the phone
 * (the reader page, the book and its pages). Your place is saved on Tower when it can be, and otherwise kept
 * here and sent the moment the phone is back online. Books come down one at a time; anything unfinished carries
 * on the next time the app opens. Kept in the app's own folder (gone when the app is removed).
 */
@Singleton
class BooksOffline
    @Inject
    constructor(
        @param:ApplicationContext private val context: Context,
        private val books: BenflixBooks,
        private val serverRepository: ServerRepository,
    ) {
        private val dir = File(context.filesDir, "books")
        private val webDir = File(dir, "web")
        private val index = File(dir, "index.json")
        private val waiting = File(dir, "places.json")
        private val scope = CoroutineScope(SupervisorJob() + WholphinDispatchers.IO)
        private val todo = Channel<String>(Channel.UNLIMITED)
        private val sending = Mutex()
        private val http =
            OkHttpClient
                .Builder()
                .connectTimeout(10, TimeUnit.SECONDS)
                .readTimeout(90, TimeUnit.SECONDS)
                .build()

        /** For a quick "is Tower there?" while a saved book opens: a short wait, then the phone's copy */
        private val quick =
            http
                .newBuilder()
                .connectTimeout(3, TimeUnit.SECONDS)
                .readTimeout(5, TimeUnit.SECONDS)
                .build()
        private val _items = MutableStateFlow(read())
        val items: StateFlow<List<BookSaved>> = _items

        init {
            scope.launch { for (id in todo) fetch(id) }
            _items.value.filter { !it.done && !it.failed }.forEach { todo.trySend(it.id) }
            scope.launch { sendWaiting() }
            // Back online: places kept on the phone go to Tower
            try {
                val cm = context.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager
                cm?.registerNetworkCallback(
                    NetworkRequest.Builder().addCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET).build(),
                    object : ConnectivityManager.NetworkCallback() {
                        override fun onAvailable(network: Network) {
                            scope.launch { sendWaiting() }
                        }
                    },
                )
            } catch (ex: Exception) {
                Timber.w(ex, "Couldn't watch the network")
            }
        }

        fun entry(id: String): BookSaved? = _items.value.firstOrNull { it.id == id }

        fun ready(id: String): Boolean = entry(id)?.done == true

        /** Only EPUB ebooks and audiobooks can be saved (PDFs and manga have their own ways) */
        fun canSave(page: BookPage): Boolean = page.tile.isAudio || (page.tile.kind == "book" && page.file == ".epub")

        /** The saved file of audiobook part [index], or null when it isn't on the phone */
        fun audioFile(
            id: String,
            index: Int,
        ): File? = File(folder(id), "f$index").takeIf { ready(id) && it.isFile && it.length() > 0 }

        fun coverFile(id: String): File = File(folder(id), "cover.jpg")

        /** The book's page from the phone's copy, with the newest place (even one not sent to Tower yet) */
        fun page(id: String): BookPage? {
            if (!ready(id)) return null
            return try {
                books.titleOf(JSONObject(File(folder(id), "title.json").readText()))
            } catch (ex: Exception) {
                Timber.w(ex, "Saved book page %s", id)
                null
            }
        }

        fun save(page: BookPage) {
            if (!canSave(page)) return
            val userId = serverRepository.currentUser?.id?.toString() ?: return
            val t = page.tile
            val have = entry(t.id)
            if (have != null && !have.failed) return
            val entry =
                BookSaved(
                    id = t.id,
                    kind = if (t.isAudio) "audiobook" else "book",
                    name = t.name,
                    author = t.author,
                    userId = userId,
                    files = if (t.isAudio) page.fileSeconds.size.coerceAtLeast(1) else 1,
                    got = 0,
                )
            _items.update { list -> list.filterNot { it.id == t.id } + entry }
            write()
            todo.trySend(t.id)
        }

        fun delete(id: String) {
            _items.update { list -> list.filterNot { it.id == id } }
            write()
            scope.launch { folder(id).deleteRecursively() }
        }

        fun bytesUsed(list: List<BookSaved> = _items.value): Long =
            list.sumOf { s -> folder(s.id).listFiles()?.sumOf { it.length() } ?: 0L }

        /**
         * Saves your place: on Tower when it answers, otherwise kept here and sent later. The phone's copy of a
         * saved book always gets it, so the book opens where you were even with no internet.
         */
        suspend fun savePlace(
            id: String,
            place: JSONObject,
        ) {
            keepPlace(id, place)
            try {
                books.savePlace(id, place)
            } catch (ex: CancellationException) {
                throw ex
            } catch (ex: Exception) {
                Timber.i("No Tower, keeping the place of %s on the phone", id)
                queue(id, place)
            }
        }

        /** The reader page's save, from the web view (it can't wait) */
        fun savePlaceSoon(
            id: String,
            json: String,
        ) {
            val place =
                try {
                    JSONObject(json)
                } catch (ex: Exception) {
                    return
                }
            scope.launch { savePlace(id, place) }
        }

        /**
         * The ebook reader asks Tower for its page, the book and each chapter. For a book saved here those come
         * from the phone (the book's page and highlights from Tower first, when it answers quickly).
         */
        fun answer(
            bookId: String,
            url: String,
            method: String,
            headers: Map<String, String>,
        ): WebResourceResponse? {
            if (method != "GET" || !ready(bookId)) return null
            val base = books.address.trimEnd('/')
            if (!url.startsWith(base)) return null
            val path = Uri.parse(url).path?.removePrefix(Uri.parse(base).path ?: "") ?: return null
            return try {
                when {
                    path.startsWith("/web/") -> {
                        local(File(webDir, path.removePrefix("/web/")))
                    }

                    path == "/api/books/epub/$bookId" -> {
                        local(File(folder(bookId), "epub.json"), "application/json")
                    }

                    path.startsWith("/api/books/x/$bookId/") -> {
                        inBook(bookId, Uri.decode(path.removePrefix("/api/books/x/$bookId/")).trimStart('/'))
                    }

                    path == "/api/books/title/$bookId" -> {
                        tower(url, headers) ?: local(File(folder(bookId), "title.json"), "application/json")
                    }

                    path == "/api/books/marks/$bookId" -> {
                        tower(url, headers) ?: json("""{"marks":[]}""")
                    }

                    else -> {
                        null
                    }
                }
            } catch (ex: Exception) {
                Timber.w(ex, "Saved book answer %s", path)
                null
            }
        }

        private fun tower(
            url: String,
            headers: Map<String, String>,
        ): WebResourceResponse? =
            try {
                val req = Request.Builder().url(url)
                headers.forEach { (k, v) -> if (k.equals("X-Benflix-Token", true) || k.equals("Accept", true)) req.header(k, v) }
                quick.newCall(req.build()).execute().use { r ->
                    if (!r.isSuccessful) return null
                    json(r.body.string())
                }
            } catch (ex: Exception) {
                null
            }

        private fun json(text: String) = respond(text.toByteArray(), "application/json")

        private fun local(
            file: File,
            type: String? = null,
        ): WebResourceResponse? {
            if (!file.isFile) return null
            return respond(file.readBytes(), type ?: typeOf(file.name))
        }

        private fun inBook(
            id: String,
            href: String,
        ): WebResourceResponse? =
            ZipFile(File(folder(id), "book.epub")).use { zip ->
                val entry = zip.getEntry(href) ?: zip.entries().asSequence().firstOrNull { it.name.endsWith("/$href") } ?: return null
                respond(zip.getInputStream(entry).use { it.readBytes() }, typeOf(href))
            }

        private fun respond(
            bytes: ByteArray,
            type: String,
        ): WebResourceResponse {
            val mime = type.substringBefore(';').trim()
            val charset = if (mime.startsWith("text/") || mime.endsWith("json") || mime.endsWith("xml")) "utf-8" else null
            return WebResourceResponse(mime, charset, 200, "OK", mapOf("Access-Control-Allow-Origin" to "*"), ByteArrayInputStream(bytes))
        }

        private fun typeOf(name: String): String =
            when (name.substringAfterLast('.', "").lowercase()) {
                "html", "htm" -> "text/html"
                "xhtml" -> "text/html"
                "css" -> "text/css"
                "js" -> "application/javascript"
                "json" -> "application/json"
                "jpg", "jpeg" -> "image/jpeg"
                "png" -> "image/png"
                "gif" -> "image/gif"
                "svg" -> "image/svg+xml"
                "webp" -> "image/webp"
                "ttf" -> "font/ttf"
                "otf" -> "font/otf"
                "woff" -> "font/woff"
                "woff2" -> "font/woff2"
                else -> "application/octet-stream"
            }

        private suspend fun fetch(id: String) {
            val start = entry(id) ?: return
            if (start.done) return
            val folder = folder(id).apply { mkdirs() }
            try {
                val title = books.titleJson(id)
                File(folder, "title.json").writeText(title.toString())
                runCatching { books.url("/api/books/cover/$id?w=320")?.let { get(it, coverFile(id)) } }
                if (start.isAudio) {
                    for (i in 0 until start.files) {
                        if (entry(id) == null) {
                            folder.deleteRecursively()
                            return
                        }
                        val file = File(folder, "f$i")
                        if (!file.isFile || file.length() == 0L) get(books.fileUrl(id, i), file)
                        change(id) { it.copy(got = i + 1) }
                    }
                } else {
                    // The reader page itself, so it opens with no internet (shared by every saved ebook)
                    READER_FILES.forEach { f ->
                        runCatching { get(books.address.trimEnd('/') + "/web/" + f, File(webDir, f)) }
                            .onFailure { if (f.endsWith(".js") || f.endsWith(".html")) throw it }
                    }
                    get(books.address.trimEnd('/') + "/api/books/epub/$id", File(folder, "epub.json"))
                    get(books.fileUrl(id), File(folder, "book.epub"))
                    change(id) { it.copy(got = 1) }
                }
                write()
            } catch (ex: CancellationException) {
                throw ex
            } catch (ex: Exception) {
                Timber.w(ex, "Book download %s", id)
                change(id) { it.copy(failed = true) }
                write()
            }
        }

        private fun get(
            url: String,
            dest: File,
        ) {
            dest.parentFile?.mkdirs()
            val part = File(dest.parentFile, dest.name + ".part")
            val req =
                Request
                    .Builder()
                    .url(url)
                    .header("X-Benflix-Token", books.token)
                    .build()
            http.newCall(req).execute().use { r ->
                if (!r.isSuccessful) throw IllegalStateException("Tower said ${r.code}")
                part.outputStream().use { out -> r.body.byteStream().copyTo(out) }
            }
            if (!part.renameTo(dest)) throw IllegalStateException("Couldn't save the file")
        }

        /** The phone's copy of the book's page gets the newest place */
        private fun keepPlace(
            id: String,
            place: JSONObject,
        ) {
            if (!ready(id)) return
            synchronized(this) {
                try {
                    val f = File(folder(id), "title.json")
                    val j = JSONObject(f.readText())
                    val keep = JSONObject(place.toString()).apply { remove("seconds") }
                    j.put("place", keep)
                    if (place.optBoolean("finished")) j.put("status", "done")
                    crashSafe(f, j.toString())
                } catch (ex: Exception) {
                    Timber.w(ex, "Couldn't keep the place on the phone")
                }
            }
        }

        /** A place Tower didn't get: the newest one wins, the reading/listening time adds up */
        private fun queue(
            id: String,
            place: JSONObject,
        ) = synchronized(this) {
            val all = readWaiting()
            val before = all.optJSONObject(id)
            val p = JSONObject(place.toString())
            if (before != null) p.put("seconds", p.optInt("seconds") + before.optInt("seconds"))
            all.put(id, p)
            crashSafe(waiting, all.toString())
        }

        private fun readWaiting(): JSONObject =
            try {
                JSONObject(waiting.readText())
            } catch (ex: Exception) {
                JSONObject()
            }

        /** Sends places kept on the phone to Tower, oldest worry first; anything that fails stays for next time */
        suspend fun sendWaiting() {
            if (!waiting.isFile) return
            sending.withLock {
                val all = synchronized(this) { readWaiting() }
                if (all.length() == 0) return
                val sent = mutableListOf<String>()
                for (id in all.keys()) {
                    try {
                        books.savePlace(id, all.getJSONObject(id))
                        sent += id
                    } catch (ex: CancellationException) {
                        throw ex
                    } catch (ex: Exception) {
                        Timber.d("Tower still away, %s waits", id)
                        break
                    }
                }
                if (sent.isEmpty()) return
                synchronized(this) {
                    val now = readWaiting()
                    // Keep anything newer that came in while sending
                    sent.forEach { id -> if (now.optJSONObject(id)?.toString() == all.optJSONObject(id)?.toString()) now.remove(id) }
                    crashSafe(waiting, now.toString())
                }
                Timber.i("Sent %d book places kept on the phone", sent.size)
            }
        }

        private fun change(
            id: String,
            block: (BookSaved) -> BookSaved,
        ) = _items.update { list -> list.map { if (it.id == id) block(it) else it } }

        private fun folder(id: String) = File(dir, id.replace(Regex("[^A-Za-z0-9_-]"), "_"))

        private fun read(): List<BookSaved> =
            try {
                val a = JSONArray(index.readText())
                (0 until a.length()).mapNotNull { a.optJSONObject(it) }.map { j ->
                    BookSaved(
                        id = j.optString("id"),
                        kind = j.optString("kind"),
                        name = j.optString("name"),
                        author = j.optString("author"),
                        userId = j.optString("userId"),
                        files = j.optInt("files"),
                        got = j.optInt("got"),
                        failed = j.optBoolean("failed"),
                    )
                }
            } catch (ex: Exception) {
                emptyList()
            }

        @Synchronized
        private fun write() {
            try {
                val a = JSONArray()
                _items.value.forEach { s ->
                    a.put(
                        JSONObject()
                            .put("id", s.id)
                            .put("kind", s.kind)
                            .put("name", s.name)
                            .put("author", s.author)
                            .put("userId", s.userId)
                            .put("files", s.files)
                            .put("got", s.got)
                            .put("failed", s.failed),
                    )
                }
                crashSafe(index, a.toString())
            } catch (ex: Exception) {
                Timber.w(ex, "Couldn't save the books downloads list")
            }
        }

        private fun crashSafe(
            file: File,
            text: String,
        ) {
            file.parentFile?.mkdirs()
            val tmp = File(file.parentFile, file.name + ".tmp")
            tmp.writeText(text)
            if (!tmp.renameTo(file)) {
                file.delete()
                tmp.renameTo(file)
            }
        }

        companion object {
            private val READER_FILES =
                listOf(
                    "reader.html",
                    "css/reader.css",
                    "js/reader.js",
                    "fonts/glowfin_lexend_regular.ttf",
                    "fonts/glowfin_lexend_semibold.ttf",
                    "fonts/opendyslexic_regular.woff2",
                    "fonts/literata_regular.woff2",
                    "fonts/literata_italic.woff2",
                    "fonts/literata_bold.woff2",
                    "fonts/literata_bolditalic.woff2",
                )
        }
    }
