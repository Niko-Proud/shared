package com.demoedu.campuscompass

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Card
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.demoedu.campuscompass.data.CampusResourceEntity
import com.demoedu.campuscompass.data.resourceTagLabel

/** A short search hit; the full record belongs to the resource's own detail screen. */
@Composable
internal fun ResourceCard(resource: CampusResourceEntity, onClick: () -> Unit) {
    Card(
        onClick = onClick,
        modifier = Modifier.fillMaxWidth().testTag("resource_result_${resource.resourceId}"),
    ) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text(resource.buildingName, style = MaterialTheme.typography.titleMedium)
            Text("${resource.campusName} · Building ${resource.buildingNumber}")
            Text(resourceTagLabel(resource.resourceTag), style = MaterialTheme.typography.bodySmall)
        }
    }
}
