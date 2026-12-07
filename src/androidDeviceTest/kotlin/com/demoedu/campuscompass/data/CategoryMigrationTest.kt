package com.demoedu.campuscompass.data

import android.database.sqlite.SQLiteDatabase
import androidx.room3.Room
import androidx.test.platform.app.InstrumentationRegistry
import java.io.File
import kotlinx.coroutines.test.runTest
import org.json.JSONObject
import kotlin.test.*

/** Opens exported older schemas so Room checks each upgrade against a real SQLite file. */
class CategoryMigrationTest {
    @Test
    fun categoryMigrationPreservesIdsAndDependentData() = runTest {
        val instrumentation = InstrumentationRegistry.getInstrumentation()
        val context = instrumentation.targetContext
        val file = File.createTempFile("category-migration-", ".db", context.cacheDir)
        var database: CampusDatabase? = null
        try {
            SQLiteDatabase.openOrCreateDatabase(file, null).use { old ->
                old.createExportedSchema(10)
                old.execSQL("INSERT INTO Users VALUES (1, 'student', 'secret')")
                old.execSQL("""
                    INSERT INTO CampusResources(resourceId,campusName,buildingName,buildingNumber,resourceType,
                        resourceTag,availability,description) VALUES
                    (1,'North','CLC','508','Academic Support','north-clc',1,'Tutoring'),
                    (2,'South','PLL','B230','Learning Lab','south-pll',1,'Tutoring')
                """)
                old.execSQL("INSERT INTO Schedules VALUES (1,1,1,'Visit',1,'10:00','11:00','Keep me')")
                old.execSQL("INSERT INTO ResourceHours VALUES (1,'custom','','','','','','')")
                old.execSQL("INSERT INTO CampusResourceAliases VALUES (1,1,'CLC')")
                old.execSQL("INSERT INTO CampusMaps VALUES (1,'North','Map','Campus map','','campus_map_csumb','https://example.edu')")
                old.execSQL("INSERT INTO CampusMapMarkers VALUES (1,1,0.5,0.5)")
            }
            val db = buildCampusDatabase(Room.databaseBuilder<CampusDatabase>(context, file.absolutePath))
            database = db
            assertEquals(1L, db.campusResourceDao().getResourceIdByKey("north-clc"))
            assertEquals(listOf("tutoring"), db.campusResourceDao().getUniqueResourceTags())
            assertEquals(1L, db.scheduleDao().getScheduleResourceId(1))
            assertEquals("Keep me", db.scheduleDao().getScheduleNotes(1))
            assertEquals("custom", db.resourceHoursDao().getHours(1)?.monday)
            assertEquals("CLC", db.campusResourceAliasDao().getAliases(1).single().alias)
            assertNotNull(db.campusMapMarkerDao().getMarker(1, 1))
        } finally {
            database?.close()
            context.deleteDatabase(file.absolutePath)
        }
    }

    @Test
    fun versionElevenRetagsNarrowFiltersWithoutChangingResources() = runTest {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val file = File.createTempFile("tag-cleanup-", ".db", context.cacheDir)
        var database: CampusDatabase? = null
        try {
            SQLiteDatabase.openOrCreateDatabase(file, null).use { old ->
                old.createExportedSchema(11)
                old.execSQL("INSERT INTO Users VALUES (1, 'student', 'secret')")
                old.execSQL("""
                    INSERT INTO CampusResources(resourceId,campusName,buildingName,buildingNumber,
                        resourceType,resourceKey,resourceTag,availability,description) VALUES
                    (1,'North','Education Center','A','Education Center','north-center','education-center',1,''),
                    (2,'North','IT Services','B','Technology Support','north-it','technology',1,''),
                    (3,'South','Transit','C','Transportation','south-transit','transportation',1,'')
                """)
                old.execSQL("INSERT INTO Schedules VALUES (1,1,1,'Visit',1,'10:00','11:00','Keep me')")
            }
            val db = buildCampusDatabase(Room.databaseBuilder<CampusDatabase>(context, file.absolutePath))
            database = db
            assertEquals(1L, db.campusResourceDao().getResourceIdByKey("north-center"))
            assertEquals("Education Center", db.campusResourceDao().getResourceType(1))
            assertEquals(listOf("Education Center"),
                db.campusResourceDao().searchResources("North", null, "", "tutoring").map { it.buildingName })
            assertEquals(listOf("IT Services"),
                db.campusResourceDao().searchResources("North", null, "", "facilities").map { it.buildingName })
            assertEquals(listOf("Transit"),
                db.campusResourceDao().searchResources("South", null, "", "facilities").map { it.buildingName })
            assertEquals(listOf("facilities", "tutoring"), db.campusResourceDao().getUniqueResourceTags())
            assertEquals("Keep me", db.scheduleDao().getScheduleNotes(1))
        } finally {
            database?.close()
            context.deleteDatabase(file.absolutePath)
        }
    }

    private fun SQLiteDatabase.createExportedSchema(version: Int) {
        val schema = InstrumentationRegistry.getInstrumentation().context.assets
            .open("com.demoedu.campuscompass.data.CampusDatabase/$version.json")
            .bufferedReader().use { JSONObject(it.readText()).getJSONObject("database") }
        val entities = schema.getJSONArray("entities")
        for (i in 0 until entities.length()) {
            val entity = entities.getJSONObject(i)
            val table = entity.getString("tableName")
            execSQL(entity.getString("createSql").replace("${'$'}{TABLE_NAME}", table))
            val indices = entity.optJSONArray("indices")
            for (j in 0 until (indices?.length() ?: 0)) {
                execSQL(indices!!.getJSONObject(j).getString("createSql").replace("${'$'}{TABLE_NAME}", table))
            }
        }
        this.version = version
    }
}
