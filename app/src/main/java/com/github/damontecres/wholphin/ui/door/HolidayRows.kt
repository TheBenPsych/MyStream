package com.github.damontecres.wholphin.ui.door

import com.github.damontecres.wholphin.data.model.BaseItem
import org.jellyfin.sdk.model.api.BaseItemKind
import java.text.Normalizer
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.temporal.TemporalAdjusters
import java.util.UUID

/**
 * Ben 2026-12-02: a holiday row on Home, Movies and Shows ("Christmas all of December"). Only a row of titles:
 * none of the old holiday looks, icons, greetings or countdowns (those were removed for good in Nov 2026).
 *
 * A title gets in only when it really fits the holiday:
 * - [titles]: hand-picked movies and shows, matched by their exact name
 * - [tags]: TMDB keywords (Jellyfin keeps them as tags), such as "christmas"
 * - [nameWords]: whole words in the title's name, such as "Christmas" or "Santa"
 * - [episodeWords]: words in an episode's name, which brings in a show's Christmas episode
 * - [genres]: only for holidays that really are a genre (Halloween = horror, Valentine's = romance), added last
 */
data class Holiday(
    val key: String,
    val rowName: String,
    val titles: List<String> = emptyList(),
    val tags: List<String> = emptyList(),
    val nameWords: List<String> = emptyList(),
    val episodeWords: List<String> = emptyList(),
    val genres: List<String> = emptyList(),
) {
    private val pickedKeys by lazy { titles.map { plainName(it) }.toSet() }

    /** True when [name] is one of the hand-picked [titles] */
    fun isPicked(name: String?): Boolean = name != null && plainName(name) in pickedKeys

    /** True when [name] has one of [words] in it as a whole word (or words) */
    fun hasWord(
        name: String?,
        words: List<String> = nameWords,
    ): Boolean {
        if (name == null || words.isEmpty()) return false
        val padded = " ${plainName(name, keepThe = true)} "
        return words.any { padded.contains(" ${plainName(it, keepThe = true)} ") }
    }

    companion object {
        /**
         * "The Muppet Christmas Carol!" and "muppet christmas carol" match: lower case, no accents, no punctuation,
         * "&" = "and", and a leading "The"/"A" is ignored.
         */
        fun plainName(
            title: String,
            keepThe: Boolean = false,
        ): String {
            val plain =
                Normalizer
                    .normalize(title, Normalizer.Form.NFD)
                    .replace(Regex("\\p{M}+"), "")
                    .lowercase()
                    .replace("&", " and ")
                    .replace("'", "")
                    .replace("’", "")
                    .replace(Regex("[^a-z0-9]+"), " ")
                    .trim()
            return if (keepThe) plain else plain.replace(Regex("^(the|a|an) "), "")
        }

        val CHRISTMAS =
            Holiday(
                key = "christmas",
                rowName = "Christmas movies and specials",
                tags = listOf("christmas", "christmas eve", "santa claus", "christmas party", "christmas tree", "christmas carol"),
                nameWords = listOf("Christmas", "Xmas", "Santa", "Grinch", "Scrooge", "Noelle", "Reindeer", "Christmastime"),
                episodeWords = listOf("Christmas", "Xmas", "Santa", "Christmukkah", "Grinch", "Scrooge", "Reindeer", "Christmastime"),
                titles =
                    listOf(
                        "Elf",
                        "Home Alone",
                        "Home Alone 2: Lost in New York",
                        "Die Hard",
                        "The Polar Express",
                        "Love Actually",
                        "Klaus",
                        "Arthur Christmas",
                        "Jingle All the Way",
                        "Gremlins",
                        "It's a Wonderful Life",
                        "Miracle on 34th Street",
                        "The Holiday",
                        "Scrooged",
                        "Rise of the Guardians",
                        "Frosty the Snowman",
                        "Krampus",
                        "Violent Night",
                        "White Christmas",
                        "Holiday Inn",
                        "Fred Claus",
                        "Deck the Halls",
                        "Jack Frost",
                        "The Nightmare Before Christmas",
                        "Trading Places",
                        "Spirited",
                        "Single All the Way",
                        "Dash & Lily",
                        "Happiest Season",
                        "The Family Stone",
                        "Better Watch Out",
                        "Batman Returns",
                        "Red One",
                        "Carol",
                        "The Night Before",
                        "Bad Santa",
                        "The Santa Clause",
                        "Joyeux Noel",
                        "Tokyo Godfathers",
                        "Get Santa",
                        "Prancer",
                        "Babes in Toyland",
                        "Mixed Nuts",
                        "Surviving Christmas",
                    ),
            )

        val NEW_YEAR =
            Holiday(
                key = "newyear",
                rowName = "New Year's Eve",
                tags = listOf("new year's eve", "new year's party", "new year", "new year's day"),
                nameWords = listOf("New Year", "New Year's", "New Years"),
                episodeWords = listOf("New Year", "New Year's", "New Years", "Auld Lang Syne"),
                titles =
                    listOf(
                        "When Harry Met Sally...",
                        "New Year's Eve",
                        "Holiday Inn",
                        "The Apartment",
                        "Trading Places",
                        "Strange Days",
                        "200 Cigarettes",
                        "The Poseidon Adventure",
                        "Four Rooms",
                        "Sunset Boulevard",
                        "The Hudsucker Proxy",
                        "About Time",
                        "Bridget Jones's Diary",
                        "Peter's Friends",
                    ),
            )

        val VALENTINES =
            Holiday(
                key = "valentines",
                rowName = "Valentine's Day",
                tags = listOf("valentine's day", "valentine"),
                nameWords = listOf("Valentine", "Valentine's"),
                episodeWords = listOf("Valentine", "Valentine's"),
                genres = listOf("Romance"),
                titles =
                    listOf(
                        "Valentine's Day",
                        "When Harry Met Sally...",
                        "The Notebook",
                        "Pride & Prejudice",
                        "Notting Hill",
                        "Sleepless in Seattle",
                        "You've Got Mail",
                        "Crazy, Stupid, Love.",
                        "10 Things I Hate About You",
                        "La La Land",
                        "Before Sunrise",
                        "The Princess Bride",
                        "Titanic",
                        "Eternal Sunshine of the Spotless Mind",
                        "Love Actually",
                    ),
            )

        val ST_PATRICKS =
            Holiday(
                key = "stpatricks",
                rowName = "St. Patrick's Day",
                tags = listOf("st. patrick's day", "saint patrick's day", "leprechaun", "ireland", "irish"),
                nameWords = listOf("Leprechaun", "Irish", "Ireland", "St. Patrick's", "Patrick's Day"),
                episodeWords = listOf("St. Patrick's", "Saint Patrick", "Patrick's Day", "Leprechaun"),
                titles =
                    listOf(
                        "The Secret of Kells",
                        "Song of the Sea",
                        "Wolfwalkers",
                        "Darby O'Gill and the Little People",
                        "The Quiet Man",
                        "The Commitments",
                        "Sing Street",
                        "The Banshees of Inisherin",
                        "Waking Ned Devine",
                        "Waking Ned",
                        "P.S. I Love You",
                        "Leap Year",
                        "Brooklyn",
                        "Once",
                        "Belfast",
                        "Derry Girls",
                        "The Boondock Saints",
                        "Finian's Rainbow",
                        "The Wind That Shakes the Barley",
                        "Michael Collins",
                        "In Bruges",
                    ),
            )

        val EASTER =
            Holiday(
                key = "easter",
                rowName = "Easter",
                tags = listOf("easter", "easter bunny", "easter egg hunt"),
                nameWords = listOf("Easter"),
                episodeWords = listOf("Easter"),
                titles =
                    listOf(
                        "Hop",
                        "Peter Rabbit",
                        "Peter Rabbit 2: The Runaway",
                        "Rise of the Guardians",
                        "Here Comes Peter Cottontail",
                        "It's the Easter Beagle, Charlie Brown",
                        "Easter Parade",
                        "The Velveteen Rabbit",
                        "Zootopia",
                        "The Tale of Peter Rabbit",
                        "Charlotte's Web",
                        "Babe",
                    ),
            )

        val FOURTH_OF_JULY =
            Holiday(
                key = "july4",
                rowName = "Fourth of July",
                tags = listOf("independence day", "fourth of july", "4th of july", "american revolution", "founding fathers"),
                nameWords = listOf("Independence Day", "Fourth of July", "4th of July"),
                episodeWords = listOf("Independence Day", "Fourth of July", "4th of July"),
                titles =
                    listOf(
                        "Independence Day",
                        "Independence Day: Resurgence",
                        "Jaws",
                        "Captain America: The First Avenger",
                        "National Treasure",
                        "National Treasure: Book of Secrets",
                        "Hamilton",
                        "Born on the Fourth of July",
                        "The Patriot",
                        "Top Gun",
                        "Top Gun: Maverick",
                        "The Sandlot",
                        "Yankee Doodle Dandy",
                        "1776",
                        "Air Force One",
                        "Mr. Smith Goes to Washington",
                        "Apollo 13",
                        "Lincoln",
                        "John Adams",
                        "Liberty's Kids",
                        "Glory",
                    ),
            )

        val HALLOWEEN =
            Holiday(
                key = "halloween",
                rowName = "Halloween",
                tags = listOf("halloween", "trick or treating", "haunted house", "jack o'lantern"),
                nameWords = listOf("Halloween", "Halloweentown"),
                episodeWords = listOf("Halloween", "Treehouse of Horror", "Trick or Treat", "Spooky", "Haunted"),
                genres = listOf("Horror"),
                titles =
                    listOf(
                        "Hocus Pocus",
                        "Hocus Pocus 2",
                        "It's the Great Pumpkin, Charlie Brown",
                        "Halloweentown",
                        "Trick 'r Treat",
                        "The Nightmare Before Christmas",
                        "Casper",
                        "Beetlejuice",
                        "Beetlejuice Beetlejuice",
                        "Ghostbusters",
                        "The Addams Family",
                        "Addams Family Values",
                        "Hotel Transylvania",
                        "Coraline",
                        "ParaNorman",
                        "Monster House",
                        "Goosebumps",
                        "Practical Magic",
                        "Corpse Bride",
                        "Frankenweenie",
                        "Coco",
                        "The Witches",
                        "Wednesday",
                    ),
            )

        val THANKSGIVING =
            Holiday(
                key = "thanksgiving",
                rowName = "Thanksgiving",
                tags = listOf("thanksgiving"),
                nameWords = listOf("Thanksgiving", "Friendsgiving"),
                episodeWords = listOf("Thanksgiving", "Friendsgiving", "Turkey"),
                titles =
                    listOf(
                        "Planes, Trains and Automobiles",
                        "A Charlie Brown Thanksgiving",
                        "Free Birds",
                        "Home for the Holidays",
                        "Pieces of April",
                        "Dutch",
                        "Addams Family Values",
                        "The Ice Storm",
                        "Hannah and Her Sisters",
                        "Scent of a Woman",
                        "Friendsgiving",
                        "Thanksgiving",
                    ),
            )

        /**
         * The holiday whose row shows on [date], or null (then there's no row at all). Christmas has the whole of
         * December up to Boxing Day (Ben), Halloween the whole of October, the others the days around them.
         */
        fun forDate(date: LocalDate): Holiday? {
            val m = date.monthValue
            val d = date.dayOfMonth
            val easterDay = easter(date.year)
            val thanksgiving =
                LocalDate.of(date.year, 11, 1).with(TemporalAdjusters.dayOfWeekInMonth(4, DayOfWeek.THURSDAY))
            return when {
                m == 12 && d <= 26 -> CHRISTMAS
                (m == 12 && d >= 27) || (m == 1 && d == 1) -> NEW_YEAR
                m == 2 && d <= 14 -> VALENTINES
                m == 3 && d in 10..17 -> ST_PATRICKS
                !date.isBefore(easterDay.minusDays(7)) && !date.isAfter(easterDay) -> EASTER
                (m == 6 && d >= 27) || (m == 7 && d <= 4) -> FOURTH_OF_JULY
                m == 10 -> HALLOWEEN
                !date.isBefore(thanksgiving.minusDays(10)) && !date.isAfter(thanksgiving) -> THANKSGIVING
                else -> null
            }
        }

        /** Easter Sunday (Gregorian calendar, the "anonymous" method) */
        fun easter(year: Int): LocalDate {
            val a = year % 19
            val b = year / 100
            val c = year % 100
            val d = b / 4
            val e = b % 4
            val f = (b + 8) / 25
            val g = (b - f + 1) / 3
            val h = (19 * a + b - d - g + 15) % 30
            val i = c / 4
            val k = c % 4
            val l = (32 + 2 * e + 2 * i - h - k) % 7
            val m = (a + 11 * h + 22 * l) / 451
            val month = (h + l - 7 * m + 114) / 31
            val day = ((h + l - 7 * m + 114) % 31) + 1
            return LocalDate.of(year, month, day)
        }

        /** The small chip on an episode's cover in the holiday row: "S2 E10", or "Special" for season 0 */
        fun episodeChip(item: BaseItem): String? {
            if (item.type != BaseItemKind.EPISODE) return null
            val s = item.data.parentIndexNumber
            val e = item.data.indexNumber
            return when {
                s == 0 || s == null -> "Special"
                e != null -> "S$s E$e"
                else -> "S$s"
            }
        }
    }
}

/**
 * Ben 2026-12-02: "If you play something from the holiday row it will continue playing that row's content each time
 * one ends." The row remembers its titles when you pick one (or land on one with the remote). When that title (or
 * an episode of that show) finishes, the player offers the next title in the row, with the usual Up next countdown.
 * Playing anything else ends the chain, so a Christmas movie found through Search doesn't start the row.
 */
object HolidayQueue {
    @Volatile private var items: List<BaseItem> = emptyList()

    /** The row title that is playing (or about to play) */
    @Volatile private var current: UUID? = null

    @Volatile private var setAt = 0L

    /** You picked (or landed on) [item] in the holiday row */
    fun choose(
        row: List<BaseItem>,
        item: BaseItem,
    ) {
        items = row
        current = item.id
        setAt = System.currentTimeMillis()
    }

    /** You picked something in any other row: the chain ends */
    fun clear() {
        current = null
    }

    /** The row title [playing] belongs to (itself, or the show of an episode in the row), when the chain is on */
    private fun spot(playing: BaseItem): Int {
        val now = current ?: return -1
        if (System.currentTimeMillis() - setAt > KEEP_MS) return -1
        val ids = listOfNotNull(playing.id, playing.data.seriesId)
        if (now !in ids) return -1
        return items.indexOfFirst { it.id == now }
    }

    /**
     * True when [playing] is itself a title in the holiday row (a movie or a show's Christmas episode), so the show's
     * next episode is not lined up after it. A whole show in the row plays its episodes as usual, and the row carries
     * on after its last one.
     */
    fun isPlaying(playing: BaseItem): Boolean = spot(playing) >= 0 && current == playing.id

    /** What plays after [playing]: the next title in the holiday row (null at the end of the row or off the chain) */
    fun nextAfter(playing: BaseItem): BaseItem? {
        val at = spot(playing)
        if (at < 0) return null
        return items.drop(at + 1).firstOrNull()
    }

    /** The player moved on to [next], so the chain follows it */
    fun movedTo(next: BaseItem) {
        if (items.any { it.id == next.id }) {
            current = next.id
            setAt = System.currentTimeMillis()
        }
    }

    /** A whole evening of holiday movies is fine; after this long with nothing picked, the chain is forgotten */
    private const val KEEP_MS = 8L * 60 * 60 * 1000
}
