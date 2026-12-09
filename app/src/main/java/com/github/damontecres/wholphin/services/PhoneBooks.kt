package com.github.damontecres.wholphin.services

import android.content.Context
import android.net.Uri
import android.provider.OpenableColumns
import android.util.Xml
import android.webkit.WebResourceResponse
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import org.xmlpull.v1.XmlPullParser
import timber.log.Timber
import java.io.ByteArrayInputStream
import java.io.File
import java.net.URI
import java.net.URLDecoder
import java.security.MessageDigest
import java.util.UUID
import java.util.zip.ZipFile
import javax.inject.Inject
import javax.inject.Singleton

/** One book saved from the phone itself (not from Tower) */
data class PhoneBook(
    /** Always starts with "phone-" */
    val id: String,
    val name: String,
    val author: String,
    /** "epub" or "pdf" */
    val kind: String,
    val added: Long,
    /** How far you are, 0..1 */
    val pct: Double,
) {
    val isPdf: Boolean get() = kind == "pdf"
}

/**
 * Books on this phone (Ben 2026-12-09): an EPUB or PDF opened from Files, Downloads, an email ("Open with
 * Glowfin") or the "Open a book from this phone" button. The file is copied into the app's own folder and stays on
 * the phone (never sent to Tower), so it opens with no internet and no Tower at all.
 *
 * EPUBs open in the same reader as Tower books: the reader page is carried inside the app (assets/reader, copied from
 * server/web at build time) and this class answers everything the reader asks for, at [BASE]. PDFs open in the page
 * reader. Your place and highlights are kept here, per book.
 */
@Singleton
class PhoneBooks
    @Inject
    constructor(
        @param:ApplicationContext private val context: Context,
    ) {
        private val dir = File(context.filesDir, "phonebooks")
        private val _items = MutableStateFlow(readAll())
        val items: StateFlow<List<PhoneBook>> = _items

        fun get(id: String): PhoneBook? = _items.value.firstOrNull { it.id == id }

        fun file(id: String): File? = get(id)?.let { b -> File(folder(id), "book." + b.kind).takeIf { it.isFile } }

        fun coverFile(id: String): File = File(folder(id), "cover.img")

        /** The reader page for a book on this phone */
        fun readerUrl(
            id: String,
            tv: Boolean,
        ): String = BASE + "web/reader.html#id=" + Uri.encode(id) + "&local=1" + (if (tv) "&tv=1" else "")

        /**
         * Copies the file into the app and reads its name, author, chapters and cover. The same file opened again
         * comes back as the book already there (with your place). Null when it isn't an EPUB or PDF that can be read.
         */
        suspend fun import(uri: Uri): PhoneBook? =
            withContext(Dispatchers.IO) {
                try {
                    val resolver = context.contentResolver
                    val shownName =
                        runCatching {
                            resolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { c ->
                                if (c.moveToFirst()) c.getString(0) else null
                            }
                        }.getOrNull() ?: uri.lastPathSegment?.substringAfterLast('/') ?: "Book"
                    val type = runCatching { resolver.getType(uri) }.getOrNull().orEmpty()
                    dir.mkdirs()
                    val tmp = File(dir, "incoming-" + System.nanoTime())
                    val sha = MessageDigest.getInstance("SHA-1")
                    resolver.openInputStream(uri)?.use { input ->
                        tmp.outputStream().use { out ->
                            val buf = ByteArray(64 * 1024)
                            while (true) {
                                val n = input.read(buf)
                                if (n < 0) break
                                sha.update(buf, 0, n)
                                out.write(buf, 0, n)
                            }
                        }
                    } ?: return@withContext null
                    val kind = kindOf(tmp, type, shownName)
                    if (kind == null) {
                        tmp.delete()
                        return@withContext null
                    }
                    val id = "phone-" + sha.digest().take(8).joinToString("") { "%02x".format(it) }
                    get(id)?.let {
                        tmp.delete()
                        return@withContext it
                    }
                    val folder = folder(id).apply { mkdirs() }
                    val book = File(folder, "book.$kind")
                    if (!tmp.renameTo(book)) {
                        tmp.copyTo(book, overwrite = true)
                        tmp.delete()
                    }
                    val plainName =
                        shownName
                            .substringBeforeLast('.')
                            .replace('_', ' ')
                            .trim()
                            .ifBlank { "Book" }
                    val info = JSONObject().put("id", id).put("kind", kind).put("added", System.currentTimeMillis())
                    if (kind == "epub") {
                        val parsed = readEpub(book)
                        info.put("name", parsed.optString("name").ifBlank { plainName })
                        info.put("author", parsed.optString("author"))
                        parsed.put("id", id).put("name", info.getString("name"))
                        File(folder, "epub.json").writeText(parsed.toString())
                        parsed.optString("cover").takeIf { it.isNotBlank() }?.let { href ->
                            runCatching {
                                ZipFile(book).use { z ->
                                    z.getEntry(href)?.let { e ->
                                        z.getInputStream(e).use { coverFile(id).outputStream().use { o -> it.copyTo(o) } }
                                    }
                                }
                            }
                        }
                    } else {
                        info.put("name", plainName).put("author", "")
                    }
                    writeInfo(id, info)
                    refresh()
                    get(id)
                } catch (ex: Exception) {
                    Timber.w(ex, "Couldn't open the book from the phone")
                    null
                }
            }

        fun delete(id: String) {
            folder(id).deleteRecursively()
            refresh()
        }

        /** The page reader's place in a PDF on this phone */
        fun savePdfPlace(
            id: String,
            page: Int,
            pages: Int,
        ) {
            val info = readInfo(id) ?: return
            val pct = if (pages <= 1) 1.0 else (page.toDouble() / (pages - 1)).coerceIn(0.0, 1.0)
            info.put("place", JSONObject().put("page", page).put("pages", pages).put("pct", pct))
            writeInfo(id, info)
            refresh()
        }

        fun pdfStartPage(id: String): Int = readInfo(id)?.optJSONObject("place")?.optInt("page") ?: 0

        /** The reader's place (sent as it would go to Tower) */
        fun savePlace(
            id: String,
            json: String,
        ) {
            val info = readInfo(id) ?: return
            val place =
                try {
                    JSONObject(json).apply { remove("seconds") }
                } catch (ex: Exception) {
                    return
                }
            if (place.optBoolean("finished")) place.put("pct", 1.0)
            info.put("place", place)
            writeInfo(id, info)
            refresh()
        }

        /** The reader's questions about a book on this phone, answered the way Tower would answer them */
        fun localApi(
            method: String,
            path: String,
            body: String,
        ): String {
            val p = path.trimStart('/').substringBefore('?')
            val id = p.substringAfterLast('/')
            return try {
                when {
                    p.startsWith("api/books/epub/") -> {
                        File(folder(id), "epub.json").takeIf { it.isFile }?.readText() ?: error("That book isn't on this phone any more.")
                    }

                    p.startsWith("api/books/title/") -> {
                        val info = readInfo(id) ?: error("That book isn't on this phone any more.")
                        JSONObject()
                            .put("id", id)
                            .put("name", info.optString("name"))
                            .put("place", info.optJSONObject("place") ?: JSONObject())
                            .toString()
                    }

                    p.startsWith("api/books/place/") -> {
                        savePlace(id, body.ifBlank { "{}" })
                        """{"ok":true}"""
                    }

                    p.startsWith("api/books/marks/") -> {
                        marks(id, method, body)
                    }

                    p.startsWith("api/books/next/") -> {
                        """{"picks":[]}"""
                    }

                    else -> {
                        error("That needs Tower.")
                    }
                }
            } catch (ex: Exception) {
                JSONObject().put("error", ex.message ?: "Something went wrong.").toString()
            }
        }

        /** Highlights and notes, like Tower keeps them: add, change the note, or remove */
        private fun marks(
            id: String,
            method: String,
            body: String,
        ): String {
            val info = readInfo(id) ?: error("That book isn't on this phone any more.")
            val list = info.optJSONArray("marks") ?: JSONArray()
            if (method.equals("POST", true)) {
                val b = if (body.isBlank()) JSONObject() else JSONObject(body)
                val mid = b.optString("id")
                val at = (0 until list.length()).firstOrNull { mid.isNotBlank() && list.optJSONObject(it)?.optString("id") == mid }
                when {
                    b.optBoolean("remove") -> {
                        if (at != null) list.remove(at)
                    }

                    at != null -> {
                        list.getJSONObject(at).put("note", b.optString("note").take(500))
                    }

                    else -> {
                        // Bookmarks are kept with the highlights, marked kind "bookmark"
                        val bookmark = b.optString("kind") == "bookmark"
                        val text =
                            b
                                .optString("text")
                                .split(Regex("\\s+"))
                                .joinToString(" ")
                                .trim()
                                .take(600)
                                .ifBlank { if (bookmark) "Page" else "" }
                        if (text.length < 2) error("There's nothing to highlight there.")
                        list.put(
                            JSONObject()
                                .put(
                                    "id",
                                    UUID
                                        .randomUUID()
                                        .toString()
                                        .replace("-", "")
                                        .take(12),
                                ).put("chapter", b.optInt("chapter").coerceAtLeast(0))
                                .put("cpos", b.optDouble("cpos", 0.0).coerceIn(0.0, 1.0))
                                .put("text", text)
                                .put("note", b.optString("note").take(500))
                                .put("at", System.currentTimeMillis() / 1000)
                                .apply { if (bookmark) put("kind", "bookmark") },
                        )
                    }
                }
                info.put("marks", list)
                writeInfo(id, info)
            }
            val sorted =
                (0 until list.length())
                    .mapNotNull { list.optJSONObject(it) }
                    .sortedWith(compareBy({ it.optInt("chapter") }, { it.optDouble("cpos") }))
            return JSONObject().put("ok", true).put("marks", JSONArray(sorted)).toString()
        }

        /**
         * The reader's page, its fonts and each chapter of a book on this phone. Null for anything else (the web view
         * then does its normal thing).
         */
        fun answer(url: String): WebResourceResponse? {
            if (!url.startsWith(BASE)) return null
            val path = url.removePrefix(BASE).substringBefore('#').substringBefore('?')
            return try {
                when {
                    path.startsWith("web/") -> {
                        val name = path.removePrefix("web/")
                        if (name.contains("..")) return notFound()
                        respond(context.assets.open("reader/$name").use { it.readBytes() }, typeOf(name))
                    }

                    path.startsWith("api/books/x/") -> {
                        val rest = path.removePrefix("api/books/x/")
                        val id = rest.substringBefore('/')
                        val href = URLDecoder.decode(rest.substringAfter('/'), "UTF-8").trimStart('/')
                        val book = file(id) ?: return notFound()
                        ZipFile(book).use { z ->
                            val e =
                                z.getEntry(href) ?: z.entries().asSequence().firstOrNull { it.name.endsWith("/$href") } ?: return notFound()
                            respond(z.getInputStream(e).use { it.readBytes() }, typeOf(href))
                        }
                    }

                    path.startsWith("api/books/cover/") -> {
                        val f = coverFile(path.removePrefix("api/books/cover/"))
                        if (f.isFile) respond(f.readBytes(), "image/jpeg") else notFound()
                    }

                    else -> {
                        notFound()
                    }
                }
            } catch (ex: Exception) {
                Timber.w(ex, "Phone book answer %s", path)
                notFound()
            }
        }

        private fun notFound() =
            WebResourceResponse("text/plain", "utf-8", 404, "Not found", emptyMap(), ByteArrayInputStream(ByteArray(0)))

        private fun respond(
            bytes: ByteArray,
            type: String,
        ): WebResourceResponse {
            val text = type.startsWith("text/") || type.endsWith("json") || type.endsWith("xml") || type.endsWith("javascript")
            return WebResourceResponse(type, if (text) "utf-8" else null, 200, "OK", emptyMap(), ByteArrayInputStream(bytes))
        }

        private fun typeOf(name: String): String =
            when (name.substringAfterLast('.', "").lowercase()) {
                "html", "htm", "xhtml" -> "text/html"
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

        // ---------- reading an EPUB (the same rules as Tower's epub_book) ----------

        /** Name, author, reading order (spine), chapter names and cover of an EPUB */
        private fun readEpub(file: File): JSONObject =
            ZipFile(file).use { z ->
                val names =
                    z
                        .entries()
                        .asSequence()
                        .map { it.name }
                        .toSet()
                val sizes = z.entries().asSequence().associate { it.name to it.size }
                val opf =
                    runCatching {
                        parse(
                            z.getInputStream(z.getEntry("META-INF/container.xml")),
                        ).firstOrNull { it.tag == "rootfile" }?.attrs?.get("full-path")
                    }.getOrNull() ?: names.firstOrNull { it.lowercase().endsWith(".opf") } ?: error("This book file is damaged.")
                val nodes = parse(z.getInputStream(z.getEntry(opf) ?: error("This book file is damaged.")))
                val manifest = mutableMapOf<String, Pair<String, String>>()
                var nav: String? = null
                var ncxId: String? = null
                var cover: String? = null
                var coverId: String? = null
                val spine = mutableListOf<String>()
                var title = ""
                var author = ""
                for (n in nodes) {
                    when (n.tag) {
                        "title" -> {
                            if (title.isBlank()) title = n.text.trim()
                        }

                        "creator" -> {
                            if (author.isBlank()) author = n.text.trim()
                        }

                        "meta" -> {
                            if (n.attrs["name"] == "cover") coverId = n.attrs["content"]
                        }

                        "item" -> {
                            val href = join(opf, n.attrs["href"].orEmpty())
                            val props = n.attrs["properties"].orEmpty().split(' ')
                            manifest[n.attrs["id"].orEmpty()] = href to n.attrs["media-type"].orEmpty()
                            if ("nav" in props) nav = href
                            if ("cover-image" in props) cover = href
                        }

                        "spine" -> {
                            ncxId = n.attrs["toc"]
                        }

                        "itemref" -> {
                            if (n.attrs["linear"] != "no") spine += n.attrs["idref"].orEmpty()
                        }
                    }
                }
                val ncx =
                    ncxId?.let { manifest[it]?.first } ?: manifest.values.firstOrNull { it.second == "application/x-dtbncx+xml" }?.first
                if (cover == null) cover = coverId?.let { manifest[it]?.first }
                val items = JSONArray()
                val hrefs = mutableListOf<String>()
                for (idref in spine) {
                    val href = manifest[idref]?.first ?: continue
                    if (href in names) {
                        hrefs += href
                        items.put(JSONObject().put("href", href).put("size", sizes[href] ?: 0L))
                    }
                }
                val toc = mutableListOf<Triple<String, String, String>>()
                runCatching {
                    val navHref = nav
                    if (navHref != null && navHref in names) {
                        val doc = parse(z.getInputStream(z.getEntry(navHref)))
                        // Links inside the <nav epub:type="toc"> only
                        var inToc = false
                        var depth = 0
                        for (n in doc) {
                            if (n.tag == "nav" && n.start) {
                                inToc = n.attrs.any { (k, v) -> k.endsWith("type") && "toc" in v }
                                depth = n.depth
                            } else if (n.tag == "nav" && !n.start && n.depth == depth) {
                                if (inToc && toc.isNotEmpty()) break
                                inToc = false
                            } else if (inToc && n.tag == "a" && n.start && !n.attrs["href"].isNullOrBlank()) {
                                val h = n.attrs.getValue("href")
                                toc +=
                                    Triple(
                                        n.text
                                            .split(Regex("\\s+"))
                                            .joinToString(" ")
                                            .trim(),
                                        join(navHref, h),
                                        h.substringAfter('#', ""),
                                    )
                            }
                        }
                    }
                    if (toc.isEmpty() && ncx != null && ncx in names) {
                        val doc = parse(z.getInputStream(z.getEntry(ncx)))
                        var label = ""
                        for (n in doc) {
                            if (n.tag == "text" && n.start && label.isBlank()) label = n.text.trim()
                            if (n.tag == "navPoint" && n.start) label = ""
                            if (n.tag == "content" && n.start) {
                                val src = n.attrs["src"].orEmpty()
                                if (src.isNotBlank()) toc += Triple(label, join(ncx, src), src.substringAfter('#', ""))
                                label = ""
                            }
                        }
                    }
                }.onFailure { Timber.d(it, "EPUB contents") }
                val chapters = JSONArray()
                for ((t, h, frag) in toc) {
                    val at = hrefs.indexOf(h)
                    if (at >= 0 && t.isNotBlank()) chapters.put(JSONObject().put("title", t).put("index", at).put("frag", frag))
                }
                JSONObject()
                    .put("name", title)
                    .put("author", author)
                    .put("spine", items)
                    .put("chapters", chapters)
                    .put("cover", cover ?: "")
            }

        /** One start or end tag, with the text right inside it */
        private data class Node(
            val tag: String,
            val attrs: Map<String, String>,
            val start: Boolean,
            val depth: Int,
            var text: String = "",
        )

        /** A plain walk through an XML file: every tag (without its namespace), its attributes and its text */
        private fun parse(input: java.io.InputStream): List<Node> =
            input.use { stream ->
                val parser = Xml.newPullParser()
                parser.setFeature(XmlPullParser.FEATURE_PROCESS_NAMESPACES, false)
                runCatching { parser.setFeature("http://xmlpull.org/v1/doc/features.html#relaxed", true) }
                parser.setInput(stream, null)
                val out = mutableListOf<Node>()
                val open = ArrayDeque<Node>()
                while (true) {
                    val ev =
                        try {
                            parser.next()
                        } catch (ex: Exception) {
                            break
                        }
                    when (ev) {
                        XmlPullParser.START_TAG -> {
                            // Both "type" and "epub:type" (attribute names keep their prefix with namespaces off)
                            val raw =
                                (0 until parser.attributeCount).associate {
                                    parser.getAttributeName(it) to
                                        parser.getAttributeValue(it)
                                }
                            val attrs = raw.mapKeys { it.key.substringAfter(':') } + raw
                            val n = Node(parser.name.substringAfter(':'), attrs, true, parser.depth)
                            out += n
                            open.addLast(n)
                        }

                        XmlPullParser.TEXT -> {
                            open.forEach { it.text += parser.text }
                        }

                        XmlPullParser.END_TAG -> {
                            open.removeLastOrNull()
                            out += Node(parser.name.substringAfter(':'), emptyMap(), false, parser.depth)
                        }

                        XmlPullParser.END_DOCUMENT -> {
                            break
                        }
                    }
                }
                out
            }

        /** A link inside the book, from the file it's in, as a path inside the EPUB */
        private fun join(
            base: String,
            href: String,
        ): String {
            val clean = URLDecoder.decode(href.substringBefore('#').replace("+", "%2B"), "UTF-8")
            val folder = base.substringBeforeLast('/', "")
            return runCatching {
                URI("x", "x", "/" + (if (folder.isEmpty()) "" else "$folder/") + clean, null).normalize().path.trimStart('/')
            }.getOrDefault(clean)
        }

        private fun kindOf(
            file: File,
            type: String,
            name: String,
        ): String? {
            val head = ByteArray(8)
            val n = file.inputStream().use { it.read(head) }
            if (n >= 4 && head[0] == '%'.code.toByte() && head[1] == 'P'.code.toByte() && head[2] == 'D'.code.toByte() &&
                head[3] == 'F'.code.toByte()
            ) {
                return "pdf"
            }
            val zip = n >= 2 && head[0] == 'P'.code.toByte() && head[1] == 'K'.code.toByte()
            if (zip && (type.contains("epub") || name.lowercase().endsWith(".epub") || isEpub(file))) return "epub"
            return null
        }

        private fun isEpub(file: File): Boolean =
            runCatching { ZipFile(file).use { it.getEntry("META-INF/container.xml") != null } }.getOrDefault(false)

        // ---------- the list ----------

        private fun folder(id: String) = File(dir, id.replace(Regex("[^A-Za-z0-9_-]"), "_"))

        private fun readInfo(id: String): JSONObject? =
            try {
                JSONObject(File(folder(id), "info.json").readText())
            } catch (ex: Exception) {
                null
            }

        @Synchronized
        private fun writeInfo(
            id: String,
            info: JSONObject,
        ) {
            val f = File(folder(id), "info.json")
            f.parentFile?.mkdirs()
            val tmp = File(f.parentFile, "info.json.tmp")
            tmp.writeText(info.toString())
            if (!tmp.renameTo(f)) {
                f.delete()
                tmp.renameTo(f)
            }
        }

        private fun refresh() {
            _items.value = readAll()
        }

        private fun readAll(): List<PhoneBook> =
            (dir.listFiles { f -> f.isDirectory && f.name.startsWith("phone-") } ?: emptyArray())
                .mapNotNull { f ->
                    val j = readInfo(f.name) ?: return@mapNotNull null
                    PhoneBook(
                        id = j.optString("id", f.name),
                        name = j.optString("name"),
                        author = j.optString("author"),
                        kind = j.optString("kind", "epub"),
                        added = j.optLong("added"),
                        pct = j.optJSONObject("place")?.optDouble("pct", 0.0) ?: 0.0,
                    )
                }.sortedByDescending { it.added }

        companion object {
            /** Where the reader thinks books on this phone live (the app answers, nothing goes out) */
            const val BASE = "https://glowfin-phone.local/"

            fun isPhoneBook(id: String) = id.startsWith("phone-")
        }
    }
