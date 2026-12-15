package com.demoedu.campuscompass

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.demoedu.campuscompass.data.CampusDatabase
import com.demoedu.campuscompass.data.CampusMapEntity
import com.demoedu.campuscompass.data.CampusMapMarkerEntity
import com.demoedu.campuscompass.data.CampusResourceEntity
import com.demoedu.campuscompass.data.ResourceHoursEntity
import com.demoedu.campuscompass.data.resourceTagLabel
import kotlinx.coroutines.launch

/**
 * Lets users narrow resources by campus or type, search for a building, and review
 * the matching structure details and operating hours.
 */
@Composable
internal fun ResourceScreen(database: CampusDatabase, userId: Long, onLogout: () -> Unit) {

    /*
     * Maps are intentionally a separate search mode. They are campus-level reference material,
     * not building resources, so keeping their results separate prevents map metadata from
     * appearing in the normal resource list before the user asks for it.
     */
    val mapResourceType = "Maps"
    val dao = database.campusResourceDao()
    val campuses by dao.observeCampusNames().collectAsState(emptyList())
    val types by dao.observeResourceTags().collectAsState(emptyList())
    val searchableTypes = remember(types) { (types + mapResourceType).distinct().sorted() }
    var campus by remember { mutableStateOf<String?>(null) }
    var type by remember { mutableStateOf<String?>(null) }
    var query by remember { mutableStateOf("") }
    var username by remember { mutableStateOf("User") }
    var results by remember { mutableStateOf<List<CampusResourceEntity>>(emptyList()) }
    var mapResults by remember { mutableStateOf<List<CampusMapEntity>>(emptyList()) }

    /*
     * This flag distinguishes the initial screen from a legitimate search with zero matches.
     * Without it, an empty result list would look like a failed query immediately after login.
     */
    var hasSearched by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()
    val searchScroll = rememberScrollState()
    var selectedResourceId by remember { mutableStateOf<Long?>(null) }
    var selectedMap by remember { mutableStateOf<SelectedResourceMap?>(null) }

    // The header identifies the signed-in user while the rest of the screen remains resource-focused.
    LaunchedEffect(userId) { username = database.userDao().getUsername(userId) ?: "User" }

    // Search, resource details, and map share this state so Back restores the prior screen.
    selectedMap?.let { selection ->
        ResourceMapScreen(database, selection.resource, selection.map, selection.hours,
            onBack = { selectedMap = null })
        return
    }
    selectedResourceId?.let { resourceId ->
        ResourceDetailScreen(
            database = database,
            resourceId = resourceId,
            onMapClick = { resource, hours, map ->
                selectedMap = SelectedResourceMap(resource, hours, map)
            },
            onBack = { selectedResourceId = null },
        )
        return
    }
    Column(Modifier.fillMaxSize().padding(20.dp).verticalScroll(searchScroll)) {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            Column { Text("Welcome, $username"); Text("Campus resources") }
            OutlinedButton(onClick = onLogout, modifier = Modifier.testTag("resource_logout")) { Text("Log out") }
        }

        // These dropdowns are populated from distinct database values, so the UI stays data-driven.
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            FilterDropdown("Campus", campus, campuses, {
                campus = it
                hasSearched = false
                results = emptyList()
                mapResults = emptyList()
            }, Modifier.weight(1f).testTag("resource_campus_filter"))
            FilterDropdown("Resource type", type, searchableTypes, {
                type = it
                hasSearched = false
                results = emptyList()
                mapResults = emptyList()
            },
                Modifier.weight(1f).testTag("resource_type_filter"),
                optionLabel = { if (it == mapResourceType) it else resourceTagLabel(it) })
        }
        OutlinedTextField(
            value = query,
            onValueChange = {
                query = it
                hasSearched = false
                results = emptyList()
                mapResults = emptyList()
            },
            label = { Text("Search buildings or services") },
            modifier = Modifier.fillMaxWidth().testTag("resource_building_search"),
        )

        // Building lookup is deliberately separate from the dropdown filters for direct searches.
        Button(onClick = {
            scope.launch {
                if (type == mapResourceType) {

                    /*
                     * Maps live in their own table because they describe a campus, not a building.
                     * Requiring a campus keeps a map search from mixing locations together.
                     */
                    results = emptyList()
                    mapResults = campus?.let { database.campusMapDao().getMapsAtCampus(it) } ?: emptyList()
                } else {

                    /*
                     * Do not query until the user asks; an empty query would otherwise render the
                     * entire multi-campus catalog immediately after sign-in.
                     */
                    mapResults = emptyList()

                    // The dropdown holds a shared category tag; resourceType holds raw campus wording.
                    results = dao.searchResources(campus, null, query.trim(), resourceTag = type)
                }
                hasSearched = true
            }
        }, modifier = Modifier.fillMaxWidth().testTag("resource_search_submit")) { Text("Find resources") }
        Spacer(Modifier.height(12.dp))
        if (hasSearched && type == mapResourceType) {
            if (campus == null) {
                Text("Select a campus to find its map.")
            } else if (mapResults.isEmpty()) {
                Text("No maps were found for this campus.")
            } else {
                mapResults.forEach { CampusMapCard(database, it) }
            }
        } else {
            if (hasSearched && results.isEmpty()) Text("No matching resources were found.")
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                results.forEach { resource ->
                    ResourceCard(resource) { selectedResourceId = resource.resourceId }
                }
            }
        }

    }
}

/** Displays map metadata only after the user explicitly searches for the Maps resource type. */
@Composable
private fun CampusMapCard(database: CampusDatabase, map: CampusMapEntity) {

    // This is a one-time load per map ID, not a live subscription to marker edits.
    var markers by remember(map.mapId) { mutableStateOf<List<CampusMapMarkerEntity>>(emptyList()) }
    LaunchedEffect(map.mapId) {
        markers = database.campusMapMarkerDao().getMarkersForMap(map.mapId)
    }
    Column(Modifier.fillMaxWidth().padding(vertical = 4.dp)) {
        Text(map.mapName)
        Text(map.description)

        /*
         * The database stores a stable resource name rather than a file path. MapImage resolves
         * that name through generated Compose accessors and safely ignores unknown values.
         */
        map.imageResource?.let { MapImage(it, map.mapName, markers) }
        Text("Official map: ${map.officialUrl}")
    }
}

private data class SelectedResourceMap(
    val resource: CampusResourceEntity,
    val hours: ResourceHoursEntity?,
    val map: CampusMapEntity,
)

@Composable
private fun FilterDropdown(
    label: String,
    selected: String?,
    options: List<String>,
    onSelected: (String?) -> Unit,
    modifier: Modifier,
    optionLabel: (String) -> String = { it },
) {
    var expanded by remember { mutableStateOf(false) }

    // The menu changes only the selected filter; the parent performs the next database query.
    Column(modifier) {
        OutlinedButton(onClick = { expanded = true }, Modifier.fillMaxWidth()) { Text(selected?.let(optionLabel) ?: "All $label") }
        DropdownMenu(expanded = expanded, onDismissRequest = { expanded = false }) {
            DropdownMenuItem(text = { Text("All $label") }, onClick = { onSelected(null); expanded = false })
            options.forEach { option ->
                DropdownMenuItem(text = { Text(optionLabel(option)) }, onClick = { onSelected(option); expanded = false })
            }
        }
    }
}
