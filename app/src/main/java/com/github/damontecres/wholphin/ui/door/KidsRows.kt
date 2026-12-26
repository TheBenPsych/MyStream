package com.github.damontecres.wholphin.ui.door

import java.time.LocalDate
import java.util.UUID

/** One movie or show the Kids profile may see, with only what is needed to put it in its rows */
data class KidsTitle(
    val id: UUID,
    val name: String,
    val show: Boolean,
    /** Ben's own choice for this title when he made one, else its official rating */
    val rating: String?,
    val score: Float = 0f,
    val genres: List<String> = emptyList(),
    val tags: List<String> = emptyList(),
    /** The movie set it belongs to (TMDB's number for it) */
    val set: String? = null,
)

/**
 * The Kids profile's rows (Ben 2026-12-26): Top cartoons, Top for kids, Movie sets, Learn something and one row for
 * each age. They all come from one list of what Kids may see, so nothing above PG or without a rating gets in.
 *
 * The browser sorts titles the same way (server/web/js/kids.js): change both together (TestKidsRows compares them).
 */
object KidsRows {
    const val CARTOONS = "kidscartoons"
    const val TOP = "kidstop"
    const val SETS = "kidssets"
    const val LEARN = "kidslearn"
    const val LITTLE = "kidslittle"
    const val SEVEN = "kidsseven"
    const val BIGGER = "kidsbigger"

    /** The rows made here, in page order, with their names */
    val NAMES =
        linkedMapOf(
            CARTOONS to "Top cartoons",
            TOP to "Top for kids",
            SETS to "Movie sets",
            LEARN to "Learn something",
            LITTLE to "For little ones",
            SEVEN to "Ages 7 and up",
            BIGGER to "For bigger kids",
        )

    /** The ratings shown beside an age row's name */
    val SHOWN_RATINGS =
        mapOf(
            LITTLE to listOf("TV-Y", "TV-G", "G"),
            SEVEN to listOf("TV-Y7"),
            BIGGER to listOf("PG", "TV-PG"),
        )

    private val RATINGS =
        mapOf(
            LITTLE to setOf("G", "TV-Y", "TV-G", "U", "UC", "ALL", "0", "FSK-0"),
            SEVEN to setOf("TV-Y7", "TV-Y7-FV", "6", "7", "FSK-6"),
            BIGGER to setOf("PG", "TV-PG", "APPROVED"),
        )

    private val CARTOON_GENRES = setOf("animation", "cartoon", "cartoons")
    private val KIDS_GENRES = setOf("family", "children", "children's", "kids", "kids & family")
    private val KIDS_ONLY_RATINGS = setOf("TV-Y", "TV-Y7", "TV-Y7-FV")
    private val LEARN_GENRES = setOf("educational", "education")
    private val LEARN_TAGS = setOf("edutainment", "learning", "nature documentary", "wildlife documentary", "science documentary")

    /** With these, a PG documentary is one for kids to learn from too (many others are about grown-up things) */
    private val NATURE_TAGS =
        setOf("nature", "wildlife", "animal", "animals", "science", "space", "astronomy", "ocean", "dinosaur", "dinosaurs")

    /** Well-known shows made for learning; many say nothing about it in their genres or tags */
    val LEARN_SHOWS =
        listOf(
            "ada twist",
            "alphablocks",
            "art attack",
            "ask the storybots",
            "beakmans world",
            "between the lions",
            "bill nye",
            "blippi",
            "blue planet",
            "blues clues",
            "brainchild",
            "carmen sandiego",
            "colourblocks",
            "cosmos",
            "curious george",
            "cyberchase",
            "daniel tigers neighborhood",
            "design squad",
            "dinosaur train",
            "doc mcstuffins",
            "dora the explorer",
            "electric company",
            "elinor wonders why",
            "emilys wonder lab",
            "fetch with ruff ruffman",
            "frozen planet",
            "go diego go",
            "hero elementary",
            "horrible histories",
            "how its made",
            "kratts creatures",
            "leapfrog",
            "libertys kids",
            "little einsteins",
            "magic school bus",
            "martha speaks",
            "mister rogers neighborhood",
            "molly of denali",
            "ms rachel",
            "mythbusters",
            "numberblocks",
            "numberjacks",
            "octonauts",
            "odd squad",
            "our planet",
            "peg and cat",
            "peg cat",
            "planet earth",
            "prehistoric planet",
            "reading rainbow",
            "schoolhouse rock",
            "sesame street",
            "sid the science kid",
            "storybots",
            "super why",
            "team umizoomi",
            "waffles and mochi",
            "where in the world is carmen sandiego",
            "where on earth is carmen sandiego",
            "wild kratts",
            "wonderblocks",
            "word party",
            "word world",
            "wordgirl",
            "wordworld",
            "work it out wombats",
            "xavier riddle",
            "zoboomafoo",
        )

    private fun has(
        list: List<String>,
        wanted: Set<String>,
    ) = list.any { it.trim().lowercase() in wanted }

    fun isCartoon(t: KidsTitle): Boolean = has(t.genres, CARTOON_GENRES)

    /** Made for kids or the whole family (a TV-G cooking show isn't) */
    fun isForKids(t: KidsTitle): Boolean = has(t.genres, KIDS_GENRES) || t.rating?.uppercase() in KIDS_ONLY_RATINGS

    /** "The Magic School Bus Rides Again" is "magic school bus rides again" */
    fun plainName(name: String): String =
        name
            .lowercase()
            .replace("&", " and ")
            .replace(Regex("['’]"), "")
            .replace(Regex("[^a-z0-9]+"), " ")
            .trim()
            .removePrefix("the ")

    fun isLearning(t: KidsTitle): Boolean {
        if (has(t.genres, LEARN_GENRES) || has(t.tags, LEARN_TAGS)) return true
        if (t.tags.any { it.contains("educational", ignoreCase = true) }) return true
        val gentle = t.rating?.uppercase() in RATINGS.getValue(LITTLE) || has(t.tags, NATURE_TAGS)
        if (gentle && has(t.genres, setOf("documentary"))) return true
        if (!t.show) return false
        val name = plainName(t.name)
        return LEARN_SHOWS.any { name == it || name.startsWith("$it ") }
    }

    /**
     * The titles of one row, in its order. The Top rows start with what's [trending] now, then the best rated. The
     * others are a new mix each [day] that stays the same all day. Anime stays out of all but the age rows.
     */
    fun pick(
        key: String,
        titles: List<KidsTitle>,
        trending: List<UUID>,
        anime: Set<UUID>,
        day: Long = LocalDate.now().toEpochDay(),
    ): List<UUID> {
        val notAnime = titles.filter { it.id !in anime }
        val found =
            when (key) {
                CARTOONS -> topFirst(notAnime.filter { isCartoon(it) }, trending)
                TOP -> topFirst(notAnime.filter { !isCartoon(it) && isForKids(it) }, trending)
                LEARN -> mixed(notAnime.filter { isLearning(it) }, day)
                else -> mixed(titles.filter { it.rating?.uppercase() in RATINGS[key].orEmpty() }, day)
            }
        return found.map { it.id }
    }

    /** The movie sets with at least two movies Kids may see */
    fun sets(titles: List<KidsTitle>): Set<String> =
        titles
            .mapNotNull { it.set?.takeIf { set -> set.isNotBlank() } }
            .groupingBy { it }
            .eachCount()
            .filterValues { it >= 2 }
            .keys

    private fun topFirst(
        titles: List<KidsTitle>,
        trending: List<UUID>,
    ): List<KidsTitle> {
        val place = trending.withIndex().associate { (i, id) -> id to i }
        return titles.sortedWith(compareBy<KidsTitle> { place[it.id] ?: Int.MAX_VALUE }.thenByDescending { it.score })
    }

    private fun mixed(
        titles: List<KidsTitle>,
        day: Long,
    ) = titles.sortedBy { mixOf(it.id, day) }
}

/** A title's place in the day's mix: it hangs on the title alone, so one that leaves doesn't move the rest */
internal fun mixOf(
    id: UUID,
    day: Long,
): Int = java.util.Random(id.mostSignificantBits xor id.leastSignificantBits xor (day * MIX_STEP)).nextInt()

private const val MIX_STEP = 1_000_003L
