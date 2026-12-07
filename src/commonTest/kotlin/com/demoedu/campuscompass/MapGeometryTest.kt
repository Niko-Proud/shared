package com.demoedu.campuscompass

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import kotlin.test.*

/** Corner and center expectations catch applying coordinates to margins instead of the image. */
class MapGeometryTest {
    @Test
    fun landscapeImageHasTopAndBottomMargins() {
        assertEquals(Offset(0f, 100f), fittedMapPoint(Size(400f, 200f), Size(400f, 400f), 0.0, 0.0))
        assertEquals(Offset(400f, 300f), fittedMapPoint(Size(400f, 200f), Size(400f, 400f), 1.0, 1.0))
    }

    @Test
    fun portraitImageHasSideMarginsAndScalesWithViewport() {
        assertEquals(Offset(100f, 0f), fittedMapPoint(Size(200f, 400f), Size(400f, 400f), 0.0, 0.0))
        assertEquals(Offset(300f, 400f), fittedMapPoint(Size(200f, 400f), Size(400f, 400f), 1.0, 1.0))
        assertEquals(Offset(400f, 400f), fittedMapPoint(Size(200f, 400f), Size(800f, 800f), 0.5, 0.5))
    }

    @Test
    fun matchingAspectRatioNeedsNoMargins() {
        assertEquals(Offset(50f, 75f), fittedMapPoint(Size(200f, 200f), Size(100f, 100f), 0.5, 0.75))
    }

    @Test
    fun invalidDimensionsAndCoordinatesFailInsteadOfDrawingOffMap() {
        assertFailsWith<IllegalArgumentException> { fittedMapPoint(Size.Zero, Size(100f, 100f), 0.5, 0.5) }
        assertFailsWith<IllegalArgumentException> { fittedMapPoint(Size(100f, 100f), Size.Zero, 0.5, 0.5) }
        assertFailsWith<IllegalArgumentException> { fittedMapPoint(Size(100f, 100f), Size(100f, 100f), Double.NaN, 0.5) }
    }
}
