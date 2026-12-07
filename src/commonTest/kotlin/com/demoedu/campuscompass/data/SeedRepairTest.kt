package com.demoedu.campuscompass.data

import kotlinx.coroutines.test.runTest
import kotlin.test.*

/** Exercises upgrades from both a single outdated seed and a previously duplicated catalog. */
class SeedRepairTest {
    private fun resource(tag: String) = CampusResourceEntity(campusName = "CSUMB Main Campus",
        buildingName = "Cooperative Learning Center", buildingNumber = "12",
        resourceType = "Academic Support", resourceKey = tag)

    @Test
    fun reseedRepairsOldIdentityInPlaceAndPreservesHours() = runTest {
        val db = createInMemoryCampusDatabase()
        try {
            val old = db.campusResourceDao().insertResource(resource("csumb-12-cooperative-learning-center"))
            db.resourceHoursDao().insertHours(ResourceHoursEntity(old, "custom", "", "", "", "", "", ""))
            ensureCampusResources(db)
            ensureCampusResources(db)
            assertNull(db.campusResourceDao().getResourceIdByKey("csumb-12-cooperative-learning-center"))
            assertEquals(old, db.campusResourceDao().getResourceIdByKey("csumb-508-cooperative-learning-center"))
            assertEquals("508", db.campusResourceDao().getBuildingNumber(old))
            assertEquals("custom", db.resourceHoursDao().getHours(old)?.monday)
        } finally { db.close() }
    }

    @Test
    fun duplicateRepairTransfersScheduleBeforeRemovingOldRow() = runTest {
        val db = createInMemoryCampusDatabase()
        try {
            val old = db.campusResourceDao().insertResource(resource("old"))
            val target = db.campusResourceDao().insertResource(resource("current"))
            val user = db.userDao().insertUser(UserEntity(username = "student", password = "secret"))
            val visit = db.scheduleDao().insertSchedule(ScheduleEntity(usrId = user, resourceId = old,
                scheduleName = "Tutoring", dayOfWeek = 1, startTime = "10:00", endTime = "11:00", notes = "Keep me"))
            db.resourceHoursDao().insertHours(ResourceHoursEntity(old, "custom", "", "", "", "", "", ""))
            db.campusResourceAliasDao().insertAlias(CampusResourceAliasEntity(resourceId = old, alias = "CLC"))
            db.campusMapMarkerDao().upsertMarker(CampusMapMarkerEntity(999, old, 0.2, 0.3))
            db.seedRepairDao().repairTag("old", "current")
            db.seedRepairDao().repairTag("old", "current")
            assertNull(db.campusResourceDao().getResourceId(old))
            assertEquals(target, db.scheduleDao().getScheduleResourceId(visit))
            assertEquals("Keep me", db.scheduleDao().getScheduleNotes(visit))
            assertEquals("custom", db.resourceHoursDao().getHours(target)?.monday)
            assertEquals("CLC", db.campusResourceAliasDao().getAliases(target).single().alias)
            assertNull(db.campusMapMarkerDao().getMarker(999, old))
        } finally { db.close() }
    }

    @Test
    fun refreshRemovesRetiredAndInvalidMarkersButKeepsCustomResources() = runTest {
        val db = createInMemoryCampusDatabase()
        try {
            ensureCampusResources(db)
            ensureCampusMaps(db)
            val map = db.campusMapDao().getMapsAtCampus("CSUMB Main Campus").single()
            val other = db.campusMapDao().getMapsAtCampus("MPC Monterey Campus").single()
            val retired = db.campusResourceDao().getResourcesAtCampus("CSUMB Main Campus").first { it.buildingNumber == "1" }
            val custom = db.campusResourceDao().insertResource(resource("custom"))
            val markers = db.campusMapMarkerDao()
            markers.upsertMarker(CampusMapMarkerEntity(map.mapId, retired.resourceId, 0.1, 0.1))
            markers.upsertMarker(CampusMapMarkerEntity(map.mapId, custom, 0.2, 0.2))
            markers.upsertMarker(CampusMapMarkerEntity(other.mapId, custom, 0.2, 0.2))
            assertTrue(markers.getMapsForResource(custom).none { it.mapId == other.mapId })
            ensureCampusMapMarkers(db)
            ensureCampusMapMarkers(db)
            assertNull(markers.getMarker(map.mapId, retired.resourceId))
            assertNull(markers.getMarker(other.mapId, custom))
            assertNotNull(markers.getMarker(map.mapId, custom))
            val clc = db.campusResourceDao().getResourceIdByKey("csumb-508-cooperative-learning-center")!!
            assertEquals(listOf(map.mapId), markers.getMapsForResource(clc).map { it.mapId })
            assertTrue(markers.getMapsForResource(-1).isEmpty())
        } finally { db.close() }
    }
}
