package com.demoedu.campuscompass

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import kotlin.math.min

/**
 * Converts an image-relative point to the centered ContentScale.Fit viewport.
 * Fit leaves margins on one axis; zoom and pan are applied afterward by graphicsLayer.
 */
internal fun fittedMapPoint(image: Size, viewport: Size, x: Double, y: Double): Offset {
    require(image.width.isFinite() && image.height.isFinite() && image.width > 0 && image.height > 0)
    require(viewport.width.isFinite() && viewport.height.isFinite() && viewport.width > 0 && viewport.height > 0)
    require(x in 0.0..1.0 && y in 0.0..1.0)
    val fit = min(viewport.width / image.width, viewport.height / image.height)
    val width = image.width * fit
    val height = image.height * fit
    return Offset((viewport.width - width) / 2 + width * x.toFloat(),
        (viewport.height - height) / 2 + height * y.toFloat())
}
