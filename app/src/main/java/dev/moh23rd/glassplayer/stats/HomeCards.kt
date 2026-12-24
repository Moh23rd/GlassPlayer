package dev.moh23rd.glassplayer.stats

/**
 * The cards of the Home tab, in the order they show there. Each card can be
 * turned off in Settings → Appearance → Home.
 */
enum class HomeCard(val label: String, val description: String) {
    JumpBack(
        label = "Jump back in",
        description = "The song in the player, with play and next controls.",
    ),
    ContinueListening(
        label = "Continue listening",
        description = "A song you stopped part way, with a Resume button.",
    ),
    SmartMix(
        label = "Smart Mix",
        description = "A mix of your top plays, likes and new songs, with a play button over Home.",
    ),
    DailyMix(
        label = "Daily Mix",
        description = "A mix of songs you like and play, refreshed every day.",
    ),
    YourMix(
        label = "Your Mix",
        description = "A 3 × 3 collage of songs you like and play, with your shape and motion choices.",
    ),
    ListeningStats(
        label = "Listening stats",
        description = "This month's minutes, plays and top artist, with a link to the full stats.",
    ),
    RecentlyPlayed(
        label = "Recently played",
        description = "A strip of the songs you played last.",
    ),
    RecentlyAdded(
        label = "Recently added",
        description = "The newest songs in your library.",
    ),
}

/** Which Home cards are turned on. All are on by default. */
data class HomeCards(
    private val hidden: Set<HomeCard> = emptySet(),
) {
    /** True when [card] shows on Home. */
    fun shows(card: HomeCard): Boolean = card !in hidden

    /** A copy with [card] shown or hidden. */
    fun with(card: HomeCard, visible: Boolean): HomeCards =
        HomeCards(if (visible) hidden - card else hidden + card)

    /** The cards that are turned off. */
    val hiddenCards: Set<HomeCard> get() = hidden
}

/** Writes the hidden Home cards as their names, for example "RecentlyAdded,SmartMix". */
fun encodeHomeCards(cards: HomeCards): String =
    HomeCard.entries.filterNot { cards.shows(it) }.joinToString(",") { it.name }

/** Reads the text written by [encodeHomeCards]. Unknown names are ignored. */
fun decodeHomeCards(text: String?): HomeCards {
    if (text.isNullOrBlank()) return HomeCards()
    val known = text.split(',')
        .mapNotNull { raw -> HomeCard.entries.firstOrNull { it.name == raw.trim() } }
        .toSet()
    return HomeCards(known)
}
