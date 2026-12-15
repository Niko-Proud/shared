package com.demoedu.campuscompass

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.demoedu.campuscompass.data.*
import kotlinx.coroutines.CancellationException

/** A resource-specific destination; the app shell continues to supply the shared banner. */
@Composable
internal fun ResourceMapScreen(
    database: CampusDatabase,
    resource: CampusResourceEntity,
    map: CampusMapEntity,
    hours: ResourceHoursEntity? = null,
    onBack: () -> Unit,
) {
    var marker by remember(map.mapId, resource.resourceId) { mutableStateOf<CampusMapMarkerEntity?>(null) }
    var loading by remember(map.mapId, resource.resourceId) { mutableStateOf(true) }
    var failed by remember(map.mapId, resource.resourceId) { mutableStateOf(false) }

    // Recheck the database on entry: a result link can outlive a repaired or removed placement.
    LaunchedEffect(database, map.mapId, resource.resourceId) {
        try {
            if (database.campusMapMarkerDao().getMapsForResource(resource.resourceId).any { it.mapId == map.mapId }) {
                marker = database.campusMapMarkerDao().getMarker(map.mapId, resource.resourceId)
            }
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (_: Exception) {
            failed = true
        } finally {
            loading = false
        }
    }
    Column(Modifier.fillMaxSize().testTag("resource_map_screen")
        .verticalScroll(rememberScrollState()).padding(20.dp)) {
        OutlinedButton(onClick = onBack, modifier = Modifier.testTag("map_back")) { Text("Back to resource") }

        // The selected record remains useful here even if its map placement has gone stale.
        ResourceDetailContent(resource, hours, includeMapSection = false)
        Text(map.mapName)
        when {
            loading -> Text("Loading map…")
            failed -> Text("Unable to load this map. Return to results and try again.")
            marker == null || map.imageResource == null -> Text("A mapped location is no longer available for this resource.")
            else -> {
                Text("The red marker shows this resource's building.")
                MapImage(map.imageResource, map.mapName, listOf(marker!!), focusMarker = marker)
            }
        }
    }
}
