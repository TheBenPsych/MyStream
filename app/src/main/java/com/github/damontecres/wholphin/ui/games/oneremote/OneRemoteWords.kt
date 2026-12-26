package com.github.damontecres.wholphin.ui.games.oneremote

import android.content.Context
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

/**
 * The words and stories of the one-remote games. They ship inside the app (assets/games/one-remote.json), so these
 * games need neither the server nor its movies. The browser has its own copy of the same file (server/web).
 */
@Serializable
data class OneRemoteWords(
    val words: List<SecretWord>,
    val island: IslandStory,
) {
    companion object {
        private const val FILE = "games/one-remote.json"

        fun parse(text: String): OneRemoteWords = Json.decodeFromString(serializer(), text)

        fun load(context: Context): OneRemoteWords =
            parse(
                context.assets
                    .open(FILE)
                    .bufferedReader()
                    .use { it.readText() },
            )
    }
}

@Serializable
data class SecretWord(
    @SerialName("w") val word: String,
    /** The three words nobody may say */
    val no: List<String>,
)

@Serializable
data class IslandStory(
    /** Who else is there when somebody plays alone */
    val solo: String,
    /** Two lines for every way it can end */
    val ends: Map<String, List<String>>,
    val events: List<IslandEvent>,
)

@Serializable
data class IslandEvent(
    val t: String,
    val c: List<IslandChoice>,
    /** Only after an outcome with this flag */
    val needs: String? = null,
)

@Serializable
data class IslandChoice(
    val b: String,
    val o: List<IslandOutcome>,
)

@Serializable
data class IslandOutcome(
    val t: String,
    /** What it does to Food, Water, Boat and Spirits */
    val e: List<Int>,
    val flag: String? = null,
)

/** Words that came up are not used again until the whole list has been through */
internal class WordDeck(
    private val all: List<SecretWord>,
) {
    private val left = ArrayDeque<SecretWord>()

    fun next(): SecretWord {
        if (left.isEmpty()) left.addAll(all.shuffled())
        return left.removeFirst()
    }
}
