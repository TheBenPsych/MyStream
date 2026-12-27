package com.github.damontecres.wholphin.ui.search

import com.github.damontecres.wholphin.data.model.BaseItem
import com.github.damontecres.wholphin.data.model.DiscoverItem
import com.github.damontecres.wholphin.data.model.SeerrAvailability
import com.github.damontecres.wholphin.data.model.SeerrItemType
import com.github.damontecres.wholphin.services.BookTile
import org.jellyfin.sdk.model.api.BaseItemKind

/*
 * One Search (Ben 2026-12-26, "throw out everything we know now"): one row per kind of thing. What is on Glowfin and
 * what can be asked for stand side by side in that row, the closest name first and names that are just as close in the
 * order they came out. The row that fits the words best is on top.
 */

/** The kinds of rows, in the order they show when none fits better than another */
internal enum class SearchKind(
    val title: String,
    val forKids: Boolean = true,
) {
    TITLES("Movies and shows"),
    MUSIC("Music", forKids = false),
    BOOKS("Books and manga", forKids = false),
    PEOPLE("People", forKids = false),
    LIVE_TV("Live TV", forKids = false),
    GAMES("Games", forKids = false),

    /** Under the results of a name that was spelled wrong: titles like the one it found */
    MORE_LIKE("More like"),
}

internal data class SearchRowData(
    val kind: SearchKind,
    val title: String,
    val lines: List<ResultLine>,
)

/** Something that isn't on Glowfin yet */
internal sealed interface AskEntry {
    val key: String
    val title: String

    data class Title(
        val item: DiscoverItem,
    ) : AskEntry {
        // Movies and shows are numbered apart, so the kind is part of the name (bug batch 1, N1: a movie and a show with
        // the same number in one search closed Glowfin)
        override val key get() = "a-${item.type.name}-${item.id}"
        override val title get() = item.title.orEmpty()
    }

    data class Music(
        val item: SearchMusicAsk,
    ) : AskEntry {
        override val key get() = "m-${item.key}"
        override val title get() = item.title
    }

    /** A book or manga */
    data class Read(
        val item: SearchReadAsk,
    ) : AskEntry {
        override val key get() = "r-${item.key}"
        override val title get() = item.title
    }
}

/** One cover: something on Glowfin, a game, a book, or something to ask for */
internal sealed interface ResultLine {
    val key: String

    /** What its name is compared with the typed words by */
    val name: String

    data class Item(
        val item: BaseItem,
    ) : ResultLine {
        override val key get() = "i-${item.id}"
        override val name get() = item.title ?: item.name.orEmpty()
    }

    data class Game(
        val game: SearchGame,
    ) : ResultLine {
        override val key get() = "g-${game.key}"
        override val name get() = game.title
    }

    data class Book(
        val book: BookTile,
    ) : ResultLine {
        override val key get() = "b-${book.id}"
        override val name get() = book.name
    }

    data class Ask(
        val entry: AskEntry,
    ) : ResultLine {
        override val key get() = entry.key
        override val name get() = entry.title
    }
}

/** Everything one search found, before it is put in rows */
internal data class SearchFound(
    val words: String,
    val items: List<BaseItem> = emptyList(),
    val ask: List<DiscoverItem> = emptyList(),
    val music: List<SearchMusicAsk> = emptyList(),
    val read: List<SearchReadAsk> = emptyList(),
    val books: List<BookTile> = emptyList(),
    val games: List<SearchGame> = emptyList(),
    /** What an idea like "funny 90s movies" was understood as */
    val plainWords: String? = null,
    /** Requests couldn't be reached (so "nothing to ask for" isn't what happened) */
    val askFailed: Boolean = false,
    /** Tower itself couldn't be reached */
    val failed: Boolean = false,
    val moreLike: String? = null,
    val more: List<ResultLine> = emptyList(),
)

internal val MUSIC_KINDS =
    setOf(BaseItemKind.AUDIO, BaseItemKind.MUSIC_ALBUM, BaseItemKind.MUSIC_ARTIST, BaseItemKind.PLAYLIST)

private val TITLE_KINDS = setOf(BaseItemKind.MOVIE, BaseItemKind.SERIES, BaseItemKind.BOX_SET, BaseItemKind.EPISODE)
private val LIVE_KINDS = setOf(BaseItemKind.TV_CHANNEL, BaseItemKind.LIVE_TV_PROGRAM, BaseItemKind.TV_PROGRAM)

/** For matching names: no capitals, accents, brackets or punctuation, and "&" is "and" */
internal fun plainTitle(text: String?): String = searchPlain(text.orEmpty().replace("&", " and ").replace(BRACKETS, " "))

private val BRACKETS = Regex("[(\\[].*?[)\\]]")

/** How well a name fits the typed words: smaller is closer */
internal object Closeness {
    /** The very name (a "The" in front doesn't matter) */
    const val EXACT = 0

    /** Starts with the words, whole ("harbor lights" for "harbor") */
    const val STARTS = 1

    /** Starts with the letters ("harbors" for "harbor", or a word that isn't finished yet) */
    const val STARTS_PART = 2

    /** A word further along starts with them */
    const val INSIDE = 3
    const val SOMEWHERE = 4

    /** The name doesn't have them (found by its story, another name it has, or a close spelling) */
    const val NONE = 5

    fun of(
        name: String?,
        words: String,
    ): Int = between(plainTitle(name), plainTitle(words))

    /** The same for names that went through [plainTitle] already */
    fun between(
        name: String,
        words: String,
    ): Int {
        if (words.isEmpty() || name.isEmpty()) return NONE
        val short = name.removePrefix("the ")
        val typed = words.removePrefix("the ")
        return when {
            short == typed || name == words -> EXACT
            short.startsWith("$typed ") || name.startsWith("$words ") -> STARTS
            short.startsWith(typed) || name.startsWith(words) -> STARTS_PART
            name.contains(" $words") -> INSIDE
            name.contains(words) -> SOMEWHERE
            else -> NONE
        }
    }
}

/** A cover with what it is sorted by */
private class Placed(
    val line: ResultLine,
    /** Smaller goes first */
    val place: Int,
    /** Then this: the year it came out, or its place in the list it came from */
    val then: Int,
)

/** Puts what was found in rows. No screen and no Tower in here, so it runs away from the screen's own thread. */
internal fun searchRows(
    found: SearchFound,
    kids: Boolean,
): List<SearchRowData> {
    val words = plainTitle(found.words)
    val rows =
        listOf(
            SearchKind.TITLES to titleLines(found, words, kids),
            SearchKind.MUSIC to musicLines(found, words),
            SearchKind.BOOKS to bookLines(found, words),
            SearchKind.PEOPLE to found.items.filter { it.type == BaseItemKind.PERSON }.map { ResultLine.Item(it) },
            SearchKind.LIVE_TV to found.items.filter { it.type in LIVE_KINDS }.map { ResultLine.Item(it) },
            SearchKind.GAMES to found.games.map { ResultLine.Game(it) },
        ).filter { (kind, lines) -> lines.isNotEmpty() && (!kids || kind.forKids) }
            .sortedBy { (kind, lines) -> rowPlace(kind, lines, words) }
            .map { (kind, lines) -> SearchRowData(kind, kind.title, lines.distinctBy { it.key }) }
    if (found.more.isEmpty() || found.moreLike == null) return rows
    val shown = rows.flatMapTo(HashSet()) { row -> row.lines.map { it.key } }
    val more = found.more.distinctBy { it.key }.filter { it.key !in shown }
    return if (more.isEmpty()) rows else rows + SearchRowData(SearchKind.MORE_LIKE, "More like ${found.moreLike}", more)
}

/** Which row goes on top: the one with the closest name in it. Movies and shows win when it's as good as even. */
private fun rowPlace(
    kind: SearchKind,
    lines: List<ResultLine>,
    words: String,
): Int {
    val best = lines.minOf { Closeness.between(plainTitle(it.name), words) }
    if (kind == SearchKind.TITLES) return if (best <= Closeness.STARTS_PART) best else Closeness.INSIDE
    // Half a word is nearly always the exact name of some song or book, so only a whole name that means something counts
    val sure =
        best == Closeness.EXACT &&
            when (kind) {
                SearchKind.MUSIC -> {
                    lines.any {
                        it is ResultLine.Item && it.item.type != BaseItemKind.AUDIO &&
                            Closeness.between(plainTitle(it.name), words) == Closeness.EXACT
                    }
                }

                SearchKind.BOOKS, SearchKind.PEOPLE -> {
                    ' ' in words
                }

                else -> {
                    true
                }
            }
    return if (sure) Closeness.EXACT else maxOf(best, Closeness.STARTS_PART) + 1
}

private fun titleLines(
    found: SearchFound,
    words: String,
    kids: Boolean,
): List<ResultLine> {
    val owned =
        found.items.filter { it.type in TITLE_KINDS }.mapIndexed { index, item ->
            val close = Closeness.of(item.title ?: item.name, found.words)
            val after =
                when (item.type) {
                    BaseItemKind.EPISODE -> EPISODES_PLACE

                    // A set of movies stands behind the movies that are just as close
                    BaseItemKind.BOX_SET -> 5

                    else -> 0
                }
            Placed(ResultLine.Item(item), close * STEP + after, thenBy(close, item.data.productionYear, index))
        }
    if (kids) return owned.inPlace()
    val wanted =
        found.ask.filter {
            (it.type == SeerrItemType.MOVIE || it.type == SeerrItemType.TV) && it.availability != SeerrAvailability.AVAILABLE
        }
    // Covers that share a name say which is which: the year and the country
    val shared = wanted.groupingBy { plainTitle(it.title) }.eachCount()
    val ask =
        wanted.mapIndexed { index, item ->
            val close = Closeness.of(item.title, found.words)
            val which =
                if ((shared[plainTitle(item.title)] ?: 0) > 1) {
                    listOfNotNull(item.releaseDate?.year?.toString(), item.country).joinToString(" · ").ifEmpty { null }
                } else {
                    null
                }
            val place =
                when {
                    // The very name: yours first, then the best known one to ask for
                    close == Closeness.EXACT -> 1

                    // The film series is mixed in by year. Names hardly anyone knows would bury it, so they stay behind.
                    index < WELL_KNOWN && close != Closeness.NONE -> close * STEP

                    else -> LITTLE_KNOWN_PLACE + close * STEP
                }
            Placed(ResultLine.Ask(AskEntry.Title(item.copy(which = which))), place, thenBy(close, item.releaseDate?.year, index))
        }
    return (owned + ask).inPlace()
}

/** Names just as close read in the order they came out; the very name, and loose finds, keep the order they were found in */
private fun thenBy(
    close: Int,
    year: Int?,
    index: Int,
): Int = if (close == Closeness.EXACT || close == Closeness.NONE) index else year ?: Int.MAX_VALUE

private fun musicLines(
    found: SearchFound,
    words: String,
): List<ResultLine> {
    val mine = found.items.filter { it.type in MUSIC_KINDS }
    val have =
        mine.mapTo(HashSet()) { plainTitle(it.title ?: it.name) + "|" + plainTitle(it.data.albumArtist ?: it.data.artists?.firstOrNull()) }
    val owned =
        mine.mapIndexed { index, item ->
            val kind =
                when (item.type) {
                    BaseItemKind.MUSIC_ARTIST -> 0
                    BaseItemKind.MUSIC_ALBUM -> 1
                    BaseItemKind.PLAYLIST -> 2
                    else -> 3
                }
            Placed(ResultLine.Item(item), Closeness.of(item.title ?: item.name, found.words) * STEP + kind, index)
        }
    val ask =
        found.music
            .filter { (plainTitle(it.title) + "|" + plainTitle(it.artist)) !in have }
            .mapIndexed { index, item ->
                Placed(ResultLine.Ask(AskEntry.Music(item)), Closeness.between(plainTitle(item.title), words) * STEP + 4, index)
            }
    return (owned + ask).inPlace()
}

private fun bookLines(
    found: SearchFound,
    words: String,
): List<ResultLine> {
    val here = found.books.mapTo(HashSet()) { it.id }
    val owned =
        found.books.mapIndexed { index, book ->
            Placed(ResultLine.Book(book), Closeness.between(plainTitle(book.name), words) * STEP, index)
        }
    val ask =
        found.read
            .filter { it.have == null || it.have !in here }
            // Books and manga take turns where they are just as close
            .groupBy { it.manga }
            .values
            .flatMap { list ->
                list.mapIndexed { index, item ->
                    Placed(ResultLine.Ask(AskEntry.Read(item)), Closeness.between(plainTitle(item.title), words) * STEP + 1, index)
                }
            }
    return (owned + ask).inPlace()
}

private fun List<Placed>.inPlace(): List<ResultLine> = sortedWith(compareBy({ it.place }, { it.then })).map { it.line }

/** True when some name found really has the typed words in it, so they were spelled right */
internal fun SearchFound.spelledRight(): Boolean {
    if (plainWords != null) return true
    val typed = plainTitle(words)

    fun has(name: String?) = Closeness.between(plainTitle(name), typed) != Closeness.NONE
    return items.any { has(it.title ?: it.name) } || ask.any { has(it.title) } ||
        books.any { has(it.name) || has(it.author) || has(it.series) } ||
        games.any { has(it.title) } || music.any { has(it.title) || has(it.artist) } || read.any { has(it.title) || has(it.author) }
}

/**
 * Rows that change while you look at them (a slower answer came in): every cover and every row keeps its place, and
 * what is new goes to the end of its row, or underneath.
 */
internal fun keepPlaces(
    shown: List<SearchRowData>,
    now: List<SearchRowData>,
): List<SearchRowData> {
    if (shown.isEmpty()) return now
    val byKind = now.associateBy { it.kind }
    val kept =
        shown.mapNotNull { old ->
            val row = byKind[old.kind] ?: return@mapNotNull null
            val lines = row.lines.associateBy { it.key }
            val before = old.lines.mapNotNull { lines[it.key] }
            val known = before.mapTo(HashSet()) { it.key }
            row.copy(lines = before + row.lines.filter { it.key !in known })
        }
    val here = kept.mapTo(HashSet()) { it.kind }
    return kept + now.filter { it.kind !in here }
}

private const val STEP = 10
private const val EPISODES_PLACE = 100
private const val LITTLE_KNOWN_PLACE = 60

/** How many of the titles to ask for are well known enough to stand between your own */
private const val WELL_KNOWN = 14
