package com.demoedu.campuscompass.data

import androidx.room3.Dao
import androidx.room3.Insert
import androidx.room3.OnConflictStrategy
import androidx.room3.Query
import androidx.room3.Transaction
import kotlinx.coroutines.flow.Flow

/** Owns the map-to-resource coordinate relationship independently from map metadata. */
@Dao
interface CampusMapMarkerDao {

    /** Discard orphaned or cross-campus links before exposing navigation destinations. */
    @Query("""
        DELETE FROM CampusMapMarkers WHERE NOT EXISTS (
            SELECT 1 FROM CampusMaps m JOIN CampusResources r ON r.campusName = m.campusName
            WHERE m.mapId = CampusMapMarkers.mapId AND r.resourceId = CampusMapMarkers.resourceId
        )
    """)
    suspend fun deleteInvalidMarkers()

    /** Only these campus-map placements are managed by the bundled seed catalog. */
    @Query("""
        DELETE FROM CampusMapMarkers WHERE resourceId = :resourceId
        AND mapId IN (SELECT mapId FROM CampusMaps WHERE mapType = 'Campus map')
    """)
    suspend fun deleteSeedPlacements(resourceId: Long)

    /** Replace all seed-managed placements together so retired map links do not linger. */
    @Transaction
    suspend fun replaceSeedPlacements(resourceId: Long, markers: List<CampusMapMarkerEntity>) {
        require(markers.all { it.resourceId == resourceId })
        deleteSeedPlacements(resourceId)
        markers.forEach { upsertMarker(it) }
    }

    /** Resolve destinations from database relationships, with the campus boundary enforced. */
    @Query("""
        SELECT m.* FROM CampusMaps m
        JOIN CampusMapMarkers p ON p.mapId = m.mapId
        JOIN CampusResources r ON r.resourceId = p.resourceId AND r.campusName = m.campusName
        WHERE r.resourceId = :resourceId AND m.imageResource IS NOT NULL
        ORDER BY m.mapName, m.mapId
    """)
    suspend fun getMapsForResource(resourceId: Long): List<CampusMapEntity>

    /** Watch the same campus-safe join so a marker seeded after the page opens appears there. */
    @Query("""
        SELECT m.* FROM CampusMaps m
        JOIN CampusMapMarkers p ON p.mapId = m.mapId
        JOIN CampusResources r ON r.resourceId = p.resourceId AND r.campusName = m.campusName
        WHERE r.resourceId = :resourceId AND m.imageResource IS NOT NULL
        ORDER BY m.mapName, m.mapId
    """)
    fun observeMapsForResource(resourceId: Long): Flow<List<CampusMapEntity>>

    /**
     * Replaces the coordinate pair for this map/resource key without adding a duplicate.
     * Verification of the location and campus belongs to the caller; INSERT checks neither.
     */
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertMarker(marker: CampusMapMarkerEntity)

    /** Returns all known building locations for one map in stable resource order. */
    @Query(
        """
        SELECT * FROM CampusMapMarkers
        WHERE mapId = :mapId
        ORDER BY resourceId
        """,
    )
    suspend fun getMarkersForMap(mapId: Long): List<CampusMapMarkerEntity>

    /** Returns a resource's location only when it is mapped to the requested map. */
    @Query(
        """
        SELECT * FROM CampusMapMarkers
        WHERE mapId = :mapId AND resourceId = :resourceId
        LIMIT 1
        """,
    )
    suspend fun getMarker(mapId: Long, resourceId: Long): CampusMapMarkerEntity?

    /** Removes a stale mapping without deleting the building or the campus map. */
    @Query("DELETE FROM CampusMapMarkers WHERE mapId = :mapId AND resourceId = :resourceId")
    suspend fun deleteMarker(mapId: Long, resourceId: Long)
}
