# Campus Compass database design

This document describes the Room database used by the shared module. It is meant to make the
relationships visible before a schema or query is changed. The exported Room JSON files in
[`schemas/`](../schemas/) remain the authoritative generated schema snapshots.

## Entity relationship diagram

```mermaid
erDiagram
    Users ||--o{ Schedules : "owns"
    CampusResources ||--o| ResourceHours : "has weekly hours"
    CampusResources ||--o{ CampusResourceAliases : "is found by"
    CampusResources ||--o{ Schedules : "is scheduled for"
    CampusMaps ||--o{ CampusMapMarkers : "contains"
    CampusResources ||--o{ CampusMapMarkers : "is located by"

    Users {
        long usrId PK
        string username UK
        string password
    }

    CampusResources {
        long resourceId PK
        string campusName
        string buildingName
        string buildingNumber
        string resourceType
        string resourceKey UK
        string resourceTag "shared category"
        boolean availability
        string description
        string imageResource "nullable"
        string officialUrl "nullable"
    }

    CampusResourceAliases {
        long aliasId PK
        long resourceId
        string alias
    }

    ResourceHours {
        long resourceId PK
        string monday
        string tuesday
        string wednesday
        string thursday
        string friday
        string saturday
        string sunday
    }

    Schedules {
        long scheduleId PK
        long usrId FK
        long resourceId FK
        string scheduleName
        int dayOfWeek
        string startTime
        string endTime
        string notes "nullable"
    }

    CampusMaps {
        long mapId PK
        string campusName
        string mapName
        string mapType
        string description
        string imageResource "nullable"
        string officialUrl
    }

    CampusMapMarkers {
        long mapId PK
        long resourceId PK
        double normalizedX
        double normalizedY
    }
```

`CampusMaps` intentionally stands apart from `CampusResources`: a campus map describes the
whole campus, while a resource describes one building, service, or facility. The UI only queries
maps after the user selects the Maps resource type and a campus.

`CampusMapMarkers` connects those two concepts without copying map coordinates onto every
resource row. Coordinates are normalized fractions of the source image, with `(0, 0)` at the
top-left and `(1, 1)` at the bottom-right. This keeps markers stable when a map is resized or
zoomed, provided the renderer accounts for the fitted image bounds. Only verified coordinates should be inserted; a resource without a marker remains
searchable but is not presented as precisely located on a map.

The marker relationships in this diagram are logical relationships. The current schema has
no foreign keys or SQL coordinate-range checks on `CampusMapMarkers`. Kotlin construction
validates coordinate ranges; callers are responsible for matching resources to their campus
and for removing stale references. Cropping or changing a map layout invalidates its coordinates.

## Table responsibilities

| Table | Responsibility | Important rules |
| --- | --- | --- |
| `Users` | Local login and schedule ownership | `username` is unique. Passwords are test credentials and must be hashed before production authentication. |
| `CampusResources` | Formal building/service catalog | `resourceKey` is the unique seed identity. `resourceTag` is a shared service category; `(campusName, resourceTag)` is indexed for category searches within a campus. |
| `CampusResourceAliases` | Alternate public names used during search | One resource can have many aliases. `(resourceId, alias)` is unique. Formal names remain in `CampusResources`. |
| `ResourceHours` | Weekly hours for one resource | One row per resource; deleting a resource cascades its hours. |
| `Schedules` | A user’s planned visit to a resource | References both `Users` and `CampusResources`; both relationships cascade on deletion. |
| `CampusMaps` | Campus-wide visual map metadata and local image references | `(campusName, mapType)` is unique; `imageResource` is nullable when no local image is available. |
| `CampusMapMarkers` | Cartesian locations for resources on a particular map | `(mapId, resourceId)` is unique; normalized coordinates must remain between `0.0` and `1.0`. |

## Search behavior

Filters use a common category tag across institutions. For example, CLC, PLL, and other
academic-support centers share `tutoring`. Their public names, aliases, IDs, and locations
remain distinct. `ResourceCategory.kt` owns the vocabulary; unknown types use `other`.
The legacy `resourceType` field retains the imported description for provenance.
Education centers share the tutoring and learning filter. Technology support and campus
transportation share campus services and facilities; their original types remain visible in
the stored resource record.

Mapped results show the selected building's highlighted position in their resource detail view
and expose a database-derived link to a larger resource map view. The join
requires the map and resource to belong to the same campus. Returning preserves the search;
missing placements and unknown image names have explicit unavailable states. Coordinates
are converted into the centered fitted-image rectangle before the image and markers receive
the same zoom and pan transform.

Seed repairs use explicit old-to-current resource keys. A rename preserves the original ID;
when both rows exist, schedules and missing hours transfer before the duplicate is removed.
Markers for seed-managed resources on campus maps are replaced on refresh, including removal
of retired placements. Custom resources and other map types are retained; orphaned and
cross-campus markers are removed. Add an explicit key repair whenever a catalog identity changes.

Resource search matches, in order of meaning rather than priority:

1. Formal building name
2. Official building number or label
3. Verified alternate alias

The campus filter is applied to the resource row before an alias match can be returned. This is
important because labels such as `Library`, `Student Center`, and `Building 10` can be reused by
different institutions.

Aliases are seeded only when supported by a campus map or official public campus material. An
alias should not be added because it merely sounds plausible; if a name is uncertain, the formal
building name remains searchable and the alias is left out.

## Migration history

- Version 4 → 5: added the unique username index.
- Version 5 → 6: added resource descriptions, optional local images, and optional official URLs.
- Version 6 → 7: added campus-wide map records.
- Version 7 → 8: added normalized resource aliases and indexes for alias lookup.
- Version 8 → 9: added an index on `CampusResources.campusName` for fast campus-scoped searches.
- Version 9 → 10: added normalized Cartesian map markers linking buildings to campus maps.
- Version 10 → 11: renamed the unique seed identifier to `resourceKey`, introduced shared
  category tags in `resourceTag`, and indexed campus/category lookup without changing resource IDs.
- Version 11 → 12: consolidated education centers into tutoring and learning, and technology
  support and transportation into campus services and facilities. Resource identities and types
  are unchanged.

When changing an entity, update the entity definition, `CampusMigrations`, tests, and the exported
schema snapshot together. Room’s migration guidance is available at
<https://developer.android.com/training/data-storage/room/migrating-db-versions>.
