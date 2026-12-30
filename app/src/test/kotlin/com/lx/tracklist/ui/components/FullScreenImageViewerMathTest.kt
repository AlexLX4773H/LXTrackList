package com.lx.tracklist.ui.components

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class FullScreenImageViewerMathTest {

    @Test
    fun `computeViewerDecodeSidePx bounds decode size and is rotation invariant`() {
        val portraitPhone = computeViewerDecodeSidePx(1080, 2400)
        val landscapePhone = computeViewerDecodeSidePx(2400, 1080)
        assertEquals(MAX_VIEWER_BITMAP_SIDE_PX, portraitPhone)
        assertEquals(portraitPhone, landscapePhone)

        assertEquals(2560, computeViewerDecodeSidePx(720, 1280))
        assertEquals(MIN_VIEWER_BITMAP_SIDE_PX, computeViewerDecodeSidePx(200, 300))
        assertEquals(MIN_VIEWER_BITMAP_SIDE_PX, computeViewerDecodeSidePx(0, 0))
        assertEquals(MAX_VIEWER_BITMAP_SIDE_PX, computeViewerDecodeSidePx(Int.MAX_VALUE, Int.MAX_VALUE))
    }

    @Test
    fun `fittedImageDimensions matches aspect fit and rejects invalid sizes`() {
        val (w1, h1) = fittedImageDimensions(1000f, 2000f, 600f, 900f)
        assertEquals(1000f, w1, 0.01f)
        assertEquals(1500f, h1, 0.01f)

        val (w2, h2) = fittedImageDimensions(2000f, 1000f, 600f, 900f)
        assertEquals(666.67f, w2, 0.1f)
        assertEquals(1000f, h2, 0.01f)

        assertEquals(0f to 0f, fittedImageDimensions(0f, 100f, 10f, 10f))
        assertEquals(0f to 0f, fittedImageDimensions(100f, 100f, Float.NaN, 10f))
    }

    @Test
    fun `clampViewerTransform clamps scale and prevents dragging image off screen`() {
        val tooSmall = clampViewerTransform(ViewerTransform(0.2f, 200f, -200f), 1000f, 2000f, 600f, 900f)
        assertEquals(ViewerTransform(MIN_VIEWER_ZOOM, 0f, 0f), tooSmall)

        val tooBig = clampViewerTransform(ViewerTransform(9f, 10_000f, -10_000f), 1000f, 2000f, 600f, 900f)
        assertEquals(MAX_VIEWER_ZOOM, tooBig.scale, 0.001f)
        assertEquals(2000f, tooBig.offsetX, 0.01f)
        assertEquals(-2750f, tooBig.offsetY, 0.01f)

        // At 1.2x on a 1000x1500 fitted image inside 1000x2000, height is 1800 <= 2000 so offsetY stays 0.
        val verticalFit = clampViewerTransform(ViewerTransform(1.2f, 500f, 500f), 1000f, 2000f, 600f, 900f)
        assertEquals(100f, verticalFit.offsetX, 0.01f)
        assertEquals(0f, verticalFit.offsetY, 0.01f)

        // Non-finite values sanitize cleanly.
        val nanSafe = clampViewerTransform(
            ViewerTransform(Float.NaN, Float.POSITIVE_INFINITY, Float.NEGATIVE_INFINITY),
            1000f,
            2000f
        )
        assertEquals(ViewerTransform(MIN_VIEWER_ZOOM, 0f, 0f), nanSafe)
    }

    @Test
    fun `applyViewerPinchAndPan zooms around centroid and clamps pure pan`() {
        // Unclamped zoom around an off-center point keeps that point stationary in screen coordinates.
        val start = ViewerTransform(scale = 2f, offsetX = 0f, offsetY = 0f)
        val containerW = 1000f
        val containerH = 2000f
        val centroidX = 600f
        val centroidY = 900f
        val zoom = 1.5f

        val next = applyViewerPinchAndPan(
            current = start,
            centroidX = centroidX,
            centroidY = centroidY,
            panX = 0f,
            panY = 0f,
            zoomChange = zoom,
            containerWidth = containerW,
            containerHeight = containerH,
            imageWidth = 1000f,
            imageHeight = 2000f
        )
        assertEquals(3f, next.scale, 0.001f)
        val cRelX = centroidX - containerW / 2f
        val cRelY = centroidY - containerH / 2f
        val localX = (cRelX - start.offsetX) / start.scale
        val localY = (cRelY - start.offsetY) / start.scale
        assertEquals(cRelX, localX * next.scale + next.offsetX, 0.01f)
        assertEquals(cRelY, localY * next.scale + next.offsetY, 0.01f)

        val panned = applyViewerPinchAndPan(
            current = ViewerTransform(scale = 2f, offsetX = 0f, offsetY = 0f),
            centroidX = 500f,
            centroidY = 1000f,
            panX = 999f,
            panY = -1500f,
            zoomChange = 1f,
            containerWidth = 1000f,
            containerHeight = 2000f,
            imageWidth = 1000f,
            imageHeight = 2000f
        )
        assertEquals(2f, panned.scale, 0.001f)
        assertEquals(500f, panned.offsetX, 0.01f)
        assertEquals(-1000f, panned.offsetY, 0.01f)
    }

    @Test
    fun `toggleViewerDoubleTapZoom toggles between fit and 2_5x at tapped point`() {
        val zoomed = toggleViewerDoubleTapZoom(
            current = ViewerTransform(),
            tapX = 750f,
            tapY = 1200f,
            containerWidth = 1000f,
            containerHeight = 2000f,
            imageWidth = 1000f,
            imageHeight = 2000f
        )
        assertEquals(DOUBLE_TAP_VIEWER_ZOOM, zoomed.scale, 0.001f)
        assertTrue(zoomed.offsetX < 0f)
        assertTrue(zoomed.offsetY < 0f)

        val reset = toggleViewerDoubleTapZoom(
            current = zoomed,
            tapX = 100f,
            tapY = 100f,
            containerWidth = 1000f,
            containerHeight = 2000f,
            imageWidth = 1000f,
            imageHeight = 2000f
        )
        assertEquals(ViewerTransform(), reset)

        val fromNearFit = toggleViewerDoubleTapZoom(
            current = ViewerTransform(scale = 1.04f, offsetX = 0f, offsetY = 0f),
            tapX = 500f,
            tapY = 1000f,
            containerWidth = 1000f,
            containerHeight = 2000f
        )
        assertEquals(DOUBLE_TAP_VIEWER_ZOOM, fromNearFit.scale, 0.001f)
    }

    @Test
    fun `reclampViewerOnSizeChange resets near-fit and clamps zoomed state`() {
        assertEquals(
            ViewerTransform(),
            reclampViewerOnSizeChange(
                ViewerTransform(scale = 1.02f, offsetX = 10f, offsetY = -10f),
                2000f,
                1000f,
                600f,
                900f
            )
        )

        val rotated = reclampViewerOnSizeChange(
            current = ViewerTransform(scale = 2f, offsetX = 500f, offsetY = 1000f),
            newContainerWidth = 2000f,
            newContainerHeight = 1000f,
            imageWidth = 600f,
            imageHeight = 900f
        )
        assertEquals(2f, rotated.scale, 0.001f)
        // Fitted size is 666.67x1000 -> at 2x it is 1333.33x2000 -> horizontal fits inside 2000 so offsetX is 0.
        assertEquals(0f, rotated.offsetX, 0.01f)
        assertEquals(500f, rotated.offsetY, 0.01f)
    }

    @Test
    fun `lerpViewerTransform interpolates and clamps fraction`() {
        val start = ViewerTransform(1f, 0f, 0f)
        val end = ViewerTransform(3f, 200f, -100f)
        assertEquals(ViewerTransform(2f, 100f, -50f), lerpViewerTransform(start, end, 0.5f))
        assertEquals(start, lerpViewerTransform(start, end, -1f))
        assertEquals(end, lerpViewerTransform(start, end, 2f))
    }
}
