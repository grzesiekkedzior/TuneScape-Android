package io.github.grzesiekkedzior.tunescape.ui.navigation

import io.github.grzesiekkedzior.tunescape.R
import org.junit.Assert.*
import org.junit.Test

class AdaptiveLayoutPolicyTest {
    @Test
    fun widthAndHeightAreIndependentOfDeviceOrientation() {
        assertFalse(AdaptiveLayoutPolicy.isDualPane(411f, 850f, 1f))
        assertFalse(AdaptiveLayoutPolicy.isDualPane(850f, 320f, 1f))
        assertFalse(AdaptiveLayoutPolicy.isDualPane(719f, 1000f, 1f))
        assertFalse(AdaptiveLayoutPolicy.isDualPane(720f, 339f, 1f))
        assertTrue(AdaptiveLayoutPolicy.isDualPane(720f, 340f, 1f))
        assertTrue(AdaptiveLayoutPolicy.isDualPane(840f, 380f, 1f))
        assertTrue(AdaptiveLayoutPolicy.isDualPane(800f, 1200f, 1f))
        assertTrue(AdaptiveLayoutPolicy.isDualPane(1280f, 800f, 1f))
    }

    @Test
    fun enhancedFontScaleRequiresMoreVerticalSpace() {
        assertFalse(AdaptiveLayoutPolicy.isDualPane(900f, 360f, 2f))
        assertTrue(AdaptiveLayoutPolicy.isDualPane(900f, 388f, 2f))
        assertTrue(AdaptiveLayoutPolicy.isDualPane(1000f, 500f, 2f))
    }

    @Test
    fun shortWindowControlsYieldSpaceToSearchAndLargeText() {
        assertTrue(AdaptiveLayoutPolicy.usesCompactLandscapeControls(680f, 300f, 1f))
        assertFalse(AdaptiveLayoutPolicy.usesCompactLandscapeControls(411f, 300f, 1f))
        assertTrue(AdaptiveLayoutPolicy.usesCompactLandscapeControls(850f, 360f, 2f))
        assertFalse(AdaptiveLayoutPolicy.usesCompactLandscapeControls(850f, 380f, 1f))
        assertTrue(AdaptiveLayoutPolicy.isShortKeyboardViewport(320f, 2f))
        assertFalse(AdaptiveLayoutPolicy.hasRoomForCompactHeader(302f, 1.65f, stationSelected = false))
        assertTrue(AdaptiveLayoutPolicy.hasRoomForCompactHeader(302f, 1f, stationSelected = false))
        assertFalse(AdaptiveLayoutPolicy.hasRoomForCompactHeader(302f, 1f, stationSelected = true))
    }

    @Test
    fun paneSizesKeepMinimumWidthsWhileApproachingSixtyForty() {
        assertEquals(400f, AdaptiveLayoutPolicy.catalogWidth(720f), 0.01f)
        assertEquals(430f, AdaptiveLayoutPolicy.catalogWidth(750f), 0.01f)
        assertEquals(600f, AdaptiveLayoutPolicy.catalogWidth(1000f), 0.01f)
        assertEquals(768f, AdaptiveLayoutPolicy.catalogWidth(1280f), 0.01f)
        assertEquals(2, AdaptiveLayoutPolicy.genreColumns(599f, 1f))
        assertEquals(3, AdaptiveLayoutPolicy.genreColumns(600f, 1f))
        assertEquals(4, AdaptiveLayoutPolicy.genreColumns(820f, 1f))
        assertEquals(2, AdaptiveLayoutPolicy.genreColumns(820f, 1.65f))
    }

    @Test
    fun explicitFullPlayerDoesNotChangeCatalogOriginAndBackRemainsCatalogRelative() {
        val navigation = AppViewModel()
        navigation.category(Category.Genres)
        navigation.openCatalog(Detail.Tags)
        navigation.openCatalog(Detail.TagStations("jazz"))
        val origin = navigation.state.value
        navigation.open(Detail.NowPlaying)
        assertEquals(origin, navigation.state.value.catalogDestination)
        navigation.closeNowPlaying()
        assertEquals(origin, navigation.state.value)
        navigation.open(Detail.NowPlaying)
        navigation.backFromCatalog()
        assertEquals(Detail.Tags, navigation.state.value.detail)
        navigation.backFromCatalog()
        assertEquals(Category.Genres, navigation.state.value.category)
        assertNull(navigation.state.value.detail)
    }

    @Test
    fun catalogActionsWhileExpandedUseUnderlyingRouteAndDismissFullScreenIntent() {
        val navigation = AppViewModel()
        navigation.category(Category.Genres)
        navigation.openCatalog(Detail.GenreStations(Genre.Rock))
        navigation.open(Detail.NowPlaying)
        navigation.filter(R.string.classic_rock)
        assertEquals(Detail.GenreStations(Genre.Rock, R.string.classic_rock), navigation.state.value.detail)
        navigation.query("Żółć 東京")
        val query = navigation.state.value.searchQuery
        navigation.open(Detail.NowPlaying)
        assertEquals(query, navigation.state.value.catalogDestination.searchQuery)
        navigation.query("Żółć 東京 FM")
        assertTrue(navigation.state.value.isSearchActive)
        assertNotEquals(query, navigation.state.value.searchQuery)
    }
}
