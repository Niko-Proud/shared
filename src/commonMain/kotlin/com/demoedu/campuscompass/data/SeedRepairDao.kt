package com.demoedu.campuscompass.data

import androidx.room3.Dao
import androidx.room3.Query
import androidx.room3.Transaction

/**
 * Repairs explicitly retired seed identities without deleting students' saved schedules.
 * Never infer identity from a building number: several services can share a building.
 */
@Dao
abstract class SeedRepairDao {
    @Query("SELECT resourceId FROM CampusResources WHERE resourceKey = :tag")
    protected abstract suspend fun findId(tag: String): Long?

    @Query("UPDATE CampusResources SET resourceKey = :tag WHERE resourceId = :id")
    protected abstract suspend fun rename(id: Long, tag: String)

    @Query("UPDATE Schedules SET resourceId = :target WHERE resourceId = :old")
    protected abstract suspend fun moveSchedules(old: Long, target: Long)

    @Query("""
        INSERT OR IGNORE INTO ResourceHours
        SELECT :target, monday, tuesday, wednesday, thursday, friday, saturday, sunday
        FROM ResourceHours WHERE resourceId = :old
    """)
    protected abstract suspend fun copyMissingHours(old: Long, target: Long)

    @Query("""
        INSERT OR IGNORE INTO CampusResourceAliases(resourceId, alias)
        SELECT :target, alias FROM CampusResourceAliases WHERE resourceId = :old
    """)
    protected abstract suspend fun moveAliases(old: Long, target: Long)

    @Query("DELETE FROM CampusResourceAliases WHERE resourceId = :id")
    protected abstract suspend fun deleteAliases(id: Long)

    @Query("DELETE FROM CampusMapMarkers WHERE resourceId = :id")
    protected abstract suspend fun deleteMarkers(id: Long)

    @Query("DELETE FROM CampusResources WHERE resourceId = :id")
    protected abstract suspend fun deleteResource(id: Long)

    /**
     * Rename in place when possible. If both identities were previously seeded, retain the
     * canonical row and transfer dependent data before deleting the duplicate. Old coordinates
     * are discarded because the correction may describe a different building.
     */
    @Transaction
    open suspend fun repairTag(oldTag: String, canonicalTag: String) {
        require(oldTag != canonicalTag)
        val old = findId(oldTag) ?: return
        val target = findId(canonicalTag)
        deleteMarkers(old)
        if (target == null) {
            rename(old, canonicalTag)
        } else {
            moveSchedules(old, target)
            copyMissingHours(old, target)
            moveAliases(old, target)
            deleteAliases(old)
            deleteResource(old)
        }
    }
}
