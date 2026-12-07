package com.demoedu.campuscompass.data

import androidx.room3.Entity
import androidx.room3.Index

/**
 * Places one resource on one campus map using normalized Cartesian coordinates.
 *
 * Coordinates are fractions of the original image: (0, 0) is the image's top-left
 * corner and (1, 1) is its bottom-right corner. Keeping the values independent of
 * pixel dimensions means the same mapping survives density changes, image resizing,
 * and the map zoom controls in the UI.
 * Re-cropping or replacing the map layout requires reviewing every stored position.
 * These IDs are logical references: this entity currently declares no SQL foreign keys.
 * The caller must ensure both rows exist and belong to the same campus.
 */
@Entity(
    tableName = "CampusMapMarkers",
    primaryKeys = ["mapId", "resourceId"],
    indices = [
        Index(value = ["mapId"]),
        Index(value = ["resourceId"]),
    ],
)
data class CampusMapMarkerEntity(
    val mapId: Long,
    val resourceId: Long,
    val normalizedX: Double,
    val normalizedY: Double,
) {
    init {

        /*
         * Validate Kotlin construction, including non-finite values. This does not verify
         * the real building location or provide a CHECK constraint for direct SQL writes.
         */
        require(normalizedX in 0.0..1.0) { "normalizedX must be between 0 and 1" }
        require(normalizedY in 0.0..1.0) { "normalizedY must be between 0 and 1" }
    }
}
