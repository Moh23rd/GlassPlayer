package dev.moh23rd.glassplayer.shell

/**
 * The bottom-level tabs of the app shell. Tabs can be hidden and reordered in
 * Settings → Appearance → App shell; at least one tab always stays visible,
 * and the default tab is the one that opens when the app starts.
 */
enum class AppTab(val label: String) {
    Home("Home"),
    Search("Search"),
    Library("Library"),
}

/** Every tab with the initial order and visibility. */
val DEFAULT_TABS: List<AppTab> = listOf(AppTab.Home, AppTab.Search, AppTab.Library)

/** A list of tabs with duplicates removed; an empty or unknown list falls back to [DEFAULT_TABS]. */
fun sanitizeTabs(tabs: List<AppTab>): List<AppTab> {
    val distinct = tabs.distinct()
    return if (distinct.isEmpty()) DEFAULT_TABS else distinct
}

/** The visible tabs after showing or hiding [tab]. Hiding the last visible tab does nothing. */
fun withTabVisible(current: List<AppTab>, tab: AppTab, visible: Boolean): List<AppTab> {
    val clean = sanitizeTabs(current)
    if (visible) return if (tab in clean) clean else clean + tab
    if (tab !in clean) return clean
    val remaining = clean - tab
    return if (remaining.isEmpty()) clean else remaining
}

/** The visible tabs after moving [tab] one place up (towards the start) or down. */
fun withMovedTab(current: List<AppTab>, tab: AppTab, up: Boolean): List<AppTab> {
    val list = sanitizeTabs(current).toMutableList()
    val index = list.indexOf(tab)
    if (index < 0) return list
    val target = if (up) index - 1 else index + 1
    if (target !in list.indices) return list
    val held = list[index]
    list[index] = list[target]
    list[target] = held
    return list
}

/** The default tab when [default] is hidden: the first visible tab. */
fun resolveDefaultTab(default: AppTab, visible: List<AppTab>): AppTab {
    val tabs = sanitizeTabs(visible)
    return if (default in tabs) default else tabs.first()
}

/** Reads a saved tab name. Missing or unknown names mean Home. */
fun decodeDefaultTab(name: String?): AppTab = AppTab.entries.firstOrNull { it.name == name } ?: AppTab.Home

/** Writes the visible tabs as their names, in order: "Home,Library". */
fun encodeTabs(tabs: List<AppTab>): String =
    sanitizeTabs(tabs).joinToString(",") { it.name }

/** Reads the text written by [encodeTabs]. Missing text means all tabs in the initial order. */
fun decodeTabs(text: String?): List<AppTab> {
    if (text.isNullOrBlank()) return DEFAULT_TABS
    return sanitizeTabs(
        text.split(',').mapNotNull { raw -> AppTab.entries.firstOrNull { it.name == raw.trim() } },
    )
}
