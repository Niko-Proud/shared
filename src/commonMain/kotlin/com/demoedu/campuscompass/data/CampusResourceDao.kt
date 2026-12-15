package com.demoedu.campuscompass.data

import androidx.room3.Dao
import androidx.room3.Delete
import androidx.room3.Insert
import androidx.room3.Update
import androidx.room3.Query
import kotlinx.coroutines.flow.Flow

/** Provides resource browsing, filtering, and building lookup operations for the UI. */
@Dao
interface CampusResourceDao {

    /** DISTINCT provides one filter choice for each shared category across all campuses. */
    @Query("SELECT DISTINCT resourceTag FROM CampusResources ORDER BY resourceTag")
    fun observeResourceTags(): Flow<List<String>>

    @Query("SELECT DISTINCT resourceTag FROM CampusResources ORDER BY resourceTag")
    suspend fun getUniqueResourceTags(): List<String>
    @Insert
    suspend fun insertResource(resource: CampusResourceEntity): Long

    @Update
    suspend fun updateResource(resource: CampusResourceEntity)

    @Query("SELECT resourceId FROM CampusResources WHERE resourceId = :resourceId")
    suspend fun getResourceId(resourceId: Long): Long?

    /** Load the selected result again so its detail view reflects current stored information. */
    @Query("SELECT * FROM CampusResources WHERE resourceId = :resourceId LIMIT 1")
    suspend fun getResourceById(resourceId: Long): CampusResourceEntity?

    @Query("SELECT resourceId FROM CampusResources WHERE resourceKey = :resourceKey")
    suspend fun getResourceIdByKey(resourceKey: String): Long?

    @Query("SELECT campusName FROM CampusResources WHERE resourceId = :resourceId")
    suspend fun getCampusName(resourceId: Long): String?

    @Query("SELECT buildingName FROM CampusResources WHERE resourceId = :resourceId")
    suspend fun getBuildingName(resourceId: Long): String?

    @Query("SELECT buildingNumber FROM CampusResources WHERE resourceId = :resourceId")
    suspend fun getBuildingNumber(resourceId: Long): String?

    @Query("SELECT resourceType FROM CampusResources WHERE resourceId = :resourceId")
    suspend fun getResourceType(resourceId: Long): String?

    @Query("SELECT resourceKey FROM CampusResources WHERE resourceId = :resourceId")
    suspend fun getResourceKey(resourceId: Long): String?

    @Query("SELECT availability FROM CampusResources WHERE resourceId = :resourceId")
    suspend fun getAvailability(resourceId: Long): Boolean?

    @Query("SELECT DISTINCT resourceKey FROM CampusResources ORDER BY resourceKey")
    suspend fun getUniqueResourceKeys(): List<String>

    /** Returns a campus-scoped directory for callers that need all buildings, not a search. */
    @Query("SELECT * FROM CampusResources WHERE campusName = :campusName ORDER BY buildingName")
    suspend fun getResourcesAtCampus(campusName: String): List<CampusResourceEntity>

    /** Supplies the campus choices displayed by the resource filter. */
    @Query("SELECT DISTINCT campusName FROM CampusResources ORDER BY campusName")
    fun observeCampusNames(): Flow<List<String>>

    /** Supplies the resource-type choices displayed by the resource filter. */
    @Query("SELECT DISTINCT resourceType FROM CampusResources ORDER BY resourceType")
    fun observeResourceTypes(): Flow<List<String>>

    /**
     * Applies campus and category filters before matching free text. Include the shared tag so
     * "tutoring" finds the CLC even though that word is absent from its formal building name.
     */
    @Query(
        """
        SELECT * FROM CampusResources
        WHERE (:campusName IS NULL OR campusName = :campusName)
          AND (:resourceType IS NULL OR resourceType = :resourceType)
          AND (:resourceTag IS NULL OR resourceTag = :resourceTag)
          AND (
              :buildingQuery = ''
              OR buildingName LIKE '%' || :buildingQuery || '%'
              OR buildingNumber LIKE '%' || :buildingQuery || '%'
              OR resourceType LIKE '%' || :buildingQuery || '%'
              OR resourceTag LIKE '%' || :buildingQuery || '%'
              OR description LIKE '%' || :buildingQuery || '%'
              OR EXISTS (
                  SELECT 1 FROM CampusResourceAliases aliases
                  WHERE aliases.resourceId = CampusResources.resourceId
                    AND aliases.alias LIKE '%' || :buildingQuery || '%'
              )
          )
        ORDER BY campusName, buildingName, buildingNumber
        """
    )
    suspend fun searchResources(
        campusName: String?,
        resourceType: String?,
        buildingQuery: String,
        resourceTag: String? = null,
    ): List<CampusResourceEntity>

    @Query("SELECT * FROM CampusResources ORDER BY campusName, buildingName")
    fun observeResources(): Flow<List<CampusResourceEntity>>

    @Delete
    suspend fun deleteResource(resource: CampusResourceEntity)
}
