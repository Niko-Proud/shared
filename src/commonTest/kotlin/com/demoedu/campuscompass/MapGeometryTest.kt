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
    fun focusTranslationCentersBuildingsOnLandscapeAndPortraitMaps() {
        val viewport = Size(400f, 400f)

        // The selected building remains centered even when Fit leaves unused margins.
        assertEquals(Offset(-400f, -200f),
            focusedMapTranslation(Size(400f, 200f), viewport, 1.0, 1.0, 2f))
        assertEquals(Offset(300f, 600f),
            focusedMapTranslation(Size(200f, 400f), viewport, 0.0, 0.0, 3f))
        assertEquals(Offset.Zero,
            focusedMapTranslation(Size(200f, 400f), viewport, 0.5, 0.5, 3f))
    }

    @Test
    fun invalidDimensionsAndCoordinatesFailInsteadOfDrawingOffMap() {
        assertFailsWith<IllegalArgumentException> { fittedMapPoint(Size.Zero, Size(100f, 100f), 0.5, 0.5) }
        assertFailsWith<IllegalArgumentException> { fittedMapPoint(Size(100f, 100f), Size.Zero, 0.5, 0.5) }
        assertFailsWith<IllegalArgumentException> { fittedMapPoint(Size(100f, 100f), Size(100f, 100f), Double.NaN, 0.5) }
        assertFailsWith<IllegalArgumentException> {
            focusedMapTranslation(Size(100f, 100f), Size(100f, 100f), 0.5, 0.5, Float.NaN)
        }
    }
}
