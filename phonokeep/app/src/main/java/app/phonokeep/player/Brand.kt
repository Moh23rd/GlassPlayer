package app.phonokeep.player

/**
 * The app's public name.
 *
 * The name lives in one place: `app.name` in `phonokeep/gradle.properties`. The
 * build turns it into `BuildConfig.APP_NAME`, the `app_name` string resource (the
 * launcher label and shortcuts) and [NAME], so a rename is a one-line change there.
 *
 * Texts that mention the name are written with [NAME] in code ("About " + NAME goes
 * through the English UI text map) and hold the [TOKEN] placeholder in the translated
 * `strings.xml` files; [fill] puts the name in. AppNameTest fails if the old name is
 * left in any user-facing text after the name changes.
 *
 * Everything else follows the name too: the package `app.phonokeep.player`, saved-data
 * keys and file names that start with `phonokeep_` or `phonokeep-`, the backup markers
 * `phonokeep-backup*`, the shortcut actions and the keystore alias. Keep those stable
 * between releases so installed apps keep their data and can update.
 */
object Brand {
    /** The current app name: "About " + NAME reads "About Phonokeep". */
    val NAME: String = BuildConfig.APP_NAME

    /** Placeholder for the app name inside translated texts, for example "{app} %1$s is the latest version." */
    const val TOKEN = "{app}"

    /** Replaces [TOKEN] in a translated text with [NAME]. */
    fun fill(text: String): String = if (TOKEN in text) text.replace(TOKEN, NAME) else text
}
