package com.example

import com.example.ui.nav.Route
import com.example.ui.nav.TOP_LEVEL_DESTINATIONS
import com.example.ui.nav.matchesRoute
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class NavigationRouteTest {

    @Test
    fun testTopLevelDestinationsAreMinimalFourTabHub() {
        val routes = TOP_LEVEL_DESTINATIONS.map { it.route }
        assertEquals(listOf("home", "clean", "storage", "tools"), routes)
        assertFalse(routes.contains("settings"))
        assertFalse(routes.contains("duplicates"))
        assertFalse(routes.contains("junk"))
        assertFalse(routes.contains("recycle_bin"))
        assertFalse(routes.contains(Route.QuickFolders.path))
    }

    @Test
    fun testExactRouteMatches() {
        assertTrue(matchesRoute("home", "home"))
        assertTrue(matchesRoute("duplicates", "duplicates"))
        assertTrue(matchesRoute("junk", "junk"))
        assertTrue(matchesRoute("settings", "settings"))
        assertEquals("quick_folders", Route.QuickFolders.path)
    }

    @Test
    fun testParameterizedDuplicatesRouteMatchesTopLevel() {
        assertTrue(matchesRoute("duplicates?category=AUDIO", "duplicates"))
        assertTrue(matchesRoute("duplicates?category=IMAGE", "duplicates"))
        assertTrue(matchesRoute("duplicates/123", "duplicates"))
    }

    @Test
    fun testUnrelatedRouteDoesNotMatch() {
        assertFalse(matchesRoute("compare/42", "duplicates"))
        assertFalse(matchesRoute("settings", "home"))
        assertFalse(matchesRoute("storage", "home"))
        assertFalse(matchesRoute(Route.QuickFolders.path, "junk"))
        assertFalse(matchesRoute(null, "home"))
    }
}

