package com.github.damontecres.wholphin.services

import android.net.Uri
import org.json.JSONArray
import org.json.JSONObject
import javax.inject.Inject
import javax.inject.Singleton

/**
 * One book on the Books page: an ebook, an audiobook or a manga series. Comes from the Glowfin helper on Tower
 * (benflix_books.py), which looks through Tower's Books, Audiobooks and Manga folders (manga back 2026-11-21,
 * filled by Harbor; never on Kids profiles).
 */
data class BookTile(
    val id: String,
    /** book, audiobook or manga */
    val kind: String,
    val name: String,
    val author: String,
    val series: String,
    val seriesIndex: Double?,
    val year: Int?,
    val cover: String?,
    val added: Long,
    /** not, reading or done */
    val status: String,
    val progress: Float,
    /** The small words under the cover, like "Vol 4 of 12" or "40%" */
    val line: String,
    val isNew: Boolean,
    /** New books in a series since you last opened it ("+2") */
    val newCount: Int,
    val want: Boolean,
    /** The same book the other way (the audiobook of an ebook, or the other way round) */
    val linked: String?,
    val readable: Boolean,
    val genres: List<String>,
    val lastAt: Long,
    /** Not on Benflix yet (a Want to read you asked for) */
    val notHere: Boolean = false,
    /** Sent from the TV to read on the phone */
    val sent: Boolean = false,
    /** Manga: "ch" when the series comes as chapters, "vol" as volumes */
    val unit: String = "",
    /** The start of the book's description (Ben 2026-12-14: two lines of it in the For you top, in place of a cover) */
    val about: String = "",
    /** Where you are, on Keep reading: "Chapter 12" and "about 3 h left" */
    val where: String = "",
    val left: String = "",
    /** Next for you: why it is there, like "You finished book 1 on Sunday" */
    val why: String = "",
    /** Not on Glowfin and you can ask for it ([id] is then its key in the book lists) */
    val ask: Boolean = false,
    /** What its ask is doing, blank when nobody asked for it */
    val asked: String = "",
    val pages: Int = 0,
    /** The words of Find a book it is under */
    val words: List<String> = emptyList(),
) {
    val isAudio: Boolean get() = kind == "audiobook"
    val isManga: Boolean get() = kind == "manga" || kind == "comic"
}

/** One chapter (or volume) of a manga series */
data class BookVolume(
    val id: String,
    /** "Chapter 12", "Chapter 4.5", "Volume 3" */
    val name: String,
    /** The chapter's own name, when Harbor knows it */
    val title: String,
    val num: Double,
    val done: Boolean,
    val progress: Float,
    val current: Boolean,
    val isNew: Boolean,
    val pdf: Boolean,
    /** Where Harbor got it, and whether that's the publisher's own release */
    val source: String,
    val official: Boolean,
) {
    /** "12", "4.5" */
    val short: String get() = name.removePrefix("Chapter ").removePrefix("Volume ")
}

data class BookRow(
    val key: String,
    val title: String,
    val tiles: List<BookTile>,
)

data class BooksHome(
    val rows: List<BookRow>,
    val counts: Map<String, Int>,
    val empty: Boolean,
    val canAsk: Boolean,
    val folders: List<String>,
)

data class BookLibrary(
    val titles: List<BookTile>,
    /** Want to read books you asked for that aren't on Tower yet */
    val asked: List<BookTile> = emptyList(),
    val counts: Map<String, Int>,
    /** The words of Find a book that have books behind them */
    val words: List<BookWord> = emptyList(),
)

/** One of Find a book's plain words: Funny, Short, To listen to */
data class BookWord(
    val key: String,
    val label: String,
)

/** What the open page of a book shows (Ben 2026-12-27) */
data class BookLeaf(
    /** text = its words, chapters = an audiobook, page = a manga's page as a picture, about = the words on its back */
    val kind: String,
    /** Small, at the top of the page: "Where you stopped" */
    val head: String,
    val number: String = "",
    /** The chapter that starts on this page */
    val title: String = "",
    /** The end of what you read already, and what comes after it */
    val read: String = "",
    val text: String = "",
    val lines: List<BookLeafLine> = emptyList(),
    val picture: String? = null,
)

data class BookLeafLine(
    val number: String,
    val title: String,
    val time: String,
    /** done, now or next */
    val state: String,
)

data class BookChapter(
    val title: String,
    val index: Int,
    val seconds: Int,
    /** Audiobooks: which file the chapter is in, where in that file it starts, and where in the whole book */
    val file: Int = 0,
    val start: Double = 0.0,
    val at: Double = 0.0,
)

data class BookScore(
    val site: String,
    val score: Double,
    val outOf: Int,
)

/** Everything on a book's own page */
data class BookPage(
    val tile: BookTile,
    val desc: String,
    val scores: List<BookScore>,
    val chapters: List<BookChapter>,
    /** The volume OK opens: the one you're on, else the first you haven't read */
    val next: String?,
    val narrator: String,
    val seconds: Int,
    val secondsLeft: Int,
    val missing: Int,
    val minutes: Int,
    val file: String,
    val otherId: String?,
    val otherKind: String?,
    val placeLine: String,
    /** Idea Box 29: "6 h 12 m in" / "64%", where Listen from here / Read from here starts (null when places match) */
    val handoff: String? = null,
    val moreBy: List<BookTile>,
    val moreLike: List<BookTile>,
    val canPickCover: Boolean,
    val rtl: Boolean,
    val totalVols: Int,
    val placePct: Float,
    val placeChapter: Int,
    val placePos: Double,
    val placeFile: Int,
    val subjects: List<String>,
    /** Audiobooks: how long each file is, in seconds */
    val fileSeconds: List<Double> = emptyList(),
    val placeCpos: Double = 0.0,
    /** Manga: every chapter (or volume) in reading order */
    val volumes: List<BookVolume> = emptyList(),
    val unit: String = "",
    val webtoon: Boolean = false,
    /** Manga: "Still coming out", "Finished" ... */
    val pubStatus: String = "",
    val anilist: Int? = null,
    val mal: Int? = null,
    /** Manga: the highest whole chapter read with nothing unread before it (for AniList and MyAnimeList) */
    val readTo: Int = 0,
    val readAll: Boolean = false,
    /** Its whole series in order, this one and the ones to ask for included */
    val seriesOrder: List<BookTile> = emptyList(),
    val where: String = "",
    val left: String = "",
)

/** A series or an author, with its books */
data class BookGroup(
    val name: String,
    val kind: String,
    val cover: String?,
    val line: String,
    val titles: List<BookTile>,
    /** Every book of the series in order, with the ones to ask for in their places */
    val order: List<BookTile> = emptyList(),
    val started: Boolean = false,
    val lastAt: Long = 0,
    val read: Int = 0,
)

/** One PDF to read in the page reader */
data class BookVolInfo(
    val id: String,
    val titleId: String,
    val series: String,
    val name: String,
    val pages: Int,
    val pdf: Boolean,
    val rtl: Boolean,
    val mode: String?,
    val dir: String?,
    val placePage: Int,
    val nextId: String?,
    val nextName: String?,
    val nextCover: String?,
    /** "ch", "vol" or "one" (a one-shot) */
    val unit: String = "vol",
    val chapterName: String = "",
    /** Changes when the file on Tower is swapped for a better copy, so old page pictures aren't shown */
    val stamp: Long = 0,
)

data class BookFound(
    val key: String,
    val name: String,
    val author: String,
    val year: Int?,
    val cover: String?,
    val score: Double?,
    val volumes: Int?,
    /** On Benflix already (its id) */
    val have: String?,
    /** Already asked for: its words, like "Downloading" */
    val asked: String?,
)

data class BookRequest(
    val id: String,
    val key: String,
    val name: String,
    val author: String,
    val cover: String?,
    val types: List<String>,
    /** waiting, searching, downloading, ready, cant, no, problem */
    val state: String,
    val words: String,
    val titleId: String?,
    val who: String,
    val canRetry: Boolean,
    val problem: String?,
)

data class BookRequests(
    val mine: List<BookRequest>,
    val waiting: List<BookRequest>,
    val others: List<BookRequest>,
    val connected: Boolean,
    val problems: List<String>,
)

data class CoverChoice(
    val url: String,
    val thumb: String,
    val label: String,
    val edition: String,
)

data class KidsBook(
    val id: String,
    val name: String,
    val author: String,
    val kind: String,
    val allowed: Boolean,
    val cover: String?,
)

data class BookStats(
    /** Minutes read and listened for each of the last 7 days, oldest first */
    val days: List<Pair<Int, Int>>,
    val yearReadMinutes: Int,
    val yearListenMinutes: Int,
    val yearFinished: Int,
    val topAuthors: List<String>,
)

/** A book on Requests > Books (from Tower's daily lists: NYT, Hardcover, Open Library) */
data class BookCard(
    val key: String,
    val name: String,
    val author: String,
    val year: Int?,
    val cover: String?,
    val score: Double?,
    /** Its number on the NYT list */
    val rank: Int?,
    val weeks: Int,
    /** Like "Booker Prize 2024" */
    val award: String?,
    val audioMinutes: Int?,
    /** Already asked for: its words, like "Downloading" */
    val asked: String?,
    /** The small line under the cover, like "The Empyrean, book 3" */
    val line: String?,
    val desc: String?,
    /** Already on Benflix (only the Book of the week can be) */
    val have: String?,
    /** Asking picks Audiobook (the Audiobooks row) */
    val audioOnly: Boolean,
    /** Manga: AniList's score, shown after MyAnimeList's [score] (Ben 2026-12-05: MAL first, then AniList) */
    val scoreAl: Double? = null,
) {
    fun toFound() = BookFound(key, name, author, year, cover, score, null, have, asked)

    /** What hold OK (or the quick Ask) asks for */
    val quickTypes: List<String> get() = if (audioOnly) listOf("audiobook") else listOf("ebook", "audiobook")
}

data class BookGenre(
    val slug: String,
    val name: String,
    val color: String,
)

data class BookShelf(
    val key: String,
    val title: String,
    val items: List<BookCard>,
    val ranked: Boolean,
    val genres: List<BookGenre>,
)

/** Requests > Books (and a genre's page): Book of the week, Top 10, then the rows */
data class BookDiscover(
    val name: String?,
    val hero: BookCard?,
    val top10: List<BookCard>,
    val rows: List<BookShelf>,
    /** Keys Ben hasn't typed yet ("NYT", "Hardcover") */
    val missing: List<String>,
    val gatheredAt: Long,
)

data class BookFact(
    val label: String,
    val value: String,
)

data class BookInSeries(
    val key: String,
    val name: String,
    val pos: Int,
    val cover: String?,
    val author: String,
    val have: String?,
    val asked: String?,
    val isThis: Boolean,
)

/** A book's details page on Requests > Books */
data class BookAbout(
    val card: BookCard,
    val desc: String,
    val genres: List<String>,
    val score: Double?,
    val votes: Int,
    val scoreFrom: String?,
    val nytRank: Int?,
    val nytList: String?,
    val nytWeeks: Int,
    val award: String?,
    val facts: List<BookFact>,
    val seriesName: String?,
    val series: List<BookInSeries>,
    /** The back cover: the blurb and up to two reader quotes */
    val blurb: String,
    val quotes: List<String>,
    val byAuthor: List<BookCard>,
    val likeThis: List<BookCard>,
    val have: String?,
    val asked: String?,
    val want: Boolean,
)

/** Server page: the NYT key and the Hardcover token for the book lists */
data class BookListKeys(
    val nytSet: Boolean,
    val nytOk: Boolean?,
    val nytProblem: String?,
    val hardcoverSet: Boolean,
    val hardcoverOk: Boolean?,
    val hardcoverProblem: String?,
    val gatheredAt: Long,
    val nytCount: Int,
    val topCount: Int,
    val trendingCount: Int,
)

/**
 * Benflix Books: everything on the Books door comes from the Benflix helper on Tower (benflix_books.py):
 * the library, each book's page, your place in each book (saved per profile, so it follows you between
 * the TV, the phone and the browser), Want to read, and asking for books (Chaptarr behind the scenes).
 */
@Singleton
class BenflixBooks
    @Inject
    constructor(
        private val helper: GameLibraryClient,
    ) {
        /** A full address for a picture or file from the helper, with the sign-in in it (for images and players) */
        fun url(path: String?): String? {
            if (path.isNullOrBlank()) return null
            if (path.startsWith("http")) return path
            val sep = if (path.contains('?')) "&" else "?"
            return helper.address + path + sep + "api_key=" + Uri.encode(helper.token)
        }

        /** The ebook reader page (the same one the browser version uses) */
        fun readerUrl(
            id: String,
            tv: Boolean,
            chapter: Int?,
        ): String =
            helper.address + "/web/reader.html#id=" + Uri.encode(id) + "&token=" + Uri.encode(helper.token) +
                (if (tv) "&tv=1" else "") + (chapter?.let { "&chapter=$it" } ?: "")

        val address: String get() = helper.address
        val token: String get() = helper.token

        suspend fun home(): BooksHome = homeOf(homeJson())

        /** Books' Home as Tower sends it (speed batch 7, G4: kept on disk so the page shows at once next time) */
        suspend fun homeJson(): JSONObject = helper.getJson(if (KidsMode.isActive) "/api/books/home" else "/api/books/home?v=2")

        fun homeOf(j: JSONObject): BooksHome =
            BooksHome(
                rows =
                    j.optJSONArray("rows").objects().map { r ->
                        BookRow(r.optString("key"), r.optString("title"), r.optJSONArray("tiles").objects().map(::tile))
                    },
                counts = counts(j.optJSONObject("counts")),
                empty = j.optBoolean("empty"),
                canAsk = j.optBoolean("requests"),
                folders =
                    j.optJSONObject("folders")?.let { f ->
                        f
                            .keys()
                            .asSequence()
                            .flatMap { k -> f.optJSONArray(k).strings().asSequence() }
                            .toList()
                    } ?: emptyList(),
            )

        suspend fun library(): BookLibrary {
            val j = helper.getJson("/api/books/library")
            return BookLibrary(
                titles = j.optJSONArray("titles").objects().map(::tile),
                asked = j.optJSONArray("asked").objects().map(::tile),
                counts = counts(j.optJSONObject("counts")),
                words = j.optJSONArray("words").objects().map { BookWord(it.optString("key"), it.optString("label")) },
            )
        }

        /** The page [id] is open on */
        suspend fun leaf(id: String): BookLeaf {
            val j = helper.getJson("/api/books/leaf/" + Uri.encode(id))
            return BookLeaf(
                kind = j.optString("kind"),
                head = j.optString("head"),
                number = j.optString("number"),
                title = j.optString("title"),
                read = j.optString("read"),
                text = j.optString("text"),
                lines =
                    j.optJSONArray("lines").objects().map {
                        BookLeafLine(it.optString("number"), it.optString("title"), it.optString("time"), it.optString("state"))
                    },
                picture = url(j.text("picture")),
            )
        }

        suspend fun series(): List<BookGroup> =
            helper
                .getJson("/api/books/series")
                .optJSONArray("series")
                .objects()
                .map(::group)

        suspend fun authors(): List<BookGroup> =
            helper
                .getJson("/api/books/authors")
                .optJSONArray("authors")
                .objects()
                .map(::group)

        suspend fun title(id: String): BookPage = titleOf(titleJson(id))

        /** A book's page as Tower sends it (kept as-is when the book is saved on the phone) */
        suspend fun titleJson(id: String): JSONObject = helper.getJson("/api/books/title/" + Uri.encode(id))

        fun titleOf(j: JSONObject): BookPage {
            val place = j.optJSONObject("place")
            return BookPage(
                tile = tile(j),
                desc = j.optString("desc"),
                scores =
                    j.optJSONArray("scores").objects().map {
                        BookScore(it.optString("site"), it.optDouble("score", 0.0), it.optInt("outOf", 10))
                    },
                chapters =
                    j.optJSONArray("chapters").objects().map {
                        BookChapter(
                            title = it.optString("title"),
                            index = it.optInt("index"),
                            seconds = it.optInt("seconds"),
                            file = it.optInt("file"),
                            start = it.optDouble("start", 0.0),
                            at = it.optDouble("at", 0.0),
                        )
                    },
                next = j.text("next"),
                narrator = j.optString("narrator"),
                seconds = j.optInt("seconds"),
                secondsLeft = j.optInt("secondsLeft"),
                missing = j.optInt("missing"),
                minutes = j.optInt("minutes"),
                file = j.optString("file"),
                otherId = j.optJSONObject("other")?.text("id"),
                otherKind = j.optJSONObject("other")?.text("kind"),
                placeLine = j.optString("placeLine"),
                handoff = j.optString("handoff").takeIf { it.isNotBlank() && it != "null" },
                moreBy = j.optJSONArray("moreBy").objects().map(::tile),
                moreLike = j.optJSONArray("moreLike").objects().map(::tile),
                canPickCover = j.optBoolean("canPickCover"),
                seriesOrder = j.optJSONArray("seriesOrder").objects().map(::tile),
                where = j.optString("where"),
                left = j.optString("left"),
                rtl = j.optBoolean("rtl"),
                totalVols = j.optInt("totalVols"),
                placePct = place?.optDouble("pct", 0.0)?.toFloat() ?: 0f,
                placeChapter = place?.optInt("chapter", 0) ?: 0,
                placePos = place?.optDouble("pos", 0.0) ?: 0.0,
                placeFile = place?.optInt("file", 0) ?: 0,
                subjects = j.optJSONArray("subjects").strings(),
                fileSeconds =
                    j.optJSONArray("fileSeconds").let { a ->
                        if (a ==
                            null
                        ) {
                            emptyList()
                        } else {
                            (0 until a.length()).map { a.optDouble(it, 0.0) }
                        }
                    },
                placeCpos = place?.optDouble("cpos", 0.0) ?: 0.0,
                volumes =
                    j.optJSONArray("volumes").objects().map {
                        BookVolume(
                            id = it.optString("id"),
                            name = it.optString("name"),
                            title = it.optString("title"),
                            num = it.optDouble("num", 0.0),
                            done = it.optBoolean("done"),
                            progress = it.optDouble("progress", 0.0).toFloat(),
                            current = it.optBoolean("current"),
                            isNew = it.optBoolean("new"),
                            pdf = it.optBoolean("pdf"),
                            source = it.optString("source"),
                            official = it.optBoolean("official"),
                        )
                    },
                unit = j.optString("unit"),
                webtoon = j.optBoolean("webtoon"),
                pubStatus = j.optString("pubStatus"),
                anilist = j.optInt("anilist").takeIf { it > 0 },
                mal = j.optInt("mal").takeIf { it > 0 },
                readTo = j.optInt("readTo"),
                readAll = j.optBoolean("readAll"),
            )
        }

        suspend fun vol(id: String): BookVolInfo {
            val j = helper.getJson("/api/books/vol/" + Uri.encode(id))
            val next = j.optJSONObject("next")
            val mode = j.optJSONObject("mode")
            return BookVolInfo(
                id = j.optString("id"),
                titleId = j.optString("title"),
                series = j.optString("series"),
                name = j.optString("name"),
                pages = j.optInt("pages"),
                pdf = j.optBoolean("pdf"),
                rtl = j.optBoolean("rtl"),
                mode = mode?.text("mode"),
                dir = mode?.text("dir"),
                placePage = j.optJSONObject("place")?.optInt("page", 0) ?: 0,
                nextId = next?.text("id"),
                nextName = next?.text("name"),
                nextCover = url(next?.text("cover")),
                unit = j.optString("unit", "vol"),
                chapterName = j.optString("chapterName"),
                stamp = j.optLong("stamp"),
            )
        }

        /**
         * A page picture of a manga chapter ([width] 0 = full size). Tower shrinks it to about [width] and gets the
         * next three ready. [stamp] changes when the file on Tower does, so a swapped chapter isn't shown from memory.
         */
        fun pageUrl(
            volId: String,
            page: Int,
            width: Int = 0,
            stamp: Long = 0,
        ): String = url("/api/books/vol/$volId/p/$page?v=$stamp" + (if (width > 0) "&w=$width" else ""))!!

        /** The file itself: an ebook, a PDF volume, or chapter [index] of an audiobook */
        fun fileUrl(
            id: String,
            index: Int? = null,
        ): String = url("/api/books/file/$id" + (index?.let { "/$it" } ?: ""))!!

        /** Idea Box 29: the other way of this book (ebook or audiobook) jumps to where you are in this one */
        suspend fun handoff(id: String) {
            helper.postJson("/api/books/handoff/" + Uri.encode(id))
        }

        /** Saves your place (and how long you read or listened since last time) */
        suspend fun savePlace(
            id: String,
            place: JSONObject,
        ) {
            helper.postJson("/api/books/place/" + Uri.encode(id), place)
        }

        suspend fun mark(
            id: String,
            done: Boolean,
            before: Boolean,
        ) {
            helper.postJson("/api/books/mark", JSONObject().put("id", id).put("done", done).put("before", before))
        }

        suspend fun want(
            id: String,
            want: Boolean,
            name: String = "",
            author: String = "",
            cover: String? = null,
            kind: String = "",
        ): Boolean =
            helper
                .postJson(
                    "/api/books/want",
                    JSONObject()
                        .put("id", id)
                        .put("want", want)
                        .put("name", name)
                        .put("author", author)
                        .put("cover", cover ?: JSONObject.NULL)
                        .put("kind", kind),
                ).optBoolean("want")

        suspend fun opened(id: String) {
            helper.postJson("/api/books/opened/" + Uri.encode(id))
        }

        suspend fun sendToPhone(id: String): String = helper.postJson("/api/books/send/" + Uri.encode(id)).optString("words", "Sent.")

        /** Send to Kindle: this profile's Kindle address ("" when not typed yet) */
        suspend fun kindleAddress(): String = helper.getJson("/api/books/kindle").optString("address")

        suspend fun setKindleAddress(address: String) {
            helper.postJson("/api/books/kindle", JSONObject().put("address", address))
        }

        /** Tower emails the EPUB to the Kindle. Tower refuses anything that isn't an EPUB. */
        suspend fun sendToKindle(id: String): String = helper.postJson("/api/books/kindle/" + Uri.encode(id)).optString("words", "Sent.")

        suspend fun stats(): BookStats {
            val j = helper.getJson("/api/books/stats")
            val y = j.optJSONObject("year") ?: JSONObject()
            return BookStats(
                days = j.optJSONArray("days").objects().map { it.optInt("read") to it.optInt("listen") },
                yearReadMinutes = y.optInt("readMinutes"),
                yearListenMinutes = y.optInt("listenMinutes"),
                yearFinished = y.optInt("finished"),
                topAuthors = j.optJSONArray("topAuthors").strings(),
            )
        }

        // ---------- Asking for books ----------

        suspend fun search(text: String): List<BookFound> {
            val j = helper.getJson("/api/books/search?q=" + Uri.encode(text))
            return j.optJSONArray("books").objects().map(::found)
        }

        suspend fun requests(): BookRequests {
            val j = helper.getJsonKept("/api/books/requests")
            return BookRequests(
                mine = j.optJSONArray("mine").objects().map(::request),
                waiting = j.optJSONArray("waiting").objects().map(::request),
                others = j.optJSONArray("others").objects().map(::request),
                connected = j.optBoolean("connected"),
                problems = j.optJSONArray("problems").strings(),
            )
        }

        /** [types] is any of "ebook" and "audiobook". Returns Tower's words. */
        suspend fun ask(
            found: BookFound,
            types: List<String>,
        ): String =
            helper
                .postJson(
                    "/api/books/request",
                    JSONObject()
                        .put("key", found.key)
                        .put("name", found.name)
                        .put("author", found.author)
                        .put("year", found.year ?: JSONObject.NULL)
                        .put("cover", found.cover ?: JSONObject.NULL)
                        .put("types", JSONArray(types)),
                ).optString("words", "Asked for.")

        suspend fun answer(
            id: String,
            yes: Boolean,
        ) {
            helper.postJson("/api/books/answer", JSONObject().put("id", id).put("yes", yes))
        }

        suspend fun retry(id: String) {
            helper.postJson("/api/books/retry/" + Uri.encode(id))
        }

        suspend fun forget(id: String) {
            helper.deleteJson("/api/books/request/" + Uri.encode(id))
        }

        // ---------- Requests > Books rows and details ----------

        suspend fun discover(): BookDiscover = discoverOf(helper.getJsonKept("/api/books/discover"))

        suspend fun genre(slug: String): BookDiscover = discoverOf(helper.getJsonKept("/api/books/discover/genre/" + Uri.encode(slug)))

        suspend fun allGenres(): List<BookGenre> =
            helper
                .getJson("/api/books/discover/genres")
                .optJSONArray("genres")
                .objects()
                .map(::genreOf)

        suspend fun about(
            key: String,
            name: String,
            author: String,
        ): BookAbout {
            val j =
                helper.getJson(
                    "/api/books/about?key=" + Uri.encode(key) + "&name=" + Uri.encode(name) + "&author=" + Uri.encode(author),
                )
            val nyt = j.optJSONObject("nyt")
            val series = j.optJSONObject("series")
            val back = j.optJSONObject("back")
            return BookAbout(
                card = card(j),
                desc = j.optString("desc"),
                genres = j.optJSONArray("genres").strings(),
                score = if (j.isNull("score")) null else j.optDouble("score"),
                votes = j.optInt("votes"),
                scoreFrom = j.text("scoreFrom"),
                nytRank = nyt?.let { if (it.isNull("rank")) null else it.optInt("rank") },
                nytList = nyt?.text("list"),
                nytWeeks = nyt?.optInt("weeks") ?: 0,
                award = j.text("award"),
                facts = j.optJSONArray("facts").objects().map { BookFact(it.optString("label"), it.optString("value")) },
                seriesName = series?.text("name"),
                series =
                    series?.optJSONArray("books").objects().map {
                        BookInSeries(
                            key = it.optString("key"),
                            name = it.optString("name"),
                            pos = it.optInt("pos"),
                            cover = url(it.text("cover")),
                            author = it.optString("author"),
                            have = it.text("have"),
                            asked = it.text("asked"),
                            isThis = it.optBoolean("isThis"),
                        )
                    },
                blurb = back?.optString("blurb").orEmpty(),
                quotes = back?.optJSONArray("quotes").objects().mapNotNull { it.text("text") },
                byAuthor = j.optJSONArray("byAuthor").objects().map(::card),
                likeThis = j.optJSONArray("likeThis").objects().map(::card),
                have = j.text("have"),
                asked = j.text("asked"),
                want = j.optBoolean("want"),
            )
        }

        suspend fun listKeys(): BookListKeys = keysOf(helper.getJson("/api/books/lists/keys"))

        /** Saves one key (the other is left alone). Returns Tower's words and how both look now. */
        suspend fun setListKey(
            which: String,
            value: String,
        ): Pair<String, BookListKeys> {
            val j = helper.postJson("/api/books/lists/keys", JSONObject().put(which, value))
            return j.optString("message") to keysOf(j)
        }

        private fun keysOf(j: JSONObject): BookListKeys {
            val nyt = j.optJSONObject("nyt") ?: JSONObject()
            val hc = j.optJSONObject("hardcover") ?: JSONObject()
            val counts = j.optJSONObject("counts") ?: JSONObject()
            return BookListKeys(
                nytSet = nyt.optBoolean("set"),
                nytOk = if (nyt.isNull("ok") || !nyt.has("ok")) null else nyt.optBoolean("ok"),
                nytProblem = nyt.text("problem"),
                hardcoverSet = hc.optBoolean("set"),
                hardcoverOk = if (hc.isNull("ok") || !hc.has("ok")) null else hc.optBoolean("ok"),
                hardcoverProblem = hc.text("problem"),
                gatheredAt = j.optLong("gatheredAt"),
                nytCount = counts.optInt("nytFiction"),
                topCount = counts.optInt("top10"),
                trendingCount = counts.optInt("trending"),
            )
        }

        private fun discoverOf(j: JSONObject) =
            BookDiscover(
                name = j.text("name"),
                hero = j.optJSONObject("hero")?.let(::card),
                top10 = j.optJSONArray("top10").objects().map(::card),
                rows =
                    j.optJSONArray("rows").objects().map { r ->
                        BookShelf(
                            key = r.optString("key"),
                            title = r.optString("title"),
                            items = r.optJSONArray("items").objects().map(::card),
                            ranked = r.optBoolean("ranked"),
                            genres = r.optJSONArray("genres").objects().map(::genreOf),
                        )
                    },
                missing = j.optJSONArray("missing").strings(),
                gatheredAt = j.optLong("gatheredAt"),
            )

        private fun genreOf(j: JSONObject) = BookGenre(j.optString("slug"), j.optString("name"), j.optString("color", "#B9E36A"))

        private fun card(j: JSONObject) =
            BookCard(
                key = j.optString("key"),
                name = j.optString("name"),
                author = j.optString("author"),
                year = if (j.isNull("year")) null else j.optInt("year").takeIf { it > 0 },
                cover = url(j.text("cover")),
                score = if (j.isNull("score")) null else j.optDouble("score"),
                rank = if (j.isNull("rank")) null else j.optInt("rank").takeIf { it > 0 },
                weeks = j.optInt("weeks"),
                award = j.text("award"),
                audioMinutes = if (j.isNull("audioMinutes")) null else j.optInt("audioMinutes").takeIf { it > 0 },
                asked = j.text("asked"),
                line = j.text("line"),
                desc = j.text("desc"),
                have = j.text("have"),
                audioOnly = j.optBoolean("audioOnly"),
            )

        // ---------- Ben's cover picker and the Kids list ----------

        suspend fun coverChoices(id: String): List<CoverChoice> =
            helper.getJson("/api/books/covers/" + Uri.encode(id)).optJSONArray("covers").objects().map {
                CoverChoice(it.optString("url"), it.text("thumb") ?: it.optString("url"), it.optString("label"), it.optString("edition"))
            }

        /** [all] = every volume or book of the series gets the same edition's cover */
        suspend fun pickCover(
            id: String,
            choice: CoverChoice,
            all: Boolean,
        ): String =
            helper
                .postJson(
                    "/api/books/cover",
                    JSONObject()
                        .put(
                            "id",
                            id,
                        ).put("url", choice.url)
                        .put("edition", choice.edition)
                        .put("scope", if (all) "all" else "one"),
                ).optString("words", "Cover changed.")

        suspend fun resetCover(id: String) {
            helper.deleteJson("/api/books/cover/" + Uri.encode(id))
        }

        suspend fun kidsList(): List<KidsBook> =
            helper.getJson("/api/books/kids").optJSONArray("titles").objects().map {
                KidsBook(
                    it.optString("id"),
                    it.optString("name"),
                    it.optString("author"),
                    it.optString("kind"),
                    it.optBoolean("allowed"),
                    url(it.text("cover")),
                )
            }

        suspend fun kidsAllow(
            id: String,
            allowed: Boolean,
        ) {
            helper.postJson("/api/books/kids", JSONObject().put("id", id).put("allowed", allowed))
        }

        suspend fun rescan(): String = helper.postJson("/api/books/rescan").optString("words")

        // ---------- reading the answers ----------

        private fun tile(j: JSONObject) =
            BookTile(
                id = j.optString("id"),
                kind = j.optString("kind", "book"),
                name = j.optString("name"),
                author = j.optString("author"),
                series = j.optString("series"),
                seriesIndex = if (j.isNull("seriesIndex")) null else j.optDouble("seriesIndex"),
                year = if (j.isNull("year")) null else j.optInt("year").takeIf { it > 0 },
                cover = url(j.text("cover")),
                added = j.optLong("added"),
                status = j.optString("status", "not"),
                progress = j.optDouble("progress", 0.0).toFloat(),
                line = j.optString("line"),
                isNew = j.optBoolean("new"),
                newCount = j.optInt("newCount"),
                want = j.optBoolean("want"),
                linked = j.text("linked"),
                readable = j.optBoolean("readable", true),
                genres = j.optJSONArray("genres").strings(),
                lastAt = j.optLong("lastAt"),
                notHere = j.optBoolean("notHere"),
                sent = j.optBoolean("sent"),
                unit = j.optString("unit"),
                about = j.optString("about"),
                where = j.optString("where"),
                left = j.optString("left"),
                why = j.optString("why"),
                ask = j.optBoolean("ask"),
                asked = j.optString("asked"),
                pages = j.optInt("pages"),
                words = j.optJSONArray("words").strings(),
            )

        private fun group(j: JSONObject) =
            BookGroup(
                name = j.optString("name"),
                kind = j.optString("kind"),
                cover = url(j.text("cover")),
                line = j.optString("line"),
                titles = j.optJSONArray("titles").objects().map(::tile),
                order = j.optJSONArray("order").objects().map(::tile),
                started = j.optBoolean("started"),
                lastAt = j.optLong("lastAt"),
                read = j.optInt("read"),
            )

        private fun found(j: JSONObject) =
            BookFound(
                key = j.optString("key"),
                name = j.optString("name"),
                author = j.optString("author"),
                year = if (j.isNull("year")) null else j.optInt("year"),
                cover = j.text("cover"),
                score = if (j.isNull("score")) null else j.optDouble("score"),
                volumes = if (j.isNull("volumes")) null else j.optInt("volumes"),
                have = j.text("have"),
                asked = j.text("asked"),
            )

        private fun request(j: JSONObject) =
            BookRequest(
                id = j.optString("id"),
                key = j.optString("key"),
                name = j.optString("name"),
                author = j.optString("author"),
                cover = j.text("cover"),
                types = j.optJSONArray("types").strings(),
                state = j.optString("state"),
                words = j.optString("words"),
                titleId = j.text("title"),
                who = j.optString("who"),
                canRetry = j.optBoolean("canRetry"),
                problem = j.text("problem"),
            )

        // ---------- Requests > Manga (AniList lists; a yes goes to Harbor) ----------

        suspend fun mangaDiscover(): MangaDiscover {
            val j = helper.getJsonKept("/api/books/manga/discover")
            return MangaDiscover(
                rows =
                    j.optJSONArray("rows").objects().map { r ->
                        r.optString("name") to r.optJSONArray("items").objects().map(::mangaCard)
                    },
                genres = j.optJSONArray("genres").strings(),
            )
        }

        suspend fun mangaGenre(genre: String): List<BookCard> =
            helper
                .getJson("/api/books/manga/genre?g=" + Uri.encode(genre))
                .optJSONArray("items")
                .objects()
                .map(::mangaCard)

        suspend fun mangaSearch(text: String): List<BookCard> =
            helper
                .getJson("/api/books/manga/search?q=" + Uri.encode(text))
                .optJSONArray("items")
                .objects()
                .map(::mangaCard)

        suspend fun mangaAbout(id: Int): MangaAbout {
            val j = helper.getJsonKept("/api/books/manga/title/$id")
            return MangaAbout(
                card = mangaCard(j),
                author = j.optString("author"),
                story = j.optString("story"),
                status = j.optString("status"),
                chapters = if (j.isNull("chapters")) null else j.optInt("chapters"),
                volumes = if (j.isNull("volumes")) null else j.optInt("volumes"),
                genres = j.optJSONArray("genres").strings(),
                otherName = j.optJSONArray("names").strings().getOrNull(1),
                askState = j.text("askState"),
                more = j.optJSONArray("more").objects().map(::mangaCard),
            )
        }

        suspend fun mangaRequests(): BookRequests {
            val j = helper.getJsonKept("/api/books/manga/requests")
            return BookRequests(
                mine = j.optJSONArray("mine").objects().map(::mangaRequest),
                waiting = j.optJSONArray("waiting").objects().map(::mangaRequest),
                others = j.optJSONArray("others").objects().map(::mangaRequest),
                connected = true,
                problems = emptyList(),
            )
        }

        suspend fun mangaAsk(id: Int): String =
            helper.postJson("/api/books/manga/ask", JSONObject().put("id", id)).optString("words", "Asked for.")

        suspend fun mangaAnswer(
            id: String,
            yes: Boolean,
        ) {
            helper.postJson("/api/books/manga/answer", JSONObject().put("id", id).put("yes", yes))
        }

        suspend fun mangaRetry(id: String) {
            helper.postJson("/api/books/manga/requests/" + Uri.encode(id) + "/retry")
        }

        /** An AniList manga as a cover card ("al:<number>"), with its year and AniList score as the small line */
        private fun mangaCard(j: JSONObject) =
            BookCard(
                key = "al:" + j.optInt("id"),
                name = j.optString("name"),
                author =
                    listOfNotNull(
                        if (j.isNull("year")) null else j.optInt("year").toString(),
                        // Calm R7: MyAnimeList's score first (Tower says which site it came from), then AniList's
                        if (j.isNull("score")) {
                            null
                        } else {
                            "%.1f %s".format(j.optDouble("score"), if (j.optString("scoreFrom") == "mal") MAL_WORD else "AniList")
                        },
                        mangaAlSecond(j)?.let { "%.1f AniList".format(it) },
                    ).joinToString(" · "),
                year = if (j.isNull("year")) null else j.optInt("year"),
                cover = j.text("cover"),
                score = if (j.isNull("score")) null else j.optDouble("score"),
                rank = null,
                weeks = 0,
                award = null,
                audioMinutes = null,
                asked = j.text("asked"),
                line = null,
                desc = j.text("desc"),
                have = j.text("here"),
                audioOnly = false,
                scoreAl = mangaAlSecond(j),
            )

        /** AniList's score when MyAnimeList's is the main one (so both show, MyAnimeList first) */
        private fun mangaAlSecond(j: JSONObject): Double? =
            if (j.optString("scoreFrom") == "mal" && !j.isNull("alScore")) {
                j.optDouble("alScore").takeIf { !it.isNaN() && it > 0 }
            } else {
                null
            }

        private fun mangaRequest(j: JSONObject) =
            BookRequest(
                id = j.optString("id"),
                key = "al:" + j.optInt("anilist"),
                name = j.optString("name"),
                author = "",
                cover = j.text("cover"),
                types = listOf("manga"),
                // Harbor getting it shows as Getting it
                state = j.optString("state").let { if (it == "sent" || it == "getting") "downloading" else it },
                words = j.optString("words"),
                titleId = j.text("title"),
                who = j.optString("who"),
                canRetry = j.optBoolean("canRetry"),
                problem = j.text("note"),
            )

        private fun counts(j: JSONObject?): Map<String, Int> =
            j?.let { o -> o.keys().asSequence().associateWith { o.optInt(it) } } ?: emptyMap()
    }

/** Requests > Manga: the lists from AniList and its genres */
data class MangaDiscover(
    val rows: List<Pair<String, List<BookCard>>>,
    val genres: List<String>,
)

/** Requests > Manga: one manga's page */
data class MangaAbout(
    val card: BookCard,
    val author: String,
    val story: String,
    val status: String,
    val chapters: Int?,
    val volumes: Int?,
    val genres: List<String>,
    val otherName: String?,
    /** waiting, sent, getting, cant ... when someone already asked */
    val askState: String?,
    val more: List<BookCard>,
)

private fun JSONObject.text(key: String): String? = if (isNull(key)) null else optString(key).takeIf { it.isNotBlank() && it != "null" }

private fun JSONArray?.objects(): List<JSONObject> = if (this == null) emptyList() else (0 until length()).mapNotNull { optJSONObject(it) }

private fun JSONArray?.strings(): List<String> = if (this == null) emptyList() else (0 until length()).map { optString(it) }

/** How a manga card names a MyAnimeList score ("8.7 MyAnimeList") */
const val MAL_WORD = "MyAnimeList"
