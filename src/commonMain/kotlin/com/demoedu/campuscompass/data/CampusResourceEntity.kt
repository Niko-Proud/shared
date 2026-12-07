package com.demoedu.campuscompass.data

import androidx.room3.Entity
import androidx.room3.Index
import androidx.room3.PrimaryKey
import androidx.room3.ColumnInfo

/** Stores the building and resource details shown by the campus search screen. */
@Entity(
    tableName = "CampusResources",
    indices = [
        Index(value = ["resourceKey"], unique = true),

        // Category tags are shared across campuses; only the seed identity is unique.
        Index(value = ["campusName", "resourceTag"]),

        // Campus searches narrow by campus before evaluating names, numbers, and aliases.
        Index(value = ["campusName"]),
    ],
)
data class CampusResourceEntity(
    @PrimaryKey(autoGenerate = true)
    val resourceId: Long = 0,

    // Identifies the campus used by the first filter.
    val campusName: String,

    // Human-readable structure name used by building search.
    val buildingName: String,

    // Official number or identifier used by building search.
    val buildingNumber: String,

    // Groups resources such as labs, study spaces, or services.
    val resourceType: String,

    // Stable resource label used for unique resource lookup.
    val resourceKey: String,

    // The SQL default supports upgrades; Kotlin callers classify from the supplied type.
    @ColumnInfo(defaultValue = "'other'")
    val resourceTag: String = canonicalResourceTag(resourceType),

    // Current availability shown on the resource card.
    val availability: Boolean = true,

    // Optional user-facing explanation of the resource.
    val description: String = "",

    // Optional Compose resource name, such as "logo".
    val imageResource: String? = null,

    // Optional official webpage for current details.
    val officialUrl: String? = null,
)
