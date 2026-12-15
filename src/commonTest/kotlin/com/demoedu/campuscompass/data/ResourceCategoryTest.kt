package com.demoedu.campuscompass.data

import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.flow.first
import kotlin.test.*

/** Group synonyms while preserving campus boundaries and each service's own identity. */
class ResourceCategoryTest {
    @Test
    fun tutoringSynonymsHaveOneTag() {
        listOf("Academic Support", "Tutoring", "Learning Lab", " CLC ", "PLL", "Education Center").forEach {
            assertEquals("tutoring", canonicalResourceTag(it))
        }
        listOf("Facilities", "Technology Support", "Transportation").forEach {
            assertEquals("facilities", canonicalResourceTag(it))
        }
        assertEquals("library", canonicalResourceTag("Library / Student Support"))
        assertEquals("other", canonicalResourceTag("Unclassified"))
    }

    @Test
    fun groupedSearchStillReturnsOnlyTheRequestedCampus() = runTest {
        val db = createInMemoryCampusDatabase()
        try {
            ensureCampusResources(db)
            ensureHartnellResources(db)
            val tags = db.campusResourceDao().getUniqueResourceTags()
            assertEquals(1, tags.count { it == "tutoring" })
            val csumb = db.campusResourceDao().searchResources("CSUMB Main Campus", null, "", "tutoring")
            assertEquals(listOf("Cooperative Learning Center"), csumb.map { it.buildingName })
            val hartnell = db.campusResourceDao().searchResources("Hartnell Main Campus", null, "", "tutoring")
            assertTrue(hartnell.any { it.buildingName == "Panther Learning Lab" })
            assertTrue(hartnell.all { it.campusName == "Hartnell Main Campus" && it.resourceTag == "tutoring" })
            assertTrue(db.campusResourceDao().searchResources("Missing", null, "", "tutoring").isEmpty())
            assertTrue(db.campusResourceDao().searchResources(null, null, "", "unknown-tag").isEmpty())
            assertTrue(csumb.none { a -> hartnell.any { b -> a.resourceKey == b.resourceKey } })
        } finally { db.close() }
    }

    @Test
    fun freeTextTutoringFindsTheClcWithinItsCampus() = runTest {
        val db = createInMemoryCampusDatabase()
        try {
            ensureCampusResources(db)
            ensureMpcResources(db)
            val dao = db.campusResourceDao()

            // A student can type the service they need without knowing the CLC's formal name.
            val results = dao.searchResources("CSUMB Main Campus", null, "tutoring")
            assertEquals(listOf("Cooperative Learning Center"), results.map { it.buildingName })
            assertTrue(results.all { it.campusName == "CSUMB Main Campus" })
            assertEquals(results, dao.searchResources("CSUMB Main Campus", null, "tutoring", "tutoring"))

            // Descriptions and formal service types should work as search terms too.
            assertEquals(results, dao.searchResources("CSUMB Main Campus", null, "Suite 2125"))
            assertEquals(results, dao.searchResources("CSUMB Main Campus", null, "Academic Support"))
            assertTrue(dao.searchResources("MPC Monterey Campus", null, "Suite 2125").isEmpty())
        } finally { db.close() }
    }

    @Test
    fun seededFiltersAreSharedAcrossCampuses() = runTest {
        val db = createInMemoryCampusDatabase()
        try {
            ensureCampusResources(db)
            ensureMpcResources(db)
            ensureCabrilloResources(db)
            ensureGavilanResources(db)
            ensureHartnellResources(db)
            ensureUscResources(db)
            val rows = db.campusResourceDao().observeCampusNames().first()
                .flatMap { db.campusResourceDao().getResourcesAtCampus(it) }
            val campusesByTag = rows.groupBy { it.resourceTag }
                .mapValues { (_, resources) -> resources.map { it.campusName }.toSet() }
            assertTrue(campusesByTag.isNotEmpty())
            assertTrue(campusesByTag.all { (_, campuses) -> campuses.size > 1 },
                "Every seeded filter should serve more than one campus: $campusesByTag")
            assertFalse(campusesByTag.keys.any { it in setOf("education-center", "technology", "transportation") })
            assertTrue(rows.any { it.resourceType == "Education Center" && it.resourceTag == "tutoring" })
            assertTrue(rows.any { it.resourceType == "Technology Support" && it.resourceTag == "facilities" })
            assertTrue(rows.any { it.resourceType == "Transportation" && it.resourceTag == "facilities" })
        } finally { db.close() }
    }
}
