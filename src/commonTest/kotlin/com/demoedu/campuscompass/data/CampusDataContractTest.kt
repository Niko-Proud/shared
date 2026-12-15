package com.demoedu.campuscompass.data

import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertFailsWith
import kotlin.test.assertNotEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

/**
 * Covers the optional catalog fields and the empty-result behavior used by the search screen.
 * These tests use an in-memory database so they exercise Room's column mapping rather than
 * relying only on the seed data's default values.
 */
class CampusDataContractTest {
    @Test
    fun resourceColumnsRoundTripIncludingOptionalValues() = runTest {
        val database = createInMemoryCampusDatabase()
        try {
            val resourceId = database.campusResourceDao().insertResource(
                CampusResourceEntity(
                    campusName = "Test Campus",
                    buildingName = "Resource Center",
                    buildingNumber = "TC-1",
                    resourceType = "Student Support",
                    resourceKey = "test-resource-center",
                    availability = false,
                    description = "A deliberately unavailable test resource.",
                    imageResource = "test_resource_center",
                    officialUrl = "https://example.edu/resource-center",
                ),
            )

            val saved = database.campusResourceDao().getResourcesAtCampus("Test Campus").single()
            assertEquals(resourceId, saved.resourceId)
            assertFalse(saved.availability)
            assertEquals("A deliberately unavailable test resource.", saved.description)
            assertEquals("test_resource_center", saved.imageResource)
            assertEquals("https://example.edu/resource-center", saved.officialUrl)
        } finally {
            database.close()
        }
    }

    @Test
    fun mapColumnsRoundTripAndMissingImageRemainsNull() = runTest {
        val database = createInMemoryCampusDatabase()
        try {
            ensureCampusMaps(database)

            val aptosMap = database.campusMapDao().getMapsAtCampus("Cabrillo Aptos Campus").single()
            assertEquals("Campus map", aptosMap.mapType)
            assertTrue(aptosMap.description.isNotBlank())
            assertEquals("campus_map_cabrillo_aptos", aptosMap.imageResource)
            assertTrue(aptosMap.officialUrl.startsWith("https://www.cabrillo.edu/"))

            /*
             * Watsonville has no published downloadable image. The null value is intentional:
             * the app must not substitute Aptos' map or invent an unrelated redirect.
             */
            val watsonvilleMap = database.campusMapDao()
                .getMapsAtCampus("Cabrillo Watsonville Center")
                .single()
            assertNull(watsonvilleMap.imageResource)
            assertTrue(watsonvilleMap.officialUrl.contains("cabrillo.edu/maps-parking"))
        } finally {
            database.close()
        }
    }

    @Test
    fun mapMarkersRoundTripAndRemainScopedToTheirMap() = runTest {
        val database = createInMemoryCampusDatabase()
        try {
            ensureCampusResources(database)
            ensureCampusMaps(database)

            val map = database.campusMapDao().getMapsAtCampus("CSUMB Main Campus").single()
            val library = database.campusResourceDao()
                .getResourcesAtCampus("CSUMB Main Campus")
                .single { it.resourceKey == "csumb-508-tanimura-antle-family-memorial-library" }
            val marker = CampusMapMarkerEntity(
                mapId = map.mapId,
                resourceId = library.resourceId,
                normalizedX = 0.49,
                normalizedY = 0.61,
            )

            database.campusMapMarkerDao().upsertMarker(marker)

            assertEquals(marker, database.campusMapMarkerDao().getMarker(map.mapId, library.resourceId))
            assertEquals(
                listOf(marker),
                database.campusMapMarkerDao().getMarkersForMap(map.mapId),
            )
            assertNull(database.campusMapMarkerDao().getMarker(map.mapId + 1, library.resourceId))
        } finally {
            database.close()
        }
    }

    @Test
    fun mapMarkersRejectCoordinatesOutsideTheImage() {
        assertFailsWith<IllegalArgumentException> {
            CampusMapMarkerEntity(
                mapId = 1,
                resourceId = 1,
                normalizedX = 1.01,
                normalizedY = 0.5,
            )
        }
        assertFailsWith<IllegalArgumentException> {
            CampusMapMarkerEntity(
                mapId = 1,
                resourceId = 1,
                normalizedX = 0.5,
                normalizedY = -0.01,
            )
        }
    }

    @Test
    fun seededCatalogPreservesRequiredIdentityAndMetadataContracts() = runTest {
        val database = createInMemoryCampusDatabase()
        try {
            ensureCampusResources(database)
            ensureMpcResources(database)
            ensureCabrilloResources(database)
            ensureGavilanResources(database)
            ensureHartnellResources(database)
            ensureUscResources(database)
            ensureCampusMaps(database)
            ensureCampusMapMarkers(database)

            val resources = database.campusResourceDao().observeResources().first()
            assertTrue(resources.isNotEmpty())
            assertEquals(resources.size, resources.map { it.resourceKey }.toSet().size)
            resources.forEach { resource ->

                // These fields are the stable identity and user-facing minimum for every card.
                assertTrue(resource.campusName.isNotBlank())
                assertTrue(resource.buildingName.isNotBlank())
                assertTrue(resource.buildingNumber.isNotBlank())
                assertTrue(resource.resourceType.isNotBlank())
                assertTrue(resource.resourceKey.isNotBlank())
                assertTrue(resource.description.isNotBlank())
                assertTrue(resource.officialUrl == null || resource.officialUrl.startsWith("https://"))
                assertTrue(database.resourceHoursDao().getHours(resource.resourceId) != null)
            }

            val maps = database.campusMapDao().observeMaps().first()
            assertEquals(9, maps.size)
            assertEquals(
                maps.size,
                maps.map { "${it.campusName}:${it.mapType}" }.toSet().size,
            )
            maps.forEach { map ->
                assertTrue(map.campusName.isNotBlank())
                assertTrue(map.mapName.isNotBlank())
                assertTrue(map.mapType.isNotBlank())
                assertTrue(map.description.isNotBlank())
                assertTrue(map.officialUrl.startsWith("https://"))
            }

            val csumbMap = maps.single { it.campusName == "CSUMB Main Campus" }
            val clcId = database.campusResourceDao()
                .getResourceIdByKey("csumb-508-cooperative-learning-center")
                ?: error("The seeded CSUMB CLC resource must exist before map markers are written")
            val clcMarker = database.campusMapMarkerDao().getMarker(csumbMap.mapId, clcId)
                ?: error("CLC must have a marker")

            // Building 508 occupies this region of the bundled 998 x 918 image.
            assertTrue(clcMarker.normalizedX in 0.59..0.64)
            assertTrue(clcMarker.normalizedY in 0.58..0.63)

            val businessId = database.campusResourceDao()
                .getResourceIdByKey("csumb-506-business-information-and-technology")
                ?: error("Building 506 must exist before its map marker is written")
            val businessMarker = database.campusMapMarkerDao().getMarker(csumbMap.mapId, businessId)
                ?: error("Business Information and Technology must have a marker")
            assertTrue(businessMarker.normalizedX in 0.54..0.59)
            assertTrue(businessMarker.normalizedY in 0.59..0.63)

            /*
             * Every resource whose location is visible on a bundled map needs its own marker.
             * These exceptions either have no physical point on that PNG or no image at all.
             */
            val unmapped = mapOf(
                "CSUMB Main Campus" to setOf("Stadium Restrooms"),
                "MPC Monterey Campus" to setOf("Facilities Building"),
                "Gavilan Gilroy Campus" to setOf("Library and Student Resource Center"),
                "Hartnell Main Campus" to setOf("Facilities Services"),
                "UC Santa Cruz Main Campus" to setOf("Campus Transit"),
            )
            for (map in maps) {
                val markers = database.campusMapMarkerDao().getMarkersForMap(map.mapId)
                val expectedIds = if (map.imageResource == null) emptySet() else resources
                    .filter { it.campusName == map.campusName && it.buildingName !in unmapped[map.campusName].orEmpty() }
                    .map { it.resourceId }
                    .toSet()
                assertEquals(expectedIds, markers.map { it.resourceId }.toSet(), map.campusName)
                assertEquals(markers.size, markers.map { it.resourceId }.toSet().size, map.campusName)
            }

            // Co-located services retain distinct rows even though the map point is shared.
            suspend fun marker(campus: String, name: String): CampusMapMarkerEntity {
                val map = maps.single { it.campusName == campus }
                val resource = resources.single { it.campusName == campus && it.buildingName == name }
                return database.campusMapMarkerDao().getMarker(map.mapId, resource.resourceId)
                    ?: error("$name needs a marker on $campus")
            }
            suspend fun assertSharedLocation(campus: String, first: String, second: String) {
                val firstMarker = marker(campus, first)
                val secondMarker = marker(campus, second)
                assertNotEquals(firstMarker.resourceId, secondMarker.resourceId)
                assertEquals(firstMarker.normalizedX, secondMarker.normalizedX)
                assertEquals(firstMarker.normalizedY, secondMarker.normalizedY)
            }
            assertSharedLocation("CSUMB Main Campus", "Cooperative Learning Center", "Tanimura & Antle Family Memorial Library")
            assertSharedLocation("MPC Monterey Campus", "Library and Technology Center", "Math Learning Center")
            assertSharedLocation("MPC Monterey Campus", "Student Services Building", "Access Resource Center")
            assertSharedLocation("MPC Monterey Campus", "Dance Building", "Adapted Physical Education Building")
            assertSharedLocation("Cabrillo Aptos Campus", "Cabrillo Extension Office", "Small Business Development Center")
            assertSharedLocation("Gavilan Gilroy Campus", "Tutoring Center", "Library")
            assertSharedLocation("Hartnell Main Campus", "Student Services", "Panther Learning Lab")

            // The health center and Cowell College share a seed label, but occupy different sites.
            val health = marker("UC Santa Cruz Main Campus", "Cowell Student Health Center")
            val college = marker("UC Santa Cruz Main Campus", "Cowell College")
            assertNotEquals(health.normalizedX to health.normalizedY, college.normalizedX to college.normalizedY)
        } finally {
            database.close()
        }
    }

    @Test
    fun missingCampusAndResourceDataReturnEmptyOrNullInsteadOfLeakingOtherRows() = runTest {
        val database = createInMemoryCampusDatabase()
        try {
            ensureCampusResources(database)
            ensureCampusMaps(database)

            // An unknown campus is a valid empty state, not permission to return all campuses.
            assertTrue(database.campusResourceDao().getResourcesAtCampus("Unknown Campus").isEmpty())
            assertTrue(
                database.campusResourceDao().searchResources(
                    campusName = "Unknown Campus",
                    resourceType = null,
                    buildingQuery = "Library",
                ).isEmpty(),
            )
            assertTrue(database.campusMapDao().getMapsAtCampus("Unknown Campus").isEmpty())

            /*
             * A resource can exist before hours are published, so the UI receives no schedule
             * rather than a fabricated default schedule.
             */
            val resourceWithoutHours = database.campusResourceDao().insertResource(
                CampusResourceEntity(
                    campusName = "Test Campus",
                    buildingName = "Unscheduled Resource",
                    buildingNumber = "TC-2",
                    resourceType = "Testing",
                    resourceKey = "test-unscheduled-resource",
                ),
            )
            assertNull(database.resourceHoursDao().getHours(resourceWithoutHours))

            /*
             * Flow-based catalog reads should still contain only the seeded campus data and the
             * explicitly inserted test row; no failed lookup may mutate the catalog.
             */
            val resources = database.campusResourceDao().observeResources().first()
            assertTrue(resources.any { it.resourceId == resourceWithoutHours })
            assertTrue(resources.none { it.campusName == "Unknown Campus" })
        } finally {
            database.close()
        }
    }

    @Test
    fun verifiedAliasesSearchTheirOwnResourceWithoutChangingFormalName() = runTest {
        val database = createInMemoryCampusDatabase()
        try {
            ensureCampusResources(database)

            val studentCenter = database.campusResourceDao()
                .getResourcesAtCampus("CSUMB Main Campus")
                .single { it.buildingNumber == "12" }
            assertEquals("Student Center", studentCenter.buildingName)
            assertEquals(
                listOf("Redwood Hall"),
                database.campusResourceAliasDao().getAliases(studentCenter.resourceId).map { it.alias },
            )

            val aliasResults = database.campusResourceDao().searchResources(
                campusName = "CSUMB Main Campus",
                resourceType = null,
                buildingQuery = "Redwood Hall",
            )
            assertEquals(listOf(studentCenter.resourceId), aliasResults.map { it.resourceId })

            // Alias search must respect the same campus boundary as formal-name search.
            assertTrue(
                database.campusResourceDao().searchResources(
                    campusName = "MPC Monterey Campus",
                    resourceType = null,
                    buildingQuery = "Redwood Hall",
                ).isEmpty(),
            )
        } finally {
            database.close()
        }
    }
}
