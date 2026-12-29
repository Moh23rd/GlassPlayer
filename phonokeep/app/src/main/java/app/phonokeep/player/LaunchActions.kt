package app.phonokeep.player

/**
 * Actions that bring the app up on a particular screen: launcher shortcuts
 * and taps on the home screen widget. MainActivity passes the action to the
 * app, which opens the matching screen once the playback service is connected.
 */
object LaunchActions {
    /** Opens Now Playing (the widget card and the "Now Playing" shortcut). */
    const val OPEN_PLAYER = "app.phonokeep.player.action.OPEN_PLAYER"

    /** Opens the search page (the "Search" shortcut). */
    const val SEARCH = "app.phonokeep.player.action.SHORTCUT_SEARCH"

    /** Shuffles the whole library and starts playing (the "Shuffle all" shortcut). */
    const val SHUFFLE_ALL = "app.phonokeep.player.action.SHORTCUT_SHUFFLE_ALL"

    val all: Set<String> = setOf(OPEN_PLAYER, SEARCH, SHUFFLE_ALL)
}
