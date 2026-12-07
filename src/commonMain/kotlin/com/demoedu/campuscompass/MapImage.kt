package com.demoedu.campuscompass

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.draw.clip
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.input.pointer.pointerInput
import com.demoedu.campuscompass.data.CampusMapMarkerEntity
import campuscompass.shared.generated.resources.Res
import campuscompass.shared.generated.resources.campus_map_cabrillo_aptos
import campuscompass.shared.generated.resources.campus_map_csumb
import campuscompass.shared.generated.resources.campus_map_gavilan_gilroy
import campuscompass.shared.generated.resources.campus_map_hartnell_main
import campuscompass.shared.generated.resources.campus_map_mpc_marina
import campuscompass.shared.generated.resources.campus_map_mpc_monterey
import campuscompass.shared.generated.resources.campus_map_mpc_pstc
import campuscompass.shared.generated.resources.campus_map_ucsc
import org.jetbrains.compose.resources.painterResource

/**
 * Resolves the database's stable image name to a generated Compose resource accessor.
 * Keeping this mapping explicit prevents a malformed database value from becoming a file path.
 */
@Composable
internal fun MapImage(
    imageResource: String,
    description: String,
    markers: List<CampusMapMarkerEntity>,
    imageHeight: Dp = 420.dp,
) {
    val painter = when (imageResource) {
        "campus_map_csumb" -> painterResource(Res.drawable.campus_map_csumb)
        "campus_map_mpc_monterey" -> painterResource(Res.drawable.campus_map_mpc_monterey)
        "campus_map_mpc_marina" -> painterResource(Res.drawable.campus_map_mpc_marina)
        "campus_map_mpc_pstc" -> painterResource(Res.drawable.campus_map_mpc_pstc)
        "campus_map_cabrillo_aptos" -> painterResource(Res.drawable.campus_map_cabrillo_aptos)
        "campus_map_gavilan_gilroy" -> painterResource(Res.drawable.campus_map_gavilan_gilroy)
        "campus_map_hartnell_main" -> painterResource(Res.drawable.campus_map_hartnell_main)
        "campus_map_ucsc" -> painterResource(Res.drawable.campus_map_ucsc)
        else -> null
    }
    if (painter == null) {
        Text("Map image is unavailable.", Modifier.testTag("map_image_unavailable"))
        return
    }

    /*
     * Scale and translation belong to this map card, so each displayed campus map can be explored
     * independently instead of one map's zoom level affecting every result on the screen.
     */
    var scale by remember(imageResource) { mutableStateOf(1f) }
    var offsetX by remember(imageResource) { mutableStateOf(0f) }
    var offsetY by remember(imageResource) { mutableStateOf(0f) }

    Column {
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedButton(
                onClick = { scale = (scale + 0.5f).coerceAtMost(5f) },
                modifier = Modifier.testTag("map_zoom_in"),
            ) { Text("+") }
            OutlinedButton(
                onClick = {
                    scale = (scale - 0.5f).coerceAtLeast(1f)
                    if (scale == 1f) {
                        offsetX = 0f
                        offsetY = 0f
                    }
                },
                modifier = Modifier.testTag("map_zoom_out"),
            ) { Text("−") }
            OutlinedButton(
                onClick = {
                    scale = 1f
                    offsetX = 0f
                    offsetY = 0f
                },
                modifier = Modifier.testTag("map_zoom_reset"),
            ) { Text("Reset") }
        }
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(imageHeight)
                .clip(RoundedCornerShape(8.dp))
                .pointerInput(Unit) {

                    /*
                     * This handles touch pinch/pan and mouse drag gestures. The visible buttons
                     * provide an equally discoverable zoom path for desktop and emulator users.
                     * Translation is deliberately left in pixels: graphicsLayer applies it after
                     * layout, allowing the image to move within the fixed map viewport.
                     */
                    detectTransformGestures { _, pan, zoom, _ ->
                        scale = (scale * zoom).coerceIn(1f, 5f)
                        offsetX += pan.x
                        offsetY += pan.y
                        if (scale == 1f) {
                            offsetX = 0f
                            offsetY = 0f
                        }
                    }
                },
        ) {
            Image(
                painter = painter,
                contentDescription = description,
                contentScale = ContentScale.Fit,
                modifier = Modifier
                    .fillMaxSize()
                    .graphicsLayer {

                        /*
                         * The image is kept inside a clipped viewport so zooming enlarges the map
                         * without changing the surrounding resource card's layout height.
                         */
                        scaleX = scale
                        scaleY = scale
                        translationX = offsetX
                        translationY = offsetY
                    },
            )

            /*
             * Convert coordinates inside the fitted image bounds before zooming. The Canvas
             * and image share a viewport and transform, including their centered margins.
             */
            Canvas(
                modifier = Modifier
                    .fillMaxSize()
                    .graphicsLayer {
                        scaleX = scale
                        scaleY = scale
                        translationX = offsetX
                        translationY = offsetY
                    }
                    .then(if (markers.isNotEmpty()) Modifier.semantics {
                        contentDescription = "Highlighted location on $description"
                    } else Modifier)
                    .testTag("map_markers"),
            ) {
                markers.forEach { marker ->
                    drawCircle(
                        color = Color(0xFFD32F2F),
                        radius = 8.dp.toPx(),
                        center = fittedMapPoint(painter.intrinsicSize, size, marker.normalizedX, marker.normalizedY),
                    )
                }
            }
        }
    }
}
