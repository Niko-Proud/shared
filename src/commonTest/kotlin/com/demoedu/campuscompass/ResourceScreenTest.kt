package com.demoedu.campuscompass

import androidx.compose.material3.MaterialTheme
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.v2.runComposeUiTest
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextReplacement
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.semantics.SemanticsProperties
import com.demoedu.campuscompass.data.CampusMapEntity
import com.demoedu.campuscompass.data.CampusMapMarkerEntity
import com.demoedu.campuscompass.data.CampusResourceEntity
import com.demoedu.campuscompass.data.ResourceHoursEntity
import com.demoedu.campuscompass.data.UserEntity
import com.demoedu.campuscompass.data.createInMemoryCampusDatabase
import com.demoedu.campuscompass.data.ensureCampusMaps
import com.demoedu.campuscompass.data.ensureCampusMapMarkers
import com.demoedu.campuscompass.data.ensureCampusResources
import kotlinx.coroutines.test.runTest
import kotlin.test.Test

/** Confirms the resource view renders database details and filters its results. */
class ResourceScreenTest {

    @OptIn(ExperimentalTestApi::class)
    @Test
    fun businessBuildingResultUpdatesWhenItsMarkerArrivesLater() = runTest {
        val database = createInMemoryCampusDatabase()
        try {
            val userId = database.userDao().insertUser(UserEntity(username = "alex", password = "secret"))
            ensureCampusResources(database)
            ensureCampusMaps(database)
            val businessId = database.campusResourceDao()
                .getResourceIdByKey("csumb-506-business-information-and-technology")!!
            val map = database.campusMapDao().getMapsAtCampus("CSUMB Main Campus").single()
            runComposeUiTest {
                setContent { MaterialTheme { ResourceScreen(database, userId, onLogout = {}) } }
                waitForIdle()
                onNodeWithTag("resource_campus_filter").performClick()
                onNodeWithText("CSUMB Main Campus").performClick()
                onNodeWithTag("resource_building_search").performTextInput("Business Information and Technology")
                onNodeWithTag("resource_search_submit").performClick()
                onNodeWithTag("resource_result_$businessId").performClick()
                waitForIdle()
                onNodeWithText("No mapped location is available for this resource yet.")
                    .assertIsDisplayed()

                // App startup can seed markers after the result page has already opened.
                ensureCampusMapMarkers(database)
                waitUntil(timeoutMillis = 5_000) {
                    onAllNodesWithTag("resource_map_link_${businessId}_${map.mapId}")
                        .fetchSemanticsNodes().isNotEmpty()
                }
                onNodeWithContentDescription("Highlighted location on CSUMB Campus Map")
                    .assertIsDisplayed()

                // The detail preview should focus the selected building before opening a full map.
                onNodeWithTag("map_viewport").assert(SemanticsMatcher.expectValue(
                    SemanticsProperties.StateDescription, "Zoomed to selected building"))
                onNodeWithTag("resource_map_link_${businessId}_${map.mapId}")
                    .performScrollTo().assertIsDisplayed()
            }
        } finally { database.close() }
    }

    @OptIn(ExperimentalTestApi::class)
    @Test
    fun tutoringSearchShowsTheClcByItsServiceTag() = runTest {
        val database = createInMemoryCampusDatabase()
        try {
            val userId = database.userDao().insertUser(UserEntity(username = "alex", password = "secret"))
            ensureCampusResources(database)
            val clcId = database.campusResourceDao()
                .getResourceIdByKey("csumb-508-cooperative-learning-center")!!

            runComposeUiTest {
                setContent { MaterialTheme { ResourceScreen(database, userId, onLogout = {}) } }
                waitForIdle()
                onNodeWithTag("resource_campus_filter").performClick()
                onNodeWithText("CSUMB Main Campus").performClick()
                onNodeWithTag("resource_building_search").performTextInput("tutoring")
                onNodeWithTag("resource_search_submit").performClick()
                waitUntil(timeoutMillis = 5_000) {
                    onAllNodesWithTag("resource_result_$clcId").fetchSemanticsNodes().isNotEmpty()
                }
                onNodeWithTag("resource_result_$clcId").assertIsDisplayed()
                onNodeWithText("No matching resources were found.").assertDoesNotExist()
            }
        } finally { database.close() }
    }

    @OptIn(ExperimentalTestApi::class)
    @Test
    fun removedPlacementShowsUnavailableMessageWithReturnAction() = runTest {
        val database = createInMemoryCampusDatabase()
        try {
            val resource = CampusResourceEntity(resourceId = 999, campusName = "Missing",
                buildingName = "Removed resource", buildingNumber = "1", resourceType = "Support", resourceKey = "missing")
            val map = CampusMapEntity(mapId = 999, campusName = "Missing", mapName = "Removed map",
                mapType = "Campus map", description = "", imageResource = "campus_map_csumb", officialUrl = "")
            runComposeUiTest {
                setContent { MaterialTheme { ResourceMapScreen(database, resource, map, onBack = {}) } }
                waitForIdle()
                onNodeWithText("Building number: 1").assertIsDisplayed()
                onNodeWithText("A mapped location is no longer available for this resource.").performScrollTo().assertIsDisplayed()
                onNodeWithTag("map_back").assertIsDisplayed()
                onNodeWithTag("map_markers").assertDoesNotExist()
            }
        } finally { database.close() }
    }

    @OptIn(ExperimentalTestApi::class)
    @Test
    fun unknownImageShowsAnExplicitEmptyState() = runComposeUiTest {
        setContent { MaterialTheme { MapImage("missing_image", "Missing map", emptyList()) } }
        onNodeWithTag("map_image_unavailable").assertIsDisplayed()
        onNodeWithTag("map_markers").assertDoesNotExist()
    }

    @OptIn(ExperimentalTestApi::class)
    @Test
    fun resourceViewDisplaysBuildingDetailsHoursAndSearchResults() = runTest {
        val database = createInMemoryCampusDatabase()
        try {
            val userId = database.userDao().insertUser(UserEntity(username = "alex", password = "secret"))
            val libraryId = database.campusResourceDao().insertResource(
                CampusResourceEntity(
                    campusName = "North Campus",
                    buildingName = "Main Library",
                    buildingNumber = "LIB-100",
                    resourceType = "Study Space",
                    resourceKey = "library-study",
                    description = "Quiet study and research help.",
                    officialUrl = "https://example.edu/library",
                ),
            )
            val scienceId = database.campusResourceDao().insertResource(
                CampusResourceEntity(
                    campusName = "North Campus",
                    buildingName = "Science Hall",
                    buildingNumber = "SCI-200",
                    resourceType = "Lab",
                    resourceKey = "science-lab",
                ),
            )
            database.resourceHoursDao().insertHours(
                ResourceHoursEntity(libraryId, "08:00-20:00", "08:00-20:00", "08:00-20:00", "08:00-20:00", "08:00-18:00", "10:00-16:00", "Closed"),
            )

            // Use an actual bundled image so this test exercises the destination renderer.
            val mapId = database.campusMapDao().insertMap(CampusMapEntity(
                campusName = "North Campus", mapName = "North map", mapType = "Campus map",
                description = "Test map", imageResource = "campus_map_csumb", officialUrl = "https://example.edu/map",
            ))
            database.campusMapMarkerDao().upsertMarker(CampusMapMarkerEntity(mapId, libraryId, 0.5, 0.5))

            runComposeUiTest {
                setContent { MaterialTheme { ResourceScreen(database, userId, onLogout = {}) } }
                waitForIdle()
                onNodeWithText("Welcome, alex").assertIsDisplayed()

                onNodeWithTag("resource_campus_filter").performClick()
                onNodeWithText("North Campus").assertIsDisplayed()
                onNodeWithText("North Campus").performClick()

                // Resource cards are intentionally withheld until the user submits a search.
                onNodeWithTag("resource_building_search").performTextInput("Main Library")
                onNodeWithTag("resource_search_submit").performClick()
                waitForIdle()
                onNodeWithTag("resource_result_$libraryId").assertIsDisplayed()
                onNodeWithText("North Campus · Building LIB-100").assertIsDisplayed()
                onNodeWithText("Monday: 08:00-20:00").assertDoesNotExist()
                onNodeWithTag("resource_map_link_${libraryId}_$mapId").assertDoesNotExist()

                // Opening a search hit shows the same structured template for every resource.
                onNodeWithTag("resource_result_$libraryId").performClick()
                onNodeWithTag("resource_detail_screen").assertIsDisplayed()
                waitUntil(timeoutMillis = 5_000) {
                    onAllNodesWithTag("resource_detail_location").fetchSemanticsNodes().isNotEmpty()
                }
                onNodeWithTag("resource_detail_location").assertIsDisplayed()
                onNodeWithTag("resource_detail_service").assertIsDisplayed()
                onNodeWithText("Building number: LIB-100").performScrollTo().assertIsDisplayed()
                onNodeWithText("Monday: 08:00-20:00").performScrollTo().assertIsDisplayed()

                onNodeWithTag("resource_map_link_${libraryId}_$mapId").performScrollTo().performClick()
                onNodeWithTag("resource_map_screen").assertIsDisplayed()
                onNodeWithText("No mapped location is available for this resource yet.").assertDoesNotExist()
                onNodeWithText("Main Library").assertIsDisplayed()
                onNodeWithText("Building number: LIB-100").performScrollTo().assertIsDisplayed()
                onNodeWithText("Campus: North Campus").performScrollTo().assertIsDisplayed()
                onNodeWithText("Resource type: Study spaces").performScrollTo().assertIsDisplayed()
                onNodeWithText("Available").performScrollTo().assertIsDisplayed()
                onNodeWithText("Quiet study and research help.").performScrollTo().assertIsDisplayed()
                onNodeWithTag("resource_detail_official").performScrollTo().assertIsDisplayed()
                onNodeWithText("https://example.edu/library").performScrollTo().assertIsDisplayed()
                onNodeWithText("Monday: 08:00-20:00").performScrollTo().assertIsDisplayed()
                waitUntil(timeoutMillis = 5_000) { onAllNodesWithTag("map_markers").fetchSemanticsNodes().isNotEmpty() }
                onNodeWithTag("map_markers").performScrollTo().assertIsDisplayed()
                onNodeWithTag("map_viewport").assert(SemanticsMatcher.expectValue(
                    SemanticsProperties.StateDescription, "Zoomed to selected building"))
                onNodeWithTag("map_zoom_in").performScrollTo().performClick()
                onNodeWithTag("map_zoom_out").performClick()
                onNodeWithTag("map_zoom_reset").performClick()
                onNodeWithTag("map_viewport").assert(SemanticsMatcher.expectValue(
                    SemanticsProperties.StateDescription, "Showing full campus map"))
                onNodeWithTag("map_back").performScrollTo().performClick()
                onNodeWithTag("resource_detail_screen").assertIsDisplayed()
                waitUntil(timeoutMillis = 5_000) {
                    onAllNodesWithTag("resource_detail_location").fetchSemanticsNodes().isNotEmpty()
                }
                onNodeWithTag("resource_detail_back").performScrollTo().performClick()
                onNodeWithTag("resource_building_search").performScrollTo().assertIsDisplayed()
                onNodeWithTag("resource_result_$libraryId").performScrollTo().assertIsDisplayed()

                // An unmapped result stays searchable, but must not advertise a map destination.
                onNodeWithTag("resource_building_search").performScrollTo().performTextReplacement("Science Hall")
                onNodeWithTag("resource_search_submit").performClick()
                waitForIdle()
                onNodeWithText("Monday: 08:00-20:00").assertDoesNotExist()
                onNodeWithTag("resource_map_link_${libraryId}_$mapId").assertDoesNotExist()
                onNodeWithTag("resource_result_$scienceId").performScrollTo().performClick()
                onNodeWithText("No mapped location is available for this resource yet.")
                    .performScrollTo().assertIsDisplayed()
            }
        } finally {
            database.close()
        }
    }
}
