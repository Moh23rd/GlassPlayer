package dev.moh23rd.glassplayer

import dev.moh23rd.glassplayer.shell.AppTab
import dev.moh23rd.glassplayer.shell.DEFAULT_TABS
import dev.moh23rd.glassplayer.shell.decodeDefaultTab
import dev.moh23rd.glassplayer.shell.decodeTabs
import dev.moh23rd.glassplayer.shell.encodeTabs
import dev.moh23rd.glassplayer.shell.resolveDefaultTab
import dev.moh23rd.glassplayer.shell.sanitizeTabs
import dev.moh23rd.glassplayer.shell.withMovedTab
import dev.moh23rd.glassplayer.shell.withTabVisible
import org.junit.Assert.assertEquals
import org.junit.Test

class ShellLogicTest {
    // --- Tabs -----------------------------------------------------------------

    @Test
    fun defaultTabs_areHomeSearchLibrary() {
        assertEquals(listOf(AppTab.Home, AppTab.Search, AppTab.Library), DEFAULT_TABS)
        assertEquals(listOf("Home", "Search", "Library"), DEFAULT_TABS.map { it.label })
    }

    @Test
    fun sanitizeTabs_removesDuplicates_andFallsBackToDefault() {
        assertEquals(
            listOf(AppTab.Library, AppTab.Home),
            sanitizeTabs(listOf(AppTab.Library, AppTab.Home, AppTab.Library)),
        )
        assertEquals(DEFAULT_TABS, sanitizeTabs(emptyList()))
        assertEquals(listOf(AppTab.Search), sanitizeTabs(listOf(AppTab.Search, AppTab.Search)))
    }

    @Test
    fun withTabVisible_hidesTabs_andAddsHiddenTabsAtTheEnd() {
        assertEquals(
            listOf(AppTab.Home, AppTab.Library),
            withTabVisible(DEFAULT_TABS, AppTab.Search, false),
        )
        // A tab shown again goes to the end of the bar.
        assertEquals(
            listOf(AppTab.Home, AppTab.Library, AppTab.Search),
            withTabVisible(listOf(AppTab.Home, AppTab.Library), AppTab.Search, true),
        )
        assertEquals(DEFAULT_TABS, withTabVisible(DEFAULT_TABS, AppTab.Home, true))
    }

    @Test
    fun withTabVisible_keepsTheLastVisibleTab() {
        val onlySearch = listOf(AppTab.Search)
        assertEquals(onlySearch, withTabVisible(onlySearch, AppTab.Search, false))
        val afterHidingTwo = withTabVisible(withTabVisible(DEFAULT_TABS, AppTab.Home, false), AppTab.Search, false)
        assertEquals(listOf(AppTab.Library), afterHidingTwo)
        assertEquals(listOf(AppTab.Library), withTabVisible(afterHidingTwo, AppTab.Library, false))
    }

    @Test
    fun withMovedTab_swapsWithNeighbour_andIgnoresEdges() {
        assertEquals(
            listOf(AppTab.Search, AppTab.Home, AppTab.Library),
            withMovedTab(DEFAULT_TABS, AppTab.Home, false),
        )
        assertEquals(
            listOf(AppTab.Home, AppTab.Library, AppTab.Search),
            withMovedTab(DEFAULT_TABS, AppTab.Search, false),
        )
        assertEquals(
            listOf(AppTab.Home, AppTab.Library, AppTab.Search),
            withMovedTab(DEFAULT_TABS, AppTab.Library, true),
        )
        assertEquals(DEFAULT_TABS, withMovedTab(DEFAULT_TABS, AppTab.Home, true))
        assertEquals(DEFAULT_TABS, withMovedTab(DEFAULT_TABS, AppTab.Library, false))

        val hidden = listOf(AppTab.Home, AppTab.Library)
        assertEquals(hidden, withMovedTab(hidden, AppTab.Search, true))
        assertEquals(hidden, withMovedTab(hidden, AppTab.Search, false))
    }

    @Test
    fun resolveDefaultTab_fallsBackToTheFirstVisibleTab() {
        assertEquals(AppTab.Search, resolveDefaultTab(AppTab.Search, DEFAULT_TABS))
        assertEquals(AppTab.Library, resolveDefaultTab(AppTab.Search, listOf(AppTab.Library, AppTab.Home)))
        assertEquals(AppTab.Home, resolveDefaultTab(AppTab.Home, listOf(AppTab.Home, AppTab.Library)))
    }

    @Test
    fun decodeDefaultTab_readsNames_andFallsBackToHome() {
        assertEquals(AppTab.Library, decodeDefaultTab("Library"))
        assertEquals(AppTab.Search, decodeDefaultTab("Search"))
        assertEquals(AppTab.Home, decodeDefaultTab("Home"))
        assertEquals(AppTab.Home, decodeDefaultTab(null))
        assertEquals(AppTab.Home, decodeDefaultTab(""))
        assertEquals(AppTab.Home, decodeDefaultTab("Playlists"))
    }

    // --- Saved tab lists ------------------------------------------------------

    @Test
    fun encodeAndDecodeTabs_roundTripOrderAndVisibility() {
        val tabs = listOf(AppTab.Library, AppTab.Home)
        val text = encodeTabs(tabs)
        assertEquals("Library,Home", text)
        assertEquals(tabs, decodeTabs(text))

        assertEquals("Home,Search,Library", encodeTabs(DEFAULT_TABS))
        assertEquals(listOf(AppTab.Search), decodeTabs("Search"))
        assertEquals(listOf(AppTab.Library, AppTab.Search), decodeTabs(" Library , Search "))
    }

    @Test
    fun decodeTabs_handlesMissingUnknownAndDuplicateNames() {
        assertEquals(DEFAULT_TABS, decodeTabs(null))
        assertEquals(DEFAULT_TABS, decodeTabs(""))
        assertEquals(DEFAULT_TABS, decodeTabs("   "))
        assertEquals(DEFAULT_TABS, decodeTabs("NowPlaying,Queue"))
        assertEquals(listOf(AppTab.Home, AppTab.Library), decodeTabs("Home,Queue,Library,Home"))
        // encodeTabs keeps the given order and drops duplicates.
        assertEquals("Library,Home,Search", encodeTabs(listOf(AppTab.Library, AppTab.Library, AppTab.Home, AppTab.Search)))
    }
}
