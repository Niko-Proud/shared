package com.demoedu.campuscompass.data

import androidx.room3.migration.Migration
import androidx.sqlite.async.executeSQL

/**
 * Keeps existing user data available as the database gains new capabilities.
 * The same schema change is applied consistently on Android and iOS.
 */
val CampusMigrations: Array<Migration> = arrayOf(
    Migration(4, 5) { connection ->

        // This makes username uniqueness part of the stored data rules, not just the UI.
        connection.executeSQL(
            "CREATE UNIQUE INDEX IF NOT EXISTS index_Users_username ON Users(username)",
        )
    },
    Migration(5, 6) { connection ->

        /*
         * Existing resources remain valid: descriptions are empty and the two references are null.
         * Keep this SQL in step with CampusResourceEntity and the exported schema in shared/schemas.
         * Room migration guide: https://developer.android.com/training/data-storage/room/migrating-db-versions
         */
        connection.executeSQL(
            "ALTER TABLE CampusResources ADD COLUMN description TEXT NOT NULL DEFAULT ''",
        )
        connection.executeSQL(
            "ALTER TABLE CampusResources ADD COLUMN imageResource TEXT",
        )
        connection.executeSQL(
            "ALTER TABLE CampusResources ADD COLUMN officialUrl TEXT",
        )
    },
    Migration(6, 7) { connection ->

        /*
         * Maps are top-level navigation aids, so they do not share the resource foreign keys.
         * Keeping them independent lets one campus expose several map types without duplicating buildings.
         */
        connection.executeSQL(
            """
            CREATE TABLE IF NOT EXISTS CampusMaps (
                mapId INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                campusName TEXT NOT NULL,
                mapName TEXT NOT NULL,
                mapType TEXT NOT NULL,
                description TEXT NOT NULL,
                imageResource TEXT,
                officialUrl TEXT NOT NULL
            )
            """.trimIndent(),
        )
        connection.executeSQL(
            "CREATE UNIQUE INDEX IF NOT EXISTS index_CampusMaps_campusName_mapType ON CampusMaps(campusName, mapType)",
        )
    },
    Migration(7, 8) { connection ->

        /*
         * Aliases are separate rows because a building can have multiple public names. This keeps
         * aliases searchable without parsing a comma-separated value in every resource query.
         */
        connection.executeSQL(
            """
            CREATE TABLE IF NOT EXISTS CampusResourceAliases (
                aliasId INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                resourceId INTEGER NOT NULL,
                alias TEXT NOT NULL
            )
            """.trimIndent(),
        )
        connection.executeSQL(
            "CREATE UNIQUE INDEX IF NOT EXISTS index_CampusResourceAliases_resourceId_alias ON CampusResourceAliases(resourceId, alias)",
        )
        connection.executeSQL(
            "CREATE INDEX IF NOT EXISTS index_CampusResourceAliases_alias ON CampusResourceAliases(alias)",
        )
    },
    Migration(8, 9) { connection ->

        /*
         * Campus is the first filter in the resource screen. This index keeps the database from
         * scanning every institution as the catalog grows beyond the current local fixture.
         */
        connection.executeSQL(
            "CREATE INDEX IF NOT EXISTS index_CampusResources_campusName ON CampusResources(campusName)",
        )
    },
    Migration(9, 10) { connection ->

        /*
         * One resource can have a different position on each map. The pair is unique;
         * references and coordinate ranges are not enforced by SQL constraints here.
         */
        connection.executeSQL(
            """
            CREATE TABLE IF NOT EXISTS CampusMapMarkers (
                mapId INTEGER NOT NULL,
                resourceId INTEGER NOT NULL,
                normalizedX REAL NOT NULL,
                normalizedY REAL NOT NULL,
                PRIMARY KEY(mapId, resourceId)
            )
            """.trimIndent(),
        )
        connection.executeSQL(
            "CREATE INDEX IF NOT EXISTS index_CampusMapMarkers_mapId ON CampusMapMarkers(mapId)",
        )
        connection.executeSQL(
            "CREATE INDEX IF NOT EXISTS index_CampusMapMarkers_resourceId ON CampusMapMarkers(resourceId)",
        )
    },
    Migration(10, 11) { connection ->

        // Keep resource IDs intact so schedules, hours, aliases, and markers survive the change.
        connection.executeSQL("ALTER TABLE CampusResources RENAME COLUMN resourceTag TO resourceKey")
        connection.executeSQL("DROP INDEX IF EXISTS index_CampusResources_resourceTag")
        connection.executeSQL("CREATE UNIQUE INDEX index_CampusResources_resourceKey ON CampusResources(resourceKey)")
        connection.executeSQL("ALTER TABLE CampusResources ADD COLUMN resourceTag TEXT NOT NULL DEFAULT 'other'")

        // Backfill the same shared categories used for new seeds, so old rows stay in the filters.
        // Escape each term before putting it into SQL; some campus labels may contain apostrophes.
        val cases = ResourceCategory.entries.filter { it != ResourceCategory.OTHER }.joinToString(" ") { category ->
            val terms = (category.terms.toList() + category.tag).joinToString(",") { "'${it.replace("'", "''")}'" }
            "WHEN lower(trim(resourceType)) IN ($terms) THEN '${category.tag}'"
        }
        connection.executeSQL("UPDATE CampusResources SET resourceTag = CASE $cases ELSE 'other' END")
        connection.executeSQL("CREATE INDEX index_CampusResources_campusName_resourceTag ON CampusResources(campusName, resourceTag)")
    },
    Migration(11, 12) { connection ->

        // Update stored tags too; changing the seed classifier alone would leave older rows in
        // retired filters until an app launch happened to reseed each individual resource.
        connection.executeSQL("UPDATE CampusResources SET resourceTag = 'tutoring' WHERE resourceTag = 'education-center'")
        connection.executeSQL("UPDATE CampusResources SET resourceTag = 'facilities' WHERE resourceTag IN ('technology', 'transportation')")
    },
)
