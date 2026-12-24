package dev.moh23rd.glassplayer.i18n

import java.util.Locale

/**
 * Pure Segment 17 language logic: the app language picker choices and the
 * cardinal plural rules for every supported language. No Android types, so
 * all of it runs in JVM unit tests.
 *
 * English is the base language. The 15 translated languages have their own
 * `values-*` resource folders, and Arabic uses a right-to-left layout.
 */
enum class AppLanguage(
    val tag: String,
    val nativeName: String,
    val resourceQualifier: String,
    val rtl: Boolean = false,
) {
    System("", "System default", ""),
    English("en", "English", "values"),
    Arabic("ar", "العربية", "values-ar", rtl = true),
    Chinese("zh-CN", "简体中文", "values-zh-rCN"),
    Czech("cs", "Čeština", "values-cs"),
    French("fr", "Français", "values-fr"),
    German("de", "Deutsch", "values-de"),
    Indonesian("in", "Bahasa Indonesia", "values-in"),
    Italian("it", "Italiano", "values-it"),
    Korean("ko", "한국어", "values-ko"),
    Norwegian("nb", "Norsk bokmål", "values-nb"),
    Portuguese("pt-BR", "Português (Brasil)", "values-pt-rBR"),
    Russian("ru", "Русский", "values-ru"),
    Slovak("sk", "Slovenčina", "values-sk"),
    Spanish("es", "Español", "values-es"),
    Turkish("tr", "Türkçe", "values-tr"),
    Vietnamese("vi", "Tiếng Việt", "values-vi"),
    ;

    companion object {
        /** The 15 languages with translated resource files (English is the base). */
        val translated: List<AppLanguage> = entries.filter { it != System && it != English }

        /** The BCP 47 language tags listed in `res/xml/locales_config.xml`. */
        val configTags: List<String> = listOf(English).plus(translated).map { it.tag }

        /**
         * Reads a saved or system language tag. Missing or unknown tags mean
         * [System]; tags with a region or script ("de-DE", "pt_br") match the
         * closest supported language.
         */
        fun fromTag(tag: String?): AppLanguage {
            val clean = tag?.trim()?.replace('_', '-')?.lowercase(Locale.ROOT).orEmpty()
            if (clean.isEmpty()) return System
            entries.firstOrNull { it.tag.replace('_', '-').lowercase(Locale.ROOT) == clean }?.let { return it }
            return when (clean.substringBefore('-')) {
                "ar" -> Arabic
                "cs" -> Czech
                "de" -> German
                "en" -> English
                "es" -> Spanish
                "fr" -> French
                "id" -> Indonesian
                "it" -> Italian
                "ko" -> Korean
                "no", "nn" -> Norwegian
                "pt" -> Portuguese
                "ru" -> Russian
                "sk" -> Slovak
                "tr" -> Turkish
                "vi" -> Vietnamese
                "zh" -> Chinese
                else -> System
            }
        }
    }
}

/** The six plural categories Android and CLDR use. */
enum class PluralQuantity(val key: String) {
    Zero("zero"),
    One("one"),
    Two("two"),
    Few("few"),
    Many("many"),
    Other("other"),
}

/**
 * The cardinal plural categories that [language] needs in its `plurals`
 * resources. Arabic uses all six; Czech, Slovak and Russian use four; Spanish,
 * French, Italian and Portuguese use one, many and other; Indonesian, Korean,
 * Vietnamese and Chinese use only other.
 */
fun pluralCategories(language: AppLanguage): List<PluralQuantity> = when (language) {
    AppLanguage.System, AppLanguage.English, AppLanguage.German, AppLanguage.Norwegian, AppLanguage.Turkish ->
        listOf(PluralQuantity.One, PluralQuantity.Other)
    AppLanguage.Arabic ->
        listOf(
            PluralQuantity.Zero,
            PluralQuantity.One,
            PluralQuantity.Two,
            PluralQuantity.Few,
            PluralQuantity.Many,
            PluralQuantity.Other,
        )
    AppLanguage.Czech, AppLanguage.Slovak, AppLanguage.Russian ->
        listOf(PluralQuantity.One, PluralQuantity.Few, PluralQuantity.Many, PluralQuantity.Other)
    AppLanguage.Spanish, AppLanguage.French, AppLanguage.Italian, AppLanguage.Portuguese ->
        listOf(PluralQuantity.One, PluralQuantity.Many, PluralQuantity.Other)
    AppLanguage.Indonesian, AppLanguage.Korean, AppLanguage.Vietnamese, AppLanguage.Chinese ->
        listOf(PluralQuantity.Other)
}

/**
 * The CLDR cardinal category for a whole [count] in [language]. This covers
 * the integer counts the app shows; the `many` form of Czech and Slovak applies
 * to visible decimals only, so whole counts there use one, few or other.
 */
fun pluralQuantity(language: AppLanguage, count: Long): PluralQuantity {
    val n = kotlin.math.abs(count)
    return when (language) {
        AppLanguage.Arabic -> when {
            n == 0L -> PluralQuantity.Zero
            n == 1L -> PluralQuantity.One
            n == 2L -> PluralQuantity.Two
            n % 100 in 3..10 -> PluralQuantity.Few
            n % 100 in 11..99 -> PluralQuantity.Many
            else -> PluralQuantity.Other
        }
        AppLanguage.Russian -> when {
            n % 10 == 1L && n % 100 != 11L -> PluralQuantity.One
            n % 10 in 2..4 && n % 100 !in 12..14 -> PluralQuantity.Few
            else -> PluralQuantity.Many
        }
        AppLanguage.Czech, AppLanguage.Slovak -> when {
            n == 1L -> PluralQuantity.One
            n in 2..4 -> PluralQuantity.Few
            else -> PluralQuantity.Other
        }
        AppLanguage.French, AppLanguage.Portuguese -> when {
            n == 0L || n == 1L -> PluralQuantity.One
            n != 0L && n % 1_000_000L == 0L -> PluralQuantity.Many
            else -> PluralQuantity.Other
        }
        AppLanguage.Spanish, AppLanguage.Italian -> when {
            n == 1L -> PluralQuantity.One
            n != 0L && n % 1_000_000L == 0L -> PluralQuantity.Many
            else -> PluralQuantity.Other
        }
        AppLanguage.English, AppLanguage.German, AppLanguage.Norwegian, AppLanguage.Turkish, AppLanguage.System ->
            if (n == 1L) PluralQuantity.One else PluralQuantity.Other
        AppLanguage.Indonesian, AppLanguage.Korean, AppLanguage.Vietnamese, AppLanguage.Chinese ->
            PluralQuantity.Other
    }
}
