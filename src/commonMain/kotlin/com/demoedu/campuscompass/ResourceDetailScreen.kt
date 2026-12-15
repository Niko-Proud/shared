package com.demoedu.campuscompass

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Card
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.demoedu.campuscompass.data.CampusMapEntity
import com.demoedu.campuscompass.data.CampusMapMarkerEntity
import com.demoedu.campuscompass.data.CampusDatabase
import com.demoedu.campuscompass.data.CampusResourceEntity
import com.demoedu.campuscompass.data.ResourceHoursEntity
import com.demoedu.campuscompass.data.resourceTagLabel
import kotlinx.coroutines.CancellationException

/** One consistent destination for every building and service selected from search. */
@Composable
internal fun ResourceDetailScreen(
    database: CampusDatabase,
    resourceId: Long,
    onMapClick: (CampusResourceEntity, ResourceHoursEntity?, CampusMapEntity) -> Unit,
    onBack: () -> Unit,
) {
    var detail by remember(database, resourceId) { mutableStateOf<ResourceDetailData?>(null) }
    var loading by remember(database, resourceId) { mutableStateOf(true) }
    var failed by remember(database, resourceId) { mutableStateOf(false) }
    var locations by remember(database, resourceId) { mutableStateOf<List<MappedResourceLocation>>(emptyList()) }
    var locationsLoaded by remember(database, resourceId) { mutableStateOf(false) }
    var locationsFailed by remember(database, resourceId) { mutableStateOf(false) }

    // Resolve the current record by ID; search results carry only the selection, not cached details.
    LaunchedEffect(database, resourceId) {
        try {
            val resource = database.campusResourceDao().getResourceById(resourceId)
            if (resource != null) {
                detail = ResourceDetailData(
                    resource,
                    database.resourceHoursDao().getHours(resourceId),
                )
            }
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (_: Exception) {
            failed = true
        } finally {
            loading = false
        }
    }

    // Marker seeding can finish after a student opens this page; the joined Flow refreshes it.
    LaunchedEffect(database, resourceId) {
        val markerDao = database.campusMapMarkerDao()
        try {
            markerDao.observeMapsForResource(resourceId).collect { maps ->
                locations = maps.mapNotNull { map ->
                    markerDao.getMarker(map.mapId, resourceId)?.let { marker ->
                        MappedResourceLocation(map, marker)
                    }
                }
                locationsLoaded = true
                locationsFailed = false
            }
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (_: Exception) {
            locationsLoaded = true
            locationsFailed = true
        }
    }
    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(20.dp)
            .testTag("resource_detail_screen"),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        OutlinedButton(onClick = onBack, modifier = Modifier.testTag("resource_detail_back")) {
            Text("Back to results")
        }
        when {
            loading -> Text("Loading resource…")
            failed -> Text("Unable to load this resource. Return to results and try again.")
            detail == null -> Text("This resource is no longer available.")
            else -> detail?.let { current ->
                ResourceDetailContent(current.resource, current.hours, locations,
                    mapLoading = !locationsLoaded, mapFailed = locationsFailed) { map ->
                    onMapClick(current.resource, current.hours, map)
                }
            }
        }
    }
}

private data class ResourceDetailData(
    val resource: CampusResourceEntity,
    val hours: ResourceHoursEntity?,
)

internal data class MappedResourceLocation(
    val map: CampusMapEntity,
    val marker: CampusMapMarkerEntity,
)

/** Shared detail template also used beside a selected map, so both views describe one record. */
@Composable
internal fun ResourceDetailContent(
    resource: CampusResourceEntity,
    hours: ResourceHoursEntity?,
    locations: List<MappedResourceLocation> = emptyList(),
    includeMapSection: Boolean = true,
    mapLoading: Boolean = false,
    mapFailed: Boolean = false,
    onMapClick: (CampusMapEntity) -> Unit = {},
) {
    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        DetailSection("Location", "resource_detail_location") {
            Text(resource.buildingName, style = MaterialTheme.typography.titleLarge)
            Text("Building number: ${resource.buildingNumber}")
            Text("Campus: ${resource.campusName}")
        }

        // Put the location preview next to the building identity so it is visible on arrival.
        if (includeMapSection) {
            DetailSection("Campus map", "resource_detail_maps") {
                if (mapLoading) {
                    Text("Loading map location…")
                } else if (mapFailed) {
                    Text("Unable to load this map location. Return to results and try again.")
                } else if (locations.isEmpty()) {
                    Text("No mapped location is available for this resource yet.")
                } else {

                    // Open the preview focused on this resource, while keeping the full map available.
                    locations.forEach { location ->
                        val map = location.map
                        val image = map.imageResource
                        if (image != null) {
                            MapImage(image, map.mapName, listOf(location.marker),
                                imageHeight = 260.dp, focusMarker = location.marker)
                        }
                        TextButton(
                            onClick = { onMapClick(map) },
                            modifier = Modifier.testTag("resource_map_link_${resource.resourceId}_${map.mapId}"),
                        ) { Text("Open full map: ${map.mapName}") }
                    }
                }
            }
        }
        DetailSection("Service", "resource_detail_service") {
            Text("Resource type: ${resourceTagLabel(resource.resourceTag)}")
            Text(if (resource.availability) "Available" else "Unavailable")
            if (resource.description.isNotBlank()) Text(resource.description)
        }
        hours?.let { schedule ->

            // A missing hours row is left out instead of implying that the service is closed.
            DetailSection("Hours", "resource_detail_hours") {
                Text("Monday: ${schedule.monday}")
                Text("Tuesday: ${schedule.tuesday}")
                Text("Wednesday: ${schedule.wednesday}")
                Text("Thursday: ${schedule.thursday}")
                Text("Friday: ${schedule.friday}")
                Text("Saturday: ${schedule.saturday}")
                Text("Sunday: ${schedule.sunday}")
            }
        }
        resource.officialUrl?.let { url ->
            DetailSection("Official information", "resource_detail_official") {
                Text(url)
            }
        }
    }
}

/** Named sections make long records readable without changing the layout per campus. */
@Composable
private fun DetailSection(title: String, tag: String, content: @Composable () -> Unit) {
    Card(Modifier.fillMaxWidth().testTag(tag)) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Text(title, style = MaterialTheme.typography.titleMedium)
            content()
        }
    }
}
